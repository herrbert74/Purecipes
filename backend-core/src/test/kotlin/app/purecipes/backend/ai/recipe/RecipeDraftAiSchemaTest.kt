package app.purecipes.backend.ai.recipe

import app.purecipes.backend.createInMemoryDb
import io.kotest.matchers.collections.shouldContainAll
import kotlin.test.Test

class RecipeDraftAiSchemaTest {

	@Test
	fun `ensureSchema creates AI metadata columns on recipe_drafts`() {
		val db = createInMemoryDb("recipe_draft_ai_schema")
		val columns = mutableSetOf<String>()

		db.dataSource.connection.use { connection ->
			connection.metaData.getColumns(null, null, "recipe_drafts", null).use { rs ->
				while (rs.next()) {
					columns += rs.getString("COLUMN_NAME").lowercase()
				}
			}
		}

		columns shouldContainAll listOf(
			"generated_ingredients_json",
			"ai_image_brief_json",
			"ai_validation_warnings_json",
			"ai_text_model",
			"ai_image_model",
			"ai_generated_at",
		)
	}
}
