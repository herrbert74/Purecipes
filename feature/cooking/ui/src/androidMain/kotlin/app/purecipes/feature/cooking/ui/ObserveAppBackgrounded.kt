package app.purecipes.feature.cooking.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

@Composable
actual fun ObserveAppBackgrounded(onAppBackground: () -> Unit) {
	val context = LocalContext.current
	val currentOnAppBackground by rememberUpdatedState(onAppBackground)
	DisposableEffect(context) {
		val lifecycleOwner = context as? LifecycleOwner
		val observer = LifecycleEventObserver { _, event ->
			if (event == Lifecycle.Event.ON_STOP) {
				currentOnAppBackground()
			}
		}
		lifecycleOwner?.lifecycle?.addObserver(observer)
		onDispose {
			lifecycleOwner?.lifecycle?.removeObserver(observer)
		}
	}
}
