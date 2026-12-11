package app.mnemo.platform

actual object Secrets {
    actual val encrypts: Boolean = false

    actual fun seal(plain: String): String = plain

    actual fun open(stored: String): String? = if (stored.startsWith(SEALED_PREFIX)) null else stored
}
