package com.dg.precaldnp.facepipeline.prefit

import android.graphics.PointF
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250

data class EyePrefit3250(
    val eyeLabel3250: DnpEyeLabel3250,
    val filLocal3250: List<PointF>,
    val observedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val posePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val supportPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val rejectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val roiW3250: Int,
    val roiH3250: Int,
    val roiLeft3250: Float,
    val roiTop3250: Float,
    val pxPerMmSeed3250: Float,
    val filHboxMm3250: Float = Float.NaN,
    val isLeftEyeInPhoto3250: Boolean,
    val pupilLocal3250: PointF?,
    val seedAccepted3250: Boolean,
    val stageSource3250: String,
    val reason3250: String,
    val usedInnerOnly3250: Boolean = false,
    val usedLockedLocal3250: Boolean = false,
    val gateReleaseReason3250: String = "not_evaluated"
) {
    val validForFit3250: Boolean
        get() = filLocal3250.size >= 8 && posePolys3250.isNotEmpty()
}
