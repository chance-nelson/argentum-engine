package com.wingedsheep.mtg.sets.definitions.wwk.cards

import com.wingedsheep.sdk.core.Color
import com.wingedsheep.sdk.dsl.Costs
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.EntersTapped
import com.wingedsheep.sdk.scripting.TimingRule
import com.wingedsheep.sdk.scripting.filters.unified.TargetFilter

/**
 * Sejiri Steppe — Worldwake #142 (canonical printing)
 * Land
 *
 * This land enters tapped.
 * When this land enters, target creature you control gains protection from the color of your
 * choice until end of turn.
 * {T}: Add {W}.
 *
 * Three ordinary land parts. [EntersTapped] is the replacement effect for the first line
 * ([KrosanVerge]); the mana ability is [Costs.Tap] → [Effects.AddMana] with
 * [TimingRule.ManaAbility], so it activates without priority and the choice of color can never be
 * made with it (CR 601.2b, 107.4a).
 *
 * The protective gift is `ThornscapeMaster`'s second ability verbatim: [Effects.ChooseColorThen]
 * then [Effects.GrantProtectionFromChosenColor] on a [TargetFilter.CreatureYouControl]. The choice
 * is made as the ability resolves — the colour is never a cast-time choice — and the grant runs to
 * the end of the turn with no duration to state, which is what the card asks for. It targets, so a
 * creature that leaves in response leaves nothing protected; the colour is still chosen, and that
 * has no effect on the game.
 */
val SejiriSteppe = card("Sejiri Steppe") {
    manaCost = ""
    colorIdentity = ""
    typeLine = "Land"
    oracleText = "This land enters tapped.\nWhen this land enters, target creature you control gains " +
        "protection from the color of your choice until end of turn.\n{T}: Add {W}."

    replacementEffect(EntersTapped())

    triggeredAbility {
        trigger = Triggers.self.enters()
        val creature = target(TargetFilter.CreatureYouControl)
        effect = Effects.ChooseColorThen(Effects.GrantProtectionFromChosenColor(creature))
    }

    activatedAbility {
        cost = Costs.Tap
        effect = Effects.AddMana(Color.WHITE)
        manaAbility = true
        timing = TimingRule.ManaAbility
    }

    metadata {
        rarity = Rarity.COMMON
        collectorNumber = "142"
        artist = "Anthony Francisco"
        imageUri = "https://cards.scryfall.io/normal/front/6/6/668f5732-da88-4d42-9186-70cfef81f689.jpg?1783942035"
    }
}
