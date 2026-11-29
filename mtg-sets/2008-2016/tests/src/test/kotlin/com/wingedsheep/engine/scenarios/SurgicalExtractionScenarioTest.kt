package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.core.LibraryShuffledEvent
import com.wingedsheep.engine.core.SelectCardsDecision
import com.wingedsheep.engine.support.ScenarioTestBase
import com.wingedsheep.sdk.core.Phase
import com.wingedsheep.sdk.core.Step
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe

/**
 * Scenario tests for Surgical Extraction (NPH #74) — {B/P} Instant.
 *
 * "Choose target card in a graveyard other than a basic land card. Search its owner's graveyard,
 * hand, and library for any number of cards with the same name as that card and exile them. Then
 * that player shuffles."
 *
 * The snapshot pins the compiled tree, so it cannot see the three things this card is:
 *
 *  - **"any number" is the player's choice, not "all"**. That is the whole difference from
 *    Extirpate, and it is a decision on the stack: the prompt must allow zero and must not cap
 *    above what the search found. [SelectCardsDecision.minSelections] = 0 is the printed "any
 *    number", and choosing a subset has to leave the rest of the copies exactly where they were.
 *  - **the cards are taken out of a library while the spell is still resolving**, which is the one
 *    zone a snapshot cannot show, and the owner then shuffles that library — a search of a library
 *    obliges its owner to randomise it afterwards (CR 701.23b). The shuffle is asserted as the
 *    [LibraryShuffledEvent] the resolution emits, once, for the owner, and it is still owed when
 *    the player exiles nothing at all, because the search is what triggers the obligation.
 *  - **"its owner", not "an opponent"**: the hunt follows whoever owns the targeted card, so a copy
 *    the caster owns in the caster's own graveyard is untouched.
 *
 * The `{B/P}` payment is not exercised here on purpose: the symbol is existing vocabulary
 * (`DismemberScenarioTest` proves both payment methods), and the plan's risk note for this card
 * names the library exile and the shuffle, not the price.
 */
class SurgicalExtractionScenarioTest : ScenarioTestBase() {

    /**
     * P1 casts, and P2 owns every copy of the named card: one in the graveyard as the target, one
     * in hand, one in the library. P1 also owns a copy in P1's own graveyard, which is the control
     * for "its owner": an implementation that searched an opponent by assumption, or searched the
     * caster, moves the wrong cards.
     */
    private fun game() = scenario()
        .withPlayers("Player1", "Player2")
        .withCardInHand(1, "Surgical Extraction")
        .withLandsOnBattlefield(1, "Swamp", 2)
        .withCardInGraveyard(2, "Grizzly Bears")
        .withCardInHand(2, "Grizzly Bears")
        .withCardInLibrary(2, "Grizzly Bears")
        .withCardInLibrary(2, "Lightning Bolt")
        .withCardInGraveyard(1, "Grizzly Bears")
        .withActivePlayer(1)
        .inPhase(Phase.PRECOMBAT_MAIN, Step.PRECOMBAT_MAIN)
        .build()

    /** Cast at the Bears in P2's graveyard and run the stack to the "any number" prompt. */
    private fun castAndReachPrompt(game: TestGame): SelectCardsDecision {
        val cast = game.castSpellTargetingGraveyardCard(1, "Surgical Extraction", 2, "Grizzly Bears")
        withClue("a non-basic card in a graveyard is a legal target: ${cast.error}") {
            cast.error shouldBe null
        }
        game.resolveStack()
        return game.state.pendingDecision as SelectCardsDecision
    }

