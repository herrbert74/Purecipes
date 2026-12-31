package app.purecipes.feature.cooking.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.component.atom.PurecipesOutlinedButton
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.preview.PurecipesPreviewScaffold
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveIconButton
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.cooking_voice_control_idle_hint
import purecipes.shared.ui.generated.resources.cooking_voice_control_start
import purecipes.shared.ui.generated.resources.cooking_voice_control_stop
import purecipes.shared.ui.generated.resources.cooking_voice_listening_hint
import purecipes.shared.ui.generated.resources.cooking_voice_permission_denied
import purecipes.shared.ui.generated.resources.cooking_voice_permission_denied_permanent
import purecipes.shared.ui.generated.resources.cooking_voice_unavailable
import purecipes.shared.ui.generated.resources.open_settings

internal const val COOKING_VOICE_CONTROL_TOGGLE_TAG = "cookingVoiceControlToggle"
internal const val COOKING_VOICE_CONTROL_LISTENING_TAG = "cookingVoiceControlListening"
internal const val COOKING_VOICE_CONTROL_IDLE_HINT_TAG = "cookingVoiceControlIdleHint"

@Composable
internal fun CookingVoiceControlBar(
	uiState: CookingVoiceControlUiState,
	onToggle: () -> Unit,
	onOpenSettings: () -> Unit,
	modifier: Modifier = Modifier,
	showIdleHint: Boolean = false,
) {
	if (!uiState.isSupported) {
		return
	}
	Column(
		modifier = modifier.fillMaxWidth(),
		verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.xs),
	) {
		Row(
			modifier = Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
			verticalAlignment = Alignment.CenterVertically,
		) {
			AdaptiveIconButton(
				onClick = onToggle,
				modifier = Modifier.testTag(COOKING_VOICE_CONTROL_TOGGLE_TAG),
			) {
				Icon(
					imageVector = AppIcons.Mic,
					contentDescription = stringResource(
						if (uiState.isListening) {
							Res.string.cooking_voice_control_stop
						} else {
							Res.string.cooking_voice_control_start
						},
					),
					tint = if (uiState.isListening) {
						PurecipesTheme.colorScheme.primary
					} else {
						PurecipesTheme.colorScheme.onSurface
					},
				)
			}
			if (uiState.isListening) {
				CookingVoiceListeningIndicator()
			}
		}
		when {
			uiState.isListening -> Text(
				text = annotatedCookingVoiceCommandText(
					stringResource(Res.string.cooking_voice_listening_hint),
				),
				style = PurecipesTheme.typography.bodyMedium,
				color = PurecipesTheme.colorScheme.onSurface,
			)

			showIdleHint && uiState.failure == null -> Text(
				text = stringResource(Res.string.cooking_voice_control_idle_hint),
				style = PurecipesTheme.typography.bodyMedium,
				color = PurecipesTheme.colorScheme.onSurface,
				modifier = Modifier.testTag(COOKING_VOICE_CONTROL_IDLE_HINT_TAG),
			)
		}
		uiState.failure?.let { failure ->
			Text(
				text = voiceControlFailureMessage(failure),
				style = PurecipesTheme.typography.bodyMedium,
				color = PurecipesTheme.colorScheme.error,
			)
			if (failure == VoiceCommandStartFailure.PERMISSION_PERMANENTLY_DENIED) {
				PurecipesOutlinedButton(
					text = stringResource(Res.string.open_settings),
					onClick = onOpenSettings,
				)
			}
		}
	}
}

@Composable
private fun voiceControlFailureMessage(failure: VoiceCommandStartFailure): String =
	when (failure) {
		VoiceCommandStartFailure.PERMISSION_DENIED ->
			stringResource(Res.string.cooking_voice_permission_denied)

		VoiceCommandStartFailure.PERMISSION_PERMANENTLY_DENIED ->
			stringResource(Res.string.cooking_voice_permission_denied_permanent)

		VoiceCommandStartFailure.UNAVAILABLE ->
			stringResource(Res.string.cooking_voice_unavailable)
	}

@Preview(showBackground = true)
@Composable
private fun CookingVoiceControlBarPreview() {
	PurecipesPreviewScaffold {
		CookingVoiceControlBar(
			uiState = CookingVoiceControlUiState(
				isSupported = true,
				isListening = true,
			),
			onToggle = {},
			onOpenSettings = {},
		)
	}
}
