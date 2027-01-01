package app.purecipes.feature.cooking.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

private var androidVoiceControlContext: Context? = null

internal fun bindAndroidVoiceControlContext(context: Context) {
	androidVoiceControlContext = context.applicationContext
}

actual fun openVoiceControlSettings() {
	val context = androidVoiceControlContext ?: return
	val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
		data = Uri.fromParts("package", context.packageName, null)
		addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
	}
	context.startActivity(intent)
}
