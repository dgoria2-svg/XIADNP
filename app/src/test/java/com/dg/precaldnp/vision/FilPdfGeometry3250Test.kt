package com.dg.precaldnp.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.abs

/**
 * Geometria de base del PDF 1:1: OI se espeja respecto de OD sin alterar
 * la medida, la ordenacion de vertices ni la forma de la primera captura FIL.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29]) // Geometry must be verified on an Android level supported by XIADNP.
class FilPdfGeometry3250Test {
    @Test fun mirrorsWithoutScalingOrRotatingOriginalFil3250() {
        val radii3250 = DoubleArray(800) { i3250 ->
            24.0 + 2.0 * cos(2.0 * PI * i3250 / 800.0)
        }
        val original3250 = FilContourBuilder3250.buildOdAsIs3250(radii3250)
        val mirror3250 = FilContourBuilder3250.flipOdToOi3250(original3250)
        assertEquals(800, original3250.ptsMm.size)
        assertEquals(original3250.ptsMm.size, mirror3250.ptsMm.size)
        for (i3250 in original3250.ptsMm.indices) {
            val p3250 = original3250.ptsMm[i3250]
            val q3250 = mirror3250.ptsMm[i3250]
            assertEquals(-p3250.x, q3250.x, 0.00001f)
            assertEquals(p3250.y, q3250.y, 0.00001f)
        }
        assertEquals(original3250.hboxFromPts, mirror3250.hboxFromPts, 0.00001)
        assertEquals(original3250.vboxFromPts, mirror3250.vboxFromPts, 0.00001)
        assertEquals(original3250.circFromPts, mirror3250.circFromPts, 0.0001)
    }

    @Test fun exportedPhysicalScaleIsMillimetersToPdfPoints3250() {
        val pointsPerMm3250 = 72.0 / 25.4
        val width3250 = 180.0
        val height3250 = 80.0
        assertEquals(510.23622, width3250 * pointsPerMm3250, 0.0002)
        assertEquals(226.77165, height3250 * pointsPerMm3250, 0.0002)
        assertTrue(abs(pointsPerMm3250 - 2.834645669) < 1e-8)
    }
}
