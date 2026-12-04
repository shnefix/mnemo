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
    /** An extra daily reminder while this mode is the current one (local hour), or null. */
    val reminderHour: Int? = null,
)

/** The modes, kept in [Prefs]. General (all decks) is not stored: it is `current == null`. */
object StudyModes {
    private val json = Json { ignoreUnknownKeys = true }

    fun all(): List<StudyMode> =
        Prefs.get(Prefs.STUDY_MODES)?.let { runCatching { json.decodeFromString<List<StudyMode>>(it) }.getOrNull() }.orEmpty()

    private fun save(modes: List<StudyMode>) = Prefs.set(Prefs.STUDY_MODES, json.encodeToString(modes))

    /** The id of today's quick focus on one deck (not saved as a mode, gone tomorrow). */
    const val QUICK_ID = -1L

    @OptIn(kotlin.time.ExperimentalTime::class)
    private fun today(): String =
        app.mnemo.domain.stats
            .localDate(
                kotlin.time.Clock.System
                    .now()
                    .toEpochMilliseconds(),
            ).toString()

    private fun quick(): StudyMode? =
        if (Prefs.get(Prefs.STUDY_MODE_QUICK_DAY) == today()) {
            Prefs.get(Prefs.STUDY_MODE_QUICK)?.let { runCatching { json.decodeFromString<StudyMode>(it) }.getOrNull() }
        } else {
            null
        }

    /** Study only [deck] for the rest of today, then back to General. */
    fun focus(deck: Deck) {
        Prefs.set(Prefs.STUDY_MODE_QUICK, json.encodeToString(StudyMode(QUICK_ID, deck.name, listOf(deck.id))))
        Prefs.set(Prefs.STUDY_MODE_QUICK_DAY, today())
        select(QUICK_ID)
    }

    fun byId(id: Long?): StudyMode? =
        when (id) {
            null -> null
            QUICK_ID -> quick()
            else -> all().firstOrNull { it.id == id }
        }

    /** The mode the app is in, or null for General. Falls back to General when the mode is gone. */
    fun current(): StudyMode? = byId(Prefs.get(Prefs.STUDY_MODE_CURRENT)?.toLongOrNull())

    fun select(id: Long?) {
        Prefs.set(Prefs.STUDY_MODE_CURRENT, id?.toString() ?: "")
        // The current mode's own reminder comes and goes with it.
        runCatching {
            app.mnemo.domain.reminder.Reminder
                .resync()
        }
    }

    /** Adds or replaces [mode] (a new one gets a fresh id when its id is 0). Returns the saved mode. */
    fun put(mode: StudyMode): StudyMode {
        val modes = all()
        val saved = if (mode.id == 0L) mode.copy(id = (modes.maxOfOrNull { it.id } ?: 0L) + 1) else mode
        save(modes.filter { it.id != saved.id } + saved)
        runCatching {
            app.mnemo.domain.reminder.Reminder
                .resync()
        }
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
