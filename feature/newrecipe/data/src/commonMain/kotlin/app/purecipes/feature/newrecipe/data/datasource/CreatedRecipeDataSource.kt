package app.purecipes.feature.newrecipe.data.datasource

import app.purecipes.base.kotlin.result.Outcome
import app.purecipes.feature.newrecipe.domain.model.SaveCreatedRecipeRequest
import app.purecipes.shared.domain.model.RecipeDetails

interface CreatedRecipeDataSource {

	interface Remote {

		suspend fun getCreatedRecipes(): Outcome<List<RecipeDetails>>

		suspend fun saveCreatedRecipe(request: SaveCreatedRecipeRequest): Outcome<RecipeDetails>

		suspend fun deleteCreatedRecipe(recipeId: Int): Outcome<Unit>
	}
}
