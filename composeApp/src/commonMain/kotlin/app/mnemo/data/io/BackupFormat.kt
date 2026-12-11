package app.mnemo.data.io

import app.mnemo.domain.model.DeckSettings
import kotlinx.serialization.Serializable

// The backup and sync document: everything the user owns, as one JSON value (see JsonBackup).

@Serializable
data class Backup(
    val version: Int = 1,
    val exportedAt: Long,
    val decks: List<BDeck>,
    val noteTypes: List<BNoteType>,
    val notes: List<BNote>,
    val cards: List<BCard>,
    val reviewLogs: List<BLog>,
    val concepts: List<BConcept>,
    val cardConcepts: List<BCardConcept>,
    val conceptEdges: List<BEdge>,
    val deletedNotes: List<BTombstone> = emptyList(),
    val deletedDecks: List<BTombstone> = emptyList(),
    val deletedReviews: List<BReviewTombstone> = emptyList(),
    /** The scheduler weights the optimizer fitted (null = the defaults), and when they were chosen (0 = never). */
    val fsrsWeights: List<Double>? = null,
    val fsrsWeightsChangedAt: Long = 0,
)

/** An undone answer: the card (its note's uid and template) and the time it was given. */
@Serializable data class BReviewTombstone(
    val noteUid: String,
    val templateIndex: Long,
    val reviewedAt: Long,
    val deletedAt: Long,
)

@Serializable data class BTombstone(
    val uid: String,
    val deletedAt: Long,
)

@Serializable data class BDeck(
    val id: Long,
    val parentId: Long?,
    val name: String,
    val settings: DeckSettings,
    val createdAt: Long,
    val uid: String? = null,
    val updatedAt: Long = 0,
)

@Serializable data class BNoteType(
    val id: Long,
    val name: String,
    val kind: String,
    val fieldsJson: String,
    val templatesJson: String,
    val uid: String? = null,
    val updatedAt: Long = 0,
)

@Serializable data class BNote(
    val id: Long,
    val deckId: Long,
    val noteTypeId: Long,
    val fields: Map<String, String>,
    val tags: List<String>,
    val createdAt: Long,
    val updatedAt: Long,
    val uid: String? = null,
)

@Serializable data class BCard(
    val id: Long,
    val noteId: Long,
    val templateIndex: Long,
    val state: Long,
    val due: Long,
    val stability: Double?,
    val difficulty: Double?,
    val elapsedDays: Long,
    val scheduledDays: Long,
    val reps: Long,
    val lapses: Long,
    val lastReview: Long?,
    val suspended: Long,
    val buriedUntil: Long?,
    val learningStep: Long?,
    val flag: Long = 0,
    /** Last change to scheduling, suspension, burying or flag; null in backups from before stamps. */
    val modifiedAt: Long? = null,
)

@Serializable data class BLog(
    /** 0 for a kept answer of a deleted card (older app versions then skip it); see [cardKey]. */
    val cardId: Long,
    val rating: Long,
    val stateBefore: Long,
    val dueBefore: Long,
    val stabilityBefore: Double?,
    val difficultyBefore: Double?,
    val elapsedDaysBefore: Long,
    val scheduledDaysBefore: Long,
    val repsBefore: Long,
    val lapsesBefore: Long,
    val lastReviewBefore: Long?,
    val learningStepBefore: Long?,
    val responseMs: Long,
    val mode: String,
    val userOverrode: Long,
    val reviewedAt: Long,
    /** "note uid:template index" of a deleted card whose answers are kept (audit D7). */
    val cardKey: String? = null,
)

@Serializable data class BConcept(
    val id: Long,
    val name: String,
    val description: String,
)

@Serializable data class BCardConcept(
    val cardId: Long,
    val conceptId: Long,
)

@Serializable data class BEdge(
    val fromId: Long,
    val toId: Long,
    val relation: String,
)
