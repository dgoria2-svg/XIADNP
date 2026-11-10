package com.dg.precaldnp.ui

import android.graphics.PointF
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/** Optical metric authority is RAW; photographic compensation is a BOX GUIDE only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class ManualBoxVisualGuide3250Test {
    private fun near(a:Float,b:Float,tolerance:Float=.0005f) {
        check(abs(a-b)<=tolerance) {"$a != $b"}
    }
    private fun eye(yDeltaMm:Float):ManualBoxSession3250.Eye3250 {
        val box=ManualBoxSession3250.Box3250(100f,90f,350f,300f)
        val points=listOf(PointF(100f,90f),PointF(350f,90f),
            PointF(350f,300f),PointF(100f,300f))
        return ManualBoxSession3250.Eye3250(
            side="OD",ox=0,oy=0,w=450,h=450,
            gray=ByteArray(450*450),composedEdge3250=ByteArray(450*450),
            baseFil=points,officialFilGlobal=points,
            pupil=PointF(250f,200f),sourceScale=4.676589f,
            autoBox=box,visualPhotoDeltaYMm3250=yDeltaMm,
            visualPxPerMmY3250=4.5f
        )
    }

    @Test fun photographicYChangesOnlyDisplayedBoxNotMetricBoxOrX() {
        val e=eye(-.49f)
        val originalMetric=e.box
        val visual=ManualBoxSession3250.visualBox3250(e)
        near(visual.l,100f);near(visual.r,350f)
        near(visual.width,originalMetric.width)
        near(visual.height,originalMetric.height-.49f*e.visualPxPerMmY3250)
        near(visual.cy,originalMetric.cy)
        // Physical bridge does not appear in horizontal BOX geometry.
        check(originalMetric===e.autoBox)
        check(!e.adjusted)
        // Visualization is pure; no mutation to the shared metric session.
        near(e.box.width,250f)
        near(e.box.height,210f)
        near(e.sourceScale,4.676589f)
        near(e.visualPxPerMmY3250,4.5f)
    }

    @Test fun displayedTopBottomDragHasExactInverseBeforeMetrics() {
        val e=eye(-.49f)
        val display=ManualBoxSession3250.visualBox3250(e)
        val restored=ManualBoxSession3250.metricBoxFromVisual3250(e,display)
        near(restored.l,e.autoBox.l);near(restored.r,e.autoBox.r)
        near(restored.t,e.autoBox.t);near(restored.b,e.autoBox.b)
        val visualMoved=display.copy(t=display.t-3f,b=display.b+2f)
        val metricMoved=ManualBoxSession3250.metricBoxFromVisual3250(e,visualMoved)
        near(metricMoved.t,e.autoBox.t-3f)
        near(metricMoved.b,e.autoBox.b+2f)
        near(metricMoved.l,e.autoBox.l);near(metricMoved.r,e.autoBox.r)
        // No visual offset is present in the geometry a recalculation receives.
        val displayedAgain=ManualBoxSession3250.visualBox3250(e,metricMoved)
        near(displayedAgain.t,visualMoved.t)
        near(displayedAgain.b,visualMoved.b)
    }

    @Test fun noPhotoDeltaMakesVisualBoxExactIdentity() {
        val e=eye(0f)
        check(ManualBoxSession3250.visualBox3250(e)==e.autoBox)
        check(ManualBoxSession3250.metricBoxFromVisual3250(e,e.autoBox)==e.autoBox)
    }
}
