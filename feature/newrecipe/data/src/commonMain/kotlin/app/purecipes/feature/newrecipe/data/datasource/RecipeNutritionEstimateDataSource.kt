package app.purecipes.feature.newrecipe.data.datasource

import app.purecipes.base.kotlin.result.Outcome
import app.purecipes.shared.domain.model.NutritionSummary

interface RecipeNutritionEstimateDataSource {

	interface Remote {

		suspend fun estimateRecipeNutrition(ingredients: List<String>): Outcome<NutritionSummary?>
	}
}
