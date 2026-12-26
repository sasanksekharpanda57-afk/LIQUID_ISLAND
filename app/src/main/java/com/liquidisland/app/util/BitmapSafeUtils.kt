package com.liquidisland.app.util

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import androidx.palette.graphics.Palette
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * OOM-safe Bitmap scaling and AndroidX Palette dominant-color extraction helpers.
 */
object BitmapSafeUtils {
    private const val TAG = "BitmapSafeUtils"
    const val MAX_ALBUM_ART_DIMENSION = 256
    const val DEFAULT_GLOW_COLOR = 0xFF38BDF8.toInt()

    /**
     * Returns a software copy of [source] safely scaled down so neither width nor height
     * exceeds [maxDimension]. Returns null if [source] is null, recycled, invalid, or OOM occurs.
     *
     * Never recycles [source] because MediaMetadata bitmaps may be shared across system callers.
     */
    fun scaleDownSafely(
        source: Bitmap?,
        maxDimension: Int = MAX_ALBUM_ART_DIMENSION
    ): Bitmap? {
        if (source == null || maxDimension <= 0) return null
        return try {
            if (source.isRecycled) return null

            val srcWidth = source.width
            val srcHeight = source.height
            if (srcWidth <= 0 || srcHeight <= 0) return null

            // Convert HARDWARE bitmaps to ARGB_8888 so Palette and Compose Canvas can safely read pixels.
            val workingBitmap = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                source.config == Bitmap.Config.HARDWARE
            ) {
                source.copy(Bitmap.Config.ARGB_8888, false) ?: return null
            } else {
                source
            }

            val largestSide = max(srcWidth, srcHeight)
            val result = if (largestSide <= maxDimension) {
                // Copy so we own an independent instance safe from external recycling.
                if (workingBitmap !== source) {
                    workingBitmap
                } else {
                    workingBitmap.copy(Bitmap.Config.ARGB_8888, false)
                }
            } else {
                val scale = maxDimension.toFloat() / largestSide.toFloat()
                val targetWidth = (srcWidth * scale).roundToInt().coerceIn(1, maxDimension)
                val targetHeight = (srcHeight * scale).roundToInt().coerceIn(1, maxDimension)
                val scaled = Bitmap.createScaledBitmap(workingBitmap, targetWidth, targetHeight, true)
                if (workingBitmap !== source && scaled !== workingBitmap && !workingBitmap.isRecycled) {
                    workingBitmap.recycle()
                }
                scaled
            }

            if (result != null && result.isRecycled) null else result
        } catch (oom: OutOfMemoryError) {
            SafeLog.e(TAG, "OOM while scaling album art bitmap", oom)
            null
        } catch (t: Throwable) {
            SafeLog.e(TAG, "Failed scaling album art bitmap", t)
            null
        }
    }

    /**
     * Extracts a tasteful dominant glow tint from [bitmap] using AndroidX Palette API.
     * Should be called off the main thread.
     */
    fun extractDominantGlowColor(
        bitmap: Bitmap?,
        fallbackColor: Int = DEFAULT_GLOW_COLOR
    ): Int {
        if (bitmap == null) return fallbackColor
        return try {
            if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
                return fallbackColor
            }
            val safeBitmap = if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                bitmap.config == Bitmap.Config.HARDWARE
            ) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return fallbackColor
            } else {
                bitmap
            }

            val palette = Palette.from(safeBitmap)
                .clearFilters()
                .maximumColorCount(16)
                .generate()

            val rawColor = palette.vibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: palette.mutedSwatch?.rgb
                ?: fallbackColor

            if (safeBitmap !== bitmap && !safeBitmap.isRecycled) {
                safeBitmap.recycle()
            }

            tuneGlowBrightness(rawColor)
        } catch (oom: OutOfMemoryError) {
            SafeLog.e(TAG, "OOM extracting Palette color", oom)
            fallbackColor
        } catch (t: Throwable) {
            SafeLog.w(TAG, "Palette extraction failed, using fallback color", t)
            fallbackColor
        }
    }

    /**
     * Ensures near-black dominant colors still cast a subtle, visible glow on pure black pills.
     */
    internal fun tuneGlowBrightness(colorArgb: Int): Int {
        return try {
            val hsv = FloatArray(3)
            Color.colorToHSV(colorArgb, hsv)
            if (hsv[2] < 0.55f) {
                hsv[2] = 0.65f
            }
            if (hsv[1] > 0.85f) {
                hsv[1] = 0.80f
            }
            Color.HSVToColor(255, hsv)
        } catch (_: Throwable) {
            colorArgb
        }
    }
}
