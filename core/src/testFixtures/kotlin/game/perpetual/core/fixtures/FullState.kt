package game.perpetual.core.fixtures

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Air
import game.perpetual.core.contracts.AnimalSpecies
import game.perpetual.core.contracts.Bond
import game.perpetual.core.contracts.BondKind
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Job
import game.perpetual.core.contracts.Language
import game.perpetual.core.contracts.Material
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Mind
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.PastLife
import game.perpetual.core.contracts.PlantSpecies
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Soul
import game.perpetual.core.contracts.Storm
import game.perpetual.core.contracts.Strain
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.TileHold
import game.perpetual.core.contracts.WaterBody
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.contracts.YearCount
import game.perpetual.core.engine.createRng

/**
 * A world of 16 x 16 tiles with at least one of everything that a state can hold. Every field differs from its starting value
 * somewhere, which `FullStateTest` checks, so a test that saves, loads or compares states sees it when a field is lost. It is not a
 * world that could have grown by itself.
 */
fun makeFullState(): SimState = SimState(fullSpec, fullTree).apply {
    val rng = createRng(seed = 7, stream = Stream.WORLD_GEN)
    tick = 77_777
    nextId = 500
    name = "Ireka's World"
    fillWorld(rng)
    fillLife(rng)
    fillPeople(rng)
    fillSettlements(rng)
    chronicle += SimEvent(70, EventKind.DISCOVERY, actor = 101, tile = 9, tag = "keep-fire", actorName = "Ona", keep = true)
    chronicle += SimEvent(80, EventKind.WORLD_EMPTY, keep = true)
    chronicle += SimEvent(90, EventKind.EXTINCTION, other = 1, tag = "Wildfowl", otherName = "Wildfowl", keep = true)
    events += SimEvent(77_777, EventKind.REBIRTH, actor = 101, other = 401, tile = 9, actorName = "Ona", otherName = "Ona", keep = true)
    events += SimEvent(77_777, EventKind.LESSON, actor = 102, other = 101, tile = 9, tag = "speech", actorName = "Tamu", otherName = "Ona")
    repeat(3) { years += YearCount(births = 3 + rng.int(20), deaths = IntArray(DeathCause.entries.size) { rng.int(9) }) }
    pins += listOf(102, 90)
    fill(nodeState.size) { nodeState[it] = rng.int(3).toByte() }
    fill(firstKnown.size) { firstKnown[it] = rng.int(77_777) }
    fill(supply.size) { supply[it] = rng.nextLong().toInt() }
    fill(signs.size) { signs[it] = rng.nextLong() ushr 8 }
}

private val fullSpec = WorldSpec(
    seed = -4_821_337_712_345_678,
    side = 16,
    seaLevel = 0.3f,
    latitude = 3.5f,
    richness = 1.5f,
    air = Air(6.6f, 4.4f, 0.4f, 6.2f, 4.2f),
    founders = 30,
    perpetualFounders = 2,
    blank = true,
)

/**
 * The fixture tree; as many nodes as the shipped tree has, so that a set of nodes needs all six numbers of `known`; and at the end
 * a node that uses the parts of the format which the six do not.
 */
private val fullTree: TechTree = run {
    val nodes = ArrayList(fixtureTree.nodes)
    val actions = ArrayList(fixtureTree.actions)
    while (nodes.size < 329) {
        val i = nodes.size
        nodes += TechNode(
            index = i,
            id = "node-$i",
            name = "Node $i",
            era = i % 10,
            knowledge = intArrayOf(i - 1),
            knowledgeAny = emptyList(),
            exposure = listOf(Exposure.PhenomenonSeen(i % phenomenonIds.size)),
            needs = IntArray(0),
            gives = intArrayOf(i),
            improves = IntArray(0),
            visible = false,
            minAge = 6,
            dailyChance = 0.002f,
        )
        actions += ActionDef(i, "action$i", Purpose.STUDY, Mode.STUDY, tier = i % 10, givenBy = i)
    }
    val last = nodes.size
    nodes += TechNode(
        index = last,
        id = "everything",
        name = "Everything",
        era = 9,
        knowledge = intArrayOf(5),
        knowledgeAny = listOf(intArrayOf(1, 2)),
        exposure = listOf(
            Exposure.DepositSeen(handled = true, anyOf = listOf(Deposit.COPPER, Deposit.TIN), min = 3f),
            Exposure.Experience(index = 4, atLeast = 5),
            Exposure.Did(index = 12, atLeast = 10),
        ),
        needs = intArrayOf(1),
        gives = intArrayOf(last),
        improves = intArrayOf(5),
        visible = false,
        minAge = 12,
        dailyChance = 0.001f,
    )
    actions += ActionDef(last, "doEverything", Purpose.POWER, Mode.ELECTRIC, tier = 9, givenBy = last)
    TechTree(nodes, actions, phenomenonIds, version = 2)
}

