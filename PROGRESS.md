# Progress

## Done — Template sync, error log coverage, smaller files (6 Dec 2026)

- **Note type edits sync**: note types carry a `uid` and `updated_at` (schema v4, `3.sqm`). In a
  sync the side edited last wins for name, fields and templates; cards follow their template by
  name (a template removed or moved on one phone is removed or moved on the other), and new
  templates get their cards. Types made on both phones before uids converge on one uid.
  Test: `SyncMergeTest.templateEditsOnOnePhoneReachTheOther`.
- **Error log coverage**: `Result.logged(where)` (`platform/ErrorLog.kt`) writes a failure to
  Settings › Error log. Used by cloud sync, the daily cloud copy, the backup copy outside the
  app, every import / export / restore button, the deck catalog and reading the deck trash.
  "Back up now" says "Backup failed" instead of "Nothing to back up yet" when it fails.
- **Smaller files**: `ui/review/ReviewScreen.kt` (was ~1,900 lines) is split into
  `ReviewScreen` (screen, top bar, toast), `ReviewCard` (card, swipe), `ReviewAnswer` (answer,
  choices, Arabic, listen, typed feedback, Markdown helpers), `ReviewGrades`, `ReviewStealth`
  and `ReviewFinished`. Settings' groups and rows, account / cloud copies and the updates / AI
  sections moved to `SettingsComponents`, `AccountSettings` and `MoreSettings`.
- `design/` (audit screenshots, mock-ups) is gitignored.

## Done — Modes, stealth, catalog, recap (3–6 Dec 2026)

- **Deck catalog** (`data/catalog/DeckCatalog.kt`, `catalog/`): decks are downloaded instead of
  built into the app. Decks › Get decks shows a 3×3 grid of tiles (more scroll); a tile downloads
  or updates its deck. Published: English (B1–B2), English B2 practice, German A0 and A1, AI & ML,
  AI Engineering (Chip Huyen), Polite English (8 sub-decks), Hands-On LLMs (218 cards, one
  sub-deck per chapter). Book decks share one generator, `scripts/seed/book_deck.py`.
- **Study modes** (`domain/review/StudyModes.kt`, `ui/today/ModeSheet.kt`): a button on Today
  opens a sheet to study General or a saved set of decks. In a mode Decks shows only the mode's
  decks (and sub-decks) unless you ask for all; other decks stay listed on Today. Modes can have
  their own reminder; deleting one offers Undo.
- **Quick focus, deck pause** (`DeckPause.kt`), a slipping-deck tip and a daily goal ring on Today.
- **Stealth** (`CustomStudy.Stealth`): read a deck with the answers already showing, no grading
  and nothing rescheduled. Page back and forth, or jump to a card number or a chapter (sub-deck).
- **Review**: swipe all four ways to grade (left Again, right Good, up Easy, down Hard) with a
  card-stack look in the grade colours, a pill while dragging and a haptic tick; no double
  grading on fast taps; grading uses the stored card so Browse edits are kept. Session summary:
  cards, minutes, percent right, streak and how many come back soon.
- **Weekly recap** (`domain/stats/WeeklyRecap.kt`) on Today, Monday to Wednesday.
- **Photo to cards** (`ui/editor/PhotoCards.kt`, `platform/Ai.kt`): turns a photo into cards with
  Claude, using your own Anthropic API key (Settings › AI).
- **Update sheet** (`ui/update/`): version jump, size, what's new from every release since yours,
  progress with time left, resume after a cut-off download, hide, cancel, skip a version.
- **Safety**: automatic backups keep 7 and also run from the daily alarm; the backup file is a
  zip with media (`FullBackup`); settings are written atomically; Settings › Error log; Undo after
  deleting a deck, resetting cards or deleting a mode. The reminder receiver is not exported.

## Done — Review fixes and Arabic help (3 Dec 2026)

- **Today** (phone): no "Ready for today?" heading; the page starts with Due now.
- **Deck search**: typing no longer jumps the cursor to the start (`MnemoTextField(String)` re-created
  its state on every key, so "eng" became "gne"); matches every word in any order, ignoring
  punctuation (`searchDecks`), own-name matches first.
- **Listen** reads only the big green answer line (button under it), not the whole card; dictation
  cards keep "Listen again". Text is cleaned for the voice (`spokenText`: no `**`, `#`, emoji).
- **German audio**: a deck without a language takes its parent's, else a guess from the top deck's
  name; Android picks de-DE and the best installed offline voice; a card with no language goes
  back to English instead of keeping the last card's voice.
- **AI quiz off**: `DailyQuiz.ENABLED = false` hides the Today banner; the "Mnemo daily quiz"
  scheduled task is paused. Turn both back on to bring it back.
