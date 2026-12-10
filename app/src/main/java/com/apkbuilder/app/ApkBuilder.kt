package com.apkbuilder.app

import android.content.ContentValues
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.android.apksig.ApkSigner
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipInputStream

/**
 * Template-inject-sign APK builder.
 *
 * Takes the shell app APK bundled as assets/template.apk, rewrites the zip
 * replacing assets/www/index.html and assets/config.json, strips the old
 * signature, and signs the result on-device with apksig using the shared
 * builder key bundled as assets/builder_key.p12. No Gradle, no internet.
 *
 * Honest limits: every generated app keeps the shell's package name
 * (com.apkbuilder.shell) and all generated apps share the one builder
 * signing key. V1.4: a project can set its own launcher icon (the template's
 * mipmap PNGs are replaced with PNGs generated from the user's logo) and its
 * own versionName/versionCode (patched into the binary manifest; the patch
 * is fail-safe — any structural surprise leaves the manifest untouched).
 * V1.8: the manifest's launcher label is patched to the project's app name
 * the same fail-safe way, so built apps no longer install as "Web App".
 */
object ApkBuilder {

    private const val KEYSTORE_ASSET = "builder_key.p12"
    private const val KEYSTORE_PASSWORD = "apkbuilder-v1"
    private const val KEY_ALIAS = "apkbuilder"
    private const val TEMPLATE_ASSET = "template.apk"

    data class BuildResult(val file: File, val downloadsUri: Uri?)

    fun sanitizeFileName(name: String): String {
        val cleaned = name.trim().replace(Regex("[^A-Za-z0-9 _-]"), "").trim()
        return if (cleaned.isEmpty()) "MyApp" else cleaned
    }

    fun build(context: Context, project: Project, document: String): BuildResult {
        // 1) Copy the template out of assets.
        val templateFile = File(context.cacheDir, "template.apk")
        context.assets.open(TEMPLATE_ASSET).use { input ->
            FileOutputStream(templateFile).use { output -> input.copyTo(output) }
        }
        if (templateFile.length() < 1000) {
            throw IllegalStateException("Template APK is missing or invalid in this builder build.")
        }

        // 2) Read all template entries.
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(templateFile.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    entries[entry.name] = zip.readBytes()
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (!entries.containsKey("AndroidManifest.xml")) {
            throw IllegalStateException("Template APK is invalid (no AndroidManifest.xml).")
        }

        // 3) Inject the user's document + settings.
        entries["assets/www/index.html"] = document.toByteArray(Charsets.UTF_8)
        val config = JSONObject()
        config.put("appName", project.appName)
        config.put("fullscreen", project.fullscreen)
        config.put("darkTheme", false)
        config.put("versionName", project.versionName.ifBlank { "1.0" })
        config.put("versionCode", project.versionCode.coerceAtLeast(1))
        entries["assets/config.json"] = config.toString().toByteArray(Charsets.UTF_8)

        // 3b) V1.4 custom logo: replace the template's launcher-icon PNGs
        // with PNGs generated from the user's logo. No custom logo (or any
        // failure decoding it) leaves the template icons exactly as before.
        try {
            val iconFile = ProjectStore.iconFile(context, project.id)
            if (iconFile.exists()) {
                val logo = BitmapFactory.decodeFile(iconFile.absolutePath)
                if (logo != null) {
                    IconPatch.replaceIcons(entries, IconFactory.generateIcons(logo))
                }
            }
        } catch (e: Exception) {
            // Keep the default icon — never fail a build over the logo.
        }

        // 3c) V1.4 version: patch versionCode/versionName into the binary
        // manifest when the project asks for non-default values. The patcher
        // returns null on anything unexpected, keeping the original.
        if (project.versionCode != 1 || project.versionName != "1.0") {
            try {
                val manifest = entries["AndroidManifest.xml"]
                if (manifest != null) {
                    val patched = AxmlVersionPatch.patch(
                        manifest,
                        project.versionCode.coerceAtLeast(1),
                        project.versionName.ifBlank { "1.0" }
                    )
                    if (patched != null) entries["AndroidManifest.xml"] = patched
                }
            } catch (e: Exception) {
                // Keep the template's version — never fail a build over this.
            }
        }

        // 3d) V1.8 label: ALWAYS patch the manifest's android:label (on
        // <application> and on any launcher <activity> that carries one)
        // to the project's app name, so the installed app shows the user's
        // name in the launcher — not the template's "Web App". Runs after
        // the version patch so it patches the freshest manifest bytes.
        // Fail-safe exactly like the version patch: null keeps the current
        // manifest, and any exception is swallowed.
        val appName = project.appName.trim()
        if (appName.isNotBlank()) {
            try {
                val manifest = entries["AndroidManifest.xml"]
                if (manifest != null) {
                    val patched = AxmlLabelPatch.patch(manifest, appName)
                    if (patched != null) entries["AndroidManifest.xml"] = patched
                }
            } catch (e: Exception) {
                // Keep the template's label — never fail a build over this.
            }
        }

        // 4) Rewrite the zip without the old signature.
        val unsignedFile = File(context.cacheDir, "unsigned.apk")
        ZipRewriter.write(unsignedFile, entries)

        // 5) Sign on-device.
        val buildDir = File(context.cacheDir, "builds")
        if (!buildDir.exists()) buildDir.mkdirs()
        val signedFile = File(buildDir, sanitizeFileName(project.appName) + ".apk")
        if (signedFile.exists()) signedFile.delete()
        sign(context, unsignedFile, signedFile)

        // 6) Copy into Downloads/APKBuilder so the user can find it.
        val uri = saveToDownloads(context, signedFile)
        return BuildResult(signedFile, uri)
    }

    private fun sign(context: Context, input: File, output: File) {
        val keyStore = KeyStore.getInstance("PKCS12")
        context.assets.open(KEYSTORE_ASSET).use { stream ->
            keyStore.load(stream, KEYSTORE_PASSWORD.toCharArray())
        }
        val privateKey = keyStore.getKey(KEY_ALIAS, KEYSTORE_PASSWORD.toCharArray()) as PrivateKey
        val certs = keyStore.getCertificateChain(KEY_ALIAS).map { it as X509Certificate }
        val signerConfig = ApkSigner.SignerConfig.Builder(KEY_ALIAS, privateKey, certs).build()
        val signer = ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(input)
            .setOutputApk(output)
            .setMinSdkVersion(24)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setV4SigningEnabled(false)
            .setAlignmentPreserved(true)
            .setCreatedBy("APK Builder")
            .build()
        signer.sign()
    }

    private fun saveToDownloads(context: Context, file: File): Uri? {
        val fileName = file.name
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/APKBuilder")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        file.inputStream().use { it.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri
                } else null
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "APKBuilder"
                )
                if (!dir.exists()) dir.mkdirs()
                val dest = File(dir, fileName)
                file.copyTo(dest, overwrite = true)
                Uri.fromFile(dest)
            }
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * Minimal zip writer that tracks the running offset so resources.arsc can be
 * written STORED with its data 4-byte aligned (required by Android), and old
 * META-INF signature entries are dropped.
 */
