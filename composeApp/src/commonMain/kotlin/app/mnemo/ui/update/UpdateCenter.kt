package app.mnemo.ui.update

import app.mnemo.platform.AppUpdate
import app.mnemo.platform.ErrorLog
import app.mnemo.platform.Prefs
import app.mnemo.platform.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The update offer and its download, outside any screen: the sheet can be hidden while the
 * download carries on, and Settings' "Check for updates" opens the same sheet.
 */
object UpdateCenter {
    sealed interface Phase {
        data object Ready : Phase

        data class Downloading(
            val done: Long,
            val total: Long,
            val startedAt: Long,
            val startedFrom: Long,
        ) : Phase

        data class Failed(
            val message: String,
            val done: Long,
            val total: Long,
        ) : Phase
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private val _offer = MutableStateFlow<AppUpdate?>(null)
    val offer: StateFlow<AppUpdate?> = _offer.asStateFlow()

    private val _phase = MutableStateFlow<Phase>(Phase.Ready)
    val phase: StateFlow<Phase> = _phase.asStateFlow()

    /** False while hidden (the download keeps going). */
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    /** Shows [update]; on launch ([manual] false) a skipped version is not offered again. */
    fun show(
        update: AppUpdate,
        manual: Boolean,
    ) {
        if (!manual && Prefs.get(Prefs.UPDATE_SKIPPED)?.toLongOrNull() == update.versionCode) return
        if (_offer.value?.versionCode != update.versionCode) _phase.value = Phase.Ready
        _offer.value = update
        _visible.value = true
    }

    fun hide() {
        _visible.value = false
    }

    /** "Later": closes, offering it again next launch. Stops a running download. */
    fun later() {
        job?.cancel()
        _visible.value = false
        _offer.value = null
        _phase.value = Phase.Ready
    }

    /** "Skip this version": never offered again on launch (the next version is). */
    fun skip() {
        _offer.value?.let { Prefs.set(Prefs.UPDATE_SKIPPED, it.versionCode.toString()) }
        later()
    }

    fun cancel() {
        job?.cancel()
        _phase.value = Phase.Ready
    }

    fun start(now: () -> Long) {
        val u = _offer.value ?: return
        if (job?.isActive == true) return
        job =
            scope.launch {
                var started: Pair<Long, Long>? = null
                _phase.value = Phase.Downloading(0, u.sizeBytes, now(), 0)
                val result =
                    Updater.install(u) { done, total ->
                        val s = started ?: (now() to done).also { started = it }
                        _phase.value = Phase.Downloading(done, total, s.first, s.second)
                    }
                val last = _phase.value as? Phase.Downloading
                result
                    .onSuccess {
                        // The system installer is up; it replaces the app when confirmed.
                        _phase.value = Phase.Ready
                        _visible.value = false
                        _offer.value = null
                    }.onFailure { e ->
                        if (e is kotlinx.coroutines.CancellationException) return@onFailure
                        ErrorLog.record("Update download", e)
                        _phase.value =
                            Phase.Failed(
                                e.message ?: "The download failed.",
                                last?.done ?: 0,
                                last?.total ?: u.sizeBytes,
                            )
                        _visible.value = true
                    }
            }
    }
}

/** "24.6 MB" (rounded, one decimal under 100 MB; decimal megabytes like the system shows). */
fun megabytes(bytes: Long): String {
    val mb = bytes / 1_000_000.0
    return if (mb >= 100) "${kotlin.math.round(mb).toLong()} MB" else "${kotlin.math.round(mb * 10).toLong() / 10.0} MB"
}
