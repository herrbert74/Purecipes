plugins {
	id("convention.ui")
	id("convention.common-test")
	alias(libs.plugins.kotlin.serialization)
}

kotlin {
	android {
		namespace = "app.purecipes.feature.main"
		withDeviceTestBuilder {
			sourceSetTreeName = "androidDeviceTest"
		}.configure {
			instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
		}
	}

	compilerOptions.freeCompilerArgs.addAll(
		"-opt-in=androidx.compose.animation.ExperimentalSharedTransitionApi",
		"-opt-in=androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi",
	)

	sourceSets {
		commonMain {
			dependencies {
				api(project(":feature:ads:data"))
				api(project(":feature:ads:domain"))
				api(project(":feature:analytics:data"))
				api(project(":feature:analytics:domain"))
				api(project(":feature:auth:data"))
				api(project(":feature:auth:domain"))
				api(project(":feature:featurerequests:data"))
				api(project(":feature:featurerequests:domain"))
				api(project(":feature:home:data"))
				api(project(":feature:home:domain"))
				api(project(":feature:library:data"))
				api(project(":feature:library:domain"))
				api(project(":feature:measurement:data"))
				api(project(":feature:measurement:domain"))
				api(project(":feature:navigation"))
				api(project(":feature:newrecipe:data"))
				api(project(":feature:newrecipe:domain"))
				api(project(":feature:onboarding:data"))
				api(project(":feature:onboarding:domain"))
				api(project(":feature:recipedetails:data"))
				api(project(":feature:recipedetails:domain"))
				api(project(":feature:search:data"))
				api(project(":feature:search:domain"))
				api(project(":feature:settings:data"))
				api(project(":feature:settings:domain"))
				api(project(":feature:sharing:data"))
				api(project(":feature:sharing:domain"))
				api(project(":feature:subscription:data"))
				api(project(":feature:subscription:domain"))
				api(project(":shared:data"))
				api(project(":shared:domain"))
				implementation(libs.jetbrains.androidXNavigation3Ui)
				implementation(libs.jetbrains.composeMaterial3AdaptiveNavigation3)
				implementation(libs.jetbrains.composeMaterial3AdaptiveNavigationSuite)
				implementation(libs.kotlinx.serializationJson)
				implementation(libs.multiplatformSettings.noargs)
			}
		}
		commonTest {
			dependencies {
				implementation(project(":feature:ads:ui"))
				implementation(project(":feature:featurerequests:ui"))
				implementation(project(":feature:onboarding:ui"))
				implementation(project(":feature:search:ui"))
				implementation(project(":feature:subscription:ui"))
				implementation(project(":shared:testfixtures"))
			}
		}
		named("androidDeviceTest") {
			dependencies {
				implementation(libs.androidx.activityCompose)
				implementation(libs.kotlinx.datetime)
				implementation(project(":feature:ads:ui"))
				implementation(project(":feature:auth:ui"))
				implementation(project(":feature:cooking:ui"))
				implementation(project(":feature:featurerequests:ui"))
				implementation(project(":feature:home:ui"))
				implementation(project(":feature:library:ui"))
				implementation(project(":feature:newrecipe:ui"))
				implementation(project(":feature:onboarding:ui"))
				implementation(project(":feature:recipedetails:ui"))
				implementation(project(":feature:search:ui"))
				implementation(project(":feature:settings:ui"))
				implementation(project(":feature:subscription:ui"))
				implementation(project(":shared:testfixtures"))
			}
		}

		val nonAndroidMain = create("nonAndroidMain") {
			dependsOn(commonMain.get())
		}

		iosMain.get().dependsOn(nonAndroidMain)
		wasmJsMain.get().dependsOn(nonAndroidMain)
		jvmMain.get().dependsOn(nonAndroidMain)
	}
}
