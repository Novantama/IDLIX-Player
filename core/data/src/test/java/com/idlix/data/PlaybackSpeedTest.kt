package com.idlix.data

import com.idlix.data.model.PlaybackSpeed
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackSpeedTest {

    @Test
    fun entriesContainExpectedOrderAndValues() {
        val entries = PlaybackSpeed.entries
        assertEquals(3, entries.size)

        assertEquals(PlaybackSpeed.SLOW, entries[0])
        assertEquals(0.5f, entries[0].speed, 0.0f)
        assertEquals("0.5x", entries[0].shortLabel)

        assertEquals(PlaybackSpeed.NORMAL, entries[1])
        assertEquals(1.0f, entries[1].speed, 0.0f)
        assertEquals("1x", entries[1].shortLabel)

        assertEquals(PlaybackSpeed.FAST, entries[2])
        assertEquals(2.0f, entries[2].speed, 0.0f)
        assertEquals("2x", entries[2].shortLabel)
    }

    @Test
    fun fromSpeedMatchesExactValues() {
        assertEquals(PlaybackSpeed.SLOW, PlaybackSpeed.fromSpeed(0.5f))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(1.0f))
        assertEquals(PlaybackSpeed.FAST, PlaybackSpeed.fromSpeed(2.0f))
    }

    @Test
    fun fromSpeedMatchesWithinTolerance() {
        assertEquals(PlaybackSpeed.SLOW, PlaybackSpeed.fromSpeed(0.52f))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(1.03f))
        assertEquals(PlaybackSpeed.FAST, PlaybackSpeed.fromSpeed(1.98f))
    }

    @Test
    fun fromSpeedFallsBackToNormalForUnsupportedValues() {
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(1.5f))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(0.0f))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(-1.0f))
        assertEquals(PlaybackSpeed.NORMAL, PlaybackSpeed.fromSpeed(Float.NaN))
    }
}
