package app.purecipes.backend.ai.recipe

private const val NGRAM_SIZE = 6
private const val PERCENT_SCALE = 100
private const val LOW_OVERLAP_MAX_PERCENT = 10
private const val HIGH_OVERLAP_MIN_PERCENT = 25

data class StepSimilarityScore(
	val ngramOverlapPercent: Int,
	val tokenOverlapPercent: Int,
	val rawStepCount: Int,
	val generatedStepCount: Int,
) {

	val level: SimilarityLevel
		get() = when {
			ngramOverlapPercent >= HIGH_OVERLAP_MIN_PERCENT -> SimilarityLevel.HIGH
			ngramOverlapPercent >= LOW_OVERLAP_MAX_PERCENT -> SimilarityLevel.MODERATE
			else -> SimilarityLevel.LOW
		}
}

enum class SimilarityLevel {
	LOW,
	MODERATE,
	HIGH,
}

object RecipeTextSimilarity {

	fun compareSteps(
		rawInstructions: String?,
		rawSteps: List<String>,
		generatedSteps: List<String>,
	): StepSimilarityScore? {
		val cleanedGenerated = generatedSteps.map(String::trim).filter(String::isNotBlank)
		val cleanedRaw = rawSteps.map(String::trim).filter(String::isNotBlank)
		val rawSource = if (cleanedRaw.isNotEmpty()) {
			cleanedRaw.joinToString(" ")
		} else {
			rawInstructions.orEmpty()
		}
		val normalizedRaw = normalizeText(rawSource)
		return if (cleanedGenerated.isEmpty() || normalizedRaw.isBlank()) {
			null
		} else {
			computeScore(
				normalizedRaw = normalizedRaw,
				normalizedGenerated = normalizeText(cleanedGenerated.joinToString(" ")),
				rawStepCount = if (cleanedRaw.isNotEmpty()) cleanedRaw.size else 1,
				generatedStepCount = cleanedGenerated.size,
			)
		}
	}

	private fun computeScore(
		normalizedRaw: String,
		normalizedGenerated: String,
		rawStepCount: Int,
		generatedStepCount: Int,
	): StepSimilarityScore {
		val rawTokens = tokenize(normalizedRaw)
		val generatedTokens = tokenize(normalizedGenerated)
		val rawNgrams = buildNgrams(rawTokens)
		val generatedNgrams = buildNgrams(generatedTokens)
		val ngramPercent = if (generatedNgrams.isEmpty()) {
			0
		} else {
			(generatedNgrams.count { it in rawNgrams } * PERCENT_SCALE) / generatedNgrams.size
		}
		val rawTokenSet = rawTokens.toSet()
		val generatedTokenSet = generatedTokens.toSet()
		val unionSize = (rawTokenSet + generatedTokenSet).size
		val tokenPercent = if (unionSize == 0) {
			0
		} else {
			((rawTokenSet intersect generatedTokenSet).size * PERCENT_SCALE) / unionSize
		}
		return StepSimilarityScore(
			ngramOverlapPercent = ngramPercent,
			tokenOverlapPercent = tokenPercent,
			rawStepCount = rawStepCount,
			generatedStepCount = generatedStepCount,
		)
	}

	private fun buildNgrams(tokens: List<String>): Set<String> {
		if (tokens.size < NGRAM_SIZE) return emptySet()
		return (0..tokens.size - NGRAM_SIZE)
			.map { index -> tokens.subList(index, index + NGRAM_SIZE).joinToString(" ") }
			.toSet()
	}

	private fun normalizeText(input: String): String =
		input.lowercase()
			.replace(Regex("""[^a-z0-9°\s]"""), " ")
			.replace(Regex("""\s+"""), " ")
			.trim()

	private fun tokenize(normalized: String): List<String> =
		normalized.split(' ').filter(String::isNotBlank)
}
