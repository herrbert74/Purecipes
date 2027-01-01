package app.purecipes.feature.cooking.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlin.time.TimeSource

@Composable
internal fun rememberCookingVoiceControl(
	isOnFinishPage: Boolean,
	onCommand: (VoiceCommand) -> Unit,
): CookingVoiceControlHandle {
	val controller = rememberVoiceCommandController()
	val session = remember { CookingVoiceControlSession() }
	val currentOnCommand by rememberUpdatedState(onCommand)
	val timeSource = remember { TimeSource.Monotonic }
	val startedMark = remember { timeSource.markNow() }

	fun stopListening() {
		controller.stop()
		session.markStopped()
	}

	fun startListening() {
		session.clearFailure()
		controller.start(
			onTranscript = { transcript ->
				val command = session.consumeTranscript(
					transcript = transcript,
					nowMillis = startedMark.elapsedNow().inWholeMilliseconds,
				)
				if (command != null) {
					currentOnCommand(command)
				}
			},
			onStarted = {
				session.markListening()
			},
			onFailure = { failure ->
				session.onStartFailure(failure)
			},
		)
	}

	ObserveAppBackgrounded {
		if (session.isListening) {
			stopListening()
		}
	}

	LaunchedEffect(isOnFinishPage) {
		if (isOnFinishPage && session.isListening) {
			stopListening()
		}
	}

	DisposableEffect(controller) {
		onDispose {
			stopListening()
		}
	}

	return CookingVoiceControlHandle(
		uiState = CookingVoiceControlUiState(
			isSupported = controller.isSupported,
			isListening = session.isListening,
			failure = session.failure,
		),
		onToggle = {
			if (session.isListening) {
				stopListening()
			} else if (!isOnFinishPage) {
				startListening()
			}
		},
		onOpenSettings = { openVoiceControlSettings() },
	)
}
