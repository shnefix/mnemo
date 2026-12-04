package app.mnemo.data.io

import app.mnemo.di.AppGraph
import app.mnemo.platform.MediaFiles
import app.mnemo.platform.listAppFiles
import app.mnemo.platform.unzip
import app.mnemo.platform.zip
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

    suspend fun export(graph: AppGraph): ByteArray {
        val json = JsonBackup.export(graph)
        return withContext(Dispatchers.IO) {
            val media =
                listAppFiles("media").mapNotNull { name ->
                    MediaFiles.read(name)?.let { "$MEDIA_PREFIX$name" to it }
                }
            zip(listOf(JSON_ENTRY to json.encodeToByteArray()) + media)
        }
    }

    /** Restores a `.zip` made by [export] or a bare JSON backup. Returns the notes brought back. */
    suspend fun restore(
        graph: AppGraph,
        bytes: ByteArray,
    ): Int {
        val isZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) return JsonBackup.restoreDeleted(graph, bytes.decodeToString())
        val entries = withContext(Dispatchers.IO) { unzip(bytes) }
        val json = entries[JSON_ENTRY] ?: error("This zip is not a Mnemo backup")
        withContext(Dispatchers.IO) {
            entries.forEach { (name, data) ->
                if (!name.startsWith(MEDIA_PREFIX)) return@forEach
                val file = name.removePrefix(MEDIA_PREFIX)
                // Media files are named by content, so one already here is the same file.
                if (file.isNotEmpty() && !file.contains('/') && !MediaFiles.exists(file)) MediaFiles.write(file, data)
            }
        }
        return JsonBackup.restoreDeleted(graph, json.decodeToString())
    }
}
