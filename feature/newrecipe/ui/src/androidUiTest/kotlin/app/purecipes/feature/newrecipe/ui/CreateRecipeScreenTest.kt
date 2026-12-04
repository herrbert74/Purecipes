package app.purecipes.feature.newrecipe.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.purecipes.feature.analytics.domain.usecase.LogBreadcrumbUseCase
import app.purecipes.feature.analytics.domain.usecase.SendHandledExceptionUseCase
import app.purecipes.feature.analytics.domain.usecase.TrackEventUseCase
import app.purecipes.feature.measurement.domain.usecase.ObserveMeasurementPreferencesUseCase
import app.purecipes.feature.newrecipe.domain.usecase.EstimateRecipeNutritionUseCase
import app.purecipes.feature.newrecipe.domain.usecase.GetCreatedRecipesUseCase
import app.purecipes.feature.newrecipe.domain.usecase.SaveCreatedRecipeUseCase
import app.purecipes.feature.subscription.domain.usecase.ObservePremiumStatusUseCase
import app.purecipes.shared.domain.model.Appliance
import app.purecipes.shared.domain.model.MeasurementPreferences
import app.purecipes.shared.domain.model.MeasurementSystem
import app.purecipes.shared.domain.model.NutritionSummary
import app.purecipes.shared.testfixtures.fake.FakeAnalyticsRepository
import app.purecipes.shared.testfixtures.fake.FakeCrashRepository
import app.purecipes.shared.testfixtures.fake.FakeCreatedRecipeRepository
import app.purecipes.shared.testfixtures.fake.FakeMeasurementPreferencesRepository
import app.purecipes.shared.testfixtures.fake.FakeMonetisationDebugOverridesRepository
import app.purecipes.shared.testfixtures.fake.FakeRecipeNutritionEstimateRepository
import app.purecipes.shared.testfixtures.fake.FakeSubscriptionRepository
import app.purecipes.shared.testfixtures.uitest.AccessibilityCheckSuppression
import app.purecipes.shared.testfixtures.uitest.PurecipesAccessibilityChecks
import app.purecipes.shared.testfixtures.uitest.UiTestEssential
import app.purecipes.shared.testfixtures.uitest.UiTestNewRecipe
import app.purecipes.shared.testfixtures.uitest.runRecompositionTrackingUiTest
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.github.michaelbull.result.Ok
import dejavu.setTrackedContent
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val STEP_REORDER_LONG_PRESS_MILLIS = 700L
private const val STEP_REORDER_DRAG_STEPS = 40
private const val STEP_REORDER_DRAG_STEP_DISTANCE = -80f
private const val STEP_REORDER_DRAG_FRAME_DELAY_MILLIS = 16L

@RunWith(AndroidJUnit4::class)
@UiTestNewRecipe
class CreateRecipeScreenTest {

	@Before
	fun suppressSegmentedSectionTouchTargets() {
		CreateRecipeSection.entries.forEach { section ->
			PurecipesAccessibilityChecks.suppress(
				AccessibilityCheckSuppression(
					checkClassName = "TouchTargetSizeCheck",
					hierarchyContains = section.testTag,
				),
			)
		}
	}

	@After
	fun clearAccessibilitySuppressions() {
		PurecipesAccessibilityChecks.clearSuppressions()
	}

