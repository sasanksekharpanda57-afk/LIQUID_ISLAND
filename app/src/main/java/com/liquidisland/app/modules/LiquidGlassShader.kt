package com.liquidisland.app.modules

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ShaderBrush
import com.liquidisland.app.util.SafeLog
import kotlin.math.exp

/**
 * API 33+ AGSL Liquid Glass RuntimeShader with strict crash-prevention guards
 * and zero per-frame object allocations.
 *
 * Features:
 * - Translucent glass body tinted subtly by current album art / system accent color
 * - Luminous specular rim highlight with subtle chromatic shift (R/G/B SDF offsets)
 * - Gyroscope-driven specular sheen shifting smoothly with device tilt
 * - Interactive liquid ripple wave expanding outward from exact (touchX, touchY) coordinates
 *
 * If AGSL is unsupported (API < 33) or fails on any device/frame, [isAvailable] flips to false
 * so callers silently fall back to the Frosted Glass gradient surface without ever crashing.
 */
object LiquidGlassShaderSource {
    const val AGSL = """
        uniform float2 uSize;
        uniform float uCornerRadius;
        uniform float4 uTintColor;
        uniform float2 uTilt;
        uniform float2 uTouchPos;
        uniform float uRippleProgress;
        uniform float uTime;
        uniform float uGlassIntensity;

        float sdRoundedRect(float2 p, float2 halfSize, float radius) {
            float2 q = abs(p) - halfSize + float2(radius);
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
        }

        half4 main(float2 fragCoord) {
            float2 safeSize = max(uSize, float2(2.0));
            float2 halfSize = safeSize * 0.5;
            float2 centered = fragCoord - halfSize;
            float r = clamp(uCornerRadius, 1.0, min(halfSize.x, halfSize.y));

            float dist = sdRoundedRect(centered, halfSize, r);
            if (dist > 1.0) {
                return half4(0.0);
            }

            // Normalized position [-1, 1] inside pill
            float2 uv = centered / halfSize;

            // Directional light driven smoothly by gyroscope tilt
            float2 lightDir = normalize(float2(uTilt.x * 0.85, -0.55 + uTilt.y * 0.65) + float2(0.001));
            float topSheen = clamp(1.0 - (fragCoord.y / safeSize.y), 0.0, 1.0);
            float tiltSpec = clamp(dot(normalize(uv + float2(0.0001)), lightDir) * 0.5 + 0.5, 0.0, 1.0);
            float domeHighlight = pow(topSheen, 2.2) * 0.16 + pow(tiltSpec, 3.0) * 0.12;

            // Translucent glass body tinted subtly by album art / accent
            float3 glassBase = mix(float3(0.03, 0.04, 0.06), uTintColor.rgb, 0.20 * uGlassIntensity);
            glassBase += float3(0.92, 0.96, 1.0) * domeHighlight * uGlassIntensity;

            // Subtle internal shimmer wave when expanded
            float shimmer = sin(uv.x * 3.1 + uv.y * 1.4 + uTime * 0.9 + uTilt.x * 2.2) * 0.5 + 0.5;
            glassBase += uTintColor.rgb * shimmer * 0.045 * uGlassIntensity;

            // Crisp luminous specular rim with subtle chromatic shift (R/G/B offset bands)
            float rimWidth = 2.6;
            float rimMaskR = 1.0 - smoothstep(0.0, rimWidth, abs(dist + 1.55));
            float rimMaskG = 1.0 - smoothstep(0.0, rimWidth, abs(dist + 1.05));
            float rimMaskB = 1.0 - smoothstep(0.0, rimWidth, abs(dist + 0.55));

            float edgeAngleBoost = 0.42 + 0.58 * pow(tiltSpec, 2.0);
            float3 chromaticRim = float3(
                rimMaskR * (0.95 + 0.15 * uTintColor.r),
                rimMaskG * (0.97 + 0.10 * uTintColor.g),
                rimMaskB * (1.05 + 0.20 * uTintColor.b)
            ) * edgeAngleBoost * 0.62 * uGlassIntensity;

            // Interactive liquid ripple wave expanding outward from exact (x, y) touch coordinates
            float3 rippleColor = float3(0.0);
            float rippleAlpha = 0.0;
            if (uRippleProgress > 0.001 && uRippleProgress < 0.999) {
                float maxRadius = length(safeSize) * 0.92;
                float ringRadius = uRippleProgress * maxRadius;
                float dTouch = length(fragCoord - uTouchPos);
                float band = abs(dTouch - ringRadius);
                float wave = exp(-band * band / max(220.0, safeSize.y * 4.0));
                float fade = (1.0 - uRippleProgress) * (1.0 - uRippleProgress);
                float crest = wave * fade;
                rippleColor = mix(float3(1.0), uTintColor.rgb, 0.35) * crest * 0.55;
                rippleAlpha = crest * 0.28;
            }

            float3 finalColor = clamp(glassBase + chromaticRim + rippleColor, 0.0, 1.0);
            float baseAlpha = mix(0.68, 0.80, 1.0 - topSheen * 0.35);
            float edgeAlpha = clamp(1.0 - smoothstep(-1.0, 1.0, dist), 0.0, 1.0);
            float rimAlpha = max(rimMaskR, max(rimMaskG, rimMaskB)) * 0.32 * uGlassIntensity;
            float finalAlpha = clamp(baseAlpha + rimAlpha + rippleAlpha, 0.0, 0.94) * edgeAlpha;

            return half4(finalColor * finalAlpha, finalAlpha);
        }
    """

