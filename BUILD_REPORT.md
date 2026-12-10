# Build Report — APK Builder

## V1.8 (2026-12-10) — built-app launcher name fix + editor open-speed fixes

### 1. The built app now installs under the user's own name (was: "Web App")

**Root cause (found in the shell template, not guessed):**
`shell/src/main/AndroidManifest.xml` carries a **literal**
`android:label="Web App"` on `<application>` (the launcher activity has
no label of its own, so it inherits the application label). Nothing in
the build ever rewrote it — `config.json`'s `appName` only changes the
shell's in-app title bar. The user's V1.7 test proved it end to end:
build succeeded, his custom logo WAS applied, but the installed app sat
in his launcher labelled "Web App" despite App name =
"পোল্যাকান্দি মানবতার স্পন্দন".

**Fix:** new `AxmlLabelPatch` in `IconPatch.kt`, a sibling of the V1.4
`AxmlVersionPatch` (same string-pool-append technique, same fail-safe
contract). `ApkBuilder.build` now runs it on EVERY build (step 3d, after
the version patch, on the freshest manifest bytes) whenever the app
name is non-blank. It repoints the `android:label` attribute of
`<application>` — and of any `<activity>`/`<activity-alias>` that
carries a label — at the project's app name:

* label stored as a **literal string** → repointed at the appended pool
  entry for the name;
* label stored as a **resource reference** (`@string/...`) → the
  attribute's typed value is converted in place to `TYPE_STRING`
  pointing at that pool entry (rawValue set too, as aapt2 stores
  literal labels);
* the name is appended to the pool in the pool's own encoding
  (UTF-8/UTF-16), so Bengali/Unicode names of any length work;
* any structural surprise (no label attribute anywhere, styled pool,
  malformed chunks) returns null and the build keeps the manifest it
  already had — never a broken APK over a name.

### 2. Editor open-speed fixes (saved projects opened with a long delay)

Two concrete main-thread costs on the open path are removed, plus the
interaction stalls they caused with a large pasted project:

* **Logo decode off the UI thread.** `refreshLogoUi()` decoded the
  project's icon PNG with `BitmapFactory.decodeFile` on the UI thread
  during `buildEditor`. It now decodes on a background thread and sets
  the bitmap via `runOnUiThread`, guarded by `isFinishing`/`isDestroyed`
  and by the icon file still being the project's current icon. The
  template-icon path was already background and is unchanged.
* **Deferred code-field loading.** `buildEditor` used to `setText()` all
  four code fields synchronously during `onCreate` — the single field
  TWICE (an eager load plus a duplicate "initial sync" call). With a
  real project (a full poster app, plausibly hundreds of KB of HTML)
  that blocked the first frame for seconds and made every later
  re-layout (e.g. toggling the Fullscreen checkbox) crawl. Now:
  * no code field is setText()ed during `onCreate` at all, and the
    duplicate calls are gone;
  * after the first frame (`editorContainer.post {}`), the field
    visible in the current mode/tab loads;
  * hidden fields load lazily on first show (`showTab`, mode switches
    via `applyMode` — which stages the text through `project` when the
    destination field is not loaded yet);
  * imports mark their fields loaded with the imported text.
  * **Correctness:** `collectIntoProject()` first calls
    `loadAllFields()`, which materialises any not-yet-loaded field from
    the project. It runs only at save/build/preview/mode-change time —
    never on the open path — so Save/Build/Preview see exactly the text
    the pre-V1.8 eager editor held: loaded fields contribute their
    edited text, unloaded fields the project's stored value.
    Byte-identical results, new and existing projects.
* **Console timing lines** (so the phone itself proves the improvement):
  `existing project opened in <X>ms` (onCreate start → end of
  applyMode), `code text loaded: <N> chars in <X>ms` for the largest
  deferred load, and a log-only `fullscreen toggled` listener on the
  checkbox (no behaviour change — the value is still read in
  `collectIntoProject` as before).

