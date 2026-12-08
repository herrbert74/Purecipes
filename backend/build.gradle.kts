plugins {
	kotlin("jvm")
	alias(libs.plugins.kotlin.serialization)
	application
	alias(libs.plugins.shadow)
}

private fun Project.googleWebClientId() = providers.gradleProperty("purecipes.googleWebClientId")
	.orElse(providers.gradleProperty("PURECIPES_GOOGLE_WEB_CLIENT_ID"))
	.orElse(providers.environmentVariable("PURECIPES_GOOGLE_WEB_CLIENT_ID"))
	.orElse("")

private fun Project.firebaseProjectId(buildType: String): String {
	val buildTypeSpecific = providers.gradleProperty("purecipes.firebaseProjectId.$buildType")
		.orNull
		?.takeIf { it.isNotBlank() }
	val legacy = if (buildType == "debug") {
		null
	} else {
		providers.gradleProperty("purecipes.firebaseProjectId")
			.orElse(providers.gradleProperty("PURECIPES_FIREBASE_PROJECT_ID"))
			.orElse(providers.environmentVariable("PURECIPES_FIREBASE_PROJECT_ID"))
			.orNull
			?.takeIf { it.isNotBlank() }
	}
	return buildTypeSpecific ?: legacy ?: defaultFirebaseProjectId(buildType)
}

private fun defaultFirebaseProjectId(buildType: String): String {
	return when (buildType) {
		"debug" -> "purecipes-debug"
		else -> "purecipes-50e5c"
	}
}

private fun Project.firebaseProjectNumber(buildType: String): String {
	val buildTypeSpecific = providers.gradleProperty("purecipes.firebaseProjectNumber.$buildType")
		.orNull
		?.takeIf { it.isNotBlank() }
	val legacy = if (buildType == "debug") {
		null
	} else {
		providers.gradleProperty("purecipes.firebaseProjectNumber")
			.orElse(providers.gradleProperty("PURECIPES_FIREBASE_PROJECT_NUMBER"))
			.orElse(providers.environmentVariable("PURECIPES_FIREBASE_PROJECT_NUMBER"))
			.orNull
			?.takeIf { it.isNotBlank() }
	}
	return buildTypeSpecific ?: legacy ?: defaultFirebaseProjectNumber(buildType)
}

private fun defaultFirebaseProjectNumber(buildType: String): String {
	return when (buildType) {
		"debug" -> "740437012648"
		else -> "922845075790"
	}
}

private fun Project.localFirebaseProjectId(): String {
	return listOf("debug", "release", "staging")
		.map { firebaseProjectId(it) }
		.distinct()
		.joinToString(",")
}

private fun Project.localFirebaseProjectNumber(): String {
	return listOf("debug", "release", "staging")
		.map { firebaseProjectNumber(it) }
		.distinct()
		.joinToString(",")
}

val generatedBackendResourcesDir = layout.buildDirectory.dir("generated/resources/backend")

val toolsSourceSet = sourceSets.create("tools") {
	kotlin.srcDir("src/tools/kotlin")
}

sourceSets {
	main {
		kotlin.srcDir(rootProject.file("scripts/scraping"))
		kotlin.exclude("**/*.kts")
		resources.srcDir(generatedBackendResourcesDir)
	}
}

val generateBackendRuntimeConfig = tasks.register<WriteProperties>("generateBackendRuntimeConfig") {
	description = "Writes backend runtime config properties into generated resources"
	val outputFile = generatedBackendResourcesDir.map { it.file("purecipes-backend.properties").asFile }
	destinationFile = outputFile.get()
	encoding = "UTF-8"
	property("purecipes.googleWebClientId", googleWebClientId())
	property("purecipes.firebaseProjectId", firebaseProjectId("release"))
	property("purecipes.firebaseProjectNumber", firebaseProjectNumber("release"))
}

kotlin {
	jvmToolchain {
		languageVersion.set(JavaLanguageVersion.of(libs.versions.jdk.get()))
	}
	target.compilations.getByName("tools").associateWith(target.compilations.getByName("main"))
	target.compilations.getByName("test").associateWith(target.compilations.getByName("tools"))
}

dependencies {
	implementation(project(":shared:domain"))

	implementation(libs.hikariCp)
	implementation(libs.kotlinx.serializationJson)
	implementation(libs.ktor.clientCio)
	implementation(libs.ktor.clientContentNegotiation)
	implementation(libs.ktor.clientCore)
	implementation(libs.ktor.serializationKotlinxJson)
	implementation(libs.ktor.serverCallLogging)
	implementation(libs.ktor.serverContentNegotiation)
	implementation(libs.ktor.serverCore)
	implementation(libs.ktor.serverCors)
	implementation(libs.ktor.serverNetty)
	implementation(libs.ktor.serverStatusPages)
	implementation(libs.ktor.utils)

	implementation(libs.postgresql)

	testImplementation(kotlin("test"))
	testImplementation(libs.h2)
	testImplementation(libs.kotest.assertionsCore)
	testImplementation(libs.ktor.serverTestHost)
	testImplementation(libs.testcontainers)
	testImplementation(libs.testcontainers.postgresql)
}

