package app.mnemo.platform

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Reads/writes a small text file in the app data folder (used for preferences). */
expect fun readAppFile(name: String): String?

expect fun writeAppFile(
    name: String,
    text: String,
)

/** Names of the files directly inside the app-data subfolder [dir] (empty when it does not exist). */
expect fun listAppFiles(dir: String): List<String>

expect fun deleteAppFile(name: String)

/** [writeAppFile] for secrets: the file is readable and writable by its owner only. */
expect fun writePrivateAppFile(
    name: String,
    text: String,
)

/** Size in bytes of an app-data file, or 0 when missing. */
expect fun appFileSize(name: String): Long

/** Tiny key/value preferences stored as `prefs.json` in the app data folder. */
object Prefs {
    private const val FILE = "prefs.json"
    private var cache: MutableMap<String, String>? = null

    private fun load(): MutableMap<String, String> =
        cache ?: run {
            val map =
                runCatching {
                    readAppFile(FILE)?.let { Json.parseToJsonElement(it).jsonObject.mapValues { (_, v) -> v.jsonPrimitive.content } }
                }.getOrNull()?.toMutableMap() ?: mutableMapOf()
            cache = map
            map
        }

    // Read on the main thread and written by background work (seeding, sync): keep it consistent.
    @kotlin.jvm.Synchronized
    fun get(key: String): String? = load()[key]

    @kotlin.jvm.Synchronized
    fun set(
        key: String,
        value: String,
    ) {
        val map = load()
        map[key] = value
        runCatching {
            writeAppFile(
                FILE,
                Json.encodeToString(kotlinx.serialization.json.JsonObject(map.mapValues { JsonPrimitive(it.value) })),
            )
        }
    }

    const val THEME = "theme"
    const val TEXT_SIZE = "text.size"
    const val ONBOARDED = "onboarded"
    const val ENGLISH_DECK = "seed.english"
    const val ENGLISH_B2_DECK = "seed.english.b2"
    const val GERMAN_A0_DECK = "seed.german.a0"
    const val GERMAN_A1_DECK = "seed.german.a1"
    const val AI_DECK = "seed.ai"
    const val AI_ENGINEERING_DECK = "seed.ai.engineering"
    const val DECKS_EXPANDED = "decks.expanded"
    const val DECKS_SORT = "decks.sort"
    const val GRAPH_HIDDEN = "graph.hidden"
    const val FSRS_PARAMS = "fsrs.params"

    /** When [FSRS_PARAMS] last changed (ms): the newer weights win in a sync. */
    const val FSRS_PARAMS_AT = "fsrs.paramsAt"
    const val DAY_START_HOUR = "day.start.hour"
    const val REMINDER_HOUR = "reminder.hour"

    /** Saved study modes (JSON list) and the one the app is in (empty = General). */
    const val STUDY_MODES = "study.modes"
    const val STUDY_MODE_CURRENT = "study.mode.current"

    /** Today's quick focus on one deck, and the day it was set. */
    const val STUDY_MODE_QUICK = "study.mode.quick"
    const val STUDY_MODE_QUICK_DAY = "study.mode.quick.day"

    /** The update version "Skip this version" was pressed on. */
    const val UPDATE_SKIPPED = "update.skipped"

    /** Reviews a day the Today ring aims for (empty/0 = no goal). */
    const val DAILY_GOAL = "daily.goal"

    /** The note type last used to add cards. */
    const val EDITOR_LAST_TYPE = "editor.last.type"

    /** Fields that keep their text after "Save & add another", per note type: `editor.sticky.<typeId>`. */
    const val EDITOR_STICKY = "editor.sticky."
}
