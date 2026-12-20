package app.purecipes.shared.ui.component.organism

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.purecipes.shared.domain.model.MeasurementSystem
import app.purecipes.shared.domain.model.NutritionSummary
import app.purecipes.shared.ui.component.atom.headingSemantics
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.progress.AdaptiveCircularProgressIndicator
import kotlin.math.roundToInt

const val NUTRITION_SUMMARY_CARD_TAG = "nutritionSummaryCard"

@Composable
fun NutritionSummaryCard(
	nutrition: NutritionSummary?,
	isLoading: Boolean,
	modifier: Modifier = Modifier,
	measurementSystem: MeasurementSystem = MeasurementSystem.METRIC,
) {
	Card(
		modifier = modifier
			.fillMaxWidth()
			.testTag(NUTRITION_SUMMARY_CARD_TAG),
		colors = CardDefaults.cardColors(containerColor = PurecipesTheme.colorScheme.surfaceContainerLow),
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.padding(PurecipesTheme.space.m),
			verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
		) {
			Text(
				text = "Nutrition estimate",
				modifier = Modifier.headingSemantics(),
				style = PurecipesTheme.typography.titleMedium,
			)

			when {
				isLoading ->
					AdaptiveCircularProgressIndicator(
						strokeWidth = PurecipesTheme.space.quark,
					)

				nutrition == null || !nutrition.hasDisplayableNutrients() ->
					Text(
						text = "Add measurable ingredients with amounts and units to see an estimate.",
						style = PurecipesTheme.typography.bodyMedium,
						color = PurecipesTheme.colorScheme.onSurfaceVariant,
					)

				else -> {
					nutrition.coverageCopy()?.let { coverage ->
						Text(
							text = coverage,
							style = PurecipesTheme.typography.bodyMedium,
							color = PurecipesTheme.colorScheme.onSurfaceVariant,
						)
					}
					NutritionSummaryNutrientRows(
						nutrition = nutrition,
						measurementSystem = measurementSystem,
					)
					if (nutrition.shouldShowUsdaAttribution()) {
						Text(
							text = USDA_NUTRITION_ATTRIBUTION,
							style = PurecipesTheme.typography.bodySmall,
							color = PurecipesTheme.colorScheme.onSurfaceVariant,
						)
					}
				}
			}
		}
	}
}

@Composable
private fun NutritionSummaryNutrientRows(
	nutrition: NutritionSummary,
	measurementSystem: MeasurementSystem,
) {
	Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.xs)) {
		nutrition.calories?.let { calories ->
			NutritionSummaryRow(label = "Calories", value = "${calories.roundToDisplayInt()} kcal")
		}
		nutrition.protein?.let { protein ->
			NutritionSummaryRow(label = "Protein", value = "${protein.roundToDisplay()} g")
		}
		nutrition.carbohydrates?.let { carbohydrates ->
			NutritionSummaryRow(label = "Carbohydrates", value = "${carbohydrates.roundToDisplay()} g")
		}
		nutrition.fat?.let { fat ->
			NutritionSummaryRow(label = "Fat", value = "${fat.roundToDisplay()} g")
		}
		nutrition.fiber?.let { fiber ->
			NutritionSummaryRow(label = "Fibre", value = "${fiber.roundToDisplay()} g")
		}
		nutrition.sugar?.let { sugar ->
			NutritionSummaryRow(label = "Sugar", value = "${sugar.roundToDisplay()} g")
		}
		nutrition.sodium?.let { sodium ->
			val sodiumDisplay = formatSodiumForDisplay(
				sodiumMg = sodium,
				measurementSystem = measurementSystem,
			)
			NutritionSummaryRow(label = sodiumDisplay.label, value = sodiumDisplay.value)
		}
	}
}

@Composable
private fun NutritionSummaryRow(label: String, value: String) {
	Text(
		text = "$label: $value",
		style = PurecipesTheme.typography.bodyLarge,
	)
}

private fun NutritionSummary.hasDisplayableNutrients(): Boolean {
	val totalCount = totalIngredientCount
	return listOf(
		calories,
		protein,
		carbohydrates,
		fat,
		fiber,
		sugar,
		sodium,
	).any { value -> value != null } ||
		(matchedIngredientCount != null && totalCount != null && totalCount > 0)
}

private fun Double.roundToDisplay(): String {
	val rounded = (this * NUTRIENT_DISPLAY_SCALE).roundToInt() / NUTRIENT_DISPLAY_SCALE
	return if (rounded == rounded.toInt().toDouble()) {
		rounded.toInt().toString()
	} else {
		rounded.toString()
	}
}

private fun Double.roundToDisplayInt(): Int = roundToInt()

private const val NUTRIENT_DISPLAY_SCALE = 10.0
