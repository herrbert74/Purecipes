package convention

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import libs
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

extensions.configure<KotlinMultiplatformExtension> {
	targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
		compileSdk {
			version = release(libs.versions.compileSdkVersion.get().toInt()) {
				minorApiLevel = libs.versions.compileSdkMinorVersion.get().toInt()
			}
		}
		minSdk = libs.versions.minSdkVersion.get().toInt()
	}
}
