package app.purecipes.backend.db

enum class RecipeDraftStatus {
	RAW,
	AI_GENERATED,
	IN_REVIEW,
	APPROVED,
	PUBLISHED,
	REJECTED,
	;

	companion object {

		fun parseOrNull(raw: String?): RecipeDraftStatus? =
			raw?.trim()?.uppercase()?.let { normalized ->
				entries.firstOrNull { it.name == normalized }
			}
	}
}
