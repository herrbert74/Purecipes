package app.purecipes.feature.recipedetails.ui

import androidx.compose.runtime.Composable
import app.purecipes.shared.domain.model.MeasurementSystem
import app.purecipes.shared.domain.model.RecipeNutrition
import app.purecipes.shared.ui.component.organism.NutritionFactsDialog

@Composable
internal fun RecipeDetailsNutritionOverlay(
	nutrition: RecipeNutrition?,
	showDialog: Boolean,
	onDismiss: () -> Unit,
	measurementSystem: MeasurementSystem = MeasurementSystem.METRIC,
) {
	if (showDialog) {
		nutrition?.let { data ->
			NutritionFactsDialog(
				nutrition = data,
				onDismiss = onDismiss,
				measurementSystem = measurementSystem,
			)
		}
	}
}
