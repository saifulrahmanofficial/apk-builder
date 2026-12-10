package com.apkbuilder.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * V1.6 console screen: shows the [AppLog] event log in a scrollable
 * monospace view so the user can see exactly what happened when he
 * tapped through the app — and screenshot or copy the log for us when
 * something goes wrong. Refresh reloads from disk, Copy puts the whole
 * log on the clipboard, Clear wipes it.
 */
class ConsoleActivity : Activity() {

    private lateinit var scrollView: ScrollView
    private lateinit var logView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.lightStatusBar(this)
        AppLog.log(this, "CONSOLE", "opened")

        val root = Ui.root(this)
        root.addView(
            Ui.topBar(this, "Console • কনসোল লগ", "অ্যাপের ভিতরে যা যা ঘটল — ধাপে ধাপে") { finish() }
        )

        scrollView = ScrollView(this)
        val scrollLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        )
        scrollLp.topMargin = Ui.dp(this, 12)
        scrollView.layoutParams = scrollLp
        scrollView.background = Ui.rounded(Ui.INSET, Ui.CONTROL_RADIUS, Ui.BORDER)
        logView = TextView(this)
        logView.typeface = android.graphics.Typeface.MONOSPACE
        logView.textSize = 12f
        logView.setTextColor(Ui.TEXT)
        logView.setTextIsSelectable(true)
        val pad = Ui.dp(this, 12)
        logView.setPadding(pad, pad, pad, pad)
        scrollView.addView(logView)
        root.addView(scrollView)

        root.addView(Ui.secondaryButton(this, "Refresh • রিফ্রেশ", R.drawable.ic_eye) {
            refresh()
        })
        root.addView(Ui.ghostButton(this, "Copy • কপি", R.drawable.ic_file) {
            copyLog()
        })
        root.addView(Ui.ghostButton(this, "Clear • মুছুন", R.drawable.ic_delete) {
            AppLog.clear(this)
            refresh()
            Toast.makeText(this, "Log cleared", Toast.LENGTH_SHORT).show()
        })

        setContentView(root)
        refresh()
    }

    /** Reloads the log text and scrolls to the newest line at the bottom. */
    private fun refresh() {
        logView.text = AppLog.read(this)
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun copyLog() {
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(
                ClipData.newPlainText("APK Builder console log", AppLog.read(this))
            )
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Copy failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