private fun SimState.fillWorld(rng: Rng) {
    with(world) {
        // Ids above 127 are stored as negative bytes
        fill(150) { materials += makeMaterial(it, rng) }
        bodies += WaterBody(1, "Ona River", WaterKind.RIVER, 0.5f, 0.25f, 1f, 5f, emptyDays = 2)
        bodies += WaterBody(3, "South Sea", WaterKind.SEA, 8f, 0f, 1f, 6f)
        bodies += WaterBody(200, "Far Lake", WaterKind.LAKE, 0f, 1f, 2f, 7f, emptyDays = 0)
        val waterIds = intArrayOf(0, 1, 3, 200)
        fill(tiles) {
            material[it] = rng.int(materials.size).toByte()
            water[it] = waterIds[rng.int(waterIds.size)].toByte()
            mined[it] = rng.percent()
            moisture[it] = rng.percent()
            fireDays[it] = rng.int(11).toByte()
            floodDays[it] = rng.int(6).toByte()
            fatigue[it] = rng.percent()
            taint[it] = rng.percent()
            siteType[it] = rng.int(SiteType.entries.size).toByte()
            siteLevel[it] = rng.int(11).toByte()
            siteCondition[it] = rng.percent()
            powered[it] = rng.int(31).toByte()
            carrion[it] = rng.int(256).toByte()
            carrionDays[it] = rng.int(31).toByte()
            litByPerson[it] = rng.int(2).toByte()
            tended[it] = rng.int(366).toShort()
        }
        storms += Storm(tile = 40, radius = 6, daysLeft = 2)
        holds += TileHold(tile = 12, moisture = 50, fatigue = null, taint = 3)
        holds += TileHold(tile = 13, moisture = null, fatigue = 20, taint = null)
        holds += TileHold(tile = 14, moisture = 0, fatigue = null, taint = null) // held at 0, which is not the same as free
        airBase = Air(6.5f, 4.5f, 0.5f, 6f, 4f)
        air = Air(6.4f, 4.6f, 0.6f, 6.1f, 4.1f)
        droughtDaysLeft = 100
        windy = true
    }
}

private fun makeMaterial(id: Int, rng: Rng) = Material(
    id = id,
    name = "Rock $id",
    colour = 0xFF000000.toInt() or rng.int(0x1000000),
    hardness = rng.float() * 10,
    edge = rng.float() * 10,
    fertility = rng.float() * 10,
    poison = rng.float() * 10,
    fuel = rng.float() * 10,
    deposits = floats(Deposit.entries.size, rng, 10f),
)

private fun SimState.fillLife(rng: Rng) {
    val stands = floatArrayOf(3f, 9f, 2.5f, 3f, 3f)
    plantSpecies += PlantSpecies(0, "Meadow grass", 0xFF7FA650.toInt(), 0.25f, 0f, 3f, 1f, 0f, Habitat.LAND, stands.copyOf())
    plantSpecies += PlantSpecies(1, "Reed", 0xFF8FA05A.toInt(), 0.2f, 2f, 8f, 1f, 0f, Habitat.SHORE, stands.copyOf())
    plantSpecies += PlantSpecies(2, "Sap tree", 0xFF2F6B3A.toInt(), 0.04f, 8f, 1f, 0f, 8f, Habitat.LAND, stands.copyOf(), alive = true)
    animalSpecies += AnimalSpecies(
        id = 0,
        name = "Wolf",
        colour = 0xFF808080.toInt(),
        eatsPlants = IntArray(0),
        eatsAnimals = intArrayOf(1),
        size = 4f,
        temper = 3f,
        speed = 8,
        litter = 4,
        gestationDays = 63,
        matureDays = 600,
        lifespanDays = 4_015,
        habitat = Habitat.LAND,
        flies = false,
        capShare = 0.03f,
        tolerance = stands.copyOf(),
    )
    animalSpecies += AnimalSpecies(
        id = 1,
        name = "Wildfowl",
        colour = 0xFFC8B070.toInt(),
        eatsPlants = intArrayOf(1, 2),
        eatsAnimals = IntArray(0),
        size = 1f,
        temper = 3f,
        speed = 8,
        litter = 6,
        gestationDays = 28,
        matureDays = 180,
        lifespanDays = 2_555,
        habitat = Habitat.SHORE,
        flies = true,
        capShare = 0.1f,
        tolerance = stands.copyOf(),
        alive = true,
    )
    fill(world.tiles) {
        plants[it * 24] = rng.percent()
        plants[it * 24 + 1] = rng.percent()
    }
    fill(plantShift.size) { plantShift[it] = rng.float() }
    with(animals) {
        repeat(3) { i ->
            val slot = add(200 + i)
            species[slot] = (i % 2).toByte()
            tile[slot] = rng.int(world.tiles)
            bornTick[slot] = 70_000 + i
            energy[slot] = rng.float() * 100
            health[slot] = rng.float() * 100
            female[slot] = i % 2 == 0
            dueTick[slot] = 77_800 + i
            owner[slot] = 301
            temper[slot] = rng.float() * 10
            restUntil[slot] = 77_850 + i
            for (k in slot * 5 until slot * 5 + 5) {
                tolerance[k] = rng.float() * 10
                unbornTolerance[k] = rng.float() * 10
            }
        }
    }
}

