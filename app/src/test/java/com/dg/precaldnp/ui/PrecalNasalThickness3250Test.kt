package com.dg.precaldnp.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class PrecalNasalThickness3250Test {
    private val w3250=480
    private val h3250=260
    private val ppm3250=10f
    private val cxLeft3250=130f
    private val cxRight3250=350f
    private val cy3250=130f
    private val r3250=55f
    private fun circle3250(cx3250:Float,rad3250:Float):List<PrecalNasalThickness3250.Point3250> =
        (0 until 800).map {i3250 ->
            val t3250=2.0*PI*i3250/800
            PrecalNasalThickness3250.Point3250(
                cx3250+(rad3250*cos(t3250)).toFloat(),
                cy3250+(rad3250*sin(t3250)).toFloat())
        }
    private fun putCircle3250(b3250:ByteArray,cx3250:Float,radius3250:Float) {
        for(i3250 in 0 until 25000) {
            val t3250=2.0*PI*i3250/25000
            val x3250=(cx3250+radius3250*cos(t3250)).roundToInt()
            val y3250=(cy3250+radius3250*sin(t3250)).roundToInt()
            if(x3250 in 0 until w3250&&y3250 in 0 until h3250)
                b3250[y3250*w3250+x3250]=1
        }
    }
    private fun measure3250(leftOuterPx3250:Float?,rightOuterPx3250:Float?)
        :PrecalNasalThickness3250.Estimate3250 {
        val b3250=ByteArray(w3250*h3250)
        putCircle3250(b3250,cxLeft3250,r3250)
        putCircle3250(b3250,cxRight3250,r3250)
        if(leftOuterPx3250!=null)putCircle3250(b3250,cxLeft3250,r3250+leftOuterPx3250)
        if(rightOuterPx3250!=null)putCircle3250(b3250,cxRight3250,r3250+rightOuterPx3250)
        return PrecalNasalThickness3250.measure3250(b3250,w3250,h3250,ppm3250,
            circle3250(cxLeft3250,r3250),circle3250(cxRight3250,r3250),11f)
    }

    @Test fun twoVisibleNasalWallsYieldCalibratedHalfThicknessEstimate() {
        val result3250=measure3250(12f,14f)
        assertTrue("left=${result3250.left3250}",result3250.left3250.accepted3250)
        assertTrue("right=${result3250.right3250}",result3250.right3250.accepted3250)
        assertTrue(result3250.accepted3250)
        assertEquals(1.2f,result3250.left3250.thicknessMm3250,.25f)
        assertEquals(1.4f,result3250.right3250.thicknessMm3250,.25f)
        assertEquals(9.7f,result3250.bridgeCorrectedMm3250,.25f)
    }

    @Test fun missingSecondBoundaryCannotProduceMadeUpThickness() {
        val result3250=measure3250(null,null)
        assertFalse(result3250.accepted3250)
        assertFalse(result3250.left3250.accepted3250)
        assertTrue(result3250.bridgeCorrectedMm3250.isNaN())
    }

    @Test fun leftOnlyProducesExplicitSymmetryEstimate() {
        val result3250=measure3250(12f,null)
        assertTrue(result3250.accepted3250)
        assertTrue(result3250.right3250.thicknessMm3250.isNaN())
        assertEquals("ESTIMATED_SYMMETRIC_FROM_LEFT_ONLY",result3250.status3250)
        assertEquals(result3250.left3250.thicknessMm3250,
            result3250.correctionMm3250,.001f)
        assertEquals(11f-result3250.left3250.thicknessMm3250,
            result3250.bridgeCorrectedMm3250,.001f)
    }

    @Test fun rightOnlyProducesExplicitSymmetryEstimate() {
        val result3250=measure3250(null,14f)
        assertTrue(result3250.accepted3250)
        assertTrue(result3250.left3250.thicknessMm3250.isNaN())
        assertEquals("ESTIMATED_SYMMETRIC_FROM_RIGHT_ONLY",result3250.status3250)
        assertEquals(result3250.right3250.thicknessMm3250,
            result3250.correctionMm3250,.001f)
    }

    @Test fun stronglyDiscordantObservedThicknessesMustNotBeAveraged() {
        val result3250=measure3250(12f,27f)
        assertTrue(result3250.left3250.accepted3250)
        assertTrue(result3250.right3250.accepted3250)
        assertFalse(result3250.accepted3250)
        assertEquals("BILATERAL_THICKNESS_DISAGREEMENT",result3250.status3250)
        assertTrue(result3250.correctionMm3250.isNaN())
    }

    @Test fun shortBridgePlaqueCannotMasqueradeAsCurvedNasalWall() {
        val b3250=ByteArray(w3250*h3250)
        putCircle3250(b3250,cxLeft3250,r3250)
        putCircle3250(b3250,cxRight3250,r3250)
        // Extra nasal segment (plaquette-like): convincing in one tangent,
        // absent over the longer curved FIL neighbourhood.
        for(dy3250 in -5..5) {
            val y3250=cy3250.toInt()+dy3250
            val x3250=(cxLeft3250+r3250+12f).roundToInt()
            if(y3250 in 0 until h3250 && x3250 in 0 until w3250)
                b3250[y3250*w3250+x3250]=1
        }
        val got3250=PrecalNasalThickness3250.measure3250(
            b3250,w3250,h3250,ppm3250,
            circle3250(cxLeft3250,r3250),
            circle3250(cxRight3250,r3250),11f)
        assertFalse("A short centre-piece must not become nasal thickness",
            got3250.left3250.accepted3250)
        assertFalse(got3250.accepted3250)
        assertTrue(got3250.left3250.reason3250.contains("SHORT") ||
            got3250.left3250.reason3250.contains("NASAL") ||
            got3250.left3250.reason3250.contains("TWO"))
    }

    @Test fun concentricCurvedNasalEdgesNeedNotStayAtFixedX() {
        // The points curve with Y; no constant-X column assumption is allowed.
        val got3250=measure3250(12f,12f)
        assertTrue(got3250.left3250.toString(),got3250.left3250.accepted3250)
        assertTrue(got3250.right3250.toString(),got3250.right3250.accepted3250)
        assertEquals("OBSERVED_PARALLEL_NASAL_CURVES",
            got3250.left3250.reason3250)
        assertTrue(got3250.left3250.pairs3250.size>=10)
        val x3250=got3250.left3250.pairs3250.map {it.innerXPx3250}
        assertTrue("nasal curve bends in X as Y changes",
            x3250.maxOrNull()!!-x3250.minOrNull()!!>0f)
    }

    @Test fun negativeOrZeroSourceScaleMustBeRejected() {
        var rejected3250=false
        try {
            PrecalNasalThickness3250.measure3250(ByteArray(100),10,10,0f,
                emptyList(),emptyList(),11f)
        } catch (_3250:IllegalArgumentException) {rejected3250=true}
        assertTrue(rejected3250)
    }
}
