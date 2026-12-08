package app.mnemo

import app.mnemo.data.db.DriverFactory
import app.mnemo.data.io.JsonBackup
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.CardTemplate
import app.mnemo.domain.model.DeckSettings
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.NoteType
import app.mnemo.platform.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class SyncMergeTest {
    private class TestClock(
        var time: Long,
    ) : Clock {
        override fun now(): Long = time
    }

    private fun graph(clock: Clock): AppGraph =
        AppGraph.create(DriverFactory(), dbPath = null, clock = clock, fuzz = null).also { runBlocking { it.seed() } }

    @Test
    fun syncingTwoPhonesMergesInsteadOfDuplicating() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            val deck = a.decks.createByPath("Sync::Test")
            val basic = a.notes.noteTypeOf(NoteKind.Basic)
            repeat(3) {
                clock.time += 1000
                a.notes.create(deck, basic, mapOf("Front" to "q$it", "Back" to "a$it"), emptyList())
            }
            val baseB = b.notes.countAll()

            // First sync A → B copies everything; a second sync of the same file changes nothing.
            JsonBackup.merge(b, JsonBackup.export(a))
            assertEquals(baseB + 3, b.notes.countAll())
            assertEquals(0, JsonBackup.merge(b, JsonBackup.export(a)))
            assertEquals(baseB + 3, b.notes.countAll())

            // B edits a note; syncing B → A brings the edit over without a duplicate.
            val baseA = a.notes.countAll()
            val edited = b.notes.observeAllOnce().first { it.fields["Front"] == "q1" }
            clock.time += 60_000
            b.notes.update(edited.id, edited.deckId, mapOf("Front" to "q1 (fixed)", "Back" to "a1"), emptyList())
            JsonBackup.merge(a, JsonBackup.export(b))
            val fronts = a.notes.observeAllOnce().map { it.fields["Front"] }
            assertEquals(true, "q1 (fixed)" in fronts)
            assertEquals(false, "q1" in fronts)
            // A gains B's own seeded notes, but none of the shared ones twice.
            assertEquals(baseA + baseB, a.notes.countAll())
        }

    @Test
    fun notesCreatedInTheSameMillisecondStayDistinct() =
        runBlocking {
            // An .apkg import stamps every note with one time; sync must not fold them together.
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            val deck = a.decks.createByPath("Bulk")
            val basic = a.notes.noteTypeOf(NoteKind.Basic)
            repeat(5) { a.notes.create(deck, basic, mapOf("Front" to "f$it", "Back" to "b$it"), emptyList()) }
            val baseB = b.notes.countAll()
            JsonBackup.merge(b, JsonBackup.export(a))
            assertEquals(baseB + 5, b.notes.countAll())
            JsonBackup.merge(a, JsonBackup.export(b))
            JsonBackup.merge(b, JsonBackup.export(a))
            assertEquals(a.notes.countAll(), b.notes.countAll())
        }

    @Test
    fun deletionsSyncInsteadOfComingBack() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            val deck = a.decks.createByPath("Del")
            val basic = a.notes.noteTypeOf(NoteKind.Basic)
            clock.time += 1000
            val keep = a.notes.create(deck, basic, mapOf("Front" to "keep", "Back" to "x"), emptyList())
            clock.time += 1000
            val drop = a.notes.create(deck, basic, mapOf("Front" to "drop", "Back" to "x"), emptyList())
            JsonBackup.merge(b, JsonBackup.export(a))
            JsonBackup.merge(a, JsonBackup.export(b))
            val countA = a.notes.countAll()

            // A deletes a note, then pulls B's (stale) copy: it must stay deleted…
            a.notes.delete(drop)
            JsonBackup.merge(a, JsonBackup.export(b))
            assertEquals(countA - 1, a.notes.countAll())
            // …and B, pulling A, deletes it too.
            JsonBackup.merge(b, JsonBackup.export(a))
            val fronts = b.notes.observeAllOnce().map { it.fields["Front"] }
            assertEquals(false, "drop" in fronts)
            assertEquals(true, "keep" in fronts)
            assertEquals(a.notes.countAll(), b.notes.countAll())
            check(keep > 0)
        }

    @Test
    fun reviewsOnBothDevicesAreAllKept() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            val deck = a.decks.createByPath("Rev")
            val basic = a.notes.noteTypeOf(NoteKind.Basic)
            a.notes.create(deck, basic, mapOf("Front" to "q", "Back" to "a"), emptyList())
            JsonBackup.merge(b, JsonBackup.export(a))
            val logsBefore =
                a.db.reviewLogQueries
                    .since(0)
                    .executeAsList()
                    .size

            fun logOn(g: AppGraph, at: Long) {
                val card =
                    g.db.noteQueries
                        .selectAll()
                        .executeAsList()
                        .first { it.fields_json.contains("\"q\"") }
                val cardId =
                    g.db.cardQueries
                        .selectByNote(card.id)
                        .executeAsList()
                        .first()
                        .id
                g.db.reviewLogQueries.insert(cardId, 3, 0, 0, null, null, 0, 0, 0, 0, null, null, 1000, "flip", null, null, 0, at)
                g.db.cardQueries.updateScheduling(2, at + 86_400_000, 3.0, 5.0, 0, 1, 1, 0, at, null, cardId)
            }
            logOn(a, clock.time + 1_000)
            logOn(b, clock.time + 2_000)
            JsonBackup.merge(a, JsonBackup.export(b))
            JsonBackup.merge(b, JsonBackup.export(a))
            assertEquals(
                logsBefore + 2,
                a.db.reviewLogQueries
                    .since(0)
                    .executeAsList()
                    .size,
            )
            assertEquals(
                logsBefore + 2,
                b.db.reviewLogQueries
                    .since(0)
                    .executeAsList()
                    .size,
            )
        }

    @Test
    fun templateEditsOnOnePhoneReachTheOther() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            val deck = a.decks.createByPath("Types")
            val draft =
                NoteType(
                    0,
                    "Word pair",
                    NoteKind.Custom,
                    listOf("Front", "Back", "Extra"),
                    listOf(
                        CardTemplate("Forward", "{{Front}}", "{{Back}}"),
                        CardTemplate("Backward", "{{Back}}", "{{Front}}"),
                    ),
                )
            val typeId = a.notes.createNoteType(draft)
            clock.time += 1000
            a.notes.create(deck, a.notes.noteType(typeId)!!, mapOf("Front" to "Hund", "Back" to "dog", "Extra" to "pet"), emptyList())
            JsonBackup.merge(b, JsonBackup.export(a))

            // A renames the type, drops "Forward", rewords "Backward" and adds "Extra card".
            clock.time += 60_000
            val edited =
                draft.copy(
                    id = typeId,
                    name = "Vocabulary pair",
                    templates =
                        listOf(
                            CardTemplate("Backward", "{{Back}} = ?", "{{Front}}"),
                            CardTemplate("Extra card", "{{Extra}}", "{{Front}}"),
                        ),
                )
            a.notes.updateNoteType(edited, removedTemplates = listOf(0))
            assertEquals(true, JsonBackup.merge(b, JsonBackup.export(a)) > 0)

            val typesB = b.notes.noteTypes().filter { it.kind == NoteKind.Custom }
            assertEquals(listOf("Vocabulary pair"), typesB.map { it.name })
            assertEquals(edited.templates, typesB.single().templates)

            fun templatesOf(g: AppGraph): List<Long> {
                val note =
                    g.db.noteQueries
                        .selectAll()
                        .executeAsList()
                        .first { it.fields_json.contains("Hund") }
                return g.db.cardQueries
                    .selectByNote(note.id)
                    .executeAsList()
                    .map { it.template_index }
            }
            assertEquals(listOf(0L, 1L), templatesOf(a))
            assertEquals(templatesOf(a), templatesOf(b))
            // Nothing new the second time, in either direction.
            assertEquals(0, JsonBackup.merge(b, JsonBackup.export(a)))
            assertEquals(0, JsonBackup.merge(a, JsonBackup.export(b)))
            assertEquals(1, a.notes.noteTypes().count { it.kind == NoteKind.Custom })
        }

    private suspend fun AppGraph.deckPaths() = decks.all().map { it.path }

    @Test
    fun deckSettingsChangedOnOnePhoneReachTheOther() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            val deck = a.decks.createByPath("Limits")
            JsonBackup.merge(b, JsonBackup.export(a))

            clock.time += 60_000
            a.decks.updateSettings(deck, DeckSettings(newPerDay = 7))
            JsonBackup.merge(b, JsonBackup.export(a))
            assertEquals(
                7,
                b.decks
                    .all()
                    .single { it.path == "Limits" }
                    .settings.newPerDay,
            )

            // B's stale copy does not undo it on A.
            JsonBackup.merge(a, JsonBackup.export(b))
            assertEquals(
                7,
                a.decks
                    .byId(deck)!!
                    .settings.newPerDay,
            )
        }

    @Test
    fun aRenamedDeckDoesNotComeBackUnderItsOldName() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            val deck = a.decks.createByPath("Old::Child")
            val parent =
                a.decks
                    .all()
                    .single { it.path == "Old" }
                    .id
            val basic = a.notes.noteTypeOf(NoteKind.Basic)
            a.notes.create(deck, basic, mapOf("Front" to "q", "Back" to "a"), emptyList())
            JsonBackup.merge(b, JsonBackup.export(a))

            clock.time += 60_000
            a.decks.rename(parent, "New")
            // A pulls B's copy (still "Old") before B has seen the rename: no ghost "Old" deck.
            JsonBackup.merge(a, JsonBackup.export(b))
            assertEquals(listOf("New", "New::Child"), a.deckPaths().filter { it.startsWith("Old") || it.startsWith("New") })
            JsonBackup.merge(b, JsonBackup.export(a))
            assertEquals(listOf("New", "New::Child"), b.deckPaths().filter { it.startsWith("Old") || it.startsWith("New") })
            assertEquals(
                1L,
                b.notes.countByDeck(
                    b.decks
                        .all()
                        .single { it.path == "New::Child" }
                        .id,
                ),
            )
        }

    @Test
    fun aDeletedDeckStaysDeletedOnBothPhones() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            val deck = a.decks.createByPath("Gone::Sub")
            val basic = a.notes.noteTypeOf(NoteKind.Basic)
            a.notes.create(deck, basic, mapOf("Front" to "q", "Back" to "a"), emptyList())
            JsonBackup.merge(b, JsonBackup.export(a))
            val notesB = b.notes.countAll()

            a.decks.delete(
                a.decks
                    .all()
                    .single { it.path == "Gone" }
                    .id,
            )
            JsonBackup.merge(a, JsonBackup.export(b))
            assertEquals(emptyList(), a.deckPaths().filter { it.startsWith("Gone") })

            JsonBackup.merge(b, JsonBackup.export(a))
            assertEquals(emptyList(), b.deckPaths().filter { it.startsWith("Gone") })
            assertEquals(notesB - 1, b.notes.countAll())
        }

    @Test
    fun aDeckDeletedOnOnePhoneButAddedToOnTheOtherIsKept() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            a.decks.createByPath("Busy")
            JsonBackup.merge(b, JsonBackup.export(a))

            a.decks.delete(
                a.decks
                    .all()
                    .single { it.path == "Busy" }
                    .id,
            )
            // B adds a card after the deletion (deletion records use the wall clock).
            clock.time = System.currentTimeMillis() + 60_000
            val busyB =
                b.decks
                    .all()
                    .single { it.path == "Busy" }
                    .id
            b.notes.create(busyB, b.notes.noteTypeOf(NoteKind.Basic), mapOf("Front" to "new", "Back" to "card"), emptyList())

            JsonBackup.merge(b, JsonBackup.export(a))
            assertEquals(listOf("Busy"), b.deckPaths().filter { it == "Busy" })
            JsonBackup.merge(a, JsonBackup.export(b))
            val busyA =
                a.decks
                    .all()
                    .single { it.path == "Busy" }
                    .id
            assertEquals(1L, a.notes.countByDeck(busyA))
        }

    @Test
    fun theSameDeckMadeOnBothPhonesBeforeUidsConverges() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(clock)
            val b = graph(clock)
            a.decks.createByPath("Shared")
            b.decks.createByPath("Shared")
            JsonBackup.merge(b, JsonBackup.export(a))
            JsonBackup.merge(a, JsonBackup.export(b))
            val uidA =
                a.db.deckQueries
                    .selectAll()
                    .executeAsList()
                    .single { it.name == "Shared" }
                    .uid
            val uidB =
                b.db.deckQueries
                    .selectAll()
                    .executeAsList()
                    .single { it.name == "Shared" }
                    .uid
            assertEquals(uidA, uidB)

            // From then on a rename travels by identity.
            clock.time += 60_000
            a.decks.rename(
                a.decks
                    .all()
                    .single { it.path == "Shared" }
                    .id,
                "Shared (renamed)",
            )
            JsonBackup.merge(b, JsonBackup.export(a))
            assertEquals(listOf("Shared (renamed)"), b.deckPaths().filter { it.startsWith("Shared") })
        }
}

private suspend fun app.mnemo.data.repo.NoteRepository.observeAllOnce() =
    observeAll().first()
