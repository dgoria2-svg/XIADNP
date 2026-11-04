package com.dg.precaldnp.ui

import android.graphics.PointF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
class WorkMaskMetricDiagramR03250Test {
    @Test fun separateEyeR0NormalizationPreservesShapeWithoutChangingMetrics() {
        val original3250=listOf(
            PointF(-20f,-10f),PointF(20f,-10f),
            PointF(20f,10f),PointF(-20f,10f))
        val theta3250=(12.0*PI/180.0).toFloat()
        val rotated3250=original3250.map { p3250 ->
            PointF((p3250.x*cos(theta3250)+(-p3250.y)*sin(theta3250)).toFloat(),
                (p3250.x*sin(theta3250)+p3250.y*cos(theta3250)).toFloat())
        }
        val normalized3250=rotated3250.map { p3250 ->
            WorkMaskMetricDiagram3250.unrotateR03250(rotated3250,p3250,theta3250)
        }
        for(i3250 in original3250.indices) {
            assertEquals(original3250[i3250].x,normalized3250[i3250].x,.001f)
            assertEquals(original3250[i3250].y,normalized3250[i3250].y,.001f)
        }
        // Pure display operation: the original rotated source is left intact.
        assertTrue(rotated3250[0].x!=original3250[0].x)
    }

    @Test fun horizontalBridgeUsesCorrectedMetricNotInclinedHypotenuse() {
        val left3250=PointF(100f,18f)
        val right3250=PointF(119f,8f)
        val points3250=WorkMaskMetricDiagram3250.horizontalBridge3250(
            left3250,right3250,17.216)
        assertEquals(2,points3250.size)
        assertEquals(points3250[0].y,points3250[1].y,0f)
        assertEquals(17.216f,points3250[1].x-points3250[0].x,.001f)
        assertEquals(13f,points3250[0].y,.001f)
        assertTrue(hypot((right3250.x-left3250.x).toDouble(),
            (right3250.y-left3250.y).toDouble())>19.0)
    }

    @Test fun bridgeCannotBeDrawnWhenPhysicalMeasurementIsUnavailable() {
        val a3250=PointF(100f,18f)
        val b3250=PointF(119f,8f)
        assertTrue(WorkMaskMetricDiagram3250.horizontalBridge3250(
            a3250,b3250,Double.NaN).isEmpty())
        assertTrue(WorkMaskMetricDiagram3250.horizontalBridge3250(
            a3250,b3250,0.0).isEmpty())
    }
}
