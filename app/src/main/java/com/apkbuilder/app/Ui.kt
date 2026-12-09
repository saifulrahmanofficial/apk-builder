package com.apkbuilder.app

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Shared 2027-style design system for the builder UI (programmatic, no XML layouts):
 * deep blue/tech palette, strong solid cards with border + elevation, generous
 * corner radius and a consistent 16–20dp spacing rhythm.
 */
object Ui {
    // Palette — deep navy base, layered card surfaces, refined cyan accent.
    val BG = Color.parseColor("#081426")
    val BG_TOP = Color.parseColor("#0C2142")
    val SURFACE = Color.parseColor("#14294E")
    val SURFACE_HIGH = Color.parseColor("#1A3462")
    val INSET = Color.parseColor("#0A1830")
    val BORDER = Color.parseColor("#2C4E7E")
    val ACCENT = Color.parseColor("#29B6F6")
    val ACCENT_DEEP = Color.parseColor("#1E88E5")
    val ACCENT_TEXT = Color.parseColor("#04263B")
    val TEXT = Color.parseColor("#FFFFFF")
    val MUTED = Color.parseColor("#AEC6E4")
    val FAINT = Color.parseColor("#7E97B8")

    const val CARD_RADIUS = 20
    const val CONTROL_RADIUS = 16

    // ---------- backgrounds ----------

