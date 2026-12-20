package app.purecipes.feature.cooking.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.purecipes.shared.domain.model.Cuisine
import app.purecipes.shared.domain.model.IngredientGroup
import app.purecipes.shared.domain.model.RecipeDetails
import app.purecipes.shared.domain.model.RecipeIngredient
import app.purecipes.shared.ui.component.atom.ContainerTint
import app.purecipes.shared.ui.component.atom.ErrorText
import app.purecipes.shared.ui.component.atom.FavoriteHeartIcon
import app.purecipes.shared.ui.component.atom.PurecipesButton
import app.purecipes.shared.ui.component.atom.PurecipesButtonDefaults
import app.purecipes.shared.ui.component.atom.PurecipesOutlinedButton
import app.purecipes.shared.ui.component.atom.colorFamily
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import com.mohamedrejeb.calf.ui.button.AdaptiveButton

internal const val COOKING_FINISHED_CONTENT_TAG = "cookingFinishedContent"
internal const val COOKING_ADD_TO_COOKBOOK_BUTTON_TAG = "cookingAddToCookbookButton"

private val CELEBRATION_EMOJIS = listOf("🍅", "🧄", "🌿", "🍋", "🧀")
private val CELEBRATION_EMOJI_SIZE = 28.sp
private val CELEBRATION_CIRCLE_SIZE = 56.dp

@Composable
internal fun CookingFinishedContent(
	recipe: RecipeDetails,
	canManageFavorites: Boolean,
	isFavoriteUpdating: Boolean,
	favoriteErrorMessage: String?,
	onToggleFavorite: () -> Unit,
	onShare: () -> Unit,
	onShowCookbookSheet: () -> Unit,
	onDone: () -> Unit,
	onFindMoreRecipes: () -> Unit,
	modifier: Modifier = Modifier,
) {
	Column(
		modifier = modifier
			.fillMaxSize()
			.testTag(COOKING_FINISHED_CONTENT_TAG),
		verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.weight(1f)
				.verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
			horizontalAlignment = Alignment.CenterHorizontally,
		) {
			CookingCelebrationEmojis()
			Text(
				text = "You finished cooking",
				style = PurecipesTheme.typography.headlineMedium,
				color = PurecipesTheme.colorScheme.onSurface,
				textAlign = TextAlign.Center,
			)
			Text(
				text = recipe.title,
				style = PurecipesTheme.typography.titleLarge,
				color = PurecipesTheme.colorScheme.primary,
				textAlign = TextAlign.Center,
			)
			Row(
				modifier = Modifier.fillMaxWidth(),
				horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
			) {
				AdaptiveButton(
					onClick = onToggleFavorite,
					enabled = canManageFavorites && !isFavoriteUpdating,
					modifier = Modifier.weight(1f),
					shape = RoundedCornerShape(PurecipesButtonDefaults.pillCorner),
					colors = ButtonDefaults.filledTonalButtonColors(),
					elevation = ButtonDefaults.filledTonalButtonElevation(),
				) {
					FavoriteHeartIcon(
						selected = recipe.isFavorite,
						modifier = Modifier.size(ButtonDefaults.IconSize),
					)
					Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
					Text(text = favoriteButtonLabel(canManageFavorites, recipe.isFavorite))
				}
				if (!recipe.isPrivate) {
					AdaptiveButton(
						onClick = onShare,
						modifier = Modifier.weight(1f),
						shape = RoundedCornerShape(PurecipesButtonDefaults.pillCorner),
						colors = ButtonDefaults.filledTonalButtonColors(),
						elevation = ButtonDefaults.filledTonalButtonElevation(),
					) {
						Icon(
							imageVector = AppIcons.Share,
							contentDescription = null,
							modifier = Modifier.size(ButtonDefaults.IconSize),
						)
						Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
						Text(text = "Share")
					}
				}
			}
			if (canManageFavorites && recipe.isFavorite) {
				AdaptiveButton(
					onClick = onShowCookbookSheet,
					enabled = !isFavoriteUpdating,
					modifier = Modifier
						.fillMaxWidth()
						.testTag(COOKING_ADD_TO_COOKBOOK_BUTTON_TAG),
					shape = RoundedCornerShape(PurecipesButtonDefaults.pillCorner),
					colors = ButtonDefaults.filledTonalButtonColors(),
					elevation = ButtonDefaults.filledTonalButtonElevation(),
				) {
					Icon(
						imageVector = AppIcons.MenuBookOutlined,
						contentDescription = null,
						modifier = Modifier.size(ButtonDefaults.IconSize),
					)
					Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
					Text(text = "Add to cookbook")
				}
			}
			favoriteErrorMessage?.let { message ->
				ErrorText(
					text = message,
					textAlign = TextAlign.Center,
				)
			}
		}
		PurecipesButton(
			text = "Done",
			onClick = onDone,
		)
		PurecipesOutlinedButton(
			text = "Find more recipes",
			onClick = onFindMoreRecipes,
		)
	}
}

