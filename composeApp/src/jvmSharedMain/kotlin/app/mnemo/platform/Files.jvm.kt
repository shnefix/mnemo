package app.mnemo.platform

import com.github.luben.zstd.Zstd
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

actual object MediaFiles {
    actual fun dir(): String = File(appDataDir(), "media").apply { mkdirs() }.absolutePath

    actual fun write(
        name: String,
        bytes: ByteArray,
    ): String {
        val f = File(dir(), safe(name))
        f.writeBytes(bytes)
        return f.absolutePath
    }

    actual fun path(name: String): String = File(dir(), safe(name)).absolutePath

    actual fun exists(name: String): Boolean = File(dir(), safe(name)).exists()

    actual fun read(name: String): ByteArray? = File(dir(), safe(name)).takeIf { it.exists() }?.readBytes()

    private fun safe(name: String): String = name.substringAfterLast('/').substringAfterLast('\\')
}

actual fun unzip(bytes: ByteArray): Map<String, ByteArray> {
    val out = LinkedHashMap<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            if (!entry.isDirectory) out[entry.name] = zip.readBytes()
            zip.closeEntry()
        }
    }
    return out
}

actual fun zstdDecompress(bytes: ByteArray): ByteArray {
    val size = Zstd.decompressedSize(bytes)
    return if (size > 0) {
        Zstd.decompress(bytes, size.toInt())
    } else {
        // Unknown frame size: stream it.
        com.github.luben.zstd
            .ZstdInputStream(ByteArrayInputStream(bytes))
            .use { it.readBytes() }
    }
}

actual fun writeTempFile(
    prefix: String,
    suffix: String,
    bytes: ByteArray,
): String {
    val f = File.createTempFile(prefix, suffix)
    f.deleteOnExit()
    f.writeBytes(bytes)
    return f.absolutePath
}

actual fun deleteFile(path: String) {
    File(path).delete()
}

actual fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    java.util.zip.ZipOutputStream(out).use { z ->
        entries.forEach { (name, bytes) ->
            z.putNextEntry(java.util.zip.ZipEntry(name))
            z.write(bytes)
            z.closeEntry()
        }
    }
    return out.toByteArray()
}

actual fun readFileBytes(path: String): ByteArray = File(path).readBytes()

actual fun zipToFile(
    path: String,
    entries: Sequence<Pair<String, ByteArray>>,
) {
    java.util.zip.ZipOutputStream(java.io.BufferedOutputStream(java.io.FileOutputStream(path))).use { z ->
        entries.forEach { (name, bytes) ->
            z.putNextEntry(java.util.zip.ZipEntry(name))
            z.write(bytes)
            z.closeEntry()
        }
    }
}

actual fun forEachZipEntry(
    bytes: ByteArray,
    maxEntries: Int,
    maxEntryBytes: Long,
    onEntry: (name: String, read: () -> ByteArray) -> Unit,
) {
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        var count = 0
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.isDirectory) continue
            check(++count <= maxEntries) { "This file holds too many files to be a Mnemo backup" }
            onEntry(entry.name) {
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = zip.read(buf)
                    if (n < 0) break
                    total += n
                    check(total <= maxEntryBytes) { "${entry.name} is too large once unpacked" }
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            zip.closeEntry()
        }
    }
}
