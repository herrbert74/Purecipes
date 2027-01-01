package app.purecipes.feature.cooking.domain.usecase

import app.purecipes.feature.cooking.domain.repository.CookingVoiceOnboardingRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class CompleteCookingVoiceOnboardingUseCaseTest {

	@Test
	fun `completing cooking voice onboarding delegates to the repository`() = runTest {
		val repository = FakeCookingVoiceOnboardingRepository()

		CompleteCookingVoiceOnboardingUseCase(repository)()

		repository.completed shouldBe true
	}

	private class FakeCookingVoiceOnboardingRepository : CookingVoiceOnboardingRepository {

		var completed = false
			private set

		override fun isCookingVoiceOnboardingCompleted(): Boolean = completed

		override suspend fun completeCookingVoiceOnboarding() {
			completed = true
		}
	}
}
