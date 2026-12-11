package app.mnemo.data.io

import app.mnemo.data.db.decodeFields
import app.mnemo.data.db.decodeTags
import app.mnemo.data.db.encodeFields
import app.mnemo.data.db.encodeTags
import app.mnemo.data.db.json
import app.mnemo.di.AppGraph
import app.mnemo.domain.cards.CardGenerator
import app.mnemo.domain.model.CardTemplate
import app.mnemo.domain.model.DeckSettings
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.NoteType
import app.mnemo.platform.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/**
 * Full backup of everything the user owns, as one JSON document. Restore
 * rebuilds ids, so a backup can be loaded into an empty database on any device.
 */
object JsonBackup {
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

    suspend fun export(graph: AppGraph): String = withContext(Dispatchers.IO) { json.encodeToString(snapshot(graph)) }

    /**
     * The decks [deckIds] with their notes, cards and review history, in the backup format
     * (what the trash keeps of a deleted deck).
     */
    suspend fun exportDecks(
        graph: AppGraph,
        deckIds: Set<Long>,
    ): String =
        withContext(Dispatchers.IO) {
            val all = snapshot(graph)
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

    private fun snapshot(graph: AppGraph): Backup {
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
                        it.card_id,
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
        )
    }

    /** Restores into the database, remapping ids. Existing data is kept; decks with the same path are merged. */
    suspend fun restore(
        graph: AppGraph,
        text: String,
    ): Int = restoreOrMerge(graph, text, merge = false)

    /**
     * Sync with another device's backup: notes that already exist here (same deck and
     * creation time, which restores preserve) are updated instead of duplicated. The newer
     * edit wins for fields, the more recently reviewed side wins for scheduling, and review
     * history is unioned. Returns how many notes were added or changed.
     */
    suspend fun merge(
        graph: AppGraph,
        text: String,
    ): Int = restoreOrMerge(graph, text, merge = true)

