plugins {
    base
    // Kotlin is built into the Android plugin; naming it here gives every module version 2.4.21 (spec 9.3)
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

val ktlint = configurations.create("ktlint")

dependencies {
    "ktlint"(libs.ktlint.cli) {
        attributes { attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL)) }
    }
}

/**
 * ktlint on the Kotlin files of the build. It gets every file by name: given patterns it would walk through the build folders too,
 * and fail when the compiler deletes something there at the same time.
 */
fun JavaExec.ktlintOn(vararg options: String) {
    val root = layout.projectDirectory
    val files = fileTree(root) { include("*.gradle.kts", "*/*.gradle.kts", "*/src/**/*.kt") }
    inputs.files(files, ".editorconfig").withPathSensitivity(PathSensitivity.RELATIVE)
    classpath = ktlint
    mainClass = "com.pinterest.ktlint.Main"
    jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
    args("--relative", "--patterns-from-stdin=\n", *options)
    doFirst {
        // Through the standard input, because Windows takes no command as long as this
        val names = files.files.joinToString("\n") { it.relativeTo(root.asFile).invariantSeparatorsPath }
        standardInput = names.byteInputStream()
    }
}

val ktlintCheck = tasks.register<JavaExec>("ktlintCheck") {
    group = "verification"
    description = "Checks the Kotlin style (.editorconfig)."
    ktlintOn()
    val stamp = layout.buildDirectory.file("ktlint/passed")
    outputs.file(stamp)
    doLast { stamp.get().asFile.writeText("") }
}

tasks.register<JavaExec>("ktlintFormat") {
    group = "formatting"
    description = "Corrects the Kotlin style where it can."
    ktlintOn("--format")
}

val bannedCalls = tasks.register<Exec>("bannedCalls") {
    group = "verification"
    description = "Searches :core for random numbers, clocks, threads and Android code (spec 11.1)."
    // The script needs bash. CI always runs it, so a Windows computer without bash may skip it.
    val windows = providers.systemProperty("os.name").map { it.startsWith("Windows") }
    onlyIf("bash is there") { !windows.get() }
    commandLine("bash", "scripts/check-banned-calls.sh")
}

val bannedCallsTest = tasks.register<Exec>("bannedCallsTest") {
    group = "verification"
    description = "Plants banned calls and checks that the search finds each one."
    val windows = providers.systemProperty("os.name").map { it.startsWith("Windows") }
    onlyIf("bash is there") { !windows.get() }
    commandLine("bash", "scripts/test-check-banned-calls.sh")
}

tasks.check { dependsOn(ktlintCheck, bannedCalls, bannedCallsTest) }
