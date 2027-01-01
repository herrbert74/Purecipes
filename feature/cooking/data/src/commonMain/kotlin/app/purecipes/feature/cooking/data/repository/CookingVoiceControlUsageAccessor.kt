package app.purecipes.feature.cooking.data.repository

import app.purecipes.feature.cooking.data.datasource.CookingVoiceControlUsageDataSource
import app.purecipes.feature.cooking.domain.repository.CookingVoiceControlUsageRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(AppScope::class)
internal class CookingVoiceControlUsageAccessor(
	private val localDataSource: CookingVoiceControlUsageDataSource.Local,
) : CookingVoiceControlUsageRepository {

	override fun isCookingVoiceControlUsed(): Boolean =
		localDataSource.isCookingVoiceControlUsed()

	override suspend fun markCookingVoiceControlUsed() {
		localDataSource.setCookingVoiceControlUsed(used = true)
	}
}
