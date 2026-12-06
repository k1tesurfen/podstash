package app.podstash.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

/** Shared Android settings for every Android module (ARCHITECTURE.md §2: minSdk 33, latest compile/target SDK). */
internal fun Project.configureAndroidCommon(extension: CommonExtension) {
    extension.apply {
        compileSdk {
            version = release(libs.version("compileSdk").toInt()) {
                minorApiLevel = libs.version("compileSdkMinor").toInt()
            }
        }
        defaultConfig.minSdk = libs.version("minSdk").toInt()
        compileOptions.sourceCompatibility = javaVersion()
        compileOptions.targetCompatibility = javaVersion()
        testOptions.unitTests.isIncludeAndroidResources = true
        testOptions.unitTests.isReturnDefaultValues = false
        lint.abortOnError = true
        lint.warningsAsErrors = false
        lint.checkDependencies = false
        lint.lintConfig = rootProject.file("config/lint/lint.xml")
    }
    configureKotlin()
    configureTests()
}

/** Modules get their tests milestone by milestone; an empty test task must not fail the build. */
internal fun Project.configureTests() {
    tasks.withType<Test>().configureEach {
        failOnNoDiscoveredTests.set(false)
        maxHeapSize = "2g"
        // a hung test (e.g. waiting on a mock server) must fail instead of blocking CI
        timeout.set(java.time.Duration.ofMinutes(10))
    }
}

internal fun Project.javaVersion(): JavaVersion = JavaVersion.toVersion(libs.version("jvmTarget"))

internal fun Project.configureKotlin() {
    tasks.withType<KotlinJvmCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.fromTarget(libs.version("jvmTarget")))
            allWarningsAsErrors.set(false)
            freeCompilerArgs.addAll(
                "-opt-in=kotlin.RequiresOptIn",
            )
        }
    }
}