- **Choices** (`domain/cards/Choices.kt`): "*say / tell?*", "der, die or das?" and
  "(with der / die / das)" leave the question and become buttons (keys 1–4); the right one turns
  green, a wrong pick red, and the grade is suggested. Typed-answer cards check the pick as typed.
- **Arabic** (`domain/language/ArabicGloss.kt`): an عربي button under the answer of English cards
  whose word is one of ~480 listed hard words (vocabulary, idioms, phrasal verbs, linking words,
  confusing pairs, key grammar); easy and picture cards get no button.
- Tests: `ChoicesTest`; screenshots `review-choice-*`.

## Done — AI & ML deck and English photos (24 Nov 2026)

- **AI & ML deck** (`data/seed/AiDeck.kt`, `AiDeckContent.kt`): 11 sections, about 370 cards —
  history (with "put in order" cards), people, landmark papers, failures & ethics, confusable pairs,
  formulas (cloze), diagrams (image occlusion over 11 drawn diagrams, `scripts/seed/ai_diagrams.py`),
  what's wrong?, numbers, code (PyTorch / scikit-learn / NumPy / Hugging Face) and tools. Cards carry
  `ml-<topic>` tags; `AiDeck.syncGraph` builds an 18-topic concept map with prerequisites.
- **English "9. Name it (photos)"** (English deck version 8): 102 real photos of everyday things in
  seven categories, from Wikimedia Commons (free licences, credited on each card and in CREDITS.md;
  `scripts/seed/english_photos.py`). Bundled pictures are copied to the media folder on install
  (`SeedMedia`).
- Tests: `AiDeckTest`.

## Done — Anki parity (24 Nov 2026)

- **Bury siblings**: one card per note a day for new cards and reviews (deck settings, on by
  default); answering buries the note's other cards until tomorrow; undo brings them back.
- **New-card order**: in order added or random (stable for the day); **Reposition** and
  **Set due date** (`0`, `3`, `1-7`, `30!`) in Browse.
- **Flags** 1–7 (schema v3, `2.sqm`): `Ctrl+1–7` in review, Browse filter and `flag:` search.
- **Card info** (`I` in review, Info in Browse): stats and the full review history.
- **Custom study** (`domain/review/CustomStudy.kt`): forgotten, ahead, extra new, preview (changes
  nothing) and study-by-search with or without rescheduling — a one-off session, no filtered deck.
- **Export** `.apkg` (Anki schema 11, with or without scheduling) and CSV (`data/io/ApkgExporter.kt`,
  `CsvExporter.kt`).
- **Custom note types** (`domain/cards/Templates.kt`, Settings › Note types): fields and templates
  with `{{Field}}`, `{{#Field}}…{{/Field}}`, `{{^Field}}`, `{{FrontSide}}`, `{{type:Field}}`.
- **Image occlusion** (`domain/cards/Occlusion.kt`): draw masks, group them, hide all or one;
  imports and exports Anki's image-occlusion notes.
- **Find and replace** (plain or regex, one field or all) and **find duplicates** in Browse.
- **Search operators**: `flag: rated: added: edited: introduced: prop: note: card: nid: cid:`.
- **Load balancing and easy days**: the scheduler picks the quietest day in the fuzz range and
  avoids days marked easy.
- **Deck presets**: decks sharing a preset name share options; saving one updates the others.
- **Sticky fields** in the editor and the last note type remembered.
- Tests: `AnkiFeaturesTest`.

## Done — Smoothness and safety (18 Nov 2026)

- **Speed**: Today and Decks compute due counts, card counts and mastery for every deck from a
  few grouped queries (`DailyQueue.snapshot`, `domain/stats/DeckOverview.kt`); weak spots load all
  cards in one query; Today shows top-level decks only; Browse, Today and Decks recompute only while
  shown; launch housekeeping waits 1.5 s and runs off the main thread; cloud sync never runs on the
  main thread; SQLite uses WAL; Stats loads text only for the cards it names; a startup profile
  (`androidMain/baseline-prof.txt`) pre-compiles the app at install.
- **Deck trash** (`data/io/DeckTrash.kt`): deleting a deck saves it (sub-decks, cards, history) to
  `trash/` for 30 days; Undo on the Decks tab, restore from Settings › Recently deleted.
- **Safe restores** (`JsonBackup.restoreDeleted`): backups, the trash and cloud copies bring back
  missing notes without duplicating or reverting what is still there.
- **Backups outside the app**: daily backups and exported files also go to Download/Mnemo; signed-in
  phones keep 7 daily cloud copies (`users/{uid}/history/{day}`) under Settings › Cloud copies.
