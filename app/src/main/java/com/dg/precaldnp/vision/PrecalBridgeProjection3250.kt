package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.*

/** A single similarity for both rims AND bridge. Crosses are not anatomical anchors. */
class PrecalBridgeProjection3250 private constructor(
    val bridgeSource3250:Point3250, val bridgeTarget3250:Point3250,
    val sourcePxmm3250:Float,val rimPxmm3250:Float,
    private val ux:Float,private val uy:Float
) {
    fun map3250(p:Point3250):Point3250 {
        val x=(p.x3250-bridgeSource3250.x3250)*rimPxmm3250/sourcePxmm3250
        val y=(p.y3250-bridgeSource3250.y3250)*rimPxmm3250/sourcePxmm3250
        // INTERNAL -> FRONTAL exactly once; then pupil-line orientation.
        return Point3250(bridgeTarget3250.x3250-ux*x-uy*y,bridgeTarget3250.y3250-uy*x+ux*y)
    }
    companion object {
        fun build3250(bridgeSource:Point3250,sourcePxmm:Float,od:Point3250,oi:Point3250,
            targetBridge:Point3250,guess:Float,z:Float):PrecalBridgeProjection3250? {
            val d=hypot(oi.x3250-od.x3250,oi.y3250-od.y3250)
            if(!listOf(sourcePxmm,guess,z,d).all{it.isFinite()&&it>0}||z !in 1f..1.20f||
                listOf(bridgeSource,targetBridge,od,oi).any{!it.x3250.isFinite()||!it.y3250.isFinite()})return null
            return PrecalBridgeProjection3250(bridgeSource,targetBridge,sourcePxmm,guess*z,
                (oi.x3250-od.x3250)/d,(oi.y3250-od.y3250)/d)
        }
    }
}
