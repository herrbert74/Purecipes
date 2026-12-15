plugins {
	kotlin("jvm")
	application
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
	implementation(libs.ktor.serverCallLogging)
	implementation(libs.ktor.serverCore)
	implementation(libs.ktor.serverHtmlBuilder)
	implementation(libs.ktor.serverNetty)
	implementation(libs.ktor.serverStatusPages)
	implementation(libs.postgresql)

	testImplementation(kotlin("test"))
	testImplementation(libs.h2)
	testImplementation(libs.kotest.assertionsCore)
	testImplementation(libs.ktor.serverTestHost)
}

application {
	mainClass.set("app.purecipes.editorial.portal.EditorialPortalMainKt")
}

tasks.named<JavaExec>("run") {
	workingDir = rootProject.projectDir
}

tasks.register("jvmTest") {
	group = "verification"
	description = "Runs JVM unit tests."
	dependsOn(tasks.test)
}
