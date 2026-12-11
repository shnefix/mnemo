package app.mnemo.data.io

import app.mnemo.data.db.decodeFields
import app.mnemo.data.db.decodeTags
import app.mnemo.data.db.json
import app.mnemo.di.AppGraph
import app.mnemo.domain.model.DeckSettings

/** Reads the whole collection into the backup format ([Backup]), in one go. Blocking. */
internal object BackupSnapshot {
    fun of(graph: AppGraph): Backup {
        val db = graph.db
        return Backup(
            exportedAt = graph.clock.now(),
            decks =
                db.deckQueries.selectAll().executeAsList().map {
                    BDeck(
                        it.id,
                        it.parent_id,
                        it.name,
                        runCatching {
                            json.decodeFromString<DeckSettings>(it.settings_json)
                        }.getOrDefault(DeckSettings()),
                        it.created_at,
                        it.uid,
                        it.updated_at,
                    )
                },
            noteTypes =
                db.noteTypeQueries.selectAll().executeAsList().map {
                    BNoteType(
                        it.id,
                        it.name,
                        it.kind,
                        it.fields_json,
                        it.templates_json,
                        it.uid,
                        it.updated_at,
                    )
                },
            notes =
                db.noteQueries.selectAll().executeAsList().map {
                    BNote(
                        it.id,
                        it.deck_id,
                        it.note_type_id,
                        decodeFields(it.fields_json),
                        decodeTags(it.tags),
                        it.created_at,
                        it.updated_at,
                        it.uid,
                    )
                },
            cards =
                db.cardQueries.selectAll().executeAsList().map {
                    BCard(
                        it.id,
                        it.note_id,
                        it.template_index,
                        it.state,
                        it.due,
                        it.stability,
                        it.difficulty,
                        it.elapsed_days,
                        it.scheduled_days,
                        it.reps,
                        it.lapses,
                        it.last_review,
                        it.suspended,
                        it.buried_until,
                        it.learning_step,
                        it.flag,
                        it.modified_at,
                    )
                },
            reviewLogs =
                db.reviewLogQueries.since(0).executeAsList().map {
                    BLog(
                        it.card_id ?: 0,
                        it.rating,
                        it.state_before,
                        it.due_before,
                        it.stability_before,
                        it.difficulty_before,
                        it.elapsed_days_before,
                        it.scheduled_days_before,
                        it.reps_before,
                        it.lapses_before,
                        it.last_review_before,
                        it.learning_step_before,
                        it.response_ms,
                        it.mode,
                        it.user_overrode,
                        it.reviewed_at,
                        if (it.card_id == null) it.card_key else null,
                    )
                },
            concepts =
                db.conceptQueries
                    .selectAll()
                    .executeAsList()
                    .map { BConcept(it.id, it.name, it.description) },
            cardConcepts =
                db.conceptQueries
                    .allLinks()
                    .executeAsList()
                    .map { BCardConcept(it.card_id, it.concept_id) },
            conceptEdges =
                db.conceptQueries
                    .allEdges()
                    .executeAsList()
                    .map { BEdge(it.from_id, it.to_id, it.relation) },
            deletedNotes =
                db.noteQueries
                    .allTombstones()
                    .executeAsList()
                    .map { BTombstone(it.uid, it.deleted_at) },
            deletedDecks =
                db.deckQueries
                    .allTombstones()
                    .executeAsList()
                    .map { BTombstone(it.uid, it.deleted_at) },
            deletedReviews =
                db.reviewLogQueries
                    .allTombstones()
                    .executeAsList()
                    .map { BReviewTombstone(it.note_uid, it.template_index, it.reviewed_at, it.deleted_at) },
            fsrsWeights =
                if (graph.usesCustomParameters) {
                    graph.fsrs.parameters.w
                        .toList()
                } else {
                    null
                },
            fsrsWeightsChangedAt = graph.fsrsChangedAt,
        )
    }
}
