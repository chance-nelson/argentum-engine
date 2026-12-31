package com.wingedsheep.ai.arena

import io.kotest.core.spec.style.FunSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.TimeSource

/**
 * The match series' command-line entry point. Both modes are off unless explicitly switched on,
 * so a normal `:ai:test` run never pays for them.
 *
 * ```
 * # A series: one .dck/.json deck file per bot, N games per bot pair
 * just match-series my-decks/aggro.dck my-decks/control.json --games 10 --seed 7
 *
 * # Analyse a finished (or killed) run directory
 * just match-series-report ai/build/match-series
 * ```
 *
 * System properties (the [justfile](../../../justfile) recipes map flags onto these):
 * - `matchSeries=true` — required to run a series
 * - `matchSeriesBots` — `name=path` pairs, comma-separated; `name` optional (defaults to the
 *   file's `Name=` metadata or the file name). At least one bot; one bot plays a mirror series.
 * - `matchSeriesGames` — games per bot pair, seats swapped on odd games (default 4)
 * - `matchSeriesSeed` — base seed; game seeds derive from it, so a rerun replays exactly
 *   (default 20260101)
 * - `matchSeriesAgent` — arena agent every seat plays (default `live`, what players face)
 * - `matchSeriesVsPool=true` — candidate-vs-pool mode: every `matchSeriesBots` deck plays every
 *   `matchSeriesPool` deck, and nothing else. Seeds key on the pool deck alone, so every
 *   candidate faces the same shuffled games — the paired comparison a deck-evolution loop wants.
 * - `matchSeriesPool` — `name=path` pairs for the reference field (required in vs-pool mode)
 * - `matchSeriesMaxTurns` — turns per seat before a draw (default 50)
 * - `matchSeriesThreads` — concurrent games (default min(8, cores))
 * - `matchSeriesDir` — output directory (default `build/match-series` under `:ai`, i.e.
 *   `ai/build/match-series` from the repo root)
 * - `matchSeriesGameTimeoutSec` — per-game wall-clock cap (default 900, 0 = off). A game the cap
 *   ends is not reproducible from its seed; the run counts them.
 * - `matchSeriesReport=DIR` — instead of playing, analyse the run directory and write
 *   `analysis.json` beside its results.
 * - `matchSeriesBatchSpec=FILE` — batch mode: play a JSON spec of unrelated games (the unit a
 *   distributed client pulls from the command-and-control queue). Each game carries its own two
 *   decks (as card->count maps), seed, agent, turn cap and timeout; see docs/ai/match-series.md.
 *   A spec naming a `feedDir` starts feed mode instead: one long-lived run that plays further
 *   specs as the client drops them there.
 */
