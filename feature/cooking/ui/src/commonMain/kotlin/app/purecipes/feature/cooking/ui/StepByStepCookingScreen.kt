package app.purecipes.feature.cooking.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.domain.appliance.ApplianceExtractor
import app.purecipes.shared.domain.model.Cuisine
import app.purecipes.shared.domain.model.IngredientGroup
import app.purecipes.shared.domain.model.RecipeDetails
import app.purecipes.shared.domain.model.RecipeIngredient
import app.purecipes.shared.ui.component.atom.ShowLoading
import app.purecipes.shared.ui.component.atom.headingSemantics
import app.purecipes.shared.ui.component.molecule.AdaptiveScreenTopBar
import app.purecipes.shared.ui.component.molecule.CenteredMessageContent
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal const val STEP_BY_STEP_CURRENT_STEP_TEXT_TAG = "stepByStepCurrentStepText"
internal const val FINISH_COOKING_BUTTON_TAG = "finishCookingButton"

private const val TIMER_TICK_MS = 1_000L

@Composable
fun StepByStepCookingRoute(
	recipeId: Int,
	canManageFavorites: Boolean,
	onBack: () -> Unit,
	onFindMoreRecipes: () -> Unit,
	modifier: Modifier = Modifier,
	sessionKey: String? = null,
	viewModel: StepByStepCookingViewModel =
		assistedMetroViewModel<StepByStepCookingViewModel, StepByStepCookingViewModel.Factory>(
			key = recipeId.toString(),
		) {
			create(recipeId = recipeId, sessionKey = sessionKey)
		},
) {
	var showCookbookSheet by rememberSaveable { mutableStateOf(false) }
	var newCookbookName by rememberSaveable { mutableStateOf("") }

	LaunchedEffect(sessionKey) {
		viewModel.onSessionKeyChanged(sessionKey)
	}

	Box(modifier = modifier.fillMaxSize()) {
		AdaptiveScaffold(
			modifier = Modifier.fillMaxSize(),
			topBar = {
				AdaptiveScreenTopBar(
					title = viewModel.recipeDetails?.title.orEmpty(),
					onBack = onBack,
					titleContent = {
						Text(
							text = viewModel.recipeDetails?.title.orEmpty(),
							modifier = Modifier.headingSemantics(),
						)
					},
				)
			},
		) { innerPadding ->
			when {
				viewModel.isLoading -> ShowLoading(
					modifier = Modifier.padding(innerPadding),
				)

				viewModel.errorMessage != null -> CenteredMessageContent(
					message = viewModel.errorMessage ?: "Unknown error",
					modifier = Modifier.padding(innerPadding),
				)

				viewModel.recipeDetails == null || viewModel.recipeDetails?.steps.isNullOrEmpty() ->
					CenteredMessageContent(
						message = "No cooking steps available yet.",
						modifier = Modifier.padding(innerPadding),
					)

				else -> {
					val recipe = viewModel.recipeDetails ?: return@AdaptiveScaffold
					val voiceControl = rememberCookingVoiceControl(
						isOnFinishPage = viewModel.currentPageIndex >= recipe.steps.size,
						onCommand = viewModel::applyVoiceCommand,
					)
					StepByStepCookingScreen(
						recipe = recipe,
						canManageFavorites = canManageFavorites,
						currentPageIndex = viewModel.currentPageIndex,
						favoriteErrorMessage = viewModel.favoriteErrorMessage,
						isFavoriteUpdating = viewModel.isFavoriteUpdating,
						onPageChange = viewModel::setCurrentPage,
						onToggleFavorite = viewModel::toggleFavorite,
						onShare = viewModel::shareCurrentRecipe,
						onShowCookbookSheet = {
							viewModel.prepareCookbookPicker()
							showCookbookSheet = true
						},
						onDone = onBack,
						onFindMoreRecipes = onFindMoreRecipes,
						voiceControl = voiceControl.uiState,
						onToggleVoiceControl = voiceControl.onToggle,
						onOpenVoiceControlSettings = voiceControl.onOpenSettings,
						modifier = Modifier.padding(innerPadding),
					)
				}
			}
		}

		CookingCookbookSheet(
			showSheet = showCookbookSheet,
			sheetCookbooks = CookingSheetCookbooksList(viewModel.sheetCookbooks.toList()),
			cookbookActionError = viewModel.cookbookActionError,
			isCookbookActionInFlight = viewModel.isCookbookActionInFlight,
			newCookbookName = newCookbookName,
			onNewCookbookNameChange = { newCookbookName = it },
			onDismiss = {
				showCookbookSheet = false
				newCookbookName = ""
			},
			onAddToCookbook = { cookbookId, onComplete ->
				viewModel.addRecipeToCookbookId(cookbookId, onComplete)
			},
			onCreateCookbookAndAdd = { name, onComplete ->
				viewModel.createCookbookAndAdd(name, onComplete)
			},
		)
	}
}

