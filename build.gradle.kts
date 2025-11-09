plugins {
    // keep the alias if you're using the version catalog (libs.versions.toml)
    alias(libs.plugins.android.application) apply false

    // Kotlin DSL syntax to add Google Services plugin for Firebase
    id("com.google.gms.google-services") version "4.4.0" apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.buildDir)
}