package app.mnemo.platform

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.ImageBlockParam
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.TextBlockParam
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

private const val MODEL = "claude-opus-5-5"

/** The JSON the reply must follow: {"cards": [{"front": "...", "back": "..."}]}. */
private fun cardsSchema(): JsonOutputFormat.Schema {
    val card =
        mapOf(
            "type" to "object",
            "properties" to mapOf("front" to mapOf("type" to "string"), "back" to mapOf("type" to "string")),
            "required" to listOf("front", "back"),
            "additionalProperties" to false,
        )
    return JsonOutputFormat.Schema
        .builder()
        .putAdditionalProperty("type", JsonValue.from("object"))
        .putAdditionalProperty("properties", JsonValue.from(mapOf("cards" to mapOf("type" to "array", "items" to card))))
        .putAdditionalProperty("required", JsonValue.from(listOf("cards")))
        .putAdditionalProperty("additionalProperties", JsonValue.from(false))
        .build()
}

actual suspend fun aiCards(
    apiKey: String,
    provider: AiProvider,
    system: String,
    prompt: String,
    jpeg: ByteArray?,
): List<SuggestedCard> =
    when (provider) {
        AiProvider.Claude -> claudeCards(apiKey, system, prompt, jpeg)
        AiProvider.Gemini -> geminiCards(apiKey, system, prompt, jpeg)
    }

private suspend fun claudeCards(
    apiKey: String,
    system: String,
    prompt: String,
    jpeg: ByteArray?,
): List<SuggestedCard> =
    withContext(Dispatchers.IO) {
        val client =
            AnthropicOkHttpClient
                .builder()
                .apiKey(apiKey)
                .build()
        try {
            val image =
                jpeg?.let { bytes ->
                    ImageBlockParam
                        .builder()
                        .source(
                            Base64ImageSource
                                .builder()
                                .data(Base64.getEncoder().encodeToString(bytes))
                                .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG)
                                .build(),
                        ).build()
                }
            val params =
                MessageCreateParams
                    .builder()
                    .model(MODEL)
                    .maxTokens(16000L)
                    .system(system)
                    .outputConfig(
                        OutputConfig
                            .builder()
                            .effort(OutputConfig.Effort.LOW)
                            .format(JsonOutputFormat.builder().schema(cardsSchema()).build())
                            .build(),
                    ).addUserMessageOfContentBlockParams(
                        listOfNotNull(
                            image?.let { ContentBlockParam.ofImage(it) },
                            ContentBlockParam.ofText(TextBlockParam.builder().text(prompt).build()),
                        ),
                    ).build()
            // Async + await: leaving the screen cancels the coroutine, which cancels the HTTP call.
            val response =
                client
                    .async()
                    .messages()
                    .create(params)
                    .await()
            val stop = response.stopReason().orElse(null)
            if (stop == StopReason.REFUSAL) error("Claude declined this request. Try different wording or another photo.")
            if (stop == StopReason.MAX_TOKENS) error("Too much to do at once. Try fewer questions or a smaller part of the page.")
            val text =
                response
                    .content()
                    .mapNotNull { it.text().orElse(null)?.text() }
                    .joinToString("")
            parseCards(text)
        } catch (e: UnauthorizedException) {
            throw IllegalStateException("Your Anthropic API key was not accepted. Check it in Settings › AI.", e)
        } catch (e: PermissionDeniedException) {
            throw IllegalStateException("This API key isn't allowed to use Claude. Check it in Settings › AI.", e)
        } catch (e: RateLimitException) {
            throw IllegalStateException("Too many requests right now. Wait a minute and try again.", e)
        } catch (e: com.anthropic.errors.AnthropicIoException) {
            throw IllegalStateException("No connection to Claude. Check your internet and try again.", e)
        } catch (e: AnthropicServiceException) {
            throw IllegalStateException("Claude couldn't make the cards (error ${e.statusCode()}). Try again.", e)
        } finally {
            client.close()
        }
    }

/** Reads {"cards": [{"front", "back"}]}, dropping cards with an empty side. */
private fun parseCards(text: String): List<SuggestedCard> =
    try {
        parseCardsOrThrow(text)
    } catch (e: IllegalArgumentException) {
        // SerializationException and the json* accessors' errors are both IllegalArgumentException.
        throw IllegalStateException("The AI sent back something that wasn't a list of cards. Try again.", e)
    }

