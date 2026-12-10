package com.apkbuilder.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Project editor.
 *
 * V1.5 flow: the "Create New App" chooser is its own activity
 * ([ChooserActivity]). A NEW project arrives here with an
 * [EXTRA_MODE] extra and opens directly in that mode's editor (see
 * [applyMode]); an existing project opens straight into its saved mode.
 * This activity builds ONLY the editor — there is no chooser container and
 * no visibility toggling (the V1.4 dual-container design is what made the
 * chooser taps unreliable on the user's phone). The mode row at the top
 * has a "Change" button that saves the project, opens [ChooserActivity]
 * for a result, and applies the picked mode when it returns. All file
 * imports (and the preview file write) run on background threads with a
 * progress card, so the UI never freezes. Code boxes are fixed-height with
 * internal scrolling (see [Ui.codeInput]).
 *
 * V1.6: [onCreate] wraps the real setup ([onCreateImpl]) in a try/catch —
 * if anything in it throws on a device, [buildFallbackEditor] shows a
 * minimal working editor with the error printed on screen instead of the
 * activity dying silently back to the home screen.
 *
 * V1.8 speed: opening a saved project no longer decodes the logo PNG on
 * the UI thread, and no code field is setText()ed during onCreate — the
 * visible field loads after the first frame, hidden fields on first
 * show, and [collectIntoProject] materialises the rest at save/build
 * time, so results are identical while the open path stays light.
 */
class EditorActivity : Activity() {

    companion object {
        const val EXTRA_PROJECT_ID = "project_id"

        /** Editor mode for a new project, supplied by [ChooserActivity]. */
        const val EXTRA_MODE = "mode"

        const val MODE_SINGLE = "single"
        const val MODE_TABS = "tabs"
        const val MODE_ZIP = "zip"

        // Document-picker request codes.
        private const val REQ_CHANGE_MODE = 1007
        private const val REQ_SINGLE_HTML = 1001
        private const val REQ_PART_HTML = 1002
        private const val REQ_PART_CSS = 1003
        private const val REQ_PART_JS = 1004
        private const val REQ_ZIP = 1005
        private const val REQ_ICON_GALLERY = 1006
    }

    private lateinit var project: Project
    private var isNewProject = false
    private var mode = MODE_TABS
    private var zipImported = false

    private lateinit var scrollView: ScrollView
    private lateinit var editorContainer: LinearLayout

    // Mode row (top of the editor).
    private lateinit var modeIconWrap: LinearLayout
    private lateinit var modeNameView: TextView
    private lateinit var modeDescView: TextView

    // Settings.
    private lateinit var nameInput: EditText
    private lateinit var appNameInput: EditText
    private lateinit var versionNameInput: EditText
    private lateinit var versionCodeInput: EditText
    private lateinit var fullscreenBox: CheckBox
    private lateinit var logoPreview: ImageView
    private lateinit var logoStatus: TextView
    private lateinit var removeLogoButton: Button
    private var templateIcon: Bitmap? = null

    // Mode sections.
    private lateinit var singleCard: LinearLayout
    private lateinit var zipCard: LinearLayout
    private lateinit var tabsCard: LinearLayout
    private lateinit var singleInput: EditText
    private lateinit var htmlInput: EditText
    private lateinit var cssInput: EditText
    private lateinit var jsInput: EditText
    private lateinit var singleStatus: TextView
    private lateinit var zipStatus: TextView
    private lateinit var tabsStatus: TextView
    private lateinit var tabLabel: TextView
    private val tabButtons = mutableListOf<Button>()
    private var currentTab = 0 // 0=HTML 1=CSS 2=JS

    // V1.8 deferred code loading: a code field's text is setText()ed at most
    // once from the project — the field visible at open is loaded after the
    // first frame (see onCreateImpl's post{}), hidden fields on first show.
    // A field whose flag is false still holds its text ONLY in [project];
    // [collectIntoProject] respects that (see loadAllFields), so deferred
    // loading can never lose or duplicate code.
    private var singleLoaded = false
    private var htmlLoaded = false
    private var cssLoaded = false
    private var jsLoaded = false

    // Largest deferred load so far — the console line that proves where
    // open time goes on the user's phone.
    private var largestDeferredChars = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            onCreateImpl()
        } catch (e: Exception) {
            // V1.6 safety net: whatever made the full editor die on this
            // device, the user still gets a working minimal editor — and
            // the exact error on screen, ready to screenshot for us. (If
            // even the fallback fails, CrashLog records that crash and
            // MainActivity shows the trace on the next launch.)
            AppLog.log(this, "EDITOR", "FALLBACK triggered: ${e.javaClass.name}: ${e.message}")
            buildFallbackEditor(e)
        }
    }

    private fun onCreateImpl() {
        val openStartMs = System.currentTimeMillis()
        Ui.lightStatusBar(this)

        val existingId = intent.getStringExtra(EXTRA_PROJECT_ID)
        isNewProject = existingId == null
        project = if (existingId != null) {
            ProjectStore.load(this, existingId) ?: newProject()
        } else {
            newProject()
        }
        // Mode: an existing project always uses its saved mode; a new
        // project uses the mode ChooserActivity picked (falling back to the
        // project default if the editor was opened without a chooser).
        mode = if (existingId != null) {
            project.mode
        } else {
            intent.getStringExtra(EXTRA_MODE)
                ?.takeIf { it == MODE_SINGLE || it == MODE_TABS || it == MODE_ZIP }
                ?: project.mode
        }
        zipImported = mode == MODE_ZIP &&
            (project.html.isNotBlank() || project.css.isNotBlank() || project.js.isNotBlank())
        AppLog.log(this, "EDITOR", "onCreate start, mode=$mode, new=$isNewProject")

        // Only the editor is built — no chooser, no second container.
        val root = Ui.root(this)
        editorContainer = buildEditor()
        AppLog.log(this, "EDITOR", "buildEditor done")
        scrollView = ScrollView(this)
        scrollView.addView(editorContainer)
        root.addView(scrollView)
        setContentView(root)

        // loadVisible = false: the visible code field's (possibly huge)
        // text is NOT setText()ed synchronously here — that was a major
        // part of the slow open. It loads in the post{} below, after the
        // first frame is on screen.
        applyMode(mode, loadVisible = false)
        AppLog.log(this, "EDITOR", "applyMode done — editor shown")
        if (!isNewProject) {
            AppLog.log(
                this, "EDITOR",
                "existing project opened in ${System.currentTimeMillis() - openStartMs}ms"
            )
        }

        // After the first frame: load the visible code field's text.
        editorContainer.post { ensureVisibleFieldLoaded() }

        loadTemplateIconAsync()
    }

    // ------------------------------------------------------------------
    // V1.6 fallback editor (safety net if the full editor fails to build)
    // ------------------------------------------------------------------

    /**
     * Minimal but genuinely functional editor, shown when [onCreateImpl]
     * throws on a device: the caught exception in red monospace at the top
     * (screenshot-diagnosable), then project name, app name, version
     * fields, fullscreen toggle and ONE fixed-height code box holding the
     * full HTML document — single-mode semantics, so [effectiveDoc] uses
     * `DocCombiner.combine(html, "", "")` exactly as the real single mode
     * does. Save, Preview and BUILD APK are the real shared code paths.
     *
     * Every lateinit field those paths touch is assigned here — hidden
     * dummy views where the fallback has no use for the real one
     * ([htmlInput] points at the same box as [singleInput], [cssInput] /
     * [jsInput] are unattached EditTexts that simply preserve the saved
     * CSS/JS through [collectIntoProject]) — so nothing can crash on an
     * uninitialised field.
     */
    private fun buildFallbackEditor(error: Exception) {
        if (!::project.isInitialized) {
            val existingId = intent.getStringExtra(EXTRA_PROJECT_ID)
            isNewProject = existingId == null
            project = if (existingId != null) {
                try {
                    ProjectStore.load(this, existingId)
                } catch (e: Exception) {
                    null
                } ?: newProject()
            } else {
                newProject()
            }
        }
        mode = MODE_SINGLE
        project.mode = MODE_SINGLE
        project.singleFile = true
        zipImported = false
        // The fallback sets its fields' text eagerly below, so the V1.8
        // deferred-loading flags must all read "loaded" — otherwise
        // collectIntoProject's loadAllFields would overwrite the box the
        // user is typing in with the stored project text.
        singleLoaded = true
        htmlLoaded = true
        cssLoaded = true
        jsLoaded = true

        // Dummy stand-ins for views only the full editor uses.
        modeIconWrap = LinearLayout(this)
        modeNameView = TextView(this)
        modeDescView = TextView(this)
        singleCard = LinearLayout(this)
        singleCard.visibility = View.GONE
        zipCard = LinearLayout(this)
        zipCard.visibility = View.GONE
        tabsCard = LinearLayout(this)
        tabsCard.visibility = View.GONE
        singleStatus = TextView(this)
        zipStatus = TextView(this)
        tabsStatus = TextView(this)
        tabLabel = TextView(this)
        logoPreview = ImageView(this)
        logoStatus = TextView(this)
        removeLogoButton = Button(this)

        Ui.lightStatusBar(this)
        val root = Ui.root(this)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        editorContainer = box

        box.addView(
            Ui.topBar(this, "App Editor", "Safe mode • সেফ মোড — পুরো এডিটর খুলতে পারেনি") { finish() }
        )

        val errorView = TextView(this)
        errorView.text = "Editor error: ${error.javaClass.name}: ${error.message}"
        errorView.setTextColor(Ui.DANGER)
        errorView.textSize = 13.5f
        errorView.typeface = android.graphics.Typeface.MONOSPACE
        val errLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        errLp.topMargin = Ui.dp(this, 12)
        errorView.layoutParams = errLp
        box.addView(errorView)

        val card = Ui.card(this, 14)
        card.addView(Ui.label(this, "Project name • প্রজেক্টের নাম"))
        nameInput = Ui.input(this, "e.g. My Calculator")
        nameInput.setText(project.name)
        card.addView(nameInput)

        card.addView(Ui.label(this, "App name (shown in the built app) • অ্যাপের নাম"))
        appNameInput = Ui.input(this, "e.g. My Calculator")
        appNameInput.setText(project.appName)
        card.addView(appNameInput)

        card.addView(Ui.label(this, "Version Name • ভার্সন নাম"))
        versionNameInput = Ui.input(this, "e.g. 1.0")
        versionNameInput.setText(project.versionName)
        card.addView(versionNameInput)

        card.addView(Ui.label(this, "Version Code • ভার্সন কোড"))
        versionCodeInput = Ui.input(this, "e.g. 1")
        versionCodeInput.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        versionCodeInput.setText(project.versionCode.toString())
        card.addView(versionCodeInput)

        fullscreenBox = CheckBox(this)
        fullscreenBox.text = "Fullscreen in built app • তৈরি অ্যাপ ফুলস্ক্রিন হবে"
        fullscreenBox.setTextColor(Ui.TEXT)
        fullscreenBox.textSize = 16f
        fullscreenBox.isChecked = project.fullscreen
        fullscreenBox.buttonTintList = Ui.accentTint()
        val fsLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        fsLp.topMargin = Ui.dp(this, 14)
        fullscreenBox.layoutParams = fsLp
        card.addView(fullscreenBox)

        card.addView(Ui.label(this, "Full HTML Code • পুরো HTML কোড"))
        val codeBox = Ui.codeInput(
            this,
            "Paste the COMPLETE single HTML file here — from <!DOCTYPE html> or <html> … to </html>"
        )
        codeBox.setText(project.html)
        singleInput = codeBox
        htmlInput = codeBox
        cssInput = EditText(this)
        cssInput.setText(project.css)
        jsInput = EditText(this)
        jsInput.setText(project.js)
        card.addView(codeBox)
        box.addView(card)

        box.addView(Ui.secondaryButton(this, "Save Project • সেভ করুন", R.drawable.ic_save) {
            collectIntoProject()
            ProjectStore.save(this, project)
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        })
        box.addView(Ui.ghostButton(this, "Live Preview • লাইভ দেখুন", R.drawable.ic_eye) {
            collectIntoProject()
            ProjectStore.save(this, project)
            val doc = effectiveDoc()
            val previewFile = File(cacheDir, "preview.html")
            Thread {
                try {
                    previewFile.writeText(doc)
                } catch (e: Exception) {
                    // PreviewActivity shows its own fallback if the file is missing.
                }
                runOnUiThread { startActivity(Intent(this, PreviewActivity::class.java)) }
            }.start()
        })
        box.addView(Ui.button(this, "BUILD APK • অ্যাপ বানান", R.drawable.ic_build) {
            collectIntoProject()
            ProjectStore.save(this, project)
            buildApk()
        })

        scrollView = ScrollView(this)
        scrollView.addView(box)
        root.addView(scrollView)
        setContentView(root)
    }

    // ------------------------------------------------------------------
    // Mode change (the editor's "Change" button -> ChooserActivity)
    // ------------------------------------------------------------------

    /**
     * Opens [ChooserActivity] to pick a different mode. Everything typed so
     * far is collected and saved first, so switching modes — or backing out
     * of the chooser — never loses code. The picked mode comes back through
     * [onActivityResult] ([REQ_CHANGE_MODE]) and is applied by [applyMode],
     * which also copies the text between the single field and the HTML tab.
     */
    private fun openChooserForChange() {
        collectIntoProject()
        ProjectStore.save(this, project)
        val intent = Intent(this, ChooserActivity::class.java)
        intent.putExtra(ChooserActivity.EXTRA_FOR_PROJECT_ID, project.id)
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQ_CHANGE_MODE)
    }

    // ------------------------------------------------------------------
    // Editor
    // ------------------------------------------------------------------

    private fun buildEditor(): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL

        box.addView(
            Ui.topBar(this, "App Editor", "Code লিখুন, Preview দেখুন, এক ট্যাপে APK বানান") { finish() }
        )

        // ---- Mode row: current mode + Change ----
        val modeRow = Ui.card(this, 12)
        modeRow.orientation = LinearLayout.HORIZONTAL
        modeRow.gravity = Gravity.CENTER_VERTICAL
        modeIconWrap = LinearLayout(this)
        modeIconWrap.gravity = Gravity.CENTER
        modeIconWrap.background = Ui.rounded(Ui.ACCENT_TINT, 14)
        val modeTile = Ui.dp(this, 48)
        modeIconWrap.layoutParams = LinearLayout.LayoutParams(modeTile, modeTile)
        modeRow.addView(modeIconWrap)
        val modeTexts = LinearLayout(this)
        modeTexts.orientation = LinearLayout.VERTICAL
        val modeTextsLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        modeTextsLp.leftMargin = Ui.dp(this, 12)
        modeTexts.layoutParams = modeTextsLp
        modeNameView = Ui.title(this, "", 16.5f)
        modeTexts.addView(modeNameView)
        modeDescView = Ui.subtitle(this, "", 12.5f)
        modeTexts.addView(modeDescView)
        modeRow.addView(modeTexts)
        val change = TextView(this)
        change.text = "Change"
        change.setTextColor(Ui.ACCENT_DEEP)
        change.textSize = 15f
        change.typeface = android.graphics.Typeface.DEFAULT_BOLD
        change.background = Ui.rounded(Ui.ACCENT_TINT, 999)
        val chPadH = Ui.dp(this, 16)
        val chPadV = Ui.dp(this, 9)
        change.setPadding(chPadH, chPadV, chPadH, chPadV)
        change.isClickable = true
        change.setOnClickListener { openChooserForChange() }
        modeRow.addView(change)
        box.addView(modeRow)

        // ---- Settings card ----
        val settingsCard = Ui.card(this, 16)
        settingsCard.addView(Ui.sectionHeader(this, R.drawable.ic_settings, "App Settings"))
        settingsCard.addView(Ui.subtitle(this, "অ্যাপের তথ্য", 13.5f))

        val nameLabel = Ui.label(this, "Project name • প্রজেক্টের নাম")
        nameLabel.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6))
        settingsCard.addView(nameLabel)
        nameInput = Ui.input(this, "e.g. My Calculator")
        nameInput.setText(project.name)
        settingsCard.addView(nameInput)

        settingsCard.addView(Ui.label(this, "App name (shown in the built app) • অ্যাপের নাম"))
        appNameInput = Ui.input(this, "e.g. My Calculator")
        appNameInput.setText(project.appName)
        settingsCard.addView(appNameInput)

        settingsCard.addView(Ui.divider(this))

        fullscreenBox = CheckBox(this)
        fullscreenBox.text = "Fullscreen in built app • তৈরি অ্যাপ ফুলস্ক্রিন হবে"
        fullscreenBox.setTextColor(Ui.TEXT)
        fullscreenBox.textSize = 16f
        fullscreenBox.isChecked = project.fullscreen
        // V1.8 timing diagnostic only — logs the tap so the console shows
        // whether a toggle itself is slow on the user's phone. The value
        // is still read in collectIntoProject exactly as before.
        fullscreenBox.setOnCheckedChangeListener { _, _ ->
            AppLog.log(this, "EDITOR", "fullscreen toggled")
        }
        fullscreenBox.buttonTintList = Ui.accentTint()
        val fsLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        fsLp.topMargin = Ui.dp(this, 14)
        fullscreenBox.layoutParams = fsLp
        fullscreenBox.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), 0, Ui.dp(this, 2))
        settingsCard.addView(fullscreenBox)

        settingsCard.addView(Ui.divider(this))

        // ---- Version of the built app ----
        settingsCard.addView(Ui.label(this, "Version Name • ভার্সন নাম"))
        versionNameInput = Ui.input(this, "e.g. 1.0")
        versionNameInput.setText(project.versionName)
        settingsCard.addView(versionNameInput)

        settingsCard.addView(Ui.label(this, "Version Code • ভার্সন কোড"))
        versionCodeInput = Ui.input(this, "e.g. 1")
        versionCodeInput.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        versionCodeInput.setText(project.versionCode.toString())
        settingsCard.addView(versionCodeInput)

        settingsCard.addView(Ui.divider(this))

        // ---- App logo of the built app ----
        settingsCard.addView(Ui.label(this, "App Logo • অ্যাপের লোগো"))
        val logoRow = LinearLayout(this)
        logoRow.orientation = LinearLayout.HORIZONTAL
        logoRow.gravity = Gravity.CENTER_VERTICAL
        logoPreview = ImageView(this)
        logoPreview.scaleType = ImageView.ScaleType.CENTER_CROP
        logoPreview.background = Ui.rounded(Ui.INSET, 16, Ui.BORDER)
        val logoSize = Ui.dp(this, 72)
        logoPreview.layoutParams = LinearLayout.LayoutParams(logoSize, logoSize)
        val logoRadius = Ui.dp(this, 16).toFloat()
        logoPreview.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, logoRadius)
            }
        }
        logoPreview.clipToOutline = true
        logoRow.addView(logoPreview)
        logoStatus = Ui.subtitle(this, "Default icon • ডিফল্ট আইকন ব্যবহার হচ্ছে", 13.5f)
        val logoStatusLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        logoStatusLp.leftMargin = Ui.dp(this, 14)
        logoStatus.layoutParams = logoStatusLp
        logoRow.addView(logoStatus)
        settingsCard.addView(logoRow)

        settingsCard.addView(Ui.secondaryButton(this, "Upload from Gallery • গ্যালারি থেকে নিন", R.drawable.ic_folder) {
            pickFile(REQ_ICON_GALLERY, "image/*", arrayOf("image/*"))
        })
        settingsCard.addView(Ui.ghostButton(this, "Logo from Link • লিংক থেকে লোগো", R.drawable.ic_download) {
            showLogoLinkDialog()
        })
        removeLogoButton = Ui.ghostButton(this, "Remove Logo • লোগো সরান", R.drawable.ic_delete) {
            ProjectStore.iconFile(this, project.id).delete()
            refreshLogoUi()
            Toast.makeText(this, "Logo removed", Toast.LENGTH_SHORT).show()
        }
        settingsCard.addView(removeLogoButton)
        box.addView(settingsCard)

        // ---- Single-file section (mode = single) ----
        singleCard = Ui.card(this, 16)
        singleCard.addView(Ui.sectionHeader(this, R.drawable.ic_file, "Full HTML Code"))
        singleCard.addView(
            Ui.subtitle(
                this,
                "একটাই পুরো HTML ফাইলের কোড নিচের ঘরে পেস্ট করুন — CSS ও JavaScript ওই কোডের ভিতরেই থাকে।\n" +
                    "Paste one complete HTML document below — its CSS and JavaScript live inside it.",
                13.5f
            )
        )
        singleInput = Ui.codeInput(
            this,
            "Paste the COMPLETE single HTML file here — from <!DOCTYPE html> or <html> … to </html>"
        )
        // codeInput already fixed its height; just add a top margin.
        (singleInput.layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(this, 12)
        singleCard.addView(singleInput)
        singleCard.addView(Ui.importButton(this, "Upload .html File • HTML ফাইল আপলোড", R.drawable.ic_file) {
            pickFile(REQ_SINGLE_HTML, "text/html", arrayOf("text/html", "text/htm", "application/xhtml+xml"))
        })
        singleStatus = statusLine(singleCard, "No file uploaded yet • এখনো কোনো ফাইল আপলোড হয়নি")
        box.addView(singleCard)

        // ---- ZIP section (mode = zip) ----
        zipCard = Ui.card(this, 16)
        zipCard.addView(Ui.sectionHeader(this, R.drawable.ic_zip, "Project ZIP"))
        zipCard.addView(
            Ui.subtitle(
                this,
                "পুরো প্রজেক্টের .zip ফাইল আপলোড করুন — ভিতরের index.html, CSS আর JS নিজে নিজে বের হয়ে নিচের ট্যাবে বসে যাবে।\n" +
                    "Upload your project .zip — index.html, .css and .js inside are extracted into the tabs below automatically.",
                13.5f
            )
        )
        zipCard.addView(Ui.button(this, "Upload Project ZIP • ZIP ফাইল আপলোড", R.drawable.ic_zip) {
            pickFile(REQ_ZIP, "application/zip", arrayOf("application/zip", "application/x-zip-compressed"))
        })
        zipStatus = statusLine(
            zipCard,
            if (zipImported) "Previously imported code is in the tabs below • আগের ইমপোর্ট করা কোড নিচের ট্যাবে আছে"
            else "No ZIP uploaded yet • এখনো কোনো ZIP আপলোড হয়নি"
        )
        box.addView(zipCard)

        // ---- Tabs section (mode = tabs, and revealed in zip mode) ----
        tabsCard = Ui.card(this, 16)
        tabsCard.addView(Ui.sectionHeader(this, R.drawable.ic_code, "Code"))
        tabsCard.addView(Ui.subtitle(this, "আপনার HTML / CSS / JavaScript কোড", 13.5f))

        val tabRow = Ui.tabBar(this)
        val tabNames = arrayOf("HTML", "CSS", "JavaScript")
        tabButtons.clear()
        for (i in tabNames.indices) {
            val tabButton = Ui.tabButton(this, tabNames[i]) { showTab(i) }
            tabButtons.add(tabButton)
            tabRow.addView(tabButton)
        }
        tabsCard.addView(tabRow)

        tabLabel = TextView(this)
        tabLabel.setTextColor(Ui.MUTED)
        tabLabel.textSize = 13.5f
        val tabLabelLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        tabLabelLp.topMargin = Ui.dp(this, 10)
        tabLabelLp.bottomMargin = Ui.dp(this, 8)
        tabLabel.layoutParams = tabLabelLp
        tabsCard.addView(tabLabel)

        // V1.8: NO setText here — with a large real project these three
        // synchronous setText calls (plus the single-field one) blocked
        // the editor's first frame for seconds. The fields load lazily:
        // the visible one after the first frame, the rest on first show
        // (see ensureFieldLoaded / showTab / applyMode).
        htmlInput = Ui.codeInput(this, "Paste your HTML here — page content, or a full HTML document")
        cssInput = Ui.codeInput(this, "Paste your CSS here (without <style> tags)")
        jsInput = Ui.codeInput(this, "Paste your JavaScript here (without <script> tags)")
        tabsCard.addView(htmlInput)
        tabsCard.addView(cssInput)
        tabsCard.addView(jsInput)

        tabsCard.addView(Ui.divider(this))
        tabsCard.addView(Ui.label(this, "Upload files • ফাইল আপলোড"))
        tabsCard.addView(Ui.importButton(this, "Upload HTML File • HTML নিন", R.drawable.ic_code) {
            pickFile(REQ_PART_HTML, "text/html", arrayOf("text/html", "text/htm", "application/xhtml+xml"))
        })
        tabsCard.addView(Ui.importButton(this, "Upload CSS File • CSS নিন", R.drawable.ic_file) {
            pickFile(REQ_PART_CSS, "text/css", arrayOf("text/css"))
        })
        tabsCard.addView(Ui.importButton(this, "Upload JavaScript File • JS নিন", R.drawable.ic_code) {
            pickFile(REQ_PART_JS, "text/javascript", arrayOf("text/javascript", "application/javascript"))
        })
        tabsStatus = statusLine(tabsCard, "No file uploaded yet • এখনো কোনো ফাইল আপলোড হয়নি")
        box.addView(tabsCard)

        // V1.8: the old code setText()ed singleInput here a SECOND time
        // (it was already loaded with the tab fields above) — removed
        // along with the eager loads. Tab 0 is selected without loading
        // its field; onCreateImpl's post{} loads the visible field after
        // the first frame.
        showTab(0, loadField = false)

        // ---- Actions card ----
        val actionsCard = Ui.card(this, 16)
        actionsCard.addView(Ui.sectionHeader(this, R.drawable.ic_build, "Actions"))
        actionsCard.addView(Ui.subtitle(this, "সেভ করুন, দেখুন, তারপর বিল্ড করুন", 13.5f))
        actionsCard.addView(Ui.secondaryButton(this, "Save Project • সেভ করুন", R.drawable.ic_save) {
            collectIntoProject()
            ProjectStore.save(this, project)
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
        })
        actionsCard.addView(Ui.ghostButton(this, "Live Preview • লাইভ দেখুন", R.drawable.ic_eye) {
            collectIntoProject()
            ProjectStore.save(this, project)
            val doc = effectiveDoc()
            val previewFile = File(cacheDir, "preview.html")
            Thread {
                try {
                    previewFile.writeText(doc)
                } catch (e: Exception) {
                    // PreviewActivity shows its own fallback if the file is missing.
                }
                runOnUiThread { startActivity(Intent(this, PreviewActivity::class.java)) }
            }.start()
        })
        actionsCard.addView(Ui.button(this, "BUILD APK • অ্যাপ বানান", R.drawable.ic_build) {
            collectIntoProject()
            ProjectStore.save(this, project)
            buildApk()
        })
        val buildHint = Ui.subtitle(
            this,
            "Build takes a few seconds — the APK is signed and saved to Downloads/APKBuilder.",
            12.5f
        )
        val hintLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        hintLp.topMargin = Ui.dp(this, 10)
        buildHint.layoutParams = hintLp
        actionsCard.addView(buildHint)
        box.addView(actionsCard)

        refreshLogoUi()
        return box
    }

    private fun statusLine(parent: LinearLayout, text: String): TextView {
        val tv = Ui.subtitle(this, text, 13f)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = Ui.dp(this, 12)
        tv.layoutParams = lp
        parent.addView(tv)
        return tv
    }

    private fun newProject(): Project {
        return Project(
            id = ProjectStore.newId(),
            name = "Untitled Project",
            appName = "My App",
            html = "<h1>Hello!</h1>\n<p>Edit this HTML, or paste your own code.</p>\n<button onclick=\"greet()\">Tap me</button>",
            css = "body { font-family: sans-serif; text-align: center; padding: 40px 20px; background: #123524; color: #fff; }\nbutton { font-size: 20px; padding: 12px 28px; border: none; border-radius: 10px; background: #1E8E4F; color: #ffffff; }",
            js = "function greet() { alert('It works!'); }",
            fullscreen = false,
            updatedAt = 0L
        )
    }

    // ------------------------------------------------------------------
    // Mode handling
    // ------------------------------------------------------------------

    /**
     * Configures the editor for [newMode]. The single-file field and the HTML
     * tab share the same underlying HTML: switching copies the text across,
     * so nothing typed is ever lost.
     *
     * V1.8: the copy is deferred-loading aware — the source field is loaded
     * first if needed, and if the destination field has not been loaded yet
     * the text is staged into [project] instead (the destination then loads
     * it from there when shown). [loadVisible] = false is used only by the
     * initial open, which defers even the visible field's load to a post{}
     * after the first frame.
     */
    private fun applyMode(newMode: String, loadVisible: Boolean = true) {
        if (::singleInput.isInitialized && ::htmlInput.isInitialized) {
            if (newMode == MODE_SINGLE && mode != MODE_SINGLE) {
                ensureFieldLoaded(htmlInput)
                val text = htmlInput.text.toString()
                project.html = text
                if (singleLoaded) singleInput.setText(text)
            } else if (newMode != MODE_SINGLE && mode == MODE_SINGLE) {
                ensureFieldLoaded(singleInput)
                val text = singleInput.text.toString()
                project.html = text
                if (htmlLoaded) htmlInput.setText(text)
            }
        }
        mode = newMode
        project.mode = newMode
        project.singleFile = newMode == MODE_SINGLE

        if (!::singleCard.isInitialized) return
        singleCard.visibility = if (newMode == MODE_SINGLE) View.VISIBLE else View.GONE
        zipCard.visibility = if (newMode == MODE_ZIP) View.VISIBLE else View.GONE
        tabsCard.visibility = when {
            newMode == MODE_TABS -> View.VISIBLE
            newMode == MODE_ZIP && zipImported -> View.VISIBLE
            else -> View.GONE
        }

        val (iconRes, name, desc) = when (newMode) {
            MODE_SINGLE -> Triple(
                R.drawable.ic_file, "Full HTML File Converter",
                "One complete HTML file — paste or upload"
            )
            MODE_ZIP -> Triple(
                R.drawable.ic_zip, "ZIP Project Builder",
                "Code extracted from your project ZIP"
            )
            else -> Triple(
                R.drawable.ic_code, "HTML, CSS, JS Builder",
                "Separate HTML / CSS / JavaScript tabs"
            )
        }
        modeIconWrap.removeAllViews()
        modeIconWrap.addView(Ui.icon(this, iconRes, Ui.ACCENT_DEEP, 26))
        modeNameView.text = name
        modeDescView.text = desc

        if (loadVisible) ensureVisibleFieldLoaded()
    }

    // ------------------------------------------------------------------
    // V1.8 deferred code-field loading
    // ------------------------------------------------------------------

    private fun fieldLoaded(field: EditText): Boolean = when (field) {
        singleInput -> singleLoaded
        htmlInput -> htmlLoaded
        cssInput -> cssLoaded
        else -> jsLoaded
    }

    private fun markFieldLoaded(field: EditText) {
        when (field) {
            singleInput -> singleLoaded = true
            htmlInput -> htmlLoaded = true
            cssInput -> cssLoaded = true
            else -> jsLoaded = true
        }
    }

    /** setText + mark loaded — used by imports, which supply fresh text. */
    private fun setFieldText(field: EditText, text: String) {
        field.setText(text)
        markFieldLoaded(field)
    }

    /**
     * Loads a code field's text from [project] the first time it is needed
     * (visible at open, tab first shown, mode copy source, save/build).
     * The largest load is timed into the console — on a phone with a huge
     * pasted project this line shows exactly what the big setText costs.
     */
    private fun ensureFieldLoaded(field: EditText) {
        if (fieldLoaded(field)) return
        val text = when (field) {
            singleInput -> project.html
            htmlInput -> project.html
            cssInput -> project.css
            else -> project.js
        }
        val startMs = System.currentTimeMillis()
        field.setText(text)
        markFieldLoaded(field)
        if (text.length > largestDeferredChars) {
            largestDeferredChars = text.length
            AppLog.log(
                this, "EDITOR",
                "code text loaded: ${text.length} chars in ${System.currentTimeMillis() - startMs}ms"
            )
        }
    }

    /** Loads every code field — called at save/build/preview time only. */
    private fun loadAllFields() {
        if (!::singleInput.isInitialized) return
        ensureFieldLoaded(singleInput)
        ensureFieldLoaded(htmlInput)
        ensureFieldLoaded(cssInput)
        ensureFieldLoaded(jsInput)
    }

    /** Loads whichever code field is currently visible, if any. */
    private fun ensureVisibleFieldLoaded() {
        if (!::singleInput.isInitialized) return
        when {
            mode == MODE_SINGLE -> ensureFieldLoaded(singleInput)
            mode == MODE_TABS || (mode == MODE_ZIP && zipImported) -> ensureFieldLoaded(
                when (currentTab) {
                    0 -> htmlInput
                    1 -> cssInput
                    else -> jsInput
                }
            )
        }
    }

    /** The exact document Preview and Build use — identical across modes. */
    private fun effectiveDoc(): String {
        return if (mode == MODE_SINGLE) {
            DocCombiner.combine(project.html, "", "")
        } else {
            DocCombiner.combine(project.html, project.css, project.js)
        }
    }

    private fun showTab(index: Int, loadField: Boolean = true) {
        currentTab = index
        for ((i, tabButton) in tabButtons.withIndex()) {
            Ui.styleTab(this, tabButton, selected = i == index)
        }
        htmlInput.visibility = if (index == 0) View.VISIBLE else View.GONE
        cssInput.visibility = if (index == 1) View.VISIBLE else View.GONE
        jsInput.visibility = if (index == 2) View.VISIBLE else View.GONE
        tabLabel.text = when (index) {
            0 -> "HTML — paste a full single HTML file here, or just the body content"
            1 -> "CSS — styles only, no <style> tags needed"
            else -> "JavaScript — code only, no <script> tags needed"
        }
        // V1.8: a hidden field's text loads the first time its tab is shown.
        if (loadField) {
            ensureFieldLoaded(
                when (index) {
                    0 -> htmlInput
                    1 -> cssInput
                    else -> jsInput
                }
            )
        }
    }

    private fun collectIntoProject() {
        // V1.8: materialise any not-yet-loaded code fields FIRST. This runs
        // only at save/build/preview/mode-change time (never on the open
        // path), and it guarantees the reads below see exactly the same
        // text the pre-V1.8 eager editor held: loaded fields contribute
        // their (possibly edited) text, unloaded fields contribute the
        // project's stored value — byte-identical results either way.
        loadAllFields()
        project.name = nameInput.text.toString().ifBlank { "Untitled Project" }
        project.appName = appNameInput.text.toString().ifBlank { "My App" }
        project.fullscreen = fullscreenBox.isChecked
        project.versionName = versionNameInput.text.toString().trim().ifBlank { "1.0" }
        project.versionCode = versionCodeInput.text.toString().trim()
            .toIntOrNull()?.coerceAtLeast(1) ?: 1
        if (mode == MODE_SINGLE) {
            project.html = singleInput.text.toString()
            // Keep the (hidden) HTML tab in sync for mode switches.
            htmlInput.setText(project.html)
        } else {
            project.html = htmlInput.text.toString()
        }
        project.css = cssInput.text.toString()
        project.js = jsInput.text.toString()
        project.mode = mode
        project.singleFile = mode == MODE_SINGLE
    }

    // ------------------------------------------------------------------
    // File import — all reading/extraction runs on a background thread
    // ------------------------------------------------------------------

    /** Opens the system document picker — no storage permission needed. */
    private fun pickFile(requestCode: Int, type: String, extraMimeTypes: Array<String>) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            this.type = type
            putExtra(Intent.EXTRA_MIME_TYPES, extraMimeTypes)
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, requestCode)
        } catch (e: Exception) {
            Toast.makeText(this, "No file picker available: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        // Mode-change round trip from ChooserActivity (no file URI involved).
        if (requestCode == REQ_CHANGE_MODE) {
            if (resultCode == RESULT_OK) {
                val newMode = data?.getStringExtra(EXTRA_MODE)
                if (newMode != null && newMode != mode) {
                    applyMode(newMode)
                    collectIntoProject()
                    ProjectStore.save(this, project)
                    scrollView.post { scrollView.scrollTo(0, 0) }
                }
            }
            return
        }
        if (resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        if (requestCode == REQ_ICON_GALLERY) {
            importIconFromUri(uri)
        } else {
            runImport(requestCode, uri)
        }
    }

    private fun runImport(requestCode: Int, uri: Uri) {
        val progress = showProgress("Importing file…", "ফাইল ইমপোর্ট হচ্ছে — একটু অপেক্ষা করুন", R.drawable.ic_download)
        val ctx = applicationContext
        Thread {
            try {
                when (requestCode) {
                    REQ_SINGLE_HTML -> {
                        val name = FileImporter.displayName(ctx, uri)
                        val text = FileImporter.readText(ctx, uri)
                        runOnUiThread {
                            progress.dismiss()
                            applySingleImport(text, name)
                        }
                    }
                    REQ_PART_HTML -> {
                        val name = FileImporter.displayName(ctx, uri)
                        val text = FileImporter.readText(ctx, uri)
                        runOnUiThread {
                            progress.dismiss()
                            applyPartImport(0, text, name, "HTML")
                        }
                    }
                    REQ_PART_CSS -> {
                        val name = FileImporter.displayName(ctx, uri)
                        val text = FileImporter.readText(ctx, uri)
                        runOnUiThread {
                            progress.dismiss()
                            applyPartImport(1, text, name, "CSS")
                        }
                    }
                    REQ_PART_JS -> {
                        val name = FileImporter.displayName(ctx, uri)
                        val text = FileImporter.readText(ctx, uri)
                        runOnUiThread {
                            progress.dismiss()
                            applyPartImport(2, text, name, "JavaScript")
                        }
                    }
                    REQ_ZIP -> {
                        val bytes = FileImporter.readBytes(ctx, uri)
                        val result = ZipImporter.extract(ByteArrayInputStream(bytes))
                        runOnUiThread {
                            progress.dismiss()
                            applyZipImport(result)
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progress.dismiss()
                    importFailed(requestCode, e.message ?: e.toString())
                }
            }
        }.start()
    }

    private fun applySingleImport(text: String, name: String) {
        setFieldText(singleInput, text)
        setFieldText(htmlInput, text)
        // A standalone single file carries its own CSS/JS — clear the tabs
        // so nothing is applied twice if the user later switches mode.
        setFieldText(cssInput, "")
        setFieldText(jsInput, "")
        singleStatus.text = "Loaded: $name — ready to Build.\nএকটাই HTML ফাইল লোড হয়েছে — এখন Build করা যাবে।"
        finishImport()
    }

    private fun applyPartImport(tab: Int, text: String, name: String, kind: String) {
        when (tab) {
            0 -> setFieldText(htmlInput, text)
            1 -> setFieldText(cssInput, text)
            else -> setFieldText(jsInput, text)
        }
        showTab(tab)
        tabsStatus.text = "$kind loaded: $name\n$kind ফাইল তার ট্যাবে বসেছে।"
        finishImport()
    }

    private fun applyZipImport(result: ZipImportResult) {
        if (!result.foundAnything) {
            zipStatus.text = "No .html, .css or .js file found inside that ZIP.\nZIP-এর ভিতরে কোনো HTML/CSS/JS ফাইল পাওয়া যায়নি।"
            Toast.makeText(this, "Nothing importable in that ZIP", Toast.LENGTH_LONG).show()
            return
        }
        if (result.html != null) setFieldText(htmlInput, result.html)
        if (result.css != null) setFieldText(cssInput, result.css)
        if (result.js != null) setFieldText(jsInput, result.js)
        zipImported = true
        applyMode(MODE_ZIP) // reveals the tabs below the ZIP card
        showTab(0)
        zipStatus.text = "Imported: ${result.summary()}\nZIP থেকে ফাইলগুলো নিচের ট্যাবে বসে গেছে — চাইলে এডিটও করতে পারবেন।"
        finishImport()
    }

    private fun importFailed(requestCode: Int, message: String) {
        val text = "Import failed: $message\nইমপোর্ট ব্যর্থ হয়েছে — আবার চেষ্টা করুন।"
        when (requestCode) {
            REQ_SINGLE_HTML -> singleStatus.text = text
            REQ_ZIP -> zipStatus.text = text
            else -> tabsStatus.text = text
        }
        Toast.makeText(this, "Import failed", Toast.LENGTH_LONG).show()
    }

    /** Saves the project after an import and confirms with a toast. */
    private fun finishImport() {
        collectIntoProject()
        ProjectStore.save(this, project)
        Toast.makeText(this, "Import done", Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------------------
    // App logo (gallery / link / remove) — work runs on background threads
    // ------------------------------------------------------------------

    private fun refreshLogoUi() {
        val f = ProjectStore.iconFile(this, project.id)
        val has = f.exists()
        removeLogoButton.visibility = if (has) View.VISIBLE else View.GONE
        if (has) {
            logoStatus.text = "Custom logo set • আপনার লোগো সেট হয়েছে — তৈরি অ্যাপে এই লোগোই যাবে"
            // V1.8: the PNG decode used to run HERE, on the UI thread,
            // during buildEditor — a large logo stalled the editor open.
            // Decode in the background; set the bitmap back on the UI
            // thread only if the activity is alive and the logo file is
            // still the project's icon (not removed/replaced meanwhile).
            val path = f.absolutePath
            Thread {
                val bmp = try {
                    BitmapFactory.decodeFile(path)
                } catch (e: Exception) {
                    null
                }
                if (bmp != null) {
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed &&
                            ProjectStore.iconFile(this, project.id).absolutePath == path &&
                            ProjectStore.iconFile(this, project.id).exists()
                        ) {
                            logoPreview.setImageBitmap(bmp)
                        }
                    }
                }
            }.start()
        } else {
            val t = templateIcon
            if (t != null) logoPreview.setImageBitmap(t)
            logoStatus.text = "Default icon • ডিফল্ট আইকন ব্যবহার হচ্ছে"
        }
    }

    /** Loads the template APK's own launcher icon (the built-app default). */
    private fun loadTemplateIconAsync() {
        Thread {
            try {
                var iconBytes: ByteArray? = null
                assets.open("template.apk").use { input ->
                    ZipInputStream(input.buffered()).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            if (entry.name.contains("mipmap-xxxhdpi") &&
                                entry.name.endsWith("ic_launcher.png")
                            ) {
                                iconBytes = zip.readBytes()
                                break
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }
                }
                val bytes = iconBytes ?: return@Thread
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@Thread
                runOnUiThread {
                    templateIcon = bmp
                    if (!ProjectStore.iconFile(this, project.id).exists()) refreshLogoUi()
                }
            } catch (e: Exception) {
                // Preview tile simply stays blank/default — not critical.
                AppLog.log(this, "EDITOR", "template icon load failed: ${e.javaClass.simpleName}: ${e.message}")
            }
        }.start()
    }

    private fun importIconFromUri(uri: Uri) {
        val progress = showProgress("Loading logo…", "লোগো লোড হচ্ছে — একটু অপেক্ষা করুন", R.drawable.ic_download)
        val ctx = applicationContext
        Thread {
            try {
                val bytes = FileImporter.readBytes(ctx, uri)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("That file is not an image.")
                storeIcon(bmp)
                runOnUiThread {
                    progress.dismiss()
                    refreshLogoUi()
                    Toast.makeText(this, "Logo saved", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progress.dismiss()
                    Toast.makeText(this, "Logo failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun showLogoLinkDialog() {
        val card = Ui.card(this)
        card.addView(Ui.sectionHeader(this, R.drawable.ic_download, "Logo from Link"))
        card.addView(
            Ui.subtitle(this, "ছবির সরাসরি লিংক দিন (PNG বা JPG) • Paste a direct image URL", 13.5f)
        )
        val urlInput = Ui.input(this, "https://example.com/logo.png")
        val urlLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        urlLp.topMargin = Ui.dp(this, 12)
        urlInput.layoutParams = urlLp
        card.addView(urlInput)
        val status = Ui.subtitle(this, "", 13f)
        val statusLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        statusLp.topMargin = Ui.dp(this, 8)
        status.layoutParams = statusLp
        card.addView(status)

        val dialog = AlertDialog.Builder(this).setView(card).create()
        card.addView(Ui.button(this, "Download • ডাউনলোড", R.drawable.ic_download) {
            val url = urlInput.text.toString().trim()
            if (url.isBlank()) {
                status.text = "Enter a URL first • আগে লিংকটা দিন"
            } else {
                status.text = "Downloading… • ডাউনলোড হচ্ছে"
                downloadLogo(url, status, dialog)
            }
        })
        card.addView(Ui.ghostButton(this, "Close", R.drawable.ic_close) { dialog.dismiss() })
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    /** Downloads an image on a background thread; errors stay in the dialog. */
    private fun downloadLogo(urlText: String, status: TextView, dialog: AlertDialog) {
        Thread {
            try {
                val conn = URL(urlText).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 15000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("User-Agent", "APK Builder")
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("Server answered ${conn.responseCode}.")
                }
                val bytes = conn.inputStream.use { input ->
                    val buffer = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = input.read(chunk)
                        if (n < 0) break
                        total += n
                        if (total > 10 * 1024 * 1024) {
                            throw IllegalStateException("Image is too large (max 10 MB).")
                        }
                        buffer.write(chunk, 0, n)
                    }
                    buffer.toByteArray()
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("That link is not an image file.")
                storeIcon(bmp)
                runOnUiThread {
                    if (!isFinishing) {
                        dialog.dismiss()
                        refreshLogoUi()
                        Toast.makeText(this, "Logo saved", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (!isFinishing) {
                        status.text = "Download failed: ${e.message}\nডাউনলোড হয়নি — লিংকটা চেক করে আবার চেষ্টা করুন।"
                    }
                }
            }
        }.start()
    }

    /** Scales the logo down to at most 512px and stores it as the project PNG. */
    private fun storeIcon(bmp: Bitmap) {
        val maxDim = 512
        val scaled = if (bmp.width > maxDim || bmp.height > maxDim) {
            val ratio = maxDim.toFloat() / maxOf(bmp.width, bmp.height)
            Bitmap.createScaledBitmap(
                bmp,
                (bmp.width * ratio).toInt().coerceAtLeast(1),
                (bmp.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bmp
        }
        val f = ProjectStore.iconFile(this, project.id)
        FileOutputStream(f).use { out -> scaled.compress(Bitmap.CompressFormat.PNG, 100, out) }
    }

    // ------------------------------------------------------------------
    // Progress + build
    // ------------------------------------------------------------------

    /** Clean white progress card dialog (same style as the build dialog). */
    private fun showProgress(title: String, subtitle: String, iconRes: Int): AlertDialog {
        val card = Ui.card(this)
        card.addView(Ui.sectionHeader(this, iconRes, title))
        card.addView(Ui.subtitle(this, subtitle, 13.5f))
        val progressBar = android.widget.ProgressBar(this)
        progressBar.isIndeterminate = true
        progressBar.indeterminateTintList = Ui.accentTint()
        val barLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        barLp.topMargin = Ui.dp(this, 16)
        progressBar.layoutParams = barLp
        card.addView(progressBar)
        val dialog = AlertDialog.Builder(this).setView(card).setCancelable(false).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        return dialog
    }

    private fun buildApk() {
        AppLog.log(this, "BUILD", "build started, mode=$mode")
        val progress = showProgress(
            "Building your APK…", "অ্যাপ তৈরি হচ্ছে — কয়েক সেকেন্ড অপেক্ষা করুন", R.drawable.ic_build
        )
        val doc = effectiveDoc()
        val appContext = applicationContext
        val snapshot = project.copy()
        Thread {
            try {
                val result = ApkBuilder.build(appContext, snapshot, doc)
                runOnUiThread {
                    progress.dismiss()
                    AppLog.log(this, "BUILD", "build success: ${result.file.name} (${result.file.length()} bytes)")
                    showBuildResult(result)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progress.dismiss()
                    AppLog.log(this, "BUILD", "build failed: ${e.javaClass.simpleName}: ${e.message}")
                    showBuildError(e.message ?: e.toString())
                }
            }
        }.start()
    }

    /** Build failure as a clean card dialog, same visual language as the result card. */
    private fun showBuildError(message: String) {
        val card = Ui.card(this)
        card.addView(Ui.sectionHeader(this, R.drawable.ic_warning, "Build failed"))
        val msg = Ui.subtitle(this, "$message\n\nবিল্ড ব্যর্থ হয়েছে — কোডটা চেক করে আবার চেষ্টা করুন।")
        val msgLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        msgLp.topMargin = Ui.dp(this, 6)
        msg.layoutParams = msgLp
        card.addView(msg)
        val dialog = AlertDialog.Builder(this).setView(card).create()
        card.addView(Ui.ghostButton(this, "Close", R.drawable.ic_close) { dialog.dismiss() })
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    /**
     * Build-result dialog styled after the benchmark's "Build successful!"
     * page: centred logo tile with a green check badge on its corner, app
     * name bold centred, file name + size small grey centred, then Install
     * (solid green), Share (light mint) and Close (outline).
     */
    private fun showBuildResult(result: ApkBuilder.BuildResult) {
        val savedNote = if (result.downloadsUri != null) {
            "Saved to Downloads/APKBuilder/${result.file.name}"
        } else {
            "Saved inside the app (Downloads copy failed)."
        }
        val sizeKb = result.file.length() / 1024.0
        val sizeText = if (sizeKb >= 1024) {
            String.format(java.util.Locale.US, "%.1f MB", sizeKb / 1024.0)
        } else {
            String.format(java.util.Locale.US, "%.0f KB", sizeKb)
        }

        val card = Ui.card(this)

        // Centred logo tile with a green circle check badge overlapping the corner.
        val tileWrap = android.widget.FrameLayout(this)
        val tileLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
        tileLp.gravity = Gravity.CENTER_HORIZONTAL
        tileWrap.layoutParams = tileLp
        tileWrap.addView(Ui.logoImage(this, 88))
        val badge = LinearLayout(this)
        badge.gravity = Gravity.CENTER
        badge.background = Ui.circle(Ui.ACCENT)
        badge.elevation = Ui.dp(this, 5).toFloat()
        val badgeSize = Ui.dp(this, 30)
        val badgeLp = android.widget.FrameLayout.LayoutParams(badgeSize, badgeSize)
        badgeLp.gravity = Gravity.BOTTOM or Gravity.END
        badge.layoutParams = badgeLp
        badge.addView(Ui.icon(this, R.drawable.ic_check, android.graphics.Color.WHITE, 17))
        tileWrap.addView(badge)
        card.addView(tileWrap)

        fun centred(view: TextView, topMargin: Int) {
            view.gravity = Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = Ui.dp(this, topMargin)
            view.layoutParams = lp
            card.addView(view)
        }

        centred(Ui.title(this, "Build successful!", 23f), 14)
        val appNameView = Ui.title(this, project.appName, 18f)
        centred(appNameView, 4)
        centred(Ui.subtitle(this, "${result.file.name}  •  $sizeText", 13.5f), 6)
        centred(Ui.subtitle(this, "$savedNote\nএবার Install চাপুন, অথবা Share করে পাঠিয়ে দিন।", 13f), 6)

        val dialog = AlertDialog.Builder(this).setView(card).create()
        card.addView(Ui.button(this, "Install", R.drawable.ic_download) {
            dialog.dismiss()
            installApk(result.file)
        })
        card.addView(Ui.secondaryButton(this, "Share", R.drawable.ic_share) {
            dialog.dismiss()
            shareApk(result.file)
        })
        card.addView(Ui.ghostButton(this, "Close", R.drawable.ic_close) {
            dialog.dismiss()
        })
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    private fun installApk(file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Install failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun shareApk(file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share APK"))
        } catch (e: Exception) {
            Toast.makeText(this, "Share failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
