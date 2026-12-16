package com.dg.precaldnp.ui

import android.graphics.PointF
import com.dg.precaldnp.vision.NearAnatomy3250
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
        // Far is 10 px/mm. Near has independent pitch, roll, yaw,
        // translation and scale. Neither iris participates in that transform.
        val points = mutableMapOf<Int,DoubleArray>()
        fun emit(id:Int, x:Double, y:Double, z:Double) {
            var u=x
            var v=y
            var w=z
            if (frame === b) {
                val pitch=.37
                val yaw=-.24
                val roll=.13
                val t=y*sin(pitch)+z*cos(pitch)
                val h=y*cos(pitch)-z*sin(pitch)
                val k=x*cos(yaw)+t*sin(yaw)
                u=k*cos(roll)-h*sin(roll)
                v=k*sin(roll)+h*cos(roll)
                w=t*cos(yaw)-x*sin(yaw)
            }
            val m=if (frame === b) 14.0 else 10.0
            points[id]=doubleArrayOf(100.0*m+u*m,500.0+v*m, w*m-1.2*m)
        }
        for ((i,id) in listOf(168,6,197,193,417,122,351).withIndex())
            emit(id,if(i<3)0.0 else if(i%2==1)-6.0 else 6.0,i*3.0-6,-8.0-i)
        for ((i,id) in listOf(33,133,130,243,263,362,359,463).withIndex())
            emit(id, (if (i<4) -1 else 1)*listOf(45.0,16.0,48.0,14.0)[i%4], (i%4)-1.0, 3.0+i%4)
        val x1 = -32.0+dx
        val x2 = 30.0-dx/2
        emit(468,if(direction>0)x1 else -x2,if(direction>0)dy.toDouble() else dy/2.0,0.0)
        emit(473,if(direction>0)x2 else -x1,if(direction>0)dy/2.0 else dy.toDouble(),0.0)
        val face=NearAnatomy3250.observation(points,direction>0,true,binocular)
        return NearPair3250.placement(frame,fil(-center),fil(center),
            point(-center + direction*(1f+dx), -3f+dy),
            point(center - direction*(3f+dx/2), -2f+dy/2),true,binocular).put("anatomy",face)
    }
    private fun sample(shot:String, box:JSONObject, pitch:Double=0.0, gravity:DoubleArray?=up) =
        NearPair3250.sample("same",shot,box,0.0,pitch,0.0,gravity)

    @Test fun acceptedFarScaleSurvivesInsufficientRgbSectors() {
        var called = false
        val farBox = NearPair3250.captureBox(a,true,false,"INSUFFICIENT_RGB_SECTORS") {
            called = true
            box(a)
        }
        assertFalse(called)
        assertFalse(farBox.getBoolean("boxControlAvailable"))
        val far = sample("a",farBox.put("anatomy",box(a).getJSONObject("anatomy")))
        assertTrue(NearPair3250.usableFar(far))
        val delta = NearPair3250.compare(far,sample("b",box(b,2f,4f)))
        assertEquals(2.0,delta.getJSONObject("OD").getDouble("nasalMm"),1e-5)
        assertEquals(4.0,delta.getJSONObject("OD").getDouble("downMm"),1e-5)
        assertFalse(delta.has("anatomyMinusBoxDelta"))
    }

    @Test fun requiresAcceptedFarMetricsAndKeepsValidatedBoxControl() {
        val invalid = NearPair3250.captureBox(a,false,true,"RGB_MATCH") { box(a) }
        assertFalse(NearPair3250.usableFar(sample("a",invalid.put("anatomy",box(a).getJSONObject("anatomy")))))
        val valid = NearPair3250.captureBox(a,true,true,"RGB_MATCH") { box(a) }
        assertTrue(valid.getBoolean("boxControlAvailable"))
        val delta = NearPair3250.compare(sample("a",valid),sample("b",box(b)))
        assertTrue(delta.has("anatomyMinusBoxDelta"))
    }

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
            assertEquals(3.0,d.getDouble("apparentConvergenceMm"),1e-4)
            assertFalse(d.getBoolean("metricAuthority"))
        }
    }

    @Test fun noInventionForMissingEyeOrUnsynchronizedGravity() {
        val d = NearPair3250.compare(sample("a",box(a,binocular=false)),
            sample("b",box(b,-1f,-2f,binocular=false),10.0,null))
        assertFalse(d.has("OI"))
        assertFalse(d.has("apparentConvergenceMm"))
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

    @Test fun commonHorizontalMotionIsNotConvergence() {
        val f = sample("a",box(a))
        val n = sample("b",box(a))
        for (eye in listOf("OD","OI")) {
            val iris = n.getJSONObject("anatomy").getJSONArray(eye)
            iris.put(0,iris.getDouble(0)+20.0)
        }
        val d = NearPair3250.compare(f,n)
        assertEquals(0.0,d.getDouble("apparentConvergenceMm"),1e-5)
        assertEquals(2.0,d.getDouble("commonImageRightMm"),1e-5)
        assertEquals(2.0,d.getJSONObject("OD").getDouble("nasalMm"),1e-5)
        assertEquals(-2.0,d.getJSONObject("OI").getDouble("nasalMm"),1e-5)
    }

    @Test fun nearBoxCannotSupplyScaleOrMovement() {
        val f = sample("a",box(a))
        val n = sample("b",box(b,2f,4f))
        n.getJSONObject("box").getJSONObject("OD").put("nasalMm",15.0)
        val d = NearPair3250.compare(f,n)
        assertEquals(2.0,d.getJSONObject("OD").getDouble("nasalMm"),1e-5)
        assertEquals(-12.0,d.getJSONObject("anatomyMinusBoxDelta").getJSONObject("OD").getDouble("nasalMm"),1e-4)
        n.put("box",JSONObject())
        val bare = NearPair3250.compare(f,n)
        assertEquals(4.0,bare.getJSONObject("OD").getDouble("downMm"),1e-5)
        assertFalse(bare.has("anatomyMinusBoxDelta"))
        f.put("box",JSONObject())
        assertFalse(NearPair3250.usableFar(f))
        assertTrue(runCatching { NearPair3250.compare(f,n) }.isFailure)
    }

    @Test fun rejectsMissingOrUnstableFaceAndTrimsIsolatedOutlier() {
        val f = sample("a",box(a))
        val n = sample("b",box(b,1f,3f))
        val face = n.getJSONObject("anatomy")
        face.getJSONArray("168").put(1,840.0)
        val result=NearPair3250.compare(f,n)
        assertEquals(1.0,result.getJSONObject("OD").getDouble("nasalMm"),1e-5)
        assertEquals(14,result.getJSONObject("registration").getJSONArray("anchors").length())
        for (id in listOf("193","133","362","417")) face.getJSONArray(id).put(1,900.0)
        assertTrue(runCatching { NearPair3250.compare(f,n) }.isFailure)
        n.remove("anatomy")
        assertTrue(runCatching { NearPair3250.compare(f,n) }.isFailure)
    }

    @Test fun rejectsMismatchedReferenceAndEyes() {
        val f = sample("a",box(a))
        for (n in listOf(f,sample("b",box(b)).put("pairId","elsewhere"),
                sample("b",box(b,direction=-1f)),sample("b",box(b,binocular=false)))) {
            assertTrue(runCatching { NearPair3250.compare(f,n) }.isFailure)
        }
    }
}
