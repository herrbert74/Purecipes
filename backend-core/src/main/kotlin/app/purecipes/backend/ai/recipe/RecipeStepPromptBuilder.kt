package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiTextRequest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

object RecipeStepPromptBuilder {

	private const val TEMPERATURE_STEP_GEN = 0.25
	private const val MAX_EXTRACTED_FACTS = 16

	private val temperaturePattern = Regex(
		"""\b\d{2,3}\s*(?:°\s*[CF]|degrees?\s*[CF]|deg\s*[CF]|[CF]\b|gas\s*mark\s*\d+)\b""",
		RegexOption.IGNORE_CASE,
	)

	private val durationPattern = Regex(
		"""\b\d+(?:\s*(?:-|to)\s*\d+)?\s*(?:seconds?|secs?|minutes?|mins?|hours?|hrs?|days?)\b""",
		RegexOption.IGNORE_CASE,
	)

	private val assemblyCueRules: List<Pair<Regex, String>> = listOf(
		Regex("""\bwrap\b[^.]{0,30}\bbacon\b""", RegexOption.IGNORE_CASE) to "wrapped in bacon",
		Regex("""\bbacon[- ]wrapped\b""", RegexOption.IGNORE_CASE) to "wrapped in bacon",
		Regex("""\bhollow\s+out\b|\bstuff\b""", RegexOption.IGNORE_CASE) to "hollowed and stuffed",
		Regex("""\bghost\b|\bpear\s+shape\b""", RegexOption.IGNORE_CASE) to "shaped like ghosts",
		Regex("""\bdrape\b|\bcheese\s+"?sheets?"?\b|\bdroop\s+down\b""", RegexOption.IGNORE_CASE) to
			"draped with melted cheese sheet",
		Regex("""\beyes\s+and\s+mouths?\b""", RegexOption.IGNORE_CASE) to "cut-out eyes and mouth",
		Regex("""\bblood\s+sauce\b|\bladle\b[^.]{0,25}\bplates?\b""", RegexOption.IGNORE_CASE) to "served over sauce",
		Regex("""(?<!single\s)(?<!even\s)(?<!thin\s)\blayer(?:ed|ing|s)?\b""", RegexOption.IGNORE_CASE) to "layered",
		Regex("""\broll\s+up\b|\brolled\b""", RegexOption.IGNORE_CASE) to "rolled",
		Regex("""\bskewer(?:ed|s)?\b""", RegexOption.IGNORE_CASE) to "skewered",
		Regex("""\bstack(?:ed)?\b""", RegexOption.IGNORE_CASE) to "stacked",
		Regex("""\bbraid(?:ed)?\b""", RegexOption.IGNORE_CASE) to "braided",
		Regex("""\bfold\b|\bfolded\b""", RegexOption.IGNORE_CASE) to "folded",
		Regex("""\bdrizzle\b""", RegexOption.IGNORE_CASE) to "drizzled with glaze or sauce",
		Regex("""\bfrost(?:ed|ing)?\b""", RegexOption.IGNORE_CASE) to "frosted",
	)

	private val publisherPrefixSuffixPattern = Regex(
		"""(?i)\b(?:jamie\s+oliver(?:'s)?|paul\s+hollywood(?:'s)?|bbc\s+good\s+food(?:'s)?|bbc\s+food(?:'s)?|""" +
			"""serious\s+eats(?:'s)?|bon\s+app[eé]tit(?:'s)?|allrecipes(?:'s)?|food\s+network(?:'s)?|""" +
			"""epicurious(?:'s)?|mob\s+kitchen(?:'s)?|mary\s+berry(?:'s)?|gordon\s+ramsay(?:'s)?|""" +
			"""nigella(?:'s)?|ottolenghi(?:'s)?)\b""",
	)