	@Test
	@UiTestEssential
	fun createRecipeScreenSavesAndDisplaysRecipe() = runRecompositionTrackingUiTest {
		val repository = FakeCreatedRecipeRepository()
		var saved = false
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					onSaveSuccess = { saved = true },
					viewModel = createRecipeViewModelForTest(repository = repository),
				)
			}
		}

		onNodeWithTag("createRecipeTitleField").performTextInput("Roasted Carrots")
		onNodeWithTag("createRecipeDescriptionField").performTextInput("Sweet and savory side dish.")
		onNodeWithTag("createRecipeImagePickButton").performScrollTo().assertIsDisplayed()
		selectCreateRecipeSection(CreateRecipeSection.Steps)
		onNodeWithTag("createRecipeStepField0").performScrollTo().performTextInput("Trim the carrots")
		onNodeWithTag("createRecipeAddStepButton").performScrollTo().performClick()
		onNodeWithTag("createRecipeStepField1").performScrollTo().performTextInput("Roast until tender")
		onNodeWithTag("createRecipeSaveButton").performScrollTo().performClick()
		waitForIdle()
		waitUntil(timeoutMillis = 5_000) { repository.savedRequests.size == 1 }

		onNodeWithText("Recipe uploaded.").performScrollTo().assertIsDisplayed()
		repository.savedRequests.size shouldBe 1
		saved shouldBe true
	}

	@Test
	fun createRecipeScreenDisablesFormWhileImageImportIsInProgress() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
					rememberImagePicker = { _, onImportStateChange, _ ->
						object : RecipeImagePickerLauncher {
							override fun launch() {
								onImportStateChange(true)
							}
						}
					},
				)
			}
		}

		onNodeWithTag("createRecipeImagePickButton").performScrollTo().performClick()

		onNodeWithText("Importing image").assertIsDisplayed()
		onNodeWithText("Preparing image preview...").assertIsDisplayed()
		onNodeWithTag("createRecipeSaveButton").assertIsNotEnabled()
	}

	@Test
	fun createRecipeScreenShowsImageImportErrorAndReEnablesForm() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
					rememberImagePicker = { _, onImportStateChange, onPickerError ->
						object : RecipeImagePickerLauncher {
							override fun launch() {
								onImportStateChange(true)
								onPickerError("Could not import the selected image.")
							}
						}
					},
				)
			}
		}

		onNodeWithTag("createRecipeImagePickButton").performScrollTo().performClick()

		onNodeWithText("Could not import the selected image.").performScrollTo().assertIsDisplayed()
		onNodeWithTag("createRecipeImagePickButton").assertIsEnabled()
		onNodeWithTag("createRecipeSaveButton").assertIsEnabled()
	}

	@Test
	fun createRecipeScreenOpensPaywallWhenFreeUserTapsPrivateRecipe() = runRecompositionTrackingUiTest {
		var openedPaywall: String? = null
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					onOpenPaywall = { feature -> openedPaywall = feature },
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		onNodeWithTag("createRecipePrivacySwitch").performScrollTo().assertIsDisplayed()
		onNodeWithText("Private recipe").performScrollTo().performClick()
		waitForIdle()

		openedPaywall shouldBe "private_recipes"
	}

	@Test
	fun createRecipeScreenOpensCuisinePicker() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		onNodeWithTag("createRecipeCuisineField").performScrollTo().performClick()

		onNodeWithTag(CUISINE_NONE_OPTION_TAG).assertIsDisplayed()
		onNodeWithText("No cuisine", useUnmergedTree = true).assertIsDisplayed()
		onNodeWithText("American", useUnmergedTree = true).assertIsDisplayed()
		onAllNodesWithText("Italian", useUnmergedTree = true).fetchSemanticsNodes().size shouldBe 1
		onNodeWithText("American", useUnmergedTree = true).performClick()
		onNodeWithText("American").assertIsDisplayed()
	}

	@Test
	fun createRecipeScreenSelectsAppliance() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		onNodeWithTag(APPLIANCES_FIELD_TAG).performScrollTo().performClick()
		onNodeWithText("Air Fryer", useUnmergedTree = true).assertIsDisplayed()
		onNodeWithTag(createRecipeApplianceItemTag(Appliance.AIR_FRYER)).performClick()
	}

	@Test
	fun createRecipeScreenAddsAnotherStepField() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		selectCreateRecipeSection(CreateRecipeSection.Steps)
		onNodeWithTag("createRecipeStepField0").performScrollTo().performClick()
		onNodeWithTag("createRecipeAddStepButton").performScrollTo().performClick()
		waitForIdle()

		onNodeWithTag("createRecipeStepField1")
			.performScrollTo()
			.assertIsDisplayed()
			.assertIsFocused()
	}

	@Test
	fun createRecipeScreenReordersSteps() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		selectCreateRecipeSection(CreateRecipeSection.Steps)
		onNodeWithTag("createRecipeStepField0").performScrollTo().performTextInput("First")
		onNodeWithTag("createRecipeAddStepButton").performScrollTo().performClick()
		onNodeWithTag("createRecipeStepField1").performScrollTo().performTextInput("Second")
		waitForIdle()

		onNodeWithTag("createRecipeReorderStepButton1", useUnmergedTree = true).performTouchInput {
			down(center)
			advanceEventTime(STEP_REORDER_LONG_PRESS_MILLIS)
			repeat(STEP_REORDER_DRAG_STEPS) {
				moveBy(Offset(x = 0f, y = STEP_REORDER_DRAG_STEP_DISTANCE))
				advanceEventTime(STEP_REORDER_DRAG_FRAME_DELAY_MILLIS)
			}
			up()
		}
		waitForIdle()

		onNodeWithTag("createRecipeStepField0").performScrollTo().assertTextContains("Second")
		onNodeWithTag("createRecipeStepField1").performScrollTo().assertTextContains("First")
	}

	@Test
	fun createRecipeScreenRetainsFormDataAfterConfigurationChange() = runRecompositionTrackingUiTest {
		var compositionGeneration by mutableIntStateOf(0)
		val viewModel = createRecipeViewModelForTest()
		setTrackedContent {
			PurecipesTheme {
				key(compositionGeneration) {
					CreateRecipeScreen(
						canUploadRecipes = true,
						viewModel = viewModel,
					)
				}
			}
		}

		onNodeWithTag("createRecipeTitleField").performTextInput("Roasted Carrots")
		onNodeWithTag("createRecipeDescriptionField").performTextInput("Sweet and savory side dish.")
		onNodeWithTag(TOTAL_TIME_ROW_TAG).performScrollTo().performClick()
		onNodeWithTag("createRecipeTotalTimeField").performScrollTo().performTextInput("25")
		onNodeWithTag(YIELDS_ROW_TAG).performScrollTo().performClick()
		onNodeWithTag("createRecipeYieldsField").performScrollTo().performTextInput("4 servings")
		selectCreateRecipeSection(CreateRecipeSection.Ingredients)
		openIngredientEditor(index = 0)
		onNodeWithTag("createRecipeIngredientNameField0").performScrollTo().performTextInput("carrots")
		selectCreateRecipeSection(CreateRecipeSection.Steps)
		onNodeWithTag("createRecipeStepField0").performScrollTo().performTextInput("Trim the carrots")
		waitForIdle()

		compositionGeneration += 1
		waitForIdle()

		onNodeWithTag("createRecipeStepField0").assertTextContains("Trim the carrots")
		onNodeWithTag("createRecipeTitleField").assertDoesNotExist()
		selectCreateRecipeSection(CreateRecipeSection.About)
		onNodeWithTag("createRecipeTitleField").assertTextContains("Roasted Carrots")
		onNodeWithTag("createRecipeDescriptionField").assertTextContains("Sweet and savory side dish.")
		onNodeWithTag("createRecipeTotalTimeField").performScrollTo().assertTextContains("25")
		onNodeWithTag("createRecipeYieldsField").performScrollTo().assertTextContains("4 servings")
		selectCreateRecipeSection(CreateRecipeSection.Ingredients)
		openIngredientEditor(index = 0)
		onNodeWithTag("createRecipeIngredientNameField0").performScrollTo().assertTextContains("carrots")
		selectCreateRecipeSection(CreateRecipeSection.Steps)
		onNodeWithTag("createRecipeStepField0").performScrollTo().assertTextContains("Trim the carrots")
	}

	@Test
	fun createRecipePasteDialogRetainsTextAfterConfigurationChange() = runRecompositionTrackingUiTest {
		var compositionGeneration by mutableIntStateOf(0)
		val viewModel = createRecipeViewModelForTest()
		setTrackedContent {
			PurecipesTheme {
				key(compositionGeneration) {
					CreateRecipeScreen(
						canUploadRecipes = true,
						viewModel = viewModel,
					)
				}
			}
		}

		selectCreateRecipeSection(CreateRecipeSection.Ingredients)
		onNodeWithTag(INGREDIENTS_PASTE_BUTTON_TAG).performScrollTo().performClick()
		waitUntil(timeoutMillis = 5_000) {
			onAllNodesWithTag(INGREDIENTS_PASTE_FIELD_TAG).fetchSemanticsNodes().isNotEmpty()
		}
		onNodeWithTag(INGREDIENTS_PASTE_FIELD_TAG).performTextInput("2 carrots")
		waitForIdle()

		compositionGeneration += 1
		waitForIdle()

		waitUntil(timeoutMillis = 5_000) {
			onAllNodesWithTag(INGREDIENTS_PASTE_FIELD_TAG).fetchSemanticsNodes().isNotEmpty()
		}
		onNodeWithTag(INGREDIENTS_PASTE_FIELD_TAG).assertTextContains("2 carrots")
	}

	@Test
	fun createRecipeScreenMovesStepUpWithButton() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		selectCreateRecipeSection(CreateRecipeSection.Steps)
		onNodeWithTag("createRecipeStepField0").performScrollTo().performTextInput("First")
		onNodeWithTag("createRecipeAddStepButton").performScrollTo().performClick()
		onNodeWithTag("createRecipeStepField1").performScrollTo().performTextInput("Second")
		waitForIdle()

		onNodeWithTag("createRecipeMoveStepUpButton1").performScrollTo().performClick()
		waitForIdle()

		onNodeWithTag("createRecipeStepField0").performScrollTo().assertTextContains("Second")
		onNodeWithTag("createRecipeStepField1").performScrollTo().assertTextContains("First")
	}

	@Test
	fun createRecipeScreenJumpsToStepsWhenSaveHasNoSteps() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		onNodeWithTag("createRecipeTitleField").performTextInput("Roasted Carrots")
		onNodeWithTag("createRecipeDescriptionField").performTextInput("Sweet and savory side dish.")
		onNodeWithTag("createRecipeSaveButton").performClick()
		waitForIdle()

		onNodeWithTag("createRecipeStepField0").assertIsDisplayed()
		onNodeWithTag("createRecipeTitleField").assertDoesNotExist()
		onNodeWithText(CREATE_RECIPE_STEP_REQUIRED_MESSAGE).assertIsDisplayed()
	}

	@Test
	fun createRecipeScreenShowsTitleErrorOnTitleField() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		onNodeWithTag("createRecipeSaveButton").performClick()
		waitForIdle()

		onNodeWithTag(TITLE_FIELD_TAG).assertIsDisplayed()
		onNodeWithText(CREATE_RECIPE_TITLE_REQUIRED_MESSAGE).assertIsDisplayed()
		onNodeWithTag("createRecipeStepField0").assertDoesNotExist()
	}

	@Test
	fun createRecipeScreenShowsIngredientNameErrorOnIngredientField() = runRecompositionTrackingUiTest {
		val viewModel = createRecipeViewModelForTest()
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = viewModel,
				)
			}
		}

		viewModel.onTitleChange("Roasted Carrots")
		viewModel.onDescriptionChange("Sweet and savory side dish.")
		viewModel.ingredientsEditor.onRowChange(
			index = 0,
			row = IngredientRowInput(
				primary = IngredientPartInput(amount = "200", unit = "g"),
			),
		)
		viewModel.saveRecipe()
		waitForIdle()

		onNodeWithTag("${INGREDIENT_NAME_FIELD_TAG_PREFIX}0").assertIsDisplayed()
		onNodeWithText(CREATE_RECIPE_INGREDIENT_NAME_REQUIRED_MESSAGE).assertIsDisplayed()
	}

	@Test
	fun createRecipeScreenHidesOtherSectionsWhenSwitching() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		onNodeWithTag("createRecipeTitleField").assertIsDisplayed()
		onNodeWithTag("createRecipeStepField0").assertDoesNotExist()
		onNodeWithTag("createRecipeIngredientNameField0").assertDoesNotExist()

		selectCreateRecipeSection(CreateRecipeSection.Ingredients)
		openIngredientEditor(index = 0)
		onNodeWithTag("createRecipeIngredientNameField0").assertIsDisplayed()
		onNodeWithTag("createRecipeTitleField").assertDoesNotExist()
		onNodeWithTag("createRecipeStepField0").assertDoesNotExist()

		selectCreateRecipeSection(CreateRecipeSection.Steps)
		onNodeWithTag("createRecipeStepField0").assertIsDisplayed()
		onNodeWithTag("createRecipeTitleField").assertDoesNotExist()
		onNodeWithTag("createRecipeIngredientNameField0").assertDoesNotExist()
	}

	@Test
	fun createRecipeScreenKeepsAmountAndUnitWhenEditingIngredientName() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		selectCreateRecipeSection(CreateRecipeSection.Ingredients)
		openIngredientEditor(index = 0)
		onNodeWithTag("${INGREDIENT_AMOUNT_FIELD_TAG_PREFIX}0").performTextInput("200")
		onNodeWithTag("${INGREDIENT_UNIT_FIELD_TAG_PREFIX}0").performClick()
		waitForIdle()
		onNodeWithText("g", useUnmergedTree = true).performClick()
		waitForIdle()
		onNodeWithTag("${INGREDIENT_NAME_FIELD_TAG_PREFIX}0").performTextInput("carrots")
		waitForIdle()

		onNodeWithTag("${INGREDIENT_AMOUNT_FIELD_TAG_PREFIX}0").assertTextContains("200")
		onNodeWithTag("${INGREDIENT_NAME_FIELD_TAG_PREFIX}0").assertTextContains("carrots")
		onNodeWithText("g").assertIsDisplayed()
	}

	@Test
	fun createRecipeScreenKeepsOptionalControlOnTheExpandedIngredient() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		selectCreateRecipeSection(CreateRecipeSection.Ingredients)
		openIngredientEditor(index = 0)
		onNodeWithTag("${INGREDIENT_NAME_FIELD_TAG_PREFIX}0").performTextInput("carrots")
		onNodeWithTag("${INGREDIENT_OPTIONAL_TAG_PREFIX}0").performScrollTo().performClick()
		onNodeWithText("carrots · Optional").assertIsDisplayed()
		onNodeWithTag(INGREDIENTS_ADD_BUTTON_TAG).performScrollTo().performClick()
		waitUntil(timeoutMillis = 5_000) {
			onAllNodesWithTag("${INGREDIENT_OPTIONAL_TAG_PREFIX}0").fetchSemanticsNodes().isEmpty() &&
				onAllNodesWithTag("${INGREDIENT_OPTIONAL_TAG_PREFIX}1").fetchSemanticsNodes().isNotEmpty()
		}

		onNodeWithText("carrots · Optional").performScrollTo().assertIsDisplayed()
		onNodeWithTag("${INGREDIENT_OPTIONAL_TAG_PREFIX}0").assertDoesNotExist()
		onNodeWithText("Ingredient 2").performScrollTo().assertIsDisplayed()
		onNodeWithTag("${INGREDIENT_OPTIONAL_TAG_PREFIX}1").performScrollTo().assertIsDisplayed()
	}

	@Test
	fun createRecipeScreenShowsUnitDropdownOptions() = runRecompositionTrackingUiTest {
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(),
				)
			}
		}

		selectCreateRecipeSection(CreateRecipeSection.Ingredients)
		openIngredientEditor(index = 0)
		onNodeWithTag("${INGREDIENT_UNIT_FIELD_TAG_PREFIX}0").performClick()
		waitForIdle()

		onNodeWithText("g", useUnmergedTree = true).assertIsDisplayed()
		onNodeWithText("ml", useUnmergedTree = true).assertIsDisplayed()
		onNodeWithText("oz", useUnmergedTree = true).assertDoesNotExist()
	}

	@Test
	fun createRecipeNutritionEstimateShowsSaltForMetricPreferences() = runRecompositionTrackingUiTest {
		val estimateRepository = FakeRecipeNutritionEstimateRepository(
			estimateResult = Ok(NutritionSummary(calories = 180.0, sodium = 500.0)),
		)
		val measurementRepository = FakeMeasurementPreferencesRepository(
			defaults = MeasurementPreferences(preferredSystem = MeasurementSystem.METRIC),
		)
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(
						estimateRepository = estimateRepository,
						measurementRepository = measurementRepository,
					),
				)
			}
		}

		selectCreateRecipeSection(CreateRecipeSection.Ingredients)
		openIngredientEditor(index = 0)
		onNodeWithTag("${INGREDIENT_AMOUNT_FIELD_TAG_PREFIX}0").performTextInput("100")
		onNodeWithTag("${INGREDIENT_NAME_FIELD_TAG_PREFIX}0").performTextInput("olives")
		waitUntil(timeoutMillis = 5_000) {
			onAllNodesWithText("Salt: 1.25 g").fetchSemanticsNodes().isNotEmpty()
		}

		onNodeWithText("Salt: 1.25 g").performScrollTo().assertIsDisplayed()
		onNodeWithText("Sodium: 500 mg").assertDoesNotExist()
	}

	@Test
	fun createRecipeNutritionEstimateShowsSodiumForImperialPreferences() = runRecompositionTrackingUiTest {
		val estimateRepository = FakeRecipeNutritionEstimateRepository(
			estimateResult = Ok(NutritionSummary(calories = 180.0, sodium = 500.0)),
		)
		val measurementRepository = FakeMeasurementPreferencesRepository(
			defaults = MeasurementPreferences(preferredSystem = MeasurementSystem.IMPERIAL),
		)
		setTrackedContent {
			PurecipesTheme {
				CreateRecipeScreen(
					canUploadRecipes = true,
					viewModel = createRecipeViewModelForTest(
						estimateRepository = estimateRepository,
						measurementRepository = measurementRepository,
					),
				)
			}
		}

		selectCreateRecipeSection(CreateRecipeSection.Ingredients)
		openIngredientEditor(index = 0)
		onNodeWithTag("${INGREDIENT_AMOUNT_FIELD_TAG_PREFIX}0").performTextInput("100")
		onNodeWithTag("${INGREDIENT_NAME_FIELD_TAG_PREFIX}0").performTextInput("olives")
		waitUntil(timeoutMillis = 5_000) {
			onAllNodesWithText("Sodium: 500 mg").fetchSemanticsNodes().isNotEmpty()
		}

		onNodeWithText("Sodium: 500 mg").performScrollTo().assertIsDisplayed()
		onNodeWithText("Salt: 1.25 g").assertDoesNotExist()
	}
}

