package app.mnemo.platform

/** A newer build published on GitHub Releases. */
data class AppUpdate(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
    /** Size of the APK in bytes, to tell a complete download from a cut-off one; 0 = unknown. */
    val sizeBytes: Long = 0,
    /** What changed, in plain words: one line per change, from every release since this build. */
    val changes: List<String> = emptyList(),
    /** Release date of the newest version, `yyyy-mm-dd` (empty when unknown). */
    val publishedOn: String = "",
    /** The version running now, e.g. "v57". */
    val fromVersion: String = "",
)

/** The change lines of a release body: bullet or plain lines, without the bullet marks. */
fun releaseChanges(body: String): List<String> =
    body
        .lines()
        .map {
            it
                .trim()
                .removePrefix("- ")
                .removePrefix("* ")
                .removePrefix("• ")
                .trim()
        }.filter { it.isNotEmpty() && !it.startsWith("Mnemo 0.") }

/** Self-update from GitHub Releases (Android). Android always asks the user to confirm the install. */
expect object Updater {
    val supported: Boolean

    fun currentVersionName(): String

    /** The latest release when it is newer than this build, else null (also on network errors). */
    suspend fun check(): AppUpdate?

    /**
     * Downloads the APK (picking up a cut-off download where it stopped) and opens the system
     * installer. [onProgress] gets bytes done and total. Cancelling the coroutine stops it.
     */
    suspend fun install(
        update: AppUpdate,
        onProgress: (done: Long, total: Long) -> Unit = { _, _ -> },
    ): Result<Unit>
}

/** GitHub repository releases are published to (`scripts/release.sh`). */
const val RELEASES_REPO = "shnefix/mnemo"
