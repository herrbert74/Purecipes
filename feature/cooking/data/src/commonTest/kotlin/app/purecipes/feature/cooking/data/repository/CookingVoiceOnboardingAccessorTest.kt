package app.purecipes.feature.cooking.data.repository

import app.purecipes.feature.cooking.data.datasource.CookingVoiceOnboardingDataSource
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class CookingVoiceOnboardingAccessorTest {

	@Test
	fun `completing cooking voice onboarding delegates to the local datasource`() = runTest {
		val accessor = CookingVoiceOnboardingAccessor(InMemoryCookingVoiceOnboardingLocalDataSource())

		accessor.isCookingVoiceOnboardingCompleted() shouldBe false

		accessor.completeCookingVoiceOnboarding()

		accessor.isCookingVoiceOnboardingCompleted() shouldBe true
	}

	private class InMemoryCookingVoiceOnboardingLocalDataSource(
		private var completed: Boolean = false,
	) : CookingVoiceOnboardingDataSource.Local {

		override fun isCookingVoiceOnboardingCompleted(): Boolean = completed

		override fun setCookingVoiceOnboardingCompleted(completed: Boolean) {
			this.completed = completed
		}
	}
}
