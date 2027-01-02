package game.perpetual.app.screens.inspector

import game.perpetual.app.map.MapCamera
import game.perpetual.core.contracts.Snapshot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FollowerTest {
    private val snapshot = Snapshot(16).apply {
        humanCount = 2
        humanId[0] = 5
        humanTile[0] = 20
        humanId[1] = 9
        humanTile[1] = 200
    }
    private val camera = MapCamera()
    private val follower = Follower()

    @Test
    fun `the camera goes to the followed person, wherever they are now`() {
        follower.follow(9)
        follower.update(snapshot, camera)
        assertEquals(200, camera.centre)

        snapshot.humanTile[1] = 201
        follower.update(snapshot, camera)

        assertEquals(201, camera.centre)
    }

    @Test
    fun `following ends when the person is gone`() {
        follower.follow(9)
        snapshot.humanCount = 1

        follower.update(snapshot, camera)

        assertEquals(-1, follower.followed)
        assertEquals(0, camera.centre)
    }

    @Test
    fun `nobody is followed after stop`() {
        follower.follow(9)
        follower.stop()

        follower.update(snapshot, camera)

        assertEquals(0, camera.centre)
    }
}
