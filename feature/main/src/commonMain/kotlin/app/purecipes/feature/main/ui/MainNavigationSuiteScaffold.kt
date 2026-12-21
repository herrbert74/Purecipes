package app.purecipes.feature.main.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldState
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldValue
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.purecipes.shared.ui.component.usesNativeIosBars
import app.purecipes.shared.ui.theme.LocalPurecipesSpace
import app.purecipes.shared.ui.theme.LocalReducedMotion
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.navigation.AdaptiveNavigationBar
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold
import com.mohamedrejeb.calf.ui.navigation.UIKitUITabBarItem
import com.mohamedrejeb.calf.ui.uikit.UIKitImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
internal fun MainNavigationSuiteScaffold(
	selectedTab: MainTab,
	onTabSelect: (MainTab) -> Unit,
	modifier: Modifier = Modifier,
	isNavBarVisible: Boolean = true,
	content: @Composable () -> Unit,
) {
	val adaptiveInfo = currentWindowAdaptiveInfoV2()
	val navSuiteType = NavigationSuiteScaffoldDefaults.navigationSuiteType(adaptiveInfo)
	val isBottomBar = isBottomBarNavigationSuite(navSuiteType)
	val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
	val effectiveNavBarVisible = isNavigationSuiteVisible(
		isNavBarVisible = isNavBarVisible,
		isImeVisible = isImeVisible,
		navSuiteType = navSuiteType,
		hideOnIme = !usesNativeIosBars(),
	)
	val scaffoldState = rememberNavigationSuiteScaffoldState()
	val scope = rememberCoroutineScope()
	val canChangeVisibility = rememberUpdatedState(
		shouldHideNavigationSuiteOnScroll(
			isNavBarVisible = effectiveNavBarVisible,
			navSuiteType = navSuiteType,
		),
	)
	val reducedMotion = rememberUpdatedState(LocalReducedMotion.current)
	val scrollConnection = remember(scaffoldState, scope) {
		TabBarScrollConnection(
			scope = scope,
			scaffoldState = scaffoldState,
			canChangeVisibility = { canChangeVisibility.value },
			isReducedMotion = { reducedMotion.value },
		)
	}
	LaunchedEffect(effectiveNavBarVisible, isBottomBar, selectedTab.stackId) {
		scrollConnection.reset(visible = effectiveNavBarVisible)
	}
	val bottomBarPadding = if (effectiveNavBarVisible && isBottomBar && !isImeVisible) 80.dp else 0.dp
	CompositionLocalProvider(
		LocalPurecipesSpace provides PurecipesTheme.space.copy(bottomBar = bottomBarPadding),
	) {
		if (usesNativeIosBars() && isBottomBar) {
			AdaptiveScaffold(
				modifier = modifier.fillMaxSize(),
				bottomBar = {
					if (effectiveNavBarVisible) {
						AdaptiveNavigationBar(
							iosItems = mainTabs.map { tab ->
								UIKitUITabBarItem(
									title = tab.label,
									image = UIKitImage.Vector(tab.icon),
								)
							},
							iosSelectedIndex = mainTabs.indexOfFirst { tab ->
								tab.stackId == selectedTab.stackId
							}.coerceAtLeast(0),
							iosOnItemSelected = { index ->
								onTabSelect(mainTabs[index])
							},
						)
					}
				},
			) {
				Box(modifier = Modifier.fillMaxSize()) {
					content()
				}
			}
		} else {
			NavigationSuiteScaffold(
				modifier = modifier.fillMaxSize(),
				state = scaffoldState,
				navigationItems = {
					mainTabs.forEach { tab ->
						NavigationSuiteItem(
							selected = tab.stackId == selectedTab.stackId,
							onClick = { onTabSelect(tab) },
							icon = {
								Icon(
									imageVector = tab.icon,
									contentDescription = tab.label,
								)
							},
							label = { Text(text = tab.label) },
						)
					}
				},
			) {
				Box(
					modifier = Modifier
						.fillMaxSize()
						.then(
							if (isBottomBar) {
								Modifier.nestedScroll(scrollConnection)
							} else {
								Modifier
							},
						),
				) {
					content()
				}
			}
		}
	}
}

