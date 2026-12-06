plugins {
    alias(libs.plugins.podstash.android.library)
    alias(libs.plugins.podstash.hilt)
    alias(libs.plugins.podstash.room)
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:feed"))
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    testImplementation(project(":core:testing"))
    testImplementation(libs.work.testing)
    testImplementation(libs.okhttp.mockwebserver)
}

android {
    // Room's exported schemas are needed as assets by the migration tests
    sourceSets.getByName("test").assets.srcDir("$projectDir/schemas")
}
