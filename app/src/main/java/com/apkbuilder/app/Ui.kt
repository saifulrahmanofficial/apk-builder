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
 * Shared design system for the builder UI (programmatic, no XML layouts).
 *
 * V1.2 — professional LIGHT theme, modelled on the design language of top-tier
 * apps (Google / Material-style light surfaces): a clean light-grey page, white
 * cards with a soft border and gentle shadow, dark slate text, one confident
 * blue accent, a clear type scale and a consistent 16–20dp spacing rhythm.
 * No gradients, no dark surfaces — everything is laid out specifically and
 * neatly on white, so the app reads as trustworthy at first sight.
 */
object Ui {
    // Palette — light surfaces, dark slate text, one trustworthy blue accent.
    val BG = Color.parseColor("#F5F6F8")          // page background (light grey)
    val SURFACE = Color.parseColor("#FFFFFF")     // cards
    val SURFACE_HIGH = Color.parseColor("#EDF1F6") // tiles, chips (soft blue-grey)
    val INSET = Color.parseColor("#F8F9FA")       // input fills, inset sub-cards
    val BORDER = Color.parseColor("#D9DEE6")      // hairline borders
    val ACCENT = Color.parseColor("#1A73E8")      // primary blue (Google-style)
    val ACCENT_DEEP = Color.parseColor("#1557B0") // darker blue (text on tints)
    val ACCENT_TINT = Color.parseColor("#E8F0FE") // light blue tint fills
    val ACCENT_TEXT = Color.parseColor("#FFFFFF") // text on the accent
    val TEXT = Color.parseColor("#212B36")        // dark slate
    val MUTED = Color.parseColor("#5B6B7F")       // secondary slate
    val FAINT = Color.parseColor("#8A97A8")       // hints, placeholders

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

    /** Primary-button fill: a subtle, confident blue (near-solid, professional). */
    fun accentGradient(radiusDp: Int): GradientDrawable {
        val d = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(ACCENT, Color.parseColor("#1765CC"))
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
        layout.setBackgroundColor(BG)
        val pad = dp(activity, 18)
        layout.setPadding(pad, pad, pad, pad)
        return layout
    }

    /** Clean white card: white fill, soft border, gentle shadow, 20dp corners. */
    fun card(activity: Activity, topMarginDp: Int = 0): LinearLayout {
        noteDensity(activity)
        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(SURFACE, CARD_RADIUS, BORDER)
        card.elevation = dp(activity, 3).toFloat()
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

    /**
     * Screen header card — same clean white surface as every other card
     * (V1.2: no dark gradient hero; the header is white like the rest of the page).
     */
    fun heroCard(activity: Activity): LinearLayout {
        noteDensity(activity)
        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(SURFACE, CARD_RADIUS, BORDER)
        card.elevation = dp(activity, 3).toFloat()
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
        b.elevation = dp(activity, 3).toFloat()
        b.setOnClickListener(onClick)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 56)
        )
        lp.topMargin = dp(activity, 12)
        b.layoutParams = lp
        return b
    }

    /** Outlined secondary button: white fill, hairline border, blue text. */
    fun secondaryButton(activity: Activity, text: String, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16.5f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(ACCENT)
        b.background = rounded(SURFACE, CONTROL_RADIUS, BORDER)
        b.setOnClickListener(onClick)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 52)
        )
        lp.topMargin = dp(activity, 10)
        b.layoutParams = lp
        return b
    }

    /** Ghost/tertiary button (transparent, blue text) — e.g. dialog Close. */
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
        e.background = rounded(INSET, CONTROL_RADIUS, BORDER)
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
            button.background = rounded(ACCENT, 13)
            button.setTextColor(ACCENT_TEXT)
            button.typeface = Typeface.DEFAULT_BOLD
            button.elevation = dp(activity, 2).toFloat()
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
     * method): light inset surface, hairline border, 16dp corners, own padding.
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

    /**
     * Selectable mode card (editor: "Paste Single HTML" vs "Separate tabs").
     * Same footprint as an [optionCard] but white, and restyled by
     * [styleModeOption] to show which mode is active.
     */
    fun modeOption(activity: Activity): LinearLayout {
        noteDensity(activity)
        val box = LinearLayout(activity)
        box.orientation = LinearLayout.VERTICAL
        box.background = rounded(SURFACE, CONTROL_RADIUS, BORDER)
        val pad = dp(activity, 14)
        box.setPadding(pad, pad, pad, pad)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(activity, 10)
        box.layoutParams = lp
        box.isClickable = true
        return box
    }

    /** Selected mode = light-blue tint + 2dp accent border; unselected = plain white card. */
    fun styleModeOption(activity: Activity, box: LinearLayout, selected: Boolean) {
        noteDensity(activity)
        box.background = if (selected) {
            rounded(ACCENT_TINT, CONTROL_RADIUS, ACCENT, 2)
        } else {
            rounded(SURFACE, CONTROL_RADIUS, BORDER, 1)
        }
        box.elevation = dp(activity, if (selected) 2 else 0).toFloat()
    }

    /** "✓ Selected" marker line for a mode card; blank when not selected. */
    fun modeMark(activity: Activity): TextView {
        val tv = TextView(activity)
        tv.setTextColor(ACCENT_DEEP)
        tv.textSize = 13.5f
        tv.typeface = Typeface.DEFAULT_BOLD
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(activity, 6)
        tv.layoutParams = lp
        return tv
    }

    /** Large import action button — tall tap target, light-blue tint fill, blue text. */
    fun importButton(activity: Activity, text: String, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16.5f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(ACCENT_DEEP)
        b.background = rounded(ACCENT_TINT, CONTROL_RADIUS, ACCENT)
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
            intArrayOf(Color.parseColor("#D93025"), Color.parseColor("#B3261E"))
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

    /** Small pill chip — steps, badges, trust markers (light-blue tint, dark-blue text). */
    fun chip(activity: Activity, text: String): TextView {
        noteDensity(activity)
        val tv = TextView(activity)
        tv.text = text
        tv.setTextColor(ACCENT_DEEP)
        tv.textSize = 13.5f
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.background = rounded(ACCENT_TINT, 999, Color.parseColor("#C2D7F7"))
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

    /** Light status bar with dark icons, matching the light theme. Call in onCreate. */
    fun lightStatusBar(activity: Activity) {
        activity.window.statusBarColor = BG
        @Suppress("DEPRECATION")
        activity.window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    }

    fun dp(activity: Activity, value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()

    fun dp(ctx: Context, value: Int): Int =
        (value * ctx.resources.displayMetrics.density).toInt()
}
