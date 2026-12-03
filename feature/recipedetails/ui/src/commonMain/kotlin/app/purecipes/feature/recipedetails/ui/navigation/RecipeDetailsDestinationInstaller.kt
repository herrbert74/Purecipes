package app.purecipes.feature.recipedetails.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.navigation.AppDestinationInstaller
import app.purecipes.feature.navigation.AppNavHost
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

@Inject
@ContributesIntoSet(AppScope::class)
internal class RecipeDetailsDestinationInstaller : AppDestinationInstaller {

	override fun install(scope: EntryProviderScope<NavKey>, host: AppNavHost) {
		with(scope) {
			installRecipeDetailsFlow(
				navigator = host.navigator,
				canManageFavorites = host.canManageFavorites,
				sessionKey = host.sessionKey,
				onStartCooking = host::onStartCooking,
				onOpenMeasurementPreferences = host::onOpenSettings,
			)
		}
	}
}
