package game.perpetual.core.contracts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class SlotTableTest {
    @Test
    fun `removing a person moves the last one, whole, into the gap`() {
        val humans = Humans(nodeCount = 6, actionCount = 6, capacity = 5)
        for (id in intArrayOf(40, 41, 42)) humans.add(id)
        fillSlot(humans, slot = 2, value = 7)

        humans.remove(0)

        assertEquals(2, humans.count)
        assertEquals(listOf(0, 1, -1, -1), listOf(42, 41, 40, 999).map(humans::slotOf))
        assertEquals(42, humans.id[0])
        for ((name, values) in slotValues(humans, 0)) if (name != "id") assertEquals(setOf<Any?>(7), values.toSet(), name)
    }

    @Test
    fun `a new person starts clear, whoever had the slot before`() {
        val fresh = Humans(nodeCount = 6, actionCount = 6, capacity = 5)
        fresh.add(41)
        val expected = slotValues(fresh, 0)
        val none = setOf(
            "mother", "father", "settlement", "soul", "infection", "dueTick", "unbornFather", "unbornSouls", "purpose", "action", "target",
            "home", "doing",
        )
        for ((name, values) in expected - "id") {
            val clear = if (name == "name") {
                null
            } else if (name in none) {
                -1
            } else {
                0
            }
            assertEquals(setOf<Any?>(clear), values.toSet(), name)
        }

        val used = Humans(nodeCount = 6, actionCount = 6, capacity = 5)
        used.add(40)
        fillSlot(used, slot = 0, value = 7)
        used.remove(0)
        used.add(41)
        assertEquals(expected, slotValues(used, 0))
    }

    @Test
    fun `removing an animal moves the last one, whole, into the gap`() {
        val animals = Animals(capacity = 5)
        for (id in intArrayOf(40, 41, 42)) animals.add(id)
        fillSlot(animals, slot = 2, value = 7)

        animals.remove(1)

        assertEquals(2, animals.count)
        assertEquals(listOf(40, 42), animals.id.take(2))
        assertEquals(listOf(0, 1, -1, -1), listOf(40, 42, 41, -1).map(animals::slotOf))
        for ((name, values) in slotValues(animals, 1)) if (name != "id") assertEquals(setOf<Any?>(7), values.toSet(), name)

        animals.remove(1)
        animals.add(43)
        assertEquals(-1, animals.dueTick[1])
        assertEquals(-1, animals.owner[1])
        assertEquals(0f, animals.health[1])
    }

    @Test
    fun `slotOf stays right through thousands of births and deaths`() {
        val humans = Humans(nodeCount = 0, actionCount = 0, capacity = 300)
        val expected = ArrayList<Int>()
        var nextId = 0
        var turn = 1L
        repeat(20_000) {
            turn = turn * 6364136223846793005 + 1442695040888963407
            val draw = (turn ushr 33).toInt()
            if (expected.size < 300 && (expected.isEmpty() || draw % 100 < 52)) {
                nextId += 1 + draw % 97
                expected += nextId
                humans.add(nextId)
            } else {
                val slot = draw % expected.size
                val gone = expected[slot]
                val last = expected.removeLast()
                if (slot < expected.size) expected[slot] = last
                humans.remove(slot)
                assertEquals(-1, humans.slotOf(gone))
            }
            if (it % 100 == 0) for (slot in expected.indices) assertEquals(slot, humans.slotOf(expected[slot]))
        }
        assertEquals(expected, humans.id.take(humans.count))
    }

    @Test
    fun `mistakes are refused`() {
        val animals = Animals(capacity = 2)
        animals.add(5)
        assertThrows(IllegalArgumentException::class.java) { animals.add(5) }
        assertThrows(IllegalArgumentException::class.java) { animals.remove(1) }

        val humans = Humans(nodeCount = 1, actionCount = 1, capacity = 1)
        humans.add(5)
        assertThrows(IllegalStateException::class.java) { humans.add(6) }
        assertThrows(IllegalArgumentException::class.java) { humans.remove(1) }
        assertThrows(IllegalArgumentException::class.java) { Humans(nodeCount = 1, actionCount = 1).apply { add(5) }.add(5) }
        assertEquals(-1, humans.slotOf(-1))
        assertNull(humans.name[0])
    }

    /** The array properties with the values that belong to [slot]; whole numbers as Int, so that they compare. */
    private fun slotValues(table: Any, slot: Int): Map<String, List<Any?>> = arrays(table).mapValues { (_, array) ->
        val perSlot = java.lang.reflect.Array.getLength(array) / capacity(table)
        List(perSlot) { i ->
            when (val v = java.lang.reflect.Array.get(array, slot * perSlot + i)) {
                is Number -> v.toInt()
                is Boolean -> if (v) 7 else 0
                is String -> 7
                else -> v
            }
        }
    }

    private fun fillSlot(table: Any, slot: Int, value: Int) {
        for ((name, array) in arrays(table)) {
            if (name == "id") continue
            val perSlot = java.lang.reflect.Array.getLength(array) / capacity(table)
            for (i in slot * perSlot until (slot + 1) * perSlot) {
                when (array) {
                    is IntArray -> array[i] = value
                    is ShortArray -> array[i] = value.toShort()
                    is ByteArray -> array[i] = value.toByte()
                    is LongArray -> array[i] = value.toLong()
                    is FloatArray -> array[i] = value.toFloat()
                    is BooleanArray -> array[i] = true
                    else -> java.lang.reflect.Array.set(array, i, "someone")
                }
            }
        }
    }

    private fun capacity(table: Any): Int = if (table is Humans) table.id.size else (table as Animals).id.size

    private fun arrays(table: Any): Map<String, Any> = table.javaClass.declaredFields
        .filter { it.type.isArray }
        .onEach { it.isAccessible = true }
        .associate { it.name to it.get(table) }
        .toSortedMap()
}
