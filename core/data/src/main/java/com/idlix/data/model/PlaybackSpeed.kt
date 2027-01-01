package com.idlix.data.model

import kotlin.math.abs

enum class PlaybackSpeed(
    val speed: Float,
    val shortLabel: String
) {
    X0_25(0.25f, "0.25x"),
    SLOW(0.5f, "0.5x"),
    X0_75(0.75f, "0.75x"),
    NORMAL(1.0f, "1x"),
    X1_25(1.25f, "1.25x"),
    X1_5(1.5f, "1.5x"),
    FAST(2.0f, "2x"),
    X3_0(3.0f, "3x"),
    X5_0(5.0f, "5x");

    companion object {
        fun fromSpeed(speed: Float): PlaybackSpeed {
            if (!speed.isFinite()) return NORMAL
            return entries.minByOrNull { abs(it.speed - speed) }
                ?.takeIf { abs(it.speed - speed) < 0.05f }
                ?: NORMAL
        }
    }
}
