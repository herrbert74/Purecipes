package app.purecipes.feature.recipedetails.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.purecipes.feature.analytics.domain.model.AnalyticsOrigin
import app.purecipes.feature.analytics.domain.usecase.LogBreadcrumbUseCase
import app.purecipes.feature.analytics.domain.usecase.SendHandledExceptionUseCase
import app.purecipes.feature.analytics.domain.usecase.TrackEventUseCase
import app.purecipes.feature.library.domain.usecase.AddFavoriteRecipeUseCase
import app.purecipes.feature.library.domain.usecase.AddRecipeToCookbookUseCase
import app.purecipes.feature.library.domain.usecase.CreateCookbookUseCase
import app.purecipes.feature.library.domain.usecase.GetCookbooksPageUseCase
import app.purecipes.feature.library.domain.usecase.GetRecipeCookbooksUseCase
import app.purecipes.feature.library.domain.usecase.ObserveCookbookMembershipEventsUseCase
import app.purecipes.feature.library.domain.usecase.ObserveFavoriteEventsUseCase
import app.purecipes.feature.library.domain.usecase.RemoveFavoriteRecipeUseCase
import app.purecipes.feature.measurement.domain.usecase.MarkMeasurementMismatchSeenUseCase
import app.purecipes.feature.measurement.domain.usecase.ObserveMeasurementPreferencesUseCase
import app.purecipes.feature.measurement.domain.usecase.ProcessRecipeDetailsForMeasurementPreferencesUseCase
import app.purecipes.feature.recipedetails.domain.usecase.GetRecipeDetailsUseCase
import app.purecipes.feature.recipedetails.domain.usecase.RecordRecipeActivityUseCase
import app.purecipes.feature.review.domain.usecase.MaybeRequestInAppReviewUseCase
import app.purecipes.feature.review.domain.usecase.RecordAddedFavoriteUseCase
import app.purecipes.feature.review.domain.usecase.RecordCreatedCookbookUseCase
import app.purecipes.feature.sharing.domain.repository.ShareRepository
import app.purecipes.feature.sharing.domain.usecase.ShareRecipeUseCase
import app.purecipes.shared.domain.model.Appliance
import app.purecipes.shared.domain.model.Cuisine
import app.purecipes.shared.domain.model.DifficultyLevel
import app.purecipes.shared.domain.model.IngredientGroup
import app.purecipes.shared.domain.model.MeasurementPreferences
import app.purecipes.shared.domain.model.MeasurementSystem
import app.purecipes.shared.domain.model.NutritionSummary
import app.purecipes.shared.domain.model.RecipeNutrition
import app.purecipes.shared.testfixtures.fake.FakeAnalyticsRepository
import app.purecipes.shared.testfixtures.fake.FakeCookbooksRepository
import app.purecipes.shared.testfixtures.fake.FakeCrashRepository
import app.purecipes.shared.testfixtures.fake.FakeFavoritesRepository
import app.purecipes.shared.testfixtures.fake.FakeMeasurementPreferencesRepository
import app.purecipes.shared.testfixtures.fake.FakeRecipeActivityRepository
import app.purecipes.shared.testfixtures.fake.FakeRecipeDetailsRepository
import app.purecipes.shared.testfixtures.fake.FakeReviewPromptRepository
import app.purecipes.shared.testfixtures.fake.fakeRecipeDetails
import app.purecipes.shared.testfixtures.fake.recipeIngredients
import app.purecipes.shared.testfixtures.uitest.UiTestEssential
import app.purecipes.shared.testfixtures.uitest.UiTestRecipeDetails
import app.purecipes.shared.testfixtures.uitest.runRecompositionTrackingUiTest
import app.purecipes.shared.ui.component.molecule.RecipeDetailsSection
import app.purecipes.shared.ui.component.organism.NUTRITION_FACTS_BUTTON_TAG
import app.purecipes.shared.ui.theme.PurecipesTheme
import dejavu.setTrackedContent
import io.kotest.matchers.booleans.shouldBeTrue
import org.junit.Test
import org.junit.runner.RunWith

private const val RECIPE_ID = 7
private const val SESSION_KEY = "user-7"

@RunWith(AndroidJUnit4::class)
@UiTestRecipeDetails
class RecipeDetailsScreenTest {

