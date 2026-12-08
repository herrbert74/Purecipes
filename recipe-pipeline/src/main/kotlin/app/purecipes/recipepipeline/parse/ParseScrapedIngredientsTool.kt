package app.purecipes.recipepipeline.parse

import app.purecipes.backend.feature.nutrition.CachedParsedIngredientLine
import app.purecipes.backend.feature.nutrition.NutritionNameNormalizer
import app.purecipes.backend.feature.nutrition.ParsedIngredientLinesLoader
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.readText

internal data class ParseScrapedIngredientsSummary(
	val scannedFiles: Int,
	val totalUniqueRawLines: Int,
	val skippedCachedLines: Int,
	val newlyParsedLines: Int,
	val skippedEmptyNameLines: Int,
	val outputPath: Path,
)

internal class ParseScrapedIngredientsTool(
	private val pythonRunner: (List<String>) -> String = ::runDefaultPythonParser,
) {

	private val json = Json { ignoreUnknownKeys = true }

	fun parseFromJsonDirectory(
		jsonDir: Path,
		outputPath: Path,
		minRecipeId: Int? = null,
		maxRecipeId: Int? = null,
		force: Boolean = false,
		dryRun: Boolean = false,
	): ParseScrapedIngredientsSummary {
		val existing = ParsedIngredientLinesLoader.loadParsedLines(outputPath).toMutableMap()
		val (scannedFiles, rawLines) = collectRawLinesFromJsonDir(jsonDir, minRecipeId, maxRecipeId)
		val toParse = if (force) {
			rawLines.toList()
		} else {
			rawLines.filterNot(existing::containsKey)
		}
		var newlyParsed = 0
		var skippedEmpty = 0
		if (toParse.isNotEmpty()) {
			val rawJsonOutput = pythonRunner(toParse)
			val mapped = mapBatchJsonOutput(rawJsonOutput)
			toParse.forEach { rawLine ->
				val parsedEntries = mapped[rawLine].orEmpty()
				if (parsedEntries.isEmpty()) {
					skippedEmpty++
				} else {
					existing[rawLine] = parsedEntries
					newlyParsed++
				}
			}
		}
		if (!dryRun && newlyParsed > 0) {
			ParsedIngredientLinesLoader.writeParsedLines(outputPath, existing)
		}
		return ParseScrapedIngredientsSummary(
			scannedFiles = scannedFiles,
			totalUniqueRawLines = rawLines.size,
			skippedCachedLines = rawLines.size - toParse.size,
			newlyParsedLines = newlyParsed,
			skippedEmptyNameLines = skippedEmpty,
			outputPath = outputPath,
		)
	}

	internal fun mapBatchJsonOutput(rawJson: String): Map<String, List<CachedParsedIngredientLine>> {
		val root = json.parseToJsonElement(rawJson).jsonObject
		val parserName = root["parser"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "ingredient-parser-nlp" }
		val version = root["version"]?.jsonPrimitive?.contentOrNull.orEmpty()
		val parserVersion = if (version.isNotBlank()) "$parserName:$version" else parserName
		val results = root["results"]?.jsonArray ?: JsonArray(emptyList())
		val mapped = linkedMapOf<String, List<CachedParsedIngredientLine>>()
		results.forEach { element ->
			val itemObj = element.jsonObject
			val sentence = itemObj["sentence"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
			if (sentence.isNotEmpty()) {
				val entries = mapSingleResult(sentence, itemObj, parserVersion)
				if (entries.isNotEmpty()) {
					mapped[sentence] = entries
				}
			}
		}
		return mapped
	}

	private fun mapSingleResult(
		sentence: String,
		itemObj: JsonObject,
		parserVersion: String,
	): List<CachedParsedIngredientLine> {
		val rawNames = itemObj["names"]?.jsonArray.orEmpty().mapNotNull { el ->
			val obj = el.jsonObject
			val text = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
			val confidence = obj["confidence"]?.jsonPrimitive?.doubleOrNull ?: 0.0
			text.takeIf(String::isNotBlank)?.let { it to confidence }
		}
		if (rawNames.isEmpty()) {
			return emptyList()
		}
		val primaryName = rawNames.first()
		val keptNames = buildList {
			add(primaryName)
			rawNames.drop(1)
				.filter { (_, conf) -> conf >= SECONDARY_NAME_MIN_CONFIDENCE }
				.forEach(::add)
		}
		val (quantity, unit) = extractPrimaryAmount(itemObj["amounts"]?.jsonArray.orEmpty())
		val purpose = (itemObj["purpose"] as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
		val comment = (itemObj["comment"] as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
		val isOptional = isOptionalFromMetadata(purpose, comment)
		val isAlternative = keptNames.size > 1 && containsOrConnector(sentence)
		val requirement = when {
			isOptional -> "OPTIONAL"
			isAlternative -> "ALTERNATIVE"
			else -> "REQUIRED"
		}
		val alternativeGroupKey = if (isAlternative) 1 else null
		return keptNames.mapIndexed { index, (nameText, confidence) ->
			val lookupName = NutritionNameNormalizer.forLookup(nameText)
			val displayText = if (keptNames.size == 1) sentence else nameText
			CachedParsedIngredientLine(
				rawText = sentence,
				itemIndex = index,
				kind = "ingredient",
				displayText = displayText,
				quantity = quantity,
				unit = unit,
				lookupName = lookupName,
				requirement = requirement,
				alternativeGroupKey = alternativeGroupKey,
				confidence = String.format(Locale.ROOT, "%.4f", confidence),
				parserVersion = parserVersion,
			)
		}.filter { it.lookupName.isNotBlank() }
	}

	private fun collectRawLinesFromJsonDir(
		jsonDir: Path,
		minRecipeId: Int?,
		maxRecipeId: Int?,
	): Pair<Int, Set<String>> {
		val uniqueLines = linkedSetOf<String>()
		var fileCount = 0
		Files.walk(jsonDir).use { stream ->
			stream
				.filter { it.isRegularFile() && it.extension == "json" }
				.sorted()
				.forEach { file ->
					val recipeId = file.name.substringBefore('-').toIntOrNull()
					val inMin = minRecipeId == null || (recipeId != null && recipeId >= minRecipeId)
					val inMax = maxRecipeId == null || (recipeId != null && recipeId <= maxRecipeId)
					if (inMin && inMax) {
						fileCount++
						extractRawLinesFromRecipeJson(file, uniqueLines)
					}
				}
		}
		return fileCount to uniqueLines
	}

	private fun extractRawLinesFromRecipeJson(file: Path, out: MutableSet<String>) {
		val root = json.parseToJsonElement(file.readText()).jsonObject
		val groups = (root["ingredientGroups"] ?: root["ingredient_groups"])?.jsonArray
		if (groups != null && groups.isNotEmpty()) {
			groups.forEach { groupEl ->
				groupEl.jsonObject["ingredients"]?.jsonArray?.forEach { itemEl ->
					val text = when (itemEl) {
						is JsonObject -> itemEl["text"]?.jsonPrimitive?.contentOrNull
						is JsonPrimitive -> itemEl.contentOrNull
						else -> null
					}?.trim().orEmpty()
					if (text.isNotEmpty()) {
						out.add(text)
					}
				}
			}
		} else {
			root["ingredients"]?.jsonArray?.forEach { itemEl ->
				val text = itemEl.jsonPrimitive.contentOrNull?.trim().orEmpty()
				if (text.isNotEmpty()) {
					out.add(text)
				}
			}
		}
	}

	private data class ParsedAmountCandidate(
		val quantity: BigDecimal,
		val unit: String,
		val singular: Boolean,
		val approximate: Boolean,
	)

	private fun extractPrimaryAmount(amounts: List<kotlinx.serialization.json.JsonElement>): Pair<String, String> {
		val flattened = amounts.flatMap(::flattenAmount)
		if (flattened.isEmpty()) {
			return "" to ""
		}
		val nonSingularPreferred = flattened.firstOrNull {
			!it.singular && !it.approximate && it.unit in PREFERRED_MEASURE_UNITS
		} ?: flattened.firstOrNull {
			!it.singular && it.unit in PREFERRED_MEASURE_UNITS
		}
		val resolved = if (nonSingularPreferred != null) {
			nonSingularPreferred.quantity to nonSingularPreferred.unit
		} else {
			resolveSingularOrFallbackAmount(flattened)
		}
		val resolvedUnit = resolved.second.ifBlank { "piece" }
		return resolved.first.stripTrailingZeros().toPlainString() to resolvedUnit
	}

	private fun resolveSingularOrFallbackAmount(flattened: List<ParsedAmountCandidate>): Pair<BigDecimal, String> {
		val singularIndex = flattened.indexOfFirst { it.singular && it.unit in PREFERRED_MEASURE_UNITS }
		if (singularIndex >= 0) {
			val singular = flattened[singularIndex]
			val multiplier = flattened
				.take(singularIndex)
				.lastOrNull { !it.singular && it.unit !in PREFERRED_MEASURE_UNITS }
			val totalQuantity = if (multiplier != null) {
				multiplier.quantity.multiply(singular.quantity).setScale(QUANTITY_SCALE, RoundingMode.HALF_UP)
			} else {
				singular.quantity
			}
			return totalQuantity to singular.unit
		}
		val fallback = flattened.firstOrNull { !it.singular && it.unit.isNotBlank() }
			?: flattened.firstOrNull { it.unit.isNotBlank() }
			?: flattened.first()
		return fallback.quantity to fallback.unit
	}

	private fun flattenAmount(element: kotlinx.serialization.json.JsonElement): List<ParsedAmountCandidate> {
		val obj = element.jsonObject
		val isComposite = obj["composite"]?.jsonPrimitive?.contentOrNull == "true"
		return if (isComposite) {
			obj["amounts"]?.jsonArray.orEmpty().flatMap(::flattenAmount)
		} else {
			val rawQty = obj["quantity"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
			val parsedQty = parseQuantityDecimal(rawQty)
			if (parsedQty == null) {
				emptyList()
			} else {
				listOf(
					ParsedAmountCandidate(
						quantity = parsedQty,
						unit = normalizeNlpUnit(obj["unit"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()),
						singular = obj["singular"]?.jsonPrimitive?.contentOrNull == "true",
						approximate = obj["approximate"]?.jsonPrimitive?.contentOrNull == "true",
					),
				)
			}
		}
	}

	private fun parseQuantityDecimal(raw: String): BigDecimal? {
		val direct = raw.toBigDecimalOrNull()
		val slashIndex = raw.indexOf('/')
		val fraction = if (direct == null && slashIndex > 0) {
			val numerator = raw.substring(0, slashIndex).trim().toBigDecimalOrNull()
			val denominator = raw.substring(slashIndex + 1).trim().toBigDecimalOrNull()
			if (numerator != null && denominator != null && denominator.compareTo(BigDecimal.ZERO) != 0) {
				numerator.divide(denominator, QUANTITY_SCALE, RoundingMode.HALF_UP)
			} else {
				null
			}
		} else {
			null
		}
		return direct ?: fraction
	}

	private fun normalizeNlpUnit(rawUnit: String): String {
		val lower = rawUnit.lowercase(Locale.ROOT).trim().trimEnd('.')
		return UNIT_MAP[lower] ?: lower
	}

	private fun isOptionalFromMetadata(purpose: String, comment: String): Boolean {
		val combined = "$purpose $comment".lowercase(Locale.ROOT)
		return OPTIONAL_MARKERS.any(combined::contains)
	}

	private fun containsOrConnector(sentence: String): Boolean =
		sentence.contains(" or ", ignoreCase = true) || sentence.contains(" and/or ", ignoreCase = true)

	companion object {

		private const val SECONDARY_NAME_MIN_CONFIDENCE = 0.70
		private const val QUANTITY_SCALE = 4

		private val OPTIONAL_MARKERS = listOf(
			"optional",
			"to serve",
			"for serving",
			"to garnish",
			"for garnish",
			"to decorate",
			"for dusting",
			"for sifting",
			"to prevent sticking",
		)

		private val PREFERRED_MEASURE_UNITS = setOf(
			"g",
			"kg",
			"oz",
			"lb",
			"ml",
			"l",
			"tsp",
			"tbsp",
			"cup",
			"fl oz",
			"pint",
			"quart",
		)

		private val UNIT_MAP = mapOf(
			"gram" to "g",
			"grams" to "g",
			"g" to "g",
			"kilogram" to "kg",
			"kilograms" to "kg",
			"kg" to "kg",
			"milliliter" to "ml",
			"milliliters" to "ml",
			"millilitre" to "ml",
			"millilitres" to "ml",
			"ml" to "ml",
			"liter" to "l",
			"liters" to "l",
			"litre" to "l",
			"litres" to "l",
			"l" to "l",
			"teaspoon" to "tsp",
			"teaspoons" to "tsp",
			"tsp" to "tsp",
			"tsps" to "tsp",
			"tablespoon" to "tbsp",
			"tablespoons" to "tbsp",
			"tbsp" to "tbsp",
			"tbsps" to "tbsp",
			"cup" to "cup",
			"cups" to "cup",
			"ounce" to "oz",
			"ounces" to "oz",
			"oz" to "oz",
			"pound" to "lb",
			"pounds" to "lb",
			"lb" to "lb",
			"lbs" to "lb",
			"clove" to "clove",
			"cloves" to "clove",
			"sprig" to "sprig",
			"sprigs" to "sprig",
			"pinch" to "pinch",
			"pinches" to "pinch",
			"bunch" to "bunch",
			"bunches" to "bunch",
			"slice" to "slice",
			"slices" to "slice",
			"can" to "can",
			"cans" to "can",
			"tin" to "tin",
			"tins" to "tin",
			"stalk" to "stalk",
			"stalks" to "stalk",
			"head" to "head",
			"heads" to "head",
		)

		private fun resolveScriptPath(): Path {
			val candidates = listOf(
				Path.of("recipe-pipeline/python/parse_ingredients.py"),
				Path.of("../recipe-pipeline/python/parse_ingredients.py"),
			)
			return candidates.firstOrNull { Files.isRegularFile(it) }
				?: error("Cannot find recipe-pipeline/python/parse_ingredients.py")
		}

		fun runDefaultPythonParser(sentences: List<String>): String {
			val scriptPath = resolveScriptPath()
			val payload = buildJsonObject {
				put(
					"sentences",
					buildJsonArray {
						sentences.forEach { add(JsonPrimitive(it)) }
					},
				)
				put("separate_names", JsonPrimitive(true))
				put("foundation_foods", JsonPrimitive(false))
			}.toString()
			val process = ProcessBuilder("python3", scriptPath.toAbsolutePath().toString())
				.redirectErrorStream(false)
				.start()
			process.outputStream.bufferedWriter().use { writer ->
				writer.write(payload)
			}
			val stdout = process.inputStream.bufferedReader().readText()
			val stderr = process.errorStream.bufferedReader().readText()
			val exitCode = process.waitFor()
			if (exitCode != 0) {
				error("parse_ingredients.py failed (exit=$exitCode): $stderr")
			}
			return stdout
		}
	}
}
