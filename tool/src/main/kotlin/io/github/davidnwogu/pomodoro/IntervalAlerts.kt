package io.github.davidnwogu.pomodoro

import com.thelightphone.sdk.EntryPoint
import com.thelightphone.sdk.LightAlert
import com.thelightphone.sdk.LightEntryPoint
import com.thelightphone.sdk.LightNotifications
import com.thelightphone.sdk.LightVibrationUsage
import com.thelightphone.sdk.LightVibrationWaveform
import com.thelightphone.sdk.LightVibrator
import com.thelightphone.sdk.audio.LightAudioVoice
import com.thelightphone.sdk.vibrationAmplitudesOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

/** How the end of an interval makes itself felt and heard. Safe to keep after its screen is gone. */
class AlertSignals(
    private val vibrator: LightVibrator,
    private val voice: LightAudioVoice,
    private val sampleRate: Int,
    val settings: suspend () -> PomodoroSettings,
) {
    fun start(settings: PomodoroSettings) {
        if (settings[PomodoroOption.ALERT_VIBRATION]) vibrator.vibrate(PATTERN, LightVibrationUsage.Alarm)
        if (settings[PomodoroOption.ALERT_SOUND]) voice.play(Chime.pcm(sampleRate))
    }

    fun stop() {
        vibrator.cancel()
        voice.stop()
    }

    fun release() = voice.release()

    private companion object {
        val PATTERN = LightVibrationWaveform(
            durations = listOf(400, 250, 400, 250, 400).map { it.milliseconds },
            amplitudes = vibrationAmplitudesOf(255, 0, 255, 0, 255),
        )
    }
}

/**
 * The alert that has arrived, and its vibration and sound: the SDK's alert itself is silent. Main
 * thread only.
 *
 * [LightEntryPoint.onAlert] gets no vibrator or audio, only a screen does. If the alert started the
 * process, the signal waits for the screen LightOS opens right after.
 */
object IntervalAlerts {
    private const val PENDING_SIGNAL_MS = 60_000L

    private var signals: AlertSignals? = null
    private var alert: LightAlert? = null
    private var signalDueSince: Long? = null

    private val _arrivals = MutableStateFlow(0)
    /** Goes up by one with every alert. */
    val arrivals: StateFlow<Int> = _arrivals.asStateFlow()

    suspend fun receive(received: LightAlert) {
        alert = received
        signalDueSince = System.currentTimeMillis()
        _arrivals.value++
        signalIfDue()
    }

    fun attach(next: AlertSignals) {
        signals?.release()
        signals = next
    }

    fun dismiss() {
        signalDueSince = null
        signals?.stop()
        alert?.dismiss()
        alert = null
    }

    suspend fun signalIfDue() {
        if (signalDueSince == null) return
        val settings = signals?.settings?.invoke() ?: return
        // Read again: the alert may have been dismissed or signalled while the settings loaded.
        val since = signalDueSince ?: return
        signalDueSince = null
        // Opened long after the end (LightOS didn't bring the tool forward): too late to signal.
        if (System.currentTimeMillis() - since > PENDING_SIGNAL_MS) return
        signals?.start(settings)
    }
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
