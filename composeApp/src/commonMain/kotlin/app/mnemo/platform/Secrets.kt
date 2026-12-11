package app.mnemo.platform

/**
 * Encryption for small secrets kept on disk (the AI key). On Android the text is sealed with an
 * AES key held by the Android Keystore, which never leaves the device; on desktop there is no
 * such store without extra libraries, so the text is kept as is in an owner-only file.
 */
expect object Secrets {
    /** True when [seal] really encrypts. */
    val encrypts: Boolean

    /** Text safe to write to disk. */
    fun seal(plain: String): String

    /** The original text, or null when it cannot be opened (another device's key, damage). */
    fun open(stored: String): String?
}

/** Prefix of sealed text, so plain text from before sealing is still recognised. */
const val SEALED_PREFIX = "sealed1:"
