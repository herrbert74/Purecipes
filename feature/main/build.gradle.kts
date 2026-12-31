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
				api(project(":feature:ads:domain"))
				api(project(":feature:analytics:domain"))
				api(project(":feature:auth:domain"))
				api(project(":feature:featurerequests:domain"))
				api(project(":feature:home:domain"))
				api(project(":feature:library:domain"))
				api(project(":feature:measurement:domain"))
				api(project(":feature:navigation"))
				api(project(":feature:newrecipe:domain"))
				api(project(":feature:onboarding:domain"))
				api(project(":feature:recipedetails:domain"))
				api(project(":feature:search:domain"))
				api(project(":feature:settings:domain"))
				api(project(":feature:sharing:domain"))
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
				implementation(project(":feature:ads:data"))
				implementation(project(":feature:ads:ui"))
				implementation(project(":feature:analytics:data"))
				implementation(project(":feature:auth:data"))
				implementation(project(":feature:cooking:data"))
				implementation(project(":feature:featurerequests:data"))
				implementation(project(":feature:featurerequests:ui"))
				implementation(project(":feature:library:data"))
				implementation(project(":feature:measurement:data"))
				implementation(project(":feature:newrecipe:data"))
				implementation(project(":feature:onboarding:data"))
				implementation(project(":feature:onboarding:ui"))
				implementation(project(":feature:recipedetails:data"))
				implementation(project(":feature:review:data"))
				implementation(project(":feature:search:data"))
				implementation(project(":feature:search:ui"))
				implementation(project(":feature:settings:data"))
				implementation(project(":feature:sharing:data"))
				implementation(project(":feature:subscription:data"))
				implementation(project(":feature:subscription:ui"))
				implementation(project(":shared:testfixtures"))
			}
		}
		named("androidDeviceTest") {
			dependencies {
				implementation(project(":feature:ads:data"))
				implementation(project(":feature:ads:ui"))
				implementation(project(":feature:analytics:data"))
				implementation(project(":feature:auth:data"))
				implementation(project(":feature:auth:ui"))
				implementation(project(":feature:cooking:data"))
				implementation(project(":feature:cooking:ui"))
				implementation(project(":feature:featurerequests:data"))
				implementation(project(":feature:featurerequests:ui"))
				implementation(project(":feature:home:data"))
				implementation(project(":feature:home:ui"))
				implementation(project(":feature:library:data"))
				implementation(project(":feature:library:ui"))
				implementation(project(":feature:measurement:data"))
				implementation(project(":feature:newrecipe:data"))
				implementation(project(":feature:newrecipe:ui"))
				implementation(project(":feature:onboarding:data"))
				implementation(project(":feature:onboarding:ui"))
				implementation(project(":feature:recipedetails:data"))
				implementation(project(":feature:recipedetails:ui"))
				implementation(project(":feature:review:data"))
				implementation(project(":feature:search:data"))
				implementation(project(":feature:search:ui"))
				implementation(project(":feature:settings:data"))
				implementation(project(":feature:settings:ui"))
				implementation(project(":feature:sharing:data"))
				implementation(project(":feature:subscription:data"))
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