**What was NOT changed, honestly:** the editor still builds its full
view tree on open (all cards, all fields exist from the start — only
their *text* is deferred), and with extremely large pasted code (e.g.
HTML with embedded base64 images) Android's text layout can still make
scrolling inside a code box heavy on a low-end phone. V1.8 removes the
open-time and interaction-time main-thread costs we control (icon
decode, synchronous giant setText, duplicate setText); it does not
virtualise the text editor itself.

### Verification (fresh dir `~/workspace/apk-builder-verify-v18/`, R from this project's own resources)

* aapt2 compile + link `:app` and `:shell` — OK.
* Standalone Kotlin compile-check `:app` and `:shell` — exit 0, **0 errors**.
* Emoji scan of all `:app` + `:shell` Kotlin sources — **0 hits**.
* **Label harness** (the real pipeline — inject doc/config → icons →
  version patch → label patch → ZipRewriter → apksig with the real
  builder key — over a real aapt2-linked shell template whose manifest
  matches production: versionCode 1 / versionName 1.0, literal label
  "Web App", no activity label), with appName
  "পোল্যাকান্দি মানবতার স্পন্দন", version 2.5 / code 7, custom icons:
  * baseline badging (template, before patch):
    `application-label:'Web App'`, `versionCode='1' versionName='1.0'`
  * after patch + sign — actual `aapt2 dump badging` lines:
    ```
    package: name='com.apkbuilder.shell' versionCode='7' versionName='2.5' ...
    application-label:'পোল্যাকান্দি মানবতার স্পন্দন'
    ```
  * icons replaced 11/11; `zipalign -c 4` exit 0; `apksigner verify`
    (plain and `--min-sdk-version 24`) exit 0 — "Verified using v2
    scheme: true / v3 scheme: true".
  * a byte-level string-pool parse of the signed APK confirms the
    stored label equals the Bengali name **codepoint for codepoint**
    (28 chars) — not just console rendering.
* **@string-reference case** (template variant whose `<application>`
  AND launcher `<activity>` both use `android:label="@string/app_name"`):
  after patch + sign, badging shows BOTH
  `application-label:'পোল্যাকান্দি মানবতার স্পন্দন'` and
  `launchable-activity: ... label='পোল্যাকান্দি মানবতার স্পন্দন'` —
  the references were converted to the literal name; zipalign and
  apksigner pass as above.
* **Null-safety:** a template with NO label attribute anywhere →
  `AxmlLabelPatch` returns null (original manifest kept); blank app
  name → null; the plain shell link (no version attributes) still →
  `AxmlVersionPatch` null, as in V1.4.
* Harness note (honest): the first harness run appeared to corrupt the
  Bengali name (the pool filled with U+FFFD). Byte-level inspection
  proved the corruption happened BEFORE the patcher — this sandbox's
  JVM starts with an ASCII default charset and mangles non-ASCII
  command-line arguments into U+FFFD (one per UTF-8 byte). The harness
  now reads the name from a UTF-8 file; the patcher itself was never at
  fault, and on Android (always UTF-8) this cannot occur.

## V1.7 (2026-12-10) — TARGETED FIX: editor draw crash (scrollbar NPE), root cause PROVEN by the V1.6 console

The V1.6 in-app console + crash log did exactly what they were shipped
for. On the user's phone, `EditorActivity` logged `buildEditor done`
and `applyMode done — editor shown`, then ~60 ms later crashed during
drawing:

```
java.lang.NullPointerException: Attempt to invoke virtual method
'android.widget.ScrollBarDrawable android.widget.ScrollBarDrawable.mutate()'
on a null object reference
    at android.view.View.onDrawScrollBars(View.java:23871)
    ... at android.widget.ScrollView.draw(...)
```

**Root cause (proven, not guessed):** `Ui.codeInput()` — added in
V1.4 — configured the code EditTexts with
`isVerticalScrollBarEnabled = true`,
`scrollBarStyle = View.SCROLLBARS_INSIDE_INSET` and
`isScrollbarFadingEnabled = false`, but never assigned any scrollbar
thumb/track drawable. On the user's device the framework's
`ScrollBarDrawable` therefore stayed null, and
`View.onDrawScrollBars()` NPE'd on the editor's first draw. The editor
is the only screen containing `codeInput` views, which is why
MainActivity and the Chooser never crashed — and why the same bug
presented as "chooser loops / exits to home" in V1.4/V1.5: the editor
activity died instantly every time it was opened.

