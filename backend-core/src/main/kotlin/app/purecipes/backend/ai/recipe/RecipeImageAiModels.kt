package app.purecipes.backend.ai.recipe

import kotlinx.serialization.Serializable

@Serializable
enum class DishPhotoCategory(
	val label: String,
) {

	FINGER_FOOD("Finger Food & Appetizers"),
	HANDHELD("Sandwiches & Wraps"),
	SOUP("Soup"),
	BREAD_SOURDOUGH("Bread & Sourdough"),
	CURRY("Curry"),
	PASTA("Pasta"),
	SALAD("Salad"),
	DESSERT("Dessert"),
	GENERAL("General"),
}

enum class ImageGenerationTarget {
	STAGING_DRAFTS,
	OPEN_SOURCE_RECIPES,
	;

	companion object {

		fun parseOrNull(raw: String?): ImageGenerationTarget? =
			when (raw?.trim()?.lowercase()) {
				"drafts", "staging", "staging_drafts", "staging-drafts" -> STAGING_DRAFTS
				"open_source", "open-source", "open_source_recipes", "open-source-recipes" -> OPEN_SOURCE_RECIPES
				else -> null
			}
	}
}

data class ImageGenerationOptions(
	val target: ImageGenerationTarget = ImageGenerationTarget.STAGING_DRAFTS,
	val limit: Int? = null,
	val regenerate: Boolean = false,
	val dryRun: Boolean = false,
	val model: String? = null,
	val draftId: Int? = null,
	val recipeId: Int? = null,
)

data class ImageGenerationItemResult(
	val id: Int,
	val title: String,
	val target: ImageGenerationTarget,
	val outcome: DraftGenerationOutcome,
	val imageUrl: String? = null,
	val sizeBytes: Int? = null,
	val category: DishPhotoCategory = DishPhotoCategory.GENERAL,
	val errorMessage: String? = null,
)

data class ImageGenerationSummary(
	val scannedCount: Int,
	val generatedCount: Int,
	val skippedCount: Int,
	val failedCount: Int,
	val results: List<ImageGenerationItemResult> = emptyList(),
)

data class OpenSourceRecipeImageRecord(
	val recipeId: Int,
	val title: String,
	val cuisine: String?,
	val mealType: String?,
	val ingredientTexts: List<String>,
	val imageUrl: String?,
)

@Serializable
data class CalibrationDishEntry(
	val draftId: Int,
	val title: String,
	val category: DishPhotoCategory,
	val prompt: String,
	val fileName: String?,
	val sizeBytes: Int?,
	val status: String,
	val errorMessage: String? = null,
)

data class CalibrationBatchSummary(
	val selectedCount: Int,
	val generatedCount: Int,
	val failedCount: Int,
	val outputDir: String,
	val contactSheetPath: String?,
	val manifestPath: String?,
	val entries: List<CalibrationDishEntry>,
)
