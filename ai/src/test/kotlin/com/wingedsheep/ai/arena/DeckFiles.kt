package com.wingedsheep.ai.arena

import com.wingedsheep.engine.registry.CardRegistry
import com.wingedsheep.sdk.model.Deck
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * One bot's decklist, read from a `.dck` or `.json` file.
 *
 * The list keeps its shape as written — main and sideboard, per-card counts — so a run can log
 * exactly what was supplied. [toDeck] expands it into the engine's library (sideboard excluded:
 * a Standard game has no sideboard phase, and the sideboard is logged, not played).
 */
data class DeckList(
    /** Where the list came from — the file name, or the `Name=` metadata when a file carries one. */
    val name: String,
    val source: File,
    val mainboard: Map<String, Int>,
    val sideboard: Map<String, Int>,
) {
    val size: Int get() = mainboard.values.sum()

    /** The library a game starts with: every mainboard card, duplicates included, in list order. */
    fun toDeck(): Deck = Deck(mainboard.flatMap { (card, count) -> List(count) { card } })

    /** `4x Name` lines, main and side, for logs and reports. */
    fun describe(): String = buildString {
        mainboard.entries.sortedBy { it.key }.forEach { (card, count) -> append("${count}x $card; ") }
        if (sideboard.isNotEmpty()) {
            append("| SB: ")
            sideboard.entries.sortedBy { it.key }.forEach { (card, count) -> append("${count}x $card; ") }
        }
    }
}

/**
 * Deck file reading for the match series: every card name must resolve in the [CardRegistry] the
 * games run on, or the series fails before the first game with the full list of offenders — a
 * deck that cannot be built is a configuration error, not a game result.
 *
 * Accepted shapes, detected per file:
 *
 * - **Forge `.dck`** — `[metadata]` / `[Main]` / `[Side]` sections, `4 Name` lines (the count is
 *   optional and defaults to 1; repeated lines for one card are summed).
 * - **Moxfield `.json`** — `{"name": ..., "cards": [{"name": ..., "quantity": N}], "sideboard": [...]}`.
 * - **Server `.json`** — `{"name": ..., "mainboard": {"Name": N}, "sideboard": {...}}`, the shape
 *   the game server's deck endpoints accept.
 * - **Flat `.json`** — `{"Name": N, ...}`, a bare name-to-count map.
 */
object DeckFiles {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val MAIN_SECTIONS = setOf("main", "mainboard", "deck", "maindeck")
    private val SIDE_SECTIONS = setOf("side", "sideboard")
    private val META_SECTIONS = setOf("metadata", "meta")

    /**
     * Read and validate every deck in [paths]. Duplicate bot names are rejected — results are
     * attributed by name, and two bots sharing one would merge their records.
     */
    fun loadAll(registry: CardRegistry, paths: List<File>): List<DeckList> {
        require(paths.isNotEmpty()) { "No deck files supplied." }
        val decks = paths.map { load(registry, it) }
        val duplicates = decks.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
        require(duplicates.isEmpty()) {
            "Duplicate bot name(s): ${duplicates.joinToString(", ")}. " +
                "Bot names come from the file's Name metadata or file name and must be unique."
        }
        return decks
    }

    fun load(registry: CardRegistry, file: File): DeckList {
        require(file.isFile) { "Deck file not found: ${file.path}" }
        val text = file.readText()
        val parsed = if (file.extension.lowercase() == "json" || text.trimStart().startsWith("{")) {
            parseJson(text)
        } else {
            parseDck(text)
        }
        val name = parsed.name?.takeIf { it.isNotBlank() } ?: file.nameWithoutExtension
        val deck = DeckList(
            name = name,
            source = file,
            mainboard = resolveNames(registry, parsed.main),
            sideboard = resolveNames(registry, parsed.side),
        )
        require(deck.mainboard.isNotEmpty()) { "${file.name}: deck has no mainboard cards." }
        validate(registry, deck)
        return deck
    }

    /**
     * Printed deck exports name double-faced cards "Questing Druid // Seek the Beast"; the
     * registry knows the definition under one of its faces. Resolve each entry the way
     * tools/argentum_coverage.py matches printed cards — full name first, then any face —
     * and sum entries that resolve to the same card. An unresolvable name passes through
     * and [validate] reports it.
     */
    private fun resolveNames(registry: CardRegistry, counts: Map<String, Int>): Map<String, Int> {
        val out = linkedMapOf<String, Int>()
        for ((card, count) in counts) {
            val resolved = when {
                registry.hasCard(card) -> card
                "//" in card -> card.split("//").map { it.trim() }.firstOrNull { registry.hasCard(it) } ?: card
                else -> card
            }
            out[resolved] = (out[resolved] ?: 0) + count
        }
        return out
    }

