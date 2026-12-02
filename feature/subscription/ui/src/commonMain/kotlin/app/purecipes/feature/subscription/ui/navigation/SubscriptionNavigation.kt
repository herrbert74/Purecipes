package app.purecipes.feature.subscription.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.navigation.PaywallDestination
import app.purecipes.feature.subscription.ui.PaywallScreen
import app.purecipes.shared.ui.navigation.Navigator

fun EntryProviderScope<NavKey>.installSubscriptionFlow(
	navigator: Navigator,
) {
	entry<PaywallDestination> { destination ->
		PaywallScreen(
			feature = destination.feature,
			origin = destination.origin,
			onBack = { navigator.back() },
			modifier = Modifier.fillMaxSize(),
		)
	}
}