application {
	mainClass.set("app.purecipes.backend.MainKt")
	applicationDefaultJvmArgs = buildList {
		googleWebClientId().orNull
			?.takeIf { it.isNotBlank() }
			?.let { add("-Dpurecipes.googleWebClientId=$it") }
		localFirebaseProjectId()
			.takeIf { it.isNotBlank() }
			?.let { add("-Dpurecipes.firebaseProjectId=$it") }
		localFirebaseProjectNumber()
			.takeIf { it.isNotBlank() }
			?.let { add("-Dpurecipes.firebaseProjectNumber=$it") }
	}
}

tasks.processResources {
	dependsOn(generateBackendRuntimeConfig)
}

tasks.shadowJar {
	archiveClassifier.set("")
	filesMatching(listOf("META-INF/services/**", "META-INF/*.kotlin_module")) {
		duplicatesStrategy = DuplicatesStrategy.INCLUDE
	}
	mergeServiceFiles()
}

tasks.jar {
	archiveClassifier.set("original")
	manifest {
		attributes["Main-Class"] = "app.purecipes.backend.MainKt"
	}
}

tasks.register("jvmTest") {
	group = "verification"
	description = "Runs JVM unit tests."
	dependsOn(tasks.test)
}

tasks.register("reportUnknownIngredients") {
	group = "verification"
	description = "Delegates to :recipe-pipeline:reportUnmatchedPantryIngredients"
	dependsOn(":recipe-pipeline:reportUnmatchedPantryIngredients")
}

tasks.register("reportRecipeVisibility") {
	group = "verification"
	description = "Delegates to :recipe-pipeline:reportPantrySearchVisibility"
	dependsOn(":recipe-pipeline:reportPantrySearchVisibility")
}

tasks.register("reportIngredientFoodMatches") {
	group = "verification"
	description = "Delegates to :recipe-pipeline:reportIngredientFoodMatches"
	dependsOn(":recipe-pipeline:reportIngredientFoodMatches")
}

tasks.register("snapshotIngredients") {
	group = "verification"
	description = "Delegates to :recipe-pipeline:snapshot"
	dependsOn(":recipe-pipeline:snapshot")
}

tasks.register("diffIngredientSnapshot") {
	group = "verification"
	description = "Delegates to :recipe-pipeline:diffSnapshot"
	dependsOn(":recipe-pipeline:diffSnapshot")
}

tasks.register("suggestIngredientMatches") {
	group = "verification"
	description = "Delegates to :recipe-pipeline:suggest"
	dependsOn(":recipe-pipeline:suggest")
}

tasks.register("rebuildIngredientData") {
	group = "application"
	description = "Delegates to :recipe-pipeline:rebuild"
	dependsOn(":recipe-pipeline:rebuild")
}

tasks.register("importScrapedJson") {
	group = "application"
	description = "Delegates to :recipe-pipeline:importJson"
	dependsOn(":recipe-pipeline:importJson")
}

tasks.register("calculateRecipeNutrition") {
	group = "application"
	description = "Delegates to :recipe-pipeline:calculateNutrition"
	dependsOn(":recipe-pipeline:calculateNutrition")
}

tasks.register("importNutritionSeed") {
	group = "application"
	description = "Delegates to :recipe-pipeline:importNutritionSeed"
	dependsOn(":recipe-pipeline:importNutritionSeed")
}

tasks.register("syncNutritionCatalogue") {
	group = "application"
	description = "Delegates to :recipe-pipeline:syncCatalogue"
	dependsOn(":recipe-pipeline:syncCatalogue")
}

tasks.register("enrichRecipes") {
	group = "application"
	description = "Delegates to :recipe-pipeline:enrich"
	dependsOn(":recipe-pipeline:enrich")
}

tasks.register("parseScrapedIngredients") {
	group = "application"
	description = "Delegates to :recipe-pipeline:parse"
	dependsOn(":recipe-pipeline:parse")
}

tasks.register<JavaExec>("deleteAccount") {
	group = "application"
	description = "Deletes a user account for a verified email deletion request, dry run unless deleteAccount" +
		".execute=true"
	classpath = toolsSourceSet.runtimeClasspath
	mainClass.set("app.purecipes.backend.tools.DeleteAccountMainKt")
	val userId = project.findProperty("deleteAccount.userId")?.toString().orEmpty()
	val email = project.findProperty("deleteAccount.email")?.toString().orEmpty()
	val provider = project.findProperty("deleteAccount.provider")?.toString().orEmpty()
	val extraArgs = buildList {
		if (userId.isNotBlank()) {
			add("--user-id=$userId")
		}
		if (email.isNotBlank()) {
			add("--email=$email")
		}
		if (provider.isNotBlank()) {
			add("--provider=$provider")
		}
		if (project.findProperty("deleteAccount.execute")?.toString() == "true") {
			add("--execute")
		}
	}
	args = extraArgs
}
