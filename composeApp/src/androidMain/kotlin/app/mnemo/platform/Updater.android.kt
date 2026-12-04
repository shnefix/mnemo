package app.mnemo.platform

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

actual object Updater {
    /**
     * Only the real app (`app.mnemo`) updates itself. The on-device test build (`app.mnemo.debug`)
     * must not offer the release APK, which would install over the user's real copy.
     */
    actual val supported: Boolean get() = appContext.packageName == RELEASE_PACKAGE

    private const val RELEASE_PACKAGE = "app.mnemo"

    private fun info() = appContext.packageManager.getPackageInfo(appContext.packageName, 0)

    private fun currentCode(): Long =
        if (Build.VERSION.SDK_INT >= 28) {
            info().longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info().versionCode.toLong()
        }

    actual fun currentVersionName(): String = info().versionName ?: "?"

    actual suspend fun check(): AppUpdate? =
        withContext(Dispatchers.IO) {
            runCatching {
                // Several releases at once, so skipping a few versions still shows everything new.
                val conn = URL("https://api.github.com/repos/$RELEASES_REPO/releases?per_page=30").openConnection() as HttpURLConnection
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.connectTimeout = 8_000
                conn.readTimeout = 8_000
                val body = conn.inputStream.use { it.readBytes().decodeToString() }
                val current = currentCode()
                // Tags are "v<versionCode>" (scripts/release.sh).
                val newer =
                    Json
                        .parseToJsonElement(body)
                        .jsonArray
                        .map { it.jsonObject }
                        .filter { it["draft"]?.jsonPrimitive?.content != "true" && it["prerelease"]?.jsonPrimitive?.content != "true" }
                        .mapNotNull { r ->
                            r["tag_name"]
                                ?.jsonPrimitive
                                ?.content
                                ?.removePrefix("v")
                                ?.toLongOrNull()
                                ?.let { it to r }
                        }.filter { it.first > current }
                        .sortedByDescending { it.first }
                val (code, root) = newer.firstOrNull() ?: return@runCatching null
                val apk =
                    root["assets"]!!.jsonArray.map { it.jsonObject }.first {
                        it["name"]!!.jsonPrimitive.content.endsWith(".apk")
                    }
                AppUpdate(
                    versionCode = code,
                    versionName = "v$code",
                    apkUrl = apk["browser_download_url"]!!.jsonPrimitive.content,
                    notes = root["body"]?.jsonPrimitive?.content.orEmpty(),
                    sizeBytes = apk["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0,
                    changes =
                        newer
                            .flatMap { (_, r) -> releaseChanges(r["body"]?.jsonPrimitive?.content.orEmpty()) }
                            .distinct(),
                    publishedOn =
                        root["published_at"]
                            ?.jsonPrimitive
                            ?.content
                            ?.take(10)
                            .orEmpty(),
                    fromVersion = "v$current",
                )
            }.getOrNull()
        }

    actual suspend fun install(
        update: AppUpdate,
        onProgress: (done: Long, total: Long) -> Unit,
    ): Result<Unit> =
        runCatching {
            val ctx = appContext
            if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                // One-time: let Mnemo install updates ("Install unknown apps").
                ctx.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                error("Allow Mnemo to install apps, then tap Try again")
            }
            val file =
                withContext(Dispatchers.IO) {
                    val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
                    val f = File(dir, "mnemo-${update.versionCode}.apk")
                    // Older downloads go; this version's partial file stays so it can resume.
                    dir.listFiles()?.filter { it != f }?.forEach { it.delete() }
                    if (update.sizeBytes > 0 && f.length() > update.sizeBytes) f.delete()
                    if (update.sizeBytes == 0L || f.length() < update.sizeBytes) download(update, f, onProgress)
                    onProgress(f.length(), maxOf(update.sizeBytes, f.length()))
                    // Android only says "problem parsing the package" for a cut-off or wrong file,
                    // so check it here and say what actually went wrong.
                    if (update.sizeBytes > 0 && f.length() != update.sizeBytes) {
                        error("The download stopped early. Check your connection and try again.")
                    }
                    val pkg = ctx.packageManager.getPackageArchiveInfo(f.path, 0)
                    if (pkg == null || pkg.packageName != ctx.packageName) {
                        f.delete()
                        error(
                            "The downloaded file is not a Mnemo update. A network filter may be blocking GitHub downloads: try another network.",
                        )
                    }
                    f
                }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", file)
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }

    /** Appends the rest of the APK to [f], asking only for the bytes it does not have yet. */
    private suspend fun download(
        update: AppUpdate,
        f: File,
        onProgress: (Long, Long) -> Unit,
    ) {
        val have = f.length()
        val conn = URL(update.apkUrl).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        if (have > 0) conn.setRequestProperty("Range", "bytes=$have-")
        val code = conn.responseCode
        check(code == 200 || code == 206) { "GitHub answered $code instead of the update. Try again later." }
        // 200 means the server sent the whole file again: start over.
        val append = code == 206
        var done = if (append) have else 0L
        val total = if (update.sizeBytes > 0) update.sizeBytes else done + conn.contentLengthLong.coerceAtLeast(0)
        val ctx = kotlin.coroutines.coroutineContext
        conn.inputStream.use { input ->
            java.io.FileOutputStream(f, append).use { out ->
                val buf = ByteArray(64 * 1024)
                var lastReport = 0L
                while (true) {
                    ctx.ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    if (done - lastReport >= 128 * 1024) {
                        lastReport = done
                        onProgress(done, total)
                    }
                }
            }
        }
    }
}
