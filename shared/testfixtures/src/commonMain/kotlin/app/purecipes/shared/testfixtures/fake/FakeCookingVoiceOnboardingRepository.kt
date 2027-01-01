package app.purecipes.shared.testfixtures.fake

import app.purecipes.feature.cooking.domain.repository.CookingVoiceOnboardingRepository

class FakeCookingVoiceOnboardingRepository(
	completed: Boolean = false,
) : CookingVoiceOnboardingRepository {

	private var completed = completed

	var completeCookingVoiceOnboardingCallCount = 0
		private set

	override fun isCookingVoiceOnboardingCompleted(): Boolean = completed

	override suspend fun completeCookingVoiceOnboarding() {
		completed = true
		completeCookingVoiceOnboardingCallCount++
	}
}
