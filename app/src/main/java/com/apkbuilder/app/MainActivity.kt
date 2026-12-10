package com.apkbuilder.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var listContainer: LinearLayout
    private lateinit var emptyCard: LinearLayout
    private var projects: List<Project> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.log(this, "APP", "MainActivity opened")
        Ui.lightStatusBar(this)

        // Outer frame so the pill bottom bar can float over the content.
        val outer = FrameLayout(this)
        outer.setBackgroundColor(Ui.BG)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        val pad = Ui.dp(this, 18)
        root.setPadding(pad, pad, pad, 0)
        outer.addView(
            root,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        // ---- Clean header: "My Projects" + one small helper line ----
        root.addView(Ui.title(this, "My Projects", 28f))
        val sub = Ui.subtitle(
            this,
            "আপনার সব অ্যাপ প্রজেক্ট — Turn your code into a real Android app, right on this phone.",
            13.5f
        )
        val subLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        subLp.topMargin = Ui.dp(this, 4)
        sub.layoutParams = subLp
        root.addView(sub)

        // Trust line with a small lock vector icon (no emoji).
        val trustRow = LinearLayout(this)
        trustRow.orientation = LinearLayout.HORIZONTAL
        trustRow.gravity = Gravity.CENTER_VERTICAL
        val trustLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        trustLp.topMargin = Ui.dp(this, 10)
        trustRow.layoutParams = trustLp
        trustRow.addView(Ui.icon(this, R.drawable.ic_lock, Ui.ACCENT, 15))
        val trust = TextView(this)
        trust.text = "100% offline  •  No server needed  •  Your code never leaves your phone"
        trust.setTextColor(Ui.MUTED)
        trust.textSize = 12.5f
        val trustTextLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        trustTextLp.leftMargin = Ui.dp(this, 6)
        trust.layoutParams = trustTextLp
        trustRow.addView(trust)
        root.addView(trustRow)

        // ---- ONE solid-green primary action ----
        root.addView(Ui.button(this, "Create Project  •  নতুন প্রজেক্ট", R.drawable.ic_plus) {
            AppLog.log(this, "APP", "Create Project tapped")
            startActivity(Intent(this, ChooserActivity::class.java))
        })

        // ---- V1.6: in-app console log (diagnosis) ----
        root.addView(Ui.secondaryButton(this, "Console • কনসোল লগ", R.drawable.ic_file) {
            startActivity(Intent(this, ConsoleActivity::class.java))
        })

        // ---- Scrollable project cards (bottom padding clears the floating nav) ----
        val scroll = ScrollView(this)
        val scrollLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        )
        scrollLp.topMargin = Ui.dp(this, 10)
        scroll.layoutParams = scrollLp
        listContainer = LinearLayout(this)
        listContainer.orientation = LinearLayout.VERTICAL
        listContainer.setPadding(0, 0, 0, Ui.dp(this, 108))
        scroll.addView(listContainer)
        root.addView(scroll)

        // Empty state: soft white card with a folder vector icon.
        emptyCard = Ui.card(this, 4)
        val emptyIconWrap = LinearLayout(this)
        emptyIconWrap.gravity = Gravity.CENTER
        emptyIconWrap.addView(Ui.icon(this, R.drawable.ic_folder, Ui.FAINT, 44))
        emptyCard.addView(emptyIconWrap)
        val emptyText = Ui.subtitle(
            this,
            "No projects yet. Tap “Create Project” to create your first app.\nএখনো কোনো প্রজেক্ট নেই — Create Project চাপুন।",
            15f
        )
        emptyText.gravity = Gravity.CENTER
        val emptyLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        emptyLp.topMargin = Ui.dp(this, 10)
        emptyText.layoutParams = emptyLp
        emptyCard.addView(emptyText)

        // ---- Floating pill bottom navigation ----
        outer.addView(buildBottomNav())
        setContentView(outer)

        // V1.6 self-diagnosis: if a previous run crashed fatally, show the
        // recorded trace so it can be screenshotted and sent to us.
        maybeShowCrashLog()
    }

    /**
     * V1.6: shows the crash trace recorded by [CrashLog] (if any) in a
     * scrollable monospace dialog. Purely informational — normal use is
     * never blocked; "Clear" deletes the stored trace.
     */
    private fun maybeShowCrashLog() {
        try {
            val trace = CrashLog.read(this) ?: return
            val textView = TextView(this)
            textView.text = trace
            textView.typeface = android.graphics.Typeface.MONOSPACE
            textView.textSize = 12f
            textView.setTextColor(Ui.TEXT)
            textView.setTextIsSelectable(true)
            val padH = Ui.dp(this, 20)
            val padV = Ui.dp(this, 12)
            textView.setPadding(padH, padV, padH, padV)
            val scroll = ScrollView(this)
            scroll.layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 380)
            )
            scroll.addView(textView)
            AlertDialog.Builder(this)
                .setTitle("Previous crash • আগের ক্র্যাশ")
                .setView(scroll)
                .setPositiveButton("Clear • মুছুন") { dialog, _ ->
                    CrashLog.clear(this)
                    dialog.dismiss()
                }
                .setNegativeButton("Close • বন্ধ") { dialog, _ -> dialog.dismiss() }
                .show()
        } catch (e: Exception) {
            // The diagnosis dialog must never break the home screen.
        }
    }

    /** White rounded-full floating bar: Projects (selected) / New Project / About. */
    private fun buildBottomNav(): FrameLayout {
        val wrap = FrameLayout(this)
        wrap.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.background = Ui.rounded(Ui.SURFACE, 999, Ui.BORDER)
        nav.elevation = Ui.dp(this, 10).toFloat()
        val navPad = Ui.dp(this, 8)
        nav.setPadding(navPad, navPad, navPad, navPad)
        val navLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        )
        navLp.gravity = Gravity.BOTTOM
        val m = Ui.dp(this, 16)
        navLp.setMargins(m, 0, m, m)
        wrap.addView(nav, navLp)

        nav.addView(navItem(R.drawable.ic_home, "Projects", selected = true) {
            // Already on the projects screen — refresh the list.
            refresh()
        })
        nav.addView(navItem(R.drawable.ic_plus, "New Project", selected = false) {
            AppLog.log(this, "APP", "Bottom nav New Project tapped")
            startActivity(Intent(this, ChooserActivity::class.java))
        })
        nav.addView(navItem(R.drawable.ic_info, "About", selected = false) {
            showAboutDialog()
        })
        return wrap
    }

    private fun navItem(iconRes: Int, labelText: String, selected: Boolean, onClick: () -> Unit): LinearLayout {
        val item = LinearLayout(this)
        item.orientation = LinearLayout.VERTICAL
        item.gravity = Gravity.CENTER
        item.isClickable = true
        item.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        item.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4))
        val iconWrap = LinearLayout(this)
        iconWrap.gravity = Gravity.CENTER
        if (selected) iconWrap.background = Ui.rounded(Ui.ACCENT_TINT, 999)
        val iwLp = LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 30))
        iconWrap.layoutParams = iwLp
        iconWrap.addView(Ui.icon(this, iconRes, if (selected) Ui.ACCENT_DEEP else Ui.MUTED, 21))
        item.addView(iconWrap)
        val label = TextView(this)
        label.text = labelText
        label.textSize = 12f
        label.setTextColor(if (selected) Ui.ACCENT_DEEP else Ui.MUTED)
        if (selected) label.typeface = android.graphics.Typeface.DEFAULT_BOLD
        val labelLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        labelLp.topMargin = Ui.dp(this, 3)
        label.layoutParams = labelLp
        item.addView(label)
        item.setOnClickListener { onClick() }
        return item
    }

    private fun showAboutDialog() {
        val card = Ui.card(this)
        val logoWrap = LinearLayout(this)
        logoWrap.gravity = Gravity.CENTER
        logoWrap.addView(Ui.logoImage(this, 72))
        card.addView(logoWrap)
        val name = Ui.title(this, "APK Builder", 22f)
        name.gravity = Gravity.CENTER
        val nameLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        nameLp.topMargin = Ui.dp(this, 10)
        name.layoutParams = nameLp
        card.addView(name)
        val info = Ui.subtitle(
            this,
            "Version 1.8\n\n" +
                "Paste or import HTML, CSS and JavaScript — or a whole project ZIP — " +
                "preview it live, and build a real signed Android APK on this phone. " +
                "No computer, no server, 100% offline.\n\n" +
                "HTML, CSS, JavaScript পেস্ট বা ইমপোর্ট করুন, লাইভ প্রিভিউ দেখুন, " +
                "আর ফোনেই আসল signed Android APK বানান — কম্পিউটার বা সার্ভার ছাড়াই, সম্পূর্ণ অফলাইনে।",
            14f
        )
        info.gravity = Gravity.CENTER
        val infoLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        infoLp.topMargin = Ui.dp(this, 8)
        info.layoutParams = infoLp
        card.addView(info)
        val dialog = AlertDialog.Builder(this).setView(card).create()
        card.addView(Ui.ghostButton(this, "Close", R.drawable.ic_close) { dialog.dismiss() })
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        projects = ProjectStore.list(this)
        listContainer.removeAllViews()
        if (projects.isEmpty()) {
            listContainer.addView(emptyCard)
            return
        }
        for ((index, project) in projects.withIndex()) {
            listContainer.addView(projectCard(project, topMargin = if (index == 0) 4 else 12))
        }
    }

    /** One clean project card: colourful icon tile + bold name + small grey date/app line. */
    private fun projectCard(project: Project, topMargin: Int): LinearLayout {
        val card = Ui.card(this, topMargin)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL

        // Colourful square tile with a white code glyph (benchmark list style).
        val tile = LinearLayout(this)
        tile.gravity = Gravity.CENTER
        tile.background = Ui.rounded(Ui.tileColor(project.id + project.name), 16)
        val tileSize = Ui.dp(this, 54)
        tile.layoutParams = LinearLayout.LayoutParams(tileSize, tileSize)
        tile.addView(Ui.icon(this, R.drawable.ic_code, android.graphics.Color.WHITE, 28))
        card.addView(tile)

        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        val textsLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        textsLp.leftMargin = Ui.dp(this, 14)
        texts.layoutParams = textsLp

        val name = TextView(this)
        name.text = project.name
        name.setTextColor(Ui.TEXT)
        name.textSize = 18f
        name.typeface = android.graphics.Typeface.DEFAULT_BOLD
        texts.addView(name)

        val dateText = if (project.updatedAt > 0) {
            SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date(project.updatedAt))
        } else {
            ""
        }
        val meta = TextView(this)
        meta.text = listOf(dateText, "App: ${project.appName}")
            .filter { it.isNotBlank() }.joinToString("  •  ")
        meta.setTextColor(Ui.MUTED)
        meta.textSize = 13.5f
        val metaLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        metaLp.topMargin = Ui.dp(this, 3)
        meta.layoutParams = metaLp
        texts.addView(meta)
        card.addView(texts)

        card.addView(Ui.icon(this, R.drawable.ic_chevron_right, Ui.FAINT, 26))

        card.setOnClickListener {
            val intent = Intent(this, EditorActivity::class.java)
            intent.putExtra(EditorActivity.EXTRA_PROJECT_ID, project.id)
            startActivity(intent)
        }
        card.setOnLongClickListener {
            showDeleteDialog(project)
            true
        }
        card.isLongClickable = true
        return card
    }

    /** Delete confirmation as a clean card dialog, consistent with the rest of the app. */
    private fun showDeleteDialog(project: Project) {
        val card = Ui.card(this)
        card.addView(Ui.sectionHeader(this, R.drawable.ic_delete, "Delete project?"))
        val msg = Ui.subtitle(
            this,
            "“${project.name}” will be permanently deleted.\nপ্রজেক্টটা স্থায়ীভাবে মুছে যাবে।"
        )
        val msgLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        msgLp.topMargin = Ui.dp(this, 8)
        msg.layoutParams = msgLp
        card.addView(msg)

        val dialog = AlertDialog.Builder(this).setView(card).create()
        card.addView(Ui.dangerButton(this, "Delete", R.drawable.ic_delete) {
            dialog.dismiss()
            ProjectStore.delete(this, project.id)
            refresh()
        })
        card.addView(Ui.ghostButton(this, "Cancel", R.drawable.ic_close) {
            dialog.dismiss()
        })
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }
}
