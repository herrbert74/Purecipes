package app.purecipes.backend.db

enum class RecipeContentStatus {
	LEGACY_SCRAPED,
	OPEN_SOURCE,
	APPROVED,
	USER_CREATED,
	;

	companion object {

		val PUBLIC_RELEASE_STATUSES: Set<RecipeContentStatus> = setOf(
			OPEN_SOURCE,
			APPROVED,
			USER_CREATED,
		)

		fun parseOrNull(raw: String?): RecipeContentStatus? =
			raw?.trim()?.uppercase()?.let { normalized ->
				entries.firstOrNull { it.name == normalized }
			}
	}
}
