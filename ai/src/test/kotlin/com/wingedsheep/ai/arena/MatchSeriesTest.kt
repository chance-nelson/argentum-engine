package com.wingedsheep.ai.arena

import com.wingedsheep.mtg.sets.MtgSetCatalog
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The match series' two promises, end to end on real games:
 *
 * 1. **Reproducible** — the same config replays the same games: every action log byte-identical
 *    and every results row identical but for its wall-clock duration. This is the guarantee the
 *    `actionStreamHash` in every row lets a user check on their own runs, pinned here so no
 *    change to the loop, the AI wiring, or the log writer can silently break it.
 * 2. **Analyzable** — the report reads a run directory back into per-bot records that agree with
 *    the rows they came from.
 *
 * Portal cards and the v0 agent keep it in the always-on suite: cheap games, no rollouts.
 */
class MatchSeriesTest : FunSpec({

    val registry = fullCatalogRegistry
    val json = Json { ignoreUnknownKeys = true }

    /** Two deck files in one shared directory, so two runs log the same deck paths. */
    val deckDir: File by lazy {
        val dir = Files.createTempDirectory("match-series-decks").toFile()
        val set = MtgSetCatalog.requireByCode("POR")
        val nonBasic = set.cards.filter { !it.typeLine.isBasicLand }.map { it.name }.distinct()
        require(nonBasic.size >= 16) { "POR should offer at least 16 non-basic cards, got ${nonBasic.size}" }
        fun deckFile(name: String, cards: List<String>, land: String): File {
            val counts = StringBuilder("[metadata]\nName=$name\n[Main]\n")
            cards.forEach { counts.append("2 $it\n") }
            counts.append("8 $land\n")
            dir.resolve("$name.dck").writeText(counts.toString())
            return dir.resolve("$name.dck")
        }
        val land = listOf("Forest", "Island", "Plains", "Mountain", "Swamp")
            .first { registry.value.hasCard(it) }
        val secondLand = listOf("Island", "Forest", "Swamp", "Mountain", "Plains")
            .first { registry.value.hasCard(it) && it != land }
        deckFile("aggro", nonBasic.take(8), land)
        deckFile("control", nonBasic.drop(8).take(8), secondLand)
        dir
    }

    fun config(outDir: File, seed: Long) = MatchSeriesConfig(
        bots = deckDir.listFiles()?.filter { it.extension == "dck" }!!
            .sortedBy { it.name }
            .map { DeckFiles.load(registry.value, it) },
        gamesPerMatchup = 2,
        seed = seed,
        agentName = "v0",
        // Enough turns for the 24-card decks to actually run each other out — a series where
        // every game is a maxTurns draw would compare logs but never exercise win attribution.
        maxTurns = 25,
        threads = 1,
        outDir = outDir,
        gameTimeout = null,
    )

    fun runDir(name: String): File = Files.createTempDirectory(name).toFile()

    test("matchups and seed derivation are stable for any bot count").config(timeout = 1.minutes) {
        fun cfg(botCount: Int) = MatchSeriesConfig(
            bots = List(botCount) { i ->
                DeckList("bot$i", File("bot$i.dck"), mapOf("Forest" to 1), emptyMap())
            },
            gamesPerMatchup = 3,
            seed = 5,
            agentName = "v0",
            maxTurns = 1,
            threads = 1,
            outDir = File("build/unused"),
            gameTimeout = null,
        )
        // One bot plays itself; every larger field is a full round robin, in supply order.
        cfg(1).matchups shouldBe listOf(0 to 0)
        cfg(2).matchups shouldBe listOf(0 to 1)
        cfg(3).matchups shouldBe listOf(0 to 1, 0 to 2, 1 to 2)
        cfg(4).matchups shouldBe listOf(0 to 1, 0 to 2, 0 to 3, 1 to 2, 1 to 3, 2 to 3)
        cfg(3).plannedGames shouldBe 9

        // No two games of one series share a seed.
        val seeds = (0 until 4).flatMap { i ->
            (0 until 4).flatMap { j -> (0 until 3).map { g -> MatchSeriesConfig.seedFor(5, i, j, g) } }
        }
        seeds.distinct().size shouldBe seeds.size
        // The same config derives the same seeds — the rerun needs nothing but the same flags.
        MatchSeriesConfig.seedFor(5, 2, 3, 1) shouldBe MatchSeriesConfig.seedFor(5, 2, 3, 1)
    }

    test("vs-pool mode: candidates play only the pool, on paired seeds").config(timeout = 30.minutes) {
        val aggro = deckDir.resolve("aggro.dck").let { DeckFiles.load(registry.value, it) }
        val control = deckDir.resolve("control.dck").let { DeckFiles.load(registry.value, it) }
        val pool = control.copy(name = "refpool")
        val dir = runDir("match-series-vspool")
        val cfg = MatchSeriesConfig(
            bots = listOf(aggro, control),
            gamesPerMatchup = 1,
            seed = 5,
            agentName = "v0",
            maxTurns = 25,
            threads = 1,
            outDir = dir,
            gameTimeout = null,
            vsPool = true,
            poolBots = listOf(pool),
        )
        // Every candidate x the pool — and nothing else, never candidate-vs-candidate.
        cfg.matchups shouldBe listOf(0 to 2, 1 to 2)
        cfg.plannedGames shouldBe 2
        // Pairing: the same pool deck and game index give the same seed to every candidate, so
        // both candidates face the same shuffled games; different games differ.
        cfg.seedForGame(0, 0) shouldBe cfg.seedForGame(1, 0)
        (cfg.seedForGame(0, 0) != cfg.seedForGame(0, 1)) shouldBe true

        MatchSeries.run(cfg, registry = registry.value)

        val rows = File(dir, MatchSeries.RESULTS).readLines().filter { it.isNotBlank() }.drop(1)
        rows.size shouldBe 2
        val matchups = rows.map { it.split(',')[0] }.toSortedSet()
        matchups.toList() shouldBe listOf("aggro-vs-refpool", "control-vs-refpool")
        // Both games ran on one seed — the pairing the evolution loop compares fitness with.
        rows.map { it.split(',')[4] }.distinct().size shouldBe 1

        val analysis = MatchSeriesReport.analyze(dir)
        analysis.gamesPlayed shouldBe 2
        analysis.bots.associate { it.name to it.games } shouldBe
            mapOf("aggro" to 1, "control" to 1, "refpool" to 2)
    }

    test("playBatch plays unrelated games in one JVM, logged by game id").config(timeout = 30.minutes) {
        val aggro = deckDir.resolve("aggro.dck").let { DeckFiles.load(registry.value, it) }
        val control = deckDir.resolve("control.dck").let { DeckFiles.load(registry.value, it) }

        // Three unrelated games: mirrored seats, repeated pair on a different seed, and one
        // with a per-game timeout — the shapes a distributed batch carries.
        val games = listOf(
            MatchSeries.BatchGame("batch-a", aggro, control, seed = 111, "v0", 25, null),
            MatchSeries.BatchGame("batch-b", control, aggro, seed = 222, "v0", 25, null),
            MatchSeries.BatchGame("batch-c", aggro, control, seed = 333, "v0", 25, 30.minutes),
        )
        val out = runDir("batch-out")
        val rows = MatchSeries.playBatch(games, registry.value, out, threads = 3)

        rows.size shouldBe 3
        // results.csv: header + one row per game, each on its own seed, all completed.
        val lines = File(out, "results.csv").readLines().filter { it.isNotBlank() }
        lines.size shouldBe 4
        lines.drop(1).map { it.split(',')[4] }.toSet() shouldBe setOf("111", "222", "333")
        lines.drop(1).forEach { it.split(',')[12] shouldBe "true" }
        // Logs are named by game id, so repeated pairs never overwrite each other.
        listOf("batch-a", "batch-b", "batch-c").forEach {
            File(out, MatchSeries.GAMES_DIR).resolve("$it.jsonl").exists() shouldBe true
        }
        // The pair appears twice (seats mirrored) and once reversed — three distinct games.
        rows.map { it.split(',')[0] }.toSortedSet().size shouldBe 2
        rows.map { it.split(',')[4] }.toSet().size shouldBe 3
    }

    test("playFeed plays games fed while it runs, and an invalid one fails alone").config(timeout = 30.minutes) {
        val aggro = deckDir.resolve("aggro.dck").let { DeckFiles.load(registry.value, it) }
        val control = deckDir.resolve("control.dck").let { DeckFiles.load(registry.value, it) }
        fun game(id: String) = MatchSeries.BatchGame(id, aggro, control, id.hashCode().toLong(), "v0", 25, null)

        val feed = runDir("feed-in").apply { mkdirs() }
        val out = runDir("feed-out")
        // The feed files' content is the reader's business; here each just lists game ids.
        fun drop(name: String, vararg ids: String) {
            val tmp = File(feed, "$name.tmp").apply { writeText(ids.joinToString("\n")) }
            tmp.renameTo(File(feed, "$name.json")) shouldBe true
        }
        fun finished() = File(out, MatchSeries.FINISHED).takeIf { it.exists() }?.readLines().orEmpty()
            .map { json.parseToJsonElement(it).jsonObject }

        drop("1", "feed-a", "feed-bad")
        var played = -1
        val run = thread {
            played = MatchSeries.playFeed(feed, registry.value, out, threads = 2, readFeed = { file ->
                file.readLines().map { id ->
                    MatchSeries.FeedEntry(id, runCatching { require(id != "feed-bad") { "bad deck" }; game(id) })
                }
            })
        }
        // The second drop only happens once the first has been played: same run, no restart.
        while (finished().size < 2) { run.isAlive shouldBe true; Thread.sleep(50) }
        drop("2", "feed-b")
        File(feed, MatchSeries.FEED_CLOSE).writeText("")
        run.join()

        played shouldBe 3
        val byId = finished().associateBy { it["gameId"]!!.jsonPrimitive.content }
        byId.keys shouldBe setOf("feed-a", "feed-bad", "feed-b")
        byId["feed-bad"]!!["error"]!!.jsonPrimitive.content shouldBe "bad deck"
        for (id in listOf("feed-a", "feed-b")) {
            byId[id]!!["row"]!!.jsonPrimitive.content.split(',').size shouldBe 17
            File(out, MatchSeries.GAMES_DIR).resolve("$id.jsonl").exists() shouldBe true
        }
        feed.listFiles()!!.map { it.name } shouldBe listOf(MatchSeries.FEED_CLOSE)
    }

    test("playFeed stops when its client is gone") {
        MatchSeries.playFeed(
            runDir("orphan-in"), registry.value, runDir("orphan-out"), threads = 1,
            readFeed = { emptyList() }, clientAlive = { false },
        ) shouldBe 0
    }

    test("a runaway game is judged by its own hard cap when it has one") {
        val running = mapOf(
            Thread() to MatchSeries.RunningGame("long cap", 0L, hardCapNanos = 1_000L),
            Thread() to MatchSeries.RunningGame("run-wide cap", 0L),
        )
        MatchSeries.runawayGames(running, 500L, 100L).map { it.label } shouldBe listOf("run-wide cap")
    }

    test("the same seed replays the same games — logs byte-identical, rows identical but for duration").config(
        timeout = 30.minutes,
    ) {
        val dirA = runDir("match-series-a")
        val dirB = runDir("match-series-b")
        MatchSeries.run(config(dirA, seed = 777L), registry = registry.value)
        MatchSeries.run(config(dirB, seed = 777L), registry = registry.value)

        val logsA = File(dirA, MatchSeries.GAMES_DIR).listFiles()!!.sortedBy { it.name }
        val logsB = File(dirB, MatchSeries.GAMES_DIR).listFiles()!!.sortedBy { it.name }
        logsA.map { it.name } shouldBe logsB.map { it.name }
        (logsA.isNotEmpty()) shouldBe true
        for ((a, b) in logsA.zip(logsB)) {
            withClue("log ${a.name}") { a.readText() shouldBe b.readText() }
        }

        val rowsA = File(dirA, MatchSeries.RESULTS).readLines().filter { it.isNotBlank() }
        val rowsB = File(dirB, MatchSeries.RESULTS).readLines().filter { it.isNotBlank() }
        rowsA.size shouldBe rowsB.size
        // Column 9 is durationMs — the only field allowed to differ between two runs.
        fun withoutDuration(rows: List<String>) =
            rows.drop(1).map { it.split(',').toMutableList().also { f -> f.removeAt(9) }.joinToString(",") }
        withoutDuration(rowsA) shouldBe withoutDuration(rowsB)

        // And the logs really are action logs, not empty shells.
        val lines = logsA.first().readLines().filter { it.isNotBlank() }
        json.parseToJsonElement(lines.first()).jsonObject["type"].toString() shouldBe "\"meta\""
        json.parseToJsonElement(lines.last()).jsonObject["type"].toString() shouldBe "\"end\""
        val actions = lines.count { line ->
            runCatching {
                json.parseToJsonElement(line).jsonObject["type"].toString() == "\"action\""
            }.getOrDefault(false)
        }
        (actions > 0) shouldBe true
    }

    test("a different seed plays different games").config(timeout = 30.minutes) {
        val dirA = runDir("match-series-seed-a")
        val dirC = runDir("match-series-seed-c")
        MatchSeries.run(config(dirA, seed = 1L), registry = registry.value)
        MatchSeries.run(config(dirC, seed = 2L), registry = registry.value)

        fun hashes(dir: File) = File(dir, MatchSeries.RESULTS).readLines()
            .drop(1).map { it.split(',')[16] }
        val hA = hashes(dirA)
        val hC = hashes(dirC)
        (hA.isNotEmpty()) shouldBe true
        withClue("two seeds should not replay the same games: $hA vs $hC") {
            hA.zip(hC).any { (a, c) -> a != c } shouldBe true
        }
    }

    test("the report reads a run back into per-bot records that agree with its rows").config(
        timeout = 10.minutes,
    ) {
        val dir = runDir("match-series-report")
        MatchSeries.run(config(dir, seed = 99L), registry = registry.value)

        val analysis = MatchSeriesReport.analyze(dir)
        analysis.gamesPlayed shouldBe 2
        analysis.partial shouldBe false
        analysis.bots.size shouldBe 2
        for (bot in analysis.bots) {
            withClue("bot ${bot.name}") {
                bot.games shouldBe 2
                bot.wins + bot.losses + bot.draws shouldBe bot.games
            }
        }
        // Every game is a win for one bot and a loss for the other, or a draw for both:
        // sum(wins) and sum(losses) each count decided games once, sum(draws) counts drawn
        // games twice.
        val drawnGames = analysis.bots.sumOf { it.draws } / 2
        analysis.bots.sumOf { it.wins } + drawnGames shouldBe analysis.gamesPlayed
        analysis.bots.sumOf { it.losses } shouldBe analysis.gamesPlayed - drawnGames
        // These decks run each other out well inside the cap — if they ever stop doing so, the
        // win/loss attribution above would only be tested against draws, and this says so loudly.
        (analysis.bots.sumOf { it.wins } > 0) shouldBe true
        (analysis.actionHistogram.isNotEmpty()) shouldBe true
        analysis.mismatches shouldBe emptyList<String>()

        val analysisFile = File(dir, MatchSeriesReport.ANALYSIS)
        analysisFile.isFile shouldBe true
        val parsed = json.parseToJsonElement(analysisFile.readText()).jsonObject
        parsed["gamesPlayed"].toString() shouldBe "2"

        // The printable table names both bots and carries the win-rate column.
        val table = MatchSeriesReport.table(analysis)
        table.contains("win%") shouldBe true
        analysis.bots.forEach { bot -> table.contains(bot.name) shouldBe true }
    }

    test("the watchdog labels a game whose thread ran past the hard cap, and only that one") {
        val now = 1_000_000_000_000L
        val cap = MatchSeries.HARD_CAP_GRACE_MS * 1_000_000L + 30_000_000_000_000L // 30s + grace, in nanos
        val running = mapOf(
            Thread() to MatchSeries.RunningGame("healthy game 0 (seed 7)", now - 10 * 1_000_000_000L),
            Thread() to MatchSeries.RunningGame("stuck game 1 (seed 9)", now - cap - 1),
        )
        MatchSeries.runawayLabel(running, now, cap) shouldBe "stuck game 1 (seed 9)"
        // Everything inside the cap: no runaway.
        MatchSeries.runawayLabel(running, now, cap + 1) shouldBe null
    }

    test("the watchdog draw row is a 17-field draw tied to the game's bots and seed") {
        val deckA = DeckList("g0_c00", File("g0_c00.dck"), mapOf("Forest" to 1), emptyMap())
        val deckB = DeckList("ref0", File("ref0.dck"), mapOf("Forest" to 1), emptyMap())
        val game = MatchSeries.BatchGame("g_test", deckA, deckB, seed = 987654321L, "v0", 50, 900.seconds)
        val row = MatchSeries.watchdogDrawRow(game, 961_000L)
        val f = row.split(",")
        // The server splits naively on ',' — exactly 17 fields, or the row is rejected.
        f.size shouldBe 17
        f[0] shouldBe "g0_c00-vs-ref0"          // matchup
        f[2] shouldBe "g0_c00"                  // seat0Bot
        f[3] shouldBe "ref0"                    // seat1Bot
        f[4] shouldBe "987654321"               // seed
        f[5] shouldBe ""                        // winnerSeat — nobody won
        f[6] shouldBe ""                        // winnerBot — empty => outcome draw
        f[9] shouldBe "961000"                  // durationMs
        f[12] shouldBe "false"                  // completed
        f[14] shouldBe "timeout(900s;watchdog)" // drawReason — semicolons, never a comma
    }

    test("runawayGames returns every game past the hard cap, and only those") {
        val now = 1_000_000_000_000L
        val cap = MatchSeries.HARD_CAP_GRACE_MS * 1_000_000L + 30_000_000_000_000L
        val running = mapOf(
            Thread() to MatchSeries.RunningGame("healthy 0", now - 10 * 1_000_000_000L),
            Thread() to MatchSeries.RunningGame("stuck 1", now - cap - 1),
            Thread() to MatchSeries.RunningGame("stuck 2", now - cap - 2),
        )
        MatchSeries.runawayGames(running, now, cap).map { it.label } shouldBe listOf("stuck 1", "stuck 2")
        // Raising the cap past every elapsed time leaves no runaway.
        MatchSeries.runawayGames(running, now, cap + 5).size shouldBe 0
    }

    test("the watchdog records a draw row for each runaway before halting") {
        val out = runDir("watchdog-draw")
        val results = File(out, MatchSeries.RESULTS).bufferedWriter()
        results.write(MatchSeries.HEADER + "\n")
        results.flush()
        val deckA = DeckList("g0_c00", File("g0_c00.dck"), mapOf("Forest" to 1), emptyMap())
        val deckB = DeckList("ref0", File("ref0.dck"), mapOf("Forest" to 1), emptyMap())
        val game = MatchSeries.BatchGame("g_test", deckA, deckB, seed = 42L, "v0", 50, null)
        val now = 1_000_000_000_000_000L
        // Started 960s ago and still in flight — past any 900s cap, i.e. a hung action.
        val rg = MatchSeries.RunningGame(
            "g_test (seed 42)", now - 960_000_000_000L,
            writeDrawRow = MatchSeries.drawRowWriter(game, results),
        )
        MatchSeries.recordRunawayDraws(listOf(rg), now)
        results.close()
        val lines = File(out, MatchSeries.RESULTS).readLines().filter { it.isNotBlank() }.drop(1)
        lines.size shouldBe 1
        val f = lines[0].split(",")
        f.size shouldBe 17
        f[2] shouldBe "g0_c00"                  // seat0Bot
        f[3] shouldBe "ref0"                    // seat1Bot
        f[4] shouldBe "42"                      // seed
        f[6] shouldBe ""                        // winnerBot — draw
        f[9] shouldBe "960000"                  // durationMs = elapsed (960s)
        f[14] shouldBe "timeout(900s;watchdog)"
    }
})