    /**
     * The deck part of [restoreOrMerge]; returns backup deck id → local deck id. Decks deleted
     * on one side stay deleted unless the other side changed them (or their cards) since; for a
     * deck both sides have, the side changed last wins for name, place and settings.
     */
    private fun mergeDecks(
        db: app.mnemo.db.MnemoDatabase,
        backup: Backup,
        merge: Boolean,
    ): Map<Long, Long> {
        val q = db.deckQueries
        val tombstones = HashMap<String, Long>()
        q.allTombstones().executeAsList().forEach { tombstones[it.uid] = it.deleted_at }

        if (merge) {
            val local = q.selectAll().executeAsList()
            val localByParent = local.groupBy { it.parent_id }
            val newestNote = HashMap<Long, Long>()
            db.noteQueries.selectAll().executeAsList().forEach { n ->
                newestNote[n.deck_id] = maxOf(newestNote[n.deck_id] ?: 0, n.updated_at)
            }

            fun subtree(id: Long): List<app.mnemo.db.Deck> =
                local.filter { it.id == id } + localByParent[id].orEmpty().flatMap { subtree(it.id) }
            backup.deletedDecks.forEach { t ->
                val here = local.firstOrNull { it.uid == t.uid }
                if (here == null) {
                    q.addTombstone(t.uid, maxOf(t.deletedAt, tombstones[t.uid] ?: 0))
                } else {
                    // Kept when anything in it (a sub-deck, a note) changed here after the deletion.
                    val tree = subtree(here.id)
                    val changedSince =
                        tree.any { it.updated_at > t.deletedAt || (newestNote[it.id] ?: 0) > t.deletedAt }
                    if (!changedSince && q.selectById(here.id).executeAsOneOrNull() != null) q.delete(here.id)
                }
                tombstones[t.uid] = maxOf(t.deletedAt, tombstones[t.uid] ?: 0)
            }
        }

        // A deck deleted here comes back only if the other side changed it, a sub-deck or a note in it since.
        val backupByParent = backup.decks.groupBy { it.parentId }
        val backupNewestNote = HashMap<Long, Long>()
        backup.notes.forEach { n -> backupNewestNote[n.deckId] = maxOf(backupNewestNote[n.deckId] ?: 0, n.updatedAt) }

        fun changedAfter(
            d: BDeck,
            time: Long,
        ): Boolean =
            d.updatedAt > time ||
                (backupNewestNote[d.id] ?: 0) > time ||
                backupByParent[d.id].orEmpty().any { changedAfter(it, time) }

        fun isAncestorOrSelf(
            ancestor: Long,
            id: Long?,
        ): Boolean {
            var cur = id
            var guard = 0
            while (cur != null && guard++ < 1000) {
                if (cur == ancestor) return true
                cur = q.selectById(cur).executeAsOneOrNull()?.parent_id
            }
            return false
        }

        val deckMap = HashMap<Long, Long>()
        val claimed = HashSet<Long>()
        var pending = backup.decks
        var guard = 0
        while (pending.isNotEmpty() && guard++ < 50) {
            val next = mutableListOf<BDeck>()
            pending.forEach { d ->
                val parentNew = d.parentId?.let { deckMap[it] }
                if (d.parentId != null && parentNew == null) {
                    // Parent not placed yet (or deleted here: then the sub-deck stays out too).
                    next += d
                    return@forEach
                }
                val gone = d.uid?.let { tombstones[it] }
                val byUid = d.uid?.let { q.selectByUid(it).executeAsList().firstOrNull() }
                if (byUid == null && gone != null && merge && !changedAfter(d, gone)) return@forEach
                val match =
                    byUid?.takeIf { it.id !in claimed }
                        ?: q.selectByName(d.name, parentNew).executeAsList().firstOrNull {
                            it.id !in claimed && (byUid == null)
                        }
                val settingsJson = json.encodeToString(d.settings)
                val id =
                    if (match == null) {
                        if (d.uid != null && q.selectByUid(d.uid).executeAsList().isEmpty()) {
                            q.insertSynced(parentNew, d.name, settingsJson, d.createdAt, d.uid, maxOf(d.updatedAt, d.createdAt))
                            q.removeTombstone(d.uid)
                        } else {
                            q.insert(parentNew, d.name, settingsJson, d.createdAt)
                        }
                        q.lastInsertId().executeAsOne()
                    } else {
                        if (d.uid != null && match.uid != d.uid) {
                            // Same deck made on both sides before uids: keep one identity (the lower).
                            val keep = listOfNotNull(match.uid, d.uid).min()
                            if (keep != match.uid) q.setUid(keep, match.id)
                        }
                        if (d.updatedAt > match.updated_at) {
                            val parent = if (parentNew != null && isAncestorOrSelf(match.id, parentNew)) match.parent_id else parentNew
                            q.applySynced(parent, d.name, settingsJson, d.updatedAt, match.id)
                        }
                        match.id
                    }
                claimed += id
                deckMap[d.id] = id
            }
            pending = next
        }
        return deckMap
    }

