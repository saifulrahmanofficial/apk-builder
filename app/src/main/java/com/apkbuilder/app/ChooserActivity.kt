package com.apkbuilder.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * "Create New App" start screen — V1.5.
 *
 * This used to be a container inside EditorActivity, toggled against the
 * editor container with visibility flags in a single activity. On the
 * user's phone, tapping the first two cards did not reliably reach the
 * editor (one tap landed back on the chooser, another exited to the home
 * screen). It is now its own lightweight activity: it builds ONLY these
 * three menu rows, and tapping one either
 *
 *  - starts [EditorActivity] with an [EditorActivity.EXTRA_MODE] extra for
 *    a brand-new project in that mode (and finishes, so Back from the
 *    editor goes home, never back here), or
 *  - when launched by the editor's "Change" button (see
 *    [EXTRA_FOR_PROJECT_ID]), returns the picked mode as the activity
 *    result and finishes.
 *
 * There is no editor state, no container toggling and nothing else on this
 * screen that a tap could collide with.
 */
class ChooserActivity : Activity() {

    companion object {
        /**
         * Present (with the project id as value) when the editor opened this
         * screen via its "Change" button: the picked mode is then delivered
         * back as the activity result instead of starting a new editor.
         */
        const val EXTRA_FOR_PROJECT_ID = "for_project_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            onCreateImpl()
        } catch (e: Exception) {
            // V1.6 safety net: if the styled chooser cannot build on this
            // device, fall back to three plain buttons wired to the same
            // onModePicked() logic, with the error printed on top.
            buildFallbackChooser(e)
        }
    }

    private fun onCreateImpl() {
        AppLog.log(this, "CHOOSER", "opened")
        Ui.lightStatusBar(this)

        val root = Ui.root(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL

        box.addView(
            Ui.topBar(this, "Create New App", "কীভাবে শুরু করবেন বেছে নিন • Choose how you want to start") {
                finish()
            }
        )
        box.addView(
            chooserRow(
                EditorActivity.MODE_SINGLE, R.drawable.ic_file, "Full HTML File Converter",
                "Paste one complete HTML code, or upload a .html file"
            )
        )
        box.addView(
            chooserRow(
                EditorActivity.MODE_TABS, R.drawable.ic_code, "HTML, CSS, JS Builder",
                "Separate tabs for HTML, CSS and JavaScript — paste or upload each file"
            )
        )
        box.addView(
            chooserRow(
                EditorActivity.MODE_ZIP, R.drawable.ic_zip, "ZIP Project Builder",
                "Upload a project ZIP — index.html, CSS and JS are extracted automatically"
            )
        )
        val note = Ui.subtitle(
            this,
            "যেকোনো একটা বেছে নিন — পরে চাইলে এডিটরের উপরে “Change” চেপে বদলাতে পারবেন।\n" +
                "You can switch later any time with “Change” at the top of the editor.",
            13f
        )
        val noteLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        noteLp.topMargin = Ui.dp(this, 16)
        note.layoutParams = noteLp
        box.addView(note)

        val scrollView = ScrollView(this)
        scrollView.addView(box)
        root.addView(scrollView)
        setContentView(root)
    }

    /** One professional menu row: mint icon tile + bold title + grey line + chevron. */
    private fun chooserRow(rowMode: String, iconRes: Int, titleText: String, descText: String): LinearLayout {
        val card = Ui.card(this, 12)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL

        val iconWrap = LinearLayout(this)
        iconWrap.gravity = Gravity.CENTER
        iconWrap.background = Ui.rounded(Ui.ACCENT_TINT, 14)
        val tileSize = Ui.dp(this, 52)
        iconWrap.layoutParams = LinearLayout.LayoutParams(tileSize, tileSize)
        iconWrap.addView(Ui.icon(this, iconRes, Ui.ACCENT_DEEP, 28))
        card.addView(iconWrap)

        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        val textsLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        textsLp.leftMargin = Ui.dp(this, 14)
        texts.layoutParams = textsLp
        texts.addView(Ui.title(this, titleText, 17.5f))
        val desc = Ui.subtitle(this, descText, 13f)
        val descLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        descLp.topMargin = Ui.dp(this, 3)
        desc.layoutParams = descLp
        texts.addView(desc)
        card.addView(texts)

        card.addView(Ui.icon(this, R.drawable.ic_chevron_right, Ui.FAINT, 26))
        card.isClickable = true
        card.setOnClickListener { onModePicked(rowMode) }
        return card
    }

    /**
     * V1.6 fallback chooser: raw views only (no styled Ui helpers beyond
     * dp/constants) — the caught exception in red monospace on top, then
     * the same three choices as plain full-width buttons.
     */
    private fun buildFallbackChooser(error: Exception) {
        AppLog.log(this, "CHOOSER", "FALLBACK chooser shown: ${error.javaClass.name}: ${error.message}")
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setBackgroundColor(Ui.BG)
        val pad = Ui.dp(this, 18)
        box.setPadding(pad, pad, pad, pad)

        val errorView = TextView(this)
        errorView.text = "Chooser error: ${error.javaClass.name}: ${error.message}\n\n" +
            "তবু নিচের বোতামগুলো কাজ করবে — যেকোনো একটা চাপুন।"
        errorView.setTextColor(Ui.DANGER)
        errorView.textSize = 14f
        errorView.typeface = android.graphics.Typeface.MONOSPACE
        box.addView(errorView)

        fun plainButton(label: String, picked: String): Button {
            val b = Button(this)
            b.text = label
            b.isAllCaps = false
            b.textSize = 16f
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = Ui.dp(this, 14)
            b.layoutParams = lp
            b.setOnClickListener { onModePicked(picked) }
            return b
        }
        box.addView(plainButton("Full HTML File Converter", EditorActivity.MODE_SINGLE))
        box.addView(plainButton("HTML, CSS, JS Builder", EditorActivity.MODE_TABS))
        box.addView(plainButton("ZIP Project Builder", EditorActivity.MODE_ZIP))

        val scrollView = ScrollView(this)
        scrollView.addView(box)
        setContentView(scrollView)
    }

    private fun onModePicked(chosen: String) {
        AppLog.log(this, "CHOOSER", "card tapped: $chosen")
        val forProjectId = intent.getStringExtra(EXTRA_FOR_PROJECT_ID)
        if (forProjectId != null) {
            // Mode-change round trip from the editor: hand the mode back.
            val result = Intent()
            result.putExtra(EditorActivity.EXTRA_MODE, chosen)
            setResult(RESULT_OK, result)
            finish()
        } else {
            // New project: open the editor directly in the picked mode, and
            // finish so Back from the editor returns home, not to here.
            val intent = Intent(this, EditorActivity::class.java)
            intent.putExtra(EditorActivity.EXTRA_MODE, chosen)
            startActivity(intent)
            finish()
        }
    }
}
