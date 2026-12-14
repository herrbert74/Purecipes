package app.purecipes.recipepipeline.parse

import app.purecipes.backend.feature.nutrition.CachedParsedIngredientLine
import app.purecipes.backend.feature.nutrition.IngredientLineOverride
import app.purecipes.backend.scraping.ProcessedScrapedIngredient
import app.purecipes.backend.scraping.RecipeHeadingContext
import app.purecipes.backend.scraping.ScrapedLineOverride
import app.purecipes.backend.scraping.processRecipeScrapedIngredientGroups

internal class ScrapedIngredientLinesBridge : ScrapedIngredientGroupProcessor {

	override fun processGroup(
		groupName: String?,
		storedItems: List<ScrapedIngredientItem>,
	): List<ScrapedIngredientGroup> =
		processRecipeGroups(
			groups = listOf(ScrapedIngredientGroup(name = groupName, ingredients = storedItems)),
			context = ScrapedRecipeProcessingContext(),
		)

	override fun processRecipeGroups(
		groups: List<ScrapedIngredientGroup>,
		context: ScrapedRecipeProcessingContext,
	): List<ScrapedIngredientGroup> {
		if (context.parsedLinesByRawText.isEmpty()) {
			return processWithLegacyRules(groups, context)
		}
		var nextAltKey = 1
		return groups.flatMap { group ->
			val hasAnyCached = group.ingredients.any { item ->
				val key = item.text.trim()
				key !in context.lineOverridesByRawText && key in context.parsedLinesByRawText
			}
			if (!hasAnyCached) {
				processWithLegacyRules(listOf(group), context)
			} else {
				val resolvedItems = group.ingredients.flatMap { item ->
					resolveGroupItem(item, context) { nextAltKey++ }
				}
				if (resolvedItems.isEmpty()) {
					emptyList()
				} else {
					listOf(ScrapedIngredientGroup(name = group.name, ingredients = resolvedItems))
				}
			}
		}
	}

	private fun resolveGroupItem(
		item: ScrapedIngredientItem,
		context: ScrapedRecipeProcessingContext,
		nextAltGroupKey: () -> Int,
	): List<ScrapedIngredientItem> {
		val key = item.text.trim()
		val cached = if (key !in context.lineOverridesByRawText) {
			context.parsedLinesByRawText[key]
		} else {
			null
		}
		return if (cached != null) {
			mapCachedEntries(cached, nextAltGroupKey)
		} else {
			processWithLegacyRules(
				groups = listOf(ScrapedIngredientGroup(name = null, ingredients = listOf(item))),
				context = context,
			).flatMap(ScrapedIngredientGroup::ingredients)
		}
	}

	private fun mapCachedEntries(
		entries: List<CachedParsedIngredientLine>,
		nextAltGroupKey: () -> Int,
	): List<ScrapedIngredientItem> {
		val ingredientEntries = entries.filter { it.kind == "ingredient" }
		val hasAlternatives = ingredientEntries.any { it.requirement == "ALTERNATIVE" }
		val groupKey = if (hasAlternatives) nextAltGroupKey() else null
		return ingredientEntries.map { entry ->
			ScrapedIngredientItem(
				text = entry.displayText.ifBlank { entry.rawText },
				requirement = entry.requirement.ifBlank { "REQUIRED" },
				alternativeGroupKey = if (entry.requirement == "ALTERNATIVE") groupKey else null,
			)
		}
	}

	private fun processWithLegacyRules(
		groups: List<ScrapedIngredientGroup>,
		context: ScrapedRecipeProcessingContext,
	): List<ScrapedIngredientGroup> {
		val processed = processRecipeScrapedIngredientGroups(
			groups = groups.map { group ->
				group.name to group.ingredients.map { item ->
					ProcessedScrapedIngredient(
						text = item.text,
						requirement = item.requirement,
						alternativeGroupKey = item.alternativeGroupKey,
					)
				}
			},
			context = RecipeHeadingContext(
				recipeTitle = context.recipeTitle,
				recipeInstructions = context.recipeInstructions,
				lineOverridesByRawText = context.lineOverridesByRawText.mapValues { (_, override) ->
					override.toScrapedOverride()
				},
			),
		)
		return processed.map { (resolvedGroupName, items) ->
			ScrapedIngredientGroup(
				name = resolvedGroupName,
				ingredients = items.map { item ->
					ScrapedIngredientItem(
						text = item.text,
						requirement = item.requirement,
						alternativeGroupKey = item.alternativeGroupKey,
					)
				},
			)
		}
	}

	private fun IngredientLineOverride.toScrapedOverride(): ScrapedLineOverride =
		ScrapedLineOverride(
			kind = kind,
			groupName = groupName,
		)
}
