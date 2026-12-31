package app.purecipes

import android.app.Application
import app.purecipes.feature.ads.data.runtime.AdsAndroidRuntime
import app.purecipes.feature.analytics.data.runtime.AnalyticsAndroidRuntime
import app.purecipes.shared.data.config.PurecipesBuildType
import app.purecipes.shared.data.network.backendBaseUrl
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.util.DebugLogger
import com.mmk.kmpnotifier.KMPNotifier
import com.mmk.kmpnotifier.extensions.initialize
import com.mmk.kmpnotifier.notification.configuration.NotificationPlatformConfiguration
import com.mmk.kmpnotifier.push.firebase.FirebasePush

class PurecipesApplication : Application(), SingletonImageLoader.Factory {

	override fun onCreate() {
		super.onCreate()
		KMPNotifier.initialize(
			context = this,
			configuration = NotificationPlatformConfiguration.Android(
				notificationIconResId = R.drawable.placeholder,
				showPushNotification = true,
			),
			FirebasePush,
		)
		AnalyticsAndroidRuntime.initialize(this)
		AdsAndroidRuntime.initialize(this)
	}

	override fun newImageLoader(context: PlatformContext): ImageLoader {
		val builder = ImageLoader.Builder(context)
		if (BuildConfig.DEBUG) {
			val debugBaseUrl = backendBaseUrl(
				buildType = PurecipesBuildType.DEBUG,
				debugBackendHostOverride = BuildConfig.PURECIPES_DEBUG_BACKEND_HOST.takeIf(String::isNotBlank),
			)
			builder
				.components { add(DebugImageUrlInterceptor(debugBaseUrl)) }
				.logger(DebugLogger())
		}
		return builder.build()
	}
}
