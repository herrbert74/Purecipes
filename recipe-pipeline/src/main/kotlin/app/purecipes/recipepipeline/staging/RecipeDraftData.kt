package app.purecipes.recipepipeline.staging

import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.scraping.ProcessedScrapedIngredient

enum class IngestionTarget {
	STAGING,
	DIRECT,
	;

	companion object {

		fun parseOrNull(raw: String?): IngestionTarget? =
			raw?.trim()?.uppercase()?.let { normalized ->
				entries.firstOrNull { it.name == normalized }
			}
	}
}

data class RecipeDraftInput(
	val sourceUrl: String?,
	val publishedRecipeId: Int? = null,
	val rawTitle: String,
	val rawDescription: String? = null,
	val ingredientGroups: List<Pair<String?, List<ProcessedScrapedIngredient>>>,
	val rawInstructions: String? = null,
	val rawInstructionSteps: List<String> = emptyList(),
	val rawImageUrl: String? = null,
	val rawNutrients: Map<String, String?> = emptyMap(),
	val totalTime: Int? = null,
	val prepTime: Int? = null,
	val cookTime: Int? = null,
	val yields: String? = null,
	val language: String = "en",
	val cuisine: String? = null,
	val mealType: String? = null,
	val difficulty: String? = null,
	val cookingMethod: String? = null,
	val dietaryPreferences: List<String> = emptyList(),
	val tags: List<String> = emptyList(),
	val appliances: List<String> = emptyList(),
	val measurementSystem: String? = null,
	val status: RecipeDraftStatus = RecipeDraftStatus.RAW,
	val editorNotes: String? = null,
)
