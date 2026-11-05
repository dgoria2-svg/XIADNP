package com.dg.precaldnp.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Visual-only A4 geometry, no capture or official scale touched.
 * Input points are actual CameraX PreviewView pixels (TL TR BR BL).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
class LiveA4PreviewProjection3250Test {
    @Test fun samePrintedA4TracksTwoDifferentObservedSizesWithoutFixedMultiplier() {
        fun check(scale:Float,tx:Float,ty:Float) {
            fun points(xy:FloatArray)=FloatArray(xy.size){ i ->
                xy[i]*scale+(if(i%2==0)tx else ty)
            }
            val markers=points(floatArrayOf(
                30f,16.805f, 180f,16.805f,
                180f,166.805f, 30f,166.805f))
            val projected=assertNotNull(LiveA4PreviewProjection3250.project3250(
                markers,tx+105f*scale,ty+91.805f*scale,50f*scale))
            val paper=points(floatArrayOf(
                0f,0f, 210f,0f, 210f,297f, 0f,297f))
            val frame=points(floatArrayOf(
                15f,190f, 195f,190f,195f,270f, 15f,270f))
            for(i in paper.indices)assertEquals(paper[i],projected.paper3250[i],.05f)
            for(i in frame.indices)assertEquals(frame[i],projected.frame3250[i],.05f)
            assertEquals(0f,projected.circleCentreErrorPx3250,.05f)
            assertEquals(0f,projected.circleRadiusErrorFraction3250,.001f)
        }
        check(2.2f,120f,90f)
        check(2.9f,40f,20f)
    }

    @Test fun rejectedWhenSquarePositionsDoNotAgreeWithRealCircle() {
        val markers=floatArrayOf(
            30f,16.805f, 180f,16.805f,
            180f,166.805f, 30f,166.805f)
        assertNull(LiveA4PreviewProjection3250.project3250(
            markers,600f,600f,50f))
        assertNull(LiveA4PreviewProjection3250.project3250(
            markers,105f,91.805f,130f))
        assertNull(LiveA4PreviewProjection3250.project3250(
            markers.copyOfRange(0,6),105f,91.805f,50f))
    }
}
