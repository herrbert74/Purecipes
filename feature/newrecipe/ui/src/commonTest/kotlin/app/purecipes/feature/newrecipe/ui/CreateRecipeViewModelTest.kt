package app.purecipes.feature.newrecipe.ui

import app.purecipes.feature.analytics.domain.model.AnalyticsEvent
import app.purecipes.feature.analytics.domain.model.AnalyticsOrigin
import app.purecipes.feature.analytics.domain.model.AnalyticsPremiumFeature
import app.purecipes.feature.analytics.domain.usecase.LogBreadcrumbUseCase
import app.purecipes.feature.analytics.domain.usecase.SendHandledExceptionUseCase
import app.purecipes.feature.analytics.domain.usecase.TrackEventUseCase
import app.purecipes.feature.measurement.domain.usecase.ObserveMeasurementPreferencesUseCase
import app.purecipes.feature.newrecipe.domain.usecase.EstimateRecipeNutritionUseCase
import app.purecipes.feature.newrecipe.domain.usecase.GetCreatedRecipesUseCase
import app.purecipes.feature.newrecipe.domain.usecase.SaveCreatedRecipeUseCase
import app.purecipes.feature.subscription.domain.model.SubscriptionState
import app.purecipes.feature.subscription.domain.model.SubscriptionStatus
import app.purecipes.feature.subscription.domain.usecase.ObservePremiumStatusUseCase
import app.purecipes.shared.domain.model.Appliance
import app.purecipes.shared.domain.model.Cuisine
import app.purecipes.shared.domain.model.IngredientGroup
import app.purecipes.shared.domain.model.MeasurementPreferences
import app.purecipes.shared.domain.model.MeasurementSystem
import app.purecipes.shared.domain.model.NutritionSummary
import app.purecipes.shared.domain.model.RecipeDetails
import app.purecipes.shared.testfixtures.fake.FakeAnalyticsRepository
import app.purecipes.shared.testfixtures.fake.FakeCrashRepository
import app.purecipes.shared.testfixtures.fake.FakeCreatedRecipeRepository
import app.purecipes.shared.testfixtures.fake.FakeMeasurementPreferencesRepository
import app.purecipes.shared.testfixtures.fake.FakeMonetisationDebugOverridesRepository
import app.purecipes.shared.testfixtures.fake.FakeRecipeNutritionEstimateRepository
import app.purecipes.shared.testfixtures.fake.FakeSubscriptionRepository
import app.purecipes.shared.testfixtures.fake.recipeIngredients
import app.purecipes.shared.testfixtures.runViewModelTest
import com.github.michaelbull.result.Ok
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CreateRecipeViewModelTest {

	@Test
	fun `save validates required fields`() = runViewModelTest {
		val repository = FakeCreatedRecipeRepository()
		val viewModel = createViewModel(repository = repository)

		viewModel.saveRecipe()

		viewModel.fieldErrors.title shouldBe CREATE_RECIPE_TITLE_REQUIRED_MESSAGE
		viewModel.formErrorMessage shouldBe null
		viewModel.selectedSection shouldBe CreateRecipeSection.About
		repository.savedRequests.isEmpty() shouldBe true
	}

	@Test
	fun `save with missing steps jumps to the steps section`() = runViewModelTest {
		val viewModel = createViewModel()

		viewModel.onTitleChange("Tomato Pasta")
		viewModel.onDescriptionChange("Quick weeknight dinner.")
		viewModel.saveRecipe()

		viewModel.fieldErrors.steps shouldBe CREATE_RECIPE_STEP_REQUIRED_MESSAGE
		viewModel.formErrorMessage shouldBe null
		viewModel.selectedSection shouldBe CreateRecipeSection.Steps
	}

	@Test
	fun `save with unnamed ingredient jumps to the ingredients section`() = runViewModelTest {
		val viewModel = createViewModel()

		viewModel.onTitleChange("Tomato Pasta")
		viewModel.onDescriptionChange("Quick weeknight dinner.")
		viewModel.ingredientsEditor.onRowChange(
			index = 0,
			row = IngredientRowInput(
				primary = IngredientPartInput(amount = "200", unit = "g"),
			),
		)
		viewModel.saveRecipe()

		viewModel.fieldErrors.unnamedIngredientIndexes shouldBe listOf(0)
		viewModel.formErrorMessage shouldBe null
		viewModel.selectedSection shouldBe CreateRecipeSection.Ingredients
	}

	@Test
	fun `ingredient name error stays until the ingredient is named`() = runViewModelTest {
		val viewModel = createViewModel()

		viewModel.onTitleChange("Tomato Pasta")
		viewModel.onDescriptionChange("Quick weeknight dinner.")
		viewModel.ingredientsEditor.onRowChange(
			index = 0,
			row = IngredientRowInput(
				primary = IngredientPartInput(amount = "200", unit = "g"),
			),
		)
		viewModel.saveRecipe()
		viewModel.onIngredientsEdited()

		viewModel.fieldErrors.unnamedIngredientIndexes shouldBe listOf(0)

		viewModel.ingredientsEditor.onRowChange(
			index = 0,
			row = IngredientRowInput(
				primary = IngredientPartInput(amount = "200", unit = "g", name = "pasta"),
			),
		)
		viewModel.onIngredientsEdited()

		viewModel.fieldErrors.unnamedIngredientIndexes shouldBe emptyList()
		advanceTimeBy(500)
		advanceUntilIdle()
	}

	@Test
	fun `save with invalid total time keeps the about section and field error`() = runViewModelTest {
		val viewModel = createViewModel()

		viewModel.onTitleChange("Tomato Pasta")
		viewModel.onDescriptionChange("Quick weeknight dinner.")
		viewModel.onTotalTimeChange("twenty")
		viewModel.onStepChange(index = 0, value = "Boil the pasta")
		viewModel.saveRecipe()

		viewModel.fieldErrors.totalTime shouldBe CREATE_RECIPE_TOTAL_TIME_WHOLE_NUMBER_MESSAGE
		viewModel.formErrorMessage shouldBe null
		viewModel.selectedSection shouldBe CreateRecipeSection.About
	}

	@Test
	fun `editing a field clears that field error`() = runViewModelTest {
		val viewModel = createViewModel()

		viewModel.saveRecipe()
		viewModel.fieldErrors.title shouldBe CREATE_RECIPE_TITLE_REQUIRED_MESSAGE

		viewModel.onTitleChange("Tomato Pasta")

		viewModel.fieldErrors.title shouldBe null
	}

	@Test
	fun `start new recipe resets the selected section`() = runViewModelTest {
		val viewModel = createViewModel()

		viewModel.selectedSection = CreateRecipeSection.Steps
		viewModel.startNewRecipe()

		viewModel.selectedSection shouldBe CreateRecipeSection.About
	}

	@Test
	fun `start new recipe dismisses the paste ingredients dialog`() = runViewModelTest {
		val viewModel = createViewModel()

		viewModel.ingredientsEditor.openPasteDialog()
		viewModel.ingredientsEditor.onPasteTextChange("2 carrots")
		viewModel.startNewRecipe()

		viewModel.ingredientsEditor.showPasteDialog shouldBe false
		viewModel.ingredientsEditor.pasteText shouldBe ""
	}

	@Test
	fun `save uploads a new recipe and signals completion`() = runViewModelTest {
		val analyticsRepository = FakeAnalyticsRepository()
		val repository = FakeCreatedRecipeRepository()
		val viewModel = createViewModel(
			repository = repository,
			analyticsRepository = analyticsRepository,
		)

		viewModel.onTitleChange("Tomato Pasta")
		viewModel.onDescriptionChange("Quick weeknight dinner.")
		viewModel.ingredientsEditor.pasteLines("200 g pasta\n2 tomatoes")
		viewModel.onStepChange(index = 0, value = "Boil the pasta")
		viewModel.addStep()
		viewModel.onStepChange(index = 1, value = "Finish with the tomatoes")
		viewModel.saveRecipe()

		advanceUntilIdle()

		repository.savedRequests.size shouldBe 1
		viewModel.successMessage shouldBe "Recipe uploaded."
		viewModel.saveCompletedEvent shouldBe 1
		viewModel.formErrorMessage shouldBe null
		viewModel.isEditing shouldBe false
		val trackedEvent = analyticsRepository.trackedEvents.single() as AnalyticsEvent.RecipeSaved
		trackedEvent.isEditing shouldBe false
		trackedEvent.hasPhoto shouldBe false
		trackedEvent.ingredientCount shouldBe 2
		trackedEvent.stepCount shouldBe 2
		trackedEvent.recipeName shouldBe "Tomato Pasta"
		trackedEvent.isPrivate shouldBe false
	}

	@Test
	fun `onRecipeIdChanged does not reset a new recipe draft`() = runViewModelTest {
		val viewModel = createViewModel()

		viewModel.onTitleChange("Roasted Carrots")
		viewModel.onDescriptionChange("Sweet and savory side dish.")
		viewModel.onStepChange(index = 0, value = "Trim the carrots")
		viewModel.onRecipeIdChanged(recipeId = null)

		viewModel.titleInput shouldBe "Roasted Carrots"
		viewModel.descriptionInput shouldBe "Sweet and savory side dish."
		viewModel.stepInputs.toList() shouldBe listOf("Trim the carrots")
	}

	@Test
	fun `onRecipeIdChanged resets the form when leaving edit mode`() = runViewModelTest {
		val recipe = sampleCreatedRecipe()
		val viewModel = createViewModel(
			repository = FakeCreatedRecipeRepository(initialRecipes = listOf(recipe)),
		)

		viewModel.onRecipeIdChanged(recipe.id)
		advanceUntilIdle()
		viewModel.onRecipeIdChanged(recipeId = null)

		viewModel.isEditing shouldBe false
		viewModel.titleInput shouldBe ""
		viewModel.stepInputs.toList() shouldBe listOf("")
	}

	@Test
	fun `loading a recipe populates the form for editing`() = runViewModelTest {
		val recipe = sampleCreatedRecipe()
		val repository = FakeCreatedRecipeRepository(initialRecipes = listOf(recipe))
		val viewModel = createViewModel(repository = repository)

		viewModel.onRecipeIdChanged(recipe.id)
		advanceUntilIdle()

		viewModel.isEditing shouldBe true
		viewModel.titleInput shouldBe "Tomato Pasta"
		viewModel.stepInputs.toList() shouldBe listOf("Boil the pasta", "Finish with the tomatoes")
		viewModel.ingredientsEditor.toLines() shouldBe listOf("200 g pasta", "2 tomatoes")
	}

	@Test
	fun `editing a recipe updates the existing item`() = runViewModelTest {
		val recipe = sampleCreatedRecipe()
		val analyticsRepository = FakeAnalyticsRepository()
		val repository = FakeCreatedRecipeRepository(initialRecipes = listOf(recipe))
		val viewModel = createViewModel(
			repository = repository,
			analyticsRepository = analyticsRepository,
		)

		viewModel.onRecipeIdChanged(recipe.id)
		advanceUntilIdle()
		viewModel.onTitleChange("Creamy Tomato Pasta")
		viewModel.saveRecipe()
		advanceUntilIdle()

		repository.savedRequests.single().title shouldBe "Creamy Tomato Pasta"
		viewModel.successMessage shouldBe "Recipe updated."
		viewModel.saveCompletedEvent shouldBe 1
		analyticsRepository.trackedEvents.filterIsInstance<AnalyticsEvent.RecipeSaved>()
			.single().isPrivate shouldBe false
		analyticsRepository.trackedEvents.filterIsInstance<AnalyticsEvent.RecipePrivacyChanged>() shouldBe emptyList()
	}

	@Test
	fun `reopening a recipe after save does not keep the completion event`() = runViewModelTest {
		val recipe = sampleCreatedRecipe()
		val viewModel = createViewModel(
			repository = FakeCreatedRecipeRepository(initialRecipes = listOf(recipe)),
		)

		viewModel.onRecipeIdChanged(recipe.id)
		advanceUntilIdle()
		viewModel.onTitleChange("Creamy Tomato Pasta")
		viewModel.saveRecipe()
		advanceUntilIdle()
		viewModel.onRecipeIdChanged(recipe.id)

		viewModel.saveCompletedEvent shouldBe 0
		viewModel.isEditing shouldBe true
		viewModel.titleInput shouldBe "Creamy Tomato Pasta"
	}

	@Test
	fun `add step appends a new editable step`() = runViewModelTest {
		val repository = FakeCreatedRecipeRepository()
		val viewModel = createViewModel(repository = repository)

		viewModel.onStepChange(index = 0, value = "Boil the pasta")
		viewModel.addStep()
		viewModel.onStepChange(index = 1, value = "Finish with the tomatoes")

		viewModel.stepInputs.toList() shouldBe listOf("Boil the pasta", "Finish with the tomatoes")
	}

	@Test
	fun `move step up reorders the list`() = runViewModelTest {
		val repository = FakeCreatedRecipeRepository()
		val viewModel = createViewModel(repository = repository)

		viewModel.onStepChange(index = 0, value = "Boil the pasta")
		viewModel.addStep()
		viewModel.onStepChange(index = 1, value = "Finish with the tomatoes")
		viewModel.moveStepUp(index = 1)

		viewModel.stepInputs.toList() shouldBe listOf("Finish with the tomatoes", "Boil the pasta")
	}

	@Test
	fun `move step down reorders the list`() = runViewModelTest {
		val repository = FakeCreatedRecipeRepository()
		val viewModel = createViewModel(repository = repository)

		viewModel.onStepChange(index = 0, value = "Boil the pasta")
		viewModel.addStep()
		viewModel.onStepChange(index = 1, value = "Finish with the tomatoes")
		viewModel.moveStepDown(index = 0)

		viewModel.stepInputs.toList() shouldBe listOf("Finish with the tomatoes", "Boil the pasta")
	}

	@Test
	fun `ingredient changes request nutrition estimate`() = runViewModelTest {
		val estimateRepository = FakeRecipeNutritionEstimateRepository(
			estimateResult = Ok(
				NutritionSummary(
					calories = 120.0,
					matchedIngredientCount = 1,
					totalIngredientCount = 1,
				),
			),
		)
		val viewModel = createViewModel(estimateRepository = estimateRepository)

		viewModel.ingredientsEditor.pasteLines("1 cup sugar")
		viewModel.onIngredientsEdited()
		advanceTimeBy(500)
		advanceUntilIdle()

		estimateRepository.lastIngredients shouldBe listOf("1 cup sugar")
		viewModel.nutritionEstimate?.calories shouldBe 120.0
	}

	@Test
	fun `optional toggle and alternative compose through the parser`() = runViewModelTest {
		val repository = FakeCreatedRecipeRepository()
		val viewModel = createViewModel(repository = repository)

		viewModel.ingredientsEditor.onRowChange(
			index = 0,
			row = IngredientRowInput(
				primary = IngredientPartInput(name = "parsley"),
				isOptional = true,
				alternatives = listOf(IngredientPartInput(name = "tarragon")),
			),
		)
		viewModel.onTitleChange("Herb Side")
		viewModel.onDescriptionChange("Fresh herbs.")
		viewModel.onStepChange(index = 0, value = "Chop the herbs")
		viewModel.saveRecipe()
		advanceUntilIdle()

		repository.savedRequests.single().ingredients.size shouldBe 2
	}

	@Test
	fun `new recipes are public by default`() = runViewModelTest {
		val viewModel = createViewModel()

		advanceUntilIdle()

		viewModel.isPrivate shouldBe false
		viewModel.canMakePrivate shouldBe false
	}

	@Test
	fun `premium users can mark a new recipe private`() = runViewModelTest {
		val repository = FakeCreatedRecipeRepository()
		val analyticsRepository = FakeAnalyticsRepository()
		val viewModel = createViewModel(
			repository = repository,
			analyticsRepository = analyticsRepository,
			subscriptionState = premiumSubscriptionState(),
		)

		advanceUntilIdle()
		viewModel.onTitleChange("Secret Pasta")
		viewModel.onDescriptionChange("Keep this one to myself.")
		viewModel.onStepChange(index = 0, value = "Boil the pasta")
		viewModel.onIsPrivateChange(true)
		viewModel.saveRecipe()
		advanceUntilIdle()

		repository.savedRequests.single().isPrivate shouldBe true
		viewModel.isPrivate shouldBe true
		analyticsRepository.trackedEvents.filterIsInstance<AnalyticsEvent.RecipeSaved>()
			.single().isPrivate shouldBe true
		analyticsRepository.trackedEvents.filterIsInstance<AnalyticsEvent.RecipePrivacyChanged>().single() shouldBe
			AnalyticsEvent.RecipePrivacyChanged(
				recipeId = -1,
				recipeName = "Secret Pasta",
				isPrivate = true,
				isEditing = false,
			)
	}

	@Test
	fun `free users cannot mark a new recipe private`() = runViewModelTest {
		val analyticsRepository = FakeAnalyticsRepository()
		val viewModel = createViewModel(analyticsRepository = analyticsRepository)

		advanceUntilIdle()
		viewModel.onIsPrivateChange(true)

		viewModel.isPrivate shouldBe false
		viewModel.canMakePrivate shouldBe false
		analyticsRepository.trackedEvents.single() shouldBe AnalyticsEvent.PremiumFeatureBlocked(
			feature = AnalyticsPremiumFeature.PRIVATE_RECIPES,
			origin = AnalyticsOrigin.CREATE_RECIPE,
		)
	}

	@Test
	fun `making a private recipe public tracks privacy changed`() = runViewModelTest {
		val recipe = sampleCreatedRecipe().copy(isPrivate = true)
		val analyticsRepository = FakeAnalyticsRepository()
		val viewModel = createViewModel(
			repository = FakeCreatedRecipeRepository(initialRecipes = listOf(recipe)),
			analyticsRepository = analyticsRepository,
		)

		viewModel.onRecipeIdChanged(recipe.id)
		advanceUntilIdle()
		viewModel.onIsPrivateChange(false)
		viewModel.saveRecipe()
		advanceUntilIdle()

		analyticsRepository.trackedEvents.filterIsInstance<AnalyticsEvent.RecipeSaved>()
			.single().isPrivate shouldBe false
		analyticsRepository.trackedEvents.filterIsInstance<AnalyticsEvent.RecipePrivacyChanged>().single() shouldBe
			AnalyticsEvent.RecipePrivacyChanged(
				recipeId = recipe.id,
				recipeName = recipe.title,
				isPrivate = false,
				isEditing = true,
			)
	}

	@Test
	fun `loading a private recipe keeps it private for a lapsed premium user`() = runViewModelTest {
		val recipe = sampleCreatedRecipe().copy(isPrivate = true)
		val viewModel = createViewModel(
			repository = FakeCreatedRecipeRepository(initialRecipes = listOf(recipe)),
		)

		viewModel.onRecipeIdChanged(recipe.id)
		advanceUntilIdle()

		viewModel.isPrivate shouldBe true
		viewModel.canMakePrivate shouldBe true
	}

	@Test
	fun `loading recipe keeps full unit names in the unit field`() = runViewModelTest {
		val recipe = sampleCreatedRecipe().copy(
			ingredientGroups = listOf(
				IngredientGroup(
					ingredients = recipeIngredients("200 gram flour", "2 liter milk"),
				),
			),
		)
		val viewModel = createViewModel(
			repository = FakeCreatedRecipeRepository(initialRecipes = listOf(recipe)),
		)

		viewModel.onRecipeIdChanged(recipe.id)
		advanceUntilIdle()

		viewModel.ingredientsEditor.rows.first().primary shouldBe IngredientPartInput(
			amount = "200",
			unit = "g",
			name = "flour",
		)
		viewModel.ingredientsEditor.rows[1].primary shouldBe IngredientPartInput(
			amount = "2",
			unit = "l",
			name = "milk",
		)
	}

	@Test
	fun `imperial measurement preference uses imperial unit suggestions`() = runViewModelTest {
		val measurementRepository = FakeMeasurementPreferencesRepository(
			defaults = MeasurementPreferences(
				preferredSystem = MeasurementSystem.IMPERIAL,
			),
		)
		val viewModel = createViewModel(measurementRepository = measurementRepository)

		advanceUntilIdle()

		viewModel.preferredMeasurementSystem shouldBe MeasurementSystem.IMPERIAL
		viewModel.suggestedUnits.items shouldBe listOf(
			"tsp",
			"tbsp",
			"cup",
			"oz",
			"lb",
			"pinch",
			"clove",
			"can",
			"slice",
			"piece",
			"bunch",
			"pack",
		)
	}

	@Test
	fun `loading recipe populates selected appliances`() = runViewModelTest {
		val recipe = sampleCreatedRecipe().copy(
			appliances = setOf(Appliance.AIR_FRYER, Appliance.OVEN),
		)
		val viewModel = createViewModel(
			repository = FakeCreatedRecipeRepository(initialRecipes = listOf(recipe)),
		)

		viewModel.onRecipeIdChanged(recipe.id)
		advanceUntilIdle()

		viewModel.selectedAppliances shouldBe setOf(Appliance.AIR_FRYER, Appliance.OVEN)
	}

	@Test
	fun `appliances change updates state`() = runViewModelTest {
		val viewModel = createViewModel()

		viewModel.onAppliancesChange(setOf(Appliance.AIR_FRYER))
		viewModel.selectedAppliances shouldBe setOf(Appliance.AIR_FRYER)

		viewModel.onAppliancesChange(setOf(Appliance.AIR_FRYER, Appliance.OVEN))
		viewModel.selectedAppliances shouldBe setOf(Appliance.AIR_FRYER, Appliance.OVEN)

		viewModel.onAppliancesChange(emptySet())
		viewModel.selectedAppliances shouldBe emptySet()
	}

	@Test
	fun `saving a recipe includes selected appliances in request`() = runViewModelTest {
		val repository = FakeCreatedRecipeRepository()
		val viewModel = createViewModel(repository = repository)

		viewModel.onTitleChange("Air Fryer Wings")
		viewModel.onDescriptionChange("Crispy chicken wings.")
		viewModel.onStepChange(index = 0, value = "Air fry at 200C for 20 minutes")
		viewModel.onAppliancesChange(setOf(Appliance.AIR_FRYER))
		viewModel.saveRecipe()
		advanceUntilIdle()

		repository.savedRequests.single().appliances shouldBe setOf(Appliance.AIR_FRYER)
	}
}

