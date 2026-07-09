package com.wingedsheep.ai.engine

import com.wingedsheep.engine.core.ActionProcessor
import com.wingedsheep.engine.core.GameConfig
import com.wingedsheep.engine.core.GameEndedEvent
import com.wingedsheep.engine.core.GameEvent
import com.wingedsheep.engine.core.GameInitializer
import com.wingedsheep.engine.core.PlayerConfig
import com.wingedsheep.engine.core.SubmitDecision
import com.wingedsheep.engine.state.GameState
import com.wingedsheep.engine.state.components.identity.LifeTotalComponent
import com.wingedsheep.engine.registry.CardRegistry
import com.wingedsheep.mtg.sets.MtgSetCatalog
import com.wingedsheep.sdk.model.Deck
import com.wingedsheep.sdk.model.EntityId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText

@Serializable
data class DeckDefinition(
    val name: String = "Deck",
    val cards: Map<String, Int>,
)

@Serializable
data class MatchLogEntry(
    val turnNumber: Int,
    val actor: String,
    val kind: String,
    val detail: String,
    val events: List<String> = emptyList(),
)

@Serializable
data class MatchRunResult(
    val completed: Boolean,
    val deckA: String,
    val deckB: String,
    val seed: Long,
    val turns: Int,
    val winnerId: String? = null,
    val winnerName: String? = null,
    val gameEndReason: String? = null,
    val finalLifeTotals: Map<String, Int>,
    val log: List<MatchLogEntry>,
    val error: String? = null,
)

data class MatchRunConfig(
    val deckAPath: Path,
    val deckBPath: Path,
    val outputPath: Path? = null,
    val seed: Long? = null,
    val maxTurns: Int = 100,
    val maxIterations: Int = 5000,
)

