package app.purecipes.feature.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey

interface AppDestinationInstaller {
	fun install(scope: EntryProviderScope<NavKey>, host: AppNavHost)
}
