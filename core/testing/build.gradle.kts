plugins {
    alias(libs.plugins.podstash.android.library)
}

dependencies {
    api(project(":core:model"))
    api(libs.junit4)
    api(libs.kotlinx.coroutines.test)
    api(libs.truth)
}
