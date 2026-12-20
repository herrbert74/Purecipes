package app.purecipes.feature.newrecipe.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private const val KEYBOARD_DISMISS_FALLBACK_MS = 350L

@Composable
internal fun rememberShowAfterKeyboardDismissed(
	onShow: () -> Unit,
): () -> Unit {
	val focusManager = LocalFocusManager.current
	val keyboardController = LocalSoftwareKeyboardController.current
	val imeHidden = WindowInsets.ime.getBottom(LocalDensity.current) == 0
	val currentOnShow by rememberUpdatedState(onShow)
	var pendingShow by remember { mutableStateOf(false) }

	LaunchedEffect(pendingShow, imeHidden) {
		if (pendingShow && imeHidden) {
			pendingShow = false
			currentOnShow()
		}
	}
	LaunchedEffect(pendingShow) {
		if (!pendingShow) {
			return@LaunchedEffect
		}
		delay(KEYBOARD_DISMISS_FALLBACK_MS.milliseconds)
		if (pendingShow) {
			pendingShow = false
			currentOnShow()
		}
	}

	return {
		focusManager.clearFocus(force = true)
		keyboardController?.hide()
		dismissPlatformKeyboard()
		pendingShow = true
	}
}
