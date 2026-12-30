package game.perpetual.core.knowledge

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Deposit
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Humans
import game.perpetual.core.contracts.Phenomenon
import game.perpetual.core.contracts.Phenomenon.ANIMAL_TRACKS
import game.perpetual.core.contracts.Phenomenon.ASH_AND_FAT
import game.perpetual.core.contracts.Phenomenon.BENT_BRANCH
import game.perpetual.core.contracts.Phenomenon.BIRD_FLIGHT
import game.perpetual.core.contracts.Phenomenon.BIRTH_SEEN
import game.perpetual.core.contracts.Phenomenon.CHARRED_WOOD
import game.perpetual.core.contracts.Phenomenon.CLAY_HARDENED
import game.perpetual.core.contracts.Phenomenon.COLD_NIGHT
import game.perpetual.core.contracts.Phenomenon.COLORED_EARTH
import game.perpetual.core.contracts.Phenomenon.COOKED_BY_FIRE
import game.perpetual.core.contracts.Phenomenon.DEAD_ANIMAL
import game.perpetual.core.contracts.Phenomenon.DRIED_FOOD
import game.perpetual.core.contracts.Phenomenon.DROUGHT
import game.perpetual.core.contracts.Phenomenon.ELASTIC_SAP
import game.perpetual.core.contracts.Phenomenon.EPIDEMIC
import game.perpetual.core.contracts.Phenomenon.FERMENTED_FOOD
import game.perpetual.core.contracts.Phenomenon.FISH_SEEN
import game.perpetual.core.contracts.Phenomenon.FLASH_BURN
import game.perpetual.core.contracts.Phenomenon.FLOATING_LOG
import game.perpetual.core.contracts.Phenomenon.FLOOD
import game.perpetual.core.contracts.Phenomenon.FLOODED_SHAFT
import game.perpetual.core.contracts.Phenomenon.FLOWING_WATER
import game.perpetual.core.contracts.Phenomenon.HARDENED_POWDER
import game.perpetual.core.contracts.Phenomenon.HEAVY_LOAD
import game.perpetual.core.contracts.Phenomenon.HOT_FURNACE
import game.perpetual.core.contracts.Phenomenon.ICE_FORMED
import game.perpetual.core.contracts.Phenomenon.ILLNESS_SEEN
import game.perpetual.core.contracts.Phenomenon.LIGHT_BENT
import game.perpetual.core.contracts.Phenomenon.LIGHT_DARKENS
import game.perpetual.core.contracts.Phenomenon.LODESTONE_PULL
import game.perpetual.core.contracts.Phenomenon.MELTED_SAND
import game.perpetual.core.contracts.Phenomenon.MILKER_IMMUNITY
import game.perpetual.core.contracts.Phenomenon.MOULD_KILLS
import game.perpetual.core.contracts.Phenomenon.NATURAL_FIRE
import game.perpetual.core.contracts.Phenomenon.NIGHT_SKY
import game.perpetual.core.contracts.Phenomenon.OIL_SEEP
import game.perpetual.core.contracts.Phenomenon.ORE_CHANGED
import game.perpetual.core.contracts.Phenomenon.PEST_SWARM
import game.perpetual.core.contracts.Phenomenon.POLLUTION
import game.perpetual.core.contracts.Phenomenon.PULP_DRIED
import game.perpetual.core.contracts.Phenomenon.RICH_GROWTH
import game.perpetual.core.contracts.Phenomenon.ROLLING_LOG
import game.perpetual.core.contracts.Phenomenon.SALT_CRUST
import game.perpetual.core.contracts.Phenomenon.SEED_SPROUTING
import game.perpetual.core.contracts.Phenomenon.SMOKE_ILLNESS
import game.perpetual.core.contracts.Phenomenon.SOIL_TIRED
import game.perpetual.core.contracts.Phenomenon.SPARKS
import game.perpetual.core.contracts.Phenomenon.SPOILED_FOOD
import game.perpetual.core.contracts.Phenomenon.STATIC_SPARK
import game.perpetual.core.contracts.Phenomenon.STEAM
import game.perpetual.core.contracts.Phenomenon.TANNED_HIDE
import game.perpetual.core.contracts.Phenomenon.VIOLENCE_SEEN
import game.perpetual.core.contracts.Phenomenon.WIND_FIRE
import game.perpetual.core.contracts.Phenomenon.WIND_PUSH
import game.perpetual.core.contracts.Phenomenon.WOUND_SEEN
import game.perpetual.core.contracts.Phenomenon.YOUNG_ANIMAL
import game.perpetual.core.contracts.ResourceIndex
import game.perpetual.core.contracts.Route
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimContext
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Strain
import game.perpetual.core.contracts.WaterKind
import game.perpetual.core.fixtures.makeContext
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.fixtures.makeState
import game.perpetual.core.world.DistanceResourceIndex
import game.perpetual.core.world.addAnimal
import game.perpetual.core.world.addAnimalSpecies
import game.perpetual.core.world.addBody
import game.perpetual.core.world.addMaterial
import game.perpetual.core.world.addPlant
import game.perpetual.core.world.addSettlement
import game.perpetual.core.world.build
import game.perpetual.core.world.flow
import game.perpetual.core.world.grow
import game.perpetual.core.world.paint
import game.perpetual.core.world.setAir
import game.perpetual.core.world.tile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import kotlin.math.sqrt