- **Sync skips** the export and upload when nothing changed on either side (`syncFingerprint`).
- **Packs** ("Vocabulary 07") show as tiles inside their section on the Decks tab (`ui/decks/Packs.kt`).
- **Speak mode**: a mock interview — the question is read out, you answer out loud (system speech
  recognizer), then compare with the model answer.
- Removed the share button from cards.

## Done — Hardening (Nov 2026)

- **Built-in English (B1–B2) deck** (`data/seed/`): installed once per install (flag
  `seed.english`), ~500 notes in one transaction, split into packs of 10 under five sections.
- **Three examples per card** (`data/seed/EnglishDeckExtras.kt`): every English card shows three
  examples (situations: three other ways to say it). The seed is versioned (`EnglishDeck.VERSION`,
  pref `seed.english`); a newer version updates installed cards in place, keeping their reviews,
  unless the user edited them.
- **English B2 practice deck** (`data/seed/EnglishB2Deck.kt`, content in `EnglishB2Content.kt`):
  a second built-in deck with its own daily mix (pref `seed.english.b2`): My mistakes (empty, first
  in the mix), 135 phrasal verbs in 8 topic sub-decks
  (about 150 with the B1–B2 deck, none repeated), 53 word families as word-formation clozes, 39
  linking words (joined to the grammar topic "Linking words") and 60
  dictation sentences. Version 2 took out Collocations and Say it another way (older installs trash
  them on update, kept 30 days in the deck trash). Both English decks install through `SeedInstaller`.
- **Things to know** (English deck v3): the picture section is "4. Things to know" — the useful
  things and actions only (the rarely needed ones were removed, new everyday ones added). An update
  renames the old section, moves cards to their packs and deletes seed cards that were dropped
  (edited ones are kept). `SeedInstaller.adopt` / `alwaysCreate` make that possible.
- **German (A0) deck** (`data/seed/GermanA0Deck.kt`, content in `GermanA0Content.kt`, pref
  `seed.german.a0`, version 2): "1. Name it" is nested into numbered categories (Things first):
  pictures to name with der/die/das and the plural, verbs with the ich-form, colours and numbers
  1–10; "2. What to say" has 49 first phrases for real situations; "3. Type it (articles)" is a
  Type-mode drill where you type der/die/das for each noun (the answer is only the article, so a
  wrong one is never "close"). Every card has a simple example. Version 1 installs are moved over.
- **Taken out** (English deck v6): "Numbers, time & money" and the first six "Things" packs
  (Things 01–06; the rest keep their numbers, starting at 07). Older installs move them to the deck
  trash on update (`EnglishDeck.removeTakenOut`), new installs never get them.
- **More sections** (English deck v7, B2 deck v3, new German A1 deck v1; content in
  `EnglishMoreContent.kt` and `GermanA1Content.kt`): "6. Confusing pairs" (48 gap fills such as
  say/tell, borrow/lend) and "8. Pronunciation traps" (54 words with how they sound) in the B1–B2
  deck; "2. Work English" (44 situations) and "6. Everyday dialogues" (60 lines to listen to and
  type) in the B2 deck; and "German (A1)": 43 verbs (ich/du/er), 31 word-order puzzles, 30
  questions and a Type-mode drill for the du-form. Older installs get the new sections on update.
- **Keep the conversation going** (English deck v5, `EnglishTalkContent.kt`): "7. Keep the
  conversation going" — 78 situation cards in Speak mode (the question is asked aloud, you answer
  aloud): reactions, follow-up questions, polite & softening phrases, buying time & fixing what you
  said, natural fillers. Each card has the model phrase and two other ways. Added to older installs
  on update.
- **Dictation cards**: a `[listen: …]` marker in a card's front is read aloud when the card
  appears (and with "Listen again") instead of being shown; such cards always get the type box.
  Speech uses the card's own deck language, so it also works from "All decks".
- **Concept mastery** (`WeakSpots.mastery`): the mean recall of the concept's *studied* cards;
  never-reviewed cards count as coverage, not as 0%. The graph shows "new" for concepts not
  started and a ring for the share studied; weak spots, Today and Stats only list started concepts.
- **Graph for all decks** (`domain/graph/DeckGraph.kt`): each top-level deck and sub-deck is a
  concept (packs roll up), every card is linked to its decks' concepts, and the English grammar
  cards are grouped into 17 topics with "learn first" links. Synced at launch and on opening the
  Graph; deleted deck concepts stay deleted (`graph.hidden`). Stable force layout; crowded graphs
  label only the biggest concepts and the selection's neighbours.