**Fix (`Ui.kt`, `codeInput` only):**

* Removed the `scrollBarStyle = View.SCROLLBARS_INSIDE_INSET` line and
  the `isScrollbarFadingEnabled = false` line.
* The scrollbar is now enabled ONLY on API 29+, and only after an
  explicit non-null thumb drawable (new `scrollbarThumb()` helper —
  a small rounded `GradientDrawable` in `Ui.MUTED`) is assigned via
  `verticalScrollbarThumbDrawable`. On API < 29 every scrollbar
  property stays at its framework default.
* Fixed 300dp height, monospace typeface, gravity and the
  parent-touch-intercept listener are unchanged.
* A comment in `codeInput` records why a custom scrollbar style /
  fading must never be set without a thumb drawable.
* Whole-source grep (`:app` + `:shell`) for `scrollBarStyle`,
  `isScrollbarFadingEnabled`, `SCROLLBARS_*` and other scrollbar
  setters: the pattern existed ONLY in `codeInput`; no other
  occurrences to fix.

All V1.6 features (in-app Console, CrashLog, fallback editors, AppLog
points) are unchanged. This diagnosis exists only because V1.6 shipped
the console/crash-log — the phone itself told us the exact exception.

## V1.6 (2026-12-10) — crash-proofing + self-diagnosis (CrashLog, fallback editors, in-app Console)

User report on V1.5: tapping ANY chooser card black-flashes and returns
to My Projects. The V1.5 code in the GitHub repo is byte-identical to the
locally verified source (md5-checked) and compiles clean, so
`EditorActivity` (and possibly `ChooserActivity`) is dying during
`onCreate` **on the user's device, at runtime**, for a reason a full
static code review did NOT find. V1.6 does not guess another fix.
Instead it (1) makes every screen survive an `onCreate` failure with a
working fallback, (2) records fatal crashes to disk, and (3) adds an
in-app console log — so the next failure shows us the exact exception,
on screen, ready to screenshot.

**Honest status: the root cause is still unknown.** It stays unknown
until the user's phone displays the recorded trace / console lines and
he sends us the screenshot. V1.6 is the release that makes that
diagnosis possible while keeping the app usable in the meantime.

### Crash-proofing

* **NEW `CrashLog.kt`** — object with `install()` / `read(context)` /
  `clear(context)`. `install()` sets the default uncaught-exception
  handler: it appends the full stack trace (timestamp, app version,
  thread name; newest first, file capped at ~8 KB) to
  `filesDir/crash_log.txt`, then delegates to the previous handler so
  the process still dies the normal Android way. Recording itself is
  fully try/catch-guarded.
* **NEW `BuilderApp.kt`** — `Application` subclass whose `onCreate`
  stores the instance and calls `CrashLog.install()` before any
  activity starts. Registered in the manifest
  (`android:name=".BuilderApp"`).
* **`MainActivity`** — at the end of `onCreate`, if a stored crash trace
  exists it is shown in an AlertDialog titled "Previous crash • আগের
  ক্র্যাশ": the trace in a scrollable, selectable monospace TextView,
  with "Clear • মুছুন" (deletes the trace) and "Close • বন্ধ" buttons.
  The check itself is try/catch-wrapped — the diagnosis dialog can never
  break the home screen, and normal use is never blocked.
* **`EditorActivity`** — the whole `onCreate` body moved to
  `onCreateImpl()` behind a try/catch. On ANY exception,
  `buildFallbackEditor(e)` builds a minimal but genuinely functional
  editor instead of the activity dying: topBar "App Editor", the caught
  error in red monospace ("Editor error: <class>: <message>"), then
  project name, app name, version name/code, fullscreen toggle and ONE
  fixed-height code box for the full HTML (single-mode semantics —
  `effectiveDoc()` combines it exactly like the real single mode), with
  working Save / Preview / BUILD APK through the existing
  `collectIntoProject()` / `buildApk()` paths. To keep those shared
  paths safe, the fallback assigns EVERY lateinit field they touch:
  `htmlInput` points at the same box as `singleInput`, `cssInput` /
  `jsInput` are unattached EditTexts that preserve the saved CSS/JS,
  and the mode-row / card / status / logo views get hidden dummy
  stand-ins. Mode is forced to `MODE_SINGLE` in the fallback.
