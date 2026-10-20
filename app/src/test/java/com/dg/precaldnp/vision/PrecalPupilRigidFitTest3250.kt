package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class PrecalPupilRigidFitTest3250 {
    private val w=180; private val h=160
    private fun polygon()=listOf(-35f to -14f,-12f to -27f,24f to -20f,39f to 0f,
        28f to 24f,-5f to 29f,-34f to 12f).map { Point3250(80f+it.first,75f+it.second) }
    private fun binary(points:List<Point3250>):ByteArray {
        val out=ByteArray(w*h)
        for(i in points.indices) {
            val a=points[i];val b=points[(i+1)%points.size]
            val n=(hypot(b.x3250-a.x3250,b.y3250-a.y3250)*5).toInt().coerceAtLeast(1)
            for(k in 0..n) {
                val t=k.toFloat()/n;val x=(a.x3250+(b.x3250-a.x3250)*t).roundToInt();val y=(a.y3250+(b.y3250-a.y3250)*t).roundToInt()
                if(x in 0 until w && y in 0 until h)out[y*w+x]=255.toByte()
            }
        }
        return out
    }
    @Test fun correctedScaleIsAppliedOnceBeforeRigidSearch() {
        assertEquals(4.5399218f,PrecalPupilRigidFit3250.correctedGuess3250(4.65342f),0.00001f)
        assertTrue(PrecalPupilRigidFit3250.correctedGuess3250(Float.NaN).isNaN())
    }
    @Test fun probeReturnsObservedPixelInsteadOfPaintingExpectedPosition() {
        val seed=listOf(Point3250(30f,30f),Point3250(110f,30f),Point3250(110f,110f),Point3250(30f,110f))
        val actual=seed.map { Point3250(it.x3250+3,it.y3250) }
        val data=binary(actual)
        // A first, inner contact must not replace the nearer expected wall.
        for(y in 40..100)data[y*w+90]=255.toByte()
        val p=PrecalPupilRigidFit3250.probe3250(seed,Point3250(70f,70f),data,w,h)
        val right=p.contacts3250[0]
        assertNotNull(right.expected3250);assertNotNull(right.observed3250)
        assertEquals(110f,right.expected3250!!.x3250,0.001f)
        assertEquals(113f,right.observed3250!!.x3250,0.001f)
        assertEquals(3f,right.radialDeltaPx3250,0.001f)
        assertFalse(right.coincident3250)
        assertEquals(255,data[right.observed3250!!.y3250.toInt()*w+right.observed3250!!.x3250.toInt()].toInt() and 255)
    }
    @Test fun recoversRigidPoseWithoutChangingSegmentLengthsOrPupil() {
        val seed=polygon();val a=Math.toRadians(4.0);val co=cos(a);val si=sin(a)
        val actual=seed.map { val x=it.x3250-82f;val y=it.y3250-76f
            Point3250((82+x*co-y*si+3).toFloat(),(76+x*si+y*co+5).toFloat()) }
        val pupil=Point3250(78f,74f);val data=binary(actual)
        val before=PrecalPupilRigidFit3250.probe3250(seed,pupil,data,w,h)
        val fit=PrecalPupilRigidFit3250.fit3250(seed,pupil,data,w,h,4.5f)
        assertTrue(fit.reason3250,fit.available3250)
        assertEquals(3f,fit.txPx3250,1.2f);assertEquals(5f,fit.tyPx3250,1.2f)
        assertEquals(4f,fit.rotationDeg3250,1.5f)
        assertTrue(fit.probe3250.cost3250<before.cost3250*.75f)
        assertEquals(78f,pupil.x3250,0f);assertEquals(74f,pupil.y3250,0f)
        for(i in seed.indices) {
            val j=(i+1)%seed.size;val aa=seed[i];val bb=seed[j];val x=fit.points3250[i];val y=fit.points3250[j]
            assertEquals(hypot(aa.x3250-bb.x3250,aa.y3250-bb.y3250),hypot(x.x3250-y.x3250,x.y3250-y.y3250),.0001f)
        }
        for(c in fit.probe3250.contacts3250) c.observed3250?.let {
            assertTrue(data[it.y3250.toInt()*w+it.x3250.toInt()].toInt()!=0)
        }
    }
    @Test fun emptyBinaryCannotBecomeAnObservedContour() {
        val data=ByteArray(w*h)
        val fit=PrecalPupilRigidFit3250.fit3250(polygon(),Point3250(78f,74f),data,w,h,4.5f)
        assertFalse(fit.available3250)
        assertEquals(800,fit.probe3250.contacts3250.size)
        assertTrue(fit.probe3250.contacts3250.all { it.observed3250==null && !it.coincident3250 })
    }
    @Test fun malformedBinaryIsRejectedBeforePixelAccess() {
        val fit=PrecalPupilRigidFit3250.fit3250(polygon(),Point3250(78f,74f),byteArrayOf(1),w,h,4.5f)
        assertFalse(fit.available3250)
        assertEquals("invalid_input",fit.reason3250)
        assertEquals(800,fit.probe3250.contacts3250.size)
        assertTrue(fit.probe3250.contacts3250.all { it.observed3250==null })
    }
}
