package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS
import app.purecipes.backend.ai.gemini.GeminiApiError
import app.purecipes.backend.ai.gemini.GeminiHttpRequest
import app.purecipes.backend.ai.gemini.GeminiHttpTransport
import app.purecipes.backend.ai.gemini.GeminiImageRequest
import app.purecipes.backend.ai.gemini.GeminiImageResponse
import app.purecipes.backend.ai.gemini.JdkGeminiHttpTransport
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.get
import com.github.michaelbull.result.getError
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

const val DEFAULT_GAMMA_API_BASE_URL = "https://public-api.gamma.app/v1.0"
const val DEFAULT_GAMMA_SIZE_PRESET = "slide"
const val DEFAULT_GAMMA_IMAGE_TYPE = "photo"
private const val DEFAULT_POLL_INTERVAL_MS = 2_000L
private const val DEFAULT_MAX_POLLS = 45
private const val HTTP_OK_MIN = 200
private const val HTTP_OK_MAX = 299

data class GammaImageConfig(
	val apiKey: String,
	val baseUrl: String = DEFAULT_GAMMA_API_BASE_URL,
	val sizePreset: String = DEFAULT_GAMMA_SIZE_PRESET,
	val imageType: String = DEFAULT_GAMMA_IMAGE_TYPE,
	val modelLabel: String = "gamma-photo",
	val pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
	val maxPolls: Int = DEFAULT_MAX_POLLS,
	val requestTimeoutSeconds: Long = DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS,
) {

	companion object {

		fun fromEnvironment(
			env: Map<String, String> = System.getenv(),
			imageModelOverride: String? = null,
			sizePresetOverride: String? = null,
		): GammaImageConfig {
			val apiKey = env["GAMMA_API_KEY"]?.trim().orEmpty()
			val baseUrl = env["GAMMA_API_BASE_URL"]
				?.trim()
				?.trimEnd('/')
				?.takeIf(String::isNotBlank)
				?: DEFAULT_GAMMA_API_BASE_URL
			val sizePreset = sizePresetOverride?.trim()?.takeIf(String::isNotBlank)
				?: env["GAMMA_IMAGE_SIZE_PRESET"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_GAMMA_SIZE_PRESET
			val imageType = env["GAMMA_IMAGE_TYPE"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_GAMMA_IMAGE_TYPE
			val modelLabel = imageModelOverride?.trim()?.takeIf(String::isNotBlank)
				?: env["GAMMA_IMAGE_MODEL"]?.trim()?.takeIf(String::isNotBlank)
				?: "gamma-$imageType"
			val timeoutSeconds = env["GAMMA_REQUEST_TIMEOUT_SECONDS"]
				?.trim()
				?.toLongOrNull()
				?.takeIf { it > 0L }
				?: DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS
			return GammaImageConfig(
				apiKey = apiKey,
				baseUrl = baseUrl,
				sizePreset = sizePreset,
				imageType = imageType,
				modelLabel = modelLabel,
				requestTimeoutSeconds = timeoutSeconds,
			)
		}
	}
}

fun interface GammaBinaryDownloader {

	fun download(url: String): Result<Pair<ByteArray, String>, GeminiApiError>
}

class JdkGammaBinaryDownloader(
	private val timeoutSeconds: Long = DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS,
	private val httpClient: HttpClient = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(timeoutSeconds))
		.build(),
) : GammaBinaryDownloader {

	override fun download(url: String): Result<Pair<ByteArray, String>, GeminiApiError> = runCatching {
		val request = HttpRequest.newBuilder()
			.uri(URI.create(url))
			.timeout(Duration.ofSeconds(timeoutSeconds))
			.GET()
			.build()
		val response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray())
		check(response.statusCode() in HTTP_OK_MIN..HTTP_OK_MAX) {
			"Gamma image download returned HTTP ${response.statusCode()}"
		}
		val contentType = response.headers()
			.firstValue("content-type")
			.orElse("image/png")
			.substringBefore(';')
			.trim()
			.ifBlank { "image/png" }
		response.body() to contentType
	}.mapError { throwable ->
		GeminiApiError.NetworkError(throwable.message ?: "Failed to download Gamma image")
	}
}

