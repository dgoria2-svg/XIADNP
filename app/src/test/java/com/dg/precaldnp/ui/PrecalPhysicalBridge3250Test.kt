package com.dg.precaldnp.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt
import kotlin.math.sin

/** Independent binary-only physical bridge. FIL has X origins but NO Y. */
class PrecalPhysicalBridge3250Test {
    private val w3250=600
    private val h3250=330
    private val ppm3250=10f
    private val leftX3250=220f
    private val rightX3250=350f

    private fun put3250(b3250:ByteArray,x3250:Int,y3250:Int) {
        if(x3250 in 0 until w3250 && y3250 in 0 until h3250)
            b3250[y3250*w3250+x3250]=1
    }
    private fun binary3250(includeRight3250:Boolean=true,
                           leftThickness3250:Int=12):ByteArray {
        val b3250=ByteArray(w3250*h3250)
        for(y3250 in 90..230) {
            val bend3250=(3*sin((y3250-150)/38.0)).roundToInt()
            val li3250=leftX3250.toInt()+bend3250
            val ri3250=rightX3250.toInt()-bend3250
            // Three separated, observed white ridges form each physical wall.
            // No solid fill, no artificial rim interior from the FIL.
            for(dx3250 in 0..2)put3250(b3250,li3250+dx3250,y3250)
            put3250(b3250,li3250+6,y3250)
            put3250(b3250,li3250+leftThickness3250,y3250)
            if(includeRight3250) {
                for(dx3250 in 0..2)put3250(b3250,ri3250-dx3250,y3250)
                put3250(b3250,ri3250-7,y3250)
                put3250(b3250,ri3250-16,y3250)
            }
        }
        return b3250
    }
    private fun read3250(b3250:ByteArray)=
        PrecalPhysicalBridge3250.measure3250(b3250,w3250,h3250,ppm3250,
            leftX3250,rightX3250,13f)

    @Test fun bothPhysicalWallsIndependentOfFilYCanBeCompared() {
        val result3250=read3250(binary3250())
        assertTrue("L: "+result3250.left3250,result3250.left3250.accepted3250)
        assertTrue("R: "+result3250.right3250,result3250.right3250.accepted3250)
        assertEquals("OBSERVED_PHYSICAL_BRIDGE_AUDIT_ONLY",result3250.status3250)
        assertEquals(1.2f,result3250.left3250.thicknessMm3250,.21f)
        assertEquals(1.6f,result3250.right3250.thicknessMm3250,.21f)
        assertEquals(.6f,result3250.left3250.correctionMm3250,.0001f)
        assertEquals(.6f,result3250.right3250.correctionMm3250,.0001f)
        assertEquals(1.2f,result3250.proposedCorrectionMm3250,.001f)
        assertEquals(result3250.minInternalWallsMm3250-1.2f,
            result3250.physicalOmaBridgeMm3250,.001f)
        assertTrue(result3250.minInternalWallsMm3250 in 12f..13f)
        assertTrue(result3250.minNasalFreeMm3250<result3250.minInternalWallsMm3250)
        assertTrue(result3250.minInternalAtYPx3250>0)
        val ly3250=result3250.left3250.observed3250.map{it.yPx3250}.toSet()
        val ry3250=result3250.right3250.observed3250.map{it.yPx3250}.toSet()
        assertTrue(result3250.minInternalAtYPx3250 in ly3250)
        assertTrue(result3250.minInternalAtYPx3250 in ry3250)
    }

    @Test fun missingWallMustNotProduceSymmetricalBridgeCorrection() {
        val result3250=read3250(binary3250(includeRight3250=false))
        assertTrue(result3250.left3250.accepted3250)
        assertFalse(result3250.right3250.accepted3250)
        assertFalse(result3250.bilateral3250)
        assertTrue(result3250.proposedCorrectionMm3250.isNaN())
        assertTrue(result3250.minInternalWallsMm3250.isNaN())
        assertEquals("INCOMPLETE_PHYSICAL_WALLS_NO_SYMMETRY",result3250.status3250)
    }

    @Test fun isolatedWhiteCannotChangePhysicalMinimum() {
        val b3250=binary3250()
        // False one-row nasal reflections inside the physical gap.
        for(x3250 in 272..284)put3250(b3250,x3250,159)
        val got3250=read3250(b3250)
        assertTrue(got3250.bilateral3250)
        assertTrue("outlier is not the physical wall",got3250.minNasalFreeMm3250>7f)
    }

