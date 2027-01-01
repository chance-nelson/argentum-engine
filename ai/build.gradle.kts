plugins {
    id("buildsrc.convention.kotlin-jvm")
    alias(libs.plugins.kotlinPluginSerialization)
}

// Every caller is Kotlin, so the compiler already checks nulls; the generated entry checks cost CPU on each call.
kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xno-param-assertions", "-Xno-call-assertions", "-Xno-receiver-assertions")
    }
}

dependencies {
    implementation(project(":rules-engine"))
    implementation(project(":mtg-sdk"))

    implementation(libs.bundles.kotlinxEcosystem)
    compileOnly(libs.slf4jApi)

    // slf4j is compileOnly above (the consuming runtime — game-server — supplies a binding); the
    // module's own tests exercise code paths that initialize loggers, so they need the API present.
    testImplementation(libs.slf4jApi)
    testImplementation(testFixtures(project(":rules-engine")))
    testImplementation(project(":mtg-sets"))
    testImplementation(libs.kotestRunner)
    testImplementation(libs.kotestAssertions)
    testImplementation(libs.kotestProperty)
    testImplementation(kotlin("reflect"))
}

// AI decision tests must be reproducible: `GameState.rng` seeds the rollouts and the hidden-
// information determinizations, so a scenario seeded from the clock (ScenarioTestBase's default)
// lets the same position pass on one run and fail on the next. Pin it here; a test that wants a
// particular seed still calls `withRngSeed`. Pass `-Dargentum.scenario.rngSeed=<n>` to rerun the
// suite under another seed and find assertions that only hold by luck.
tasks.withType<Test>().configureEach {
    systemProperty(
        "argentum.scenario.rngSeed",
        System.getProperty("argentum.scenario.rngSeed") ?: "1",
    )
    // The whole AI suite runs in one test JVM; at the shared 2g default it sat at the heap's edge,
    // so one more scenario-backed test class tipped it into GC thrash (property-test timeouts,
    // then OutOfMemoryError in PuzzleSuiteTest). Give it headroom.
    // A distributed worker playing many games at once raises it with `-PaiTestHeap=12g`, and can add
    // JVM flags with `-PaiTestJvmArgs="..."`.
    if (System.getProperty("eclCollect") != "true") {
        maxHeapSize = project.findProperty("aiTestHeap") as String? ?: "3g"
    }
    (project.findProperty("aiTestJvmArgs") as String?)?.split(' ')?.filter { it.isNotBlank() }?.let { jvmArgs(it) }
}

// The test classes that play whole games or read every card: a dozen of ~850, but over half the
// suite's time. CI runs them on their own runner with `-PaiTests=simulation` and everything else with
// `-PaiTests=fast`, which is defined as "not in this list", so a new or renamed class always runs in
// one of the two. Without the property, `:ai:test` runs everything.
val simulationTests = listOf(
    "arena.*",
    "assist.DraftsimAdvisorTest",
    "audit.AiCardRatingTest",
    "audit.AiReadingAuditSnapshotTest",
    "engine.HiddenIdentityRandomGamesTest",
    "engine.SealedDeckGeneratorTest",
    "engine.StaticPriorPlayoutsTest",
    "puzzles.BlockSurvivalPropertyTest",
    "puzzles.CombatTradePropertyTest",
).map { "com.wingedsheep.ai.$it" }

tasks.named<Test>("test") {
    when (val part = project.findProperty("aiTests")) {
        null -> {}
        "simulation" -> filter { simulationTests.forEach(::includeTestsMatching) }
        "fast" -> filter { simulationTests.forEach(::excludeTestsMatching) }
        else -> throw GradleException("aiTests must be 'fast' or 'simulation', not '$part'")
    }
}

providers.gradleProperty("replayRuntimeDir").orNull?.let { path ->
    val root = file(path).canonicalFile
    require(root.resolve("version.txt").readText().trim() == "REPLAY-RUNTIME-v1")
    val entries = root.resolve("classpath.tsv").readLines().map { line ->
        val parts = line.split('\t', limit = 2)
        require(parts.size == 2 && parts[0] in setOf("test", "classpath"))
        val entry = root.resolve(parts[1]).canonicalFile
        require(entry.toPath().startsWith(root.toPath()) && entry.exists())
        parts[0] to entry
    }
    require(entries.any { it.first == "test" })

    tasks.named<Test>("test") {
        classpath = files(entries.map { it.second })
        testClassesDirs = files(entries.filter { it.first == "test" }.map { it.second })
    }
}

tasks.register<Sync>("exportReplayRuntime") {
    val replayTestTask = tasks.named<Test>("test").get()
    val replayTestDirectories = replayTestTask.testClassesDirs.files.toSet()
    val replayRuntimeEntries = replayTestTask.classpath.files.mapIndexed { index, source ->
        val relative = when {
            source.extension == "jar" -> "$index/${source.name}"
            source.path.contains("/build/resources/") -> "$index/build/resources/root"
            else -> "$index/classes"
        }
        Triple(source, relative, if (source in replayTestDirectories) "test" else "classpath")
    }
    val replayRuntimeOutput = layout.buildDirectory.dir("replay-runtime").get().asFile
    dependsOn(tasks.named("testClasses"), replayTestTask.classpath)
    mustRunAfter(tasks.named("test"))
    into(replayRuntimeOutput)

    replayRuntimeEntries.forEach { (source, relative, _) ->
        from(source) {
            into(if (source.extension == "jar") relative.substringBeforeLast('/') else relative)
        }
    }

    doLast {
        replayRuntimeOutput.resolve("version.txt").writeText("REPLAY-RUNTIME-v1\n")
        replayRuntimeOutput.resolve("classpath.tsv").writeText(
            replayRuntimeEntries.filter { replayRuntimeOutput.resolve(it.second).exists() }
                .joinToString("\n", postfix = "\n") { (_, relative, kind) -> "$kind\t$relative" },
        )
    }
}
