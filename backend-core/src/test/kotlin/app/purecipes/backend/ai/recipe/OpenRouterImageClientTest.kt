package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiHttpRequest
import app.purecipes.backend.ai.gemini.GeminiHttpResponse
import app.purecipes.backend.ai.gemini.GeminiImageRequest
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.get
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.util.Base64
import kotlin.test.Test

class OpenRouterImageClientTest {

	@Test
	fun `generateImage posts chat completions modalities request and decodes base64 data URL`() {
		val sampleBytes = "fake-png-bytes".encodeToByteArray()
		val encoded = Base64.getEncoder().encodeToString(sampleBytes)
		var capturedRequest: GeminiHttpRequest? = null

		val client = OpenRouterImageClient(
			config = OpenRouterImageConfig(
				apiKey = "sk-or-test-key",
				baseUrl = "https://openrouter.ai/api/v1",
				imageModel = "google/gemini-2.5-flash-image",
				imageSize = "1K",
				imageAspectRatio = "4:3",
			),
			transport = { request ->
				capturedRequest = request
				Ok(
					GeminiHttpResponse(
						statusCode = 200,
						body = """
							{
								"model": "google/gemini-2.5-flash-image",
								"choices": [
									{
										"message": {
											"role": "assistant",
											"images": [
												{
													"type": "image_url",
													"image_url": {
														"url": "data:image/png;base64,$encoded"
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

		val result = client.generateImage(GeminiImageRequest(prompt = "Editorial photo of tomato soup"))
		result.isOk shouldBe true
		val response = requireNotNull(result.get())
		response.bytes.contentEquals(sampleBytes) shouldBe true
		response.mimeType shouldBe "image/png"
		response.model shouldBe "google/gemini-2.5-flash-image"

		val req = requireNotNull(capturedRequest)
		req.url shouldBe "https://openrouter.ai/api/v1/chat/completions"
		req.headers["Authorization"] shouldBe "Bearer sk-or-test-key"
		req.body.orEmpty() shouldContain """"modalities":["image","text"]"""
		req.body.orEmpty() shouldContain """"aspect_ratio":"4:3""""
	}

	@Test
	fun `generateImage returns error when api key is missing`() {
		val client = OpenRouterImageClient(
			config = OpenRouterImageConfig(apiKey = ""),
			transport = { error("Transport must not be called") },
		)

		val result = client.generateImage(GeminiImageRequest(prompt = "Pasta"))
		result.isErr shouldBe true
	}
}