@Composable
private fun CookingCelebrationEmojis() {
	val infiniteTransition = rememberInfiniteTransition(label = "celebrationFloat")
	val floatProgress by infiniteTransition.animateFloat(
		initialValue = 0f,
		targetValue = 1f,
		animationSpec = infiniteRepeatable(
			animation = tween(
				durationMillis = CELEBRATION_FLOAT_DURATION_MS,
				easing = FastOutSlowInEasing,
			),
			repeatMode = RepeatMode.Reverse,
		),
		label = "celebrationFloatProgress",
	)
	Row(
		horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
		verticalAlignment = Alignment.CenterVertically,
	) {
		CELEBRATION_EMOJIS.forEachIndexed { index, emoji ->
			val tint = ContainerTint.forIndex(index)
			val colors = tint.colorFamily()
			val baseOffset = if (index % 2 == 0) -PurecipesTheme.space.s else PurecipesTheme.space.s
			val animatedOffset = baseOffset * (0.65f + (0.35f * floatProgress))
			Box(
				modifier = Modifier
					.offset(y = animatedOffset)
					.size(CELEBRATION_CIRCLE_SIZE)
					.background(color = colors.colorContainer, shape = CircleShape),
				contentAlignment = Alignment.Center,
			) {
				Text(
					text = emoji,
					fontSize = CELEBRATION_EMOJI_SIZE,
					textAlign = TextAlign.Center,
				)
			}
		}
	}
}

private const val CELEBRATION_FLOAT_DURATION_MS = 2_200

private fun favoriteButtonLabel(canManageFavorites: Boolean, isFavorite: Boolean): String = when {
	!canManageFavorites -> "Sign in to save"
	isFavorite -> "Saved"
	else -> "Favorite"
}

private val previewFinishedRecipe = RecipeDetails(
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
	steps = listOf("Boil pasta", "Make sauce", "Serve"),
	totalTime = 25,
	yields = "2 servings",
	cuisine = Cuisine.ITALIAN,
)

@Preview(
	name = "Cooking finished light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun CookingFinishedContentLightPreview() {
	PurecipesTheme(darkTheme = false) {
		CookingFinishedContent(
			recipe = previewFinishedRecipe,
			canManageFavorites = true,
			isFavoriteUpdating = false,
			favoriteErrorMessage = null,
			onToggleFavorite = {},
			onShare = {},
			onShowCookbookSheet = {},
			onDone = {},
			onFindMoreRecipes = {},
		)
	}
}

@Preview(
	name = "Cooking finished dark",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFF121212,
)
@Composable
private fun CookingFinishedContentDarkPreview() {
	PurecipesTheme(darkTheme = true) {
		CookingFinishedContent(
			recipe = previewFinishedRecipe.copy(isFavorite = true),
			canManageFavorites = true,
			isFavoriteUpdating = false,
			favoriteErrorMessage = null,
			onToggleFavorite = {},
			onShare = {},
			onShowCookbookSheet = {},
			onDone = {},
			onFindMoreRecipes = {},
		)
	}
}

@Preview(
	name = "Cooking finished signed out",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun CookingFinishedContentSignedOutPreview() {
	PurecipesTheme(darkTheme = false) {
		CookingFinishedContent(
			recipe = previewFinishedRecipe,
			canManageFavorites = false,
			isFavoriteUpdating = false,
			favoriteErrorMessage = null,
			onToggleFavorite = {},
			onShare = {},
			onShowCookbookSheet = {},
			onDone = {},
			onFindMoreRecipes = {},
		)
	}
}
