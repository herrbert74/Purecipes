package app.purecipes.backend.ai.gemini

import com.github.michaelbull.result.Result

interface GeminiApiClient {

	fun generateText(request: GeminiTextRequest): Result<GeminiTextResponse, GeminiApiError>

	fun generateImage(request: GeminiImageRequest): Result<GeminiImageResponse, GeminiApiError>

	fun submitTextBatch(
		displayName: String,
		items: List<GeminiBatchTextItem>,
		model: String? = null,
	): Result<GeminiBatchJobStatus, GeminiApiError>

	fun getBatchJob(jobName: String): Result<GeminiBatchJobStatus, GeminiApiError>
}
