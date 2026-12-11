package app.mnemo.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/** A file the user picked: its display name and full contents. */
class PickedFile(
    val name: String,
    val bytes: ByteArray,
) {
    val text: String get() = bytes.decodeToString()
}

/** A text file found inside a picked folder, with its `/`-separated path relative to that folder. */
class PickedTextFile(
    val path: String,
    val text: String,
)

class PickedFolder(
    val name: String,
    val files: List<PickedTextFile>,
)

/**
 * Returns a function that opens the platform folder picker and reads every
 * file below it whose extension is in [extensions] (hidden folders such as
 * `.obsidian` are skipped); [onPicked] receives null when the user cancels.
 * Must be called in composition.
 */
@Composable
expect fun rememberFolderPicker(
    extensions: List<String>,
    onPicked: (PickedFolder?) -> Unit,
): () -> Unit

/**
 * Returns a function that opens the platform file picker; [onPicked] receives
 * the file, or null when the user cancels. Must be called in composition
 * (Android needs an activity-result launcher).
 */
@Composable
expect fun rememberFilePicker(
    extensions: List<String>,
    onPicked: (PickedFile?) -> Unit,
): () -> Unit

/** Writes binary [bytes] (an `.apkg`) where the user chose (Download/Mnemo on Android). Returns the path, or null on cancel. */
expect suspend fun saveBinaryFile(
    suggestedName: String,
    bytes: ByteArray,
    mimeType: String = "application/octet-stream",
): String?

/** Builds a zip archive from [entries] (name → bytes), in order. */
expect fun zip(entries: List<Pair<String, ByteArray>>): ByteArray

/**
 * Writes a zip archive of [entries] to the file at [path], reading each entry only when it is
 * written, so only one is in memory at a time (a backup with every picture and sound would not
 * fit in a phone's memory as one array).
 */
expect fun zipToFile(
    path: String,
    entries: Sequence<Pair<String, ByteArray>>,
)

/**
 * Walks the zip [bytes] one entry at a time without unpacking the rest: [onEntry] gets each
 * file's name and a function that reads it (skipped entries are never decompressed). Refuses
 * archives with more than [maxEntries] files or a file over [maxEntryBytes] once unpacked.
 */
expect fun forEachZipEntry(
    bytes: ByteArray,
    maxEntries: Int = 200_000,
    maxEntryBytes: Long = 512L * 1024 * 1024,
    onEntry: (name: String, read: () -> ByteArray) -> Unit,
)

/** Copies the file at [path] where the user chose (Download/Mnemo on Android), streaming it. Returns where, or null on cancel. */
expect suspend fun saveBinaryFileFrom(
    suggestedName: String,
    path: String,
    mimeType: String = "application/octet-stream",
): String?

/** Reads a whole file. */
expect fun readFileBytes(path: String): ByteArray

/** Writes [content] somewhere the user chose (Download/Mnemo on Android). Returns the path, or null on cancel. */
expect suspend fun saveTextFile(
    suggestedName: String,
    content: String,
): String?

/**
 * Copies a backup where it survives removing the app (Download/Mnemo on Android), keeping the
 * newest [keep] files whose names start with [prefix]. Returns where it went, or null when the
 * platform has no such place (desktop data already lives outside the app).
 */
expect suspend fun saveSharedBackup(
    name: String,
    content: String,
    prefix: String,
    keep: Int,
): String?

/** Media files (images, audio) imported with decks, stored under the app data folder. */
expect object MediaFiles {
    fun dir(): String

    fun write(
        name: String,
        bytes: ByteArray,
    ): String

    fun path(name: String): String

    fun exists(name: String): Boolean

    fun read(name: String): ByteArray?
}

/** Entries of a zip archive, by name. */
expect fun unzip(bytes: ByteArray): Map<String, ByteArray>

/** Decompresses a zstd frame (used by Anki 2.1.50+ packages). */
expect fun zstdDecompress(bytes: ByteArray): ByteArray

/** Writes bytes to a temporary file and returns its path. */
expect fun writeTempFile(
    prefix: String,
    suffix: String,
    bytes: ByteArray,
): String

expect fun deleteFile(path: String)

/** Decodes an encoded image (png/jpg/gif/webp) for display. */
expect fun decodeImage(bytes: ByteArray): ImageBitmap?

/** Plays an audio file with the platform's player. */
expect fun playAudio(path: String)
