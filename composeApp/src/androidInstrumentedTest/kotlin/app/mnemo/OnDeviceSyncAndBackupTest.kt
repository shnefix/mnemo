package app.mnemo

import android.app.job.JobScheduler
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mnemo.data.db.DriverFactory
import app.mnemo.data.io.AutoBackup
import app.mnemo.data.io.FullBackup
import app.mnemo.data.io.JsonBackup
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.CardState
import app.mnemo.domain.model.DAY_MS
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.Rating
import app.mnemo.domain.review.ReviewSession
import app.mnemo.platform.Clock
import app.mnemo.platform.MediaFiles
import app.mnemo.platform.appContext
import app.mnemo.platform.deleteAppFile
import app.mnemo.platform.deleteFile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * This round's Android-only paths: the card change stamp (a SQLite trigger using `julianday`)
 * and review-log tombstones on the phone's own SQLite, the streamed backup zip, and the
 * daily backup job. Scratch databases only; the test build never touches the real app's data.
 */
@RunWith(AndroidJUnit4::class)
class OnDeviceSyncAndBackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbA = "mnemo-instrumented-sync-a.db"
    private val dbB = "mnemo-instrumented-sync-b.db"
    private val mediaName = "mnemo-instrumented-sync-pic.png"

    private class TestClock(
        var time: Long,
    ) : Clock {
        override fun now(): Long = time
    }

    @Before
    fun setUp() {
        appContext = context
        context.deleteDatabase(dbA)
        context.deleteDatabase(dbB)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbA)
        context.deleteDatabase(dbB)
        File(MediaFiles.path(mediaName)).delete()
    }

    private fun graph(
        name: String,
        clock: Clock,
    ): AppGraph = AppGraph.create(DriverFactory(context), "scratch/$name", clock, fuzz = null).also { runBlocking { it.seed() } }

    private suspend fun AppGraph.sync(other: AppGraph) {
        JsonBackup.merge(this, JsonBackup.export(other))
    }

    private suspend fun AppGraph.card(front: String) =
        db.noteQueries
            .selectAll()
            .executeAsList()
            .first { "\"Front\":\"$front\"" in it.fields_json }
            .let { cards.byNote(it.id).first() }

    @Test
    fun cardChangesAndUndoSyncBetweenTwoPhoneDatabases() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(dbA, clock)
            val b = graph(dbB, clock)
            val deck = a.decks.createByPath("Instrumented::Sync")
            val basic = a.notes.noteTypeOf(NoteKind.Basic)
            a.notes.create(deck, basic, mapOf("Front" to "q", "Back" to "a"), emptyList())
            a.notes.create(deck, basic, mapOf("Front" to "n", "Back" to "a"), emptyList())
            b.sync(a)

            // Suspend on A reaches B (stamped by the trigger on Android's SQLite).
            a.cards.setSuspended(a.card("q").id, true)
            assertTrue(
                a.card("q").let {
                    a.db.cardQueries
                        .selectById(it.id)
                        .executeAsOne()
                        .modified_at
                } > 0,
                "stamped",
            )
            b.sync(a)
            assertTrue(b.card("q").suspended, "suspended on B")
            b.cards.setSuspended(b.card("q").id, false)
            a.sync(b)
            assertEquals(false, a.card("q").suspended, "unsuspended on A")

            // Review on A, sync, undo on A: B ends with the answer undone too.
            val session = ReviewSession(a, deck).apply { load() }
            session.answer(Rating.Good, responseMs = 900)
            b.sync(a)
            assertEquals(
                1L,
                b.db.reviewLogQueries
                    .countAll()
                    .executeAsOne(),
            )
            session.undo()
            b.sync(a)
            a.sync(b)
            assertEquals(
                0L,
                a.db.reviewLogQueries
                    .countAll()
                    .executeAsOne(),
                "A keeps the undo",
            )
            assertEquals(
                0L,
                b.db.reviewLogQueries
                    .countAll()
                    .executeAsOne(),
                "B took the undo",
            )
            assertTrue(b.cards.allViews().all { it.card.state == CardState.New }, "B's card is new again")

            // Forget survives a round trip.
            clock.time += 2 * DAY_MS
            val s2 = ReviewSession(a, deck).apply { load() }
            s2.answer(Rating.Easy, responseMs = 900)
            b.sync(a)
            clock.time += 60_000
            val reviewed =
                a.cards
                    .allViews()
                    .first { it.card.state != CardState.New }
                    .card
            a.cards.reset(reviewed.id, clock.time)
            b.sync(a)
            a.sync(b)
            assertTrue(a.cards.allViews().all { it.card.state == CardState.New }, "A keeps the forget")
            assertTrue(b.cards.allViews().all { it.card.state == CardState.New }, "B took the forget")
        }

    @Test
    fun deletedCardsKeepTheirAnswersOnDevice() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(dbA, clock)
            val deck = a.decks.createByPath("Instrumented::History")
            val basic = a.notes.noteTypeOf(NoteKind.Basic)
            repeat(2) { a.notes.create(deck, basic, mapOf("Front" to "h$it", "Back" to "b"), emptyList()) }
            val session = ReviewSession(a, deck).apply { load() }
            repeat(2) {
                clock.time += 10_000
                session.answer(Rating.Good, responseMs = 900)
            }
            val entry =
                app.mnemo.data.io.DeckTrash
                    .delete(a, deck)!!
            val keys =
                a.db.reviewLogQueries
                    .allKeys()
                    .executeAsList()
            assertEquals(2, keys.size, "answers kept after deleting the deck")
            assertTrue(keys.all { it.card_id == null && it.card_key != null })
            app.mnemo.data.io.DeckTrash
                .restore(a, entry)
            val back =
                a.db.reviewLogQueries
                    .allKeys()
                    .executeAsList()
            assertEquals(2, back.size, "restoring does not copy them")
            assertTrue(back.all { it.card_id != null }, "back on their cards")
        }

    @Test
    fun streamedBackupZipRestoresNotesAndPicturesOnDevice() =
        runBlocking {
            val clock = TestClock(1_750_000_000_000L)
            val a = graph(dbA, clock)
            val deck = a.decks.createByPath("Instrumented::Zip")
            val basic = a.notes.noteTypeOf(NoteKind.Basic)
            val picture = ByteArray(300_000) { (it % 251).toByte() }
            MediaFiles.write(mediaName, picture)
            a.notes.create(deck, basic, mapOf("Front" to "<img src=\"$mediaName\">", "Back" to "b"), emptyList())
            a.notes.create(deck, basic, mapOf("Front" to "plain", "Back" to "b"), emptyList())

            val path = FullBackup.exportToFile(a)
            try {
                val bytes = File(path).readBytes()
                assertTrue(bytes.size > 1000, "zip written (${bytes.size} bytes)")
                File(MediaFiles.path(mediaName)).delete()
                val b = graph(dbB, clock)
                assertEquals(2, FullBackup.restore(b, bytes))
                assertEquals(2L, b.notes.countAll())
                assertTrue(MediaFiles.exists(mediaName), "picture restored")
                assertTrue(picture.contentEquals(MediaFiles.read(mediaName)!!), "picture intact")
            } finally {
                deleteFile(path)
            }
        }

    @Test
    fun theBackupJobWritesTheDailyBackup() =
        runBlocking {
            val graph = GraphHolder.get(context)
            AutoBackup.list().forEach { deleteAppFile("${AutoBackup.DIR}/${it.name}") }
            val deck = graph.decks.createByPath("Instrumented::Job")
            val note = graph.notes.create(deck, graph.notes.noteTypeOf(NoteKind.Basic), mapOf("Front" to "job", "Back" to "b"), emptyList())
            try {
                BackupJob.schedule(context)
                val deadline = System.currentTimeMillis() + 120_000
                while (AutoBackup.list().isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(1000)
                val pending = context.getSystemService(JobScheduler::class.java).allPendingJobs.map { it.id }
                assertTrue(AutoBackup.list().isNotEmpty(), "the job wrote a backup within 2 minutes (pending jobs: $pending)")
            } finally {
                graph.notes.delete(note)
                graph.decks.delete(deck)
                AutoBackup.list().forEach { deleteAppFile("${AutoBackup.DIR}/${it.name}") }
            }
        }
}
