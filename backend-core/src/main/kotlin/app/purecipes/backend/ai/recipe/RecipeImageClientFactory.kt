package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiConfig
import app.purecipes.backend.ai.gemini.HttpGeminiApiClient

object RecipeImageClientFactory {

	fun resolveProvider(
		providerOverride: String? = null,
		env: Map<String, String> = System.getenv(),
	): RecipeImageProvider {
		val raw = providerOverride?.trim()?.takeIf(String::isNotBlank)
			?: env["IMAGE_PROVIDER"]?.trim()?.takeIf(String::isNotBlank)
			?: return RecipeImageProvider.GEMINI
		return RecipeImageProvider.parseOrNull(raw)
			?: error("Invalid image provider '$raw' (expected gemini, openrouter, or gamma)")
	}

	fun createFromEnvironment(
		provider: RecipeImageProvider = resolveProvider(),
		env: Map<String, String> = System.getenv(),
		imageModelOverride: String? = null,
		imageSizeOverride: String? = null,
		imageAspectRatioOverride: String? = null,
		imageThinkingLevelOverride: String? = null,
	): RecipeImageClient = when (provider) {
		RecipeImageProvider.GEMINI -> {
			val config = GeminiConfig.fromEnvironment(
				env = env,
				imageModelOverride = imageModelOverride,
				imageSizeOverride = imageSizeOverride,
				imageAspectRatioOverride = imageAspectRatioOverride,
				imageThinkingLevelOverride = imageThinkingLevelOverride,
			)
			val client = HttpGeminiApiClient(config)
			RecipeImageClient { request -> client.generateImage(request) }
		}

		RecipeImageProvider.OPENROUTER -> {
			val config = OpenRouterImageConfig.fromEnvironment(
				env = env,
				imageModelOverride = imageModelOverride,
				imageSizeOverride = imageSizeOverride,
				imageAspectRatioOverride = imageAspectRatioOverride,
			)
			OpenRouterImageClient(config)
		}

		RecipeImageProvider.GAMMA -> {
			val config = GammaImageConfig.fromEnvironment(
				env = env,
				imageModelOverride = imageModelOverride,
			)
			GammaImageClient(config)
		}
	}

	fun hasConfiguredApiKey(
		provider: RecipeImageProvider,
		env: Map<String, String> = System.getenv(),
	): Boolean = when (provider) {
		RecipeImageProvider.GEMINI -> !env["GEMINI_API_KEY"]?.trim().isNullOrBlank()
		RecipeImageProvider.OPENROUTER -> !env["OPENROUTER_API_KEY"]?.trim().isNullOrBlank()
		RecipeImageProvider.GAMMA -> !env["GAMMA_API_KEY"]?.trim().isNullOrBlank()
	}
}
