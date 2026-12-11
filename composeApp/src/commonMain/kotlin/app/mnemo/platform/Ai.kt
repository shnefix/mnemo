package app.mnemo.platform

/** A card the AI suggested (from a photo, or by answering a question). */
data class SuggestedCard(
    val front: String,
    val back: String,
)

/** Which service the saved key belongs to, told apart by its prefix. */
enum class AiProvider(
    val label: String,
) {
    Claude("Claude (Anthropic)"),
    Gemini("Gemini (Google)"),
    ;

    companion object {
        fun of(key: String): AiProvider = if (key.startsWith("AIza")) Gemini else Claude
    }
}

/** AI calls, made with the API key the user saved in Settings › AI (Anthropic or Google Gemini). */
object Ai {
    /** Where keys used to live: prefs.json, which Android backs up to Google Drive. */
    private const val LEGACY_PREF = "ai.anthropicKey"

    /**
     * The key's own file, readable by this user only and left out of Android's cloud backup and
     * device transfer (`res/xml/backup_rules.xml`, `data_extraction_rules.xml`). On Android the
     * text in it is encrypted with a Keystore key ([Secrets]).
     */
    const val KEY_FILE = "ai-key.txt"

    private var cached: String? = null
    private var loaded = false

    val apiKey: String?
        @kotlin.jvm.Synchronized get() {
            if (!loaded) {
                cached = fromFile()
                    ?: Prefs
                        .get(LEGACY_PREF)
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.also { moveOutOfPrefs(it) }
                loaded = true
            }
            return cached
        }

    val configured: Boolean get() = apiKey != null

    val provider: AiProvider? get() = apiKey?.let { AiProvider.of(it) }

    @kotlin.jvm.Synchronized
    fun saveKey(key: String) {
        val k = key.trim()
        if (k.isEmpty()) deleteAppFile(KEY_FILE) else writePrivateAppFile(KEY_FILE, Secrets.seal(k))
        if (Prefs.get(LEGACY_PREF) != null) Prefs.set(LEGACY_PREF, "")
        cached = k.takeIf { it.isNotEmpty() }
        loaded = true
    }

    /** Tests: read the key from disk again on next use. */
    @kotlin.jvm.Synchronized
    internal fun forgetCachedKey() {
        loaded = false
        cached = null
    }

    /** The key from [KEY_FILE]; a plain one saved before encryption gets encrypted on the way. */
    private fun fromFile(): String? {
        val stored = runCatching { readAppFile(KEY_FILE) }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val key = Secrets.open(stored)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (Secrets.encrypts && !stored.startsWith(SEALED_PREFIX)) runCatching { writePrivateAppFile(KEY_FILE, Secrets.seal(key)) }
        return key
    }

    private fun moveOutOfPrefs(key: String) {
        runCatching {
            writePrivateAppFile(KEY_FILE, Secrets.seal(key))
            Prefs.set(LEGACY_PREF, "")
        }
    }

    private fun key(): String = apiKey ?: error("Add your API key in Settings › AI first.")

    /**
     * Reads a photo of notes or a textbook page and suggests flashcards from what is on it.
     * [jpeg] should already be scaled down ([shrinkPhoto]). [hint] is optional extra guidance
     * ("German vocabulary", "only the definitions"). Throws with a readable message on failure.
     */
    suspend fun cardsFromPhoto(
        jpeg: ByteArray,
        hint: String,
    ): List<SuggestedCard> {
        val k = key()
        val ask = "Make flashcards from this photo." + if (hint.isNotBlank()) " Guidance from the learner: ${hint.trim()}" else ""
        return aiCards(k, AiProvider.of(k), PHOTO_INSTRUCTIONS, ask, jpeg)
    }

    /**
     * Turns the learner's [questions] into finished cards: each question is tidied into a clear
     * front and answered on the back, in the same order. [deck] gives the subject as context.
     */
    suspend fun answerQuestions(
        questions: List<String>,
        deck: String,
        examples: List<SuggestedCard> = emptyList(),
    ): List<SuggestedCard> {
        val k = key()
        val ask =
            buildString {
                append("Deck: ").append(deck)
                if ("::" in deck) append("  (nested deck: parent::child, so the last part is the most specific topic)")
                append('\n')
                if (examples.isNotEmpty()) {
                    append("\nCards already in this deck. Match their style, length and language:\n")
                    examples.forEach {
                        append(
                            "- Front: ",
                        ).append(it.front.take(300)).append("\n  Back: ").append(it.back.take(400)).append('\n')
                    }
                }
                append("\nQuestions (").append(questions.size).append("), one card each, same order:\n")
                questions.forEachIndexed { i, q -> append(i + 1).append(". ").append(q.trim()).append('\n') }
            }
        return aiCards(k, AiProvider.of(k), ANSWER_INSTRUCTIONS, ask, null)
    }

    private const val PHOTO_INSTRUCTIONS =
        "You turn a photo of study material (notes, a textbook page, a slide, a vocabulary list) into flashcards. " +
            "Make one card per fact, word or idea worth remembering, using only what is in the photo. " +
            "Keep the front a short question or term and the back a short answer; keep the photo's language. " +
            "Skip page numbers, headings with no content and anything you can't read. " +
            "If the photo has nothing to learn from, return an empty list."

    private const val ANSWER_INSTRUCTIONS =
        "You write flashcards for Mnemo, a spaced-repetition app (like Anki, scheduled with FSRS). " +
            "How a card works: the learner sees the Front, tries to recall the answer from memory, taps to reveal the Back, " +
            "then grades themselves Again, Hard, Good or Easy. Cards that are easy to grade honestly are remembered best, " +
            "so the Back must be something the learner can check at a glance.\n\n" +
            "Each question becomes one Basic note with two fields, Front and Back. Both are rendered as Markdown " +
            "(**bold**, *italic*, `code`, bullet lists with \"- \", line breaks). No headings, no tables, no images, no HTML, " +
            "no {{c1::cloze}} syntax.\n\n" +
            "Rules:\n" +
            "1. Exactly one card per question, in the same order. Never merge, split, skip or add questions.\n" +
            "2. Front: the learner's question, tidied: fix spelling and grammar, expand a bare term into a clear question " +
            "(\"osmosis\" becomes \"What is osmosis?\"), keep the meaning. It must make sense on its own, weeks later, " +
            "with no other context.\n" +
            "3. Back: the correct answer, as short as it can be while still complete: a word, a phrase or one to two " +
            "sentences. Use a short bullet list only when the answer really is a list (steps, parts, examples). " +
            "Bold the key term or number. Don't repeat the question, don't add \"Answer:\" or filler, no extra trivia.\n" +
            "4. One idea per card (minimum information principle). If the answer is a long list, give the main items only.\n" +
            "5. Write in the language of the question. If the deck's existing cards use another language on one side " +
            "(vocabulary decks), follow that pattern.\n" +
            "6. Use the deck name as the subject: \"What is a cell?\" in a Biology deck is about biology. " +
            "Match the level and style of the deck's existing cards when examples are given.\n" +
            "7. Be accurate. For formulas use plain text or `code` (for example `E = mc^2`). If a question is unclear, " +
            "answer its most likely meaning for this subject; if it has no single correct answer, give the standard one."
}

/**
 * Platform call to the AI service: [system] instructions, the user's [prompt] and an optional
 * JPEG; the reply must be {"cards": [{"front", "back"}]}. JVM: Anthropic SDK or Gemini REST.
 */
expect suspend fun aiCards(
    apiKey: String,
    provider: AiProvider,
    system: String,
    prompt: String,
    jpeg: ByteArray?,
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