/** B10's part of T-KNO-7: each sign it raises, how often, and that it needs each of its conditions (spec 5.3). */
class ScenesTest {
    /** [perDay]: on what share of the days the sign appears. Each of [without] changes one thing, and then it never does. */
    private class Scene(
        val sign: Phenomenon,
        val name: String,
        val perDay: Double,
        val set: SimState.() -> Unit,
        vararg val without: Pair<String, SimState.() -> Unit>,
    )

    // ---- Shorthand for the scenes. The person of a scene is in slot 0, in the middle, at 8, 8

    private val middle = 8 * 16 + 8

    private fun SimState.person(work: String? = null, patch: Humans.(Int) -> Unit = {}) {
        makeHuman { slot ->
            if (work != null) doing[slot] = day(work)
            patch(slot)
        }
    }

    private fun SimState.works(action: String) {
        humans.doing[0] = day(action)
    }

    /** A settlement of the person in slot 0, with a home at 8, 8. */
    private fun SimState.town(hearth: Boolean = false, vararg stock: Pair<Good, Float>): Settlement = addSettlement(middle).also { town ->
        town.hearthLit = hearth
        for ((good, amount) in stock) town.stock[good.ordinal] = amount
        for (slot in 0 until humans.count) humans.settlement[slot] = town.id
    }

    private val SimState.town get() = settlements.single()

    private fun SimState.sea(x: Int, y: Int = 8, kind: WaterKind = WaterKind.LAKE, salt: Float = 0f) =
        flow(addBody(kind, salt = salt), tile(x, y))

    private fun SimState.trees(biomass: Int, x: Int, y: Int = 8) = grow(addPlant(woody = 9f), tile(x, y), biomass)

    private fun SimState.food(biomass: Int, x: Int = 8, y: Int = 8) = grow(addPlant(edible = 8f), tile(x, y), biomass)

    private fun SimState.rock(x: Int, vararg deposits: Pair<Deposit, Float>) = paint(addMaterial(deposits = deposits), tile(x, 8))

    private fun SimState.clear() = plants.fill(0)

    private fun SimState.wet(moisture: Int, at: Int = middle) {
        world.moisture[at] = moisture.toByte()
    }

    private fun SimState.epidemic(route: Route, since: Int = 0) {
        strains[2] = Strain(2, "Pox", route, 0.1f, 1f, 20, 3650, 0)
        repeat(3) { makeHuman { slot -> infection[slot] = 2 } }
        for (slot in 0 until humans.count) humans.settlement[slot] = town.id
        town.epidemicSince = since
    }

    /** The land is looked over every 10th day. */
    private fun visits(chance: Double = 1.0): Double {
        var never = 1.0
        repeat(10) { never *= 1 - chance }
        return (1 - never) / 10
    }