@Composable
internal fun StepByStepCookingScreen(
	recipe: RecipeDetails,
	canManageFavorites: Boolean,
	currentPageIndex: Int,
	favoriteErrorMessage: String?,
	isFavoriteUpdating: Boolean,
	onPageChange: (Int) -> Unit,
	onToggleFavorite: () -> Unit,
	onShare: () -> Unit,
	onShowCookbookSheet: () -> Unit,
	onDone: () -> Unit,
	onFindMoreRecipes: () -> Unit,
	modifier: Modifier = Modifier,
	voiceControl: CookingVoiceControlUiState = CookingVoiceControlUiState.Hidden,
	onToggleVoiceControl: () -> Unit = {},
	onOpenVoiceControlSettings: () -> Unit = {},
) {
	val pagerState = rememberPagerState(
		initialPage = currentPageIndex,
		pageCount = { recipe.steps.size + 1 },
	)
	val currentOnPageChange by rememberUpdatedState(onPageChange)
	val pagerScope = rememberCoroutineScope()
	val isFinishPage = currentPageIndex >= recipe.steps.size
	val finishPageIndex = recipe.steps.size
	var activeTimer by remember { mutableStateOf<CookingTimerState?>(null) }
	val onDurationClick = remember {
		{ duration: CookingStepHighlight.Duration ->
			activeTimer = CookingTimerState.fromDuration(duration)
		}
	}
	val onDismissTimer = remember {
		{ activeTimer = null }
	}

	LaunchedEffect(pagerState) {
		snapshotFlow { pagerState.currentPage }.collect { page ->
			currentOnPageChange(page)
		}
	}

	LaunchedEffect(currentPageIndex) {
		if (pagerState.currentPage != currentPageIndex && !pagerState.isScrollInProgress) {
			pagerState.animateScrollToPage(currentPageIndex)
		}
	}

	LaunchedEffect(activeTimer?.label, activeTimer?.totalSeconds) {
		val startedLabel = activeTimer?.label ?: return@LaunchedEffect
		val startedTotal = activeTimer?.totalSeconds ?: return@LaunchedEffect
		while (isActive) {
			delay(TIMER_TICK_MS)
			val current = activeTimer ?: return@LaunchedEffect
			if (current.label != startedLabel || current.totalSeconds != startedTotal) {
				return@LaunchedEffect
			}
			if (current.isComplete) {
				return@LaunchedEffect
			}
			activeTimer = current.copy(
				remainingSeconds = (current.remainingSeconds - 1).coerceAtLeast(0),
			)
		}
	}

	Column(
		modifier = modifier
			.fillMaxSize()
			.padding(horizontal = PurecipesTheme.space.m, vertical = PurecipesTheme.space.m),
		verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
	) {
		if (!isFinishPage) {
			CookingStepProgressBar(
				currentPageIndex = currentPageIndex,
				stepCount = recipe.steps.size,
				modifier = Modifier.fillMaxWidth(),
			)
			CookingVoiceControlBar(
				uiState = voiceControl,
				onToggle = onToggleVoiceControl,
				onOpenSettings = onOpenVoiceControlSettings,
			)
		}
		HorizontalPager(
			state = pagerState,
			modifier = Modifier
				.fillMaxWidth()
				.weight(1f)
				.clipToBounds(),
		) { page ->
			val pageAccessibilityModifier = if (page != pagerState.currentPage) {
				Modifier.clearAndSetSemantics {}
			} else {
				Modifier
			}
			if (page >= finishPageIndex) {
				CookingFinishedContent(
					recipe = recipe,
					canManageFavorites = canManageFavorites,
					isFavoriteUpdating = isFavoriteUpdating,
					favoriteErrorMessage = favoriteErrorMessage,
					onToggleFavorite = onToggleFavorite,
					onShare = onShare,
					onShowCookbookSheet = onShowCookbookSheet,
					onDone = onDone,
					onFindMoreRecipes = onFindMoreRecipes,
					modifier = pageAccessibilityModifier,
				)
			} else {
				val stepAppliances = remember(recipe.steps[page], recipe.appliances) {
					val detected = ApplianceExtractor.extractAppliances(recipe.steps[page])
					val matched = if (recipe.appliances.isNotEmpty()) {
						detected.intersect(recipe.appliances)
					} else {
						detected
					}
					matched.toImmutableSet()
				}
				CookingStepPage(
					stepNumber = page + 1,
					stepCount = recipe.steps.size,
					step = recipe.steps[page],
					isLastStep = page == recipe.steps.lastIndex,
					appliances = stepAppliances,
					timer = activeTimer.takeIf { page == pagerState.currentPage },
					onDismissTimer = onDismissTimer,
					onDurationClick = onDurationClick,
					onPrimaryAction = remember(page) {
						{
							pagerScope.launch {
								pagerState.animateScrollToPage(page + 1)
							}
						}
					},
					modifier = pageAccessibilityModifier,
				)
			}
		}
	}
}

