package io.github.davidnwogu.pomodoro

import kotlin.test.Test
import kotlin.test.assertEquals

class TimeFormatTest {
    @Test
    fun `countdown rounds up`() {
        assertEquals("25:00", TimeFormat.countdown(PomodoroDurations.FOCUS_MS))
        assertEquals("25:00", TimeFormat.countdown(PomodoroDurations.FOCUS_MS - 999))
        assertEquals("24:59", TimeFormat.countdown(PomodoroDurations.FOCUS_MS - 1000))
        assertEquals("00:01", TimeFormat.countdown(1))
        assertEquals("00:00", TimeFormat.countdown(0))
        assertEquals("00:00", TimeFormat.countdown(-5))
    }

    @Test
    fun `next second is when the countdown text changes`() {
        for (remaining in listOf(1L, 999L, 1000L, 1001L, 1500L, 60_000L, 61_234L)) {
            val wait = TimeFormat.msUntilNextSecond(remaining)
            val shown = TimeFormat.countdown(remaining)
            assertEquals(shown, TimeFormat.countdown(remaining - wait + 1), "still the same before $remaining")
            assert(shown != TimeFormat.countdown(remaining - wait)) { "no change after $wait at $remaining" }
        }
    }

    @Test
    fun ago() {
        assertEquals("just now", TimeFormat.ago(59_999))
        assertEquals("1 min ago", TimeFormat.ago(60_000))
        assertEquals("2 h ago", TimeFormat.ago(120 * 60_000L))
        assertEquals("2 h 5 min ago", TimeFormat.ago(125 * 60_000L))
    }
}
