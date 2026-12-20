package app.purecipes.shared.ui.component.organism

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.purecipes.shared.domain.model.IngredientNutritionLine
import app.purecipes.shared.domain.model.MeasurementSystem
import app.purecipes.shared.domain.model.NutritionSummary
import app.purecipes.shared.domain.model.RecipeNutrition
import app.purecipes.shared.domain.model.hasMacroNutrients
import app.purecipes.shared.ui.component.atom.PurecipesTextButton
import app.purecipes.shared.ui.component.atom.headingSemantics
import app.purecipes.shared.ui.component.atom.includeInParentAccessibilityContainer
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.close_nutrition_facts
import kotlin.math.roundToInt

const val NUTRITION_FACTS_DIALOG_TAG = "nutritionFactsDialog"
const val NUTRITION_FACTS_BUTTON_TAG = "nutritionFactsButton"

@Immutable
internal data class IngredientNutritionLines(
	val items: List<IngredientNutritionLine>,
)

private enum class NutritionFactsBasis {
	RECIPE_TOTAL,
	PER_SERVING,
	PER_100_GRAMS,
}

@Composable
fun NutritionFactsDialog(
	nutrition: RecipeNutrition,
	onDismiss: () -> Unit,
	modifier: Modifier = Modifier,
	measurementSystem: MeasurementSystem = MeasurementSystem.METRIC,
) {
	var showIngredients by remember { mutableStateOf(false) }
	var basis by remember {
		mutableStateOf(
			when {
				nutrition.perServing?.hasMacroNutrients() == true -> NutritionFactsBasis.PER_SERVING
				else -> NutritionFactsBasis.RECIPE_TOTAL
			},
		)
	}

	Dialog(onDismissRequest = onDismiss) {
		Card(
			modifier = modifier
				.fillMaxWidth()
				.testTag(NUTRITION_FACTS_DIALOG_TAG),
			colors = CardDefaults.cardColors(containerColor = PurecipesTheme.colorScheme.surface),
		) {
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.padding(PurecipesTheme.space.m)
					.verticalScroll(rememberScrollState())
					.includeInParentAccessibilityContainer(),
				verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
			) {
				Row(
					modifier = Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.SpaceBetween,
					verticalAlignment = Alignment.CenterVertically,
				) {
					Text(
						text = if (showIngredients) {
							"Nutrition by ingredient"
						} else {
							"Nutrition Facts"
						},
						modifier = Modifier.headingSemantics(),
						style = PurecipesTheme.typography.headlineMedium.merge(
							TextStyle(fontWeight = FontWeight.Bold),
						),
					)
					AdaptiveIconButton(onClick = onDismiss) {
						Icon(
							imageVector = AppIcons.Close,
							contentDescription = stringResource(Res.string.close_nutrition_facts),
						)
					}
				}

				PurecipesTextButton(
					text = if (showIngredients) {
						"Show recipe totals"
					} else {
						"Show by ingredient"
					},
					onClick = { showIngredients = !showIngredients },
					modifier = Modifier.align(Alignment.Start),
				)

				if (showIngredients) {
					IngredientNutritionList(
						ingredients = IngredientNutritionLines(nutrition.ingredients),
						measurementSystem = measurementSystem,
					)
				} else {
					NutritionFactsBasisSelector(
						selectedBasis = basis,
						onBasisChange = { selected -> basis = selected },
						hasPerServing = nutrition.perServing?.hasMacroNutrients() == true,
						hasPer100Grams = nutrition.per100Grams?.hasMacroNutrients() == true,
					)

					val summary = nutrition.summaryForBasis(basis)
					NutritionFactsLabelContent(
						summary = summary,
						coverageText = nutrition.recipeTotals.coverageCopy(),
						showUsdaAttribution = nutrition.recipeTotals.shouldShowUsdaAttribution(),
						servingDescription = when (basis) {
							NutritionFactsBasis.PER_SERVING -> nutrition.servingDescription
							else -> null
						},
						basisLabel = basis.displayLabel(),
						measurementSystem = measurementSystem,
					)
				}
			}
		}
	}
}

