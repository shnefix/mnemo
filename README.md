<div align="center">

<img src="docs/images/logo.svg" width="120" alt="Mnemo logo">

# Mnemo

**Remember everything you learn.**
A spaced-repetition flashcard app built on Anki's proven FSRS scheduler,
with a dark, colourful, swipe-first design. One codebase for Android and desktop.

[![Latest release](https://img.shields.io/github/v/release/shnefix/mnemo?label=download&color=FF6A4D&style=for-the-badge)](https://github.com/shnefix/mnemo/releases/latest)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose_Multiplatform-C9B8FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Scheduler](https://img.shields.io/badge/scheduler-FSRS--6-D4F25A?style=for-the-badge&labelColor=17182B)
![Platforms](https://img.shields.io/badge/Android_%C2%B7_Desktop-17182B?style=for-the-badge&logo=android&logoColor=D4F25A)

<br>

<img src="docs/images/today.png" width="24%" alt="Today screen">
<img src="docs/images/review-answer.png" width="24%" alt="Reviewing a card">
<img src="docs/images/decks.png" width="24%" alt="Decks">
<img src="docs/images/stats.png" width="24%" alt="Stats">

</div>

---

## ✨ Highlights

|  |  |
|---|---|
| 🧠 **FSRS-6 scheduling** | The same modern algorithm as Anki, with learning steps, per-deck retention targets, presets, load balancing and easy days. |
| 👆 **Swipe to grade** | Swipe left for *Again*, right for *Good*, or tap the four colour-coded buttons. Undo is always one tap away. |
| ✍️ **Many ways to answer** | Classic, Type the answer, Speak, dictation and multiple-choice buttons, plus a stealth mode for reading a deck with the answers showing. |
| 🗂️ **Decks your way** | Sub-decks, six note types plus your own, cloze, image occlusion, study modes that show only the decks you pick, and custom study. |
| 📚 **Ready-made decks** | Download English, German, AI & ML and book decks from the built-in catalog, or import any Anki `.apkg`. |
| 📈 **See your progress** | Today screen with streak and daily goal, a weekly recap, true retention, a review heatmap and a knowledge graph. |
| 🔄 **Sync & safety** | Google sync between phones, daily automatic backups, zip backups, an error log and self-updates from GitHub releases. |
| 📷 **Photo to cards** | Snap a page and get flashcards, using your own Anthropic API key (the only AI feature, and fully optional). |

## 📱 Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/images/today.png" width="220"><br><sub><b>Today</b>: what's due, streak and recap</sub></td>
    <td align="center"><img src="docs/images/review-answer.png" width="220"><br><sub><b>Review</b>: grade with a swipe or a tap</sub></td>
    <td align="center"><img src="docs/images/review-choice.png" width="220"><br><sub><b>Choices</b>: answer with buttons</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/decks.png" width="220"><br><sub><b>Decks</b>: sub-decks and mastery</sub></td>
    <td align="center"><img src="docs/images/deck.png" width="220"><br><sub><b>A deck</b>: answer modes and tools</sub></td>
    <td align="center"><img src="docs/images/mode-editor.png" width="220"><br><sub><b>Study modes</b>: pick the decks to study</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/stats.png" width="220"><br><sub><b>Stats</b>: retention and heatmap</sub></td>
    <td align="center"><img src="docs/images/browse.png" width="220"><br><sub><b>Browse</b>: powerful card search</sub></td>
    <td align="center"><img src="docs/images/editor.png" width="220"><br><sub><b>Add cards</b>: typed, or from a photo</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/onboarding.png" width="220"><br><sub><b>Welcome</b>: start with a starter deck</sub></td>
    <td align="center"><img src="docs/images/settings.png" width="220"><br><sub><b>Settings</b>: theme, reminders, sync</sub></td>
    <td></td>
  </tr>
</table>

### 🖥️ On the desktop

<p align="center">
  <img src="docs/images/desktop-today.png" width="49%" alt="Desktop Today">
  <img src="docs/images/desktop-review-answer.png" width="49%" alt="Desktop review">
</p>
<p align="center">
  <img src="docs/images/desktop-stats.png" width="49%" alt="Desktop stats">
  <img src="docs/images/desktop-browse.png" width="49%" alt="Desktop browse">
</p>

## 📥 Install

**Android:** download the latest `mnemo-<n>.apk` from
[**Releases**](https://github.com/shnefix/mnemo/releases/latest) and open it. After that, Mnemo
tells you when an update is out and installs it for you.

**Desktop:** run it from source (below).

## ⌨️ Keyboard shortcuts

| Key | Action | Key | Action |
|---|---|---|---|
| `Space` | Show answer | `1`–`4` | Again / Hard / Good / Easy |
| `U` | Undo | `E` | Edit card |
| `S` | Suspend | `B` | Bury |
| `Ctrl+1`–`7` | Flag | `I` | Card info |
| `A` | Add card | `Esc` | Leave review |

<details>
<summary><b>🔎 Browse search syntax</b></summary>

<br>

`tag:x deck:y is:due is:new is:learn is:review is:suspended is:leech "phrase" -excluded`,
plus `flag:1 rated:7:1 added:3 edited:2 introduced:1 prop:ivl>=10 prop:due=1 note:Basic card:2 nid:… cid:…`.
Long-press to select several cards and tag, move, suspend, reset, delete, flag, set a due
date, reposition or find and replace. The tools menu finds duplicates.

</details>

<details>
<summary><b>📖 Using it in more detail</b></summary>

<br>

- **Built-in decks**: English (B1–B2, with real photos of everyday things), English B2 practice,
  German A0/A1, and **AI & ML** (history, people, landmark papers, formulas, diagrams with image
  occlusion, code and tools), with its topics as a concept map on the Graph. Photo credits are in
  [CREDITS.md](docs/CREDITS.md).
- **Decks**: `New deck` accepts `German::Vocab::A1` to nest. Each deck has FSRS settings
  (desired retention, daily limits, learning steps, leech threshold, review mode, new-card order,
  burying siblings, load balancing and easy days) and can share them through a named preset.
  *Custom study* on a deck page: forgotten cards, review ahead, extra new cards, preview, or a search.
- **Add cards** (`+`): Basic, Basic + Reversed, Cloze (`{{c1::text}}`; select a word and press
  *Cloze*), Type-the-answer, Image occlusion, and your own note types (Settings › Note types:
  fields and `{{Field}}` templates). Fields take light Markdown; the pin keeps a field's text for
  the next note.
- **Graph**: create concepts, link cards, connect concepts (related / prerequisite / part of).
  A node's colour is the mean recall probability of its cards.
- **Import / export**: Anki `.apkg` both ways (decks, cards, scheduling, review history, media,
  flags, image occlusion), CSV (`front,back,tags`), Markdown folders and JSON backups.

</details>

---

## 🛠️ Development

Requirements: a JDK (any recent one; Gradle downloads a JDK 21 toolchain for compilation).

```bash
make dev        # desktop app (./gradlew :composeApp:run)
make test       # scheduler, parsers, repositories, end-to-end review flow
make lint       # ktlint
```

The database lives in the platform app-data folder (`~/.local/share/Mnemo/mnemo.db` on Linux).
Set `MNEMO_DB=/path/to/file.db` to use another one.

<details>
<summary><b>🤖 Android</b></summary>

<br>

The Android target builds when an Android SDK is present (`ANDROID_HOME` or
`local.properties` with `sdk.dir=`). Then:

```bash
make android      # ./gradlew :composeApp:assembleDebug
make phone        # fast R8 release build onto the connected phone (app.mnemo)
make phone-test   # on-device tests (./gradlew :composeApp:connectedDebugAndroidTest)
```

The debug build installs as its own app, `app.mnemo.debug` ("Mnemo (test)"), next to the real
`app.mnemo` rather than over it. It has its own database and prefs, no Google sync and no
self-update, so the on-device tests can never read, change or delete the decks in the real app.
Gradle uninstalls it after `make phone-test`.

Releases: `scripts/release.sh "change one" "change two"` builds the APK and publishes GitHub
release `v<commit count>`; each argument becomes a line under *What's new* in the app.

</details>

<details>
<summary><b>🧮 Scheduling</b></summary>

<br>

FSRS-6 with the published default parameters, ported from the reference implementation
(`open-spaced-repetition/py-fsrs`) in `domain/scheduler/Fsrs.kt` and pinned by `FsrsTest`.
Learning and relearning steps follow py-fsrs semantics.

</details>

<details>
<summary><b>🗄️ Database migrations</b></summary>

<br>

The schema is `composeApp/src/commonMain/sqldelight/**/*.sq`; `databases/<n>.db` are snapshots
of every released schema version and `verifyMigrations` runs against them. To change the schema:
edit the `.sq` files, add `src/commonMain/sqldelight/<n>.sqm` with the `ALTER`/`CREATE`
statements that take version `n` to `n+1`, then run
`./gradlew :composeApp:generateCommonMainMnemoDatabaseSchema` to write the new snapshot. Both
drivers apply pending migrations on open.

</details>

### 📂 Project layout

```
composeApp/src/
  commonMain/kotlin/app/mnemo/
    domain/       models, scheduler (FSRS + steps), cloze parser, search, review session
    data/         SQLDelight mappers, repositories, import/export, sync, backups
    ui/           theme, adaptive shell (phone tab bar / desktop sidebar), screens
    di/           AppGraph: hand-wired dependencies
  commonMain/sqldelight/   schema + queries
  androidMain/ desktopMain/ jvmSharedMain/   platform code
  seedDecks/               built-in and catalog decks
  commonTest/ desktopTest/ androidInstrumentedTest/   tests
catalog/          downloadable deck catalog (make catalog)
docs/             progress notes, photo credits, README images
firebase/         Firestore rules
scripts/          release, deck builders (seed/), catalog covers, daily quiz
```

Screenshots come from `ScreenshotTest`
(`./gradlew :composeApp:desktopTest --tests app.mnemo.ScreenshotTest`, output in
`composeApp/build/screens/`). See [PROGRESS.md](docs/PROGRESS.md) for what's done and the known gaps.

<div align="center">
<br>
<sub>Made with 🧡 and a lot of reviews.</sub>
</div>
