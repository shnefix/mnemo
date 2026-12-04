package app.mnemo

import app.mnemo.data.db.DriverFactory
import app.mnemo.data.io.DeckTrash
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.CardState
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.Rating
import app.mnemo.domain.review.ReviewSession
import app.mnemo.domain.review.StudyMode
import app.mnemo.domain.review.StudyModes
import app.mnemo.platform.Clock
import app.mnemo.platform.appDataDir
import app.mnemo.ui.components.UndoCenter
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The Undo bar's actions: what they take back must come back exactly. */
class UndoTest {
    private class TestClock(
        var time: Long,
    ) : Clock {
        override fun now(): Long = time
    }

    private fun graph(clock: Clock): AppGraph =
        AppGraph.create(DriverFactory(), dbPath = null, clock = clock, fuzz = null).also { runBlocking { it.seed() } }

    /** Taps Undo on [o] and waits (up to 2 s) until [done] says it has taken effect. */
    private suspend fun undoAndWait(
        o: UndoCenter.Offer,
        done: suspend () -> Boolean,
    ) {
        UndoCenter.undo(o)
        repeat(100) { if (!done()) delay(20) }
        assertEquals(true, done(), "undo took effect")
    }

    @Test
    fun undoingACardResetBringsBackItsSchedule() =
        runBlocking {
            val clock = TestClock(System.currentTimeMillis())
            val g = graph(clock)
            val basic = g.notes.noteTypeOf(NoteKind.Basic)
            val deck = g.decks.createByPath("Undo test")
            repeat(3) { g.notes.create(deck, basic, mapOf("Front" to "q$it", "Back" to "a"), emptyList()) }
            val s = ReviewSession(g, deck)
            s.load()
            repeat(3) { s.answer(Rating.Good, responseMs = 1000) }
            val ids = g.cards.dueQueue(listOf(deck), clock.now() + 1000L * 86_400_000L, 0, Int.MAX_VALUE).map { it.id }
            val before = ids.mapNotNull { g.cards.byId(it) }
            assertEquals(3, before.size)

            // What Browse › Reset does, and the Undo it offers.
            before.forEach { g.cards.reset(it.id, clock.now()) }
            assertEquals(setOf(CardState.New), ids.map { g.cards.byId(it)!!.state }.toSet())
            UndoCenter.offer("Reset 3 cards") { before.forEach { g.cards.save(it) } }
            undoAndWait(assertNotNull(UndoCenter.offer.value)) { ids.map { g.cards.byId(it)!! } == before }

            assertEquals(before, ids.map { g.cards.byId(it)!! })
            assertNull(UndoCenter.offer.value, "the bar goes after Undo")
        }

    @Test
    fun undoingADeckDeleteBringsTheDeckBack() =
        runBlocking {
            File(appDataDir(), DeckTrash.DIR).deleteRecursively()
            val clock = TestClock(System.currentTimeMillis())
            val g = graph(clock)
            val basic = g.notes.noteTypeOf(NoteKind.Basic)
            val deck = g.decks.createByPath("Gone and back")
            repeat(5) { g.notes.create(deck, basic, mapOf("Front" to "q$it", "Back" to "a"), emptyList()) }

            val entry = assertNotNull(DeckTrash.delete(g, deck))
            assertEquals(0L, g.notes.countAll())
            UndoCenter.offer("Deleted “Gone and back”") { DeckTrash.restore(g, entry) }
            undoAndWait(assertNotNull(UndoCenter.offer.value)) { g.notes.countAll() == 5L }

            assertEquals(5L, g.notes.countAll())
            assertNotNull(g.decks.all().firstOrNull { it.path == "Gone and back" })
            Unit
        }

    @Test
    fun undoingAModeDeleteBringsItBackAsCurrent() =
        runBlocking {
            val saved = StudyModes.put(StudyMode(0, "Undo mode", listOf(1L)))
            StudyModes.select(saved.id)
            StudyModes.delete(saved.id)
            assertNull(StudyModes.byId(saved.id))
            assertNull(StudyModes.current())

            StudyModes.put(saved)
            StudyModes.select(saved.id)
            assertEquals(saved, StudyModes.current())
            StudyModes.delete(saved.id)
            StudyModes.select(null)
        }
}