class MatchSeriesBenchmark : FunSpec({

    val runSeries = System.getProperty("matchSeries") == "true"
    val reportPath = System.getProperty("matchSeriesReport")?.takeIf { it.isNotBlank() }
    val batchSpecPath = System.getProperty("matchSeriesBatchSpec")?.takeIf { it.isNotBlank() }

    test("match series: play a deck-file series").config(
        enabled = runSeries,
        timeout = 8.hours,
    ) {
        val bots = parseBotSpecs(
            requireProperty("matchSeriesBots"),
            "matchSeriesBots is empty — supply at least one name=path deck file.",
        )
        val vsPool = System.getProperty("matchSeriesVsPool") == "true"
        val poolSpecs = if (vsPool) {
            parseBotSpecs(
                requireProperty("matchSeriesPool"),
                "vs-pool mode needs matchSeriesPool — supply at least one name=path pool deck.",
            )
        } else emptyList()
        // Names must be unique before any game is played — results attribute wins by name.
        val allNames = (bots + poolSpecs).map { it.name }
        val dupes = allNames.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        require(dupes.isEmpty()) { "Duplicate bot name(s): ${dupes.joinToString(", ")}." }

        val games = System.getProperty("matchSeriesGames")?.toIntOrNull() ?: 4
        val seed = System.getProperty("matchSeriesSeed")?.toLongOrNull() ?: 20260101L
        val agentName = System.getProperty("matchSeriesAgent") ?: "live"
        val maxTurns = System.getProperty("matchSeriesMaxTurns")?.toIntOrNull() ?: 50
        val threads = System.getProperty("matchSeriesThreads")?.toIntOrNull()
            ?: Runtime.getRuntime().availableProcessors().coerceAtMost(8)
        val outDir = File(System.getProperty("matchSeriesDir") ?: "build/match-series")
        val gameTimeout: Duration? = (System.getProperty("matchSeriesGameTimeoutSec")?.toLongOrNull()
            ?: 900L).takeIf { it > 0 }?.seconds
        ArenaAgents.resolve(agentName) // fail before the first game if the agent name is wrong

        // Load through the harness registry the games will run on, so a deck naming a card the
        // engine does not implement fails here — a configuration error, not a game result.
        val registry = harnessRegistry(com.wingedsheep.mtg.sets.MtgSetCatalog.all)
        fun loadSpecs(specs: List<BotSpec>): List<DeckList> = specs.map { spec ->
            val deck = runCatching { DeckFiles.load(registry, File(spec.path)) }.getOrElse {
                throw IllegalArgumentException("Bot \"${spec.name}\": ${it.message}", it)
            }
            // The explicit name wins over the file's metadata.
            deck.copy(name = spec.name)
        }
        val deckLists = loadSpecs(bots)
        val poolDeckLists = loadSpecs(poolSpecs)

        val config = MatchSeriesConfig(
            bots = deckLists,
            gamesPerMatchup = games,
            seed = seed,
            agentName = agentName,
            maxTurns = maxTurns,
            threads = threads,
            outDir = outDir,
            gameTimeout = gameTimeout,
            vsPool = vsPool,
            poolBots = poolDeckLists,
            effort = System.getProperty("matchSeriesEffort")?.let {
                it.toIntOrNull() ?: error("matchSeriesEffort must be an integer")
            },
            effortVersion = System.getProperty("matchSeriesEffortVersion"),
        )

        val header = buildString {
            append("=== MATCH SERIES")
            if (vsPool) append(" (vs pool)")
            append(": ")
            append(deckLists.joinToString(" / ") { "${it.name} (${it.size} cards, ${it.source.name})" })
            if (vsPool) {
                append("  vs  ")
                append(poolDeckLists.joinToString(" / ") { "${it.name} (${it.size} cards, ${it.source.name})" })
            }
            append(" ===")
        }
        println(header)
        println("  ${config.plannedGames} games (${config.matchups.size} matchups x $games), agent $agentName, " +
            "seed $seed, $threads threads, maxTurns $maxTurns, " +
            "game timeout ${gameTimeout?.inWholeSeconds ?: "off"}s")
        println("  Output: ${outDir.absolutePath}")
        println()

        val clock = TimeSource.Monotonic.markNow()
        MatchSeries.run(config) { n, total, row ->
            val f = row.split(',')
            // matchup,game,seat0Bot,seat1Bot,seed,winnerSeat,winnerBot,turns,actions,durationMs,
            // seat0Life,seat1Life,completed,illegalCount,drawReason,exception,actionStreamHash
            val summary = if (f[6].isNotEmpty()) "winner ${f[6]}" else "draw (${f[14].substringBefore('(')})"
            println("  [$n/$total] $row -> $summary  [${clock.elapsedNow().inWholeSeconds}s elapsed]")
        }

        println()
        val analysis = MatchSeriesReport.analyze(outDir)
        println(MatchSeriesReport.table(analysis))
        println()
        println("Analysis written to: ${File(outDir, MatchSeriesReport.ANALYSIS).absolutePath}")
    }

    test("match series: play a batch of unrelated games").config(
        enabled = batchSpecPath != null,
        timeout = BATCH_TEST_TIMEOUT,
    ) {
        val spec = batchJson.decodeFromString<BatchSpecFile>(File(batchSpecPath!!).readText())
        require(spec.games.isNotEmpty() || spec.feedDir != null) { "Batch spec has no games." }
        val ids = spec.games.map { it.gameId }
        require(ids.distinct().size == ids.size) { "Batch game ids must be unique: $ids" }

        val registry = harnessRegistry(com.wingedsheep.mtg.sets.MtgSetCatalog.all)
        fun deckOf(side: BatchDeckSpec): DeckList {
            val deck = DeckList(side.name, File("/virtual/${side.name}.dck"), side.cards, emptyMap())
            // Validate against the registry the games run on: a bad card name is a spec error,
            // surfaced before any game is played.
            runCatching { DeckFiles.validate(registry, deck) }.getOrElse {
                throw IllegalArgumentException("Deck \"${side.name}\": ${it.message}", it)
            }
            return deck
        }
        val defaultAgent = System.getProperty("matchSeriesAgent") ?: "live"
        ArenaAgents.resolve(defaultAgent) // fail before the first game if the agent name is wrong

        fun gameOf(g: BatchGameSpec) =
            MatchSeries.BatchGame(
                gameId = g.gameId,
                deckA = deckOf(g.deckA),
                deckB = deckOf(g.deckB),
                seed = g.seed,
                agentName = g.agent ?: defaultAgent,
                maxTurns = g.maxTurns ?: 50,
                gameTimeout = (g.timeoutSec?.seconds ?: MatchSeries.DEFAULT_GAME_TIMEOUT)
                    .takeIf { it.isPositive() },
                effort = g.effort,
                effortVersion = g.effortVersion,
            )
        val outDir = File(
            spec.outDir ?: System.getProperty("matchSeriesDir") ?: "build/match-series-batch"
        )
        val threads = spec.threads
            ?: System.getProperty("matchSeriesThreads")?.toIntOrNull()
            ?: Runtime.getRuntime().availableProcessors().coerceAtMost(8)

        if (spec.feedDir != null) {
            require(spec.games.isEmpty()) { "A feed spec takes its games from feedDir, not \"games\"." }
            println("=== MATCH SERIES FEED: $threads threads, games from ${spec.feedDir} ===")
            val played = MatchSeries.playFeed(
                feedDir = File(spec.feedDir),
                registry = registry,
                outDir = outDir,
                threads = threads,
                readFeed = { file ->
                    batchJson.decodeFromString<BatchSpecFile>(file.readText()).games.map { g ->
                        MatchSeries.FeedEntry(g.gameId, runCatching { gameOf(g).also { ArenaAgents.resolve(it.agentName) } })
                    }
                },
                clientAlive = {
                    spec.clientPid == null ||
                        ProcessHandle.of(spec.clientPid).map { it.isAlive }.orElse(false)
                },
            )
            println("Feed closed: $played games")
            return@config
        }

        val batchGames = spec.games.map(::gameOf)
        println("=== MATCH SERIES BATCH: ${batchGames.size} games, $threads threads, " +
            "default agent $defaultAgent (per-game agents win) ===")
        println("  Output: ${outDir.absolutePath}")
        println()
        val clock = TimeSource.Monotonic.markNow()
        MatchSeries.playBatch(batchGames, registry, outDir, threads) { n, total, gameId, row ->
            println("  [$n/$total] $gameId -> $row  [${clock.elapsedNow().inWholeSeconds}s elapsed]")
        }
        println()
        println("Batch complete: ${batchGames.size} games in ${clock.elapsedNow().inWholeSeconds}s")
    }

    test("match series: report").config(enabled = reportPath != null) {
        val dir = File(reportPath!!)
        val analysis = MatchSeriesReport.analyze(dir)
        println(MatchSeriesReport.table(analysis))
        println()
        println("Analysis written to: ${File(dir, MatchSeriesReport.ANALYSIS).absolutePath}")
    }
})

