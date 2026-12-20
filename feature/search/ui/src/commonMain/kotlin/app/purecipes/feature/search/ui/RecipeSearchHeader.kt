package app.purecipes.feature.search.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.requestFocus
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import app.purecipes.shared.ui.component.atom.PurecipesIconButton
import app.purecipes.shared.ui.icon.AppIcons
import app.purecipes.shared.ui.theme.PurecipesTheme
import org.jetbrains.compose.resources.stringResource
import purecipes.shared.ui.generated.resources.Res
import purecipes.shared.ui.generated.resources.back
import purecipes.shared.ui.generated.resources.clear_search_text

internal const val RECIPE_SEARCH_INPUT_TAG = "recipeSearchInput"
internal const val RECIPE_SEARCH_COLLAPSED_BAR_TAG = "recipeSearchCollapsedBar"

internal const val RECIPE_SEARCH_TITLE = "Search in recipe titles"
internal const val RECIPE_SEARCH_HELPER =
	"Only recipe titles are matched. Recipes you can make are listed first. " +
		"Diet and other filters apply by default — change this in Settings."

@Composable
internal fun RecipeSearchHeader(
	isSearchBarActive: Boolean,
	searchQuery: String,
	hasActiveFilters: Boolean,
	onFilterClick: () -> Unit,
	onExpandSearch: () -> Unit,
	onCloseSearch: () -> Unit,
	onSearchQueryChange: (String) -> Unit,
	onSearchImeSearch: () -> Unit,
	onClearSearchText: () -> Unit,
) {
	val searchFocusRequester = remember { FocusRequester() }
	val filterFocusRequester = remember { FocusRequester() }
	val hasAppliedInitialFocus = remember { mutableStateOf(false) }
	val focusManager = LocalFocusManager.current
	val imeWasShown = remember { mutableStateOf(false) }
	val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
	val searchPillShape = RoundedCornerShape(PurecipesTheme.space.l)
	val pillFieldColors = OutlinedTextFieldDefaults.colors(
		focusedContainerColor = Color.Transparent,
		unfocusedContainerColor = Color.Transparent,
		disabledContainerColor = Color.Transparent,
		focusedBorderColor = Color.Transparent,
		unfocusedBorderColor = Color.Transparent,
		disabledBorderColor = Color.Transparent,
	)
	LaunchedEffect(isSearchBarActive) {
		if (!hasAppliedInitialFocus.value) {
			hasAppliedInitialFocus.value = true
			filterFocusRequester.requestFocus()
		} else if (isSearchBarActive) {
			searchFocusRequester.requestFocus()
		}
	}
	LaunchedEffect(imeBottom) {
		val imeShown = imeBottom > 0
		if (imeWasShown.value && !imeShown) {
			focusManager.clearFocus(force = true)
		}
		imeWasShown.value = imeShown
	}
	Row(
		modifier = Modifier.fillMaxWidth(),
		horizontalArrangement = Arrangement.spacedBy(PurecipesTheme.space.s),
		verticalAlignment = Alignment.CenterVertically,
	) {
		RecipeSearchOpenFiltersButton(
			hasActiveFilters = hasActiveFilters,
			onClick = onFilterClick,
			modifier = Modifier.focusRequester(filterFocusRequester),
		)
		if (isSearchBarActive) {
			Surface(
				modifier = Modifier.weight(1f),
				shape = searchPillShape,
				color = PurecipesTheme.colorScheme.surfaceVariant,
			) {
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.padding(
							start = PurecipesTheme.space.s,
							end = PurecipesTheme.space.s,
						),
					verticalAlignment = Alignment.CenterVertically,
				) {
					PurecipesIconButton(
						onClick = onCloseSearch,
					) {
						Icon(
							imageVector = AppIcons.ArrowBack,
							contentDescription = stringResource(Res.string.back),
						)
					}
					OutlinedTextField(
						value = searchQuery,
						onValueChange = onSearchQueryChange,
						modifier = Modifier
							.weight(1f)
							.focusRequester(searchFocusRequester)
							.testTag(RECIPE_SEARCH_INPUT_TAG)
							.semantics {
								contentDescription = RECIPE_SEARCH_TITLE
								requestFocus { false }
							},
						singleLine = true,
						placeholder = {
							Text(
								text = RECIPE_SEARCH_TITLE,
								maxLines = 1,
								overflow = TextOverflow.Ellipsis,
							)
						},
						keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
						keyboardActions = KeyboardActions(
							onSearch = { onSearchImeSearch() },
						),
						trailingIcon = {
							if (searchQuery.isNotEmpty()) {
								PurecipesIconButton(onClick = onClearSearchText) {
									Icon(
										imageVector = AppIcons.Clear,
										contentDescription = stringResource(Res.string.clear_search_text),
									)
								}
							}
						},
						shape = RoundedCornerShape(PurecipesTheme.space.none),
						colors = pillFieldColors,
					)
				}
			}
		} else {
			PurecipesIconButton(
				onClick = onExpandSearch,
				modifier = Modifier
					.testTag(RECIPE_SEARCH_COLLAPSED_BAR_TAG)
					.semantics {
						contentDescription = RECIPE_SEARCH_TITLE
					},
			) {
				Icon(
					imageVector = AppIcons.Search,
					contentDescription = null,
					tint = PurecipesTheme.colorScheme.onSurfaceVariant,
				)
			}
		}
	}
}

