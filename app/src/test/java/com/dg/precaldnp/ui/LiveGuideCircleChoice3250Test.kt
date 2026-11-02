package com.dg.precaldnp.ui

import org.junit.Assert.*
import org.junit.Test

class LiveGuideCircleChoice3250Test {
    private val target=LiveGuideCircleChoice3250.Circle3250(225f,240f,83f)
    @Test fun logCandidatesDoNotUseTheFirstHoughResult() {
        val real=LiveGuideCircleChoice3250.Circle3250(238.72f,243.84f,88.75f)
        val candidates=listOf(LiveGuideCircleChoice3250.Circle3250(439.68f,242.56f,164.91f),
            LiveGuideCircleChoice3250.Circle3250(225.92f,248.96f,193.07f),real)
        assertEquals(real,LiveGuideCircleChoice3250.select3250(candidates,target,640,480))
    }
    @Test fun noReferenceCandidateMeansNoCircleRatherThanAnotherObject() {
        assertNull(LiveGuideCircleChoice3250.select3250(listOf(
            LiveGuideCircleChoice3250.Circle3250(439.68f,242.56f,164.91f)),target,640,480))
        assertNull(LiveGuideCircleChoice3250.select3250(emptyList(),target,640,480))
    }
    @Test fun realMisalignmentRemainsVisibleAndPartialCirclesAreRejected() {
        val moved=LiveGuideCircleChoice3250.Circle3250(280f,275f,100f)
        assertEquals(moved,LiveGuideCircleChoice3250.select3250(listOf(moved),target,640,480))
        assertNull(LiveGuideCircleChoice3250.select3250(listOf(
            LiveGuideCircleChoice3250.Circle3250(Float.NaN,240f,83f),
            LiveGuideCircleChoice3250.Circle3250(20f,240f,83f)),target,640,480))
    }
}
