package app.purecipes.backend.editorial

import app.purecipes.backend.ai.recipe.DraftIngredientGroup
import app.purecipes.backend.ai.recipe.RecipeDraftRecord
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.feature.nutrition.RecipeNutritionPersistResult

enum class EditorialImageFilter {

	ANY,
	HAS_IMAGE,
	MISSING_IMAGE,
	;

	companion object {

		fun parseOrDefault(raw: String?): EditorialImageFilter =
			entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: ANY
	}
}

enum class EditorialWarningFilter {

	ANY,
	HAS_WARNINGS,
	NO_WARNINGS,
	;

	companion object {

		fun parseOrDefault(raw: String?): EditorialWarningFilter =
			entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: ANY
	}
}

data class EditorialDraftQuery(
	val status: RecipeDraftStatus? = null,
	val searchQuery: String? = null,
	val cuisine: String? = null,
	val imageFilter: EditorialImageFilter = EditorialImageFilter.ANY,
	val warningFilter: EditorialWarningFilter = EditorialWarningFilter.ANY,
	val limit: Int = DEFAULT_PAGE_SIZE,
	val offset: Int = 0,
) {

	companion object {

		const val DEFAULT_PAGE_SIZE = 25
		const val MAX_PAGE_SIZE = 100
	}
}

data class EditorialDraftSummary(
	val id: Int,
	val sourceUrl: String?,
	val publishedRecipeId: Int?,
	val status: RecipeDraftStatus,
	val rawTitle: String,
	val generatedTitle: String?,
	val cuisine: String?,
	val mealType: String?,
	val hasGeneratedSteps: Boolean,
	val hasGeneratedImage: Boolean,
	val generatedImageUrl: String?,
	val warningCount: Int,
	val updatedAt: String?,
) {

	val displayTitle: String
		get() = generatedTitle?.takeIf(String::isNotBlank) ?: rawTitle
}

data class EditorialDraftPage(
	val items: List<EditorialDraftSummary>,
	val totalCount: Int,
	val statusCounts: Map<RecipeDraftStatus, Int>,
	val cuisines: List<String>,
	val limit: Int,
	val offset: Int,
)

data class EditorialDraftDetail(
	val record: RecipeDraftRecord,
	val rawNutrients: Map<String, String?>,
	val editorNotes: String?,
	val aiGeneratedAt: String?,
	val createdAt: String?,
	val updatedAt: String?,
) {

	val id: Int
		get() = record.id

	val displayTitle: String
		get() = record.generatedTitle?.takeIf(String::isNotBlank) ?: record.rawTitle
}

data class EditorialDraftUpdate(
	val generatedTitle: String?,
	val generatedDescription: String?,
	val ingredientGroups: List<DraftIngredientGroup>,
	val generatedInstructionSteps: List<String>,
	val generatedImageUrl: String?,
	val totalTime: Int?,
	val prepTime: Int?,
	val cookTime: Int?,
	val yields: String?,
	val language: String,
	val cuisine: String?,
	val mealType: String?,
	val difficulty: String?,
	val cookingMethod: String?,
	val dietaryPreferences: List<String>,
	val tags: List<String>,
	val appliances: List<String>,
	val measurementSystem: String?,
	val editorNotes: String?,
	val status: RecipeDraftStatus,
)

data class DraftPublishResult(
	val draftId: Int,
	val recipeId: Int,
	val updatedInPlace: Boolean,
	val nutritionResult: RecipeNutritionPersistResult?,
)
