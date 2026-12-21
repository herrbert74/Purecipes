package app.purecipes.feature.home.data.datasource

import app.purecipes.base.kotlin.result.Outcome
import app.purecipes.shared.data.network.PurecipesApi
import app.purecipes.shared.data.util.runCatchingApi
import app.purecipes.shared.domain.model.HomeFeed
import app.purecipes.shared.domain.model.HomeShelfId
import app.purecipes.shared.domain.model.SearchResultsPage
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

@Inject
@ContributesBinding(AppScope::class)
internal class HomeFeedRemoteDataSource(
	private val api: PurecipesApi,
) : HomeFeedDataSource.Remote {

	override suspend fun getHomeFeed(): Outcome<HomeFeed> = runCatchingApi {
		api.getHome(localHour = localHour())
	}

	override suspend fun getShelfPage(
		shelfId: HomeShelfId,
		pageNumber: Int,
		pageSize: Int,
		habitCuisine: String?,
	): Outcome<SearchResultsPage> = runCatchingApi {
		api.getHomeShelfPage(
			shelfId = shelfId.name,
			localHour = localHour(),
			pageNumber = pageNumber,
			pageSize = pageSize,
			habitCuisine = habitCuisine,
		)
	}

	override suspend fun getCollectionPage(
		slug: String,
		pageNumber: Int,
		pageSize: Int,
	): Outcome<SearchResultsPage> = runCatchingApi {
		api.getHomeCollectionPage(
			slug = slug,
			pageNumber = pageNumber,
			pageSize = pageSize,
		)
	}

	private fun localHour(): Int =
		Clock.System.now().toLocalDateTime(TimeZoneContext.System.currentTimeZone()).hour
}
