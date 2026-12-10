# Build Report — APK Builder

## V1.3 (2026-12-10) — benchmark design language: green/mint, vector icons, zero emojis

User direction: keep our system and features exactly as they are, but make
the pages look like the benchmark app "HTML to APK Builder" (Play Store,
com.basitce.htmltoapk — screenshots supplied by the user). Verified from the
full listing inspection: that app uses ZERO emojis anywhere (UI and store
description alike — plain "•" bullets only), one green for every control,
white cards on a very light mint page, colourful project tiles, and a
floating pill bottom bar. DESIGN-ONLY overhaul — no feature changes:
`ApkBuilder.kt` (engine), `FileImporter.kt`, `ProjectStore.kt` and `:shell`
are untouched, and none of the benchmark's features were copied (no AAB, no
keystore manager, no step wizard, no templates, no URL/PDF input). Our
approved logo is unchanged.

**Palette (`Ui.kt` rewritten):** page `#F3F8F4` very light mint; cards pure
white `#FFFFFF`, 24dp radius, soft border `#E1ECE3`, 20dp padding; ONE
primary — deep green `#1E8E4F` (dark-green text variant `#146C3C`, light-mint
fill `#DFF3E6`); text near-black `#1C2A21`, secondary `#5F7166`, hints
`#93A69A`; red kept only for the Delete button. Primary button is now a
SOLID green fill (the old blue gradient helper is gone), secondary buttons
are light-mint with dark-green text, tertiary are white outline. Segmented
HTML/CSS/JS tabs sit on a light-mint track with a solid-green selected pill;
selected code-mode card gets a mint fill + 2dp green border + a check-icon
"Selected" marker. Checkboxes/progress tint use the same green.

**Vector icons (21 new files in `app/src/main/res/drawable/`):** Material-style
24dp single-colour vectors — ic_home, ic_plus, ic_download, ic_share,
ic_folder, ic_eye, ic_check, ic_code, ic_file, ic_zip (+ ic_archive),
ic_save, ic_arrow_back, ic_info, ic_delete, ic_settings, ic_build, ic_close,
ic_warning, ic_chevron_right, ic_lock. New `Ui` helpers `icon()`,
`iconDrawable()`, `sectionHeader()`, `topBar()`, `setModeMark()` tint and
place them; every button factory gained an optional icon parameter. An
automated scan of all `:app` Kotlin sources confirms NO emoji/symbol
characters remain in any UI string (the plain "•" separator used in
bilingual labels is kept — the benchmark uses the same plain bullet).

**Home (`MainActivity` rewritten):** clean "My Projects" header (28sp bold)
+ one small grey helper line + a lock-icon trust line — the old hero card,
logo block, step chips and emoji are gone. ONE solid-green "Create Project"
button with a plus vector icon. Project cards are white with a colourful
54dp square tile (colour picked deterministically per project from
purple/teal/green/orange/blue, white code glyph), bold name, and a small
grey "date • App: name" line; chevron is a vector icon. A FLOATING white
pill bottom navigation bar (rounded-full, soft shadow, 16dp margins) holds
Projects (selected: mint pill highlight + green icon/text), New Project
(plus icon, opens the editor) and About (info icon, opens a clean About
dialog: logo, "APK Builder", Version 1.3, bilingual what-it-does text,
outline Close). Delete dialog uses a delete-icon section header.

**Editor (`EditorActivity`, features unchanged):** top bar with a circular
white back-arrow button + "App Editor" title replaces the hero card. Every
section is a white card with an icon section header (settings gear = App
Settings, download = Import Files, code = Code, wrench = Actions). All three
import options and both code modes (Paste Single HTML Code / Separate tabs)
are restyled in place; mode titles and import buttons lost their emojis for
vector icons. Actions now have exactly ONE solid-green button (BUILD APK,
wrench icon); Save is light-mint with a save icon, Preview is outline with
an eye icon. Build progress and error dialogs are clean white cards with
icon headers. The build-result dialog now mirrors the benchmark's "Build
successful!" page: centred 88dp logo tile with a green circle check badge
overlapping its bottom-right corner, "Build successful!" bold centred, app
name bold centred, "file name • size" small grey centred, saved-location
note, then Install (solid green, download icon), Share (light mint, share
icon), Close (outline). Import status/toast texts and the default sample
project strings are emoji-free too.

**Preview (`PreviewActivity` restyled):** white top bar with circular back
button, green eye vector icon, "Live Preview" title; a matching white bottom
bar with an outline Close button. The WebView behaviour is unchanged.

Versions: `:app` → versionName **1.3** / versionCode **4** in
`app/build.gradle.kts`; workflow release tag/name → v1.3.

### Local verification (fresh directory `~/workspace/apk-builder-verify-v13/`,
### R generated from THIS project's own resources — nothing reused)