object ZipRewriter {

    private class CentralEntry(
        val name: String,
        val method: Int,
        val crc: Long,
        val compressedSize: Long,
        val size: Long,
        val localOffset: Long
    )

    fun write(outFile: File, entries: Map<String, ByteArray>) {
        val filtered = entries.filterKeys { name ->
            val upper = name.uppercase()
            !(upper.startsWith("META-INF/") && (
                upper.endsWith(".SF") || upper.endsWith(".RSA") ||
                    upper.endsWith(".DSA") || upper.endsWith(".EC") ||
                    upper.endsWith("MANIFEST.MF")
                ))
        }

        val out = ByteArrayOutputStream()
        val central = mutableListOf<CentralEntry>()
        var offset = 0L

        for ((name, data) in filtered) {
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val stored = name == "resources.arsc"
            val method = if (stored) 0 else 8
            val compressed = if (stored) data else deflate(data)
            val crc = CRC32().apply { update(data) }.value

            var extra = ByteArray(0)
            if (stored) {
                val base = offset + 30 + nameBytes.size
                val pad = ((4 - (base % 4)) % 4).toInt()
                extra = ByteArray(pad)
            }

            val localOffset = offset
            // Local file header
            writeInt(out, 0x04034b50)
            writeShort(out, 20) // version needed
            writeShort(out, 0x0800) // UTF-8 flag
            writeShort(out, method)
            writeShort(out, 0) // mod time
            writeShort(out, 0x5821) // mod date: 2024-01-01
            writeInt(out, crc.toInt())
            writeInt(out, compressed.size)
            writeInt(out, data.size)
            writeShort(out, nameBytes.size)
            writeShort(out, extra.size)
            out.write(nameBytes)
            out.write(extra)
            out.write(compressed)
            offset += 30L + nameBytes.size + extra.size + compressed.size

            central.add(
                CentralEntry(name, method, crc, compressed.size.toLong(), data.size.toLong(), localOffset)
            )
        }

        val cdStart = offset
        for (entry in central) {
            val nameBytes = entry.name.toByteArray(Charsets.UTF_8)
            writeInt(out, 0x02014b50)
            writeShort(out, 20) // version made by
            writeShort(out, 20) // version needed
            writeShort(out, 0x0800)
            writeShort(out, entry.method)
            writeShort(out, 0)
            writeShort(out, 0x5821)
            writeInt(out, entry.crc.toInt())
            writeInt(out, entry.compressedSize.toInt())
            writeInt(out, entry.size.toInt())
            writeShort(out, nameBytes.size)
            writeShort(out, 0) // extra
            writeShort(out, 0) // comment
            writeShort(out, 0) // disk
            writeShort(out, 0) // internal attrs
            writeInt(out, 0) // external attrs
            writeInt(out, entry.localOffset.toInt())
            out.write(nameBytes)
            offset += 46L + nameBytes.size
        }
        val cdSize = offset - cdStart

        writeInt(out, 0x06054b50)
        writeShort(out, 0)
        writeShort(out, 0)
        writeShort(out, central.size)
        writeShort(out, central.size)
        writeInt(out, cdSize.toInt())
        writeInt(out, cdStart.toInt())
        writeShort(out, 0)

        FileOutputStream(outFile).use { it.write(out.toByteArray()) }
    }

    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(data)
        deflater.finish()
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (!deflater.finished()) {
            val count = deflater.deflate(chunk)
            buffer.write(chunk, 0, count)
        }
        deflater.end()
        return buffer.toByteArray()
    }

    private fun writeShort(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }

    private fun writeInt(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
        out.write((value shr 16) and 0xFF)
        out.write((value shr 24) and 0xFF)
    }
}
