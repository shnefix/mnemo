# Mnemo — Deep Audit Report (round 2)

*Audit date: 2026-12-11 · Commit audited: `d7f36ce` (main, release v80) · Phase 1: inspection only. No application source was changed. One throwaway probe test was written, run and deleted (see "Evidence method"); the working tree was clean afterwards.*

Round 1 (2026-12-08, commit `590a96b`) and its fix batches P0–P2 are summarised in **Appendix R1**. The full round-1 report is in git history (`git show d7f36ce:DEEP_AUDIT_REPORT.md`). This round re-checks the fixes from P0–P2, digs into areas round 1 only skimmed, and lists new findings as **N1…N17**. Round-1 items still open keep their old IDs.

---

## Resolution log (round 2)

| Batch | Date | Findings | Status | Verification |
|---|---|---|---|---|
| P0 | 2026-12-11 | **N1/N2** card changes other than reviews | ✅ Fixed. Migration `5.sqm` gives `card` a `modified_at`, stamped by the `card_modified` trigger on any change to scheduling, suspension, burying or flag. The stamp is always `max(previous + 1, now)`, so it only moves forward even when a phone's clock is behind. `template_index` is left out, so a note-type sync moving cards isn't an edit. The merge takes the other side's card when its stamp is newer, and writes that stamp in the same statement (`applySynced`), so the trigger keeps it. Snapshots from app versions before stamps use the old rule (review time). Existing cards start from their last review. | New `CardSyncTest`: suspend/unsuspend, forget round trip, set due date + reposition, pause → resume, flag clear, older-snapshot review, template move isn't an edit. |
| P0 | 2026-12-11 | **N3** undo after a sync | ✅ Fixed. `ReviewLogRepository.deleteNow` writes a `deleted_review(note_uid, template_index, reviewed_at)` record before deleting. Snapshots carry these records. The merge keeps the other side's, deletes the matching logs here, and never copies in an undone log. The card side is covered by N1 (undo is a newer stamp). Records are pruned after 180 days at launch, like other tombstones. | `CardSyncTest.anUndoAfterASyncStaysUndone` (both phones end with the card and log undone). `SyncFingerprintTest` now checks that an undo changes the fingerprint. |
| P0 | 2026-12-11 | Fingerprint (part of **N4/D9**) | ✅ Partly. The fingerprint now includes `max(card.modified_at)` and the undo records, so every change above triggers an upload. **Still open:** note types (N4). | `SyncFingerprintTest`. |
| P0 | 2026-12-11 | Migration | ✅ `DesktopMigrationTest` upgrades every snapshot v1–v5 to v6 and checks the trigger and table. `verifyCommonMainMnemoDatabaseMigration` passes. | Desktop only. **Not run on a phone** (no device connected), so the Android upgrade path is untested on device. |

| P0 | 2026-12-11 | Found while fixing | ✅ Fixed. A card arriving by sync was inserted and then updated, which fired the trigger and stamped it as edited *here, now*, so it could beat a real edit made on the other phone just before. It now arrives in a single insert (`insertSynced`) carrying the other phone's stamp. | `CardSyncTest.aCardArrivingBySyncKeepsTheOtherPhonesStamp`. `setDueDateAndRepositionReachTheOtherPhone` had failed once because of this; it passed 3 reruns after the fix. |

Test suite after P0: **186 tests, 0 failures** (177 + 9 new). Lint clean. The release APK builds.

