package com.apkbuilder.app

import java.io.ByteArrayOutputStream

/**
 * Pure-Kotlin (no Android imports) helpers used by [ApkBuilder] at build
 * time, kept separate so they can be verified on a JVM:
 *
 *  - [IconPatch] replaces the template APK's launcher-icon PNG entries with
 *    PNGs generated from the user's own logo.
 *  - [AxmlVersionPatch] patches versionCode / versionName inside the
 *    template's binary AndroidManifest.xml (AXML).
 *  - [AxmlLabelPatch] patches the app label (android:label on <application>
 *    and on any launcher <activity> that carries one) the same way.
 */
object IconPatch {

    private val DENSITIES = setOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
    private val FILE_NAMES = setOf(
        "ic_launcher.png", "ic_launcher_round.png", "ic_launcher_foreground.png"
    )

    /** Icon map key for a density + file name, e.g. "mdpi/ic_launcher.png". */
    fun key(density: String, fileName: String) = "$density/$fileName"

    /**
     * Maps a template APK entry name to an icon key, or null when the entry
     * is not a replaceable launcher icon. Handles density folders with
     * version suffixes ("res/mipmap-mdpi-v4/ic_launcher.png"); unknown
     * densities (e.g. anydpi, which holds XML) return null and are skipped.
     */
    fun keyForEntry(entryName: String): String? {
        if (!entryName.startsWith("res/")) return null
        val fileName = entryName.substringAfterLast('/')
        if (fileName !in FILE_NAMES) return null
        val dirName = entryName.substringBeforeLast('/').substringAfterLast('/')
        if (!dirName.startsWith("mipmap-")) return null
        val density = dirName.removePrefix("mipmap-").substringBefore('-')
        if (density !in DENSITIES) return null
        return key(density, fileName)
    }

    /**
     * Replaces every matching entry in [entries] with the generated PNG for
     * its key. Entries whose key is missing from [icons] are left untouched.
     * Returns how many entries were replaced.
     */
    fun replaceIcons(entries: MutableMap<String, ByteArray>, icons: Map<String, ByteArray>): Int {
        var replaced = 0
        for (name in entries.keys.toList()) {
            val k = keyForEntry(name) ?: continue
            val bytes = icons[k] ?: continue
            entries[name] = bytes
            replaced++
        }
        return replaced
    }
}

/**
 * Minimal binary-XML (AXML) patcher for the `<manifest>` element's
 * versionCode / versionName attributes.
 *
 * versionCode is a typed int — patched in place. versionName is a string:
 * the new value is APPENDED to the string pool (existing indices never
 * change) and the attribute is pointed at the new entry, so the patch works
 * for values of any length. Any structural surprise (missing attributes,
 * styled string pool, malformed chunks) makes [patch] return null and the
 * caller keeps the original manifest — a build never breaks over this.
 */
object AxmlVersionPatch {

    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_TYPE = 0x0003
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val UTF8_FLAG = 0x00000100
    private const val TYPE_STRING = 0x03
    private const val TYPE_INT_DEC = 0x10

    fun patch(manifest: ByteArray, versionCode: Int, versionName: String): ByteArray? {
        return try {
            patchOrNull(manifest, versionCode, versionName)
        } catch (e: Exception) {
            null
        }
    }