    init {
        context("Surgical Extraction") {

            test("the search reaches the owner's graveyard, hand and library, and nothing else") {
                val game = game()
                val inGraveyard = game.findCardsInGraveyard(2, "Grizzly Bears").single()
                val inHand = game.findCardsInHand(2, "Grizzly Bears").single()
                val inLibrary = game.findCardsInLibrary(2, "Grizzly Bears").single()

                val prompt = castAndReachPrompt(game)

                withClue("all three zones are candidates, and only the owner's") {
                    prompt.options.toSet() shouldBe setOf(inGraveyard, inHand, inLibrary)
                }
                withClue("zero is a legal choice, and the count is not capped below what was found") {
                    prompt.minSelections shouldBe 0
                    prompt.maxSelections shouldBe 3
                }
            }

            test("choosing every copy exiles all three from the library, hand and graveyard, and the owner shuffles") {
                val game = game()
                val prompt = castAndReachPrompt(game)
                val candidates = prompt.options.toSet()

                val result = game.selectCards(prompt.options)
                withClue("a search of a library obliges its owner to shuffle it (CR 701.23b)") {
                    result.events.filterIsInstance<LibraryShuffledEvent>().size shouldBe 1
                }
                game.resolveStack()

                withClue("all three named cards left play, from whichever zone each was in") {
                    game.state.getExile(game.player2Id).toSet() shouldBe candidates
                }
                game.findCardsInGraveyard(2, "Grizzly Bears") shouldBe emptyList()
                game.findCardsInHand(2, "Grizzly Bears") shouldBe emptyList()
                game.findCardsInLibrary(2, "Grizzly Bears") shouldBe emptyList()

                withClue("the only other card in that library is untouched by the search") {
                    game.findCardsInLibrary(2, "Lightning Bolt").size shouldBe 1
                }
                withClue("the caster's own copy stays where it was: the hunt follows the owner") {
                    game.findCardsInGraveyard(1, "Grizzly Bears").size shouldBe 1
                }
            }

            test("choosing a subset leaves the other copies exactly where they were") {
                val game = game()
                val inLibrary = game.findCardsInLibrary(2, "Grizzly Bears").single()
                val inHand = game.findCardsInHand(2, "Grizzly Bears").single()
                val prompt = castAndReachPrompt(game)

                val result = game.selectCards(listOf(inLibrary))
                withClue("the owner still shuffles the library it had searched") {
                    result.events.filterIsInstance<LibraryShuffledEvent>().size shouldBe 1
                }
                game.resolveStack()

                game.isInExile(2, "Grizzly Bears") shouldBe true
                game.state.getExile(game.player2Id).size shouldBe 1
                withClue("only the chosen copy left the game; the hand and graveyard copies did not") {
                    game.findCardsInHand(2, "Grizzly Bears") shouldBe listOf(inHand)
                    game.findCardsInGraveyard(2, "Grizzly Bears").size shouldBe 1
                }
            }

            test("choosing nothing exiles nothing, and the search still obliges the shuffle") {
                val game = game()
                castAndReachPrompt(game)

                val result = game.skipSelection()

                withClue("the obligation to shuffle comes from the search, not from exiling") {
                    result.events.filterIsInstance<LibraryShuffledEvent>().size shouldBe 1
                }
                game.resolveStack()

                game.state.getExile(game.player2Id) shouldBe emptyList()
                game.findCardsInGraveyard(2, "Grizzly Bears").size shouldBe 1
                game.findCardsInHand(2, "Grizzly Bears").size shouldBe 1
                game.findCardsInLibrary(2, "Grizzly Bears").size shouldBe 1
            }

            test("a basic land card in a graveyard is not a legal target") {
                val game = scenario()
                    .withPlayers("Player1", "Player2")
                    .withCardInHand(1, "Surgical Extraction")
                    .withLandsOnBattlefield(1, "Swamp", 2)
                    .withCardInGraveyard(2, "Swamp")
                    .withActivePlayer(1)
                    .inPhase(Phase.PRECOMBAT_MAIN, Step.PRECOMBAT_MAIN)
                    .build()

                val cast = game.castSpellTargetingGraveyardCard(1, "Surgical Extraction", 2, "Swamp")

                withClue("the printed restriction excludes basic lands, so the cast must be rejected") {
                    (cast.error != null) shouldBe true
                }
            }
        }
    }
}