	@Test
	@UiTestEssential
	fun recipeDetailsScreenShowsTitleIngredientsAndSteps() = runRecompositionTrackingUiTest {
		val favoritesRepository = FakeFavoritesRepository()
		val cookbooksRepository = FakeCookbooksRepository()
		val measurementRepository = FakeMeasurementPreferencesRepository()
		setTrackedContent {
			PurecipesTheme {
				RecipeDetailsScreen(
					recipeId = RECIPE_ID,
					canManageFavorites = true,
					onOpenMeasurementPreferences = {},
					onBack = {},
					onStartCooking = {},
					viewModel = recipeDetailsViewModelForTest(
						favoritesRepository = favoritesRepository,
						cookbooksRepository = cookbooksRepository,
						measurementRepository = measurementRepository,
						recipeDetailsRepository = FakeRecipeDetailsRepository(
							fakeRecipeDetails(
								id = 7,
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
							).copy(
								difficultyLevel = DifficultyLevel.EASY,
								appliances = setOf(Appliance.OVEN),
								nutrition = RecipeNutrition(
									recipeTotals = NutritionSummary(calories = 180.0, protein = 3.0),
								),
							),
						),
					),
				)
			}
		}

		onNodeWithTag(RECIPE_DETAILS_TOP_BAR_TAG).assertIsDisplayed()
		onNodeWithText("Roasted Carrots").assertIsDisplayed()
		onNodeWithText("Sweet and savory side dish.").assertIsDisplayed()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasText("35 min"))
		onNodeWithText("35 min").assertIsDisplayed()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasTestTag("metadataPillChip:Oven"))
		onNodeWithTag("metadataPillChip:Oven").assertIsDisplayed()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasText("Start cooking"))
		onNodeWithText("Start cooking").assertIsDisplayed()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasTestTag(RecipeDetailsSection.Ingredients.testTag))
		onNodeWithTag(RecipeDetailsSection.Ingredients.testTag).assertIsDisplayed()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasText("- 6 carrots"))
		onNodeWithText("- 6 carrots").assertIsDisplayed()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasTestTag(RecipeDetailsSection.Method.testTag))
		onNodeWithTag(RecipeDetailsSection.Method.testTag).performClick()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasText("Trim the carrots"))
		onNodeWithText("Trim the carrots").assertIsDisplayed()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasText("Roast until tender"))
		onNodeWithText("Roast until tender").assertIsDisplayed()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasTestTag(RecipeDetailsSection.Nutrition.testTag))
		onNodeWithTag(RecipeDetailsSection.Nutrition.testTag).performClick()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasText("Nutrition estimate"))
		onNodeWithText("Nutrition estimate").assertIsDisplayed()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasTestTag(NUTRITION_FACTS_BUTTON_TAG))
		onNodeWithTag(NUTRITION_FACTS_BUTTON_TAG).assertIsDisplayed()
	}

	@Test
	@UiTestEssential
	fun recipeDetailsTopBarShowsCloseButtonInTwoPaneMode() = runRecompositionTrackingUiTest {
		var closed = false
		setTrackedContent {
			PurecipesTheme {
				RecipeDetailsTopBar(
					title = "Roasted Carrots",
					showBackNavigation = false,
					isPrivate = false,
					onBack = { closed = true },
					onShare = {},
				)
			}
		}

		onNodeWithContentDescription("Close").assertIsDisplayed().performClick()
		closed.shouldBeTrue()
	}

	@Test
	fun recipeDetailsNutritionShowsSaltForMetricPreferences() = runRecompositionTrackingUiTest {
		val measurementRepository = FakeMeasurementPreferencesRepository(
			defaults = MeasurementPreferences(preferredSystem = MeasurementSystem.METRIC),
		)
		setTrackedContent {
			PurecipesTheme {
				RecipeDetailsScreen(
					recipeId = RECIPE_ID,
					canManageFavorites = true,
					onOpenMeasurementPreferences = {},
					onBack = {},
					onStartCooking = {},
					viewModel = recipeDetailsViewModelForTest(
						measurementRepository = measurementRepository,
						recipeDetailsRepository = FakeRecipeDetailsRepository(
							fakeRecipeDetails(id = RECIPE_ID).copy(
								nutrition = RecipeNutrition(
									recipeTotals = NutritionSummary(
										calories = 240.0,
										sodium = 500.0,
									),
								),
							),
						),
					),
				)
			}
		}

		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasTestTag(RecipeDetailsSection.Nutrition.testTag))
		onNodeWithTag(RecipeDetailsSection.Nutrition.testTag).performClick()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasText("Salt: 1.25 g"))
		onNodeWithText("Salt: 1.25 g").assertIsDisplayed()
		onNodeWithText("Sodium: 500 mg").assertDoesNotExist()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasTestTag(NUTRITION_FACTS_BUTTON_TAG))
		onNodeWithTag(NUTRITION_FACTS_BUTTON_TAG).performClick()
		onNodeWithText("Salt").assertIsDisplayed()
		onNodeWithText("1.25 g").assertIsDisplayed()
		onNodeWithText("Sodium").assertDoesNotExist()
	}

	@Test
	fun recipeDetailsNutritionShowsSodiumForImperialPreferences() = runRecompositionTrackingUiTest {
		val measurementRepository = FakeMeasurementPreferencesRepository(
			defaults = MeasurementPreferences(preferredSystem = MeasurementSystem.IMPERIAL),
		)
		setTrackedContent {
			PurecipesTheme {
				RecipeDetailsScreen(
					recipeId = RECIPE_ID,
					canManageFavorites = true,
					onOpenMeasurementPreferences = {},
					onBack = {},
					onStartCooking = {},
					viewModel = recipeDetailsViewModelForTest(
						measurementRepository = measurementRepository,
						recipeDetailsRepository = FakeRecipeDetailsRepository(
							fakeRecipeDetails(id = RECIPE_ID).copy(
								nutrition = RecipeNutrition(
									recipeTotals = NutritionSummary(
										calories = 240.0,
										sodium = 500.0,
									),
								),
							),
						),
					),
				)
			}
		}

		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasTestTag(RecipeDetailsSection.Nutrition.testTag))
		onNodeWithTag(RecipeDetailsSection.Nutrition.testTag).performClick()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasText("Sodium: 500 mg"))
		onNodeWithText("Sodium: 500 mg").assertIsDisplayed()
		onNodeWithText("Salt: 1.25 g").assertDoesNotExist()
		onNodeWithTag(RECIPE_DETAILS_CONTENT_TAG)
			.performScrollToNode(hasTestTag(NUTRITION_FACTS_BUTTON_TAG))
		onNodeWithTag(NUTRITION_FACTS_BUTTON_TAG).performClick()
		onNodeWithText("Sodium").assertIsDisplayed()
		onNodeWithText("500 mg").assertIsDisplayed()
		onNodeWithText("Salt").assertDoesNotExist()
	}
}

