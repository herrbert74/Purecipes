package app.purecipes.backend.ai.recipe

import app.purecipes.backend.db.RecipeDraftStatus
import kotlinx.serialization.Serializable

@Serializable
data class DraftIngredientItem(
	val text: String,
	val requirement: String = "REQUIRED",
	val alternativeGroupKey: Int? = null,
)

@Serializable
data class DraftIngredientGroup(
	val name: String = "",
	val ingredients: List<DraftIngredientItem> = emptyList(),
)

@Serializable
data class RecipeImageBrief(
	val heroIngredients: List<String> = emptyList(),
	val platingNotes: String = "",
	val portionScale: String = "",
) {

	fun isNotBlank(): Boolean =
		heroIngredients.isNotEmpty() || platingNotes.isNotBlank() || portionScale.isNotBlank()
}

data class RecipeDraftRecord(
	val id: Int,
	val sourceUrl: String?,
	val publishedRecipeId: Int?,
	val status: RecipeDraftStatus,
	val rawTitle: String,
	val rawDescription: String?,
	val ingredientGroups: List<DraftIngredientGroup>,
	val rawInstructions: String?,
	val rawInstructionSteps: List<String>,
	val rawImageUrl: String?,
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
	val generatedTitle: String?,
	val generatedDescription: String?,
	val generatedIngredientGroups: List<DraftIngredientGroup> = emptyList(),
	val generatedInstructionSteps: List<String>,
	val generatedImageUrl: String?,
	val imageBrief: RecipeImageBrief? = null,
	val validationWarnings: List<RecipeValidationWarning>,
	val aiTextModel: String?,
	val aiImageModel: String?,
) {

	val effectiveIngredientGroups: List<DraftIngredientGroup>
		get() = generatedIngredientGroups.ifEmpty { ingredientGroups }
}

@Serializable
data class StandardizedRecipeContent(
	val title: String,
	val description: String,
	val ingredientGroups: List<DraftIngredientGroup> = emptyList(),
	val steps: List<String>,
	val imageBrief: RecipeImageBrief? = null,
)

@Serializable
enum class RecipeValidationSeverity {

	WARNING,
	ERROR,
}

@Serializable
enum class RecipeValidationCategory {

	MISSING_INGREDIENT,
	INGREDIENT_MISMATCH,
	FOOD_SAFETY,
	PUBLISHER_OR_CELEBRITY,
	RAW_TEXT_OVERLAP,
}

@Serializable
data class RecipeValidationWarning(
	val category: RecipeValidationCategory,
	val severity: RecipeValidationSeverity,
	val message: String,
)

enum class DraftGenerationOutcome {
	GENERATED,
	SKIPPED,
	DRY_RUN,
	FAILED,
}

data class StepGenerationOptions(
	val limit: Int? = null,
	val regenerate: Boolean = false,
	val dryRun: Boolean = false,
	val useBatchApi: Boolean = false,
	val model: String? = null,
	val draftId: Int? = null,
	val batchPollIntervalMs: Long = DEFAULT_BATCH_POLL_INTERVAL_MS,
	val batchMaxPolls: Int = DEFAULT_BATCH_MAX_POLLS,
) {

	companion object {

		const val DEFAULT_BATCH_POLL_INTERVAL_MS = 5_000L
		const val DEFAULT_BATCH_MAX_POLLS = 120
	}
}

data class StepGenerationDraftResult(
	val draftId: Int,
	val outcome: DraftGenerationOutcome,
	val warnings: List<RecipeValidationWarning> = emptyList(),
	val errorMessage: String? = null,
)

data class StepGenerationSummary(
	val scannedCount: Int,
	val generatedCount: Int,
	val skippedCount: Int,
	val failedCount: Int,
	val warningCount: Int,
	val batchJobName: String? = null,
	val results: List<StepGenerationDraftResult> = emptyList(),
)
