package app.mnemo.platform

import java.io.File

actual fun readAppFile(name: String): String? = File(appDataDir(), name).takeIf { it.exists() }?.readText()

actual fun writeAppFile(
    name: String,
    text: String,
) {
    val f = File(appDataDir(), name)
    f.parentFile?.mkdirs()
    // Write a temporary file and swap it in, so a crash mid-write never leaves half a file
    // (a cut-off prefs.json used to reset every setting).
    val tmp = File(f.parentFile, ".${f.name}.tmp")
    tmp.writeText(text)
    try {
        java.nio.file.Files.move(
            tmp.toPath(),
            f.toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
            java.nio.file.StandardCopyOption.ATOMIC_MOVE,
        )
    } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
        java.nio.file.Files
            .move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }
}

actual fun listAppFiles(dir: String): List<String> =
    File(appDataDir(), dir)
        .listFiles()
        ?.filter { it.isFile }
        ?.map { it.name }
        ?.sorted()
        .orEmpty()

actual fun deleteAppFile(name: String) {
    File(appDataDir(), name).delete()
}

actual fun appFileSize(name: String): Long = File(appDataDir(), name).takeIf { it.exists() }?.length() ?: 0L
