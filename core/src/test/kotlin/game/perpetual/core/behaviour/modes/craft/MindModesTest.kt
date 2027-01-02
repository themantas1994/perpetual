package game.perpetual.core.behaviour.craft

import game.perpetual.core.contracts.Aid
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Need
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.ResourceTag
import game.perpetual.core.contracts.SiteType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MindModesTest {
    private fun CraftKit.sites(type: SiteType): List<Int> = (0 until s.world.tiles).filter { s.world.siteType[it].toInt() == type.ordinal }

    private fun CraftKit.skill(slot: Int, node: String, value: Int) {
        teachNode(slot, node)
        s.humans.skill[slot * s.tree.nodes.size + s.tree.node(node).index] = value.toByte()
    }

    private fun CraftKit.social(slot: Int) = s.humans.needs[slot * 5 + Need.SOCIAL.ordinal]

    private fun CraftKit.social(slot: Int, value: Float) {
        s.humans.needs[slot * 5 + Need.SOCIAL.ordinal] = value
    }

    private fun CraftKit.bond(a: Int, b: Int, strength: Float) =
        game.perpetual.core.humans.changeBond(s, s.humans.id[a], s.humans.id[b], strength)

    @Test
    fun `RECORD writes one record of the best skill in 10 over E days`() {
        val kit = CraftKit()
        val scribe = kit.person("write")
        kit.skill(scribe, "cordage", 40)
        kit.skill(scribe, "knots", 70)
        assertEquals(kit.home, kit.target(scribe, "write"))
        kit.days(4, scribe, "write", 2f)
        assertTrue(kit.s.records.isEmpty())
        kit.days(1, scribe, "write", 2f)
        val record = kit.s.records.single()
        assertEquals(kit.s.tree.node("knots").index, record.node)
        assertEquals(RecordMaterial.CLAY, record.material)
        assertEquals(kit.home, record.tile)
        assertEquals(kit.town.language, record.language)
        assertEquals(kit.s.humans.id[scribe], record.author)
        assertEquals(kit.s.tick, record.tick)
        assertEquals(100f, record.condition)
        assertTrue(kit.s.jobs.isEmpty())
    }

    @Test
    fun `RECORD drawings on stone hold only what can be seen`() {
        val kit = CraftKit()
        val painter = kit.person("draw")
        kit.skill(painter, "speech", 90)
        kit.skill(painter, "cordage", 30)
        kit.work(painter, "draw", 10f)
        val record = kit.s.records.single()
        assertEquals(kit.s.tree.node("cordage").index, record.node)
        assertEquals(RecordMaterial.STONE, record.material)
    }

    @Test
    fun `RECORD printing makes 5 copies`() {
        val kit = CraftKit()
        val printer = kit.person("print")
        kit.work(printer, "print", 10f)
        assertEquals(5, kit.s.records.size)
        assertTrue(kit.s.records.all { it.material == RecordMaterial.PRINT })
        assertEquals(5, kit.s.records.map { it.id }.toSet().size)
    }

    @Test
    fun `RECORD archives copy the most worn record to 100 and found a library`() {
        val kit = CraftKit()
        val keeper = kit.person("archive")
        fun record(tile: Int, condition: Float): Record {
            val record = Record(kit.s.nextId++, 0, tile, 0, RecordMaterial.CLAY, 1, 0, condition)
            kit.s.records += record
            return record
        }
        val far = record(kit.tile(30, 30), 1f)
        val worn = record(kit.home, 20f)
        val good = record(kit.home, 60f)
        kit.work(keeper, "archive", 10f)
        assertEquals(100f, worn.condition)
        assertEquals(60f, good.condition)
        assertEquals(1f, far.condition)
        assertEquals(1, kit.sites(SiteType.SCHOOL).size)
        // With the library a fifth more is done: 8 writer-days of 10 take 8.6 days of E 1
        kit.days(8, keeper, "archive", 1f)
        assertEquals(60f, good.condition)
        kit.days(1, keeper, "archive", 1f)
        assertEquals(100f, good.condition)
    }

    @Test
    fun `RECORD keeps to 4,000 records and never drops the last of a node`() {
        val kit = CraftKit()
        val scribe = kit.person("write")
        val only = Record(kit.s.nextId++, 5, kit.home, 0, RecordMaterial.CLAY, 1, 0, 1f)
        kit.s.records += only
        repeat(3999) {
            val condition = if (it == 100) 2f else 50f
            kit.s.records += Record(kit.s.nextId++, 6, kit.home, 0, RecordMaterial.CLAY, 1, 0, condition)
        }
        val worn = kit.s.records[101]
        kit.work(scribe, "write", 10f)
        assertEquals(4000, kit.s.records.size)
        assertTrue(only in kit.s.records)
        assertFalse(worn in kit.s.records)
    }

    @Test
    fun `LEDGER adds 5 percent times E to sharing and trade, at most half`() {
        val kit = CraftKit()
        val clerk = kit.person("count")
        val second = kit.person("count")
        kit.work(clerk, "count", 4f)
        assertEquals(0.2f, kit.town.aidToday[Aid.LEDGER.ordinal], 1e-5f)
        assertEquals(0f, kit.town.aidToday[Aid.CREDIT.ordinal])
        assertFalse(kit.canStart(second, "count"))
        kit.nextDay()
        kit.work(clerk, "count", 40f)
        assertEquals(0.5f, kit.town.aidToday[Aid.LEDGER.ordinal], 1e-5f)
    }

    @Test
    fun `LEDGER by lending speeds up building by a fifth`() {
        val kit = CraftKit()
        val banker = kit.person("lend")
        kit.work(banker, "lend", 2f)
        assertEquals(0.2f, kit.town.aidToday[Aid.CREDIT.ordinal], 1e-5f)
        assertEquals(0.1f, kit.town.aidToday[Aid.LEDGER.ordinal], 1e-5f)
    }

    @Test
    fun `LINK joins the settlements within 20 x E tiles for a month`() {
        val kit = CraftKit()
        val signaller = kit.person("flash")
        val second = kit.person("flash")
        kit.work(signaller, "flash", 2f)
        assertEquals(40f, kit.town.aidToday[Aid.LINK.ordinal], 1e-5f)
        assertFalse(kit.canStart(second, "flash"))
        kit.nextDay()
        assertEquals(40f, kit.town.aid[Aid.LINK.ordinal], 1e-5f)
        assertEquals(kit.s.tick + 30, kit.town.aidUntil[Aid.LINK.ordinal])
    }

    @Test
    fun `TALK teaches the one pupil with the strongest bond and keeps listeners company`() {
        val kit = CraftKit()
        val teacher = kit.person("talk")
        assertFalse(kit.canStart(teacher, "talk"))
        kit.nextDay()
        val stranger = kit.person()
        val friend = kit.person()
        val away = kit.person(at = kit.tile(24, 16))
        kit.bond(teacher, friend, 40f)
        listOf(stranger, friend, away).forEach { kit.social(it, 50f) }
        assertTrue(kit.canStart(teacher, "talk"))
        assertEquals(kit.s.humans.tile[teacher], kit.target(teacher, "talk"))
        kit.work(teacher, "talk")
        assertEquals(friend, kit.parts.taught.single().second)
        assertEquals(20f, kit.social(stranger))
        assertEquals(20f, kit.social(friend))
        assertEquals(50f, kit.social(away))
    }

    @Test
    fun `TALK takes children first and teaches nobody twice a day`() {
        val kit = CraftKit()
        val teacher = kit.person("talk")
        val grown = kit.person()
        val child = kit.person()
        kit.s.humans.bornTick[child] = kit.s.tick - 8 * 365
        kit.bond(teacher, grown, 90f)
        kit.work(teacher, "talk")
        kit.work(teacher, "talk")
        kit.work(teacher, "talk")
        assertEquals(listOf(child, grown), kit.parts.taught.map { it.second })
        assertFalse(kit.canStart(teacher, "talk"))
    }

    @Test
    fun `TALK by signs teaches only what can be seen`() {
        val kit = CraftKit()
        val teacher = kit.person("signal")
        kit.teachNode(teacher, "speech")
        kit.teachNode(teacher, "gestures")
        kit.person().also { kit.teachNode(it, "gestures") }
        kit.work(teacher, "signal")
        assertTrue(kit.parts.taught.isEmpty()) { "speech cannot be seen" }
    }

    @Test
    fun `CLASS teaches up to 5 x E pupils at once, and a fifth more in a school`() {
        val kit = CraftKit()
        val teacher = kit.person("school")
        repeat(40) { kit.person() }
        kit.work(teacher, "school", 2f)
        assertEquals(10, kit.parts.taught.size)
        assertEquals(1, kit.sites(SiteType.SCHOOL).size)
        kit.nextDay()
        kit.parts.taught.clear()
        kit.work(teacher, "school", 2f)
        assertEquals(12, kit.parts.taught.size)
        assertEquals(12, kit.parts.taught.map { it.second }.toSet().size)
    }

    @Test
    fun `BROADCAST teaches each who can read with a chance of 0_2 percent times E`() {
        val kit = CraftKit()
        val editor = kit.person("publish")
        kit.teachNode(editor, "gestures")
        val readers = IntArray(10) { kit.person().also { slot -> kit.teachNode(slot, "writing") } }
        val linked = kit.person("flash")
        val unread = kit.person()
        kit.work(editor, "publish", 500f)
        assertEquals((readers.toList() + linked).toSet(), kit.parts.learned.map { it.first }.toSet())
        assertEquals(11, kit.parts.learned.size)
        assertFalse(kit.parts.learned.any { it.first == unread })
    }

    @Test
    fun `BROADCAST reaches about as many as its chance says, and is sent once a day`() {
        val kit = CraftKit(side = 64)
        val editor = kit.person("publish")
        kit.teachNode(editor, "gestures")
        val second = kit.person("publish")
        repeat(1000) { kit.person().also { slot -> kit.teachNode(slot, "writing") } }
        val known = kit.s.humans.known.copyOf()
        var learned = 0
        repeat(100) {
            kit.nextDay()
            kit.parts.learned.clear()
            kit.work(editor, "publish", 2f)
            assertFalse(kit.canStart(second, "publish"))
            learned += kit.parts.learned.size
            known.copyInto(kit.s.humans.known)
        }
        // 1,000 who can read, 100 days, 0.4 percent
        assertTrue(learned in 330..470) { "$learned, about 400 expected" }
    }

    @Test
    fun `STUDY adds E study days`() {
        val kit = CraftKit()
        val scholar = kit.person("calculate", of = null)
        assertTrue(kit.canStart(scholar, "calculate"))
        assertEquals(kit.s.humans.tile[scholar], kit.target(scholar, "calculate"))
        kit.work(scholar, "calculate", 3f)
        kit.work(scholar, "calculate", 1.5f)
        assertEquals(4.5f, kit.s.humans.studyDays[scholar], 1e-5f)
    }

    @Test
    fun `COMPUTE studies twice as much and adds E of machine power`() {
        val kit = CraftKit()
        val programmer = kit.person("compute")
        kit.work(programmer, "compute", 3f)
        assertEquals(6f, kit.s.humans.studyDays[programmer], 1e-5f)
        assertEquals(3f, kit.town.aidToday[Aid.MACHINES.ordinal], 1e-5f)
    }

    /** The day of [action] on which [pupil] is taught, from 1 to [most], or 0 if they never are. */
    private fun CraftKit.dayReached(teacher: Int, pupil: Int, action: String, most: Int = 5): Int {
        for (day in 1..most) {
            nextDay()
            work(teacher, action)
            if (parts.taught.any { it.second == pupil }) return day
        }
        return 0
    }

    private fun CraftKit.age(slot: Int, years: Int) {
        s.humans.bornTick[slot] = s.tick - years * 365
    }

    @Test
    fun `TALK reaches the one who can learn behind 40 who know it all`() {
        val kit = CraftKit()
        val teacher = kit.person("talk")
        repeat(40) { kit.person("talk") }
        val learner = kit.person()
        assertTrue(kit.dayReached(teacher, learner, "talk") > 0)
    }

    @Test
    fun `TALK reaches a pupil in the next cell behind a full cell of people who know it all`() {
        val kit = CraftKit()
        val teacher = kit.person("talk")
        repeat(40) { kit.person("talk") }
        val learner = kit.person(at = kit.tile(15, 16))
        assertTrue(kit.dayReached(teacher, learner, "talk") > 0)
    }

    @Test
    fun `CLASS reaches the one who can learn behind 60 who know it all`() {
        val kit = CraftKit()
        val teacher = kit.person("school")
        repeat(60) { kit.person("school") }
        val learner = kit.person()
        assertTrue(kit.dayReached(teacher, learner, "school") > 0)
    }

    @Test
    fun `TALK passes over infants, who are too young for any node`() {
        val kit = CraftKit()
        val teacher = kit.person("talk")
        repeat(4) { kit.age(kit.person(), 1) }
        val learner = kit.person()
        kit.work(teacher, "talk")
        assertEquals(listOf(learner), kit.parts.taught.map { it.second })
    }

    @Test
    fun `TALK goes on past children who can learn nothing more`() {
        val kit = CraftKit()
        val teacher = kit.person("talk")
        repeat(4) { kit.age(kit.person("talk"), 8) }
        val learner = kit.person()
        kit.work(teacher, "talk")
        assertEquals(listOf(learner), kit.parts.taught.map { it.second })
    }

    @Test
    fun `TALK finds the bonded pupil in a crowd of 100`() {
        val kit = CraftKit()
        val teacher = kit.person("talk")
        repeat(99) { kit.person() }
        val friend = kit.person()
        kit.bond(teacher, friend, 40f)
        kit.work(teacher, "talk")
        assertEquals(friend, kit.parts.taught.single().second)
    }

    @Test
    fun `CLASS teaches nobody under 2 years`() {
        val kit = CraftKit()
        val teacher = kit.person("school")
        val infant = kit.person()
        kit.age(infant, 1)
        assertFalse(kit.canStart(teacher, "school"))
        kit.work(teacher, "school")
        assertTrue(kit.parts.taught.isEmpty())
    }

    @Test
    fun `RECORD is digital only when written by one who computes, where power is in reach`() {
        val always = mapOf(
            "draw" to RecordMaterial.STONE,
            "makePaper" to RecordMaterial.PAPER,
            "stamp" to RecordMaterial.PRINT,
            "typeset" to RecordMaterial.PRINT,
            "print" to RecordMaterial.PRINT,
            "photograph" to RecordMaterial.PRINT,
        )
        // Reach is 5: power at 6 tiles is out of it
        for (away in listOf(6, 3)) {
            val written = if (away == 3) RecordMaterial.DIGITAL else RecordMaterial.CLAY
            for ((action, material) in always + ("write" to written)) {
                val kit = CraftKit()
                kit.ctx.resources.distances[ResourceTag.POWER] = away
                val scribe = kit.person(action, "compute")
                kit.work(scribe, action, 10f)
                assertEquals(setOf(material), kit.s.records.map { it.material }.toSet(), "$action with power $away tiles off")
            }
        }
    }

    @Test
    fun `RECORD of one who computes but has no power is on paper if they know it`() {
        val kit = CraftKit()
        val scribe = kit.person("write", "compute", "makePaper")
        kit.work(scribe, "write", 10f)
        assertEquals(RecordMaterial.PAPER, kit.s.records.single().material)
    }

    @Test
    fun `two sets of rules do not share what they count`() {
        val one = CraftKit()
        val two = CraftKit()
        one.work(one.person("flash"), "flash")
        assertTrue(two.canStart(two.person("flash"), "flash"))
    }
}
