package app.purecipes.feature.cooking.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.dialog.AdaptiveAlertDialog
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.cooking_voice_onboarding_confirm
import purecipes.shared.ui.generated.resources.cooking_voice_onboarding_message
import purecipes.shared.ui.generated.resources.cooking_voice_onboarding_title

internal const val COOKING_VOICE_ONBOARDING_DIALOG_TAG = "cookingVoiceOnboardingDialog"
internal const val COOKING_VOICE_ONBOARDING_CONFIRM_TAG = "cookingVoiceOnboardingConfirm"

@Composable
internal fun CookingVoiceOnboardingDialog(
	onConfirm: () -> Unit,
) {
	val confirmText = stringResource(Res.string.cooking_voice_onboarding_confirm)
	val message = stringResource(Res.string.cooking_voice_onboarding_message)
	AdaptiveAlertDialog(
		onConfirm = onConfirm,
		onDismiss = onConfirm,
		confirmText = confirmText,
		dismissText = null,
		title = stringResource(Res.string.cooking_voice_onboarding_title),
		text = message,
		materialConfirmButton = {
			PurecipesButton(
				text = confirmText,
				onClick = onConfirm,
				modifier = Modifier.testTag(COOKING_VOICE_ONBOARDING_CONFIRM_TAG),
			)
		},
		materialText = {
			Text(text = annotatedCookingVoiceCommandText(message))
		},
		modifier = Modifier.testTag(COOKING_VOICE_ONBOARDING_DIALOG_TAG),
	)
}

@Preview(
	name = "Cooking voice onboarding dialog light",
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun CookingVoiceOnboardingDialogLightPreview() {
	PurecipesTheme(darkTheme = false) {
		CookingVoiceOnboardingDialog(onConfirm = {})
	}
}

@Preview(
	name = "Cooking voice onboarding dialog dark",
	showBackground = true,
	backgroundColor = 0xFF121212,
)
@Composable
private fun CookingVoiceOnboardingDialogDarkPreview() {
	PurecipesTheme(darkTheme = true) {
		CookingVoiceOnboardingDialog(onConfirm = {})
	}
}
