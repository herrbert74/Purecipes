package app.purecipes.feature.cooking.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalInspectionMode

@Composable
actual fun rememberVoiceCommandController(): VoiceCommandController {
	if (LocalInspectionMode.current) {
		return PreviewVoiceCommandController
	}
	val controller = remember { IosVoiceCommandController() }
	DisposableEffect(controller) {
		onDispose {
			controller.stop()
		}
	}
	return controller
}
