package app.purecipes.backend.feature.nutrition

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.isRegularFile
import kotlin.io.path.readLines
import kotlin.io.path.writeText

internal data class CachedParsedIngredientLine(
	val rawText: String,
	val itemIndex: Int = 0,
	val kind: String = "ingredient",
	val displayText: String = rawText,
	val quantity: String = "",
	val unit: String = "",
	val lookupName: String = "",
	val requirement: String = "REQUIRED",
	val alternativeGroupKey: Int? = null,
	val confidence: String = "",
	val parserVersion: String = "",
)

internal object ParsedIngredientLinesLoader {

	const val PARSED_LINES_FILE_NAME = "parsed-lines.tsv"

	val PARSED_LINES_HEADER: String = listOf(
		"raw_text",
		"item_index",
		"kind",
		"display_text",
		"quantity",
		"unit",
		"lookup_name",
		"requirement",
		"alternative_group_key",
		"confidence",
		"parser_version",
	).joinToString("\t")

	private val defaultCandidatePaths = listOf(
		Path.of("backend/data/ingredients/$PARSED_LINES_FILE_NAME"),
		Path.of("data/ingredients/$PARSED_LINES_FILE_NAME"),
	)

	private const val COL_RAW_TEXT = 0
	private const val COL_ITEM_INDEX = 1
	private const val COL_KIND = 2
	private const val COL_DISPLAY_TEXT = 3
	private const val COL_QUANTITY = 4
	private const val COL_UNIT = 5
	private const val COL_LOOKUP_NAME = 6
	private const val COL_REQUIREMENT = 7
	private const val COL_ALTERNATIVE_GROUP_KEY = 8
	private const val COL_CONFIDENCE = 9
	private const val COL_PARSER_VERSION = 10

	fun resolveDefaultParsedLinesPath(): Path? =
		defaultCandidatePaths.firstOrNull { path -> path.exists() && path.isRegularFile() }

	fun loadDefaultParsedLines(): Map<String, List<CachedParsedIngredientLine>> =
		resolveDefaultParsedLinesPath()?.let(::loadParsedLines).orEmpty()

	fun ensureFileExists(outputDir: Path): Path {
		Files.createDirectories(outputDir)
		val file = outputDir.resolve(PARSED_LINES_FILE_NAME)
		if (!file.exists()) {
			file.writeText("$PARSED_LINES_HEADER\n")
		}
		return file
	}

	fun loadParsedLines(path: Path): Map<String, List<CachedParsedIngredientLine>> {
		if (!path.exists() || !path.isRegularFile()) {
			return emptyMap()
		}
		val grouped = linkedMapOf<String, MutableList<CachedParsedIngredientLine>>()
		path.readLines()
			.drop(1)
			.filter(String::isNotBlank)
			.forEach { line ->
				val cols = line.split('\t')
				val rawText = cols.getOrNull(COL_RAW_TEXT)?.trim().orEmpty()
				if (rawText.isNotEmpty()) {
					val entry = CachedParsedIngredientLine(
						rawText = rawText,
						itemIndex = cols.getOrNull(COL_ITEM_INDEX)?.trim()?.toIntOrNull() ?: 0,
						kind = cols.getOrNull(COL_KIND)?.trim()?.lowercase().orEmpty().ifBlank { "ingredient" },
						displayText = cols.getOrNull(COL_DISPLAY_TEXT)?.trim().orEmpty().ifBlank { rawText },
						quantity = cols.getOrNull(COL_QUANTITY)?.trim().orEmpty(),
						unit = cols.getOrNull(COL_UNIT)?.trim().orEmpty(),
						lookupName = cols.getOrNull(COL_LOOKUP_NAME)?.trim().orEmpty(),
						requirement = cols.getOrNull(COL_REQUIREMENT)?.trim().orEmpty().ifBlank { "REQUIRED" },
						alternativeGroupKey = cols.getOrNull(COL_ALTERNATIVE_GROUP_KEY)?.trim()?.toIntOrNull(),
						confidence = cols.getOrNull(COL_CONFIDENCE)?.trim().orEmpty(),
						parserVersion = cols.getOrNull(COL_PARSER_VERSION)?.trim().orEmpty(),
					)
					grouped.getOrPut(rawText) { mutableListOf() }.add(entry)
				}
			}
		return grouped.mapValues { (_, items) -> items.sortedBy(CachedParsedIngredientLine::itemIndex) }
	}

	fun writeParsedLines(path: Path, entries: Map<String, List<CachedParsedIngredientLine>>) {
		path.parent?.let(Files::createDirectories)
		val sortedRows = entries.entries
			.sortedBy { it.key }
			.flatMap { (_, items) -> items.sortedBy(CachedParsedIngredientLine::itemIndex) }
			.map(::formatRow)
		val content = buildString {
			append(PARSED_LINES_HEADER)
			append('\n')
			sortedRows.forEach { row ->
				append(row)
				append('\n')
			}
		}
		path.writeText(content)
	}

	fun resolveSingleLine(
		rawText: String,
		parsedLines: Map<String, List<CachedParsedIngredientLine>>,
	): CachedParsedIngredientLine? {
		val items = parsedLines[rawText.trim()] ?: return null
		return items.singleOrNull()
	}

	private fun sanitizeField(value: String): String =
		value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').replace('"', '″').trim()

	private fun formatRow(entry: CachedParsedIngredientLine): String =
		listOf(
			sanitizeField(entry.rawText),
			entry.itemIndex.toString(),
			sanitizeField(entry.kind),
			sanitizeField(entry.displayText),
			sanitizeField(entry.quantity),
			sanitizeField(entry.unit),
			sanitizeField(entry.lookupName),
			sanitizeField(entry.requirement),
			entry.alternativeGroupKey?.toString().orEmpty(),
			sanitizeField(entry.confidence),
			sanitizeField(entry.parserVersion),
		).joinToString("\t")
}
