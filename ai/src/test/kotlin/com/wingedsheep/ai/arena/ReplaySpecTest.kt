package com.wingedsheep.ai.arena

import com.wingedsheep.engine.state.GameState
import com.wingedsheep.engine.core.PassPriority
import com.wingedsheep.engine.core.TargetsResponse
import com.wingedsheep.engine.core.CardsSelectedResponse
import com.wingedsheep.engine.mechanics.layers.AffectsFilter
import com.wingedsheep.engine.mechanics.layers.ContinuousEffectData
import com.wingedsheep.engine.mechanics.layers.ContinuousEffectSourceComponent
import com.wingedsheep.engine.mechanics.layers.Modification
import com.wingedsheep.sdk.core.Color
import com.wingedsheep.engine.state.ComponentContainer
import com.wingedsheep.engine.state.components.identity.CardComponent
import com.wingedsheep.engine.state.ZoneKey
import com.wingedsheep.sdk.core.Zone
import com.wingedsheep.sdk.model.EntityId
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ReplaySpecTest : FunSpec({
    test("processed replay records ignore diagnostic errors but retain actions and acceptance") {
        val record = ProcessedAction(
            seat = 0, turn = 1, step = "MAIN",
            action = PassPriority(EntityId("a")), decision = null, response = null,
            error = "diagnostic@1234", events = emptyList(),
        )
        ReplaySpec.canonicalProcessed(record.copy(error = "diagnostic@9876")) shouldBe
            ReplaySpec.canonicalProcessed(record)
        (ReplaySpec.canonicalProcessed(record.copy(error = null)) !=
            ReplaySpec.canonicalProcessed(record)) shouldBe true
        (ReplaySpec.canonicalProcessed(record.copy(action = PassPriority(EntityId("b")))) !=
            ReplaySpec.canonicalProcessed(record)) shouldBe true
    }

    test("polymorphic responses canonicalize target maps without reordering selected cards") {
        val a = EntityId("a")
        val b = EntityId("b")
        val record = ProcessedAction(
            seat = 0, turn = 1, step = "MAIN",
            action = null, decision = null,
            response = TargetsResponse("choice", linkedMapOf(1 to listOf(a), 2 to listOf(b))),
            error = null, events = emptyList(),
        )
        ReplaySpec.canonicalProcessed(record.copy(response =
            TargetsResponse("choice", linkedMapOf(2 to listOf(b), 1 to listOf(a))))) shouldBe
            ReplaySpec.canonicalProcessed(record)

        (ReplaySpec.canonicalProcessed(record.copy(response = CardsSelectedResponse("choice", listOf(a, b)))) !=
            ReplaySpec.canonicalProcessed(record.copy(response = CardsSelectedResponse("choice", listOf(b, a)))))
            .shouldBe(true)
    }

    test("state hashing resolves polymorphic component descriptors before sorting sets") {
        val card = fullCatalogRegistry.value.requireCard("Forest")
        val component = CardComponent(
            cardDefinitionId = "fixture", name = card.name, manaCost = card.manaCost,
            typeLine = card.typeLine, colors = linkedSetOf(Color.GREEN, Color.RED),
        )
        val id = EntityId("a")
        val state = GameState(entities = mapOf(id to ComponentContainer.of(component)))
        val reordered = state.copy(entities = mapOf(id to ComponentContainer.of(
            component.copy(colors = linkedSetOf(Color.RED, Color.GREEN)),
        )))

        ReplaySpec.hashState(reordered) shouldBe ReplaySpec.hashState(state)
    }

    test("state hashing sorts structured maps and sets, not ordered zone contents") {
        val a = EntityId("a")
        val b = EntityId("b")
        val library = ZoneKey(a, Zone.LIBRARY)
        val hand = ZoneKey(b, Zone.HAND)
        val state = GameState(
            zones = linkedMapOf(library to listOf(a, b), hand to emptyList()),
            priorityPassedBy = linkedSetOf(a, b),
        )
        val reordered = state.copy(
            zones = linkedMapOf(hand to emptyList(), library to listOf(a, b)),
            priorityPassedBy = linkedSetOf(b, a),
        )

        ReplaySpec.hashState(reordered) shouldBe ReplaySpec.hashState(state)
        (ReplaySpec.hashState(state.copy(zones = mapOf(library to listOf(b, a), hand to emptyList())))
            != ReplaySpec.hashState(state)) shouldBe true
    }

    test("type-changing effects hash without discriminator collisions and preserve nested set semantics") {
        val a = EntityId("a")
        val b = EntityId("b")
        val addition = ContinuousEffectData(
            Modification.AddType("Creature"), AffectsFilter.SpecificEntities(linkedSetOf(a, b)),
        )
        val removal = ContinuousEffectData(Modification.RemoveType("Land"))

        fun state(effect: ContinuousEffectData) = GameState(
            entities = mapOf(a to ComponentContainer.of(ContinuousEffectSourceComponent(listOf(effect, removal)))),
            deterministicMath = true,
        )

        ReplaySpec.hashState(state(addition.copy(
            affectsFilter = AffectsFilter.SpecificEntities(linkedSetOf(b, a)),
        ))) shouldBe ReplaySpec.hashState(state(addition))
        (ReplaySpec.hashState(state(addition.copy(modification = Modification.AddType("Artifact"))))
            != ReplaySpec.hashState(state(addition))) shouldBe true
    }
})
