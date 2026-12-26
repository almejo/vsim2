// Test helpers other modules reuse (DocumentFixtures, ExampleDefinitions) live in src/testFixtures.
plugins {
    `java-test-fixtures`
}

dependencies {
    implementation(libs.jackson.databind)
    implementation(libs.slf4j.api)
    runtimeOnly(libs.logback.classic)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly(libs.junit.launcher)
}

// The app version (from the root build) as a resource, so a saved file can say which VSim wrote it.
val generateVersionResource = tasks.register("generateVersionResource") {
    val versionText = project.version.toString()
    val outputDirectory = layout.buildDirectory.dir("generated/resources/version")
    inputs.property("version", versionText)
    outputs.dir(outputDirectory)
    doLast {
        val file = outputDirectory.get().file("cl/almejo/vsim/core/version.properties").asFile
        file.parentFile.mkdirs()
        file.writeText("version=$versionText\n")
    }
}

sourceSets.named("main") {
    resources.srcDir(generateVersionResource)
}

// The test tools driven by an environment variable (regenerate the bundled examples, migrate files, write the gate
// showcase, write the class circuits) work as a side effect: with one of them set the test task runs every time, never
// UP-TO-DATE.
tasks.named<Test>("test") {
    // SourceRulesTest (dangling and self-pointing Javadoc) reads src/main/java of the four modules from disk, so a change
    // in any of them must rerun core's tests: they are declared as inputs.
    val moduleNames = listOf("core", "automation", "mcp", "ui")
    inputs.files(moduleNames.map { moduleName ->
        fileTree(rootProject.layout.projectDirectory.dir("$moduleName/src/main/java")) { include("**/*.java") }
    }).withPropertyName("allMainSources").withPathSensitivity(PathSensitivity.RELATIVE)
    // The CPU made of parts compares more cases with this variable, so the short run does not stand for the whole one.
    inputs.property("sm83Full", System.getenv("VSIM_SM83_FULL") != null)
    val toolVariables = listOf("VSIM_WRITE_BUNDLED", "VSIM_MIGRATE_PATHS", "VSIM_WRITE_SHOWCASE",
        "VSIM_WRITE_PARTS_SHOWCASE")
    if (toolVariables.any { variable -> System.getenv(variable) != null }) {
        outputs.upToDateWhen { false }
    }
    // The local run against a real Logisim file that cannot be in the repository (LogisimSampleTest): pass its path
    // with -Dvsim.logisim.sample=…; the test prints its report, so it always runs and shows its output.
    val logisimSample = System.getProperty("vsim.logisim.sample")
    if (logisimSample != null) {
        systemProperty("vsim.logisim.sample", logisimSample)
        // Optional: Logisim's own dump of that file (every end's place), to check LogisimEnds against it.
        System.getProperty("vsim.logisim.sampleDump")?.let { systemProperty("vsim.logisim.sampleDump", it) }
        // Optional: where LogisimImporterSampleTest saves the imported circuit (never inside the repository).
        System.getProperty("vsim.logisim.sampleOutput")?.let { systemProperty("vsim.logisim.sampleOutput", it) }
        // Optional: where LogisimExporterSampleTest writes the sample exported back to Logisim (never in the repository).
        System.getProperty("vsim.logisim.exportOutput")?.let { systemProperty("vsim.logisim.exportOutput", it) }
        testLogging.showStandardStreams = true
        outputs.upToDateWhen { false }
    }
}

// The measurement of the history of «volver atrás» (HistoryMeasurementTest, tag «measurement», left out of `test`):
// run it alone on a quiet machine, `./gradlew :core:measureHistory`; it prints markdown tables.
tasks.register<Test>("measureHistory") {
    description = "Measures the cost of the history (bytes per step, photo and rewind times, forward slowdown)."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform { includeTags("measurement") }
    maxHeapSize = "3g"
    maxParallelForks = 1
    testLogging.showStandardStreams = true
    // -PmeasureOnly=big measures only the subjects whose name contains it
    systemProperty("vsim.measure.only", providers.gradleProperty("measureOnly").getOrElse(""))
    // -PmeasureCircuit=<path to a .vsim> (-PmeasureCycles=N, -PmeasureRepetitions=N, -PmeasureHeap=6g): the file case
    systemProperty("vsim.measure.circuit", providers.gradleProperty("measureCircuit").getOrElse(""))
    systemProperty("vsim.measure.cycles", providers.gradleProperty("measureCycles").getOrElse("1000"))
    systemProperty("vsim.measure.repetitions", providers.gradleProperty("measureRepetitions").getOrElse("3"))
    maxHeapSize = providers.gradleProperty("measureHeap").getOrElse("3g")
    outputs.upToDateWhen { false }
}
