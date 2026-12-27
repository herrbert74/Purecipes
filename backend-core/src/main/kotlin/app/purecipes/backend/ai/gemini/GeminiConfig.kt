package app.purecipes.backend.ai.gemini

const val DEFAULT_GEMINI_API_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
const val DEFAULT_GEMINI_TEXT_MODEL = "gemini-2.5-flash-lite"
const val DEFAULT_GEMINI_TEXT_THINKING_LEVEL = "MINIMAL"
const val DEFAULT_GEMINI_IMAGE_MODEL = "gemini-nano-banana-3"
const val DEFAULT_GEMINI_IMAGE_SIZE = "1K"
const val DEFAULT_GEMINI_IMAGE_ASPECT_RATIO = "4:3"
const val DEFAULT_GEMINI_IMAGE_THINKING_LEVEL = "MINIMAL"
const val DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS = 120L

data class GeminiConfig(
	val apiKey: String,
	val baseUrl: String = DEFAULT_GEMINI_API_BASE_URL,
	val textModel: String = DEFAULT_GEMINI_TEXT_MODEL,
	val textThinkingLevel: String = DEFAULT_GEMINI_TEXT_THINKING_LEVEL,
	val imageModel: String = DEFAULT_GEMINI_IMAGE_MODEL,
	val imageSize: String = DEFAULT_GEMINI_IMAGE_SIZE,
	val imageAspectRatio: String = DEFAULT_GEMINI_IMAGE_ASPECT_RATIO,
	val imageThinkingLevel: String = DEFAULT_GEMINI_IMAGE_THINKING_LEVEL,
	val requestTimeoutSeconds: Long = DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS,
) {

	companion object {

		fun fromEnvironment(
			env: Map<String, String> = System.getenv(),
			textModelOverride: String? = null,
			imageModelOverride: String? = null,
			imageSizeOverride: String? = null,
			imageAspectRatioOverride: String? = null,
			imageThinkingLevelOverride: String? = null,
		): GeminiConfig {
			val apiKey = env["GEMINI_API_KEY"]?.trim().orEmpty()
			val baseUrl = env["GEMINI_API_BASE_URL"]
				?.trim()
				?.trimEnd('/')
				?.takeIf(String::isNotBlank)
				?: DEFAULT_GEMINI_API_BASE_URL
			val textModel = textModelOverride?.trim()?.takeIf(String::isNotBlank)
				?: env["GEMINI_TEXT_MODEL"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_GEMINI_TEXT_MODEL
			val textThinkingLevel = env["GEMINI_TEXT_THINKING_LEVEL"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_GEMINI_TEXT_THINKING_LEVEL
			val imageModel = imageModelOverride?.trim()?.takeIf(String::isNotBlank)
				?: env["GEMINI_IMAGE_MODEL"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_GEMINI_IMAGE_MODEL
			val imageSize = imageSizeOverride?.trim()?.takeIf(String::isNotBlank)
				?: env["GEMINI_IMAGE_SIZE"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_GEMINI_IMAGE_SIZE
			val imageAspectRatio = imageAspectRatioOverride?.trim()?.takeIf(String::isNotBlank)
				?: env["GEMINI_IMAGE_ASPECT_RATIO"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_GEMINI_IMAGE_ASPECT_RATIO
			val imageThinkingLevel = imageThinkingLevelOverride?.trim()?.takeIf(String::isNotBlank)
				?: env["GEMINI_IMAGE_THINKING_LEVEL"]?.trim()?.takeIf(String::isNotBlank)
				?: DEFAULT_GEMINI_IMAGE_THINKING_LEVEL
			val timeoutSeconds = env["GEMINI_REQUEST_TIMEOUT_SECONDS"]
				?.trim()
				?.toLongOrNull()
				?.takeIf { it > 0L }
				?: DEFAULT_GEMINI_REQUEST_TIMEOUT_SECONDS

			return GeminiConfig(
				apiKey = apiKey,
				baseUrl = baseUrl,
				textModel = textModel,
				textThinkingLevel = textThinkingLevel,
				imageModel = imageModel,
				imageSize = imageSize,
				imageAspectRatio = imageAspectRatio,
				imageThinkingLevel = imageThinkingLevel,
				requestTimeoutSeconds = timeoutSeconds,
			)
		}
	}
}
