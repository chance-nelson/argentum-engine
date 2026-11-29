package com.wingedsheep.engine.scenarios

import com.wingedsheep.engine.state.components.combat.AttackingComponent
import com.wingedsheep.engine.support.ScenarioTestBase
import com.wingedsheep.sdk.core.Phase
import com.wingedsheep.sdk.core.Step
import com.wingedsheep.sdk.core.Zone
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe

/**
 * Scenario test for Ensnaring Bridge (8ED #300) — {3} Artifact.
 *
 * "Creatures with power greater than the number of cards in your hand can't attack."
 *
 * Three things decide this card, and none of them is visible in the compiled tree the snapshot
 * pins, so all three are proved here:
 *
 *  - **Whose hand.** CR 109.5 binds "your" in a static ability to the controller of its source, so
 *    the number is the Bridge controller's — never the attacker's own hand. The gate is the same
 *    for both players, which is what makes one empty-handed player lock down big creatures on both
 *    sides.
 *  - **What it compares.** [com.wingedsheep.sdk.scripting.GameObjectFilter.compareNumericProperty]
 *    reads live power against a live `Count(You, Hand)`, so the threshold moves with the hand
 *    rather than freezing at some moment.
 *  - **When it is evaluated.** Per the printed 2020-08-07 ruling (carried in the card's own
 *    metadata), the comparison runs only while attackers are declared. A creature that attacked
 *    legally stays in combat when the hand count later changes. That is the one claim here that
 *    the SDK's [com.wingedsheep.sdk.scripting.CantAttack] KDoc does not state, and no test in the
 *    corpus gates attacking on a threshold that changes after the declaration — so it is the reason
 *    this card earns a test where its primitives do not.
 */
class EnsnaringBridgeScenarioTest : ScenarioTestBase() {

    /** P1 owns the Bridge and defends; P2 is the active player declaring the attack. */
    private fun game(bridgeHand: Int, attackerHand: Int = 0) =
        scenario()
            .withPlayers("Player1", "Player2")
            .withCardOnBattlefield(1, "Ensnaring Bridge")
            .withCardOnBattlefield(2, "Grizzly Bears")
            .apply {
                if (bridgeHand > 0) withCardsInHand(1, "Lightning Bolt", bridgeHand)
                if (attackerHand > 0) withCardsInHand(2, "Lightning Bolt", attackerHand)
            }
            .withActivePlayer(2)
            .inPhase(Phase.PRECOMBAT_MAIN, Step.PRECOMBAT_MAIN)
            .build()

    private fun declareBears(game: TestGame) = game.declareAttackers(mapOf("Grizzly Bears" to 1))

    init {
        context("Ensnaring Bridge attack gate") {

            test("a 2/2 can't attack while the Bridge's controller holds no cards") {
                val game = game(bridgeHand = 0)
                game.advanceToPhase(Phase.COMBAT, Step.DECLARE_ATTACKERS)

                game.handSize(1) shouldBe 0
                val result = declareBears(game)

                withClue("2 power is greater than 0 cards in hand, so the attack must be rejected: ${result.error}") {
                    (result.error != null) shouldBe true
                }
            }

            test("the same attack is legal once the Bridge's controller holds three cards") {
                val game = game(bridgeHand = 3)
                game.advanceToPhase(Phase.COMBAT, Step.DECLARE_ATTACKERS)

                game.handSize(1) shouldBe 3
                val result = declareBears(game)

                withClue("2 power is not greater than 3 cards in hand, so the attack must be legal: ${result.error}") {
                    result.error shouldBe null
                }
            }

            test("the attacker's own empty hand does not tighten the gate") {
                // CR 109.5: only the Bridge controller's hand counts. Reading the attacker's hand
                // here would compare 2 power against 0 cards and wrongly reject the attack.
                val game = game(bridgeHand = 3, attackerHand = 0)
                game.advanceToPhase(Phase.COMBAT, Step.DECLARE_ATTACKERS)

                game.handSize(2) shouldBe 0
                val result = declareBears(game)

                withClue("the number is the Bridge controller's, not the attacker's: ${result.error}") {
                    result.error shouldBe null
                }
            }

            test("a legally declared attacker stays in combat when the hand count then drops") {
                // The printed ruling: once a creature has legally attacked, changing the number of
                // cards in your hand does not remove it from combat.
                val game = game(bridgeHand = 3)
                game.advanceToPhase(Phase.COMBAT, Step.DECLARE_ATTACKERS)

                declareBears(game).error shouldBe null
                val bears = game.findPermanent("Grizzly Bears")
                    ?: error("the declared Bear is not on the battlefield")

                game.state.getHand(game.player1Id).forEach { cardId ->
                    game.state = game.zones.moveToZone(game.state, cardId, Zone.GRAVEYARD).state
                }
                game.handSize(1) shouldBe 0

                withClue("the hand fell to 0 after the attack was declared, so the Bear must still be attacking") {
                    game.state.getEntity(bears)?.has<AttackingComponent>() shouldBe true
                }
            }
        }
    }
}