    @Test fun correctionBelowCapIsExactlyHalfRealMeasuredWidth() {
        val got3250=read3250(binary3250(leftThickness3250=6))
        assertTrue(got3250.left3250.accepted3250)
        assertEquals(.3f,got3250.left3250.correctionMm3250,.06f)
    }

    @Test fun whiteBridgeMaterialDoesNotEraseTwoObservedPhysicalNasalWalls() {
        val b3250=binary3250()
        for(y3250 in 90..230) {
            // The real bridge is WHITE: it crosses the inter-rim interval.
            // Neither its fill nor its reflections may be confused with
            // the independently tracked nasal walls near the FIL-X origins.
            for(x3250 in 266..279)put3250(b3250,x3250,y3250)
            for(x3250 in 291..303)put3250(b3250,x3250,y3250)
        }
        val got3250=read3250(b3250)
        assertTrue(got3250.bilateral3250)
        assertEquals("OBSERVED_PHYSICAL_BRIDGE_AUDIT_ONLY",got3250.status3250)
        assertTrue(got3250.minInternalWallsMm3250 in 12f..13f)
        assertTrue(got3250.proposedCorrectionMm3250.isFinite())
    }

    @Test fun anExtraWhiteLineInsideBridgeCannotBecomeTheOppositeRim() {
        val b3250=binary3250()
        for(y3250 in 90..230) {
            for(x3250 in 303..305)put3250(b3250,x3250,y3250)
        }
        val got3250=read3250(b3250)
        assertEquals("OBSERVED_PHYSICAL_BRIDGE_AUDIT_ONLY",got3250.status3250)
        assertTrue(got3250.minInternalWallsMm3250 in 12f..13f)
        assertTrue(got3250.proposedCorrectionMm3250.isFinite())
    }

    @Test fun physicalNominal18PersistsEvenWithWhiteBridgeCrossbar() {
        val b3250=ByteArray(600*330)
        // FIL-X references alone: the actual white walls are observed at
        // x=220 and x=400; they occupy the SAME Y, with a white crossbar.
        for(y3250 in 90..230) {
            for(x3250 in 220..223)put3250(b3250,x3250,y3250)
            put3250(b3250,232,y3250)
            for(x3250 in 397..400)put3250(b3250,x3250,y3250)
            put3250(b3250,384,y3250)
            // Horizontal white material physically joins the rims.
            if(y3250 in 130..145)
                for(x3250 in 235..382)put3250(b3250,x3250,y3250)
        }
        val got3250=PrecalPhysicalBridge3250.measure3250(
            b3250,600,330,10f,220f,400f,18f)
        assertTrue(got3250.bilateral3250)
        assertTrue("physical nominal: "+got3250.minInternalWallsMm3250,
            got3250.minInternalWallsMm3250 in 17.7f..18.3f)
        assertTrue(got3250.proposedCorrectionMm3250.isFinite())
    }

    @Test fun itDoesNotSelectSparseRightEvidenceAgainstLongLeftWall() {
        val b3250=binary3250()
        for(y3250 in 90..230) {
            if(y3250 !in 90..110)
                for(x3250 in 290..380)b3250[y3250*w3250+x3250]=0
        }
        val got3250=read3250(b3250)
        assertTrue(got3250.left3250.accepted3250)
        assertFalse(got3250.right3250.accepted3250)
        assertTrue(got3250.minInternalWallsMm3250.isNaN())
        assertTrue(got3250.proposedCorrectionMm3250.isNaN())
    }

    @Test fun independentWallsAtDifferentYDoNotGenerateAPhysicalGap() {
        val b3250=binary3250()
        for(y3250 in 90..230) {
            for(x3250 in 0 until w3250) {
                if((y3250<160&&x3250>300)||
                   (y3250>=160&&x3250<300))
                    b3250[y3250*w3250+x3250]=0
            }
        }
        val got3250=read3250(b3250)
        assertTrue(got3250.left3250.accepted3250)
        assertTrue(got3250.right3250.accepted3250)
        assertTrue(got3250.minInternalWallsMm3250.isNaN())
        assertTrue(got3250.proposedCorrectionMm3250.isNaN())
        assertEquals("NO_SHARED_Y_WITH_CONGRUENT_BILATERAL_CURVES",
            got3250.status3250)
    }

    @Test fun invalidScaleIsNeverSilentlyReplaced() {
        var threw3250=false
        try {
            PrecalPhysicalBridge3250.measure3250(ByteArray(4),2,2,0f,
                leftX3250,rightX3250,13f)
        } catch (_3250:IllegalArgumentException) {threw3250=true}
        assertTrue(threw3250)
    }
}
