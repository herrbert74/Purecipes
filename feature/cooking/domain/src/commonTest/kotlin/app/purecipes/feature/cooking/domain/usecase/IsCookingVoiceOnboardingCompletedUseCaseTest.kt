package app.purecipes.feature.cooking.domain.usecase

import app.purecipes.feature.cooking.domain.repository.CookingVoiceOnboardingRepository
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class IsCookingVoiceOnboardingCompletedUseCaseTest {

	@Test
	fun `returns whether cooking voice onboarding is completed`() {
		val repository = FakeCookingVoiceOnboardingRepository(completed = true)

		IsCookingVoiceOnboardingCompletedUseCase(repository)() shouldBe true
	}

	private class FakeCookingVoiceOnboardingRepository(
		private val completed: Boolean,
	) : CookingVoiceOnboardingRepository {

		override fun isCookingVoiceOnboardingCompleted(): Boolean = completed

		override suspend fun completeCookingVoiceOnboarding() = Unit
	}
}
