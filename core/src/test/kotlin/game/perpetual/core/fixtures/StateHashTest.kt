package game.perpetual.core.fixtures

import game.perpetual.core.contracts.Animals
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.SimState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.lang.reflect.Field
import java.lang.reflect.Modifier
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
        assertEquals(setOf("Animals.columns", "Humans.columns", "Humans.index", "TechTree.actionById", "TechTree.nodeById"), walk.skipped)
        val expected = setOf(
            "ActionDef", "Air", "Animals", "AnimalSpecies", "Bond", "DepositSeen", "Did", "Experience", "Humans", "Language", "Material",
            "MaterialSeen", "Memory", "Mind", "PastLife", "PhenomenonSeen", "PlantSpecies", "Record", "Settlement", "SimEvent", "SimState",
            "Soul", "Storm", "Strain", "TechNode", "TechTree", "TileHold", "WaterBody", "World", "WorldSpec",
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

    private class Walk(private val check: (path: String) -> Unit) {
        val classes = TreeSet<String>()
        val skipped = TreeSet<String>()

        fun fieldsOf(owner: Any, path: String) {
            classes += owner.javaClass.simpleName
            for (field in owner.javaClass.declaredFields.filter { !Modifier.isStatic(it.modifiers) }) {
                val name = "${owner.javaClass.simpleName}.${field.name}"
                if (owner.javaClass.methods.none { it.parameterCount == 0 && it.name in getters(field) }) {
                    skipped += name
                    continue
                }
                field.isAccessible = true
                val value = field.get(owner)
                val slots = (owner as? Humans)?.run { count to id.size } ?: (owner as? Animals)?.run { count to id.size }
                if (slots != null && value.javaClass.isArray) {
                    val perSlot = java.lang.reflect.Array.getLength(value) / slots.second
                    elementsOf(value, slots.first * perSlot, "$path.${field.name}")
                } else {
                    for (other in otherValues(value, field)) {
                        field.set(owner, other)
                        check("$path.${field.name} of $name")
                    }
                    field.set(owner, value)
                    inside(value, "$path.${field.name}")
                }
            }
        }

        private fun getters(field: Field) = setOf(field.name, "get" + field.name.replaceFirstChar(Char::uppercaseChar))

        private fun inside(value: Any?, path: String) {
            when {
                value == null -> Unit
                value.javaClass.isArray -> elementsOf(value, java.lang.reflect.Array.getLength(value), path)
                value is Collection<*> -> value.forEachIndexed { i, element -> inside(element, "$path[$i]") }
                value is Map<*, *> -> value.forEach { (key, element) -> inside(element, "$path[$key]") }
                value !is Enum<*> && value.javaClass.name.startsWith(SimState::class.java.packageName) -> fieldsOf(value, path)
            }
        }

        /** Changes the first and the last of the [size] elements that count. */
        private fun elementsOf(array: Any, size: Int, path: String) {
            for (i in setOf(0, size - 1)) {
                if (size == 0) return
                val value = java.lang.reflect.Array.get(array, i)
                java.lang.reflect.Array.set(array, i, otherElement(value))
                check("$path[$i]")
                java.lang.reflect.Array.set(array, i, value)
                inside(value, "$path[$i]")
            }
        }

        private fun otherElement(value: Any?): Any? = when (value) {
            is Int -> value + 1
            is Short -> (value + 1).toShort()
            is Byte -> (value + 1).toByte()
            is Long -> value + 1
            is Float -> value + 1f
            is Boolean -> !value
            is String -> "$value."
            else -> null // from something to nothing
        }

        private fun otherValues(value: Any?, field: Field): List<Any?> = when (value) {
            null -> listOf(if (field.type == String::class.java) "" else 0)
            is Enum<*> -> listOf(value.javaClass.enumConstants[(value.ordinal + 1) % value.javaClass.enumConstants.size])
            is ArrayDeque<*> -> listOf(ArrayDeque(value + value.first()))
            is List<*> -> listOf(ArrayList(value + value.firstOrNull()))
            is HashMap<*, *> -> listOf(HashMap(value).apply { remove(value.keys.first()) })
            is Map<*, *> -> listOf(value + ("other" to 1f))
            is Number, is Boolean, is String -> listOf(otherElement(value))
            else -> if (value.javaClass.isArray) listOf(longer(value)) else emptyList()
        }

        private fun longer(array: Any): Any {
            val size = java.lang.reflect.Array.getLength(array)
            return java.lang.reflect.Array.newInstance(array.javaClass.componentType, size + 1).also {
                @Suppress("SuspiciousSystemArraycopy")
                System.arraycopy(array, 0, it, 0, size)
            }
        }
    }

    @Test
    fun `the full state leaves nothing out`() {
        val s = makeFullState()
        val lists = listOf(
            s.world.materials, s.world.bodies, s.world.storms, s.world.holds, s.plantSpecies, s.animalSpecies, s.souls, s.soulQueue,
            s.settlements, s.records, s.chronicle, s.languages, s.minds.values,
        )
        assertTrue(lists.all { it.isNotEmpty() })
        assertTrue(s.humans.count >= 2 && s.animals.count >= 2)
    }
}
