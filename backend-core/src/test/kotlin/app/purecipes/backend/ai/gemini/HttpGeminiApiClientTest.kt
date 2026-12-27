package app.purecipes.backend.ai.gemini

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.get
import com.github.michaelbull.result.getError
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64
import kotlin.test.Test

class HttpGeminiApiClientTest {

	private val json = Json { ignoreUnknownKeys = true }

	@Test
	fun `fromEnvironment uses Gemini 2 5 Flash Lite and Nano Banana 3 1K minimal defaults`() {
		val config = GeminiConfig.fromEnvironment(env = mapOf("GEMINI_API_KEY" to "test-key"))

		config.apiKey shouldBe "test-key"
		config.textModel shouldBe "gemini-2.5-flash-lite"
		config.textThinkingLevel shouldBe "MINIMAL"
		config.imageModel shouldBe "gemini-nano-banana-3"
		config.imageSize shouldBe "1K"
		config.imageAspectRatio shouldBe "4:3"
		config.imageThinkingLevel shouldBe "MINIMAL"
	}

	@Test
	fun `generateText fails fast when API key is missing`() {
		val client = HttpGeminiApiClient(
			config = GeminiConfig(apiKey = ""),
			transport = { error("Transport should not be invoked") },
		)

		val result = client.generateText(
			GeminiTextRequest(
				systemInstruction = "System",
				userPrompt = "Prompt",
			),
		)

		result.getError() shouldBe GeminiApiError.MissingApiKey
	}

	@Test
	fun `generateText sends structured JSON schema request and parses candidate text`() {
		var capturedRequest: GeminiHttpRequest? = null
		val client = HttpGeminiApiClient(
			config = GeminiConfig(apiKey = "secret-key"),
			transport = { request ->
				capturedRequest = request
				Ok(
					GeminiHttpResponse(
						statusCode = 200,
						body = """
							{
								"candidates": [
									{
										"content": {
											"parts": [
												{ "text": "{\"title\":\"Garlic Pasta\"}" }
											]
										}
									}
								]
							}
						""".trimIndent(),
					),
				)
			},
		)

		val schema = buildJsonObject {
			put("type", JsonPrimitive("OBJECT"))
		}
		val result = client.generateText(
			GeminiTextRequest(
				systemInstruction = "Write clean steps.",
				userPrompt = "Standardize pasta recipe.",
				responseSchema = schema,
				temperature = 0.2,
			),
		)

		result.get() shouldBe GeminiTextResponse(
			text = """{"title":"Garlic Pasta"}""",
			model = "gemini-2.5-flash-lite",
		)
		val httpRequest = requireNotNull(capturedRequest)
		httpRequest.method shouldBe "POST"
		httpRequest.url shouldBe
			"https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:generateContent"
		json.parseToJsonElement(requireNotNull(httpRequest.body)).jsonObject["generationConfig"]
			?.jsonObject?.get("thinkingConfig")?.jsonObject?.get("thinkingLevel")
			?.jsonPrimitive?.content shouldBe "MINIMAL"
		httpRequest.headers["x-goog-api-key"] shouldBe "secret-key"

		val bodyJson = json.parseToJsonElement(requireNotNull(httpRequest.body)).jsonObject
		val genConfig = bodyJson["generationConfig"]!!.jsonObject
		genConfig["responseMimeType"]!!.jsonPrimitive.content shouldBe "application/json"
		genConfig["temperature"]!!.jsonPrimitive.content shouldBe "0.2"
		genConfig["responseSchema"]!!.jsonObject["type"]!!.jsonPrimitive.content shouldBe "OBJECT"
	}

