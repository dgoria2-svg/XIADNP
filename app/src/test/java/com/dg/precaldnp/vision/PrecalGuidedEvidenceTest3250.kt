package com.dg.precaldnp.vision

import org.junit.Assert.*
import org.junit.Test

class PrecalGuidedEvidenceTest3250 {
    private val w = 41
    private val h = 31
    private fun index(x: Int, y: Int) = y * w + x
    private class Fixture(val w: Int, val h: Int) {
        val direct = ByteArray(w * h)
        val nms = ByteArray(w * h)
        val mask = ByteArray(w * h)
        val hard = ByteArray(w * h)
        val angles = FloatArray(w * h) { 90f }
        fun run() = PrecalGuidedEvidence3250.prepare3250(w, h, direct, nms, angles, mask, hard)
    }
    private fun line(): Fixture = Fixture(w, h).apply {
        for (x in 4..36) {
            val i = index(x, 10)
            mask[i] = 1
            nms[i] = 45
            if (x <= 10 || x >= 30) { direct[i] = 1; nms[i] = 100 }
        }
    }

    @Test fun selectionBandIncludesVisibleCyanWithoutRelabelingItAsImageEvidence() {
        val mask=ByteArray(21); for(i in listOf(8,9,10,11))mask[i]=1
        val image=PrecalGuidedEvidence3250.Result3250(7,3,ByteArray(21),ByteArray(21),FloatArray(21),
            ByteArray(21),IntArray(21){-1},ByteArray(21),ByteArray(21))
        image.edgeU83250[8]=1; image.origins3250[8]=1; image.imageScores3250[8]=100
        image.edgeU83250[9]=1; image.origins3250[9]=2; image.imageScores3250[9]=45
        image.priorOnlyU83250[10]=1
        val frame=PrecalGuidedEvidence3250.Frame3250(7,3,100,200,mask,
            PrecalGuidedEvidence3250.Pose3250(3f,30f,0f,4.2f),true,false)
        val selected=PrecalGuidedEvidence3250.selectionBand3250(frame,
            listOf(PrecalGuidedEvidence3250.PlacedResult3250(100,200,image)))
        assertEquals(3,selected.edgeU83250.count{it.toInt()!=0})
        assertEquals(1,selected.origins3250[8].toInt());assertEquals(2,selected.origins3250[9].toInt())
        assertEquals("PROJECTED_PRECAL",selected.point3250(3,1).origin3250.name)
        assertEquals(0,selected.edgeU83250[11].toInt()) // not cyan in the displayed union
        assertEquals(0,image.edgeU83250[10].toInt()) // immutable measured input
        assertEquals(0,selected.edgeU83250[0].toInt())
    }

    @Test fun sharedSelectionCropsCarryBothRoiOffsetsAndProvenance() {
        val image=PrecalGuidedEvidence3250.Result3250(7,3,ByteArray(21),ByteArray(21),FloatArray(21),
            ByteArray(21),IntArray(21){-1},ByteArray(21),ByteArray(21))
        image.edgeU83250[10]=1;image.origins3250[10]=2;image.imageScores3250[10]=45;image.gapIds3250[10]=7
        val cropped=PrecalGuidedEvidence3250.cropResult3250(image,100,200,102,201,4,2)
        assertEquals(4,cropped.width3250);assertEquals(2,cropped.height3250)
        assertEquals(2,cropped.point3250(1,0).origin3250.ordinal)
        assertEquals(45,cropped.point3250(1,0).imageScore3250);assertEquals(7,cropped.point3250(1,0).gapId3250)
        assertEquals(1,cropped.edgeU83250.count{it.toInt()!=0})
    }

    @Test fun consultsWeakImagePixelsBetweenTwoObservedEnds() {
        val f = line()
        val result = f.run()
        assertEquals(33, result.edgeU83250.count { it.toInt() != 0 })
        assertEquals(19, result.origins3250.count { it.toInt() == 2 })
        assertEquals(PrecalGuidedEvidence3250.Origin3250.RECOVERED,
            result.point3250(20, 10).origin3250)
        assertEquals(45, result.point3250(20, 10).imageScore3250)
        assertTrue(result.point3250(20, 10).gapId3250 >= 0)
    }

    @Test fun doesNotTurnAnImageGapIntoMeasuredPriorPixels() {
        val f = line()
        for (x in 11..29) f.nms[index(x, 10)] = 0
        val result = f.run()
        assertEquals(14, result.edgeU83250.count { it.toInt() != 0 })
        assertEquals(0, result.edgeU83250[index(20, 10)].toInt())
        assertTrue(result.priorOnlyU83250[index(20, 10)].toInt() != 0)
    }

    @Test fun excludesStrongDirtOutsideTheRegisteredMaterial() {
        val f = line()
        f.direct[index(2, 29)] = 1; f.nms[index(2, 29)] = 255.toByte()
        val result = f.run()
        assertEquals(0, result.edgeU83250[index(2, 29)].toInt())
        assertTrue(result.rejectedU83250[index(2, 29)].toInt() != 0)
        assertEquals(1, f.direct[index(2, 29)].toInt())
    }