| P1 | 2026-12-11 | **N4** note types in the fingerprint | ✅ Fixed. `syncFingerprint` includes `note_type` (count + newest `updated_at`), so a template-only edit triggers an upload. | `SyncFingerprintTest` adds a template-only edit. |
| P1 | 2026-12-11 | **N5** one Firestore batch per snapshot | ✅ Fixed (code). The pieces are written 8 per batch (about 5.6 MB, under Firestore's 10 MiB request limit), then `meta` last; the daily history copy works the same way. A reader that catches an upload half way sees pieces with another hash and reads again, as since P2. An upload that stops half way leaves pieces readers refuse until the next upload, never a wrong merge. **Still open:** incremental sync (P1 perf). | Android compiles. **Not testable on desktop (Firestore) and not run on a phone.** |
| P1 | 2026-12-11 | **N14** lime text in the light theme | ✅ Fixed. New `limeText` colour: lime in the dark theme, dark olive `#556600` in the light theme (5.5–6.4:1). Used for "Today", today's day number and its dashed ring. Lime stays for fills. | New `PaletteContrastTest` checks text, text2, limeText, success and danger at ≥ 4.5:1 on background, surface and surface2 in both themes. Checked in the re-rendered `today-light.png`. |
| P1 | 2026-12-11 | **N9** backup zip in memory (+ **X5** for backups) | ✅ Fixed. "Save backup file" writes the zip to a temporary file, reading one media file at a time (`zipToFile`), and copies it by stream to Downloads or the chosen file (`saveBinaryFileFrom`). Restore walks the zip one entry at a time (`forEachZipEntry`), writing pictures straight to disk, and refuses archives with more than 200k files or a file over 512 MB unpacked. **Still in memory:** the picked file itself (the platform picker reads it whole), and `.apkg` import (`unzip`). | `WeeklyRecapAndBackupTest`: the backup round trip uses the new path; a new test checks the size and count limits. |
| Phone | 2026-12-11 | On-device run on the OPPO CPH2637 (Android 16) | ✅ v83 installed over v79 on the real app: it opens with the collection, streak and due counts intact (migration 5 on real data), sync reports "Synced", daily backups ran each morning, and the new Download/Mnemo switch shows. All 19 on-device tests pass, 3 of them new (`OnDeviceSyncAndBackupTest`: card stamps, undo and forget syncing between two phone databases; the streamed backup zip with a picture; `BackupJob` writing the daily backup). | Three UI tests had fallen behind the Dec 3–8 changes (English deck moved to the catalog, "Add cards" opening in AI mode, the new deck picker), and the audit test tapped the deck page before it reloaded. Tests updated; no app bug behind them. |
| Phone | 2026-12-11 | Found on the phone: offline sync logged as a failure | ✅ Fixed. The error log was full of "Failed to get document from server" from syncs attempted with no connection, and Settings showed "Last sync failed". Being offline is now its own state ("No connection, will sync when you're back online") and isn't logged; real failures still are. | Gate passes. Only the last 4 of the 16 logged entries are visible on the phone (the screen shows the newest 6,000 characters); all 4 were this. |
| D7 | 2026-12-11 | **D7** review history deleted with a card (your call: keep it) | ✅ Fixed. Migration `6.sqm` rebuilds `review_log` with `card_id … ON DELETE SET NULL` and a `card_key` ("note uid:template"), filled by `note_keeps_history` / `card_keeps_history` triggers before a card goes (alone, with its note, or with its deck). Streak, totals, retention and time studied keep these answers; per-deck numbers and daily limits leave them out (their deck is gone). Snapshots carry them (`cardKey`, `cardId = 0` so older app versions skip them); the merge keeps one copy per (card, time), and a card that comes back (Recently deleted, or by sync) takes its answers back instead of a second copy. The FSRS fit groups each deleted card's answers under a stand-in id. The upgrade keeps every existing answer, even one whose card is somehow missing. | New `ReviewHistoryTest` (deleting a card, note or deck; sync both ways with no copies; a fresh phone's restore; Recently deleted puts them back; the fit still runs). `DesktopMigrationTest` checks every older schema keeps its answers and gets the new column, rule and triggers. `verifyCommonMainMnemoDatabaseMigration` passes. On the phone: v85 upgraded the real collection with all 1,053 reviews intact and sync "Synced"; all 20 on-device tests pass, including the new deleted-cards one. |
| P1 | — | **X2** release key | ⏸ Not started: needs your go-ahead and a connected phone (backup → uninstall → reinstall with the release key → restore, on both phones). | — |
| P2 | 2026-12-11 | **A2** `JsonBackup` split | ✅ Done, no behaviour change. The format classes moved to `BackupFormat.kt`, the export to `BackupSnapshot.kt`, and restore/merge to `CollectionMerger.kt` (one step per kind of record: note types, notes, cards, review logs, concepts). `JsonBackup` (711 → 114 lines) keeps its public calls and delegates. | All sync and backup tests pass unchanged. |
| P2 | 2026-12-11 | **N6** FSRS weights per phone | ✅ Fixed for the weights. The snapshot carries the fitted weights and when they were last set or reset; the newer choice wins on merge, and a change triggers an upload (fingerprint). Exported deck files don't carry them. **Still per phone, by design:** concepts and graph links. | `SyncSettingsTest.fittedWeightsReachTheOtherPhoneAndTheNewerChoiceWins` (fit on A → B; later reset on B → A; an older snapshot doesn't bring old weights back). |
| P2 | 2026-12-11 | **N7** catalog update recreating deleted cards | ✅ Fixed. On a phone that has the deck's cards but never installed the pack itself (it came by sync), the first update only updates matching cards and creates none. | `SyncSettingsTest.aCatalogUpdateOnAPhoneThatGotTheDeckBySyncKeepsDeletionsDeleted`. Checked to fail with the fix disabled. |
| P2 | 2026-12-11 | **A5** cancellation swallowed | ✅ Partly. New `runCatchingCancellable` rethrows cancellation. Used in cloud sync (a stopped sync shows as idle, not "Failed", and isn't logged), the daily cloud copy, launch housekeeping, the daily quiz and catalog checks. **Still open:** the other plain `runCatching` calls, mostly in short UI actions where cancellation doesn't happen in practice. | Compiles; full suite passes. No dedicated test. |
| P2 | 2026-12-11 | **N10** backup inside the reminder receiver | ✅ Fixed (code). The reminder now schedules `BackupJob`, a system job (within a minute) that has minutes to finish instead of ~10 seconds, and is retried if the system stops it. | Android compiles and the release APK builds. **Not run on a phone.** |
| P2 | 2026-12-11 | **N11** hidden copy in Download/Mnemo | ✅ Fixed. Settings › Automatic backups now says what the Download/Mnemo copy is (survives removing the app, readable by file managers) with a switch to turn it off (on by default, so nothing changes unless you choose to). The hint used to show based on cloud support; it now shows on phones only. | Compiles. **Not checked on a phone.** |
| Phone | 2026-12-19 | On-device run on the CPH2113 (Android 12) | ✅ All 20 on-device tests pass, before and after the P3 batch (including `BackupJob`, so N10 now runs on a phone). N5 (batched uploads) and the N11 Settings text are still not checked by hand on a phone. | `connectedDebugAndroidTest`. |
| P3 | 2026-12-19 | **N8, N12, N13, N16, N17, D8, X7, B2, B3, B4, B6** | ✅ Fixed. N8: a sync asked for between the last check and the unlock goes round again. N12: `dueCounts` is counted from `dueQueue` (burying respected); unused `countNew`/`countByStateDue` removed. N13: a malformed AI reply gives a plain message, and Claude calls are async so leaving the screen cancels them. N16: the heatmap follows Week/Month/Year (4/12/53 weeks). N17: empty layers are hidden on Today. D8: the shuffle sorts by h² mod p, so each day is a new order, not a rotation (the first try, a day-dependent multiplier, left small decks in order on some days; the test caught it). X7: `println` goes to the error log. B2: the three inline versions moved to the catalog. B3: desktop version 1.0.N. B4: `.env.example` (unused) deleted, README AI row updated. B6: `dependabot.yml`. N15 and the Browse hint were already fixed. | 194 desktop tests, lint clean; 20 on-device tests pass. |

Test suite after P1: **189 tests, 0 failures** (186 + 3 new), from a clean build. After P2: **191 tests, 0 failures**. Lint clean. The release APK builds.

Noticed while doing N14 (not fixed, design call): `text3` (tertiary text) is 3.3–3.8:1 in the light theme and 3.8–4.5:1 in the dark theme, below 4.5:1. It is used for hints and captions; raising it would change the look, so it is left for a decision.

**During the update:** a phone still on an older version ignores the stamps until it updates, so install the update on both phones.

---

## A. Executive summary

**What Mnemo is:** a Kotlin Compose Multiplatform spaced-repetition app for Android and desktop. It has an FSRS-6 scheduler, SQLDelight/SQLite storage, `.apkg` import and export, a downloadable deck catalog, whole-collection snapshot sync between phones over Firestore, self-update from GitHub Releases, and optional AI card generation with the user's own Anthropic or Gemini key. About 35k lines of Kotlin, not counting seed decks.

**Overall assessment:** the round-1 fixes hold up. Deck identity and tombstones, content-named media, Keystore-sealed API key, local study days and transactional desktop migrations are all present, tested and green. The core (FSRS, daily limits, transactional answer and undo) is still the strongest part of the codebase.

The weak spot has moved. Decks and notes now sync properly. **Cards don't: only reviews do.** The merge takes the other phone's copy of a card only when that copy was *reviewed* more recently. Every other change to a card is invisible to sync, and some are actively undone by it. I confirmed this end to end with a probe against the real merge code (N1–N3).

| | |
|---|---|
| **Engineering quality** | Good. A careful core, honest comments, real tests, and a working release gate. |
| **Biggest strengths** | FSRS port pinned to reference values. `DailyQueue` as the single source of truth for counts. Transactional grading and undo. Uid plus tombstone sync for notes, note types and decks. 177 passing tests. `release.sh` refuses to publish when lint or tests fail. CI green again. |
| **Biggest weaknesses** | Card changes that aren't reviews don't sync, and "Forget" and undo are reverted by sync. The whole-snapshot sync has a hard size ceiling (one Firestore batch). Releases are still signed with the debug key. Backups are built fully in memory. |
| **Production readiness** | Good for the author's own two phones. Not ready for other users until N1–N3 and X2 are fixed. Those are the issues a second user would hit and report as "sync broke my cards". |

### Verified facts from this audit
- `./gradlew ktlintCheck`: **passes** (exit 0).
- `./gradlew :composeApp:desktopTest`: **177 tests, 0 failures, 0 errors, 0 skipped** across 46 classes. `ScreenshotTest` took 76 s; every other class took under 2 s.
- GitHub Actions: the P1 push run (48166059427) **succeeded** on both jobs. The P2 push run (48868520744) was **still running** when checked, so its result is unknown. Release v80 was published from the same commit before CI finished; `release.sh` gates locally on lint, tests and `assembleRelease`.
- On-device tests (`androidInstrumentedTest`, including the new `OnDeviceSecretsTest`) were **not run**, because no phone was connected.

### Evidence method for N1–N3
A temporary `AuditProbeTest` built two in-memory databases (phones A and B) and synced them with the real `JsonBackup.export` / `JsonBackup.merge`. It printed:

```
AUDIT_PROBE reset:   A after round trip state=Review (New expected), B state=Review
AUDIT_PROBE suspend: B suspended=false (true expected)
AUDIT_PROBE undo:    A reps after undo + sync=2 (1 expected)
AUDIT_PROBE shift:   A moved by 5d, B moved by 0d
```

The file was deleted afterwards and `git status` was clean.

---

## B. Findings

Severity: **Critical / High / Medium / Low**. Status: **Confirmed** (reproduced by a probe or test run, by tool output, or by reading the full code path) / **Risk** (plausible, not reproduced) / **Improvement**.

### Sync & data integrity (new)

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| N1 | Bug / sync | **High** | ✅ Fixed (P0) | `data/io/JsonBackup.kt` `restoreOrMerge`, card pass L566–603 | A card from the other phone is applied only when `c.lastReview > local.last_review`. Card changes that aren't reviews never sync: **suspend/unsuspend**, **set due date** (on review cards without `!`), **reposition** of new cards, **bury**, and the due shift from **resuming a paused deck** (`DeckPause.resume` → `shiftDue`). | Probe: suspend on A → B `suspended=false`. Resume shift of 5 days on A → B moved 0 days. The only exception is a flag going from 0 to set (L597). | Suspended cards keep showing up on the other phone. After resuming a paused deck, the *other* phone gets that deck's whole backlog due at once, because `pausedAt=null` syncs through the deck settings while the shift does not. Two phones drift apart for good. | Add `card.modified_at` (migration 5), set by an `AFTER UPDATE` trigger or by every `CardRepository` write. Merge by the newer `modified_at` instead of `last_review`, keeping review logs as a union. This one change fixes N1, N2 and half of N3. | M |
| N2 | Bug / data loss | **High** | ✅ Fixed (P0) | Same as N1, plus `Card.sq resetCard` (`last_review = NULL`) | **"Forget" / reset is undone by sync.** Reset sets `last_review` to NULL, which the merge reads as 0. The other phone still holds the old review time, wins the next round trip, and the card comes back as a Review card. | Probe: reset on A → B pulls → A pulls B → A `state=Review`. | The user forgets 200 cards to relearn a deck, and the next sync on the second phone quietly restores every one of them. | Same fix as N1. Add a regression test for reset round trips. | (N1) |
| N3 | Bug / sync | Medium | ✅ Fixed (P0) | `ReviewSession.undo` + merge review-log union (`JsonBackup.kt` L624–647) | **Undo after a sync is reverted.** Undo restores the card row and deletes the log locally. If a sync ran between the answer and the undo (leaving the app runs `onStop` → `syncInBackground`), the other copy still has the newer `lastReview` and the log. The next merge puts both back. | Probe: answer → sync → undo → sync → `reps=2` (1 expected). Review logs have no identity or tombstone; dedup is on `(card, reviewedAt)` only. | "Undo" looks like it worked, then the grade reappears after the next app switch. | Card part: N1's `modified_at` (undo is a newer modification). Log part: a `deleted_review(card_uid, reviewed_at)` tombstone written by `deleteNow`, honoured in the merge. | S (after N1) |
| N4 | Bug / sync | Medium | ✅ Fixed (P1) | `Card.sq` `syncFingerprint`; `CloudSync.syncOnce` | The fingerprint covers cards, notes, logs, decks and tombstones but **not `note_type`**. An edit that changes only template text or a type name (`NoteRepository.updateNoteType` with no field rename or template removal) leaves the fingerprint unchanged. When the cloud hash is also unchanged, the sync is skipped. | SQL. `SyncFingerprintTest.everyEditChangesTheFingerprint` has no note-type case. | Template edits reach the other phone only after some unrelated change (a review) forces an upload. | Add `(SELECT count(*) \|\| ':' \|\| coalesce(max(updated_at),0) FROM note_type)` and a test case. | S |
| N5 | Scalability / sync | Medium | ✅ Fixed (P1) | `Cloud.android.kt` `uploadSnapshot`, `saveHistory` | The whole gzipped snapshot (all chunks plus meta plus the user doc) is written in **one Firestore batch**. Firestore rejects requests over 10 MiB. Once a collection's base64 snapshot passes about 10 MB, every upload fails, so sync is permanently broken, shown only as a generic "Failed". | Code. Rough estimate: review logs dominate (about 350 B of JSON each, about 8–10× gzip, ×1.33 base64), putting the ceiling at around 200k review logs. **This is an estimate, not measured.** | A heavy user hits a wall after a year or two, with no clear message. The daily history copy fails at the same point. | Short term: commit chunks in their own batches, then flip `meta` last (meta already decides which chunks are read). Exclude `fields` and logs already uploaded (P1 below). Long term: incremental sync. | S / L |
| N6 | Design / sync | Low | ✅ Weights fixed (P2) | `AppGraph.setParameters` (Prefs `FSRS_PARAMS`); `JsonBackup` (concepts skipped on merge, L649); `DeckCatalog` installed versions (Prefs) | Several things live per device though users would assume they sync: **custom FSRS weights** (the two phones schedule the same card differently), **concepts and graph links**, and **catalog install state**. | Code and comments. | Different intervals for the same card depending on which phone answered it. | Put FSRS weights in the snapshot (newest wins). Document that concepts are per device, or give them uids. | S |
| N7 | Bug / data | Low | ✅ Fixed (P2) | `DeckCatalog.install` L176–182 | On a phone that got a catalog deck **through sync** (no saved pack), an update runs `before == null`, so every card missing from the deck is treated as new and recreated, including cards the user deleted. They get fresh uids, so the tombstones don't stop them, and they sync back to the first phone. | Code path: `alwaysCreate(all)` → `fill` creates when no note with that first field exists. | Deleted catalog cards come back after an update. | When `before == null` and the root exists, create nothing and only update matches. Or ship note uids in the pack and honour the tombstones. | S |
| N8 | Concurrency | Low | Risk | `CloudSync.syncOffMain` | `again = true` set after the loop's last `while (again …)` check but before `mutex.unlock()` is lost. | Code. | A rare dropped "push on leave". | Recheck `again` after unlocking, or use a `Channel(CONFLATED)` worker. | S |

### Backup & resources (new)

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| N9 | Performance / robustness | Medium | ✅ Fixed (P1) | `FullBackup.export` / `restore`; `Files.jvm.kt` `zip` / `unzip` | The backup zip is built as one in-memory `ByteArray` holding the JSON plus **every media file**. Restore unzips everything into memory too (round-1 X5 is the hostile-input side of this). | Code. | Collections with a lot of audio or images (imported Anki decks easily reach 200 MB or more) make "Backup file" and restore fail with OOM on a phone, exactly when the user needs them. | Stream the zip straight to the chosen output stream. On restore, stream entries to disk with a size cap. | M |
| N10 | Reliability | Low | ✅ Fixed (P2) | `ReminderReceiver.onReceive` | Inside the `goAsync()` window it opens the DB, counts, *and* runs `AutoBackup.runIfDue` (full export plus a write to Downloads). The system can kill a receiver after about 10 s. | Code. | On large collections the backup can be skipped without any message on days the app isn't opened. Writes are atomic, so nothing is corrupted. | Move the backup to WorkManager, or skip it in the receiver. | S |
| N11 | Privacy | Low | ✅ Fixed (P2) | `AutoBackup.runIfDue` → `saveSharedBackup` (Download/Mnemo) | The daily backup, the full collection including review history, is copied to public Downloads so it survives an uninstall. | Code (deliberate). | Visible to file managers and to apps with all-files access. Nothing tells the user it is there. | One line in Settings › Backups saying where copies go, plus a toggle. | S |

### Code quality (new)

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| N12 | Dead code / test quality | Low | Confirmed | `CardRepository.dueCounts` (and `remainingToday`) | `dueCounts` has no production caller (`DailyQueue` is the real path). Only `ReviewFlowTest` uses it, and its `countNew` ignores burying, unlike `newCards`. | grep. | Tests check a path the app doesn't use. A future caller would get counts that include buried cards. | Delete it and point the tests at `DailyQueue`, or fix `countNew`. | S |
| N13 | Error handling | Low | Confirmed | `Ai.jvm.kt` `parseCards`, `claudeCards` | A malformed AI reply surfaces as a raw `SerializationException` message. The Claude call is a blocking SDK call, so cancelling the screen doesn't abort the request. | Code. | A confusing error text, and a wasted paid request after the user backs out. | Wrap the parse in a readable error. Use the SDK's async client, or close the client when cancelled. | S |

### UI/UX (new; from the rendered screens in `composeApp/build/screens` plus code)

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| N14 | Accessibility | Medium | ✅ Fixed (P1) | `ui/theme/Color.kt` L105 (light `lime = 0xFFD4F25A`); `TodayScreen.kt` L391 (`color = if (isToday) MnemoColors.lime`) | The light theme uses the lime accent as **text** on white or near-white. Contrast is about 1.1–1.3:1; WCAG asks for 4.5:1. | `today-light.png`: "Today" in the streak row is barely visible. Contrast computed from the hex values. | Unreadable in the light theme. The dark theme is fine. | Add a light-theme `limeText` (a dark olive) for text, and keep lime for fills. | S |
| N15 | UX polish | Low | Confirmed | Answer buttons (`ReviewAnswer.kt`) | The keyboard-shortcut badges `1 2 3 4` show on phones, where there is no keyboard. | `review-answer-phone.png`. | Visual noise on the most-used screen. | Show them only on desktop, or when a hardware keyboard is attached. | S |
| N16 | UX clarity | Low | Confirmed | `StatsScreen.kt` | The "Reviews per day" heatmap always shows the last 12 weeks, though it sits under the Week / Month / Year switch. | `stats-phone.png` (Month selected, "last 12 weeks"). | It reads as if the switch is broken. | Move the heatmap above the switch, or make it follow the period. | S |
| N17 | UX polish | Low | Confirmed | `TodayScreen` layer stack; Browse hint | Empty layers ("Review 0 cards", "Learning 0 cards") still take space and can be tapped. "Long-press a card to select several" shows permanently. | `today-phone.png`, `browse-phone.png`. | Minor clutter. | Dim or disable empty layers. Show the hint once. | S |

Re-checked and found OK this round:
- The P0–P2 fixes behave as described. `MediaNames` renaming, the deck uid merge (including the cycle guard `isAncestorOrSelf`), the Keystore `Secrets` (AES-GCM, random IV, prefix-tagged so old plain keys migrate), and the backup exclusion XML for both Android 11 and 12+ are all in place.
- The Gemini key is sent in a header, not the URL.
- `InboxProvider.call` enforces its signature permission by hand. This is necessary, because a provider's `android:permission` doesn't cover `call()`.
- The updater checks the package name and size before handing the APK to the installer.
- No `GlobalScope`. `runBlocking` appears only at process start (`GraphHolder`, desktop `Main`) and in the binder-thread provider.

### Round-1 items still open (re-verified at `d7f36ce`)

| ID | Sev | Still true? | Note |
|---|---|---|---|
| **X2** release signed with debug key | **High** | Yes (`release.sh` `-Pmnemo.signing=debug`) | Needs your decision: one-time backup → uninstall → reinstall → restore on both phones. |
| **P1** whole-collection export per sync | Medium | Yes | Now also the root cause of N5. |
| **D7** review history deleted with a card | Medium | ✅ Fixed (kept) | You chose to keep it; see the resolution log. |
| **A1** global `Prefs` read in domain code | Medium | Yes | — |
| **A2** `JsonBackup` does format + export + restore + merge (now 711 lines) | Medium | ✅ Split (P2) | N1–N3 land in this file; splitting out `CollectionMerger` first would make them safer. |
| **A5** `runCatching` swallows `CancellationException` (71 uses) | Low | ✅ Partly (P2) | e.g. a cancelled sync is logged as "Cloud sync" failed. |
| **D8** shuffled order only rotates | Low | Yes (`Card.sq newCards`) | — |
| **D9** sum-based fingerprint can collide | Low | Yes | Fold into N4. |
| **S4** review cards due at time of day, not day boundary | Low | Yes | Possibly intended. |
| **X4** inbox input limits / full scan | Low | Yes | — |
| **X5** unbounded unzip | Low | Yes | See N9. |
| **X6** email written to Firestore user doc | Low | Yes | — |
| **X7** `println` in `ReviewViewModel` L112 | Low | Yes | — |
| **B2** inline dependency versions | Low | Yes | `anthropic-java`, `profileinstaller`, `exifinterface`. |
| **B3** desktop `packageVersion = "0.1.0"` | Low | Yes | — |
| **B4** stale `.env.example` and README AI row | Low | Yes | `.env.example` still lists openai/ollama; README still says photo-to-cards is "the only AI feature". |
| **B5** hard-coded model ids | Low | Yes | `claude-opus-5-5`, `gemini-flash-latest`. |
| **B6** no Dependabot | Low | Yes | `.github/` has only `ci.yml`. |
| **A3/A4** large composables; odd formatting in `AppGraph.setParameters` | Low | Yes | — |
| **A6** phone backup inside `garbage/` in the repo folder | Low | Yes | Gitignored, but personal data next to the code. |
| **U2** raw colours / `sp` outside theme | Low | Yes (11 / 15) | N14 is a concrete case. |
| **P2, P4** | Low | Yes | — |

---

## C. Prioritized action plan

**P0: fix before anyone else uses sync**
1. **N1 + N2**: card `modified_at` (migration 5) and merge by it. Add tests for suspend, unsuspend, reset, set due, reposition and resume-shift round trips.
2. **N3**: review-log tombstone so undo survives a sync (after 1).

**P1: soon**
3. **X2**: move releases to the real release key (needs your go-ahead and a phone session).
4. **N4**: note types in the fingerprint, plus a test.
5. **N5**: write chunks in their own batches, then flip `meta` last.
6. **N14**: readable light-theme accent text.
7. **N9**: stream the backup zip (export and restore).

**P2: quality**
8. **A2**: split `JsonBackup` (ideally *before* 1, so the card merge lands in a small file).
9. **N6**: FSRS weights in the snapshot. **N7**: catalog update on a synced phone.
10. **D7**: decide review-history retention. **A5**: `runCatchingCancellable`.
11. **N10/N11**: backup off the receiver; tell the user about Download/Mnemo.

**P3: polish**
12. N8, N12, N13, N15–N17, D8, D9, S4, X4–X7, B2–B6, A3, A4, A6, U2, P2, P4.

---

## D. Architectural assessment

**Keep:**
- The FSRS port and its pinned tests.
- `DailyQueue`.
- SQLDelight with `verifyMigrations` plus the new transactional desktop migrator.
- The uid + `updated_at` + tombstone pattern (notes, note types, decks).
- Hand-wired `AppGraph`.
- The separate debug application id.
- The local release gate in `release.sh`.

**Finish the pattern:** round 1 said every synced entity needs a stable identity, an edit time and a tombstone. Decks now have all three. **Cards and review logs are the last two entities without an edit time or tombstone.** That one gap explains N1–N3. It needs no new architecture, only the same pattern applied twice more.

**Simplify:** split `JsonBackup` into backup format, exporter and `CollectionMerger`, with the "who wins" rules as small pure functions. Do this before adding card merging. Remove the test-only `dueCounts`.

**Restructure (later, not now):** the whole-snapshot sync is fine at today's size once N5 is mitigated. Incremental sync (per-entity docs or a change log) is the long-term answer to P1 and N5. Don't start it before N1–N3. The `modified_at` columns those fixes add are exactly what incremental sync will need.

---

## E. Missing tests

1. Sync: **suspend / unsuspend** on A reaches B (N1).
2. Sync: **Forget/reset** on A survives a round trip through B (N2).
3. Sync: **set due date** and **reposition** on A reach B (N1).
4. Sync: **pause → resume** on A leaves B's due dates matching A's (N1).
5. Sync: **undo after a sync** stays undone (N3).
6. Fingerprint: a **note-type template edit** changes it (N4).
7. `FullBackup` export and restore with large media, without loading everything at once (N9). This needs the streaming change first.
8. Catalog update on a phone whose deck arrived by sync doesn't recreate deleted cards (N7).
9. Light-theme contrast check for text colours (N14). This could be a small pure test over `MnemoColors` light versus surface.
10. Carried from round 1, still missing: shuffled new-card order differs across days (D8); updater version and asset selection; the `InboxProvider` contract; `CloudSync` queued sync during an in-flight sync.

The existing tests are meaningful: they assert behaviour rather than just compiling, and they pass. `ScreenshotTest` was made retry-tolerant in P2 and passed this run.

---

## F. Improvement roadmap (ordered, with dependencies)

1. **A2 split** (`CollectionMerger` out of `JsonBackup`). No behaviour change; the existing `SyncMergeTest` guards it.
2. **Migration 5**: `card.modified_at` (backfilled from `coalesce(last_review, due)`) plus `deleted_review` tombstones. Depends on nothing; ship it together with 3.
3. **Card merge by `modified_at`**, review-log tombstones, and tests E1–E5. Depends on 1 and 2. Closes N1–N3.
4. **Fingerprint** adds note types plus `max(card.modified_at)` (N4, D9). Depends on 2.
5. **Chunked uploads** (N5). Independent.
6. **X2 release key**, in one announced update with backup/restore. Independent, but needs a phone session.
7. **Streaming backup** (N9, X5) and backup out of the receiver (N10).
8. **N14 contrast**, then the other UI polish (N15–N17).
9. **N6/N7** per-device state.
10. P3 items as the files are touched.

---

## G. Final verdict

- **What is good:** the scheduling core, daily limits, transactional review and undo, migrations with verification, atomic file writes, a key kept in the Keystore, honest comments, and a real test suite (177/177) plus a release gate that runs it. The round-1 structural gaps (deck identity, media identity, key exposure, red CI) are closed.
- **What is poorly engineered:** card sync rides on `last_review` as if it were an edit time. It isn't one, so everything that changes a card without reviewing it is either lost or reverted.
- **What is fragile:** the whole-snapshot sync, which has a hard size ceiling in one Firestore batch. Backups are built in memory. Settings that matter for scheduling (FSRS weights) live per device.
- **What is missing:** card and review-log edit times and tombstones, a note-type term in the fingerprint, streaming backups, the release key, and dependency scanning.
- **What blocks "production-ready":** N1–N3 (sync silently loses or reverts card changes) and X2 (debug-key releases). Everything else is quality work.

---

## Areas not fully inspected (and why)

| Area | Why |
|---|---|
| Scheduler / FSRS internals | Not re-derived line by line this round. Relied on round 1's review, the P2 fixes and the reference-pinned `FsrsTest`. |
| `ApkgExporter`, `CsvImporter`/`Exporter`, `MarkdownImporter`, `LatexText`, `ArabicGloss`, `FsrsOptimizer`, `ConceptSuggester` | Not opened this round. They are partly covered by existing tests. |
| UI screens line by line | Reviewed from the 36 screens `ScreenshotTest` renders (phone, desktop, light) and by targeted greps, not with a live click-through. Scripted screenshots of the running desktop app don't work on this GNOME desktop, and no phone was attached. |
| On-device tests, including `OnDeviceSecretsTest` | They need a connected phone, so they were not run. The Android Keystore path is therefore verified by code reading only. |
| Firestore behaviour (N5 limit, chunk-hash retry from P2) | Android-only code that can't run in desktop tests. N5's ceiling is an estimate. |
| Dependency CVEs | No scanner configured or run. |
| Firebase console settings (auth providers, App Check, quotas) | Not visible from the repo. Only `firestore.rules` was checked, in round 1. |
| Performance | No profiling. The N5/N9 sizes are estimates from code, not measurements. |
| CI result for `d7f36ce` | The run was still in progress when checked. |

---

## Appendix R1 — Round 1 summary (2026-12-08 → 2026-12-11)

| Batch | Fixed | Verification |
|---|---|---|
| P0 | **B1** CI green (lint, Android job uses runner SDK), release gate in `release.sh`. **D3/D4** apkg media no longer overwrites (content-suffixed names plus reference rewrite). **X1** AI key moved out of prefs into an owner-only file excluded from Android backup. Release notes never say "Anki". | `ApkgImportTest`, `AiKeyStorageTest`, CI run 48166059427 green. |
| P1 | **D1/D2** deck uid, `updated_at`, tombstones and merge. **D10** transactional desktop migrations, refusing newer DBs. **S1** local study days. **D6** queued sync on leave. **X3** monotonic version code. **P3** concept index. | 5 `SyncMergeTest` cases, `DesktopMigrationTest`, `LocalDayCountsTest`. |
| P2 | **S2** same-day review stability. **S3** no `!!` in the scheduler. **D5** chunk hash check with retry. **X1** Keystore encryption on Android. Flaky `ScreenshotTest` retry. **U1** re-checked: not an issue. | `FsrsTest` (+2), `OnDeviceSecretsTest` (not run). 177 tests green. |
| Open | X2, A1, A2, D7 (decisions or refactors), plus the P3 list. | See "Round-1 items still open" above. |
