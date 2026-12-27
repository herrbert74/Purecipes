package app.purecipes.backend.ai.gemini

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64

private const val HTTP_OK_MIN = 200
private const val HTTP_OK_MAX = 299
private const val IMAGEN_MODEL_PREFIX = "imagen-"
private const val HEADER_API_KEY = "x-goog-api-key"
private const val HEADER_CONTENT_TYPE = "Content-Type"
private const val MIME_APPLICATION_JSON = "application/json"
private const val DEFAULT_IMAGE_MIME_TYPE = "image/png"

class HttpGeminiApiClient(
	private val config: GeminiConfig,
	private val transport: GeminiHttpTransport = JdkGeminiHttpTransport(config.requestTimeoutSeconds),
) : GeminiApiClient {

	private val json = Json {
		ignoreUnknownKeys = true
		prettyPrint = false
	}

	override fun generateText(request: GeminiTextRequest): Result<GeminiTextResponse, GeminiApiError> {
		val model = request.model?.trim()?.takeIf(String::isNotBlank) ?: config.textModel
		val payload = buildGenerateTextPayload(request)
		val url = "${config.baseUrl}/models/$model:generateContent"
		return postJson(url, payload).andThen { body ->
			parseGenerateTextResponse(body, model)
		}
	}

	override fun generateImage(request: GeminiImageRequest): Result<GeminiImageResponse, GeminiApiError> {
		val model = request.model?.trim()?.takeIf(String::isNotBlank) ?: config.imageModel
		return if (model.lowercase().startsWith(IMAGEN_MODEL_PREFIX)) {
			val payload = buildImagenPredictPayload(request)
			val url = "${config.baseUrl}/models/$model:predict"
			postJson(url, payload).andThen { body ->
				parseImagenPredictResponse(body, model)
			}
		} else {
			val payload = buildGeminiImagePayload(request)
			val url = "${config.baseUrl}/models/$model:generateContent"
			postJson(url, payload).andThen { body ->
				parseGeminiImageResponse(body, model)
			}
		}
	}

	override fun submitTextBatch(
		displayName: String,
		items: List<GeminiBatchTextItem>,
		model: String?,
	): Result<GeminiBatchJobStatus, GeminiApiError> {
		val resolvedModel = model?.trim()?.takeIf(String::isNotBlank) ?: config.textModel
		val payload = buildJsonObject {
			put(
				"batch",
				buildJsonObject {
					put("displayName", JsonPrimitive(displayName))
					put(
						"inputConfig",
						buildJsonObject {
							put(
								"requests",
								buildJsonObject {
									put(
										"requests",
										buildJsonArray {
											items.forEach { item ->
												add(
													buildJsonObject {
														put("request", buildGenerateTextPayload(item.request))
														put(
															"metadata",
															buildJsonObject {
																put("key", JsonPrimitive(item.key))
															},
														)
													},
												)
											}
										},
									)
								},
							)
						},
					)
				},
			)
		}
		val url = "${config.baseUrl}/models/$resolvedModel:batchGenerateContent"
		return postJson(url, payload).andThen(::parseBatchJobStatus)
	}

	override fun getBatchJob(jobName: String): Result<GeminiBatchJobStatus, GeminiApiError> {
		val normalizedName = jobName.trim().trimStart('/')
		val url = "${config.baseUrl}/$normalizedName"
		return getJson(url).andThen(::parseBatchJobStatus)
	}

	private fun postJson(url: String, payload: JsonObject): Result<String, GeminiApiError> {
		if (config.apiKey.isBlank()) {
			return Err(GeminiApiError.MissingApiKey)
		}
		val request = GeminiHttpRequest(
			method = "POST",
			url = url,
			headers = mapOf(
				HEADER_API_KEY to config.apiKey,
				HEADER_CONTENT_TYPE to MIME_APPLICATION_JSON,
			),
			body = json.encodeToString(JsonObject.serializer(), payload),
		)
		return executeAndCheckStatus(request)
	}

	private fun getJson(url: String): Result<String, GeminiApiError> {
		if (config.apiKey.isBlank()) {
			return Err(GeminiApiError.MissingApiKey)
		}
		val request = GeminiHttpRequest(
			method = "GET",
			url = url,
			headers = mapOf(
				HEADER_API_KEY to config.apiKey,
			),
		)
		return executeAndCheckStatus(request)
	}

	private fun executeAndCheckStatus(request: GeminiHttpRequest): Result<String, GeminiApiError> =
		transport.execute(request).andThen { response ->
			if (response.statusCode in HTTP_OK_MIN..HTTP_OK_MAX) {
				Ok(response.body)
			} else {
				Err(GeminiApiError.HttpError(response.statusCode, response.body))
			}
		}

	private fun buildGenerateTextPayload(request: GeminiTextRequest): JsonObject = buildJsonObject {
		if (request.systemInstruction.isNotBlank()) {
			put(
				"systemInstruction",
				buildJsonObject {
					put(
						"parts",
						buildJsonArray {
							add(buildJsonObject { put("text", JsonPrimitive(request.systemInstruction)) })
						},
					)
				},
			)
		}
		put(
			"contents",
			buildJsonArray {
				add(
					buildJsonObject {
						put("role", JsonPrimitive("user"))
						put(
							"parts",
							buildJsonArray {
								add(buildJsonObject { put("text", JsonPrimitive(request.userPrompt)) })
							},
						)
					},
				)
			},
		)
		put(
			"generationConfig",
			buildJsonObject {
				request.temperature?.let { temp ->
					put("temperature", JsonPrimitive(temp))
				}
				put(
					"thinkingConfig",
					buildJsonObject {
						put("thinkingLevel", JsonPrimitive(config.textThinkingLevel))
						put("includeThoughts", JsonPrimitive(false))
					},
				)
				if (request.responseSchema != null) {
					put("responseMimeType", JsonPrimitive(MIME_APPLICATION_JSON))
					put("responseSchema", request.responseSchema)
				}
			},
		)
	}

	private fun buildGeminiImagePayload(request: GeminiImageRequest): JsonObject {
		val aspectRatio = request.aspectRatio?.trim()?.takeIf(String::isNotBlank) ?: config.imageAspectRatio
		val imageSize = request.imageSize?.trim()?.takeIf(String::isNotBlank) ?: config.imageSize
		val thinkingLevel = request.thinkingLevel?.trim()?.takeIf(String::isNotBlank) ?: config.imageThinkingLevel
		return buildJsonObject {
			put(
				"contents",
				buildJsonArray {
					add(
						buildJsonObject {
							put("role", JsonPrimitive("user"))
							put(
								"parts",
								buildJsonArray {
									add(buildJsonObject { put("text", JsonPrimitive(request.prompt)) })
								},
							)
						},
					)
				},
			)
			put(
				"generationConfig",
				buildJsonObject {
					put(
						"responseModalities",
						buildJsonArray {
							add(JsonPrimitive("IMAGE"))
						},
					)
					put(
						"thinkingConfig",
						buildJsonObject {
							put("thinkingLevel", JsonPrimitive(thinkingLevel))
							put("includeThoughts", JsonPrimitive(false))
						},
					)
					put(
						"imageConfig",
						buildJsonObject {
							put("aspectRatio", JsonPrimitive(aspectRatio))
							put("imageSize", JsonPrimitive(imageSize))
						},
					)
				},
			)
		}
	}

	private fun buildImagenPredictPayload(request: GeminiImageRequest): JsonObject {
		val aspectRatio = request.aspectRatio?.trim()?.takeIf(String::isNotBlank) ?: config.imageAspectRatio
		return buildJsonObject {
			put(
				"instances",
				buildJsonArray {
					add(
						buildJsonObject {
							put("prompt", JsonPrimitive(request.prompt))
						},
					)
				},
			)
			put(
				"parameters",
				buildJsonObject {
					put("sampleCount", JsonPrimitive(1))
					put("aspectRatio", JsonPrimitive(aspectRatio))
				},
			)
		}
	}

	private fun parseGenerateTextResponse(body: String, model: String): Result<GeminiTextResponse, GeminiApiError> =
		parseJsonObject(body).andThen { root ->
			val text = extractTextFromCandidates(root)
			if (text.isNullOrBlank()) {
				Err(GeminiApiError.InvalidResponse("No text candidate returned by Gemini model $model"))
			} else {
				Ok(GeminiTextResponse(text = text, model = model))
			}
		}

	private fun parseGeminiImageResponse(body: String, model: String): Result<GeminiImageResponse, GeminiApiError> =
		parseJsonObject(body).andThen { root ->
			val parts = root["candidates"]
				?.jsonArray
				?.firstOrNull()
				?.jsonObject
				?.get("content")
				?.jsonObject
				?.get("parts")
				?.jsonArray
				?: return@andThen Err(GeminiApiError.InvalidResponse("No image parts returned by $model"))

			val inlineData = parts
				.mapNotNull { part -> part.jsonObject["inlineData"]?.jsonObject }
				.firstOrNull { data -> !data["data"]?.jsonPrimitive?.contentOrNull.isNullOrBlank() }
				?: return@andThen Err(GeminiApiError.InvalidResponse("No inlineData image payload returned by $model"))

			val base64 = inlineData["data"]?.jsonPrimitive?.contentOrNull.orEmpty()
			val mimeType = inlineData["mimeType"]?.jsonPrimitive?.contentOrNull ?: DEFAULT_IMAGE_MIME_TYPE
			decodeBase64Image(base64, mimeType, model)
		}

	private fun parseImagenPredictResponse(body: String, model: String): Result<GeminiImageResponse, GeminiApiError> =
		parseJsonObject(body).andThen { root ->
			val prediction = root["predictions"]
				?.jsonArray
				?.firstOrNull()
				?.jsonObject
				?: return@andThen Err(GeminiApiError.InvalidResponse("No predictions returned by $model"))

			val base64 = prediction["bytesBase64Encoded"]?.jsonPrimitive?.contentOrNull
			if (base64.isNullOrBlank()) {
				return@andThen Err(GeminiApiError.InvalidResponse("Missing bytesBase64Encoded from $model"))
			}
			val mimeType = prediction["mimeType"]?.jsonPrimitive?.contentOrNull ?: DEFAULT_IMAGE_MIME_TYPE
			decodeBase64Image(base64, mimeType, model)
		}

	private fun parseBatchJobStatus(body: String): Result<GeminiBatchJobStatus, GeminiApiError> =
		parseJsonObject(body).andThen { root ->
			val name = root["name"]?.jsonPrimitive?.contentOrNull
				?: return@andThen Err(GeminiApiError.InvalidResponse("Batch job response missing name"))
			val metadata = root["metadata"]?.jsonObject
			val state = metadata?.get("state")?.jsonPrimitive?.contentOrNull
				?: root["state"]?.jsonPrimitive?.contentOrNull
				?: "JOB_STATE_UNSPECIFIED"
			val done = root["done"]?.jsonPrimitive?.booleanOrNull ?: (state == "JOB_STATE_SUCCEEDED")
			val errorMessage = root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
			val inlinedArray = root["response"]
				?.jsonObject
				?.get("inlinedResponses")
				?.jsonObject
				?.get("inlinedResponses")
				?.jsonArray
				?: JsonArray(emptyList())

			val responses = inlinedArray.mapIndexed { index, element ->
				val itemObj = element.jsonObject
				val key = itemObj["metadata"]?.jsonObject?.get("key")?.jsonPrimitive?.contentOrNull
					?: index.toString()
				val itemError = itemObj["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
				val itemText = itemObj["response"]?.jsonObject?.let(::extractTextFromCandidates)
				GeminiBatchItemResponse(
					key = key,
					text = itemText,
					errorMessage = itemError,
				)
			}

			Ok(
				GeminiBatchJobStatus(
					name = name,
					state = state,
					done = done,
					responses = responses,
					errorMessage = errorMessage,
				),
			)
		}

	private fun extractTextFromCandidates(root: JsonObject): String? {
		val parts = root["candidates"]
			?.jsonArray
			?.firstOrNull()
			?.jsonObject
			?.get("content")
			?.jsonObject
			?.get("parts")
			?.jsonArray
			?: return null

		return parts
			.mapNotNull { part -> part.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
			.joinToString(separator = "")
			.takeIf(String::isNotBlank)
	}

	private fun decodeBase64Image(
		base64: String,
		mimeType: String,
		model: String,
	): Result<GeminiImageResponse, GeminiApiError> =
		runCatching {
			Base64.getDecoder().decode(base64)
		}.mapError { throwable ->
			GeminiApiError.InvalidResponse("Failed to decode base64 image: ${throwable.message}")
		}.andThen { bytes ->
			Ok(GeminiImageResponse(bytes = bytes, mimeType = mimeType, model = model))
		}

	private fun parseJsonObject(body: String): Result<JsonObject, GeminiApiError> =
		runCatching {
			json.parseToJsonElement(body).jsonObject
		}.mapError { throwable ->
			GeminiApiError.InvalidResponse("Failed to parse Gemini JSON response: ${throwable.message}")
		}
}
