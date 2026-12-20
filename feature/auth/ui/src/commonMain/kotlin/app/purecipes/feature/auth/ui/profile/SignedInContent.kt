package app.purecipes.feature.auth.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.feature.analytics.domain.model.ConsentState
import app.purecipes.feature.auth.domain.model.AuthProvider
import app.purecipes.feature.auth.domain.model.AuthUser
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.component.atom.PurecipesTextButton
import app.purecipes.shared.ui.component.molecule.AdaptiveScreenTopBar
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveButton
import com.mohamedrejeb.calf.ui.dialog.AdaptiveAlertDialog
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosActionStyle
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold
import com.mohamedrejeb.calf.ui.progress.AdaptiveCircularProgressIndicator

@Composable
internal fun SignedInContent(
	consentState: ConsentState,
	user: AuthUser,
	isBusy: Boolean,
	onManagePrivacySettings: () -> Unit,
	onSignOut: () -> Unit,
	onDeleteAccount: () -> Unit,
) {
	var showDeleteAccountDialog by remember { mutableStateOf(false) }
	Box {
		Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m)) {
			ProfileHeader(user = user)
			HorizontalDivider()
			Column(verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s)) {
				AssistChip(
					onClick = {},
					label = { Text(text = user.provider.name.lowercase().replaceFirstChar { it.titlecase() }) },
				)
			}
			HorizontalDivider()
			PrivacySettingsContent(
				consentState = consentState,
				onManagePrivacySettings = onManagePrivacySettings,
			)
			AdaptiveButton(
				modifier = Modifier.fillMaxWidth(),
				onClick = onSignOut,
				enabled = !isBusy,
			) {
				if (isBusy) {
					AdaptiveCircularProgressIndicator(
						modifier = Modifier.size(PurecipesTheme.space.m),
						strokeWidth = PurecipesTheme.space.quark,
					)
				} else {
					Text(text = "Sign out")
				}
			}
			PurecipesTextButton(
				text = "Delete account",
				onClick = { showDeleteAccountDialog = true },
				enabled = !isBusy,
				modifier = Modifier
					.fillMaxWidth()
					.testTag(DELETE_ACCOUNT_BUTTON_TAG),
			)
		}
		if (showDeleteAccountDialog) {
			AdaptiveAlertDialog(
				onConfirm = {
					showDeleteAccountDialog = false
					onDeleteAccount()
				},
				onDismiss = { showDeleteAccountDialog = false },
				confirmText = "Delete",
				dismissText = "Cancel",
				title = "Delete account?",
				text = "This permanently removes your account and signs you out. This cannot be undone.",
				materialConfirmButton = {
					PurecipesButton(
						text = "Delete",
						onClick = {
							showDeleteAccountDialog = false
							onDeleteAccount()
						},
						enabled = !isBusy,
					)
				},
				materialDismissButton = {
					PurecipesTextButton(
						text = "Cancel",
						onClick = { showDeleteAccountDialog = false },
					)
				},
				iosConfirmButtonStyle = AlertDialogIosActionStyle.Destructive,
				modifier = Modifier.testTag(DELETE_ACCOUNT_DIALOG_TAG),
			)
		}
	}
}

private val signedInPreviewUser = AuthUser(
	id = "preview-user",
	email = "taylor@example.com",
	displayName = "Taylor Example",
	firstName = "Taylor",
	familyName = "Example",
	profileImageUrl = null,
	provider = AuthProvider.GOOGLE,
)

@Preview(
	name = "Signed in content light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun SignedInContentLightPreview() {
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
				SignedInContent(
					consentState = ConsentState.REQUIRED,
					user = signedInPreviewUser,
					isBusy = false,
					onManagePrivacySettings = {},
					onSignOut = {},
					onDeleteAccount = {},
				)
			}
		}
	}
}

@Preview(
	name = "Signed in content busy light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun SignedInContentBusyPreview() {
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
				SignedInContent(
					consentState = ConsentState.OBTAINED,
					user = signedInPreviewUser,
					isBusy = true,
					onManagePrivacySettings = {},
					onSignOut = {},
					onDeleteAccount = {},
				)
			}
		}
	}
}
