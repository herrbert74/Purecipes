package app.purecipes.feature.newrecipe.data.image

import app.purecipes.base.kotlin.result.Failure
import app.purecipes.base.kotlin.result.Outcome
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok

data class RecipeImageUpload(
	val bytes: ByteArray,
	val fileName: String,
	val contentType: String,
)

expect suspend fun readRecipeImageUpload(path: String): Outcome<RecipeImageUpload>

internal fun recipeImageFailure(message: String): Outcome<RecipeImageUpload> = Err(Failure.ServerError(message))

internal fun recipeImageSuccess(image: RecipeImageUpload): Outcome<RecipeImageUpload> = Ok(image)

internal fun normalizeRecipeImagePath(path: String): String = path.removePrefix("file://")

internal fun recipeImageFileName(path: String): String {
	return path
		.substringAfterLast('/')
		.substringAfterLast('\\')
		.substringBefore('?')
		.ifBlank { "recipe-image.jpg" }
}

internal fun recipeImageContentType(fileName: String): String {
	return when (fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()) {
		"jpg", "jpeg" -> "image/jpeg"
		"png" -> "image/png"
		"webp" -> "image/webp"
		"gif" -> "image/gif"
		else -> "image/jpeg"
	}
}
