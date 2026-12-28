plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    `java-test-fixtures`
}

kotlin { jvmToolchain(17) }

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