* **`ChooserActivity`** — same treatment: body moved to `onCreateImpl()`
  behind try/catch; the fallback shows the error text on top and three
  plain full-width Buttons with the same labels, wired to the same
  `onModePicked()` logic (raw views only — no styled Ui helpers).

### In-app console log (user's explicit request)

* **NEW `AppLog.kt`** — object with `log(context, tag, message)` /
  `read(context)` / `clear(context)`. Each call appends one line
  (`HH:mm:ss.SSS [TAG] message`) to `filesDir/app_log.txt`, capped at
  ~64 KB by trimming the head; an in-memory copy is kept as a fallback.
  ALL file IO is try/catch-wrapped — logging can never crash the app.
* **NEW `ConsoleActivity.kt`** — registered in the manifest
  (`exported=false`). Shows the log in a scrollable monospace TextView
  (auto-scrolled to the newest line), topBar "Console • কনসোল লগ", and
  Refresh • রিফ্রেশ / Copy • কপি (clipboard) / Clear • মুছুন buttons.
* **Entry point** — `MainActivity` has a new "Console • কনসোল লগ"
  secondary button directly under the Create Project button. The
  Projects / New Project / About bottom nav is unchanged.
* **Wired log points** — MainActivity: open, Create Project tap,
  bottom-nav New Project tap. ChooserActivity: opened, card tapped
  (with the mode), fallback shown. EditorActivity: onCreate start
  (mode + new/existing), buildEditor done, applyMode done — editor
  shown, FALLBACK triggered (with the exception), template-icon load
  failure. Build: started / success (file name + size) / failed.
  PreviewActivity: opened. ConsoleActivity: opened. And the
  `CrashLog` handler also mirrors every fatal crash into AppLog with
  tag `CRASH`, so the console shows the crash next to the events that
  led to it.

### How the diagnosis will work

User taps through the app → if a screen fails, either its fallback
opens (error printed on screen) or the crash is recorded → he opens
**Console** from the home screen (or sees the crash dialog on next
launch) → screenshots it → we read the exact exception class, message
and stack frame, and fix the real cause in the next release.

* Versions: `:app` → versionName **1.6** / versionCode **7**; workflow
  release tag/name → v1.6; About dialog says Version 1.6. Everything
  else from V1.5 is untouched.

### Local verification (fresh directory `~/workspace/apk-builder-verify-v16/`,
### R generated from THIS project's own resources — nothing reused)

| Check | Result |
|---|---|
| aapt2 compile + link of `:app` resources (fresh R.java for `com.apkbuilder.app`; verification manifest copy includes `.BuilderApp` and `.ConsoleActivity`) | ✅ OK — `app-linked.apk` produced |
| aapt2 compile + link of `:shell` resources (fresh R.java for `com.apkbuilder.shell`) | ✅ OK — `shell-linked.apk` produced |
| Standalone Kotlin compile-check of `:app` (android.jar + stdlib 2.0.20 + androidx-core classes.jar + real apksig 8.5.2 jar) | ✅ exit 0, **0 errors**, all classes produced incl. new `CrashLog`, `BuilderApp`, `AppLog`, `ConsoleActivity` |
| Standalone Kotlin compile-check of `:shell` | ✅ exit 0, **0 errors** |
| Emoji/symbol scan of all `:app` Kotlin sources (incl. `CrashLog.kt`, `BuilderApp.kt`, `AppLog.kt`, `ConsoleActivity.kt`) | ✅ **0 hits** |

Notes: as in V1.1–V1.5, aapt2 link used verification-only manifest
copies with the `package` attribute injected — AGP supplies it from the
Gradle namespace in real builds; the project manifest itself only gained
the `android:name=".BuilderApp"` attribute and the `.ConsoleActivity`
entry. Not done here: GitHub push + Actions run for V1.6 (left to the
parent agent) and the on-device test — which is precisely the point of
this release: the phone itself will now tell us what is failing on it.