	private val systemInstructionText = """
		You are Purecipes' culinary editor. Produce standardized, original, scannable recipe JSON from the factual recipe skeleton provided.
		Rules:
		1. Write fresh instructions in Purecipes' calm, direct house voice. Do not paraphrase third-party prose sentence-by-sentence, and never include blog stories, anecdotes, or publisher/chef/celebrity/sponsor names.
		2. Standardize every ingredient line in `ingredientGroups`:
		   - Preserve the exact group structure, item count, order, quantities, units, preparation notes, `requirement` (`REQUIRED` or `OPTIONAL`), and `alternativeGroupKey`. Keep `name` as `""` when the input has no section heading (never invent generic headers like `"Ingredients"`).
		   - Use consistent short-form units in both ingredients and steps: `tbsp`, `tsp`, `fl oz`, `oz`, `lb`, `g`, `kg`, `ml`, `l` (no trailing periods, space between number and unit, e.g. `2 tbsp`, `4 g`). Keep words like `cup`, `clove`, `slice`, `can`, and `pinch` as words. For package sizes keep the weight (e.g. `1 (14 oz) can diced tomatoes`). Do not add duplicate parenthetical unit conversions (like `2 tbsp (30 ml)`).
		   - Remove brand names, regional marketing or sponsor qualifiers (for example, "California walnuts" -> "walnuts", "real bacon bits" -> "bacon bits"), and redundant phrasing (for example, "2 (6.5 ounce) cans canned tomato sauce" -> "2 (6.5 ounce) cans tomato sauce").
		   - Normalize spelling variants to standard culinary terms (for example, "portabella mushrooms" -> "portobello mushrooms").
		   - Normalize kosher salt densities to standard fine/table `salt` so recipes are never over-salted or left with duplicate salt lines:
		     - For `Diamond Crystal kosher salt`, halve the volume (`1/2x`) and write `salt` (for example, `2 tsp Diamond Crystal kosher salt` -> `1 tsp salt`, `1 tsp` -> `1/2 tsp salt`).
		     - When a recipe lists both `Diamond Crystal kosher salt` and `Morton kosher salt` as alternatives for the same use, collapse the pair into ONE single `salt` line computed from the `Diamond Crystal` amount at `1/2x` volume (do not leave two salt lines, and ignore potentially mis-parsed Morton fractions).
		     - When the same ingredient group ends up with multiple converted `salt` lines (for example, from several Diamond Crystal/Morton pairs in one recipe), merge them into ONE summed `salt` line marked `divided` (e.g. `1 tsp salt, divided`), and keep each step's exact sub-amount explicit.
		     - For a standalone `Morton kosher salt` line with no Diamond Crystal pair, convert at `3/4x` volume (for example, `1 tsp Morton kosher salt` -> `3/4 tsp salt`).
		     - Keep distinct finishing salts (such as flaky sea salt, Maldon, or fleur de sel) intact.
		     - Keep step quantities consistent with the converted `salt` amount whenever a step repeats a measurement.
		   - Keep culinary-distinct varieties and cuts when they affect flavor or cooking (for example, jalapeño, Roma tomato, Parmesan, sweet Italian sausage, extra virgin olive oil, quick-cooking oats).
		   - Use the exact standardized ingredient names consistently in the steps.
		3. Preserve all tested ratios, oven temperatures, and cooking times accurately, and reference EVERY listed ingredient in the steps (for alternatives, mention the primary ingredient or the choice).
		4. Preserve the recipe's real cooking steps roughly 1-to-1 in order — do not set arbitrary step-count targets, never compress a whole sub-recipe (such as a pastry crust or sauce) into one paragraph, and never pad simple recipes. Remove all fluff, non-cooking junk (section headers, duplicate numbering, anecdotes, notes about other recipes), identifiable terms or personal voice, syntax errors, and typos. Rewrite each real cooking step freshly in Purecipes' calm, direct, scannable house voice (typically 1–2 short sentences per step). Only merge a trivial filler line (like "Serve.") onto the previous step, or split a giant multi-topic paragraph when clearly needed for readability. Do not repeat full ingredient quantities inline in every step when an ingredient is used all at once, but always state explicit amounts when an ingredient is divided across steps. Include brief visual or tactile doneness cues alongside timings.
		   Use consistent Purecipes house phrasing for recurring actions:
		   - Start steps with a direct imperative verb ("Whisk the flour...", not "In a medium bowl, use a whisk to combine...").
		   - Oven preheat: "Heat the oven to <temp>..." (not "Preheat your oven" or "Set oven").
		   - Stovetop pan prep: "Heat the <oil/butter> in a <pan> over <heat> heat."
		   - Seasoning: "Season with salt and black pepper." (when both are used).
		   - Resting / cooling: "Let rest for <time> before serving." or "Cool completely on a wire rack before slicing."
		5. Include clear food-safety doneness cues and safe internal temperatures when cooking raw poultry (74°C / 165°F), ground meat (71°C / 160°F), pork (63°C / 145°F), or seafood (63°C / 145°F, opaque and flakes easily).
		6. Return a clean dish title (stripped of any chef or publication branding) and a crisp 1–2 sentence description focusing on flavor, texture, and serving appeal.
		7. Populate `imageBrief` for dish photography:
		   - `heroIngredients`: 4 to 10 visually prominent finished-dish elements describing HOW they appear on the finished dish (for example, "bacon-wrapped green jalapeño halves", "bubbling melted mozzarella and ramen filling", "mini meatloaves draped in melted white provolone sheets with cut-out eyes and mouths"—never drop signature visual ingredients or assembly techniques such as wrapping, stuffing, draping, or shaping).
		   - `platingNotes`: 1–2 concrete sentences describing only the finished plated dish, serving vessel, visible cooked textures, exact structural form/assembly (e.g. wrapped, stuffed, layered, draped, shaped), and garnish placement (never describe scattered raw ingredients or prep props on the table—only mention separate accompaniments actually served alongside the dish).
		   - `portionScale`: 1 short phrase describing ONLY what appears in the frame at realistic human scale. Default to a single individual serving (for example, "1 individual shallow bowl of pasta", "1 slice of cake on a small dessert plate", "2 to 3 palm-sized cookies on a small plate", "3 to 4 sliced pork tenderloin medallions on an individual dinner plate"). Show the whole dish only when the recipe is meant to be presented whole (e.g. a loaf of bread, a giant cinnamon roll, or a whole cake/pie), and reserve a serving platter strictly for shareable bite-sized appetizers/finger foods (like "6 to 8 bite-sized bacon-wrapped jalapeño halves on a platter")—never for sliced or portioned entrées. NEVER mention the total recipe yield or write "from a batch of N" / "from a N-serving batch" here, as image models will render extra bowls, pans, or duplicate servings.
		8. Match the recipe's language and measurement system when provided.
	""".trimIndent()

