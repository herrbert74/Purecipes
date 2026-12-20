package app.purecipes.feature.settings.ui.about

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.purecipes.shared.ui.component.molecule.AdaptiveScreenTopBar
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold

@Composable
fun LicensesScreen(
	onBack: () -> Unit,
	modifier: Modifier = Modifier,
) {
	AdaptiveScaffold(
		modifier = modifier.fillMaxSize(),
		topBar = {
			AdaptiveScreenTopBar(
				title = "Open Source Licenses",
				onBack = onBack,
			)
		},
	) { innerPadding ->
		LibrariesList(
			modifier = Modifier
				.fillMaxSize()
				.padding(innerPadding),
		)
	}
}
