package io.github.davidnwogu.pomodoro

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** The end-of-interval sound: three soft falling-off notes, made in code so there is no audio file. */
object Chime {
    private const val NOTES = 3
    private const val NOTE_SECONDS = 0.6
    private const val FREQUENCY_HZ = 660.0
    private const val PEAK = 0.5
    private const val ATTACK_SECONDS = 0.01
    private const val RELEASE_SECONDS = 0.05
    private const val DECAY_PER_SECOND = 6.0

    /** Mono 16-bit samples. Every note starts and ends at silence, so it doesn't click. */
    fun pcm(sampleRate: Int): ShortArray {
        val noteLength = (sampleRate * NOTE_SECONDS).toInt()
        return ShortArray(noteLength * NOTES) { index ->
            val t = (index % noteLength).toDouble() / sampleRate
            val fadeIn = min(1.0, t / ATTACK_SECONDS)
            val fadeOut = min(1.0, (NOTE_SECONDS - t) / RELEASE_SECONDS)
            val level = PEAK * fadeIn * fadeOut * exp(-DECAY_PER_SECOND * t)
            (level * sin(2 * PI * FREQUENCY_HZ * t) * Short.MAX_VALUE).toInt().toShort()
        }
    }
}
