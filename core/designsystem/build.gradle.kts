plugins {
    alias(libs.plugins.podstash.android.library)
    alias(libs.plugins.podstash.android.compose)
    alias(libs.plugins.podstash.roborazzi)
}

dependencies {
    api(project(":core:model"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil.compose)
    implementation(libs.androidx.activity.compose)
}
