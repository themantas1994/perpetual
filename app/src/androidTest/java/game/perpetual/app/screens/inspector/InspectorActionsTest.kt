package game.perpetual.app.screens.inspector

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.fake.FakeSettings
import game.perpetual.app.screens.fill
import game.perpetual.app.settings.Settings
import game.perpetual.app.ui.LocalPerpetuals
import game.perpetual.core.contracts.Command
import game.perpetual.core.contracts.CommandResult
import game.perpetual.core.contracts.DeathCause
import game.perpetual.core.contracts.EventKind
import game.perpetual.core.contracts.Good
import game.perpetual.core.contracts.Memory
import game.perpetual.core.contracts.Record
import game.perpetual.core.contracts.RecordMaterial
import game.perpetual.core.contracts.Ref
import game.perpetual.core.contracts.Refusal
import game.perpetual.core.contracts.Settlement
import game.perpetual.core.contracts.SimEvent
import game.perpetual.core.contracts.Soul
import game.perpetual.core.fixtures.makeHuman
import game.perpetual.core.inspect.describe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val MAP = "map"

@RunWith(AndroidJUnit4::class)
class InspectorActionsTest {
    @get:Rule
    val compose = createComposeRule()

    private val session = FakeSession()
    private val follower = Follower()
    private var chronicle: SimEvent? = null
    private var givenTo: Int? = null
    private var perpetuals = true

    private fun show(
        ref: Ref,
        settings: Settings = Settings(),
        fontScale: Float = 1f,
        width: Int? = null,
        place: (@Composable () -> Unit) -> Unit = { compose.setContent(it) },
    ) {
        session.inspect.value = describe(session.state, ref)
        val hooks = InspectorHooks(FakeSettings(settings), follower, onGive = { givenTo = it }, onChronicle = { chronicle = it })
        place {
            val density = LocalDensity.current.density
            CompositionLocalProvider(
                LocalInspectorHooks provides hooks,
                LocalPerpetuals provides perpetuals,
                LocalDensity provides Density(density, fontScale),
            ) {
                MaterialTheme {
                    Box(if (width == null) Modifier else Modifier.width(width.dp)) { InspectorSheet(session) {} }
                }
            }
        }
    }

    private fun scrollTo(text: String) {
        compose.onNodeWithTag(INSPECTOR_LIST).performScrollToNode(hasText(text))
    }

    private fun tapInList(text: String) {
        scrollTo(text)
        compose.onNodeWithText(text).performClick()
    }

    private fun slide(field: String, value: Float) {
        compose.onNodeWithTag(fieldTag(field)).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
    }

    private fun apply() = compose.onNodeWithText("Apply").performScrollTo().performClick()

    private inline fun <reified T : Command> sent(): T = session.sent.single() as T

    @Test
    fun aPersonCanBeHealedAndMadeAPerpetual() {
        val id = session.state.makeHuman()
        show(Ref.Human(id))

        tapInList("Heal")
        tapInList("Make Perpetual")

        assertEquals(id, (session.sent[0] as Command.Heal).id)
        assertEquals(true, (session.sent[1] as Command.SetPerpetual).value)
    }

    @Test
    fun endingALifeAsksFirst() {
        val id = session.state.makeHuman()
        show(Ref.Human(id))

        tapInList("End life")
        compose.onNodeWithText("End the life of Person $id?").assertIsDisplayed()
        assertTrue(session.sent.isEmpty())
        compose.onNodeWithText("Yes").performClick()

        assertEquals(id, sent<Command.Kill>().id)
    }

    @Test
    fun endingALifeDoesNotAskWhenTheSettingIsOff() {
        show(Ref.Human(session.state.makeHuman()), Settings(confirmEndLife = false))

        tapInList("End life")

        sent<Command.Kill>()
    }

    @Test
    fun takingASoulAwayAsksFirstAndCanBeCancelled() {
        val id = session.state.makeHuman()
        session.state.souls += soul(900)
        session.state.humans.soul[session.state.humans.slotOf(id)] = 900
        show(Ref.Human(id))

        compose.onNodeWithContentDescription("Perpetual").assertIsDisplayed()
        tapInList("Remove Perpetual")
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(session.sent.isEmpty())
        tapInList("Remove Perpetual")
        compose.onNodeWithText("Yes").performClick()

        assertEquals(false, sent<Command.SetPerpetual>().value)
    }

