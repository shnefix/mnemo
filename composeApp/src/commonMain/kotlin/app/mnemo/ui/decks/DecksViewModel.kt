package app.mnemo.ui.decks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mnemo.data.io.DeckTrash
import app.mnemo.data.repo.DueCounts
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.Deck
import app.mnemo.domain.model.DeckSettings
import app.mnemo.domain.review.DailyQueue
import app.mnemo.domain.stats.DeckOverview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DeckRow(
    val deck: Deck,
    val depth: Int,
    val due: DueCounts,
    val cardCount: Int,
    val mastery: Double,
)

data class DecksUiState(
    val rows: List<DeckRow> = emptyList(),
    val loading: Boolean = true,
)

@OptIn(FlowPreview::class)
class DecksViewModel(
    private val graph: AppGraph,
) : ViewModel() {
    private val _state = MutableStateFlow(DecksUiState())
    val state: StateFlow<DecksUiState> = _state.asStateFlow()

    private val visible = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            // Recompute when decks change and after reviews (due counts move), but only while the
            // list shows: coming back after a review session recomputes once. collectLatest makes
            // a burst of changes (seeding, import, grading) compute only the last state.
            val changes =
                graph.cards
                    .observeChanges()
                    .withIndex()
                    .map { it.index }
            combine(graph.decks.observeAll(), changes, visible) { decks, change, shown ->
                if (shown) decks to change else null
            }.filterNotNull()
                .distinctUntilChanged()
                .debounce(DEBOUNCE_MS)
                .collectLatest { (decks, _) -> _state.value = DecksUiState(rows = rowsFor(decks), loading = false) }
        }
    }

    /** Called by the screen as it enters/leaves composition. */
    fun setVisible(shown: Boolean) {
        visible.value = shown
    }

    fun refresh() {
        viewModelScope.launch { _state.value = DecksUiState(rows = rowsFor(graph.decks.all()), loading = false) }
    }

    private suspend fun rowsFor(decks: List<Deck>): List<DeckRow> = withContext(Dispatchers.Default) { computeRows(decks) }

    private suspend fun computeRows(decks: List<Deck>): List<DeckRow> {
        val now = graph.clock.now()
        // A few grouped queries for the whole list; per-deck queries were O(decks × sub-decks).
        val queue = DailyQueue.snapshot(graph, now, decks)
        val overview = DeckOverview.load(graph, decks)
        return decks.map { deck ->
            DeckRow(
                deck = deck,
                depth = deck.path.count { it == ':' } / 2,
                due = queue.counts(deck.id),
                cardCount = overview.cardCount(deck),
                mastery = overview.mastery(graph, deck, now),
            )
        }
    }

    fun create(path: String) {
        viewModelScope.launch {
            graph.decks.createByPath(path)
            refresh()
        }
    }

    fun rename(
        id: Long,
        name: String,
    ) {
        viewModelScope.launch {
            graph.decks.rename(id, name)
            refresh()
        }
    }

    /** Moves the deck (and its sub-decks) to the trash and offers Undo. */
    fun delete(id: Long) {
        viewModelScope.launch {
            val entry =
                runCatching {
                    DeckTrash.delete(
                        graph,
                        id,
                    )
                }.onFailure {
                    app.mnemo.platform.ErrorLog
                        .record("Delete deck", it)
                }.getOrNull()
            refresh()
            // After the Undo goes, the deck is still in Settings › Recently deleted.
            if (entry != null) {
                app.mnemo.ui.components.UndoCenter.offer("Deleted “${entry.deckPath.replace("::", " › ")}”") {
                    DeckTrash.restore(graph, entry)
                    refresh()
                }
            }
        }
    }

    /** Pauses the deck, or resumes it (moving its reviews later by the time away). */
    fun togglePause(deck: app.mnemo.domain.model.Deck) {
        viewModelScope.launch {
            if (deck.settings.pausedAt != null) {
                app.mnemo.domain.review.DeckPause
                    .resume(graph, deck)
            } else {
                app.mnemo.domain.review.DeckPause
                    .pause(graph, deck)
            }
            refresh()
        }
    }

    fun updateSettings(
        id: Long,
        settings: DeckSettings,
    ) {
        viewModelScope.launch {
            graph.decks.updateSettings(id, settings)
            refresh()
        }
    }

    companion object {
        private const val DEBOUNCE_MS = 150L
    }
}

/**
 * Decks whose path holds every word of [query], in any order and ignoring case and
 * punctuation ("german a0 things" finds "German (A0) › 1. Name it › Things first"). Decks whose
 * own name matches come first, then shallower ones.
 */
fun searchDecks(
    rows: List<DeckRow>,
    query: String,
): List<DeckRow> {
    val words = searchWords(query)
    if (words.isEmpty()) return emptyList()
    return rows
        .filter { row ->
            val path = searchWords(row.deck.path).joinToString(" ")
            words.all { it in path }
        }.sortedWith(
            compareByDescending<DeckRow> { row -> searchWords(row.deck.name).joinToString(" ").let { n -> words.all { it in n } } }
                .thenBy { it.depth }
                .thenBy { it.deck.path.lowercase() },
        )
}

private fun searchWords(s: String): List<String> =
    s
        .lowercase()
        .split(Regex("""[^\p{L}\p{N}]+"""))
        .filter { it.isNotEmpty() }
