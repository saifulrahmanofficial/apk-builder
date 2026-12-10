package com.apkbuilder.app

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * Shared design system for the builder UI (programmatic, no XML layouts).
 *
 * V1.3 — design language modelled on the benchmark "HTML to APK Builder"
 * (Play Store): a very light mint page, pure-white cards with large 24dp
 * corners and a soft green-grey border, ONE primary colour (deep trustworthy
 * green), light-mint secondary buttons, near-black bold headings with small
 * grey helper text, and clean single-colour VECTOR icons everywhere.
 * No emojis in any UI string, no gradients on cards, no dark surfaces.
 */
object Ui {
    // Palette — light mint surfaces, near-black text, one deep green primary.
    val BG = Color.parseColor("#F3F8F4")           // page background (very light mint)
    val SURFACE = Color.parseColor("#FFFFFF")      // cards
    val SURFACE_HIGH = Color.parseColor("#EAF4EC") // tiles, chips (soft mint-grey)
    val INSET = Color.parseColor("#F7FAF7")        // input fills, inset sub-cards
    val BORDER = Color.parseColor("#E1ECE3")       // soft green-grey hairline
    val ACCENT = Color.parseColor("#1E8E4F")       // primary deep green
    val ACCENT_DEEP = Color.parseColor("#146C3C")  // dark green (text on tints)
    val ACCENT_TINT = Color.parseColor("#DFF3E6")  // light mint fill (secondary buttons, selected states)
    val ACCENT_TEXT = Color.parseColor("#FFFFFF")  // text on the accent
    val TEXT = Color.parseColor("#1C2A21")         // near-black green-tinted
    val MUTED = Color.parseColor("#5F7166")        // secondary grey-green
    val FAINT = Color.parseColor("#93A69A")        // hints, placeholders
    val DANGER = Color.parseColor("#C62828")       // destructive actions only

    /** Colourful project-tile palette (benchmark list style) — tiles only. */
    val TILE_COLORS = intArrayOf(
        Color.parseColor("#6C4BD8"), // purple
        Color.parseColor("#1F9E8E"), // teal
        Color.parseColor("#1E8E4F"), // green
        Color.parseColor("#E8710A"), // orange
        Color.parseColor("#2470C9")  // blue
    )

    fun tileColor(seed: String): Int {
        var h = 0
        for (c in seed) h = (h * 31 + c.code) and 0x7fffffff
        return TILE_COLORS[h % TILE_COLORS.size]
    }

    const val CARD_RADIUS = 24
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

