package app.purecipes.feature.featurerequests.ui.navigation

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
internal class FeatureRequestsDestinationInstaller : AppDestinationInstaller {

	override fun install(scope: EntryProviderScope<NavKey>, host: AppNavHost) {
		with(scope) {
			installFeatureRequestsFlow(
				navigator = host.navigator,
				sessionKey = host.sessionKey,
				onRequestLogIn = { host.onRequestLogIn(PostLoginAction.OpenFeatureRequests) },
				onClosed = host::markHomeFeedStale,
			)
		}
	}
}
