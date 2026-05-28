package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import android.graphics.RectF
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250

data class EyeSeed3250(
    val eyeLabel3250: DnpEyeLabel3250,
    val filLocal3250: List<PointF>,
    val center3250: PointF,
    val seedBox3250: RectF,
    val searchWindow3250: RectF = seedBox3250,
    val pxPerMmSeed3250: Float,
    val evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val rimStructuralPolys3250: Int = evidencePolys3250.size,
    val insideWindow3250: Int = 0,
    val outsideRejected3250: Int = 0,
    val seedScaleSource3250: String = "UNKNOWN_SEED_SCALE",
    val officialScaleSource3250: String = "NO_SCALE_AUTHORITY",
    val metricOfficial3250: Boolean = false,
    val fitDx3250: Float = 0f,
    val fitDy3250: Float = 0f,
    val fitRotDeg3250: Float = 0f,
    val fitScaleDelta3250: Float = 0f,
    val fitScore3250: Float = 0f,
    val fitCoverage3250: Float = 0f,
    val fitMedianDist3250: Float = 999f,
    val fitP90Dist3250: Float = 999f,
    val valid3250: Boolean,
    val source3250: String,
    val reason3250: String
)
