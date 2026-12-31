package app.purecipes.feature.cooking.ui

import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString

actual fun openVoiceControlSettings() {
	val settingsUrl = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
	UIApplication.sharedApplication.openURL(
		url = settingsUrl,
		options = emptyMap<Any?, Any>(),
		completionHandler = null,
	)
}
