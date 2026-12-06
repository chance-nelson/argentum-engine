package com.wingedsheep.ai.arena

import com.wingedsheep.mtg.sets.MtgSetCatalog
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import java.nio.file.Files

/**
 * The deck-file readers behind `just match-series`: every accepted shape parses to the same
 * [DeckList], and a deck the engine cannot build fails before the first game with the offenders
 * named — never as a lost result mid-series.
 */
class DeckFilesTest : FunSpec({

    val catalogRegistry = lazy { harnessRegistry(MtgSetCatalog.all) }

    fun tempFile(name: String, content: String): java.io.File =
        Files.createTempDirectory("deckfiles").resolve(name).toFile().also { it.writeText(content) }

    test("Forge .dck: sections, optional counts, repeated lines, metadata name") {
        val file = tempFile(
            "aggro.dck",
            """
            [metadata]
            Name=Budget Mono Green Infect
            [Main]
            4 Rancor
            4 Blight Mamba
            1 Become Immense
            16 Forest
            3 Pendelhaven
            1 Pendelhaven

            [Side]
            2 Nature's Claim
            """.trimIndent() + "\n",
        )
        val deck = DeckFiles.load(catalogRegistry.value, file)
        deck.name shouldBe "Budget Mono Green Infect"
        deck.mainboard["Rancor"] shouldBe 4
        deck.mainboard["Pendelhaven"] shouldBe 4 // the repeated line sums
        deck.mainboard["Become Immense"] shouldBe 1
        deck.sideboard["Nature's Claim"] shouldBe 2
        deck.size shouldBe 29
        deck.toDeck().cards.count { it == "Pendelhaven" } shouldBe 4
    }

    test("Forge .dck: a file with no section header is all mainboard") {
        val file = tempFile("plain.dck", "4 Lightning Bolt\n4 Mountain\n")
        val deck = DeckFiles.load(catalogRegistry.value, file)
        deck.name shouldBe "plain" // falls back to the file name
        deck.mainboard["Lightning Bolt"] shouldBe 4
        deck.mainboard["Mountain"] shouldBe 4
        deck.sideboard.isEmpty() shouldBe true
    }

    test("Moxfield JSON: cards array with quantities, sideboard array") {
        val file = tempFile(
            "moxfield.json",
            """
            {"name": "Mono Green Infect", "moxfield_id": "abc",
             "cards": [{"name": "Rancor", "quantity": 4}, {"name": "Blight Mamba", "quantity": 4}],
             "sideboard": [{"name": "Nature's Claim", "quantity": 2}]}
            """.trimIndent(),
        )
        val deck = DeckFiles.load(catalogRegistry.value, file)
        deck.name shouldBe "Mono Green Infect"
        deck.mainboard["Rancor"] shouldBe 4
        deck.sideboard["Nature's Claim"] shouldBe 2
    }

    test("Server JSON: mainboard and sideboard as name-to-count maps") {
        val file = tempFile(
            "server.json",
            """
            {"name": "Server Deck", "mainboard": {"Lightning Bolt": 4, "Mountain": 18},
             "sideboard": {"Nature's Claim": 3}}
            """.trimIndent(),
        )
        val deck = DeckFiles.load(catalogRegistry.value, file)
        deck.name shouldBe "Server Deck"
        deck.mainboard["Mountain"] shouldBe 18
        deck.sideboard["Nature's Claim"] shouldBe 3
    }

    test("Flat JSON: a bare name-to-count map") {
        val file = tempFile("flat.json", """{"Lightning Bolt": 4, "Mountain": 20}""")
        val deck = DeckFiles.load(catalogRegistry.value, file)
        deck.mainboard["Lightning Bolt"] shouldBe 4
        deck.mainboard["Mountain"] shouldBe 20
    }

    test("DFC export names resolve to the registered face, and merge with it") {
        // "Questing Druid" is a declared double-faced card; exports name it "Front // Back".
        val file = tempFile(
            "dfc.dck",
            """
            [Main]
            4 Questing Druid // Seek the Beast
            2 Questing Druid
            4 Forest
            """.trimIndent(),
        )
        val deck = DeckFiles.load(catalogRegistry.value, file)
        deck.mainboard["Questing Druid"] shouldBe 6 // the export name and the face name merge
        deck.mainboard.containsKey("Questing Druid // Seek the Beast") shouldBe false
        deck.mainboard["Forest"] shouldBe 4
    }

    test("A card the engine does not implement fails the load, naming every offender") {
        val file = tempFile(
            "broken.dck",
            """
            [Main]
            4 Lightning Bolt
            2 Card That Does Not Exist
            1 Also Missing
            """.trimIndent(),
        )
        val e = shouldThrow<IllegalArgumentException> {
            DeckFiles.load(catalogRegistry.value, file)
        }
        ("Card That Does Not Exist" in (e.message ?: "")) shouldBe true
        ("Also Missing" in (e.message ?: "")) shouldBe true
        ("not implemented" in (e.message ?: "")) shouldBe true
    }

    test("A missing file and an empty deck fail loudly; duplicate bot names fail at loadAll") {
        shouldThrow<IllegalArgumentException> {
            DeckFiles.load(catalogRegistry.value, java.io.File("/no/such/deck.dck"))
        }
        val empty = tempFile("empty.dck", "[metadata]\nName=Nothing\n")
        shouldThrow<IllegalArgumentException> { DeckFiles.load(catalogRegistry.value, empty) }

        val registry = catalogRegistry.value
        val one = tempFile("one.dck", "[metadata]\nName=SameName\n[Main]\n4 Lightning Bolt\n")
        val two = tempFile("two.dck", "[metadata]\nName=SameName\n[Main]\n4 Mountain\n")
        val e = shouldThrow<IllegalArgumentException> {
            DeckFiles.loadAll(registry, listOf(one, two))
        }
        ("SameName" in (e.message ?: "")) shouldBe true
    }
})
