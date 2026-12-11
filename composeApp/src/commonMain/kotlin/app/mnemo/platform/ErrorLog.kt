package app.mnemo.platform

/**
 * [runCatching] for work that can be cancelled: a cancellation is passed on instead of being
 * caught as a failure, so a sync or download stopped by leaving the screen is not logged as an
 * error and its coroutine really stops (audit A5).
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

/** Writes a failure to the error log (Settings › Error log) and passes the result on unchanged. */
fun <T> Result<T>.logged(where: String): Result<T> = onFailure { ErrorLog.record(where, it) }

/**
 * Problems the app ran into, newest last, in `errors.log` in the app data folder: a crash,
 * a failed sync, a download that stopped. Settings › Error log shows it, to copy and send.
 */
object ErrorLog {
    private const val FILE = "errors.log"
    private const val MAX_CHARS = 48_000

    @kotlin.jvm.Synchronized
    fun record(
        where: String,
        error: Throwable,
    ) {
        val stack =
            error
                .stackTraceToString()
                .lines()
                .take(12)
                .joinToString("\n")
        append("$where: ${error::class.simpleName}: ${error.message}\n$stack")
    }

    @kotlin.jvm.Synchronized
    fun note(text: String) = append(text)

    @OptIn(kotlin.time.ExperimentalTime::class)
    private fun append(text: String) {
        runCatching {
            val stamp =
                kotlin.time.Clock.System
                    .now()
                    .toString()
                    .take(19)
                    .replace('T', ' ')
            val all = (read() + "[$stamp] $text\n\n")
            // Keep the end: the newest problems matter most.
            writeAppFile(FILE, if (all.length > MAX_CHARS) all.takeLast(MAX_CHARS).substringAfter("\n[", "").let { "[$it" } else all)
        }
    }

    fun read(): String = runCatching { readAppFile(FILE) }.getOrNull().orEmpty()

    /** How many problems are logged. */
    fun count(): Int = Regex("""(?m)^\[\d{4}-""").findAll(read()).count()

    fun clear() = runCatching { deleteAppFile(FILE) }
}
