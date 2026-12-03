package app.purecipes.feature.search.ui.navigation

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
internal class SearchDestinationInstaller : AppDestinationInstaller {

	override fun install(scope: EntryProviderScope<NavKey>, host: AppNavHost) {
		with(scope) {
			installSearchFlow(
				isSignedIn = host.isSignedIn,
				sessionKey = host.sessionKey,
				onRecipeSelect = host::onRecipeSelected,
				onRequestLogInForFilters = { host.onRequestLogIn(PostLoginAction.OpenSearchFilters) },
				onOpenPaywall = { feature ->
					host.onOpenPaywall(feature = feature, origin = AnalyticsOrigin.SEARCH.value)
				},
				onCloseSearch = { host.navigator.back() },
			)
		}
	}
}
