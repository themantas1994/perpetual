package game.perpetual.app

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import game.perpetual.app.fake.FakeSession
import game.perpetual.core.contracts.SimState
import game.perpetual.core.fixtures.makeFullState
import game.perpetual.core.fixtures.stateHash
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun theAppStarts() {
        compose.onNodeWithText("Perpetual").assertIsDisplayed()
    }

    @Test
    fun theAppAsksForNoPermission() {
        val info = compose.activity.run { packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS) }
        // AndroidX adds this one, which only the app itself can hold. It keeps other apps out
        val own = "${info.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
        assertEquals(emptyList<String>(), info.requestedPermissions.orEmpty().filter { it != own })
    }

    @Test
    fun coreRunsOnThePhone() {
        assertNotNull("the game data is missing on API ${Build.VERSION.SDK_INT}", SimState::class.java.getResource("/tech-tree.json"))
        assertEquals(stateHash(makeFullState()), stateHash(makeFullState()))
        assertEquals(16, FakeSession().state.world.side)
    }
}
