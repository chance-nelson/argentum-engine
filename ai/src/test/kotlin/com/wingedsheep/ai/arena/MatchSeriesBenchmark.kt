package com.wingedsheep.ai.arena

import io.kotest.core.spec.style.FunSpec
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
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
 * - `matchSeriesMaxTurns` — turns per seat before a draw (default 50)
 * - `matchSeriesThreads` — concurrent games (default min(8, cores))
 * - `matchSeriesDir` — output directory (default `build/match-series` under `:ai`, i.e.
 *   `ai/build/match-series` from the repo root)
 * - `matchSeriesGameTimeoutSec` — per-game wall-clock cap (default 900, 0 = off). A game the cap
 *   ends is not reproducible from its seed; the run counts them.
 * - `matchSeriesReport=DIR` — instead of playing, analyse the run directory and write
 *   `analysis.json` beside its results.
 */
class MatchSeriesBenchmark : FunSpec({

    val runSeries = System.getProperty("matchSeries") == "true"
    val reportPath = System.getProperty("matchSeriesReport")?.takeIf { it.isNotBlank() }

    test("match series: play a deck-file series").config(
        enabled = runSeries,
        timeout = 8.hours,
    ) {
        val botSpecs = System.getProperty("matchSeriesBots")?.trim().orEmpty()
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }
        require(botSpecs.isNotEmpty()) { "matchSeriesBots is empty — supply at least one name=path deck file." }
        val bots = botSpecs.map { spec ->
            val eq = spec.indexOf('=')
            require(eq > 0) {
                "Bot spec \"$spec\" must be name=path (or just a path to a .dck/.json file)."
            }
            val name = spec.substring(0, eq).trim()
            val path = spec.substring(eq + 1).trim()
            require(name.isNotEmpty() && path.isNotEmpty()) { "Bot spec \"$spec\" has an empty name or path." }
            BotSpec(name, path)
        }
        // Names must be unique before any game is played — results attribute wins by name.
        val dupes = bots.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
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
        val deckLists = bots.map { spec ->
            val file = File(spec.path)
            val deck = runCatching { DeckFiles.load(registry, file) }.getOrElse {
                throw IllegalArgumentException("Bot \"${spec.name}\": ${it.message}", it)
            }
            // The explicit name wins over the file's metadata.
            deck.copy(name = spec.name)
        }

        val config = MatchSeriesConfig(
            bots = deckLists,
            gamesPerMatchup = games,
            seed = seed,
            agentName = agentName,
            maxTurns = maxTurns,
            threads = threads,
            outDir = outDir,
            gameTimeout = gameTimeout,
        )

        println("=== MATCH SERIES: ${deckLists.joinToString(" / ") { "${it.name} (${it.size} cards, ${it.source.name})" }} ===")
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

    test("match series: report").config(enabled = reportPath != null) {
        val dir = File(reportPath!!)
        val analysis = MatchSeriesReport.analyze(dir)
        println(MatchSeriesReport.table(analysis))
        println()
        println("Analysis written to: ${File(dir, MatchSeriesReport.ANALYSIS).absolutePath}")
    }
})

private data class BotSpec(val name: String, val path: String)
