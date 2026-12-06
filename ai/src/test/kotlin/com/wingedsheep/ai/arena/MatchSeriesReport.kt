package com.wingedsheep.ai.arena

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File

/**
 * The analysis half of a match series: reads a run directory — the `results.csv` rows, the
 * `run.properties` a run writes at startup, and every `games/<name>.jsonl` action log — and answers
 * the three questions a series run is for:
 *
 * 1. **Who won how much** — per-bot games, wins, losses, draws, win rate, averaged over every
 *    seat and matchup the bot appeared in.
 * 2. **How the games went** — turns, actions, duration, illegal actions, exceptions, and the
 *    draw-reason histogram (a `maxTurns`-heavy series says the decks stall each other; a
 *    `timeout`-heavy one is machine-bound, not deck-bound).
 * 3. **What the bots actually did** — an action-type histogram across every game log, counted
 *    from the serialized actions themselves, so a deck's play pattern is readable without
 *    opening a single log by hand.
 *
 * The report works on a killed or partial run: rows are whole games only, and the header says
 * PARTIAL when the run finished fewer games than it planned. Writes `analysis.json` beside the
 * results and returns the printable table.
 */
object MatchSeriesReport {

    private val json = Json { ignoreUnknownKeys = true }

    const val ANALYSIS = "analysis.json"

    /** One bot's aggregated record over the games it appeared in. */
    data class BotStats(
        val name: String,
        val games: Int,
        val wins: Int,
        val losses: Int,
        val draws: Int,
        val avgTurns: Double,
        val avgActions: Double,
        val avgDurationMs: Long,
        val illegalActions: Int,
        val exceptions: Int,
        val timeouts: Int,
    ) {
        /** Wins as a share of games that reached a result; draws count against the bot. */
        val winRate: Double get() = if (games == 0) 0.0 else wins.toDouble() / games
    }

    /** The whole analysis of one run directory. */
    data class Analysis(
        val dir: File,
        val partial: Boolean,
        val plannedGames: Int,
        val gamesPlayed: Int,
        val bots: List<BotStats>,
        val drawReasons: Map<String, Int>,
        val actionHistogram: Map<String, Int>,
        val decisionHistogram: Map<String, Int>,
        val mismatches: List<String>,
    )

    fun analyze(dir: File): Analysis {
        val results = if (dir.isDirectory) File(dir, MatchSeries.RESULTS) else dir
        require(results.isFile) { "No ${MatchSeries.RESULTS} at ${results.path} — not a match-series run directory." }
        val runDir = results.absoluteFile.parentFile
        val props = Properties0.load(runDir)
        val rows = results.readLines().filter { it.isNotBlank() }.drop(1).mapNotNull(::parseRow)

        val planned = props.getProperty("plannedGames")?.toIntOrNull() ?: rows.size
        val bots = props.getProperty("bots")?.split('|')?.filter { it.isNotEmpty() } ?: emptyList()

        // Per-bot aggregation, keyed by the name in the row (the log is authoritative even if
        // run.properties is missing or stale).
        val byBot = LinkedHashMap<String, MutableBotAcc>()
        fun acc(name: String) = byBot.getOrPut(name) { MutableBotAcc(name) }
        for (row in rows) {
            acc(row.seat0Bot).games++
            acc(row.seat1Bot).games++
            if (row.winnerBot.isNotEmpty()) acc(row.winnerBot).wins++
            if (row.winnerBot.isEmpty()) {
                acc(row.seat0Bot).draws++
                acc(row.seat1Bot).draws++
            } else {
                // The loss belongs to the seat that did not win — not to both.
                if (row.seat0Bot != row.winnerBot) acc(row.seat0Bot).losses++
                if (row.seat1Bot != row.winnerBot) acc(row.seat1Bot).losses++
            }
            for (seat in listOf(row.seat0Bot to row, row.seat1Bot to row)) {
                val a = acc(seat.first)
                a.turns += row.turns
                a.actions += row.actions
                a.durationMs += row.durationMs
                a.illegal += row.illegalCount
                if (row.exception.isNotEmpty()) a.exceptions++
                if (row.drawReason.startsWith(TableGameRunner.TIMEOUT_REASON)) a.timeouts++
            }
        }

        val drawReasons = rows.groupingBy { row ->
            row.drawReason.substringBefore('(').ifEmpty { "completed" }
        }.eachCount().toSortedMap()

        // Action histograms from the game logs — the serialized actions themselves.
        val actionHistogram = LinkedHashMap<String, Int>()
        val decisionHistogram = LinkedHashMap<String, Int>()
        val mismatches = mutableListOf<String>()
        val gamesDir = File(runDir, MatchSeries.GAMES_DIR)
        val logFiles = gamesDir.listFiles()?.filter { it.isFile && it.name.endsWith(".jsonl") }
            ?.sortedBy { it.name } ?: emptyList()
        for (file in logFiles) {
            file.forEachLine { line ->
                if (line.isBlank()) return@forEachLine
                val obj = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull()
                if (obj == null) {
                    mismatches.add("${file.name}: unparseable log line")
                    return@forEachLine
                }
                when (obj.string("type")) {
                    "action" -> {
                        count(obj.objectOrNull("action"), actionHistogram)
                        count(obj.objectOrNull("decision"), decisionHistogram)
                    }
                    "setup", "end", "meta" -> Unit
                    else -> mismatches.add("${file.name}: unknown log line type " + obj.string("type"))
                }
            }
        }

        val botStats = byBot.values.map { it.toStats() }.sortedByDescending { it.winRate }
        val analysis = Analysis(
            dir = runDir,
            partial = rows.size < planned,
            plannedGames = planned,
            gamesPlayed = rows.size,
            bots = botStats,
            drawReasons = drawReasons,
            actionHistogram = actionHistogram.entries.sortedByDescending { it.value }
                .associate { it.toPair() },
            decisionHistogram = decisionHistogram.entries.sortedByDescending { it.value }
                .associate { it.toPair() },
            mismatches = mismatches,
        )
        writeJson(runDir, analysis)
        return analysis
    }

