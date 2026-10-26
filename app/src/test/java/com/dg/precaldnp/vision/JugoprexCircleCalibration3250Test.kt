package com.dg.precaldnp.vision

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
class JugoprexCircleCalibration3250Test {
    private data class Sweep(val radius: Double,val coverage: Double,val madRel: Double)
    private fun sweep(edges: ByteArray,w: Int=500,h: Int=500,cx: Double=250.0,cy: Double=250.0,r0: Double=180.0): Sweep {
        val method=TemplateGeometryRectifier3250::class.java.declaredMethods.firstOrNull {it.name=="radialSweep3250"}
        assertNotNull("Calibration must expose the actual copied Jugoprex sweep",method)
        method!!.isAccessible=true
        val result=method.invoke(TemplateGeometryRectifier3250,edges,w,h,cx,cy,r0)
        fun number(name: String): Double {
            val field=result.javaClass.getDeclaredField(name);field.isAccessible=true
            return field.getDouble(result)
        }
        return Sweep(number("radius"),number("coverage"),number("madRel"))
    }
    private fun ring(radiusAt: (Double)->Double?): ByteArray {
        val out=ByteArray(500*500)
        for(k in 0 until 3600) {
            val angle=k*Math.PI/1800.0
            val radius=radiusAt(angle)?:continue
            val x=(250+radius*cos(angle)).roundToInt();val y=(250+radius*sin(angle)).roundToInt()
            if(x in 0 until 500 && y in 0 until 500)out[y*500+x]=(-1).toByte()
        }
        return out
    }
    @Test fun calibrationHasJugoprexEntryAndNoOtsuFallback() {
        val names=TemplateGeometryRectifier3250::class.java.declaredMethods.map {it.name}
        assertTrue("The chosen Jugoprex detector must exist",names.contains("detectCircleRectified3250"))
        assertFalse("No Otsu detector/helper can remain as fallback",names.any {it.contains("otsu",ignoreCase=true)})
    }
    @Test fun exactObservedRingRetainsRadiusAndFullCoverage() {
        val r=sweep(ring{180.0})
        assertEquals(180.0,r.radius,0.0);assertEquals(1.0,r.coverage,0.0);assertEquals(0.0,r.madRel,0.0)
    }
    @Test fun twoFlanksChooseNearestToHoughRatherThanAveraging() {
        val a=ring{180.0};val b=ring{190.0}
        for(i in a.indices)if(b[i].toInt()!=0)a[i]=b[i]
        assertEquals(180.0,sweep(a).radius,0.0)
        assertEquals(190.0,sweep(a,r0=190.0).radius,0.0)
    }
    @Test fun missingEvidenceDoesNotFabricateRadius() {
        val r=sweep(ByteArray(500*500))
        assertTrue(r.radius.isNaN());assertEquals(0.0,r.coverage,0.0);assertTrue(r.madRel.isInfinite())
    }
    @Test fun partialArcReportsObservedCoverage() {
        val r=sweep(ring { if(it<Math.PI/2)180.0 else null })
        assertEquals(180.0,r.radius,0.0);assertEquals(.25,r.coverage,.02)
    }
    @Test fun medianDoesNotFollowMinorityRadialOutliers() {
        val r=sweep(ring {if(it<Math.PI/6)190.0 else 180.0})
        assertEquals(180.0,r.radius,0.0);assertEquals(0.0,r.madRel,0.0)
    }
}
