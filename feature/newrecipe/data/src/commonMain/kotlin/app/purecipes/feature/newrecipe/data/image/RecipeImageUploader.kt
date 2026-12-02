package app.purecipes.feature.newrecipe.data.image

import app.purecipes.base.kotlin.result.Outcome

interface RecipeImageUploader {
	suspend fun upload(image: RecipeImageUpload): Outcome<String>
}
