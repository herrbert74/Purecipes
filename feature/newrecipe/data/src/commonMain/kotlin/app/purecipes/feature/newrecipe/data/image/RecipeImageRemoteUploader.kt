package app.purecipes.feature.newrecipe.data.image

import app.purecipes.base.kotlin.result.Outcome
import app.purecipes.shared.data.config.PurecipesConfig
import app.purecipes.shared.data.network.backendBaseUrl
import app.purecipes.shared.data.util.runCatchingApi
import app.purecipes.shared.domain.model.RecipeImageUploadResponse
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders

@Inject
@ContributesBinding(AppScope::class)
internal class RecipeImageRemoteUploader(
	private val httpClient: HttpClient,
	purecipesConfig: PurecipesConfig,
) : RecipeImageUploader {

	private val uploadEndpoint = backendBaseUrl(
		purecipesConfig.buildType(),
		purecipesConfig.debugBackendHostOverride(),
	).trimEnd('/') + "/recipe-images"

	override suspend fun upload(image: RecipeImageUpload): Outcome<String> {
		return runCatchingApi {
			httpClient.post(uploadEndpoint) {
				setBody(
					MultiPartFormDataContent(
						formData {
							append(
								"image",
								image.bytes,
								Headers.build {
									append(HttpHeaders.ContentDisposition, "filename=${image.fileName}")
									append(HttpHeaders.ContentType, image.contentType)
								},
							)
						},
					),
				)
			}.body<RecipeImageUploadResponse>().imageUrl
		}
	}
}
