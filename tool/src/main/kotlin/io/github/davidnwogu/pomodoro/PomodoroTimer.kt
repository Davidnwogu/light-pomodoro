package io.github.davidnwogu.pomodoro

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class PomodoroAction { START_FOCUS, START_BREAK, SKIP_BREAK, STOP, DISMISS, RESET }

/** The one alarm the tool ever has: the end of the running interval. */
interface IntervalAlarm {
    /** Replaces any earlier alarm. False if the phone refused it. */
    fun schedule(atMs: Long, title: String, text: String): Boolean

    /** Drops a pending alarm and dismisses one that is already showing. */
    fun cancel()
}

/** Keeps the cycle, its saved copy and the alarm in step. */
class PomodoroTimer(
    private val store: CycleStore,
    private val alarm: IntervalAlarm,
    private val now: () -> Long,
) {
    private val mutex = Mutex()
    private var cycle: PomodoroCycle? = null

    /** Whether the running interval has an alarm behind it. */
    var alarmRefused = false
        private set

    /** The cycle as of now, loading it on first use. */
    suspend fun current(): PomodoroCycle = mutex.withLock { catchUp() }

    /**
     * Call when the tool comes to the front. Also puts the alarm right, in case the process died
     * between saving and scheduling, or Android dropped the alarm (it does on a force stop).
     */
    suspend fun resume(): PomodoroCycle = mutex.withLock {
        val current = catchUp()
        when {
            current.isRunning -> scheduleEnd(current)
            !current.isAlerting -> alarm.cancel()
        }
        current
    }

    suspend fun perform(action: PomodoroAction): PomodoroCycle = withContext(NonCancellable) {
        // Not cancellable: leaving the tool right after a tap must not lose half of it.
        mutex.withLock { performLocked(action) }
    }

    private suspend fun performLocked(action: PomodoroAction): PomodoroCycle {
        // Catch up first, so an interval that just reached zero counts before the action.
        val before = catchUp()
        val after = when (action) {
            PomodoroAction.START_FOCUS -> before.startFocus(now())
            PomodoroAction.START_BREAK -> before.startBreak(now())
            PomodoroAction.SKIP_BREAK -> before.skipBreak()
            PomodoroAction.STOP -> before.stopFocus()
            PomodoroAction.DISMISS -> before.dismissAlert()
            PomodoroAction.RESET -> before.reset()
        }
        if (after != before) {
            // Saved before the alarm is touched: a crash in between is repaired by resume().
            save(after)
            alarm.cancel()
            alarmRefused = false
            if (after.isRunning) scheduleEnd(after)
        }
        return after
    }

    private suspend fun catchUp(): PomodoroCycle {
        val loaded = cycle ?: store.load().also { cycle = it }
        val advanced = loaded.advance(now())
        if (advanced != loaded) save(advanced)
        return advanced
    }

    private suspend fun save(next: PomodoroCycle) {
        store.save(next)
        cycle = next
    }

    private fun scheduleEnd(running: PomodoroCycle) {
        val message = AlertMessage.forEndOf(running)
        alarmRefused = !alarm.schedule(running.endsAtMs, message.title, message.text)
    }
}

data class AlertMessage(val title: String, val text: String) {
    companion object {
        fun forEndOf(running: PomodoroCycle): AlertMessage =
            if (running.phase == PomodoroPhase.FOCUS_RUNNING) {
                AlertMessage("Focus done", "Time for a break")
            } else {
                AlertMessage("Break done", "Ready for the next focus")
            }
    }
}