private fun recipeDetailsViewModelForTest(
	favoritesRepository: FakeFavoritesRepository = FakeFavoritesRepository(),
	cookbooksRepository: FakeCookbooksRepository = FakeCookbooksRepository(),
	measurementRepository: FakeMeasurementPreferencesRepository = FakeMeasurementPreferencesRepository(),
	recipeDetailsRepository: FakeRecipeDetailsRepository = FakeRecipeDetailsRepository(fakeRecipeDetails()),
): RecipeDetailsViewModel = RecipeDetailsViewModel(
	addFavoriteRecipe = AddFavoriteRecipeUseCase(favoritesRepository),
	getRecipeDetails = GetRecipeDetailsUseCase(recipeDetailsRepository),
	observeMeasurementPreferences = ObserveMeasurementPreferencesUseCase(measurementRepository),
	markMeasurementMismatchSeen = MarkMeasurementMismatchSeenUseCase(measurementRepository),
	processRecipeDetailsForMeasurementPreferences = ProcessRecipeDetailsForMeasurementPreferencesUseCase(),
	removeFavoriteRecipe = RemoveFavoriteRecipeUseCase(favoritesRepository),
	observeFavoriteEvents = ObserveFavoriteEventsUseCase(favoritesRepository),
	observeCookbookMembershipEvents = ObserveCookbookMembershipEventsUseCase(cookbooksRepository),
	trackEvent = TrackEventUseCase(FakeAnalyticsRepository()),
	logBreadcrumb = LogBreadcrumbUseCase(FakeCrashRepository()),
	sendHandledException = SendHandledExceptionUseCase(FakeCrashRepository()),
	getRecipeCookbooks = GetRecipeCookbooksUseCase(cookbooksRepository),
	getCookbooksPage = GetCookbooksPageUseCase(cookbooksRepository),
	createCookbook = CreateCookbookUseCase(cookbooksRepository),
	addRecipeToCookbook = AddRecipeToCookbookUseCase(cookbooksRepository),
	shareRecipe = ShareRecipeUseCase(
		object : ShareRepository {
			override fun shareText(text: String, title: String?) = Unit
		},
	),
	recordRecipeActivity = RecordRecipeActivityUseCase(FakeRecipeActivityRepository()),
	recordAddedFavorite = RecordAddedFavoriteUseCase(FakeReviewPromptRepository()),
	recordCreatedCookbook = RecordCreatedCookbookUseCase(FakeReviewPromptRepository()),
	maybeRequestInAppReview = MaybeRequestInAppReviewUseCase(FakeReviewPromptRepository()),
	recipeId = RECIPE_ID,
	sessionKey = SESSION_KEY,
	origin = AnalyticsOrigin.SEARCH.value,
)
