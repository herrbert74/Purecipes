package app.purecipes.backend.ai.recipe

import app.purecipes.backend.ai.gemini.GeminiApiClient
import app.purecipes.backend.ai.gemini.GeminiApiError
import app.purecipes.backend.ai.gemini.GeminiBatchJobStatus
import app.purecipes.backend.ai.gemini.GeminiBatchTextItem
import app.purecipes.backend.ai.gemini.GeminiImageRequest
import app.purecipes.backend.ai.gemini.GeminiImageResponse
import app.purecipes.backend.ai.gemini.GeminiTextRequest
import app.purecipes.backend.ai.gemini.GeminiTextResponse
import app.purecipes.backend.createInMemoryDb
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import java.sql.Statement
import javax.sql.DataSource
import kotlin.test.Test

class RecipeImageGenerationServiceTest {

	private val fakeWebpBytes = "RIFF0000WEBP".encodeToByteArray()

	@Test
	fun `generateBatch for drafts is resumable and stores self-hosted WebP URLs`() {
		val db = createInMemoryDb("image_gen_drafts")
		val firstId = insertDraft(db.dataSource, "Roasted Tomato Soup")
		val secondId = insertDraft(db.dataSource, "Country Sourdough Boule")

		val tempDir = Files.createTempDirectory("purecipes-gen-drafts-")
		try {
			var calls = 0
			val service = createService(
				dataSource = db.dataSource,
				uploadDir = tempDir,
				onGenerateImage = {
					calls += 1
					Ok(
						GeminiImageResponse(
							bytes = fakeWebpBytes,
							mimeType = "image/webp",
							model = "gemini-nano-banana-3",
						),
					)
				},
			)

			val firstRun = service.generateBatch(ImageGenerationOptions(limit = 1))
			firstRun.generatedCount shouldBe 1
			firstRun.failedCount shouldBe 0
			calls shouldBe 1

			val draftRepo = RecipeDraftAiRepository(db.dataSource)
			val firstDraft = requireNotNull(draftRepo.findById(firstId))
			firstDraft.generatedImageUrl shouldBe
				"https://cdn.purecipes.app/uploads/recipes/ai-draft-$firstId-roasted-tomato-soup.webp"
			firstDraft.aiImageModel shouldBe "gemini-nano-banana-3"

			val secondRun = service.generateBatch(ImageGenerationOptions(limit = 5))
			secondRun.scannedCount shouldBe 1
			secondRun.results.single().id shouldBe secondId
			calls shouldBe 2

			val thirdRun = service.generateBatch(ImageGenerationOptions(limit = 5))
			thirdRun.scannedCount shouldBe 0
			calls shouldBe 2
		} finally {
			tempDir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `generateBatch for OPEN_SOURCE recipes only fills missing images`() {
		val db = createInMemoryDb("image_gen_open_source")
		val missingPhotoId = insertRecipe(
			db.dataSource,
			title = "Chickpea Curry",
			contentStatus = "OPEN_SOURCE",
			imageUrl = null,
		)
		insertRecipe(
			db.dataSource,
			title = "Already Has Photo",
			contentStatus = "OPEN_SOURCE",
			imageUrl = "https://cdn.purecipes.app/existing.webp",
		)
		insertRecipe(
			db.dataSource,
			title = "Legacy Scraped Recipe",
			contentStatus = "LEGACY_SCRAPED",
			imageUrl = null,
		)

		val tempDir = Files.createTempDirectory("purecipes-gen-open-")
		try {
			val service = createService(
				dataSource = db.dataSource,
				uploadDir = tempDir,
				onGenerateImage = {
					Ok(
						GeminiImageResponse(
							bytes = fakeWebpBytes,
							mimeType = "image/webp",
							model = "gemini-nano-banana-3",
						),
					)
				},
			)

			val summary = service.generateBatch(
				ImageGenerationOptions(target = ImageGenerationTarget.OPEN_SOURCE_RECIPES),
			)

			summary.scannedCount shouldBe 1
			summary.generatedCount shouldBe 1
			summary.results.single().id shouldBe missingPhotoId

			val updated = requireNotNull(OpenSourceRecipeImageRepository(db.dataSource).findById(missingPhotoId))
			updated.imageUrl shouldBe
				"https://cdn.purecipes.app/uploads/recipes/ai-recipe-$missingPhotoId-chickpea-curry.webp"
		} finally {
			tempDir.toFile().deleteRecursively()
		}
	}

	@Test
	fun `generateCalibrationBatch selects diverse categories and writes manifest and contact sheet`() {
		val db = createInMemoryDb("image_gen_calibration")
		insertDraft(db.dataSource, "Roasted Tomato Soup")
		insertDraft(db.dataSource, "Country Sourdough Boule")
		insertDraft(db.dataSource, "Chickpea Coconut Curry")
		insertDraft(db.dataSource, "Garlic Butter Pasta")
		insertDraft(db.dataSource, "Greek Village Salad")
		insertDraft(db.dataSource, "Dark Chocolate Tart")

		val tempDir = Files.createTempDirectory("purecipes-calibration-")
		try {
			val service = createService(
				dataSource = db.dataSource,
				uploadDir = tempDir,
				onGenerateImage = {
					Ok(
						GeminiImageResponse(
							bytes = fakeWebpBytes,
							mimeType = "image/webp",
							model = "gemini-nano-banana-3",
						),
					)
				},
			)

			val summary = service.generateCalibrationBatch(outputDir = tempDir, count = 6)

			summary.selectedCount shouldBe 6
			summary.generatedCount shouldBe 6
			summary.failedCount shouldBe 0
			summary.entries.map { it.category } shouldContainAll listOf(
				DishPhotoCategory.SOUP,
				DishPhotoCategory.BREAD_SOURDOUGH,
				DishPhotoCategory.CURRY,
				DishPhotoCategory.PASTA,
				DishPhotoCategory.SALAD,
				DishPhotoCategory.DESSERT,
			)
			Files.exists(tempDir.resolve("calibration-manifest.json")) shouldBe true
			Files.exists(tempDir.resolve("index.html")) shouldBe true
			summary.entries.filter { it.fileName != null } shouldHaveSize 6
		} finally {
			tempDir.toFile().deleteRecursively()
		}
	}

	private fun createService(
		dataSource: DataSource,
		uploadDir: java.nio.file.Path,
		onGenerateImage: (GeminiImageRequest) -> Result<GeminiImageResponse, GeminiApiError>,
	): RecipeImageGenerationService = RecipeImageGenerationService(
		draftRepository = RecipeDraftAiRepository(dataSource),
		openSourceRepository = OpenSourceRecipeImageRepository(dataSource),
		geminiClient = object : GeminiApiClient {
			override fun generateText(request: GeminiTextRequest): Result<GeminiTextResponse, GeminiApiError> =
				error("Unexpected generateText")

			override fun generateImage(request: GeminiImageRequest): Result<GeminiImageResponse, GeminiApiError> =
				onGenerateImage(request)

			override fun submitTextBatch(
				displayName: String,
				items: List<GeminiBatchTextItem>,
				model: String?,
			): Result<GeminiBatchJobStatus, GeminiApiError> = error("Unexpected submitTextBatch")

			override fun getBatchJob(jobName: String): Result<GeminiBatchJobStatus, GeminiApiError> =
				error("Unexpected getBatchJob")
		},
		webpConverter = object : WebpImageConverter {
			override fun convertToWebp(
				imageBytes: ByteArray,
				sourceMimeType: String,
				options: WebpConversionOptions,
			): Result<ByteArray, String> = Ok(imageBytes)
		},
		imageStorage = LocalDirectoryImageStorage(
			uploadDirectory = uploadDir,
			publicBaseUrl = "https://cdn.purecipes.app",
		),
	)

	private fun insertDraft(dataSource: DataSource, title: String): Int =
		dataSource.connection.use { connection ->
			connection.prepareStatement(
				"""
				INSERT INTO recipe_drafts (raw_title, raw_ingredients_json, status)
				VALUES (?, ?, 'RAW')
				""".trimIndent(),
				Statement.RETURN_GENERATED_KEYS,
			).use { statement ->
				statement.setString(1, title)
				statement.setString(
					2,
					"""[{"name":"","ingredients":[{"text":"200 g tomatoes","requirement":"REQUIRED"}]}]""",
				)
				statement.executeUpdate()
				statement.generatedKeys.use { keys ->
					keys.next()
					keys.getInt(1)
				}
			}
		}

	private fun insertRecipe(
		dataSource: DataSource,
		title: String,
		contentStatus: String,
		imageUrl: String?,
	): Int = dataSource.connection.use { connection ->
		connection.prepareStatement(
			"""
			INSERT INTO recipes (title, content_status, image_url)
			VALUES (?, ?, ?)
			""".trimIndent(),
			Statement.RETURN_GENERATED_KEYS,
		).use { statement ->
			statement.setString(1, title)
			statement.setString(2, contentStatus)
			statement.setString(3, imageUrl)
			statement.executeUpdate()
			statement.generatedKeys.use { keys ->
				keys.next()
				keys.getInt(1)
			}
		}
	}
}