    @Test
    fun theStarPinsAndFollows() {
        val id = session.state.makeHuman()
        show(Ref.Human(id))

        compose.onNodeWithContentDescription("Follow").performClick()

        assertTrue("pin $id true" in session.calls)
        assertEquals(id, follower.followed)
    }

    @Test
    fun aRefusedStarSaysWhy() {
        session.canPin = false
        show(Ref.Human(session.state.makeHuman()))

        compose.onNodeWithContentDescription("Follow").performClick()

        compose.onNodeWithText("You follow 20 living people already.").assertIsDisplayed()
        assertEquals(-1, follower.followed)
    }

    @Test
    fun aMemoryCanBeDeletedAndASkillForgotten() {
        val id = session.state.makeHuman()
        session.state.minds.getValue(id).memories += Memory(1, EventKind.JOURNEY, -1, 0, null, 10, 30f)
        session.state.humans.known[session.state.humans.slotOf(id) * 6] = 1L
        show(Ref.Human(id))

        compose.onNodeWithText("Mind").performClick()
        tapInList("Delete memory")
        compose.onNodeWithText("Skills").performClick()
        compose.onNodeWithTag(INSPECTOR_LIST).performScrollToNode(hasContentDescription("Forget Gestures"))
        compose.onNodeWithContentDescription("Forget Gestures").performClick()

        assertEquals(0, (session.sent[0] as Command.EditMemory).index)
        assertEquals(0, (session.sent[1] as Command.ForgetNode).node)
    }

    @Test
    fun givingKnowledgeOpensTheTechTreeForThePerson() {
        val id = session.state.makeHuman()
        show(Ref.Human(id))

        tapInList("Give knowledge")

        assertEquals(id, givenTo)
    }

    @Test
    fun withoutPerpetualsNothingIsSaidOfThem() {
        perpetuals = false
        show(Ref.Human(session.state.makeHuman()))

        scrollTo("End life")
        compose.onNodeWithText("Make Perpetual").assertDoesNotExist()
    }

    @Test
    fun aPersonIsEditedAndARefusalKeepsTheForm() {
        val id = session.state.makeHuman()
        session.result = CommandResult.Refused(Refusal.NAME_EMPTY)
        show(Ref.Human(id))

        compose.onNodeWithContentDescription("Edit").performClick()
        compose.onNodeWithTag(fieldTag("name")).performScrollTo().fill("  ")
        slide("health", 40f)
        apply()

        val command = sent<Command.EditHuman>()
        assertEquals("  ", command.patch.name)
        assertEquals(40f, command.patch.health)
        compose.onNodeWithTag(INSPECTOR_FORM).assertIsDisplayed()

        session.result = CommandResult.Ok()
        apply()

        compose.onNodeWithTag(INSPECTOR_FORM).assertDoesNotExist()
    }

    @Test
    fun anAnimalIsEditedAndRemoved() {
        val animals = session.state.animals
        session.state.animalSpecies += deer()
        animals.add(77)
        show(Ref.Animal(77))

        compose.onNodeWithContentDescription("Edit").performClick()
        slide("energy", 55f)
        apply()
        tapInList("Remove animal")

        assertEquals(55f, (session.sent[0] as Command.EditAnimal).patch.energy)
        assertEquals(77, (session.sent[1] as Command.RemoveAnimal).id)
    }

    @Test
    fun aSettlementIsEdited() {
        session.state.settlements += Settlement(5, "Riverside", 0, 0, -1, 0, 0, FloatArray(Good.entries.size), false, 0f, 10f)
        show(Ref.Settlement(5))

        compose.onNodeWithContentDescription("Edit").performClick()
        compose.onNodeWithTag(fieldTag("goodFOOD")).performScrollTo().fill("12")
        apply()

        assertEquals(12f, sent<Command.EditSettlement>().patch.stock[Good.FOOD])
    }

    @Test
    fun theGroundIsEditedOnlyWithTileEditing() {
        show(Ref.Tile(0), Settings(tileEditing = true))

        tapInList("Edit ground")
        slide("moisture", 60f)
        compose.onNodeWithText("Hold the values I move, or all three if I move none").performScrollTo().performClick()
        apply()

        val command = sent<Command.EditTile>()
        assertEquals(60, command.moisture)
        assertEquals(true, command.hold)
    }

