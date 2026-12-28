package game.perpetual.core.save

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.fixtures.phenomenonIds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

/**
 * T-SAV-2. `resources/saves/vN.ppw` is a save of format version N, written by the app of that time. It is never written again: a
 * later version that cannot read it loses players' worlds.
 *
 * `v1.ppw` is `SaveCodec.write(makeFullState(), someRng(), meta, out)` as of version 1. Nothing here reads the fixtures of today:
 * the tree has the ids that the sample's own header names, so a change of the full state or of its tree leaves this test as it is.
 */
class SampleSaveTest {
    private fun sample(version: Int): ByteArray =
        checkNotNull(javaClass.getResourceAsStream("/saves/v$version.ppw")) { "no sample save of version $version" }.use { it.readBytes() }

    @Test
    fun `there is a sample of every version and each loads`() {
        for (version in 1..Migrations.current) {
            val bytes = sample(version)
            assertEquals(version, Parts(bytes).version)
            assertEquals(emptyList<String>(), loaded(bytes, treeOf(bytes)).report, "version $version")
        }
    }

    @Test
    fun `the sample of version 1 holds what was written into it`() {
        val result = loaded(sample(1), treeOf(sample(1)))
        val s = result.state
        val h = s.humans

        assertEquals("Ireka's World", s.name)
        assertEquals(listOf(77_777, 500, 4, 16), listOf(s.tick, s.nextId, s.unborn, s.spec.side))
        assertEquals(-4_821_337_712_345_678, s.spec.seed)
        assertEquals(listOf(150, 3), listOf(s.world.materials.size, s.world.bodies.size))
        assertEquals("Far Lake", s.world.body(200)?.name)
        assertEquals(listOf(1, 1, 3), listOf(s.world.storms.size, s.world.droughtDaysLeft / 100, s.world.holds.size))
        assertEquals(listOf("Meadow grass", "Reed", "Sap tree"), s.plantSpecies.map { it.name })
        assertEquals(listOf("Wolf", "Wildfowl"), s.animalSpecies.map { it.name })
        assertEquals(listOf(200, 201, 202), s.animals.id.take(s.animals.count))
        assertEquals(77_852, s.animals.restUntil[2])
        assertEquals(listOf("Ona", "Tamu", "Ireka"), h.name.take(h.count))
        assertEquals(listOf(401, -1, -1), h.soul.take(h.count))
        assertEquals(402, h.unbornSouls[0])
        assertEquals(listOf(101, 102, 103), s.minds.keys.sorted())
        assertEquals(listOf("Aru", null), s.minds.getValue(101).memories.map { it.otherName }.reversed())
        assertEquals(listOf("Ona", "Bero", "Lumi", "Kesh", "Miro"), s.souls.map { it.firstName })
        assertEquals(listOf(404, 403), s.soulQueue.toList())
        assertEquals(listOf("Ireka", "Oru"), s.settlements.map { it.name })
        assertEquals(mapOf(302 to 4f, 303 to 2f), s.settlements[0].trust)
        assertEquals(listOf(311, 312), s.languages.map { it.id })
        assertEquals(listOf(5, 328), s.jobs.map { it.action })
        assertEquals(listOf(320), s.records.map { it.id })
        assertEquals(listOf("Grey cough", "Marsh fever"), s.strains.mapNotNull { it?.name })
        assertEquals(listOf(70, 80), s.chronicle.map { it.tick })
        assertEquals(listOf(true, false), s.events.map { it.keep })
        assertEquals(3, s.years.size)
        assertEquals(listOf(102, 90), s.pins)
        for ((stream, numbers) in someRng()) assertArrayEquals(numbers, result.rng[stream], "$stream")

        // The long arrays, so that one that is read from the wrong place shows
        assertEquals(SUMS, sums(result))
    }

    /** What the writer of today makes of the sample of today's version is the sample again: the layout has not moved. */
    @Test
    fun `the current format is that of the newest sample`() {
        val bytes = sample(Migrations.current)
        val result = loaded(bytes, treeOf(bytes))
        val header = SaveCodec.readHeader(bytes.inputStream())!!

        val written = ByteArrayOutputStream()
        SaveCodec.write(result.state, result.rng, SaveMeta(header.savedAtMillis, header.gameVersion), written)
        val again = Parts(written.toByteArray())

        val before = Parts(bytes)
        assertEquals(before.chunks.map { it.id }, again.chunks.map { it.id })
        for ((was, now) in before.chunks.zip(again.chunks).dropLast(1)) assertArrayEquals(was.content, now.content, was.id)
        assertArrayEquals(before.header, again.header)
    }

    private fun treeOf(bytes: ByteArray): TechTree {
        val header = Json.parseToJsonElement(Parts(bytes).header.decodeToString()).jsonObject
        fun ids(key: String) = header.getValue(key).jsonArray.map { it.jsonPrimitive.content }
        val nodes = ids("nodes").mapIndexed { i, id ->
            TechNode(i, id, id, 0, IntArray(0), emptyList(), emptyList(), IntArray(0), IntArray(0), IntArray(0), false, 6, 0.001f)
        }
        val actions = ids("actions").mapIndexed { i, id -> ActionDef(i, id, Purpose.STUDY, Mode.STUDY, tier = 0, givenBy = 0) }
        return TechTree(nodes, actions, phenomenonIds, header.getValue("treeVersion").jsonPrimitive.content.toInt())
    }

    private fun sums(result: LoadResult.Loaded): List<Long> {
        val s = result.state
        val w = s.world
        val h = s.humans
        val tiles = listOf(
            w.material, w.water, w.mined, w.moisture, w.fireDays, w.floodDays, w.fatigue, w.taint, w.siteType, w.siteLevel,
            w.siteCondition, w.powered, w.carrion, w.carrionDays, w.litByPerson, s.plants, s.nodeState,
        )
        return tiles.map { array -> array.sumOf { it.toLong() } } + listOf(
            w.tended.sumOf { it.toLong() },
            s.supply.sumOf { it.toLong() },
            s.signs.sum(),
            s.firstKnown.sumOf { it.toLong() },
            h.skill.sumOf { it.toLong() },
            h.lastUsed.sumOf { it.toLong() },
            h.did.sumOf { it.toLong() },
            h.known.sum(),
            h.met.sum(),
        )
    }

    private companion object {
        /** Taken from the sample when it was made. Sums of bytes are signed: they only have to come out the same. */
        val SUMS = listOf(
            10577, -3201, 13372, 11824, 1353, 600, 13044, 12586, 2120, 1305, 12977, 3932, -1869, 3779, 121, 25391, 333, 47433,
            -902781371, 406568010708953213, 12144352, 47754, 1278105, 518015, -2939608922608442756, -2667026514795680953,
        ).map { it.toLong() }
    }
}
