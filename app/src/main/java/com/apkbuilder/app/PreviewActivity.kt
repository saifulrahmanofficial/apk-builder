package com.apkbuilder.app

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import java.io.File

/** Shows the combined document exactly as the generated app will render it. */
class PreviewActivity : Activity() {

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.lightStatusBar(this)
        title = "Preview • প্রিভিউ"

        val root = Ui.root(this)
        root.setPadding(0, 0, 0, 0)

        // Slim modern top bar with the brand mark; the WebView below renders the document untouched.
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = android.view.Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(Ui.SURFACE)
        bar.elevation = Ui.dp(this, 6).toFloat()
        val barPadH = Ui.dp(this, 16)
        bar.setPadding(barPadH, Ui.dp(this, 10), barPadH, Ui.dp(this, 10))
        bar.addView(Ui.logoImage(this, 36))
        val barTexts = LinearLayout(this)
        barTexts.orientation = LinearLayout.VERTICAL
        val barTextsLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        barTextsLp.leftMargin = Ui.dp(this, 12)
        barTexts.layoutParams = barTextsLp
        barTexts.addView(Ui.title(this, "👁️  Live Preview", 18f))
        barTexts.addView(Ui.subtitle(this, "লাইভ প্রিভিউ — তৈরি অ্যাপে ঠিক এমনই দেখাবে", 12.5f))
        bar.addView(barTexts)
        root.addView(bar)

        val webView = WebView(this)
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
        }
        webView.webViewClient = WebViewClient()
        webView.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        )
        root.addView(webView)
        setContentView(root)

        val file = File(cacheDir, "preview.html")
        if (file.exists()) {
            webView.loadUrl("file://" + file.absolutePath)
        } else {
            webView.loadData("<h2>No preview available</h2>", "text/html", "UTF-8")
        }
    }
}
