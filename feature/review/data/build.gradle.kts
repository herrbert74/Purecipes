plugins {
	id("convention.data")
	id("convention.common-test")
}

kotlin {
	android {
		namespace = "app.purecipes.feature.review.data"
	}

	sourceSets {
		commonMain {
			dependencies {
				api(project(":feature:review:domain"))
				implementation(project(":shared:data"))
				implementation(libs.multiplatformSettings.noargs)
			}
		}
		androidMain {
			dependencies {
				implementation(libs.googlePlay.review)
			}
		}
	}

	compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")
}
