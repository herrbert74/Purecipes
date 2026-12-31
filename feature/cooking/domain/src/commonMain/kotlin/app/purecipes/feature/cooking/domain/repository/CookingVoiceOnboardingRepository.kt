package app.purecipes.feature.cooking.domain.repository

interface CookingVoiceOnboardingRepository {

	fun isCookingVoiceOnboardingCompleted(): Boolean

	suspend fun completeCookingVoiceOnboarding()
}