    /** The printable table — what the console shows and what a human reads. */
    fun table(analysis: Analysis): String = buildString {
        appendLine("=== MATCH SERIES ANALYSIS — ${analysis.dir.name} ===")
        appendLine(
            if (analysis.partial) "PARTIAL — ${analysis.gamesPlayed} of ${analysis.plannedGames} planned games finished"
            else "${analysis.gamesPlayed} games, all planned games finished"
        )
        appendLine()
        appendLine("%-24s %6s %5s %5s %5s %8s %7s %7s %8s %6s".format(
            "bot", "games", "W", "L", "D", "win%", "avgTurn", "avgAct", "avgSec", "illegal"
        ))
        for (b in analysis.bots) {
            appendLine("%-24s %6d %5d %5d %5d %7.1f%% %7.1f %7.1f %8.1f %6d".format(
                b.name, b.games, b.wins, b.losses, b.draws, b.winRate * 100,
                b.avgTurns, b.avgActions, b.avgDurationMs / 1000.0, b.illegalActions
            ))
        }
        if (analysis.drawReasons.isNotEmpty()) {
            appendLine()
            appendLine("Draw / end reasons:")
            analysis.drawReasons.entries.sortedByDescending { it.value }.forEach { (reason, count) ->
                appendLine("  %4d  %s".format(count, reason))
            }
        }
        if (analysis.actionHistogram.isNotEmpty()) {
            appendLine()
            appendLine("Actions across all game logs (top 15):")
            analysis.actionHistogram.entries.take(15).forEach { (action, count) ->
                appendLine("  %6d  %s".format(count, action))
            }
            if (analysis.decisionHistogram.isNotEmpty()) {
                appendLine()
                appendLine("Decisions answered (top 10):")
                analysis.decisionHistogram.entries.take(10).forEach { (decision, count) ->
                    appendLine("  %6d  %s".format(count, decision))
                }
            }
        }
        if (analysis.mismatches.isNotEmpty()) {
            appendLine()
            appendLine("Log mismatches (${analysis.mismatches.size}):")
            analysis.mismatches.take(10).forEach { appendLine("  $it") }
        }
    }

