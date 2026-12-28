package game.perpetual.core.fixtures

import game.perpetual.core.contracts.ActionDef
import game.perpetual.core.contracts.Exposure
import game.perpetual.core.contracts.Mode
import game.perpetual.core.contracts.Purpose
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.TechNode
import game.perpetual.core.contracts.TechTree

/** The 56 phenomena in the order of spec 5.3. */
val phenomenonIds: List<String> =
    """
    naturalFire cookedByFire sparks nightSky animalTracks deadAnimal coldNight fishSeen illnessSeen woundSeen birthSeen drought
    driedFood bentBranch floatingLog coloredEarth seedSprouting youngAnimal clayHardened spoiledFood flood soilTired richGrowth
    tannedHide fermentedFood saltCrust heavyLoad oreChanged violenceSeen charredWood windFire rollingLog windPush meltedSand
    hotFurnace flowingWater hardenedPowder epidemic pulpDried smokeIllness lightBent ashAndFat steam lodestonePull flashBurn
    floodedShaft milkerImmunity staticSpark oilSeep elasticSap lightDarkens birdFlight iceFormed mouldKills pestSwarm pollution
    """.trim().split(Regex("\\s+"))

/** A bit for each of [tags], as in [TechNode.needs]. */
fun tagMask(vararg tags: ResourceTag): Int = tags.fold(0) { mask, tag -> mask or (1 shl tag.ordinal) }

/**
 * Six nodes with the values of the shipped tree, each giving one action. `smelting` leaves out the earlier node `pottery`, which
 * is not here.
 */
val fixtureTree: TechTree =
    TechTree(
        nodes = listOf(
            node(0, "gestures", "Gestures", exposure = Exposure.Experience(0, 1), visible = true, minAge = 2),
            node(1, "speech", "Speech", knowledge = intArrayOf(0), exposure = Exposure.Experience(0, 3), minAge = 2),
            node(
                2,
                "sharp-stone",
                "Sharp stone",
                exposure = Exposure.MaterialSeen(handled = true, min = mapOf("hardness" to 6f, "edge" to 6f)),
                needs = intArrayOf(tagMask(ResourceTag.SHARP_STONE)),
                visible = true,
            ),
            node(
                3,
                "keep-fire",
                "Keep fire",
                exposure = seen("naturalFire"),
                needs = intArrayOf(tagMask(ResourceTag.FIRE)),
                visible = true,
            ),
            node(
                4,
                "make-fire",
                "Make fire",
                knowledge = intArrayOf(3),
                exposure = seen("sparks"),
                needs = intArrayOf(tagMask(ResourceTag.FIRE), tagMask(ResourceTag.WOOD, ResourceTag.STONE)),
                visible = true,
            ),
            node(
                5,
                "smelting",
                "Smelting",
                era = 2,
                knowledge = intArrayOf(4),
                exposure = seen("oreChanged"),
                needs = intArrayOf(tagMask(ResourceTag.COPPER, ResourceTag.TIN, ResourceTag.LEAD), tagMask(ResourceTag.HOT_FIRE)),
                dailyChance = 0.002f,
            ),
        ),
        actions = listOf(
            ActionDef(0, "signal", Purpose.TEACH, Mode.TALK, tier = 0, givenBy = 0),
            ActionDef(1, "talk", Purpose.TEACH, Mode.TALK, tier = 0, givenBy = 1),
            ActionDef(2, "cut", Purpose.MAKE, Mode.CRAFT, tier = 0, givenBy = 2),
            ActionDef(3, "tendFire", Purpose.WARMTH, Mode.FIRE, tier = 0, givenBy = 3),
            ActionDef(4, "lightFire", Purpose.WARMTH, Mode.FIRE, tier = 0, givenBy = 4),
            ActionDef(5, "smelt", Purpose.MAKE, Mode.SMELT, tier = 2, givenBy = 5),
        ),
        phenomena = phenomenonIds,
        version = 2,
    )

private fun seen(phenomenon: String) = Exposure.PhenomenonSeen(phenomenonIds.indexOf(phenomenon))

/** Gives the action with the same index. */
private fun node(
    index: Int,
    id: String,
    name: String,
    era: Int = 0,
    knowledge: IntArray = IntArray(0),
    exposure: Exposure,
    needs: IntArray = IntArray(0),
    visible: Boolean = false,
    minAge: Int = 6,
    dailyChance: Float = 0.004f,
) = TechNode(
    index = index,
    id = id,
    name = name,
    era = era,
    knowledge = knowledge,
    knowledgeAny = emptyList(),
    exposure = listOf(exposure),
    needs = needs,
    gives = intArrayOf(index),
    improves = IntArray(0),
    visible = visible,
    minAge = minAge,
    dailyChance = dailyChance,
)
