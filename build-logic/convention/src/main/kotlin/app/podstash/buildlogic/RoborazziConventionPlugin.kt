package app.podstash.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType

/**
 * Roborazzi screenshot tests on Robolectric (ARCHITECTURE.md §7).
 * `./gradlew recordRoborazziDebug` records, `verifyRoborazziDebug` compares (CI).
 */
class RoborazziConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply(libs.pluginId("roborazzi"))
        tasks.withType<Test>().configureEach {
            // render through the real hardware pipeline (shadows, layers) instead of the software fallback
            systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            // Robolectric's native renderer occasionally returns empty frames late in a long JVM run:
            // a fresh JVM per test class (one class per theme) avoids that
            forkEvery = 1
        }
        dependencies {
            add("testImplementation", libs.lib("robolectric"))
            add("testImplementation", libs.lib("roborazzi"))
            add("testImplementation", libs.lib("roborazzi-compose"))
            add("testImplementation", libs.lib("roborazzi-junit-rule"))
            add("testImplementation", libs.lib("compose-ui-test-junit4"))
            add("debugImplementation", libs.lib("compose-ui-test-manifest"))
        }
    }
}
