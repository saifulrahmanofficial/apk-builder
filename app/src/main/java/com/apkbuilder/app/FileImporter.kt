package com.apkbuilder.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * File import helpers for the editor (V1.1).
 *
 * Everything runs through the system document picker (ACTION_OPEN_DOCUMENT),
 * so no storage permission is needed. ZIP extraction uses only
 * [java.util.zip] from the JDK — no extra dependencies.
 */
object FileImporter {

    /** Max size accepted for one imported text file / one ZIP entry (5 MB). */
    private const val MAX_BYTES = 5 * 1024 * 1024

    /** Human-readable file name for a picked document Uri. */
    fun displayName(context: Context, uri: Uri): String {
        var name: String? = null
        try {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) name = cursor.getString(idx)
                    }
                }
        } catch (e: Exception) {
            // Fall through to the path segment below.
        }
        return name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    }

    /** Reads a picked text file (HTML / CSS / JS) as UTF-8 text. */
    fun readText(context: Context, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not open the selected file.")
        if (bytes.size > MAX_BYTES) {
            throw IllegalStateException("File is too large (max 5 MB).")
        }
        return bytes.toString(Charsets.UTF_8)
    }

    /** Reads a picked file as raw bytes (used for ZIP import). */
    fun readBytes(context: Context, uri: Uri): ByteArray {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not open the selected file.")
        // A project ZIP may legitimately be a bit bigger than a single text file.
        if (bytes.size > MAX_BYTES * 4) {
            throw IllegalStateException("ZIP is too large (max 20 MB).")
        }
        return bytes
    }
}

/** Result of extracting a project ZIP: whichever parts were found inside. */
data class ZipImportResult(
    val html: String?,
    val css: String?,
    val js: String?,
    val htmlName: String?,
    val cssNames: List<String>,
    val jsNames: List<String>
) {
    val foundAnything: Boolean
        get() = html != null || css != null || js != null

    /** Short English summary of what was found, e.g. "index.html + style.css + app.js". */
    fun summary(): String {
        val parts = mutableListOf<String>()
        if (htmlName != null) parts.add(htmlName)
        parts.addAll(cssNames)
        parts.addAll(jsNames)
        return parts.joinToString(" + ")
    }
}

object ZipImporter {

    private const val MAX_ENTRY_BYTES = 5 * 1024 * 1024

    /**
     * Extracts web files from a project ZIP.
     *
     * HTML: prefers `index.html` (shallowest path wins), otherwise the first
     * .html/.htm file. CSS/JS: a single file is used as-is; several files are
     * concatenated in name order with a comment header per file. Files may sit
     * at the ZIP root or inside sub-folders (e.g. `www/`, `css/`, `js/`).
     */
    fun extract(input: InputStream): ZipImportResult {
        val htmlFiles = mutableListOf<Pair<String, String>>()
        val cssFiles = mutableListOf<Pair<String, String>>()
        val jsFiles = mutableListOf<Pair<String, String>>()

        ZipInputStream(input.buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val rawName = entry.name.replace('\\', '/')
                    val base = rawName.substringAfterLast('/').lowercase()
                    val lower = rawName.lowercase()
                    val isMacJunk = lower.startsWith("__macosx/") || base.startsWith("._")
                    if (!isMacJunk) {
                        when {
                            base.endsWith(".html") || base.endsWith(".htm") ->
                                readEntry(zis)?.let { htmlFiles.add(rawName to it) }
                            base.endsWith(".css") ->
                                readEntry(zis)?.let { cssFiles.add(rawName to it) }
                            base.endsWith(".js") ->
                                readEntry(zis)?.let { jsFiles.add(rawName to it) }
                            else -> Unit // images/fonts/etc. are not imported in V1.1
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val htmlPick = pickHtml(htmlFiles)
        return ZipImportResult(
            html = htmlPick?.second,
            css = combineParts(cssFiles),
            js = combineParts(jsFiles),
            htmlName = htmlPick?.first?.substringAfterLast('/'),
            cssNames = cssFiles.map { it.first.substringAfterLast('/') },
            jsNames = jsFiles.map { it.first.substringAfterLast('/') }
        )
    }

    /** Reads the current ZIP entry fully; returns null when it is oversized. */
    private fun readEntry(zis: ZipInputStream): String? {
        val bytes = zis.readBytes()
        if (bytes.size > MAX_ENTRY_BYTES) return null
        return bytes.toString(Charsets.UTF_8)
    }

    private fun pickHtml(files: List<Pair<String, String>>): Pair<String, String>? {
        if (files.isEmpty()) return null
        val indexFiles = files.filter {
            val base = it.first.substringAfterLast('/').lowercase()
            base == "index.html" || base == "index.htm"
        }
        val pool = if (indexFiles.isNotEmpty()) indexFiles else files
        // Shallowest path wins, then name order for determinism.
        return pool.sortedWith(compareBy({ it.first.count { ch -> ch == '/' } }, { it.first })).first()
    }

    private fun combineParts(files: List<Pair<String, String>>): String? {
        if (files.isEmpty()) return null
        if (files.size == 1) return files[0].second
        val sorted = files.sortedBy { it.first }
        return sorted.joinToString("\n\n") { (name, text) ->
            "/* ---- ${name.substringAfterLast('/')} ---- */\n$text"
        }
    }
}
