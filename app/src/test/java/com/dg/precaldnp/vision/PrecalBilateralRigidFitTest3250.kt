package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class PrecalBilateralRigidFitTest3250 {
    private val w=220;private val h=150
    private val center=Point3250(110f,75f)
    private fun cloud():List<PrecalBilateralRigidFit3250.Sample3250> {
        val out=mutableListOf<PrecalBilateralRigidFit3250.Sample3250>()
        for(side in 0..1)for(k in 0 until 100) {
            val a=k*2*PI/100;val cx=if(side==0)65 else 155
            out+=PrecalBilateralRigidFit3250.Sample3250(Point3250((cx+34*cos(a)).toFloat(),(75+25*sin(a)+3*cos(2*a)).toFloat()),side)
        }
        for(x in 100..120)out+=PrecalBilateralRigidFit3250.Sample3250(Point3250(x.toFloat(),56f+(x-110)*(x-110)*.025f),2)
        return out
    }
    private fun paint(points:List<Point3250>):ByteArray {
        val b=ByteArray(w*h)
        for(p in points) {val x=p.x3250.roundToInt();val y=p.y3250.roundToInt();if(x in 0 until w&&y in 0 until h)b[y*w+x]=(-1).toByte()}
        return b
    }
    private fun moved(p:Point3250,angle:Double,tx:Float,ty:Float):Point3250 {
        val a=angle*PI/180;val x=p.x3250-center.x3250;val y=p.y3250-center.y3250
        return Point3250((center.x3250+x*cos(a)-y*sin(a)+tx).toFloat(),(center.y3250+x*sin(a)+y*cos(a)+ty).toFloat())
    }
    @Test fun recoversOnePoseForBothRimsAndBridgeWithoutChangingTheirDistances() {
        val cloud=cloud();val target=paint(cloud.map{moved(it.point3250,6.0,4f,8f)})
        val fit=PrecalBilateralRigidFit3250.fit3250(cloud,center,target,w,h,4f)
        assertTrue(fit.reason3250,fit.available3250)
        assertEquals(4f,fit.pose3250.txPx3250,1f);assertEquals(8f,fit.pose3250.tyPx3250,1f)
        assertEquals(6f,fit.pose3250.rotationDeg3250,1f)
        val a=cloud[5].point3250;val b=cloud[105].point3250
        val aa=fit.pose3250.map3250(a);val bb=fit.pose3250.map3250(b)
        assertEquals(hypot(a.x3250-b.x3250,a.y3250-b.y3250),hypot(aa.x3250-bb.x3250,aa.y3250-bb.y3250),.0001f)
        assertTrue(fit.after3250.support3250[0]>.8f);assertTrue(fit.after3250.support3250[1]>.8f)
        for(c in fit.after3250.contacts3250)c.observed3250?.let{assertTrue(target[it.y3250.toInt()*w+it.x3250.toInt()].toInt()!=0)}
    }
    @Test fun incompatibleEyeTranslationsCannotBeAcceptedAsTwoIndependentFits() {
        val cloud=cloud();val target=paint(cloud.filter{it.region3250<2}.map {
            moved(it.point3250,0.0,if(it.region3250==0)-9f else 9f,0f)})
        val fit=PrecalBilateralRigidFit3250.fit3250(cloud,center,target,w,h,4f)
        assertTrue(fit.after3250.support3250.take(2).minOrNull()!!<.8f)
        val a=fit.pose3250.map3250(Point3250(65f,75f));val b=fit.pose3250.map3250(Point3250(155f,75f))
        assertEquals(90f,hypot(a.x3250-b.x3250,a.y3250-b.y3250),.0001f)
    }
    @Test fun emptyTargetHasNoObservedContactsOrSuccessfulFit() {
        val fit=PrecalBilateralRigidFit3250.fit3250(cloud(),center,ByteArray(w*h),w,h,4f)
        assertFalse(fit.available3250)
        assertTrue(fit.after3250.contacts3250.all{it.observed3250==null})
    }
}
