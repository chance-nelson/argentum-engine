package com.wingedsheep.ai.arena

import com.wingedsheep.ai.engine.budget.EffortBudgetPolicy
import com.wingedsheep.ai.engine.evaluation.EvalWeights
import com.wingedsheep.engine.core.engineSerializersModule
import com.wingedsheep.engine.core.DecisionResponse
import com.wingedsheep.engine.core.GameAction
import com.wingedsheep.engine.core.PendingDecision
import com.wingedsheep.engine.registry.CardRegistry
import com.wingedsheep.engine.state.GameState
import com.wingedsheep.sdk.model.CardDefinition
import com.wingedsheep.sdk.serialization.CardSerialization
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.getPolymorphicDescriptors
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Immutable provenance, computed once per series/batch or lazily once per persistent feed. */
data class ReplayProvenance(val engineFingerprint: String, val registryFingerprint: String) {
    companion object {
        private val engineFingerprint by lazy {
            val hashes = sortedMapOf<String, String>()
            for (property in listOf("java.runtime.version", "java.vendor")) {
                hashes["runtime/$property"] = ReplaySpec.hash(
                    System.getProperty(property, "").toByteArray(Charsets.UTF_8),
                )
            }

            for (root in System.getProperty("java.class.path").split(File.pathSeparator).map(::File)) {
                if (root.isDirectory) {
                    root.walkTopDown().filter { it.isFile }.forEach { file ->
                        val name = file.relativeTo(root).invariantSeparatorsPath
                        if (name.startsWith("com/wingedsheep/") || root.path.contains("/build/resources/")) {
                            if (name !in hashes) hashes[name] = ReplaySpec.hash(file.readBytes())
                        }
                    }
                } else if (root.extension == "jar") {
                    ZipFile(root).use { zip ->
                        val entries = zip.entries().asSequence().filter { !it.isDirectory }.toList()
                        val projectJar = entries.any { it.name.startsWith("com/wingedsheep/") }
                        if (!projectJar && !root.name.startsWith("gradle-")) {
                            hashes["dependency/${root.name}"] = ReplaySpec.hash(root.readBytes())
                        }

                        entries.forEach { entry ->
                            if (entry.name.startsWith("com/wingedsheep/") ||
                                projectJar && !entry.name.startsWith("META-INF/")
                            ) {
                                if (entry.name !in hashes) {
                                    hashes[entry.name] = zip.getInputStream(entry).use {
                                        ReplaySpec.hash(it.readBytes())
                                    }
                                }
                            }
                        }
                    }
                }
            }
            check(hashes.keys.any { it.endsWith("/AIPlayer.class") }) { "Cannot fingerprint engine classes." }
            ReplaySpec.hash(hashes.entries.joinToString("\n") { "${it.key}=${it.value}" }.toByteArray())
        }

        fun create(registry: CardRegistry): ReplayProvenance {
            val digest = MessageDigest.getInstance("SHA-256")
            for (name in registry.allCardNames().sorted()) {
                val card = ReplaySpec.canonicalCard(registry.requireCard(name))
                digest.update(name.toByteArray(Charsets.UTF_8))
                digest.update(0.toByte())
                digest.update(ReplaySpec.canonical(card).toString().toByteArray(Charsets.UTF_8))
                digest.update(0.toByte())
            }

            return ReplayProvenance(engineFingerprint, ReplaySpec.hex(digest.digest()))
        }
    }
}

/** REPLAY-v1 identity excludes locations, timing, attempt IDs, and concurrency. */
@OptIn(ExperimentalSerializationApi::class)
object ReplaySpec {
    private val stateJson = Json {
        serializersModule = engineSerializersModule
        classDiscriminator = "@replayType"
        encodeDefaults = true
        explicitNulls = false
        allowStructuredMapKeys = true
    }

