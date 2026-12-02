package app.purecipes.feature.newrecipe.data.image

import app.purecipes.base.kotlin.result.Outcome

interface RecipeImagePathLoader {
	suspend fun load(path: String): Outcome<RecipeImageUpload>
}
