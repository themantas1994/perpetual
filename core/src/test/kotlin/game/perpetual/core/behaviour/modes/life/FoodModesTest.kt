package game.perpetual.core.behaviour.life

import game.perpetual.core.behaviour.LifeModeRates
import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.world.growthFactor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** HARVEST_ANIMAL to TRADE, each against its formula in spec 4.8. */
class FoodModesTest {
    /** Hunts [tries] times with a new beast beside the hunter whenever the last one was caught, and returns the catches. */
    private fun hunts(kit: Kit, slot: Int, species: Int, tries: Int, e: Float, each: () -> Unit = {}): Int {
        var caught = 0
        repeat(tries) {
            if (kit.s.animals.count == 0) kit.animal(species, kit.home + 2)
            kit.s.humans.health[slot] = 100f
            kit.work(slot, "hunt", e)
            if (kit.s.animals.count == 0) caught++
            each()
        }
        return caught
    }

    /** The food that a day of [id] is expected to bring or save, today and [later]. */
    private fun Kit.food(slot: Int, id: String, e: Float, later: Boolean = true) = rule(id).food(s, slot, action(id), e, later, ctx)

    @Test
    fun `a day of hunting is expected to bring the chance of a catch times what it weighs`() {
        val kit = Kit()
        val slot = kit.person("hunt", "gatherSeed")
        assertEquals(0f, kit.food(slot, "hunt", 2f), "no game")
        kit.animal(kit.animalSpecies(size = 5f), kit.home + 2)
        kit.changed()
        assertEquals(0.24f * 5 * 8 * 0.4f, kit.food(slot, "hunt", 2f), 1e-4f)
        assertEquals(0.24f * 5 * 8, kit.food(kit.person("hunt", "butcher"), "hunt", 2f), 1e-4f)
        kit.grow(kit.home + 1, kit.plant(edible = 8f), 60)
        kit.changed()
        assertEquals(2.4f, kit.food(slot, "gatherSeed", 2f), 1e-4f)
    }

    @Test
    fun `tending a field feeds people later, the harvest today`() {
        val kit = Kit()
        val slot = kit.person("sowField")
        kit.s.tick = 10
        assertEquals(0f, kit.food(slot, "sowField", 1f, later = false))
        // 180 such days on one field give 365 x 3 x growth x (0.6 + 0.1 x level) food, and E 1 works two fields
        val day = 2 * 1095f * growthFactor(kit.s, kit.home + 2) * 0.7f / 180
        assertEquals(day, kit.food(slot, "sowField", 1f), day / 100)
        fields(kit, 2, row = 18, tended = 180, level = 1)
        // The harvest of the south half
        kit.s.tick = 60
        kit.changed()
        assertEquals(day * 180, kit.food(slot, "sowField", 1f, later = false), day * 2)
    }

    @Test
    fun `a day of cooking saves a part of what is eaten, and nothing while the store is empty`() {
        val kit = Kit()
        val cook = kit.person("cook")
        repeat(29) { kit.person() }
        assertEquals(0f, kit.food(cook, "cook", 2f))
        kit.stock(Good.FOOD, 100f)
        assertEquals(0.3f * 20, kit.food(cook, "cook", 2f), 1e-4f)
        kit.work(cook, "cook", 2f)
        assertEquals(0.3f * 10, kit.food(cook, "cook", 2f), 1e-4f, "20 of the 30 are fed already")
        kit.stock(Good.FOOD, 5f)
        assertEquals(0f, kit.food(cook, "cook", 2f), 1e-4f, "there is food for 5 only")
    }

    @Test
    fun `HARVEST_ANIMAL gives size x 8 food and size over 2 hide with butcher`() {
        val kit = Kit()
        val deer = kit.animalSpecies(size = 5f, temper = 0f)
        val slot = kit.person("hunt", "butcher")
        kit.animal(deer, kit.home + 2)
        // E 10 gives 1.2, capped at 0.9, so it takes very few tries
        repeat(20) { if (kit.s.animals.count > 0) kit.work(slot, "hunt", 10f) }
        assertEquals(0, kit.s.animals.count)
        assertEquals(40f, kit.stock(Good.FOOD), 0.001f)
        assertEquals(2.5f, kit.stock(Good.HIDE), 0.001f)
        assertTrue(kit.home + 2 to Phenomenon.DEAD_ANIMAL.ordinal in kit.ctx.signs.raised)
    }

