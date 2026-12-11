package com.dg.precaldnp.ui

import com.dg.precaldnp.ui.Video3dEvidenceReconstructor3250.Pose
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrecalSharedSweep3250Test {
    // Oriented 810x1080 analysis grid. The principal ray hits the sheet
    // 50 mm below the center of the upper marker square.
    private fun pose(x:Double,y:Double=50.0):Pose {
        val k=Video3dControlledWindow3250.OrientedIntrinsics3250(805.0,805.0,405.0,540.0)
        return Pose(1,emptyList(),doubleArrayOf(x,y,-250.0),
            doubleArrayOf(1.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,1.0),
            doubleArrayOf(-x,-y,250.0),k,0.0,810,1080)
    }

    @Test fun bothDirectionsKeepTheLensAndRimInFrame() {
        val d=PrecalLateralMotionGuide3250.TARGET_LATERAL_MM3250
        for(x in listOf(-d,0.0,d))
            assertTrue(Video3dEvidenceReconstructor3250.bothZonesVisible3250(pose(x)))
    }

    @Test fun rejectCroppedLowerBayEvenWhenAllMarkersAreVisible() {
        for(x in listOf(-46.0,46.0))
            assertFalse(Video3dEvidenceReconstructor3250.bothZonesVisible3250(pose(x)))
        assertFalse(Video3dEvidenceReconstructor3250.bothZonesVisible3250(pose(0.0,-15.0)))
    }

    @Test fun rejectCroppedUpperCircleAndPoseBehindCamera() {
        val high=pose(0.0,125.0)
        assertFalse(Video3dEvidenceReconstructor3250.bothZonesVisible3250(high))
        assertFalse(Video3dEvidenceReconstructor3250.bothZonesVisible3250(
            high.copy(t=doubleArrayOf(0.0,0.0,-250.0))))
    }
}