    private fun patchOrNull(manifest: ByteArray, versionCode: Int, versionName: String): ByteArray? {
        if (manifest.size < 16) return null
        if (u16(manifest, 0) != RES_XML_TYPE) return null
        val xmlHeaderSize = u16(manifest, 2)

        // ---- locate the string pool and the first start element ----
        var poolOff = -1
        var poolSize = 0
        var elemOff = -1
        var off = xmlHeaderSize
        while (off + 8 <= manifest.size) {
            val type = u16(manifest, off)
            val size = u32(manifest, off + 4)
            if (size < 8 || off + size > manifest.size) return null
            if (type == RES_STRING_POOL_TYPE && poolOff < 0) {
                poolOff = off; poolSize = size.toInt()
            }
            if (type == RES_XML_START_ELEMENT_TYPE) {
                elemOff = off; break
            }
            off += size.toInt()
        }
        if (poolOff < 0 || elemOff < 0) return null

        val pool = StringPool(manifest, poolOff, poolSize) ?: return null
        if (pool.styleCount != 0) return null // styled pools: bail out safely

        // ---- scan the <manifest> element's attributes ----
        if (pool.stringAt(u32(manifest, elemOff + 20).toInt()) != "manifest") return null
        val attrExtOff = elemOff + 16
        val attrStart = u16(manifest, attrExtOff + 8)
        val attrSize = u16(manifest, attrExtOff + 10)
        val attrCount = u16(manifest, attrExtOff + 12)
        if (attrSize < 20) return null
        val attrsBase = elemOff + 16 + attrStart

        var vcAttrOff = -1
        var vnAttrOff = -1
        for (i in 0 until attrCount) {
            val aOff = attrsBase + i * attrSize
            if (aOff + 20 > manifest.size) return null
            when (pool.stringAt(u32(manifest, aOff + 4).toInt())) {
                "versionCode" -> vcAttrOff = aOff
                "versionName" -> vnAttrOff = aOff
            }
        }
        if (vcAttrOff < 0 && vnAttrOff < 0) return null

        // ---- does versionName need a new pool entry? ----
        var appendDelta = 0
        var newStringIndex = -1
        var encNew: ByteArray? = null
        if (vnAttrOff >= 0) {
            val current = attributeString(manifest, pool, vnAttrOff)
            if (current != versionName) {
                val existing = pool.indexOf(versionName)
                if (existing >= 0) {
                    newStringIndex = existing
                } else {
                    encNew = pool.encodeString(versionName)
                    val grown = poolSize + 4 + encNew.size
                    val aligned = (grown + 3) and 3.inv()
                    appendDelta = aligned - poolSize
                    newStringIndex = pool.stringCount
                }
            }
        }

        // ---- build the output ----
        val out: ByteArray
        if (encNew != null) {
            val enc = encNew
            out = ByteArray(manifest.size + appendDelta)
            // Region 1: everything up to the end of the old offsets array.
            val headEnd = poolOff + 28 + pool.stringCount * 4
            System.arraycopy(manifest, 0, out, 0, headEnd)
            // Region 2: the new offset entry — value is relative to the NEW
            // stringsStart (old + 4), and the appended string data sits right
            // after the old string data, so its relative offset is unchanged:
            // (old pool end) - (old stringsStart).
            putU32(out, headEnd, (poolSize - pool.stringsStart).toLong())
            // Region 3: old string data, shifted +4 by the extra offset entry.
            val dataStart = poolOff + pool.stringsStart
            val dataLen = poolSize - pool.stringsStart
            System.arraycopy(manifest, dataStart, out, dataStart + 4, dataLen)
            // Region 4: appended string bytes + zero padding to 4-align.
            val appendPos = poolOff + poolSize + 4
            System.arraycopy(enc, 0, out, appendPos, enc.size)
            // Region 5: the rest of the file, shifted by the total delta.
            val restStart = poolOff + poolSize
            System.arraycopy(manifest, restStart, out, restStart + appendDelta, manifest.size - restStart)
            // Pool header updates.
            putU32(out, poolOff + 4, (poolSize + appendDelta).toLong())       // chunk size
            putU32(out, poolOff + 8, (pool.stringCount + 1).toLong())         // stringCount
            putU32(out, poolOff + 20, (pool.stringsStart + 4).toLong())       // stringsStart
            // Whole-file (XML chunk) size.
            putU32(out, 4, u32(out, 4) + appendDelta)
        } else {
            out = manifest.copyOf()
        }

        val shift = appendDelta // attributes live after the pool chunk

        // ---- patch versionCode (typed int, in place) ----
        if (vcAttrOff >= 0) {
            val a = vcAttrOff + shift
            putU8(out, a + 15, TYPE_INT_DEC)
            putU32(out, a + 16, versionCode.toLong())
        }

        // ---- patch versionName (point at the new/existing pool entry) ----
        if (vnAttrOff >= 0 && newStringIndex >= 0) {
            val a = vnAttrOff + shift
            putU32(out, a + 8, newStringIndex.toLong())  // rawValue
            putU8(out, a + 15, TYPE_STRING)              // typed dataType
            putU32(out, a + 16, newStringIndex.toLong()) // typed data
        }

        // ---- self-check: re-parse and confirm the values stuck ----
        val checkPoolOff = poolOff
        val check = StringPool(out, checkPoolOff, u32(out, checkPoolOff + 4).toInt()) ?: return null
        if (vcAttrOff >= 0) {
            if (u32(out, vcAttrOff + shift + 16) != versionCode.toLong()) return null
        }
        if (vnAttrOff >= 0 && newStringIndex >= 0) {
            if (check.stringAt(newStringIndex) != versionName) return null
            if (attributeString(out, check, vnAttrOff + shift) != versionName) return null
        }
        return out
    }

