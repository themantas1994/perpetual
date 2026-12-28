package game.perpetual.core.fixtures

import game.perpetual.core.contracts.Animals
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.SimState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.TreeMap

class FullStateTest {
    /**
     * A save that leaves out a field gives it back empty: 0, -1, false, null, no text, no entries or the first entry of an enum. A
     * test that compares states can see that only if the full state holds something else in that field at least once.
     */
    @Test
    fun `every field holds something else than nothing at least once`() {
        assertEquals(emptyList<String>(), emptyFieldsOf(makeFullState()))
    }

    /** Without this the test above could pass because it looks at nothing. */
    @Test
    fun `it is noticed when any array is empty`() {
        val owners = listOf<(SimState) -> Any>({ it }, { it.world }, { it.humans }, { it.animals })
        for (ownerOf in owners) {
            val type = ownerOf(makeFullState()).javaClass
            for (field in contractFields(type).first.filter { it.type.componentType?.isPrimitive == true }) {
                val state = makeFullState()
                val array = field.get(ownerOf(state))
                val nothing = elementOf(java.lang.reflect.Array.newInstance(field.type.componentType, 1), 0)
                for (i in 0 until sizeOf(array)) java.lang.reflect.Array.set(array, i, nothing)

                val name = "${type.simpleName}.${field.name}"
                assertTrue(emptyFieldsOf(state).any { it == name || it.startsWith("$name[") }, name)
            }
        }
    }

    @Test
    fun `the air differs from that of a new world`() {
        val s = makeFullState()
        assertEquals(4, setOf(defaultAir, s.spec.air, s.world.airBase, s.world.air).size)
        assertNotEquals(SimState(s.spec, s.tree).world.airBase, s.world.airBase)
    }

    private fun emptyFieldsOf(state: SimState) = Fields().apply { visit(state) }.filled.filterValues { !it }.keys.toList()

    private class Fields {
        /** `Type.field`, or `Type.field[position]` where each position has a meaning of its own. */
        val filled = TreeMap<String, Boolean>()

        fun visit(owner: Any) {
            val slots = (owner as? Humans)?.run { count to id.size } ?: (owner as? Animals)?.run { count to id.size }
            for (field in contractFields(owner.javaClass).first) {
                val name = "${owner.javaClass.simpleName}.${field.name}"
                val value = field.get(owner)
                when {
                    slots != null && value.javaClass.isArray -> {
                        val perSlot = sizeOf(value) / slots.second
                        for (i in 0 until slots.first * perSlot) note("$name[${i % perSlot}]", elementOf(value, i))
                    }

                    value != null && value.javaClass.componentType?.isPrimitive == true -> {
                        // A long array counts by what it holds: that it is there says nothing
                        if (sizeOf(value) <= LONGEST_TABLE) note(name, value)
                        val position = { i: Int -> if (sizeOf(value) <= LONGEST_TABLE) "[$i]" else "" }
                        for (i in 0 until sizeOf(value)) note(name + position(i), elementOf(value, i))
                    }

                    else -> {
                        note(name, value)
                        inside(value)
                    }
                }
            }
        }

        private fun inside(value: Any?) {
            when (value) {
                null, is Enum<*> -> Unit
                is Array<*> -> value.forEach(::inside)
                is Collection<*> -> value.forEach(::inside)
                is Map<*, *> -> value.values.forEach(::inside)
                else -> if (isContract(value)) visit(value)
            }
        }

        private fun note(name: String, value: Any?) {
            val nothing = when (value) {
                null -> true
                is Number -> value.toDouble() == 0.0 || value.toDouble() == -1.0
                is Boolean -> !value
                is String -> value.isEmpty()
                is Enum<*> -> value.ordinal == 0
                is Collection<*> -> value.isEmpty()
                is Map<*, *> -> value.isEmpty()
                is Array<*> -> value.all { it == null }
                else -> value.javaClass.isArray && sizeOf(value) == 0
            }
            filled[name] = filled[name] == true || !nothing
        }

        private companion object {
            /** Longer arrays have an entry for each tile, node or action. */
            const val LONGEST_TABLE = 40
        }
    }
}
