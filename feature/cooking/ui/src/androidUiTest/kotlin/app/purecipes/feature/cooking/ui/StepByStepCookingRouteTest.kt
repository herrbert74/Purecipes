package app.purecipes.feature.cooking.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.purecipes.feature.analytics.domain.usecase.LogBreadcrumbUseCase
import app.purecipes.feature.analytics.domain.usecase.SendHandledExceptionUseCase
import app.purecipes.feature.analytics.domain.usecase.TrackEventUseCase
import app.purecipes.feature.cooking.domain.usecase.CompleteCookingVoiceOnboardingUseCase
import app.purecipes.feature.cooking.domain.usecase.IsCookingVoiceControlUsedUseCase
import app.purecipes.feature.cooking.domain.usecase.IsCookingVoiceOnboardingCompletedUseCase
import app.purecipes.feature.cooking.domain.usecase.MarkCookingVoiceControlUsedUseCase
import app.purecipes.feature.library.domain.usecase.AddFavoriteRecipeUseCase
import app.purecipes.feature.library.domain.usecase.AddRecipeToCookbookUseCase
import app.purecipes.feature.library.domain.usecase.CreateCookbookUseCase
import app.purecipes.feature.library.domain.usecase.GetCookbooksPageUseCase
import app.purecipes.feature.library.domain.usecase.ObserveFavoriteEventsUseCase
import app.purecipes.feature.library.domain.usecase.RemoveFavoriteRecipeUseCase
import app.purecipes.feature.measurement.domain.usecase.ObserveMeasurementPreferencesUseCase
import app.purecipes.feature.measurement.domain.usecase.ProcessRecipeDetailsForMeasurementPreferencesUseCase
import app.purecipes.feature.recipedetails.domain.usecase.GetRecipeDetailsUseCase
import app.purecipes.feature.recipedetails.domain.usecase.RecordRecipeActivityUseCase
import app.purecipes.feature.review.domain.repository.ReviewPromptRepository
import app.purecipes.feature.review.domain.usecase.MaybeRequestInAppReviewUseCase
import app.purecipes.feature.review.domain.usecase.RecordAddedFavoriteUseCase
import app.purecipes.feature.review.domain.usecase.RecordCompletedCookUseCase
import app.purecipes.feature.review.domain.usecase.RecordCreatedCookbookUseCase
import app.purecipes.feature.sharing.domain.repository.ShareRepository
import app.purecipes.feature.sharing.domain.usecase.ShareRecipeUseCase
import app.purecipes.shared.domain.model.Appliance
import app.purecipes.shared.domain.model.CookbookListPage
import app.purecipes.shared.domain.model.CookbookSummary
import app.purecipes.shared.domain.model.Cuisine
import app.purecipes.shared.domain.model.IngredientGroup
import app.purecipes.shared.testfixtures.fake.FakeAnalyticsRepository
import app.purecipes.shared.testfixtures.fake.FakeCookbooksRepository
import app.purecipes.shared.testfixtures.fake.FakeCookingVoiceControlUsageRepository
import app.purecipes.shared.testfixtures.fake.FakeCookingVoiceOnboardingRepository
import app.purecipes.shared.testfixtures.fake.FakeCrashRepository
import app.purecipes.shared.testfixtures.fake.FakeFavoritesRepository
import app.purecipes.shared.testfixtures.fake.FakeMeasurementPreferencesRepository
import app.purecipes.shared.testfixtures.fake.FakeRecipeActivityRepository
import app.purecipes.shared.testfixtures.fake.FakeRecipeDetailsRepository
import app.purecipes.shared.testfixtures.fake.fakeRecipeDetails
import app.purecipes.shared.testfixtures.fake.recipeIngredients
import app.purecipes.shared.testfixtures.uitest.UiTestCooking
import app.purecipes.shared.testfixtures.uitest.UiTestEssential
import app.purecipes.shared.testfixtures.uitest.runRecompositionTrackingUiTest
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.github.michaelbull.result.Ok
import dejavu.assertRecompositions
import dejavu.setTrackedContent
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@UiTestCooking
class StepByStepCookingRouteTest {

