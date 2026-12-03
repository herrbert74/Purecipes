package app.purecipes.feature.settings.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.analytics.domain.model.AnalyticsOrigin
import app.purecipes.feature.analytics.domain.model.AnalyticsPremiumFeature
import app.purecipes.feature.navigation.AboutDestination
import app.purecipes.feature.navigation.AccountSettingsDestination
import app.purecipes.feature.navigation.LicensesDestination
import app.purecipes.feature.navigation.PaywallDestination
import app.purecipes.feature.settings.ui.SettingsScreen
import app.purecipes.feature.settings.ui.about.AboutScreen
import app.purecipes.feature.settings.ui.about.LicensesScreen
import app.purecipes.shared.ui.navigation.Navigator

fun EntryProviderScope<NavKey>.installSettingsFlow(
	navigator: Navigator,
) {
	entry<AccountSettingsDestination> {
		SettingsScreen(
			onBack = { navigator.back() },
			onOpenPaywall = {
				navigator.push(
					PaywallDestination(
						feature = AnalyticsPremiumFeature.SETTINGS_PAYWALL,
						origin = AnalyticsOrigin.SETTINGS.value,
					),
				)
			},
			onOpenAbout = { navigator.push(AboutDestination) },
			modifier = Modifier.fillMaxSize(),
		)
	}
	entry<AboutDestination> {
		AboutScreen(
			onBack = { navigator.back() },
			onOpenLicenses = { navigator.push(LicensesDestination) },
			modifier = Modifier.fillMaxSize(),
		)
	}
	entry<LicensesDestination> {
		LicensesScreen(
			onBack = { navigator.back() },
			modifier = Modifier.fillMaxSize(),
		)
	}
}
