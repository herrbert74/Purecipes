package app.purecipes.feature.cooking.domain.repository

interface CookingVoiceControlUsageRepository {

	fun isCookingVoiceControlUsed(): Boolean

	suspend fun markCookingVoiceControlUsed()
}