	@Test
	@UiTestEssential
	fun cookingRouteShowsRecipeTitleProgressAndSwipeableSteps() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				StepByStepCookingRoute(
					recipeId = 9,
					canManageFavorites = true,
					onBack = {},
					onFindMoreRecipes = {},
					viewModel = stepByStepCookingViewModelForTest(
						recipeId = 9,
						recipeDetailsRepository = roastedCarrotsRepository(),
					),
				)
			}
		}

		onNodeWithText("Roasted Carrots").assertIsDisplayed()
		onNodeWithText("Step 1 of 2").assertIsDisplayed()
		onNodeWithText("Trim the carrots").assertIsDisplayed()
		onNodeWithTag(COOKING_VOICE_CONTROL_TOGGLE_TAG).assertIsDisplayed()
		onNodeWithTag(COOKING_VOICE_CONTROL_IDLE_HINT_TAG).assertDoesNotExist()
		onNodeWithTag(COOKING_VOICE_ONBOARDING_DIALOG_TAG).assertDoesNotExist()

		onNodeWithText("Trim the carrots").performTouchInput {
			swipeLeft()
		}

		onNodeWithText("Step 2 of 2").assertIsDisplayed()
		onNodeWithText("Roast until tender").assertIsDisplayed()
		onNodeWithText("Finish cooking").assertIsDisplayed()
		onNodeWithTag(STEP_BY_STEP_CURRENT_STEP_TEXT_TAG).assertRecompositions(exactly = 1)
	}

	@Test
	fun cookingRouteShowsFinishActionsAfterLastStep() = runRecompositionTrackingUiTest {
		var doneClicked = false
		var findMoreClicked = false
		setTrackedContent {
			PurecipesTheme {
				StepByStepCookingRoute(
					recipeId = 9,
					canManageFavorites = true,
					onBack = { doneClicked = true },
					onFindMoreRecipes = { findMoreClicked = true },
					viewModel = stepByStepCookingViewModelForTest(
						recipeId = 9,
						recipeDetailsRepository = roastedCarrotsRepository(),
					),
				)
			}
		}

		onNodeWithText("Trim the carrots").performTouchInput {
			swipeLeft()
		}
		onNodeWithText("Finish cooking").performClick()

		onNodeWithTag(COOKING_FINISHED_CONTENT_TAG).assertIsDisplayed()
		onNodeWithText("You finished cooking").assertIsDisplayed()
		onNodeWithTag(COOKING_VOICE_CONTROL_TOGGLE_TAG).assertDoesNotExist()
		onNodeWithText("Favorite").assertIsDisplayed()
		onNodeWithText("Share").assertIsDisplayed()
		onAllNodesWithText("Step 1 of 2").assertCountEquals(0)
		onAllNodesWithTag(COOKING_ADD_TO_COOKBOOK_BUTTON_TAG).assertCountEquals(0)

		onNodeWithText("Done").performClick()
		doneClicked.shouldBeTrue()

		onNodeWithText("Find more recipes").performClick()
		findMoreClicked.shouldBeTrue()
	}

	@Test
	fun cookingRouteDisplaysStepSpecificApplianceBadges() = runRecompositionTrackingUiTest {
		val recipeWithAppliances = fakeRecipeDetails(
			id = 15,
			title = "Air Fried Crispy Tofu",
			steps = listOf(
				"Cut tofu into cubes and toss with cornstarch.",
				"Preheat the air fryer to 200°C and cook for 15 minutes.",
			),
		).copy(appliances = setOf(Appliance.AIR_FRYER))
		setTrackedContent {
			PurecipesTheme {
				StepByStepCookingRoute(
					recipeId = 15,
					canManageFavorites = true,
					onBack = {},
					onFindMoreRecipes = {},
					viewModel = stepByStepCookingViewModelForTest(
						recipeId = 15,
						recipeDetailsRepository = FakeRecipeDetailsRepository(recipeWithAppliances),
					),
				)
			}
		}

		onNodeWithTag(
			testTag = "$COOKING_STEP_APPLIANCE_CHIP_PREFIX${Appliance.AIR_FRYER.name}",
			useUnmergedTree = true,
		).assertDoesNotExist()

		onNodeWithText("Cut tofu into cubes and toss with cornstarch.").performTouchInput {
			swipeLeft()
		}

		onNodeWithTag(
			testTag = "$COOKING_STEP_APPLIANCE_CHIP_PREFIX${Appliance.AIR_FRYER.name}",
			useUnmergedTree = true,
		).assertIsDisplayed()
	}

	@Test
	fun cookingRouteShowsAddToCookbookWhenRecipeIsFavorite() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				StepByStepCookingRoute(
					recipeId = 9,
					canManageFavorites = true,
					onBack = {},
					onFindMoreRecipes = {},
					viewModel = stepByStepCookingViewModelForTest(
						recipeId = 9,
						recipeDetailsRepository = roastedCarrotsRepository(isFavorite = true),
						cookbooksRepository = FakeCookbooksRepository(
							cookbooksPageResult = Ok(
								CookbookListPage(
									items = listOf(
										CookbookSummary(
											id = 8,
											name = "Sunday Roast",
											recipeCount = 2,
											updatedAtEpochMillis = 0L,
										),
									),
									pageNumber = 1,
									pageSize = 20,
									totalMatches = 1,
								),
							),
						),
					),
				)
			}
		}

		onNodeWithText("Trim the carrots").performTouchInput {
			swipeLeft()
		}
		onNodeWithText("Finish cooking").performClick()

		onNodeWithTag(COOKING_ADD_TO_COOKBOOK_BUTTON_TAG).assertIsDisplayed()
		onNodeWithTag(COOKING_ADD_TO_COOKBOOK_BUTTON_TAG).performClick()
		waitForIdle()

		onNodeWithText("Create and add").assertIsDisplayed()
		onNodeWithText("Sunday Roast").assertIsDisplayed()
	}

	@Test
	fun cookingRouteHidesAddToCookbookWhenSignedOut() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				StepByStepCookingRoute(
					recipeId = 9,
					canManageFavorites = false,
					onBack = {},
					onFindMoreRecipes = {},
					viewModel = stepByStepCookingViewModelForTest(
						recipeId = 9,
						recipeDetailsRepository = roastedCarrotsRepository(isFavorite = true),
					),
				)
			}
		}

		onNodeWithText("Trim the carrots").performTouchInput {
			swipeLeft()
		}
		onNodeWithText("Finish cooking").performClick()

		onAllNodesWithTag(COOKING_ADD_TO_COOKBOOK_BUTTON_TAG).assertCountEquals(0)
	}

	@Test
	fun cookingRouteShowsVoiceOnboardingOnFirstVisit() = runRecompositionTrackingUiTest {
		val viewModel = stepByStepCookingViewModelForTest(
			recipeId = 9,
			recipeDetailsRepository = roastedCarrotsRepository(),
			cookingVoiceOnboardingRepository = FakeCookingVoiceOnboardingRepository(completed = false),
		)
		setTrackedContent {
			PurecipesTheme {
				StepByStepCookingRoute(
					recipeId = 9,
					canManageFavorites = true,
					onBack = {},
					onFindMoreRecipes = {},
					viewModel = viewModel,
				)
			}
		}

		onNodeWithTag(COOKING_VOICE_ONBOARDING_DIALOG_TAG).assertIsDisplayed()
		onNodeWithText("Cook hands-free").assertIsDisplayed()
		onNodeWithTag(COOKING_VOICE_ONBOARDING_CONFIRM_TAG).performClick()
		waitForIdle()

		onNodeWithTag(COOKING_VOICE_ONBOARDING_DIALOG_TAG).assertDoesNotExist()
		onNodeWithText("Trim the carrots").assertIsDisplayed()
		viewModel.isVoiceOnboardingVisible.shouldBeFalse()
	}

	@Test
	fun cookingRouteShowsVoiceIdleHintUntilVoiceControlIsUsed() = runRecompositionTrackingUiTest {
		val viewModel = stepByStepCookingViewModelForTest(
			recipeId = 9,
			recipeDetailsRepository = roastedCarrotsRepository(),
			cookingVoiceControlUsageRepository = FakeCookingVoiceControlUsageRepository(used = false),
		)
		setTrackedContent {
			PurecipesTheme {
				StepByStepCookingRoute(
					recipeId = 9,
					canManageFavorites = true,
					onBack = {},
					onFindMoreRecipes = {},
					viewModel = viewModel,
				)
			}
		}

		onNodeWithTag(COOKING_VOICE_CONTROL_IDLE_HINT_TAG).assertIsDisplayed()
		onNodeWithText("Tap the mic to control steps with your voice").assertIsDisplayed()

		viewModel.applyVoiceCommand(VoiceCommand.NEXT)
		waitForIdle()

		onNodeWithTag(COOKING_VOICE_CONTROL_IDLE_HINT_TAG).assertDoesNotExist()
		onNodeWithText("Roast until tender").assertIsDisplayed()
		viewModel.isVoiceControlUsed.shouldBeTrue()
	}

	@Test
	fun cookingRouteRetainsCurrentStepAfterConfigurationChange() = runRecompositionTrackingUiTest {
		var compositionGeneration by mutableIntStateOf(0)
		val viewModel = stepByStepCookingViewModelForTest(
			recipeId = 9,
			recipeDetailsRepository = roastedCarrotsRepository(),
		)
		setTrackedContent {
			PurecipesTheme {
				key(compositionGeneration) {
					StepByStepCookingRoute(
						recipeId = 9,
						canManageFavorites = true,
						onBack = {},
						onFindMoreRecipes = {},
						viewModel = viewModel,
					)
				}
			}
		}

		onNodeWithText("Trim the carrots").assertIsDisplayed()
		onNodeWithText("Trim the carrots").performTouchInput {
			swipeLeft()
		}
		onNodeWithText("Step 2 of 2").assertIsDisplayed()
		onNodeWithText("Roast until tender").assertIsDisplayed()

		compositionGeneration += 1
		waitForIdle()

		onNodeWithText("Step 2 of 2").assertIsDisplayed()
		onNodeWithText("Roast until tender").assertIsDisplayed()
	}
}

