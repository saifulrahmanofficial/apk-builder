package com.apkbuilder.app

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * V1.6 in-app console log.
 *
 * Key screens append one timestamped line per important event (activity
 * opened, card tapped, editor stage reached, build started/finished,
 * crash recorded) to `filesDir/app_log.txt`, capped at ~64 KB. The user
 * can open the log from the home screen ([ConsoleActivity]), read exactly
 * what happened step by step, and screenshot or copy it for us — instead
 * of a tap vanishing into a black flash with no evidence.
 *
 * Every file operation is wrapped in try/catch: logging must NEVER crash
 * the app it is trying to diagnose. An in-memory copy is kept as well, so
 * [read] still returns this session's lines even if the file is lost.
 */
object AppLog {

    private const val FILE_NAME = "app_log.txt"
    private const val MAX_BYTES = 64 * 1024
    private const val TRIM_TO_BYTES = 48 * 1024

    private val memory = StringBuilder()

    /** Appends one line: `HH:mm:ss.SSS [TAG] message`. Never throws. */
    @Synchronized
    fun log(context: Context, tag: String, message: String) {
        try {
            val stamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            val line = "$stamp [$tag] $message\n"
            memory.append(line)
            val file = File(context.filesDir, FILE_NAME)
            FileOutputStream(file, true).use { out ->
                out.write(line.toByteArray(Charsets.UTF_8))
            }
            if (file.length() > MAX_BYTES) trimHead(file)
        } catch (e: Exception) {
            // Diagnosis must never become the disease.
        }
    }

    /** The full stored log, or "(empty)" when nothing has been logged. */
    fun read(context: Context): String {
        try {
            val file = File(context.filesDir, FILE_NAME)
            if (file.exists()) {
                val text = file.readText()
                if (text.isNotBlank()) return text
            }
        } catch (e: Exception) {
            // Fall through to the in-memory copy.
        }
        val mem = synchronized(memory) { memory.toString() }
        return mem.ifBlank { "(empty)" }
    }

    /** Deletes the stored log and clears the in-memory copy. */
    @Synchronized
    fun clear(context: Context) {
        try {
            memory.setLength(0)
            File(context.filesDir, FILE_NAME).delete()
        } catch (e: Exception) {
            // Harmless if it fails — worst case the old log stays.
        }
    }

    /** Drops the oldest lines so the file stays near [TRIM_TO_BYTES]. */
    private fun trimHead(file: File) {
        try {
            val text = file.readText()
            if (text.length <= TRIM_TO_BYTES) return
            var tail = text.substring(text.length - TRIM_TO_BYTES)
            val firstNewline = tail.indexOf('\n')
            if (firstNewline in 0 until tail.length - 1) {
                tail = tail.substring(firstNewline + 1)
            }
            file.writeText(tail)
            synchronized(memory) {
                memory.setLength(0)
                memory.append(tail)
            }
        } catch (e: Exception) {
            // Trimming is best-effort only.
        }
    }
}