| Check | Result |
|---|---|
| aapt2 compile + link of `:app` resources (fresh R.java for `com.apkbuilder.app`, incl. all 21 new vector drawables — all 21 present in the linked APK) | ✅ OK |
| aapt2 compile + link of `:shell` resources (fresh R.java for `com.apkbuilder.shell`) | ✅ OK |
| Standalone Kotlin compile-check of `:app` (android.jar + stdlib + androidx-core classes.jar + real apksig 8.5.2 jar) | ✅ exit 0, **0 errors**, all classes produced incl. redesigned `Ui`, `MainActivity`, `EditorActivity`, `PreviewActivity` |
| Standalone Kotlin compile-check of `:shell` | ✅ exit 0, **0 errors** |
| Emoji/symbol scan of all `:app` Kotlin sources | ✅ no emoji found (only the plain "•" label separator remains) |

Notes (same as V1.1/V1.2): aapt2 link used verification-only manifest copies
with the `package` attribute injected — AGP supplies it from the Gradle
namespace in real builds; project manifests are unchanged. Not done here:
GitHub push + Actions run for V1.3 (left to the parent agent) and on-device
visual test (needs the built APK on a phone).

---

## V1.2 (2026-12-09) — professional LIGHT theme + first-class single-file paste

User verdict on V1.1: the dark-navy colours do not look trustworthy or
professional — "looks like plain HTML". Direction: a clean **white** page with
everything laid out specifically and neatly, benchmarked on top-tier apps
(Google / Material-style light design), and the single-file HTML **paste**
option made prominent (it existed only as a hint on the HTML tab).

**Light design system (`Ui.kt` rewritten, same programmatic approach):**
page background `#F5F6F8` light grey; cards pure white `#FFFFFF` with a
`#D9DEE6` hairline border, 20dp radius, soft 3dp elevation, 18dp padding;
text dark slate `#212B36`, secondary `#5B6B7F`, hints `#8A97A8`; one accent —
trustworthy blue `#1A73E8` (deep `#1557B0`, tint `#E8F0FE`). No gradients on
surfaces, no dark hero: the header is a white card like everything else.
Primary button solid blue/white text 56dp; secondary outlined white/blue;
import buttons light-blue tint with blue text; selected editor tab = solid
blue pill on a light segmented track; chips light-blue tint; code/input
fields light `#F8F9FA` fill with hairline border, dark text; light status bar
with dark icons on all three screens. Bengali subtitles kept everywhere.

**Single-file paste as a first-class option (`EditorActivity`):** the Code
card now opens with "How will you add the code?" and two selectable mode
cards — **📋 Paste Single HTML Code** (one big 18-line field for the whole
document, bilingual instructions) and **🧩 Separate HTML / CSS / JS** (the
existing tabs). Selected card gets a blue tint + 2dp accent border + a
"✓ Selected" marker. The two modes share the HTML content (switching copies
text across, nothing is lost); in single mode the document is used exactly
as pasted (`DocCombiner.combine(html, "", "")`), in tabs mode HTML/CSS/JS
are merged as before — Preview and Build APK call the same `effectiveDoc()`,
so both paths behave identically. The mode is remembered per project via a
new `Project.singleFile` field (JSON `optBoolean(..., false)` — older saved
projects load as tab-mode, unchanged). The V1.1 Import card is untouched and
still fully wired; importing a single `.html` file now also switches the
editor into the Paste Single mode with the file's content in the big field,
and separate-file/ZIP imports switch back to tabs mode.

Untouched: `ApkBuilder.kt` (engine), `FileImporter.kt` logic, `:shell`,
keystore, gradle files except the version bump — `:app` →
versionName **1.2** / versionCode **3** in `app/build.gradle.kts` (where the
version already lived); workflow release tag → v1.2.

### Local verification (fresh directory `~/workspace/apk-builder-verify-v12/`,
### R generated from THIS project's own resources — nothing reused)

| Check | Result |
|---|---|
| aapt2 compile + link of `:app` resources (fresh R.java for `com.apkbuilder.app`) | ✅ OK |
| aapt2 compile + link of `:shell` resources (fresh R.java for `com.apkbuilder.shell`) | ✅ OK |
| Standalone Kotlin compile-check of `:app` (android.jar + stdlib + androidx-core classes.jar + real apksig 8.5.2 jar, fetched fresh from Google Maven into the verify dir) | ✅ exit 0, **0 errors**, all classes incl. redesigned `Ui`, `EditorActivity`, `Project` |
| Standalone Kotlin compile-check of `:shell` | ✅ exit 0, **0 errors** |
| `DocCombiner` JVM harness — single-file doc passes through byte-identical; fragment+CSS+JS still wrapped/merged | ✅ ALL PASSED |

