package app.mnemo

import app.mnemo.data.db.DriverFactory
import app.mnemo.data.io.FullBackup
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.Rating
import app.mnemo.domain.review.ReviewSession
import app.mnemo.domain.stats.WeeklyRecap
import app.mnemo.domain.stats.localDate
import app.mnemo.domain.stats.startOfLocalDay
import app.mnemo.platform.Clock
import app.mnemo.platform.MediaFiles
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeeklyRecapAndBackupTest {
    private class TestClock(
        var time: Long,
    ) : Clock {
        override fun now(): Long = time
    }

    private fun graph(clock: TestClock): AppGraph =
        AppGraph.create(DriverFactory(), dbPath = null, clock = clock, fuzz = null).also { runBlocking { it.seed() } }

    @Test
    fun recapCountsLastWeekOnly(): Unit =
        runBlocking {
            // A Wednesday at noon.
            val wednesday = LocalDate(2026, 11, 25)
            assertEquals(DayOfWeek.WEDNESDAY, wednesday.dayOfWeek)
            val clock = TestClock(startOfLocalDay(wednesday) + 8 * 3_600_000L)
            val g = graph(clock)
            val basic = g.notes.noteTypeOf(NoteKind.Basic)
            val deck = g.decks.createByPath("Recap")
            repeat(5) { g.notes.create(deck, basic, mapOf("Front" to "q$it", "Back" to "a$it"), emptyList()) }
            val session = ReviewSession(g, deck).apply { load() }
            repeat(5) { session.answer(Rating.Easy, responseMs = 6_000) }

            // During that week there is nothing to recap yet (the week before was empty).
            assertNull(WeeklyRecap.compute(g, wednesday))
            // The next Monday: last week had 5 reviews on one day.
            val recap = assertNotNull(WeeklyRecap.compute(g, LocalDate(2026, 11, 30)))
            assertEquals(LocalDate(2026, 11, 23), recap.weekStart)
            assertEquals(5, recap.reviews)
            assertEquals(1, recap.daysStudied)
            assertEquals(1, recap.minutes)
            // The Monday after that, the week before is empty again.
            assertNull(WeeklyRecap.compute(g, LocalDate(2026, 12, 7)))
            assertEquals(wednesday, localDate(clock.time))
        }

    @Test
    fun backupZipBringsBackNotesAndMedia(): Unit =
        runBlocking {
            val clock = TestClock(1_760_000_000_000L)
            val g = graph(clock)
            val basic = g.notes.noteTypeOf(NoteKind.Basic)
            val deck = g.decks.createByPath("Zip")
            val name = "fullbackup-test-${System.nanoTime()}.png"
            val pixels = byteArrayOf(1, 2, 3, 4, 5)
            MediaFiles.write(name, pixels)
            val id = g.notes.create(deck, basic, mapOf("Front" to "<img src=\"$name\">", "Back" to "picture"), emptyList())
            val zipPath = FullBackup.exportToFile(g)
            val zip = java.io.File(zipPath).readBytes()
            java.io.File(zipPath).delete()

            g.notes.delete(id)
            java.io.File(MediaFiles.path(name)).delete()
            val restored = FullBackup.restore(g, zip)

            assertTrue(restored >= 1, "the deleted note comes back")
            assertTrue(MediaFiles.exists(name), "the picture comes back")
            assertEquals(pixels.toList(), MediaFiles.read(name)?.toList())
            java.io.File(MediaFiles.path(name)).delete()
        }

    @Test
    fun unpackingRefusesHugeOrCrowdedArchives() {
        val zip = app.mnemo.platform.zip(listOf("a" to ByteArray(10_000), "b" to ByteArray(10), "c" to ByteArray(10)))
        val big = runCatching { app.mnemo.platform.forEachZipEntry(zip, maxEntryBytes = 1_000) { _, read -> read() } }
        assertTrue(
            big
                .exceptionOrNull()
                ?.message
                .orEmpty()
                .contains("too large"),
            "an entry over the limit is refused",
        )
        val crowded = runCatching { app.mnemo.platform.forEachZipEntry(zip, maxEntries = 2) { _, _ -> } }
        assertTrue(
            crowded
                .exceptionOrNull()
                ?.message
                .orEmpty()
                .contains("too many"),
            "too many entries are refused",
        )
        val seen = mutableListOf<String>()
        app.mnemo.platform.forEachZipEntry(zip) { name, _ -> seen += name }
        assertEquals(listOf("a", "b", "c"), seen, "entries that are skipped are still walked past")
    }
}
