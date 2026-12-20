package app.purecipes.umbrella

import app.purecipes.feature.main.ui.MainScreen
import com.mohamedrejeb.calf.ui.navigation.AdaptiveBarHostUIViewController
import dev.zacsweers.metro.createGraph
import platform.UIKit.UIViewController

class RecipeSearchViewControllerFactory {

	fun make(): UIViewController {
		val graph = createGraph<IosAppGraph>()
		IosIncomingLinkHandler.install(graph.deliverIncomingLinkUseCase)
		return AdaptiveBarHostUIViewController(
			configure = {
				enforceStrictPlistSanityCheck = false
			},
		) {
			MainScreen(
				metroViewModelFactory = graph.metroViewModelFactory,
			)
		}
	}
}