    @Test fun requiresBothEndsForRecovery() {
        val f = line()
        for (x in 30..36) { f.direct[index(x, 10)] = 0; f.nms[index(x, 10)] = 45 }
        val result = f.run()
        assertEquals(0, result.origins3250.count { it.toInt() == 2 })
        assertEquals(7, result.edgeU83250.count { it.toInt() != 0 })
    }

    @Test fun respectsTheHardVetoWhileConsultingAWeakGap() {
        val f = line()
        f.hard[index(20, 10)] = 1
        val result = f.run()
        assertEquals(14, result.edgeU83250.count { it.toInt() != 0 })
        assertEquals(0, result.origins3250.count { it.toInt() == 2 })
    }

    @Test fun rejectsAWeakPathWhoseGradientChangesDirection() {
        val f = line()
        for (x in 18..22) f.angles[index(x, 10)] = 0f
        assertEquals(0, f.run().origins3250.count { it.toInt() == 2 })
    }

    @Test fun doesNotRecoverAWeakDanglingBranch() {
        val f = line()
        // Diagonal travel is allowed by the 90-degree normals; pruning must reject the branch.
        for (y in 11..14) f.nms[index(20+y-10, y)] = 45
        val result = f.run()
        assertEquals(19, result.origins3250.count { it.toInt() == 2 })
        assertEquals(0, result.edgeU83250[index(24, 14)].toInt())
    }

    @Test fun canRecoverAGapOnAnOtherwiseClosedObservedContour() {
        val f = Fixture(w, h)
        for (x in 5..35) for (y in listOf(5, 25)) {
            val i = index(x, y); f.mask[i] = 1; f.direct[i] = 1; f.nms[i] = 100
        }
        for (y in 5..25) for (x in listOf(5, 35)) {
            val i = index(x, y); f.mask[i] = 1; f.direct[i] = 1; f.nms[i] = 100; f.angles[i] = 0f
        }
        for (x in 12..28) { f.direct[index(x, 5)] = 0; f.nms[index(x, 5)] = 45 }
        assertEquals(17, f.run().origins3250.count { it.toInt() == 2 })
    }

    @Test fun neverRecoversSubthresholdImageScores() {
        val f = line()
        for (x in 11..29) f.nms[index(x, 10)] = 29
        assertEquals(0, f.run().origins3250.count { it.toInt() == 2 })
    }

    @Test fun preservesDirectAndRecoveredProvenanceAtTheSameImageCoordinates() {
        val f = line()
        val original = f.direct.copyOf()
        val result = f.run()
        assertArrayEquals(original, f.direct)
        assertEquals(PrecalGuidedEvidence3250.Origin3250.DNP, result.point3250(5, 10).origin3250)
        assertEquals(PrecalGuidedEvidence3250.Origin3250.RECOVERED, result.point3250(20, 10).origin3250)
        assertEquals(0f, result.point3250(20, 10).priorDistancePx3250, 0f)
        for (i in result.edgeU83250.indices) if (result.edgeU83250[i].toInt() != 0)
            assertTrue("Every supplied pixel must exist in the image", f.direct[i].toInt() != 0 || (f.nms[i].toInt() and 255) >= 30)
    }

    @Test fun cropsTheSharedMaskUsingBothGlobalOffsets() {
        val mask = ByteArray(20 * 10)
        mask[6 * 20 + 12] = 1
        val cropped = PrecalGuidedEvidence3250.cropMask3250(mask, 20, 10, 100, 200, 108, 204, 8, 5)
        assertEquals(1, cropped[2 * 8 + 4].toInt())
        assertEquals(1, cropped.count { it.toInt() != 0 })
    }

    @Test fun keepsTheExistingPathWhenRegistrationIsUnavailableOrAtItsSearchLimit() {
        val f=line()
        val frame=PrecalGuidedEvidence3250.Frame3250(w,h,100,200,f.mask,
            PrecalGuidedEvidence3250.Pose3250(0f,0f,0f,4.5f),true,false)
        assertNull(PrecalGuidedEvidence3250.prepareRegistered3250(frame.copy(available3250=false),100,200,
            w,h,f.direct,f.nms,f.angles,f.hard))
        assertNull(PrecalGuidedEvidence3250.prepareRegistered3250(frame.copy(boundary3250=true),100,200,
            w,h,f.direct,f.nms,f.angles,f.hard))
        assertNotNull(PrecalGuidedEvidence3250.prepareRegistered3250(frame,100,200,w,h,f.direct,f.nms,f.angles,f.hard))
        assertNull(PrecalGuidedEvidence3250.prepareRegistered3250(frame,500,600,w,h,f.direct,f.nms,f.angles,f.hard))
    }
}
