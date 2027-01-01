package app.purecipes.feature.cooking.domain.usecase

import app.purecipes.feature.cooking.domain.repository.CookingVoiceControlUsageRepository
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class IsCookingVoiceControlUsedUseCaseTest {

	@Test
	fun `returns whether cooking voice control has been used`() {
		val repository = FakeCookingVoiceControlUsageRepository(used = true)

		IsCookingVoiceControlUsedUseCase(repository)() shouldBe true
	}

	private class FakeCookingVoiceControlUsageRepository(
		private val used: Boolean,
	) : CookingVoiceControlUsageRepository {

		override fun isCookingVoiceControlUsed(): Boolean = used

		override suspend fun markCookingVoiceControlUsed() = Unit
	}
}