---

## V1.1 (2026-12-09) — file import + design polish

User feedback on V1: the editor only accepted typed/pasted code, which felt
cheap and unprofessional. V1.1 adds a dedicated **Import Files** card in the
editor (between App Settings and Code), with three clearly separated options,
each an inset option sub-card with Bengali + English explanations and large
(54dp) tap targets:

1. **Single HTML File** — document picker loads one complete `.html`/`.htm`
   file into the HTML tab and clears the CSS/JS tabs (its CSS/JS live inside
   the file); the UI text states this behaviour explicitly.
2. **Separate Files** — individual pickers for `.html`, `.css` and `.js`,
   each loading into its matching tab only.
3. **Project ZIP** — picker + `java.util.zip` extraction (no new
   dependencies): prefers `index.html` (shallowest path), concatenates
   multiple `.css`/`.js` files in name order with per-file comment headers,
   handles files in sub-folders and a single standalone HTML inside the ZIP,
   ignores images/`__MACOSX` junk. Import results are shown on the card and
   the project is auto-saved.

Implementation: new `FileImporter.kt` (`FileImporter` + `ZipImporter`,
SAF `ACTION_OPEN_DOCUMENT` — no storage permission needed), new
`Ui.optionCard` / `Ui.optionTitle` / `Ui.importButton` helpers, import card +
`onActivityResult` handling in `EditorActivity`, hero subtitle on
`MainActivity` now mentions file/ZIP import. `ApkBuilder.kt` (the
template-inject-sign engine) is **untouched**. Versions bumped:
`:app` and `:shell` → versionName 1.1 / versionCode 2; the GitHub workflow
release tag bumped to v1.1.

### Local verification (fresh directory `~/workspace/apk-builder-verify-v11/`,
### R generated from THIS project's own resources — nothing copied from other projects)

| Check | Result |
|---|---|
| aapt2 compile + link of `:app` resources (fresh R.java for `com.apkbuilder.app`) | ✅ OK |
| aapt2 compile + link of `:shell` resources (fresh R.java for `com.apkbuilder.shell`) | ✅ OK |
| Standalone Kotlin compile-check of `:app` (android.jar + stdlib + androidx-core classes.jar + real apksig jar) | ✅ 0 errors, all classes produced incl. `FileImporter`, `ZipImporter`, `EditorActivity` |
| Standalone Kotlin compile-check of `:shell` | ✅ 0 errors (deprecation warnings only, same as V1) |
| `ZipImporter` JVM harness — 3 cases: multi-file project ZIP in subfolders, single-HTML ZIP, ZIP with no web files | ✅ ALL PASSED |

Notes: aapt2 link needed a verification-only manifest copy with the
`package` attribute injected (AGP supplies it from the Gradle `namespace` in
real builds; project manifests are unchanged). The build-tools 34
`apksigner.jar` bundles an old apksig without `setAlignmentPreserved`, so —
as in V1 — the standalone apksig jar was used on the compile classpath only;
the Gradle build still resolves apksig 8.5.2 from Maven.

Not yet done: GitHub push + Actions run for V1.1 (left to the parent agent),
on-device test of the pickers.

---

# Build Report — APK Builder V1

## Local verification (this machine, fresh project — nothing copied from earlier projects)

| Check | Result |
|---|---|
| aapt2 compile of `:app` resources | ✅ OK |
| aapt2 link of `:app` manifest + resources (R generated from this project's own resources) | ✅ OK |
| aapt2 link of `:shell` manifest | ✅ OK |
| Standalone Kotlin compile-check of `:shell` (android.jar + kotlin-stdlib) | ✅ 0 errors (deprecation warnings only) |
| Standalone Kotlin compile-check of `:app` (android.jar + stdlib + androidx-core classes.jar + real apksig 8.5.2 jar) | ✅ 0 errors, all classes produced |
| ZipRewriter JVM harness: resources.arsc written STORED, data offset 4-byte aligned | ✅ dataStart=828, aligned4=true |
| apksig JVM harness: sign rewritten template with bundled builder_key.p12 | ✅ signed APK produced |
| Official `apksigner verify` on the harness-signed APK | ✅ "Verifies" — v2 ✅, v3 ✅ |
| `zipalign -c 4` on the harness-signed APK | ✅ Verification successful |

The harness used the aapt2-linked shell APK as a stand-in template; in CI the
real template is the Gradle-built `:shell` debug APK, copied to
`app/src/main/assets/template.apk` by the workflow before `:app` is built.

## Not yet done

- GitHub repo creation + push + Actions run: no GitHub credential is present
  in this environment (see the handoff report). The local git repo is
  committed and ready to push as-is.
- On-device install test of the builder and of a generated app (needs the
  GitHub-built APK, then a phone).
