package app.purecipes.feature.cooking.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.navigation.AppDestinationInstaller
import app.purecipes.feature.navigation.AppNavHost
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

@Inject
@ContributesIntoSet(AppScope::class)
internal class CookingDestinationInstaller : AppDestinationInstaller {

	override fun install(scope: EntryProviderScope<NavKey>, host: AppNavHost) {
		with(scope) {
			installCookingFlow(
				navigator = host.navigator,
				canManageFavorites = host.canManageFavorites,
				sessionKey = host.sessionKey,
				onFindMoreRecipes = host::onFindMoreRecipes,
			)
		}
	}
}
