package app.purecipes.feature.auth.data.datasource

import app.purecipes.base.kotlin.result.Outcome
import app.purecipes.feature.auth.domain.model.AuthUser
import app.purecipes.feature.auth.domain.model.AuthenticationState
import app.purecipes.shared.domain.model.AuthenticatedSession
import kotlinx.coroutines.flow.StateFlow

interface AuthenticationDataSource {
	interface Local {

		val authenticationState: StateFlow<AuthenticationState>

		suspend fun signInWithEmail(email: String, password: String): Outcome<String>

		suspend fun registerWithEmail(
			displayName: String,
			email: String,
			password: String,
		): Outcome<Unit>

		suspend fun resendEmailVerification(email: String, password: String): Outcome<Unit>

		suspend fun sendPasswordResetEmail(email: String): Outcome<Unit>

		suspend fun signInWithBackendSession(session: AuthenticatedSession): Outcome<AuthUser>

		suspend fun signInWithExternalProvider(user: AuthUser): Outcome<AuthUser>

		suspend fun deleteAuthenticationIdentity(): Outcome<Unit>

		suspend fun signOut()
	}

	interface Remote {

		suspend fun signInWithApple(idToken: String): Outcome<AuthenticatedSession>

		suspend fun signInWithGoogle(idToken: String): Outcome<AuthenticatedSession>

		suspend fun signInWithFacebook(idToken: String): Outcome<AuthenticatedSession>

		suspend fun signInWithEmailToken(idToken: String): Outcome<AuthenticatedSession>

		suspend fun getCurrentSession(): Outcome<AuthenticatedSession>

		suspend fun deleteAccount(): Outcome<Unit>

		suspend fun signOut()
	}
}
