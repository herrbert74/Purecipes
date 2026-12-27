plugins {
	kotlin("jvm")
	alias(libs.plugins.kotlin.serialization)
}

kotlin {
	jvmToolchain {
		languageVersion.set(JavaLanguageVersion.of(libs.versions.jdk.get()))
	}
}

dependencies {
	implementation(project(":backend-core"))
	implementation(project(":shared:domain"))

	implementation(libs.hikariCp)
	implementation(libs.kotlinResult.result)
	implementation(libs.kotlinx.serializationJson)
	implementation(libs.postgresql)
	implementation(libs.tensorflowJava)

	testImplementation(kotlin("test"))
	testImplementation(libs.h2)
	testImplementation(libs.kotest.assertionsCore)
	testImplementation(libs.testcontainers)
	testImplementation(libs.testcontainers.postgresql)
}

tasks.register("jvmTest") {
	group = "verification"
	description = "Runs JVM unit tests."
	dependsOn(tasks.test)
}

tasks.register<JavaExec>("scrape") {
	group = "recipe pipeline"
	description = "Step 1: Scrape recipe URLs via recipe-scrapers into local JSON and PostgreSQL"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.scrape.RecipeSiteScraperMainKt")
	val site = project.findProperty("scrape.site")?.toString().orEmpty()
	val outputDir = project.findProperty("scrape.outputDir")?.toString().orEmpty()
	val mode = project.findProperty("scrape.mode")?.toString().orEmpty().ifBlank { "web" }
	val urlsFile = project.findProperty("scrape.urlsFile")?.toString().orEmpty()
	val maxUrls = project.findProperty("scrape.maxUrls")?.toString().orEmpty()
	val parseNlp = project.findProperty("scrape.parseNlp")?.toString().orEmpty()
	val calculateNutrition = project.findProperty("scrape.calculateNutrition")?.toString().orEmpty()
	val target = project.findProperty("scrape.target")?.toString().orEmpty()
	val contentStatus = project.findProperty("scrape.contentStatus")?.toString().orEmpty()
	val extraArgs = buildList {
		if (site.isNotBlank()) {
			add(site)
		}
		if (outputDir.isNotBlank()) {
			add(outputDir)
		}
		add("--mode")
		add(mode)
		if (urlsFile.isNotBlank()) {
			add("--urls-file")
			add(urlsFile)
		}
		if (maxUrls.isNotBlank()) {
			add("--max-urls")
			add(maxUrls)
		}
		if (parseNlp.isNotBlank()) {
			add("--parse-nlp")
			add(parseNlp)
		}
		if (calculateNutrition.isNotBlank()) {
			add("--calculate-nutrition")
			add(calculateNutrition)
		}
		if (target.isNotBlank()) {
			add("--target")
			add(target)
		}
		if (contentStatus.isNotBlank()) {
			add("--content-status")
			add(contentStatus)
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("parse") {
	group = "recipe pipeline"
	description = "Step 3: Parse uncached scraped ingredient lines via ingredient-parser-nlp into parsed-lines.tsv"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.parse.ParseScrapedIngredientsMainKt")
	val jsonDir = project.findProperty("parse.jsonDir")?.toString().orEmpty()
	val outputPath = project.findProperty("parse.output")?.toString().orEmpty()
	val minRecipeId = project.findProperty("parse.minRecipeId")?.toString().orEmpty()
	val maxRecipeId = project.findProperty("parse.maxRecipeId")?.toString().orEmpty()
	val extraArgs = buildList {
		if (jsonDir.isNotBlank()) {
			add("--json-dir=$jsonDir")
		}
		if (outputPath.isNotBlank()) {
			add("--output=$outputPath")
		}
		if (minRecipeId.isNotBlank()) {
			add("--min-recipe-id=$minRecipeId")
		}
		if (maxRecipeId.isNotBlank()) {
			add("--max-recipe-id=$maxRecipeId")
		}
		if (project.findProperty("parse.force")?.toString() == "true") {
			add("--force")
		}
		if (project.findProperty("parse.dryRun")?.toString() == "true") {
			add("--dry-run")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("suggest") {
	group = "recipe pipeline"
	description = "Step 4a: Generate candidate USDA + pantry matches into suggestions.tsv"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.review.IngredientSuggestionMainKt")
	val suggestDir = project.findProperty("suggest.dir")?.toString().orEmpty()
	val suggestScope = project.findProperty("suggest.scope")?.toString().orEmpty()
	val suggestQuery = project.findProperty("suggest.query")?.toString().orEmpty()
	val suggestLimit = project.findProperty("suggest.limit")?.toString().orEmpty()
	val modelPath = project.findProperty("suggest.modelPath")?.toString().orEmpty()
		.ifBlank {
			val rootModel = rootProject.file(".use_v4")
			if (rootModel.isDirectory) rootModel.absolutePath else ""
		}
	val extraArgs = buildList {
		if (suggestDir.isNotBlank()) {
			add("--dir=$suggestDir")
		}
		if (suggestScope.isNotBlank()) {
			add("--scope=$suggestScope")
		}
		if (suggestQuery.isNotBlank()) {
			add("--query=$suggestQuery")
		}
		if (suggestLimit.isNotBlank()) {
			add("--limit=$suggestLimit")
		}
		if (modelPath.isNotBlank()) {
			add("--model-path=$modelPath")
		}
		if (project.findProperty("suggest.accept")?.toString() == "true") {
			add("--accept")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("calculateNutrition") {
	group = "recipe pipeline"
	description = "Step 4b: Recalculate recipe nutrition using line-overrides.tsv, parsed-lines.tsv, and names.tsv"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.review.CalculateRecipeNutritionMainKt")
	val recipeId = project.findProperty("nutrition.recipeId")?.toString().orEmpty()
	val recipeIds = project.findProperty("nutrition.recipeIds")?.toString().orEmpty()
	val extraArgs = buildList {
		if (recipeId.isNotBlank()) {
			add("--recipe-id=$recipeId")
		} else if (recipeIds.isNotBlank()) {
			add("--recipe-ids=$recipeIds")
		}
		if (project.findProperty("nutrition.allRecipes")?.toString() == "true") {
			add("--all-recipes")
		}
		if (project.findProperty("nutrition.verbose")?.toString() == "true") {
			add("--verbose")
		}
		if (project.findProperty("nutrition.reportUnmatched")?.toString() == "true") {
			add("--report-unmatched")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("snapshot") {
	group = "recipe pipeline"
	description = "Step 4c: Export names.tsv and lines.tsv ingredient snapshots from the database"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.review.IngredientSnapshotMainKt")
	val snapshotDir = project.findProperty("snapshot.dir")?.toString().orEmpty()
	val snapshotMode = project.findProperty("snapshot.mode")?.toString().orEmpty().ifBlank { "write" }
	val extraArgs = buildList {
		add("--mode=$snapshotMode")
		if (snapshotDir.isNotBlank()) {
			add("--dir=$snapshotDir")
		}
		if (project.findProperty("snapshot.failOnDiff")?.toString() == "true") {
			add("--fail-on-diff")
		}
		if (project.findProperty("snapshot.seedPins")?.toString() == "true") {
			add("--seed-pins")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("diffSnapshot") {
	group = "recipe pipeline"
	description = "Step 4d: Verify database matches committed names.tsv and lines.tsv with 0 diff"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.review.IngredientSnapshotMainKt")
	val snapshotDir = project.findProperty("snapshot.dir")?.toString().orEmpty()
	val failOnDiff = project.findProperty("snapshot.failOnDiff")?.toString() != "false"
	val extraArgs = buildList {
		add("--mode=diff")
		if (snapshotDir.isNotBlank()) {
			add("--dir=$snapshotDir")
		}
		if (failOnDiff) {
			add("--fail-on-diff")
		}
		if (project.findProperty("snapshot.seedPins")?.toString() == "true") {
			add("--seed-pins")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("importNutritionSeed") {
	group = "recipe pipeline"
	description = "Imports USDA FoodData Central foods into nutrition tables"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.review.NutritionSeedImporterMainKt")
	val fdcJsonPath = project.findProperty("nutrition.fdcJson")?.toString().orEmpty()
	val extraArgs = buildList {
		if (fdcJsonPath.isNotBlank()) {
			add("--fdc-json=$fdcJsonPath")
		}
		if (project.findProperty("nutrition.dryRun")?.toString() == "true") {
			add("--dry-run")
		}
		if (project.findProperty("nutrition.replace")?.toString() == "true") {
			add("--replace")
		}
		if (project.findProperty("nutrition.skipAliases")?.toString() == "true") {
			add("--skip-aliases")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("reportIngredientFoodMatches") {
	group = "recipe pipeline"
	description = "Diagnostic report: ingredient lines missing USDA food matches or gram weights"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.review.report.IngredientFoodMatchReportKt")
	val extraArgs = buildList {
		project.findProperty("report.output")?.toString()?.let {
			add("--output")
			add(it)
		}
		if (project.findProperty("report.includeScraped")?.toString() == "true") {
			add("--include-scraped")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("reportUnmatchedPantryIngredients") {
	group = "recipe pipeline"
	description = "Diagnostic report: recipe ingredients that do not match any pantry catalogue item"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.review.report.UnmatchedPantryIngredientsReportKt")
	args = project.findProperty("report.output")?.toString()?.let { listOf("--output", it) }.orEmpty()
}

tasks.register<JavaExec>("reportPantrySearchVisibility") {
	group = "recipe pipeline"
	description = "Diagnostic report: recipe pantry-search visibility buckets by source domain"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.review.report.PantrySearchVisibilityReportKt")
	args = project.findProperty("report.output")?.toString()?.let { listOf("--output", it) }.orEmpty()
}

tasks.register<JavaExec>("enrich") {
	group = "recipe pipeline"
	description = "Step 5: Fill missing recipe metadata (cuisine, meal_type, difficulty, cooking_method, dietary)"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.enrich.EnrichRecipesMainKt")
	val modelPath = project.findProperty("enrich.modelPath")?.toString().orEmpty()
		.ifBlank {
			System.getenv("USE_MODEL_PATH")?.takeIf(String::isNotBlank)
				?: rootProject.file(".use_v4").takeIf { it.isDirectory }?.absolutePath.orEmpty()
		}
	val extraArgs = buildList {
		if (modelPath.isNotBlank()) {
			add("--model-path=$modelPath")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("syncCatalogue") {
	group = "recipe pipeline"
	description = "Step 6a: Sync nutrition_foods, aliases, and household measures to target release DB"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.release.SyncNutritionCatalogueMainKt")
	val sourceUrl = project.findProperty("nutritionSync.sourceUrl")?.toString().orEmpty()
	val sourceUser = project.findProperty("nutritionSync.sourceUser")?.toString().orEmpty()
	val sourcePassword = project.findProperty("nutritionSync.sourcePassword")?.toString().orEmpty()
	val extraArgs = buildList {
		if (sourceUrl.isNotBlank()) {
			add("--source-url=$sourceUrl")
		}
		if (sourceUser.isNotBlank()) {
			add("--source-user=$sourceUser")
		}
		if (sourcePassword.isNotBlank()) {
			add("--source-password=$sourcePassword")
		}
		if (project.findProperty("nutritionSync.dryRun")?.toString() == "true") {
			add("--dry-run")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("importJson") {
	group = "recipe pipeline"
	description = "Step 6b: Import newly scraped JSON files into target release DB (or staging table)"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.release.ImportScrapedJsonMainKt")
	val jsonDir = project.findProperty("importJson.dir")?.toString().orEmpty()
	val target = project.findProperty("importJson.target")?.toString().orEmpty()
	val contentStatus = project.findProperty("importJson.contentStatus")?.toString().orEmpty()
	val extraArgs = buildList {
		if (jsonDir.isNotBlank()) {
			add("--json-dir=$jsonDir")
		}
		if (target.isNotBlank()) {
			add("--target=$target")
		}
		if (contentStatus.isNotBlank()) {
			add("--content-status=$contentStatus")
		}
		if (project.findProperty("importJson.upsertExisting")?.toString() == "true") {
			add("--upsert-existing")
		}
		if (project.findProperty("importJson.calculateNutrition")?.toString() == "true") {
			add("--calculate-nutrition")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("seedDrafts") {
	group = "recipe pipeline"
	description = "Alternative to Step 1: Seed recipe_drafts staging rows from existing LEGACY_SCRAPED recipes"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.staging.SeedRecipeDraftsMainKt")
	val limit = project.findProperty("seedDrafts.limit")?.toString().orEmpty()
	val minRecipeId = project.findProperty("seedDrafts.minRecipeId")?.toString().orEmpty()
	val maxRecipeId = project.findProperty("seedDrafts.maxRecipeId")?.toString().orEmpty()
	val extraArgs = buildList {
		if (project.findProperty("seedDrafts.dryRun")?.toString() == "true") {
			add("--dry-run")
		}
		if (limit.isNotBlank()) {
			add("--limit=$limit")
		}
		if (minRecipeId.isNotBlank()) {
			add("--min-recipe-id=$minRecipeId")
		}
		if (maxRecipeId.isNotBlank()) {
			add("--max-recipe-id=$maxRecipeId")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("generateSteps") {
	group = "recipe pipeline"
	description = "Step 2b: Generate standardized Purecipes titles, descriptions, and steps " +
		"for staged recipe_drafts via Gemini"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.ai.GenerateRecipeStepsMainKt")
	val limit = project.findProperty("genSteps.limit")?.toString().orEmpty()
	val draftId = project.findProperty("genSteps.draftId")?.toString().orEmpty()
	val model = project.findProperty("genSteps.model")?.toString().orEmpty()
	val extraArgs = buildList {
		if (limit.isNotBlank()) {
			add("--limit=$limit")
		}
		if (draftId.isNotBlank()) {
			add("--draft-id=$draftId")
		}
		if (model.isNotBlank()) {
			add("--model=$model")
		}
		if (project.findProperty("genSteps.regenerate")?.toString() == "true") {
			add("--regenerate")
		}
		if (project.findProperty("genSteps.dryRun")?.toString() == "true") {
			add("--dry-run")
		}
		if (project.findProperty("genSteps.batchApi")?.toString() == "true") {
			add("--batch-api")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("exportStepPrompts") {
	group = "recipe pipeline"
	description = "Step 2b (offline): Export factual recipe step prompts to JSON for Antigravity or Cursor"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.ai.ExportStepPromptsMainKt")
	val output = project.findProperty("exportSteps.output")?.toString().orEmpty()
	val limit = project.findProperty("exportSteps.limit")?.toString().orEmpty()
	val draftId = project.findProperty("exportSteps.draftId")?.toString().orEmpty()
	val extraArgs = buildList {
		if (output.isNotBlank()) {
			add("--output=$output")
		}
		if (limit.isNotBlank()) {
			add("--limit=$limit")
		}
		if (draftId.isNotBlank()) {
			add("--draft-id=$draftId")
		}
		if (project.findProperty("exportSteps.regenerate")?.toString() == "true") {
			add("--regenerate")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("importGeneratedSteps") {
	group = "recipe pipeline"
	description = "Step 2b (offline): Validate and import generated recipe steps JSON into recipe_drafts"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.ai.ImportGeneratedStepsMainKt")
	val input = project.findProperty("importSteps.input")?.toString().orEmpty()
	val model = project.findProperty("importSteps.model")?.toString().orEmpty()
	val extraArgs = buildList {
		if (input.isNotBlank()) {
			add("--input=$input")
		}
		if (model.isNotBlank()) {
			add("--model=$model")
		}
		if (project.findProperty("importSteps.dryRun")?.toString() == "true") {
			add("--dry-run")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("generateImages") {
	group = "recipe pipeline"
	description = "Step 2c: Generate self-hosted compressed WebP dish images " +
		"for recipe_drafts or OPEN_SOURCE recipes via Gemini"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.ai.GenerateRecipeImagesMainKt")
	val target = project.findProperty("genImages.target")?.toString().orEmpty()
	val provider = project.findProperty("genImages.provider")?.toString().orEmpty()
	val limit = project.findProperty("genImages.limit")?.toString().orEmpty()
	val draftId = project.findProperty("genImages.draftId")?.toString().orEmpty()
	val recipeId = project.findProperty("genImages.recipeId")?.toString().orEmpty()
	val model = project.findProperty("genImages.model")?.toString().orEmpty()
	val imageSize = project.findProperty("genImages.imageSize")?.toString().orEmpty()
	val aspectRatio = project.findProperty("genImages.aspectRatio")?.toString().orEmpty()
	val thinkingLevel = project.findProperty("genImages.thinkingLevel")?.toString().orEmpty()
	val outputDir = project.findProperty("genImages.outputDir")?.toString().orEmpty()
	val publicBaseUrl = project.findProperty("genImages.publicBaseUrl")?.toString().orEmpty()
	val extraArgs = buildList {
		if (target.isNotBlank()) {
			add("--target=$target")
		}
		if (provider.isNotBlank()) {
			add("--provider=$provider")
		}
		if (limit.isNotBlank()) {
			add("--limit=$limit")
		}
		if (draftId.isNotBlank()) {
			add("--draft-id=$draftId")
		}
		if (recipeId.isNotBlank()) {
			add("--recipe-id=$recipeId")
		}
		if (model.isNotBlank()) {
			add("--model=$model")
		}
		if (imageSize.isNotBlank()) {
			add("--image-size=$imageSize")
		}
		if (aspectRatio.isNotBlank()) {
			add("--aspect-ratio=$aspectRatio")
		}
		if (thinkingLevel.isNotBlank()) {
			add("--thinking-level=$thinkingLevel")
		}
		if (outputDir.isNotBlank()) {
			add("--output-dir=$outputDir")
		}
		if (publicBaseUrl.isNotBlank()) {
			add("--public-base-url=$publicBaseUrl")
		}
		if (project.findProperty("genImages.regenerate")?.toString() == "true") {
			add("--regenerate")
		}
		if (project.findProperty("genImages.dryRun")?.toString() == "true") {
			add("--dry-run")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("calibrateImages") {
	group = "recipe pipeline"
	description = "Step 2a: Generate a 10-15 dish diverse calibration batch and HTML contact sheet " +
		"to lock in dish photo style"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.ai.CalibrateRecipeImagesMainKt")
	val outputDir = project.findProperty("calibrate.outputDir")?.toString().orEmpty()
	val provider = project.findProperty("calibrate.provider")?.toString().orEmpty()
	val count = project.findProperty("calibrate.count")?.toString().orEmpty()
	val model = project.findProperty("calibrate.model")?.toString().orEmpty()
	val imageSize = project.findProperty("calibrate.imageSize")?.toString().orEmpty()
	val aspectRatio = project.findProperty("calibrate.aspectRatio")?.toString().orEmpty()
	val thinkingLevel = project.findProperty("calibrate.thinkingLevel")?.toString().orEmpty()
	val extraArgs = buildList {
		if (outputDir.isNotBlank()) {
			add("--output-dir=$outputDir")
		}
		if (provider.isNotBlank()) {
			add("--provider=$provider")
		}
		if (count.isNotBlank()) {
			add("--count=$count")
		}
		if (model.isNotBlank()) {
			add("--model=$model")
		}
		if (imageSize.isNotBlank()) {
			add("--image-size=$imageSize")
		}
		if (aspectRatio.isNotBlank()) {
			add("--aspect-ratio=$aspectRatio")
		}
		if (thinkingLevel.isNotBlank()) {
			add("--thinking-level=$thinkingLevel")
		}
		if (project.findProperty("calibrate.dryRun")?.toString() == "true") {
			add("--dry-run")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("rebuild") {
	group = "recipe pipeline"
	description = "Step 6c: Rebuild derived ingredient rows and nutrition deterministically on target DB"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.parse.RebuildIngredientDataMainKt")
	val jsonDir = project.findProperty("rebuild.jsonDir")?.toString().orEmpty()
	val restoreLinesTsv = project.findProperty("rebuild.restoreLinesTsv")?.toString().orEmpty()
	val extraArgs = buildList {
		if (jsonDir.isNotBlank()) {
			add("--json-dir=$jsonDir")
		}
		if (restoreLinesTsv.isNotBlank()) {
			add("--restore-lines-tsv=$restoreLinesTsv")
		}
		if (project.findProperty("rebuild.fromJson")?.toString() == "true") {
			add("--from-json")
		}
		if (project.findProperty("rebuild.noSyncJson")?.toString() == "true") {
			add("--no-sync-json")
		}
		if (project.findProperty("rebuild.noJson")?.toString() == "true") {
			add("--no-json")
		}
		if (project.findProperty("rebuild.onlyChangedLines")?.toString() == "true") {
			add("--only-changed-lines")
		}
	}
	args = extraArgs
}

tasks.register<JavaExec>("syncApprovedRecipes") {
	group = "recipe pipeline"
	description = "Step 6b: Sync APPROVED/OPEN_SOURCE recipes from local Postgres to release DB " +
		"and write approved image manifest"
	workingDir = rootProject.projectDir
	classpath = sourceSets.main.get().runtimeClasspath
	mainClass.set("app.purecipes.recipepipeline.release.SyncApprovedRecipesMainKt")
	val sourceUrl = project.findProperty("syncRecipes.sourceUrl")?.toString().orEmpty()
	val sourceUser = project.findProperty("syncRecipes.sourceUser")?.toString().orEmpty()
	val sourcePassword = project.findProperty("syncRecipes.sourcePassword")?.toString().orEmpty()
	val statuses = project.findProperty("syncRecipes.statuses")?.toString().orEmpty()
	val recipeIds = project.findProperty("syncRecipes.recipeIds")?.toString().orEmpty()
	val publicBaseUrl = project.findProperty("syncRecipes.publicBaseUrl")?.toString().orEmpty()
	val imageManifest = project.findProperty("syncRecipes.imageManifest")?.toString().orEmpty()
	val extraArgs = buildList {
		if (sourceUrl.isNotBlank()) {
			add("--source-url=$sourceUrl")
		}
		if (sourceUser.isNotBlank()) {
			add("--source-user=$sourceUser")
		}
		if (sourcePassword.isNotBlank()) {
			add("--source-password=$sourcePassword")
		}
		if (statuses.isNotBlank()) {
			add("--statuses=$statuses")
		}
		if (recipeIds.isNotBlank()) {
			add("--recipe-ids=$recipeIds")
		}
		if (publicBaseUrl.isNotBlank()) {
			add("--public-base-url=$publicBaseUrl")
		}
		if (imageManifest.isNotBlank()) {
			add("--image-manifest=$imageManifest")
		}
		if (project.findProperty("syncRecipes.skipNutrition")?.toString() == "true") {
			add("--skip-nutrition")
		}
		if (project.findProperty("syncRecipes.dryRun")?.toString() == "true") {
			add("--dry-run")
		}
	}
	args = extraArgs
}
