package app.mnemo.domain.review

import app.mnemo.domain.model.Deck
import app.mnemo.platform.Prefs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A saved set of decks to study on their own ("Exam week" = three decks). A mode is only a
 * filter: cards never move, and daily limits stay each deck's own, so they are shared with
 * General and with every other mode that holds the same deck.
 */
@Serializable
data class StudyMode(
    val id: Long,
    val name: String,
    val deckIds: List<Long>,
)

/** The modes, kept in [Prefs]. General (all decks) is not stored: it is `current == null`. */
object StudyModes {
    private val json = Json { ignoreUnknownKeys = true }

    fun all(): List<StudyMode> =
        Prefs.get(Prefs.STUDY_MODES)?.let { runCatching { json.decodeFromString<List<StudyMode>>(it) }.getOrNull() }.orEmpty()

    private fun save(modes: List<StudyMode>) = Prefs.set(Prefs.STUDY_MODES, json.encodeToString(modes))

    fun byId(id: Long?): StudyMode? = id?.let { i -> all().firstOrNull { it.id == i } }

    /** The mode the app is in, or null for General. Falls back to General when the mode is gone. */
    fun current(): StudyMode? = byId(Prefs.get(Prefs.STUDY_MODE_CURRENT)?.toLongOrNull())

    fun select(id: Long?) = Prefs.set(Prefs.STUDY_MODE_CURRENT, id?.toString() ?: "")

    /** Adds or replaces [mode] (a new one gets a fresh id when its id is 0). Returns the saved mode. */
    fun put(mode: StudyMode): StudyMode {
        val modes = all()
        val saved = if (mode.id == 0L) mode.copy(id = (modes.maxOfOrNull { it.id } ?: 0L) + 1) else mode
        save(modes.filter { it.id != saved.id } + saved)
        return saved
    }

    fun delete(id: Long) {
        save(all().filter { it.id != id })
        if (current() == null) select(null)
    }

    /**
     * The mode's decks that still exist, without any whose parent is also in the mode (a parent
     * already covers its sub-decks, and counting both would hand out the same cards twice).
     */
    fun roots(
        mode: StudyMode,
        decks: List<Deck>,
    ): List<Long> {
        val byId = decks.associateBy { it.id }
        val chosen = mode.deckIds.filter { it in byId }.toSet()

        fun hasChosenAncestor(id: Long): Boolean {
            var p = byId[id]?.parentId
            while (p != null) {
                if (p in chosen) return true
                p = byId[p]?.parentId
            }
            return false
        }
        return chosen.filterNot(::hasChosenAncestor)
    }
}
