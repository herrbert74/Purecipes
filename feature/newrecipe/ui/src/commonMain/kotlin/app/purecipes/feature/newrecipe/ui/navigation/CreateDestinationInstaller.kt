package app.purecipes.feature.newrecipe.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.analytics.domain.model.AnalyticsOrigin
import app.purecipes.feature.navigation.AppDestinationInstaller
import app.purecipes.feature.navigation.AppNavHost
import app.purecipes.shared.ui.navigation.PostLoginAction
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

@Inject
@ContributesIntoSet(AppScope::class)
internal class CreateDestinationInstaller : AppDestinationInstaller {

	override fun install(scope: EntryProviderScope<NavKey>, host: AppNavHost) {
		with(scope) {
			installCreateFlow(
				navigator = host.navigator,
				canUploadRecipes = host.canManageFavorites,
				onSaveSuccess = host::onRecipeSaveSuccess,
				onRequestLogIn = { host.onRequestLogIn(PostLoginAction.OpenCreate) },
				onOpenPaywall = { feature ->
					host.onOpenPaywall(feature = feature, origin = AnalyticsOrigin.CREATE_RECIPE.value)
				},
			)
		}
	}
}
