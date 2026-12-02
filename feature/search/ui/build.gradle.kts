plugins {
	id("convention.ui")
	id("convention.common-test")
	alias(libs.plugins.kotlin.serialization)
}

kotlin {
	android {
		namespace = "app.purecipes.feature.search.ui"
		withDeviceTestBuilder {
			sourceSetTreeName = "androidDeviceTest"
		}.configure {
			instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
		}
	}

	compilerOptions.freeCompilerArgs.add(
		"-opt-in=androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi",
	)

	sourceSets {
		commonMain {
			dependencies {
				api(project(":feature:analytics:domain"))
				api(project(":feature:navigation"))
				api(project(":feature:search:domain"))
				api(project(":feature:measurement:domain"))
				api(project(":shared:domain"))
				implementation(project(":feature:ads:ui"))
				implementation(project(":shared:data"))
				implementation(project(":feature:library:domain"))
				implementation(project(":feature:subscription:domain"))
				implementation(libs.coil.compose)
				implementation(libs.coil.networkKtor3)
				implementation(libs.jetbrains.androidXNavigation3Ui)
				implementation(libs.jetbrains.composeMaterial3AdaptiveNavigation3)
				implementation(libs.kotlinx.collectionsImmutable)
				implementation(libs.kotlinx.serializationJson)
			}
		}
		commonTest {
			dependencies {
				implementation(project(":shared:testfixtures"))
				implementation(libs.kotlinx.datetime)
			}
		}
		named("androidDeviceTest") {
			dependencies {
				implementation(libs.dejavu)
				implementation(libs.kotlinx.datetime)
				implementation(project(":shared:testfixtures"))
			}
		}
		named("androidHostTest") {
			dependencies {
				implementation(libs.dejavu)
				implementation(libs.kotlinx.datetime)
				implementation(project(":shared:testfixtures"))
			}
		}
	}
}
