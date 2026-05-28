package com.dg.precaldnp.facepipeline.prefit

import android.graphics.PointF
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250

object EyePrefitBuilder3250 {
    fun fromAuthorizedEvidence3250(
        eyeLabel3250: DnpEyeLabel3250,
        filLocal3250: List<PointF>,
        observedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        posePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        supportPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        rejectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        roiW3250: Int,
        roiH3250: Int,
        roiLeft3250: Float,
        roiTop3250: Float,
        pxPerMmSeed3250: Float,
        filHboxMm3250: Float = Float.NaN,
        isLeftEyeInPhoto3250: Boolean,
        pupilLocal3250: PointF?,
        seedAccepted3250: Boolean,
        stageSource3250: String,
        reason3250: String,
        usedInnerOnly3250: Boolean = false,
        usedLockedLocal3250: Boolean = false,
        gateReleaseReason3250: String = "not_evaluated"
    ): EyePrefit3250 =
        EyePrefit3250(
            eyeLabel3250 = eyeLabel3250,
            filLocal3250 = filLocal3250,
            observedPolys3250 = observedPolys3250,
            posePolys3250 = posePolys3250,
            supportPolys3250 = supportPolys3250,
            rejectedPolys3250 = rejectedPolys3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            roiLeft3250 = roiLeft3250,
            roiTop3250 = roiTop3250,
            pxPerMmSeed3250 = pxPerMmSeed3250,
            filHboxMm3250 = filHboxMm3250,
            isLeftEyeInPhoto3250 = isLeftEyeInPhoto3250,
            pupilLocal3250 = pupilLocal3250,
            seedAccepted3250 = seedAccepted3250,
            stageSource3250 = stageSource3250,
            reason3250 = reason3250,
            usedInnerOnly3250 = usedInnerOnly3250,
            usedLockedLocal3250 = usedLockedLocal3250,
            gateReleaseReason3250 = gateReleaseReason3250
        )
}
