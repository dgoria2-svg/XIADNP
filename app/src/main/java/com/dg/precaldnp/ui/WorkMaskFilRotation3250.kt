package com.dg.precaldnp.ui

import android.graphics.PointF
import kotlin.math.*

/** Residual FIL rotation per eye after the common front pose is fixed.
 * Never changes Precal, lens centers, common scale, or observed bridge contacts. */
internal object WorkMaskFilRotation3250 {
    data class Check3250(val candidateDeg:Float,val appliedDeg:Float,
        val beforeScore:Float,val afterScore:Float,val beforeCoverage:Float,
        val afterCoverage:Float,val supportedSectors:Int,val applied:Boolean,
        val reason:String,val selectedFil:List<PointF>,val candidateFil:List<PointF>)
    private data class Support3250(val score:Float,val coverage:Float,val sectors:Int)

    fun check3250(e:WorkMaskRgbEvidence3250.Evidence3250,
        pose:WorkMaskPrecalGeometry3250.Pose3250,fil:List<PointF>,center:PointF,
        radiusPx:Float):Check3250 {
        require(fil.size>=32&&radiusPx.isFinite()&&radiusPx>0f)
        val w=e.roi3250.width();val h=e.roi3250.height()
        val samples=(0 until min(192,fil.size)).map {fil[it*fil.size/min(192,fil.size)]}
        val groups=samples.map {(((atan2(it.y-center.y,it.x-center.x)+PI)/(2*PI)*8).toInt()).coerceIn(0,7)}
        val counts=IntArray(8);groups.forEach {counts[it]++}
        val active=counts.count {it>0}
        fun rotate(p:PointF,degrees:Float):PointF {
            val a=Math.toRadians(degrees.toDouble());val co=cos(a).toFloat();val si=sin(a).toFloat()
            val x=p.x-center.x;val y=p.y-center.y
            return PointF(center.x+co*x-si*y,center.y+si*x+co*y)
        }
        fun support(degrees:Float):Support3250 {
            val hits=IntArray(8);var matches=0;var score=0f
            for(i in samples.indices) {
                val p=pose.map(rotate(samples[i],degrees))
                if(p.x<0f||p.y<0f||p.x>=w-1||p.y>=h-1)continue
                val x=p.x.toInt();val y=p.y.toInt();val at=y*w+x
                if(e.mask3250[at].toInt()==0)continue
                val fx=p.x-x;val fy=p.y-y
                val d=e.distances3250[at]*(1-fx)*(1-fy)+e.distances3250[at+1]*fx*(1-fy)+
                    e.distances3250[at+w]*(1-fx)*fy+e.distances3250[at+w+1]*fx*fy
                if(d<=radiusPx) {
                    hits[groups[i]]++;matches++
                    val u=d/radiusPx;val near=1f-u*u
                    score+=near*near/(active*counts[groups[i]])
                }
            }
            return Support3250(score,matches.toFloat()/samples.size,
                (0 until 8).count {counts[it]>=4&&hits[it].toFloat()/counts[it]>=.40f})
        }
        val before=support(0f);var best=before;var angle=0f
        fun consider(a:Float) {
            val next=support(a)
            if(next.score>best.score+1e-6f) {angle=a;best=next}
        }
        // Bounded angular check, not an angle inferred by eye from a screenshot.
        for(k in -70..70)consider(k*.1f)
        val coarse=angle
        for(k in -5..5)consider((coarse+k*.02f).coerceIn(-7f,7f))
        val gain=best.score-before.score
        val reason=when {
            abs(angle)>=6.99f->"FIL_ANGLE_AT_SEARCH_BOUNDARY"
            gain<=.01f||best.score<=before.score*1.03f->"NO_RGB_ANGULAR_GAIN"
            best.coverage<.60f||best.sectors<6||best.coverage<before.coverage->"INSUFFICIENT_FIL_RGB_SUPPORT"
            else->"FIL_ANGLE_SUPPORTED"
        }
        val applied=reason=="FIL_ANGLE_SUPPORTED"
        val candidate=fil.map {rotate(it,angle)}
        return Check3250(angle,if(applied)angle else 0f,before.score,best.score,
            before.coverage,best.coverage,best.sectors,applied,reason,
            if(applied)candidate else fil,candidate)
    }
}
