package app.purecipes.recipepipeline.scrape

import app.purecipes.backend.scraping.ProcessedScrapedIngredient
import app.purecipes.backend.scraping.RecipeHeadingContext
import app.purecipes.backend.scraping.extractScrapedAppliances
import app.purecipes.backend.scraping.extractScrapedDietaryPreferences
import app.purecipes.backend.scraping.processRecipeScrapedIngredientGroups
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale

private const val HTTP_OK_MIN = 200
private const val HTTP_OK_MAX = 299
private const val ERROR_PREVIEW_LENGTH = 400
private const val RESPONSE_PREVIEW_LENGTH = 300
private const val INGREDIENT_WARNING_PREVIEW_LENGTH = 80
private const val MAX_DB_INGREDIENT_LENGTH = 255
private const val MIN_COLLECTION_LINKS = 200

data class RecipeData(
	val title: String,
	val ingredientGroups: List<Pair<String?, List<ProcessedScrapedIngredient>>>,
	val instructionList: List<String>,
	val instructions: String,
	val totalTime: Int?,
	val prepTime: Int?,
	val cookTime: Int?,
	val yields: String?,
	val image: String?,
	val nutrients: Map<String, String?>,
	val language: String?,
	val cuisine: String?,
	val category: String?,
	val links: Map<String, String?>,
	val sourceUrl: String,
	val appliances: List<String> = emptyList(),
	val dietaryPreferences: List<String> = emptyList(),
) {

	fun toJsonObject(): JsonObject = buildRecipeJsonObject(this)
}

private fun buildIngredientGroupsJson(
	ingredientGroups: List<Pair<String?, List<ProcessedScrapedIngredient>>>,
): JsonArray = buildJsonArray {
	ingredientGroups.forEach { (groupName, items) ->
		add(
			buildJsonObject {
				put("name", JsonPrimitive(groupName ?: ""))
				put("ingredients", buildIngredientItemsJson(items))
			},
		)
	}
}

private fun buildIngredientItemsJson(items: List<ProcessedScrapedIngredient>): JsonArray =
	buildJsonArray {
		items.forEach { ingredient ->
			add(
				buildJsonObject {
					put("text", JsonPrimitive(ingredient.text))
					put("requirement", JsonPrimitive(ingredient.requirement))
					ingredient.alternativeGroupKey?.let { groupKey ->
						put("alternativeGroupKey", JsonPrimitive(groupKey))
					}
				},
			)
		}
	}

private fun buildRecipeJsonObject(recipe: RecipeData): JsonObject {
	val ingredientGroupsArray = buildIngredientGroupsJson(recipe.ingredientGroups)
	val instructionListArray = buildJsonArray {
		recipe.instructionList.forEach { add(JsonPrimitive(it)) }
	}
	val nutrientsObject = buildJsonObject {
		recipe.nutrients.forEach { (k, v) -> put(k, if (v == null) JsonPrimitive("") else JsonPrimitive(v)) }
	}
	val linksObject = buildJsonObject {
		recipe.links.forEach { (k, v) -> put(k, if (v == null) JsonPrimitive("") else JsonPrimitive(v)) }
	}

	return buildJsonObject {
		put("title", JsonPrimitive(recipe.title))
		put("ingredient_groups", ingredientGroupsArray)
		put("instruction_list", instructionListArray)
		put("instructions", JsonPrimitive(recipe.instructions))
		putNullableInt("total_time", recipe.totalTime)
		putNullableInt("prep_time", recipe.prepTime)
		putNullableInt("cook_time", recipe.cookTime)
		put("yields", JsonPrimitive(recipe.yields ?: ""))
		put("image", JsonPrimitive(recipe.image ?: ""))
		put("nutrients", nutrientsObject)
		put("language", JsonPrimitive(recipe.language ?: "en"))
		put("cuisine", JsonPrimitive(recipe.cuisine ?: ""))
		put("category", JsonPrimitive(recipe.category ?: ""))
		put("links", linksObject)
		put("source_url", JsonPrimitive(recipe.sourceUrl))
		put(
			"appliances",
			buildJsonArray {
				recipe.appliances.forEach { add(JsonPrimitive(it)) }
			},
		)
		put(
			"dietary_preferences",
			buildJsonArray {
				recipe.dietaryPreferences.forEach { add(JsonPrimitive(it)) }
			},
		)
	}
}

