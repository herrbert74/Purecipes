import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
	id("convention.ui")
	id("convention.common-test")
	alias(libs.plugins.kotlin.serialization)
}

kotlin {
	android {
		namespace = "app.purecipes.feature.cooking.ui"
		withDeviceTestBuilder {
			sourceSetTreeName = "androidDeviceTest"
		}.configure {
			instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
		}
	}

	compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")
	targets.withType<KotlinNativeTarget>().configureEach {
		compilerOptions.freeCompilerArgs.add("-opt-in=kotlinx.cinterop.ExperimentalForeignApi")
	}

	sourceSets {
		commonMain {
			dependencies {
				api(project(":feature:analytics:domain"))
				api(project(":feature:cooking:domain"))
				api(project(":feature:library:domain"))
				api(project(":feature:measurement:domain"))
				api(project(":feature:navigation"))
				api(project(":feature:recipedetails:domain"))
				api(project(":feature:review:domain"))
				api(project(":feature:sharing:domain"))
				api(project(":shared:domain"))
				implementation(libs.coil.networkKtor3)
				implementation(libs.kotlinx.collectionsImmutable)
			}
		}
		androidMain {
			dependencies {
				implementation(libs.androidx.activityCompose)
			}
		}
		commonTest {
			dependencies {
				implementation(project(":shared:testfixtures"))
			}
		}
		named("androidDeviceTest") {
			dependencies {
				implementation(libs.dejavu)
				implementation(project(":shared:testfixtures"))
			}
		}
		named("androidHostTest") {
			dependencies {
				implementation(libs.dejavu)
				implementation(project(":shared:testfixtures"))
			}
		}
	}
}
