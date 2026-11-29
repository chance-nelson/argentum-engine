package com.wingedsheep.mtg.sets.definitions.som.cards

import com.wingedsheep.sdk.core.ManaCost
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Targets
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.effects.CardSource

/**
 * Nihil Spellbomb — Scars of Mirrodin #187 (canonical / earliest real printing, 2010)
 * {1} · Artifact
 *
 * {T}, Sacrifice this artifact: Exile target player's graveyard.
 * When this artifact is put into a graveyard from the battlefield, you may pay {B}. If you do, draw
 * a card.
 *
 * The sweep is Bojuka Bog's pipeline — [CardSource.FromZone] reads the chosen player's graveyard and
 * [Effects.Pipeline] exiles it *as that player's cards*, so ownership is never inferred from who
 * paid the cost. The sacrifice is [Costs.SacrificeSelf] paid alongside the tap, and because
 * sacrificing is a cost the artifact has already left the battlefield when the effect resolves
 * (CR 118.11a, CR 608.2a), which is why nothing here has to "remember" the sacrificed object.
 *
 * The second ability watches the card itself leave the battlefield for a graveyard, and the engine
 * is explicit about which word that is. [Triggers.dies] is not creature-only: "dies" is *put into a
 * graveyard from the battlefield* (CR 700.4), and the same event is what a noncreature permanent's
 * "when this is put into a graveyard from the battlefield" means. The tempting spelling —
 * [Triggers.changesZone] from the battlefield to the graveyard — is rejected by a `require` in the
 * DSL itself, so it compiles and then refuses to load during card discovery: a wrong trigger here is
 * not a silent misfire, it takes the whole set down with it.
 *
 * [triggerZone] = [Zone.GRAVEYARD] is what makes the trigger legal at all. A permanent in a
 * graveyard has no battlefield presence to trigger from, so the engine evaluates the ability where
 * the card actually is (CR 603.6j, CR 603.6d). [Effects.MayPay] covers the printed "you may pay
 * {B}. If you do", and the draw is the ordinary [Effects.DrawCards](1).
 *
 * Colour identity is B even though the artifact is colourless: a coloured symbol anywhere in the
 * rules text counts toward it (CR 903.4a).
 */
val NihilSpellbomb = card("Nihil Spellbomb") {
    manaCost = "{1}"
    colorIdentity = "B"
    typeLine = "Artifact"
    oracleText = "{T}, Sacrifice this artifact: Exile target player's graveyard.\n" +
        "When this artifact is put into a graveyard from the battlefield, you may pay {B}. " +
        "If you do, draw a card."

    activatedAbility {
        cost = Costs.Composite(Costs.Tap, Costs.SacrificeSelf)
        val player = target(Targets.Player)
        effect = Effects.Pipeline {
            val graveyard = gather(CardSource.FromZone(Zone.GRAVEYARD, player.asPlayer))
            exile(graveyard, player.asPlayer)
        }
    }

    triggeredAbility {
        triggerZone = Zone.GRAVEYARD
        trigger = Triggers.self.dies()
        effect = Effects.MayPay(
            cost = ManaCost.parse("{B}"),
            then = Effects.DrawCards(1),
        )
        description = "When Nihil Spellbomb is put into a graveyard from the battlefield, you may pay " +
            "{B}. If you do, draw a card."
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "187"
        artist = "Franz Vohwinkel"
        imageUri = "https://cards.scryfall.io/normal/front/6/0/603d217b-6375-46fc-992a-8dbd779da1e5.jpg?1783941703"
    }
}