private fun createRecipeViewModelForTest(
	repository: FakeCreatedRecipeRepository = FakeCreatedRecipeRepository(),
	estimateRepository: FakeRecipeNutritionEstimateRepository = FakeRecipeNutritionEstimateRepository(),
	measurementRepository: FakeMeasurementPreferencesRepository = FakeMeasurementPreferencesRepository(),
): CreateRecipeViewModel = CreateRecipeViewModel(
	getCreatedRecipes = GetCreatedRecipesUseCase(repository),
	saveCreatedRecipe = SaveCreatedRecipeUseCase(repository),
	estimateRecipeNutrition = EstimateRecipeNutritionUseCase(estimateRepository),
	trackEvent = TrackEventUseCase(FakeAnalyticsRepository()),
	logBreadcrumb = LogBreadcrumbUseCase(FakeCrashRepository()),
	sendHandledException = SendHandledExceptionUseCase(FakeCrashRepository()),
	observePremiumStatus = ObservePremiumStatusUseCase(
		FakeSubscriptionRepository(),
		FakeMonetisationDebugOverridesRepository(),
	),
	observeMeasurementPreferences = ObserveMeasurementPreferencesUseCase(
		measurementRepository,
	),
)

private fun ComposeUiTest.selectCreateRecipeSection(
	section: CreateRecipeSection,
) {
	repeat(times = 3) {
		if (isCreateRecipeSectionShowing(section)) {
			return
		}
		onNodeWithTag(section.testTag).performClick()
		waitForIdle()
	}
	waitUntil(timeoutMillis = 5_000) { isCreateRecipeSectionShowing(section) }
}