private fun JsonObjectBuilder.putNullableInt(key: String, value: Int?) {
	if (value == null) {
		put(key, JsonPrimitive(""))
	} else {
		put(key, JsonPrimitive(value))
	}
}

fun extractUrls(config: Config, websiteUrl: String): List<String> {
	if (!config.urlsFile.isNullOrBlank()) {
		return File(config.urlsFile).readLines()
			.map { it.trim() }
			.filter { it.isNotBlank() }
	}

	val query = buildString {
		append("url=")
		append(URLEncoder.encode(websiteUrl, StandardCharsets.UTF_8))
		append("&format=txt")
		if (!config.simpleScraperApiKey.isNullOrBlank()) {
			append("&api_key=")
			append(URLEncoder.encode(config.simpleScraperApiKey, StandardCharsets.UTF_8))
		}
	}

	val uri = URI("${config.simpleScraperEndpoint}?$query")
	val request = HttpRequest.newBuilder()
		.uri(uri)
		.timeout(java.time.Duration.ofSeconds(config.simpleScraperTimeoutSeconds))
		.GET()
		.build()

	val client = HttpClient.newHttpClient()
	val response = client.send(request, HttpResponse.BodyHandlers.ofString())
	if (response.statusCode() !in HTTP_OK_MIN..HTTP_OK_MAX) {
		error(
			"SimpleScraper failed with status ${response.statusCode()}: " +
				response.body().take(RESPONSE_PREVIEW_LENGTH),
		)
	}

	return response.body()
		.lineSequence()
		.map { it.trim() }
		.filter { it.startsWith("http") }
		.toList()
}

fun filterRecipeUrls(urls: List<String>, websiteUrl: String, pattern: Regex): List<String> {
	val host = URI(websiteUrl).host?.removePrefix("www.") ?: ""
	val siteConfig = knownWebsites.values.find { host.isNotBlank() && URI(it.url).host?.removePrefix("www.") == host }
	val effectivePattern = siteConfig?.recipePattern ?: pattern
	val rejectionCounts = mutableMapOf<String, Int>()
	val rejectionSamples = mutableMapOf<String, String>()
	fun reject(reason: String, url: String): String? {
		rejectionCounts[reason] = rejectionCounts.getOrDefault(reason, 0) + 1
		rejectionSamples.putIfAbsent(reason, url)
		return null
	}

	val filtered = urls.asSequence()
		.distinct()
		.mapNotNull { url ->
			val candidate = try {
				URI(url)
			} catch (_: Exception) {
				return@mapNotNull reject("invalid URL", url)
			}

			val candidateHost = candidate.host?.removePrefix("www.") ?: return@mapNotNull reject(
				"missing or invalid host",
				url
			)
			if (host.isNotBlank() && !candidateHost.contains(host)) {
				val reason = "host mismatch: expected containing '$host' but got '$candidateHost'"
				return@mapNotNull reject(reason, url)
			}

			val path = candidate.path ?: ""
			if (!effectivePattern.containsMatchIn(path)) {
				return@mapNotNull reject("path does not match pattern '${effectivePattern.pattern}'", url)
			}

			url
		}
		.toList()

	if (rejectionCounts.isNotEmpty()) {
		val totalRejected = rejectionCounts.values.sum()
		println("Filtered out $totalRejected URLs by reason:")
		rejectionCounts.forEach { (reason, count) ->
			println("  $count -> $reason (example: ${rejectionSamples[reason]})")
		}
	}

	return filtered
}

val python3Candidates = listOf(
	"python3",
	"/Library/Frameworks/Python.framework/Versions/3.12/bin/python3",
	"/usr/local/bin/python3",
	"/usr/bin/python3"
)

val resolvedPython3: String by lazy {
	for (candidate in python3Candidates) {
		val check = try {
			ProcessBuilder(candidate, "-c", "from recipe_scrapers import scrape_html; print('ok')")
				.redirectErrorStream(true)
				.start()
		} catch (_: Exception) {
			continue
		}
		val out = check.inputStream.bufferedReader().readText().trim()
		if (check.waitFor() == 0 && out == "ok") {
			println("Using Python: $candidate")
			return@lazy candidate
		}
	}
	error("No python3 with recipe-scrapers found. Install with: python3 -m pip install recipe-scrapers")
}

