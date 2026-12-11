package app.mnemo.data.io

import app.mnemo.data.db.decodeFields
import app.mnemo.data.db.encodeFields
import app.mnemo.data.db.encodeTags
import app.mnemo.data.db.json
import app.mnemo.db.MnemoDatabase
import app.mnemo.di.AppGraph
import app.mnemo.domain.cards.CardGenerator
import app.mnemo.domain.model.CardTemplate
import app.mnemo.domain.model.NoteKind
import app.mnemo.domain.model.NoteType
import app.mnemo.domain.scheduler.FsrsParameters
import app.mnemo.platform.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Brings a backup or the other phone's snapshot into this database. Every synced thing has a
 * stable identity (uid), an edit time and a deletion record; the side that changed a thing last
 * wins, deletions stay deleted unless the other side changed the thing since, and review history
 * is unioned. A plain restore ([merge] false) adds what is missing without matching notes.
 */
internal object CollectionMerger {
    suspend fun restoreOrMerge(
        graph: AppGraph,
        text: String,
        merge: Boolean,
    ): Int =
        withContext(Dispatchers.IO) {
            val backup = json.decodeFromString<Backup>(text)
            val run = MergeRun(graph.db, backup, merge)
            graph.db.transaction { run.run() }
            takeNewerWeights(graph, backup)
            run.imported
        }

    /** The other side's scheduler weights when they were chosen later than these (both phones schedule alike). */
    private fun takeNewerWeights(
        graph: AppGraph,
        backup: Backup,
    ) {
        if (backup.fsrsWeightsChangedAt <= graph.fsrsChangedAt) return
        val weights = backup.fsrsWeights
        val parameters = weights?.let { runCatching { FsrsParameters(it.toDoubleArray()) }.getOrNull() ?: return }
        graph.setParameters(parameters, backup.fsrsWeightsChangedAt)
    }

    /**
     * The deck part of [restoreOrMerge]; returns backup deck id → local deck id. Decks deleted
     * on one side stay deleted unless the other side changed them (or their cards) since; for a
     * deck both sides have, the side changed last wins for name, place and settings.
     */
    fun mergeDecks(
        db: MnemoDatabase,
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

    /** Writes the other device's card [c] (scheduling, suspension, burying, flag) onto [id], stamped [modifiedAt]. */
    fun applySyncedCard(
        db: MnemoDatabase,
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
    fun applySyncedType(
        db: MnemoDatabase,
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

/** One restore or merge of [backup] into [db]; each step below handles one kind of thing, in order. */
private class MergeRun(
    private val db: MnemoDatabase,
    private val backup: Backup,
    private val merge: Boolean,
) {
    /** Notes (and note types) added or changed: what [CollectionMerger.restoreOrMerge] returns. */
    var imported = 0
        private set

    /** Backup note-type id → local id. */
    private val typeMap = HashMap<Long, Long>()
    private var deckMap: Map<Long, Long> = emptyMap()
    private val noteMap = HashMap<Long, Long>()

    /** Local notes that matched one in the backup (their cards are matched too, not added). */
    private val mergedNotes = HashSet<Long>()
    private val cardMap = HashMap<Long, Long>()

    /** (local card, reviewed at) of every log already here, so none is copied twice. */
    private val knownLogs = HashSet<Pair<Long, Long>>()

    fun run() {
        noteTypes()
        // Decks: deletions from the other device first, then each deck matched by uid (by
        // name under the same parent for backups from before deck uids), parents first.
        deckMap = CollectionMerger.mergeDecks(db, backup, merge)
        notes()
        cards()
        reviewLogs()
        concepts()
    }

    private fun noteTypes() {
        // Note types: built-in ones match by kind, your own ("custom") by uid, then by
        // name (backups from before uids). The side edited last wins for name, fields
        // and templates, so template edits reach the other device.
        val existingTypes = db.noteTypeQueries.selectAll().executeAsList()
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
                        CollectionMerger.applySyncedType(db, match, t)
                        imported += 1
                    }
                    match.id
                }
        }
    }

    private fun notes() {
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
    }

    private fun cards() {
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
                        CollectionMerger.applySyncedCard(db, c, local.id, c.modifiedAt ?: maxOf(local.modified_at + 1, c.lastReview ?: 0))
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
    }

    private fun reviewLogs() {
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
        // Answers kept from deleted cards (audit D7), and every answer here, by (card key, time).
        val kept = HashSet<Pair<String, Long>>()
        val present = HashSet<Pair<String, Long>>()
        db.reviewLogQueries.allKeys().executeAsList().forEach { r ->
            val k = r.card_key ?: return@forEach
            present += k to r.reviewed_at
            if (r.card_id == null) kept += k to r.reviewed_at
        }
        val noteUidOf = backup.notes.associate { it.id to it.uid }
        val cardKeyOf = backup.cards.associate { it.id to (noteUidOf[it.noteId] to it.templateIndex) }
        backup.reviewLogs.forEach { l ->
            l.cardKey?.let { keptKey ->
                // A deleted card's answer from the other side: keep it here too, once.
                val (uid, template) = keptKey.substringBeforeLast(':') to keptKey.substringAfterLast(':').toLongOrNull()
                if (template != null && Triple(uid, template, l.reviewedAt) in undone) return@forEach
                if (!present.add(keptKey to l.reviewedAt)) return@forEach
                kept += keptKey to l.reviewedAt
                db.reviewLogQueries.insertKept(
                    keptKey,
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
                    l.userOverrode,
                    l.reviewedAt,
                )
                return@forEach
            }
            val card = cardMap[l.cardId] ?: return@forEach
            val key = cardKeyOf[l.cardId]
            val uid = key?.first
            if (uid != null && Triple(uid, key.second, l.reviewedAt) in undone) return@forEach
            val keyText = uid?.let { "$it:${key.second}" }
            if (keyText != null && kept.remove(keyText to l.reviewedAt)) {
                // The card came back (restored from Recently deleted, or by sync): its kept
                // answer joins it again instead of being copied in a second time.
                db.reviewLogQueries.reattach(card, keyText, l.reviewedAt)
                knownLogs.add(card to l.reviewedAt)
                return@forEach
            }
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
    }

    private fun concepts() {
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
}
