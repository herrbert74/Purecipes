package app.purecipes.feature.auth.data.datasource

import app.purecipes.feature.auth.domain.model.AuthenticationState
import kotlinx.coroutines.flow.MutableStateFlow

class AuthenticationStore(initialState: AuthenticationState = AuthenticationState.SignedOut) {

	internal val accountsByEmail = linkedMapOf<String, EmailAccountRecord>()
	val authenticationState = MutableStateFlow(initialState)
}

internal object AuthenticationStoreHolder {

	val store = AuthenticationStore()
}

internal data class EmailAccountRecord(
	val id: String,
	val displayName: String,
	val email: String,
	val password: String,
	val profileImageUrl: String?,
)

internal fun String.normalizedEmail(): String = trim().lowercase()

internal fun String.fallbackDisplayName(): String {
	return substringBefore('@').replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}
