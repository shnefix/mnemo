package app.mnemo.domain.stats

import app.mnemo.data.repo.Retention
import app.mnemo.di.AppGraph
import app.mnemo.platform.Prefs
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber

/**
 * Last week (Monday to Sunday) in a few numbers, shown on Today at the start of a new week:
 * reviews, time, days studied, retention against the week before, and the strongest and
 * weakest deck.
 */
object WeeklyRecap {
    data class DeckScore(
        val name: String,
        val retention: Double,
    )

    data class Recap(
        /** Monday of the week the recap is about. */
        val weekStart: LocalDate,
        val reviews: Int,
        val minutes: Int,
        val daysStudied: Int,
        val retention: Double?,
        /** Retention the week before, for the trend; null when there were no reviews then. */
        val previousRetention: Double?,
        val strongest: DeckScore?,
        val weakest: DeckScore?,
    ) {
        /** Identifies the week, for "dismissed". */
        val key: String get() = weekStart.toString()
    }

    private const val DISMISSED = "recap.dismissed"

    /** Fewest reviews of a deck in the week for it to be called strongest or weakest. */
    private const val MIN_DECK_REVIEWS = 10

    /** The recap to show on Today now, or null (not the first days of a week, dismissed, or nothing studied). */
    suspend fun forToday(
        graph: AppGraph,
        now: Long,
    ): Recap? {
        val today = localDate(now)
        // Monday to Wednesday: long enough to be seen, short enough not to linger.
        if (today.dayOfWeek.isoDayNumber > DayOfWeek.WEDNESDAY.isoDayNumber) return null
        val recap = compute(graph, today) ?: return null
        return recap.takeIf { Prefs.get(DISMISSED) != it.key }
    }

    fun dismiss(recap: Recap) = Prefs.set(DISMISSED, recap.key)

    /** The recap of the week before the one containing [today]; null when nothing was reviewed. */
    suspend fun compute(
        graph: AppGraph,
        today: LocalDate,
    ): Recap? {
        val thisMonday = today.minusDays(today.dayOfWeek.isoDayNumber - 1)
        val weekStart = thisMonday.minusDays(7)
        val start = startOfLocalDay(weekStart)
        val end = startOfLocalDay(thisMonday)
        val logs = graph.reviewLogs.since(start).filter { it.reviewedAt < end }
        if (logs.isEmpty()) return null
        val retention = graph.reviewLogs.retentionSince(start) - graph.reviewLogs.retentionSince(end)
        val previous = graph.reviewLogs.retentionSince(startOfLocalDay(weekStart.minusDays(7))) - graph.reviewLogs.retentionSince(start)

        // Per top-level deck: "since start" minus "since end" is the week alone.
        val decks = graph.decks.all()
        val byId = decks.associateBy { it.id }

        fun rootOf(id: Long): Long {
            var d = byId[id] ?: return id
            while (d.parentId != null) d = byId[d.parentId] ?: break
            return d.id
        }
        val fromStart = graph.reviewLogs.retentionByDeckSince(start)
        val fromEnd = graph.reviewLogs.retentionByDeckSince(end)
        val perRoot = HashMap<Long, Retention>()
        fromStart.forEach { (deckId, r) ->
            val week = r - (fromEnd[deckId] ?: Retention(0, 0))
            val root = rootOf(deckId)
            perRoot[root] = (perRoot[root] ?: Retention(0, 0)) + week
        }
        val scored =
            perRoot
                .filterValues { it.total >= MIN_DECK_REVIEWS }
                .mapNotNull { (id, r) -> r.ratio?.let { DeckScore(byId[id]?.name ?: "Deck", it) } }
                .sortedByDescending { it.retention }
        return Recap(
            weekStart = weekStart,
            reviews = logs.size,
            minutes = ((logs.sumOf { it.responseMs.coerceIn(0, 120_000) } + 30_000) / 60_000).toInt(),
            daysStudied = logs.map { localDate(it.reviewedAt) }.toSet().size,
            retention = retention.ratio,
            previousRetention = previous.ratio,
            strongest = scored.firstOrNull(),
            weakest = scored.drop(1).lastOrNull(),
        )
    }

    private operator fun Retention.minus(o: Retention) = Retention(correct - o.correct, total - o.total)

    private operator fun Retention.plus(o: Retention) = Retention(correct + o.correct, total + o.total)
}

private fun LocalDate.minusDays(n: Int): LocalDate = LocalDate.fromEpochDays(this.toEpochDays() - n)
