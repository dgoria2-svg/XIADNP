package com.dg.precaldnp.ui

import android.graphics.PointF
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
class NearPair3250Test {
    private val a = WorkMaskMetricFrame3250(listOf(.1,0.0,-85.0,0.0,.1,-60.0))
    private val b = WorkMaskMetricFrame3250(listOf(.06,-.01,-65.0,.01,.07,-40.0))
    private val up = doubleArrayOf(0.0,1.0,0.0)
    private fun box(frame: WorkMaskMetricFrame3250, dx: Float=0f, dy: Float=0f,
                    direction: Float=1f, binocular: Boolean=true): JSONObject {
        fun point(x:Float,y:Float) = frame.toGlobal3250(PointF(x,y))
        fun fil(x:Float) = List(48) { i ->
            val t = i*PI/24
            point(x+24*cos(t).toFloat(),18*sin(t).toFloat())
        }
        val center = 33f*direction
        return NearPair3250.placement(frame,fil(-center),fil(center),
            point(-center + direction*(1f+dx), -3f+dy),
            point(center - direction*(3f+dx/2), -2f+dy/2),true,binocular)
    }
    private fun sample(shot:String, box:JSONObject, pitch:Double=0.0, gravity:DoubleArray?=up) =
        NearPair3250.sample("same",shot,box,0.0,pitch,0.0,gravity)

    @Test fun differentPhonePositionAndScaleLeaveBothEyesStill() {
        val delta = NearPair3250.compare(sample("a",box(a)),sample("b",box(b)))
        for (eye in listOf("OD","OI")) for (key in listOf("nasalMm","downMm"))
            assertEquals(0.0,delta.getJSONObject(eye).getDouble(key),1e-4)
    }

    @Test fun preservesMonocularDifferencesAndNasalDirectionOnEitherSide() {
        for (s in listOf(1f,-1f)) {
            val d = NearPair3250.compare(sample("a",box(a,direction=s)),sample("b",box(b,2f,5f,s)))
            assertEquals(2.0,d.getJSONObject("OD").getDouble("nasalMm"),1e-4)
            assertEquals(1.0,d.getJSONObject("OI").getDouble("nasalMm"),1e-4)
            assertEquals(5.0,d.getJSONObject("OD").getDouble("downMm"),1e-4)
            assertEquals(2.5,d.getJSONObject("OI").getDouble("downMm"),1e-4)
            assertFalse(d.getBoolean("metricAuthority"))
        }
    }

    @Test fun noInventionForMissingEyeOrUnsynchronizedGravity() {
        val d = NearPair3250.compare(sample("a",box(a,binocular=false)),
            sample("b",box(b,-1f,-2f,binocular=false),10.0,null))
        assertFalse(d.has("OI"))
        assertFalse(d.has("headDownDeltaDeg"))
        assertEquals(-1.0,d.getJSONObject("OD").getDouble("nasalMm"),1e-4)
        assertEquals(-2.0,d.getJSONObject("OD").getDouble("downMm"),1e-4)
    }

    @Test fun headTiltSubtractsStartingPostureAndPhoneTilt() {
        val r = Math.toRadians(9.0)
        val tilted = doubleArrayOf(0.0,9.81*cos(r),9.81*sin(r))
        val far = sample("a",box(a),3.0)
        fun delta(p:Double) = NearPair3250.compare(far,sample("b",box(b),p,tilted))
            .getDouble("headDownDeltaDeg")
        assertEquals(0.0,delta(12.0),1e-6)
        assertEquals(10.0,delta(22.0),1e-6)
    }

    @Test fun rejectsMismatchedReferenceAndEyes() {
        val f = sample("a",box(a))
        for (n in listOf(f,sample("b",box(b)).put("pairId","elsewhere"),
                sample("b",box(b,direction=-1f)),sample("b",box(b,binocular=false)))) {
            assertTrue(runCatching { NearPair3250.compare(f,n) }.isFailure)
        }
    }
}