---

## V1.5 (2026-12-10) — BUG FIX: chooser moved to its own activity (ChooserActivity)

User report on V1.4 (with screenshot of the "Create New App" chooser):
tapping **Full HTML File Converter** (top card) looped back to the
chooser/New Project screen instead of opening the editor, and tapping
**HTML, CSS, JS Builder** (middle card) exited to the homepage instead of
opening the editor. The ZIP card was not reported broken.

### Diagnosis — what the trace proved, and what it did not

The whole V1.4 flow was traced line by line: `EditorActivity`
(`buildChooser` / `chooserRow` / `chooseMode` / `applyMode` /
`showEditor` / `showChooser`), `Ui.card` / `Ui.topBar` / `Ui.icon`,
`MainActivity`'s intents, `loadTemplateIconAsync`, and the manifest.

* The card click listeners WERE set correctly: `chooserRow` calls
  `card.setOnClickListener { chooseMode(rowMode) }`, and none of the
  card's children (icon tile `LinearLayout`, title/description
  `TextView`s, chevron `ImageView`) is clickable, so a tap on a card
  should have reached the card's own listener.
* `applyMode()` was traced for both reported modes: for `"single"` it
  copies the HTML-tab text into the single field and toggles section
  visibility; for `"tabs"` (already the current mode) it only toggles
  visibility. No branch of `applyMode`, `chooseMode` or `showEditor`
  calls `finish()`, throws, or re-shows the chooser. `Ui.topBar`'s back
  button is the only `finish()` on that screen and it is a separate
  44dp view above the cards; `Ui.card` installs no click handling of its
  own. `MainActivity` only ever started `EditorActivity`, and the
  manifest declared nothing unusual. `loadTemplateIconAsync` catches
  `Exception` and only ever touches the logo preview.
* **Honest conclusion: no single provable logic bug was found** for the
  two reported taps — as written, the code should have worked. What the
  trace DID establish is the fragile design both symptoms share. V1.4
  put TWO full screens in ONE activity inside ONE `ScrollView`, switched
  by visibility flags plus an `editorOpened` flag, and it built the
  ENTIRE editor (settings, three fixed 300dp code fields pre-filled with
  sample code, logo decoding) even while the chooser was showing, then
  called `applyMode()` BEFORE setting the containers' visibility in
  `onCreate`. In that design, ANY activity recreation while creating a
  project lands the user back on the chooser (a new project always starts
  with the chooser visible) — which is exactly symptom 1 — and any exit
  path out of the activity lands on `MainActivity` — exactly symptom 2.
  The defect is the dual-container state machine, not one line; V1.5
  removes the whole class of failure instead of patching a guess.

### The restructure

* **NEW `ChooserActivity`** — its own lightweight activity that builds
  ONLY the chooser (same V1.3/V1.4 design, same three cards, strings and
  vector icons, moved verbatim from `EditorActivity`). Tapping a card:
  for a new project it starts `EditorActivity` with an
  `EditorActivity.EXTRA_MODE` extra (`"single"` / `"tabs"` / `"zip"`)
  and finishes, so Back from the editor goes home, never back to the
  chooser; when launched for a mode change it instead returns the picked
  mode as its activity result and finishes.
* **`EditorActivity`** — the chooser is GONE: `buildChooser`,
  `chooserRow`, `chooseMode`, `showEditor`, `showChooser`, the
  `chooserContainer` and the `editorOpened` flag are all deleted.
  `onCreate` builds only the editor container, and the mode comes from
  the `EXTRA_MODE` extra (new project, validated against the three mode
  constants) or the saved `project.mode` (existing project). The mode
  row's **Change** button now calls `collectIntoProject()` +
  `ProjectStore.save()` (typed code is preserved on disk first), then
  opens `ChooserActivity` via `startActivityForResult`
  (`EXTRA_FOR_PROJECT_ID` set, request code 1007); `onActivityResult`
  intercepts that request code before the file-picker handling, applies
  the returned mode with the existing `applyMode()` (which copies text
  between the single field and the HTML tab, so nothing is lost),
  collects + saves again, and scrolls to the top. Backing out of the
  chooser changes nothing.
