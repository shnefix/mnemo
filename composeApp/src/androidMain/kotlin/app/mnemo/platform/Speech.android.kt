package app.mnemo.platform

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

actual object Speech {
    private var tts: TextToSpeech? = null

    @Volatile private var ready = false

    /** The language the engine is set to; "" until the first card sets one. */
    private var currentLang: String? = ""

    /** Text asked for before the engine finished starting; spoken as soon as it is ready. */
    private var pending: Pair<String, String?>? = null

    private fun engine(): TextToSpeech {
        tts?.let { return it }
        val t =
            TextToSpeech(appContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready) pending?.let { (text, lang) -> say(text, lang) }
                pending = null
            }
        tts = t
        return t
    }

    actual val available: Boolean get() = true

    actual fun warmUp() {
        runCatching { engine() }
    }

    actual fun speak(
        text: String,
        lang: String?,
    ) {
        engine()
        if (!ready) {
            pending = text to lang
            return
        }
        say(text, lang)
    }

    /**
     * "de" alone left some engines on their default (English) voice, or a far-off regional one,
     * so each language gets its main country: German is read as de-DE.
     */
    private fun localeFor(lang: String?): Locale =
        when (lang?.lowercase()?.take(2)) {
            null, "" -> Locale.US
            "de" -> Locale.GERMANY
            "en" -> Locale.US
            "fr" -> Locale.FRANCE
            "it" -> Locale.ITALY
            "es" -> Locale.forLanguageTag("es-ES")
            "pt" -> Locale.forLanguageTag("pt-PT")
            else -> Locale.forLanguageTag(lang)
        }

    /**
     * Sets the language and then the best voice installed on the phone for it (offline, highest
     * quality, the language's main country first), so German is not read by an English voice.
     */
    private fun use(
        t: TextToSpeech,
        lang: String?,
    ) {
        val locale = localeFor(lang)
        val result = runCatching { t.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        val voices: Set<Voice> = runCatching { t.voices }.getOrNull().orEmpty()
        val best =
            voices
                .filter { v ->
                    v.locale.language == locale.language &&
                        !v.isNetworkConnectionRequired &&
                        TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()
                }.maxWithOrNull(
                    compareBy<Voice> { it.locale.country == locale.country }.thenBy { it.quality },
                )
        if (best != null) {
            runCatching { t.voice = best }
        } else if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            // No offline voice: let the engine try any (it may download it).
            voices.firstOrNull { it.locale.language == locale.language }?.let { v -> runCatching { t.voice = v } }
        }
    }

    private fun say(
        text: String,
        lang: String?,
    ) {
        val t = tts ?: return
        // Switching language is slow; only do it when it changes. A card with no language goes
        // back to English instead of keeping the previous card's (German) voice.
        if (lang != currentLang) {
            use(t, lang)
            currentLang = lang
        }
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mnemo")
    }

    actual fun stop() {
        pending = null
        tts?.takeIf { ready }?.stop()
    }
}