class GammaImageClient(
	private val config: GammaImageConfig,
	private val transport: GeminiHttpTransport = JdkGeminiHttpTransport(config.requestTimeoutSeconds),
	private val downloader: GammaBinaryDownloader = JdkGammaBinaryDownloader(config.requestTimeoutSeconds),
	private val sleeper: (Long) -> Unit = Thread::sleep,
) : RecipeImageClient {

	private val json = Json {
		ignoreUnknownKeys = true
	}

	override fun generateImage(request: GeminiImageRequest): Result<GeminiImageResponse, GeminiApiError> {
		if (config.apiKey.isBlank()) {
			return Err(GeminiApiError.NetworkError("GAMMA_API_KEY is not configured"))
		}
		val resolvedModel = request.model?.takeIf(String::isNotBlank) ?: config.modelLabel
		val sizePreset = resolveSizePreset(request.aspectRatio)
		val payload = buildJsonObject {
			put("prompt", JsonPrimitive(request.prompt))
			put("type", JsonPrimitive(config.imageType))
			put("sizePreset", JsonPrimitive(sizePreset))
		}
		val createRequest = GeminiHttpRequest(
			method = "POST",
			url = "${config.baseUrl}/images",
			headers = mapOf(
				"X-API-KEY" to config.apiKey,
				"Content-Type" to "application/json",
			),
			body = payload.toString(),
		)
		return transport.execute(createRequest)
			.andThen { response ->
				if (response.statusCode !in HTTP_OK_MIN..HTTP_OK_MAX) {
					Err(GeminiApiError.HttpError(response.statusCode, response.body))
				} else {
					extractGenerationId(response.body)
				}
			}
			.andThen { generationId -> pollForImageUrl(generationId) }
			.andThen { imageUrl ->
				downloader.download(imageUrl).andThen { (bytes, mimeType) ->
					Ok(
						GeminiImageResponse(
							bytes = bytes,
							mimeType = mimeType,
							model = resolvedModel,
						),
					)
				}
			}
	}

	private fun resolveSizePreset(aspectRatio: String?): String = when (aspectRatio?.trim()) {
		"1:1" -> "social-square"
		"9:16" -> "story"
		"4:5", "3:4" -> "social-portrait"
		"16:9", "4:3", "3:2" -> "slide"
		else -> config.sizePreset
	}

	private fun extractGenerationId(body: String): Result<String, GeminiApiError> = runCatching {
		val root = json.parseToJsonElement(body).jsonObject
		root["imageGenerationId"]?.jsonPrimitive?.content?.takeIf(String::isNotBlank)
			?: root["id"]?.jsonPrimitive?.content?.takeIf(String::isNotBlank)
			?: error("Missing imageGenerationId in Gamma response")
	}.mapError { throwable ->
		GeminiApiError.InvalidResponse("Failed to parse Gamma create response: ${throwable.message}")
	}

	private fun pollForImageUrl(generationId: String): Result<String, GeminiApiError> {
		var attempt = 0
		var result: Result<String, GeminiApiError>? = null
		while (attempt < config.maxPolls && result == null) {
			if (attempt > 0 && config.pollIntervalMs > 0L) {
				sleeper(config.pollIntervalMs)
			}
			attempt += 1
			val stepOutcome = executePollAttempt(generationId)
			result = when (stepOutcome) {
				is GammaPollAttempt.Done -> stepOutcome.result
				GammaPollAttempt.Pending -> null
			}
		}
		return result ?: Err(GeminiApiError.InvalidResponse("Timed out waiting for Gamma image job $generationId"))
	}

	private fun executePollAttempt(generationId: String): GammaPollAttempt {
		val pollResult = transport.execute(
			GeminiHttpRequest(
				method = "GET",
				url = "${config.baseUrl}/images/$generationId",
				headers = mapOf("X-API-KEY" to config.apiKey),
			),
		)
		val response = pollResult.get()
		return when {
			response == null -> GammaPollAttempt.Done(
				Err(pollResult.getError() ?: GeminiApiError.NetworkError("Gamma polling failed")),
			)

			response.statusCode !in HTTP_OK_MIN..HTTP_OK_MAX -> GammaPollAttempt.Done(
				Err(GeminiApiError.HttpError(response.statusCode, response.body)),
			)

			else -> mapPollState(parsePollResponse(response.body))
		}
	}

	private fun mapPollState(statusResult: Result<GammaPollState, GeminiApiError>): GammaPollAttempt {
		val outcome = statusResult.get()
		return when (outcome) {
			null -> GammaPollAttempt.Done(
				Err(statusResult.getError() ?: GeminiApiError.InvalidResponse("Invalid Gamma poll response")),
			)

			is GammaPollState.Completed -> GammaPollAttempt.Done(Ok(outcome.imageUrl))
			is GammaPollState.Failed -> GammaPollAttempt.Done(Err(GeminiApiError.InvalidResponse(outcome.message)))
			GammaPollState.Pending -> GammaPollAttempt.Pending
		}
	}

	private sealed interface GammaPollAttempt {
		data object Pending : GammaPollAttempt
		data class Done(val result: Result<String, GeminiApiError>) : GammaPollAttempt
	}

	private fun parsePollResponse(body: String): Result<GammaPollState, GeminiApiError> = runCatching {
		val root = json.parseToJsonElement(body).jsonObject
		val status = root["status"]?.jsonPrimitive?.content?.lowercase().orEmpty()
		when (status) {
			"completed", "succeeded" -> {
				val url = root["imageUrl"]?.jsonPrimitive?.content?.takeIf(String::isNotBlank)
					?: error("Gamma job completed without imageUrl")
				GammaPollState.Completed(url)
			}

			"failed", "error" -> {
				val errorMessage = root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
					?: "Gamma image generation failed"
				GammaPollState.Failed(errorMessage)
			}

			else -> GammaPollState.Pending
		}
	}.mapError { throwable ->
		GeminiApiError.InvalidResponse("Failed to parse Gamma poll response: ${throwable.message}")
	}

	private sealed interface GammaPollState {
		data object Pending : GammaPollState
		data class Completed(val imageUrl: String) : GammaPollState
		data class Failed(val message: String) : GammaPollState
	}
}