@Preview(
	name = "Recipe search header collapsed light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun RecipeSearchHeaderCollapsedLightPreview() {
	PurecipesTheme(darkTheme = false) {
		Surface(modifier = Modifier.padding(PurecipesTheme.space.m)) {
			RecipeSearchHeader(
				isSearchBarActive = false,
				searchQuery = "",
				hasActiveFilters = false,
				onFilterClick = {},
				onExpandSearch = {},
				onCloseSearch = {},
				onSearchQueryChange = {},
				onSearchImeSearch = {},
				onClearSearchText = {},
			)
		}
	}
}

@Preview(
	name = "Recipe search header collapsed filters active",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun RecipeSearchHeaderCollapsedFiltersActivePreview() {
	PurecipesTheme(darkTheme = false) {
		Surface(modifier = Modifier.padding(PurecipesTheme.space.m)) {
			RecipeSearchHeader(
				isSearchBarActive = false,
				searchQuery = "",
				hasActiveFilters = true,
				onFilterClick = {},
				onExpandSearch = {},
				onCloseSearch = {},
				onSearchQueryChange = {},
				onSearchImeSearch = {},
				onClearSearchText = {},
			)
		}
	}
}

@Preview(
	name = "Recipe search header expanded light",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun RecipeSearchHeaderExpandedLightPreview() {
	PurecipesTheme(darkTheme = false) {
		Surface(modifier = Modifier.padding(PurecipesTheme.space.m)) {
			RecipeSearchHeader(
				isSearchBarActive = true,
				searchQuery = "pasta",
				hasActiveFilters = false,
				onFilterClick = {},
				onExpandSearch = {},
				onCloseSearch = {},
				onSearchQueryChange = {},
				onSearchImeSearch = {},
				onClearSearchText = {},
			)
		}
	}
}

@Preview(
	name = "Recipe search header expanded narrow screen",
	widthDp = 320,
	showBackground = true,
	backgroundColor = 0xFFF5F5F5,
)
@Composable
private fun RecipeSearchHeaderExpandedNarrowScreenPreview() {
	PurecipesTheme(darkTheme = false) {
		Column(
			modifier = Modifier.padding(PurecipesTheme.space.m),
			verticalArrangement = Arrangement.spacedBy(PurecipesTheme.space.m),
		) {
			RecipeSearchHeader(
				isSearchBarActive = true,
				searchQuery = "",
				hasActiveFilters = false,
				onFilterClick = {},
				onExpandSearch = {},
				onCloseSearch = {},
				onSearchQueryChange = {},
				onSearchImeSearch = {},
				onClearSearchText = {},
			)
			RecipeSearchHeader(
				isSearchBarActive = true,
				searchQuery = "extraordinarily long pasta recipe title search query",
				hasActiveFilters = false,
				onFilterClick = {},
				onExpandSearch = {},
				onCloseSearch = {},
				onSearchQueryChange = {},
				onSearchImeSearch = {},
				onClearSearchText = {},
			)
		}
	}
}

@Preview(
	name = "Recipe search header expanded dark",
	device = Devices.PIXEL_4,
	showBackground = true,
	backgroundColor = 0xFF121212,
)
@Composable
private fun RecipeSearchHeaderExpandedDarkPreview() {
	PurecipesTheme(darkTheme = true) {
		Surface(modifier = Modifier.padding(PurecipesTheme.space.m)) {
			RecipeSearchHeader(
				isSearchBarActive = true,
				searchQuery = "",
				hasActiveFilters = true,
				onFilterClick = {},
				onExpandSearch = {},
				onCloseSearch = {},
				onSearchQueryChange = {},
				onSearchImeSearch = {},
				onClearSearchText = {},
			)
		}
	}
}
