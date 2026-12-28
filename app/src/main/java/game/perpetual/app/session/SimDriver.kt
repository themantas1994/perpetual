package game.perpetual.app.session

import game.perpetual.core.contracts.Log
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Runs the session's work, one thing at a time. The app uses [SimThread]; a test may drive the session by hand. */
interface SimDriver {
    /** Calls [turn] after each batch of tasks, and again when the nanoseconds that it returned have passed. */
    fun start(turn: () -> Long)

    /** False if the driver is closed and [task] will never run. */
    fun post(task: () -> Unit): Boolean

    /** The tasks that were taken before still run. */
    fun close()
}

/** The thread `sim` of spec 9.4. */
class SimThread(private val log: Log? = null) : SimDriver {
    private val queue = LinkedBlockingQueue<() -> Unit>()
    private var closed = false

    /** Read and written by the thread alone. */
    private var running = true

    override fun start(turn: () -> Long) {
        Thread({ loop(turn) }, "sim").start()
    }

    @Synchronized
    override fun post(task: () -> Unit): Boolean {
        if (!closed) queue.put(task)
        return !closed
    }

    @Synchronized
    override fun close() {
        if (closed) return
        queue.put { running = false }
        closed = true
    }

    private fun loop(turn: () -> Long) {
        val batch = ArrayList<() -> Unit>()
        var wait = 0L
        while (running) {
            val first = when (wait) {
                0L -> queue.poll()
                Long.MAX_VALUE -> queue.take()
                else -> queue.poll(wait, TimeUnit.NANOSECONDS)
            }
            if (first != null) {
                batch.add(first)
                // Only what is there now, so that a stream of tasks cannot hold up the ticks
                queue.drainTo(batch)
                for (task in batch) safely { task() }
                batch.clear()
            }
            if (running) {
                // A turn that throws is not tried again at once
                wait = AFTER_FAULT
                safely { wait = turn() }
            }
        }
    }

    private inline fun safely(body: () -> Unit) {
        try {
            body()
        } catch (e: Throwable) {
            log?.error("the simulation thread caught a fault", e)
        }
    }

    private companion object {
        const val AFTER_FAULT = 1_000_000_000L
    }
}
