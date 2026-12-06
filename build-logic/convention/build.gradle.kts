plugins {
    `kotlin-dsl`
}

group = "app.podstash.buildlogic"

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget(libs.versions.jvmTarget.get())) }
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.room.gradlePlugin)
    compileOnly(libs.roborazzi.gradlePlugin)
    implementation(libs.detekt.gradlePlugin)
    implementation(libs.ktlint.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "podstash.android.application"
            implementationClass = "app.podstash.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "podstash.android.library"
            implementationClass = "app.podstash.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "podstash.android.compose"
            implementationClass = "app.podstash.buildlogic.AndroidComposeConventionPlugin"
        }
        register("jvmLibrary") {
            id = "podstash.jvm.library"
            implementationClass = "app.podstash.buildlogic.JvmLibraryConventionPlugin"
        }
        register("hilt") {
            id = "podstash.hilt"
            implementationClass = "app.podstash.buildlogic.HiltConventionPlugin"
        }
        register("room") {
            id = "podstash.room"
            implementationClass = "app.podstash.buildlogic.RoomConventionPlugin"
        }
        register("roborazzi") {
            id = "podstash.roborazzi"
            implementationClass = "app.podstash.buildlogic.RoborazziConventionPlugin"
        }
    }
}

java {
    sourceCompatibility = JavaVersion.toVersion(libs.versions.jvmTarget.get())
    targetCompatibility = JavaVersion.toVersion(libs.versions.jvmTarget.get())
}
