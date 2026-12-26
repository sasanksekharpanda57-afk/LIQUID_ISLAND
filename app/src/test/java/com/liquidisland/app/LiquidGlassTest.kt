package com.liquidisland.app

import com.liquidisland.app.data.VisualMode
import com.liquidisland.app.modules.GyroSpecularSensor
import com.liquidisland.app.modules.LiquidGlassShaderSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassTest {

    @Test
    fun visualMode_fromNameResolvesAndFallsBackSafely() {
        assertEquals(VisualMode.LIQUID_GLASS, VisualMode.fromName("LIQUID_GLASS"))
        assertEquals(VisualMode.FROSTED_LITE, VisualMode.fromName("FROSTED_LITE"))
        assertEquals(VisualMode.SOLID_AMOLED, VisualMode.fromName("SOLID_AMOLED"))
        assertEquals(VisualMode.LIQUID_GLASS, VisualMode.fromName("UNKNOWN_VALUE"))
        assertEquals(VisualMode.LIQUID_GLASS, VisualMode.fromName(null))
    }

    @Test
    fun gyroSpecularSensor_clampsAndGuardsNonFiniteTilt() {
        assertEquals(1f, GyroSpecularSensor.clampNormalized(2.5f), 0.0001f)
        assertEquals(-1f, GyroSpecularSensor.clampNormalized(-3.2f), 0.0001f)
        assertEquals(0f, GyroSpecularSensor.clampNormalized(Float.NaN), 0.0001f)
        assertEquals(0f, GyroSpecularSensor.clampNormalized(Float.POSITIVE_INFINITY), 0.0001f)
    }

    @Test
    fun liquidGlassShader_rippleEnvelopeDecaysSmoothlyAndGuardsBounds() {
        assertEquals(0f, LiquidGlassShaderSource.computeRippleEnvelope(0f), 0.0001f)
        assertEquals(0f, LiquidGlassShaderSource.computeRippleEnvelope(1f), 0.0001f)
        assertEquals(0f, LiquidGlassShaderSource.computeRippleEnvelope(-0.2f), 0.0001f)
        assertEquals(0f, LiquidGlassShaderSource.computeRippleEnvelope(Float.NaN), 0.0001f)

        val early = LiquidGlassShaderSource.computeRippleEnvelope(0.1f)
        val late = LiquidGlassShaderSource.computeRippleEnvelope(0.8f)
        assertTrue(early > late && late > 0f)
    }
}
