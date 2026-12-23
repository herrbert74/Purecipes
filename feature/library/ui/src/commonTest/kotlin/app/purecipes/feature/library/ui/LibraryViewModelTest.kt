package app.purecipes.feature.library.ui

import app.purecipes.base.kotlin.result.Failure
import app.purecipes.base.kotlin.result.Outcome
import app.purecipes.feature.analytics.domain.model.AnalyticsEvent
import app.purecipes.feature.analytics.domain.usecase.TrackEventUseCase
import app.purecipes.feature.library.domain.model.CookbookMembershipEvent
import app.purecipes.feature.library.domain.model.FavoriteEvent
import app.purecipes.feature.library.domain.repository.CookbookCoverRepository
import app.purecipes.feature.library.domain.usecase.CreateCookbookUseCase
import app.purecipes.feature.library.domain.usecase.DeleteCookbookUseCase
import app.purecipes.feature.library.domain.usecase.GetCookbookCoverImageUrlUseCase
import app.purecipes.feature.library.domain.usecase.GetCookbookRecipesPageUseCase
import app.purecipes.feature.library.domain.usecase.GetCookbooksPageUseCase
import app.purecipes.feature.library.domain.usecase.GetFavoriteRecipesPageUseCase
import app.purecipes.feature.library.domain.usecase.ObserveCookbookMembershipEventsUseCase
import app.purecipes.feature.library.domain.usecase.ObserveFavoriteEventsUseCase
import app.purecipes.feature.review.domain.usecase.MaybeRequestInAppReviewUseCase
import app.purecipes.feature.review.domain.usecase.RecordCreatedCookbookUseCase
import app.purecipes.feature.sharing.domain.repository.CookbookShareRepository
import app.purecipes.feature.sharing.domain.usecase.ImportCookbookShareUseCase
import app.purecipes.shared.domain.model.CookbookImportResult
import app.purecipes.shared.domain.model.CookbookListPage
import app.purecipes.shared.domain.model.CookbookSummary
import app.purecipes.shared.domain.model.Cuisine
import app.purecipes.shared.domain.model.RecipeSummary
import app.purecipes.shared.domain.model.SearchResultsPage
import app.purecipes.shared.testfixtures.fake.FakeAnalyticsRepository
import app.purecipes.shared.testfixtures.fake.FakeCookbooksRepository
import app.purecipes.shared.testfixtures.fake.FakeFavoritesRepository
import app.purecipes.shared.testfixtures.fake.FakeReviewPromptRepository
import app.purecipes.shared.testfixtures.fake.unusedImportCookbookShareUseCase
import app.purecipes.shared.testfixtures.runViewModelTest
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.random.Random
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

	private val getCookbookCoverImageUrl =
		GetCookbookCoverImageUrlUseCase(
			repository = object : CookbookCoverRepository {
				override fun getCookbookCoverImageUrl(
					cookbookId: Int,
					candidateImageUrls: List<String>,
					nowMillis: Long,
					random: Random,
				): String? = candidateImageUrls.firstOrNull()
			},
		)

	@Test
	fun `load favorites populates recipes`() = runViewModelTest {
		val expected = listOf(
			RecipeSummary(
				id = 42,
				title = "Tomato Pasta",
				cuisine = Cuisine.ITALIAN,
				imageUrl = null,
				totalTime = 25,
				isFavorite = true,
			),
		)
		val favoritesRepo = FakeFavoritesRepository(
			getFavoriteRecipesPageResult = Ok(
				SearchResultsPage(
					items = expected,
					pageNumber = 1,
					pageSize = 20,
					totalMatches = 1,
				),
			),
		)
		val viewModel = LibraryViewModel(
			getFavoriteRecipesPage = GetFavoriteRecipesPageUseCase(favoritesRepo),
			getCookbooksPage = GetCookbooksPageUseCase(FakeCookbooksRepository()),
			createCookbook = CreateCookbookUseCase(FakeCookbooksRepository()),
			deleteCookbookUseCase = DeleteCookbookUseCase(FakeCookbooksRepository()),
			getCookbookRecipesPage = GetCookbookRecipesPageUseCase(FakeCookbooksRepository()),
			getCookbookCoverImageUrl = getCookbookCoverImageUrl,
			importCookbookShare = unusedImportCookbookShareUseCase(),
			observeFavoriteEvents = ObserveFavoriteEventsUseCase(favoritesRepo),
			observeCookbookMembershipEvents = ObserveCookbookMembershipEventsUseCase(FakeCookbooksRepository()),
			trackEvent = TrackEventUseCase(FakeAnalyticsRepository()),
			recordCreatedCookbook = RecordCreatedCookbookUseCase(FakeReviewPromptRepository()),
			maybeRequestInAppReview = MaybeRequestInAppReviewUseCase(FakeReviewPromptRepository()),
			sessionKey = "session",
		)

		viewModel.loadLibrary()
		advanceUntilIdle()

		kotlin.test.assertEquals(expected, viewModel.savedRecipes.toList())
		kotlin.test.assertEquals(null, viewModel.savedErrorMessage)
	}

	@Test
	fun `load favorites exposes error`() = runViewModelTest {
		val favoritesRepo = FakeFavoritesRepository(
			getFavoriteRecipesPageResult = Err(Failure.ServerError("Favorites failed")),
		)
		val viewModel = LibraryViewModel(
			getFavoriteRecipesPage = GetFavoriteRecipesPageUseCase(favoritesRepo),
			getCookbooksPage = GetCookbooksPageUseCase(FakeCookbooksRepository()),
			createCookbook = CreateCookbookUseCase(FakeCookbooksRepository()),
			deleteCookbookUseCase = DeleteCookbookUseCase(FakeCookbooksRepository()),
			getCookbookRecipesPage = GetCookbookRecipesPageUseCase(FakeCookbooksRepository()),
			getCookbookCoverImageUrl = getCookbookCoverImageUrl,
			importCookbookShare = unusedImportCookbookShareUseCase(),
			observeFavoriteEvents = ObserveFavoriteEventsUseCase(favoritesRepo),
			observeCookbookMembershipEvents = ObserveCookbookMembershipEventsUseCase(FakeCookbooksRepository()),
			trackEvent = TrackEventUseCase(FakeAnalyticsRepository()),
			recordCreatedCookbook = RecordCreatedCookbookUseCase(FakeReviewPromptRepository()),
			maybeRequestInAppReview = MaybeRequestInAppReviewUseCase(FakeReviewPromptRepository()),
			sessionKey = "session",
		)

		viewModel.loadLibrary()
		advanceUntilIdle()

		kotlin.test.assertEquals("Favorites failed", viewModel.savedErrorMessage)
		kotlin.test.assertEquals(emptyList(), viewModel.savedRecipes.toList())
	}

	@Test
	fun `favorite event reloads saved recipes`() = runViewModelTest {
		val recipe = RecipeSummary(
			id = 42,
			title = "Tomato Pasta",
			cuisine = Cuisine.ITALIAN,
			imageUrl = null,
			totalTime = 25,
			isFavorite = true,
		)
		val favoritesRepo = FakeFavoritesRepository(
			getFavoriteRecipesPageResult = Ok(
				SearchResultsPage(
					items = listOf(recipe),
					pageNumber = 1,
					pageSize = 20,
					totalMatches = 1,
				),
			),
		)
		val viewModel = LibraryViewModel(
			getFavoriteRecipesPage = GetFavoriteRecipesPageUseCase(favoritesRepo),
			getCookbooksPage = GetCookbooksPageUseCase(FakeCookbooksRepository()),
			createCookbook = CreateCookbookUseCase(FakeCookbooksRepository()),
			deleteCookbookUseCase = DeleteCookbookUseCase(FakeCookbooksRepository()),
			getCookbookRecipesPage = GetCookbookRecipesPageUseCase(FakeCookbooksRepository()),
			getCookbookCoverImageUrl = getCookbookCoverImageUrl,
			importCookbookShare = unusedImportCookbookShareUseCase(),
			observeFavoriteEvents = ObserveFavoriteEventsUseCase(favoritesRepo),
			observeCookbookMembershipEvents = ObserveCookbookMembershipEventsUseCase(FakeCookbooksRepository()),
			trackEvent = TrackEventUseCase(FakeAnalyticsRepository()),
			recordCreatedCookbook = RecordCreatedCookbookUseCase(FakeReviewPromptRepository()),
			maybeRequestInAppReview = MaybeRequestInAppReviewUseCase(FakeReviewPromptRepository()),
			sessionKey = "session",
		)

		viewModel.loadLibrary()
		advanceUntilIdle()
		kotlin.test.assertEquals(listOf(recipe), viewModel.savedRecipes.toList())

		favoritesRepo.getFavoriteRecipesPageResult = Ok(
			SearchResultsPage(
				items = emptyList(),
				pageNumber = 1,
				pageSize = 20,
				totalMatches = 0,
			),
		)
		favoritesRepo.emitFavoriteEvent(FavoriteEvent.Removed(recipeId = recipe.id))
		advanceUntilIdle()

		kotlin.test.assertEquals(emptyList(), viewModel.savedRecipes.toList())
		kotlin.test.assertEquals(0, viewModel.totalSavedMatches)
	}

	@Test
	fun `cookbook membership event reloads cookbooks`() = runViewModelTest {
		val cookbook = CookbookSummary(
			id = 10,
			name = "Weeknight Dinners",
			recipeCount = 1,
			updatedAtEpochMillis = 0L,
		)
		val cookbooksRepository = FakeCookbooksRepository(
			cookbooksPageResult = Ok(
				CookbookListPage(
					items = listOf(cookbook),
					pageNumber = 1,
					pageSize = 20,
					totalMatches = 1,
				),
			),
		)
		val viewModel = favoritesViewModel(cookbooksRepository = cookbooksRepository)

		viewModel.loadLibrary()
		advanceUntilIdle()
		kotlin.test.assertEquals(listOf(cookbook), viewModel.cookbooks.toList())

		val updatedCookbook = cookbook.copy(recipeCount = 2)
		cookbooksRepository.cookbooksPageResult = Ok(
			CookbookListPage(
				items = listOf(updatedCookbook),
				pageNumber = 1,
				pageSize = 20,
				totalMatches = 1,
			),
		)
		cookbooksRepository.emitCookbookMembershipEvent(
			CookbookMembershipEvent.Added(recipeId = 42, cookbookId = cookbook.id),
		)
		advanceUntilIdle()

		kotlin.test.assertEquals(listOf(updatedCookbook), viewModel.cookbooks.toList())
		kotlin.test.assertEquals(2, viewModel.cookbooks.single().recipeCount)
	}

	@Test
	fun `signing in loads favorites and observes subsequent favorite events`() = runViewModelTest {
		val recipe = RecipeSummary(
			id = 42,
			title = "Tomato Pasta",
			cuisine = Cuisine.ITALIAN,
			imageUrl = null,
			totalTime = 25,
			isFavorite = true,
		)
		val favoritesRepo = FakeFavoritesRepository(
			getFavoriteRecipesPageResult = Ok(
				SearchResultsPage(
					items = listOf(recipe),
					pageNumber = 1,
					pageSize = 20,
					totalMatches = 1,
				),
			),
		)
		val viewModel = favoritesViewModel(
			favoritesRepository = favoritesRepo,
			sessionKey = null,
		)

		viewModel.onSessionKeyChanged("session")
		viewModel.loadLibrary()
		advanceUntilIdle()

		kotlin.test.assertEquals(listOf(recipe), viewModel.savedRecipes.toList())

		favoritesRepo.getFavoriteRecipesPageResult = Ok(
			SearchResultsPage(
				items = emptyList(),
				pageNumber = 1,
				pageSize = 20,
				totalMatches = 0,
			),
		)
		favoritesRepo.emitFavoriteEvent(FavoriteEvent.Removed(recipeId = recipe.id))
		advanceUntilIdle()

		kotlin.test.assertEquals(emptyList(), viewModel.savedRecipes.toList())
		kotlin.test.assertEquals(0, viewModel.totalSavedMatches)
	}

	@Test
	fun `creating a cookbook records it and requests a review after the delay`() = runViewModelTest {
		val created = CookbookSummary(
			id = 22,
			name = "Meal Prep",
			recipeCount = 0,
			updatedAtEpochMillis = 0L,
		)
		val cookbooksRepository = FakeCookbooksRepository(createCookbookResult = Ok(created))
		val analyticsRepository = FakeAnalyticsRepository()
		val reviewRepository = FakeReviewPromptRepository(requestResult = true)
		val viewModel = favoritesViewModel(
			cookbooksRepository = cookbooksRepository,
			analyticsRepository = analyticsRepository,
			reviewPromptRepository = reviewRepository,
		)

		viewModel.createCookbookFromName("Meal Prep") {}
		runCurrent()

		kotlin.test.assertEquals(1, reviewRepository.recordedCookbookCount)
		kotlin.test.assertEquals(0, reviewRepository.requestCount)

		advanceTimeBy(2_000)
		runCurrent()

		kotlin.test.assertEquals(1, reviewRepository.requestCount)
		kotlin.test.assertEquals(
			listOf(AnalyticsEvent.InAppReviewRequested),
			analyticsRepository.trackedEvents.filterIsInstance<AnalyticsEvent.InAppReviewRequested>(),
		)
	}

	@Test
	fun `duplicate cookbook name does not record a cookbook for review`() = runViewModelTest {
		val existingCookbook = CookbookSummary(
			id = 10,
			name = "Weeknight Dinners",
			recipeCount = 0,
			updatedAtEpochMillis = 0L,
		)
		val cookbooksRepository = FakeCookbooksRepository(
			cookbooksPageResult = Ok(
				CookbookListPage(
					items = listOf(existingCookbook),
					pageNumber = 1,
					pageSize = 20,
					totalMatches = 1,
				),
			),
		)
		val reviewRepository = FakeReviewPromptRepository()
		val viewModel = favoritesViewModel(
			cookbooksRepository = cookbooksRepository,
			reviewPromptRepository = reviewRepository,
		)
		viewModel.loadLibrary()
		advanceUntilIdle()

		viewModel.createCookbookFromName("  weeknight dinners ") { }
		advanceUntilIdle()

		kotlin.test.assertEquals(0, reviewRepository.recordedCookbookCount)
		kotlin.test.assertEquals(0, reviewRepository.requestCount)
	}

	@Test
	fun `create cookbook from name rejects duplicate name`() = runViewModelTest {
		val existingCookbook = CookbookSummary(
			id = 10,
			name = "Weeknight Dinners",
			recipeCount = 0,
			updatedAtEpochMillis = 0L,
		)
		val cookbooksRepository = FakeCookbooksRepository(
			cookbooksPageResult = Ok(
				CookbookListPage(
					items = listOf(existingCookbook),
					pageNumber = 1,
					pageSize = 20,
					totalMatches = 1,
				),
			),
		)
		val favoritesRepo = FakeFavoritesRepository()
		val viewModel = favoritesViewModel(
			favoritesRepository = favoritesRepo,
			cookbooksRepository = cookbooksRepository,
		)
		viewModel.loadLibrary()
		advanceUntilIdle()

		var created = true
		viewModel.createCookbookFromName("  weeknight dinners ") { ok ->
			created = ok
		}
		advanceUntilIdle()

		kotlin.test.assertEquals(false, created)
		kotlin.test.assertEquals("Cookbook already exists", viewModel.createCookbookError)
		kotlin.test.assertEquals(0, cookbooksRepository.createCookbookCallCount)
	}

	@Test
	fun `delete cookbook rejects non-empty cookbook`() = runViewModelTest {
		val cookbooksRepository = FakeCookbooksRepository()
		val viewModel = favoritesViewModel(cookbooksRepository = cookbooksRepository)
		var deleted = true

		viewModel.deleteCookbook(
			CookbookSummary(
				id = 10,
				name = "Weeknight Dinners",
				recipeCount = 1,
				updatedAtEpochMillis = 0L,
			),
		) { ok ->
			deleted = ok
		}

		kotlin.test.assertEquals(false, deleted)
		kotlin.test.assertEquals("Only empty cookbooks can be deleted", viewModel.deleteCookbookError)
		kotlin.test.assertEquals(0, cookbooksRepository.deleteCookbookCallCount)
	}

	@Test
	fun `delete cookbook succeeds for empty cookbook`() = runViewModelTest {
		val cookbooksRepository = FakeCookbooksRepository()
		val viewModel = favoritesViewModel(cookbooksRepository = cookbooksRepository)
		var deleted = false

		viewModel.deleteCookbook(
			CookbookSummary(
				id = 11,
				name = "Empty Cookbook",
				recipeCount = 0,
				updatedAtEpochMillis = 0L,
			),
		) { ok ->
			deleted = ok
		}
		advanceUntilIdle()

		kotlin.test.assertEquals(true, deleted)
		kotlin.test.assertEquals(null, viewModel.deleteCookbookError)
		kotlin.test.assertEquals(1, cookbooksRepository.deleteCookbookCallCount)
	}

	@Test
	fun `load library for same session does not clear or reload`() = runViewModelTest {
		val recipe = RecipeSummary(
			id = 42,
			title = "Tomato Pasta",
			cuisine = Cuisine.ITALIAN,
			imageUrl = null,
			totalTime = 25,
			isFavorite = true,
		)
		val favoritesRepo = FakeFavoritesRepository(
			getFavoriteRecipesPageResult = Ok(
				SearchResultsPage(
					items = listOf(recipe),
					pageNumber = 1,
					pageSize = 20,
					totalMatches = 1,
				),
			),
		)
		val viewModel = favoritesViewModel(favoritesRepository = favoritesRepo)

		viewModel.loadLibrary()
		advanceUntilIdle()
		val callsAfterFirstLoad = favoritesRepo.getFavoriteRecipesPageCallCount
		kotlin.test.assertEquals(listOf(recipe), viewModel.savedRecipes.toList())

		favoritesRepo.getFavoriteRecipesPageResult = Ok(
			SearchResultsPage(
				items = emptyList(),
				pageNumber = 1,
				pageSize = 20,
				totalMatches = 0,
			),
		)
		viewModel.loadLibrary()
		advanceUntilIdle()

		kotlin.test.assertEquals(listOf(recipe), viewModel.savedRecipes.toList())
		kotlin.test.assertEquals(1, viewModel.totalSavedMatches)
		kotlin.test.assertEquals(callsAfterFirstLoad, favoritesRepo.getFavoriteRecipesPageCallCount)
	}

	@Test
	fun `import shared cookbook is idempotent for the same token`() = runViewModelTest {
		val importedCookbook = CookbookSummary(
			id = 33,
			name = "Imported",
			recipeCount = 2,
			updatedAtEpochMillis = 0L,
		)
		var importShareCallCount = 0
		val importUseCase = ImportCookbookShareUseCase(
			object : CookbookShareRepository {
				override suspend fun createShare(cookbookId: Int) =
					Err(Failure.ServerError("unused"))

				override suspend fun importShare(token: String): Outcome<CookbookImportResult> {
					importShareCallCount += 1
					return Ok(
						CookbookImportResult(
							cookbook = importedCookbook,
							recipesImported = 2,
							recipesSkipped = 0,
							alreadyImported = false,
						),
					)
				}
			},
		)
		val viewModel = favoritesViewModel(importCookbookShare = importUseCase)

		viewModel.importSharedCookbook("share-token")
		advanceUntilIdle()
		viewModel.importSharedCookbook("share-token")
		advanceUntilIdle()

		kotlin.test.assertEquals(1, importShareCallCount)
		kotlin.test.assertEquals(LibraryTab.Cookbooks, viewModel.selectedTab)
	}

	@Test
	fun `open my recipes is applied once`() = runViewModelTest {
		val viewModel = favoritesViewModel()

		viewModel.consumeOpenMyRecipes(false)
		kotlin.test.assertEquals(LibraryTab.Favorites, viewModel.selectedTab)

		viewModel.consumeOpenMyRecipes(true)
		kotlin.test.assertEquals(LibraryTab.MyRecipes, viewModel.selectedTab)

		viewModel.onTabSelected(LibraryTab.Favorites)
		viewModel.consumeOpenMyRecipes(true)
		kotlin.test.assertEquals(LibraryTab.Favorites, viewModel.selectedTab)
	}

	private fun favoritesViewModel(
		favoritesRepository: FakeFavoritesRepository = FakeFavoritesRepository(),
		cookbooksRepository: FakeCookbooksRepository = FakeCookbooksRepository(),
		sessionKey: String? = "session",
		analyticsRepository: FakeAnalyticsRepository = FakeAnalyticsRepository(),
		importCookbookShare: ImportCookbookShareUseCase = unusedImportCookbookShareUseCase(),
		reviewPromptRepository: FakeReviewPromptRepository = FakeReviewPromptRepository(),
	): LibraryViewModel = LibraryViewModel(
		getFavoriteRecipesPage = GetFavoriteRecipesPageUseCase(favoritesRepository),
		getCookbooksPage = GetCookbooksPageUseCase(cookbooksRepository),
		createCookbook = CreateCookbookUseCase(cookbooksRepository),
		deleteCookbookUseCase = DeleteCookbookUseCase(cookbooksRepository),
		getCookbookRecipesPage = GetCookbookRecipesPageUseCase(cookbooksRepository),
		getCookbookCoverImageUrl = getCookbookCoverImageUrl,
		importCookbookShare = importCookbookShare,
		observeCookbookMembershipEvents = ObserveCookbookMembershipEventsUseCase(cookbooksRepository),
		observeFavoriteEvents = ObserveFavoriteEventsUseCase(favoritesRepository),
		trackEvent = TrackEventUseCase(analyticsRepository),
		recordCreatedCookbook = RecordCreatedCookbookUseCase(reviewPromptRepository),
		maybeRequestInAppReview = MaybeRequestInAppReviewUseCase(reviewPromptRepository),
		sessionKey = sessionKey,
	)
}