private data class BotSpec(val name: String, val path: String)

/** `name=path` pairs, comma-separated; the name may be omitted (the file's metadata names it). */
private fun parseBotSpecs(raw: String?, emptyMessage: String): List<BotSpec> {
    val specs = raw?.trim().orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    require(specs.isNotEmpty()) { emptyMessage }
    return specs.map { spec ->
        val eq = spec.indexOf('=')
        require(eq > 0) { "Bot spec \"$spec\" must be name=path (or just a path to a .dck/.json file)." }
        val name = spec.substring(0, eq).trim()
        val path = spec.substring(eq + 1).trim()
        require(name.isNotEmpty() && path.isNotEmpty()) { "Bot spec \"$spec\" has an empty name or path." }
        BotSpec(name, path)
    }
}

private fun requireProperty(name: String): String =
    System.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: error("Missing required system property: $name")

/** A feed run lives as long as its client keeps it (which recycles it well inside this). */
private val BATCH_TEST_TIMEOUT = 7.days

internal val batchJson = Json { ignoreUnknownKeys = true }

/** The `matchSeriesBatchSpec` file: unrelated games, each self-contained. */
@Serializable
internal data class BatchSpecFile(
    val games: List<BatchGameSpec>,
    val outDir: String? = null,
    val threads: Int? = null,
    /** Feed mode: play the specs that appear in this directory (see [MatchSeries.playFeed]). */
    val feedDir: String? = null,
    /** Feed mode: stop when this process is gone. */
    val clientPid: Long? = null,
)

@Serializable
internal data class BatchGameSpec(
    val gameId: String,
    val seed: Long,
    val deckA: BatchDeckSpec,
    val deckB: BatchDeckSpec,
    val agent: String? = null,
    val maxTurns: Int? = null,
    val timeoutSec: Long? = null,
    val effort: Int? = null,
    val effortVersion: String? = null,
)

@Serializable
internal data class BatchDeckSpec(val name: String, val cards: Map<String, Int>)