    @Test
    fun `HARVEST_ANIMAL gives two fifths of the food without butcher`() {
        val kit = Kit()
        val deer = kit.animalSpecies(size = 5f, temper = 0f)
        val slot = kit.person("hunt")
        kit.animal(deer, kit.home + 2)
        repeat(20) { if (kit.s.animals.count > 0) kit.work(slot, "hunt", 10f) }
        assertEquals(16f, kit.stock(Good.FOOD), 0.001f)
        assertEquals(2.5f, kit.stock(Good.HIDE), 0.001f)
    }

    @Test
    fun `HARVEST_ANIMAL succeeds with chance 0,12 x E x (1 + tracking), at most 0,9`() {
        for ((e, tracking, chance) in listOf(Triple(2f, 0f, 0.24f), Triple(2f, 0.5f, 0.36f), Triple(10f, 0f, 0.9f))) {
            val kit = Kit()
            val deer = kit.animalSpecies(temper = 0f)
            val slot = kit.person("hunt")
            kit.town.aid[Aid.TRACKING.ordinal] = tracking
            val caught = hunts(kit, slot, deer, 4000, e)
            assertEquals(chance, caught / 4000f, 0.025f, "E $e, tracking $tracking")
        }
    }

    @Test
    fun `HARVEST_ANIMAL injures with chance 0,02 x temper over 5`() {
        val kit = Kit()
        val boar = kit.animalSpecies(size = 5f, temper = 10f)
        val slot = kit.person("hunt")
        var hurt = 0
        hunts(kit, slot, boar, 10_000, 1f) { if (kit.s.humans.health[slot] < 100f) hurt++ }
        assertEquals(0.04f, hurt / 10_000f, 0.006f)
        val injuries = kit.s.events.filter { it.kind == EventKind.INJURY }
        assertEquals(hurt, injuries.size)
        assertEquals("ACCIDENT", injuries.first().tag)
        assertEquals("Beast 0", injuries.first().otherName)
    }

    @Test
    fun `HARVEST_ANIMAL needs a wild animal within 4 tiles, and fish a fish within 3`() {
        val kit = Kit()
        val slot = kit.person("hunt", "fish")
        val deer = kit.animalSpecies()
        val trout = kit.animalSpecies(habitat = Habitat.WATER)
        assertFalse(kit.canStart(slot, "hunt"))
        kit.animal(deer, kit.home + 5)
        kit.animal(deer, kit.home + 1, owner = kit.town.id)
        kit.water(kit.home + 8)
        kit.animal(trout, kit.home + 8)
        kit.s.tick++
        assertFalse(kit.canStart(slot, "hunt"), "too far, or tame")
        assertFalse(kit.canStart(slot, "fish"), "8 tiles is beyond 3 from any shore a day away")
        kit.animal(deer, kit.home + 4)
        kit.water(kit.home - 3)
        kit.animal(trout, kit.home - 3)
        assertTrue(kit.canStart(slot, "hunt"))
        assertEquals(kit.home + 4, kit.target(slot, "hunt"))
        assertTrue(kit.canStart(slot, "fish"))
        assertEquals(kit.home, kit.target(slot, "fish"))
    }

    private fun fields(kit: Kit, count: Int, row: Int, tended: Int = 0, level: Int = 0): List<Int> = (0 until count).map {
        val t = kit.tile(12 + it, row)
        kit.s.world.siteType[t] = SiteType.FIELD.ordinal.toByte()
        kit.s.world.siteCondition[t] = 100
        kit.s.world.siteLevel[t] = level.toByte()
        kit.s.world.tended[t] = tended.toShort()
        t
    }

