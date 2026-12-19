package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.DEFAULT_GEMINI_IMAGE_ASPECT_RATIO
import app.purecipes.backend.ai.gemini.DEFAULT_GEMINI_IMAGE_SIZE
import app.purecipes.backend.ai.gemini.DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS
import app.purecipes.backend.ai.gemini.GeminiApiError
import app.purecipes.backend.ai.gemini.GeminiHttpRequest
import app.purecipes.backend.ai.gemini.GeminiHttpTransport
import app.purecipes.backend.ai.gemini.GeminiImageRequest
import app.purecipes.backend.ai.gemini.GeminiImageResponse
import app.purecipes.backend.ai.gemini.JdkGeminiHttpTransport
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64

const val DEFAULT_OPENROUTER_API_BASE_URL = "https://openrouter.ai/api/v1"
const val DEFAULT_OPENROUTER_IMAGE_MODEL = "google/gemini-2.5-flash-image"
private const val HTTP_OK_MIN = 200
private const val HTTP_OK_MAX = 299

data class OpenRouterImageConfig(
	val apiKey: String,
	val baseUrl: String = DEFAULT_OPENROUTER_API_BASE_URL,
	val imageModel: String = DEFAULT_OPENROUTER_IMAGE_MODEL,
	val imageSize: String = DEFAULT_GEMINI_IMAGE_SIZE,
	val imageAspectRatio: String = DEFAULT_GEMINI_IMAGE_ASPECT_RATIO,
	val requestTimeoutSeconds: Long = DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS,
) {

	companion object {

		fun fromEnvironment(
			env: Map<String, String> = System.getenv(),
			imageModelOverride: String? = null,
			imageSizeOverride: String? = null,
			imageAspectRatioOverride: String? = null,
		): OpenRouterImageConfig {
			val apiKey = env["OPENROUTER_API_KEY"]?.trim().orEmpty()
			val baseUrl = env["OPENROUTER_API_BASE_URL"]
				?.trim()
				?.trimEnd('/')
				?.takeIf(String::isNotBlank)
				?: DEFAULT_OPENROUTER_API_BASE_URL
			val imageModel = imageModelOverride?.trim()?.takeIf(String::isNotBlank)
				?: env["OPENROUTER_IMAGE_MODEL"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_OPENROUTER_IMAGE_MODEL
			val imageSize = imageSizeOverride?.trim()?.takeIf(String::isNotBlank)
				?: env["OPENROUTER_IMAGE_SIZE"]?.trim()?.takeIf(String::isNotBlank)
				?: env["GEMINI_IMAGE_SIZE"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_GEMINI_IMAGE_SIZE
			val imageAspectRatio = imageAspectRatioOverride?.trim()?.takeIf(String::isNotBlank)
				?: env["OPENROUTER_IMAGE_ASPECT_RATIO"]?.trim()?.takeIf(String::isNotBlank)
				?: env["GEMINI_IMAGE_ASPECT_RATIO"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_GEMINI_IMAGE_ASPECT_RATIO
			val timeoutSeconds = env["OPENROUTER_REQUEST_TIMEOUT_SECONDS"]
				?.trim()
				?.toLongOrNull()
				?.takeIf { it > 0L }
				?: DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS
			return OpenRouterImageConfig(
				apiKey = apiKey,
				baseUrl = baseUrl,
				imageModel = imageModel,
				imageSize = imageSize,
				imageAspectRatio = imageAspectRatio,
				requestTimeoutSeconds = timeoutSeconds,
			)
		}
	}
}

class OpenRouterImageClient(
	private val config: OpenRouterImageConfig,
	private val transport: GeminiHttpTransport = JdkGeminiHttpTransport(config.requestTimeoutSeconds),
) : RecipeImageClient {

	private val json = Json {
		ignoreUnknownKeys = true
	}

	override fun generateImage(request: GeminiImageRequest): Result<GeminiImageResponse, GeminiApiError> {
		if (config.apiKey.isBlank()) {
			return Err(GeminiApiError.NetworkError("OPENROUTER_API_KEY is not configured"))
		}
		val model = request.model?.takeIf(String::isNotBlank) ?: config.imageModel
		val aspectRatio = request.aspectRatio?.takeIf(String::isNotBlank) ?: config.imageAspectRatio
		val imageSize = request.imageSize?.takeIf(String::isNotBlank) ?: config.imageSize
		val payload = buildRequestPayload(
			model = model,
			prompt = request.prompt,
			aspectRatio = aspectRatio,
			imageSize = imageSize,
		)
		val httpRequest = GeminiHttpRequest(
			method = "POST",
			url = "${config.baseUrl}/chat/completions",
			headers = mapOf(
				"Authorization" to "Bearer ${config.apiKey}",
				"Content-Type" to "application/json",
				"X-Title" to "Purecipes",
			),
			body = payload.toString(),
		)
		return transport.execute(httpRequest).andThen { response ->
			if (response.statusCode !in HTTP_OK_MIN..HTTP_OK_MAX) {
				Err(GeminiApiError.HttpError(response.statusCode, response.body))
			} else {
				parseImageResponse(response.body, model)
			}
		}
	}

	private fun buildRequestPayload(
		model: String,
		prompt: String,
		aspectRatio: String,
		imageSize: String,
	): JsonObject = buildJsonObject {
		put("model", JsonPrimitive(model))
		put(
			"messages",
			buildJsonArray {
				add(
					buildJsonObject {
						put("role", JsonPrimitive("user"))
						put("content", JsonPrimitive(prompt))
					},
				)
			},
		)
		put(
			"modalities",
			buildJsonArray {
				add(JsonPrimitive("image"))
				add(JsonPrimitive("text"))
			},
		)
		put(
			"image_config",
			buildJsonObject {
				put("aspect_ratio", JsonPrimitive(aspectRatio))
				put("image_size", JsonPrimitive(imageSize))
			},
		)
	}

	private fun parseImageResponse(
		responseBody: String,
		fallbackModel: String,
	): Result<GeminiImageResponse, GeminiApiError> = runCatching {
		val root = json.parseToJsonElement(responseBody).jsonObject
		val resolvedModel = root["model"]?.jsonPrimitive?.content?.takeIf(String::isNotBlank) ?: fallbackModel
		val message = root["choices"]
			?.jsonArray
			?.firstOrNull()
			?.jsonObject
			?.get("message")
			?.jsonObject
			?: error("Missing choices[0].message in OpenRouter response")
		val dataUrl = extractImageDataUrl(message)
			?: error("No image data URL returned in OpenRouter response")
		decodeDataUrl(dataUrl, resolvedModel)
	}.mapError { throwable ->
		GeminiApiError.InvalidResponse("Failed to parse OpenRouter image response: ${throwable.message}")
	}

	private fun extractImageDataUrl(message: JsonObject): String? {
		val fromImages = (message["images"] as? JsonArray)
			?.firstOrNull()
			?.jsonObject
			?.get("image_url")
			?.jsonObject
			?.get("url")
			?.jsonPrimitive
			?.content
			?.takeIf(String::isNotBlank)
		return fromImages ?: (message["content"] as? JsonArray)?.firstNotNullOfOrNull { part ->
			part.jsonObject["image_url"]
				?.jsonObject
				?.get("url")
				?.jsonPrimitive
				?.content
				?.takeIf(String::isNotBlank)
		}
	}

	private fun decodeDataUrl(dataUrl: String, model: String): GeminiImageResponse {
		require(dataUrl.startsWith("data:")) { "Expected base64 data URL from OpenRouter" }
		val commaIndex = dataUrl.indexOf(',')
		require(commaIndex > 0) { "Malformed data URL from OpenRouter" }
		val header = dataUrl.substring(startIndex = 5, endIndex = commaIndex)
		val mimeType = header.substringBefore(';').ifBlank { "image/png" }
		val encoded = dataUrl.substring(commaIndex + 1)
		val bytes = Base64.getDecoder().decode(encoded)
		return GeminiImageResponse(
			bytes = bytes,
			mimeType = mimeType,
			model = model,
		)
	}
}
