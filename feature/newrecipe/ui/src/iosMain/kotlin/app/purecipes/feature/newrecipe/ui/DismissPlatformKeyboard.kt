package app.purecipes.feature.newrecipe.ui

import platform.UIKit.UIApplication
import platform.UIKit.endEditing

internal actual fun dismissPlatformKeyboard() {
	UIApplication.sharedApplication.keyWindow?.rootViewController?.view?.endEditing(true)
}