    private val scenes: List<Scene> = listOf(
        // ---- Sky, warmth, wind
        Scene(NIGHT_SKY, "any night", 0.03, {}, "much rain" to { setAir { copy(rain = 9f) } }),
        Scene(DROUGHT, "a drought", 1.0, { world.droughtDaysLeft = 100 }, "over" to { world.droughtDaysLeft = 0 }),
        Scene(
            DROUGHT,
            "dry land",
            visits(),
            { wet(14) },
            "moister" to { wet(15) },
            "only the ground under water is dry" to { sea(8) },
        ),
        Scene(
            WIND_FIRE,
            "a fire in the wind",
            1.0,
            {
                world.windy = true
                world.fireDays[middle] = 3
            },
            "no wind" to { world.windy = false },
            "no fire" to { world.fireDays[middle] = 0 },
        ),
        Scene(
            WIND_FIRE,
            "a hearth in the wind",
            1.0,
            {
                world.windy = true
                town(hearth = true)
            },
            "no wind" to { world.windy = false },
            "a cold hearth" to { town.hearthLit = false },
        ),
        Scene(
            WIND_PUSH,
            "water in the wind",
            1.0,
            {
                world.windy = true
                sea(8)
            },
            "no wind" to { world.windy = false },
            "no water" to { world.water[middle] = 0 },
        ),
        Scene(
            WIND_PUSH,
            "weaving in the wind",
            1.0,
            {
                world.windy = true
                person("weave")
            },
            "no wind" to { world.windy = false },
            "sewing" to { works("sew") },
        ),
        Scene(
            POLLUTION,
            "foul air",
            1.0,
            { world.air = world.air.copy(poison = 0.5f) },
            "less" to { world.air = world.air.copy(poison = 0.4f) },
            "it was always so" to { setAir { copy(poison = 0.5f) } },
        ),
        Scene(POLLUTION, "foul land", visits(), { world.taint[middle] = 10 }, "less" to { world.taint[middle] = 9 }),

        // ---- Fire
        Scene(
            COOKED_BY_FIRE,
            "food in a fire",
            1.0,
            {
                food(20)
                world.fireDays[middle] = 3
            },
            "too little" to {
                clear()
                food(19)
            },
            "grass" to {
                clear()
                grow(addPlant(edible = 1f), middle, 90)
            },
            "no fire" to { world.fireDays[middle] = 0 },
        ),
        Scene(
            COOKED_BY_FIRE,
            "a corpse in a fire",
            1.0,
            {
                world.carrion[middle] = 5
                world.fireDays[middle] = 3
            },
            "no corpse" to { world.carrion[middle] = 0 },
        ),
        Scene(
            COOKED_BY_FIRE,
            "a hearth",
            0.02,
            { town(hearth = true, Good.FOOD to 1f) },
            "a cold hearth" to { town.hearthLit = false },
            "no food" to { town.stock[Good.FOOD.ordinal] = 0f },
        ),
        Scene(
            CLAY_HARDENED,
            "clay in a fire",
            1.0,
            {
                paint(addMaterial(hardness = 3f, fertility = 4f), middle)
                sea(9)
                world.fireDays[middle] = 3
            },
            "no fire" to { world.fireDays[middle] = 0 },
            "loam" to { world.material[middle] = 0 },
        ),
        Scene(
            CLAY_HARDENED,
            "clay in the sun",
            visits(),
            {
                paint(addMaterial(hardness = 3f, fertility = 4f), middle)
                sea(9)
                wet(19)
            },
            "moister" to { wet(20) },
            "loam" to { world.material[middle] = 0 },
        ),
        Scene(
            CLAY_HARDENED,
            "a hearth beside clay",
            1.0,
            {
                paint(addMaterial(hardness = 3f, fertility = 4f), tile(9, 8))
                sea(10)
                town(hearth = true)
            },
            "a cold hearth" to { town.hearthLit = false },
            "further away" to {
                paint(0, tile(9, 8))
                paint(1, tile(10, 8))
                world.water[tile(10, 8)] = 0
                sea(11)
            },
        ),
        Scene(
            ORE_CHANGED,
            "ore beside a hearth",
            0.02,
            {
                rock(9, Deposit.COPPER to 3f)
                paint(addMaterial(fuel = 5f), tile(13, 8))
                town(hearth = true)
            },
            "a cold hearth" to { town.hearthLit = false },
            "poor ore" to { world.mined[tile(9, 8)] = 10 },
            "ore further away" to {
                rock(10, Deposit.COPPER to 9f)
                paint(0, tile(9, 8))
            },
            "iron" to { rock(9, Deposit.IRON to 9f) },
            "nothing that burns hot" to { paint(addMaterial(fuel = 4.9f), tile(13, 8)) },
            "hot fuel out of reach" to {
                paint(0, tile(13, 8))
                paint(2, tile(14, 8))
            },
        ),
        Scene(
            ORE_CHANGED,
            "ore in the store, firing clay",
            0.02,
            {
                person("fireClay")
                town(hearth = false, Good.TIN to 1f)
                paint(addMaterial(fuel = 5f), tile(13, 8))
            },
            "less" to { town.stock[Good.TIN.ordinal] = 0.9f },
            "other work" to { works("carve") },
            "nothing that burns hot" to { paint(0, tile(13, 8)) },
            "far from the store" to {
                humans.tile[0] = tile(8, 14)
            },
        ),
        Scene(
            FLASH_BURN,
            "a fire beside saltpetre",
            0.01,
            {
                rock(9, Deposit.SALTPETRE to 3f)
                world.fireDays[middle] = 3
            },
            "further away" to {
                rock(10, Deposit.SALTPETRE to 9f)
                paint(0, tile(9, 8))
            },
            "poor" to { rock(9, Deposit.SALTPETRE to 2.9f) },
        ),
        Scene(
            FLASH_BURN,
            "a hearth beside stored oil",
            0.01,
            { town(hearth = true, Good.OIL to 1f) },
            "a cold hearth" to { town.hearthLit = false },
            "less" to { town.stock[Good.OIL.ordinal] = 0.9f },
        ),
        Scene(
            FLASH_BURN,
            "a hearth beside stored saltpetre",
            0.01,
            { town(hearth = true, Good.SALTPETRE to 1f) },
            "none" to { town.stock[Good.SALTPETRE.ordinal] = 0f },
        ),
        Scene(
            HARDENED_POWDER,
            "a hearth beside soft rock",
            0.005,
            {
                paint(addMaterial(hardness = 6f), tile(9, 8))
                town(hearth = true)
            },
            "no rain" to { setAir { copy(rain = 1.9f) } },
            "a cold hearth" to { town.hearthLit = false },
            "hard rock" to { paint(addMaterial(hardness = 6.1f), tile(9, 8)) },
            "soft land" to { paint(addMaterial(hardness = 3.9f), tile(9, 8)) },
        ),
        Scene(
            HARDENED_POWDER,
            "a kiln beside soft rock",
            0.005,
            {
                paint(addMaterial(hardness = 4f), tile(9, 8))
                person("fireClay")
            },
            "other work" to { works("carve") },
        ),

        // ---- Land and water
        Scene(FLOOD, "a flood", 1.0, { world.floodDays[middle] = 2 }, "over" to { world.floodDays[middle] = 0 }),
        Scene(
            COLORED_EARTH,
            "some iron",
            visits(),
            { rock(8, Deposit.IRON to 2f) },
            "less" to { world.mined[middle] = 1 },
            "tin" to { rock(8, Deposit.TIN to 9f) },
        ),
        Scene(COLORED_EARTH, "some copper", visits(), { rock(8, Deposit.COPPER to 2f) }, "less" to { rock(8, Deposit.COPPER to 1.9f) }),
        Scene(
            COLORED_EARTH,
            "clay",
            visits(),
            {
                paint(addMaterial(hardness = 3f, fertility = 4f), middle)
                sea(9)
            },
            "far from water" to { world.water[tile(9, 8)] = 0 },
        ),
        Scene(
            SOIL_TIRED,
            "a tired field",
            visits(),
            {
                build(SiteType.FIELD, middle)
                world.fatigue[middle] = 50
            },
            "less tired" to { world.fatigue[middle] = 49 },
            "no field" to { build(SiteType.HUT, middle) },
        ),
        Scene(
            SALT_CRUST,
            "a dry salt shore",
            visits(),
            {
                sea(8, salt = 6f)
                wet(49, tile(9, 9))
            },
            "wet" to { wet(50, tile(9, 9)) },
            "fresher water" to { world.bodies.single().salt = 5.9f },
            "inland" to {
                wet(50, tile(9, 9))
                wet(0, tile(10, 10))
            },
        ),
        Scene(
            FLOWING_WATER,
            "a river",
            visits(),
            { sea(8, kind = WaterKind.RIVER) },
            "a dry year" to { setAir { copy(rain = 2.9f) } },
            "a lake" to { world.bodies.single().kind = WaterKind.LAKE },
        ),
        Scene(
            OIL_SEEP,
            "oil",
            visits(),
            { rock(8, Deposit.OIL to 4f) },
            "taken" to { world.mined[middle] = 26 },
        ),

        // ---- Plants
        Scene(
            DRIED_FOOD,
            "food on dry land",
            visits(0.02),
            {
                food(20)
                wet(24)
            },
            "moister" to { wet(25) },
            "too little" to { grow(0, middle, 19) },
            "cold" to { setAir { copy(warmth = 3f) } },
        ),
        Scene(
            DRIED_FOOD,
            "a corpse on dry land",
            visits(0.02),
            {
                world.carrion[middle] = 5
                wet(24)
            },
            "no corpse" to { world.carrion[middle] = 0 },
        ),
        Scene(
            BENT_BRANCH,
            "wood",
            visits(0.005),
            { trees(30, 8) },
            "too little" to { grow(0, middle, 29) },
            "grass" to {
                clear()
                food(90)
            },
        ),
        Scene(
            FLOATING_LOG,
            "wood on a shore",
            visits(0.01),
            {
                sea(8)
                trees(30, 9, 9)
            },
            "too little" to { grow(0, tile(9, 9), 29) },
            "further away" to {
                clear()
                grow(0, tile(10, 8), 90)
            },
        ),
        Scene(ROLLING_LOG, "thick wood", visits(0.001), { trees(60, 8) }, "thinner" to { grow(0, middle, 59) }),
        Scene(
            FERMENTED_FOOD,
            "much fruit",
            visits(0.002),
            { food(80) },
            "less" to { grow(0, middle, 79) },
            "cold" to { setAir { copy(warmth = 3f) } },
        ),
        Scene(
            PEST_SWARM,
            "fields",
            visits(0.002),
            { for (i in 0 until 20) build(SiteType.FIELD, tile(8 + i % 8, 8 + i / 8)) },
            "19 of 64" to { build(SiteType.HUT, middle) },
        ),

        // ---- Animals
        Scene(
            ANIMAL_TRACKS,
            "an animal",
            1.0,
            {
                addAnimal(addAnimalSpecies(), middle)
                wet(20)
            },
            "dry land" to { wet(19) },
            "dead" to { animals.health[0] = 0f },
            "over water" to { sea(8) },
        ),
        Scene(
            FISH_SEEN,
            "a fish",
            1.0,
            {
                sea(8)
                addAnimal(addAnimalSpecies(habitat = Habitat.WATER), middle)
            },
            "dead" to { animals.health[0] = 0f },
            "on land" to { world.water[middle] = 0 },
            "a duck" to {
                addAnimalSpecies(flies = true)
                animals.species[0] = 1
            },
        ),
        Scene(
            BIRD_FLIGHT,
            "a bird",
            1.0,
            { addAnimal(addAnimalSpecies(flies = true), middle) },
            "a deer" to {
                addAnimalSpecies()
                animals.species[0] = 1
            },
        ),
        Scene(
            RICH_GROWTH,
            "a herd on thick growth",
            1.0,
            {
                addAnimal(addAnimalSpecies(), middle)
                animals.owner[0] = 1
                food(40)
                trees(30, 8)
            },
            "wild" to { animals.owner[0] = -1 },
            "thinner" to { grow(0, middle, 39) },
        ),

        // ---- People
        Scene(
            ILLNESS_SEEN,
            "a sick person",
            1.0,
            { person { infection[it] = 0 } },
            "well" to { humans.infection[0] = -1 },
            "dead" to {
                humans.health[0] = 0f
            },
        ),
        Scene(
            WOUND_SEEN,
            "a wounded person",
            1.0,
            { person { wound[it] = 1f } },
            "healed" to { humans.wound[0] = 0f },
            "off the world" to { humans.awayUntil[0] = Int.MAX_VALUE },
        ),
        Scene(
            EPIDEMIC,
            "an epidemic",
            1.0,
            { town().epidemicSince = 3 },
            "over" to { town.epidemicSince = -1 },
        ),
        Scene(
            MILKER_IMMUNITY,
            "a milker spared by a pox of cattle",
            1.0,
            {
                person("milk")
                town()
                epidemic(Route.ANIMAL)
            },
            "a pox of people" to { epidemic(Route.CONTACT) },
            "sick too" to { humans.infection[0] = 2 },
            "immune" to { humans.immuneUntil[2] = Int.MAX_VALUE },
            "a herder" to { works("herd") },
            "just begun" to { town.epidemicSince = Int.MAX_VALUE },
            "most have another strain" to {
                strains[0] = Strain(0, "Flux", Route.WATER, 0.1f, 1f, 20, 3650, 0)
                humans.infection[1] = 0
                humans.infection[2] = 0
            },
        ),
        Scene(
            SMOKE_ILLNESS,
            "a smoky home",
            0.001,
            {
                build(SiteType.HUT, tile(10, 8))
                person { home[it] = tile(10, 8) }
                town(hearth = true)
            },
            "a cold hearth" to { town.hearthLit = false },
            "a ruin" to { build(SiteType.FIELD, tile(10, 8)) },
            "out travelling" to { humans.tile[0] = tile(2, 8) },
            "someone there knows chimneys" to {
                person { home[it] = tile(10, 8) }
                teach(1, "chimney")
            },
        ),

        // ---- Work
        Scene(
            SPARKS,
            "cutting stone",
            0.002,
            {
                person("cut")
                paint(addMaterial(hardness = 5f), tile(13, 8))
            },
            "no stone within reach" to {
                paint(0, tile(13, 8))
                paint(1, tile(14, 8))
            },
            "softer land" to { paint(addMaterial(hardness = 4.9f), tile(13, 8)) },
            "wood instead" to {
                paint(0, tile(13, 8))
                trees(90, 9)
            },
            "cooking" to { works("cook") },
        ),
        Scene(
            SPARKS,
            "chopping wood",
            0.002,
            {
                person("chop")
                trees(20, 13)
            },
            "no wood" to { clear() },
            "stone instead" to {
                clear()
                paint(addMaterial(hardness = 9f), tile(9, 8))
            },
        ),
        Scene(HEAVY_LOAD, "carrying", 0.02, { person("carry") }, "singing" to { works("tellStory") }),
        Scene(HEAVY_LOAD, "building", 0.02, { person("buildHut") }),
        Scene(ROLLING_LOG, "dragging", 0.01, { person("drag") }, "carrying" to { works("carry") }),
        Scene(
            TANNED_HIDE,
            "scraping between water and wood",
            0.01,
            {
                person("scrape")
                sea(10)
                trees(20, 6)
            },
            "wood further away" to {
                clear()
                grow(0, tile(5, 8), 90)
            },
            "water further away" to {
                world.water[tile(10, 8)] = 0
                sea(11)
            },
            "sewing" to { works("sew") },
        ),
        Scene(
            PULP_DRIED,
            "weaving near water",
            0.005,
            {
                person("weave")
                sea(10)
            },
            "salt water" to { world.bodies.single().salt = 6f },
            "further away" to {
                world.water[tile(10, 8)] = 0
                sea(11)
            },
            "sewing" to { works("sew") },
        ),
        Scene(
            HOT_FURNACE,
            "smelting with bellows",
            0.05,
            {
                person("smelt")
                teach(0, "bellows")
            },
            "without bellows" to { humans.known.fill(0) },
            "carving" to { works("carve") },
        ),
        Scene(
            LIGHT_BENT,
            "beside fresh water",
            0.01,
            {
                person()
                sea(9)
            },
            "salt water" to { world.bodies.single().salt = 6f },
            "further away" to { humans.tile[0] = tile(7, 8) },
            "nobody there" to { humans.health[0] = 0f },
        ),
        Scene(LIGHT_BENT, "making glass", 0.05, { person("makeGlass") }, "carving" to { works("carve") }),
        Scene(
            ASH_AND_FAT,
            "cooking with hides in store",
            0.005,
            {
                person("cook")
                town(hearth = false, Good.FOOD to 5f, Good.HIDE to 1f)
            },
            "no sign of animals" to { town.stock[Good.HIDE.ordinal] = 0f },
            "no food" to { town.stock[Good.FOOD.ordinal] = 0f },
            "drying" to { works("dry") },
        ),
        Scene(
            ASH_AND_FAT,
            "cooking for herders",
            0.005,
            {
                person("cook")
                person("milk")
                town(hearth = false, Good.FOOD to 5f)
            },
            "for farmers" to { humans.doing[1] = day("sowField") },
        ),
        Scene(
            STEAM,
            "distilling near water",
            0.01,
            {
                person("distil")
                sea(10, salt = 9f)
            },
            "further away" to { humans.tile[0] = tile(7, 8) },
            "drying" to { works("dry") },
        ),
        Scene(
            LODESTONE_PULL,
            "beside lodestone",
            0.01,
            {
                person()
                rock(9, Deposit.LODESTONE to 3f)
            },
            "further away" to { humans.tile[0] = tile(7, 8) },
            "poor" to { world.mined[tile(9, 8)] = 1 },
        ),
        Scene(
            FLOODED_SHAFT,
            "mining wet ground",
            0.02,
            {
                person("mine")
                wet(60)
            },
            "drier" to { wet(59) },
            "digging" to { works("dig") },
        ),
        Scene(
            FLOODED_SHAFT,
            "mining near water",
            0.02,
            {
                person("mine")
                sea(11)
            },
            "further away" to { humans.tile[0] = tile(7, 8) },
        ),
        Scene(
            ELASTIC_SAP,
            "cutting beside a sap tree",
            0.01,
            {
                person("cut")
                grow(addPlant(sap = 5f), tile(9, 8), 20)
            },
            "further away" to { humans.tile[0] = tile(7, 8) },
            "carving" to { works("carve") },
        ),
        Scene(
            LIGHT_DARKENS,
            "analysing silver",
            0.01,
            {
                person("analyse")
                rock(13, Deposit.PRECIOUS_METAL to 3f)
            },
            "out of reach" to { humans.tile[0] = tile(7, 8) },
            "measuring" to { works("measure") },
        ),
        Scene(
            MOULD_KILLS,
            "looking closely at spoiled food",
            0.003,
            {
                person("observeSmall")
                town().spoiledFood = 1f
            },
            "less" to { town.spoiledFood = 0.9f },
            "analysing" to { works("analyse") },
        ),
        // Cold and ice hang on the season and have tests of their own below
        Scene(COLD_NIGHT, "winter", 1.0, { setAir { copy(warmth = 1f) } }, "warm" to { setAir { copy(warmth = 9f) } }),
        Scene(ICE_FORMED, "a frozen lake", 1.0, {
            setAir { copy(warmth = 1f) }
            sea(8)
        }, "no water" to { world.water[middle] = 0 }, "warm" to { setAir { copy(warmth = 9f) } }),
    )

