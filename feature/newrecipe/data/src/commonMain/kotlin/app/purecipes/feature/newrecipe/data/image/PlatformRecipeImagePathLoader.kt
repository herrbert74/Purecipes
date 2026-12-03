package app.purecipes.feature.newrecipe.data.image

import app.purecipes.base.kotlin.result.Outcome
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(AppScope::class)
internal class PlatformRecipeImagePathLoader : RecipeImagePathLoader {
	override suspend fun load(path: String): Outcome<RecipeImageUpload> = readRecipeImageUpload(path)
}
