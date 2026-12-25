package io.github.davidnwogu.pomodoro

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChimeTest {
    @Test
    fun `is short, audible, never clips and never clicks`() {
        for (rate in listOf(44_100, 48_000)) {
            val pcm = Chime.pcm(rate)
            assertEquals(1.8, pcm.size.toDouble() / rate, 0.01)
            val peak = pcm.maxOf { abs(it.toInt()) }
            assertTrue(peak in 10_000..20_000, "peak $peak")
            assertEquals(0, pcm.first().toInt())
            val biggestStep = pcm.toList().zipWithNext { a, b -> abs(b - a) }.max()
            assertTrue(biggestStep < 2_000, "jump of $biggestStep")
        }
    }
}
