package com.wingedsheep.ai.arena

import com.wingedsheep.ai.engine.budget.EffortBudgetPolicy
import com.wingedsheep.ai.insight.AiDecisionKind
import com.wingedsheep.ai.insight.AiInsightSink
import io.kotest.core.spec.style.FunSpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.lang.management.ManagementFactory
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** CALIBRATION-v1 is not the production JSONL workload or a legacy BASELINE-v1 manifest. */
class EffortCalibrationBenchmark : FunSpec({
    val specPath = System.getProperty("effortCalibrationSpec")

    test("calibrate fixed effort on supplied decks").config(enabled = !specPath.isNullOrBlank(), timeout = 8.hours) {
        val mode = System.getProperty("effortCalibrationMode") ?: "mixed"
        require(mode in setOf("legacy", "replay", "mixed"))
        val recording = System.getProperty("effortCalibrationInsights") == "true"
        require(!recording || mode == "replay") { "Recording is diagnostic, not a timed strength/rate comparison." }
        val trials = System.getProperty("effortCalibrationTrials")?.toInt() ?: 4
        require(trials in 1..1024)
        val fixture = Json.parseToJsonElement(File(specPath!!).readText())
        val spec = batchJson.decodeFromJsonElement(BatchSpecFile.serializer(), fixture)
        require(spec.games.isNotEmpty())
        val registry = fullCatalogRegistry.value
        val provenance = ReplayProvenance.create(registry)
        val out = File(System.getProperty("effortCalibrationDir") ?: "build/effort-calibration")
        out.mkdirs()
        val os = ManagementFactory.getOperatingSystemMXBean()
        val process = os as? com.sun.management.OperatingSystemMXBean

        fun play(
            game: BatchGameSpec, seed: Long, rotation: Int, assignment: Int,
            sink: AiInsightSink? = null,
        ): TableGameOutcome {
            require(game.effortVersion == null || game.effortVersion == EffortBudgetPolicy.VERSION)
            val base = ArenaAgents.resolve(game.agent ?: "live")
            val fixed = base.withEffort(requireNotNull(game.effort))
            val sides = listOf(game.deckA, game.deckB).let { if (rotation == 0) it else it.reversed() }
            val decks = sides.map { side ->
                side.cards.keys.forEach { registry.requireCard(it) }
                DeckList(side.name, File("${side.name}.inline"), side.cards.toSortedMap(), emptyMap()).toDeck()
            }
            val agents = (0..1).map { seat ->
                if (mode == "replay" || mode == "mixed" && seat == assignment) fixed else base
            }

            return TableGameRunner.play(
                registry, TableSetup.HEADS_UP, agents, decks, seed,
                groupId = 0, rotation = rotation, maxTurns = game.maxTurns ?: 50,
                gameTimeout = 15.minutes, fullReplayHashes = true,
                insightSink = sink,
            ).also {
                check(it.exception == null && !it.drawReason.startsWith(TableGameRunner.TIMEOUT_REASON)) {
                    "Interrupted calibration attempt: ${it.exception ?: it.drawReason}"
                }
            }
        }

        for (rotation in 0..1) {
            for (assignment in 0 until if (mode == "mixed") 2 else 1) {
                play(spec.games.first(), spec.games.first().seed - 1, rotation, assignment)
            }
        }

        File(out, "manifest.json").writeText(buildJsonObject {
            put("workload", "CALIBRATION-v1")
            put("mode", mode)
            put("fixture", fixture)
            put("trials", trials)
            put("seedStride", 17)
            put("warmupGames", if (mode == "mixed") 4 else 2)
            put("engineFingerprint", provenance.engineFingerprint)
            put("registryFingerprint", provenance.registryFingerprint)
            put("javaVersion", System.getProperty("java.runtime.version"))
            put("javaVendor", System.getProperty("java.vendor"))
            put("availableProcessors", Runtime.getRuntime().availableProcessors())
            put("maxHeapBytes", Runtime.getRuntime().maxMemory())
            put("jvmArgs", JsonArray(ManagementFactory.getRuntimeMXBean().inputArguments
                .filter { it.startsWith("-X") }.map(::JsonPrimitive)))
            put("gcNames", JsonArray(ManagementFactory.getGarbageCollectorMXBeans().map { JsonPrimitive(it.name) }))
            put("strictArithmetic", mode != "legacy")
            put("fullCanonicalHashes", true)
            put("fullEventLogs", false)
            put("deckMapOrdering", "card-name")
            put("diagnosticRecording", recording)
            put("osName", os.name)
            put("osArch", os.arch)
            put("loadAverageAtStart", os.systemLoadAverage)
        }.toString())

        var count = 0
        var completed = 0
        val cpuStarted = process?.processCpuTime
        val started = TimeSource.Monotonic.markNow()
        File(out, "games.jsonl").bufferedWriter().use { writer ->
            for (game in spec.games) for (trial in 0 until trials) for (rotation in 0..1) {
                val seed = game.seed + 17L * trial
                for (assignment in 0 until if (mode == "mixed") 2 else 1) {
                    var insights = 0L
                    var options = 0L
                    var combatOptions = 0L
                    val sink = if (recording) AiInsightSink { _, insight ->
                        val scored = insight.options.count { it.score != null && !it.baseline }
                        insights++
                        options += scored
                        if (insight.kind != AiDecisionKind.PRIORITY) combatOptions += scored
                    } else null
                    val result = play(game, seed, rotation, assignment, sink)
                    writer.appendLine(buildJsonObject {
                        put("fixture", game.gameId)
                        put("seed", seed)
                        put("rotation", rotation)
                        put("candidateSeat", if (mode == "mixed") assignment else null)
                        put("winnerSeat", result.winnerSeat)
                        put("completed", result.completed)
                        put("drawReason", result.drawReason)
                        put("actions", result.actions)
                        put("turns", result.turns)
                        put("durationMs", result.durationMs)
                        put("illegalActions", result.illegalActions.values.sum())
                        if (recording) {
                            put("reportedInsights", insights)
                            put("reportedScoredOptions", options)
                            put("reportedScoredCombatOptions", combatOptions)
                        }
                        put("actionStreamHash", result.actionStreamHash)
                        put("finalStateHash", result.finalStateHash)
                    }.toString())
                    writer.flush()
                    count++
                    if (result.completed) completed++
                }
            }
        }
        val elapsedMs = started.elapsedNow().inWholeMilliseconds
        File(out, "summary.json").writeText(buildJsonObject {
            put("games", count)
            put("completedGames", completed)
            put("deterministicLimitedGames", count - completed)
            put("elapsedMs", elapsedMs)
            put("processCpuNs", cpuStarted?.let { process!!.processCpuTime - it })
            put("loadAverageAtEnd", os.systemLoadAverage)
            put(if (recording) "diagnosticGamesPerHour" else "gamesPerHour",
                count * 3_600_000.0 / elapsedMs.coerceAtLeast(1))
        }.toString())
    }
})
