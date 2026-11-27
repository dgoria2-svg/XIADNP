package com.dg.precaldnp.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.PI
import kotlin.math.cos

@RunWith(RobolectricTestRunner::class)
class PrecalFilVsAroX3250Test {
    private fun observed3250()=(0 until 18).map { ray3250 ->
        PrecalFilVsAroX3250.ObservedRay3250(
            ray3250,25.0*cos(ray3250*PI/9.0))
    }
    private fun reconstructed3250()=(0 until 18).map { ray3250 ->
        val u3250=cos(ray3250*PI/9.0)
        PrecalFilVsAroX3250.ReconstructedRay3250(
            ray3250,25.0*u3250,25.4*u3250,
            -(4.0+0.8*u3250))
    }

    @Test fun fullExtremaYieldUncompensatedWidthIdentity3250() {
        val result3250=PrecalFilVsAroX3250.compare3250(
            "imageRight",52.398,observed3250(),reconstructed3250())
        assertEquals(52.398,result3250.getDouble("aFilFlatWidthMm"),1e-9)
        assertEquals(50.0,result3250.getDouble("bObservedFlatProjectionWidthMm"),1e-9)
        assertEquals(50.8,result3250.getDouble("cReconstructed3dWidthMm"),1e-9)
        assertEquals(2.398,result3250.getDouble(
            "aMinusB_FilMinusObservedProjectionMm"),1e-9)
        assertEquals(0.8,result3250.getDouble(
            "cMinusB_PerspectiveWidthEffectMm"),1e-9)
        assertEquals(1.598,result3250.getDouble(
            "aMinusC_FilMinusReconstructed3dMm"),1e-9)
        assertEquals(0.0,result3250.getDouble(
            "abDecompositionResidualMm"),1e-9)
        assertTrue(result3250.getBoolean("full3dExtremaTriangulated"))
        assertTrue(result3250.getJSONObject("nasalTemporalDepthGradient")
            .getDouble("localPanoramicSlopeDeg")>0.0)
        assertEquals("ABC_DIAGNOSTIC_WIDTHS_AVAILABLE_NOT_OPTICALLY_VALIDATED",
            result3250.getString("status"))
    }

    @Test fun missingThreeDimensionalExtremeCannotInventFullWidth3250() {
        val subset3250=reconstructed3250().filter {
            it.rayIndex3250!=0&&it.rayIndex3250!=9
        }
        val result3250=PrecalFilVsAroX3250.compare3250(
            "imageRight",52.398,observed3250(),subset3250)
        assertEquals(50.0,result3250.getDouble("bObservedFlatProjectionWidthMm"),1e-9)
        assertTrue(result3250.isNull("cReconstructed3dWidthMm"))
        assertFalse(result3250.getBoolean("full3dExtremaTriangulated"))
        assertEquals("PARTIAL_SPAN_ONLY_NOT_FULL_RIM",
            result3250.getJSONObject("subsetPerspectiveAudit")
                .getString("status"))
        assertTrue(result3250.isNull("aMinusC_FilMinusReconstructed3dMm"))
    }

    @Test fun missingObservedHorizontalExtremeBlocksB3250() {
        val incomplete3250=observed3250().filter{it.rayIndex3250!=9}
        val result3250=PrecalFilVsAroX3250.compare3250(
            "imageLeft",52.398,incomplete3250,reconstructed3250())
        assertTrue(result3250.isNull("bObservedFlatProjectionWidthMm"))
        assertEquals("OBSERVED_RIM_EXTREMA_NOT_COVERED",
            result3250.getString("status"))
    }

    @Test fun noFilMeansAUnknownButBAndCAreStillDiagnostics3250() {
        val result3250=PrecalFilVsAroX3250.compare3250(
            "imageLeft",null,observed3250(),reconstructed3250())
        assertTrue(result3250.isNull("aFilFlatWidthMm"))
        assertEquals(50.0,result3250.getDouble("bObservedFlatProjectionWidthMm"),1e-9)
        assertEquals(50.8,result3250.getDouble("cReconstructed3dWidthMm"),1e-9)
        assertEquals("FIL_WIDTH_NOT_ATTACHED_TO_SESSION",
            result3250.getString("status"))
    }
}