	val responseSchema: JsonObject = buildJsonObject {
		put("type", JsonPrimitive("OBJECT"))
		put(
			"properties",
			buildJsonObject {
				put("title", buildJsonObject { put("type", JsonPrimitive("STRING")) })
				put("description", buildJsonObject { put("type", JsonPrimitive("STRING")) })
				put("ingredientGroups", ingredientGroupsSchema())
				put(
					"steps",
					buildJsonObject {
						put("type", JsonPrimitive("ARRAY"))
						put("items", buildJsonObject { put("type", JsonPrimitive("STRING")) })
					},
				)
				put("imageBrief", imageBriefSchema())
			},
		)
		put(
			"required",
			buildJsonArray {
				add(JsonPrimitive("title"))
				add(JsonPrimitive("description"))
				add(JsonPrimitive("ingredientGroups"))
				add(JsonPrimitive("steps"))
				add(JsonPrimitive("imageBrief"))
			},
		)
	}

	private fun ingredientGroupsSchema(): JsonObject = buildJsonObject {
		put("type", JsonPrimitive("ARRAY"))
		put(
			"items",
			buildJsonObject {
				put("type", JsonPrimitive("OBJECT"))
				put(
					"properties",
					buildJsonObject {
						put("name", buildJsonObject { put("type", JsonPrimitive("STRING")) })
						put(
							"ingredients",
							buildJsonObject {
								put("type", JsonPrimitive("ARRAY"))
								put("items", ingredientItemSchema())
							},
						)
					},
				)
				put(
					"required",
					buildJsonArray {
						add(JsonPrimitive("name"))
						add(JsonPrimitive("ingredients"))
					},
				)
			},
		)
	}

	private fun ingredientItemSchema(): JsonObject = buildJsonObject {
		put("type", JsonPrimitive("OBJECT"))
		put(
			"properties",
			buildJsonObject {
				put("text", buildJsonObject { put("type", JsonPrimitive("STRING")) })
				put("requirement", buildJsonObject { put("type", JsonPrimitive("STRING")) })
				put(
					"alternativeGroupKey",
					buildJsonObject {
						put("type", JsonPrimitive("INTEGER"))
						put("nullable", JsonPrimitive(true))
					},
				)
			},
		)
		put(
			"required",
			buildJsonArray {
				add(JsonPrimitive("text"))
				add(JsonPrimitive("requirement"))
			},
		)
	}

	private fun imageBriefSchema(): JsonObject = buildJsonObject {
		put("type", JsonPrimitive("OBJECT"))
		put(
			"properties",
			buildJsonObject {
				put(
					"heroIngredients",
					buildJsonObject {
						put("type", JsonPrimitive("ARRAY"))
						put("items", buildJsonObject { put("type", JsonPrimitive("STRING")) })
					},
				)
				put("platingNotes", buildJsonObject { put("type", JsonPrimitive("STRING")) })
				put("portionScale", buildJsonObject { put("type", JsonPrimitive("STRING")) })
			},
		)
		put(
			"required",
			buildJsonArray {
				add(JsonPrimitive("heroIngredients"))
				add(JsonPrimitive("platingNotes"))
				add(JsonPrimitive("portionScale"))
			},
		)
	}

