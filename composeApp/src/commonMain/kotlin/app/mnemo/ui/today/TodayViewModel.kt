package app.mnemo.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mnemo.data.repo.DueCounts
import app.mnemo.di.AppGraph
import app.mnemo.domain.graph.WeakSpots
import app.mnemo.domain.model.DAY_MS
import app.mnemo.domain.model.Deck
import app.mnemo.domain.review.DailyQueue
import app.mnemo.domain.stats.DeckOverview
import app.mnemo.domain.stats.localDate
import app.mnemo.domain.stats.reviewsByLocalDate
import app.mnemo.domain.stats.streak
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

data class TodayDeck(
    val deck: Deck,
    val due: DueCounts,
    val mastery: Double,
    val cards: Int,
    /** False for a deck outside the current study mode (shown after the mode's own decks, dimmed). */
    val inMode: Boolean = true,
)

data class ConceptMastery(
    val id: Long,
    val name: String,
    val mastery: Double,
    val cards: Int,
)

data class TodayUiState(
    val loading: Boolean = true,
    val today: LocalDate? = null,
    val due: DueCounts = DueCounts(0, 0, 0),
    val estimatedMinutes: Int = 0,
    val streak: Int = 0,
    val weekDays: List<Boolean> = List(7) { false },
    val retention: Double? = null,
    val reviewedToday: Int = 0,
    val minutesToday: Int = 0,
    val decks: List<TodayDeck> = emptyList(),
    val forecast: List<Int> = emptyList(),
    val weakest: List<ConceptMastery> = emptyList(),
    val totalCards: Int = 0,
    /** The study mode Today is showing (null = General, every deck). */
    val mode: app.mnemo.domain.review.StudyMode? = null,
    val modes: List<app.mnemo.domain.review.StudyMode> = emptyList(),
    /** Every deck, for picking a mode's decks. */
    val allDecks: List<Deck> = emptyList(),
    /** Average time a review takes lately, for "about N min" estimates. */
    val msPerCard: Long = 8_000L,
    /** A top-level deck whose recall has dropped, offered as a focus (General only). */
    val slipping: SlippingDeck? = null,
    /** Reviews a day to aim for, or null for no goal. */
    val dailyGoal: Int? = null,
    /** Last week in numbers, at the start of a new week (until dismissed). */
    val recap: app.mnemo.domain.stats.WeeklyRecap.Recap? = null,
)

data class SlippingDeck(
    val deck: Deck,
    val retention: Double,
)

