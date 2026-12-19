package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiApiError
import app.purecipes.backend.ai.gemini.GeminiImageRequest
import app.purecipes.backend.ai.gemini.GeminiImageResponse
import com.github.michaelbull.result.Result

enum class RecipeImageProvider {

	GEMINI,
	OPENROUTER,
	GAMMA,
	;

	companion object {

		fun parseOrNull(raw: String?): RecipeImageProvider? =
			when (raw?.trim()?.lowercase()) {
				"gemini", "google" -> GEMINI
				"openrouter", "open-router", "open_router" -> OPENROUTER
				"gamma" -> GAMMA
				else -> null
			}
	}
}

fun interface RecipeImageClient {

	fun generateImage(request: GeminiImageRequest): Result<GeminiImageResponse, GeminiApiError>
}
