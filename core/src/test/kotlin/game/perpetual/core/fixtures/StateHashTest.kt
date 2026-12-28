package game.perpetual.core.fixtures

import game.perpetual.core.contracts.Animals
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.SimState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import java.lang.reflect.Field
import java.util.TreeSet

class StateHashTest {
    @Test
    fun `equal states have equal hashes`() {
        assertEquals(stateHash(makeState()), stateHash(makeState()))
        assertEquals(stateHash(makeFullState()), stateHash(makeFullState()))
        assertNotEquals(stateHash(makeState()), stateHash(makeFullState()))
    }

    /** Goes through every object in a full state and changes each field once. A field that is added later is covered too. */
    @Test
    fun `a change in any field changes the hash`() {
        val state = makeFullState()
        val before = stateHash(state)
        val walk = Walk { path -> assertNotEquals(before, stateHash(state), "$path does not count") }

        walk.fieldsOf(state, "state")

        assertEquals(before, stateHash(state), "the walk did not put everything back")
        assertEquals(
            setOf("Animals.columns", "Animals.index", "Humans.columns", "Humans.index", "TechTree.actionById", "TechTree.nodeById"),
            walk.skipped,
        )
        val expected = setOf(
            "ActionDef", "Air", "Animals", "AnimalSpecies", "Bond", "DepositSeen", "Did", "Experience",
            "Humans", "Job", "Language", "Material", "MaterialSeen", "Memory", "Mind", "PastLife",
            "PhenomenonSeen", "PlantSpecies", "Record", "Settlement", "SimEvent", "SimState", "Soul", "Storm",
            "Strain", "TechNode", "TechTree", "TileHold", "WaterBody", "World", "WorldSpec", "YearCount",
        )
        assertEquals(expected, walk.classes.toSet())
    }

    @Test
    fun `what a removed person leaves behind does not count`() {
        val s = makeFullState()
        val before = stateHash(s)
        s.humans.remove(s.humans.add(9_999).also { s.humans.health[it] = 5f })
        assertEquals(before, stateHash(s))
    }

    @Test
    fun `the order in which minds were added does not count`() {
        fun withMinds(ids: List<Int>) = makeState { for (id in ids) minds[id] = Mind(ArrayList(), ArrayList(), intArrayOf(id)) }

        val far = 1 shl 20 // lands in the same place of a small hash table as 0
        assertEquals(stateHash(withMinds(listOf(0, far, 5))), stateHash(withMinds(listOf(5, far, 0))))
    }

    /**
     * Changes one value at a time, calls [check] and puts the value back. Each change is as small as it can be, because a hash that
     * rounds a number, drops half of it or only counts letters would miss just those.
     */
    private class Walk(private val check: (path: String) -> Unit) {
        val classes = TreeSet<String>()
        val skipped = TreeSet<String>()

        fun fieldsOf(owner: Any, path: String) {
            val type = owner.javaClass.simpleName
            val (public, private) = contractFields(owner.javaClass)
            classes += type
            skipped += private.map { "$type.${it.name}" }
            val slots = (owner as? Humans)?.run { count to id.size } ?: (owner as? Animals)?.run { count to id.size }
            for (field in public) {
                val value = field.get(owner)
                val name = "$path.${field.name}"
                if (slots != null && value.javaClass.isArray) {
                    elementsOf(value, sizeOf(value) / slots.second * slots.first, name)
                    continue
                }
                for (other in if (value == null) listOf(somethingFor(field)) else others(value)) {
                    field.set(owner, other)
                    check("$name ($type.${field.name}) as $other instead of $value")
                }
                field.set(owner, value)
                inside(value, name)
            }
        }

        private fun inside(value: Any?, path: String) {
            when {
                value == null -> Unit
                value.javaClass.isArray -> elementsOf(value, sizeOf(value), path)
                value is Collection<*> -> ends(value.size).forEach { inside(value.elementAt(it), "$path[$it]") }
                value is Map<*, *> -> value.forEach { (key, element) -> inside(element, "$path[$key]") }
                isContract(value) -> fieldsOf(value, path)
            }
        }

        /** Of the [size] elements that count, those at both ends and one in the middle. */
        private fun elementsOf(array: Any, size: Int, path: String) {
            if (size == 0) return
            for (i in setOf(0, size / 2, size - 1)) {
                val value = elementOf(array, i)
                for (other in value?.let(::others)?.ifEmpty { listOf(null) }.orEmpty()) {
                    java.lang.reflect.Array.set(array, i, other)
                    check("$path[$i] as $other instead of $value")
                }
                java.lang.reflect.Array.set(array, i, value)
                inside(value, "$path[$i]")
            }
        }

        /** The first and last few of [size]: enough of the 330 nodes, which are alike in the middle. */
        private fun ends(size: Int) = (0 until size).filter { it < 8 || it >= size - 8 }

        private fun somethingFor(field: Field): Any = if (field.type == String::class.java) "" else 0

        /** Values close to [value]. None for an object of the contracts, which is changed field by field. */
        private fun others(value: Any): List<Any> = when (value) {
            is Int -> listOf(value + 1, value xor Int.MIN_VALUE)
            is Long -> listOf(value + 1, value xor Long.MIN_VALUE)
            is Short -> listOf((value + 1).toShort(), (value.toInt() xor 0x8000).toShort())
            is Byte -> listOf((value + 1).toByte(), (value.toInt() xor 0x80).toByte())
            is Float -> listOf(Math.nextUp(value), -value)
            is Boolean -> listOf(!value)
            is String -> listOf("$value.") + if (value.isEmpty()) emptyList() else listOf(value.dropLast(1) + (value.last() + 1))
            is Enum<*> -> value.javaClass.enumConstants.filter { it != value }
            is ArrayDeque<*> -> listOf(ArrayDeque(value + value.first()), ArrayDeque(value.reversed()))
            is List<*> -> listOf(ArrayList(value + value.firstOrNull())) + changedLast(value) + turnedRound(value)
            is Map<*, *> -> otherMaps(value)
            else -> if (value.javaClass.isArray) listOf(longer(value)) else emptyList()
        }

        /** One entry less, another key, and another value where [inside] does not go. */
        private fun otherMaps(map: Map<*, *>): List<Any> {
            fun changed(change: MutableMap<Any?, Any?>.() -> Unit) = LinkedHashMap<Any?, Any?>(map).apply(change)
            val (key, value) = map.entries.firstOrNull() ?: return listOf(changed { put(1, 1f) })
            return listOf(changed { remove(key) }, changed { put(others(key!!).last(), remove(key)) }) +
                others(value!!).filter { !isContract(value) }.map { other -> changed { put(key, other) } }
        }

        private fun changedLast(list: List<*>): List<Any> = list.lastOrNull()?.takeIf {
            it is Enum<*> || it is String || it is Int
        }?.let(::others).orEmpty().map { ArrayList(list.dropLast(1) + it) }

        private fun turnedRound(list: List<*>): List<Any> = if (list.size < 2) emptyList() else listOf(ArrayList(list.reversed()))

        private fun longer(array: Any): Any = java.lang.reflect.Array.newInstance(array.javaClass.componentType, sizeOf(array) + 1).also {
            @Suppress("SuspiciousSystemArraycopy")
            System.arraycopy(array, 0, it, 0, sizeOf(array))
        }
    }
}