private fun createViewModel(
	repository: FakeCreatedRecipeRepository = FakeCreatedRecipeRepository(),
	estimateRepository: FakeRecipeNutritionEstimateRepository = FakeRecipeNutritionEstimateRepository(),
	analyticsRepository: FakeAnalyticsRepository = FakeAnalyticsRepository(),
	crashRepository: FakeCrashRepository = FakeCrashRepository(),
	subscriptionState: SubscriptionState = SubscriptionState.FREE,
	measurementRepository: FakeMeasurementPreferencesRepository = FakeMeasurementPreferencesRepository(),
): CreateRecipeViewModel =
	CreateRecipeViewModel(
		getCreatedRecipes = GetCreatedRecipesUseCase(repository),
		saveCreatedRecipe = SaveCreatedRecipeUseCase(repository),
		estimateRecipeNutrition = EstimateRecipeNutritionUseCase(estimateRepository),
		trackEvent = TrackEventUseCase(analyticsRepository),
		logBreadcrumb = LogBreadcrumbUseCase(crashRepository),
		sendHandledException = SendHandledExceptionUseCase(crashRepository),
		observePremiumStatus = ObservePremiumStatusUseCase(
			FakeSubscriptionRepository(initialState = subscriptionState),
			FakeMonetisationDebugOverridesRepository(),
		),
		observeMeasurementPreferences = ObserveMeasurementPreferencesUseCase(measurementRepository),
	)

private fun sampleCreatedRecipe(): RecipeDetails = RecipeDetails(
	id = -1,
	title = "Tomato Pasta",
	description = "Quick weeknight dinner.",
	imageUrl = null,
	ingredientGroups = listOf(
		IngredientGroup(
			ingredients = recipeIngredients("200 g pasta", "2 tomatoes"),
		),
	),
	steps = listOf("Boil the pasta", "Finish with the tomatoes"),
	totalTime = 20,
	yields = "2 servings",
	cuisine = Cuisine.ITALIAN,
)

private fun premiumSubscriptionState(): SubscriptionState = SubscriptionState(
	status = SubscriptionStatus.PREMIUM,
	isActive = true,
	expirationInstant = null,
	trialActive = false,
)
