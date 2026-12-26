package com.liquidisland.app.data

import kotlin.math.roundToInt

/**
 * Persisted geometry & visibility settings for the cutout-aware Dynamic Island pill.
 * All dimensions are stored at 0.1 dp precision and clamped to safe visual bounds.
 */
data class PillConfig(
    val xOffsetDp: Float = DEFAULT_X_OFFSET_DP,
    val yOffsetDp: Float = DEFAULT_Y_OFFSET_DP,
    val widthDp: Float = DEFAULT_WIDTH_DP,
    val heightDp: Float = DEFAULT_HEIGHT_DP,
    val cornerRadiusDp: Float = DEFAULT_CORNER_RADIUS_DP,
    val overlayEnabled: Boolean = true
) {
    fun normalized(): PillConfig = copy(
        xOffsetDp = roundToTenth(xOffsetDp).coerceIn(MIN_X_OFFSET_DP, MAX_X_OFFSET_DP),
        yOffsetDp = roundToTenth(yOffsetDp).coerceIn(MIN_Y_OFFSET_DP, MAX_Y_OFFSET_DP),
        widthDp = roundToTenth(widthDp).coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP),
        heightDp = roundToTenth(heightDp).coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP),
        cornerRadiusDp = roundToTenth(cornerRadiusDp).coerceIn(MIN_CORNER_RADIUS_DP, MAX_CORNER_RADIUS_DP)
    )

    companion object {
        const val DEFAULT_X_OFFSET_DP = 0.0f
        const val DEFAULT_Y_OFFSET_DP = 8.0f
        const val DEFAULT_WIDTH_DP = 112.0f
        const val DEFAULT_HEIGHT_DP = 32.0f
        const val DEFAULT_CORNER_RADIUS_DP = 18.0f

        const val MIN_X_OFFSET_DP = -150.0f
        const val MAX_X_OFFSET_DP = 150.0f

        const val MIN_Y_OFFSET_DP = -40.0f
        const val MAX_Y_OFFSET_DP = 80.0f

        const val MIN_WIDTH_DP = 56.0f
        const val MAX_WIDTH_DP = 240.0f

        const val MIN_HEIGHT_DP = 16.0f
        const val MAX_HEIGHT_DP = 72.0f

        const val MIN_CORNER_RADIUS_DP = 4.0f
        const val MAX_CORNER_RADIUS_DP = 40.0f

        fun roundToTenth(value: Float): Float {
            if (!value.isFinite()) return 0.0f
            return (value * 10f).roundToInt() / 10f
        }
    }
}
