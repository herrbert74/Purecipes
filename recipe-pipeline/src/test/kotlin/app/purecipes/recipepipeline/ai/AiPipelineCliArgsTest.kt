package app.purecipes.recipepipeline.ai

import app.purecipes.backend.ai.recipe.ImageGenerationTarget
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import java.nio.file.Path
import kotlin.test.Test

class AiPipelineCliArgsTest {

	@Test
	fun `parseStepGenerationOptions parses flags and numeric arguments`() {
		val options = parseStepGenerationOptions(
			arrayOf(
				"--limit=25",
				"--draft-id=42",
				"--model=gemini-4-hydrogen",
				"--regenerate",
				"--dry-run",
				"--batch-api",
			),
		)

		options.limit shouldBe 25
		options.draftId shouldBe 42
		options.model shouldBe "gemini-4-hydrogen"
		options.regenerate shouldBe true
		options.dryRun shouldBe true
		options.useBatchApi shouldBe true
	}

	@Test
	fun `parseImageGenerationCliConfig parses open-source target and overrides`() {
		val cli = parseImageGenerationCliConfig(
			arrayOf(
				"--target=open-source",
				"--provider=openrouter",
				"--limit=10",
				"--recipe-id=99",
				"--model=gemini-nano-banana-3",
				"--image-size=1K",
				"--aspect-ratio=4:3",
				"--thinking-level=MINIMAL",
				"--output-dir=/tmp/purecipes-images",
				"--public-base-url=https://api.purecipes.app",
				"--regenerate",
			),
		)

		cli.options.target shouldBe ImageGenerationTarget.OPEN_SOURCE_RECIPES
		cli.providerOverride shouldBe "openrouter"
		cli.options.limit shouldBe 10
		cli.options.recipeId shouldBe 99
		cli.options.model shouldBe "gemini-nano-banana-3"
		cli.options.regenerate shouldBe true
		cli.imageSizeOverride shouldBe "1K"
		cli.aspectRatioOverride shouldBe "4:3"
		cli.thinkingLevelOverride shouldBe "MINIMAL"
		cli.outputDirOverride shouldBe Path.of("/tmp/purecipes-images")
		cli.publicBaseUrlOverride shouldBe "https://api.purecipes.app"
	}

	@Test
	fun `parseImageGenerationCliConfig rejects unknown target`() {
		shouldThrow<IllegalStateException> {
			parseImageGenerationCliConfig(arrayOf("--target=invalid"))
		}
	}

	@Test
	fun `parseCalibrateImagesCliConfig parses count and output directory`() {
		val cli = parseCalibrateImagesCliConfig(
			arrayOf(
				"--count=15",
				"--provider=gamma",
				"--output-dir=/tmp/calibration",
				"--dry-run",
			),
		)

		cli.count shouldBe 15
		cli.providerOverride shouldBe "gamma"
		cli.outputDir shouldBe Path.of("/tmp/calibration")
		cli.dryRun shouldBe true
	}

	@Test
	fun `parseExportStepPromptsCliConfig and parseImportGeneratedStepsCliConfig parse arguments`() {
		val exportCli = parseExportStepPromptsCliConfig(
			arrayOf(
				"--output=/tmp/steps-export.json",
				"--limit=50",
				"--draft-id=7",
				"--regenerate",
			),
		)
		exportCli.outputPath shouldBe Path.of("/tmp/steps-export.json")
		exportCli.limit shouldBe 50
		exportCli.draftId shouldBe 7
		exportCli.regenerate shouldBe true

		val importCli = parseImportGeneratedStepsCliConfig(
			arrayOf(
				"--input=/tmp/steps-import.json",
				"--model=cursor",
				"--dry-run",
			),
		)
		importCli.inputPath shouldBe Path.of("/tmp/steps-import.json")
		importCli.modelLabel shouldBe "cursor"
		importCli.dryRun shouldBe true
	}
}
