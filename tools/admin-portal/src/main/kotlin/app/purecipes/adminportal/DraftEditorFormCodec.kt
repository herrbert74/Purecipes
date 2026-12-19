package app.purecipes.adminportal

import app.purecipes.backend.ai.recipe.DraftIngredientGroup
import app.purecipes.backend.ai.recipe.DraftIngredientItem
import app.purecipes.backend.ai.recipe.RecipeImageBrief
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.drafts.RecipeDraftDetail
import app.purecipes.backend.drafts.RecipeDraftUpdate
import io.ktor.http.Parameters

private const val GROUP_HEADER_PREFIX = "##"
private const val OPTIONAL_PREFIX = "[OPTIONAL]"

fun formatIngredientGroupsForEditor(groups: List<DraftIngredientGroup>): String =
	groups.joinToString("\n\n") { group ->
		val lines = buildList {
			val groupName = group.name.trim()
			if (groupName.isNotBlank()) {
				add("$GROUP_HEADER_PREFIX $groupName")
			}
			group.ingredients.forEach { item ->
				val text = item.text.trim()
				if (text.isNotBlank()) {
					val prefix = if (item.requirement.equals("OPTIONAL", ignoreCase = true)) {
						"$OPTIONAL_PREFIX "
					} else {
						""
					}
					add("$prefix$text")
				}
			}
		}
		lines.joinToString("\n")
	}

fun parseIngredientGroupsFromEditor(rawText: String): List<DraftIngredientGroup> {
	val groups = mutableListOf<DraftIngredientGroup>()
	var currentName = ""
	var currentItems = mutableListOf<DraftIngredientItem>()

	rawText.lines().forEach { rawLine ->
		val line = rawLine.trim()
		when {
			line.isBlank() -> Unit
			line.startsWith(GROUP_HEADER_PREFIX) -> {
				if (currentItems.isNotEmpty()) {
					groups.add(DraftIngredientGroup(name = currentName, ingredients = currentItems.toList()))
					currentItems = mutableListOf()
				}
				currentName = line.removePrefix(GROUP_HEADER_PREFIX).trim()
			}

			else -> currentItems.add(parseIngredientLine(line))
		}
	}
	if (currentItems.isNotEmpty()) {
		groups.add(DraftIngredientGroup(name = currentName, ingredients = currentItems.toList()))
	}
	return groups
}

private fun parseIngredientLine(line: String): DraftIngredientItem {
	val isOptional = line.startsWith(OPTIONAL_PREFIX, ignoreCase = true)
	val text = if (isOptional) {
		line.substring(OPTIONAL_PREFIX.length).trim()
	} else {
		line
	}
	return DraftIngredientItem(
		text = text,
		requirement = if (isOptional) "OPTIONAL" else "REQUIRED",
	)
}

fun parseStepsFromEditor(rawText: String): List<String> =
	rawText.lines()
		.map(String::trim)
		.filter(String::isNotBlank)

fun parseCsvList(rawText: String?): List<String> =
	rawText.orEmpty()
		.split(",")
		.map(String::trim)
		.filter(String::isNotBlank)
		.distinct()

fun parseMultiValueList(params: Parameters, name: String): List<String> =
	params.getAll(name)
		.orEmpty()
		.flatMap { raw -> raw.split(",") }
		.map(String::trim)
		.filter(String::isNotBlank)
		.distinct()

fun parseDraftUpdate(params: Parameters, existing: RecipeDraftDetail): RecipeDraftUpdate {
	val record = existing.record
	val requestedStatus = RecipeDraftStatus.parseOrNull(params["status"])
		?: if (record.status == RecipeDraftStatus.RAW || record.status == RecipeDraftStatus.AI_GENERATED) {
			RecipeDraftStatus.IN_REVIEW
		} else {
			record.status
		}
	return RecipeDraftUpdate(
		generatedTitle = params["generatedTitle"]?.trim()?.takeIf(String::isNotBlank),
		generatedDescription = params["generatedDescription"]?.trim()?.takeIf(String::isNotBlank),
		ingredientGroups = parseIngredientGroupsFromEditor(params["ingredientGroups"].orEmpty()),
		generatedInstructionSteps = parseStepsFromEditor(params["generatedSteps"].orEmpty()),
		generatedImageUrl = params["generatedImageUrl"]?.trim()?.takeIf(String::isNotBlank),
		imageBrief = parseImageBrief(params, record.imageBrief),
		totalTime = params["totalTime"]?.trim()?.toIntOrNull(),
		prepTime = params["prepTime"]?.trim()?.toIntOrNull(),
		cookTime = params["cookTime"]?.trim()?.toIntOrNull(),
		yields = params["yields"]?.trim()?.takeIf(String::isNotBlank),
		language = params["language"]?.trim()?.ifBlank { record.language } ?: record.language,
		cuisine = params["cuisine"]?.trim()?.takeIf(String::isNotBlank),
		mealType = params["mealType"]?.trim()?.takeIf(String::isNotBlank),
		difficulty = params["difficulty"]?.trim()?.takeIf(String::isNotBlank),
		cookingMethod = params["cookingMethod"]?.trim()?.takeIf(String::isNotBlank),
		dietaryPreferences = parseMultiValueList(params, "dietaryPreferences"),
		tags = parseCsvList(params["tags"]),
		appliances = parseMultiValueList(params, "appliances"),
		measurementSystem = params["measurementSystem"]?.trim()?.takeIf(String::isNotBlank),
		editorNotes = params["editorNotes"]?.trim()?.takeIf(String::isNotBlank),
		status = requestedStatus,
	)
}

private fun parseImageBrief(params: Parameters, existing: RecipeImageBrief?): RecipeImageBrief? {
	val hasHero = params.contains("imageBriefHeroIngredients")
	val hasPlating = params.contains("imageBriefPlatingNotes")
	val hasScale = params.contains("imageBriefPortionScale")
	if (!hasHero && !hasPlating && !hasScale) {
		return existing
	}
	return RecipeImageBrief(
		heroIngredients = parseCsvList(params["imageBriefHeroIngredients"]),
		platingNotes = params["imageBriefPlatingNotes"]?.trim().orEmpty(),
		portionScale = params["imageBriefPortionScale"]?.trim().orEmpty(),
	).takeIf(RecipeImageBrief::isNotBlank)
}