internal fun isBottomBarNavigationSuite(navSuiteType: NavigationSuiteType): Boolean {
	return navSuiteType == NavigationSuiteType.ShortNavigationBarCompact ||
		navSuiteType == NavigationSuiteType.ShortNavigationBarMedium ||
		navSuiteType == NavigationSuiteType.NavigationBar
}

internal fun isNavigationSuiteVisible(
	isNavBarVisible: Boolean,
	isImeVisible: Boolean,
	navSuiteType: NavigationSuiteType,
	hideOnIme: Boolean = true,
): Boolean = isNavBarVisible && !(hideOnIme && isImeVisible && isBottomBarNavigationSuite(navSuiteType))

internal fun shouldHideNavigationSuiteOnScroll(
	isNavBarVisible: Boolean,
	navSuiteType: NavigationSuiteType,
): Boolean = isNavBarVisible && isBottomBarNavigationSuite(navSuiteType)

private class TabBarScrollConnection(
	private val scope: CoroutineScope,
	private val scaffoldState: NavigationSuiteScaffoldState,
	private val canChangeVisibility: () -> Boolean,
	private val isReducedMotion: () -> Boolean,
) : NestedScrollConnection {

	private var visibilityJob: Job? = null
	private var idleShowJob: Job? = null
	private var tabBarVisible = true
	private var accumulatedScroll = 0f

	fun reset(visible: Boolean) {
		idleShowJob?.cancel()
		accumulatedScroll = 0f
		setVisible(visible)
	}

	override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
		if (!canChangeVisibility() || !source.isDragOrFling() || abs(available.y) <= abs(available.x)) {
			return Offset.Zero
		}
		if (available.y < 0f) {
			if (accumulatedScroll > 0f) {
				accumulatedScroll = 0f
			}
			accumulatedScroll += available.y
			if (accumulatedScroll <= -TAB_BAR_SCROLL_THRESHOLD && tabBarVisible) {
				setVisible(visible = false)
				accumulatedScroll = 0f
			}
			scheduleShowWhenIdle()
		} else if (available.y > 0f) {
			if (accumulatedScroll < 0f) {
				accumulatedScroll = 0f
			}
			accumulatedScroll += available.y
			if (accumulatedScroll >= TAB_BAR_SCROLL_THRESHOLD && !tabBarVisible) {
				setVisible(visible = true)
				accumulatedScroll = 0f
			}
		}
		return Offset.Zero
	}

	override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
		accumulatedScroll = 0f
		idleShowJob?.cancel()
		if (canChangeVisibility() && !tabBarVisible) {
			setVisible(visible = true)
		}
		return Velocity.Zero
	}

	private fun scheduleShowWhenIdle() {
		idleShowJob?.cancel()
		idleShowJob = scope.launch {
			delay(TAB_BAR_IDLE_SHOW_MILLIS)
			if (canChangeVisibility() && !tabBarVisible) {
				setVisible(visible = true)
			}
		}
	}

	private fun setVisible(visible: Boolean) {
		tabBarVisible = visible
		visibilityJob?.cancel()
		visibilityJob = scope.launch {
			if (isReducedMotion()) {
				scaffoldState.snapTo(
					if (visible) {
						NavigationSuiteScaffoldValue.Visible
					} else {
						NavigationSuiteScaffoldValue.Hidden
					},
				)
			} else if (visible) {
				scaffoldState.show()
			} else {
				scaffoldState.hide()
			}
		}
	}
}

private fun NestedScrollSource.isDragOrFling(): Boolean {
	return this == NestedScrollSource.UserInput || this == NestedScrollSource.SideEffect
}

private const val TAB_BAR_SCROLL_THRESHOLD = 24f
private const val TAB_BAR_IDLE_SHOW_MILLIS = 200L
