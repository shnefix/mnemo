package app.mnemo.data.io

import app.mnemo.data.db.json
import app.mnemo.di.AppGraph
import app.mnemo.platform.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Full backup of everything the user owns, as one JSON document. Restore
 * rebuilds ids, so a backup can be loaded into an empty database on any device.
 */
object JsonBackup {
    suspend fun export(graph: AppGraph): String = withContext(Dispatchers.IO) { json.encodeToString(BackupSnapshot.of(graph)) }

    /**
     * The decks [deckIds] with their notes, cards and review history, in the backup format
     * (what the trash keeps of a deleted deck).
     */
    suspend fun exportDecks(
        graph: AppGraph,
        deckIds: Set<Long>,
    ): String =
        withContext(Dispatchers.IO) {
            val all = BackupSnapshot.of(graph)
            val notes = all.notes.filter { it.deckId in deckIds }
            val noteIds = notes.mapTo(HashSet()) { it.id }
            val cards = all.cards.filter { it.noteId in noteIds }
            val cardIds = cards.mapTo(HashSet()) { it.id }
            // The parents of the top deck come along (without their cards), so a restore can put
            // a sub-deck back where it was; existing decks are matched by name, not duplicated.
            val byId = all.decks.associateBy { it.id }
            val keep = HashSet(deckIds)
            deckIds.forEach { id ->
                var parent = byId[id]?.parentId
                while (parent != null && keep.add(parent)) parent = byId[parent]?.parentId
            }
            json.encodeToString(
                all.copy(
                    decks = all.decks.filter { it.id in keep },
                    notes = notes,
                    cards = cards,
                    reviewLogs = all.reviewLogs.filter { it.cardId in cardIds },
                    concepts = emptyList(),
                    cardConcepts = emptyList(),
                    conceptEdges = emptyList(),
                    deletedNotes = emptyList(),
                    deletedDecks = emptyList(),
                    deletedReviews = emptyList(),
                    fsrsWeights = null,
                    fsrsWeightsChangedAt = 0,
                ),
            )
        }

    /**
     * Restores a backup without duplicating or reverting what is here: notes that are missing
     * (deleted since) come back, counting as edited now so the record of their deletion, here
     * and on phones synced with this one, does not keep them deleted; notes still here keep
     * their current text and the newer scheduling wins, as in [merge].
     */
    suspend fun restoreDeleted(
        graph: AppGraph,
        text: String,
    ): Int {
        val backup = json.decodeFromString<Backup>(text)
        val here =
            withContext(Dispatchers.IO) {
                graph.db.noteQueries
                    .selectAll()
                    .executeAsList()
                    .mapNotNullTo(HashSet()) { it.uid }
            }
        // Deletion records use the wall clock; stay after them even if the app clock lags.
        val now = maxOf(graph.clock.now(), SystemClock.now()) + 1
        val notes = backup.notes.map { if (it.uid != null && it.uid in here) it else it.copy(updatedAt = now) }
        // The same for decks: one deleted here comes back instead of staying deleted by its record.
        val decksHere =
            withContext(Dispatchers.IO) {
                graph.db.deckQueries
                    .selectAll()
                    .executeAsList()
                    .mapNotNullTo(HashSet()) { it.uid }
            }
        val decks = backup.decks.map { if (it.uid != null && it.uid in decksHere) it else it.copy(updatedAt = now) }
        return merge(graph, json.encodeToString(backup.copy(notes = notes, decks = decks)))
    }

    /** Restores into the database, remapping ids. Existing data is kept; decks with the same path are merged. */
    suspend fun restore(
        graph: AppGraph,
        text: String,
    ): Int = CollectionMerger.restoreOrMerge(graph, text, merge = false)

    /**
     * Sync with another device's backup: notes that already exist here (same deck and
     * creation time, which restores preserve) are updated instead of duplicated. The newer
     * edit wins for fields, the more recently reviewed side wins for scheduling, and review
     * history is unioned. Returns how many notes were added or changed.
     */
    suspend fun merge(
        graph: AppGraph,
        text: String,
    ): Int = CollectionMerger.restoreOrMerge(graph, text, merge = true)
}
