package com.apkbuilder.app

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.Gravity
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
        AppLog.log(this, "PREVIEW", "opened")
        title = "Preview • প্রিভিউ"

        val root = Ui.root(this)
        root.setPadding(0, 0, 0, 0)

        // Clean white top bar: circular back button, eye vector icon + title.
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(Ui.SURFACE)
        bar.elevation = Ui.dp(this, 4).toFloat()
        val barPadH = Ui.dp(this, 14)
        bar.setPadding(barPadH, Ui.dp(this, 10), barPadH, Ui.dp(this, 10))

        val back = android.widget.ImageView(this)
        val bd = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_arrow_back)?.mutate()
        bd?.setTint(Ui.TEXT)
        back.setImageDrawable(bd)
        back.background = Ui.circle(Ui.INSET)
        val bs = Ui.dp(this, 40)
        back.layoutParams = LinearLayout.LayoutParams(bs, bs)
        val bpad = Ui.dp(this, 9)
        back.setPadding(bpad, bpad, bpad, bpad)
        back.isClickable = true
        back.setOnClickListener { finish() }
        bar.addView(back)

        val barIconLpOwner = LinearLayout(this)
        barIconLpOwner.orientation = LinearLayout.HORIZONTAL
        barIconLpOwner.gravity = Gravity.CENTER_VERTICAL
        val iconLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        iconLp.leftMargin = Ui.dp(this, 12)
        barIconLpOwner.layoutParams = iconLp
        barIconLpOwner.addView(Ui.icon(this, R.drawable.ic_eye, Ui.ACCENT, 22))
        bar.addView(barIconLpOwner)

        val barTexts = LinearLayout(this)
        barTexts.orientation = LinearLayout.VERTICAL
        val barTextsLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        barTextsLp.leftMargin = Ui.dp(this, 10)
        barTexts.layoutParams = barTextsLp
        barTexts.addView(Ui.title(this, "Live Preview", 18f))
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

        // Bottom action bar in the same light/green system.
        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.HORIZONTAL
        bottom.setBackgroundColor(Ui.SURFACE)
        bottom.elevation = Ui.dp(this, 4).toFloat()
        val botPad = Ui.dp(this, 12)
        bottom.setPadding(botPad, botPad, botPad, botPad)
        val closeBtn = Ui.ghostButton(this, "Close • বন্ধ করুন", R.drawable.ic_close) { finish() }
        (closeBtn.layoutParams as LinearLayout.LayoutParams).topMargin = 0
        bottom.addView(closeBtn)
        root.addView(bottom)

        setContentView(root)

        val file = File(cacheDir, "preview.html")
        if (file.exists()) {
            webView.loadUrl("file://" + file.absolutePath)
        } else {
            webView.loadData("<h2>No preview available</h2>", "text/html", "UTF-8")
        }
    }
}
