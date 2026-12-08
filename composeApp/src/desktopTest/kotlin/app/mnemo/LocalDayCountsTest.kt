package app.mnemo

import app.mnemo.data.db.DriverFactory
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.Rating
import app.mnemo.domain.model.ReviewMode
import app.mnemo.domain.stats.DayStart
import app.mnemo.domain.stats.reviewsByLocalDate
import app.mnemo.domain.stats.streak
import app.mnemo.platform.Clock
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import java.util.TimeZone as JavaTimeZone

/** The heatmap, streak and reminder count reviews by local study day, wherever the phone is. */
class LocalDayCountsTest {
    private val savedZone = JavaTimeZone.getDefault()

    @AfterTest
    fun restore() {
        JavaTimeZone.setDefault(savedZone)
        DayStart.hour = DayStart.DEFAULT_HOUR
    }

    private fun countsIn(
        zone: String,
        vararg times: Pair<LocalDate, LocalTime>,
    ): Map<LocalDate, Int> =
        runBlocking {
            JavaTimeZone.setDefault(JavaTimeZone.getTimeZone(zone))
            DayStart.hour = 4
            val tz = TimeZone.of(zone)
            val stamps = times.map { (d, t) -> LocalDateTime(d, t).toInstant(tz).toEpochMilliseconds() }
            val g = AppGraph.create(DriverFactory(), null, Clock { stamps.max() }, fuzz = null).also { it.seed() }
            val deck = g.decks.createByPath("Days")
            g.notes.create(deck, g.notes.noteTypeOf(NoteKind.Basic), mapOf("Front" to "q", "Back" to "a"), emptyList())
            val card = g.cards.all().single()
            stamps.forEach { g.reviewLogs.logNow(card, Rating.Good, 1000, ReviewMode.Classic, it) }
            reviewsByLocalDate(g.reviewLogs.dailyCounts(0))
        }

    @Test
    fun eveningReviewsWestOfUtcCountForThatEvening() {
        val mon = LocalDate(2026, 11, 16)
        val tue = LocalDate(2026, 11, 17)
        // 20:00 in New York is 01:00 UTC the next day: it used to land on Tuesday.
        val byDay = countsIn("America/New_York", mon to LocalTime(20, 0), tue to LocalTime(19, 0))
        assertEquals(mapOf(mon to 1, tue to 1), byDay)
        assertEquals(2, streak(byDay.keys, tue))
    }

    @Test
    fun reviewsBeforeTheDayStartBelongToThePreviousDayEastOfUtc() {
        val mon = LocalDate(2026, 11, 16)
        val tue = LocalDate(2026, 11, 17)
        // 02:30 on Tuesday in Berlin is still Monday's study day (day starts at 4).
        val byDay = countsIn("Europe/Berlin", mon to LocalTime(21, 0), tue to LocalTime(2, 30))
        assertEquals(mapOf(mon to 2), byDay)
    }

    @Test
    fun halfHourZonesSplitAtTheirOwnDayStart() {
        val mon = LocalDate(2026, 11, 16)
        val tue = LocalDate(2026, 11, 17)
        val byDay = countsIn("Asia/Kolkata", tue to LocalTime(3, 45), tue to LocalTime(4, 15))
        assertEquals(mapOf(mon to 1, tue to 1), byDay)
    }
}