fun findPython3WithRecipeScrapers(): String = resolvedPython3

private fun resolveScrapePythonScriptPath(): Path {
	val candidates = listOf(
		Path.of("recipe-pipeline/python/scrape_recipe.py"),
		Path.of("../recipe-pipeline/python/scrape_recipe.py"),
	)
	return candidates.firstOrNull { Files.isRegularFile(it) }
		?: error("Cannot find recipe-pipeline/python/scrape_recipe.py")
}

fun scrapeRecipeWithPython(url: String): RecipeData? {
	val scriptPath = resolveScrapePythonScriptPath()
	val python3 = findPython3WithRecipeScrapers()
	val command = listOf(python3, scriptPath.toAbsolutePath().toString(), url)
	val process = ProcessBuilder(command)
		.redirectErrorStream(true)
		.start()

	val output = process.inputStream.bufferedReader().readText().trim()
	val code = process.waitFor()
	if (code != 0) {
		if (output.contains("No module named 'recipe_scrapers'")) {
			error("Missing Python dependency: recipe-scrapers. Install with: python3 -m pip install recipe-scrapers")
		}
		println("SCRAPE FAILED [exit=$code] $url")
		println("  Reason: ${output.take(ERROR_PREVIEW_LENGTH)}")
	} else if (output.startsWith("__SCRAPE_ERROR__:")) {
		val reason = output.removePrefix("__SCRAPE_ERROR__:").take(ERROR_PREVIEW_LENGTH)
		println("SCRAPE ERROR $url")
		println("  Reason: $reason")
	} else if (output.startsWith("__SCRAPE_NO_DATA__")) {
		val reason = output.removePrefix("__SCRAPE_NO_DATA__:").take(ERROR_PREVIEW_LENGTH)
		println("SCRAPE NO DATA $url")
		println("  Reason: $reason")
	} else if (output.isBlank()) {
		println("SCRAPE BLANK $url")
		println("  Reason: Python returned no output")
	} else {
		return parseRecipe(output)
	}
	return null
}

