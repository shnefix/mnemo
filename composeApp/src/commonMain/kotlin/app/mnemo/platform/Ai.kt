package app.mnemo.platform

/** A card Claude suggested from a photo. */
data class SuggestedCard(
    val front: String,
    val back: String,
)

/** Calls to Claude, made with the API key the user saved in Settings › AI. */
object Ai {
    private const val KEY = "ai.anthropicKey"

    val apiKey: String? get() = Prefs.get(KEY)?.trim()?.takeIf { it.isNotEmpty() }

    val configured: Boolean get() = apiKey != null

    fun saveKey(key: String) = Prefs.set(KEY, key.trim())

    /**
     * Reads a photo of notes or a textbook page and suggests flashcards from what is on it.
     * [jpeg] should already be scaled down ([shrinkPhoto]). [hint] is optional extra guidance
     * ("German vocabulary", "only the definitions"). Throws with a readable message on failure.
     */
    suspend fun cardsFromPhoto(
        jpeg: ByteArray,
        hint: String,
    ): List<SuggestedCard> {
        val key = apiKey ?: error("Add your Anthropic API key in Settings › AI first.")
        return claudeCardsFromPhoto(key, jpeg, hint)
    }
}

/** Platform call to the Claude API (JVM: the Anthropic Java SDK). */
expect suspend fun claudeCardsFromPhoto(
    apiKey: String,
    jpeg: ByteArray,
    hint: String,
): List<SuggestedCard>

/** Scales a photo so its long side is at most [maxSide] px and re-encodes it as JPEG. */
expect fun shrinkPhoto(
    bytes: ByteArray,
    maxSide: Int = 1568,
): ByteArray

/** Opens the camera or the photo gallery; both hand back the picture's bytes (null on cancel). */
class PhotoPicker(
    val takePhoto: (() -> Unit)?,
    val choosePhoto: () -> Unit,
)

/** [PhotoPicker.takePhoto] is null where there is no camera to open (desktop). Call in composition. */
@androidx.compose.runtime.Composable
expect fun rememberPhotoPicker(onPicked: (ByteArray?) -> Unit): PhotoPicker
