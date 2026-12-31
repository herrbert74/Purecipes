plugins {
	id("convention.kmp")
}

kotlin {
	android {
		namespace = "app.purecipes.shared.testfixtures"
	}

	sourceSets {
		androidMain {
			dependencies {
				implementation(project.dependencies.platform(libs.androidx.composeBom))
				implementation(libs.androidx.composeUiTest)
				implementation(libs.androidx.composeUiTestAccessibilityAndroid)
				implementation(libs.androidx.composeUiTestJunit4AccessibilityAndroid)
				implementation(libs.dejavu)
				compileOnly(libs.hamcrest)
			}
		}
		commonMain {
			dependencies {
				api(project(":base:kotlin"))
				api(project(":feature:analytics:domain"))
				api(project(":feature:auth:domain"))
				api(project(":feature:cooking:domain"))
				api(project(":feature:featurerequests:domain"))
				api(project(":feature:library:domain"))
				api(project(":feature:newrecipe:domain"))
				api(project(":feature:onboarding:domain"))
				api(project(":feature:recipedetails:domain"))
				api(project(":feature:review:domain"))
				api(project(":feature:home:domain"))
				api(project(":feature:search:domain"))
				api(project(":feature:sharing:domain"))
				api(project(":feature:subscription:domain"))
				api(project(":feature:measurement:domain"))
				api(project(":shared:domain"))
				implementation(libs.kotlinResult.result)
				implementation(libs.kotlinx.coroutinesCore)
				implementation(libs.kotlinx.coroutinesTest)
			}
		}
	}
}
