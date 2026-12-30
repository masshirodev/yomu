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
	testImplementation(kotlin("test-junit"))
}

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
