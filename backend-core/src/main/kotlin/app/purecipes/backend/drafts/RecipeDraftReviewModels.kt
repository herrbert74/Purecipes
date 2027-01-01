package app.purecipes.backend.drafts

import app.purecipes.backend.ai.recipe.DraftIngredientGroup
import app.purecipes.backend.ai.recipe.RecipeDraftRecord
import app.purecipes.backend.ai.recipe.RecipeImageBrief
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.feature.nutrition.RecipeNutritionPersistResult

enum class DraftImageFilter {

	ANY,
	HAS_IMAGE,
	MISSING_IMAGE,
	;

	companion object {

		fun parseOrDefault(raw: String?): DraftImageFilter =
			entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: ANY
	}
}

enum class DraftWarningFilter {

	ANY,
	HAS_WARNINGS,
	NO_WARNINGS,
	;

	companion object {

		fun parseOrDefault(raw: String?): DraftWarningFilter =
			entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: ANY
	}
}

enum class DraftSortBy(
	val label: String,
) {

	RECENTLY_UPDATED("Recently updated"),
	DRAFT_ID("Draft #"),
	RECIPE_ID("Linked recipe #"),
	;

	companion object {

		fun parseOrDefault(raw: String?): DraftSortBy =
			entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: RECENTLY_UPDATED
	}
}

enum class DraftSortDirection(
	val arrow: String,
	val label: String,
) {

	ASC("↑", "Ascending"),
	DESC("↓", "Descending"),
	;

	fun toggled(): DraftSortDirection = if (this == ASC) DESC else ASC

	companion object {

		fun parseOrDefault(raw: String?): DraftSortDirection =
			entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: DESC
	}
}

data class RecipeDraftQuery(
	val status: RecipeDraftStatus? = null,
	val searchQuery: String? = null,
	val cuisine: String? = null,
	val imageFilter: DraftImageFilter = DraftImageFilter.ANY,
	val warningFilter: DraftWarningFilter = DraftWarningFilter.ANY,
	val sortBy: DraftSortBy = DraftSortBy.RECENTLY_UPDATED,
	val sortDirection: DraftSortDirection = DraftSortDirection.DESC,
	val limit: Int = DEFAULT_PAGE_SIZE,
	val offset: Int = 0,
) {

	companion object {

		const val DEFAULT_PAGE_SIZE = 25
		const val MAX_PAGE_SIZE = 100
	}
}

data class RecipeDraftSummary(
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

data class RecipeDraftPage(
	val items: List<RecipeDraftSummary>,
	val totalCount: Int,
	val statusCounts: Map<RecipeDraftStatus, Int>,
	val cuisines: List<String>,
	val limit: Int,
	val offset: Int,
)

data class RecipeDraftDetail(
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

data class RecipeDraftUpdate(
	val generatedTitle: String?,
	val generatedDescription: String?,
	val ingredientGroups: List<DraftIngredientGroup>,
	val generatedInstructionSteps: List<String>,
	val generatedImageUrl: String?,
	val imageBrief: RecipeImageBrief? = null,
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
