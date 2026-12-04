package app.mnemo.domain.review

import app.mnemo.di.AppGraph
import app.mnemo.domain.model.Deck

/**
 * Pausing a deck: while paused it (and its sub-decks) hand out no cards. Resuming moves
 * every started card later by the time it was paused, so nothing piles up while away.
 */
object DeckPause {
    /** True when [deck] or one of its parents is paused. */
    fun isPaused(
        deck: Deck,
        all: List<Deck>,
    ): Boolean {
        val byId = all.associateBy { it.id }
        var d: Deck? = deck
        while (d != null) {
            if (d.settings.pausedAt != null) return true
            d = d.parentId?.let { byId[it] }
        }
        return false
    }

    /** Ids of every paused deck and everything under one. */
    fun pausedIds(all: List<Deck>): Set<Long> {
        if (all.none { it.settings.pausedAt != null }) return emptySet()
        val children = all.groupBy { it.parentId }
        val out = HashSet<Long>()

        fun walk(d: Deck) {
            if (out.add(d.id)) children[d.id].orEmpty().forEach(::walk)
        }
        all.filter { it.settings.pausedAt != null }.forEach(::walk)
        return out
    }

    suspend fun pause(
        graph: AppGraph,
        deck: Deck,
    ) {
        if (deck.settings.pausedAt != null) return
        graph.decks.updateSettings(deck.id, deck.settings.copy(pausedAt = graph.clock.now()))
    }

    suspend fun resume(
        graph: AppGraph,
        deck: Deck,
    ) {
        val since = deck.settings.pausedAt ?: return
        val away = graph.clock.now() - since
        graph.cards.shiftDue(graph.decks.subtreeIds(deck.id), away)
        graph.decks.updateSettings(deck.id, deck.settings.copy(pausedAt = null))
    }
}
