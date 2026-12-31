package app.purecipes.feature.cooking.ui

const val VOICE_COMMAND_COOLDOWN_MILLIS = 1_200L

class VoiceCommandDebouncer(
	private val cooldownMillis: Long = VOICE_COMMAND_COOLDOWN_MILLIS,
) {

	private var lastAcceptedAtMillis: Long? = null

	fun shouldAccept(nowMillis: Long): Boolean {
		val lastAccepted = lastAcceptedAtMillis
		if (lastAccepted != null && nowMillis - lastAccepted < cooldownMillis) {
			return false
		}
		lastAcceptedAtMillis = nowMillis
		return true
	}

	fun reset() {
		lastAcceptedAtMillis = null
	}
}
