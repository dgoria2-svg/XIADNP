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
        assertTrue("A missing wall uses a capped default inset, not invented thickness",
            result3250.accepted3250)
        assertFalse(result3250.left3250.accepted3250)
        assertFalse(result3250.right3250.accepted3250)
        assertEquals("NASAL_INSERTION_BOTH_DEFAULT_0_6",result3250.status3250)
        assertEquals(1.2f,result3250.correctionMm3250,.0001f)
        assertEquals(9.8f,result3250.bridgeCorrectedMm3250,.0001f)
    }

    @Test fun leftOnlyProducesExplicitSymmetryEstimate() {
        val result3250=measure3250(12f,null)
        assertTrue(result3250.accepted3250)
        assertTrue(result3250.right3250.thicknessMm3250.isNaN())
        assertEquals("NASAL_INSERTION_LEFT_MEASURED_RIGHT_DEFAULT_0_6",result3250.status3250)
        val inset3250=PrecalNasalThickness3250.insertionMm3250(
            result3250.left3250.thicknessMm3250)
        assertTrue(inset3250<=.6f)
        assertEquals(inset3250+.6f,result3250.correctionMm3250,.001f)
        assertEquals(11f-inset3250-.6f,result3250.bridgeCorrectedMm3250,.001f)
    }

    @Test fun rightOnlyProducesExplicitSymmetryEstimate() {
        val result3250=measure3250(null,14f)
        assertTrue(result3250.accepted3250)
        assertTrue(result3250.left3250.thicknessMm3250.isNaN())
        assertEquals("NASAL_INSERTION_LEFT_DEFAULT_0_6_RIGHT_MEASURED",result3250.status3250)
        assertEquals(.6f+PrecalNasalThickness3250.insertionMm3250(
            result3250.right3250.thicknessMm3250),result3250.correctionMm3250,.001f)
    }

    @Test fun stronglyDiscordantObservedThicknessesMustNotBeAveraged() {
        val result3250=measure3250(12f,27f)
        assertTrue(result3250.left3250.accepted3250)
        assertTrue(result3250.right3250.accepted3250)
        assertTrue("Independent observed walls must each be capped, not averaged",
            result3250.accepted3250)
        assertEquals("NASAL_INSERTION_BOTH_MEASURED_CAP_0_6_PER_SIDE",result3250.status3250)
        assertEquals(1.2f,result3250.correctionMm3250,.001f)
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
        assertTrue("Unmeasured wall must not prevent explicit capped inset",
            got3250.accepted3250)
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

    @Test fun reflectionsInsideRimDoNotFinishWallBeforeLastWhite() {
        val b3250=ByteArray(w3250*h3250)
        putCircle3250(b3250,cxLeft3250,r3250)
        putCircle3250(b3250,cxRight3250,r3250)
        // Three white impacts: first real border, bright reflection and
        // last real border; the black following the reflection is SHORT.
        putCircle3250(b3250,cxLeft3250,r3250+5f)
        putCircle3250(b3250,cxRight3250,r3250+5f)
        putCircle3250(b3250,cxLeft3250,r3250+12f)
        putCircle3250(b3250,cxRight3250,r3250+12f)
        val got3250=PrecalNasalThickness3250.measure3250(
            b3250,w3250,h3250,ppm3250,
            circle3250(cxLeft3250,r3250),
            circle3250(cxRight3250,r3250),11f)
        assertTrue("left=${got3250.left3250}",got3250.left3250.accepted3250)
        assertTrue("right=${got3250.right3250}",got3250.right3250.accepted3250)
        assertEquals(1.2f,got3250.left3250.thicknessMm3250,.25f)
        assertTrue("Do not finish at 5px reflection",
            got3250.left3250.thicknessMm3250>.9f)
        assertTrue(got3250.left3250.pairs3250.all{
            it.blackEnough3250 && it.blackAfterMm3250>11f*.5f
        })
    }

    @Test fun blackMustExtendBeyondHalfOfActualBridgeNotFixedNineMillimeters() {
        val b3250=ByteArray(w3250*h3250)
        putCircle3250(b3250,cxLeft3250,r3250)
        putCircle3250(b3250,cxRight3250,r3250)
        putCircle3250(b3250,cxLeft3250,r3250+12f)
        putCircle3250(b3250,cxRight3250,r3250+12f)
        // Central bridge/reflective trace interrupts black ~5mm after
        // left nasal white. Only a real >half-bridge stretch can certify it.
        for(y3250 in (cy3250-48f).roundToInt()..(cy3250+48f).roundToInt()) {
            b3250[y3250*w3250+250]=1
        }
        val shorterBridge3250=PrecalNasalThickness3250.measure3250(
            b3250,w3250,h3250,ppm3250,
            circle3250(cxLeft3250,r3250),
            circle3250(cxRight3250,r3250),8f)
        val longerBridge3250=PrecalNasalThickness3250.measure3250(
            b3250,w3250,h3250,ppm3250,
            circle3250(cxLeft3250,r3250),
            circle3250(cxRight3250,r3250),18f)
        assertTrue("4 mm black threshold should be met on L",
            shorterBridge3250.left3250.accepted3250)
        assertFalse("9 mm threshold (18/2) fails with intervening white",
            longerBridge3250.left3250.accepted3250)
        assertTrue("Unverified wall is reported explicitly, not inferred",
            longerBridge3250.left3250.reason3250 in setOf(
                "BLACK_AFTER_LAST_WHITE_SHORTER_THAN_HALF_BRIDGE",
                "NASAL_PAIR_TOO_SHORT"))
        assertEquals(.6f,PrecalNasalThickness3250.insertionMm3250(
            longerBridge3250.left3250.thicknessMm3250),.0001f)
    }

    @Test fun nasalTrackingContinuesDownYAcrossMissingBinaryRows() {
        val b3250=ByteArray(w3250*h3250)
        putCircle3250(b3250,cxLeft3250,r3250)
        putCircle3250(b3250,cxRight3250,r3250)
        // Three REAL fragments of each outer nasal curve. The missing
        // horizontal scan rows must not be invented or terminate tracking.
        // Every uninterrupted fragment by itself is shorter than the
        // required coherent Y span.
        val bands3250=listOf(98..116,130..146,162..179)
        for(cx3250 in listOf(cxLeft3250,cxRight3250)) {
            for(i3250 in 0 until 25000) {
                val t3250=2.0*PI*i3250/25000
                val x3250=(cx3250+(r3250+12f)*cos(t3250)).roundToInt()
                val y3250=(cy3250+(r3250+12f)*sin(t3250)).roundToInt()
                if(x3250 in 0 until w3250 && y3250 in 0 until h3250 &&
                    bands3250.any{y3250 in it})
                    b3250[y3250*w3250+x3250]=1
            }
        }
        val got3250=PrecalNasalThickness3250.measure3250(
            b3250,w3250,h3250,ppm3250,
            circle3250(cxLeft3250,r3250),
            circle3250(cxRight3250,r3250),11f)
        assertTrue("left=${got3250.left3250}",got3250.left3250.accepted3250)
        assertTrue("right=${got3250.right3250}",got3250.right3250.accepted3250)
        for(side3250 in listOf(got3250.left3250,got3250.right3250)) {
            assertTrue(side3250.pairs3250.any{it.yPx3250<116f})
            assertTrue(side3250.pairs3250.any{it.yPx3250>162f})
            assertTrue("No fabricated rows",side3250.pairs3250.all{
                pair3250->bands3250.any{pair3250.yPx3250.roundToInt() in it}
            })
            assertTrue(side3250.pairs3250.all{it.blackEnough3250})
        }
    }

    @Test fun trackingMustNotBridgeAnArbitrarilyLongMissingNasalsWall() {
        val b3250=ByteArray(w3250*h3250)
        putCircle3250(b3250,cxLeft3250,r3250)
        putCircle3250(b3250,cxRight3250,r3250)
        // A long absent interval cannot be treated as observed continuity.
        val bands3250=listOf(94..106,174..183)
        for(i3250 in 0 until 25000) {
            val t3250=2.0*PI*i3250/25000
            val x3250=(cxLeft3250+(r3250+12f)*cos(t3250)).roundToInt()
            val y3250=(cy3250+(r3250+12f)*sin(t3250)).roundToInt()
            if(x3250 in 0 until w3250 && y3250 in 0 until h3250 &&
                bands3250.any{y3250 in it})
                b3250[y3250*w3250+x3250]=1
        }
        val got3250=PrecalNasalThickness3250.measure3250(
            b3250,w3250,h3250,ppm3250,
            circle3250(cxLeft3250,r3250),
            circle3250(cxRight3250,r3250),11f)
        assertFalse("Missing 6.8 mm of the wall must remain unverified",
            got3250.left3250.accepted3250)
        assertTrue("Default insertion is available despite missing wall evidence",
            got3250.accepted3250)
        assertEquals(.6f,PrecalNasalThickness3250.insertionMm3250(
            got3250.left3250.thicknessMm3250),.0001f)
    }

    @Test fun insertionIsAtMost06PerSideAndCanBeLess() {
        assertEquals(.3f,PrecalNasalThickness3250.insertionMm3250(.6f),1e-6f)
        assertEquals(.6f,PrecalNasalThickness3250.insertionMm3250(1.2f),1e-6f)
        assertEquals(.6f,PrecalNasalThickness3250.insertionMm3250(3f),1e-6f)
        assertEquals(.6f,PrecalNasalThickness3250.insertionMm3250(Float.NaN),1e-6f)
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
