package app.mnemo

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import app.mnemo.data.db.decodeFields
import app.mnemo.domain.model.NoteKind
import kotlinx.coroutines.runBlocking

/**
 * The Mnemo inbox: lets Fasaha (signed with the same key) add vocab cards straight into Mnemo.
 * Everything goes through [call], guarded by the signature permission `<appId>.permission.INBOX`:
 *
 * - `add`: extras `word`, `lemma`, `meaning`, `ipa`, `example`, `sentence`, `topic`, `level`, `app`.
 *   Returns `noteId` and `duplicate` (true when a card for that lemma was already in the app's deck).
 * - `status`: extras `ids` (long[] of note ids). Returns `states` (int[]): -1 gone, 0 new,
 *   1 learning, 2 mature (a review card with an interval of 21 days or more).
 * - `renameTopic`: extras `app`, `from`, `to`. Renames the topic's sub-deck.
 */
class InboxProvider : ContentProvider() {
    private fun wordOf(fieldsJson: String): String? =
        runCatching { decodeFields(fieldsJson)["Word"] }.getOrNull()

    override fun onCreate(): Boolean = true

    override fun call(
        method: String,
        arg: String?,
        extras: Bundle?,
    ): Bundle? {
        val ctx = context ?: return null
        ctx.enforceCallingPermission(ctx.packageName + ".permission.INBOX", "Mnemo inbox")
        val x = extras ?: Bundle()
        val graph = GraphHolder.get(ctx)
        return runBlocking {
            when (method) {
                "add" -> {
                    val app = x.getString("app")?.takeIf { it.isNotBlank() } ?: "Fasaha"
                    val word = x.getString("word").orEmpty().trim()
                    val lemma = x.getString("lemma")?.trim()?.ifEmpty { null } ?: word
                    require(word.isNotEmpty()) { "word is empty" }
                    val type = graph.notes.noteTypeOf(NoteKind.Vocab)
                    val root = graph.decks.createByPath(app)
                    val deckIds = graph.decks.subtreeIds(root).toSet()
                    val keys = setOf(word.lowercase(), lemma.lowercase())
                    val existing =
                        graph.db.noteQueries
                            .selectByType(type.id)
                            .executeAsList()
                            .firstOrNull { it.deck_id in deckIds && wordOf(it.fields_json).orEmpty().trim().lowercase() in keys }
                    if (existing != null) {
                        Bundle().apply {
                            putLong("noteId", existing.id)
                            putBoolean("duplicate", true)
                        }
                    } else {
                        val topic =
                            x
                                .getString("topic")
                                .orEmpty()
                                .replace("::", " ")
                                .trim()
                        val deckId = if (topic.isEmpty()) root else graph.decks.createByPath("$app::$topic")
                        val example =
                            listOf(x.getString("sentence"), x.getString("example"))
                                .mapNotNull { it?.replace('\n', ' ')?.trim()?.ifEmpty { null } }
                                .joinToString("\n")
                        val fields =
                            mapOf(
                                "Word" to word,
                                "Translation" to x.getString("meaning").orEmpty().trim(),
                                "IPA" to x.getString("ipa").orEmpty().trim(),
                                "Example" to example,
                            )
                        val tags =
                            listOfNotNull(
                                "from-reading",
                                topic.takeIf { it.isNotEmpty() }?.let { "topic-" + it.lowercase().replace(Regex("\\s+"), "-") },
                                x.getString("level")?.takeIf { it.isNotBlank() }?.let { "level-" + it.lowercase() },
                            )
                        val id = graph.notes.create(deckId, type, fields, tags)
                        Bundle().apply {
                            putLong("noteId", id)
                            putBoolean("duplicate", false)
                        }
                    }
                }
                "status" -> {
                    val ids = x.getLongArray("ids") ?: LongArray(0)
                    val states =
                        IntArray(ids.size) { i ->
                            val cards =
                                graph.db.cardQueries
                                    .selectByNote(ids[i])
                                    .executeAsList()
                            when {
                                cards.isEmpty() -> -1
                                cards.any { it.state == 2L && it.scheduled_days >= 21 } -> 2
                                cards.all { it.state == 0L } -> 0
                                else -> 1
                            }
                        }
                    Bundle().apply { putIntArray("states", states) }
                }
                "renameTopic" -> {
                    val app = x.getString("app")?.takeIf { it.isNotBlank() } ?: "Fasaha"
                    val from = x.getString("from").orEmpty().trim()
                    val to =
                        x
                            .getString("to")
                            .orEmpty()
                            .replace("::", " ")
                            .trim()
                    val root = graph.decks.all().firstOrNull { it.parentId == null && it.name == app }
                    val sub = root?.let { r -> graph.decks.all().firstOrNull { it.parentId == r.id && it.name == from } }
                    val ok = sub != null && to.isNotEmpty()
                    if (ok) graph.decks.rename(sub!!.id, to)
                    Bundle().apply { putBoolean("renamed", ok) }
                }
                else -> throw IllegalArgumentException("Unknown method $method")
            }
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
