package game.perpetual.core.behaviour

import game.perpetual.core.contracts.Habitat
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.SimState
import game.perpetual.core.contracts.TileIndex

/**
 * Hungry animals that attack people, and people who fought yesterday (spec 3.4, 4.5). The blocks near them are marked once a day, and
 * distances are measured only there.
 */
internal class Dangers {
    private var blocks = Blocks(0)

    /** By block: the first danger there, -1 for none, and whether one may be within 3 tiles. By danger: the next in the same block. */
    private var first = IntArray(0)
    private var isNear = BooleanArray(0)
    private var next = IntArray(0)

    /** By danger: where it is, and the slot of a person, -1 for an animal. */
    private var tiles = IntArray(0)
    private var slots = IntArray(0)
    private var count = 0
    private val isDangerous = BooleanArray(SPECIES)

    /** The answer to the last question: whom it was about, where they stood, and the tile. */
    private var askedSlot = -1
    private var askedTile = -1
    private var answer = -1

    fun read(s: SimState, blocks: Blocks) {
        this.blocks = blocks
        if (first.size != blocks.count) first = IntArray(blocks.count)
        // Maps of different sides may have the same number of blocks
        if (isNear.size != blocks.side * blocks.side) isNear = BooleanArray(blocks.side * blocks.side)
        first.fill(-1)
        isNear.fill(false)
        count = 0
        askedSlot = -1
        for (i in s.animalSpecies.indices) {
            val species = s.animalSpecies[i]
            isDangerous[species.id] = species.eatsAnimals.isNotEmpty() &&
                species.size >= BehaviourRates.DANGEROUS_SIZE &&
                species.habitat != Habitat.WATER
        }
        val a = s.animals
        for (slot in 0 until a.count) {
            if (a.energy[slot] >= BehaviourRates.HUNGRY_ANIMAL || !isDangerous[a.species[slot].toInt() and 0xFF]) continue
            if (a.owner[slot] < 0 && a.health[slot] > 0) add(a.tile[slot], -1)
        }
        val fighting = Instinct.FIGHT_BODY.ordinal.toShort()
        for (slot in 0 until s.humans.count) if (s.humans.doing[slot] == fighting && isHere(s, slot)) add(s.humans.tile[slot], slot)
    }

    private fun add(tile: TileIndex, slot: Int) {
        if (count == tiles.size) {
            val room = maxOf(64, 2 * count)
            tiles = tiles.copyOf(room)
            slots = slots.copyOf(room)
            next = next.copyOf(room)
        }
        tiles[count] = tile
        slots[count] = slot
        val block = blocks.of(tile)
        next[count] = first[block]
        first[block] = count++
        val side = blocks.side
        val x = tile % side
        val y = tile / side
        val left = maxOf(0, x - BehaviourRates.DANGER_RANGE)
        val right = minOf(side - 1, x + BehaviourRates.DANGER_RANGE)
        for (ny in maxOf(0, y - BehaviourRates.DANGER_RANGE)..minOf(side - 1, y + BehaviourRates.DANGER_RANGE)) {
            for (i in ny * side + left..ny * side + right) isNear[i] = true
        }
    }

    /** The tile of the nearest danger to this person within 3 tiles, -1 for none. */
    fun nearestTo(s: SimState, slot: Int): TileIndex {
        val here = s.humans.tile[slot]
        if (!isNear[here]) return -1
        if (slot != askedSlot || here != askedTile) {
            askedSlot = slot
            askedTile = here
            answer = look(s, slot, here)
        }
        return answer
    }

    private fun look(s: SimState, slot: Int, here: TileIndex): TileIndex {
        var nearest = -1
        var least = BehaviourRates.DANGER_RANGE + 1
        blocks.forNear(here, BehaviourRates.DANGER_RANGE) { block ->
            var i = first[block]
            while (i >= 0) {
                val away = distance(blocks.side, here, tiles[i])
                if (away < least && isFeared(s, slot, slots[i])) {
                    least = away
                    nearest = tiles[i]
                }
                i = next[i]
            }
        }
        return nearest
    }

    /** An animal, or a fighter who does not live with them. */
    private fun isFeared(s: SimState, slot: Int, other: Int): Boolean {
        if (other < 0) return true
        val town = s.humans.settlement[slot]
        return other != slot && (town < 0 || s.humans.settlement[other] != town)
    }

    private companion object {
        const val SPECIES = 256
    }
}
