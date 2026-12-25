package io.github.davidnwogu.pomodoro

import java.util.Locale

object TimeFormat {

    /** mm:ss, rounded up so a fresh focus shows 25:00 and 00:00 means it is over. */
    fun countdown(remainingMs: Long): String {
        val seconds = displayedSeconds(remainingMs)
        return "%02d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
    }

    /** How long until [countdown] shows the next second. */
    fun msUntilNextSecond(remainingMs: Long): Long =
        (remainingMs - (displayedSeconds(remainingMs) - 1) * 1000).coerceIn(1L, 1000L)

    /** "just now", "5 min ago", "2 h 5 min ago". */
    fun ago(elapsedMs: Long): String {
        val totalMinutes = elapsedMs.coerceAtLeast(0L) / 60_000
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            totalMinutes < 1 -> "just now"
            hours < 1 -> "$minutes min ago"
            minutes == 0L -> "$hours h ago"
            else -> "$hours h $minutes min ago"
        }
    }

    private fun displayedSeconds(remainingMs: Long): Long = (remainingMs.coerceAtLeast(0L) + 999) / 1000
}