* **`MainActivity`** — Create Project button and bottom-nav New Project
  now open `ChooserActivity`. Project-list cards still open
  `EditorActivity` directly with the project id (saved mode, no
  chooser). About dialog now says Version 1.5.
* **Manifest** — `.ChooserActivity` registered (`exported=false`)
  between MainActivity and EditorActivity.
* Everything else is untouched: per-mode editors, fixed 300dp code
  boxes, background imports, custom logo + version, the build flow, and
  `ApkBuilder.kt` / `IconPatch.kt` / `IconFactory.kt` / `FileImporter.kt`
  / `ProjectStore.kt` / `Ui.kt` / `:shell` are byte-identical to V1.4.
  Versions: `:app` → versionName **1.5** / versionCode **6**; workflow
  release tag/name → v1.5.

### Manual code-trace of the exact user taps (final V1.5 code)

1. **New Project → Full HTML File Converter:** MainActivity button →
   `ChooserActivity` → tap card 1 → `onModePicked("single")` (no
   `EXTRA_FOR_PROJECT_ID`) → `EditorActivity` + `EXTRA_MODE="single"`,
   chooser finishes → editor builds, `applyMode("single")`: single card
   VISIBLE, ZIP/tabs cards GONE, mode row = file icon + "Full HTML File
   Converter". ✔ Editor opens in single mode; there is no chooser left in
   this activity to loop back to.
2. **New Project → HTML, CSS, JS Builder:** same path with `"tabs"` →
   `applyMode("tabs")`: tabs card VISIBLE, single/ZIP GONE, mode row =
   code icon. ✔
3. **New Project → ZIP Project Builder:** same path with `"zip"` →
   `applyMode("zip")`: ZIP card VISIBLE; after a successful ZIP import
   the existing `applyZipImport` → `applyMode(MODE_ZIP)` reveals the tabs
   below it. ✔ (unchanged V1.4 behaviour)
4. **Editor → Change → chooser → another mode:** Change →
   collect + save → `ChooserActivity` for result → tap a different card
   → `setResult(RESULT_OK, EXTRA_MODE)` + finish → editor's
   `onActivityResult(1007)` → `applyMode(newMode)` (text copied across
   fields) → collect + save → editor stays open in the new mode with all
   code intact. Chooser Back (`RESULT_CANCELED`) returns with no change.
   ✔
5. **Existing project from the list:** project card → `EditorActivity` +
   `EXTRA_PROJECT_ID` → mode = saved `project.mode`, no chooser anywhere
   in the path. ✔

### Local verification (fresh directory `~/workspace/apk-builder-verify-v15/`,
### R generated from THIS project's own resources — nothing reused)

| Check | Result |
|---|---|
| aapt2 compile + link of `:app` resources (fresh R.java for `com.apkbuilder.app`; verification manifest copy includes the new `.ChooserActivity`) | ✅ OK — `app-linked.apk` produced |
| aapt2 compile + link of `:shell` resources (fresh R.java for `com.apkbuilder.shell`) | ✅ OK — `shell-linked.apk` produced |
| Standalone Kotlin compile-check of `:app` (android.jar + stdlib 2.0.20 + androidx-core classes.jar + real apksig 8.5.2 jar) | ✅ exit 0, **0 errors**, all classes produced incl. new `ChooserActivity` and the restructured `EditorActivity` |
| Standalone Kotlin compile-check of `:shell` | ✅ exit 0, **0 errors** |
| Emoji/symbol scan of all `:app` Kotlin sources (Python scan incl. `ChooserActivity.kt`) | ✅ **0 hits** |

