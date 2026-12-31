package app.purecipes.feature.cooking.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.purecipes.shared.domain.appliance.ApplianceExtractor
import app.purecipes.shared.domain.model.RecipeDetails
import kotlinx.collections.immutable.toImmutableSet

@Composable
internal fun CookingPagerPage(
	recipe: RecipeDetails,
	page: Int,
	finishPageIndex: Int,
	canManageFavorites: Boolean,
	isFavoriteUpdating: Boolean,
	favoriteErrorMessage: String?,
	activeTimer: CookingTimerState?,
	isCurrentPage: Boolean,
	onToggleFavorite: () -> Unit,
	onShare: () -> Unit,
	onShowCookbookSheet: () -> Unit,
	onDone: () -> Unit,
	onFindMoreRecipes: () -> Unit,
	onDismissTimer: () -> Unit,
	onDurationClick: (CookingStepHighlight.Duration) -> Unit,
	onPrimaryAction: () -> Unit,
	modifier: Modifier = Modifier,
) {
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
			modifier = modifier,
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
			timer = activeTimer.takeIf { isCurrentPage },
			onDismissTimer = onDismissTimer,
			onDurationClick = onDurationClick,
			onPrimaryAction = onPrimaryAction,
			modifier = modifier,
		)
	}
}
