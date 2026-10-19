package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.hypot

object PrecalFrontProjection3250 {
    data class Transform3250(val a3250: Float,val b3250: Float,val c3250: Float,
        val d3250: Float,val tx3250: Float,val ty3250: Float) {
        fun map3250(p3250: Point3250) = Point3250(a3250*p3250.x3250+b3250*p3250.y3250+tx3250,
            c3250*p3250.x3250+d3250*p3250.y3250+ty3250)
        fun inverse3250(p3250: Point3250): Point3250 {
            val det3250=a3250*d3250-b3250*c3250
            val x3250=p3250.x3250-tx3250;val y3250=p3250.y3250-ty3250
            return Point3250((d3250*x3250-b3250*y3250)/det3250,(-c3250*x3250+a3250*y3250)/det3250)
        }
    }
    fun build3250(sourceLeft3250: Point3250,sourceRight3250: Point3250,sourcePxmm3250: Float,
        targetOd3250: Point3250,targetOi3250: Point3250,guess3250: Float): Transform3250? {
        val values3250=listOf(sourceLeft3250,sourceRight3250,targetOd3250,targetOi3250)
        if (values3250.any { !it.x3250.isFinite() || !it.y3250.isFinite() } ||
            !sourcePxmm3250.isFinite() || sourcePxmm3250<=0f || !guess3250.isFinite() || guess3250<=0f) return null
        val sx3250=sourceRight3250.x3250-sourceLeft3250.x3250
        val sy3250=sourceRight3250.y3250-sourceLeft3250.y3250
        val dx3250=targetOd3250.x3250-targetOi3250.x3250
        val dy3250=targetOd3250.y3250-targetOi3250.y3250
        if (hypot(sx3250,sy3250)<1e-3f || hypot(dx3250,dy3250)<1e-3f) return null
        // Source right is OD when seen from INSIDE. Reflect exactly once, then align roll.
        val angle3250=atan2(dy3250,dx3250)-atan2(sy3250,-sx3250)
        val scale3250=guess3250/sourcePxmm3250
        val a3250=-scale3250*cos(angle3250);val b3250=-scale3250*sin(angle3250)
        val c3250=-scale3250*sin(angle3250);val d3250=scale3250*cos(angle3250)
        val cx3250=(sourceLeft3250.x3250+sourceRight3250.x3250)*0.5f
        val cy3250=(sourceLeft3250.y3250+sourceRight3250.y3250)*0.5f
        return Transform3250(a3250,b3250,c3250,d3250,
            (targetOd3250.x3250+targetOi3250.x3250)*0.5f-a3250*cx3250-b3250*cy3250,
            (targetOd3250.y3250+targetOi3250.y3250)*0.5f-c3250*cx3250-d3250*cy3250)
    }
}
