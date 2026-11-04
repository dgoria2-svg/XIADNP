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
        val moved=LiveGuideCircleChoice3250.Circle3250(280f,275f,88f)
        assertEquals(moved,LiveGuideCircleChoice3250.select3250(listOf(moved),target,640,480))
        assertNull(LiveGuideCircleChoice3250.select3250(listOf(
            LiveGuideCircleChoice3250.Circle3250(Float.NaN,240f,83f),
            LiveGuideCircleChoice3250.Circle3250(20f,240f,83f)),target,640,480))
    }

    private val trackerTarget3250 = LiveGuideCircleChoice3250.Circle3250(320f, 240f, 100f)
    private fun circle3250(x: Float = 320f, y: Float = 240f, r: Float = 100f) =
        LiveGuideCircleChoice3250.Circle3250(x, y, r)
    private fun track3250(
        tracker: LiveGuideCircleChoice3250.Tracker3250,
        at: Long,
        vararg circles: LiveGuideCircleChoice3250.Circle3250
    ) = tracker.track3250(circles.toList(), trackerTarget3250, 640, 480, at)

    @Test fun requiresThreeConsistentObservationsBeforeDisplaying() {
        val t = LiveGuideCircleChoice3250.Tracker3250()
        assertNull(track3250(t, 100, circle3250()))
        assertNull(track3250(t, 200, circle3250(322f)))
        assertNotNull(track3250(t, 300, circle3250(324f)))
        assertEquals("TRACKED", t.state3250)
        assertEquals(3, t.consistentFrames3250)
    }

    @Test fun abruptJumpRequiresNewTrackInsteadOfMovingCircleImmediately() {
        val t = LiveGuideCircleChoice3250.Tracker3250()
        track3250(t, 100, circle3250())
        track3250(t, 200, circle3250())
        track3250(t, 300, circle3250())
        assertNull(track3250(t, 400, circle3250(390f)))
        assertEquals("JUMP_REJECTED_REACQUIRE", t.state3250)
        assertNull(track3250(t, 500, circle3250(390f)))
        assertNotNull(track3250(t, 600, circle3250(390f)))
    }

    @Test fun missingCircleInvalidatesTrackWithoutReusingOldPosition() {
        val t = LiveGuideCircleChoice3250.Tracker3250()
        track3250(t, 100, circle3250())
        track3250(t, 200, circle3250())
        assertNotNull(track3250(t, 300, circle3250()))
        assertNull(track3250(t, 400))
        assertEquals("NO_CIRCLE_IN_SEARCH", t.state3250)
        assertNull(track3250(t, 500, circle3250()))
        assertNull(track3250(t, 600, circle3250()))
        assertNotNull(track3250(t, 700, circle3250()))
    }

    @Test fun radiusOutlierAndLongGapForceNewAcquisition() {
        val t = LiveGuideCircleChoice3250.Tracker3250()
        assertNull(track3250(t, 100, circle3250(r=140f)))
        track3250(t, 200, circle3250())
        track3250(t, 300, circle3250())
        assertNotNull(track3250(t, 400, circle3250()))
        assertNull(track3250(t, 4000, circle3250()))
        assertEquals(1, t.consistentFrames3250)
    }

    @Test fun prioritizeContinuityOverAnUnrelatedCandidateCloserToTarget() {
        val t = LiveGuideCircleChoice3250.Tracker3250()
        track3250(t, 100, circle3250(360f))
        track3250(t, 200, circle3250(359f), circle3250(320f))
        val result = track3250(t, 300, circle3250(358f), circle3250(320f))
        assertNotNull(result)
        // Display uses the median of recent real detections (360, 359, 358).
        assertEquals(359f, result!!.x3250, 0.001f)
    }

    @Test fun normalHoughRadiusFluctuationDoesNotDestroyAContinuousTrack() {
        val t = LiveGuideCircleChoice3250.Tracker3250()
        assertNull(track3250(t, 100, circle3250(r=100f)))
        assertNull(track3250(t, 200, circle3250(r=106f)))
        val third3250=track3250(t, 300, circle3250(r=98f))
        assertNotNull(third3250)
        assertEquals(100f,third3250!!.radius3250,.001f)
        assertEquals(3,t.consistentFrames3250)
    }

    @Test fun implausibleRadiusJumpStillRequiresFreshAcquisition() {
        val t = LiveGuideCircleChoice3250.Tracker3250()
        track3250(t, 100, circle3250(r=100f))
        track3250(t, 200, circle3250(r=100f))
        assertNotNull(track3250(t, 300, circle3250(r=100f)))
        assertNull(track3250(t, 400, circle3250(r=123f)))
        assertEquals("NO_CIRCLE_IN_SEARCH",t.state3250)
    }

    @Test fun nearDistanceDoesNotArmButFartherCircleCanBeTracked() {
        val near3250=circle3250(r=140f)
        val farther3250=circle3250(r=70f)
        assertNull(LiveGuideCircleChoice3250.select3250(
            listOf(near3250),trackerTarget3250,640,480))
        assertEquals(farther3250,LiveGuideCircleChoice3250.select3250(
            listOf(farther3250),trackerTarget3250,640,480))
    }
}
