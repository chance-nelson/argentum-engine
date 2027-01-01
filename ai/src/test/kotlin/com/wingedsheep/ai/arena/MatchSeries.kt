package com.wingedsheep.ai.arena

import com.wingedsheep.engine.core.GameEvent
import com.wingedsheep.ai.engine.budget.EffortBudgetPolicy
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
import java.util.Collections
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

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
    val effort: Int? = null,
    val effortVersion: String? = null,
) {
    init {
        require(effort == null || effort in 1..EffortBudgetPolicy.MAX_EFFORT) {
            "effort must be between 1 and ${EffortBudgetPolicy.MAX_EFFORT}"
        }
        require(effortVersion == null || effort != null && effortVersion == EffortBudgetPolicy.VERSION) {
            "effortVersion requires effort and must be ${EffortBudgetPolicy.VERSION}"
        }
    }

    val agent: ArenaAgent get() = ArenaAgents.resolve(agentName).let { agent ->
        effort?.let { agent.withEffort(it) } ?: agent
    }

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
        val registry = registry ?: fullCatalogRegistry.value
        config.allBots.forEach { DeckFiles.validate(registry, it) }
        val provenance = if (config.effort != null) ReplayProvenance.create(registry) else null
        val nameCounts = config.allBots.groupingBy { it.name }.eachCount()
        val duplicates = nameCounts.filterValues { it > 1 }.keys
        require(duplicates.isEmpty()) {
            "Duplicate bot name(s): ${duplicates.joinToString(", ")}. " +
                "Results attribute wins by name, and two decks sharing one would merge their records."
        }

        val out = config.outDir.apply { mkdirs() }
        File(out, GAMES_DIR).mkdirs()
        writeMeta(config, provenance)
        val results = File(out, RESULTS).bufferedWriter()
        results.write(HEADER + "\n")
        results.flush()

        val pool = Executors.newFixedThreadPool(config.threads.coerceAtLeast(1))
        val done = AtomicInteger()
        // Hard kill switch. The per-action gameTimeout check in TableGameRunner only runs
        // between actions; a single action (an AI rollout resolving a deep choice tree) can
        // burn CPU with no suspension point, and no cancellation reaches it. The watchdog
        // halts the JVM when a game thread is still alive well past its cap, so a
        // pathological game ends the run loudly instead of hanging it forever.
        val running = ConcurrentHashMap<Thread, RunningGame>()
        val watchdog = startWatchdog(config.gameTimeout, running)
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
                            val thread = Thread.currentThread()
                            val label = "${config.allBots[seat0].name}-vs-${config.allBots[seat1].name}" +
                                " game $g (seed $seed)"
                            running[thread] = RunningGame(label, System.nanoTime())
                            try {
                                val row = playOneGame(
                                    config, registry, matchupIndex, seat0, seat1, seed, g,
                                    provenance = provenance,
                                )
                                synchronized(results) {
                                    results.write(row + "\n")
                                    results.flush()
                                }
                                val n = done.incrementAndGet()
                                onGameDone(n, config.plannedGames, row)
                            } finally {
                                running.remove(thread)
                            }
                        }
                    )
                }
            }
            futures.forEach { it.get() }
        } finally {
            pool.shutdown()
            try {
                pool.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS)
            } finally {
                watchdog?.interrupt()
                results.close()
            }
        }
    }

    /**
     * A game in flight, for the runaway watchdog. [writeDrawRow], when set, records the game
     * as a draw before the watchdog halts the JVM, so the distributed client submits that row
     * instead of requeueing the unit and retrying the same hang.
     */
    internal class RunningGame(
        val label: String,
        val startedNanos: Long,
        val writeDrawRow: ((elapsedMs: Long) -> Unit)? = null,
        /** This game's own hard cap; null uses the run-wide one the watchdog was started with. */
        val hardCapNanos: Long? = null,
    )

    /** Grace past the per-game cap before a still-running game thread counts as runaway. */
    internal const val HARD_CAP_GRACE_MS = 60_000L

    private const val WATCHDOG_POLL_MS = 15_000L

    /** The per-game cap when a batch or feed spec names none. */
    internal val DEFAULT_GAME_TIMEOUT = 900.seconds

    /**
     * Pure watchdog decision (tested): every game whose thread has been running past the hard
     * cap, in iteration order. Empty when none has.
     */
    internal fun runawayGames(
        running: Map<Thread, RunningGame>,
        nowNanos: Long,
        hardCapNanos: Long,
    ): List<RunningGame> = running.entries
        .filter { nowNanos - it.value.startedNanos > (it.value.hardCapNanos ?: hardCapNanos) }
        .map { it.value }

    /** The label of the first runaway game, or null when none has (tested). */
    internal fun runawayLabel(
        running: Map<Thread, RunningGame>,
        nowNanos: Long,
        hardCapNanos: Long,
    ): String? = runawayGames(running, nowNanos, hardCapNanos).firstOrNull()?.label

    /**
     * Watches in-flight game threads and halts the JVM (exit 3) when one runs
     * HARD_CAP_GRACE_MS past its game timeout — the signature of a CPU-bound action that
     * cancellation cannot reach. Dumps every thread stack first, so the run log shows
     * exactly where the game was stuck. Returns null when no game timeout is configured
     * (nothing to enforce; the caller opted out of caps).
     */
    private fun startWatchdog(
        gameTimeout: Duration?,
        running: ConcurrentHashMap<Thread, RunningGame>,
    ): Thread? {
        val timeout = gameTimeout ?: return null
        val hardCapNanos = (timeout.inWholeMilliseconds + HARD_CAP_GRACE_MS) * 1_000_000L
        return thread(name = "match-series-watchdog", isDaemon = true) {
            while (!Thread.currentThread().isInterrupted) {
                try {
                    Thread.sleep(WATCHDOG_POLL_MS)
                } catch (_: InterruptedException) {
                    return@thread
                }
                val now = System.nanoTime()
                val runaways = runawayGames(running, now, hardCapNanos)
                if (runaways.isEmpty()) continue
                val elapsedS = running.values.maxOf { (now - it.startedNanos) / 1_000_000_000L }
                recordRunawayDraws(runaways, now)
                val label = runaways.first().label
                System.err.println(
                    "RUNAWAY-GAME: $label has been running ${elapsedS}s — past its " +
                        "${timeout.inWholeSeconds}s cap (+${HARD_CAP_GRACE_MS / 1000}s grace). " +
                        "A single action is burning CPU where cancellation cannot reach it; " +
                        "recording draw(s) and halting the run (exit 3). Thread dumps follow."
                )
                System.err.println("In-flight games: " + running.values.joinToString("; ") { it.label })
                Thread.getAllStackTraces().forEach { (t, stack) ->
                    System.err.println("--- thread ${t.name} (${t.state}) ---")
                    stack.forEach { System.err.println("    at $it") }
                }
                System.err.flush()
                Runtime.getRuntime().halt(3)
            }
        }
    }

    /**
     * One game in a heterogeneous batch: exactly which two decks meet, on which seed. The unit
     * a distributed client pulls from the command-and-control queue — games are unrelated, so
     * each carries its own settings instead of deriving them from a series.
     */
    data class BatchGame(
        val gameId: String,
        val deckA: DeckList,
        val deckB: DeckList,
        val seed: Long,
        val agentName: String,
        val maxTurns: Int,
        val gameTimeout: Duration?,
        val effort: Int? = null,
        val effortVersion: String? = null,
    )

    /**
     * Plays a batch of unrelated games in one JVM — the distributed client's work unit. Same
     * game loop ([TableGameRunner.play]) and same row/log formats as [run], so results flow
     * through the same ingestion. Games run [threads]-concurrent on a pool, each with its own
     * [MatchSeriesConfig]; logs are named by [BatchGame.gameId]. `results.csv` is appended and
     * flushed as games complete, so a killed batch keeps the games it finished. The runaway
     * watchdog applies with the batch's longest per-game cap. Returns the rows, completion order.
     */
    fun playBatch(
        games: List<BatchGame>,
        registry: CardRegistry,
        outDir: File,
        threads: Int,
        onGameDone: (done: Int, total: Int, gameId: String, row: String) -> Unit = { _, _, _, _ -> },
    ): List<String> {
        require(games.isNotEmpty()) { "A batch needs at least one game." }
        require(games.map { it.gameId }.distinct().size == games.size) { "Batch game ids must be unique." }
        games.forEach {
            singleGameConfig(it, outDir)
            if (it.effort != null) require(it.gameId.matches(Regex("[A-Za-z0-9_.-]+"))) {
                "Replay gameId must be a safe, unique log identifier."
            }
        }
        val provenance = if (games.any { it.effort != null }) ReplayProvenance.create(registry) else null
        val out = outDir.apply { mkdirs() }
        File(out, GAMES_DIR).mkdirs()
        val results = File(out, RESULTS).bufferedWriter()
        results.write(HEADER + "\n")
        results.flush()

        val pool = Executors.newFixedThreadPool(threads.coerceAtLeast(1))
        val done = AtomicInteger()
        val rows = Collections.synchronizedList(mutableListOf<String>())
        val running = ConcurrentHashMap<Thread, RunningGame>()
        // The watchdog is the hang backstop for CPU-bound actions; give it the batch's longest
        // cap so a longer-capped game is never killed early. Per-game caps still end games
        // normally at the between-action check in TableGameRunner.
        val longestCap = games.mapNotNull { it.gameTimeout }.maxOrNull()
        val watchdog = startWatchdog(longestCap, running)
        try {
            val futures = mutableListOf<Future<*>>()
            for (game in games) {
                val config = singleGameConfig(game, out)
                futures.add(
                    pool.submit {
                        val thread = Thread.currentThread()
                        running[thread] = RunningGame(
                            "${game.gameId} (seed ${game.seed})", System.nanoTime(),
                            writeDrawRow = drawRowWriter(game, results),
                        )
                        try {
                            val row = playOneGame(
                                config, registry, 0, 0, 1, game.seed, 0, logTag = game.gameId,
                                provenance = provenance,
                            )
                            synchronized(results) {
                                results.write(row + "\n")
                                results.flush()
                            }
                            rows.add(row)
                            val n = done.incrementAndGet()
                            onGameDone(n, games.size, game.gameId, row)
                        } finally {
                            running.remove(thread)
                        }
                    }
                )
            }
            futures.forEach { it.get() }
        } finally {
            pool.shutdown()
            try {
                pool.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS)
            } finally {
                watchdog?.interrupt()
                results.close()
            }
        }
        return rows
    }

    private fun singleGameConfig(game: BatchGame, out: File) = MatchSeriesConfig(
        bots = listOf(game.deckA, game.deckB),
        gamesPerMatchup = 1,
        seed = game.seed,
        agentName = game.agentName,
        maxTurns = game.maxTurns,
        threads = 1,
        outDir = out,
        gameTimeout = game.gameTimeout,
        vsPool = false,
        effort = game.effort,
        effortVersion = game.effortVersion,
    )

    /** One entry of a feed file: a game to play, or why its spec could not be turned into one. */
    class FeedEntry(val gameId: String, val game: Result<BatchGame>)

    /** Created in the feed directory by the client to end a [playFeed] run. */
    const val FEED_CLOSE = "CLOSE"

    /** Written by [playFeed]: one JSON object per finished game, `{gameId, row}` or `{gameId, error}`. */
    const val FINISHED = "finished.jsonl"

    /**
     * Batch mode without the batch boundary: plays games as they are dropped into [feedDir], in
     * one long-lived JVM, until the client creates [FEED_CLOSE] there. A distributed client can
     * then top the pool up while the slow games of an earlier batch are still running, and pays
     * for JVM startup and the card registry once rather than per batch.
     *
     * Feed files are `*.json`, consumed in name order and deleted once read; the client must
     * create them by atomic rename. Every game ends in exactly one [FINISHED] line, appended
     * after its log is closed, so a line means the game's log is complete. A game that throws or
     * has an invalid deck reports an error and costs nobody else their game.
     *
     * [clientAlive] is the orphan guard: when it turns false, nobody is left to feed the run or
     * submit its results, and it stops without waiting for games in flight. Returns the number
     * of finished games.
     */
    fun playFeed(
        feedDir: File,
        registry: CardRegistry,
        outDir: File,
        threads: Int,
        readFeed: (File) -> List<FeedEntry>,
        clientAlive: () -> Boolean = { true },
        pollMs: Long = 250,
    ): Int {
        val out = outDir.apply { mkdirs() }
        File(out, GAMES_DIR).mkdirs()
        feedDir.mkdirs()
        val finished = File(out, FINISHED).bufferedWriter()
        val done = AtomicInteger()
        fun finish(gameId: String, key: String, value: String) = synchronized(finished) {
            finished.logLine(buildJsonObject { put("gameId", gameId); put(key, value) }.toString())
            finished.flush()
            done.incrementAndGet()
        }

        val pool = Executors.newFixedThreadPool(threads.coerceAtLeast(1))
        val running = ConcurrentHashMap<Thread, RunningGame>()
        // Games arrive after the watchdog starts, so each carries its own hard cap.
        val watchdog = startWatchdog(DEFAULT_GAME_TIMEOUT, running)
        val provenance by lazy { ReplayProvenance.create(registry) }
        val acceptedReplays = ConcurrentHashMap<String, String>()

        fun play(game: BatchGame, replayHash: String?) {
            val thread = Thread.currentThread()
            running[thread] = RunningGame(
                "${game.gameId} (seed ${game.seed})", System.nanoTime(),
                writeDrawRow = { ms ->
                    if (game.effort == null) finish(game.gameId, "row", watchdogDrawRow(game, ms))
                    else finish(game.gameId, "error", "interrupted: watchdog; retry the same seed and effort")
                },
                hardCapNanos = game.gameTimeout
                    ?.let { (it.inWholeMilliseconds + HARD_CAP_GRACE_MS) * 1_000_000L }
                    ?: Long.MAX_VALUE,
            )
            try {
                val row = playOneGame(
                    singleGameConfig(game, out), registry, 0, 0, 1, game.seed, 0, logTag = game.gameId,
                    provenance = if (game.effort != null) provenance else null,
                )
                running.remove(thread) // before reporting: the watchdog must not add a second line
                finish(game.gameId, "row", row)
            } catch (e: Throwable) {
                running.remove(thread)
                if (replayHash != null) acceptedReplays.remove(game.gameId, replayHash)
                e.printStackTrace()
                finish(game.gameId, "error", e.toString())
                if (e is OutOfMemoryError) {
                    // The heap is no longer trustworthy; let the client start a fresh JVM.
                    System.err.println("OUT-OF-MEMORY in ${game.gameId}: halting the run (exit 4).")
                    Runtime.getRuntime().halt(4)
                }
            }
        }

        try {
            while (true) {
                // Look for the close marker before listing: anything fed ahead of it is then seen.
                val closing = File(feedDir, FEED_CLOSE).exists()
                val files = feedDir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedBy { it.name }
                for (file in files) {
                    for (entry in readFeed(file)) {
                        entry.game
                            .onSuccess { game ->
                                val replayHash = if (game.effort == null) null else runCatching {
                                    require(game.gameId.matches(Regex("[A-Za-z0-9_.-]+"))) {
                                        "Replay gameId must be a safe, unique log identifier."
                                    }
                                    ReplaySpec.hash(ReplaySpec.create(
                                        singleGameConfig(game, out), game.deckA, game.deckB,
                                        game.seed, provenance,
                                    ))
                                }.getOrElse {
                                    finish(game.gameId, "error", it.message ?: it.toString())
                                    return@onSuccess
                                }
                                if (replayHash != null) {
                                    val prior = acceptedReplays.putIfAbsent(game.gameId, replayHash)
                                    if (prior != null) {
                                        if (prior != replayHash) {
                                            finish(game.gameId, "error", "conflicting replay specification")
                                        }
                                        return@onSuccess
                                    }
                                }
                                pool.execute { play(game, replayHash) }
                            }
                            .onFailure { finish(entry.gameId, "error", it.message ?: it.toString()) }
                    }
                    check(file.delete()) { "Cannot delete feed file $file; it would be played again." }
                }
                if (closing) break
                if (!clientAlive()) {
                    System.err.println("The feeding client is gone — stopping.")
                    pool.shutdownNow()
                    return done.get()
                }
                Thread.sleep(pollMs)
            }
            pool.shutdown()
            pool.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS)
        } finally {
            pool.shutdown()
            watchdog?.interrupt()
        }
        return done.get()
    }

    /**
     * Record each runaway game as a draw before the watchdog halts the JVM. Otherwise the hung
     * game leaves no result row, the distributed client requeues the unit, and the same
     * deterministic hang is retried up to max_attempts times. Best effort: a failed write must
     * never prevent the halt. Extracted so a test can exercise it without halting the JVM.
     */
    internal fun recordRunawayDraws(runaways: List<RunningGame>, nowNanos: Long) {
        for (rg in runaways) {
            try {
                rg.writeDrawRow?.invoke((nowNanos - rg.startedNanos) / 1_000_000L)
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * The [RunningGame.writeDrawRow] closure [playBatch] installs for [game]: write
     * [watchdogDrawRow]'s row to the shared results writer. Extracted so a test can install the
     * same production closure.
     */
    internal fun drawRowWriter(game: BatchGame, results: BufferedWriter): (Long) -> Unit =
        { elapsedMs ->
            if (game.effort != null) {
                System.err.println("GAME-INTERRUPTED: ${game.gameId}; retry the same seed and effort")
            } else {
                val row = watchdogDrawRow(game, elapsedMs)
                synchronized(results) {
                    results.write(row + "\n")
                    results.flush()
                }
            }
        }

    /**
     * The results.csv row for a game the watchdog is about to kill mid-action. It is a draw (no
     * winner) so the distributed client submits it and the unit settles instead of being requeued
     * to retry the same hang. Turn/action counts are unknown (the action never returned), so they
     * are zero; the deck names are what the server validates the row against, and the seed ties
     * the row to its work unit. Field order matches [playOneGame]'s row and RESULT_FIELDS.
     */
    internal fun watchdogDrawRow(game: BatchGame, elapsedMs: Long): String {
        require(game.effort == null) { "A replay-mode watchdog interruption is not a game result." }

        val capS = game.gameTimeout?.inWholeSeconds ?: 900L
        return listOf(
            "${safe(game.deckA.name)}-vs-${safe(game.deckB.name)}",
            "0",
            quoteCsv(game.deckA.name),
            quoteCsv(game.deckB.name),
            game.seed.toString(),
            "",                   // winnerSeat — draw
            "",                   // winnerBot — draw
            "0",                  // turns — unknown, the action never returned
            "0",                  // actions — unknown
            elapsedMs.toString(), // durationMs
            "",                   // seat0Life — not persisted
            "",                   // seat1Life — not persisted
            "false",              // completed
            "0",                  // illegalCount
            quoteCsv("timeout(${capS}s;watchdog)"),
            "",                   // exception
            "",                   // actionStreamHash — no stream for a killed game
        ).joinToString(",")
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
        logTag: String? = null,
        provenance: ReplayProvenance? = null,
    ): String {
        val bot0 = config.allBots[seat0]
        val bot1 = config.allBots[seat1]
        val logName = logTag?.let { "${safe(it)}.jsonl" }
            ?: "game-%02d-%s-vs-%s-%d.jsonl".format(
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
                    config.effort?.let {
                        put("effort", it)
                        put("effortVersion", EffortBudgetPolicy.VERSION)
                        val spec = ReplaySpec.create(config, bot0, bot1, seed, requireNotNull(provenance))
                        put("replaySpec", spec)
                        put("replaySpecHash", ReplaySpec.hash(spec))
                    }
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
                decks = listOf(bot0, bot1).map { bot ->
                    if (config.effort == null) bot.toDeck()
                    else bot.copy(mainboard = bot.mainboard.toSortedMap()).toDeck()
                },
                seed = seed,
                groupId = matchupIndex,
                rotation = gameIndex,
                maxTurns = config.maxTurns,
                recordActionStream = true,
                trainingObserver = observer,
                gameTimeout = config.gameTimeout,
                fullReplayHashes = config.effort != null,
            )
            if (config.effort != null && (
                outcome.drawReason.startsWith(TableGameRunner.TIMEOUT_REASON) || outcome.exception != null
            )) {
                val reason = outcome.exception?.let { "engine exception: $it" } ?: "wall-clock timeout"
                throw GameAttemptInterrupted("$reason: retry the same seed and effort")
            }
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
                    outcome.finalStateHash?.let { put("finalStateHash", it) }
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

    private fun writeMeta(config: MatchSeriesConfig, provenance: ReplayProvenance?) {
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
            config.effort?.let {
                setProperty("effort", it.toString())
                setProperty("effortVersion", EffortBudgetPolicy.VERSION)
                setProperty("engineFingerprint", requireNotNull(provenance).engineFingerprint)
                setProperty("registryFingerprint", provenance.registryFingerprint)
            }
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