    private suspend fun restoreOrMerge(
        graph: AppGraph,
        text: String,
        merge: Boolean,
    ): Int =
        withContext(Dispatchers.IO) {
            val backup = json.decodeFromString<Backup>(text)
            val db = graph.db
            var imported = 0
            db.transaction {
                // Note types: built-in ones match by kind, your own ("custom") by uid, then by
                // name (backups from before uids). The side edited last wins for name, fields
                // and templates, so template edits reach the other device.
                val existingTypes = db.noteTypeQueries.selectAll().executeAsList()
                val typeMap = HashMap<Long, Long>()
                backup.noteTypes.forEach { t ->
                    val match =
                        if (t.kind == NoteKind.Custom.code) {
                            existingTypes.firstOrNull { it.kind == t.kind && t.uid != null && it.uid == t.uid }
                                ?: existingTypes.firstOrNull { it.kind == t.kind && it.name == t.name }
                        } else {
                            existingTypes.firstOrNull { it.kind == t.kind }
                        }
                    typeMap[t.id] =
                        if (match == null) {
                            db.noteTypeQueries.insertSynced(t.name, t.kind, t.fieldsJson, t.templatesJson, t.uid, t.updatedAt)
                            db.noteTypeQueries.lastInsertId().executeAsOne()
                        } else {
                            if (t.kind == NoteKind.Custom.code && t.uid != null && match.uid != t.uid) {
                                // Same type made on both sides before uids: keep one identity.
                                if (t.uid < (match.uid ?: "")) db.noteTypeQueries.setUid(t.uid, match.id)
                            }
                            if (merge &&
                                t.updatedAt > match.updated_at &&
                                (t.name != match.name || t.fieldsJson != match.fields_json || t.templatesJson != match.templates_json)
                            ) {
                                applySyncedType(db, match, t)
                                imported += 1
                            }
                            match.id
                        }
                }
                // Decks: deletions from the other device first, then each deck matched by uid (by
                // name under the same parent for backups from before deck uids), parents first.
                val deckMap = mergeDecks(db, backup, merge)
                val noteMap = HashMap<Long, Long>()
                val mergedNotes = HashSet<Long>()
                val localNotes = if (merge) db.noteQueries.selectAll().executeAsList() else emptyList()
                val byUid = localNotes.filter { it.uid != null }.associateBy { it.uid!! }.toMutableMap()
                // Backups from before note uids existed: match on deck + creation time, and on the
                // fields too when several notes share that time (an .apkg import stamps one time).
                val byLegacy = localNotes.groupBy { it.deck_id to it.created_at }
                val tombstones = HashMap<String, Long>()
                db.noteQueries
                    .allTombstones()
                    .executeAsList()
                    .forEach { tombstones[it.uid] = it.deleted_at }
                if (merge) {
                    // The other device deleted these: drop them here unless edited here since.
                    backup.deletedNotes.forEach { t ->
                        val local = byUid[t.uid]
                        if (local != null && local.updated_at <= t.deletedAt) {
                            db.noteQueries.delete(local.id)
                            byUid.remove(t.uid)
                            imported += 1
                        } else if (local == null) {
                            db.noteQueries.addTombstone(t.uid, maxOf(t.deletedAt, tombstones[t.uid] ?: 0))
                        }
                        tombstones[t.uid] = maxOf(t.deletedAt, tombstones[t.uid] ?: 0)
                    }
                }
                val claimed = HashSet<Long>()
                backup.notes.forEach { n ->
                    val deck = deckMap[n.deckId] ?: return@forEach
                    val type = typeMap[n.noteTypeId] ?: return@forEach
                    val fieldsJson = encodeFields(n.fields)
                    if (merge) {
                        // Deleted here after its last edit there: keep it deleted.
                        val gone = n.uid?.let { tombstones[it] }
                        if (gone != null && gone >= n.updatedAt) return@forEach
                        val same =
                            n.uid?.let { byUid[it] }?.takeIf { it.id !in claimed }
                                ?: byLegacy[deck to n.createdAt]
                                    ?.filter { it.note_type_id == type && it.id !in claimed }
                                    ?.let { c -> c.firstOrNull { it.fields_json == fieldsJson } ?: c.singleOrNull() }
                        if (same != null) {
                            claimed += same.id
                            noteMap[n.id] = same.id
                            mergedNotes += same.id
                            if (n.uid != null && same.uid != n.uid) {
                                // Adopt one uid on both sides; the lower one wins so devices converge.
                                val keep = listOfNotNull(same.uid, n.uid).min()
                                if (keep != same.uid) db.noteQueries.setUid(keep, same.id)
                            }
                            if (n.updatedAt > same.updated_at) {
                                db.noteQueries.update(deck, fieldsJson, encodeTags(n.tags), n.updatedAt, same.id)
                                imported += 1
                            }
                            return@forEach
                        }
                    }
                    db.noteQueries.insert(deck, type, fieldsJson, encodeTags(n.tags), null, n.createdAt, n.updatedAt)
                    val id = db.noteQueries.lastInsertId().executeAsOne()
                    if (n.uid != null &&
                        db.noteQueries
                            .selectByUid(n.uid)
                            .executeAsList()
                            .isEmpty()
                    ) {
                        db.noteQueries.setUid(n.uid, id)
                    }
                    noteMap[n.id] = id
                    claimed += id
                    imported += 1
                }
                val cardMap = HashMap<Long, Long>()
                val knownLogs = HashSet<Pair<Long, Long>>()
                backup.cards.forEach { c ->
                    val note = noteMap[c.noteId] ?: return@forEach
                    if (note in mergedNotes) {
                        val local =
                            db.cardQueries
                                .selectByNote(note)
                                .executeAsList()
                                .firstOrNull { it.template_index == c.templateIndex }
                        if (local != null) {
                            cardMap[c.id] = local.id
                            db.reviewLogQueries
                                .byCard(local.id)
                                .executeAsList()
                                .forEach { knownLogs += local.id to it.reviewed_at }
                            // The side that changed the card last wins: a review, but also a suspend,
                            // a forget, a new due date or an undo (each stamps modified_at). A snapshot
                            // from an app version before stamps goes by review time, as it used to;
                            // the stamp here still only moves forward.
                            val newer =
                                if (c.modifiedAt != null) {
                                    c.modifiedAt > local.modified_at
                                } else {
                                    (c.lastReview ?: 0) > (local.last_review ?: 0)
                                }
                            if (newer) {
                                applySyncedCard(db, c, local.id, c.modifiedAt ?: maxOf(local.modified_at + 1, c.lastReview ?: 0))
                            } else if (c.modifiedAt == null && local.flag == 0L && c.flag != 0L) {
                                // A backup from before stamps: a flag set there since (it didn't move the review time).
                                db.cardQueries.setFlag(c.flag, local.id)
                            }
                            return@forEach
                        }
                    }
                    db.cardQueries.insertSynced(
                        note,
                        c.templateIndex,
                        c.state,
                        c.due,
                        c.stability,
                        c.difficulty,
                        c.elapsedDays,
                        c.scheduledDays,
                        c.reps,
                        c.lapses,
                        c.lastReview,
                        c.learningStep,
                        c.suspended,
                        c.buriedUntil,
                        c.flag,
                        c.modifiedAt ?: (c.lastReview ?: 0),
                    )
                    cardMap[c.id] = db.cardQueries.lastInsertId().executeAsOne()
                }
                // Answers undone on either side stay undone: the other side's records are kept
                // here (and its undone answers dropped), and no undone answer is copied in.
                val undone = HashSet<Triple<String, Long, Long>>()
                db.reviewLogQueries.allTombstones().executeAsList().forEach {
                    undone += Triple(it.note_uid, it.template_index, it.reviewed_at)
                }
                if (merge) {
                    backup.deletedReviews.forEach { t ->
                        if (undone.add(Triple(t.noteUid, t.templateIndex, t.reviewedAt))) {
                            db.reviewLogQueries.addTombstone(t.noteUid, t.templateIndex, t.reviewedAt, t.deletedAt)
                            db.reviewLogQueries.deleteSynced(t.reviewedAt, t.noteUid, t.templateIndex)
                        }
                    }
                }
                val noteUidOf = backup.notes.associate { it.id to it.uid }
                val cardKeyOf = backup.cards.associate { it.id to (noteUidOf[it.noteId] to it.templateIndex) }
                backup.reviewLogs.forEach { l ->
                    val card = cardMap[l.cardId] ?: return@forEach
                    val key = cardKeyOf[l.cardId]
                    val uid = key?.first
                    if (uid != null && Triple(uid, key.second, l.reviewedAt) in undone) return@forEach
                    if (!knownLogs.add(card to l.reviewedAt)) return@forEach
                    db.reviewLogQueries.insert(
                        card,
                        l.rating,
                        l.stateBefore,
                        l.dueBefore,
                        l.stabilityBefore,
                        l.difficultyBefore,
                        l.elapsedDaysBefore,
                        l.scheduledDaysBefore,
                        l.repsBefore,
                        l.lapsesBefore,
                        l.lastReviewBefore,
                        l.learningStepBefore,
                        l.responseMs,
                        l.mode,
                        null,
                        null,
                        l.userOverrode,
                        l.reviewedAt,
                    )
                }
                val conceptMap = HashMap<Long, Long>()
                // Concepts are only copied on a full restore; merging would duplicate them.
                if (!merge) {
                    backup.concepts.forEach { c ->
                        db.conceptQueries.insert(c.name, c.description)
                        conceptMap[c.id] = db.conceptQueries.lastInsertId().executeAsOne()
                    }
                }
                backup.cardConcepts.forEach { cc ->
                    val card = cardMap[cc.cardId] ?: return@forEach
                    val concept = conceptMap[cc.conceptId] ?: return@forEach
                    db.conceptQueries.link(card, concept)
                }
                backup.conceptEdges.forEach { e ->
                    val from = conceptMap[e.fromId] ?: return@forEach
                    val to = conceptMap[e.toId] ?: return@forEach
                    db.conceptQueries.addEdge(from, to, e.relation)
                }
            }
            imported
        }

