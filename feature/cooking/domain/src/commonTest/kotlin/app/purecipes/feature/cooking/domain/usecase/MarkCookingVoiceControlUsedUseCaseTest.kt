package app.purecipes.feature.cooking.domain.usecase

import app.purecipes.feature.cooking.domain.repository.CookingVoiceControlUsageRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class MarkCookingVoiceControlUsedUseCaseTest {

	@Test
	fun `marking cooking voice control used delegates to the repository`() = runTest {
		val repository = FakeCookingVoiceControlUsageRepository()

		MarkCookingVoiceControlUsedUseCase(repository)()

		repository.used shouldBe true
	}

	private class FakeCookingVoiceControlUsageRepository : CookingVoiceControlUsageRepository {

		var used = false
			private set

		override fun isCookingVoiceControlUsed(): Boolean = used

		override suspend fun markCookingVoiceControlUsed() {
			used = true
		}
	}
}