    fun circle(color: Int): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.OVAL
        d.setColor(color)
        return d
    }

    /** Primary-button fill: one solid confident green (no gradient). */
    fun accentFill(radiusDp: Int): GradientDrawable = rounded(ACCENT, radiusDp)

    private var densityScale = 2f

    private fun noteDensity(activity: Activity) {
        densityScale = activity.resources.displayMetrics.density
    }

    // ---------- icons (vector drawables, tinted to the palette) ----------

    /** A tinted copy of a vector drawable, sized for use as a compound drawable. */
    fun iconDrawable(activity: Activity, resId: Int, color: Int, sizeDp: Int = 20): Drawable? {
        val d = ContextCompat.getDrawable(activity, resId)?.mutate() ?: return null
        d.setTint(color)
        val s = dp(activity, sizeDp)
        d.setBounds(0, 0, s, s)
        return d
    }

    /** A standalone tinted vector icon view. */
    fun icon(activity: Activity, resId: Int, color: Int, sizeDp: Int = 24): ImageView {
        noteDensity(activity)
        val iv = ImageView(activity)
        val d = ContextCompat.getDrawable(activity, resId)?.mutate()
        d?.setTint(color)
        iv.setImageDrawable(d)
        val s = dp(activity, sizeDp)
        iv.layoutParams = LinearLayout.LayoutParams(s, s)
        return iv
    }

    /** Section heading row: small green vector icon + bold section title. */
    fun sectionHeader(activity: Activity, iconRes: Int, text: String): LinearLayout {
        noteDensity(activity)
        val row = LinearLayout(activity)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.addView(icon(activity, iconRes, ACCENT, 22))
        val tv = title(activity, text, 19f)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.leftMargin = dp(activity, 10)
        tv.layoutParams = lp
        row.addView(tv)
        return row
    }

    /** Top bar: circular white back button + bold title (+ optional small subtitle). */
    fun topBar(activity: Activity, titleText: String, subtitleText: String?, onBack: () -> Unit): LinearLayout {
        noteDensity(activity)
        val row = LinearLayout(activity)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val back = ImageView(activity)
        val bd = ContextCompat.getDrawable(activity, R.drawable.ic_arrow_back)?.mutate()
        bd?.setTint(TEXT)
        back.setImageDrawable(bd)
        back.background = circle(SURFACE)
        back.elevation = dp(activity, 2).toFloat()
        val bs = dp(activity, 44)
        back.layoutParams = LinearLayout.LayoutParams(bs, bs)
        val pad = dp(activity, 11)
        back.setPadding(pad, pad, pad, pad)
        back.isClickable = true
        back.setOnClickListener { onBack() }
        row.addView(back)
        val texts = LinearLayout(activity)
        texts.orientation = LinearLayout.VERTICAL
        val tlp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        tlp.leftMargin = dp(activity, 14)
        texts.layoutParams = tlp
        texts.addView(title(activity, titleText, 23f))
        if (subtitleText != null) texts.addView(subtitle(activity, subtitleText, 13f))
        row.addView(texts)
        return row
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

    /** Clean white card: white fill, soft border, gentle shadow, 24dp corners. */
    fun card(activity: Activity, topMarginDp: Int = 0): LinearLayout {
        noteDensity(activity)
        val card = LinearLayout(activity)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(SURFACE, CARD_RADIUS, BORDER)
        card.elevation = dp(activity, 3).toFloat()
        val pad = dp(activity, 20)
        card.setPadding(pad, pad, pad, pad)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        if (topMarginDp > 0) lp.topMargin = dp(activity, topMarginDp)
        card.layoutParams = lp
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

    private fun applyIcon(b: Button, activity: Activity, iconRes: Int?, color: Int) {
        if (iconRes != null) {
            val d = iconDrawable(activity, iconRes, color, 20)
            b.setCompoundDrawables(d, null, null, null)
            b.compoundDrawablePadding = dp(activity, 9)
        }
    }

    /** The one solid-green primary button style. */
    fun button(activity: Activity, text: String, iconRes: Int? = null, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 17.5f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(ACCENT_TEXT)
        b.background = accentFill(CONTROL_RADIUS)
        b.elevation = dp(activity, 3).toFloat()
        applyIcon(b, activity, iconRes, ACCENT_TEXT)
        b.setOnClickListener(onClick)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 56)
        )
        lp.topMargin = dp(activity, 12)
        b.layoutParams = lp
        return b
    }

    /** Light-mint secondary button: mint fill, dark-green text. */
    fun secondaryButton(activity: Activity, text: String, iconRes: Int? = null, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16.5f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(ACCENT_DEEP)
        b.background = rounded(ACCENT_TINT, CONTROL_RADIUS)
        applyIcon(b, activity, iconRes, ACCENT_DEEP)
        b.setOnClickListener(onClick)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 52)
        )
        lp.topMargin = dp(activity, 10)
        b.layoutParams = lp
        return b
    }

    /** Outline tertiary button: white fill, soft border, dark-green text. */
    fun ghostButton(activity: Activity, text: String, iconRes: Int? = null, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(ACCENT_DEEP)
        b.background = rounded(SURFACE, CONTROL_RADIUS, BORDER)
        applyIcon(b, activity, iconRes, ACCENT_DEEP)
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
        e.background = rounded(SURFACE, CONTROL_RADIUS, BORDER)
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

    /**
     * Code editor field — V1.4: FIXED height (300dp) that never grows, no
     * matter how much code is pasted. All code is held inside the box and
     * scrolls internally (with an internal vertical scrollbar);
     * dragging inside the box scrolls the CODE, not the page — the parent
     * ScrollView is told not to intercept the touch while the finger is down.
     */
    fun codeInput(activity: Activity, hint: String): EditText {
        val e = input(activity, hint, singleLine = false)
        e.background = rounded(INSET, CONTROL_RADIUS, BORDER)
        e.typeface = Typeface.MONOSPACE
        e.textSize = 15f
        e.gravity = Gravity.TOP or Gravity.START
        // Fixed height: same for single / HTML / CSS / JS, never changes size.
        e.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 300)
        )
        // Scrollbar — V1.7 CRASH FIX. Never set a custom scrollBarStyle or
        // disable scrollbar fading on this field, and never enable its
        // scrollbar without a thumb drawable: with the V1.4 settings
        // (SCROLLBARS_INSIDE_INSET + fading off, no thumb/track drawable ever
        // assigned) the framework's ScrollBarDrawable stayed null on the
        // user's device and View.onDrawScrollBars() threw
        // NullPointerException ("ScrollBarDrawable.mutate() on a null object
        // reference") at the editor's first draw — proven by the V1.6 in-app
        // console/crash log. Safe pattern used here: on API 29+ assign an
        // explicit non-null thumb drawable FIRST, then enable the scrollbar;
        // on older APIs leave every scrollbar property at its safe default.
        if (Build.VERSION.SDK_INT >= 29) {
            e.verticalScrollbarThumbDrawable = scrollbarThumb()
            e.isVerticalScrollBarEnabled = true
        }
        e.setOnTouchListener { v, event ->
            when (event.action and android.view.MotionEvent.ACTION_MASK) {
                android.view.MotionEvent.ACTION_DOWN,
                android.view.MotionEvent.ACTION_MOVE ->
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL ->
                    v.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false // the EditText itself still handles cursor + internal scrolling
        }
        return e
    }

    /** Rounded scrollbar thumb for the code boxes (see the V1.7 note in [codeInput]). */
    private fun scrollbarThumb(): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.setColor(MUTED)
        d.cornerRadius = 4f * densityScale
        d.setSize((4f * densityScale).toInt().coerceAtLeast(2), (48f * densityScale).toInt())
        return d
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

    /** Selected tab = solid green pill; unselected = transparent, grey-green text. */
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

    /** Segmented container that holds the editor tabs — light mint track. */
    fun tabBar(activity: Activity): LinearLayout {
        noteDensity(activity)
        val bar = LinearLayout(activity)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.background = rounded(ACCENT_TINT, CONTROL_RADIUS)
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
     * method): light inset surface, soft border, 16dp corners, own padding.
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

    /** Selected mode = light-mint fill + 2dp green border; unselected = plain white card. */
    fun styleModeOption(activity: Activity, box: LinearLayout, selected: Boolean) {
        noteDensity(activity)
        box.background = if (selected) {
            rounded(ACCENT_TINT, CONTROL_RADIUS, ACCENT, 2)
        } else {
            rounded(SURFACE, CONTROL_RADIUS, BORDER, 1)
        }
        box.elevation = dp(activity, if (selected) 2 else 0).toFloat()
    }

    /** "Selected" marker line for a mode card (check vector icon + text); blank when not selected. */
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

    /** Shows/hides the mode "Selected" marker, with a green check vector icon. */
    fun setModeMark(activity: Activity, tv: TextView, selected: Boolean, text: String) {
        if (selected) {
            tv.text = text
            val d = iconDrawable(activity, R.drawable.ic_check, ACCENT_DEEP, 16)
            tv.setCompoundDrawables(d, null, null, null)
            tv.compoundDrawablePadding = dp(activity, 5)
            tv.visibility = View.VISIBLE
        } else {
            tv.text = ""
            tv.setCompoundDrawables(null, null, null, null)
            tv.visibility = View.GONE
        }
    }

    /** Import action button — light-mint fill, dark-green text, vector icon. */
    fun importButton(activity: Activity, text: String, iconRes: Int? = null, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16.5f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(ACCENT_DEEP)
        b.background = rounded(ACCENT_TINT, CONTROL_RADIUS)
        applyIcon(b, activity, iconRes, ACCENT_DEEP)
        b.setOnClickListener(onClick)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(activity, 54)
        )
        lp.topMargin = dp(activity, 10)
        b.layoutParams = lp
        return b
    }

    /** Danger (destructive) button — e.g. Delete confirmations. Red is reserved for this only. */
    fun dangerButton(activity: Activity, text: String, iconRes: Int? = null, onClick: (View) -> Unit): Button {
        noteDensity(activity)
        val b = Button(activity)
        b.text = text
        b.textSize = 16.5f
        b.typeface = Typeface.DEFAULT_BOLD
        b.isAllCaps = false
        b.setTextColor(Color.WHITE)
        b.background = rounded(DANGER, CONTROL_RADIUS)
        applyIcon(b, activity, iconRes, Color.WHITE)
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
    fun logoImage(activity: Activity, sizeDp: Int): ImageView {
        noteDensity(activity)
        val iv = ImageView(activity)
        iv.setImageResource(R.drawable.logo)
        iv.scaleType = ImageView.ScaleType.CENTER_CROP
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

    /** Small pill chip — steps, badges (light-mint fill, dark-green text). */
    fun chip(activity: Activity, text: String): TextView {
        noteDensity(activity)
        val tv = TextView(activity)
        tv.text = text
        tv.setTextColor(ACCENT_DEEP)
        tv.textSize = 13.5f
        tv.typeface = Typeface.DEFAULT_BOLD
        tv.background = rounded(ACCENT_TINT, 999)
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
