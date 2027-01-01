package app.purecipes.adminportal

import app.purecipes.backend.db.Db
import app.purecipes.backend.db.RecipeDraftStatus
import app.purecipes.backend.drafts.RecipeDraftReviewRepository
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import java.sql.Statement
import java.util.UUID
import javax.sql.DataSource
import kotlin.test.Test

class DraftQueueRoutesTest {

	@Test
	fun `root redirects to drafts and drafts page renders queue with status counts`() = testApplication {
		val db = createPortalTestDb()
		val uploadsDir = Files.createTempDirectory("portal-uploads")
		insertDraft(
			dataSource = db.dataSource,
			rawTitle = "Garlic Pasta",
			generatedTitle = "Roasted Garlic Pasta",
			cuisine = "Italian",
			status = RecipeDraftStatus.AI_GENERATED,
			generatedStepsJson = """["Boil pasta.", "Toss with garlic."]""",
			generatedImageUrl = "http://localhost:8080/uploads/recipes/ai-draft-1-pasta.webp",
		)
		application {
			adminPortalModule(
				draftRepository = RecipeDraftReviewRepository(db.dataSource),
				uploadDirectory = uploadsDir,
			)
		}

		val noRedirectClient = createClient { followRedirects = false }
		val rootResponse = noRedirectClient.get("/")
		rootResponse.status shouldBe HttpStatusCode.Found
		rootResponse.headers["Location"] shouldBe "/drafts"

		val pageResponse = client.get("/drafts")
		pageResponse.status shouldBe HttpStatusCode.OK
		val html = pageResponse.bodyAsText()
		html shouldContain "Recipe Review Queue"
		html shouldContain "Roasted Garlic Pasta"
		html shouldContain "AI_GENERATED"
		html shouldContain "/uploads/recipes/ai-draft-1-pasta.webp"
	}

	@Test
	fun `drafts list partial filters by status search cuisine image and warnings`() = testApplication {
		val db = createPortalTestDb()
		val uploadsDir = Files.createTempDirectory("portal-uploads-filter")
		insertDraft(
			dataSource = db.dataSource,
			rawTitle = "Tomato Soup",
			generatedTitle = "Roasted Tomato Soup",
			cuisine = "Italian",
			status = RecipeDraftStatus.AI_GENERATED,
			generatedStepsJson = """["Roast tomatoes."]""",
			generatedImageUrl = "http://localhost:8080/uploads/recipes/soup.webp",
			warningsJson = """[{"category":"FOOD_SAFETY","severity":"WARNING","message":"Check temp"}]""",
		)
		insertDraft(
			dataSource = db.dataSource,
			rawTitle = "Chickpea Curry",
			generatedTitle = null,
			cuisine = "Indian",
			status = RecipeDraftStatus.RAW,
			generatedStepsJson = null,
			generatedImageUrl = null,
			warningsJson = "[]",
		)
		application {
			adminPortalModule(
				draftRepository = RecipeDraftReviewRepository(db.dataSource),
				uploadDirectory = uploadsDir,
			)
		}

		val filteredResponse = client.get(
			"/drafts/list?status=AI_GENERATED&q=tomato&cuisine=Italian" +
				"&image=HAS_IMAGE&warnings=HAS_WARNINGS&sort=DRAFT_ID&dir=ASC",
		)
		filteredResponse.status shouldBe HttpStatusCode.OK
		filteredResponse.headers["HX-Push-Url"] shouldBe
			"/drafts?status=AI_GENERATED&q=tomato&cuisine=Italian" +
			"&image=HAS_IMAGE&warnings=HAS_WARNINGS&sort=DRAFT_ID&dir=ASC"
		val fragment = filteredResponse.bodyAsText()
		fragment shouldContain "id=\"draft-queue-results\""
		fragment shouldContain "Roasted Tomato Soup"
		fragment shouldContain "returnTo=%2Fdrafts%3Fstatus%3DAI_GENERATED"
		fragment shouldContain "1 warning(s)"
		fragment shouldNotContain "Chickpea Curry"
		fragment shouldNotContain "<html"
	}

	@Test
	fun `static uploads route serves local generated dish images`() = testApplication {
		val db = createPortalTestDb()
		val uploadsDir = Files.createTempDirectory("portal-uploads-static")
		val sampleBytes = byteArrayOf(0x52, 0x49, 0x46, 0x46)
		Files.write(uploadsDir.resolve("sample-dish.webp"), sampleBytes)
		application {
			adminPortalModule(
				draftRepository = RecipeDraftReviewRepository(db.dataSource),
				uploadDirectory = uploadsDir,
			)
		}

		val response = client.get("/uploads/recipes/sample-dish.webp")
		response.status shouldBe HttpStatusCode.OK
		response.bodyAsBytes() shouldBe sampleBytes
	}

	private fun createPortalTestDb(): Db {
		val dbName = "portal_${UUID.randomUUID().toString().replace("-", "_")}"
		val config = HikariConfig().apply {
			jdbcUrl = "jdbc:h2:mem:$dbName;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
			username = "sa"
			password = ""
			maximumPoolSize = 2
		}
		return Db.fromDataSource(HikariDataSource(config))
	}

	private fun insertDraft(
		dataSource: DataSource,
		rawTitle: String,
		generatedTitle: String?,
		cuisine: String?,
		status: RecipeDraftStatus,
		generatedStepsJson: String?,
		generatedImageUrl: String?,
		warningsJson: String? = null,
	): Int = dataSource.connection.use { connection ->
		connection.prepareStatement(
			"""
			INSERT INTO recipe_drafts (
				status,
				raw_title,
				raw_ingredients_json,
				cuisine,
				generated_title,
				generated_instruction_steps_json,
				generated_image_url,
				ai_validation_warnings_json
			) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setString(1, status.name)
			statement.setString(2, rawTitle)
			statement.setString(3, """[{"name":"","ingredients":[{"text":"1 cup water","requirement":"REQUIRED"}]}]""")
			statement.setString(4, cuisine)
			statement.setString(5, generatedTitle)
			statement.setString(6, generatedStepsJson)
			statement.setString(7, generatedImageUrl)
			statement.setString(8, warningsJson)
			statement.executeUpdate()
			statement.generatedKeys.use { rs ->
				rs.next()
				rs.getInt(1)
			}
		}
	}
}