private fun ComposeUiTest.openIngredientEditor(index: Int) {
	val nameTag = "$INGREDIENT_NAME_FIELD_TAG_PREFIX$index"
	waitUntil(timeoutMillis = 5_000) {
		onAllNodesWithTag(nameTag).fetchSemanticsNodes().isNotEmpty() ||
			onAllNodesWithTag(INGREDIENTS_ADD_BUTTON_TAG).fetchSemanticsNodes().isNotEmpty()
	}
	if (onAllNodesWithTag(nameTag).fetchSemanticsNodes().isNotEmpty()) {
		return
	}
	onNodeWithTag("$INGREDIENT_ROW_TAG_PREFIX$index", useUnmergedTree = true)
		.performScrollTo()
		.performClick()
	waitUntil(timeoutMillis = 5_000) {
		onAllNodesWithTag(nameTag).fetchSemanticsNodes().isNotEmpty()
	}
}

private fun ComposeUiTest.isCreateRecipeSectionShowing(section: CreateRecipeSection): Boolean =
	when (section) {
		CreateRecipeSection.About ->
			onAllNodesWithTag(TITLE_FIELD_TAG).fetchSemanticsNodes().isNotEmpty()

		CreateRecipeSection.Ingredients ->
			onAllNodesWithTag(INGREDIENTS_ADD_BUTTON_TAG).fetchSemanticsNodes().isNotEmpty()

		CreateRecipeSection.Steps ->
			onAllNodesWithTag("${STEP_FIELD_TAG_PREFIX}0").fetchSemanticsNodes().isNotEmpty()
	}
