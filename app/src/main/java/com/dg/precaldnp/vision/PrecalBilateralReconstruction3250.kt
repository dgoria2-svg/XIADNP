package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Reconciles two independently searched poses into ONE rigid transform.
 * The bridge and both rims are projected from the SAME uncut Precal source.
 * No bridging, interpolation, local rescale or synthetic pixels.
 * This is a candidate registration; geometry alone cannot authorize metrics.
 */
object PrecalBilateralReconstruction3250 {
    data class Result3250(
        val rotationDeg3250: Float,
        val bridgePosition3250: Point3250,
        val residualOdPx3250: Float,
        val residualOiPx3250: Float,
        val bridgeDisagreementPx3250: Float,
        val compatible3250: Boolean,
        val relativeRotationErrorDeg3250: Float = Float.NaN,
        val source3250: String = "RIGID_FULL_FRONT_FROM_TWO_EYE_CANDIDATES"
    ) {
        fun map3250(p3250: Point3250, neutralBridge3250: Point3250): Point3250 {
            val a3250 = Math.toRadians(rotationDeg3250.toDouble())
            val c3250 = cos(a3250).toFloat()
            val s3250 = sin(a3250).toFloat()
            val dx3250=p3250.x3250-neutralBridge3250.x3250
            val dy3250=p3250.y3250-neutralBridge3250.y3250
            return Point3250(
                bridgePosition3250.x3250+c3250*dx3250-s3250*dy3250,
                bridgePosition3250.y3250+s3250*dx3250+c3250*dy3250)
        }
    }

    fun solve3250(
        neutralBridge3250: Point3250,
        neutralOd3250: Point3250,
        neutralOi3250: Point3250,
        pupilOd3250: Point3250,
        pupilOi3250: Point3250,
        odPose3250: PrecalBinaryRadialPose3250.Pose3250,
        oiPose3250: PrecalBinaryRadialPose3250.Pose3250,
        odWeight3250: Float,
        oiWeight3250: Float,
        maxResidualPx3250: Float
    ): Result3250 {
        require(maxResidualPx3250.isFinite() && maxResidualPx3250 > 0f)
        val wOd3250=odWeight3250.coerceAtLeast(0.001f)
        val wOi3250=oiWeight3250.coerceAtLeast(0.001f)
        val total3250=wOd3250+wOi3250
        val aOd3250=Math.toRadians(odPose3250.rotation3250.toDouble())
        val aOi3250=Math.toRadians(oiPose3250.rotation3250.toDouble())
        val rawDiff3250=odPose3250.rotation3250-oiPose3250.rotation3250
        val deltaAngle3250=kotlin.math.abs(((rawDiff3250+180f)%360f+360f)%360f-180f)
        val meanAngle3250=atan2(
            wOd3250*sin(aOd3250)+wOi3250*sin(aOi3250),
            wOd3250*cos(aOd3250)+wOi3250*cos(aOi3250))
        val bridgeOd3250=PrecalBinaryRadialPose3250.projectPoint3250(
            neutralBridge3250,odPose3250,pupilOd3250)
        val bridgeOi3250=PrecalBinaryRadialPose3250.projectPoint3250(
            neutralBridge3250,oiPose3250,pupilOi3250)
        // Translation optimum for fixed averaged rotation, evaluated at the two
        // rim centers. This avoids over-weighting the bridge alone.
        val requestedOd3250=PrecalBinaryRadialPose3250.projectPoint3250(
            neutralOd3250,odPose3250,pupilOd3250)
        val requestedOi3250=PrecalBinaryRadialPose3250.projectPoint3250(
            neutralOi3250,oiPose3250,pupilOi3250)
        val c3250=cos(meanAngle3250).toFloat()
        val s3250=sin(meanAngle3250).toFloat()
        fun bridgeFrom3250(target3250:Point3250,base3250:Point3250):Point3250 {
            val dx3250=base3250.x3250-neutralBridge3250.x3250
            val dy3250=base3250.y3250-neutralBridge3250.y3250
            return Point3250(target3250.x3250-c3250*dx3250+s3250*dy3250,
                target3250.y3250-s3250*dx3250-c3250*dy3250)
        }
        val bOd3250=bridgeFrom3250(requestedOd3250,neutralOd3250)
        val bOi3250=bridgeFrom3250(requestedOi3250,neutralOi3250)
        val bridge3250=Point3250(
            (bOd3250.x3250*wOd3250+bOi3250.x3250*wOi3250)/total3250,
            (bOd3250.y3250*wOd3250+bOi3250.y3250*wOi3250)/total3250)
        val tmp3250=Result3250(Math.toDegrees(meanAngle3250).toFloat(),
            bridge3250,0f,0f,0f,false)
        val fitOd3250=tmp3250.map3250(neutralOd3250,neutralBridge3250)
        val fitOi3250=tmp3250.map3250(neutralOi3250,neutralBridge3250)
        fun distance3250(a3250:Point3250,b3250:Point3250)=hypot(
            a3250.x3250-b3250.x3250,a3250.y3250-b3250.y3250)
        val residualOd3250=distance3250(fitOd3250,requestedOd3250)
        val residualOi3250=distance3250(fitOi3250,requestedOi3250)
        val disagreement3250=distance3250(bridgeOd3250,bridgeOi3250)
        return Result3250(tmp3250.rotationDeg3250,bridge3250,
            residualOd3250,residualOi3250,disagreement3250,
            deltaAngle3250<=1f && listOf(residualOd3250,residualOi3250,disagreement3250).all {
                it.isFinite() && it<=maxResidualPx3250
            }, deltaAngle3250)
    }
}
