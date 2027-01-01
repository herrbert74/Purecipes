package app.purecipes.shared.testfixtures.fake

import app.purecipes.feature.cooking.domain.repository.CookingVoiceControlUsageRepository

class FakeCookingVoiceControlUsageRepository(
	used: Boolean = false,
) : CookingVoiceControlUsageRepository {

	private var used = used

	var markCookingVoiceControlUsedCallCount = 0
		private set

	override fun isCookingVoiceControlUsed(): Boolean = used

	override suspend fun markCookingVoiceControlUsed() {
		used = true
		markCookingVoiceControlUsedCallCount++
	}
}
