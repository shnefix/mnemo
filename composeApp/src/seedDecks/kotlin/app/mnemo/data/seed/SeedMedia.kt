package app.mnemo.data.seed

import app.mnemo.platform.MediaFiles
import java.io.File

/**
 * Pictures of the built-in decks, kept in the repo under `catalog/media/<folder>/`. The app gets
 * them by download ([app.mnemo.data.catalog.DeckCatalog]); here they are copied for the tests and
 * recorded for the catalog export.
 */
internal object SeedMedia {
    /** Every picture a deck asked for: published name → path inside `catalog/`. */
    val used = linkedMapOf<String, String>()

    /** Copies each `catalog/media/[folder]/<file>` into the media folder as `[prefix]<file>`; returns how many failed. */
    fun install(
        folder: String,
        files: List<String>,
        prefix: String,
    ): Int {
        val repo = System.getProperty("mnemo.repoDir")?.let(::File)
        var failed = 0
        files.forEach { file ->
            val name = prefix + file
            used[name] = "media/$folder/$file"
            if (MediaFiles.exists(name)) return@forEach
            runCatching { MediaFiles.write(name, File(repo, "catalog/media/$folder/$file").readBytes()) }.onFailure { failed += 1 }
        }
        return failed
    }
}
