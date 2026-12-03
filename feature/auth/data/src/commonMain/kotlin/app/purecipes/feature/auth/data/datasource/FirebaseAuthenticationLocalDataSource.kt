package app.purecipes.feature.auth.data.datasource

import app.purecipes.base.kotlin.result.Failure
import app.purecipes.base.kotlin.result.Outcome
import app.purecipes.feature.auth.domain.model.AuthUser
import app.purecipes.feature.auth.domain.model.AuthenticationState
import app.purecipes.feature.auth.domain.model.toAuthUser
import app.purecipes.shared.data.session.SessionTokenStore
import app.purecipes.shared.domain.model.AuthenticatedSession
import app.purecipes.shared.domain.model.EMAIL_NOT_VERIFIED_MESSAGE
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Inject
@ContributesBinding(AppScope::class)
internal class FirebaseAuthenticationLocalDataSource(
	private val store: AuthenticationStore,
	private val sessionTokenStore: SessionTokenStore,
	private val firebaseAuthService: FirebaseEmailPasswordAuth = FirebaseAuthService(),
) : AuthenticationDataSource.Local {

	override val authenticationState: StateFlow<AuthenticationState> = store.authenticationState.asStateFlow()

	override suspend fun signInWithEmail(email: String, password: String): Outcome<String> {
		val normalizedEmail = email.normalizedEmail()
		return runCatching {
			firebaseAuthService.signInWithEmailAndPassword(normalizedEmail, password).toSignInOutcome()
		}.fold(
			onSuccess = { it },
			onFailure = { Err(Failure.ServerError(mapEmailPasswordAuthException(it))) },
		)
	}

	override suspend fun resendEmailVerification(email: String, password: String): Outcome<Unit> {
		val normalizedEmail = email.normalizedEmail()
		return runCatching {
			firebaseAuthService.resendEmailVerification(normalizedEmail, password).toResendOutcome()
		}.fold(
			onSuccess = { it },
			onFailure = { Err(Failure.ServerError(mapEmailPasswordAuthException(it))) },
		)
	}

	override suspend fun sendPasswordResetEmail(email: String): Outcome<Unit> {
		val normalizedEmail = email.normalizedEmail()
		return runCatching {
			firebaseAuthService.sendPasswordResetEmail(normalizedEmail)
			Ok(Unit)
		}.fold(
			onSuccess = { it },
			onFailure = { Err(Failure.ServerError(mapEmailPasswordAuthException(it))) },
		)
	}

	override suspend fun registerWithEmail(
		displayName: String,
		email: String,
		password: String,
	): Outcome<Unit> {
		val normalizedEmail = email.normalizedEmail()
		return runCatching {
			firebaseAuthService.createUserWithEmailAndPassword(
				email = normalizedEmail,
				password = password,
				displayName = displayName,
			)
			firebaseAuthService.sendEmailVerification()
			Ok(Unit)
		}.fold(
			onSuccess = { it },
			onFailure = { Err(Failure.ServerError(mapEmailPasswordAuthException(it))) },
		)
	}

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
		return runCatching {
			firebaseAuthService.deleteCurrentUser()
		}.fold(
			onSuccess = { Ok(Unit) },
			onFailure = { Err(Failure.ServerError(mapEmailPasswordAuthException(it))) },
		)
	}

	override suspend fun signOut() {
		clearSignedInState()
	}

	private suspend fun clearSignedInState() {
		sessionTokenStore.clearSession()
		runCatching {
			firebaseAuthService.signOut()
		}.onFailure {
			println("Firebase sign out ignored: ${it.message}")
		}
		store.authenticationState.value = AuthenticationState.SignedOut
	}
}

private fun EmailPasswordSignInResult.toSignInOutcome(): Outcome<String> {
	return when {
		idToken != null -> Ok(idToken)
		emailNotVerified -> Err(Failure.ServerError(EMAIL_NOT_VERIFIED_MESSAGE))
		errorMessage != null -> Err(Failure.ServerError(errorMessage))
		else -> Err(Failure.ServerError("Sign in failed"))
	}
}

private fun EmailPasswordSignInResult.toResendOutcome(): Outcome<Unit> {
	return when {
		errorMessage != null -> Err(Failure.ServerError(errorMessage))
		else -> Ok(Unit)
	}
}
