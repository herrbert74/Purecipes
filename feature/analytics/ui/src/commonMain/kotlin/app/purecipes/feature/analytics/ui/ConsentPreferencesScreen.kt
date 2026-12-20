package app.purecipes.feature.analytics.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import app.purecipes.feature.analytics.domain.model.toDisplayText
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.component.molecule.AdaptiveScreenTopBar
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold
import dev.zacsweers.metrox.viewmodel.metroViewModel

@Composable
fun ConsentPreferencesScreen(
	modifier: Modifier = Modifier,
	viewModel: ConsentViewModel = metroViewModel(),
) {
	val consentState by viewModel.consentState.collectAsState()

	AdaptiveScaffold(
		modifier = modifier.fillMaxSize(),
		topBar = {
			AdaptiveScreenTopBar(title = "Privacy")
		},
	) { innerPadding ->
		Column(
			modifier = Modifier
				.fillMaxSize()
				.padding(innerPadding)
				.padding(PurecipesTheme.space.m),
			verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
		) {
			Text(
				text = consentState.toDisplayText(),
				style = PurecipesTheme.typography.bodyLarge,
			)
			PurecipesButton(
				text = "Manage privacy settings",
				onClick = viewModel::onManagePrivacySettingsClick,
			)
		}
	}
}
