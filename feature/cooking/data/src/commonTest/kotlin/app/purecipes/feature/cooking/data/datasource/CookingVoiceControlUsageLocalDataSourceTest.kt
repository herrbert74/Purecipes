package app.purecipes.feature.cooking.data.datasource

import io.kotest.matchers.shouldBe
import kotlin.random.Random
import kotlin.test.Test

class CookingVoiceControlUsageLocalDataSourceTest {

	@Test
	fun `cooking voice control is unused by default`() {
		val dataSource = CookingVoiceControlUsageLocalDataSource(preferencesKey = uniqueKey())

		dataSource.isCookingVoiceControlUsed() shouldBe false
	}

	@Test
	fun `usage is visible to other datasource instances`() {
		val preferencesKey = uniqueKey()
		val firstDataSource = CookingVoiceControlUsageLocalDataSource(preferencesKey = preferencesKey)
		val secondDataSource = CookingVoiceControlUsageLocalDataSource(preferencesKey = preferencesKey)

		firstDataSource.setCookingVoiceControlUsed(used = true)

		secondDataSource.isCookingVoiceControlUsed() shouldBe true
	}

	private fun uniqueKey(): String = "cooking.voiceControl.used.test.${Random.nextInt()}"
}
