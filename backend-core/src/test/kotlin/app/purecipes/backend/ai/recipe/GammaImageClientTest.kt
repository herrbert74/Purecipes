package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiHttpRequest
import app.purecipes.backend.ai.gemini.GeminiHttpResponse
import app.purecipes.backend.ai.gemini.GeminiImageRequest
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.get
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.test.Test

class GammaImageClientTest {

	@Test
	fun `generateImage creates job polls until completed and downloads image bytes`() {
		val sampleBytes = "gamma-png-bytes".encodeToByteArray()
		val requests = mutableListOf<GeminiHttpRequest>()
		var pollCount = 0

		val client = GammaImageClient(
			config = GammaImageConfig(
				apiKey = "gamma-test-key",
				baseUrl = "https://public-api.gamma.app/v1.0",
				pollIntervalMs = 0L,
				maxPolls = 5,
			),
			transport = { request ->
				requests += request
				if (request.method == "POST") {
					Ok(
						GeminiHttpResponse(
							statusCode = 200,
							body = """{"imageGenerationId":"img-123","status":"pending"}""",
						),
					)
				} else {
					pollCount += 1
					val body = if (pollCount == 1) {
						"""{"imageGenerationId":"img-123","status":"pending"}"""
					} else {
						"""
						{
							"imageGenerationId": "img-123",
							"status": "completed",
							"imageUrl": "https://assets.gamma.app/images/img-123.png"
						}
						""".trimIndent()
					}
					Ok(GeminiHttpResponse(statusCode = 200, body = body))
				}
			},
			downloader = { url ->
				url shouldBe "https://assets.gamma.app/images/img-123.png"
				Ok(sampleBytes to "image/png")
			},
			sleeper = {},
		)

		val result = client.generateImage(
			GeminiImageRequest(
				prompt = "Editorial photo of roasted vegetables",
				aspectRatio = "4:3",
			),
		)

		result.isOk shouldBe true
		val response = requireNotNull(result.get())
		response.bytes.contentEquals(sampleBytes) shouldBe true
		response.mimeType shouldBe "image/png"
		response.model shouldBe "gamma-photo"
		pollCount shouldBe 2
		requests.first().headers["X-API-KEY"] shouldBe "gamma-test-key"
		requests.first().body.orEmpty() shouldContain """"sizePreset":"slide""""
		requests.first().body.orEmpty() shouldContain """"type":"photo""""
	}

	@Test
	fun `resolveProvider parses openrouter gamma and defaults to gemini`() {
		RecipeImageClientFactory.resolveProvider(env = emptyMap()) shouldBe RecipeImageProvider.GEMINI
		RecipeImageClientFactory.resolveProvider(
			providerOverride = "openrouter",
			env = emptyMap(),
		) shouldBe RecipeImageProvider.OPENROUTER
		RecipeImageClientFactory.resolveProvider(
			env = mapOf("IMAGE_PROVIDER" to "gamma"),
		) shouldBe RecipeImageProvider.GAMMA
	}
}