    /** Resolves an attribute's string value (rawValue first, then typed string). */
    private fun attributeString(bytes: ByteArray, pool: StringPool, attrOff: Int): String? {
        val raw = u32(bytes, attrOff + 8)
        if (raw != 0xFFFFFFFFL) return pool.stringAt(raw.toInt())
        val dataType = bytes[attrOff + 15].toInt() and 0xFF
        if (dataType == TYPE_STRING) return pool.stringAt(u32(bytes, attrOff + 16).toInt())
        return null
    }

    // ---------- string pool ----------

    private class StringPool(
        private val bytes: ByteArray,
        private val chunkOff: Int,
        @Suppress("unused") private val chunkSize: Int
    ) {
        val stringCount: Int
        val styleCount: Int
        private val utf8: Boolean
        val stringsStart: Int

        init {
            stringCount = u32(bytes, chunkOff + 8).toInt()
            styleCount = u32(bytes, chunkOff + 12).toInt()
            val flags = u32(bytes, chunkOff + 16)
            utf8 = flags and UTF8_FLAG.toLong() != 0L
            stringsStart = u32(bytes, chunkOff + 20).toInt()
        }

        fun stringAt(index: Int): String? {
            if (index < 0 || index >= stringCount) return null
            val rel = u32(bytes, chunkOff + 28 + index * 4)
            val p = chunkOff + stringsStart + rel.toInt()
            if (p < 0 || p >= bytes.size) return null
            return if (utf8) readUtf8String(bytes, p) else readUtf16String(bytes, p)
        }

        fun indexOf(value: String): Int {
            for (i in 0 until stringCount) if (stringAt(i) == value) return i
            return -1
        }

        /** Encodes a string exactly as this pool would store it (incl. terminator). */
        fun encodeString(value: String): ByteArray {
            val out = ByteArrayOutputStream()
            if (utf8) {
                val data = value.toByteArray(Charsets.UTF_8)
                writeUtf8Len(out, value.length)
                writeUtf8Len(out, data.size)
                out.write(data)
                out.write(0)
            } else {
                val units = value.length
                if (units < 0x8000) {
                    out.write(units and 0xFF); out.write((units shr 8) and 0xFF)
                } else {
                    val hi = 0x8000 or (units shr 16)
                    out.write(hi and 0xFF); out.write((hi shr 8) and 0xFF)
                    out.write(units and 0xFF); out.write((units shr 8) and 0xFF)
                }
                for (c in value) {
                    out.write(c.code and 0xFF); out.write((c.code shr 8) and 0xFF)
                }
                out.write(0); out.write(0)
            }
            return out.toByteArray()
        }

        private fun writeUtf8Len(out: ByteArrayOutputStream, v: Int) {
            if (v < 0x80) {
                out.write(v)
            } else {
                out.write(0x80 or (v shr 8))
                out.write(v and 0xFF)
            }
        }
    }

    private fun readUtf8String(bytes: ByteArray, start: Int): String? {
        var p = start
        // Skip the UTF-16 length, then read the byte length.
        var len = bytes[p].toInt() and 0xFF; p++
        if (len and 0x80 != 0) { len = ((len and 0x7F) shl 8) or (bytes[p].toInt() and 0xFF); p++ }
        var byteLen = bytes[p].toInt() and 0xFF; p++
        if (byteLen and 0x80 != 0) { byteLen = ((byteLen and 0x7F) shl 8) or (bytes[p].toInt() and 0xFF); p++ }
        if (p + byteLen > bytes.size) return null
        return String(bytes, p, byteLen, Charsets.UTF_8)
    }

    private fun readUtf16String(bytes: ByteArray, start: Int): String? {
        var p = start
        var len = u16(bytes, p); p += 2
        if (len and 0x8000 != 0) {
            len = ((len and 0x7FFF) shl 16) or u16(bytes, p); p += 2
        }
        if (p + len * 2 > bytes.size) return null
        val chars = CharArray(len)
        for (i in 0 until len) chars[i] = u16(bytes, p + i * 2).toChar()
        return String(chars)
    }

