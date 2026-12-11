# Mnemo — Deep Audit Report

*Audit date: 2026-12-08 · Commit audited: `590a96b` (main) · Phase 1: inspection only. No application source was modified.*

---

## Resolution log

| Batch | Date | Findings | Status | Verification |
|---|---|---|---|---|
| P0 | 2026-12-08 | **B1** lint | ✅ Fixed. `ktlintFormat` on the 4 files (formatting only, no logic change). | `ktlintCheck` passes locally. |
| P0 | 2026-12-08 | **B1** CI Android job | ✅ Fixed, pending CI. `setup-android` now asks only for `platform-tools platforms;android-37 build-tools;36.0.0`. | `assembleRelease` passes locally. The CI result is only known after the next push. |
| P0 | 2026-12-08 | **B1** release guard | ✅ Fixed. `scripts/release.sh` runs `ktlintCheck` and `desktopTest` and refuses to publish if either fails. | Script reviewed. |
| P0 | 2026-12-08 | **D3** apkg media overwrite | ✅ Fixed. New `data/io/MediaNames.kt`: a file keeps its name when the name is free or holds identical bytes. Otherwise it is stored as `name-<sha1 prefix>.ext`, and `src="…"` / `[sound:…]` references in that package's fields are rewritten before conversion. | New test `ApkgImportTest.twoDecksWithTheSameMediaNameKeepTheirOwnPictures`. |
| P0 | 2026-12-08 | **D4** catalog media | ✅ Resolved by D3, no code change. Catalog media names are namespaced (`mnemo-<deck>-…`), and catalog downloads never overwrite an existing file. With D3, apkg imports no longer overwrite them either. Remaining, Low: an *updated* catalog picture with an unchanged name isn't re-downloaded. | Catalog JSON inspected. |
| P0 | 2026-12-08 | **X1** API key in backups | ✅ Fixed (partly). The key moved from `prefs.json` to its own `ai-key.txt`, written owner-only (0600). An existing key is migrated automatically on first read. The file is excluded from Android cloud backup and device transfer (`res/xml/data_extraction_rules.xml`, `backup_rules.xml`). Other settings are still backed up as before. **Not done:** Keystore encryption at rest (P2). | New `AiKeyStorageTest` covers migration, 0600 permissions and clearing. |

| P0 | 2026-12-08 | **B1** CI Android job, follow-up | ✅ Fixed, pending CI. The package list didn't help: the action failed in its own `sdkmanager --licenses` step. Replaced it with the runner's preinstalled SDK (`sdk.dir=$ANDROID_HOME`). | The desktop job turned green on the P0 push. Android result only known after the next push. |
| P0 | 2026-12-08 | Release notes wording | ✅ v78 notes reworded ("deck file", not "Anki deck"). `release.sh` now refuses notes that mention Anki. | `gh release view v78`. |
| P1 | 2026-12-08 | **D1/D2** deck sync | ✅ Fixed. Migration `4.sqm` gives `deck` a `uid`, an `updated_at` and a `deleted_deck` tombstone table, with triggers like notes have. The merge (`JsonBackup.mergeDecks`) matches decks by uid, falling back to name + parent for pre-uid data, and both sides converge on the lower uid. The side edited last wins for name, place and settings. A deletion syncs unless the other side changed that deck, a sub-deck or a note in it afterwards. Trash restore and "restore deleted" bring decks back over their tombstones. `selectByName` no longer throws when two decks share a name. Deck tombstones are pruned on the same 180-day window as notes. | 5 new `SyncMergeTest` cases: settings, rename (incl. sub-deck), delete, delete-vs-edit, pre-uid convergence. Existing trash/backup tests still pass. |
| P1 | 2026-12-08 | **D10** desktop migrations | ✅ Fixed. Create/migrate plus `user_version` now run in one transaction. A database newer than the app is refused with a clear message instead of being re-stamped. | New `DesktopMigrationTest` upgrades snapshots v1–v4 to v5 and checks the refusal. |
| P1 | 2026-12-08 | **S1** local study days | ✅ Fixed. Review counts are bucketed per quarter hour in SQL and grouped into local study days in Kotlin, so the heatmap, streak, minutes today and reminder agree in every time zone (including half-hour zones). | New `LocalDayCountsTest` (New York evening, Berlin before 4 am, Kolkata). |
| P1 | 2026-12-08 | **D6** dropped push on leaving | ✅ Fixed. A sync asked for while one runs makes the running sync go round once more (at most 3 rounds), instead of being dropped. `onStop` pushes on a process-wide scope rather than the activity's. | Code review only: `Cloud` is Android-only, so desktop tests can't exercise it. Not tested on a phone. |
| P1 | 2026-12-08 | **X3** version code | ✅ Fixed. `release.sh` uses max(commit count, newest release + 1) and passes it as `-Pmnemo.versionCode`, so codes never go down after a rebase or squash. | Script reviewed. |
| P1 | — | **X2** release signing key | ⏸ Not started (needs your decision). Switching from the debug key to the real release key means uninstalling and reinstalling on both phones, with a backup/restore. | — |
| P3 | 2026-12-08 | **P3** concept index | ✅ Added `card_concept(concept_id)` index in the same migration. | Migration verified (`verifyCommonMainMnemoDatabaseMigration`). |

