package com.dg.precaldnp.vision

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Units are explicit: MediaPipe depth, an iris-scaled proxy, and unmeasured true vertex distance. */
object PrecalDepthReadout3250 {
    data class Result3250(val relativeDelta3250:Double=Double.NaN,
        val irisBridgeEstimatedMm3250:Double=Double.NaN,val legacyFactor3250:Double=1.0,
        val vertexDistanceMm3250:Double=Double.NaN,
        val vertexCalculatedOdMm3250:Double=Double.NaN,val vertexCalculatedOiMm3250:Double=Double.NaN,
        val vertexCalculationSource3250:String="UNAVAILABLE",
        val nasalDepthOdMm3250:Double=Double.NaN,
        val nasalDepthOiMm3250:Double=Double.NaN)

    /** Experimental posterior-rim proxy, not a validated corneal vertex distance.
     * The physical Precal offset is not rescaled with the manual BOX. */
    fun correctedNasalProxy3250(rawMm:Double,nasalDepthMm:Double):Double =
        if(rawMm.isFinite() && nasalDepthMm.isFinite() &&
            nasalDepthMm>0.0 && rawMm>nasalDepthMm) rawMm-nasalDepthMm
        else Double.NaN
    fun estimate3250(depth:FaceDepthAudit3250?,imageWidth:Int,leftDiameter:Float?,rightDiameter:Float?):Result3250 {
        if(depth?.valid3250!=true)return Result3250()
        val delta=abs(depth.bridgeZ3250.toDouble()-(depth.visualLeftIrisZ3250+depth.visualRightIrisZ3250)/2.0)
        if(!delta.isFinite()||delta>=.20)return Result3250()
        val validScale=imageWidth>0&&leftDiameter!=null&&rightDiameter!=null&&
            leftDiameter.isFinite()&&rightDiameter.isFinite()&&min(leftDiameter,rightDiameter)>1f&&
            max(leftDiameter,rightDiameter)/min(leftDiameter,rightDiameter)<=1.25f
        val mm=if(validScale)delta*imageWidth/((leftDiameter+rightDiameter)/2.0/11.7)else Double.NaN
        // This uses iris plane and skin at the nasal bridge, NOT cornea and posterior lens surface.
        return Result3250(delta,mm,1.0+delta)
    }
}
