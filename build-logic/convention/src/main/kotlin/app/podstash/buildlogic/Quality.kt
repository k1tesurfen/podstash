package app.podstash.buildlogic

import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.jlleitschuh.gradle.ktlint.KtlintExtension

/**
 * Applied to every module by the convention plugins:
 * - the "no Material" dependency guard (ARCHITECTURE.md §3, §7),
 * - ktlint (formatting) and detekt (static analysis).
 */
internal fun Project.configureQuality() {
    configureNoMaterialGuard()
    configureKtlint()
    configureDetekt()
}

/**
 * Registers `checkNoMaterial` and hooks it into `preBuild` (Android) / `classes` (JVM) and `check`, so every build
 * fails as soon as any `androidx.compose.material*` artifact is resolved, directly or transitively, in any
 * resolvable classpath of any module. BOM constraints don't count: only artifacts that actually end up on a classpath.
 */
internal fun Project.configureNoMaterialGuard() {
    val modulePath = path
    val guard = tasks.register<NoMaterialGuardTask>("checkNoMaterial") {
        group = "verification"
        description = "Fails if any androidx.compose.material* artifact is on a classpath (ARCHITECTURE.md §3)."
        projectPath.set(modulePath)
    }
    configurations
        .matching { it.isCanBeResolved && (it.name.endsWith("RuntimeClasspath") || it.name.endsWith("CompileClasspath")) }
        .configureEach {
            val configurationName = name
            val root = incoming.resolutionResult.rootComponent
            guard.configure { roots.put(configurationName, root) }
        }
    tasks.matching { it.name == "preBuild" || it.name == "check" || it.name == "classes" }.configureEach {
        dependsOn(guard)
    }
}

abstract class NoMaterialGuardTask : DefaultTask() {
    @get:Input
    abstract val projectPath: Property<String>

    @get:Input
    abstract val roots: MapProperty<String, ResolvedComponentResult>

    @TaskAction
    fun check() {
        val offenders = sortedSetOf<String>()
        roots.get().forEach { (configuration, root) ->
            val seen = HashSet<ResolvedComponentResult>()
            val stack = ArrayDeque(listOf(root))
            while (stack.isNotEmpty()) {
                val component = stack.removeLast()
                if (!seen.add(component)) continue
                val id = component.moduleVersion
                if (id != null && id.group.startsWith(FORBIDDEN_GROUP_PREFIX)) {
                    offenders += "${id.group}:${id.name}:${id.version} ($configuration)"
                }
                component.dependencies.filterIsInstance<ResolvedDependencyResult>()
                    .filterNot { it.isConstraint }
                    .forEach { stack.addLast(it.selected) }
            }
        }
        if (offenders.isNotEmpty()) {
            throw GradleException(
                "Material is forbidden in podstash (ARCHITECTURE.md §3). Found in ${projectPath.get()}:\n  " +
                    offenders.joinToString("\n  ") + "\nUse :core:designsystem components instead.",
            )
        }
    }
}

private const val FORBIDDEN_GROUP_PREFIX = "androidx.compose.material"

private fun Project.configureKtlint() {
    pluginManager.apply(libs.pluginId("ktlint"))
    extensions.configure<KtlintExtension> {
        version.set(libs.version("ktlint"))
        android.set(true)
        filter {
            exclude { it.file.path.contains("/build/") }
        }
    }
}

private fun Project.configureDetekt() {
    pluginManager.apply(libs.pluginId("detekt"))
    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        parallel = true
    }
    // detekt 1.23.x embeds the Kotlin 2.0 compiler; keep its own classpath on that version
    // so the project's newer Kotlin Gradle plugin doesn't upgrade it underneath.
    configurations.matching { it.name == "detekt" }.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.jetbrains.kotlin") useVersion(libs.version("detektKotlin"))
        }
    }
    tasks.withType<Detekt>().configureEach {
        jvmTarget = libs.version("jvmTarget")
        exclude("**/build/**")
        reports {
            html.required.set(true)
            sarif.required.set(true)
            xml.required.set(false)
            txt.required.set(false)
            md.required.set(false)
        }
    }
}
