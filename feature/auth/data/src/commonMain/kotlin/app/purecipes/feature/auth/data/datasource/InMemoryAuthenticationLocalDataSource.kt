package app.purecipes.feature.auth.data.datasource

import app.purecipes.base.kotlin.result.Failure
import app.purecipes.base.kotlin.result.Outcome
import app.purecipes.feature.auth.domain.model.AuthProvider
import app.purecipes.feature.auth.domain.model.AuthUser
import app.purecipes.feature.auth.domain.model.AuthenticationState
import app.purecipes.feature.auth.domain.model.toAuthUser
import app.purecipes.shared.data.session.SessionTokenStore
import app.purecipes.shared.domain.model.AuthenticatedSession
import app.purecipes.shared.domain.model.INCORRECT_EMAIL_OR_PASSWORD_MESSAGE
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class InMemoryAuthenticationLocalDataSource(
	private val store: AuthenticationStore,
	private val sessionTokenStore: SessionTokenStore,
) : AuthenticationDataSource.Local {

	override val authenticationState: StateFlow<AuthenticationState> = store.authenticationState.asStateFlow()

	override suspend fun signInWithEmail(email: String, password: String): Outcome<String> {
		val normalizedEmail = email.normalizedEmail()
		val account = store.accountsByEmail[normalizedEmail]
		return when {
			account == null -> Err(Failure.ServerError("No account was found for this email"))
			account.password != password -> Err(Failure.ServerError(INCORRECT_EMAIL_OR_PASSWORD_MESSAGE))
			else -> Ok("mock-firebase-id-token-for-$normalizedEmail")
		}
	}

	override suspend fun registerWithEmail(
		displayName: String,
		email: String,
		password: String,
	): Outcome<Unit> {
		val normalizedEmail = email.normalizedEmail()
		if (store.accountsByEmail.containsKey(normalizedEmail)) {
			return Err(Failure.ServerError("An account already exists for this email"))
		}
		val account = EmailAccountRecord(
			id = normalizedEmail,
			displayName = displayName,
			email = normalizedEmail,
			password = password,
			profileImageUrl = null,
		)
		store.accountsByEmail[normalizedEmail] = account
		return Ok(Unit)
	}

	override suspend fun resendEmailVerification(email: String, password: String): Outcome<Unit> = Ok(Unit)

	override suspend fun sendPasswordResetEmail(email: String): Outcome<Unit> = Ok(Unit)

	override suspend fun signInWithBackendSession(session: AuthenticatedSession): Outcome<AuthUser> {
		sessionTokenStore.saveSession(session)
		val user = session.user.toAuthUser()
		store.authenticationState.value = AuthenticationState.SignedIn(user)
		return Ok(user)
	}

	override suspend fun signInWithExternalProvider(user: AuthUser): Outcome<AuthUser> {
		val normalizedEmail = user.email.normalizedEmail()
		sessionTokenStore.clearSession()
		val existingAccount = store.accountsByEmail[normalizedEmail]
		val resolvedUser = if (existingAccount != null) {
			user.copy(
				email = normalizedEmail,
				displayName = user.displayName.ifBlank { existingAccount.displayName },
				profileImageUrl = user.profileImageUrl ?: existingAccount.profileImageUrl,
			)
		} else {
			user.copy(
				email = normalizedEmail,
				displayName = user.displayName.ifBlank { normalizedEmail.fallbackDisplayName() },
			)
		}
		store.authenticationState.value = AuthenticationState.SignedIn(resolvedUser)
		return Ok(resolvedUser)
	}

	override suspend fun deleteAuthenticationIdentity(): Outcome<Unit> {
		val signedInUser = (store.authenticationState.value as? AuthenticationState.SignedIn)?.user
		if (signedInUser?.provider == AuthProvider.EMAIL) {
			store.accountsByEmail.remove(signedInUser.email.normalizedEmail())
		}
		return Ok(Unit)
	}

	override suspend fun signOut() {
		sessionTokenStore.clearSession()
		store.authenticationState.value = AuthenticationState.SignedOut
	}
}