    /** Every mainboard and sideboard name must exist in the registry the games run on. */
    fun validate(registry: CardRegistry, deck: DeckList) {
        val unknown = (deck.mainboard.keys + deck.sideboard.keys)
            .filterNot { registry.hasCard(it) }
            .distinct()
            .sorted()
        require(unknown.isEmpty()) {
            "${deck.source.name} (${deck.name}): ${unknown.size} card name(s) are not implemented " +
                "by the engine: ${unknown.joinToString(", ")}"
        }
    }

    private data class ParsedDeck(
        val name: String?,
        val main: Map<String, Int>,
        val side: Map<String, Int>,
    )

    // ── Forge .dck ──────────────────────────────────────────────────────────────

    private fun parseDck(text: String): ParsedDeck {
        var name: String? = null
        val main = linkedMapOf<String, Int>()
        val side = linkedMapOf<String, Int>()
        var section: String? = null
        text.lineSequence().forEachIndexed { lineNo, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) return@forEachIndexed
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.removeSurrounding("[", "]").trim().lowercase()
                return@forEachIndexed
            }
            val target = when (section) {
                null -> main // a file with no section header is all mainboard
                in MAIN_SECTIONS -> main
                in SIDE_SECTIONS -> side
                in META_SECTIONS -> null
                else -> error(
                    "${lineNo + 1}: unknown deck section \"[$section]\" " +
                        "(expected Main, Side, or Metadata)"
                )
            }
            if (target == null) {
                val key = line.substringBefore('=', "").trim()
                if (key.equals("name", ignoreCase = true) && name == null) {
                    name = line.substringAfter('=', "").trim()
                }
                return@forEachIndexed
            }
            val match = CARD_LINE.matchEntire(line)
                ?: error("${lineNo + 1}: cannot read card line \"$line\" (expected \"4 Card Name\")")
            val count = match.groupValues[1].toIntOrNull() ?: 1
            val card = match.groupValues[2].trim()
            require(card.isNotEmpty()) { "${lineNo + 1}: card line \"$line\" has no card name." }
            target[card] = (target[card] ?: 0) + count
        }
        return ParsedDeck(name, main, side)
    }

    private val CARD_LINE = Regex("""(?:(\d+)\s+)?(.+?)\s*$""")

    // ── JSON ────────────────────────────────────────────────────────────────────

    private fun parseJson(text: String): ParsedDeck {
        val root = json.parseToJsonElement(text).jsonObject
        // Flat map: {"Name": 4, ...} — every value a number, no deck-shape keys.
        if (root.isNotEmpty() && root.values.all { it is JsonPrimitive && it.isString.not() }) {
            return ParsedDeck(null, countsFromMap(root), emptyMap())
        }
        val name = (root["name"] as? JsonPrimitive)?.content
        // "cards" is the Moxfield shape; "mainboard" the server's. One of them must be present.
        val main = when (val cards = root["cards"] ?: root["mainboard"]) {
            is JsonArray -> cards.flatMap { entry ->
                val obj = entry.jsonObject
                val cardName = obj["name"]?.jsonPrimitive?.content
                    ?: error("A \"cards\" entry has no \"name\": $entry")
                val quantity = obj["quantity"]?.jsonPrimitive?.int ?: 1
                listOf(cardName to quantity)
            }.groupedCounts()
            is JsonObject -> countsFromMap(cards)
            null -> emptyMap()
            else -> error("\"cards\" must be a list or an object, was: $cards")
        }
        val side = when (val sb = root["sideboard"]) {
            is JsonArray -> sb.flatMap { entry ->
                val obj = entry.jsonObject
                val cardName = obj["name"]?.jsonPrimitive?.content
                    ?: error("A \"sideboard\" entry has no \"name\": $entry")
                val quantity = obj["quantity"]?.jsonPrimitive?.int ?: 1
                listOf(cardName to quantity)
            }.groupedCounts()
            is JsonObject -> countsFromMap(sb)
            null -> emptyMap()
            else -> error("\"sideboard\" must be a list or an object, was: $sb")
        }
        return ParsedDeck(name, main, side)
    }

    private fun countsFromMap(obj: JsonObject): Map<String, Int> =
        obj.entries.associate { (key, value) ->
            key to (value.jsonPrimitive.intOrNull() ?: error("\"$key\" is not a count: $value"))
        }

    private fun kotlinx.serialization.json.JsonPrimitive.intOrNull(): Int? =
        runCatching { int }.getOrNull()

    private fun List<Pair<String, Int>>.groupedCounts(): Map<String, Int> {
        val out = linkedMapOf<String, Int>()
        for ((card, count) in this) out[card] = (out[card] ?: 0) + count
        return out
    }
}