    fun rounded(color: Int, radiusDp: Int, strokeColor: Int? = null, strokeDp: Int = 1): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.setColor(color)
        d.cornerRadius = radiusDp.toFloat() * densityScale
        if (strokeColor != null) d.setStroke((strokeDp * densityScale).toInt().coerceAtLeast(1), strokeColor)
        return d
    }

    fun accentGradient(radiusDp: Int): GradientDrawable {
        val d = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(ACCENT, ACCENT_DEEP)
        )
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = radiusDp.toFloat() * densityScale
        return d
    }

    private var densityScale = 2f

    private fun noteDensity(activity: Activity) {
        densityScale = activity.resources.displayMetrics.density
    }

    // ---------- containers ----------

    fun root(activity: Activity): LinearLayout {
        noteDensity(activity)
        val layout = LinearLayout(activity)
        layout.orientation = LinearLayout.VERTICAL
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(BG_TOP, BG)
        )
        layout.background = bg
        val pad = dp(activity, 18)
        layout.setPadding(pad, pad, pad, pad)
        return layout
    }

    /** Strong solid card: filled surface, subtle border, real elevation, 20dp corners. */
    fun card(activity: Activity, topMarginDp: Int = 0): LinearLayout {
        noteDensity(activity)
        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(SURFACE, CARD_RADIUS, BORDER)
        card.elevation = dp(activity, 7).toFloat()
        val pad = dp(activity, 18)
        card.setPadding(pad, pad, pad, pad)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        if (topMarginDp > 0) lp.topMargin = dp(activity, topMarginDp)
        card.layoutParams = lp
        return card
    }

    /** Gradient hero card for screen headers. */
    fun heroCard(activity: Activity): LinearLayout {
        noteDensity(activity)
        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#17457E"), Color.parseColor("#0E2A52"))
        )
        bg.shape = GradientDrawable.RECTANGLE
        bg.cornerRadius = CARD_RADIUS * densityScale
        bg.setStroke((densityScale).toInt().coerceAtLeast(1), Color.parseColor("#3D6CA8"))
        card.background = bg
        card.elevation = dp(activity, 9).toFloat()
        val pad = dp(activity, 20)
        card.setPadding(pad, pad, pad, pad)
        card.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        return card
    }

    // ---------- text ----------

    fun title(activity: Activity, text: String, size: Float = 26f): TextView {
        val tv = TextView(activity)
        tv.text = text
        tv.setTextColor(TEXT)
        tv.textSize = size
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.letterSpacing = 0.01f
        return tv
    }

    fun subtitle(activity: Activity, text: String, size: Float = 15f): TextView {
        val tv = TextView(activity)
        tv.text = text
        tv.setTextColor(MUTED)
        tv.textSize = size
        tv.setLineSpacing(0f, 1.25f)
        return tv
    }

    fun label(activity: Activity, text: String): TextView {
        val tv = TextView(activity)
        tv.text = text
        tv.setTextColor(MUTED)
        tv.textSize = 14.5f
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.letterSpacing = 0.03f
        tv.setPadding(dp(activity, 2), dp(activity, 14), 0, dp(activity, 6))
        return tv
    }

    fun cardTitle(activity: Activity, text: String, size: Float = 19f): TextView {
        val tv = title(activity, text, size)
        tv.setPadding(0, 0, 0, dp(activity, 4))
        return tv
    }

    // ---------- controls ----------

    fun button(activity: Activity, text: String, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 17.5f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(ACCENT_TEXT)
        b.background = accentGradient(CONTROL_RADIUS)
        b.elevation = dp(activity, 5).toFloat()
        b.setOnClickListener(onClick)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 56)
        )
        lp.topMargin = dp(activity, 12)
        b.layoutParams = lp
        return b
    }

    fun secondaryButton(activity: Activity, text: String, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16.5f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(TEXT)
        b.background = rounded(SURFACE_HIGH, CONTROL_RADIUS, BORDER)
        b.setOnClickListener(onClick)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 52)
        )
        lp.topMargin = dp(activity, 10)
        b.layoutParams = lp
        return b
    }

    /** Ghost/tertiary button (transparent, accent text) — e.g. dialog Close. */
    fun ghostButton(activity: Activity, text: String, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(ACCENT)
        b.background = rounded(Color.TRANSPARENT, CONTROL_RADIUS, BORDER)
        b.setOnClickListener(onClick)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 50)
        )
        lp.topMargin = dp(activity, 10)
        b.layoutParams = lp
        return b
    }

    fun input(activity: Activity, hint: String, singleLine: Boolean = true): EditText {
        noteDensity(activity)
        val e = EditText(activity)
        e.hint = hint
        e.setTextColor(TEXT)
        e.setHintTextColor(FAINT)
        e.background = rounded(INSET, CONTROL_RADIUS, BORDER)
        e.textSize = 17f
        e.isSingleLine = singleLine
        val padH = dp(activity, 14)
        val padV = dp(activity, 12)
        e.setPadding(padH, padV, padH, padV)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        e.layoutParams = lp
        return e
    }

    fun codeInput(activity: Activity, hint: String): EditText {
        val e = input(activity, hint, singleLine = false)
        e.background = rounded(Color.parseColor("#081426"), CONTROL_RADIUS, BORDER)
        e.typeface = Typeface.MONOSPACE
        e.textSize = 15f
        e.gravity = android.view.Gravity.TOP or android.view.Gravity.START
        e.minLines = 14
        return e
    }

    /** One editor tab; restyle with [styleTab] when selection changes. */
    fun tabButton(activity: Activity, text: String, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16f
        b.isAllCaps = false
        b.setOnClickListener(onClick)
        b.layoutParams = LinearLayout.LayoutParams(0, dp(activity, 46), 1f)
        styleTab(activity, b, selected = false)
        return b
    }

    fun styleTab(activity: Activity, button: Button, selected: Boolean) {
        noteDensity(activity)
        if (selected) {
            button.background = accentGradient(13)
            button.setTextColor(ACCENT_TEXT)
            button.typeface = Typeface.DEFAULT_BOLD
            button.elevation = dp(activity, 3).toFloat()
        } else {
            button.background = rounded(Color.TRANSPARENT, 13)
            button.setTextColor(MUTED)
            button.typeface = Typeface.DEFAULT
            button.elevation = 0f
        }
    }

    /** Segmented container that holds the editor tabs. */
    fun tabBar(activity: Activity): LinearLayout {
        noteDensity(activity)
        val bar = LinearLayout(activity)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.background = rounded(INSET, CONTROL_RADIUS, BORDER)
        val pad = dp(activity, 4)
        bar.setPadding(pad, pad, pad, pad)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(activity, 6)
        bar.layoutParams = lp
        return bar
    }

    /**
     * Inset sub-card used inside a card for one grouped option (e.g. one import
     * method): darker inset surface, border, 16dp corners, its own padding.
     */
    fun optionCard(activity: Activity): LinearLayout {
        noteDensity(activity)
        val box = LinearLayout(activity)
        box.orientation = LinearLayout.VERTICAL
        box.background = rounded(INSET, CONTROL_RADIUS, BORDER)
        val pad = dp(activity, 14)
        box.setPadding(pad, pad, pad, pad)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(activity, 12)
        box.layoutParams = lp
        return box
    }

    /** Bold option heading inside an [optionCard]. */
    fun optionTitle(activity: Activity, text: String): TextView {
        val tv = TextView(activity)
        tv.text = text
        tv.setTextColor(TEXT)
        tv.textSize = 16.5f
        tv.typeface = Typeface.DEFAULT_BOLD
        return tv
    }

    /** Large import action button — tall tap target, high-surface fill, accent border. */
    fun importButton(activity: Activity, text: String, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16.5f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(TEXT)
        b.background = rounded(SURFACE_HIGH, CONTROL_RADIUS, ACCENT_DEEP)
        b.elevation = dp(activity, 3).toFloat()
        b.setOnClickListener(onClick)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 54)
        )
        lp.topMargin = dp(activity, 10)
        b.layoutParams = lp
        return b
    }

    /** Danger (destructive) button — e.g. Delete confirmations. */
    fun dangerButton(activity: Activity, text: String, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16.5f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(Color.WHITE)
        val d = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#EF5350"), Color.parseColor("#C62828"))
        )
        d.shape = GradientDrawable.RECTANGLE
        d.cornerRadius = CONTROL_RADIUS * densityScale
        b.background = d
        b.setOnClickListener(onClick)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 52)
        )
        lp.topMargin = dp(activity, 12)
        b.layoutParams = lp
        return b
    }

    /** The official app logo as a cleanly rounded image (res/drawable-nodpi/logo.webp). */
    fun logoImage(activity: Activity, sizeDp: Int): android.widget.ImageView {
        noteDensity(activity)
        val iv = android.widget.ImageView(activity)
        iv.setImageResource(R.drawable.logo)
        iv.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
        val size = dp(activity, sizeDp)
        iv.layoutParams = LinearLayout.LayoutParams(size, size)
        val radius = dp(activity, 18).toFloat()
        iv.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
        iv.clipToOutline = true
        iv.elevation = dp(activity, 4).toFloat()
        return iv
    }

    /** Small pill chip — steps, badges, trust markers. */
    fun chip(activity: Activity, text: String): TextView {
        noteDensity(activity)
        val tv = TextView(activity)
        tv.text = text
        tv.setTextColor(TEXT)
        tv.textSize = 13.5f
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.background = rounded(SURFACE_HIGH, 999, BORDER)
        tv.setPadding(dp(activity, 12), dp(activity, 7), dp(activity, 12), dp(activity, 7))
        return tv
    }

    /** Thin hairline divider in the border color. */
    fun divider(activity: Activity): View {
        val v = View(activity)
        v.setBackgroundColor(BORDER)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
        lp.topMargin = dp(activity, 14)
        lp.bottomMargin = dp(activity, 2)
        v.layoutParams = lp
        v.alpha = 0.6f
        return v
    }

    fun accentTint(): ColorStateList = ColorStateList.valueOf(ACCENT)

    fun dp(activity: Activity, value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()
}
