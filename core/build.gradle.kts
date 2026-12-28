import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    `java-test-fixtures`
}

kotlin { jvmToolchain(17) }

// Android 10 lacks many calls that JDK 17 has. What goes to the phone compiles only with those of Java 8
listOf("compileKotlin", "compileTestFixturesKotlin").forEach { name ->
    tasks.named<KotlinCompile>(name) {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_1_8
            freeCompilerArgs.add("-Xjdk-release=1.8")
        }
    }
}
listOf("compileJava", "compileTestFixturesJava").forEach { name -> tasks.named<JavaCompile>(name) { options.release = 8 } }

dependencies {
    implementation(libs.kotlinx.serialization.json)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// The one copy of the game data is packed into :core. The app, the tests and :tools read it from there (spec 14.1).
tasks.processResources {
    from(layout.settingsDirectory.dir("assets/data")) { include("*.json") }
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "1g"
}
