package app.purecipes.feature.cooking.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidEnterBackgroundNotification

@Composable
actual fun ObserveAppBackgrounded(onAppBackground: () -> Unit) {
	val currentOnAppBackground by rememberUpdatedState(onAppBackground)
	DisposableEffect(Unit) {
		val observer = NSNotificationCenter.defaultCenter.addObserverForName(
			name = UIApplicationDidEnterBackgroundNotification,
			`object` = null,
			queue = NSOperationQueue.mainQueue,
		) { _ ->
			currentOnAppBackground()
		}
		onDispose {
			NSNotificationCenter.defaultCenter.removeObserver(observer)
		}
	}
}
