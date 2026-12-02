plugins {
	id("convention.data")
	id("convention.common-test")
}

kotlin {
	android {
		namespace = "app.purecipes.feature.ads.data"
	}

	sourceSets {
		commonMain {
			dependencies {
				api(project(":feature:ads:domain"))
			}
		}
		androidMain {
			dependencies {
				implementation(libs.googlePlay.servicesAds)
			}
		}
	}
}
