package app.purecipes.feature.cooking.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode

@Composable
actual fun rememberVoiceCommandController(): VoiceCommandController {
	if (LocalInspectionMode.current) {
		return PreviewVoiceCommandController
	}
	val activityContext = LocalContext.current
	bindAndroidVoiceControlContext(activityContext)
	lateinit var controller: AndroidVoiceCommandController
	val permissionLauncher = rememberLauncherForActivityResult(
		ActivityResultContracts.RequestPermission(),
	) { granted ->
		controller.onPermissionResult(granted)
	}
	controller = remember(activityContext) {
		AndroidVoiceCommandController(
			context = activityContext,
			requestPermission = {
				permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
			},
		)
	}
	DisposableEffect(controller) {
		onDispose {
			controller.stop()
		}
	}
	return controller
}
