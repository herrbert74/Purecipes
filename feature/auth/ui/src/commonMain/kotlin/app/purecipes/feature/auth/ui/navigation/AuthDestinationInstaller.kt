package app.purecipes.feature.auth.ui.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import app.purecipes.feature.navigation.AppDestinationInstaller
import app.purecipes.feature.navigation.AppNavHost
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject

@Inject
@ContributesIntoSet(AppScope::class)
internal class AuthDestinationInstaller : AppDestinationInstaller {

	override fun install(scope: EntryProviderScope<NavKey>, host: AppNavHost) {
		with(scope) {
			installAuthFlow(
				navigator = host.navigator,
				googleWebClientId = host.googleWebClientId,
				onOpenSettings = host::onOpenSettings,
				onNavigateToEmailRegistration = host::onOpenEmailRegistration,
				onNavigateToSignIn = host::onOpenEmailSignIn,
				onRegistrationSuccess = host::onRegistrationSuccess,
			)
		}
	}
}
