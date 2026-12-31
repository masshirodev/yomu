import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	id("com.android.application")
	id("org.jetbrains.kotlin.android")
}

fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

/*
 * The release key outlives this machine and is never in the repository: these
 * three variables are the contract (doc/ANDROID.md, "The release key").
 */
val keystore = env("YOMU_ANDROID_KEYSTORE")?.let(::file)
val keystorePassword = env("YOMU_ANDROID_KEYSTORE_PASSWORD")
val releaseAlias = env("YOMU_ANDROID_KEY_ALIAS")
val canSign = keystore?.isFile == true && keystorePassword != null && releaseAlias != null

val release: String = (findProperty("versionName") as String?) ?: "0.0.0"

/** 2027.01.05.2 is 2027010502, so a later version always installs over an earlier one. */
fun versionCodeOf(name: String): Int {
	if (name == "0.0.0") return 1
	val (year, month, day, nth) =
		Regex("""(\d{4})\.(\d{2})\.(\d{2})(?:\.(\d{1,2}))?""").matchEntire(name)?.destructured
			?: throw GradleException("versionName is YYYY.MM.DD or YYYY.MM.DD.N, not $name")
	return "$year$month$day${nth.padStart(2, '0')}".toInt()
}

android {
	namespace = "dev.masshiro.yomu"
	compileSdk = 36

	defaultConfig {
		applicationId = "dev.masshiro.yomu"
		// takeScreenshotOfWindow, which leaves yomu's own drawing out of the
		// picture, is Android 14's.
		minSdk = 34
		targetSdk = 36
		versionCode = versionCodeOf(release)
		versionName = release
		// The phone, and the emulator.
		ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
		testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
	}

	signingConfigs {
		if (canSign) {
			create("release") {
				storeFile = keystore
				storePassword = keystorePassword
				keyAlias = releaseAlias
				keyPassword = keystorePassword
			}
		}
	}

	buildTypes {
		// Beside the real one, never over it: they are signed with different keys.
		debug { applicationIdSuffix = ".debug" }
		release {
			isMinifyEnabled = false
			signingConfig = if (canSign) signingConfigs.getByName("release") else null
		}
	}

	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_17
		targetCompatibility = JavaVersion.VERSION_17
	}

	// Kuromoji's two jars carry the same two files. They ship with the app, beside
	// its NOTICE.md, which IPADIC's terms ask for.
	packaging {
		resources.pickFirsts += listOf("META-INF/LICENSE.md", "META-INF/CONTRIBUTORS.md")
	}

	lint {
		warningsAsErrors = true
		// These two say a newer version exists, so a build that passed yesterday
		// would fail today with nothing changed.
		disable += listOf("GradleDependency", "AndroidGradlePluginVersion", "OldTargetApi")
		// ML Kit brings AndroidX with it; the app itself keeps to the platform.
		disable += "UseKtx"
	}
}

kotlin {
	compilerOptions {
		jvmTarget.set(JvmTarget.JVM_17)
		allWarningsAsErrors.set(true)
	}
}

dependencies {
	implementation(project(":core"))
	// The bundled reader: it works offline and no picture leaves the phone.
	implementation("com.google.mlkit:text-recognition-japanese:16.0.1")

	androidTestImplementation("androidx.test:runner:1.6.2")
	androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
