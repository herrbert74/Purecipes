package app.purecipes.feature.auth.ui.authentication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.purecipes.shared.ui.component.atom.PurecipesButtonDefaults
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveButton

@Composable
internal fun PreviewAuthenticationProviderButtons() {
	Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s)) {
		AdaptiveButton(
			modifier = Modifier
				.fillMaxWidth()
				.defaultMinSize(minHeight = PurecipesButtonDefaults.providerButtonHeight),
			onClick = {},
			enabled = false,
			colors = ButtonDefaults.filledTonalButtonColors(),
			elevation = ButtonDefaults.filledTonalButtonElevation(),
		) {
			Text(text = "Continue with Google")
		}
		AdaptiveButton(
			modifier = Modifier
				.fillMaxWidth()
				.defaultMinSize(minHeight = PurecipesButtonDefaults.providerButtonHeight),
			onClick = {},
			enabled = false,
			colors = ButtonDefaults.filledTonalButtonColors(),
			elevation = ButtonDefaults.filledTonalButtonElevation(),
		) {
			Text(text = "Continue with Apple")
		}
		AdaptiveButton(
			modifier = Modifier
				.fillMaxWidth()
				.defaultMinSize(minHeight = PurecipesButtonDefaults.providerButtonHeight),
			onClick = {},
			enabled = false,
			colors = ButtonDefaults.filledTonalButtonColors(),
			elevation = ButtonDefaults.filledTonalButtonElevation(),
		) {
			Text(text = "Continue with Facebook")
		}
	}
}
