package app.purecipes.feature.main.ui

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.navigation3.ui.defaultPopTransitionSpec
import androidx.navigation3.ui.defaultPredictivePopTransitionSpec
import androidx.navigation3.ui.defaultTransitionSpec
import app.purecipes.feature.auth.domain.model.AuthenticationState
import app.purecipes.feature.main.ui.analytics.TrackActiveScreenViews
import app.purecipes.feature.navigation.RecipeCookingDestination
import app.purecipes.shared.ui.component.LocalSharedTransitionScope
import app.purecipes.shared.ui.component.NavigationBackHandler
import app.purecipes.shared.ui.theme.LocalReducedMotion
import app.purecipes.shared.ui.theme.PurecipesTheme
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel

@Composable
fun MainScreen(
	metroViewModelFactory: MetroViewModelFactory,
	modifier: Modifier = Modifier,
	onExitRequest: () -> Unit = {},
	onDeliverPendingIncomingLink: () -> Unit = {},
	onPlatformSplashExitStart: () -> Unit = {},
) {
	CompositionLocalProvider(LocalMetroViewModelFactory provides metroViewModelFactory) {
		MainScreenContent(
			modifier = modifier,
			onExitRequest = onExitRequest,
			onDeliverPendingIncomingLink = onDeliverPendingIncomingLink,
			onPlatformSplashExitStart = onPlatformSplashExitStart,
		)
	}
}

@Composable
private fun MainScreenContent(
	modifier: Modifier = Modifier,
	onExitRequest: () -> Unit = {},
	onDeliverPendingIncomingLink: () -> Unit = {},
	onPlatformSplashExitStart: () -> Unit = {},
	viewModel: MainViewModel = assistedMetroViewModel<MainViewModel, MainViewModel.Factory> {
		create(onDeliverPendingIncomingLink = onDeliverPendingIncomingLink)
	},
) {
	PurecipesTheme {
		var mainContentReady by remember { mutableStateOf(false) }
		LaunchedEffect(viewModel, mainContentReady) {
			if (mainContentReady) {
				viewModel.start()
			}
		}
		val isAppReady by viewModel.isContentReady.collectAsState()
		val mainContent: @Composable () -> Unit = {
			if (mainContentReady) {
				val tabBackStack = viewModel.rememberActiveTabBackStack()
				TrackActiveScreenViews(
					selectedTab = viewModel.selectedTab,
					backStack = tabBackStack,
					screenViewTracker = viewModel.screenViewTracker,
				)
				val authenticationState = viewModel.authenticationState
				val sessionKey = when (authenticationState) {
					is AuthenticationState.SignedIn -> authenticationState.user.id
					AuthenticationState.SignedOut -> null
				}
				val canManageFavorites = authenticationState is AuthenticationState.SignedIn
				NavigationBackHandler(
					enabled = true,
					backStackDepth = tabBackStack.size,
					screenChangeKey = viewModel.selectedTab to tabBackStack.size,
					onBack = {
						if (!viewModel.onBack() && viewModel.shouldExit()) {
							onExitRequest()
						}
					},
				)

				val isNavBarVisible = tabBackStack.lastOrNull() !is RecipeCookingDestination
				val paneSplitPreferences = remember { ListDetailPaneSplitPreferences() }
				val anchorCount = remember { mainListDetailAnchors().size }
				var preferredDetailAnchorIndex by rememberSaveable {
					mutableIntStateOf(paneSplitPreferences.preferredDetailAnchorIndex(anchorCount))
				}
				MainNavigationSuiteScaffold(
					selectedTab = viewModel.selectedTab,
					onTabSelect = viewModel::onTabSelected,
					isNavBarVisible = isNavBarVisible,
				) {
					key(viewModel.selectedTab.stackId) {
						val listDetailSceneStrategy = rememberMainListDetailSceneStrategy(
							hasDetailPane = showsDetailPane(tabBackStack),
							preferredDetailAnchorIndex = preferredDetailAnchorIndex,
							onPreferredDetailAnchorIndexChange = { index ->
								preferredDetailAnchorIndex = index
								paneSplitPreferences.setPreferredDetailAnchorIndex(index, anchorCount)
							},
						)
						val reducedMotion = LocalReducedMotion.current
						SharedTransitionLayout {
							CompositionLocalProvider(
								LocalSharedTransitionScope provides if (reducedMotion) null else this,
							) {
								NavDisplay(
									backStack = tabBackStack,
									modifier = Modifier.fillMaxSize(),
									sceneStrategies = listOf(listDetailSceneStrategy),
									transitionSpec = if (reducedMotion) {
										{ fadeIn() togetherWith fadeOut() }
									} else {
										defaultTransitionSpec()
									},
									popTransitionSpec = if (reducedMotion) {
										{ fadeIn() togetherWith fadeOut() }
									} else {
										defaultPopTransitionSpec()
									},
									predictivePopTransitionSpec = if (reducedMotion) {
										{ _ -> fadeIn() togetherWith fadeOut() }
									} else {
										defaultPredictivePopTransitionSpec()
									},
									entryProvider = entryProvider {
										val navHost = appNavHost(
											viewModel = viewModel,
											sessionKey = sessionKey,
											isSignedIn = authenticationState is AuthenticationState.SignedIn,
											canManageFavorites = canManageFavorites,
										)
										viewModel.destinationInstallers.forEach { installer ->
											installer.install(scope = this, host = navHost)
										}
									},
								)
							}
						}
					}
				}
			}
		}
		PlatformSplash(
			isAppReady = isAppReady,
			onSplashExitStart = onPlatformSplashExitStart,
			onMainContentStart = { mainContentReady = true },
			modifier = modifier,
		) {
			Box(modifier = Modifier.fillMaxSize()) {
				mainContent()
				if (viewModel.onboardingGate.isVisible) {
					viewModel.onboardingOverlay.Content(onFinish = viewModel.onboardingGate::onFinished)
				}
			}
		}
	}
}

private fun appNavHost(
	viewModel: MainViewModel,
	sessionKey: String?,
	isSignedIn: Boolean,
	canManageFavorites: Boolean,
) = MainAppNavHost(
	viewModel = viewModel,
	sessionKey = sessionKey,
	isSignedIn = isSignedIn,
	canManageFavorites = canManageFavorites,
)
