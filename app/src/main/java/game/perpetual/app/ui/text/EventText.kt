package game.perpetual.app.ui.text

import android.content.res.Resources
import game.perpetual.core.contracts.SimEvent

// Stub until B15: the name of the kind instead of a sentence

/** A chronicle entry as a sentence. */
fun eventText(res: Resources, e: SimEvent): String = e.kind.name

/** A memory as a sentence. The actor is the person who remembers. */
fun memoryText(res: Resources, e: SimEvent): String = e.kind.name
