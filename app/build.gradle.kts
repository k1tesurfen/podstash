plugins {
    alias(libs.plugins.podstash.android.application)
    alias(libs.plugins.podstash.android.compose)
    alias(libs.plugins.podstash.hilt)
    alias(libs.plugins.podstash.roborazzi)
}

android {
    namespace = "app.podstash"

    defaultConfig {
        applicationId = "app.podstash"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    implementation(libs.work.runtime)
    implementation(libs.androidx.hilt.work)
    implementation(libs.media3.session)
    implementation(libs.media3.common)
    ksp(libs.androidx.hilt.compiler)
    testImplementation(project(":core:testing"))
}
