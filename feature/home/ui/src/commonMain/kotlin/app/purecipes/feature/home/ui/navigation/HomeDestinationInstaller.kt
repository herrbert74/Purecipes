package app.purecipes.feature.home.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.navigation.AppDestinationInstaller
import app.purecipes.feature.navigation.AppNavHost
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

@Inject
@ContributesIntoSet(AppScope::class)
internal class HomeDestinationInstaller : AppDestinationInstaller {

	override fun install(scope: EntryProviderScope<NavKey>, host: AppNavHost) {
		with(scope) {
			installHomeFlow(
				sessionKey = host.sessionKey,
				onRecipeSelect = host::onRecipeSelected,
				onOpenShelf = host::onOpenShelf,
				onOpenFeatureRequests = host::onOpenFeatureRequests,
			)
			installHomeShelfFlow(
				sessionKey = host.sessionKey,
				onRecipeSelect = host::onRecipeSelected,
				onBack = { host.onBack() },
			)
		}
	}
}
