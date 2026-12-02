package app.purecipes.shared.data.session

import app.purecipes.shared.domain.model.AuthenticatedSession

interface SessionTokenStore {

	fun currentSession(): AuthenticatedSession?

	fun currentAccessToken(): String?

	fun saveSession(session: AuthenticatedSession)

	fun clearSession()
}
