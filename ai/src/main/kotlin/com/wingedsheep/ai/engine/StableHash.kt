package com.wingedsheep.ai.engine

import java.lang.reflect.Array as ReflectArray
import java.lang.reflect.Modifier
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass

/** Structural hashing for replay's repetition guard, without JVM enum/class identity hashes. */
internal class StableHash {
    private val values = IdentityHashMap<Any, Int>()
    private val active = IdentityHashMap<Any, Boolean>()

    fun hash(value: Any?): Int = when (value) {
        null -> 0
        is String, is Number, is Boolean, is Char -> value.hashCode()
        is Enum<*> -> value.name.hashCode()
        is Class<*> -> value.name.hashCode()
        is KClass<*> -> value.java.name.hashCode()
        is UInt, is ULong, is UShort, is UByte -> value.toString().hashCode()
        else -> cached(value)
    }

    private fun cached(value: Any): Int {
        values[value]?.let { return it }
        check(active.put(value, true) == null) { "Cyclic data is not a replay game fact." }

        val result = when (value) {
            is Map<*, *> -> value.entries.sumOf { hash(it.key) xor hash(it.value) }
            is Set<*> -> value.sumOf(::hash)
            is Iterable<*> -> value.fold(1) { h, item -> 31 * h + hash(item) }
            else -> if (value.javaClass.isArray) {
                (0 until ReflectArray.getLength(value)).fold(1) { h, at ->
                    31 * h + hash(ReflectArray.get(value, at))
                }
            } else {
                readers.computeIfAbsent(value.javaClass, ::readersFor)
                    .fold(value.javaClass.name.hashCode()) { h, read -> 31 * h + hash(read(value)) }
            }
        }
        active.remove(value)
        values[value] = result
        return result
    }

    companion object {
        private val components = Regex("component([0-9]+)(?:-.*)?")
        private val readers = ConcurrentHashMap<Class<*>, List<(Any) -> Any?>>()

        private fun readersFor(type: Class<*>): List<(Any) -> Any?> {
            // Data-class components exclude body properties such as GameState's projection cache.
            val methods = type.declaredMethods.filter {
                it.parameterCount == 0 && !it.isBridge && components.matches(it.name)
            }.sortedBy { components.matchEntire(it.name)!!.groupValues[1].toInt() }

            if (methods.isNotEmpty()) {
                return methods.map { method ->
                    method.trySetAccessible()
                    val read: (Any) -> Any? = { value -> method.invoke(value) }
                    read
                }
            }

            val fields = generateSequence(type) { it.superclass }
                .flatMap { it.declaredFields.asSequence() }
                .filter { !Modifier.isStatic(it.modifiers) }
                .sortedBy { "${it.declaringClass.name}.${it.name}" }

            return fields.map { field ->
                field.trySetAccessible()
                val read: (Any) -> Any? = { value -> field.get(value) }
                read
            }.toList()
        }
    }
}