    fun create(
        config: MatchSeriesConfig,
        seat0: DeckList,
        seat1: DeckList,
        seed: Long,
        provenance: ReplayProvenance,
    ): JsonObject = buildJsonObject {
        put("effortVersion", EffortBudgetPolicy.VERSION)
        put("effort", requireNotNull(config.effort))
        put("seed", seed)
        put("agent", config.agentName)
        put("profile", config.agent.profile.id)
        put("budgetPolicy", config.agent.profile.budgetPolicy.toString())
        put("evalWeightsId", config.agent.profile.evalWeightsId)
        put("evalWeightsHash", hash(CardSerialization.compactJson
            .encodeToJsonElement(EvalWeights.resolve(config.agent.profile.evalWeightsId))
            .toString().toByteArray(Charsets.UTF_8)))
        put("engineFingerprint", provenance.engineFingerprint)
        put("registryFingerprint", provenance.registryFingerprint)
        put("setup", TableSetup.HEADS_UP.id)
        put("maxTurns", config.maxTurns)
        put("maxActions", TableGameRunner.DEFAULT_MAX_ACTIONS)
        put("skipMulligans", true)
        for ((key, deck) in listOf("seat0" to seat0, "seat1" to seat1)) {
            putJsonObject(key) {
                put("name", deck.name)
                putJsonObject("mainboard") { deck.mainboard.toSortedMap().forEach { (name, n) -> put(name, n) } }
                putJsonObject("sideboard") { deck.sideboard.toSortedMap().forEach { (name, n) -> put(name, n) } }
            }
        }
    }

    fun canonical(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(element.toSortedMap().mapValues { canonical(it.value) })
        is JsonArray -> JsonArray(element.map(::canonical))
        else -> element
    }

    private fun canonical(
        element: JsonElement,
        descriptor: SerialDescriptor,
        json: Json = stateJson,
    ): JsonElement {
        if (element is JsonObject && descriptor.kind == PolymorphicKind.SEALED) {
            val alternatives = descriptor.getElementDescriptor(1)
            val type = element[json.configuration.classDiscriminator]?.jsonPrimitive?.content
            val index = type?.let(alternatives::getElementIndex) ?: -1
            if (index >= 0) return canonical(element, alternatives.getElementDescriptor(index), json)
        }
        if (element is JsonObject && descriptor.kind == PolymorphicKind.OPEN) {
            val type = element[json.configuration.classDiscriminator]?.jsonPrimitive?.content
            val actual = json.serializersModule.getPolymorphicDescriptors(descriptor)
                .firstOrNull { it.serialName == type }
            if (actual != null) return canonical(element, actual, json)
        }

        return when (element) {
            is JsonObject -> JsonObject(element.toSortedMap().mapValues { (key, value) ->
                if (descriptor.kind == StructureKind.MAP) {
                    canonical(value, descriptor.getElementDescriptor(1), json)
                } else {
                    val index = descriptor.getElementIndex(key)
                    if (index >= 0) canonical(value, descriptor.getElementDescriptor(index), json) else canonical(value)
                }
            })
            is JsonArray -> when (descriptor.kind) {
                StructureKind.MAP -> {
                    check(element.size % 2 == 0)
                    val pairs = element.chunked(2).map { (key, value) ->
                        listOf(canonical(key, descriptor.getElementDescriptor(0), json),
                            canonical(value, descriptor.getElementDescriptor(1), json))
                    }.sortedBy { it[0].toString() }
                    JsonArray(pairs.flatten())
                }
                StructureKind.LIST -> {
                    val children = element.map { canonical(it, descriptor.getElementDescriptor(0), json) }
                    JsonArray(if (descriptor.serialName.endsWith("Set")) children.sortedBy { it.toString() } else children)
                }
                else -> canonical(element)
            }
            else -> element
        }
    }

    fun canonicalProcessed(processed: ProcessedAction): JsonElement = canonical(buildJsonObject {
        put("seat", processed.seat)
        put("turn", processed.turn)
        put("step", processed.step)
        put("accepted", processed.error == null)
        processed.action?.let {
            put("action", canonical(stateJson.encodeToJsonElement(it), GameAction.serializer().descriptor))
        }
        processed.decision?.let {
            put("decision", canonical(stateJson.encodeToJsonElement(it), PendingDecision.serializer().descriptor))
        }
        processed.response?.let {
            put("response", canonical(stateJson.encodeToJsonElement(it), DecisionResponse.serializer().descriptor))
        }
    })

    fun canonicalCard(card: CardDefinition): JsonElement = canonical(
        CardSerialization.compactJson.encodeToJsonElement(card), CardDefinition.serializer().descriptor,
        CardSerialization.compactJson,
    )

    fun hash(element: JsonElement): String =
        hash(canonical(element).toString().toByteArray(Charsets.UTF_8))

    fun hashState(state: GameState): String = hash(canonical(
        stateJson.encodeToJsonElement(state), GameState.serializer().descriptor,
    ))

    fun hash(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(bytes))

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}
