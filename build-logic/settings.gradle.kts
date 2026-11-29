pluginManagement {
	repositories {
		google()
		maven("https://maven-central.storage-download.googleapis.com/maven2")
		mavenCentral()
		gradlePluginPortal()
	}
}

dependencyResolutionManagement {
	@Suppress("UnstableApiUsage")
	repositories {
		maven("https://maven-central.storage-download.googleapis.com/maven2")
		mavenCentral()
		google()
	}
}

plugins {
	id("dev.panuszewski.typesafe-conventions") version "0.12.2"
}

rootProject.name = "build-logic"
