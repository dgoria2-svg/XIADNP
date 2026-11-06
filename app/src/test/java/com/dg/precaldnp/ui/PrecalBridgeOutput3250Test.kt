package com.dg.precaldnp.ui

import com.dg.precaldnp.model.PrecalFrontalPrior3250
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.Locale

class PrecalBridgeOutput3250Test {
    private fun physical3250(
        internalMm3250: Float = 18.044f,
        leftMm3250: Float = 1.732f,
        rightMm3250: Float = 1.732f,
        leftCorrection3250: Float = .6f,
        rightCorrection3250: Float = .6f,
        status3250: String = "OBSERVED_PHYSICAL_BRIDGE_AUDIT_ONLY"
    ) = PrecalFrontalPrior3250.PhysicalBridge3250(
        filBridgeMm3250=18.005f,
        minInternalWallsMm3250=internalMm3250,
        minNasalFreeMm3250=14.661f,
        filMinusInternalMm3250=18.005f-internalMm3250,
        leftWallMm3250=leftMm3250,
        rightWallMm3250=rightMm3250,
        leftCorrectionMm3250=leftCorrection3250,
        rightCorrectionMm3250=rightCorrection3250,
        proposedCorrectionMm3250=leftCorrection3250+rightCorrection3250,
        proposedFilBridgeMm3250=18.005f-leftCorrection3250-rightCorrection3250,
        status3250=status3250,
        applied3250=false
    )

    @Test fun physicalBridgeGivesNominal18AndOma16Point8() {
        val values3250=PrecalBridgeOutput3250.fromPhysical3250(physical3250())
        assertNotNull(values3250)
        assertEquals(18,values3250!!.nominalMm3250)
        assertEquals(18.044,values3250.minInternalMm3250,.001)
        assertEquals(16.844,values3250.omaMm3250,.001)
        assertEquals("16.8",String.format(Locale.US,"%.1f",values3250.omaMm3250))
        // It must be from PHYSICAL minimum, not the optical FIL 18.005.
        assertEquals(16.805,physical3250().proposedFilBridgeMm3250.toDouble(),.001)
    }

    @Test fun unverifiedOrUnilateralPhysicalWallMustNotShowBridge() {
        assertNull(PrecalBridgeOutput3250.fromPhysical3250(null))
        assertNull(PrecalBridgeOutput3250.fromPhysical3250(
            physical3250(status3250="INCOMPLETE_PHYSICAL_WALLS_NO_SYMMETRY")))
        assertNull(PrecalBridgeOutput3250.fromPhysical3250(
            physical3250(rightMm3250=Float.NaN)))
        assertNull(PrecalBridgeOutput3250.fromPhysical3250(
            physical3250(internalMm3250=Float.NaN)))
    }

    @Test fun correctionAbove06PerSideMustNotBeUsed() {
        assertNull(PrecalBridgeOutput3250.fromPhysical3250(
            physical3250(leftCorrection3250=.7f)))
    }

    @Test fun useUnroundedMeasuredMinimumForOma() {
        val got3250=PrecalBridgeOutput3250.fromPhysical3250(
            physical3250(internalMm3250=18.49f,
                leftCorrection3250=.5f,rightCorrection3250=.5f))
        assertNotNull(got3250)
        assertEquals(18,got3250!!.nominalMm3250)
        assertEquals(17.49,got3250.omaMm3250,.001)
    }
}
