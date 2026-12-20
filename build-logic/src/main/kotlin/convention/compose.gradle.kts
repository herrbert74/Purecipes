package convention

import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

plugins {
	alias(libs.plugins.jetBrainsCompose)
	alias(libs.plugins.kotlin.composeCompiler)
}

extensions.configure<KotlinMultiplatformExtension> {
	sourceSets {
		androidMain.dependencies {
			implementation(libs.androidx.composeFoundationLayout)
			implementation(libs.androidx.composeFoundation)
			implementation(libs.androidx.composeMaterial3)
			api(libs.androidx.composeRuntime)
			implementation(libs.androidx.composeUiText)
			api(libs.androidx.composeUi)
			if (project.parent?.name == "shared" || project.parent?.name == "newrecipe") {
				implementation(libs.androidx.activityCompose)
			}
		}
		commonMain.dependencies {
			implementation(libs.androidx.navigation3Runtime)
			implementation(libs.jetbrains.androidXLifecycleViewmodelCompose)
			implementation(libs.jetbrains.composeFoundation)
			implementation(libs.jetbrains.composeMaterial3)
			implementation(libs.jetbrains.composeRuntime)
			implementation(libs.jetbrains.composeUi)
			implementation(libs.jetbrains.composeResources)
			implementation(libs.jetbrains.composeUiToolingPreview)
		}

		matching { it.name == "androidDeviceTest" }.all {
			dependencies {
				implementation(project.dependencies.platform(libs.androidx.composeBom))
				implementation(libs.androidx.composeUiTestManifestAndroid)
				implementation(libs.androidx.composeUiTestAccessibility)
				implementation(libs.androidx.composeUiTestJunit4Accessibility)
				implementation(libs.androidx.composeUiTestJunit4Android)
				implementation(libs.androidx.testEspresso.core)
				implementation(libs.androidx.testExtJUnit)
				implementation(libs.androidx.testRunner)
				implementation(libs.kotest.assertionsCore)
			}
		}

		matching { it.name == "androidDeviceTest" || it.name == "androidHostTest" }.all {
			val sharedUiTestDir = project.file("src/androidUiTest/kotlin")
			if (sharedUiTestDir.exists()) {
				kotlin.srcDir(sharedUiTestDir)
			}
		}

		matching { it.name == "androidHostTest" }.all {
			dependencies {
				implementation(project.dependencies.platform(libs.androidx.composeBom))
				implementation(libs.androidx.composeUiTestManifestAndroid)
				implementation(libs.androidx.composeUiTestJunit4Android)
				implementation(libs.androidx.testEspresso.core)
				implementation(libs.androidx.testExtJUnit)
				implementation(libs.kotest.assertionsCore)
				implementation(libs.robolectric)
			}
		}
	}
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
	compilerOptions.freeCompilerArgs.add("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api")
	compilerOptions.freeCompilerArgs.add("-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
	compilerOptions.freeCompilerArgs.add("-opt-in=com.mohamedrejeb.calf.ui.ExperimentalCalfUiApi")
}

tasks.configureEach {
	if (name == "copyAndroidDeviceTestComposeResourcesToAndroidAssets" ||
		name == "prepareComposeResourcesTaskForAndroidDeviceTest"
	) {
		enabled = false
	}
}

dependencies {
	add("androidRuntimeClasspath", libs.jetbrains.composeUiTooling)
}