    @Test
    fun aRotationKeepsTheFormAndWhatWasTyped() {
        val tester = StateRestorationTester(compose)
        show(Ref.Human(session.state.makeHuman())) { tester.setContent(it) }
        compose.onNodeWithContentDescription("Edit").performClick()
        compose.onNodeWithTag(fieldTag("name")).performScrollTo().fill("Ona")

        tester.emulateSavedInstanceStateRestore()

        apply()
        assertEquals("Ona", sent<Command.EditHuman>().patch.name)
    }

    @Test
    fun withoutTheSettingThereIsNoGroundForm() {
        show(Ref.Tile(0))

        scrollTo("Edit building")

        compose.onNodeWithText("Edit ground").assertDoesNotExist()
        compose.onNodeWithText("Edit water").assertDoesNotExist()
    }

    @Test
    fun aRecordIsDestroyedAndAWaitingSoulRemovedAfterAsking() {
        session.state.records += Record(40, 1, 0, 0, RecordMaterial.CLAY, -1, 0, 60f)
        session.state.souls += soul(900)
        session.state.soulQueue.add(900)
        show(Ref.Record(40))
        compose.onNode(hasText("Speech") and isHeading()).assertIsDisplayed()
        tapInList("Destroy record")

        compose.runOnIdle { session.inspect.value = describe(session.state, Ref.Soul(900)) }
        tapInList("Remove soul")
        compose.onNodeWithText("Yes").performClick()

        assertEquals(40, (session.sent[0] as Command.RemoveRecord).id)
        assertEquals(900, (session.sent[1] as Command.RemoveSoul).soul)
    }

    @Test
    fun whatIsGoneOffersOnlyTheChronicle() {
        val id = session.state.makeHuman()
        val death = SimEvent(0, EventKind.DEATH, actor = id, keep = true)
        session.state.chronicle += death
        val seen = describe(session.state, Ref.Human(id))
        session.state.humans.remove(session.state.humans.slotOf(id))
        show(Ref.Human(id))
        // As the session keeps the last facts of what is gone
        compose.runOnIdle {
            session.inspect.value = game.perpetual.core.contracts.InspectView(seen.ref, seen.title, seen.sections, gone = true)
        }

        compose.onNodeWithText("Gone").assertIsDisplayed()
        compose.onNodeWithContentDescription("Edit").assertDoesNotExist()
        compose.onNodeWithText("Heal").assertDoesNotExist()
        tapInList("In the chronicle")

        assertEquals(death, chronicle)
    }

    @Test
    fun atTwiceTheTextSizeOnAPhoneTheHeaderAndActionsCanBeReached() {
        val id = session.state.makeHuman()
        show(Ref.Human(id), fontScale = 2f, width = 360)

        compose.onNodeWithText("Person $id").assertIsDisplayed()
        compose.onNodeWithContentDescription("Follow").assertIsDisplayed()
        compose.onNodeWithContentDescription("Edit").assertIsDisplayed()
        compose.onNodeWithText("Close").assertIsDisplayed()
        tapInList("End life")
        compose.onNodeWithText("Yes").assertIsDisplayed()
    }

    @Test
    fun aDragOnTheMapStopsFollowing() {
        follower.follow(3)
        compose.setContent { Box(Modifier.size(300.dp).testTag(MAP).stopsFollowing(follower)) { Box(Modifier.fillMaxSize()) } }

        compose.onNode(hasTestTag(MAP)).performClick()
        assertEquals(3, follower.followed)
        compose.onNodeWithTag(MAP).performTouchInput { swipeLeft() }

        assertEquals(-1, follower.followed)
    }

    private fun deer() = game.perpetual.core.contracts.AnimalSpecies(
        0, "Deer", -1, IntArray(0), IntArray(0), 5f, 2f, 3, 1, 200, 300, 4000, game.perpetual.core.contracts.Habitat.LAND, false, 0.1f,
        FloatArray(5),
    )

    private fun soul(id: Int) = Soul(
        id, "Ama", 0, arrayListOf(game.perpetual.core.contracts.PastLife("Ama", 0, 0, 0, DeathCause.AGE)), arrayListOf(), arrayListOf(),
        IntArray(0), LongArray(6), ByteArray(session.state.tree.nodes.size), 0, ByteArray(18), ByteArray(18), ShortArray(10),
        ShortArray(17),
    )
}
