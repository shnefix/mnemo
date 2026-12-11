package app.mnemo

import app.mnemo.data.db.DriverFactory
import app.mnemo.data.io.JsonBackup
import app.mnemo.data.repo.CardRepository
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.Card
import app.mnemo.domain.model.CardState
import app.mnemo.domain.model.DAY_MS
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.Rating
import app.mnemo.domain.review.DeckPause
import app.mnemo.domain.review.ReviewSession
import app.mnemo.platform.Clock
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Card changes other than reviews must reach the other phone, and must not be undone by it
 * (audit N1–N3). Each test syncs two phones the way [app.mnemo.domain.sync.CloudSync] does:
 * one side's export merged into the other.
 */
class CardSyncTest {
    private class TestClock(
        var time: Long,
    ) : Clock {
        override fun now(): Long = time
    }

    private class Phones(
        val clock: TestClock,
        val a: AppGraph,
        val b: AppGraph,
        val deckId: Long,
    )

    private fun graph(clock: Clock): AppGraph =
        AppGraph.create(DriverFactory(), dbPath = null, clock = clock, fuzz = null).also { runBlocking { it.seed() } }

    /** Two phones sharing one deck with a reviewed card ("q") and a new card ("n"). */
    private suspend fun phones(): Phones {
        val clock = TestClock(1_750_000_000_000L)
        val a = graph(clock)
        val b = graph(clock)
        val deck = a.decks.createByPath("Synced")
        val basic = a.notes.noteTypeOf(NoteKind.Basic)
        val reviewed = a.notes.create(deck, basic, mapOf("Front" to "q", "Back" to "a"), emptyList())
        a.notes.create(deck, basic, mapOf("Front" to "n", "Back" to "a"), emptyList())
        clock.time += 60_000
        val c = a.cards.byNote(reviewed).first()
        a.cards.save(
            c.copy(
                state = CardState.Review,
                due = clock.time + 10 * DAY_MS,
                stability = 10.0,
                difficulty = 5.0,
                lastReview = clock.time,
                reps = 1,
            ),
        )
        b.sync(a)
        return Phones(clock, a, b, deck)
    }

    /** This phone pulls [other]'s snapshot. */
    private suspend fun AppGraph.sync(other: AppGraph) {
        JsonBackup.merge(this, JsonBackup.export(other))
    }

    private suspend fun AppGraph.card(front: String): Card =
        db.noteQueries
            .selectAll()
            .executeAsList()
            .first { "\"Front\":\"$front\"" in it.fields_json }
            .let { cards.byNote(it.id).first() }

    private fun AppGraph.logCount(): Long = db.reviewLogQueries.countAll().executeAsOne()

    @Test
    fun suspendingAndUnsuspendingReachTheOtherPhone() =
        runBlocking {
            val p = phones()
            p.a.cards.setSuspended(p.a.card("q").id, true)
            p.b.sync(p.a)
            assertTrue(p.b.card("q").suspended, "suspended on B")
            p.b.cards.setSuspended(p.b.card("q").id, false)
            p.a.sync(p.b)
            assertEquals(false, p.a.card("q").suspended, "unsuspended on A")
        }

    @Test
    fun forgettingACardSurvivesARoundTrip() =
        runBlocking {
            val p = phones()
            p.clock.time += 60_000
            p.a.cards.reset(p.a.card("q").id, p.clock.time)
            p.b.sync(p.a)
            p.a.sync(p.b)
            assertEquals(CardState.New, p.a.card("q").state, "A keeps the forget")
            assertEquals(CardState.New, p.b.card("q").state, "B took the forget")
        }

    @Test
    fun setDueDateAndRepositionReachTheOtherPhone() =
        runBlocking {
            val p = phones()
            p.a.cards.setDueDate(listOf(p.a.card("q").id), "3", p.clock.time)
            p.a.cards.reposition(listOf(p.a.card("n").id), CardRepository.Reposition.Front)
            p.b.sync(p.a)
            assertEquals(p.a.card("q").due, p.b.card("q").due, "due date")
            assertEquals(p.a.card("n").due, p.b.card("n").due, "new-card position")
        }