private fun roastedCarrotsRepository(
	isFavorite: Boolean = false,
): FakeRecipeDetailsRepository = FakeRecipeDetailsRepository(
	fakeRecipeDetails(
		id = 9,
		title = "Roasted Carrots",
		description = "Sweet and savory side dish.",
		imageUrl = null,
		ingredientGroups = listOf(
			IngredientGroup(
				name = "Ingredients",
				ingredients = recipeIngredients("6 carrots", "2 tbsp olive oil"),
			),
		),
		steps = listOf("Trim the carrots", "Roast until tender"),
		totalTime = 35,
		yields = "4 servings",
		cuisine = Cuisine.MEDITERRANEAN,
	).copy(isFavorite = isFavorite),
)

private fun stepByStepCookingViewModelForTest(
	recipeId: Int,
	recipeDetailsRepository: FakeRecipeDetailsRepository = FakeRecipeDetailsRepository(fakeRecipeDetails()),
	cookbooksRepository: FakeCookbooksRepository = FakeCookbooksRepository(),
	cookingVoiceOnboardingRepository: FakeCookingVoiceOnboardingRepository =
		FakeCookingVoiceOnboardingRepository(completed = true),
	cookingVoiceControlUsageRepository: FakeCookingVoiceControlUsageRepository =
		FakeCookingVoiceControlUsageRepository(used = true),
): StepByStepCookingViewModel {
	val favoritesRepository = FakeFavoritesRepository()
	return StepByStepCookingViewModel(
		addFavoriteRecipe = AddFavoriteRecipeUseCase(favoritesRepository),
		addRecipeToCookbook = AddRecipeToCookbookUseCase(cookbooksRepository),
		createCookbook = CreateCookbookUseCase(cookbooksRepository),
		getCookbooksPage = GetCookbooksPageUseCase(cookbooksRepository),
		getRecipeDetails = GetRecipeDetailsUseCase(recipeDetailsRepository),
		recordRecipeActivity = RecordRecipeActivityUseCase(FakeRecipeActivityRepository()),
		recordCompletedCook = RecordCompletedCookUseCase(FakeReviewPromptRepository()),
		recordAddedFavorite = RecordAddedFavoriteUseCase(FakeReviewPromptRepository()),
		recordCreatedCookbook = RecordCreatedCookbookUseCase(FakeReviewPromptRepository()),
		maybeRequestInAppReview = MaybeRequestInAppReviewUseCase(FakeReviewPromptRepository()),
		observeMeasurementPreferences = ObserveMeasurementPreferencesUseCase(
			FakeMeasurementPreferencesRepository(),
		),
		processRecipeDetailsForMeasurementPreferences = ProcessRecipeDetailsForMeasurementPreferencesUseCase(),
		removeFavoriteRecipe = RemoveFavoriteRecipeUseCase(favoritesRepository),
		observeFavoriteEvents = ObserveFavoriteEventsUseCase(favoritesRepository),
		shareRecipe = ShareRecipeUseCase(
			object : ShareRepository {
				override fun shareText(text: String, title: String?) = Unit
			},
		),
		trackEvent = TrackEventUseCase(FakeAnalyticsRepository()),
		logBreadcrumb = LogBreadcrumbUseCase(FakeCrashRepository()),
		sendHandledException = SendHandledExceptionUseCase(FakeCrashRepository()),
		completeCookingVoiceOnboarding = CompleteCookingVoiceOnboardingUseCase(
			cookingVoiceOnboardingRepository,
		),
		isCookingVoiceOnboardingCompleted = IsCookingVoiceOnboardingCompletedUseCase(
			cookingVoiceOnboardingRepository,
		),
		isCookingVoiceControlUsed = IsCookingVoiceControlUsedUseCase(
			cookingVoiceControlUsageRepository,
		),
		markCookingVoiceControlUsed = MarkCookingVoiceControlUsedUseCase(
			cookingVoiceControlUsageRepository,
		),
		recipeId = recipeId,
		sessionKey = null,
	)
}

private class FakeReviewPromptRepository : ReviewPromptRepository {

	override suspend fun recordCompletedCook() = Unit

	override suspend fun recordCreatedCookbook() = Unit

	override suspend fun recordAddedFavorite() = Unit

	override suspend fun maybeRequestInAppReview(): Boolean = false
}