private fun SimState.fillPeople(rng: Rng) {
    val nodes = tree.nodes.size
    val actions = tree.actions.size
    repeat(3) { i ->
        val id = 101 + i
        with(humans) {
            val slot = add(id)
            name[slot] = listOf("Ona", "Tamu", "Ireka")[i]
            sex[slot] = (i % 2).toByte()
            mother[slot] = 90
            father[slot] = 91
            bornTick[slot] = 70_000 + i
            tile[slot] = rng.int(world.tiles)
            settlement[slot] = 301
            soul[slot] = if (i == 0) 401 else -1
            studyDays[slot] = rng.float() * 50
            settledTick[slot] = 76_000
            slowAgeingUntil[slot] = 78_000
            awayUntil[slot] = 77_900
            maxAgeYears[slot] = 108 + rng.float() * 24
            health[slot] = rng.float() * 100
            wound[slot] = rng.float() * 100
            clothing[slot] = rng.float() * 3
            infection[slot] = if (i == 0) 7 else -1
            infectionDays[slot] = 4
            treated[slot] = rng.float() * 3
            fill(8) { immuneUntil[slot * 8 + it] = rng.int(100_000) }
            home[slot] = rng.int(world.tiles)
            doing[slot] = (11 + 5).toShort()
            foodDebt[slot] = rng.float() * 20
            fill(8) { met[slot * 8 + it] = rng.nextLong() }
            dueTick[slot] = 77_900
            unbornFather[slot] = 102
            unborn[slot] = if (i == 0) 2 else 1
            if (i == 0) intArrayOf(402, 405).copyInto(unbornSouls, slot * 2)
            phenomena[slot] = rng.nextLong() ushr 8
            purpose[slot] = 7
            action[slot] = 5
            target[slot] = rng.int(world.tiles)
            workLeft[slot] = rng.float() * 10
            fill(40) { unbornGenes[slot * 40 + it] = rng.float() }
            fill(8) { traits[slot * 8 + it] = rng.float() }
            fill(6) { looks[slot * 6 + it] = rng.float() }
            fill(5) { tolerance[slot * 5 + it] = rng.float() * 10 }
            fill(5) { needs[slot * 5 + it] = rng.float() * 100 }
            fill(DeathCause.entries.size) { harm[slot * DeathCause.entries.size + it] = rng.float() }
            someNodes(nodes, rng).copyInto(known, slot * 6)
            fill(nodes) { skill[slot * nodes + it] = rng.percent() }
            fill(nodes) { lastUsed[slot * nodes + it] = rng.int(2_592).toShort() }
            fill(18) { bestSeen[slot * 18 + it] = rng.percent() }
            fill(18) { bestHandled[slot * 18 + it] = rng.percent() }
            fill(10) { experience[slot * 10 + it] = rng.int(1_000).toShort() }
            fill(11 + actions) { did[slot * (11 + actions) + it] = rng.int(1_000).toShort() }
        }
        minds[id] = Mind(memories(id), arrayListOf(Bond(other = 102, BondKind.FRIEND, strength = 40f)), intArrayOf(311, 312))
    }
    unborn = humans.unborn.sumOf { it.toInt() }
    souls += makeSoul(401, "Ona", waitingSince = -1, rng, nodes, actions)
    souls += makeSoul(402, "Bero", waitingSince = 76_800, rng, nodes, actions)
    souls += makeSoul(403, "Lumi", waitingSince = 77_000, rng, nodes, actions)
    souls += makeSoul(404, "Kesh", waitingSince = 77_100, rng, nodes, actions)
    souls += makeSoul(405, "Miro", waitingSince = 76_900, rng, nodes, actions)
    soulQueue += listOf(404, 403)
}