    // ---------- little-endian helpers ----------

    private fun u16(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun u32(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFF) or ((b[off + 1].toLong() and 0xFF) shl 8) or
            ((b[off + 2].toLong() and 0xFF) shl 16) or ((b[off + 3].toLong() and 0xFF) shl 24)

    private fun putU32(b: ByteArray, off: Int, v: Long) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v shr 8) and 0xFF).toByte()
        b[off + 2] = ((v shr 16) and 0xFF).toByte()
        b[off + 3] = ((v shr 24) and 0xFF).toByte()
    }

    private fun putU8(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
    }
}

/**
 * Minimal binary-XML (AXML) patcher for the app label — V1.8.
 *
 * Until now only the shell's in-app title (config.json "appName") carried
 * the user's name; the launcher label stayed whatever the template's
 * manifest said ("Web App"), because nothing ever rewrote it. This patcher
 * points the `android:label` attribute of the `<application>` element —
 * and of any `<activity>` / `<activity-alias>` element that carries a
 * label of its own — at the project's app name:
 *
 *  - Label stored as a literal string: the attribute is repointed at the
 *    (possibly newly appended) pool entry for the app name.
 *  - Label stored as a resource reference (@string/...): the attribute's
 *    typed value is converted in place to TYPE_STRING pointing at that
 *    same pool entry (rawValue is set to the entry too, matching how
 *    aapt2 stores literal labels).
 *
 * The app name is APPENDED to the string pool when it is not already in
 * there (existing indices never change), so names of any length and any
 * script (the pool's own UTF-8 / UTF-16 encoding is followed) work. Any
 * structural surprise (no label attribute anywhere, styled string pool,
 * malformed chunks) makes [patch] return null and the caller keeps the
 * original manifest — a build never breaks over this.
 */
object AxmlLabelPatch {

    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_TYPE = 0x0003
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val UTF8_FLAG = 0x00000100
    private const val TYPE_STRING = 0x03
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private const val NO_INDEX = 0xFFFFFFFFL

    fun patch(manifest: ByteArray, appName: String): ByteArray? {
        if (appName.isBlank()) return null
        return try {
            patchOrNull(manifest, appName)
        } catch (e: Exception) {
            null
        }
    }

