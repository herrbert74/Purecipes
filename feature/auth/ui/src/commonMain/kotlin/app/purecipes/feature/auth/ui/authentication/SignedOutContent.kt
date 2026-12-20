package app.purecipes.feature.auth.ui.authentication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.feature.analytics.domain.model.ConsentState
import app.purecipes.feature.auth.domain.model.AppleAuthenticationProfile
import app.purecipes.feature.auth.domain.model.GoogleAuthenticationProfile
import app.purecipes.feature.auth.ui.profile.PrivacySettingsContent
import app.purecipes.shared.ui.component.molecule.AdaptiveScreenTopBar
import app.purecipes.shared.ui.component.organism.BrandMomentHeader
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold

@Composable
internal fun SignedOutContent(
	consentState: ConsentState,
	isGoogleConfigured: Boolean,
	onEmailRegistrationClick: () -> Unit,
	onSignInClick: () -> Unit,
	onAppleSignInResult: (Result<AppleAuthenticationProfile?>) -> Unit,
	onFacebookSignInResult: (String?, String?, String, String?) -> Unit,
	onGoogleSignInResult: (Result<GoogleAuthenticationProfile?>) -> Unit,
	onManagePrivacySettings: () -> Unit,
	onGoogleUnavailableClick: () -> Unit,
	authenticationProviderButtons: @Composable (
		isGoogleConfigured: Boolean,
		onAppleSignInResult: (Result<AppleAuthenticationProfile?>) -> Unit,
		onFacebookSignInResult: (String?, String?, String, String?) -> Unit,
		onGoogleSignInResult: (Result<GoogleAuthenticationProfile?>) -> Unit,
		onGoogleUnavailableClick: () -> Unit,
	) -> Unit,
) {
	Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m)) {
		BrandMomentHeader(
			icon = AppIcons.Favorite,
			iconContentDescription = "Account",
			title = "Your kitchen, saved",
			description = "Sign in or create an account.",
		)
		authenticationProviderButtons(
			isGoogleConfigured,
			onAppleSignInResult,
			onFacebookSignInResult,
			onGoogleSignInResult,
			onGoogleUnavailableClick,
		)
		EmailAuthenticationActions(
			onSignInClick = onSignInClick,
			onCreateAccountClick = onEmailRegistrationClick,
		)
		HorizontalDivider()
		PrivacySettingsContent(
			consentState = consentState,
			onManagePrivacySettings = onManagePrivacySettings,
		)
	}
}

@Preview(
	name = "Signed out content light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun SignedOutContentLightPreview() {
	PurecipesTheme(darkTheme = false) {
		AdaptiveScaffold(
			modifier = Modifier.fillMaxSize(),
			topBar = {
				AdaptiveScreenTopBar(title = "Account")
			},
		) { innerPadding ->
			Column(
				modifier = Modifier
					.padding(innerPadding)
					.padding(PurecipesTheme.space.l),
			) {
				SignedOutContent(
					consentState = ConsentState.OBTAINED,
					isGoogleConfigured = true,
					onEmailRegistrationClick = {},
					onSignInClick = {},
					onAppleSignInResult = {},
					onFacebookSignInResult = { _, _, _, _ -> },
					onGoogleSignInResult = {},
					onManagePrivacySettings = {},
					onGoogleUnavailableClick = {},
					authenticationProviderButtons = {
							configured,
							onApple,
							onFacebook,
							onGoogle,
							onUnavailable,
						->
						AuthenticationProviderButtons(
							isGoogleConfigured = configured,
							onAppleSignInResult = onApple,
							onFacebookSignInResult = onFacebook,
							onGoogleSignInResult = onGoogle,
							onGoogleUnavailableClick = onUnavailable,
						)
					},
				)
			}
		}
	}
}
