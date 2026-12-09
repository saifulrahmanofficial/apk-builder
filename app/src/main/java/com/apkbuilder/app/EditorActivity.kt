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
import java.io.File

class EditorActivity : Activity() {

    companion object {
        const val EXTRA_PROJECT_ID = "project_id"
    }

    private lateinit var project: Project
    private lateinit var nameInput: EditText
    private lateinit var appNameInput: EditText
    private lateinit var fullscreenBox: CheckBox
    private lateinit var htmlInput: EditText
    private lateinit var cssInput: EditText
    private lateinit var jsInput: EditText
    private lateinit var tabLabel: TextView
    private val tabButtons = mutableListOf<Button>()

    private var currentTab = 0 // 0=HTML 1=CSS 2=JS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val existingId = intent.getStringExtra(EXTRA_PROJECT_ID)
        project = if (existingId != null) {
            ProjectStore.load(this, existingId) ?: newProject()
        } else {
            newProject()
        }

        val root = Ui.root(this)
        val scrollContent = LinearLayout(this)
        scrollContent.orientation = LinearLayout.VERTICAL

        // ---- Header hero: logo + title side by side ----
        val hero = Ui.heroCard(this)
        val heroRow = LinearLayout(this)
        heroRow.orientation = LinearLayout.HORIZONTAL
        heroRow.gravity = android.view.Gravity.CENTER_VERTICAL
        heroRow.addView(Ui.logoImage(this, 52))
        val heroTexts = LinearLayout(this)
        heroTexts.orientation = LinearLayout.VERTICAL
        val heroTextsLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        heroTextsLp.leftMargin = Ui.dp(this, 14)
        heroTexts.layoutParams = heroTextsLp
        heroTexts.addView(Ui.title(this, "App Editor", 24f))
        heroTexts.addView(Ui.subtitle(this, "Code লিখুন, Preview দেখুন, এক ট্যাপে APK বানান", 13.5f))
        heroRow.addView(heroTexts)
        hero.addView(heroRow)
        scrollContent.addView(hero)

        // ---- Settings card ----
        val settingsCard = Ui.card(this, 16)
        settingsCard.addView(Ui.cardTitle(this, "⚙️  App Settings"))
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

        // ---- Code card with segmented tabs ----
        val codeCard = Ui.card(this, 16)
        codeCard.addView(Ui.cardTitle(this, "🧩  Code"))
        codeCard.addView(Ui.subtitle(this, "আপনার HTML / CSS / JavaScript কোড", 13.5f))

        val tabRow = Ui.tabBar(this)
        val tabNames = arrayOf("HTML", "CSS", "JavaScript")
        tabButtons.clear()
        for (i in tabNames.indices) {
            val tabButton = Ui.tabButton(this, tabNames[i]) { showTab(i) }
            tabButtons.add(tabButton)
            tabRow.addView(tabButton)
        }
        codeCard.addView(tabRow)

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
        codeCard.addView(tabLabel)

        htmlInput = Ui.codeInput(this, "Paste your HTML here — a full single HTML file (with <html>…</html>) also works on its own")
        htmlInput.setText(project.html)
        cssInput = Ui.codeInput(this, "Paste your CSS here (without <style> tags)")
        cssInput.setText(project.css)
        jsInput = Ui.codeInput(this, "Paste your JavaScript here (without <script> tags)")
        jsInput.setText(project.js)
        codeCard.addView(htmlInput)
        codeCard.addView(cssInput)
        codeCard.addView(jsInput)
        scrollContent.addView(codeCard)
        showTab(0)

