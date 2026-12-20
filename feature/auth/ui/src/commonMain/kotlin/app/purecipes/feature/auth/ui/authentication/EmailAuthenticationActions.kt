package app.purecipes.feature.auth.ui.authentication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.component.atom.PurecipesButtonDefaults
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveButton

@Composable
internal fun EmailAuthenticationActions(
	onSignInClick: () -> Unit,
	onCreateAccountClick: () -> Unit,
) {
	Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s)) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
			verticalAlignment = Alignment.CenterVertically,
		) {
			HorizontalDivider(modifier = Modifier.weight(1f))
			Text(
				text = "or use email",
				style = PurecipesTheme.typography.bodyMedium,
				color = PurecipesTheme.colorScheme.onSurfaceVariant,
			)
			HorizontalDivider(modifier = Modifier.weight(1f))
		}
		AdaptiveButton(
			modifier = Modifier
				.fillMaxWidth()
				.defaultMinSize(minHeight = PurecipesButtonDefaults.providerButtonHeight)
				.testTag(AUTH_SIGN_IN_WITH_EMAIL_TAG),
			onClick = onSignInClick,
			colors = ButtonDefaults.filledTonalButtonColors(),
			elevation = ButtonDefaults.filledTonalButtonElevation(),
		) {
			Text(text = "Sign in with email")
		}
		AdaptiveButton(
			modifier = Modifier
				.fillMaxWidth()
				.defaultMinSize(minHeight = PurecipesButtonDefaults.providerButtonHeight)
				.testTag(AUTH_CREATE_ACCOUNT_WITH_EMAIL_TAG),
			onClick = onCreateAccountClick,
			colors = ButtonDefaults.filledTonalButtonColors(),
			elevation = ButtonDefaults.filledTonalButtonElevation(),
		) {
			Text(text = "Create account with email")
		}
	}
}

@Preview(
	name = "Email authentication actions light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun EmailAuthenticationActionsLightPreview() {
	PurecipesTheme(darkTheme = false) {
		Column(modifier = Modifier.padding(PurecipesTheme.space.l)) {
			EmailAuthenticationActions(
				onSignInClick = {},
				onCreateAccountClick = {},
			)
		}
	}
}
