package game.perpetual.core.fixtures

import game.perpetual.core.contracts.Animals
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.SimState
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * One number for everything in a state: two states with the same number are the same, for all a test needs to know. It goes through
 * every public property of the contract types, so a field that is added later counts without a change here.
 *
 * Left out: the slots of people and animals from `count` on, which hold what the dead left behind, and the order in which a map
 * was filled.
 */
fun stateHash(s: SimState): Long = StateHasher().apply { add(s) }.value

private class StateHasher {
    var value = 1L
        private set

    /** Each step can be undone, so a single different value always gives a different result. */
    private fun mix(x: Long) {
        value = (value xor x) * -0x61c8864680b583ebL
        value = value xor (value ushr 32)
    }

    fun add(v: Any?) {
        when (v) {
            null -> mix(NOTHING)

            is Float -> mix(v.toRawBits().toLong())

            is Number -> mix(v.toLong())

            // Int, Long, Short and Byte; the contracts have no Double

            is Boolean -> mix(if (v) 1 else 0)

            is String -> {
                mix(v.length.toLong())
                for (c in v) mix(c.code.toLong())
            }

            is Enum<*> -> mix(v.ordinal.toLong())

            is Map<*, *> -> {
                mix(v.size.toLong())
                for ((key, element) in v.entries.sortedWith { a, b -> compareValues(a.key as Comparable<*>, b.key as Comparable<*>) }) {
                    add(key)
                    add(element)
                }
            }

            is Collection<*> -> {
                mix(v.size.toLong())
                for (element in v) add(element)
            }

            else -> if (v.javaClass.isArray) addArray(v, sizeOf(v)) else addProperties(v)
        }
    }

    private fun addProperties(owner: Any) {
        val slots = when (owner) {
            is Humans -> owner.id.size
            is Animals -> owner.id.size
            else -> 0
        }
        val alive = (owner as? Humans)?.count ?: (owner as? Animals)?.count ?: 0
        add(owner.javaClass.simpleName)
        for (getter in properties.getOrPut(owner.javaClass) { propertiesOf(owner.javaClass) }) {
            val v = getter.invoke(owner)
            if (slots > 0 && v.javaClass.isArray) addArray(v, sizeOf(v) / slots * alive) else add(v)
        }
    }

    private fun addArray(array: Any, size: Int) {
        mix(size.toLong())
        when (array) {
            is ByteArray -> for (i in 0 until size) mix(array[i].toLong())
            is ShortArray -> for (i in 0 until size) mix(array[i].toLong())
            is IntArray -> for (i in 0 until size) mix(array[i].toLong())
            is LongArray -> for (i in 0 until size) mix(array[i])
            is FloatArray -> for (i in 0 until size) mix(array[i].toRawBits().toLong())
            is BooleanArray -> for (i in 0 until size) mix(if (array[i]) 1 else 0)
            is Array<*> -> for (i in 0 until size) add(array[i])
            else -> error("no hash for ${array.javaClass}")
        }
    }

    private fun sizeOf(array: Any) = java.lang.reflect.Array.getLength(array)

    private companion object {
        const val NOTHING = 0x6E6F7468696E67L
        val CONTRACTS = SimState::class.java.name.substringBeforeLast('.')
        val properties = HashMap<Class<*>, List<Method>>()

        /** The getters of the public properties that hold a value, by name. */
        fun propertiesOf(type: Class<*>): List<Method> {
            check(type.name.startsWith(CONTRACTS)) { "no hash for $type" }
            val getters = type.methods.filter { it.parameterCount == 0 }.associateBy { it.name }
            return type.declaredFields
                .filter { !Modifier.isStatic(it.modifiers) }
                .sortedBy { it.name }
                .mapNotNull { getters["get" + it.name.replaceFirstChar(Char::uppercaseChar)] ?: getters[it.name] }
        }
    }
}