    /** Warm all year round (6.5 or more on every row), and the ground neither dry nor wet. */
    private fun stateOf(vararg patches: SimState.() -> Unit) = makeState(tree = gameTree) {
        setAir { copy(warmth = 9f) }
        world.moisture.fill(50)
        tick = 1000
        for (patch in patches) patch()
    }

    /** The days on which the sign was raised, with everything else set back to where it was each morning. */
    private fun daysOf(sign: Phenomenon, days: Int, s: SimState): Int {
        val fake = makeContext(seed = 7, state = s)
        val index = DistanceResourceIndex().also { it.rebuild(s) }
        val ctx = object : SimContext by fake {
            override val resources: ResourceIndex = index
        }
        val system = DiscoverySystem(Answers())
        val h = s.humans
        val health = h.health.copyOf(h.count)
        var seen = 0
        repeat(days) {
            // Nobody is ever old enough to find anything out
            for (slot in 0 until h.count) h.bornTick[slot] = s.tick
            system.update(s, ctx)
            if (fake.signs.raised.any { it.second == sign.ordinal }) seen++
            fake.signs.raised.clear()
            health.copyInto(h.health)
            s.tick++
        }
        assertTrue(s.events.isEmpty())
        return seen
    }

    @TestFactory
    fun `every sign appears as often as the spec says`(): List<DynamicTest> = scenes.map { scene ->
        dynamicTest("${scene.sign}: ${scene.name}") {
            val days = if (scene.perDay == 1.0) 40 else (400 / scene.perDay).toInt() / 10 * 10
            val seen = daysOf(scene.sign, days, stateOf(scene.set))
            val expected = days * scene.perDay
            val spread = 4.5 * sqrt(expected * (1 - scene.perDay))
            // What always shows on a visit shows on every visit
            val certain = scene.perDay == 1.0 || scene.perDay == visits()
            val allowed = if (certain) 0.0 else spread
            assertTrue(seen in (expected - allowed)..(expected + allowed), "$seen in $days days, expected about $expected")
        }
    }

