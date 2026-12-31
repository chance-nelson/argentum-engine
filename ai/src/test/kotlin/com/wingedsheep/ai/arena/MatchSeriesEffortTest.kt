package com.wingedsheep.ai.arena

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.io.BufferedWriter
import java.io.File
import java.io.StringWriter
import java.nio.file.Files
import java.util.concurrent.ExecutionException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class MatchSeriesEffortTest : FunSpec({
    val registry = fullCatalogRegistry
    val a = DeckList(
        "a", File("/fixtures/a.dck"),
        linkedMapOf("Forest" to 20, "Grizzly Bears" to 8, "Giant Growth" to 4), emptyMap(),
    )
    val b = a.copy(name = "b", source = File("/fixtures/b.dck"))

    fun game(id: String, seed: Long) =
        MatchSeries.BatchGame(id, a, b, seed, "live", 6, null, effort = 16)

    val dirs = mutableListOf<File>()
    fun out() = Files.createTempDirectory("match-effort").toFile().also { dirs += it }
    fun normalized(row: String) = row.split(',').toMutableList().also { it[9] = "duration" }

    afterSpec { dirs.forEach { it.deleteRecursively() } }

    test("LIVE effort replays identical streams after game and card-map order changes").config(timeout = 10.minutes) {
        val games = listOf(game("one", 111), game("two", 222))
        val first = out()
        val second = out()
        val original = MatchSeries.playBatch(games, registry.value, first, threads = 1)
        val reordered = games.reversed().map { game ->
            game.copy(
                deckA = game.deckA.copy(mainboard = game.deckA.mainboard.entries.reversed()
                    .associate { it.toPair() }),
                deckB = game.deckB.copy(mainboard = game.deckB.mainboard.entries.reversed()
                    .associate { it.toPair() }),
            )
        }
        val replay = MatchSeries.playBatch(reordered, registry.value, second, threads = 2)

        original.map(::normalized).sortedBy { it[4] } shouldBe
            replay.map(::normalized).sortedBy { it[4] }

        for (game in games) {
            File(first, "${MatchSeries.GAMES_DIR}/${game.gameId}.jsonl").readText() shouldBe
                File(second, "${MatchSeries.GAMES_DIR}/${game.gameId}.jsonl").readText()
        }
        original.forEach { row ->
            row.split(',')[15] shouldBe ""
            row.split(',')[13] shouldBe "0"
            row.split(',')[16].length shouldBe 64
        }
        val log = File(first, "${MatchSeries.GAMES_DIR}/one.jsonl").readLines()
            .map { Json.parseToJsonElement(it).jsonObject }
        val meta = log.first()
        ReplaySpec.hash(meta.getValue("replaySpec")) shouldBe meta.getValue("replaySpecHash").jsonPrimitive.content
        log.last().getValue("finalStateHash").jsonPrimitive.content.length shouldBe 64
    }

    test("replay identity ignores machine guard and paths but distinguishes seed and effort") {
        val base = game("identity", 111)
        fun spec(game: MatchSeries.BatchGame) = ReplaySpec.create(
            MatchSeriesConfig(
                listOf(game.deckA, game.deckB), 1, game.seed, game.agentName, game.maxTurns,
                1, File("unused"), game.gameTimeout, effort = game.effort,
            ), game.deckA, game.deckB, game.seed, ReplayProvenance("build", "cards"),
        )
        val identity = ReplaySpec.hash(spec(base))
        ReplaySpec.hash(spec(base.copy(gameTimeout = 1.minutes,
            deckA = base.deckA.copy(source = File("/different/path"))))) shouldBe identity
        (ReplaySpec.hash(spec(base.copy(seed = 112))) != identity) shouldBe true
        (ReplaySpec.hash(spec(base.copy(effort = 32))) != identity) shouldBe true
    }

    test("feed retries are idempotent and conflicting specs cannot overwrite a replay").config(timeout = 10.minutes) {
        val feed = out()
        val results = out()
        val base = game("duplicate", 111)
        File(feed, "1.json").writeText("")
        File(feed, MatchSeries.FEED_CLOSE).writeText("")
        val done = MatchSeries.playFeed(
            feed, registry.value, results, threads = 2,
            readFeed = { listOf(base, base, base.copy(seed = 222))
                .map { MatchSeries.FeedEntry(it.gameId, Result.success(it)) } },
        )
        val entries = File(results, MatchSeries.FINISHED).readLines()
            .map { Json.parseToJsonElement(it).jsonObject }
        done shouldBe 2
        entries.count { "row" in it } shouldBe 1
        entries.count { it["error"]?.jsonPrimitive?.content == "conflicting replay specification" } shouldBe 1
    }

    test("replay timeout is a non-final attempt with no result row") {
        val dir = out()
        val error = shouldThrow<ExecutionException> {
            MatchSeries.playBatch(
                listOf(game("interrupted", 333).copy(gameTimeout = Duration.ZERO)),
                registry.value, dir, threads = 1,
            )
        }

        (error.cause is GameAttemptInterrupted) shouldBe true
        File(dir, MatchSeries.RESULTS).readLines() shouldBe listOf(MatchSeries.HEADER)
        File(dir, "${MatchSeries.GAMES_DIR}/interrupted.jsonl").readText()
            .contains("\"type\":\"end\"") shouldBe false
    }

    test("replay watchdog cannot manufacture a draw result") {
        val game = game("watchdog", 444)
        shouldThrow<IllegalArgumentException> { MatchSeries.watchdogDrawRow(game, 1_000_000) }
        val text = StringWriter()
        val writer = BufferedWriter(text)

        MatchSeries.drawRowWriter(game, writer)(1_000_000)
        writer.flush()
        text.toString() shouldBe ""
    }

    test("unknown effort versions and invalid effort do not fall back") {
        for (game in listOf(
            game("invalid", 1).copy(effort = 0),
            game("invalid", 1).copy(effortVersion = "future-version"),
            game("invalid", 1).copy(effort = null, effortVersion = "seed-effort-v1"),
        )) {
            shouldThrow<IllegalArgumentException> {
                MatchSeries.playBatch(listOf(game), registry.value, out(), threads = 1)
            }
        }
    }
})