        // ---- Actions card ----
        val actionsCard = Ui.card(this, 16)
        actionsCard.addView(Ui.cardTitle(this, "🚀  Actions"))
        actionsCard.addView(Ui.subtitle(this, "সেভ করুন, দেখুন, তারপর বিল্ড করুন", 13.5f))
        actionsCard.addView(Ui.secondaryButton(this, "💾  Save Project • সেভ করুন") {
            collectIntoProject()
            ProjectStore.save(this, project)
            Toast.makeText(this, "Saved ✓", Toast.LENGTH_SHORT).show()
        })
        actionsCard.addView(Ui.secondaryButton(this, "👁️  Live Preview • লাইভ দেখুন") {
            collectIntoProject()
            ProjectStore.save(this, project)
            val doc = DocCombiner.combine(project.html, project.css, project.js)
            File(cacheDir, "preview.html").writeText(doc)
            startActivity(Intent(this, PreviewActivity::class.java))
        })
        actionsCard.addView(Ui.button(this, "🚀  BUILD APK • অ্যাপ বানান") {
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
            html = "<h1>Hello! 👋</h1>\n<p>Edit this HTML, or paste your own code.</p>\n<button onclick=\"greet()\">Tap me</button>",
            css = "body { font-family: sans-serif; text-align: center; padding: 40px 20px; background: #0b1e3a; color: #fff; }\nbutton { font-size: 20px; padding: 12px 28px; border: none; border-radius: 10px; background: #29b6f6; color: #06283d; }",
            js = "function greet() { alert('It works! 🎉'); }",
            fullscreen = false,
            updatedAt = 0L
        )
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

    private fun collectIntoProject() {
        project.name = nameInput.text.toString().ifBlank { "Untitled Project" }
        project.appName = appNameInput.text.toString().ifBlank { "My App" }
        project.fullscreen = fullscreenBox.isChecked
        project.html = htmlInput.text.toString()
        project.css = cssInput.text.toString()
        project.js = jsInput.text.toString()
    }

    private fun buildApk() {
        // Branded build-progress card (replaces the old system ProgressDialog).
        val card = Ui.card(this)
        card.addView(Ui.title(this, "🚀  Building your APK…", 21f))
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

        val doc = DocCombiner.combine(project.html, project.css, project.js)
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
        card.addView(Ui.title(this, "⚠️  Build failed", 21f))
        val msg = Ui.subtitle(this, "$message\n\nবিল্ড ব্যর্থ হয়েছে — কোডটা চেক করে আবার চেষ্টা করুন।")
        val msgLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        msgLp.topMargin = Ui.dp(this, 6)
        msg.layoutParams = msgLp
        card.addView(msg)
        val dialog = AlertDialog.Builder(this).setView(card).create()
        card.addView(Ui.ghostButton(this, "Close") { dialog.dismiss() })
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }

    private fun showBuildResult(result: ApkBuilder.BuildResult) {
        val savedNote = if (result.downloadsUri != null) {
            "Saved to Downloads/APKBuilder/${result.file.name}"
        } else {
            "Saved inside the app (Downloads copy failed)."
        }

        // Clean build-result card shown inside the dialog.
        val card = Ui.card(this)
        card.addView(Ui.title(this, "✅ APK Ready!", 24f))
        val fileName = TextView(this)
        fileName.text = result.file.name
        fileName.setTextColor(Ui.ACCENT)
        fileName.textSize = 17f
        fileName.typeface = android.graphics.Typeface.DEFAULT_BOLD
        val fileLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        fileLp.topMargin = Ui.dp(this, 8)
        fileName.layoutParams = fileLp
        card.addView(fileName)
        val note = Ui.subtitle(this, "$savedNote\n\nএবার Install চাপুন, অথবা Share করে পাঠিয়ে দিন।")
        val noteLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        noteLp.topMargin = Ui.dp(this, 6)
        note.layoutParams = noteLp
        card.addView(note)

        val dialog = AlertDialog.Builder(this).setView(card).create()
        card.addView(Ui.button(this, "📲  Install") {
            dialog.dismiss()
            installApk(result.file)
        })
        card.addView(Ui.secondaryButton(this, "📤  Share") {
            dialog.dismiss()
            shareApk(result.file)
        })
        card.addView(Ui.ghostButton(this, "Close") {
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