    @TestFactory
    fun `no sign appears without each of its conditions`(): List<DynamicTest> = scenes.flatMap { scene ->
        scene.without.map { (name, change) ->
            dynamicTest("${scene.sign}: ${scene.name}, but $name") {
                // With the condition met there would be about 30
                val days = maxOf(40, (30 / scene.perDay).toInt())
                assertEquals(0, daysOf(scene.sign, days, stateOf(scene.set, change)))
            }
        }
    }

    @Test
    fun `the scenes cover every phenomenon that no other assignment raises`() {
        val others = setOf(
            NATURAL_FIRE, CHARRED_WOOD, MELTED_SAND, STATIC_SPARK, // A3
            DEAD_ANIMAL, YOUNG_ANIMAL, SEED_SPROUTING, BIRTH_SEEN, // B1, B3, B5
            SPOILED_FOOD, // B2
            VIOLENCE_SEEN, // B6
        )
        assertEquals(Phenomenon.entries.toSet() - others, scenes.map { it.sign }.toSet())
    }

    private operator fun ClosedFloatingPointRange<Double>.contains(n: Int): Boolean = n.toDouble() in this

    /** The blocks in which the sign is raised on one day at the turn of the season, when the top row is 1 colder than the air. */
    private fun blocksOn(warmth: Float, sign: Phenomenon, patch: SimState.() -> Unit = {}): Set<Int> {
        val s = makeState(tree = gameTree) {
            setAir { copy(warmth = warmth) }
            tick = 80
            patch()
        }
        val ctx = makeContext(state = s)
        DiscoverySystem(Answers()).update(s, ctx)
        return ctx.signs.raised.filter { it.second == sign.ordinal }.map { blockAt(it.first, 16, 2) }.toSet()
    }

