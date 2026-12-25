package io.github.davidnwogu.pomodoro

import com.thelightphone.sdk.EntryPoint
import com.thelightphone.sdk.LightAlert
import com.thelightphone.sdk.LightEntryPoint
import com.thelightphone.sdk.LightNotifications
import com.thelightphone.sdk.LightVibrationUsage
import com.thelightphone.sdk.LightVibrationWaveform
import com.thelightphone.sdk.LightVibrator
import com.thelightphone.sdk.vibrationAmplitudesOf
import kotlin.time.Duration.Companion.milliseconds

@EntryPoint
object ToolEntryPoint : LightEntryPoint {
    /** The interval's end has arrived, whether or not the tool was open. */
    override suspend fun onAlert(alert: LightAlert): Boolean {
        IntervalAlerts.receive(alert)
        // Delivered. The saved timestamps still show the ended interval after a reboot.
        return true
    }
}

/**
 * The alert that has arrived, and its vibration: the SDK's alert itself is silent. Main thread only.
 *
 * [LightEntryPoint.onAlert] gets no vibrator, only a screen does. If the alert started the process,
 * the vibration waits for the screen LightOS opens right after.
 */
object IntervalAlerts {
    private const val PENDING_VIBRATION_MS = 60_000L

    private var vibrator: LightVibrator? = null
    private var alert: LightAlert? = null
    private var vibrationDueSince: Long? = null

    fun receive(received: LightAlert) {
        alert = received
        vibrationDueSince = System.currentTimeMillis()
        vibrateIfDue()
    }

    fun attach(screenVibrator: LightVibrator) {
        vibrator = screenVibrator
        vibrateIfDue()
    }

    fun dismiss() {
        vibrationDueSince = null
        vibrator?.cancel()
        alert?.dismiss()
        alert = null
    }

    private fun vibrateIfDue() {
        val since = vibrationDueSince ?: return
        val ready = vibrator ?: return
        vibrationDueSince = null
        // Opened long after the end (LightOS didn't bring the tool forward): too late to buzz.
        if (System.currentTimeMillis() - since > PENDING_VIBRATION_MS) return
        ready.vibrate(PATTERN, LightVibrationUsage.Alarm)
    }

    private val PATTERN = LightVibrationWaveform(
        durations = listOf(400, 250, 400, 250, 400).map { it.milliseconds },
        amplitudes = vibrationAmplitudesOf(255, 0, 255, 0, 255),
    )
}

/** [IntervalAlarm] on the SDK's `alerts` capability. */
class LightIntervalAlarm(private val notifications: LightNotifications) : IntervalAlarm {

    override fun schedule(atMs: Long, title: String, text: String): Boolean = try {
        notifications.schedule(id = ALERT_ID, triggerAtMillis = atMs, title = title, text = text)
        true
    } catch (_: IllegalStateException) {
        false
    }

    override fun cancel() {
        IntervalAlerts.dismiss()
        // Also covers an alert whose LightAlert was lost with the process.
        notifications.cancel(ALERT_ID)
    }

    private companion object {
        const val ALERT_ID = "interval"
    }
}