    @Test
    fun `FARM outside the window tends 2 x E fields and sets their level to E`() {
        val kit = Kit()
        val slot = kit.person("sowField")
        val all = fields(kit, 8, 18, tended = 3)
        kit.work(slot, "sowField", 2.4f)
        assertEquals(4, all.count { kit.s.world.tended[it].toInt() == 4 }, "floor of 2 x 2.4")
        assertEquals(4, all.count { kit.s.world.tended[it].toInt() == 3 })
        all.filter { kit.s.world.tended[it].toInt() == 4 }.forEach { assertEquals(2, kit.s.world.siteLevel[it].toInt()) }
        assertEquals(0f, kit.stock(Good.FOOD))
    }

    @Test
    fun `FARM lays out fields on soil when there are too few`() {
        val kit = Kit()
        val slot = kit.person("sowField")
        kit.work(slot, "sowField", 1.5f)
        val made = (0 until kit.s.world.tiles).filter { kit.s.world.siteType[it].toInt() == SiteType.FIELD.ordinal }
        assertEquals(1, made.size, "one field for each member")
        assertEquals(1, kit.s.world.tended[made[0]].toInt())
        assertEquals(2, kit.s.world.siteLevel[made[0]].toInt())
        assertEquals(100, kit.s.world.siteCondition[made[0]].toInt())
    }

    @Test
    fun `FARM harvests 365 x 3 x growth x (0,6 + 0,1 x level) x tending and tires the soil`() {
        val kit = Kit()
        val slot = kit.person("sowField")
        // The home is in the south half, whose window is days 58 to 87
        kit.s.tick = 58
        val ripe = fields(kit, 1, 18, tended = 90, level = 4)
        val green = fields(kit, 1, 19, tended = 29, level = 4)
        val growth = growthFactor(kit.s, ripe[0])
        kit.work(slot, "sowField", 2f)
        assertEquals(365f * 3 * growth * (0.6f + 0.4f) * 0.5f, kit.stock(Good.FOOD), 0.05f)
        assertEquals(25, kit.s.world.fatigue[ripe[0]].toInt())
        assertEquals(0, kit.s.world.tended[ripe[0]].toInt())
        assertEquals(29, kit.s.world.tended[green[0]].toInt(), "under 30 days of work, and nothing is added in the window")
        assertFalse(kit.canStart(slot, "sowField"), "nothing left to harvest")
    }

    @Test
    fun `FARM in the north harvests on days 240 to 269, at most 2 x E fields a day`() {
        val kit = Kit()
        val slot = kit.person("sowField")
        val ripe = fields(kit, 5, 12, tended = 200, level = 0)
        kit.s.tick = 239
        kit.work(slot, "sowField", 1f)
        assertEquals(0f, kit.stock(Good.FOOD))
        kit.s.tick = 269
        val growth = growthFactor(kit.s, ripe[0])
        kit.work(slot, "sowField", 1f)
        assertEquals(2 * 365f * 3 * growth * 0.6f, kit.stock(Good.FOOD), 0.1f)
        assertEquals(3, ripe.count { kit.s.world.tended[it] > 0 })
    }

    @Test
    fun `FARM keeps seasons and halves a drought for the warned`() {
        val kit = Kit()
        val slot = kit.person("sowField")
        kit.s.tick = 58
        kit.s.world.droughtDaysLeft = 10
        val field = fields(kit, 1, 18, tended = 180, level = 4)[0]
        kit.s.world.moisture[field] = 10
        kit.town.aid[Aid.WARNING.ordinal] = 1f
        kit.town.aid[Aid.SEASONS.ordinal] = 0.1f
        kit.s.world.moisture[field] = 30
        val growth = growthFactor(kit.s, field)
        kit.s.world.moisture[field] = 10
        kit.work(slot, "sowField", 2f)
        assertEquals(365f * 3 * growth * 1f * 1.1f, kit.stock(Good.FOOD), 0.05f)
        assertEquals(10, kit.s.world.moisture[field].toInt(), "the ground itself is as dry as before")
    }

    @Test
    fun `FARM gathers 1,2 x E food from wild plants, at 2 biomass a food`() {
        val kit = Kit()
        val grain = kit.plant(edible = 8f)
        kit.grow(kit.home + 1, grain, 60)
        val slot = kit.person("gatherSeed")
        assertTrue(kit.canStart(slot, "gatherSeed"))
        kit.work(slot, "gatherSeed", 5f)
        assertEquals(6f, kit.stock(Good.FOOD), 0.001f)
        assertEquals(48, kit.biomass(kit.home + 1, grain))
    }

