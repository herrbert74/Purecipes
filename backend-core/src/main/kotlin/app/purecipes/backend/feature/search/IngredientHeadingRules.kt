package app.purecipes.backend.feature.search

import app.purecipes.backend.scraping.isSharedSectionHeading
import app.purecipes.backend.scraping.isSharedSectionHeadingOrNote

object IngredientHeadingRules {

	fun isSectionHeading(line: String): Boolean = isSharedSectionHeading(line)

	fun isSectionHeadingOrNote(line: String): Boolean = isSharedSectionHeadingOrNote(line)
}
