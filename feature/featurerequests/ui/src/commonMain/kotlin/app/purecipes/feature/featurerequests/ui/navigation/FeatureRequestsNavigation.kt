package app.purecipes.feature.featurerequests.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.featurerequests.ui.FeatureRequestDetailScreen
import app.purecipes.feature.featurerequests.ui.FeatureRequestsScreen
import app.purecipes.feature.navigation.FeatureRequestDetailDestination
import app.purecipes.feature.navigation.FeatureRequestsDestination
import app.purecipes.shared.ui.navigation.Navigator

fun EntryProviderScope<NavKey>.installFeatureRequestsFlow(
	navigator: Navigator,
	sessionKey: String?,
	onRequestLogIn: () -> Unit,
	onClosed: () -> Unit,
) {
	entry<FeatureRequestsDestination> {
		FeatureRequestsScreen(
			onBack = {
				onClosed()
				navigator.back()
			},
			onFeatureRequestSelect = { requestId ->
				navigator.push(FeatureRequestDetailDestination(requestId = requestId))
			},
			modifier = Modifier.fillMaxSize(),
			sessionKey = sessionKey,
			onRequestLogIn = onRequestLogIn,
		)
	}
	entry<FeatureRequestDetailDestination> { destination ->
		FeatureRequestDetailScreen(
			requestId = destination.requestId,
			onBack = { navigator.back() },
			modifier = Modifier.fillMaxSize(),
		)
	}
}
