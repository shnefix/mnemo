package app.mnemo

import app.mnemo.data.db.DriverFactory
import app.mnemo.data.io.DeckTrash
import app.mnemo.data.io.JsonBackup
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.Rating
import app.mnemo.domain.review.ReviewSession
import app.mnemo.domain.scheduler.FsrsOptimizer
import app.mnemo.platform.Clock
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A deleted card's answers are kept (audit D7): stats keep them, sync and backups carry them once. */
class ReviewHistoryTest {
    private class TestClock(
        var time: Long,
    ) : Clock {
        override fun now(): Long = time
    }

    private fun graph(clock: Clock): AppGraph =
        AppGraph.create(DriverFactory(), dbPath = null, clock = clock, fuzz = null).also { runBlocking { it.seed() } }

    private class Setup(
        val clock: TestClock,
        val g: AppGraph,
        val deck: Long,
        val notes: List<Long>,
    )

    /** A deck with three notes, every card answered once. */
    private suspend fun reviewed(clock: TestClock = TestClock(1_750_000_000_000L)): Setup {
        val g = graph(clock)
        val deck = g.decks.createByPath("History")
        val basic = g.notes.noteTypeOf(NoteKind.Basic)
        val notes = (1..3).map { g.notes.create(deck, basic, mapOf("Front" to "q$it", "Back" to "a"), emptyList()) }
        val session = ReviewSession(g, deck).apply { load() }
        repeat(3) {
            clock.time += 10_000
            session.answer(Rating.Good, responseMs = 1000)
        }
        return Setup(clock, g, deck, notes)
    }

    private fun AppGraph.logs(): Long = db.reviewLogQueries.countAll().executeAsOne()

    private fun AppGraph.keptLogs(): Long =
        db.reviewLogQueries
            .allKeys()
            .executeAsList()
            .count { it.card_id == null }
            .toLong()

    @Test
    fun deletingACardANoteOrADeckKeepsTheAnswers() =
        runBlocking {
            val s = reviewed()
            assertEquals(3L, s.g.logs())
            val firstCard =
                s.g.cards
                    .byNote(s.notes[0])
                    .first()
            s.g.cards.delete(firstCard.id)
            assertEquals(3L, s.g.logs(), "card deleted")
            assertEquals(1L, s.g.keptLogs())
            s.g.notes.delete(s.notes[1])
            assertEquals(3L, s.g.logs(), "note deleted")
            assertEquals(2L, s.g.keptLogs())
            s.g.decks.delete(s.deck)
            assertEquals(3L, s.g.logs(), "deck deleted")
            assertEquals(3L, s.g.keptLogs())
            // Every kept answer still knows which card it was.
            assertTrue(
                s.g.db.reviewLogQueries
                    .allKeys()
                    .executeAsList()
                    .all { it.card_key?.contains(':') == true },
            )
            // Totals and the scheduler fit still read them; each kept card is its own history.
            assertEquals(
                3,
                s.g.reviewLogs
                    .since(0)
                    .size,
            )
            assertEquals(
                3,
                s.g.reviewLogs
                    .since(0)
                    .map { it.cardId }
                    .toSet()
                    .size,
            )
            assertTrue(
                s.g.reviewLogs
                    .since(0)
                    .all { it.cardId < 0 },
            )
            FsrsOptimizer.optimize(
                s.g.reviewLogs
                    .since(0)
                    .map { FsrsOptimizer.Review(it.cardId, it.rating, it.reviewedAt) },
            )
            Unit
        }

    @Test
    fun aDeletionOnOnePhoneKeepsTheAnswersOnBothWithoutCopies() =
        runBlocking {
            val s = reviewed()
            val b = graph(s.clock)
            b.sync(s.g)
            assertEquals(3L, b.logs())
            s.clock.time += 60_000
            s.g.notes.delete(s.notes[0])
            b.sync(s.g)
            assertEquals(3L, b.logs(), "B keeps the deleted card's answer")
            assertEquals(1L, b.keptLogs())
            s.g.sync(b)
            b.sync(s.g)
            assertEquals(3L, s.g.logs(), "no copies on A")
            assertEquals(3L, b.logs(), "no copies on B")

            // A fresh phone restoring A's backup gets the kept answer too.
            val c = graph(s.clock)
            JsonBackup.restore(c, JsonBackup.export(s.g))
            assertEquals(3L, c.logs())
            assertEquals(1L, c.keptLogs())
        }

    @Test
    fun restoringADeletedDeckTakesItsAnswersBack() =
        runBlocking {
            val s = reviewed()
            val entry = DeckTrash.delete(s.g, s.deck)!!
            assertEquals(3L, s.g.keptLogs())
            DeckTrash.restore(s.g, entry)
            assertEquals(3L, s.g.logs(), "not copied a second time")
            assertEquals(0L, s.g.keptLogs(), "back on their cards")
            val card =
                s.g.db.reviewLogQueries
                    .allKeys()
                    .executeAsList()
                    .map { it.card_id!! }
                    .first()
            assertEquals(
                1,
                s.g.reviewLogs
                    .byCard(card)
                    .size,
            )
        }

    private suspend fun AppGraph.sync(other: AppGraph) {
        JsonBackup.merge(this, JsonBackup.export(other))
    }
}
