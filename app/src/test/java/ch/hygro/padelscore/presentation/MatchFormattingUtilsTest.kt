package ch.hygro.padelscore.presentation

import org.junit.Assert.assertEquals
import org.junit.Test

class MatchFormattingUtilsTest {

    @Test
    fun elapsedTimeUsesMinutesSecondsBelowOneHour() {
        assertEquals("00:00", formatElapsedMatchTime(0L))
        assertEquals("00:05", formatElapsedMatchTime(5_000L))
        assertEquals("01:05", formatElapsedMatchTime(65_000L))
        assertEquals("59:59", formatElapsedMatchTime(3_599_000L))
    }

    @Test
    fun elapsedTimeAddsHoursAndClampsNegativeValues() {
        assertEquals("1:00:00", formatElapsedMatchTime(3_600_000L))
        assertEquals("1:02:03", formatElapsedMatchTime(3_723_000L))
        assertEquals("00:00", formatElapsedMatchTime(-5_000L))
    }
}
