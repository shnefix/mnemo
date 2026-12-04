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
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64

private const val MODEL = "claude-opus-5-5"

private const val INSTRUCTIONS =
    "You turn a photo of study material (notes, a textbook page, a slide, a vocabulary list) into flashcards. " +
        "Make one card per fact, word or idea worth remembering, using only what is in the photo. " +
        "Keep the front a short question or term and the back a short answer; keep the photo's language. " +
        "Skip page numbers, headings with no content and anything you can't read. " +
        "If the photo has nothing to learn from, return an empty list."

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

actual suspend fun claudeCardsFromPhoto(
    apiKey: String,
    jpeg: ByteArray,
    hint: String,
): List<SuggestedCard> =
    withContext(Dispatchers.IO) {
        val client =
            AnthropicOkHttpClient
                .builder()
                .apiKey(apiKey)
                .build()
        try {
            val image =
                ImageBlockParam
                    .builder()
                    .source(
                        Base64ImageSource
                            .builder()
                            .data(Base64.getEncoder().encodeToString(jpeg))
                            .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG)
                            .build(),
                    ).build()
            val ask =
                "Make flashcards from this photo." +
                    if (hint.isNotBlank()) " Guidance from the learner: ${hint.trim()}" else ""
            val params =
                MessageCreateParams
                    .builder()
                    .model(MODEL)
                    .maxTokens(16000L)
                    .system(INSTRUCTIONS)
                    .outputConfig(
                        OutputConfig
                            .builder()
                            .effort(OutputConfig.Effort.LOW)
                            .format(JsonOutputFormat.builder().schema(cardsSchema()).build())
                            .build(),
                    ).addUserMessageOfContentBlockParams(
                        listOf(
                            ContentBlockParam.ofImage(image),
                            ContentBlockParam.ofText(TextBlockParam.builder().text(ask).build()),
                        ),
                    ).build()
            val response = client.messages().create(params)
            val stop = response.stopReason().orElse(null)
            if (stop == StopReason.REFUSAL) error("Claude declined to read this photo. Try another one.")
            if (stop == StopReason.MAX_TOKENS) error("The photo has too much on it. Try a smaller part of the page.")
            val text =
                response
                    .content()
                    .mapNotNull { it.text().orElse(null)?.text() }
                    .joinToString("")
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
        } catch (e: UnauthorizedException) {
            throw IllegalStateException("Your Anthropic API key was not accepted. Check it in Settings › AI.", e)
        } catch (e: PermissionDeniedException) {
            throw IllegalStateException("This API key isn't allowed to use Claude. Check it in Settings › AI.", e)
        } catch (e: RateLimitException) {
            throw IllegalStateException("Too many requests right now. Wait a minute and try again.", e)
        } catch (e: com.anthropic.errors.AnthropicIoException) {
            throw IllegalStateException("No connection to Claude. Check your internet and try again.", e)
        } catch (e: AnthropicServiceException) {
            throw IllegalStateException("Claude couldn't read the photo (error ${e.statusCode()}). Try again.", e)
        } finally {
            client.close()
        }
    }
