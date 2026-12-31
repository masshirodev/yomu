import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
	id("org.jetbrains.kotlin.jvm")
	jacoco
}

java {
	sourceCompatibility = JavaVersion.VERSION_17
	targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
	compilerOptions {
		jvmTarget.set(JvmTarget.JVM_17)
		allWarningsAsErrors.set(true)
	}
}

dependencies {
	// 13 MB, nearly all of it the dictionary. Apache 2.0; IPADIC's own terms are in its NOTICE.
	implementation("com.atilika.kuromoji:kuromoji-ipadic:0.9.0")
	// Android has its own copy.
	compileOnly("org.json:json:20240303")
	testImplementation("org.json:json:20240303")
	testImplementation(kotlin("test-junit"))
}

// The sentences yomu's reader is held to as well.
tasks.test { inputs.file("../../tests/fixtures/words.tsv") }

tasks.jacocoTestReport { dependsOn(tasks.test) }

// The floor (doc/ANDROID.md, "Tests"). Raise it, never lower it.
tasks.jacocoTestCoverageVerification {
	dependsOn(tasks.test)
	violationRules {
		rule {
			for (kind in listOf("LINE", "BRANCH", "METHOD")) {
				limit {
					counter = kind
					minimum = "0.95".toBigDecimal()
				}
			}
		}
	}
}

tasks.check { dependsOn(tasks.jacocoTestCoverageVerification) }
