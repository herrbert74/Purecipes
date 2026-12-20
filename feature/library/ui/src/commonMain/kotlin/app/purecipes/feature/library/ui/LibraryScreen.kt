package app.purecipes.feature.library.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import app.purecipes.feature.ads.ui.BannerAdViewModel
import app.purecipes.feature.library.ui.cookbooks.CookbooksTabContent
import app.purecipes.feature.library.ui.cookbooks.CreateCookbookDialog
import app.purecipes.feature.library.ui.cookbooks.DeleteCookbookDialog
import app.purecipes.feature.library.ui.favorites.FavoritesTabContent
import app.purecipes.feature.library.ui.myrecipes.MyRecipesTabContent
import app.purecipes.shared.domain.model.CookbookSummary
import app.purecipes.shared.ui.component.atom.ErrorText
import app.purecipes.shared.ui.component.atom.headingSemantics
import app.purecipes.shared.ui.component.molecule.AdaptiveScreenTopBar
import app.purecipes.shared.ui.component.molecule.adaptiveMaterialTopBarNestedScroll
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold
import com.mohamedrejeb.calf.ui.progress.AdaptiveCircularProgressIndicator
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import kotlinx.collections.immutable.toImmutableList

internal const val LIBRARY_TITLE_TAG = "libraryTitle"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
	modifier: Modifier = Modifier,
	sessionKey: String? = null,
	initialCookbookShareToken: String? = null,
	openMyRecipes: Boolean = false,
	recipeSaveMessage: String? = null,
	onRecipeSelect: (recipeId: Int, transitionKey: String?) -> Unit = { _, _ -> },
	onCookbookSelect: (CookbookSummary) -> Unit = {},
	onCookbookImportSuccess: (cookbookId: Int, name: String, recipeCount: Int) -> Unit = { _, _, _ -> },
	onCreateRecipe: () -> Unit = {},
	onEditCreatedRecipe: (Int) -> Unit = {},
	onRequestLogIn: () -> Unit = {},
	bannerAdViewModel: BannerAdViewModel? = null,
	viewModel: LibraryViewModel =
		assistedMetroViewModel<LibraryViewModel, LibraryViewModel.Factory> {
			create(sessionKey = sessionKey)
		},
) {
	var showCreateCookbookDialog by rememberSaveable { mutableStateOf(false) }
	var pendingDeleteCookbook by remember { mutableStateOf<CookbookSummary?>(null) }
	val snackbarHostState = remember { SnackbarHostState() }
	val currentOnCookbookImportSuccess by rememberUpdatedState(onCookbookImportSuccess)

	LaunchedEffect(sessionKey) {
		viewModel.onSessionKeyChanged(sessionKey)
		if (sessionKey != null) {
			viewModel.loadLibrary()
		}
	}

	LaunchedEffect(initialCookbookShareToken, sessionKey) {
		val shareToken = initialCookbookShareToken ?: return@LaunchedEffect
		if (sessionKey != null) {
			viewModel.importSharedCookbook(shareToken) { cookbookId, name, recipeCount ->
				currentOnCookbookImportSuccess(cookbookId, name, recipeCount)
			}
		}
	}

	LaunchedEffect(openMyRecipes) {
		viewModel.consumeOpenMyRecipes(openMyRecipes)
	}

	LaunchedEffect(recipeSaveMessage) {
		val message = recipeSaveMessage ?: return@LaunchedEffect
		snackbarHostState.showSnackbar(message)
	}

	val topAppBarScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
		rememberTopAppBarState(),
	)
	AdaptiveScaffold(
		modifier = modifier
			.fillMaxSize()
			.adaptiveMaterialTopBarNestedScroll(topAppBarScrollBehavior),
		topBar = {
			AdaptiveScreenTopBar(
				title = "Library",
				titleContent = {
					Text(
						text = "Library",
						modifier = Modifier.testTag(LIBRARY_TITLE_TAG).headingSemantics(),
					)
				},
				scrollBehavior = topAppBarScrollBehavior,
			)
		},
		snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
	) { innerPadding ->
		if (sessionKey == null) {
			LibrarySignedOutContent(
				onRequestLogIn = onRequestLogIn,
				modifier = Modifier.padding(innerPadding),
			)
			return@AdaptiveScaffold
		}

		if (viewModel.isImportingSharedCookbook) {
			Box(
				modifier = Modifier
					.padding(innerPadding)
					.fillMaxSize(),
				contentAlignment = Alignment.Center,
			) {
				AdaptiveCircularProgressIndicator()
			}
			return@AdaptiveScaffold
		}

		viewModel.sharedCookbookImportErrorMessage?.let { message ->
			Box(
				modifier = Modifier
					.padding(innerPadding)
					.fillMaxSize()
					.padding(PurecipesTheme.space.l),
				contentAlignment = Alignment.Center,
			) {
				ErrorText(text = message, textAlign = TextAlign.Center)
			}
			return@AdaptiveScaffold
		}

		Column(modifier = Modifier.padding(innerPadding)) {
			PrimaryTabRow(selectedTabIndex = viewModel.selectedTab.ordinal) {
				Tab(
					selected = viewModel.selectedTab == LibraryTab.Favorites,
					onClick = { viewModel.onTabSelected(LibraryTab.Favorites) },
					text = { Text(text = "Favorites") },
				)
				Tab(
					selected = viewModel.selectedTab == LibraryTab.Cookbooks,
					onClick = { viewModel.onTabSelected(LibraryTab.Cookbooks) },
					text = { Text(text = "Cookbooks") },
				)
				Tab(
					selected = viewModel.selectedTab == LibraryTab.MyRecipes,
					onClick = { viewModel.onTabSelected(LibraryTab.MyRecipes) },
					text = { Text(text = "My recipes") },
				)
			}

			when (viewModel.selectedTab) {
				LibraryTab.Favorites -> FavoritesTabContent(
					errorMessage = viewModel.savedErrorMessage,
					paginationState = viewModel.savedPaginationState,
					recipes = viewModel.savedRecipes,
					totalMatches = viewModel.totalSavedMatches,
					onRecipeSelect = onRecipeSelect,
					bannerAdViewModel = bannerAdViewModel,
					modifier = Modifier.weight(1f),
				)

				LibraryTab.Cookbooks -> CookbooksTabContent(
					cookbooks = viewModel.cookbooks,
					cookbooksErrorMessage = viewModel.cookbooksErrorMessage,
					paginationState = viewModel.cookbooksPaginationState,
					totalMatches = viewModel.totalCookbooksMatches,
					getCookbookCoverUrl = { id -> viewModel.cookbookCoverUrls[id] },
					onRequestCookbookCover = viewModel::loadCookbookCover,
					onCreateClick = { showCreateCookbookDialog = true },
					deleteCookbookError = viewModel.deleteCookbookError,
					isDeletingCookbook = viewModel.isDeletingCookbook,
					onDeleteCookbook = { cookbook, _ ->
						pendingDeleteCookbook = cookbook
					},
					onCookbookClick = onCookbookSelect,
					modifier = Modifier.weight(1f),
				)

				LibraryTab.MyRecipes -> MyRecipesTabContent(
					onCreateRecipe = onCreateRecipe,
					onRecipeSelect = onRecipeSelect,
					onEditRecipe = onEditCreatedRecipe,
					modifier = Modifier.weight(1f),
				)
			}
		}

		if (showCreateCookbookDialog) {
			CreateCookbookDialog(
				existingCookbookNames = viewModel.cookbooks.map { it.name }.toImmutableList(),
				name = viewModel.createCookbookName,
				isLoading = viewModel.isCreatingCookbook,
				errorMessage = viewModel.createCookbookError,
				onNameChange = viewModel::onCreateCookbookNameChange,
				onDismiss = {
					showCreateCookbookDialog = false
					viewModel.clearCreateCookbookDraft()
				},
				onConfirm = { name ->
					viewModel.createCookbookFromName(name) { ok ->
						if (ok) {
							showCreateCookbookDialog = false
						}
					}
				},
			)
		}
		pendingDeleteCookbook?.let { cookbook ->
			DeleteCookbookDialog(
				cookbookName = cookbook.name,
				onDismiss = { pendingDeleteCookbook = null },
				onConfirm = {
					viewModel.deleteCookbook(cookbook) {
						pendingDeleteCookbook = null
					}
				},
			)
		}
	}
}