Notes: as in V1.1–V1.4, aapt2 link used verification-only manifest copies
with the `package` attribute injected — AGP supplies it from the Gradle
namespace in real builds; the project manifest itself is unchanged apart
from the new activity entry. Not done here: GitHub push + Actions run for
V1.5 (left to the parent agent) and an on-device tap test (needs the
built APK on the user's phone — that is the real proof for this fix).

---

## V1.4 (2026-12-10) — chooser start screen, fixed code boxes, no-freeze imports, own logo + version for built apps

User direction (two messages): (1) Tapping New Project must NOT dump all
paste options at once — first a clean start screen with three stacked
options (Full HTML File Converter / HTML, CSS, JS Builder / ZIP Project
Builder, vector icons), each opening the editor configured for that mode
only; code boxes must stay ONE fixed size however much code is pasted
(code scrolls inside the box); the app must never freeze or stick.
(2) Built apps get the user's OWN logo (gallery upload or download from a
link) and their own version name/code. The V1.3 design language is kept
throughout (light mint/white, ONE deep green `#1E8E4F`, vector icons, zero
emojis — scan confirms 0). `:shell` is untouched.

**1) Chooser start screen (`EditorActivity` rewritten).** A new project
opens a "Create New App" step: back-arrow top bar, small grey bilingual
subtitle, and three white menu cards — light-mint rounded-square vector
icon tile (ic_file / ic_code / ic_zip), bold title, one-line grey
description, chevron. Tapping one opens the editor for that mode only:
*single* = App Settings + one full-HTML code box + "Upload .html File"
button in the same card (no tabs, no other imports); *tabs* = App Settings
+ segmented HTML/CSS/JS tabs + the three separate upload buttons (no
single paste box, no ZIP card); *zip* = App Settings + a ZIP card with one
big solid-green upload button and a status/summary line, and after a
successful import the tabs card is revealed below it with the extracted
code, ready to edit. A mode row at the top of the editor (icon tile + mode
name + a pill "Change" button) returns to the chooser; typed code is never
lost (the single field and the HTML tab share their text across switches).
Existing projects open straight into their saved mode. The mode is
persisted as a new `Project.mode` field ("single"/"tabs"/"zip") in
ProjectStore JSON with backward-compatible migration (old projects:
`singleFile=true` → "single", else "tabs"; the legacy `singleFile` flag is
still written, kept in sync: `singleFile == (mode == "single")`). The old
Import card and the in-editor mode-switch cards are gone — their features
live on inside the per-mode sections.

**2) Fixed-size code boxes (`Ui.codeInput`).** Fixed 300dp height for all
four code fields, monospace, vertical scrollbar inside the box (always
visible, `SCROLLBARS_INSIDE_INSET`). An `OnTouchListener` calls
`requestDisallowInterceptTouchEvent(true)` on ACTION_DOWN/MOVE (and
releases on UP/CANCEL), so dragging inside a code box scrolls the CODE,
never the page. The box cannot grow — `minLines` is gone.

**3) No freezes.** Every file import (single/separate/ZIP) now reads and
extracts on a background `Thread` behind the clean progress-card dialog
and applies results via `runOnUiThread` (previously the reads ran inside
`onActivityResult` on the UI thread). The preview file write also moved to
a background thread. Build already ran on a background thread and still
does. No text watchers were added.

**4a) Own logo (`EditorActivity` App Settings + `ProjectStore.iconFile`).**
The settings card shows an "App Logo" section: a 72dp rounded preview tile
(the user's logo when set, otherwise the template APK's own launcher icon,
read out of `assets/template.apk` on a background thread), "Upload from
Gallery" (SAF `image/*` picker; decode + validate + store run in the
background), "Logo from Link" (clean dialog: URL field + Download button;
the download runs on a background thread with in-dialog progress and
in-dialog error messages, 10 MB cap, and the bytes must decode as a bitmap
before anything is saved), and a "Remove Logo" button that appears only
when a custom logo is set. The chosen image is stored per project as PNG
(scaled to at most 512px) at `files/projects/<id>_icon.png`; deleting a
project now deletes its icon too.

**4b) Own version (`Project.versionName` / `versionCode`).** Two new
settings fields (defaults "1.0" / 1), persisted in the project JSON
(backward compatible), and written into `assets/config.json` at every
build.