@Composable
private fun NutritionFactsBasisSelector(
	selectedBasis: NutritionFactsBasis,
	onBasisChange: (NutritionFactsBasis) -> Unit,
	hasPerServing: Boolean,
	hasPer100Grams: Boolean,
) {
	Row(
		horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
	) {
		FilterChip(
			selected = selectedBasis == NutritionFactsBasis.RECIPE_TOTAL,
			onClick = { onBasisChange(NutritionFactsBasis.RECIPE_TOTAL) },
			label = { Text(text = "Recipe") },
		)
		FilterChip(
			selected = selectedBasis == NutritionFactsBasis.PER_SERVING,
			onClick = { onBasisChange(NutritionFactsBasis.PER_SERVING) },
			enabled = hasPerServing,
			label = { Text(text = "Per serving") },
		)
		FilterChip(
			selected = selectedBasis == NutritionFactsBasis.PER_100_GRAMS,
			onClick = { onBasisChange(NutritionFactsBasis.PER_100_GRAMS) },
			enabled = hasPer100Grams,
			label = { Text(text = "Per 100 g") },
		)
	}
}

@Composable
private fun NutritionFactsLabelContent(
	summary: NutritionSummary,
	coverageText: String?,
	showUsdaAttribution: Boolean,
	servingDescription: String?,
	basisLabel: String,
	measurementSystem: MeasurementSystem,
) {
	Column(
		modifier = Modifier.fillMaxWidth(),
		verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
	) {
		Text(
			text = basisLabel,
			style = PurecipesTheme.typography.labelLarge,
			color = PurecipesTheme.colorScheme.onSurfaceVariant,
		)
		servingDescription?.let { description ->
			Text(
				text = description,
				style = PurecipesTheme.typography.bodySmall,
				color = PurecipesTheme.colorScheme.onSurfaceVariant,
			)
		}
		coverageText?.let { coverage ->
			Text(
				text = coverage,
				style = PurecipesTheme.typography.bodySmall,
				color = PurecipesTheme.colorScheme.onSurfaceVariant,
			)
		}
		if (showUsdaAttribution) {
			Text(
				text = USDA_NUTRITION_ATTRIBUTION,
				style = PurecipesTheme.typography.bodySmall,
				color = PurecipesTheme.colorScheme.onSurfaceVariant,
			)
		}

		NutritionFactsThickDivider()

		summary.calories?.let { calories ->
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.SpaceBetween,
				verticalAlignment = Alignment.Bottom,
			) {
				Text(
					text = "Calories",
					style = PurecipesTheme.typography.headlineSmall,
					fontWeight = FontWeight.Bold,
				)
				Text(
					text = "${calories.roundToDisplayInt()}",
					style = PurecipesTheme.typography.headlineSmall,
					fontWeight = FontWeight.Bold,
				)
			}
		}

		NutritionFactsThickDivider()

		NutritionFactsMacroRows(
			summary = summary,
			measurementSystem = measurementSystem,
		)
	}
}

@Composable
private fun IngredientNutritionList(
	ingredients: IngredientNutritionLines,
	measurementSystem: MeasurementSystem,
) {
	if (ingredients.items.isEmpty()) {
		Text(
			text = "No ingredient breakdown is stored for this recipe yet.",
			style = PurecipesTheme.typography.bodyMedium,
			color = PurecipesTheme.colorScheme.onSurfaceVariant,
		)
		return
	}

	Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m)) {
		ingredients.items.forEach { line ->
			IngredientNutritionCard(
				line = line,
				measurementSystem = measurementSystem,
			)
		}
	}
}

