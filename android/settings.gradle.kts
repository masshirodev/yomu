// core is plain Kotlin and holds the logic; app is what needs a phone
// (doc/ANDROID.md, "Two modules").
pluginManagement {
	repositories {
		google()
		mavenCentral()
		gradlePluginPortal()
	}
}

dependencyResolutionManagement {
	repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
	repositories {
		google()
		mavenCentral()
	}
}

rootProject.name = "yomu-android"
include(":core", ":app")
