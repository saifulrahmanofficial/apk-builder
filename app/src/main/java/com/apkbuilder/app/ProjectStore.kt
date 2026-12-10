package com.apkbuilder.app

import android.content.Context
import org.json.JSONObject
import java.io.File

data class Project(
    var id: String,
    var name: String,
    var appName: String,
    var html: String,
    var css: String,
    var js: String,
    var fullscreen: Boolean,
    var updatedAt: Long,
    /** V1.2: true = the code is one complete single-file HTML document pasted
     *  into the single-file field (html holds it; css/js are not applied). */
    var singleFile: Boolean = false,
    /** V1.4: which editor mode this project uses — "single" (one full HTML
     *  file), "tabs" (separate HTML/CSS/JS) or "zip" (imported project ZIP).
     *  Kept in sync with [singleFile] (singleFile == (mode == "single")). */
    var mode: String = if (singleFile) "single" else "tabs",
    /** V1.4: version of the BUILT app, written into config.json at build time
     *  and patched into the built APK's manifest (see ApkBuilder). */
    var versionName: String = "1.0",
    var versionCode: Int = 1
)

object ProjectStore {

    private fun dir(context: Context): File {
        val d = File(context.filesDir, "projects")
        if (!d.exists()) d.mkdirs()
        return d
    }

    private fun fileFor(context: Context, id: String) = File(dir(context), "$id.json")

    fun list(context: Context): List<Project> {
        val files = dir(context).listFiles { f -> f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { runCatching { read(it) }.getOrNull() }
            .sortedByDescending { it.updatedAt }
    }

    fun load(context: Context, id: String): Project? {
        val f = fileFor(context, id)
        if (!f.exists()) return null
        return runCatching { read(f) }.getOrNull()
    }

    private fun read(f: File): Project {
        val o = JSONObject(f.readText())
        // V1.4 mode migration: projects saved before V1.4 have no "mode" key,
        // so derive it from the older singleFile flag (true -> "single").
        val legacySingle = o.optBoolean("singleFile", false)
        val savedMode = o.optString("mode", "")
        val mode = when (savedMode) {
            "single", "tabs", "zip" -> savedMode
            else -> if (legacySingle) "single" else "tabs"
        }
        return Project(
            id = o.getString("id"),
            name = o.optString("name", "Untitled"),
            appName = o.optString("appName", "My App"),
            html = o.optString("html", ""),
            css = o.optString("css", ""),
            js = o.optString("js", ""),
            fullscreen = o.optBoolean("fullscreen", false),
            updatedAt = o.optLong("updatedAt", 0L),
            singleFile = mode == "single",
            mode = mode,
            // Older projects have no version keys — defaults 1.0 / 1.
            versionName = o.optString("versionName", "1.0").ifBlank { "1.0" },
            versionCode = o.optInt("versionCode", 1).coerceAtLeast(1)
        )
    }

    fun save(context: Context, project: Project) {
        project.updatedAt = System.currentTimeMillis()
        val o = JSONObject()
        o.put("id", project.id)
        o.put("name", project.name)
        o.put("appName", project.appName)
        o.put("html", project.html)
        o.put("css", project.css)
        o.put("js", project.js)
        o.put("fullscreen", project.fullscreen)
        // Keep the legacy flag in sync with the V1.4 mode field.
        o.put("singleFile", project.mode == "single")
        o.put("mode", project.mode)
        o.put("versionName", project.versionName.ifBlank { "1.0" })
        o.put("versionCode", project.versionCode.coerceAtLeast(1))
        o.put("updatedAt", project.updatedAt)
        fileFor(context, project.id).writeText(o.toString())
    }

    fun delete(context: Context, id: String) {
        fileFor(context, id).delete()
        iconFile(context, id).delete()
    }

    /** V1.4: the project's custom built-app logo (PNG), if the user set one. */
    fun iconFile(context: Context, id: String) = File(dir(context), "${id}_icon.png")

    fun newId(): String = System.currentTimeMillis().toString(36) + (0..9999).random().toString(36)
}

/** Combines the HTML / CSS / JS fields into the single document the shell loads. */
object DocCombiner {

    fun combine(html: String, css: String, js: String): String {
        val doc = html.trim()
        val lower = doc.lowercase()
        val isFullDocument = lower.contains("<html") && lower.contains("</html>")
        if (!isFullDocument) {
            return buildString {
                append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n")
                append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                if (css.isNotBlank()) {
                    append("<style>\n").append(css).append("\n</style>\n")
                }
                append("</head>\n<body>\n")
                append(doc)
                append("\n")
                if (js.isNotBlank()) {
                    append("<script>\n").append(js).append("\n</script>\n")
                }
                append("</body>\n</html>")
            }
        }
        var result = doc
        if (css.isNotBlank()) {
            val styleBlock = "<style>\n$css\n</style>\n"
            val idx = result.lowercase().indexOf("</head>")
            result = if (idx >= 0) {
                result.substring(0, idx) + styleBlock + result.substring(idx)
            } else {
                styleBlock + result
            }
        }
        if (js.isNotBlank()) {
            val scriptBlock = "<script>\n$js\n</script>\n"
            val idx = result.lowercase().indexOf("</body>")
            result = if (idx >= 0) {
                result.substring(0, idx) + scriptBlock + result.substring(idx)
            } else {
                val endIdx = result.lowercase().lastIndexOf("</html>")
                if (endIdx >= 0) result.substring(0, endIdx) + scriptBlock + result.substring(endIdx)
                else result + scriptBlock
            }
        }
        return result
    }
}
