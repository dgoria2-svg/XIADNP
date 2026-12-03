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
    @org.junit.Test fun nasalCorrectionIsIndividualAndDoesNotInventMissingDepth() {
        val od=PrecalDepthReadout3250.correctedNasalProxy3250(15.149973539057392,3.7828828804509858)
        val oi=PrecalDepthReadout3250.correctedNasalProxy3250(14.479155077001288,2.824581426779881)
        check(kotlin.math.abs(od-11.367090658606406)<1e-9)
        check(kotlin.math.abs(oi-11.654573650221407)<1e-9)
        check(PrecalDepthReadout3250.correctedNasalProxy3250(Double.NaN,3.3).isNaN())
        check(PrecalDepthReadout3250.correctedNasalProxy3250(15.0,Double.NaN).isNaN())
        check(PrecalDepthReadout3250.correctedNasalProxy3250(3.0,3.3).isNaN())
        check(PrecalDepthReadout3250.correctedNasalProxy3250(15.0,-3.3).isNaN())
    }
}