**4c) Build-time icon replacement (`ApkBuilder` + new `IconFactory` +
`IconPatch`).** When a project has a custom logo, `IconFactory` generates
launcher PNGs from it — centre-crop to square, per-density sizes
(mdpi 48, hdpi 72, xhdpi 96, xxhdpi 144, xxxhdpi 192), a circular-masked
`ic_launcher_round.png`, and an `ic_launcher_foreground.png` on the 108dp
adaptive grid (432px at xxxhdpi) with the image centred in the ~66% safe
zone on transparency. `IconPatch` (pure Kotlin, no Android imports)
replaces template entries under `res/` whose folder is a known-density
`mipmap-*` (suffixes like `-v4` handled) and whose file name is one of the
three launcher names; unknown densities are skipped safely. No custom logo
→ the template entries are byte-identical to before, and any decode failure
falls back to the default icon instead of failing the build.

**4d) Version in the built manifest (`AxmlVersionPatch`, pure Kotlin).**
When a project sets a non-default version, the template's binary
AndroidManifest.xml is patched during the zip rewrite: versionCode (typed
int) is patched in place; versionName is handled by APPENDING the new
string to the AXML string pool (existing indices never move) and pointing
the attribute at it, so any length works. The patcher self-checks its own
output and returns null on any structural surprise (missing attributes,
styled string pool, malformed chunks) — the build then keeps the template
manifest untouched. This is the one authorised change inside the build
path; everything else in `ApkBuilder.kt` is unchanged.

Versions: `:app` → versionName **1.4** / versionCode **5**; workflow
release tag/name → v1.4. The About dialog now says Version 1.4.

### Local verification (fresh directory `~/workspace/apk-builder-verify-v14/`,
### R generated from THIS project's own resources — nothing reused)

| Check | Result |
|---|---|
| aapt2 compile + link of `:app` resources (fresh R.java for `com.apkbuilder.app`) | ✅ OK |
| aapt2 compile + link of `:shell` resources (fresh R.java for `com.apkbuilder.shell`) | ✅ OK |
| Standalone Kotlin compile-check of `:app` (android.jar + stdlib + androidx-core classes.jar + real apksig 8.5.2 jar) | ✅ exit 0, **0 errors**, all classes incl. rewritten `EditorActivity`, `IconPatch`, `AxmlVersionPatch`, `IconFactory` |
| Standalone Kotlin compile-check of `:shell` | ✅ exit 0, **0 errors** |
| Emoji/symbol scan of all `:app` Kotlin sources | ✅ **0 hits** |
| Icon + version JVM harness — the REAL `IconPatch` / `AxmlVersionPatch` / `ZipRewriter` + apksig signing with the real builder key, over a real aapt2-linked template whose manifest carries versionCode=1 / versionName="1.0", with PIL-generated icons built to the same spec as `IconFactory` | ✅ **ALL PASSED** (details below) |

Harness details: icons replaced **11/11** template entries (5 launcher +
5 round + 1 foreground — only xxxhdpi ships a foreground); every replaced
entry in the signed APK is byte-identical to the generated PNG, with exact
per-density dimensions (48/72/96/144/192), transparent corners on the round
icons, and a 432×432 foreground with transparent corners and the image
centred. `aapt2 dump badging` on the signed APK reports
**versionCode='7' versionName='9.9'** (patched from 1 / "1.0"), and a
second run with a long name reports **versionCode='42'
versionName='10.25.3-beta-longname'** — the string-pool append works for
any length. `zipalign -c 4` passes on both. `apksigner verify` passes with
`--min-sdk-version 24`; a plain `apksigner verify` complains only because
the aapt2 stand-in template has no `<uses-sdk>` element (the real
Gradle-built template has minSdk 24 injected by AGP, and ApkBuilder signs
with minSdk 24) — a stand-in artifact, not a product issue. Null-safety
test: patching the plain shell manifest (no version attributes at all)
returns null, leaving the manifest untouched. IconFactory's Android-Bitmap
generation itself cannot run on a JVM (android.graphics is stubbed there);
it is compile-checked, and the zip-level replacement it feeds was verified
end-to-end as described. Not done here: GitHub push + Actions run for V1.4
(left to the parent agent) and on-device visual test (needs the built APK
on a phone).

---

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
