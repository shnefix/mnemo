package app.mnemo.data.io

import app.mnemo.di.AppGraph
import app.mnemo.platform.MediaFiles
import app.mnemo.platform.deleteFile
import app.mnemo.platform.forEachZipEntry
import app.mnemo.platform.listAppFiles
import app.mnemo.platform.writeTempFile
import app.mnemo.platform.zipToFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The "Backup file": one `.zip` with the JSON backup ([JsonBackup]) and every picture and sound
 * in the media folder, so restoring an imported deck brings its images and audio back too.
 * A plain `.json` backup (older files, the daily automatic copies) still restores.
 */
object FullBackup {
    const val JSON_ENTRY = "mnemo-backup.json"
    private const val MEDIA_PREFIX = "media/"

    /**
     * Writes the backup zip to a temporary file and returns its path (delete it once copied).
     * Media files are read one at a time as they are written, so a collection with hundreds of
     * megabytes of pictures and sound never has to fit in memory at once (audit N9).
     */
    suspend fun exportToFile(graph: AppGraph): String {
        val json = JsonBackup.export(graph)
        return withContext(Dispatchers.IO) {
            val path = writeTempFile("mnemo-backup-", ".zip", ByteArray(0))
            val media =
                listAppFiles("media").asSequence().mapNotNull { name ->
                    MediaFiles.read(name)?.let { "$MEDIA_PREFIX$name" to it }
                }
            runCatching { zipToFile(path, sequenceOf(JSON_ENTRY to json.encodeToByteArray()) + media) }
                .onFailure { deleteFile(path) }
                .getOrThrow()
            path
        }
    }

    /** Restores a `.zip` made by [export] or a bare JSON backup. Returns the notes brought back. */
    suspend fun restore(
        graph: AppGraph,
        bytes: ByteArray,
    ): Int {
        val isZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) return JsonBackup.restoreDeleted(graph, bytes.decodeToString())
        // One entry at a time: pictures go straight to the media folder, only the JSON is kept.
        var json: ByteArray? = null
        withContext(Dispatchers.IO) {
            forEachZipEntry(bytes) { name, read ->
                if (name == JSON_ENTRY) {
                    json = read()
                    return@forEachZipEntry
                }
                if (!name.startsWith(MEDIA_PREFIX)) return@forEachZipEntry
                val file = name.removePrefix(MEDIA_PREFIX)
                // Media files are named by content, so one already here is the same file.
                if (file.isNotEmpty() && !file.contains('/') && !MediaFiles.exists(file)) MediaFiles.write(file, read())
            }
        }
        val text = json ?: error("This zip is not a Mnemo backup")
        return JsonBackup.restoreDeleted(graph, text.decodeToString())
    }
}