fun extractRecipeLinksFromCollectionPage(pageUrl: String, timeoutSeconds: Long): List<String> {
	val pageData = fetchPageWithValidation(pageUrl, timeoutSeconds)
	val baseHost = pageData?.base?.host?.removePrefix("www.")
	if (pageData == null || baseHost == null) {
		return emptyList()
	}
	val hrefRegex = Regex("""href\s*=\s*"([^\"]+)"""", RegexOption.IGNORE_CASE)
	val siteConfig = knownWebsites.values.find { URI(it.url).host?.removePrefix("www.") == baseHost }
	val linkPattern = siteConfig?.recipePattern ?: Regex("/recipe/", RegexOption.IGNORE_CASE)
	val seen = mutableSetOf<String>()
	val links = mutableListOf<String>()

	hrefRegex.findAll(pageData.body).forEach { match ->
		val raw = match.groupValues[1].trim()
		if (raw.isBlank() || raw.startsWith("#") || raw.startsWith("javascript:")) {
			return@forEach
		}

		val resolved = try {
			pageData.base.resolve(raw)
		} catch (_: Exception) {
			return@forEach
		}

		val resolvedHost = resolved.host?.removePrefix("www.") ?: return@forEach
		if (!resolvedHost.contains(baseHost)) return@forEach

		val path = resolved.path ?: return@forEach
		if (!linkPattern.containsMatchIn(path)) return@forEach

		val normalized = resolved.toString().substringBefore('#')
		if (seen.add(normalized)) {
			links += normalized
		}
	}

	return links
}

private data class PageData(val base: URI, val body: String)

private fun fetchPageWithValidation(pageUrl: String, timeoutSeconds: Long): PageData? {
	val pageUri = resolvePageUri(pageUrl, timeoutSeconds) ?: return null
	val response = try {
		HttpClient.newHttpClient().send(pageUri.second, HttpResponse.BodyHandlers.ofString())
	} catch (_: Exception) {
		null
	}
	return if (response != null && response.statusCode() in HTTP_OK_MIN..HTTP_OK_MAX) {
		PageData(pageUri.first, response.body())
	} else {
		null
	}
}

private fun resolvePageUri(pageUrl: String, timeoutSeconds: Long): Pair<URI, HttpRequest>? {
	val base = try {
		URI(pageUrl)
	} catch (_: URISyntaxException) {
		return null
	}

	val request = HttpRequest.newBuilder()
		.uri(base)
		.timeout(java.time.Duration.ofSeconds(timeoutSeconds))
		.GET()
		.build()

	return base to request
}

fun parseInt(value: String?): Int? = value?.trim()?.toIntOrNull()

fun clampIngredientForDatabase(ingredient: String, sourceUrl: String): String {
	if (ingredient.length <= MAX_DB_INGREDIENT_LENGTH) {
		return ingredient
	}
	println(
		"WARNING: ingredient exceeds $MAX_DB_INGREDIENT_LENGTH characters for $sourceUrl; truncating: " +
			ingredient.take(INGREDIENT_WARNING_PREVIEW_LENGTH) + "…"
	)
	return ingredient.take(MAX_DB_INGREDIENT_LENGTH)
}

fun parseStoredIngredientJson(ingredientEl: JsonElement): ProcessedScrapedIngredient? =
	when (ingredientEl) {
		is JsonPrimitive -> ingredientEl.contentOrNull?.trim()?.takeIf(String::isNotBlank)?.let {
			ProcessedScrapedIngredient(text = it)
		}

		is JsonObject -> {
			val text = ingredientEl["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
			if (text.isBlank()) {
				null
			} else {
				val requirement = ingredientEl["requirement"]?.jsonPrimitive?.contentOrNull
					?.trim()
					?.uppercase(Locale.ROOT)
					?.takeIf { it.isNotBlank() }
					?: "REQUIRED"
				val alternativeGroupKey = ingredientEl["alternativeGroupKey"]?.jsonPrimitive?.contentOrNull
					?.toIntOrNull()
				ProcessedScrapedIngredient(
					text = text,
					requirement = requirement,
					alternativeGroupKey = alternativeGroupKey,
				)
			}
		}

		else -> null
	}

fun parseRecipe(rawJson: String): RecipeData? {
	val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
	val title = root["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
	val instructionList = parseInstructionListFromRoot(root)
	val nutrients = parseNutrientsFromRoot(root)
	val links = parseLinksFromRoot(root)
	val instructionsText = root["instructions"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank {
		instructionList.joinToString("\n").trim()
	}
	val ingredientGroups = parseIngredientGroupsFromRoot(
		root = root,
		recipeTitle = title,
		recipeInstructions = instructionsText,
	)
	val jsonAppliances = root["appliances"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }
	val category = root["category"]?.jsonPrimitive?.contentOrNull
	val categoryColumns = mapCategoryToColumns(category)
	val dietaryPreferences = extractDietaryPreferencesFromRoot(
		root = root,
		title = title,
		category = category,
		ingredientGroups = ingredientGroups,
		categoryDietaryPreferences = categoryColumns.dietaryPreferences,
	)
	val appliances = if (!jsonAppliances.isNullOrEmpty()) {
		jsonAppliances
	} else {
		extractScrapedAppliances(
			instructionList = instructionList,
			instructions = instructionsText,
			title = title,
			description = root["description"]?.jsonPrimitive?.contentOrNull,
			cookingMethod = categoryColumns.cookingMethod,
		)
	}

	return if (title.isBlank() || ingredientGroups.isEmpty()) {
		null
	} else {
		RecipeData(
			title = title,
			ingredientGroups = ingredientGroups,
			instructionList = instructionList,
			instructions = instructionsText,
			totalTime = parseInt(root["total_time"]?.jsonPrimitive?.contentOrNull),
			prepTime = parseInt(root["prep_time"]?.jsonPrimitive?.contentOrNull),
			cookTime = parseInt(root["cook_time"]?.jsonPrimitive?.contentOrNull),
			yields = root["yields"]?.jsonPrimitive?.contentOrNull,
			image = root["image"]?.jsonPrimitive?.contentOrNull,
			nutrients = nutrients,
			language = root["language"]?.jsonPrimitive?.contentOrNull ?: "en",
			cuisine = root["cuisine"]?.jsonPrimitive?.contentOrNull,
			category = category,
			links = links,
			sourceUrl = root["source_url"]?.jsonPrimitive?.contentOrNull.orEmpty(),
			appliances = appliances,
			dietaryPreferences = dietaryPreferences,
		)
	}
}

private fun extractDietaryPreferencesFromRoot(
	root: JsonObject,
	title: String,
	category: String?,
	ingredientGroups: List<Pair<String?, List<ProcessedScrapedIngredient>>>,
	categoryDietaryPreferences: List<String>,
): List<String> {
	val explicitLabels = buildList {
		addAll(categoryDietaryPreferences)
		addAll(parseStringListFromRoot(root, "dietary_restrictions"))
		addAll(parseStringListFromRoot(root, "keywords"))
		addAll(parseStringListFromRoot(root, "dietary_preferences"))
	}
	val ingredientLines = ingredientGroups.flatMap { (_, items) -> items.map { it.text } }
	return extractScrapedDietaryPreferences(
		title = title,
		category = category,
		ingredients = ingredientLines,
		explicitLabels = explicitLabels,
	)
}

private fun parseStringListFromRoot(root: JsonObject, key: String): List<String> =
	when (val element = root[key]) {
		is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }.filter { it.isNotBlank() }
		is JsonPrimitive ->
			element.contentOrNull
				?.split(',', ';')
				?.map { it.trim() }
				?.filter { it.isNotBlank() }
				.orEmpty()
		else -> emptyList()
	}

private fun parseIngredientGroupsFromRoot(
	root: JsonObject,
	recipeTitle: String,
	recipeInstructions: String,
): List<Pair<String?, List<ProcessedScrapedIngredient>>> {
	val rawGroups = root["ingredient_groups"]?.jsonArray
		?.mapNotNull(::parseStoredIngredientGroupJson)
		.orEmpty()
	return processRecipeScrapedIngredientGroups(
		groups = rawGroups,
		context = RecipeHeadingContext(
			recipeTitle = recipeTitle,
			recipeInstructions = recipeInstructions,
		),
	).filter { (_, items) -> items.isNotEmpty() }
}

private fun parseStoredIngredientGroupJson(
	groupEl: JsonElement,
): Pair<String?, List<ProcessedScrapedIngredient>>? =
	when (groupEl) {
		is JsonObject -> parseIngredientGroupObject(groupEl)
		is JsonArray -> parseIngredientGroupArray(groupEl)
		else -> null
	}

private fun parseIngredientGroupObject(
	groupObject: JsonObject,
): Pair<String?, List<ProcessedScrapedIngredient>>? {
	val name = groupObject["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { null }
	val items = groupObject["ingredients"]?.jsonArray
		?.mapNotNull(::parseStoredIngredientJson)
		?: emptyList()
	return if (items.isEmpty()) null else (name to items)
}

private fun parseIngredientGroupArray(
	groupArray: JsonArray,
): Pair<String?, List<ProcessedScrapedIngredient>>? {
	val name = groupArray.getOrNull(0)?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { null }
	val items = groupArray.getOrNull(1)?.jsonArray
		?.mapNotNull(::parseStoredIngredientJson)
		?: emptyList()
	return if (items.isEmpty()) null else (name to items)
}

private fun parseInstructionListFromRoot(root: JsonObject): List<String> =
	root["instruction_list"]?.jsonArray
		?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
		?.filter { it.isNotBlank() }
		?: emptyList()

private fun parseNutrientsFromRoot(root: JsonObject): Map<String, String?> {
	val nutrientsObject = root["nutrients"]?.jsonObject ?: JsonObject(emptyMap())
	return normalizeScrapedNutrients(
		nutrientsObject.mapNotNull { (key, value) ->
			parseNutrientJsonValue(value)?.let { key to it }
		}.toMap(),
	)
}

private fun parseLinksFromRoot(root: JsonObject): Map<String, String?> {
	val linksObject = root["links"]?.jsonObject ?: JsonObject(emptyMap())
	return linksObject.mapValues { (_, value) -> value.jsonPrimitive.contentOrNull }
}
