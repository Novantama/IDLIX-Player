package com.idlix.data

import com.idlix.data.model.PlaybackSpeed
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackSpeedTest {

    @Test
    fun entriesContainExpectedOrderAndValues() {
        val entries = PlaybackSpeed.entries
        assertEquals(9, entries.size)

        assertEquals(0.25f, entries[0].speed, 0.0f)
        assertEquals("0.25x", entries[0].shortLabel)

        assertEquals(PlaybackSpeed.SLOW, entries[1])
        assertEquals(0.5f, entries[1].speed, 0.0f)
        assertEquals("0.5x", entries[1].shortLabel)

        assertEquals(0.75f, entries[2].speed, 0.0f)
        assertEquals(PlaybackSpeed.NORMAL, entries[3])
        assertEquals(1.25f, entries[4].speed, 0.0f)
        assertEquals(1.5f, entries[5].speed, 0.0f)

        assertEquals(PlaybackSpeed.FAST, entries[6])
        assertEquals(2.0f, entries[6].speed, 0.0f)
        assertEquals("2x", entries[6].shortLabel)

        assertEquals(3.0f, entries[7].speed, 0.0f)
        assertEquals(5.0f, entries[8].speed, 0.0f)
        assertEquals("5x", entries[8].shortLabel)
    }

    @Test
    fun fromSpeedMatchesExactValues() {
        assertEquals(PlaybackSpeed.X0_25, PlaybackSpeed.fromSpeed(0.25f))
        assertEquals(PlaybackSpeed.SLOW, PlaybackSpeed.fromSpeed(0.5f))
        assertEquals(PlaybackSpeed.X0_75, PlaybackSpeed.fromSpeed(0.75f))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(1.0f))
        assertEquals(PlaybackSpeed.X1_25, PlaybackSpeed.fromSpeed(1.25f))
        assertEquals(PlaybackSpeed.X1_5, PlaybackSpeed.fromSpeed(1.5f))
        assertEquals(PlaybackSpeed.FAST, PlaybackSpeed.fromSpeed(2.0f))
        assertEquals(PlaybackSpeed.X3_0, PlaybackSpeed.fromSpeed(3.0f))
        assertEquals(PlaybackSpeed.X5_0, PlaybackSpeed.fromSpeed(5.0f))
    }

    @Test
    fun fromSpeedMatchesWithinTolerance() {
        assertEquals(PlaybackSpeed.SLOW, PlaybackSpeed.fromSpeed(0.52f))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(1.03f))
        assertEquals(PlaybackSpeed.FAST, PlaybackSpeed.fromSpeed(1.98f))
    }

    @Test
    fun fromSpeedFallsBackToNormalForUnsupportedValues() {
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(4.0f))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(0.0f))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(-1.0f))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(Float.NaN))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(Float.POSITIVE_INFINITY))
    }
}