    private fun patchOrNull(manifest: ByteArray, appName: String): ByteArray? {
        if (manifest.size < 16) return null
        if (u16(manifest, 0) != RES_XML_TYPE) return null
        val xmlHeaderSize = u16(manifest, 2)

        // ---- locate the string pool (must precede the elements) ----
        var poolOff = -1
        var poolSize = 0
        var off = xmlHeaderSize
        while (off + 8 <= manifest.size) {
            val type = u16(manifest, off)
            val size = u32(manifest, off + 4)
            if (size < 8 || off + size > manifest.size) return null
            if (type == RES_STRING_POOL_TYPE) {
                poolOff = off; poolSize = size.toInt()
                break
            }
            if (type == RES_XML_START_ELEMENT_TYPE) break // elements before pool: bail
            off += size.toInt()
        }
        if (poolOff < 0) return null

        val pool = StringPool(manifest, poolOff, poolSize) ?: return null
        if (pool.styleCount != 0) return null // styled pools: bail out safely

        // ---- walk every start element; collect the label attributes of
        // <application> and of any <activity>/<activity-alias> ----
        val labelAttrs = mutableListOf<Int>()
        var sawManifest = false
        off = poolOff + poolSize
        while (off + 8 <= manifest.size) {
            val type = u16(manifest, off)
            val size = u32(manifest, off + 4)
            if (size < 8 || off + size > manifest.size) return null
            if (type == RES_XML_START_ELEMENT_TYPE) {
                if (off + 36 > manifest.size) return null
                val elemName = pool.stringAt(u32(manifest, off + 20).toInt())
                if (!sawManifest) {
                    if (elemName != "manifest") return null
                    sawManifest = true
                }
                if (elemName == "application" || elemName == "activity" ||
                    elemName == "activity-alias"
                ) {
                    val attrExtOff = off + 16
                    val attrStart = u16(manifest, attrExtOff + 8)
                    val attrSize = u16(manifest, attrExtOff + 10)
                    val attrCount = u16(manifest, attrExtOff + 12)
                    if (attrSize < 20) return null
                    val attrsBase = off + 16 + attrStart
                    for (i in 0 until attrCount) {
                        val aOff = attrsBase + i * attrSize
                        if (aOff + 20 > manifest.size) return null
                        if (pool.stringAt(u32(manifest, aOff + 4).toInt()) != "label") continue
                        val ns = u32(manifest, aOff)
                        if (ns != NO_INDEX && pool.stringAt(ns.toInt()) != ANDROID_NS) continue
                        labelAttrs.add(aOff)
                    }
                }
            }
            off += size.toInt()
        }
        if (!sawManifest) return null
        if (labelAttrs.isEmpty()) return null // nothing to patch: keep original

        // ---- does the app name need a new pool entry? ----
        var appendDelta = 0
        var encNew: ByteArray? = null
        val existing = pool.indexOf(appName)
        val newStringIndex: Int
        if (existing >= 0) {
            newStringIndex = existing
        } else {
            encNew = pool.encodeString(appName)
            val grown = poolSize + 4 + encNew.size
            val aligned = (grown + 3) and 3.inv()
            appendDelta = aligned - poolSize
            newStringIndex = pool.stringCount
        }

        // ---- build the output (same pool-append layout as the version patch) ----
        val out: ByteArray
        if (encNew != null) {
            val enc = encNew
            out = ByteArray(manifest.size + appendDelta)
            // Region 1: everything up to the end of the old offsets array.
            val headEnd = poolOff + 28 + pool.stringCount * 4
            System.arraycopy(manifest, 0, out, 0, headEnd)
            // Region 2: the new offset entry (see AxmlVersionPatch for why
            // the appended string's relative offset is poolSize-stringsStart).
            putU32(out, headEnd, (poolSize - pool.stringsStart).toLong())
            // Region 3: old string data, shifted +4 by the extra offset entry.
            val dataStart = poolOff + pool.stringsStart
            val dataLen = poolSize - pool.stringsStart
            System.arraycopy(manifest, dataStart, out, dataStart + 4, dataLen)
            // Region 4: appended string bytes + zero padding to 4-align.
            val appendPos = poolOff + poolSize + 4
            System.arraycopy(enc, 0, out, appendPos, enc.size)
            // Region 5: the rest of the file, shifted by the total delta.
            val restStart = poolOff + poolSize
            System.arraycopy(manifest, restStart, out, restStart + appendDelta, manifest.size - restStart)
            // Pool header updates.
            putU32(out, poolOff + 4, (poolSize + appendDelta).toLong())       // chunk size
            putU32(out, poolOff + 8, (pool.stringCount + 1).toLong())         // stringCount
            putU32(out, poolOff + 20, (pool.stringsStart + 4).toLong())       // stringsStart
            // Whole-file (XML chunk) size.
            putU32(out, 4, u32(out, 4) + appendDelta)
        } else {
            out = manifest.copyOf()
        }

        val shift = appendDelta // attributes live after the pool chunk

        // ---- repoint every collected label attribute at the app name ----
        for (aOff in labelAttrs) {
            val a = aOff + shift
            putU32(out, a + 8, newStringIndex.toLong())  // rawValue
            putU8(out, a + 15, TYPE_STRING)              // typed dataType
            putU32(out, a + 16, newStringIndex.toLong()) // typed data
        }

        // ---- self-check: re-parse and confirm every label stuck ----
        val check = StringPool(out, poolOff, u32(out, poolOff + 4).toInt()) ?: return null
        if (check.stringAt(newStringIndex) != appName) return null
        for (aOff in labelAttrs) {
            if (attributeString(out, check, aOff + shift) != appName) return null
        }
        return out
    }

    /** Resolves an attribute's string value (rawValue first, then typed string). */
    private fun attributeString(bytes: ByteArray, pool: StringPool, attrOff: Int): String? {
        val raw = u32(bytes, attrOff + 8)
        if (raw != NO_INDEX) return pool.stringAt(raw.toInt())
        val dataType = bytes[attrOff + 15].toInt() and 0xFF
        if (dataType == TYPE_STRING) return pool.stringAt(u32(bytes, attrOff + 16).toInt())
        return null
    }

    // ---------- string pool (same reader/encoder as AxmlVersionPatch) ----------