/** About half of the nodes, as a bit set. */
private fun someNodes(nodes: Int, rng: Rng): LongArray {
    val known = LongArray(6)
    fill(nodes) { if (rng.chance(0.5f)) known[it / 64] = known[it / 64] or (1L shl (it % 64)) }
    return known
}

private fun makeSoul(id: Int, firstName: String, waitingSince: Int, rng: Rng, nodes: Int, actions: Int) = Soul(
    id = id,
    firstName = firstName,
    waitingSince = waitingSince,
    pastLives = arrayListOf(PastLife(firstName, bornTick = 10, diedTick = 9_000, tile = 5, cause = DeathCause.COLD)),
    memories = memories(id),
    bonds = arrayListOf(Bond(other = 103, BondKind.CHILD, strength = 80f)),
    languages = intArrayOf(311),
    known = someNodes(nodes, rng),
    skill = ByteArray(nodes) { rng.percent() },
    phenomena = rng.nextLong() ushr 8,
    bestSeen = ByteArray(18) { rng.percent() },
    bestHandled = ByteArray(18) { rng.percent() },
    experience = ShortArray(10) { rng.int(1_000).toShort() },
    did = ShortArray(11 + actions) { rng.int(1_000).toShort() },
)

private fun memories(id: Int) = arrayListOf(
    Memory(tick = 71_000 + id, EventKind.DISASTER, other = -1, tile = 7, tag = "FLOOD", feeling = -60, weight = 70f),
    Memory(tick = 72_000 + id, EventKind.DEATH, other = 90, tile = 8, tag = null, feeling = -20, weight = 30f, otherName = "Aru"),
)

private fun SimState.fillSettlements(rng: Rng) {
    settlements += Settlement(
        id = 301,
        name = "Ireka",
        home = 9,
        language = 312,
        parentLanguage = 311,
        splitTick = 60_000,
        foundedTick = 60_100,
        stock = floats(Good.entries.size, rng, 100f),
        hearthLit = true,
        toolLevel = 2f,
        order = 30f,
        founders = intArrayOf(101, 102),
        hungryDays = 12,
        edibleAverage = 41.5f,
        violenceRate = 0.2f,
        epidemicSince = 77_700,
        keptFood = 30f,
        keptRate = 0.02f,
        spoiledFood = 1.5f,
        foodDays = 9,
        trust = hashMapOf(302 to 4f, 303 to 2f),
        aid = floats(Aid.entries.size, rng, 5f),
        aidToday = floats(Aid.entries.size, rng, 5f),
        aidUntil = IntArray(Aid.entries.size) { 77_778 + rng.int(365) },
    )
    settlements +=
        Settlement(302, "Oru", 200, 311, -1, 0, 100, FloatArray(Good.entries.size), hearthLit = false, toolLevel = 0f, order = 0f)
    jobs += Job(tile = 9, action = 5, settlement = 301, workLeft = 120.5f)
    jobs += Job(tile = 10, action = 328, settlement = 302, workLeft = 7f)
    records += Record(id = 320, node = 3, tile = 9, language = 312, RecordMaterial.HIDE, author = 101, tick = 75_000, condition = 80f)
    languages += Language(id = 311, parent = -1, splitTick = 0)
    languages += Language(id = 312, parent = 311, splitTick = 60_000)
    strains[0] = Strain(0, "Grey cough", Route.CONTACT, 0.2f, 0.05f, 12, 3_650, bornTick = 76_500)
    strains[strains.size - 1] = Strain(strains.size - 1, "Marsh fever", Route.WATER, 0.1f, 0.02f, 20, 365, bornTick = 77_000)
}

private fun Rng.percent(): Byte = int(101).toByte()

private fun floats(size: Int, rng: Rng, below: Float) = FloatArray(size) { rng.float() * below }

private inline fun fill(size: Int, set: (Int) -> Unit) {
    for (i in 0 until size) set(i)
}