@Composable
private fun IngredientNutritionCard(
	line: IngredientNutritionLine,
	measurementSystem: MeasurementSystem,
) {
	Column(
		modifier = Modifier.fillMaxWidth(),
		verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.xs),
	) {
		Text(
			text = line.displayName(),
			style = PurecipesTheme.typography.titleSmall,
			fontWeight = FontWeight.SemiBold,
		)
		line.foodDisplayName?.let { foodName ->
			Text(
				text = "Matched: $foodName",
				style = PurecipesTheme.typography.bodySmall,
				color = PurecipesTheme.colorScheme.onSurfaceVariant,
			)
		}
		line.grams?.let { grams ->
			Text(
				text = "${grams.roundToDisplay()} g estimated",
				style = PurecipesTheme.typography.bodySmall,
				color = PurecipesTheme.colorScheme.onSurfaceVariant,
			)
		}
		if (!line.isMatched) {
			Text(
				text = "Not matched to a food item yet",
				style = PurecipesTheme.typography.bodySmall,
				color = PurecipesTheme.colorScheme.onSurfaceVariant,
			)
		} else if (line.contribution.hasMacroNutrients()) {
			NutritionFactsMacroRows(
				summary = line.contribution,
				measurementSystem = measurementSystem,
			)
		} else {
			line.per100Grams?.let { per100 ->
				Text(
					text = "Per 100 g reference",
					style = PurecipesTheme.typography.labelMedium,
				)
				NutritionFactsMacroRows(
					summary = per100,
					measurementSystem = measurementSystem,
				)
			}
		}
		NutritionFactsThinDivider()
	}
}

@Composable
private fun NutritionFactsMacroRows(
	summary: NutritionSummary,
	measurementSystem: MeasurementSystem,
) {
	Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.xs)) {
		summary.protein?.let { protein ->
			NutritionFactsMacroRow(label = "Protein", value = "${protein.roundToDisplay()} g")
		}
		summary.carbohydrates?.let { carbohydrates ->
			NutritionFactsMacroRow(label = "Carbohydrates", value = "${carbohydrates.roundToDisplay()} g")
		}
		summary.fat?.let { fat ->
			NutritionFactsMacroRow(label = "Fat", value = "${fat.roundToDisplay()} g")
		}
		summary.fiber?.let { fiber ->
			NutritionFactsMacroRow(label = "Fibre", value = "${fiber.roundToDisplay()} g")
		}
		summary.sugar?.let { sugar ->
			NutritionFactsMacroRow(label = "Sugar", value = "${sugar.roundToDisplay()} g")
		}
		summary.sodium?.let { sodium ->
			val sodiumDisplay = formatSodiumForDisplay(
				sodiumMg = sodium,
				measurementSystem = measurementSystem,
			)
			NutritionFactsMacroRow(label = sodiumDisplay.label, value = sodiumDisplay.value)
		}
	}
}

@Composable
private fun NutritionFactsMacroRow(label: String, value: String) {
	Column(modifier = Modifier.fillMaxWidth()) {
		NutritionFactsThinDivider()
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
		) {
			Text(
				text = label,
				style = PurecipesTheme.typography.bodySmall,
			)
			Text(
				text = value,
				style = PurecipesTheme.typography.bodySmall,
			)
		}
	}
}

@Composable
private fun NutritionFactsThickDivider() {
	HorizontalDivider(
		modifier = Modifier
			.fillMaxWidth()
			.height(NUTRITION_FACTS_THICK_DIVIDER_DP.dp),
		thickness = NUTRITION_FACTS_THICK_DIVIDER_DP.dp,
		color = PurecipesTheme.colorScheme.onSurface,
	)
}

@Composable
private fun NutritionFactsThinDivider() {
	HorizontalDivider(
		modifier = Modifier.fillMaxWidth(),
		thickness = NUTRITION_FACTS_THIN_DIVIDER_DP.dp,
		color = PurecipesTheme.colorScheme.outlineVariant,
	)
}

private fun RecipeNutrition.summaryForBasis(basis: NutritionFactsBasis): NutritionSummary =
	when (basis) {
		NutritionFactsBasis.RECIPE_TOTAL -> recipeTotals
		NutritionFactsBasis.PER_SERVING -> perServing ?: recipeTotals
		NutritionFactsBasis.PER_100_GRAMS -> per100Grams ?: recipeTotals
	}

private fun NutritionFactsBasis.displayLabel(): String =
	when (this) {
		NutritionFactsBasis.RECIPE_TOTAL -> "Amount per recipe"
		NutritionFactsBasis.PER_SERVING -> "Amount per serving"
		NutritionFactsBasis.PER_100_GRAMS -> "Amount per 100 g"
	}

private fun IngredientNutritionLine.displayName(): String =
	parsedName?.takeIf { name -> name.isNotBlank() } ?: rawText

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
private const val NUTRITION_FACTS_THICK_DIVIDER_DP = 4
private const val NUTRITION_FACTS_THIN_DIVIDER_DP = 1