    @Test
    fun `FARM picked-over ground is no wild food`() {
        val kit = Kit()
        // Four kinds of grain, each down to what is left standing
        val grains = List(4) { kit.plant(edible = 8f) }
        grains.forEach { kit.grow(kit.home + 1, it, LifeModeRates.STUBBLE) }
        val slot = kit.person("gatherSeed")
        assertFalse(kit.canStart(slot, "gatherSeed"))
        assertEquals(-1, kit.target(slot, "gatherSeed"))
        assertEquals(0f, kit.food(slot, "gatherSeed", 2f))
    }

    @Test
    fun `FARM gathering claims no more than can be taken where it is done`() {
        val kit = Kit()
        val grain = kit.plant(edible = 8f)
        kit.grow(kit.home + 1, grain, 27)
        kit.grow(kit.home + 4, grain, 15)
        val slot = kit.person("gatherSeed")
        kit.s.humans.tile[slot] = kit.target(slot, "gatherSeed")
        assertEquals(2.4f, kit.food(slot, "gatherSeed", 2f), 1e-4f)
        // 11 units on one tile and 5 on the other, though the work would do for 24
        assertEquals(16f, kit.food(slot, "gatherSeed", 20f), 1e-4f)
        kit.work(slot, "gatherSeed", 20f)
        assertEquals(16f, kit.stock(Good.FOOD), 1e-4f)
    }

    @Test
    fun `FARM fertilise takes 20 fatigue off 2 x E fields`() {
        val kit = Kit()
        val slot = kit.person("fertilise")
        val all = fields(kit, 4, 18)
        assertFalse(kit.canStart(slot, "fertilise"), "no field is tired")
        all.forEach { kit.s.world.fatigue[it] = 50 }
        kit.changed()
        assertTrue(kit.canStart(slot, "fertilise"))
        kit.work(slot, "fertilise", 1f)
        assertEquals(2, all.count { kit.s.world.fatigue[it].toInt() == 30 })
        assertEquals(2, all.count { kit.s.world.fatigue[it].toInt() == 50 })
    }

    @Test
    fun `HERD keeps 15 x E animals and each gives 0,15 food a size point`() {
        val kit = Kit()
        val goat = kit.animalSpecies(size = 4f, temper = 3f)
        repeat(20) { kit.animal(goat, kit.home + 1, owner = kit.town.id) }
        val first = kit.person("herd")
        val second = kit.person("herd")
        kit.work(first, "herd", 1f)
        assertEquals(15 * 4 * 0.15f, kit.stock(Good.FOOD), 0.001f)
        kit.work(second, "herd", 1f)
        assertEquals(20 * 4 * 0.15f, kit.stock(Good.FOOD), 0.001f, "nobody milks the same animal twice a day")
    }

    @Test
    fun `HERD tames the nearest mild animal while there are fewer than the herders keep`() {
        val kit = Kit()
        val goat = kit.animalSpecies(temper = 3f)
        val boar = kit.animalSpecies(temper = 6f)
        val slot = kit.person("herd")
        assertFalse(kit.canStart(slot, "herd"))
        val wild = kit.animal(boar, kit.home + 1)
        val far = kit.animal(goat, kit.home + 5)
        val near = kit.animal(goat, kit.home + 3)
        kit.s.tick++
        assertTrue(kit.canStart(slot, "herd"))
        kit.work(slot, "herd", 1f)
        assertEquals(kit.town.id, kit.s.animals.owner[kit.s.animals.slotOf(near)])
        assertEquals(-1, kit.s.animals.owner[kit.s.animals.slotOf(far)])
        assertEquals(-1, kit.s.animals.owner[kit.s.animals.slotOf(wild)])
    }

