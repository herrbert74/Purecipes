package app.purecipes.backend.feature.nutrition

import java.math.BigDecimal

const val FDC_FOUNDATION_SOURCE_NAME = "fdc_foundation"
const val FDC_SR_LEGACY_SOURCE_NAME = "fdc_sr_legacy"
const val FDC_SURVEY_SOURCE_NAME = "fdc_survey"
const val FDC_BRANDED_SOURCE_NAME = "fdc_branded"

enum class FdcFoodDataset(
	val jsonRootKey: String,
	val sourceName: String,
	val sourceMetadata: String,
) {

	FOUNDATION(
		jsonRootKey = "FoundationFoods",
		sourceName = FDC_FOUNDATION_SOURCE_NAME,
		sourceMetadata = """{"dataType":"Foundation"}""",
	),
	SR_LEGACY(
		jsonRootKey = "SRLegacyFoods",
		sourceName = FDC_SR_LEGACY_SOURCE_NAME,
		sourceMetadata = """{"dataType":"SR Legacy"}""",
	),
	SURVEY(
		jsonRootKey = "SurveyFoods",
		sourceName = FDC_SURVEY_SOURCE_NAME,
		sourceMetadata = """{"dataType":"Survey (FNDDS)"}""",
	),
	BRANDED(
		jsonRootKey = "BrandedFoods",
		sourceName = FDC_BRANDED_SOURCE_NAME,
		sourceMetadata = """{"dataType":"Branded"}""",
	),
}

data class FdcNutrientAmount(
	val nutrientId: Int,
	val amount: BigDecimal,
)

data class FdcFoodPortion(
	val measureName: String,
	val gramsPerMeasure: BigDecimal,
)

data class FdcFoundationFood(
	val sourceName: String,
	val fdcId: Long,
	val description: String,
	val nutrients: List<FdcNutrientAmount>,
	val portions: List<FdcFoodPortion>,
) {

	val normalizedDescription: String = NutritionNameNormalizer.normalize(description)

	fun nutrientsPer100g(): FdcNutrientsPer100g? {
		val byId = nutrients.associate { it.nutrientId to it.amount }
		val calories = byId[FdcNutrientIds.ENERGY_KCAL] ?: return null
		return FdcNutrientsPer100g(
			calories = calories,
			protein = byId[FdcNutrientIds.PROTEIN],
			carbohydrates = byId[FdcNutrientIds.CARBOHYDRATES],
			fat = byId[FdcNutrientIds.FAT],
			fiber = byId[FdcNutrientIds.FIBER],
			sugar = byId[FdcNutrientIds.SUGAR] ?: byId[FdcNutrientIds.TOTAL_SUGARS],
			sodium = byId[FdcNutrientIds.SODIUM],
		)
	}
}

data class FdcNutrientsPer100g(
	val calories: BigDecimal,
	val protein: BigDecimal?,
	val carbohydrates: BigDecimal?,
	val fat: BigDecimal?,
	val fiber: BigDecimal?,
	val sugar: BigDecimal?,
	val sodium: BigDecimal?,
)

data class FdcFoodDataParseResult(
	val dataset: FdcFoodDataset,
	val foods: List<FdcFoundationFood>,
	val foodsScanned: Int = foods.size,
	val neededNameMatches: Map<String, String> = emptyMap(),
)
