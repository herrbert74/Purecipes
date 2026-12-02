package app.purecipes.backend.auth

import app.purecipes.shared.domain.model.AuthenticatedSession

interface SessionService {

	fun ensureSchema()

	fun createSession(
		provider: String,
		externalUserId: String,
		email: String,
		displayName: String,
		firstName: String?,
		familyName: String?,
		profileImageUrl: String?,
	): AuthenticatedSession

	fun getSession(accessToken: String): AuthenticatedSession?

	fun revokeSession(accessToken: String): Boolean
}
