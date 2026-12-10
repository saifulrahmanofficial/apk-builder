package com.apkbuilder.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.ByteArrayInputStream
import java.io.File

class EditorActivity : Activity() {

    companion object {
        const val EXTRA_PROJECT_ID = "project_id"

        // Document-picker request codes (V1.1 file import).
        private const val REQ_SINGLE_HTML = 1001
        private const val REQ_PART_HTML = 1002
        private const val REQ_PART_CSS = 1003
        private const val REQ_PART_JS = 1004
        private const val REQ_ZIP = 1005
    }

    private lateinit var project: Project
    private lateinit var nameInput: EditText
    private lateinit var appNameInput: EditText
    private lateinit var fullscreenBox: CheckBox
    private lateinit var htmlInput: EditText
    private lateinit var cssInput: EditText
    private lateinit var jsInput: EditText
    private lateinit var singleInput: EditText
    private lateinit var singleContainer: LinearLayout
    private lateinit var tabsContainer: LinearLayout
    private lateinit var modeSingleBox: LinearLayout
    private lateinit var modeTabsBox: LinearLayout
    private lateinit var modeSingleMark: TextView
    private lateinit var modeTabsMark: TextView
    private lateinit var tabLabel: TextView
    private lateinit var importStatus: TextView
    private val tabButtons = mutableListOf<Button>()

    private var currentTab = 0 // 0=HTML 1=CSS 2=JS

    /** V1.2: true = "Paste Single HTML Code" mode; false = separate tabs mode. */
    private var pasteMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.lightStatusBar(this)

        val existingId = intent.getStringExtra(EXTRA_PROJECT_ID)
        project = if (existingId != null) {
            ProjectStore.load(this, existingId) ?: newProject()
        } else {
            newProject()
        }

        val root = Ui.root(this)
        val scrollContent = LinearLayout(this)
        scrollContent.orientation = LinearLayout.VERTICAL

