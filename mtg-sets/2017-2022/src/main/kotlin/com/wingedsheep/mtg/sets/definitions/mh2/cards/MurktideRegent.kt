package com.wingedsheep.mtg.sets.definitions.mh2.cards

import com.wingedsheep.sdk.core.CounterType
import com.wingedsheep.sdk.core.Keyword
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.dsl.DynamicAmounts
import com.wingedsheep.sdk.dsl.Effects
import com.wingedsheep.sdk.dsl.Triggers
import com.wingedsheep.sdk.dsl.card
import com.wingedsheep.sdk.model.Rarity
import com.wingedsheep.sdk.scripting.ChoiceSlot
import com.wingedsheep.sdk.scripting.EntersWithDynamicCounters
import com.wingedsheep.sdk.scripting.GameObjectFilter

/**
 * Murktide Regent — Modern Horizons 2 #52 (canonical printing)
 * {5}{U}{U} · Creature — Dragon · 3/3
 *
 * The delve payment is generic and already type-agnostic — `findDelveCards` lists every card in
 * the graveyard — so the Regent needs no payment change. What it adds is a narrowed *read* of that
 * payment: [EntersWithDynamicCounters] over
 * [com.wingedsheep.sdk.scripting.values.DynamicAmount.CastChoice] for
 * [ChoiceSlot.DELVED_CARDS] with [GameObjectFilter.InstantOrSorcery], "for each instant and
 * sorcery card exiled with it". The record is the delve payment carried onto the resolving
 * permanent ([com.wingedsheep.engine.mechanics.stack.PermanentEntry]), so the count survives to
 * the battlefield and a Regent that leaves and returns is a new object with none (CR 400.7).
 *
 * "Whenever an instant or sorcery card leaves your graveyard" is per-card wording, not the batch
 * wording of Thran Vigil's "one or more" — a plain [Triggers.a] subject over
 * `changesZone(from = Zone.GRAVEYARD)`, scoped to the controller's own graveyard by
 * [GameObjectFilter.ownedByYou] the way Syr Konrad, the Grim scopes its reanimation trigger.
 * One trigger per card, one counter per trigger.
 */
val MurktideRegent = card("Murktide Regent") {
    manaCost = "{5}{U}{U}"
    colorIdentity = "U"
    typeLine = "Creature — Dragon"
    power = 3
    toughness = 3
    oracleText = "Delve (Each card you exile from your graveyard while casting this spell pays for {1}.)\n" +
        "Flying\n" +
        "This creature enters with a +1/+1 counter on it for each instant and sorcery card exiled with it.\n" +
        "Whenever an instant or sorcery card leaves your graveyard, put a +1/+1 counter on this creature."

    keywords(Keyword.DELVE, Keyword.FLYING)

    // "This creature enters with a +1/+1 counter on it for each instant and sorcery card
    // exiled with it." — the delve record, narrowed to instants and sorceries.
    replacementEffect(
        EntersWithDynamicCounters(
            count = DynamicAmounts.castChoice(ChoiceSlot.DELVED_CARDS, GameObjectFilter.InstantOrSorcery)
        )
    )

    // "Whenever an instant or sorcery card leaves your graveyard, put a +1/+1 counter on this
    // creature." — per card, your graveyard only.
    triggeredAbility {
        trigger = Triggers.a(GameObjectFilter.InstantOrSorcery.ownedByYou()).changesZone(from = Zone.GRAVEYARD)
        effect = Effects.AddCounters(CounterType.PLUS_ONE_PLUS_ONE, 1, com.wingedsheep.sdk.scripting.targets.EffectTarget.Self)
    }

    metadata {
        rarity = Rarity.MYTHIC
        collectorNumber = "52"
        artist = "Lucas Graciano"
        imageUri = "https://cards.scryfall.io/normal/front/2/0/20c4aae1-7665-4df7-bd51-a1d95bf8a17d.jpg?1783926875"
        ruling("2021-06-18", "Delve doesn't change a spell's mana cost or mana value. For example, Murktide Regent's mana value is 7 even if you exiled three cards to cast it.")
        ruling("2021-06-18", "You can exile cards to pay only for generic mana, and you can't exile more cards than the generic mana requirement of a spell with delve. For example, you can't exile more than five cards from your graveyard to cast Murktide Regent unless an effect has increased its cost.")
        ruling("2021-06-18", "Because delve isn't an alternative cost, it can be used in conjunction with alternative costs, such as flashback. It can also be used to pay for additional costs that include generic mana.")
    }
}