	@Test
	fun `generateImage uses Nano Banana generateContent with 1K and minimal thinking`() {
		var capturedRequest: GeminiHttpRequest? = null
		val rawBytes = byteArrayOf(1, 2, 3, 4, 5)
		val encoded = Base64.getEncoder().encodeToString(rawBytes)
		val client = HttpGeminiApiClient(
			config = GeminiConfig(apiKey = "secret-key"),
			transport = { request ->
				capturedRequest = request
				Ok(
					GeminiHttpResponse(
						statusCode = 200,
						body = """
							{
								"candidates": [
									{
										"content": {
											"parts": [
												{
													"inlineData": {
														"mimeType": "image/png",
														"data": "$encoded"
													}
												}
											]
										}
									}
								]
							}
						""".trimIndent(),
					),
				)
			},
		)

		val result = client.generateImage(
			GeminiImageRequest(prompt = "Editorial photo of tomato soup"),
		)

		result.get() shouldBe GeminiImageResponse(
			bytes = rawBytes,
			mimeType = "image/png",
			model = "gemini-nano-banana-3",
		)
		val httpRequest = requireNotNull(capturedRequest)
		httpRequest.url shouldBe
			"https://generativelanguage.googleapis.com/v1beta/models/gemini-nano-banana-3:generateContent"

		val bodyJson = json.parseToJsonElement(requireNotNull(httpRequest.body)).jsonObject
		val genConfig = bodyJson["generationConfig"]!!.jsonObject
		genConfig["responseModalities"]!!.jsonArray.single().jsonPrimitive.content shouldBe "IMAGE"
		genConfig["imageConfig"]!!.jsonObject["imageSize"]!!.jsonPrimitive.content shouldBe "1K"
		genConfig["imageConfig"]!!.jsonObject["aspectRatio"]!!.jsonPrimitive.content shouldBe "4:3"
		genConfig["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content shouldBe "MINIMAL"
		genConfig["thinkingConfig"]!!.jsonObject["includeThoughts"]!!.jsonPrimitive.content shouldBe "false"
	}

	@Test
	fun `generateImage routes imagen models to predict endpoint`() {
		var capturedRequest: GeminiHttpRequest? = null
		val rawBytes = byteArrayOf(9, 8, 7)
		val encoded = Base64.getEncoder().encodeToString(rawBytes)
		val client = HttpGeminiApiClient(
			config = GeminiConfig(apiKey = "secret-key"),
			transport = { request ->
				capturedRequest = request
				Ok(
					GeminiHttpResponse(
						statusCode = 200,
						body = """
							{
								"predictions": [
									{
										"mimeType": "image/jpeg",
										"bytesBase64Encoded": "$encoded"
									}
								]
							}
						""".trimIndent(),
					),
				)
			},
		)

		val result = client.generateImage(
			GeminiImageRequest(
				prompt = "Sourdough boule on linen",
				model = "imagen-4.0-generate-001",
			),
		)

		result.get() shouldBe GeminiImageResponse(
			bytes = rawBytes,
			mimeType = "image/jpeg",
			model = "imagen-4.0-generate-001",
		)
		val httpRequest = requireNotNull(capturedRequest)
		httpRequest.url shouldBe
			"https://generativelanguage.googleapis.com/v1beta/models/imagen-4.0-generate-001:predict"
	}

	@Test
	fun `submitTextBatch and getBatchJob handle inline batch responses`() {
		val requests = mutableListOf<GeminiHttpRequest>()
		val client = HttpGeminiApiClient(
			config = GeminiConfig(apiKey = "secret-key"),
			transport = { request ->
				requests += request
				if (request.method == "POST") {
					Ok(
						GeminiHttpResponse(
							statusCode = 200,
							body = """
								{
									"name": "batches/job-123",
									"metadata": { "state": "JOB_STATE_PENDING" },
									"done": false
								}
							""".trimIndent(),
						),
					)
				} else {
					Ok(
						GeminiHttpResponse(
							statusCode = 200,
							body = """
								{
									"name": "batches/job-123",
									"metadata": { "state": "JOB_STATE_SUCCEEDED" },
									"done": true,
									"response": {
										"inlinedResponses": {
											"inlinedResponses": [
												{
													"metadata": { "key": "draft-42" },
													"response": {
														"candidates": [
															{
																"content": {
																	"parts": [
																		{ "text": "{\"title\":\"Roast Chicken\"}" }
																	]
																}
															}
														]
													}
												}
											]
										}
									}
								}
							""".trimIndent(),
						),
					)
				}
			},
		)

		val submitted = client.submitTextBatch(
			displayName = "purecipes-steps-batch",
			items = listOf(
				GeminiBatchTextItem(
					key = "draft-42",
					request = GeminiTextRequest(
						systemInstruction = "System",
						userPrompt = "User",
					),
				),
			),
		)
		val submittedStatus = requireNotNull(submitted.get())
		submittedStatus.name shouldBe "batches/job-123"
		submittedStatus.done shouldBe false

		val polledStatus = requireNotNull(client.getBatchJob("batches/job-123").get())
		polledStatus.done shouldBe true
		polledStatus.state shouldBe "JOB_STATE_SUCCEEDED"
		polledStatus.responses shouldHaveSize 1
		polledStatus.responses.single() shouldBe GeminiBatchItemResponse(
			key = "draft-42",
			text = """{"title":"Roast Chicken"}""",
		)

		requests[0].url shouldBe
			"https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-lite:batchGenerateContent"
		requests[1].url shouldBe
			"https://generativelanguage.googleapis.com/v1beta/batches/job-123"
	}

	@Test
	fun `http errors and transport failures map to GeminiApiError`() {
		val httpErrorClient = HttpGeminiApiClient(
			config = GeminiConfig(apiKey = "secret-key"),
			transport = { Ok(GeminiHttpResponse(statusCode = 429, body = "Quota exceeded")) },
		)
		val httpResult = httpErrorClient.generateText(GeminiTextRequest("sys", "user"))
		httpResult.getError().shouldBeInstanceOf<GeminiApiError.HttpError>().statusCode shouldBe 429

		val networkErrorClient = HttpGeminiApiClient(
			config = GeminiConfig(apiKey = "secret-key"),
			transport = { Err(GeminiApiError.NetworkError("Connection reset")) },
		)
		val networkResult = networkErrorClient.generateText(GeminiTextRequest("sys", "user"))
		networkResult.getError().shouldBeInstanceOf<GeminiApiError.NetworkError>().message shouldBe "Connection reset"
	}
}