    private fun writeJson(dir: File, analysis: Analysis) {
        val obj = buildString {
            append("{")
            append("\"dir\":").append(analysis.dir.path.quoteForJson()).append(",")
            append("\"partial\":").append(analysis.partial).append(",")
            append("\"plannedGames\":").append(analysis.plannedGames).append(",")
            append("\"gamesPlayed\":").append(analysis.gamesPlayed).append(",")
            append("\"bots\":[")
            append(analysis.bots.joinToString(",") { b ->
                "{\"name\":${b.name.quoteForJson()},\"games\":${b.games},\"wins\":${b.wins}," +
                    "\"losses\":${b.losses},\"draws\":${b.draws},\"winRate\":${b.winRate}," +
                    "\"avgTurns\":${b.avgTurns},\"avgActions\":${b.avgActions}," +
                    "\"avgDurationMs\":${b.avgDurationMs},\"illegalActions\":${b.illegalActions}," +
                    "\"exceptions\":${b.exceptions},\"timeouts\":${b.timeouts}}"
            })
            append("],")
            append("\"drawReasons\":").append(mapToJson(analysis.drawReasons)).append(",")
            append("\"actionHistogram\":").append(mapToJson(analysis.actionHistogram)).append(",")
            append("\"decisionHistogram\":").append(mapToJson(analysis.decisionHistogram)).append(",")
            append("\"mismatches\":[").append(
                analysis.mismatches.joinToString(",") { it.quoteForJson() }
            ).append("]")
            append("}")
        }
        File(dir, MatchSeriesReport.ANALYSIS).writeText(obj)
    }

    private fun mapToJson(map: Map<String, Int>): String =
        map.entries.joinToString(",", "{", "}") { "${it.key.quoteForJson()}:${it.value}" }

    // ── results.csv rows ────────────────────────────────────────────────────────

    private data class Row(
        val matchup: String, val game: Int,
        val seat0Bot: String, val seat1Bot: String,
        val seed: Long, val winnerSeat: Int?, val winnerBot: String,
        val turns: Int, val actions: Int, val durationMs: Long,
        val seat0Life: Int, val seat1Life: Int,
        val completed: Boolean, val illegalCount: Int,
        val drawReason: String, val exception: String, val actionStreamHash: String,
    )

    private fun parseRow(line: String): Row? = runCatching {
        val f = line.split(',')
        require(f.size == MatchSeries.HEADER.split(',').size) { "expected ${MatchSeries.HEADER.split(',').size} columns, got ${f.size}" }
        Row(
            matchup = f[0], game = f[1].toInt(),
            seat0Bot = f[2], seat1Bot = f[3],
            seed = f[4].toLong(), winnerSeat = f[5].toIntOrNull(), winnerBot = f[6],
            turns = f[7].toInt(), actions = f[8].toInt(), durationMs = f[9].toLong(),
            seat0Life = f[10].toIntOrNull() ?: 0, seat1Life = f[11].toIntOrNull() ?: 0,
            completed = f[12].toBooleanStrict(), illegalCount = f[13].toInt(),
            drawReason = f[14], exception = f[15], actionStreamHash = f[16],
        )
    }.getOrNull()

    private class MutableBotAcc(val name: String) {
        var games = 0; var wins = 0; var losses = 0; var draws = 0
        var turns = 0L; var actions = 0L; var durationMs = 0L
        var illegal = 0; var exceptions = 0; var timeouts = 0
        fun toStats() = BotStats(
            name = name, games = games, wins = wins, losses = losses, draws = draws,
            avgTurns = if (games == 0) 0.0 else turns.toDouble() / games,
            avgActions = if (games == 0) 0.0 else actions.toDouble() / games,
            avgDurationMs = if (games == 0) 0L else durationMs / games,
            illegalActions = illegal, exceptions = exceptions, timeouts = timeouts,
        )
    }

    // ── small helpers ───────────────────────────────────────────────────────────

    private fun JsonObject.string(key: String): String =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: ""

    private fun JsonObject.objectOrNull(key: String): JsonObject? = this[key] as? JsonObject

    /** The action/decision kind a serialized engine object identifies by: its polymorphic "type". */
    private fun count(obj: JsonObject?, histogram: MutableMap<String, Int>) {
        if (obj == null) return
        val type = obj.string("type").ifEmpty { "<unknown>" }
        histogram[type] = (histogram[type] ?: 0) + 1
    }

    private object Properties0 {
        fun load(dir: File): java.util.Properties {
            val props = java.util.Properties()
            val meta = File(dir, MatchSeries.META)
            if (meta.isFile) meta.inputStream().use { props.load(it) }
            return props
        }
    }

    private fun String.quoteForJson(): String =
        buildString {
            append('"')
            for (c in this@quoteForJson) {
                when {
                    c == '"' -> append("\\\"")
                    c == '\\' -> append("\\\\")
                    c == '\n' -> append("\\n")
                    c == '\r' -> append("\\r")
                    c == '\t' -> append("\\t")
                    c < ' ' -> append("\\u%04x".format(c.code))
                    else -> append(c)
                }
            }
            append('"')
        }
}