    /** Writes the other device's card [c] (scheduling, suspension, burying, flag) onto [id], stamped [modifiedAt]. */
    private fun applySyncedCard(
        db: app.mnemo.db.MnemoDatabase,
        c: BCard,
        id: Long,
        modifiedAt: Long,
    ) {
        db.cardQueries.applySynced(
            c.state,
            c.due,
            c.stability,
            c.difficulty,
            c.elapsedDays,
            c.scheduledDays,
            c.reps,
            c.lapses,
            c.lastReview,
            c.learningStep,
            c.suspended,
            c.buriedUntil,
            c.flag,
            modifiedAt,
            id,
        )
    }

    /**
     * Takes the other device's newer version of a note type. Cards follow their template by
     * name (so a template removed or moved there is removed or moved here); when names are
     * not unique they follow by position. Templates new to this device get their cards.
     */
    private fun applySyncedType(
        db: app.mnemo.db.MnemoDatabase,
        local: app.mnemo.db.Note_type,
        incoming: BNoteType,
    ) {
        val oldTemplates = runCatching { json.decodeFromString<List<CardTemplate>>(local.templates_json) }.getOrDefault(emptyList())
        val newTemplates = runCatching { json.decodeFromString<List<CardTemplate>>(incoming.templatesJson) }.getOrNull() ?: return
        val newFields = runCatching { json.decodeFromString<List<String>>(incoming.fieldsJson) }.getOrNull() ?: return
        db.noteTypeQueries.update(incoming.name, incoming.fieldsJson, incoming.templatesJson, incoming.updatedAt, local.id)
        val byName =
            oldTemplates.map { it.name }.distinct().size == oldTemplates.size &&
                newTemplates.map { it.name }.distinct().size == newTemplates.size
        val remap: (Int) -> Int? = { old ->
            if (byName) {
                oldTemplates.getOrNull(old)?.let { o -> newTemplates.indexOfFirst { it.name == o.name }.takeIf { it >= 0 } }
            } else {
                old.takeIf { it < newTemplates.size }
            }
        }
        val type = NoteType(local.id, incoming.name, NoteKind.fromCode(local.kind), newFields, newTemplates)
        val now = SystemClock.now()
        db.noteQueries.selectByType(local.id).executeAsList().forEach { row ->
            val present = HashSet<Int>()
            db.cardQueries.selectByNote(row.id).executeAsList().forEach { card ->
                val to = remap(card.template_index.toInt())
                when {
                    to == null || to in present -> db.cardQueries.delete(card.id)
                    to.toLong() != card.template_index -> db.cardQueries.setTemplateIndex(to.toLong(), card.id)
                }
                if (to != null) present += to
            }
            CardGenerator.templateIndices(type, decodeFields(row.fields_json)).filter { it !in present }.forEach { idx ->
                db.cardQueries.insert(row.id, idx.toLong(), now)
            }
        }
    }
}
