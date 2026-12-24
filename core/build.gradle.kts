plugins { kotlin("jvm") }

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

val preview by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[preview.implementationConfigurationName].extendsFrom(configurations.implementation.get())

tasks.register<JavaExec>("generatePreview") {
    classpath = preview.runtimeClasspath
    mainClass.set("app.sway.cues.TraceKt")
    val output = layout.buildDirectory.file("preview/traces.js")
    outputs.file(output)
    args(output.get().asFile)
}
