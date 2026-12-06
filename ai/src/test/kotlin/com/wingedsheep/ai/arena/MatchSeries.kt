package com.wingedsheep.ai.arena

import com.wingedsheep.engine.core.GameEvent
import com.wingedsheep.engine.core.engineSerializersModule
import com.wingedsheep.engine.registry.CardRegistry
import com.wingedsheep.mtg.sets.MtgSetCatalog
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.BufferedWriter
import java.io.File
import java.util.Properties
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration

/**
 * What a match series run was asked to play — everything a report needs, recoverable from the
 * `run.properties` a run writes at startup (the [ArenaResultsFile] convention).
 */
data class MatchSeriesConfig(
    /** Bots in supply order; results attribute wins by these names. */
    val bots: List<DeckList>,
    /** Games per unordered bot pair (seats swapped on odd games). */
    val gamesPerMatchup: Int,
    /** Base seed. Game seeds derive from it by [seedFor] — same config, same games, always. */
    val seed: Long,
    val agentName: String,
    val maxTurns: Int,
    val threads: Int,
    val outDir: File,
    /** Wall-clock cap per game; null for none. A game the cap ends is NOT reproducible from its
     *  seed (the same trade-off the arena makes — see [TableGameRunner.play]'s `gameTimeout`). */
    val gameTimeout: Duration?,
    /**
     * Candidate-vs-pool mode: every [bots] deck plays every [poolBots] deck, and nothing else.
     * The shape a deck-evolution loop wants — each candidate measured against a fixed reference
     * field, never against its siblings. Seeds then key on the *pool* deck alone
     * ([poolSeedFor]), so every candidate faces the same shuffled games against the same
     * opponent: comparisons between candidates are paired, and seed noise cancels out.
     */
    val vsPool: Boolean = false,
    val poolBots: List<DeckList> = emptyList(),
) {
    val agent: ArenaAgent get() = ArenaAgents.resolve(agentName)

    /** Candidates first, then the pool — matchup indices address this combined list. */
    val allBots: List<DeckList> get() = bots + poolBots

    /**
     * Round robin: every unordered bot pair, in supply order (a single bot plays itself, a mirror
     * series). In [vsPool] mode: every candidate x pool deck, candidate-major.
     */
    val matchups: List<Pair<Int, Int>> = run {
        if (vsPool) {
            require(poolBots.isNotEmpty()) { "vsPool mode needs at least one pool deck." }
            (bots.indices).flatMap { i -> poolBots.indices.map { p -> i to (bots.size + p) } }
        } else {
            val n = bots.size
            if (n == 1) listOf(0 to 0) else (0 until n).flatMap { i -> (i + 1 until n).map { j -> i to j } }
        }
    }

    val plannedGames: Int get() = matchups.size * gamesPerMatchup

    /**
     * The seed of matchup [matchupIndex], game [game]. Round robin keys on both seats; vs-pool
     * keys on the *pool deck* alone, so two candidates play the same games against the same
     * opponent — the pairing an evolution loop compares fitness with.
     */
    fun seedForGame(matchupIndex: Int, game: Int): Long = if (vsPool) {
        poolSeedFor(seed, matchupIndex % poolBots.size, game)
    } else {
        val (i, j) = matchups[matchupIndex]
        seedFor(seed, i, j, game)
    }

    companion object {
        /** Injective-per-(i,j,g) derivation, so two games of one series never share a seed. */
        fun seedFor(base: Long, i: Int, j: Int, game: Int): Long =
            base * 31 + i.toLong() * 7919 + j.toLong() * 104729 + game.toLong()

        /** Vs-pool derivation: no candidate index, so every candidate meets the same games. */
        fun poolSeedFor(base: Long, poolIndex: Int, game: Int): Long =
            base * 131 + poolIndex.toLong() * 7919 + game.toLong() * 17 + 3
    }
}

/**
 * Runs a configured match series: every bot pair plays [MatchSeriesConfig.gamesPerMatchup] games
 * through [TableGameRunner] — the arena's single game loop, so stuck detection, draw taxonomy and
 * illegal-action recovery are the ones every other harness has vetted — and records, per game:
 *
 * - `games/game-<matchup>-<g>.jsonl` — **every action and decision**, serialized in full, with the
 *   AI's decision response, the engine's response events, the processor's verdict, and the setup
 *   events (shuffles, opening draws). One JSON object per line; nothing in it depends on the wall
 *   clock, so the same seed writes the same bytes — which is what `MatchSeriesTest` pins.
 * - `results.csv` — one row per finished game, appended and flushed as games complete, so a killed
 *   run keeps everything it finished (the [ArenaResultsFile] convention).
 * - `run.properties` — the config, written before the first game.
 *
 * Reproducibility rests on three legs, all already true of the arena: the engine's [GameConfig]
 * seed drives turn order, shuffles, coin flips and every "at random" choice; the AI's rollout
 * seeds derive from the root state rather than a clock; and mulligans are skipped so no decision
 * depends on information the seat order chose. A game ended by [MatchSeriesConfig.gameTimeout] is
 * the one exception, and every such game is counted in its row and in the summary.
 */
