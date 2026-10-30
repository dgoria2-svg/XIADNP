package com.dg.precaldnp.ui

import android.graphics.PointF
import kotlin.math.*

/** Exact affine conversion from the oriented full photo to Precal millimetres.
 * Shared by automatic results and manual BOX edits; no second Z correction. */
data class WorkMaskMetricFrame3250(val globalToMm3250:List<Double>) {
    init {
        require(globalToMm3250.size==6&&globalToMm3250.all {it.isFinite()})
        require(abs(globalToMm3250[0]*globalToMm3250[4]-globalToMm3250[1]*globalToMm3250[3])>1e-12)
    }
    fun toMm3250(p:PointF):PointF {
        val a=globalToMm3250
        return PointF((a[0]*p.x+a[1]*p.y+a[2]).toFloat(),(a[3]*p.x+a[4]*p.y+a[5]).toFloat())
    }
    fun toGlobal3250(p:PointF):PointF {
        val a=globalToMm3250;val det=a[0]*a[4]-a[1]*a[3]
        val x=p.x-a[2];val y=p.y-a[5]
        return PointF(((a[4]*x-a[1]*y)/det).toFloat(),((-a[3]*x+a[0]*y)/det).toFloat())
    }
    val pxPerMmX3250:Double get() {
        val a=globalToMm3250;return hypot(a[4],a[3])/abs(a[0]*a[4]-a[1]*a[3])
    }
    val pxPerMmY3250:Double get() {
        val a=globalToMm3250;return hypot(a[1],a[0])/abs(a[0]*a[4]-a[1]*a[3])
    }
    fun bottom3250(fil:List<PointF>,pupil:PointF):PointF? {
        val p=toMm3250(pupil)
        val y=WorkMaskPrecalGeometry3250.intersections3250(fil.map(::toMm3250),p.x,true).lastOrNull()?:return null
        return toGlobal3250(PointF(p.x,y))
    }
    fun metrics3250(odFil:List<PointF>,oiFil:List<PointF>,odPupil:PointF,oiPupil:PointF,
        odReal:Boolean,oiReal:Boolean,midA:PointF,midB:PointF,pupilSource:String,
        bridgeContacts:List<PointF>,status:String,reason:String):DnpMetrics3250 {
        val od=odFil.map(::toMm3250);val oi=oiFil.map(::toMm3250)
        val a=toMm3250(midA);val b=toMm3250(midB)
        data class Eye(val dnp:Double,val height:Double,val pn:Double,val diameter:Double)
        fun eye(poly:List<PointF>,other:List<PointF>,pupil:PointF,real:Boolean):Eye {
            val missing=Eye(Double.NaN,Double.NaN,Double.NaN,Double.NaN)
            if(!real||poly.size<3||other.size<3)return missing
            val p=toMm3250(pupil)
            val xs=WorkMaskPrecalGeometry3250.intersections3250(poly,p.y,false)
            val ys=WorkMaskPrecalGeometry3250.intersections3250(poly,p.x,true)
            if(xs.size<2||ys.size<2||p.x<xs.first()||p.x>xs.last()||p.y<ys.first()||p.y>ys.last())return missing
            val mid=if(abs(b.y-a.y)>1e-5f)a.x+(p.y-a.y)*(b.x-a.x)/(b.y-a.y)else Float.NaN
            val nasal=if(poly.map {it.x}.average()<other.map {it.x}.average())xs.last()else xs.first()
            return Eye(abs(p.x-mid).toDouble(),(ys.last()-p.y).toDouble(),abs(p.x-nasal).toDouble(),
                2.0*poly.maxOf {hypot((it.x-p.x).toDouble(),(it.y-p.y).toDouble())}+2.0)
        }
        val d=eye(od,oi,odPupil,odReal);val i=eye(oi,od,oiPupil,oiReal)
        val bridge=if(bridgeContacts.size==2)abs(toMm3250(bridgeContacts[1]).x-toMm3250(bridgeContacts[0]).x).toDouble()else Double.NaN
        val mode=if(odReal&&oiReal)"BINOC"else if(odReal)"MONO_OD"else if(oiReal)"MONO_OI"else"NO_PUPIL"
        return DnpMetrics3250(mode,pupilSource,pxPerMmX3250,
            if(odReal)pxPerMmX3250 else Double.NaN,if(oiReal)pxPerMmX3250 else Double.NaN,
            d.dnp,i.dnp,if(odReal&&oiReal)d.dnp+i.dnp else Double.NaN,
            if(odReal&&!oiReal)d.dnp else if(oiReal&&!odReal)i.dnp else Double.NaN,
            bridge,bridge,Double.NaN,Double.NaN,d.pn,i.pn,d.height,i.height,d.diameter,i.diameter,
            bridgeRawMm3250=bridge,bridgeSource3250="WORKMATCH_BRIDGE_CALIBRATED",
            metricStatusOd3250=if(odReal&&d.dnp.isFinite())status else "UNAVAILABLE",
            metricStatusOi3250=if(oiReal&&i.dnp.isFinite())status else "UNAVAILABLE",
            metricSourceOd3250="WORKMASK_FINAL_POSE_INVERSE",metricSourceOi3250="WORKMASK_FINAL_POSE_INVERSE",
            metricReasonOd3250=reason,metricReasonOi3250=reason)
    }
    companion object {
        internal fun fromPose3250(pose:WorkMaskPrecalGeometry3250.Pose3250,left:Int,top:Int,ppm:Float):WorkMaskMetricFrame3250 {
            require(ppm.isFinite()&&ppm>0f)
            val m=pose.matrix().map {it.toDouble()};val det=m[0]*m[4]-m[1]*m[3]
            val tx=m[2]+left;val ty=m[5]+top
            return WorkMaskMetricFrame3250(listOf(m[4],-m[1],m[1]*ty-m[4]*tx,
                -m[3],m[0],m[3]*tx-m[0]*ty).map {it/det/ppm})
        }
    }
}
