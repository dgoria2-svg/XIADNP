package com.dg.precaldnp.vision

import org.junit.Assert.*
import org.junit.Test

class PrecalZResearch3250Test {
    private fun input()=PrecalZResearch3250.Input3250("fixture",FaceDepthAudit3250.fromRaw3250(
        -.03f,-.025f,0f,.0125f,123L),2000,1000,true,58.5,58.5,true,true)
    @Test fun perEyeTechnicalMmRetainSignedInput() {
        val c=PrecalZResearch3250.capture3250(input())
        assertEquals(10.0,c.od3250.vertexTechnicalMm3250,1e-5)
        assertEquals(15.0,c.oi3250.vertexTechnicalMm3250,1e-5)
        assertEquals(-10.0,c.od3250.signedMm3250,1e-5)
        assertEquals(1.025,c.od3250.factor3250,1e-6)
        assertEquals(1.0375,c.oi3250.factor3250,1e-6)
        assertTrue(c.logLines3250()[1].contains("vertexTechnicalEstimateMm="))
        assertTrue(c.logLines3250()[0].contains("actualVertexMm=UNMEASURED"))
    }
    @Test fun anatomicalMappingUsesVisualSourceExplicitly() {
        val c=PrecalZResearch3250.capture3250(input().copy(visualLeftIsOd3250=false))
        assertEquals(15.0,c.od3250.vertexTechnicalMm3250,1e-5)
        assertEquals("RIGHT",c.od3250.visualSource3250)
    }
    @Test fun missingOwnScaleDoesNotBorrowOrEraseOtherEye() {
        val c=PrecalZResearch3250.capture3250(input().copy(rightDiameterPx3250=null))
        assertEquals(10.0,c.od3250.vertexTechnicalMm3250,1e-5)
        assertTrue(c.oi3250.vertexTechnicalMm3250.isNaN())
        assertEquals("OWN_IRIS_SCALE_UNAVAILABLE",c.oi3250.reason3250)
    }
    @Test fun observedZeroIsDifferentFromMissingDepth() {
        val i=input();val c=PrecalZResearch3250.capture3250(i.copy(depth3250=i.depth3250!!.copy(
            bridgeZ3250=0f,visualLeftIrisZ3250=0f,visualRightIrisZ3250=0f)))
        assertEquals(0.0,c.od3250.vertexTechnicalMm3250,0.0)
        assertEquals(1.0,c.commonFactor3250,0.0)
        val missing=PrecalZResearch3250.capture3250(i.copy(depth3250=null))
        assertTrue(missing.commonFactor3250.isNaN())
        assertEquals("UNEXPECTED_DEPTH_MISSING",missing.od3250.reason3250)
    }
    @Test fun commonAndPerEyeRemainSeparateHypotheses() {
        val c=PrecalZResearch3250.capture3250(input());val v=PrecalZResearch3250.compare3250(c,32.0,31.0,16.0)
        assertEquals(32.0,v.rawOd3250,0.0)
        assertEquals(33.0,v.commonOd3250,1e-5)
        assertEquals(31.96875,v.commonOi3250,1e-5)
        assertEquals(32.8,v.perEyeOd3250,1e-5)
        assertEquals(32.1625,v.perEyeOi3250,1e-5)
        assertEquals(16/1.0625,v.commonBridge3250,1e-5)
    }
    @Test fun noPupilSuppressesDnpButNotDepthDiagnostics() {
        val c=PrecalZResearch3250.capture3250(input().copy(oiPupilReal3250=false))
        val v=PrecalZResearch3250.compare3250(c,32.0,31.0,16.0)
        assertTrue(v.rawOi3250.isNaN());assertTrue(v.perEyeOi3250.isNaN())
        assertEquals(15.0,c.oi3250.vertexTechnicalMm3250,1e-5)
        assertTrue(v.commonBridge3250.isFinite())
    }
    @Test fun unmappedEyeIsNeverGuessed() {
        val c=PrecalZResearch3250.capture3250(input().copy(visualLeftIsOd3250=null))
        assertTrue(c.od3250.vertexTechnicalMm3250.isNaN())
        assertEquals("ANATOMICAL_MAPPING_UNAVAILABLE",c.od3250.reason3250)
    }
    @Test fun partialInvalidDepthRetainsIndependentEyeEvidence() {
        val i=input();val c=PrecalZResearch3250.capture3250(i.copy(depth3250=i.depth3250!!.copy(
            visualRightIrisZ3250=Float.NaN,valid3250=false)))
        assertEquals(10.0,c.od3250.vertexTechnicalMm3250,1e-5)
        assertTrue(c.oi3250.vertexTechnicalMm3250.isNaN())
        assertTrue(c.commonFactor3250.isNaN())
    }
    @Test fun outsideLegacyRangeRemainsVisibleRatherThanClamped() {
        val i=input();val c=PrecalZResearch3250.capture3250(i.copy(depth3250=i.depth3250!!.copy(bridgeZ3250=-.25f)))
        assertEquals(100.0,c.od3250.vertexTechnicalMm3250,1e-5)
        assertTrue(c.logLines3250()[1].contains("legacyRange=false"))
    }
}
