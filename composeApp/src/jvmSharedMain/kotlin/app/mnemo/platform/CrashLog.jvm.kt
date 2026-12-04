package app.mnemo.platform

/** Logs uncaught exceptions to [ErrorLog], then lets them crash the app as before. */
fun installCrashLog() {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e ->
        ErrorLog.record("Crash on ${t.name}", e)
        previous?.uncaughtException(t, e)
    }
}
