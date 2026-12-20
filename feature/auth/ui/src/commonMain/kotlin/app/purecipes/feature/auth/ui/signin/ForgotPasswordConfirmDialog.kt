package app.purecipes.feature.auth.ui.signin

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.component.atom.PurecipesTextButton
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.dialog.AdaptiveAlertDialog

@Composable
internal fun ForgotPasswordConfirmDialog(
	email: String,
	onDismiss: () -> Unit,
	onConfirm: () -> Unit,
) {
	AdaptiveAlertDialog(
		onConfirm = onConfirm,
		onDismiss = onDismiss,
		confirmText = "Send email",
		dismissText = "Cancel",
		title = "Reset password?",
		text = "Send a password reset email to $email?",
		materialConfirmButton = {
			PurecipesButton(
				text = "Send email",
				onClick = onConfirm,
				modifier = Modifier.testTag(SIGN_IN_FORGOT_PASSWORD_DIALOG_CONFIRM_TAG),
			)
		},
		materialDismissButton = {
			PurecipesTextButton(
				text = "Cancel",
				onClick = onDismiss,
				modifier = Modifier.testTag(SIGN_IN_FORGOT_PASSWORD_DIALOG_DISMISS_TAG),
			)
		},
		modifier = Modifier.testTag(SIGN_IN_FORGOT_PASSWORD_DIALOG_TAG),
	)
}

@Preview(
	name = "Forgot password confirm dialog light",
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun ForgotPasswordConfirmDialogLightPreview() {
	PurecipesTheme(darkTheme = false) {
		ForgotPasswordConfirmDialog(
			email = "taylor@example.com",
			onDismiss = {},
			onConfirm = {},
		)
	}
}

@Preview(
	name = "Forgot password confirm dialog dark",
	showBackground = true,
	backgroundColor = 0xFF121212,
)
@Composable
private fun ForgotPasswordConfirmDialogDarkPreview() {
	PurecipesTheme(darkTheme = true) {
		ForgotPasswordConfirmDialog(
			email = "taylor@example.com",
			onDismiss = {},
			onConfirm = {},
		)
	}
}
