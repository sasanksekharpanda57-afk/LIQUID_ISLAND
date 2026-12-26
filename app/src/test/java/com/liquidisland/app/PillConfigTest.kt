package com.liquidisland.app

import com.liquidisland.app.data.PillConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class PillConfigTest {

    @Test
    fun roundToTenth_roundsToOneDecimalPlace() {
        assertEquals(12.3f, PillConfig.roundToTenth(12.34f), 0.0001f)
        assertEquals(12.4f, PillConfig.roundToTenth(12.36f), 0.0001f)
        assertEquals(-5.1f, PillConfig.roundToTenth(-5.12f), 0.0001f)
    }

    @Test
    fun roundToTenth_handlesNonFiniteValuesSafely() {
        assertEquals(0.0f, PillConfig.roundToTenth(Float.NaN), 0.0001f)
        assertEquals(0.0f, PillConfig.roundToTenth(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(0.0f, PillConfig.roundToTenth(Float.NEGATIVE_INFINITY), 0.0001f)
    }

    @Test
    fun normalized_clampsOutOfRangeValues() {
        val raw = PillConfig(
            xOffsetDp = 999.9f,
            yOffsetDp = -999.9f,
            widthDp = 10.0f,
            heightDp = 300.0f,
            cornerRadiusDp = 99.0f
        )
        val normalized = raw.normalized()

        assertEquals(PillConfig.MAX_X_OFFSET_DP, normalized.xOffsetDp, 0.0001f)
        assertEquals(PillConfig.MIN_Y_OFFSET_DP, normalized.yOffsetDp, 0.0001f)
        assertEquals(PillConfig.MIN_WIDTH_DP, normalized.widthDp, 0.0001f)
        assertEquals(PillConfig.MAX_HEIGHT_DP, normalized.heightDp, 0.0001f)
        assertEquals(PillConfig.MAX_CORNER_RADIUS_DP, normalized.cornerRadiusDp, 0.0001f)
    }
}
