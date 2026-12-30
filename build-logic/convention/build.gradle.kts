plugins {
    `kotlin-dsl`
    // kotlin("jvm") version "2.1.0"
}

gradlePlugin {
    plugins {
        register("tlReaders") {
            id = "tw.nekomimi.nekogram.tl-readers"
            implementationClass = "tw.nekomimi.nekogram.tlv.GenerateTlReadersPlugin"
        }
        register("telegramBuildPlugin") {
            id = "org.telegram.build-plugin"
            implementationClass = "org.telegram.plugin.TelegramBuildPlugin"
        }
        register("telegramBuildAppPlugin") {
            id = "org.telegram.build-app-plugin"
            implementationClass = "org.telegram.plugin.TelegramBuildAppPlugin"
        }
        register("tlgen") {
            id = "org.telegram.tlgen"
            implementationClass = "org.telegram.tlgen.TlgenPlugin"
        }
        register("tlMethods") {
            id = "org.telegram.tl-methods"
            implementationClass = "org.telegram.tlgen.TlMethodsPlugin"
        }
        register("schemeTests") {
            id = "org.telegram.scheme-tests"
            implementationClass = "org.telegram.schemetests.SchemeTestsPlugin"
        }
    }
}

repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
}
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    incremental = false
}

dependencies {
    compileOnly(gradleApi())
    compileOnly("com.android.tools.build:gradle:9.5.3")

    implementation("com.squareup.moshi:moshi:1.15.0")
    implementation("com.squareup.moshi:moshi-kotlin:1.15.0")
    implementation("com.github.javaparser:javaparser-core:3.25.4")
    implementation("com.squareup:kotlinpoet:1.15.0")
    implementation("com.google.code.gson:gson:2.11.0")
}
// Dev entry point for the TL code generator, runs without configuring the Android build:
// ./gradlew -p buildSrc tlgenDev -PtlgenArgs="analyze"
tasks.register<JavaExec>("tlgenDev") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("org.telegram.tlgen.TlgenCliKt")
    workingDir = rootDir.parentFile
    args = (project.findProperty("tlgenArgs") as String? ?: "").split(" ").filter { it.isNotBlank() }
    maxHeapSize = "4g"
}
