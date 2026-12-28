package game.perpetual.app.session

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Spec 9.6 for the activity: leaving saves and pauses, coming back goes on paused. A turn or resize of the screen, for which
 * [changingConfigurations] is true, is not leaving.
 */
class SessionLifecycle(private val session: ThreadedSimSession, private val changingConfigurations: () -> Boolean) :
    DefaultLifecycleObserver {
    override fun onStart(owner: LifecycleOwner) = session.resume()

    override fun onStop(owner: LifecycleOwner) {
        if (!changingConfigurations()) session.stop()
    }
}