private fun parseCardsOrThrow(text: String): List<SuggestedCard> =
    Json
        .parseToJsonElement(text)
        .jsonObject["cards"]
        ?.jsonArray
        .orEmpty()
        .mapNotNull { e ->
            val o = e.jsonObject
            val front =
                o["front"]
                    ?.jsonPrimitive
                    ?.content
                    ?.trim()
                    .orEmpty()
            val back =
                o["back"]
                    ?.jsonPrimitive
                    ?.content
                    ?.trim()
                    .orEmpty()
            if (front.isEmpty() || back.isEmpty()) null else SuggestedCard(front, back)
        }

private const val GEMINI_MODEL = "gemini-flash-latest"

/** Gemini's REST API with a JSON response schema; plain HttpURLConnection so it runs on Android and desktop. */
private suspend fun geminiCards(
    apiKey: String,
    system: String,
    prompt: String,
    jpeg: ByteArray?,
): List<SuggestedCard> =
    withContext(Dispatchers.IO) {
        val card =
            buildJsonObject {
                put("type", "OBJECT")
                putJsonObject("properties") {
                    putJsonObject("front") { put("type", "STRING") }
                    putJsonObject("back") { put("type", "STRING") }
                }
                putJsonArray("required") {
                    add("front")
                    add("back")
                }
            }
        val body =
            buildJsonObject {
                putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", system) } } }
                putJsonArray("contents") {
                    addJsonObject {
                        put("role", "user")
                        putJsonArray("parts") {
                            if (jpeg != null) {
                                addJsonObject {
                                    putJsonObject("inlineData") {
                                        put("mimeType", "image/jpeg")
                                        put("data", Base64.getEncoder().encodeToString(jpeg))
                                    }
                                }
                            }
                            addJsonObject { put("text", prompt) }
                        }
                    }
                }
                putJsonObject("generationConfig") {
                    put("responseMimeType", "application/json")
                    putJsonObject("responseSchema") {
                        put("type", "OBJECT")
                        putJsonObject("properties") {
                            putJsonObject("cards") {
                                put("type", "ARRAY")
                                put("items", card)
                            }
                        }
                        putJsonArray("required") { add("cards") }
                    }
                }
            }
        val conn =
            try {
                (
                    URL(
                        "https://generativelanguage.googleapis.com/v1beta/models/$GEMINI_MODEL:generateContent",
                    ).openConnection() as HttpURLConnection
                ).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 20_000
                    readTimeout = 120_000
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("x-goog-api-key", apiKey)
                    outputStream.use { it.write(body.toString().toByteArray()) }
                }
            } catch (e: java.io.IOException) {
                throw IllegalStateException("No connection to Gemini. Check your internet and try again.", e)
            }
        try {
            val code =
                try {
                    conn.responseCode
                } catch (e: java.io.IOException) {
                    throw IllegalStateException("No connection to Gemini. Check your internet and try again.", e)
                }
            if (code !in 200..299) {
                when (code) {
                    400, 401, 403 -> {
                        val msg =
                            conn.errorStream
                                ?.bufferedReader()
                                ?.use { it.readText() }
                                .orEmpty()
                        if (code == 400 && !msg.contains("API_KEY", ignoreCase = true) && !msg.contains("API key", ignoreCase = true)) {
                            error("Gemini couldn't make the cards (error 400). Try again.")
                        }
                        error("Your Gemini API key was not accepted. Check it in Settings › AI.")
                    }
                    429 -> error("Too many requests right now (or the free quota is used up). Wait a minute and try again.")
                    else -> error("Gemini couldn't make the cards (error $code). Try again.")
                }
            }
            val reply = Json.parseToJsonElement(conn.inputStream.bufferedReader().use { it.readText() }).jsonObject
            val candidate = reply["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            val finish = candidate?.get("finishReason")?.jsonPrimitive?.content
            if (candidate == null || finish == "SAFETY" || finish == "PROHIBITED_CONTENT") {
                error("Gemini declined this request. Try different wording or another photo.")
            }
            if (finish == "MAX_TOKENS") error("Too much to do at once. Try fewer questions or a smaller part of the page.")
            val text =
                candidate["content"]
                    ?.jsonObject
                    ?.get("parts")
                    ?.jsonArray
                    .orEmpty()
                    .mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.content }
                    .joinToString("")
            parseCards(text)
        } finally {
            conn.disconnect()
        }
    }
