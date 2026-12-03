package app.purecipes.feature.library.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.navigation.AppDestinationInstaller
import app.purecipes.feature.navigation.AppNavHost
import app.purecipes.shared.ui.navigation.PostLoginAction
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

@Inject
@ContributesIntoSet(AppScope::class)
internal class LibraryDestinationInstaller : AppDestinationInstaller {

	override fun install(scope: EntryProviderScope<NavKey>, host: AppNavHost) {
		with(scope) {
			installLibraryFlow(
				sessionKey = host.sessionKey,
				onRecipeSelect = host::onRecipeSelected,
				onCookbookSelect = host::onCookbookSelect,
				onCookbookImportSuccess = host::onCookbookImportSuccess,
				onCreateRecipe = host::onCreateRecipe,
				onEditCreatedRecipe = host::onEditCreatedRecipe,
				onRequestLogIn = { host.onRequestLogIn(PostLoginAction.OpenFavoritesMyRecipes) },
			)
			installCookbookDetailFlow(
				sessionKey = host.sessionKey,
				onRecipeSelect = host::onRecipeSelected,
				onBack = { host.onBack() },
			)
		}
	}
}
