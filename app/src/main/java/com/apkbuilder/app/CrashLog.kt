package com.apkbuilder.app

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * V1.6 self-diagnosis: a last-resort crash recorder.
 *
 * [install] (called once from [BuilderApp.onCreate]) installs a default
 * uncaught-exception handler that appends the full stack trace of any
 * fatal crash to `filesDir/crash_log.txt` — newest first, capped at
 * ~8 KB — and then delegates to the previous handler, so the process
 * still dies exactly the way Android expects. On the next launch,
 * [MainActivity] reads the stored trace with [read] and shows it in a
 * dialog, so the user can screenshot the exact error for us instead of
 * the app silently flashing back to the home screen.
 */
object CrashLog {

    private const val FILE_NAME = "crash_log.txt"
    private const val MAX_CHARS = 8 * 1024

    @Volatile
    private var installed = false

    /** Installs the recording handler. Safe to call more than once. */
    fun install() {
        if (installed) return
        installed = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeTrace(thread, throwable)
            } catch (ignored: Exception) {
                // Recording must never make a crash worse.
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    /** The stored crash trace (newest first), or null if there is none. */
    fun read(context: Context): String? {
        return try {
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists()) return null
            file.readText().ifBlank { null }
        } catch (e: Exception) {
            null
        }
    }

    /** Deletes the stored trace (the dialog's "Clear" button). */
    fun clear(context: Context) {
        try {
            File(context.filesDir, FILE_NAME).delete()
        } catch (e: Exception) {
            // Nothing else to do — a stuck log file is harmless.
        }
    }

    private fun writeTrace(thread: Thread, throwable: Throwable) {
        val app = BuilderApp.instance ?: return
        val version = try {
            @Suppress("DEPRECATION")
            app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val entry = "==== $stamp • APK Builder $version • thread=${thread.name} ====\n" +
            sw.toString() + "\n"
        val file = File(app.filesDir, FILE_NAME)
        val old = if (file.exists()) file.readText() else ""
        file.writeText((entry + old).take(MAX_CHARS))
        // Mirror the crash into the in-app console log as well, so it
        // shows up in ConsoleActivity alongside the events before it.
        try {
            AppLog.log(app, "CRASH", "${throwable.javaClass.name}: ${throwable.message}")
        } catch (ignored: Exception) {
            // Best effort only — we are already inside a fatal crash.
        }
    }
}
