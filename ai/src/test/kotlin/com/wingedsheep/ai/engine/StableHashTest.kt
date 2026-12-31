package com.wingedsheep.ai.engine

import com.wingedsheep.sdk.core.Color
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class StableHashTest : FunSpec({
    test("enum and class hashes remain identical across independent class loaders") {
        val type = Color::class.java
        val bytes = type.getResourceAsStream("/${type.name.replace('.', '/')}.class")!!.use { it.readBytes() }
        val loader = object : ClassLoader(type.classLoader) {
            fun cloneType(): Class<*> = defineClass(type.name, bytes, 0, bytes.size)
        }
        val cloned = loader.cloneType()
        val color = cloned.enumConstants.first { (it as Enum<*>).name == Color.GREEN.name }
        (color === Color.GREEN) shouldBe false

        StableHash().hash(mapOf(type to setOf(Color.GREEN))) shouldBe
            StableHash().hash(mapOf(cloned to setOf(color)))
        StableHash().hash(setOf(Color.RED, Color.GREEN)) shouldBe
            StableHash().hash(linkedSetOf(Color.GREEN, Color.RED))
        StableHash().hash(listOf(Color.RED, Color.GREEN)) shouldNotBe
            StableHash().hash(listOf(Color.GREEN, Color.RED))
    }
})