private val previewCookingRecipe = RecipeDetails(
	id = 42,
	title = "Tomato Pasta",
	description = "A quick weeknight dinner.",
	imageUrl = "https://example.com/pasta.jpg",
	ingredientGroups = listOf(
		IngredientGroup(
			name = "Sauce",
			ingredients = listOf(
				RecipeIngredient(text = "2 tomatoes"),
				RecipeIngredient(text = "1 garlic clove"),
			),
		),
	),
	steps = listOf(
		"Bring a large pot of salted water to a boil.",
		"Cook the pasta until al dente, then reserve some pasta water.",
		"Sauté garlic in olive oil, add tomatoes, and simmer until saucy.",
		"Toss pasta with sauce, adding pasta water to loosen if needed.",
	),
	totalTime = 25,
	yields = "2 servings",
	cuisine = Cuisine.ITALIAN,
)

@Preview(
	name = "Step by step cooking light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun StepByStepCookingScreenLightPreview() {
	StepByStepCookingScreenContent(
		darkTheme = false,
		recipe = previewCookingRecipe,
		currentPageIndex = 1,
	)
}

@Preview(
	name = "Step by step cooking dark",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFF121212,
)
@Composable
private fun StepByStepCookingScreenDarkPreview() {
	StepByStepCookingScreenContent(
		darkTheme = true,
		recipe = previewCookingRecipe,
		currentPageIndex = 0,
	)
}

@Preview(
	name = "Step by step cooking last step",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun StepByStepCookingScreenLastStepPreview() {
	StepByStepCookingScreenContent(
		darkTheme = false,
		recipe = previewCookingRecipe,
		currentPageIndex = previewCookingRecipe.steps.lastIndex,
	)
}

@Preview(
	name = "Step by step cooking finished",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun StepByStepCookingScreenFinishedPreview() {
	StepByStepCookingScreenContent(
		darkTheme = false,
		recipe = previewCookingRecipe,
		currentPageIndex = previewCookingRecipe.steps.size,
	)
}