        // ---- Top bar: back arrow + title (benchmark editor style) ----
        scrollContent.addView(
            Ui.topBar(this, "App Editor", "Code লিখুন, Preview দেখুন, এক ট্যাপে APK বানান") { finish() }
        )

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
        fullscreenBox.buttonTintList = Ui.accentTint()
        val fsLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        fsLp.topMargin = Ui.dp(this, 14)
        fullscreenBox.layoutParams = fsLp
        fullscreenBox.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), 0, Ui.dp(this, 2))
        settingsCard.addView(fullscreenBox)
        scrollContent.addView(settingsCard)

        // ---- Import card (V1.1): three clearly separated ways to bring code in ----
        val importCard = Ui.card(this, 16)
        importCard.addView(Ui.sectionHeader(this, R.drawable.ic_download, "Import Files"))
        importCard.addView(Ui.subtitle(this, "ফাইল থেকে কোড আনুন — টাইপ না করেও অ্যাপ বানানো যাবে", 13.5f))

        // Option 1 — one single HTML file (everything inline in that one file).
        val singleBox = Ui.optionCard(this)
        singleBox.addView(Ui.optionTitle(this, "1 · Single HTML File"))
        singleBox.addView(
            Ui.subtitle(
                this,
                "একটাই .html ফাইল সিলেক্ট করুন — CSS ও JavaScript ওই ফাইলের ভিতরেই থাকে। " +
                    "ফাইলটা নিচের “Paste Single HTML Code” মোডে খুলবে।\n" +
                    "One complete .html file — it opens in the “Paste Single HTML Code” mode below, ready to Build.",
                13f
            )
        )
        singleBox.addView(Ui.importButton(this, "Pick Single HTML File • HTML ফাইল নিন", R.drawable.ic_file) {
            pickFile(REQ_SINGLE_HTML, "text/html", arrayOf("text/html", "text/htm", "application/xhtml+xml"))
        })
        importCard.addView(singleBox)

        // Option 2 — separate HTML / CSS / JS files, each into its own tab.
        val partsBox = Ui.optionCard(this)
        partsBox.addView(Ui.optionTitle(this, "2 · Separate Files"))
        partsBox.addView(
            Ui.subtitle(
                this,
                "আলাদা আলাদা ফাইল থাকলে প্রতিটা তার নিজের ট্যাবে যাবে।\n" +
                    "Pick each file on its own — HTML, CSS and JavaScript land in their matching tabs.",
                13f
            )
        )
        partsBox.addView(Ui.importButton(this, "Pick HTML File • HTML নিন", R.drawable.ic_code) {
            pickFile(REQ_PART_HTML, "text/html", arrayOf("text/html", "text/htm", "application/xhtml+xml"))
        })
        partsBox.addView(Ui.importButton(this, "Pick CSS File • CSS নিন", R.drawable.ic_file) {
            pickFile(REQ_PART_CSS, "text/css", arrayOf("text/css"))
        })
        partsBox.addView(Ui.importButton(this, "Pick JavaScript File • JS নিন", R.drawable.ic_code) {
            pickFile(REQ_PART_JS, "text/javascript", arrayOf("text/javascript", "application/javascript"))
        })
        importCard.addView(partsBox)

        // Option 3 — a whole project ZIP.
        val zipBox = Ui.optionCard(this)
        zipBox.addView(Ui.optionTitle(this, "3 · Project ZIP"))
        zipBox.addView(
            Ui.subtitle(
                this,
                "পুরো প্রজেক্টের .zip ফাইল দিন — ভিতরের index.html, CSS আর JS নিজে নিজে ট্যাবে বসে যাবে।\n" +
                    "One .zip with your project — index.html, .css and .js files inside are extracted into the tabs automatically.",
                13f
            )
        )
        zipBox.addView(Ui.importButton(this, "Pick Project ZIP • ZIP ফাইল নিন", R.drawable.ic_zip) {
            pickFile(REQ_ZIP, "application/zip", arrayOf("application/zip", "application/x-zip-compressed"))
        })
        importCard.addView(zipBox)

        importStatus = Ui.subtitle(this, "No file imported yet • এখনো কোনো ফাইল ইমপোর্ট হয়নি", 13f)
        val statusLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        statusLp.topMargin = Ui.dp(this, 12)
        importStatus.layoutParams = statusLp
        importCard.addView(importStatus)
        scrollContent.addView(importCard)

        // ---- Code card: first choose HOW the code is added (V1.2) ----
        val codeCard = Ui.card(this, 16)
        codeCard.addView(Ui.sectionHeader(this, R.drawable.ic_code, "Code"))
        codeCard.addView(Ui.subtitle(this, "আপনার কোড — দুইভাবে দেওয়া যায়, যেটা সুবিধা সেটা বেছে নিন", 13.5f))

        val modeLabel = Ui.label(this, "How will you add the code? • কীভাবে কোড দেবেন?")
        modeLabel.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 2))
        codeCard.addView(modeLabel)

        // Mode A — paste ONE complete single-file HTML document.
        modeSingleBox = Ui.modeOption(this)
        modeSingleBox.addView(Ui.optionTitle(this, "Paste Single HTML Code"))
        modeSingleBox.addView(
            Ui.subtitle(
                this,
                "একটাই পুরো HTML ফাইলের কোড এখানে সরাসরি পেস্ট করুন — CSS ও JavaScript ওই কোডের ভিতরেই থাকে, আলাদা কিছু লাগবে না।\n" +
                    "Paste one complete HTML document (with <html>…</html>) — everything is inside that single file.",
                13f
            )
        )
        modeSingleMark = Ui.modeMark(this)
        modeSingleBox.addView(modeSingleMark)
        modeSingleBox.setOnClickListener { setMode(single = true) }
        codeCard.addView(modeSingleBox)

        // Mode B — separate HTML / CSS / JavaScript tabs.
        modeTabsBox = Ui.modeOption(this)
        modeTabsBox.addView(Ui.optionTitle(this, "Separate HTML / CSS / JS"))
        modeTabsBox.addView(
            Ui.subtitle(
                this,
                "আলাদা আলাদা কোড থাকলে — HTML, CSS আর JavaScript আলাদা ট্যাবে লিখুন বা পেস্ট করুন।\n" +
                    "Write or paste HTML, CSS and JavaScript in their own separate tabs.",
                13f
            )
        )
        modeTabsMark = Ui.modeMark(this)
        modeTabsBox.addView(modeTabsMark)
        modeTabsBox.setOnClickListener { setMode(single = false) }
        codeCard.addView(modeTabsBox)

        // Pane A — the one big single-file field.
        singleContainer = LinearLayout(this)
        singleContainer.orientation = LinearLayout.VERTICAL
        val singleHelp = Ui.subtitle(
            this,
            "নিচের বড় ঘরে পুরো single-file HTML কোডটা পেস্ট করুন — তারপর Preview বা BUILD APK চাপুন, ব্যাস।\n" +
                "Paste the whole file below, then tap Preview or BUILD APK — that's all.",
            13.5f
        )
        val singleHelpLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        singleHelpLp.topMargin = Ui.dp(this, 14)
        singleHelpLp.bottomMargin = Ui.dp(this, 8)
        singleHelp.layoutParams = singleHelpLp
        singleContainer.addView(singleHelp)
        singleInput = Ui.codeInput(
            this,
            "Paste the COMPLETE single HTML file here — from <!DOCTYPE html> or <html> … to </html>"
        )
        singleInput.minLines = 18
        singleContainer.addView(singleInput)
        codeCard.addView(singleContainer)

        // Pane B — the segmented HTML / CSS / JS tabs.
        tabsContainer = LinearLayout(this)
        tabsContainer.orientation = LinearLayout.VERTICAL
        codeCard.addView(tabsContainer)

        val tabRow = Ui.tabBar(this)
        val tabNames = arrayOf("HTML", "CSS", "JavaScript")
        tabButtons.clear()
        for (i in tabNames.indices) {
            val tabButton = Ui.tabButton(this, tabNames[i]) { showTab(i) }
            tabButtons.add(tabButton)
            tabRow.addView(tabButton)
        }
        tabsContainer.addView(tabRow)

        tabLabel = TextView(this)
        tabLabel.setTextColor(Ui.MUTED)
        tabLabel.textSize = 13.5f
        val tabLabelLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        tabLabelLp.topMargin = Ui.dp(this, 10)
        tabLabelLp.bottomMargin = Ui.dp(this, 8)
        tabLabel.layoutParams = tabLabelLp
        tabsContainer.addView(tabLabel)

        htmlInput = Ui.codeInput(this, "Paste your HTML here — page content, or a full HTML document")
        htmlInput.setText(project.html)
        cssInput = Ui.codeInput(this, "Paste your CSS here (without <style> tags)")
        cssInput.setText(project.css)
        jsInput = Ui.codeInput(this, "Paste your JavaScript here (without <script> tags)")
        jsInput.setText(project.js)
        tabsContainer.addView(htmlInput)
        tabsContainer.addView(cssInput)
        tabsContainer.addView(jsInput)
        scrollContent.addView(codeCard)
        showTab(0)
        // Restore the mode this project was saved in (single-file paste vs tabs).
        singleInput.setText(project.html)
        setMode(single = project.singleFile)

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
            File(cacheDir, "preview.html").writeText(doc)
            startActivity(Intent(this, PreviewActivity::class.java))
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
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        hintLp.topMargin = Ui.dp(this, 10)
        buildHint.layoutParams = hintLp
        actionsCard.addView(buildHint)
        scrollContent.addView(actionsCard)

        val scroll = ScrollView(this)
        scroll.addView(scrollContent)
        root.addView(scroll)
        setContentView(root)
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

    /**
     * Switches between "Paste Single HTML Code" and the separate tabs.
     * The single-file field and the HTML tab share the same underlying HTML:
     * switching copies the text across, so nothing the user typed is lost.
     * In single mode the separate CSS/JS tab contents are kept (hidden) but
     * are NOT applied — the single file already contains its own CSS/JS.
     */
    private fun setMode(single: Boolean) {
        if (single == pasteMode && ::singleInput.isInitialized) {
            // Re-tap of the active mode: just refresh styling/visibility.
            applyModeVisibility()
            return
        }
        if (::singleInput.isInitialized && ::htmlInput.isInitialized) {
            if (single) {
                singleInput.setText(htmlInput.text.toString())
            } else {
                htmlInput.setText(singleInput.text.toString())
            }
        }
        pasteMode = single
        applyModeVisibility()
    }

    private fun applyModeVisibility() {
        singleContainer.visibility = if (pasteMode) View.VISIBLE else View.GONE
        tabsContainer.visibility = if (pasteMode) View.GONE else View.VISIBLE
        Ui.styleModeOption(this, modeSingleBox, selected = pasteMode)
        Ui.styleModeOption(this, modeTabsBox, selected = !pasteMode)
        Ui.setModeMark(this, modeSingleMark, pasteMode, "Selected • এটাই সিলেক্ট হয়েছে")
        Ui.setModeMark(this, modeTabsMark, !pasteMode, "Selected • এটাই সিলেক্ট হয়েছে")
    }

    /** The exact document Preview and Build use — identical for both modes. */
    private fun effectiveDoc(): String {
        return if (pasteMode) {
            // One complete file: it is used exactly as pasted, nothing merged in.
            DocCombiner.combine(project.html, "", "")
        } else {
            DocCombiner.combine(project.html, project.css, project.js)
        }
    }

    private fun showTab(index: Int) {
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
    }

    // ---------- V1.1 file import ----------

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
        if (resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            when (requestCode) {
                REQ_SINGLE_HTML -> {
                    val text = FileImporter.readText(this, uri)
                    val name = FileImporter.displayName(this, uri)
                    // A single file belongs in the "Paste Single HTML Code" mode:
                    // switch to it and show the file's content in the big field.
                    setMode(single = true)
                    singleInput.setText(text)
                    htmlInput.setText(text)
                    // Standalone single file: its CSS/JS live inside it, so the
                    // separate tabs are cleared to avoid double-applying styles.
                    cssInput.setText("")
                    jsInput.setText("")
                    finishImport("Single HTML loaded: $name — it is open in “Paste Single HTML Code” mode, ready to Build.\nএকটাই HTML ফাইল লোড হয়েছে — “Paste Single HTML Code” মোডে খোলা আছে, এখন Build করা যাবে।")
                }
                REQ_PART_HTML -> {
                    setMode(single = false)
                    htmlInput.setText(FileImporter.readText(this, uri))
                    showTab(0)
                    finishImport("HTML loaded: ${FileImporter.displayName(this, uri)} — HTML tab\nHTML ফাইল HTML ট্যাবে বসেছে।")
                }
                REQ_PART_CSS -> {
                    setMode(single = false)
                    cssInput.setText(FileImporter.readText(this, uri))
                    showTab(1)
                    finishImport("CSS loaded: ${FileImporter.displayName(this, uri)} — CSS tab\nCSS ফাইল CSS ট্যাবে বসেছে।")
                }
                REQ_PART_JS -> {
                    setMode(single = false)
                    jsInput.setText(FileImporter.readText(this, uri))
                    showTab(2)
                    finishImport("JavaScript loaded: ${FileImporter.displayName(this, uri)} — JavaScript tab\nJS ফাইল JavaScript ট্যাবে বসেছে।")
                }
                REQ_ZIP -> {
                    val bytes = FileImporter.readBytes(this, uri)
                    val result = ZipImporter.extract(ByteArrayInputStream(bytes))
                    if (!result.foundAnything) {
                        finishImport("No .html, .css or .js file found inside that ZIP.\nZIP-এর ভিতরে কোনো HTML/CSS/JS ফাইল পাওয়া যায়নি।")
                        return
                    }
                    setMode(single = false)
                    if (result.html != null) htmlInput.setText(result.html)
                    if (result.css != null) cssInput.setText(result.css)
                    if (result.js != null) jsInput.setText(result.js)
                    showTab(0)
                    finishImport("ZIP imported: ${result.summary()}\nZIP থেকে ফাইলগুলো ট্যাবে বসে গেছে।")
                }
            }
        } catch (e: Exception) {
            finishImport("Import failed: ${e.message}\nইমপোর্ট ব্যর্থ হয়েছে — আবার চেষ্টা করুন।")
        }
    }

    /** Saves the project after an import and reports the outcome on the import card. */
    private fun finishImport(message: String) {
        collectIntoProject()
        ProjectStore.save(this, project)
        importStatus.text = message
        Toast.makeText(this, "Import done", Toast.LENGTH_SHORT).show()
    }

    private fun collectIntoProject() {
        project.name = nameInput.text.toString().ifBlank { "Untitled Project" }
        project.appName = appNameInput.text.toString().ifBlank { "My App" }
        project.fullscreen = fullscreenBox.isChecked
        // In single-file mode the big paste field is the source of the HTML.
        if (pasteMode) {
            htmlInput.setText(singleInput.text.toString())
        }
        project.html = htmlInput.text.toString()
        project.css = cssInput.text.toString()
        project.js = jsInput.text.toString()
        project.singleFile = pasteMode
    }

    private fun buildApk() {
        // Branded build-progress card (replaces the old system ProgressDialog).
        val card = Ui.card(this)
        card.addView(Ui.sectionHeader(this, R.drawable.ic_build, "Building your APK…"))
        card.addView(Ui.subtitle(this, "অ্যাপ তৈরি হচ্ছে — কয়েক সেকেন্ড অপেক্ষা করুন", 13.5f))
        val progressBar = android.widget.ProgressBar(this)
        progressBar.isIndeterminate = true
        progressBar.indeterminateTintList = Ui.accentTint()
        val barLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        barLp.topMargin = Ui.dp(this, 16)
        progressBar.layoutParams = barLp
        card.addView(progressBar)
        val steps = Ui.subtitle(this, "Packing your code  •  Signing  •  Saving to Downloads", 12.5f)
        val stepsLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        stepsLp.topMargin = Ui.dp(this, 10)
        steps.layoutParams = stepsLp
        card.addView(steps)
        val progress = AlertDialog.Builder(this).setView(card).setCancelable(false).create()
        progress.window?.setBackgroundDrawableResource(android.R.color.transparent)
        progress.show()

        val doc = effectiveDoc()
        val appContext = applicationContext
        val snapshot = project.copy()
        Thread {
            try {
                val result = ApkBuilder.build(appContext, snapshot, doc)
                runOnUiThread {
                    progress.dismiss()
                    showBuildResult(result)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progress.dismiss()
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
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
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
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        tileLp.gravity = android.view.Gravity.CENTER_HORIZONTAL
        tileWrap.layoutParams = tileLp
        tileWrap.addView(Ui.logoImage(this, 88))
        val badge = LinearLayout(this)
        badge.gravity = android.view.Gravity.CENTER
        badge.background = Ui.circle(Ui.ACCENT)
        badge.elevation = Ui.dp(this, 5).toFloat()
        val badgeSize = Ui.dp(this, 30)
        val badgeLp = android.widget.FrameLayout.LayoutParams(badgeSize, badgeSize)
        badgeLp.gravity = android.view.Gravity.BOTTOM or android.view.Gravity.END
        badge.layoutParams = badgeLp
        badge.addView(Ui.icon(this, R.drawable.ic_check, android.graphics.Color.WHITE, 17))
        tileWrap.addView(badge)
        card.addView(tileWrap)

        fun centred(view: TextView, topMargin: Int) {
            view.gravity = android.view.Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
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