    @Test
    fun `PREPARE covers 10 x E people at 1,2, cooking at 1,3, and the best counts`() {
        val kit = Kit()
        val grinder = kit.person("grind")
        val cook = kit.person("cook")
        repeat(40) { kit.person() }
        kit.work(grinder, "grind", 2f)
        assertEquals(20f, kit.town.aidToday[Aid.MEALS.ordinal])
        assertEquals(0.2f, kit.town.aidToday[Aid.MEAL_GAIN.ordinal])
        assertEquals(0f, kit.town.aidToday[Aid.SAFE_MEALS.ordinal])
        kit.work(cook, "cook", 1.5f)
        kit.work(grinder, "grind", 2f)
        assertEquals(55f, kit.town.aidToday[Aid.MEALS.ordinal])
        assertEquals(0.3f, kit.town.aidToday[Aid.MEAL_GAIN.ordinal])
        assertEquals(15f, kit.town.aidToday[Aid.SAFE_MEALS.ordinal])
        assertFalse(kit.canStart(grinder, "grind"), "all 42 are covered")
        assertTrue(kit.canStart(cook, "cook"), "not all food is cooked")
    }

    @Test
    fun `PRESERVE treats 20 x E food, which then spoils at 8 percent over 1 + E`() {
        val kit = Kit()
        val slot = kit.person("dry")
        kit.stock(Good.FOOD, 100f)
        kit.work(slot, "dry", 3f)
        assertEquals(60f, kit.town.keptFood, 0.001f)
        assertEquals(0.02f, kit.town.keptRate, 0.00001f)
        kit.work(slot, "dry", 1f)
        assertEquals(80f, kit.town.keptFood, 0.001f)
        assertEquals((60 * 0.02f + 20 * 0.04f) / 80, kit.town.keptRate, 0.00001f)
        kit.work(slot, "dry", 3f)
        assertEquals(100f, kit.town.keptFood, 0.001f, "no more than there is")
        assertFalse(kit.canStart(slot, "dry"))
    }

    @Test
    fun `storeFood raises a store, which adds a fifth to later preserving`() {
        val kit = Kit()
        val slot = kit.person("storeFood")
        kit.stock(Good.FOOD, 500f)
        kit.work(slot, "storeFood", 1f)
        assertEquals(20f, kit.town.keptFood, 0.001f)
        assertEquals(1, (0 until kit.s.world.tiles).count { kit.s.world.siteType[it].toInt() == SiteType.STORE.ordinal })
        kit.work(slot, "storeFood", 1f)
        assertEquals(44f, kit.town.keptFood, 0.001f)
        assertEquals(1, (0 until kit.s.world.tiles).count { kit.s.world.siteType[it].toInt() == SiteType.STORE.ordinal })
    }

    @Test
    fun `CARRY moves 10 x E units of the good most wanted within reach`() {
        val kit = Kit()
        val tree = kit.plant(woody = 9f)
        kit.grow(kit.home + 2, tree, 100)
        val slot = kit.person("carry")
        kit.stock(Good.FOOD, 1000f)
        kit.work(slot, "carry", 1.5f)
        assertEquals(15f, kit.stock(Good.WOOD), 0.001f)
        assertEquals(70, kit.biomass(kit.home + 2, tree))
        assertEquals(listOf(kit.home + 2), kit.parts.handled)
    }

    @Test
    fun `CARRY brings the food left by the dead and stops when nothing is wanted`() {
        val kit = Kit()
        kit.s.world.carrion[kit.home + 3] = 50
        val slot = kit.person("carry")
        kit.work(slot, "carry", 2f)
        assertEquals(20f, kit.stock(Good.FOOD), 0.001f)
        assertEquals(30, kit.s.world.carrion[kit.home + 3].toInt())
        kit.stock(Good.FOOD, 10f)
        assertFalse(kit.canStart(slot, "carry"), "10 days of food for one member are enough")
    }

    @Test
    fun `carryWater serves 10 x E people up to 5 + 2 x E tiles from water`() {
        val kit = Kit()
        val slot = kit.person("carryWater")
        kit.ctx.resources.distances[game.perpetual.core.contracts.ResourceTag.FRESH_WATER] = 9
        kit.parts.effect = 1.5f
        assertFalse(kit.canStart(slot, "carryWater"), "9 is beyond 5 + 2 x 1,5")
        kit.parts.effect = 2f
        assertTrue(kit.canStart(slot, "carryWater"))
        kit.work(slot, "carryWater", 2f)
        assertEquals(20f, kit.town.aidToday[Aid.WATER_CARRIED.ordinal])
        assertEquals(9f, kit.town.aidToday[Aid.WATER_RANGE.ordinal])
        assertFalse(kit.canStart(slot, "carryWater"), "all are covered")
    }