    @Test
    fun `a night is cold below 4, one colder than the day`() {
        assertEquals(emptySet<Int>(), blocksOn(6f, COLD_NIGHT))
        assertEquals(setOf(0, 1), blocksOn(5.9f, COLD_NIGHT))
    }

    @Test
    fun `water freezes below 4,3`() {
        fun ice(warmth: Float) = blocksOn(warmth, ICE_FORMED) { flow(addBody(), tile(10, 0)) }
        assertEquals(emptySet<Int>(), ice(5.4f))
        assertEquals(setOf(1), ice(5.2f))
    }

    @Test
    fun `a sign is raised where it happens, once a day at most`() {
        val s = stateOf({ repeat(5) { person { wound[it] = 1f } } })
        s.humans.tile[4] = 0
        val ctx = makeContext(state = s)
        DiscoverySystem(Answers()).update(s, ctx)
        assertEquals(listOf(middle, 0), ctx.signs.raised.filter { it.second == WOUND_SEEN.ordinal }.map { it.first })
    }

    @Test
    fun `a pest swarm halves what was tended in its block, and only there`() {
        val s = stateOf({
            for (i in 0 until 64) build(SiteType.FIELD, tile(8 + i % 8, 8 + i / 8))
            world.tended.fill(101)
        })
        val ctx = makeContext(state = s)
        val system = DiscoverySystem(Answers())
        while (ctx.signs.raised.none { it.second == PEST_SWARM.ordinal }) {
            ctx.signs.raised.clear()
            system.update(s, ctx)
            s.tick++
        }
        for (t in 0 until s.world.tiles) assertEquals(if (t % 16 >= 8 && t / 16 >= 8) 50 else 101, s.world.tended[t].toInt())
    }

