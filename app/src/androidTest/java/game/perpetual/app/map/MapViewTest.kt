package game.perpetual.app.map

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipe
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.fake.FakeSession
import game.perpetual.app.settings.Palette
import game.perpetual.core.contracts.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** What needs a phone: real fingers through Compose, and the graphics chip. The rules of the gestures are in `MapGesturesTest`. */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class MapViewTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val session = FakeSession()
    private val camera = MapCamera()
    private val taps = ArrayList<Int>()
    private val longPresses = ArrayList<Int>()
    private val strokes = ArrayList<IntArray>()
    private var tool by mutableStateOf(MapTool.LOOK)
    private var palette by mutableStateOf(Palette.DEFAULT)

    @Before
    fun showTheMap() {
        session.latest.set(coloured())
        compose.setContent {
            MapView(
                session = session,
                camera = camera,
                tool = tool,
                brush = 1,
                reduceMotion = true,
                onTap = { taps += it },
                onLongPress = { longPresses += it },
                onStroke = { strokes += it },
                modifier = Modifier.fillMaxSize().testTag("map"),
                palette = palette,
            )
        }
        compose.waitUntil(LONG) { camera.view != null }
    }

    /** Every tile has a colour that says where it is: red grows to the right, green downwards. */
    private fun coloured() = Snapshot(256).apply { for (i in tileColour.indices) tileColour[i] = Color.rgb(i % 256, i / 256, 90) }

    private val map get() = compose.onNodeWithTag("map")
    private val scale get() = camera.view!!.scale

    private fun use(tool: MapTool) {
        this.tool = tool
        compose.waitForIdle()
    }

    // T-UI-2: a pinch never paints

    @Test
    fun aPinchWithThePaintToolZoomsAndPaintsNothing() {
        use(MapTool.PAINT)
        val before = scale
        map.performTouchInput {
            pinch(center - Offset(60f, 0f), center - Offset(300f, 0f), center + Offset(60f, 0f), center + Offset(300f, 0f))
        }
        compose.waitForIdle()
        assertTrue("the zoom went from $before to $scale", scale > before * 2)
        assertNothingHappened()
    }

    @Test
    fun aPinchWhoseSecondFingerComesLatePaintsNothing() {
        use(MapTool.PAINT)
        val before = scale
        map.performTouchInput {
            down(0, center)
            moveTo(0, center - Offset(100f, 0f), delayMillis = 60)
            advanceEventTime(60)
            down(1, center + Offset(100f, 0f))
            repeat(10) {
                updatePointerBy(0, Offset(-20f, 0f))
                updatePointerBy(1, Offset(20f, 0f))
                move()
            }
            up(1)
            moveBy(0, Offset(0f, 100f))
            up(0)
        }
        compose.waitForIdle()
        assertTrue("the zoom went from $before to $scale", scale > before)
        assertNothingHappened()
    }

    private fun assertNothingHappened() {
        assertEquals(0, strokes.size)
        assertEquals(emptyList<Int>(), taps + longPresses)
    }

    // The other gestures reach the rules

    @Test
    fun aDragWithThePaintToolIsOneStroke() {
        use(MapTool.PAINT)
        val before = camera.centre
        val from = camera.centre
        map.performTouchInput { swipe(center, center + Offset(300f, 0f), durationMillis = 400) }
        compose.waitForIdle()
        assertEquals(1, strokes.size)
        assertTrue(from in strokes.single())
        assertTrue(strokes.single().size > 30)
        assertEquals(before, camera.centre)
    }

    @Test
    fun aTapALongPressAndADoubleTap() {
        map.performTouchInput { click(center) }
        compose.waitUntil(LONG) { taps.isNotEmpty() }
        assertEquals(listOf(camera.centre), taps)

        map.performTouchInput { longClick(center) }
        compose.waitForIdle()
        assertEquals(listOf(camera.centre), longPresses)

        val before = scale
        map.performTouchInput { doubleClick(center) }
        compose.waitForIdle()
        assertEquals(before * 2, scale, 0.01f)
        assertEquals(1, taps.size)
    }

    @Test
    fun theMouseAndTheArrowKeysMoveTheMap() {
        use(MapTool.PAINT)
        map.performTouchInput { click(center) } // gives the map the focus
        compose.waitForIdle()
        strokes.clear()

        val start = camera.view!!
        map.performKeyInput { pressKey(Key.DirectionRight) }
        compose.waitForIdle()
        assertTrue(camera.view!!.x > start.x)

        map.performMouseInput {
            moveTo(center)
            press(MouseButton.Secondary)
            moveBy(Offset(0f, -200f))
            release(MouseButton.Secondary)
        }
        compose.waitForIdle()
        assertTrue(camera.view!!.y > start.y)

        map.performMouseInput {
            moveTo(center)
            scroll(-3f)
        }
        compose.waitForIdle()
        assertTrue(camera.view!!.scale > start.scale)
        assertEquals(0, strokes.size)
    }

    // The picture

    @Test
    fun aLostContextRecovers() {
        waitForThePicture()
        val before = surface().renderer.starts

        // Away from the screen the graphics chip gives the context back, with every texture and program in it
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        compose.waitUntil(LONG) { surface().renderer.starts > before }
        waitForThePicture()
    }

    @Test
    fun theColourBlindPaletteRecoloursTheGroundAsTheFormulaSays() {
        waitForThePicture()
        palette = Palette.COLOUR_BLIND_SAFE
        compose.waitForIdle()
        waitForThePicture(::safeColour)
    }

    @Test
    fun aNewSnapshotIsDrawnWithItsPeople() {
        waitForThePicture()
        val s = Snapshot(256)
        s.tick = 1
        s.tileColour.fill(Color.rgb(20, 40, 60))
        s.humanCount = 40
        for (i in 0 until s.humanCount) {
            s.humanId[i] = i + 1
            s.humanTile[i] = camera.centre + i % 8 + i / 8 * 256
        }
        session.latest.set(s)
        compose.waitUntil(LONG) {
            val picture = picture()
            val middle = picture.width / 2 + picture.height / 2 * picture.width
            val pixels = IntArray(picture.width * picture.height).also {
                picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height)
            }
            near(pixels[0], Color.rgb(20, 40, 60)) && (middle..middle + 60).any { !near(pixels[it], Color.rgb(20, 40, 60)) }
        }
    }

    /** Waits until the pixels at nine places have the colours of the tiles that the camera says are there. */
    private fun waitForThePicture(shown: (Int) -> Int = { it }) {
        var problem: String? = "never drawn"
        try {
            compose.waitUntil(LONG) {
                val picture = picture()
                problem = null
                for (x in listOf(0.1f, 0.5f, 0.9f)) {
                    for (y in listOf(0.1f, 0.5f, 0.9f)) {
                        val px = (picture.width * x).toInt()
                        val py = (picture.height * y).toInt()
                        val tile = camera.tileAt(px + 0.5f, py + 0.5f)
                        val expected = shown(Color.rgb(tile % 256, tile / 256, 90))
                        val found = picture.getPixel(px, py)
                        if (!near(expected, found)) {
                            problem =
                                "at $px, $py: ${Integer.toHexString(found)}, not ${Integer.toHexString(expected)}"
                        }
                    }
                }
                problem == null
            }
        } catch (e: Throwable) {
            throw AssertionError(problem, e)
        }
    }

    private fun near(a: Int, b: Int) =
        abs(Color.red(a) - Color.red(b)) <= 3 && abs(Color.green(a) - Color.green(b)) <= 3 && abs(Color.blue(a) - Color.blue(b)) <= 3

    /** What the map shows now, or black if nothing was drawn yet. */
    private fun picture(): Bitmap {
        val surface = surface()
        val bitmap = Bitmap.createBitmap(surface.width, surface.height, Bitmap.Config.ARGB_8888)
        val done = CountDownLatch(1)
        if (surface.holder.surface.isValid) {
            PixelCopy.request(surface, bitmap, { done.countDown() }, Handler(Looper.getMainLooper()))
            assertTrue(done.await(5, TimeUnit.SECONDS))
        }
        return bitmap
    }

    private fun surface(): MapSurface {
        fun find(v: View): MapSurface? =
            v as? MapSurface ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
        val found = find(compose.activity.window.decorView)
        assertNotNull(found)
        return found!!
    }

    private companion object {
        const val LONG = 20_000L
    }
}