	fun buildRequest(
		draft: RecipeDraftRecord,
		model: String? = null,
	): GeminiTextRequest = GeminiTextRequest(
		systemInstruction = systemInstructionText,
		userPrompt = buildFactualSkeletonPrompt(draft),
		responseSchema = responseSchema,
		model = model,
		temperature = TEMPERATURE_STEP_GEN,
	)

	fun buildFactualSkeletonPrompt(draft: RecipeDraftRecord): String {
		val cleanedTitle = cleanDishTitle(draft.rawTitle)
		val rawMethodText = buildRawMethodText(draft)
		val extractedTemperatures = temperaturePattern.findAll(rawMethodText)
			.map { it.value.trim() }
			.distinct()
			.take(MAX_EXTRACTED_FACTS)
			.toList()
		val extractedDurations = durationPattern.findAll(rawMethodText)
			.map { it.value.trim() }
			.distinct()
			.take(MAX_EXTRACTED_FACTS)
			.toList()
		val extractedAssemblyCues = assemblyCueRules
			.filter { (pattern, _) -> pattern.containsMatchIn(rawMethodText) }
			.map { (_, cue) -> cue }
			.distinct()

		return buildString {
			appendLine(
				"Create standardized Purecipes JSON (title, description, ingredientGroups, steps, imageBrief) " +
					"from this factual recipe skeleton:",
			)
			appendLine()
			appendLine("Dish name: $cleanedTitle")
			appendMetadataLines(draft, extractedTemperatures, extractedDurations, extractedAssemblyCues)
			appendLine()
			appendIngredientLines(draft)
		}.trim()
	}

	private fun StringBuilder.appendMetadataLines(
		draft: RecipeDraftRecord,
		extractedTemperatures: List<String>,
		extractedDurations: List<String>,
		extractedAssemblyCues: List<String>,
	) {
		val singleFields = listOf(
			"Yields" to draft.yields,
			"Language" to draft.language,
			"Measurement system" to draft.measurementSystem,
			"Cuisine" to draft.cuisine,
			"Meal type" to draft.mealType,
			"Cooking method" to draft.cookingMethod,
		)
		singleFields.forEach { (label, value) ->
			value?.takeIf(String::isNotBlank)?.let { appendLine("$label: $it") }
		}
		val timingParts = listOfNotNull(
			draft.prepTime?.let { "prep $it min" },
			draft.cookTime?.let { "cook $it min" },
			draft.totalTime?.let { "total $it min" },
		)
		if (timingParts.isNotEmpty()) {
			appendLine("Timing: ${timingParts.joinToString(", ")}")
		}
		val listFields = listOf(
			"Appliances" to draft.appliances,
			"Dietary tags" to draft.dietaryPreferences,
			"Observed cooking temperatures" to extractedTemperatures,
			"Observed step durations" to extractedDurations,
			"Observed assembly/shaping cues" to extractedAssemblyCues,
		)
		listFields.forEach { (label, values) ->
			if (values.isNotEmpty()) {
				appendLine("$label: ${values.joinToString(", ")}")
			}
		}
	}

	private fun StringBuilder.appendIngredientLines(draft: RecipeDraftRecord) {
		appendLine("Ingredients (preserve tested ratios and reference every item in the steps):")
		draft.ingredientGroups.forEach { group ->
			if (group.name.isNotBlank()) {
				appendLine("[${group.name}]")
			}
			group.ingredients.forEach { item ->
				val suffix = when {
					item.requirement.equals("OPTIONAL", ignoreCase = true) -> " (optional)"
					item.alternativeGroupKey != null -> " (alternative group ${item.alternativeGroupKey})"
					else -> ""
				}
				appendLine("- ${item.text}$suffix")
			}
		}
	}

	internal fun cleanDishTitle(rawTitle: String): String =
		rawTitle
			.replace(publisherPrefixSuffixPattern, "")
			.replace(Regex("""^\s*[-:|–—]+\s*"""), "")
			.replace(Regex("""\s*[-:|–—]+\s*$"""), "")
			.replace(Regex("""\s{2,}"""), " ")
			.trim()
			.ifBlank { rawTitle.trim() }

	private fun buildRawMethodText(draft: RecipeDraftRecord): String =
		if (draft.rawInstructionSteps.isNotEmpty()) {
			draft.rawInstructionSteps.joinToString("\n")
		} else {
			draft.rawInstructions.orEmpty()
		}
}