    /**
     * Pure Kotlin envelope used in unit tests and shader fallback effects.
     */
    fun computeRippleEnvelope(progress: Float): Float {
        if (!progress.isFinite() || progress <= 0f || progress >= 1f) return 0f
        val inv = 1f - progress
        return (inv * inv * exp(-progress * 0.6f)).coerceIn(0f, 1f)
    }
}

/**
 * Reusable, zero-allocation wrapper around Android 13+ [RuntimeShader] + [ShaderBrush].
 * Instantiate once via `remember { LiquidGlassRenderer() }` outside `onDraw`.
 */
class LiquidGlassRenderer {
    private var shader: Any? = null
    private var cachedBrush: ShaderBrush? = null
    private var failed = false

    val isAvailable: Boolean
        get() = !failed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && cachedBrush != null

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            compileSafely()
        } else {
            failed = true
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun compileSafely() {
        try {
            val runtimeShader = RuntimeShader(LiquidGlassShaderSource.AGSL)
            shader = runtimeShader
            cachedBrush = ShaderBrush(runtimeShader)
            failed = false
        } catch (t: Throwable) {
            failed = true
            shader = null
            cachedBrush = null
            SafeLog.w(TAG, "AGSL RuntimeShader unavailable; falling back to Frosted Glass", t)
        }
    }

    /**
     * Updates uniforms in place with zero allocations and returns the cached [ShaderBrush],
     * or null if compilation or any uniform update fails.
     */
    fun updateAndGetBrush(
        widthPx: Float,
        heightPx: Float,
        cornerRadiusPx: Float,
        tintRed: Float,
        tintGreen: Float,
        tintBlue: Float,
        tintAlpha: Float,
        tiltX: Float,
        tiltY: Float,
        touchX: Float,
        touchY: Float,
        rippleProgress: Float,
        timeSeconds: Float,
        glassIntensity: Float
    ): ShaderBrush? {
        if (failed || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val runtimeShader = shader as? RuntimeShader ?: return null
        return try {
            runtimeShader.setFloatUniform("uSize", widthPx.coerceAtLeast(2f), heightPx.coerceAtLeast(2f))
            runtimeShader.setFloatUniform("uCornerRadius", cornerRadiusPx.coerceAtLeast(1f))
            runtimeShader.setFloatUniform("uTintColor", tintRed, tintGreen, tintBlue, tintAlpha)
            runtimeShader.setFloatUniform("uTilt", tiltX, tiltY)
            runtimeShader.setFloatUniform("uTouchPos", touchX, touchY)
            runtimeShader.setFloatUniform("uRippleProgress", rippleProgress.coerceIn(0f, 1f))
            runtimeShader.setFloatUniform("uTime", timeSeconds)
            runtimeShader.setFloatUniform("uGlassIntensity", glassIntensity.coerceIn(0f, 1f))
            cachedBrush
        } catch (t: Throwable) {
            failed = true
            cachedBrush = null
            SafeLog.w(TAG, "AGSL uniform update failed; disabling shader gracefully", t)
            null
        }
    }

    private companion object {
        const val TAG = "LiquidGlassRenderer"
    }
}