    @Test
    fun resumingAPausedDeckMovesTheOtherPhonesCardsToo() =
        runBlocking {
            val p = phones()
            DeckPause.pause(p.a, p.a.decks.byId(p.deckId)!!)
            p.b.sync(p.a)
            p.clock.time += 5 * DAY_MS
            DeckPause.resume(p.a, p.a.decks.byId(p.deckId)!!)
            p.b.sync(p.a)
            assertEquals(p.a.card("q").due, p.b.card("q").due, "B's card moved with A's")
            val bDeck =
                p.b.decks
                    .all()
                    .first { it.name == "Synced" }
            assertEquals(null, bDeck.settings.pausedAt, "resumed on B")
        }

    @Test
    fun anUndoAfterASyncStaysUndone() =
        runBlocking {
            val p = phones()
            p.clock.time += 11 * DAY_MS
            val session = ReviewSession(p.a, p.deckId).apply { load() }
            while (session.current()?.card?.id != p.a.card("q").id) session.skipCurrent()
            session.answer(Rating.Good, responseMs = 1000)
            val logsAfterAnswer = p.a.logCount()
            p.b.sync(p.a) // left the app: the answer reached B
            assertEquals(logsAfterAnswer, p.b.logCount())
            session.undo()
            p.a.sync(p.b) // back on A: B still has the answer
            assertEquals(1, p.a.card("q").reps, "A's card stays undone")
            assertEquals(logsAfterAnswer - 1, p.a.logCount(), "A's log stays undone")
            p.b.sync(p.a)
            assertEquals(1, p.b.card("q").reps, "B takes the undo")
            assertEquals(logsAfterAnswer - 1, p.b.logCount(), "B drops the undone log")
        }

    @Test
    fun clearingAFlagReachesTheOtherPhone() =
        runBlocking {
            val p = phones()
            p.a.cards.setFlag(listOf(p.a.card("q").id), 1)
            p.b.sync(p.a)
            assertEquals(1, p.b.card("q").flag)
            p.b.cards.setFlag(listOf(p.b.card("q").id), 0)
            p.a.sync(p.b)
            p.b.sync(p.a)
            assertEquals(0, p.a.card("q").flag, "cleared on A")
            assertEquals(0, p.b.card("q").flag, "stays cleared on B")
        }

    @Test
    fun aBackupFromBeforeStampsStillBringsANewerReview() =
        runBlocking {
            val p = phones()
            p.clock.time += 60_000
            val c = p.a.card("q")
            p.a.cards.save(c.copy(reps = 2, lastReview = p.clock.time, due = p.clock.time + 20 * DAY_MS))
            // An older app version's snapshot has no modifiedAt.
            val old = Regex(""","modifiedAt":\d+""").replace(JsonBackup.export(p.a), "")
            JsonBackup.merge(p.b, old)
            assertEquals(2, p.b.card("q").reps)
        }

    @Test
    fun aCardArrivingBySyncKeepsTheOtherPhonesStamp() =
        runBlocking {
            // Stamped as edited on arrival, it would beat an edit the other phone made just before.
            val p = phones()
            val onA =
                p.a.db.cardQueries
                    .selectById(p.a.card("n").id)
                    .executeAsOne()
                    .modified_at
            val onB =
                p.b.db.cardQueries
                    .selectById(p.b.card("n").id)
                    .executeAsOne()
                    .modified_at
            assertEquals(onA, onB)
        }

    @Test
    fun movingCardsToANewTemplateIsNotAnEdit() =
        runBlocking {
            val p = phones()
            val c = p.a.card("q")
            val before =
                p.a.db.cardQueries
                    .selectById(c.id)
                    .executeAsOne()
                    .modified_at
            p.a.db.cardQueries
                .setTemplateIndex(0, c.id)
            p.a.db.cardQueries
                .setTemplateIndex(1, c.id)
            assertEquals(
                before,
                p.a.db.cardQueries
                    .selectById(c.id)
                    .executeAsOne()
                    .modified_at,
            )
        }
}
