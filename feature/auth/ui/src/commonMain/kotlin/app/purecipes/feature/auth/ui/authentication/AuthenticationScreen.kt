package app.purecipes.feature.auth.ui.authentication

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.feature.analytics.domain.model.ConsentState
import app.purecipes.feature.auth.domain.model.AppleAuthenticationProfile
import app.purecipes.feature.auth.domain.model.AuthenticationState
import app.purecipes.feature.auth.domain.model.GoogleAuthenticationProfile
import app.purecipes.feature.auth.ui.authentication.button.InitializeGoogleAuthenticationProvider
import app.purecipes.feature.auth.ui.profile.SignedInContent
import app.purecipes.shared.ui.component.atom.ErrorText
import app.purecipes.shared.ui.component.atom.headingSemantics
import app.purecipes.shared.ui.component.atom.includeInParentAccessibilityContainer
import app.purecipes.shared.ui.component.molecule.AdaptiveScreenTopBar
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold
import com.mohamedrejeb.calf.ui.navigation.UIKitUIBarButtonItem
import com.mohamedrejeb.calf.ui.uikit.UIKitImage
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.open_settings

@Composable
fun AuthenticationScreen(
	onOpenSettings: () -> Unit,
	onNavigateToEmailRegistration: () -> Unit,
	onNavigateToSignIn: () -> Unit,
	googleWebClientId: String?,
	modifier: Modifier = Modifier,
	viewModel: AuthenticationViewModel = metroViewModel(),
	initializeGoogleAuthenticationProvider: @Composable (String?) -> Unit =
		{ InitializeGoogleAuthenticationProvider(it) },
	authenticationProviderButtons: @Composable (
		isGoogleConfigured: Boolean,
		onAppleSignInResult: (Result<AppleAuthenticationProfile?>) -> Unit,
		onFacebookSignInResult: (String?, String?, String, String?) -> Unit,
		onGoogleSignInResult: (Result<GoogleAuthenticationProfile?>) -> Unit,
		onGoogleUnavailableClick: () -> Unit,
	) -> Unit = {
			isGoogleConfigured,
			onAppleSignInResult,
			onFacebookSignInResult,
			onGoogleSignInResult,
			onGoogleUnavailableClick,
		->
		AuthenticationProviderButtons(
			isGoogleConfigured = isGoogleConfigured,
			onAppleSignInResult = onAppleSignInResult,
			onFacebookSignInResult = onFacebookSignInResult,
			onGoogleSignInResult = onGoogleSignInResult,
			onGoogleUnavailableClick = onGoogleUnavailableClick,
		)
	},
) {
	initializeGoogleAuthenticationProvider(googleWebClientId)
	val consentState by viewModel.consentState.collectAsState()

	AdaptiveScaffold(
		modifier = modifier.fillMaxSize(),
		topBar = {
			AdaptiveScreenTopBar(
				title = "Account",
				titleContent = {
					Text(
						text = "Account",
						modifier = Modifier.testTag(AUTH_SCREEN_TITLE_TAG).headingSemantics(),
					)
				},
				actions = {
					AdaptiveIconButton(onClick = onOpenSettings) {
						Icon(
							imageVector = AppIcons.Settings,
							contentDescription = stringResource(Res.string.open_settings),
						)
					}
				},
				iosTrailingItems = persistentListOf(
					UIKitUIBarButtonItem.image(
						image = UIKitImage.Vector(AppIcons.Settings),
						label = stringResource(Res.string.open_settings),
						onClick = onOpenSettings,
					),
				),
			)
		},
	) { innerPadding ->
		Surface(modifier = Modifier.fillMaxSize()) {
			Column(
				modifier = Modifier
					.fillMaxSize()
					.verticalScroll(rememberScrollState())
					.includeInParentAccessibilityContainer()
					.padding(innerPadding)
					.padding(
						start = PurecipesTheme.space.l,
						top = PurecipesTheme.space.l,
						end = PurecipesTheme.space.l,
						bottom = PurecipesTheme.space.l + PurecipesTheme.bottomBarPadding,
					),
				verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
			) {
				viewModel.message?.let { message ->
					ErrorText(
						text = message,
						modifier = Modifier.testTag(AUTH_ERROR_MESSAGE_TAG),
					)
				}
				when (val state = viewModel.authenticationState) {
					AuthenticationState.SignedOut -> SignedOutContent(
						consentState = consentState,
						isGoogleConfigured = !googleWebClientId.isNullOrBlank(),
						onEmailRegistrationClick = onNavigateToEmailRegistration,
						onSignInClick = onNavigateToSignIn,
						onAppleSignInResult = viewModel::onAppleSignInResult,
						onFacebookSignInResult = viewModel::onFacebookSignInResult,
						onGoogleSignInResult = viewModel::onGoogleSignInResult,
						onManagePrivacySettings = viewModel::onManagePrivacySettingsClick,
						onGoogleUnavailableClick = viewModel::onGoogleUnavailableSelected,
						authenticationProviderButtons = authenticationProviderButtons,
					)

					is AuthenticationState.SignedIn -> SignedInContent(
						consentState = consentState,
						user = state.user,
						isBusy = viewModel.isBusy,
						onManagePrivacySettings = viewModel::onManagePrivacySettingsClick,
						onSignOut = viewModel::signOut,
						onDeleteAccount = viewModel::deleteAccount,
					)
				}
			}
		}
	}
}

@Preview(
	name = "Account screen error light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun AuthenticationScreenErrorPreview() {
	PurecipesTheme(darkTheme = false) {
		AdaptiveScaffold(
			modifier = Modifier.fillMaxSize(),
			topBar = {
				AdaptiveScreenTopBar(title = "Account")
			},
		) { innerPadding ->
			Column(
				modifier = Modifier
					.fillMaxSize()
					.verticalScroll(rememberScrollState())
					.includeInParentAccessibilityContainer()
					.padding(innerPadding)
					.padding(PurecipesTheme.space.l),
				verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
			) {
				ErrorText(text = "Google sign-in is not configured on this build.")
				SignedOutContent(
					consentState = ConsentState.OBTAINED,
					isGoogleConfigured = false,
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
