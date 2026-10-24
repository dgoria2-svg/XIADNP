package com.dg.precaldnp.vision

import org.junit.Assert.*
import org.junit.Test

class PrecalDepthReadout3250Test {
    private val depth=FaceDepthAudit3250.fromRaw3250(-.1f,-.02f,.01f,.01f,0L)
    @Test fun relativeZBecomesAnExplicitlyEstimatedProxyNotAVertexMeasurement() {
        val r=PrecalDepthReadout3250.estimate3250(depth,2000,58.5f,58.5f)
        assertEquals(12.0,r.irisBridgeEstimatedMm3250,.001)
        assertEquals(1.03,r.legacyFactor3250,.00001)
        assertTrue(r.vertexDistanceMm3250.isNaN())
    }
    @Test fun refusesMmWhenIrisScaleIsMissingOrInconsistent() {
        assertTrue(PrecalDepthReadout3250.estimate3250(depth,2000,null,58.5f).irisBridgeEstimatedMm3250.isNaN())
        assertTrue(PrecalDepthReadout3250.estimate3250(depth,2000,20f,60f).irisBridgeEstimatedMm3250.isNaN())
    }
}