object MatchSeries {

    const val RESULTS = "results.csv"
    const val META = "run.properties"
    const val GAMES_DIR = "games"

    const val HEADER =
        "matchup,game,seat0Bot,seat1Bot,seed,winnerSeat,winnerBot,turns,actions,durationMs," +
            "seat0Life,seat1Life,completed,illegalCount,drawReason,exception,actionStreamHash"

    private val logJson = Json {
        serializersModule = engineSerializersModule
        encodeDefaults = true
        explicitNulls = false
        ignoreUnknownKeys = true
    }

    fun run(
        config: MatchSeriesConfig,
        /** Pre-built registry (tests build the full catalog once); null builds the harness one. */
        registry: CardRegistry? = null,
        onGameDone: (done: Int, total: Int, row: String) -> Unit = { _, _, _ -> },
    ) {
        val registry = registry ?: harnessRegistry(MtgSetCatalog.all)
        config.allBots.forEach { DeckFiles.validate(registry, it) }
        val nameCounts = config.allBots.groupingBy { it.name }.eachCount()
        val duplicates = nameCounts.filterValues { it > 1 }.keys
        require(duplicates.isEmpty()) {
            "Duplicate bot name(s): ${duplicates.joinToString(", ")}. " +
                "Results attribute wins by name, and two decks sharing one would merge their records."
        }

        val out = config.outDir.apply { mkdirs() }
        File(out, GAMES_DIR).mkdirs()
        writeMeta(config)
        val results = File(out, RESULTS).bufferedWriter()
        results.write(HEADER + "\n")
        results.flush()

        val pool = Executors.newFixedThreadPool(config.threads.coerceAtLeast(1))
        val done = AtomicInteger()
        try {
            val futures = mutableListOf<Future<*>>()
            for ((matchupIndex, matchup) in config.matchups.withIndex()) {
                val (i, j) = matchup
                for (g in 0 until config.gamesPerMatchup) {
                    // Seats swap on odd games: neither deck is systematically on the play.
                    val seat0 = if (g % 2 == 0) i else j
                    val seat1 = if (g % 2 == 0) j else i
                    val seed = config.seedForGame(matchupIndex, g)
                    futures.add(
                        pool.submit {
                            val row = playOneGame(config, registry, matchupIndex, seat0, seat1, seed, g)
                            synchronized(results) {
                                results.write(row + "\n")
                                results.flush()
                            }
                            val n = done.incrementAndGet()
                            onGameDone(n, config.plannedGames, row)
                        }
                    )
                }
            }
            futures.forEach { it.get() }
        } finally {
            pool.shutdown()
            results.close()
        }
    }

    /** One game, fully logged. Returns its `results.csv` row. */
    private fun playOneGame(
        config: MatchSeriesConfig,
        registry: CardRegistry,
        matchupIndex: Int,
        seat0: Int,
        seat1: Int,
        seed: Long,
        gameIndex: Int,
    ): String {
        val bot0 = config.allBots[seat0]
        val bot1 = config.allBots[seat1]
        val logName = "game-%02d-%s-vs-%s-%d.jsonl".format(
            matchupIndex, safe(bot0.name), safe(bot1.name), gameIndex
        )
        val outcome: TableGameOutcome
        val logFile = File(config.outDir, "$GAMES_DIR/$logName")
        logFile.bufferedWriter().use { writer ->
            writer.logLine(
                buildJsonObject {
                    put("type", "meta")
                    put("matchupIndex", matchupIndex)
                    put("game", gameIndex)
                    put("seed", seed)
                    putJsonObject("seat0") {
                        put("bot", bot0.name)
                        put("deckFile", bot0.source.path)
                        put("size", bot0.size)
                        put("deck", bot0.describe())
                    }
                    putJsonObject("seat1") {
                        put("bot", bot1.name)
                        put("deckFile", bot1.source.path)
                        put("size", bot1.size)
                        put("deck", bot1.describe())
                    }
                    put("agent", config.agentName)
                    put("maxTurns", config.maxTurns)
                    put("gameTimeoutSec", config.gameTimeout?.inWholeSeconds ?: 0)
                    put("mode", if (config.vsPool) "vsPool" else "roundRobin")
                }.toString()
            )
            val observer = JsonlGameLogWriter(writer, bot0.name, bot1.name)
            outcome = TableGameRunner.play(
                registry = registry,
                setup = TableSetup.HEADS_UP,
                agents = listOf(config.agent.copy(name = bot0.name), config.agent.copy(name = bot1.name)),
                decks = listOf(bot0.toDeck(), bot1.toDeck()),
                seed = seed,
                groupId = matchupIndex,
                rotation = gameIndex,
                maxTurns = config.maxTurns,
                recordActionStream = true,
                trainingObserver = observer,
                gameTimeout = config.gameTimeout,
            )
            // The end line carries no wall-clock duration — the row in results.csv does, and the
            // log itself must stay byte-identical across reruns of the same seed.
            writer.logLine(
                buildJsonObject {
                    put("type", "end")
                    put("winnerSeat", outcome.winnerSeat?.let { JsonPrimitive(it) } ?: JsonNull)
                    put("turns", outcome.turns)
                    put("actions", outcome.actions)
                    putJsonArray("life") { outcome.lifeBySeat.forEach { add(JsonPrimitive(it)) } }
                    put("completed", outcome.completed)
                    put("drawReason", outcome.drawReason)
                    outcome.exception?.let { put("exception", it) }
                    put(
                        "illegalActions",
                        outcome.illegalActions.entries.joinToString("; ") { "${it.key} x${it.value}" }
                    )
                    put("actionStreamHash", outcome.actionStreamHash ?: "")
                }.toString()
            )
        }
        val winnerBot = outcome.winnerSeat?.let { if (it == 0) bot0.name else bot1.name } ?: ""
        return listOf(
            "${safe(bot0.name)}-vs-${safe(bot1.name)}",
            gameIndex.toString(),
            quoteCsv(bot0.name), quoteCsv(bot1.name),
            seed.toString(),
            outcome.winnerSeat?.toString() ?: "",
            quoteCsv(winnerBot),
            outcome.turns.toString(),
            outcome.actions.toString(),
            outcome.durationMs.toString(),
            outcome.lifeBySeat.getOrNull(0)?.toString() ?: "",
            outcome.lifeBySeat.getOrNull(1)?.toString() ?: "",
            outcome.completed.toString(),
            outcome.illegalActions.values.sum().toString(),
            quoteCsv(outcome.drawReason),
            quoteCsv(outcome.exception ?: ""),
            outcome.actionStreamHash ?: "",
        ).joinToString(",")
    }

