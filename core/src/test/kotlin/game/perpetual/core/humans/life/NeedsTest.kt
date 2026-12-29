package game.perpetual.core.humans

import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.Instinct
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.SiteType
import game.perpetual.core.contracts.Tol
import game.perpetual.core.contracts.Trait
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NeedsTest {
    private val life = Life()
    private val s = life.s

    @Test
    fun `needs rise each day`() {
        val id = s.person()
        life.day()
        assertEquals(14f, s.need(id, Need.HUNGER))
        assertEquals(34f, s.need(id, Need.THIRST))
        // Alone, at sociability 0.5
        assertEquals(5f, s.need(id, Need.SOCIAL))
    }

    @Test
    fun `thirst kills an untreated person on the sixth day and hunger in about 40`() {
        val thirsty = s.person()
        var day = 0
        while (s.humans.slotOf(thirsty) >= 0) {
            life.day()
            day++
        }
        assertEquals(6, day)
        assertEquals(DeathCause.THIRST.name, life.deaths().single().tag)

        val hungry = s.person()
        day = 0
        while (s.humans.slotOf(hungry) >= 0) {
            s.setNeed(hungry, Need.THIRST, 0f)
            life.day()
            day++
        }
        assertTrue(day in 38..44) { "died on day $day" }
        assertEquals(DeathCause.HUNGER.name, life.deaths().last().tag)
    }

    @Test
    fun `endurance softens starvation`() {
        val tough = s.person()
        val weak = s.person()
        s.trait(tough, Trait.ENDURANCE, 1f)
        s.trait(weak, Trait.ENDURANCE, 0f)
        s.setNeed(tough, Need.HUNGER, 100f)
        s.setNeed(weak, Need.HUNGER, 100f)
        life.day()
        assertEquals(100f - 3f * 0.7f, s.humans.health[s.slot(tough)], 1e-4f)
        assertEquals(100f - 3f * 1.3f, s.humans.health[s.slot(weak)], 1e-4f)
    }

    @Test
    fun `those at home or at rest sleep, and those far from home at work tire`() {
        val town = s.addSettlement(home = 0)
        val home = s.person(settlement = town.id, tile = 3)
        val away = s.person(settlement = town.id, tile = 15)
        val resting = s.person(settlement = town.id, tile = 15)
        val homeless = s.person(tile = 15)
        for (id in listOf(home, away, resting, homeless)) s.setNeed(id, Need.FATIGUE, 50f)
        for (id in listOf(home, away, homeless)) s.humans.doing[s.slot(id)] = Instinct.MOVE.ordinal.toShort()
        life.day()
        assertEquals(40f, s.need(home, Need.FATIGUE))
        assertEquals(75f, s.need(away, Need.FATIGUE))
        assertEquals(40f, s.need(resting, Need.FATIGUE))
        assertEquals(40f, s.need(homeless, Need.FATIGUE))
    }

    @Test
    fun `heavy work adds 10 to fatigue`() {
        val town = s.addSettlement(home = 0)
        val smith = s.person(settlement = town.id, tile = 15)
        s.setNeed(smith, Need.FATIGUE, 20f)
        // smelt is action 5 of the fixture tree
        s.humans.doing[s.slot(smith)] = (Instinct.entries.size + 5).toShort()
        life.day()
        assertEquals(55f, s.need(smith, Need.FATIGUE))
    }

    @Test
    fun `cold rises below the tolerated warmth and falls 40 when warm`() {
        val id = s.person()
        s.tolerance(id, Tol.WARMTH_MIN, 10f)
        val felt = game.perpetual.core.world.effectiveWarmth(s, s.humans.tile[s.slot(id)])
        life.day()
        assertEquals((10f - felt) * 15, s.need(id, Need.COLD), 1e-3f)

        s.tolerance(id, Tol.WARMTH_MIN, 0f)
        s.setNeed(id, Need.COLD, 90f)
        life.day()
        assertEquals(50f, s.need(id, Need.COLD))
    }

    @Test
    fun `clothing, a home and the hearth add warmth`() {
        val tile = s.world.tiles / 2
        val town = s.addSettlement(home = tile)
        town.hearthLit = true
        s.addHome(tile, SiteType.STONE_HOUSE)
        val id = s.person(settlement = town.id, tile = tile)
        val bare = s.person(tile = tile)
        s.humans.home[s.slot(id)] = tile
        s.humans.clothing[s.slot(id)] = 1f
        val felt = game.perpetual.core.world.effectiveWarmth(s, tile)
        s.tolerance(id, Tol.WARMTH_MIN, 10f)
        s.tolerance(bare, Tol.WARMTH_MIN, 10f)
        life.day()
        // Clothing 1 (worn down a day first or after), stone house 2.5, hearth 1.5
        assertEquals((10f - felt - 1f - 2.5f - 1.5f).coerceAtLeast(0f) * 15, s.need(id, Need.COLD), 0.1f)
        assertEquals((10f - felt) * 15, s.need(bare, Need.COLD), 1e-3f)
    }

    @Test
    fun `clothing wears out in two years`() {
        val id = s.person()
        s.humans.clothing[s.slot(id)] = 3f
        life.day()
        assertEquals(3f - 3f / 730, s.humans.clothing[s.slot(id)], 1e-5f)
    }

    @Test
    fun `company in the same block takes 15 off the social need`() {
        val a = s.person(tile = 0)
        val b = s.person(tile = 1)
        val alone = s.person(tile = 15)
        for (id in listOf(a, b, alone)) s.setNeed(id, Need.SOCIAL, 50f)
        s.trait(b, Trait.SOCIABILITY, 1f)
        life.day()
        assertEquals(40f, s.need(a, Need.SOCIAL))
        assertEquals(42.5f, s.need(b, Need.SOCIAL))
        assertEquals(55f, s.need(alone, Need.SOCIAL))
    }

    @Test
    fun `a full social need costs a little health`() {
        val id = s.person()
        s.setNeed(id, Need.SOCIAL, 100f)
        life.day()
        assertEquals(99.8f, s.humans.health[s.slot(id)], 1e-4f)
    }

    @Test
    fun `health comes back when no need is above 70 and there is no illness`() {
        val well = s.person()
        val needy = s.person()
        val sick = s.person()
        for (id in listOf(well, needy, sick)) s.humans.health[s.slot(id)] = 50f
        s.setNeed(needy, Need.HUNGER, 60f)
        s.humans.infection[s.slot(sick)] = 0
        life.day()
        assertEquals(52f, s.humans.health[s.slot(well)])
        assertEquals(50f, s.humans.health[s.slot(needy)])
        assertEquals(50f, s.humans.health[s.slot(sick)])
    }

    @Test
    fun `harm fades by a thirtieth a day`() {
        val id = s.person()
        val at = s.slot(id) * DeathCause.entries.size + DeathCause.VIOLENCE.ordinal
        s.humans.harm[at] = 30f
        life.day()
        assertEquals(29f, s.humans.harm[at], 1e-4f)
    }

    @Test
    fun `someone away takes neither thirst nor cold nor bad air`() {
        val id = s.person()
        s.humans.awayUntil[s.slot(id)] = 100
        s.tolerance(id, Tol.WARMTH_MIN, 10f)
        s.world.air = s.world.air.copy(oxygen = 0f, poison = 10f)
        s.setNeed(id, Need.THIRST, 100f)
        s.setNeed(id, Need.COLD, 100f)
        life.day()
        assertEquals(100f, s.humans.health[s.slot(id)])
        assertEquals(100f, s.need(id, Need.THIRST))
        assertTrue(s.need(id, Need.COLD) < 100f)
        assertEquals(14f, s.need(id, Need.HUNGER))
    }

    @Test
    fun `heat costs 6 a point, less in a home and least where someone can chill`() {
        val tree = chillTree()
        val life = Life(calmState(tree = tree))
        val s = life.s
        val tile = s.world.tiles / 2
        val town = s.addSettlement(home = tile)
        s.addHome(tile)
        val outside = s.person(tile = tile)
        val inside = s.person(tile = tile)
        val cooled = s.person(settlement = town.id, tile = tile)
        for (id in listOf(inside, cooled)) s.humans.home[s.slot(id)] = tile
        for (id in listOf(outside, inside, cooled)) s.tolerance(id, Tol.WARMTH_MAX, 1f)
        val smith = s.person(settlement = town.id, tile = tile)
        s.humans.known[s.slot(smith) * 6] = 1L
        life.calls.able += smith
        val warmth = game.perpetual.core.world.effectiveWarmth(s, tile)
        life.day()
        assertEquals(100f - 6 * (warmth - 1f) + 2, s.humans.health[s.slot(outside)], 0.01f)
        // The home cools 0.5, and with chill 2. Health comes back 2 a day after the harm
        assertEquals(100f - 6 * (warmth - 1f - 0.5f) + 2, s.humans.health[s.slot(inside)], 0.01f)
        assertEquals(100f - 6 * (warmth - 1f - 2f) + 2, s.humans.health[s.slot(cooled)], 0.01f)
    }

    @Test
    fun `poison of land and air costs health past what the body stands`() {
        val tile = s.world.tiles / 2
        s.world.taint[tile] = 50
        s.world.air = s.world.air.copy(poison = 4f)
        val id = s.person(tile = tile)
        s.tolerance(id, Tol.POISON_MAX, 3f)
        life.day()
        // Land 5 and air 4 against 3: 1.5 x 2 + 2 x 1; then 2 comes back
        assertEquals(100f - 3f - 2f + 2f, s.humans.health[s.slot(id)], 0.01f)
    }

    @Test
    fun `suffocation costs 10 and 10 a point below 3`() {
        s.world.air = s.world.air.copy(oxygen = 1f)
        val id = s.person()
        life.day()
        // 10 + 20 of harm, then 2 back
        assertEquals(72f, s.humans.health[s.slot(id)], 1e-4f)
    }
}
