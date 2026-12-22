package app.purecipes

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import app.purecipes.feature.ads.data.runtime.AdsAndroidRuntime
import app.purecipes.feature.analytics.data.runtime.AnalyticsAndroidRuntime
import app.purecipes.feature.main.ui.MainScreen
import app.purecipes.feature.review.data.runtime.ReviewAndroidRuntime
import app.purecipes.feature.sharing.data.runtime.SharingAndroidRuntime
import app.purecipes.feature.sharing.domain.usecase.DeliverIncomingLinkUseCase
import app.purecipes.shared.ui.splash.SplashTimings
import com.mmk.kmpnotifier.KMPNotifier
import com.mmk.kmpnotifier.extensions.onCreateOrOnNewIntent
import dev.zacsweers.metro.createGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

	private val graphState = mutableStateOf<PurecipesAppGraph?>(null)
	private val osSplashBridge = AndroidOsSplashBridge()

	private var appGraph: PurecipesAppGraph? = null
	private var graphLoadStarted = false
	private var startupPermissionsRequested = false

	private val requestNotificationPermission =
		registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

	private val requestLocalNetworkPermission =
		registerForActivityResult(ActivityResultContracts.RequestPermission()) {
			requestNotificationPermissionIfNeeded()
		}

	override fun onCreate(savedInstanceState: Bundle?) {
		val splashScreen = installSplashScreen()
		var keepOsSplashOnScreen = true
		splashScreen.setKeepOnScreenCondition { keepOsSplashOnScreen }
		osSplashBridge.install(splashScreen)

		super.onCreate(savedInstanceState)
		KMPNotifier.onCreateOrOnNewIntent(intent)
		enableEdgeToEdge(
			navigationBarStyle = SystemBarStyle.auto(
				lightScrim = Color.TRANSPARENT,
				darkScrim = Color.TRANSPARENT,
			),
		)
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
			window.isNavigationBarContrastEnforced = false
		}
		startGraphLoadIfNeeded()

		appGraph = graphState.value

		setContent {
			val readyGraph by graphState
			readyGraph?.let { graph ->
				MainScreen(
					onDeliverPendingIncomingLink = { deliverDeepLinkFromIntent(intent) },
					metroViewModelFactory = graph.metroViewModelFactory,
					onExitRequest = ::finish,
					onPlatformSplashExitStart = { osSplashBridge.dismiss(::requestStartupPermissions) },
				)
			}
		}

		keepOsSplashOnScreen = false
		lifecycleScope.launch {
			delay(SplashTimings.MAXIMUM_DWELL_MILLIS.toLong())
			osSplashBridge.dismiss(::requestStartupPermissions)
		}
	}

	private fun requestStartupPermissions() {
		if (startupPermissionsRequested) {
			return
		}
		startupPermissionsRequested = true
		if (shouldRequestLocalNetworkPermission()) {
			requestLocalNetworkPermission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
		} else {
			requestNotificationPermissionIfNeeded()
		}
	}

	private fun startGraphLoadIfNeeded() {
		if (graphLoadStarted) {
			return
		}
		graphLoadStarted = true
		lifecycleScope.launch {
			val graph = withContext(Dispatchers.Default) {
				createGraph<PurecipesAppGraph>()
			}
			appGraph = graph
			graphState.value = graph
			launch {
				graph.initializeNotificationsUseCase()
			}
			graph.initializeSubscriptionsUseCase()
			graph.initializeAdsUseCase()
		}
	}

	private fun requestNotificationPermissionIfNeeded() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
			requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
		}
	}

	private fun shouldRequestLocalNetworkPermission(): Boolean {
		return BuildConfig.DEBUG &&
			Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
			ContextCompat.checkSelfPermission(
				this,
				Manifest.permission.ACCESS_LOCAL_NETWORK,
			) != PackageManager.PERMISSION_GRANTED
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
		KMPNotifier.onCreateOrOnNewIntent(intent)
		deliverDeepLinkFromIntent(intent)
	}

	private fun deliverDeepLinkFromIntent(intent: Intent?) {
		val useCase: DeliverIncomingLinkUseCase = appGraph?.deliverIncomingLinkUseCase ?: return
		val data: Uri = intent?.data ?: return
		useCase(data.toString())
	}

	override fun onStart() {
		super.onStart()
		AnalyticsAndroidRuntime.onActivityStarted(this)
		AdsAndroidRuntime.onActivityStarted(this)
		ReviewAndroidRuntime.onActivityStarted(this)
		SharingAndroidRuntime.onActivityStarted(this)
	}

	override fun onStop() {
		AnalyticsAndroidRuntime.onActivityStopped(this)
		AdsAndroidRuntime.onActivityStopped(this)
		ReviewAndroidRuntime.onActivityStopped(this)
		SharingAndroidRuntime.onActivityStopped(this)
		super.onStop()
	}
}
