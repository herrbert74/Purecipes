package app.purecipes.feature.cooking.data.repository

import app.purecipes.feature.cooking.data.datasource.CookingVoiceOnboardingDataSource
import app.purecipes.feature.cooking.domain.repository.CookingVoiceOnboardingRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(AppScope::class)
internal class CookingVoiceOnboardingAccessor(
	private val localDataSource: CookingVoiceOnboardingDataSource.Local,
) : CookingVoiceOnboardingRepository {

	override fun isCookingVoiceOnboardingCompleted(): Boolean =
		localDataSource.isCookingVoiceOnboardingCompleted()

	override suspend fun completeCookingVoiceOnboarding() {
		localDataSource.setCookingVoiceOnboardingCompleted(completed = true)
	}
}
