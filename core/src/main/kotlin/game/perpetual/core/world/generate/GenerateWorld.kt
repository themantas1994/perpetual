package game.perpetual.core.world

import game.perpetual.core.contracts.Limits
import game.perpetual.core.contracts.Rng
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.Stream
import game.perpetual.core.contracts.TechTree
import game.perpetual.core.contracts.WorldSpec
import game.perpetual.core.engine.createRng

/**
 * Steps 1 to 5 of spec 2.11: the land and water of a new world, without life or people. The same [spec] gives the same world.
 * Throws if a setting of the [spec] is out of its range.
 */
fun generateWorld(spec: WorldSpec, tree: TechTree): SimState {
    check(spec)
    val state = SimState(spec, tree)
    val world = state.world
    world.materials += loadMaterials()
    if (spec.blank) return state

    // Each step has its own luck, so that a change to one setting leaves the other steps as they were
    val seeds = createRng(spec.seed, Stream.WORLD_GEN)
    fun nextStep(): Rng = createRng(seeds.nextLong(), Stream.WORLD_GEN)
    val height = heightField(spec.side, nextStep())
    // Room is kept for each river and for the lake it may end in
    val riverRoom = 2 * (spec.side / GenerationRates.SIDE_PER_RIVER)
    fillSeas(world, height, spec.seaLevel, Limits.MAX_WATER_BODIES - riverRoom)
    val rivers = nextStep()
    for (source in riverSources(world, height, rivers)) riverFrom(world, height, source)
    baseLand(world, height, nextStep())
    placeRocks(world, height, spec.richness, nextStep())
    return state
}

private fun check(spec: WorldSpec) {
    require(spec.side in GenerationRates.SIDES) { "a world is 128, 192 or 256 tiles a side, not ${spec.side}" }
    require(spec.seaLevel in 0f..1f) { "sea level ${spec.seaLevel} is not from 0 to 1" }
    require(spec.richness in 0f..GenerationRates.MAX_RICHNESS) { "richness ${spec.richness} is not from 0 to 3" }
    require(spec.latitude in 0f..GenerationRates.MAX_LATITUDE) { "latitude ${spec.latitude} is not from 0 to 4" }
    val air = spec.air
    val values = listOf(air.oxygen, air.carbonDioxide, air.poison, air.warmth, air.rain)
    require(values.all { it in 0f..10f }) { "air values are from 0 to 10: $air" }
}
