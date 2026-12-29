package game.perpetual.core.behaviour

import game.perpetual.core.contracts.*
import game.perpetual.core.engine.Simulation
import game.perpetual.core.fixtures.FakeSigns
import game.perpetual.core.world.*
import org.junit.jupiter.api.Test

class ExploreTest {
    @Test
    fun explore() {
        val out = java.io.File("/tmp/claude-0/s/523539328630/scratchpad/explore.txt").printWriter()
        for (seed in listOf(2L)) {
            val spec = WorldSpec(seed, 128, 0.45f, 2f, 1f, Air(7f, 4f, 0f, 6.5f, 5f), 0, 0)
            val s = generateWorld(spec, shippedTree)
            val kinds = listOf(Triple(0f, 1f, 0.25f), Triple(0f, 8f, 0.22f), Triple(0f, 7f, 0.2f), Triple(3f, 6f, 0.12f), Triple(9f, 3f, 0.04f))
            for ((woody, edible, growth) in kinds) s.plantSpecies += PlantSpecies(s.plantSpecies.size, "p", 0, growth, woody, 2f, edible, 0f, Habitat.LAND, FloatArray(5))
            val rng = game.perpetual.core.engine.createRng(seed, Stream.NATURE)
            for (t in 0 until s.world.tiles) if (s.world.water[t].toInt() == 0) for (p in s.plantSpecies) if (rng.chance(0.25f)) s.plants[t * 24 + p.id] = (10 + rng.int(50)).toByte()
            val life = LittleLife(births = true)
            val parts = FakeParts()
            val behaviour = BehaviourSystem(emptyMap(), parts)
            val sim = Simulation(s, listOf(EnvironmentSystem { _, _ -> 5 }, behaviour, SettlementSystem(parts), life), listOf(PaintHandler()), FakeSigns(), DistanceResourceIndex(), strict = true)
            repeat(400) { sim.step() }
            // founders on a good tile
            val search = SiteSearch(Walker(parts))
            val land = (0 until s.world.tiles).filter { s.world.water[it].toInt() == 0 && sim.context.resources.distance(ResourceTag.FRESH_WATER, it) <= 3 }
            val start = land.maxBy { search.edibleNear(s, it) }
            repeat(30) { i -> s.person(start) { sex[it] = (i % 2).toByte(); age(it, 16f + i, s.tick); for (t in 0 until 8) traits[it * 8 + t] = rng.normal(0.5f, 0.15f).coerceIn(0f, 1f) } }
            val diary = HashMap<Int, ArrayList<String>>()
            var told = 0
            repeat(491) {
                val before = s.humans.id.take(s.humans.count)
                if (s.tick % 5 == 0) out.println("  DAY ${s.tick} people ${s.humans.count} " + s.settlements.joinToString { t -> "${t.name}@${t.home % 128},${t.home / 128} n${s.membersOf(t).size} food ${t.stock[0].toInt()} edible ${search.edibleNear(s, t.home).toInt()}/${t.edibleAverage.toInt()} hungry ${t.hungryDays}" } + " hunger ${(0 until s.humans.count).map { s.humans.need(it, Need.HUNGER) }.average().toInt()} thirst ${(0 until s.humans.count).map { s.humans.need(it, Need.THIRST) }.average().toInt()} health ${(0 until s.humans.count).map { s.humans.health[it] }.average().toInt()} fatigue ${(0 until s.humans.count).map { s.humans.need(it, Need.FATIGUE) }.average().toInt()} away ${(0 until s.humans.count).count { slot -> s.settlement(s.humans.settlement[slot]).let { it == null || apart(s, it.home, s.humans.tile[slot]) > 5 } }}")
                sim.step()
                for (slot in 0 until s.humans.count) { val h = s.humans; val t = s.settlement(h.settlement[slot]); diary.getOrPut(h.id[slot]) { ArrayList() } += "d${s.tick} at ${h.tile[slot] % 128},${h.tile[slot] / 128} home ${t?.home?.rem(128)},${t?.home?.div(128)} ${Instinct.entries.getOrNull(h.doing[slot].toInt())} ${Purpose.entries.getOrNull(h.purpose[slot].toInt())} -> ${h.target[slot] % 128},${h.target[slot] / 128} hu ${h.need(slot, Need.HUNGER).toInt()} th ${h.need(slot, Need.THIRST).toInt()} fa ${h.need(slot, Need.FATIGUE).toInt()} he ${h.health[slot].toInt()} water ${sim.context.resources.distance(ResourceTag.FRESH_WATER, h.tile[slot])} edible ${sim.context.resources.distance(ResourceTag.EDIBLE, h.tile[slot])}" }
                for (id in before) if (s.humans.slotOf(id) < 0 && false) { out.println("DEATH of $id seed $seed ${life.deaths}"); diary.getValue(id).takeLast(22).forEach { out.println("     $it") } }
            }
            run {
                val d = ownDay(); d.read(s); val f = Forage(); f.beginDay(s, d.groups); val w = Walker(parts); w.beginDay(s)
                for (slot in 0 until s.humans.count) { val t = f.find(s, d, slot); out.println("  X ${s.humans.id[slot]} at ${s.humans.tile[slot] % 128},${s.humans.tile[slot] / 128} hunger ${s.humans.need(slot, Need.HUNGER)} tied ${d.tied[slot]} find ${t % 128},${t / 128} food ${f.foodAt(s, t)} reach ${if (t >= 0) w.canReach(s, slot, t, sim.context, 3) else null} doing ${s.humans.doing[slot]} purpose ${s.humans.purpose[slot]} home ${s.settlements[0].home % 128} age ${ageDays(s, slot) / 365} soc") }
                out.println("cold ${(0 until 30).map { s.humans.need(it, Need.COLD).toInt() }}")
                f.beginDay(s, d.groups)
                val rng2 = game.perpetual.core.engine.createRng(5, Stream.NATURE)
                for (slot in 0 until s.humans.count) { val t = f.find(s, d, slot); out.println("  Y ${s.humans.id[slot]} find ${t % 128},${t / 128} food ${f.foodAt(s, t)} reach ${if (t >= 0) w.canReach(s, slot, t, sim.context, 3) else null} got ${if (t >= 0) f.gather(s, t, 1f, 99f, rng2) else 0f}") }
                val h = s.settlements[0].home
                for (y in h / 128 - 8..h / 128 + 8) out.println("   " + (h % 128 - 8..h % 128 + 8).joinToString(" ") { x -> val t = y * 128 + x; if (s.world.water[t].toInt() != 0) " ~~ " else "%4.1f".format(f.foodAt(s, t)) })
            }
            val doing = IntArray(12)
            for (year in 0 until 0) {
                doing.fill(0)
                var far = 0; var days = 0; var hunger = 0f; var thirst = 0f
                repeat(365) {
                    sim.step()
                    if (year < 2 && s.tick % 15 == 0) out.println("  day ${s.tick} people ${s.humans.count} " + s.settlements.joinToString { t -> "${t.name}@${t.home % 128},${t.home / 128} n${s.membersOf(t).size} food ${t.stock[0].toInt()} edible ${search.edibleNear(s, t.home).toInt()}/${t.edibleAverage.toInt()} hungry ${t.hungryDays}" } + " hunger ${(0 until s.humans.count).map { s.humans.need(it, Need.HUNGER) }.average().toInt()} health ${(0 until s.humans.count).map { s.humans.health[it] }.average().toInt()} fatigue ${(0 until s.humans.count).map { s.humans.need(it, Need.FATIGUE) }.average().toInt()} away ${(0 until s.humans.count).count { slot -> s.settlement(s.humans.settlement[slot]).let { it == null || apart(s, it.home, s.humans.tile[slot]) > 5 } }}")
                    for (slot in 0 until s.humans.count) {
                        days++
                        val d = s.humans.doing[slot].toInt(); doing[if (d in 0..10) d else 11]++
                        val town = s.settlement(s.humans.settlement[slot])
                        if (town == null || apart(s, town.home, s.humans.tile[slot]) > 5) far++
                        hunger += s.humans.need(slot, Need.HUNGER); thirst += s.humans.need(slot, Need.THIRST)
                    }
                }
                if (year < 5 || year % 10 == 9) {
                    out.println("seed $seed year $year people ${s.humans.count} towns ${s.settlements.map { t -> "${s.membersOf(t).size}/${t.stock[0].toInt()}" }.take(8)} far ${100 * far / maxOf(1, days)}% hunger ${hunger / days} thirst ${thirst / days} deaths ${life.deaths}")
                    out.println("   " + Instinct.entries.map { "${it.name.lowercase()} ${100 * doing[it.ordinal] / maxOf(1, days)}" } + " none ${100 * doing[11] / maxOf(1, days)}")
                    out.flush()
                }
                if (s.humans.count == 0) break
            }
        }
        out.close()
    }
}
