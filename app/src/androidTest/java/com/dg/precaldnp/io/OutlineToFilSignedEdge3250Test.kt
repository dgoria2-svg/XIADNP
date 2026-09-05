package com.dg.precaldnp.io

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dg.precaldnp.model.PrecalMetrics
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OutlineToFilSignedEdge3250Test {

    @Test
    fun preservesTracerRadiiWithoutSmoothingOrRegeneration() {
        val radiiMm = FloatArray(800) { i -> 20f + (i % 17) * 0.01f }
        val metrics = PrecalMetrics(
            radiiPx = FloatArray(800) { radiiMm[it] * 10f },
            radiiMm = radiiMm,
            cxPx = 500f,
            cyPx = 500f,
            bufW = 1000,
            bufH = 1000,
            pxPerMm = 10f,
            cameraId = "test",
            zoom = 1f,
            coverage = 1f,
            sharpness = 100f,
            confidence = 1f,
            valid = true,
            outlineBuf = List(800) { 500f to 500f }
        )

        val fil = OutlineToFil.buildFilFromPrecal("123", metrics)
        val emitted = fil.lineSequence()
            .filter { it.startsWith("R=") }
            .flatMap { it.removePrefix("R=").split(';').asSequence() }
            .filter { it.isNotBlank() }
            .map { it.toInt() }
            .toList()

        assertEquals(800, emitted.size)
        assertEquals(List(800) { 2000 + (it % 17) }, emitted)
    }
}
