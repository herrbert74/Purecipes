package app.purecipes.feature.cooking.ui

private val NEXT_PHRASES = listOf(
	"next step",
	"forward",
	"next",
)

private val PREVIOUS_PHRASES = listOf(
	"previous step",
	"go back",
	"previous",
	"back",
)

private val NON_ALPHANUMERIC = Regex("[^a-z0-9]+")

class VoiceCommandPhraseMatcher {

	fun match(transcript: String): VoiceCommand? {
		val normalized = normalize(transcript)
		if (normalized.isEmpty()) {
			return null
		}
		return when {
			normalized in NEXT_PHRASES -> VoiceCommand.NEXT
			normalized in PREVIOUS_PHRASES -> VoiceCommand.PREVIOUS
			else -> null
		}
	}

	private fun normalize(transcript: String): String =
		transcript
			.lowercase()
			.replace(NON_ALPHANUMERIC, " ")
			.trim()
			.replace(Regex("\\s+"), " ")
}
