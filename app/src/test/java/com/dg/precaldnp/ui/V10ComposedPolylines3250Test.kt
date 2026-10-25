package com.dg.precaldnp.ui

import android.graphics.PointF
import com.dg.precaldnp.facepipeline.seed.GlobalFilRegistration3250
import com.dg.precaldnp.facepipeline.seed.RadialHoleV9FilFit3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.opencv.core.Rect
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class V10ComposedPolylines3250Test {
    private val points = List(161) { i ->
        val a = i * 2.0 * Math.PI / 160
        PointF(120f + 70f * cos(a).toFloat(), 120f + 70f * sin(a).toFloat())
    }
    private val v9 get() = RadialHoleV9FilFit3250(available3250 = true, eye3250 = "OD",
        leftPoint3250 = PointF(50f, 120f), rightPoint3250 = PointF(190f, 120f),
        pxPerMm3250 = 5f, rotationDeg3250 = 0f, transformedFilPtsPx3250 = points)
    private val poly get() = EdgeMapPolylineDebug3250.Polyline3250(points, points, 0.0, 440.0,
        Rect(50, 50, 141, 141), points.size)

    @Test fun officialPolylinesSupportV10WithoutAnyAlternateBinaryInput() {
        val result = GlobalFilRegistration3250.solveFromV93250("OD",
            points.map { PointF((it.x - 120f) / 5f, (it.y - 120f) / 5f) }, 28f, 0f, v9,
            PointF(120f, 120f), listOf(poly))
        assertTrue("Matching official polylines must be the V10 evidence authority", result.available3250)
        assertEquals(5f, result.scalePxPerMm3250, 0f)
        assertTrue(result.evidencePointCount3250 > 700)
        val a=result.transformedFilPtsPx3250[0]
        val b=result.transformedFilPtsPx3250[80]
        assertEquals(140f,hypot(a.x-b.x,a.y-b.y),0.001f)
    }

    @Test fun emptyOfficialPolylinesDoNotYieldAnAvailableFit() {
        val result = GlobalFilRegistration3250.solveFromV93250("OD",
            points.map { PointF((it.x - 120f) / 5f, (it.y - 120f) / 5f) }, 28f, 0f, v9,
            PointF(120f, 120f), emptyList())
        assertFalse(result.available3250)
    }
}
