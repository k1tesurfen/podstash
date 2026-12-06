plugins {
    alias(libs.plugins.podstash.android.application)
    alias(libs.plugins.podstash.android.compose)
    alias(libs.plugins.podstash.hilt)
    alias(libs.plugins.podstash.roborazzi)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.play.publisher)
}

// Release signing comes from the environment (GitHub Actions secrets); nothing secret is ever committed.
val uploadKeystore: String? = System.getenv("PODSTASH_UPLOAD_KEYSTORE")

android {
    namespace = "app.podstash"

    defaultConfig {
        applicationId = "app.podstash"
        // CI sets the version code from the run number so every upload is higher than the last
        versionCode = System.getenv("PODSTASH_VERSION_CODE")?.toInt() ?: 1
        versionName = System.getenv("PODSTASH_VERSION_NAME") ?: "0.1.0"
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (uploadKeystore != null) {
            create("upload") {
                storeFile = file(uploadKeystore)
                storePassword = System.getenv("PODSTASH_UPLOAD_STORE_PASSWORD")
                keyAlias = System.getenv("PODSTASH_UPLOAD_KEY_ALIAS")
                keyPassword = System.getenv("PODSTASH_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (uploadKeystore != null) signingConfig = signingConfigs.getByName("upload")
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
    implementation(project(":core:feed"))
    implementation(project(":core:playback"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
    implementation(libs.work.runtime)
    implementation(libs.androidx.hilt.work)
    implementation(libs.media3.session)
    implementation(libs.media3.common)
    ksp(libs.androidx.hilt.compiler)
    testImplementation(project(":core:testing"))
    testImplementation(project(":core:feed"))
}

// Gradle Play Publisher: uploads the signed bundle to the internal testing track (ARCHITECTURE.md §3).
play {
    track.set("internal")
    defaultToAppBundles.set(true)
    releaseStatus.set(com.github.triplet.gradle.androidpublisher.ReleaseStatus.COMPLETED)
    System.getenv("PODSTASH_PLAY_CREDENTIALS")?.let { serviceAccountCredentials.set(file(it)) }
}