@OptIn(FlowPreview::class)
class TodayViewModel(
    private val graph: AppGraph,
) : ViewModel() {
    private val _state = MutableStateFlow(TodayUiState())
    val state: StateFlow<TodayUiState> = _state.asStateFlow()

    private var visible = false
    private var stale = true
    private var job: Job? = null

    init {
        viewModelScope.launch {
            // Grading a card touches the card table on every answer; coalesce those
            // bursts and only recompute while the screen is actually showing. The first
            // value is the current state, which the screen's own first refresh covers.
            graph.cards.observeChanges().drop(1).debounce(DEBOUNCE_MS).collect {
                if (visible) refresh() else stale = true
            }
        }
    }

    /** Called by the screen as it enters/leaves composition; a stale Today recomputes once on return. */
    fun setVisible(shown: Boolean) {
        visible = shown
        if (shown && stale) refresh()
    }

    fun selectMode(id: Long?) {
        app.mnemo.domain.review.StudyModes
            .select(id)
        refresh()
    }

    fun saveMode(mode: app.mnemo.domain.review.StudyMode) {
        val saved =
            app.mnemo.domain.review.StudyModes
                .put(mode)
        selectMode(saved.id)
    }

    fun focusDeck(deck: Deck) {
        app.mnemo.domain.review.StudyModes
            .focus(deck)
        refresh()
    }

    fun setDailyGoal(goal: Int?) {
        app.mnemo.platform.Prefs
            .set(app.mnemo.platform.Prefs.DAILY_GOAL, goal?.toString() ?: "")
        _state.value = _state.value.copy(dailyGoal = goal)
    }

    fun deleteMode(id: Long) {
        val modes = app.mnemo.domain.review.StudyModes
        val gone = modes.byId(id) ?: return
        val wasCurrent = modes.current()?.id == id
        modes.delete(id)
        refresh()
        app.mnemo.ui.components.UndoCenter.offer("Deleted mode “${gone.name}”") {
            modes.put(gone)
            if (wasCurrent) modes.select(gone.id)
            refresh()
        }
    }

    fun refresh() {
        stale = false
        // A newer refresh makes a running one pointless; overlapping ones fought over the database.
        job?.cancel()
        job =
            viewModelScope.launch(Dispatchers.Default) {
                val now = graph.clock.now()
                val today = localDate(now)
                val decks = graph.decks.all()
                val mode =
                    app.mnemo.domain.review.StudyModes
                        .current()
                val modeRoots =
                    mode?.let {
                        app.mnemo.domain.review.StudyModes
                            .roots(it, decks)
                    }
                val tree = DailyQueue.Tree(decks)
                val allIds = modeRoots?.flatMap { tree.subtree(it) } ?: decks.map { it.id }
                // Same queue "Start review" builds, so the headline matches the session.
                val queue = DailyQueue.snapshot(graph, now, decks)
                val due = if (modeRoots != null) queue.counts(modeRoots) else queue.counts(null)
                val overview = DeckOverview.load(graph, decks)
                // Top-level decks only (their numbers include their sub-decks): the built-in decks have
                // hundreds of small packs, and a tile for each made Today slow to draw. The Decks tab
                // has the whole tree.
                // In a mode its decks come first; the other decks stay reachable after them.
                val rows =
                    if (modeRoots == null) {
                        decks
                            .filter { it.parentId == null }
                            .map { d -> TodayDeck(d, queue.counts(d.id), overview.mastery(graph, d, now), overview.cardCount(d)) }
                    } else {
                        val inMode = decks.filter { it.id in modeRoots }
                        val others = decks.filter { it.parentId == null && it.id !in modeRoots }
                        inMode.map { d -> TodayDeck(d, queue.counts(d.id), overview.mastery(graph, d, now), overview.cardCount(d)) } +
                            others.map { d ->
                                TodayDeck(d, queue.counts(d.id), overview.mastery(graph, d, now), overview.cardCount(d), inMode = false)
                            }
                    }
                val daily = graph.reviewLogs.dailyCounts(now - 400 * DAY_MS)
                val byDate = reviewsByLocalDate(daily)
                val days = byDate.keys
                val week = (6 downTo 0).map { back -> LocalDate.fromEpochDays(today.toEpochDays() - back) in days }
                val retention = graph.reviewLogs.retentionSince(now - 30 * DAY_MS).ratio
                val reviewedToday = byDate[today] ?: 0
                val minutesToday =
                    (
                        daily
                            .filter {
                                localDate(
                                    it.dayIndex * DAY_MS + DAY_MS / 2,
                                ) == today
                            }.sumOf { it.timeMs } / 60_000L
                    ).toInt()
                val forecast = graph.cards.forecast(allIds, now, 30)
                val weakest = conceptMastery(now).sortedBy { it.mastery }.take(3)
                val avgMs =
                    graph.reviewLogs.since(now - 30 * DAY_MS).let { logs ->
                        if (logs.isEmpty()) 8_000L else logs.map { it.responseMs }.average().toLong()
                    }
                _state.value =
                    TodayUiState(
                        loading = false,
                        today = today,
                        due = due,
                        estimatedMinutes =
                            ((due.total * avgMs.coerceIn(3_000, 30_000)) / 60_000L).toInt().coerceAtLeast(
                                if (due.total >
                                    0
                                ) {
                                    1
                                } else {
                                    0
                                },
                            ),
                        streak = streak(days, today),
                        weekDays = week,
                        retention = retention,
                        reviewedToday = reviewedToday,
                        minutesToday = minutesToday,
                        decks = rows,
                        forecast = forecast,
                        weakest = weakest,
                        totalCards = graph.cards.countAll().toInt(),
                        mode = mode,
                        slipping = if (mode == null) slipping(decks, now) else null,
                        dailyGoal =
                            app.mnemo.platform.Prefs
                                .get(app.mnemo.platform.Prefs.DAILY_GOAL)
                                ?.toIntOrNull()
                                ?.takeIf { it > 0 },
                        modes =
                            app.mnemo.domain.review.StudyModes
                                .all(),
                        allDecks = decks,
                        msPerCard = avgMs.coerceIn(3_000, 30_000),
                        recap =
                            runCatching {
                                app.mnemo.domain.stats.WeeklyRecap
                                    .forToday(graph, now)
                            }.getOrNull(),
                    )
            }
    }

    fun dismissRecap() {
        _state.value.recap?.let {
            app.mnemo.domain.stats.WeeklyRecap
                .dismiss(it)
        }
        _state.value = _state.value.copy(recap = null)
    }

    /**
     * The top-level deck with the lowest true retention over 30 days, when it is below
     * [SLIPPING_BELOW] on at least [SLIPPING_MIN_REVIEWS] reviews. Its sub-decks count too.
     */
    private suspend fun slipping(
        decks: List<Deck>,
        now: Long,
    ): SlippingDeck? {
        val byDeck = graph.reviewLogs.retentionByDeckSince(now - 30 * DAY_MS)
        if (byDeck.isEmpty()) return null
        val tree = DailyQueue.Tree(decks)
        val paused =
            app.mnemo.domain.review.DeckPause
                .pausedIds(decks)
        return decks
            .filter { it.parentId == null && it.id !in paused }
            .mapNotNull { d ->
                val ids = tree.subtree(d.id)
                val correct = ids.sumOf { byDeck[it]?.correct ?: 0 }
                val total = ids.sumOf { byDeck[it]?.total ?: 0 }
                if (total < SLIPPING_MIN_REVIEWS) null else SlippingDeck(d, correct.toDouble() / total)
            }.filter { it.retention < SLIPPING_BELOW }
            .minByOrNull { it.retention }
    }

    /** Concepts you have started (see [WeakSpots.mastery]); unstudied ones are not "weak", just new. */
    private suspend fun conceptMastery(now: Long): List<ConceptMastery> =
        WeakSpots
            .scores(graph, now)
            .filter { it.started }
            .map { ConceptMastery(it.conceptId, it.name, it.mastery, it.cardIds.size) }

    companion object {
        private const val DEBOUNCE_MS = 400L
        private const val SLIPPING_BELOW = 0.80
        private const val SLIPPING_MIN_REVIEWS = 20
    }
}