    @Test
    fun `smoke costs the person 10 health, for poison, also where the sign is there already`() {
        val s = stateOf({
            build(SiteType.HUT, middle)
            person { home[it] = middle }
            town(hearth = true)
        })
        s.signs[3 * 2] = 1L shl SMOKE_ILLNESS.ordinal
        val ctx = makeContext(state = s)
        val system = DiscoverySystem(Answers())
        while (s.humans.health[0] == 100f) {
            s.humans.bornTick[0] = s.tick
            system.update(s, ctx)
            s.tick++
        }
        assertEquals(90f, s.humans.health[0])
        assertEquals(10f, s.humans.harm[DeathCause.POISON.ordinal])
        assertTrue(ctx.signs.raised.none { it.second == SMOKE_ILLNESS.ordinal })
    }

    @Test
    fun `a milker is known to be spared from the 10th day of the epidemic`() {
        fun spared(days: Int): Boolean {
            val s = stateOf({
                person("milk")
                town()
                epidemic(Route.ANIMAL, since = tick - days)
            })
            val ctx = makeContext(state = s)
            DiscoverySystem(Answers()).update(s, ctx)
            return ctx.signs.raised.any { it.second == MILKER_IMMUNITY.ordinal }
        }
        assertEquals(listOf(false, true), listOf(spared(9), spared(10)))
    }

    @Test
    fun `a tree without actions or nodes is fine`() {
        val s = makeState(tree = game.perpetual.core.contracts.TechTree(emptyList(), emptyList(), emptyList(), 0))
        s.world.fireDays[0] = 2
        s.world.windy = true
        s.makeHuman { slot -> tile[slot] = 0 }
        s.humans.wound[0] = 1f
        val ctx = RealContext(s)
        s.check(DiscoverySystem(Answers()), ctx, times = 2)
        assertTrue(s.humans.phenomena[0] and (1L shl WIND_FIRE.ordinal) != 0L)
    }
}