Test suite after P1: **175 tests, 0 failures** (165 + 10 new). Lint clean. The release APK builds.

| Batch | Date | Findings | Status | Verification |
|---|---|---|---|---|
| P0/P1 | 2026-12-11 | **B1** CI | ✅ Confirmed green. Both jobs (desktop, android-release) passed on the P1 push (run 48166059427). | GitHub Actions. |
| P2 | 2026-12-11 | **S2** same-day review | ✅ Fixed. A Review card answered again within a day uses the short-term stability formula, as py-fsrs does. Elapsed days stay fractional (a deliberate difference from py-fsrs's whole days, unchanged here). | New `FsrsTest.reviewCardAnsweredAgainTheSameDayUsesShortTermStability`. |
| P2 | 2026-12-11 | **S3** `!!` in scheduler | ✅ Fixed. A Review or Relearning card without memory state gets stability from its last interval (at least the initial Good stability) and a default difficulty, instead of crashing. | New `FsrsTest.reviewCardWithoutMemoryStateIsGradedInsteadOfCrashing`. |
| P2 | 2026-12-11 | **D5** mixed snapshot chunks | ✅ Fixed (partly). Each uploaded chunk carries its snapshot hash. A download that finds a chunk from another upload re-reads, up to 3 tries, instead of failing on a corrupt gzip. Chunks without a hash (older uploads) are accepted. **Still open:** incremental sync (P1 perf). | Android compiles. Not testable on desktop (Firestore), and not tested on a phone. |
| P2 | 2026-12-11 | **X1** key encryption at rest | ✅ Fixed on Android. `ai-key.txt` holds AES-GCM text sealed with an Android Keystore key (`platform/Secrets`). A plain key from before is encrypted on first read. Desktop keeps the owner-only (0600) file; an OS keychain would need a new dependency. | New on-device test `OnDeviceSecretsTest` (compiles; **not run**, no phone connected). The desktop `AiKeyStorageTest` still passes. |
| P2 | 2026-12-11 | **U1** accessibility labels | ✔ No change needed. The finding was overstated: a scan of every `contentDescription = null` found each one either inside a button that has its own `semantics { contentDescription }` label, or next to visible text. Both `IconButton`s have labels. | Scripted scan of `ui/**`. |
| P2 | 2026-12-11 | Flaky `ScreenshotTest` (new finding) | ✅ Fixed. It failed once in a full run (Compose "Inserted child … parent not found" from hand-driven frames racing background loading). A screen hitting that error is now rendered again, up to 3 times. This matters because `release.sh` now gates on the full suite. | Passed in isolation twice and in the full run afterwards. |
| P2 | — | **A1/A2** global prefs / split `JsonBackup` | ⏸ Not started. A refactor with no behaviour change; better as its own batch. | — |
| P2 | — | **D7** review history on delete | ⏸ Needs your decision: keep review history when a card is deleted (as Anki does), or keep today's behaviour. | — |

Test suite after P2: **177 tests, 0 failures** (175 + 2 new). Lint clean. The release APK builds.

Test suite after P0: **165 tests, 0 failures** (162 + 3 new). Lint clean. The release APK builds.

---

## A. Executive summary

**What Mnemo is:** a Kotlin Compose Multiplatform spaced-repetition app (Android and desktop) with an FSRS-6 scheduler, SQLDelight/SQLite storage, Anki `.apkg` import/export, a downloadable deck catalog, Firestore-based "snapshot" sync between phones, self-updates from GitHub Releases, and optional AI card generation (Anthropic or Gemini, using the user's own key). About 34k lines of Kotlin, not counting seed decks.

**Overall assessment:** for a single-developer project this is well above average. The core domain (the FSRS port, daily limits and queue building, undo, day boundaries) is careful, commented and tested. Most "why" comments explain real past bugs. The data layer has migrations with `verifyMigrations`, WAL, foreign keys and transactional grading. The weak spots are around the core: sync semantics for decks, how media files are named, release engineering, and secret handling. CI has been red for over two weeks without anyone noticing.

| | |
|---|---|
| **Engineering quality** | Good core, uneven edges |
| **Biggest strengths** | FSRS port pinned to reference values; `DailyQueue` limits shared by every screen; atomic prefs writes; transactional answer and undo; tombstone-based note sync; 162 passing desktop tests; DB-isolated on-device test build |
| **Biggest weaknesses** | Sync drops deck settings, renames and deletions; Anki media is stored by original filename and gets overwritten; API key in plain prefs backed up by Android Auto Backup; CI permanently red; public releases signed with the machine's debug key; version code = git commit count |
| **Production readiness** | Fine for personal use on the author's devices. Not ready for distribution to other users until the P0/P1 items below are fixed. |

### Verified facts from this audit
- `./gradlew :composeApp:desktopTest`: **162 tests, 0 failures, 0 errors, 0 skipped** across 43 classes. `ScreenshotTest` takes 71 s of the run; every other class takes under 2 s.
- `./gradlew ktlintCheck`: **fails**, with 72 violations in 4 files: `platform/Ai.kt`, `ui/editor/AiCards.kt`, `ui/editor/DeckPicker.kt` and `jvmSharedMain/.../Ai.jvm.kt`.
- GitHub Actions (`gh run list`): **the last 15 CI runs on `main` failed** (2026-12-04 → 2026-12-08). The Android job fails earlier, in `android-actions/setup-android` (`sdkmanager … failed with exit code 1`, "Failed to find package 'tools'").
- On-device instrumented tests (`androidInstrumentedTest`) were **not run**, because they need a connected phone.

---

## B. Findings

Severity: **Critical / High / Medium / Low**. Status: **Confirmed** (reproduced by reading the code path end to end, by tool output, or by a test run) / **Risk** (plausible, not reproduced) / **Improvement**.

### Data integrity & sync

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| D1 | Bug / data | **High** | ✅ Fixed (P1) | `data/io/JsonBackup.kt` merge, deck pass (~L355–375) | During a merge, decks are matched by **name + parent**. When a match is found, only its id is reused and the remote `settings` are ignored. | `existing?.id ?: run { insert(...) }`: no settings update path. There are no deck uids and no `updated_at` on `deck`. | Deck settings (limits, retention, steps, easy days) **never sync** to a phone that already has the deck. | Add `uid` and `updated_at` to `deck` (migration 4.sqm), match by uid, and let the newer settings win, as note types already do. | M |
| D2 | Bug / data | **High** | ✅ Fixed (P1) | Same as D1 | Renaming a deck on phone A: the next merge of B's snapshot finds no deck with the old name on A and **re-creates it**. Deleting a deck on A: there is no deck tombstone, so B's snapshot brings it back. | Name-based matching with no `deleted_deck` table. Note tombstones exist (`note_tombstone` trigger), but there is nothing equivalent for decks. `SyncMergeTest` covers notes, reviews, deletions of notes and template edits, but has no deck rename/delete test. | Ghost decks (empty or partly filled) come back on every phone after renames or deletes. The user has to delete them on all devices at once. | Deck uid plus deck tombstones (same pattern as notes). Add tests for rename-on-A and delete-on-A. | M |
| D3 | Bug / data | **High** | ✅ Fixed (P0) | `data/io/ApkgImporter.kt` L209–218; `jvmSharedMain/platform/Files.jvm.kt` `MediaFiles.write` | Anki media is written under its **original filename** into one shared `media/` folder, overwriting any existing file of that name. | `MediaFiles.write(name, it)` → `File(dir(), safe(name)).writeBytes(...)`. Anki names such as `paste-1.jpg` and `image.png` are not unique across decks. `FullBackup.restore` comments that files are "named by content", which is true for editor uploads but not for apkg imports. | Importing a second deck **silently replaces pictures and audio in an earlier deck**. A zip-backup restore will not repair this, because it skips names that already exist. | Store media under a content hash (e.g. `sha1.ext`) and rewrite references in the imported fields, or prefix with a per-import id. Reuse the existing hash naming from the editor path. | M |
| D4 | Bug / data | Medium | ✅ Resolved via D3 | `data/catalog/DeckCatalog.kt` L166 | Catalog decks also write media by `m.name`. | Same overwrite path as D3. | Same as D3, limited to collisions between catalog and other decks. | Same fix as D3. | S |
| D5 | Design / sync | Medium | ✅ Partly fixed (P2: chunk check) | `platform/Cloud.android.kt` (chunks + meta); `domain/sync/CloudSync.kt` | Sync is a whole-collection snapshot without compare-and-set. `meta` and the chunks are read in separate calls. | Upload writes chunks plus meta in one batch. Download reads meta, then each chunk. A concurrent upload between the two reads mixes chunk versions, giving a corrupt gzip and a failed sync. | Rare failed syncs that retry later, plus a growing cost: every changed sync exports, gzips and uploads the **entire** collection, including the full review history. | Short term: store a version/hash in each chunk and retry on mismatch. Long term: incremental (per-entity) sync. | S / L |
| D6 | Bug | Medium | ✅ Fixed (P1, untested on device) | `MainActivity.onStop`; `CloudSync.syncOffMain` (`if (mutex.isLocked) return 0`) | If the `onStart` sync is still running when the user leaves, the `onStop` sync returns immediately, so that session's reviews are not pushed. The `onStop` sync also runs on `lifecycleScope`, which is cancelled when the activity is destroyed. | Code path. | The other phone does not see the reviews until the next open. Mostly harmless, but it makes sync feel unreliable. | Queue a follow-up sync ("dirty" flag) instead of dropping it. Run the push in a process-scoped scope or `WorkManager`. | S |
| D7 | Data / history | Medium | Confirmed | `ReviewLog.sq`: `card_id … REFERENCES card(id) ON DELETE CASCADE` | Deleting a card or note deletes its review history. | Schema. | Deleting cards changes stats and retention history, and the FSRS optimizer loses training data. Anki keeps the revlog. | Decide deliberately: `ON DELETE SET NULL`/keep, or keep the current behaviour and document it. | S |
| D8 | Bug | Low | Confirmed | `Card.sq` `newCards` shuffled order | `(card.id * 1103515245 + :seed) % 2147483647`: changing `:seed` only **rotates** the same cyclic order. It does not reshuffle. | Adding a constant mod p preserves cyclic order. | "Random" new-card order is the same sequence every day, only starting at a different point. | Mix the seed in multiplicatively or hash it (e.g. `((id ^ seed) * a) % p`), or shuffle in Kotlin with `Random(seed)`. | S |
| D9 | Bug | Low | Confirmed | `Card.sq` `syncFingerprint` | The fingerprint uses sums (`total(due)`, `total(state)`, …), which can collide, for example when two cards swap values. | Sum-based. | A real change could be skipped. This is unlikely, because `remote != last` is checked as well. | Add `max(last_review)` or use a change counter (a trigger-maintained `rev` table). | S |
| D10 | Robustness | Medium | ✅ Fixed (P1) | `desktopMain/data/db/DriverFactory.desktop.kt` `migrate()` | Desktop migrations do not run inside a transaction, and a DB newer than the app (`current > target`) is silently opened and then **stamped down** to `target`. | `Schema.migrate(...)` followed by an unconditional `PRAGMA user_version = $target`. | A crash mid-migration leaves a half-migrated DB. Opening a newer DB with an older desktop build marks it as an older version, and the next upgrade re-runs migrations, which fail on `ALTER TABLE ADD COLUMN`. | Wrap in `BEGIN … COMMIT`, and refuse to open (with a clear error) when `current > target`. | S |

### Scheduling & day logic

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| S1 | Bug | Medium | ✅ Fixed (P1) | `ReviewLog.sq` `dailyCounts`; `domain/stats/Stats.kt` `reviewsByLocalDate` | The heatmap, streak and "reviewed today" data are grouped by **UTC day** and then mapped to a local study date using the UTC noon of that day. | `reviewed_at / 86400000` buckets, then `localDate(dayIndex*DAY_MS + DAY_MS/2)`. | West of UTC (e.g. UTC-5), evening reviews count toward tomorrow, so the reminder can say "keep your streak" after you already studied, and streaks can break. East of UTC, reviews between midnight and the day-start hour are attributed to the wrong study day. | Group in Kotlin from `since(...)` timestamps with `localDate()`, or pass the zone offset plus day-start shift into the SQL. | S |
| S2 | Correctness | Low–Med | ✅ Fixed (P2) | `domain/scheduler/Scheduler.kt` `CardState.Review` branch | A review card answered again within 1 day uses the long-term formula. py-fsrs (v5/v6) uses `short_term_stability` when `days_since_last_review < 1` in Review state too. Elapsed days are also fractional here, while py-fsrs uses whole days. | Compared against the class doc ("mirrors py-fsrs `review_card` step by step"). | Same-day re-reviews (custom study, early review) barely change stability, so intervals differ from Anki/py-fsrs. | Add the `< 1 day` short-term branch in Review state. Decide on and document fractional vs whole days, and pin with a test. | S |
| S3 | Robustness | Low | ✅ Fixed (P2) | `Scheduler.kt` `stability!!` / `difficulty!!` in Review and Relearning | A review-state card with null memory state crashes grading. | The importers set stability today (`ApkgImporter` L467/479), but any future import path, a bad backup or a sync from an older build could produce such a card. | A crash during review, which is the core loop. | Fall back to `initialStability(Good)` / a difficulty estimate instead of `!!`. | S |
| S4 | UX / design | Low | Improvement | `Card.sq` `dueCards` uses `due <= :now` | Review cards become due at the exact time of day they were last answered, not at the day boundary as in Anki. | `due = now + days*DAY_MS`. | The Today count grows during the day, and cards answered in the evening can't be done the next morning. This may be intentional. | Consider a "due by end of study day" cutoff for Review-state cards. | S |

### Security & privacy

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| X1 | Security | **High** | ✅ Fixed (P0 + P2 Keystore encryption on Android) | `platform/Ai.kt` (`Prefs` key `ai.anthropicKey`); `AndroidManifest.xml` `android:allowBackup="true"` with no `dataExtractionRules`/`fullBackupContent` | The user's paid AI API key is stored in plain text in `prefs.json`, and Android Auto Backup / device-to-device transfer copies the whole app data directory. | Manifest. No backup-rules XML in `res/xml`. | The key leaves the device (into Google Drive backups and device transfers) without the user knowing, and is readable on rooted devices or in desktop data dirs. | Exclude `prefs.json` (or the key) with `dataExtractionRules`/`fullBackupContent`. Store the key in Android Keystore-backed `EncryptedSharedPreferences`-style storage, and use OS keychain or file permissions `600` on desktop. | S |
| X2 | Release security | **High** | Confirmed | `scripts/release.sh` (`-Pmnemo.signing=debug`) | Public GitHub releases are signed with `~/.android/debug.keystore`. | Script comment and flag. | The debug keystore has a well-known password and is often regenerated or lost. If it is lost, installed copies can **never update again**. The `signature`-level `INBOX` permission also trusts anything signed with that key. | Move releases to the real release keystore (already supported by `keystore.properties`), back it up off-machine, and plan a one-time migration (backup → reinstall → restore). | M |
| X3 | Release engineering | Medium | ✅ Fixed (P1) | `composeApp/build.gradle.kts` `versionCode = gitCommitCount`; `release.sh` tag `v<count>` | The Android version code equals the commit count on the current branch. | `git rev-list --count HEAD`. | A squash, rebase or history rewrite lowers the count, and phones then never see newer releases (`Updater.check` filters `> current`). CI builds get `versionCode = 1`. | Keep a monotonically increasing explicit code (file or tag-derived). Fail the release script if the code is not greater than the latest tag. | S |
| X4 | Security | Low | Risk | `InboxProvider.kt` | Signature-protected `call()` does `runBlocking` DB work on a binder thread and scans all vocab notes for duplicates. `renameTopic` with an empty `from` can match a sub-deck named "". | Code path. | Low (same-signer callers only), but there is no input validation beyond `word` non-empty, and no length limits. | Trim and cap field lengths, reject an empty `from`, and index the duplicate check. | S |
| X5 | Robustness | Low | Risk | `Files.jvm.kt` `unzip` | Every entry is read fully into memory, with no size limit (zip bomb / OOM on a malicious `.apkg`). Entry names are sanitized only at `MediaFiles.safe` (basename). `..` or `.` as a basename are not rejected but fail harmlessly. | Code. | A crash on hostile or huge imports. | Cap the total uncompressed size and entry count. Stream media straight to disk. | S |
| X6 | Privacy | Low | Improvement | `Cloud.android.kt` L168–169 | Every upload writes the user's email to a top-level Firestore doc "so tools can find the account". | Comment. | Not harmful under the rules (`users/{uid}` is owner-only, verified in `firebase/firestore.rules`), but it is extra PII. | Keep only if the quiz task needs it. Otherwise drop it. | S |
| X7 | Logging | Low | Confirmed | `ui/review/ReviewViewModel.kt` L112 `println("MNEMO_REVIEW_ERROR " + …)` | Debug println in production code. | grep. | Noise in logcat. No secrets involved. | Route through `ErrorLog`/`logged`. | S |

Checked and found OK: Firestore rules are owner-only. `google-services.json`, `keystore.properties` and `.env` are gitignored and **not tracked** (`git ls-files` confirmed). Updater rejects APKs whose package name differs, and Android verifies the signature. The FileProvider is not exported. `ReminderReceiver` and `DueWidget` are not exported. The release build uses R8. The debug build has its own application id, so tests can't touch real data.

### Build, CI & configuration

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| B1 | CI | **High** | ✅ Fixed (P0; CI run pending) | `.github/workflows/ci.yml` | CI has failed on **every push for at least 15 runs**. The lint job fails (72 ktlint violations in 4 files), and the Android job fails in `setup-android`. | `gh run list`; local `ktlintCheck` output. | CI no longer catches anything. R8 or shrinker breakage in release would go unnoticed, and the project's "always publish a release" workflow ships unchecked builds. | Run `make format` (or fix the 4 files), pin `android-actions/setup-android` with explicit `packages:` (the default tries to install the removed `tools` package), and make `release.sh` refuse to run while lint or tests fail. | S |
| B2 | Config | Low | Confirmed | `composeApp/build.gradle.kts` | Several dependencies are declared inline instead of in `libs.versions.toml` (`anthropic-java:3.3.0`, `profileinstaller`, `exifinterface`). | File. | Version drift. Dependabot/Renovate can't see them consistently. | Move them to the version catalog. | S |
| B3 | Config | Low | Confirmed | `compose.desktop … packageVersion = "0.1.0"` | Desktop packages are always 0.1.0, while Android is `0.1.<count>`. | File. | MSI/DEB upgrades won't work. | Derive from the same version source as X3. | S |
| B4 | Docs / config | Low | Confirmed | `.env.example`, `README.md` | `.env.example` describes OpenAI/Ollama providers and env-var keys that the code doesn't use. The README says AI is "Photo to cards … the only AI feature" with an Anthropic key, but the code also has Gemini and AI-answered "Add cards" mode. | grep of `Ai.kt`/`Ai.jvm.kt`. | Misleading for contributors and users. | Delete `.env.example` or update it. Update the README AI row. | S |
| B5 | Config | Low | Risk | `Ai.jvm.kt` `MODEL = "claude-opus-5-5"`, `effort LOW`, `maxTokens 16000` | A hard-coded model id. Gemini uses `gemini-flash-latest`, a moving alias. | File. | Model retirement breaks the feature with an "error 404" message. | Keep model ids in one place with a clear "model not found" error message. | S |
| B6 | Dependencies | Low | Not checked | All | No automated dependency vulnerability scanning (no Dependabot/Renovate config). | `.github/` has only `ci.yml`. | Silent CVEs over time. | Enable Dependabot for Gradle and Actions. | S |

### Architecture & code quality

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| A1 | Architecture | Medium | Confirmed | `platform/Prefs.kt` (global object), `DayStart`, `StudyModes`, `Ai`, `CloudSync` singletons | Global mutable singletons read inside domain logic (`startOfLocalDay` reads `DayStart.hour` → `Prefs`). | Code. | Domain functions are not pure: tests depend on prefs files (worked around with `mnemo.dataDir`), and parallel tests can interfere. | Inject a small `Settings` interface via `AppGraph`. Keep `Prefs` as the platform implementation. | M |
| A2 | Architecture | Medium | Confirmed | `JsonBackup.kt` (593 lines) | One object owns backup format, export, restore, restore-deleted **and** sync merge. | File. | The riskiest logic in the app (D1/D2) lives in the hardest-to-read file. | Split into `BackupFormat`, `BackupExporter`, `CollectionMerger`. Move the merge policy (who wins) into small testable functions. | M |
| A3 | Code quality | Low | Confirmed | `ui/today/TodayScreen.kt` (841), `SettingsScreen.kt` (728), `GetDecksDialog.kt` (693), `DeckListScreen.kt` (684), `BrowseScreen.kt` (679) | Very large composable files. | `wc -l`. | Slower to change and to review. Recomposition scopes are harder to reason about. | Split by section when they are next touched. Don't rewrite them proactively. | M |
| A4 | Code quality | Low | Confirmed | `di/AppGraph.setParameters` | Odd formatting (`if (parameters ==\n null\n)`), a sign the formatter was fighting the code. | File. | Cosmetic. | Clean up when touched. | S |
| A5 | Error handling | Low | Risk | 68 `runCatching`/broad catches in `commonMain` | `runCatching` also swallows `CancellationException`, which can break structured cancellation (e.g. a cancelled sync reports "Failed"). | grep count. | Odd states after a screen closes mid-operation. | Use a `runCatchingCancellable` helper that rethrows `CancellationException`. | S |
| A6 | Dead config | Low | Confirmed | `garbage/` (gitignored) | It contains a phone backup (`mnemo-phone-backup-20261116-2238`) and prompts inside the project tree. | `ls`. | Not tracked, but personal data sits inside the repo folder, where tools (including AI tools) read it. | Move it out of the project directory. | S |

### Performance & scalability

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| P1 | Performance | Medium | Confirmed | `CloudSync` → `JsonBackup.export` | Each changed sync serializes the entire collection, including **all review logs**, into one JSON string, then hashes, gzips and base64-encodes it in memory. The same happens for the daily cloud copy. | Code. | Cost grows linearly with history. At 10× today's data (e.g. 100k+ review logs), sync on app stop becomes slow and memory-heavy on low-end phones. | Short term: skip review logs older than the last synced watermark. Long term: incremental sync (D5). | L |
| P2 | Performance | Low | Confirmed | `InboxProvider` duplicate check, `NoteRepository` / `DailyQuiz` `selectAll()` | Full table scans plus JSON decoding of every note for lookups. | Code. | Fine now, linear later. | Targeted queries. Optionally store a normalized "sort field" column. | S |
| P3 | Performance | Low | ✅ Fixed (P1 migration) | `Concept.sq` | `card_concept` has a PK on `(card_id, concept_id)` but no index on `concept_id`. | Schema. | `cardsForConcept` scans the table. | Add an index in the next migration. | S |
| P4 | Test perf | Low | Confirmed | `ScreenshotTest` | 71 of roughly 85 test-seconds. | Test XML. | A slow local loop. | Tag it and exclude it from `make test`, but keep it in CI. | S |

### UI/UX (code-level review; no live walkthrough was done this phase)

| ID | Category | Sev | Status | Location | Problem | Evidence | Impact | Recommendation | Effort |
|---|---|---|---|---|---|---|---|---|---|
| U1 | Accessibility | Medium | ✔ Not an issue (re-checked P2) | `ui/**` | 32 `contentDescription = null` against 19 explicit descriptions. Several of the null ones are on icon-only buttons. | grep. | TalkBack users can't identify some actions. | Audit icon-only `IconButton`s and give each a label. Decorative icons can stay null. | S |
| U2 | Consistency | Low | Confirmed | `ui/**` (non-theme) | 11 raw `Color(0x…)` literals and 46 hard-coded `sp` sizes outside `ui/theme`. | grep. | Drift from the design tokens. The text-size preference may not scale these. | Route them through `MnemoColors` / `MaterialTheme.typography`. | S |
| U3 | UX | Low | Confirmed | Consequence of D3 | Images that silently changed after an import look like corruption to the user. | See D3. | Trust. | Fix D3. | — |

---

## C. Prioritized action plan

**P0 — fix immediately**
1. **B1** Get CI green (format 4 files, fix the `setup-android` step). Make `release.sh` refuse to publish when lint or tests fail.
2. **D3/D4** Stop media overwrites on import (content-hashed names plus reference rewrite).
3. **X1** Exclude the API key (prefs) from Android backup, and move the key to encrypted storage.

**P1 — soon**
4. **D1/D2** Deck uid, `updated_at` and tombstones, so settings, renames and deletions sync correctly.
5. **X2/X3** Real release key plus a monotonic version code (one migration, done once).
6. **S1** Local-time grouping for heatmap, streak and reminder.
7. **D10** Transactional desktop migrations, and refuse to open a newer DB.
8. **D6** Don't drop the "push on leave" sync.

**P2 — quality**
9. **S2/S3** FSRS same-day review branch; no `!!` in the scheduler.
10. **A2** Split `JsonBackup`; **A1** inject settings instead of global `Prefs` in domain code.
11. **D5/P1** Chunk-version check now; plan incremental sync.
12. **D7** Decide the review-history retention policy on delete.
13. **U1** Accessibility labels.

**P3 — nice to have**
14. D8, D9, P2–P4, B2–B6, A3–A6, U2, X4–X7.

---

## D. Architectural assessment

**Keep as is:**
- The FSRS port (`Fsrs`, `Scheduler`) with its reference-pinned tests.
- `DailyQueue` as the single source of truth for counts and queues, plus the grouped `Snapshot` queries.
- SQLDelight with schema snapshots and `verifyMigrations`.
- Note uids and tombstones.
- Hand-wired `AppGraph`. It is small enough that a DI framework would be over-engineering.
- The separate debug application id for on-device tests.

**Simplify:**
- `JsonBackup` (split it, see A2).
- Global `Prefs` reads inside domain code (inject them instead).
- The large composable files, when they are next touched.

**Restructure:**
- **Sync identity for decks** (D1/D2). This is the one real structural gap. Every entity that syncs needs a stable uid, an edit time and a tombstone. Notes and note types already follow this pattern; decks (and concepts) do not.
- **Media identity** (D3). Media needs content-addressed names.

Incremental sync (P1) is the long-term direction, but the snapshot model is acceptable at the current scale once D1, D2 and D5 are fixed.

---

## E. Missing tests

1. Sync: deck **rename** on A → B merges → no ghost deck (D2).
2. Sync: deck **delete** on A → stays deleted after merging B (D2).
3. Sync: deck **settings** change propagates (D1).
4. Import of two `.apkg` files that share a media filename → both decks keep their own image (D3).
5. Heatmap and streak in a non-UTC zone (e.g. `America/New_York`, 20:00 local) (S1). This needs a clock and timezone seam.
6. Scheduler: Review-state card answered twice within 1 day matches py-fsrs (S2).
7. Scheduler: Review card with null stability does not crash (S3).
8. Desktop migration from each schema snapshot `1.db`…`3.db` to current, plus refusing a newer DB (D10). SQLDelight `verifyMigrations` checks schema shape, not driver behaviour.
9. Shuffled new-card order differs across days (D8).
10. Updater: version comparison and release-asset selection (pure function extracted from `Updater.check`).
11. `InboxProvider` add, duplicate and rename contract. It runs only on device today, and no instrumented test covers it.
12. `CloudSync`: an `onStop` sync during an in-flight sync is not lost (D6).

Existing tests are meaningful: they assert behaviour, not just compile. The suite was stable in this run (no flakes seen in one run; flakiness was not measured).

---

## F. Improvement roadmap (ordered, with dependencies)

1. **CI green** (B1). Everything else relies on CI to catch regressions.
2. **Release guardrails** (X3 → X2). Fix the version code first, then switch to the release key in one announced update. This depends on 1.
3. **Backup exclusion and key storage** (X1). Independent.
4. **Schema migration 4**: deck `uid`/`updated_at`/tombstones, `card_concept(concept_id)` index, optional review-log FK change (D1, D2, P3, D7). Include transactional desktop migration (D10) in the same release.
5. **Merge logic for decks** plus tests E1–E3. Depends on 4. Do the `JsonBackup` split (A2) first, or together with this step.
6. **Content-addressed media** plus reference rewrite and test E4 (D3/D4). Independent of 4/5, but must ship before or with the next catalog update.
7. **Day-logic fixes** (S1) with a timezone seam. This unlocks test E5.
8. **Scheduler fixes** (S2/S3) with tests E6/E7.
9. **Sync robustness** (D5 chunk versions, D6 queued push).
10. **P3 polish** items as files are touched.

---

## G. Final verdict

- **What is good:** the scheduling core, the daily-limit logic, transactional review and undo, atomic prefs, a migration discipline, honest and useful comments, and a real test suite that passes (162/162). The product is coherent and feature-rich.
- **What is poorly engineered:** decks have no sync identity; media is stored under non-unique names; release signing and versioning rely on the debug key and the commit count.
- **What is fragile:** whole-snapshot sync (cost and non-atomic reads), global `Prefs` reads inside domain logic, the hard-coded AI model ids, and a CI that has been red for weeks, so nothing is guarding these.
- **What is missing:** deck uids and tombstones, media hashing, backup exclusion rules, dependency scanning, a desktop update and versioning story.
- **What blocks "production-ready":** B1 (no working CI), D1–D3 (silent data problems in sync and import), X1–X3 (secret exposure via backups; a release key that can be lost and a version scheme that can go backwards).

---

## Areas not fully inspected (and why)

| Area | Why |
|---|---|
| Most UI screens (`ui/**`) line by line | Reviewed with greps for accessibility, colours and sizes, and by structure. No live click-through of every screen this phase. The project memory notes that scripted screenshots don't work on this GNOME desktop, and no phone session was started. |
| On-device tests (`androidInstrumentedTest`) | They need a connected phone, so they were not run. |
| `ApkgExporter`, `CsvImporter/Exporter`, `MarkdownImporter`, `LatexText`, `ArabicGloss`, `ConceptSuggester`, `WeakSpots`, `FsrsOptimizer` | Only skimmed or not opened. They are covered by existing tests in part (`ApkgImportTest`, `MarkdownImportTest`, `LatexTextTest`, `CatalogExportTest`). |
| Seed deck content (`src/seedDecks`, `catalog/decks/*.json`, `scripts/seed`) | Content, not logic. Covered by per-deck tests. |
| Dependency CVEs | No scanner was run (no network audit tool configured). Versions look current for late 2026. |
| Firebase project console settings (auth providers, App Check, quotas) | Not visible from the repo. Only `firestore.rules` was verified. |
| Desktop platform pieces (`Speech.desktop`, `Photo.desktop`, `Cloud.desktop`) | Small stubs, skimmed by size only. |
| Performance measurements | No profiling was done. The performance findings come from code reading (complexity), not from measured timings. |