    @Test
    fun `TRACK adds 0,05 x E to the hunting of the settlement that day`() {
        val kit = Kit()
        val first = kit.person("track")
        val second = kit.person("track")
        kit.work(first, "track", 2f)
        kit.work(second, "track", 4f)
        assertEquals(0.3f, kit.town.aidToday[Aid.TRACKING.ordinal], 0.00001f)
        assertEquals(0f, kit.town.aid[Aid.TRACKING.ordinal])
        kit.nextDay()
        assertEquals(0.3f, kit.town.aid[Aid.TRACKING.ordinal], 0.00001f)
    }

    private fun partner(kit: Kit): game.perpetual.core.contracts.Settlement {
        val other = kit.town(kit.home + 12)
        kit.person(of = other)
        return other
    }

    @Test
    fun `TRADE swaps up to 5 x E units of what each has most days of and adds 2 trust`() {
        val kit = Kit()
        val slot = kit.person("trade")
        val other = partner(kit)
        kit.stock(Good.FOOD, 100f)
        other.stock[Good.FOOD.ordinal] = 100f
        kit.stock(Good.WOOD, 100f)
        other.stock[Good.HIDE.ordinal] = 100f
        kit.work(slot, "trade", 2f)
        assertEquals(90f, kit.stock(Good.WOOD), 0.001f)
        assertEquals(10f, other.stock[Good.WOOD.ordinal], 0.001f)
        assertEquals(10f, kit.stock(Good.HIDE), 0.001f)
        assertEquals(90f, other.stock[Good.HIDE.ordinal], 0.001f)
        assertEquals(2f, kit.town.trust[other.id])
        assertEquals(2f, other.trust[kit.town.id])
        assertFalse(kit.canStart(slot, "trade"), "once a day")
        assertEquals(1, kit.parts.met.size)
    }

    @Test
    fun `TRADE takes minerals first when neither lacks food`() {
        val kit = Kit()
        val slot = kit.person("trade")
        val other = partner(kit)
        kit.stock(Good.FOOD, 100f)
        other.stock[Good.FOOD.ordinal] = 100f
        kit.stock(Good.WOOD, 100f)
        kit.stock(Good.TIN, 100f)
        other.stock[Good.HIDE.ordinal] = 100f
        kit.work(slot, "trade", 1f)
        assertEquals(95f, kit.stock(Good.TIN), 0.001f)
        assertEquals(100f, kit.stock(Good.WOOD), 0.001f)
    }

    @Test
    fun `TRADE lets the trader and one person there learn with the imitation chance`() {
        val kit = Kit()
        val slot = kit.person("trade", "crack")
        val other = partner(kit)
        val friend = kit.s.humans.count - 1
        // gestures can be seen and has no earlier node
        val gestures = kit.s.tree.node("gestures").index
        kit.teachNode(friend, gestures)
        kit.s.humans.traits[slot * 8 + game.perpetual.core.contracts.Trait.MEMORY.ordinal] = 1f
        repeat(4000) {
            kit.work(slot, "trade", 1f)
            kit.s.tick++
        }
        val mine = kit.parts.lessons.count { it.first == slot && it.second == gestures }
        // 0,05 x (0,5 + 1) x 2, as all who live there know it
        assertEquals(0.15f, mine / 4000f, 0.02f)
        assertTrue(friend to kit.action("crack").givenBy in kit.parts.lessons, "the one there learns pounding")
        assertTrue(other.trust.getValue(kit.town.id) > 0f)
    }

    @Test
    fun `TRADE needs a settlement within three times the reach`() {
        val kit = Kit(side = 64)
        val slot = kit.person("trade")
        val other = kit.town(kit.home + 16)
        kit.person(of = other)
        assertFalse(kit.canStart(slot, "trade"))
        kit.parts.reach = 10
        assertTrue(kit.canStart(slot, "trade"))
        assertEquals(kit.home, kit.target(slot, "trade"))
    }
}
