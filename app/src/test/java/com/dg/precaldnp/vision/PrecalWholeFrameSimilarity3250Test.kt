package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class PrecalWholeFrameSimilarity3250Test {
    private fun distance(a:Point3250,b:Point3250):Float =
        hypot(a.x3250-b.x3250,a.y3250-b.y3250)

    @Test fun globalTransformKeepsBothLensesAndBridgeOnSameUniformScale() {
        val sourceL=Point3250(80f,50f); val sourceR=Point3250(730f,50f)
        val frame=checkNotNull(PrecalWholeFrameSimilarity3250.build3250(
            sourceL,sourceR,10f,Point3250(190f,100f),Point3250(515f,100f),
            0,0,5f,1.02f))
        val a=Point3250(120f,70f)
        val b=Point3250(350f,40f) // bridge
        val c=Point3250(690f,100f)
        val pose=PrecalWholeFrameSimilarity3250.Pose3250(4f,-3f,2f,1.015f)
        val expected=5f/10f*1.02f*1.015f
        assertEquals(distance(a,b)*expected,
            distance(frame.map3250(a,pose),frame.map3250(b,pose)),.002f)
        assertEquals(distance(b,c)*expected,
            distance(frame.map3250(b,pose),frame.map3250(c,pose)),.002f)
        assertEquals(distance(a,c)*expected,
            distance(frame.map3250(a,pose),frame.map3250(c,pose)),.002f)
        assertEquals(expected*10f, frame.baseFacePxPerMm3250*frame.z3250*pose.scaleFactor3250,.002f)
    }

    @Test fun sourceBridgeMeasuredUsingCalibratedNasalExtremaNotCrosses() {
        val left=List<Point3250?>(800){i->Point3250(
            300f+60f*kotlin.math.cos(2.0*Math.PI*i/800.0).toFloat(),
            100f+60f*kotlin.math.sin(2.0*Math.PI*i/800.0).toFloat())}
        val right=List<Point3250?>(800){i->Point3250(
            530f+60f*kotlin.math.cos(2.0*Math.PI*i/800.0).toFloat(),
            100f+60f*kotlin.math.sin(2.0*Math.PI*i/800.0).toFloat())}
        val measured=checkNotNull(PrecalWholeFrameSimilarity3250.measureBridge3250(left,right,10f))
        assertEquals(11f,measured.boxingGapMm3250,.001f)
    }

    @Test fun refusesLargeScaleCorrection() {
        try {
            PrecalWholeFrameSimilarity3250.Pose3250(scaleFactor3250=1.05f)
            fail("Must reject deformation")
        } catch (_:IllegalArgumentException) {}
    }
}
