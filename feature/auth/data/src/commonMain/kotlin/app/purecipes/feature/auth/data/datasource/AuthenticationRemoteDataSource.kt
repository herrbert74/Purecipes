package app.purecipes.feature.auth.data.datasource

import app.purecipes.base.kotlin.result.Outcome
import app.purecipes.shared.data.network.PurecipesApi
import app.purecipes.shared.data.util.runCatchingApi
import app.purecipes.shared.domain.model.AppleSignInRequest
import app.purecipes.shared.domain.model.AuthenticatedSession
import app.purecipes.shared.domain.model.EmailSignInRequest
import app.purecipes.shared.domain.model.FacebookSignInRequest
import app.purecipes.shared.domain.model.GoogleSignInRequest
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(AppScope::class)
internal class AuthenticationRemoteDataSource(
	private val api: PurecipesApi,
) : AuthenticationDataSource.Remote {

	override suspend fun signInWithApple(idToken: String): Outcome<AuthenticatedSession> = runCatchingApi {
		api.signInWithApple(AppleSignInRequest(idToken = idToken.trim()))
	}

	override suspend fun signInWithGoogle(idToken: String): Outcome<AuthenticatedSession> = runCatchingApi {
		api.signInWithGoogle(GoogleSignInRequest(idToken = idToken.trim()))
	}

	override suspend fun signInWithFacebook(idToken: String): Outcome<AuthenticatedSession> = runCatchingApi {
		api.signInWithFacebook(FacebookSignInRequest(idToken = idToken.trim()))
	}

	override suspend fun signInWithEmailToken(idToken: String): Outcome<AuthenticatedSession> = runCatchingApi {
		api.signInWithEmail(EmailSignInRequest(idToken = idToken.trim()))
	}

	override suspend fun getCurrentSession(): Outcome<AuthenticatedSession> = runCatchingApi {
		api.getCurrentSession()
	}

	override suspend fun deleteAccount(): Outcome<Unit> = runCatchingApi {
		api.deleteAccount()
	}

	override suspend fun signOut(): Unit = runCatchingApi {
		api.signOut()
	}.let { }
}
