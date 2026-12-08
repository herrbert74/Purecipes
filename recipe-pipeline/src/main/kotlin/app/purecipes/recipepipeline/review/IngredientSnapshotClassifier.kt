package app.purecipes.recipepipeline.review

import app.purecipes.backend.feature.nutrition.NutritionNameNormalizer
import app.purecipes.backend.feature.search.IngredientVocabulary

internal object IngredientSnapshotClassifier {

	const val KIND_INGREDIENT = "ingredient"
	const val KIND_HEADING = "heading"
	const val KIND_NOTE = "note"
	const val KIND_EQUIPMENT = "equipment"

	fun classifyLineKind(rawText: String, parsedName: String?): String {
		val labelSource = parsedName?.trim().orEmpty().ifBlank { rawText }
		return when {
			IngredientVocabulary.isEquipmentLine(rawText) -> KIND_EQUIPMENT
			IngredientVocabulary.isSectionHeadingLine(rawText) -> KIND_HEADING
			IngredientVocabulary.isIgnorableIngredientLine(rawText) -> KIND_NOTE
			!NutritionNameNormalizer.hasMeaningfulFoodName(labelSource) -> KIND_NOTE
			else -> KIND_INGREDIENT
		}
	}
}