    private class StringPool(
        private val bytes: ByteArray,
        private val chunkOff: Int,
        @Suppress("unused") private val chunkSize: Int
    ) {
        val stringCount: Int
        val styleCount: Int
        private val utf8: Boolean
        val stringsStart: Int

        init {
            stringCount = u32(bytes, chunkOff + 8).toInt()
            styleCount = u32(bytes, chunkOff + 12).toInt()
            val flags = u32(bytes, chunkOff + 16)
            utf8 = flags and UTF8_FLAG.toLong() != 0L
            stringsStart = u32(bytes, chunkOff + 20).toInt()
        }

        fun stringAt(index: Int): String? {
            if (index < 0 || index >= stringCount) return null
            val rel = u32(bytes, chunkOff + 28 + index * 4)
            val p = chunkOff + stringsStart + rel.toInt()
            if (p < 0 || p >= bytes.size) return null
            return if (utf8) readUtf8String(bytes, p) else readUtf16String(bytes, p)
        }

        fun indexOf(value: String): Int {
            for (i in 0 until stringCount) if (stringAt(i) == value) return i
            return -1
        }

        /** Encodes a string exactly as this pool would store it (incl. terminator). */
        fun encodeString(value: String): ByteArray {
            val out = ByteArrayOutputStream()
            if (utf8) {
                val data = value.toByteArray(Charsets.UTF_8)
                writeUtf8Len(out, value.length)
                writeUtf8Len(out, data.size)
                out.write(data)
                out.write(0)
            } else {
                val units = value.length
                if (units < 0x8000) {
                    out.write(units and 0xFF); out.write((units shr 8) and 0xFF)
                } else {
                    val hi = 0x8000 or (units shr 16)
                    out.write(hi and 0xFF); out.write((hi shr 8) and 0xFF)
                    out.write(units and 0xFF); out.write((units shr 8) and 0xFF)
                }
                for (c in value) {
                    out.write(c.code and 0xFF); out.write((c.code shr 8) and 0xFF)
                }
                out.write(0); out.write(0)
            }
            return out.toByteArray()
        }

        private fun writeUtf8Len(out: ByteArrayOutputStream, v: Int) {
            if (v < 0x80) {
                out.write(v)
            } else {
                out.write(0x80 or (v shr 8))
                out.write(v and 0xFF)
            }
        }
    }

    private fun readUtf8String(bytes: ByteArray, start: Int): String? {
        var p = start
        // Skip the UTF-16 length, then read the byte length.
        var len = bytes[p].toInt() and 0xFF; p++
        if (len and 0x80 != 0) { len = ((len and 0x7F) shl 8) or (bytes[p].toInt() and 0xFF); p++ }
        var byteLen = bytes[p].toInt() and 0xFF; p++
        if (byteLen and 0x80 != 0) { byteLen = ((byteLen and 0x7F) shl 8) or (bytes[p].toInt() and 0xFF); p++ }
        if (p + byteLen > bytes.size) return null
        return String(bytes, p, byteLen, Charsets.UTF_8)
    }

    private fun readUtf16String(bytes: ByteArray, start: Int): String? {
        var p = start
        var len = u16(bytes, p); p += 2
        if (len and 0x8000 != 0) {
            len = ((len and 0x7FFF) shl 16) or u16(bytes, p); p += 2
        }
        if (p + len * 2 > bytes.size) return null
        val chars = CharArray(len)
        for (i in 0 until len) chars[i] = u16(bytes, p + i * 2).toChar()
        return String(chars)
    }

    // ---------- little-endian helpers ----------

    private fun u16(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun u32(b: ByteArray, off: Int): Long =
        (b[off].toLong() and 0xFF) or ((b[off + 1].toLong() and 0xFF) shl 8) or
            ((b[off + 2].toLong() and 0xFF) shl 16) or ((b[off + 3].toLong() and 0xFF) shl 24)

    private fun putU32(b: ByteArray, off: Int, v: Long) {
        b[off] = (v and 0xFF).toByte()
        b[off + 1] = ((v shr 8) and 0xFF).toByte()
        b[off + 2] = ((v shr 16) and 0xFF).toByte()
        b[off + 3] = ((v shr 24) and 0xFF).toByte()
    }

    private fun putU8(b: ByteArray, off: Int, v: Int) {
        b[off] = (v and 0xFF).toByte()
    }
}
