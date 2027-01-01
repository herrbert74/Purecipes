package app.purecipes.feature.cooking.data.datasource

import io.kotest.matchers.shouldBe
import kotlin.random.Random
import kotlin.test.Test

class CookingVoiceOnboardingLocalDataSourceTest {

	@Test
	fun `cooking voice onboarding is not completed by default`() {
		val dataSource = CookingVoiceOnboardingLocalDataSource(preferencesKey = uniqueKey())

		dataSource.isCookingVoiceOnboardingCompleted() shouldBe false
	}

	@Test
	fun `completion is visible to other datasource instances`() {
		val preferencesKey = uniqueKey()
		val firstDataSource = CookingVoiceOnboardingLocalDataSource(preferencesKey = preferencesKey)
		val secondDataSource = CookingVoiceOnboardingLocalDataSource(preferencesKey = preferencesKey)

		firstDataSource.setCookingVoiceOnboardingCompleted(completed = true)

		secondDataSource.isCookingVoiceOnboardingCompleted() shouldBe true
	}

	private fun uniqueKey(): String = "cooking.voiceOnboarding.completed.test.${Random.nextInt()}"
}
