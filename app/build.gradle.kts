plugins {
    id("com.android.application")
    kotlin("android")
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

android {
    namespace = "app.sway.cues"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.sway.cues"
        minSdk = 26
        targetSdk = 35
        versionCode = 11
        versionName = "0.11"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets["main"].assets.srcDir(project(":core").layout.buildDirectory.dir("preview"))
}

tasks.named("preBuild") { dependsOn(":core:generatePreview") }

tasks.register<Sync>("preview") {
    dependsOn(":core:generatePreview")
    from(android.sourceSets["main"].assets.srcDirs)
    into(layout.buildDirectory.dir("preview"))
}

dependencies {
    implementation(project(":core"))
}