    private fun writeMeta(config: MatchSeriesConfig) {
        val props = Properties().apply {
            setProperty("kind", "match-series")
            setProperty("mode", if (config.vsPool) "vs-pool" else "round-robin")
            setProperty("bots", config.bots.joinToString("|") { it.name })
            setProperty("deckFiles", config.bots.joinToString("|") { it.source.path })
            if (config.vsPool) {
                setProperty("poolBots", config.poolBots.joinToString("|") { it.name })
                setProperty("poolDeckFiles", config.poolBots.joinToString("|") { it.source.path })
            }
            setProperty("gamesPerMatchup", config.gamesPerMatchup.toString())
            setProperty("seed", config.seed.toString())
            setProperty("agent", config.agentName)
            setProperty("maxTurns", config.maxTurns.toString())
            setProperty("threads", config.threads.toString())
            setProperty("gameTimeoutSec", (config.gameTimeout?.inWholeSeconds ?: 0).toString())
            setProperty("plannedGames", config.plannedGames.toString())
            setProperty("startedAtEpochMs", System.currentTimeMillis().toString())
        }
        File(config.outDir, META).outputStream().use {
            props.store(it, "match series run — see docs/ai/match-series.md")
        }
    }

    /** CSV-safe: no commas or newlines can tear the fixed-column format. */
    internal fun quoteCsv(s: String): String =
        s.replace(',', ';').replace('\n', ' ').replace('\r', ' ')

    /** File-name-safe bot name. */
    private fun safe(name: String): String =
        name.map { if (it.isLetterOrDigit() || it in "-_.") it else '_' }.joinToString("")

    private fun BufferedWriter.logLine(line: String) {
        write(line)
        write("\n")
    }

    /**
     * The per-game action log: every processed action and decision, serialized whole, plus the
     * engine's response events. Serialization failures degrade to a named stub rather than killing
     * the game — a log gap must never become a lost result.
     */
    private class JsonlGameLogWriter(
        private val writer: BufferedWriter,
        private val bot0: String,
        private val bot1: String,
    ) : ArenaTrainingObserver {
        private var seq = 0

        override fun initialized(events: List<GameEvent>) {
            writer.logLine(
                buildJsonObject {
                    put("type", "setup")
                    put("seq", ++seq)
                    putJsonArray("events") { events.forEach { add(encode(it)) } }
                }.toString()
            )
        }

        override fun processed(processed: ProcessedAction) {
            val bot = if (processed.seat == 0) bot0 else bot1
            writer.logLine(
                buildJsonObject {
                    put("type", "action")
                    put("seq", ++seq)
                    put("turn", processed.turn)
                    put("step", processed.step)
                    put("seat", processed.seat)
                    put("bot", bot)
                    put("action", processed.action?.let { encode(it) } ?: JsonNull)
                    put("decision", processed.decision?.let { encode(it) } ?: JsonNull)
                    put("response", processed.response?.let { encode(it) } ?: JsonNull)
                    put("error", processed.error?.let { JsonPrimitive(it) } ?: JsonNull)
                    putJsonArray("events") { processed.events.forEach { add(encode(it)) } }
                }.toString()
            )
        }

        /** Encode through the engine's polymorphic serializers; degrade to a named stub on failure. */
        private inline fun <reified T : Any> encode(value: T): JsonObject =
            runCatching { logJson.encodeToJsonElement(value) as JsonObject }
                .getOrElse {
                    buildJsonObject {
                        put("type", "<serialization-failed:${value::class.simpleName}>")
                        put("error", it.message ?: "")
                    }
                }
    }
}
