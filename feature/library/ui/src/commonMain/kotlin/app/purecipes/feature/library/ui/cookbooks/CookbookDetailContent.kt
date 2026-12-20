package app.purecipes.feature.library.ui.cookbooks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.purecipes.feature.ads.ui.BannerAdViewModel
import app.purecipes.feature.ads.ui.InlineListBannerAdSlot
import app.purecipes.feature.sharing.ui.ShareIconButton
import app.purecipes.shared.domain.model.RecipeSummary
import app.purecipes.shared.ui.component.atom.ErrorText
import app.purecipes.shared.ui.component.atom.headingSemantics
import app.purecipes.shared.ui.component.molecule.AdaptiveScreenTopBar
import app.purecipes.shared.ui.component.molecule.adaptiveMaterialTopBarNestedScroll
import app.purecipes.shared.ui.component.organism.RecipeCard
import app.purecipes.shared.ui.component.paging.PaginatedLazyVerticalGrid
import app.purecipes.shared.ui.component.paging.PaginationState
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import coil3.compose.AsyncImage
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold
import com.mohamedrejeb.calf.ui.navigation.UIKitUIBarButtonItem
import com.mohamedrejeb.calf.ui.uikit.UIKitImage
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.share_cookbook

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CookbookDetailContent(
	title: String,
	errorMessage: String?,
	recipes: SnapshotStateList<RecipeSummary>,
	paginationState: PaginationState<Int, RecipeSummary>,
	totalMatches: Int,
	coverUrl: String?,
	onBack: () -> Unit,
	onShare: () -> Unit,
	onRecipeSelect: (recipeId: Int, transitionKey: String?) -> Unit,
	onRemoveRecipe: (RecipeSummary) -> Unit,
	modifier: Modifier = Modifier,
	showBackNavigation: Boolean = true,
	bannerAdViewModel: BannerAdViewModel? = null,
) {
	val topAppBarScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
		rememberTopAppBarState(),
	)
	AdaptiveScaffold(
		modifier = modifier
			.fillMaxSize()
			.adaptiveMaterialTopBarNestedScroll(topAppBarScrollBehavior),
		topBar = {
			AdaptiveScreenTopBar(
				title = title,
				onBack = onBack,
				useCloseNavigation = !showBackNavigation,
				scrollBehavior = topAppBarScrollBehavior,
				titleContent = {
					Row(
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
					) {
						AsyncImage(
							model = coverUrl?.trim()?.takeIf { it.isNotEmpty() },
							contentDescription = title,
							modifier = Modifier
								.size(40.dp)
								.clip(RoundedCornerShape(PurecipesTheme.space.s))
								.background(PurecipesTheme.colorScheme.secondaryContainer),
							contentScale = ContentScale.Crop,
						)
						Text(
							text = title,
							modifier = Modifier.headingSemantics(),
							maxLines = 1,
							overflow = TextOverflow.Ellipsis,
						)
					}
				},
				actions = {
					ShareIconButton(
						onShare = onShare,
						contentDescription = stringResource(Res.string.share_cookbook),
					)
				},
				iosTrailingItems = persistentListOf(
					UIKitUIBarButtonItem.image(
						image = UIKitImage.Vector(AppIcons.Share),
						label = stringResource(Res.string.share_cookbook),
						onClick = onShare,
					),
				),
			)
		},
	) { innerPadding ->
		when {
			errorMessage != null -> Box(
				modifier = Modifier
					.fillMaxSize()
					.padding(innerPadding)
					.padding(PurecipesTheme.space.l),
				contentAlignment = Alignment.Center,
			) {
				ErrorText(text = errorMessage, textAlign = TextAlign.Center)
			}

			else -> PaginatedLazyVerticalGrid(
				paginationState = paginationState,
				modifier = Modifier
					.fillMaxSize()
					.padding(innerPadding),
				verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
				horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
				contentPadding = PaddingValues(
					start = PurecipesTheme.space.m,
					top = PurecipesTheme.space.m,
					end = PurecipesTheme.space.m,
					bottom = PurecipesTheme.space.m + PurecipesTheme.bottomBarPadding,
				),
			) {
				item(span = { GridItemSpan(maxLineSpan) }) {
					Text(
						text = "$totalMatches recipes",
						style = PurecipesTheme.typography.labelMedium,
						color = PurecipesTheme.colorScheme.onSurfaceVariant,
					)
				}
				items(recipes.size, key = { recipes[it].id }) { index ->
					val recipe = recipes[index]
					val transitionKey = "cookbook-${recipe.id}"
					InlineListBannerAdSlot(
						contentIndex = index,
						contentCount = recipes.size,
						viewModel = bannerAdViewModel,
					) {
						RecipeCard(
							recipe = recipe,
							transitionKey = transitionKey,
							onClick = { onRecipeSelect(recipe.id, transitionKey) },
							onDeleteClick = { onRemoveRecipe(recipe) },
							deleteContentDescription = "Remove from cookbook",
						)
					}
				}
			}
		}
	}
}