class DeckMatchRunner(
    private val cardRegistry: CardRegistry = createCardRegistry(),
    private val json: Json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    },
) {
    fun runFromCli(config: MatchRunConfig): MatchRunResult {
        val deckA = readDeckDefinition(config.deckAPath)
        val deckB = readDeckDefinition(config.deckBPath)
        val result = runMatch(deckA, deckB, config.seed, config.maxTurns, config.maxIterations)

        config.outputPath?.let { outputPath ->
            Files.writeString(outputPath, json.encodeToString(MatchRunResult.serializer(), result))
        }

        return result
    }

    fun runMatch(
        deckA: DeckDefinition,
        deckB: DeckDefinition,
        seed: Long? = null,
        maxTurns: Int = 100,
        maxIterations: Int = 5000,
    ): MatchRunResult {
        val playerAName = deckA.name.ifBlank { "Deck A" }
        val playerBName = deckB.name.ifBlank { "Deck B" }
        val deckOne = deckA.toDeck()
        val deckTwo = deckB.toDeck()

        val initializer = GameInitializer(cardRegistry)
        val initResult = initializer.initializeGame(
            GameConfig(
                players = listOf(
                    PlayerConfig(playerAName, deckOne),
                    PlayerConfig(playerBName, deckTwo)
                ),
                skipMulligans = true,
                startingPlayerIndex = 0,
                seed = seed,
            )
        )
        val processor = ActionProcessor(cardRegistry)
        val playerIds = initResult.playerIds
        val playerNames = mapOf(
            playerIds[0] to playerAName,
            playerIds[1] to playerBName,
        )
        val aiPlayers = playerIds.associateWith { AIPlayer.create(cardRegistry, it) }

        var state: GameState = initResult.state
        val log = mutableListOf<MatchLogEntry>()
        var iterations = 0

        while (!state.gameOver && iterations < maxIterations && state.turnNumber <= maxTurns) {
            val decision = state.pendingDecision
            if (decision != null) {
                val actorId = decision.playerId
                val ai = aiPlayers[actorId] ?: return failureResult(
                    deckOne = playerAName,
                    deckTwo = playerBName,
                    seed = seed ?: initResult.seed,
                    turns = state.turnNumber,
                    state = state,
                    log = log,
                    finalLifeTotals = finalLifeTotals(state, playerIds, playerNames),
                    winnerName = state.winnerId?.let { playerNames[it] },
                    error = "No AI player registered for decision maker ${actorId.value}"
                )
                val response = ai.respondToDecision(state, decision)
                val result = processor.process(state, SubmitDecision(actorId, response)).result
                log += MatchLogEntry(
                    turnNumber = state.turnNumber,
                    actor = playerNames[actorId] ?: actorId.value,
                    kind = "decision",
                    detail = "${decision.prompt} -> ${response}",
                    events = result.events.map { summarizeEvent(it) }
                )
                val error = result.error
                if (error != null) {
                    return failureResult(
                        deckOne = playerAName,
                        deckTwo = playerBName,
                        seed = seed ?: initResult.seed,
                        turns = state.turnNumber,
                        state = result.state,
                        log = log,
                        finalLifeTotals = finalLifeTotals(result.state, playerIds, playerNames),
                        winnerName = result.state.winnerId?.let { playerNames[it] },
                        error = error
                    )
                }
                state = result.state
                iterations++
                continue
            }

            val activePlayerId = state.priorityPlayerId ?: break
            val ai = aiPlayers[activePlayerId] ?: return failureResult(
                deckOne = playerAName,
                deckTwo = playerBName,
                seed = seed ?: initResult.seed,
                turns = state.turnNumber,
                state = state,
                log = log,
                finalLifeTotals = finalLifeTotals(state, playerIds, playerNames),
                winnerName = state.winnerId?.let { playerNames[it] },
                error = "No AI player registered for active player ${activePlayerId.value}"
            )
            val action = ai.chooseAction(state)
            val result = processor.process(state, action).result
            log += MatchLogEntry(
                turnNumber = state.turnNumber,
                actor = playerNames[activePlayerId] ?: activePlayerId.value,
                kind = "action",
                detail = action.toString(),
                events = result.events.map { summarizeEvent(it) }
            )
            val error = result.error
            if (error != null) {
                return failureResult(
                    deckOne = playerAName,
                    deckTwo = playerBName,
                    seed = seed ?: initResult.seed,
                    turns = state.turnNumber,
                    state = result.state,
                    log = log,
                    finalLifeTotals = finalLifeTotals(result.state, playerIds, playerNames),
                    winnerName = result.state.winnerId?.let { playerNames[it] },
                    error = error
                )
            }
            state = result.state
            iterations++
        }

        val winnerId = state.winnerId?.value
        val winnerName = state.winnerId?.let { playerNames[it] }
        val gameEndReason = state.gameOver
            .takeIf { it }
            ?.let { extractGameEndReason(log) }

        return MatchRunResult(
            completed = state.gameOver,
            deckA = playerAName,
            deckB = playerBName,
            seed = seed ?: initResult.seed,
            turns = state.turnNumber,
            winnerId = winnerId,
            winnerName = winnerName,
            gameEndReason = gameEndReason,
            finalLifeTotals = mapOf(
                playerAName to state.lifeTotal(playerIds[0]),
                playerBName to state.lifeTotal(playerIds[1]),
            ),
            log = log,
            error = when {
                state.gameOver -> null
                iterations >= maxIterations -> "Reached maxIterations=$maxIterations before the game ended"
                state.turnNumber > maxTurns -> "Reached maxTurns=$maxTurns before the game ended"
                else -> null
            }
        )
    }

    private fun GameState.lifeTotal(playerId: EntityId): Int =
        getEntity(playerId)?.get<LifeTotalComponent>()?.life ?: 0

    private fun summarizeEvent(event: GameEvent): String = when (event) {
        is GameEndedEvent -> "GameEnded(reason=${event.reason}, winner=${event.winnerId?.value})"
        else -> event.toString()
    }

    private fun extractGameEndReason(log: List<MatchLogEntry>): String? =
        log.asReversed()
            .flatMap { it.events }
            .firstOrNull { it.startsWith("GameEnded(") }
            ?.substringAfter("reason=")
            ?.substringBefore(',')

    private fun failureResult(
        deckOne: String,
        deckTwo: String,
        seed: Long,
        turns: Int,
        state: GameState,
        log: List<MatchLogEntry>,
        finalLifeTotals: Map<String, Int>,
        winnerName: String?,
        error: String,
    ): MatchRunResult = MatchRunResult(
        completed = false,
        deckA = deckOne,
        deckB = deckTwo,
        seed = seed,
        turns = turns,
        winnerId = state.winnerId?.value,
        winnerName = winnerName,
        gameEndReason = extractGameEndReason(log),
        finalLifeTotals = finalLifeTotals,
        log = log,
        error = error,
    )

    private fun finalLifeTotals(
        state: GameState,
        playerIds: List<EntityId>,
        playerNames: Map<EntityId, String>
    ): Map<String, Int> = playerIds.associate { playerId ->
        (playerNames[playerId] ?: playerId.value) to state.lifeTotal(playerId)
    }

    private fun readDeckDefinition(path: Path): DeckDefinition {
        require(path.exists()) { "Deck file does not exist: $path" }
        return json.decodeFromString(DeckDefinition.serializer(), path.readText())
    }

    private fun DeckDefinition.toDeck(): Deck = Deck(
        cards = cards.entries.flatMap { (name, count) -> List(count) { name } }
    )

    companion object {
        private fun createCardRegistry(): CardRegistry {
            val registry = CardRegistry()
            for (set in MtgSetCatalog.all) {
                registry.register(set.cards)
                registry.register(set.basicLands)
            }
            return registry
        }

        fun parseArgs(args: Array<String>): MatchRunConfig {
            var deckAPath: Path? = null
            var deckBPath: Path? = null
            var outputPath: Path? = null
            var seed: Long? = null
            var maxTurns = 100
            var maxIterations = 5000

            var index = 0
            while (index < args.size) {
                when (val arg = args[index]) {
                    "--deck-a" -> deckAPath = Path.of(requireValue(args, ++index, arg))
                    "--deck-b" -> deckBPath = Path.of(requireValue(args, ++index, arg))
                    "--output" -> outputPath = Path.of(requireValue(args, ++index, arg))
                    "--seed" -> seed = requireValue(args, ++index, arg).toLong()
                    "--max-turns" -> maxTurns = requireValue(args, ++index, arg).toInt()
                    "--max-iterations" -> maxIterations = requireValue(args, ++index, arg).toInt()
                    "--help", "-h" -> throw IllegalArgumentException(usage())
                    else -> throw IllegalArgumentException("Unknown argument: $arg\n\n${usage()}")
                }
                index++
            }

            require(deckAPath != null) { usage() }
            require(deckBPath != null) { usage() }

            return MatchRunConfig(
                deckAPath = deckAPath!!,
                deckBPath = deckBPath!!,
                outputPath = outputPath,
                seed = seed,
                maxTurns = maxTurns,
                maxIterations = maxIterations,
            )
        }

        private fun requireValue(args: Array<String>, index: Int, flag: String): String {
            require(index < args.size) { "Missing value for $flag\n\n${usage()}" }
            return args[index]
        }

        private fun usage(): String = """
            Usage:
              ./scripts/run-deck-match --deck-a deck-a.json --deck-b deck-b.json [--output result.json] [--seed 42] [--max-turns 100] [--max-iterations 5000]

            Deck files are JSON objects shaped like:
              { "name": "Deck A", "cards": { "Mountain": 17, "Raging Goblin": 3 } }
        """.trimIndent()
    }
}

object DeckMatchRunnerMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val json = Json {
            prettyPrint = true
            encodeDefaults = true
            ignoreUnknownKeys = true
        }
        val config = DeckMatchRunner.parseArgs(args)
        val runner = DeckMatchRunner(json = json)
        val result = runner.runFromCli(config)
        val rendered = json.encodeToString(MatchRunResult.serializer(), result)
        println(rendered)
        if (result.completed) {
            return
        }
        if (result.error != null) {
            System.err.println(result.error)
            kotlin.system.exitProcess(1)
        }
        kotlin.system.exitProcess(2)
    }
}