- **Daily limits** (`domain/review/DailyQueue.kt`): a deck's new-cards-per-day caps its subtree
  and each sub-deck caps its share, Anki-style, so a parent deck gives a mix; "All decks" adds the
  default limit on top. Today, Decks and Review share it, so their counts agree.
- **Deck list**: parents start folded; opened decks are remembered (`decks.expanded`).
- **Release signing**: `keystore.properties` (gitignored) points at a dedicated release key in
  `~/.config/mnemo/release.jks`; without it, or with `make phone SIGN=debug`
  (`-Pmnemo.signing=debug`), release uses the debug key. Back the key up. The Android version
  code is the commit count.
- **On-device tests run in their own install**: the debug build type has
  `applicationIdSuffix = ".debug"` (label "Mnemo (test)"), so `make phone-test` installs
  `app.mnemo.debug` beside the real `app.mnemo` with a separate database, and Gradle
  uninstalls it afterwards. Firebase settings are only added to release (no sync in the test
  build, so it cannot push test decks to the account), and `Updater.supported` is true only for
  `app.mnemo` (the release APK must not install over the test build).
- **Sync**: notes carry a stable `uid` (schema v2, `1.sqm`), and deletions leave tombstones
  (`deleted_note`) that travel in backups, so deleted notes stay deleted and notes stamped with
  the same time (an `.apkg` import) no longer fold together. Old backups still match by deck +
  creation time + fields. Review logs from both devices are unioned. Tombstones older than 180
  days are pruned at launch.
- **Cards**: LaTeX (`$…$`, `$$…$$`, `\(…\)`, `\[…\]`, `[$]…[/$]`) as Unicode math; fenced code is
  syntax-highlighted.
- **Graph**: Neighbours / 2-steps focus around the selected concept; layout spreads large graphs.
- **Accessibility**: labelled 40dp remove buttons in the graph, larger tag remove target, buttons
  and selects grow with the text size instead of clipping.
- **CI**: builds the R8 release APK and uploads it.

## Done — Phase 2 (Anki import + polish)

- **`.apkg` import** (`data/io/ApkgImporter.kt`): legacy `collection.anki2`/`anki21` (JSON note
  types/decks in `col`) and 2.1.50+ `collection.anki21b` (zstd, `notetypes`/`fields`/`decks`
  tables). Imports nested decks, notes (HTML → Markdown), cards with scheduling mapped onto
  FSRS (stability ≈ interval, difficulty from ease), suspended/buried flags, the full
  review log, and media (JSON and protobuf media maps). Re-import skips notes by Anki GUID.
- **Media in cards**: `![](file)` images and `[sound:file]` clips render inline from the
  app's media folder (`ui/components/Media.kt`); audio plays with the platform player.
- **Onboarding**: first launch asks "What are you learning?" and creates a starter deck
  (German, Spanish, Japanese, Medicine, Biochemistry, Programming, or a custom name).
- **Theme**: OLED dark / Light / System, persisted in `prefs.json`. Colors are a swappable
  palette (`ui/theme/Color.kt`).
- **Files**: a composable file picker (`rememberFilePicker`) with Swing on desktop and the
  Storage Access Framework on Android; byte-level, so `.apkg` works on both.
- Tests: 38, including a synthetic `.apkg` round trip (`ApkgImportTest`) and the HTML
  conversion. Screenshot test now also renders onboarding and the light theme.

## Done — Phase 1 (core MVP, no AI)

- Compose Multiplatform scaffold, OLED theme, adaptive shell (phone tab bar / desktop sidebar).
- SQLDelight schema; FSRS-6 scheduler with learning steps, fuzz, leech detection (17 pinned tests).
- Review with undo/shortcuts/swipe/Type mode; Today, Decks, Deck settings, Editor, Browse,
  Stats, Graph (manual concepts), Settings with CSV import and JSON backup.

## Known issues / gaps

- Exported `.apkg` files are checked by re-importing them here, not yet in Anki itself.
- A template edited on both phones between two syncs keeps only the later edit.
- Cloud sync failures are logged on every attempt, so a long time offline fills the error log
  (it keeps the newest ~48,000 characters).
  Imported image-occlusion notes keep their cards but not Anki's review history for them.
- `.apkg` import maps note types by shape: Basic-like types with more than two fields fold the
  extra fields into Back with their names; custom templates (CSS, conditional sections) are
  not reproduced. Scheduler values for learning cards are approximate.
- LaTeX is shown as Unicode math (Greek, operators, sub/superscripts, fractions, roots), not typeset;
  big matrices and aligned environments come out as flat text.
- Desktop audio opens the system player rather than playing inline.
- Graph layout is a spring layout; on large graphs use the Neighbours / 2 steps focus.
