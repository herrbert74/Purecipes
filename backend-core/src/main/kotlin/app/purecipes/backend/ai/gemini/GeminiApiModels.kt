package app.purecipes.backend.ai.gemini

import kotlinx.serialization.json.JsonObject

sealed interface GeminiApiError {

	val message: String

	data object MissingApiKey : GeminiApiError {

		override val message: String = "GEMINI_API_KEY is not configured"
	}

	data class HttpError(
		val statusCode: Int,
		val responseBody: String,
	) : GeminiApiError {

		override val message: String = "Gemini API returned HTTP $statusCode: ${responseBody.take(MAX_ERROR_BODY_LEN)}"
	}

	data class NetworkError(
		override val message: String,
	) : GeminiApiError

	data class InvalidResponse(
		override val message: String,
	) : GeminiApiError

	data class BatchFailed(
		val jobName: String,
		val state: String,
		override val message: String,
	) : GeminiApiError

	companion object {

		private const val MAX_ERROR_BODY_LEN = 400
	}
}

data class GeminiTextRequest(
	val systemInstruction: String,
	val userPrompt: String,
	val responseSchema: JsonObject? = null,
	val model: String? = null,
	val temperature: Double? = null,
)

data class GeminiTextResponse(
	val text: String,
	val model: String,
)

data class GeminiImageRequest(
	val prompt: String,
	val model: String? = null,
	val aspectRatio: String? = null,
	val imageSize: String? = null,
	val thinkingLevel: String? = null,
)

data class GeminiImageResponse(
	val bytes: ByteArray,
	val mimeType: String,
	val model: String,
) {

	override fun equals(other: Any?): Boolean {
		if (this === other) return true
		if (other !is GeminiImageResponse) return false
		return bytes.contentEquals(other.bytes) &&
			mimeType == other.mimeType &&
			model == other.model
	}

	override fun hashCode(): Int {
		var result = bytes.contentHashCode()
		result = 31 * result + mimeType.hashCode()
		result = 31 * result + model.hashCode()
		return result
	}
}

data class GeminiBatchTextItem(
	val key: String,
	val request: GeminiTextRequest,
)

data class GeminiBatchItemResponse(
	val key: String,
	val text: String? = null,
	val errorMessage: String? = null,
)

data class GeminiBatchJobStatus(
	val name: String,
	val state: String,
	val done: Boolean,
	val responses: List<GeminiBatchItemResponse> = emptyList(),
	val errorMessage: String? = null,
)
