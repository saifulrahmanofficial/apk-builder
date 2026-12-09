package com.apkbuilder.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var listContainer: LinearLayout
    private lateinit var emptyCard: LinearLayout
    private var projects: List<Project> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.lightStatusBar(this)

        val root = Ui.root(this)

        // ---- Hero header: logo, brand title, steps, trust line ----
        val hero = Ui.heroCard(this)
        hero.addView(Ui.logoImage(this, 84))
        val heroTitle = Ui.title(this, "APK Builder", 30f)
        val titleLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        titleLp.topMargin = Ui.dp(this, 12)
        heroTitle.layoutParams = titleLp
        hero.addView(heroTitle)
        val heroSub = Ui.subtitle(
            this,
            "Single HTML ফাইলের পুরো কোড paste করুন, আলাদা HTML / CSS / JavaScript লিখুন — অথবা ফাইল / প্রজেক্ট ZIP ইমপোর্ট করুন\nTurn your code into a real Android app — right on this phone."
        )
        val subLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        subLp.topMargin = Ui.dp(this, 6)
        heroSub.layoutParams = subLp
        hero.addView(heroSub)

        // How-it-works steps as pills.
        val steps = LinearLayout(this)
        steps.orientation = LinearLayout.HORIZONTAL
        val stepsLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        stepsLp.topMargin = Ui.dp(this, 14)
        steps.layoutParams = stepsLp
        val stepTexts = arrayOf("1 · Paste Code", "2 · Preview", "3 · Build APK")
        for ((i, stepText) in stepTexts.withIndex()) {
            val chip = Ui.chip(this, stepText)
            val chipLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            if (i > 0) chipLp.leftMargin = Ui.dp(this, 8)
            chip.layoutParams = chipLp
            steps.addView(chip)
        }
        hero.addView(steps)

        val trust = TextView(this)
        trust.text = "🔒  100% offline  •  No server needed  •  Your code never leaves your phone"
        trust.setTextColor(Ui.MUTED)
        trust.textSize = 12.5f
        val trustLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        trustLp.topMargin = Ui.dp(this, 12)
        trust.layoutParams = trustLp
        hero.addView(trust)
        root.addView(hero)

        root.addView(Ui.button(this, "＋  New Project  •  নতুন প্রজেক্ট") {
            val intent = Intent(this, EditorActivity::class.java)
            startActivity(intent)
        })

        // ---- Section heading ----
        val section = Ui.label(this, "MY PROJECTS  •  আমার প্রজেক্ট")
        section.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 2))
        root.addView(section)

        // ---- Scrollable project cards ----
        val scroll = ScrollView(this)
        val scrollLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        )
        scrollLp.topMargin = Ui.dp(this, 8)
        scroll.layoutParams = scrollLp
        listContainer = LinearLayout(this)
        listContainer.orientation = LinearLayout.VERTICAL
        scroll.addView(listContainer)
        root.addView(scroll)

        // Empty state lives inside the scroll area as a soft card.
        emptyCard = Ui.card(this, 4)
        val emptyIcon = TextView(this)
        emptyIcon.text = "📂"
        emptyIcon.textSize = 34f
        emptyIcon.gravity = Gravity.CENTER
        emptyCard.addView(emptyIcon)
        val emptyText = Ui.subtitle(
            this,
            "No projects yet. Tap “New Project” to create your first app.\nএখনো কোনো প্রজেক্ট নেই — New Project চাপুন।",
            16f
        )
        emptyText.gravity = Gravity.CENTER
        val emptyLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        emptyLp.topMargin = Ui.dp(this, 8)
        emptyText.layoutParams = emptyLp
        emptyCard.addView(emptyText)

        setContentView(root)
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

    /** One strong project card: icon tile + name/app name + open hint. */
    private fun projectCard(project: Project, topMargin: Int): LinearLayout {
        val card = Ui.card(this, topMargin)
        card.orientation = LinearLayout.HORIZONTAL
        card.gravity = Gravity.CENTER_VERTICAL

        val tile = TextView(this)
        tile.text = "📱"
        tile.textSize = 24f
        tile.gravity = Gravity.CENTER
        tile.background = Ui.rounded(Ui.SURFACE_HIGH, 14, Ui.BORDER)
        val tileSize = Ui.dp(this, 54)
        tile.layoutParams = LinearLayout.LayoutParams(tileSize, tileSize)
        card.addView(tile)

        val texts = LinearLayout(this)
        texts.orientation = LinearLayout.VERTICAL
        val textsLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        textsLp.leftMargin = Ui.dp(this, 14)
        texts.layoutParams = textsLp

        val name = TextView(this)
        name.text = project.name
        name.setTextColor(Ui.TEXT)
        name.textSize = 19f
        name.typeface = android.graphics.Typeface.DEFAULT_BOLD
        texts.addView(name)

        val appLine = TextView(this)
        appLine.text = "App: ${project.appName}"
        appLine.setTextColor(Ui.MUTED)
        appLine.textSize = 14.5f
        texts.addView(appLine)

        val hint = TextView(this)
        hint.text = "Tap to open  •  Long-press to delete"
        hint.setTextColor(Ui.FAINT)
        hint.textSize = 12.5f
        val hintLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        hintLp.topMargin = Ui.dp(this, 3)
        hint.layoutParams = hintLp
        texts.addView(hint)
        card.addView(texts)

        val chevron = TextView(this)
        chevron.text = "›"
        chevron.setTextColor(Ui.ACCENT)
        chevron.textSize = 30f
        chevron.gravity = Gravity.CENTER
        card.addView(chevron)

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
        card.addView(Ui.title(this, "🗑️  Delete project?", 21f))
        val msg = Ui.subtitle(
            this,
            "“${project.name}” will be permanently deleted.\nপ্রজেক্টটা স্থায়ীভাবে মুছে যাবে।"
        )
        val msgLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        msgLp.topMargin = Ui.dp(this, 6)
        msg.layoutParams = msgLp
        card.addView(msg)

        val dialog = AlertDialog.Builder(this).setView(card).create()
        card.addView(Ui.dangerButton(this, "Delete") {
            dialog.dismiss()
            ProjectStore.delete(this, project.id)
            refresh()
        })
        card.addView(Ui.ghostButton(this, "Cancel") {
            dialog.dismiss()
        })
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
    }
}
