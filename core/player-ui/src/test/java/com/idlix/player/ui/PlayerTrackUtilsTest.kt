package com.idlix.player.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerTrackUtilsTest {

    @Test
    fun parseSeekTimeToMsComputesAndClampsCorrectly() {
        assertEquals(3_723_000L, PlayerTrackUtils.parseSeekTimeToMs(1, 2, 3, durationMs = 7_200_000L))
        assertEquals(125_000L, PlayerTrackUtils.parseSeekTimeToMs(0, 2, 5, durationMs = 300_000L))
        assertEquals(300_000L, PlayerTrackUtils.parseSeekTimeToMs(1, 0, 0, durationMs = 300_000L))
        assertEquals(0L, PlayerTrackUtils.parseSeekTimeToMs(-2, -10, -5, durationMs = 300_000L))
        assertEquals(90_000L, PlayerTrackUtils.parseSeekTimeToMs(0, 1, 30, durationMs = 0L))
    }

    @Test
    fun formatSeekTimeHandlesMinutesAndHours() {
        assertEquals("00:00", PlayerTrackUtils.formatSeekTime(0L))
        assertEquals("00:00", PlayerTrackUtils.formatSeekTime(-5_000L))
        assertEquals("02:05", PlayerTrackUtils.formatSeekTime(125_000L))
        assertEquals("1:02:03", PlayerTrackUtils.formatSeekTime(3_723_000L))
    }
}
