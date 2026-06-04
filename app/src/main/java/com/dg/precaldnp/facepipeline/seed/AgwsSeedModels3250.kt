package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import android.graphics.RectF

internal data class AgwsWindow3250(
    val sector3250: String,
    val rect3250: RectF,
    val verticalScan3250: Boolean,
    val expectedSide3250: Float
)

internal data class AgwsHit3250(
    val sector3250: String,
    val point3250: PointF,
    val expected3250: PointF,
    val accepted3250: Boolean,
    val rejectReason3250: String
)

internal data class AgwsSeedResult3250(
    val filPlacedLocal3250: List<PointF>,
    val hits3250: List<AgwsHit3250>,
    val candidateHits3250: Int,
    val acceptedHits3250: Int,
    val nasalHits3250: Int,
    val temporalHits3250: Int,
    val bottomHits3250: Int,
    val topHits3250: Int,
    val insideMaskRejected3250: Int,
    val rejectedDistance3250: Int,
    val rejectedContinuity3250: Int,
    val rejectedTangent3250: Int,
    val medianDist3250: Float,
    val p90Dist3250: Float,
    val dx3250: Float,
    val dy3250: Float,
    val rotDeg3250: Float,
    val hasSeedReposition3250: Boolean,
    val seedRepositionReason3250: String,
    val fitValid3250: Boolean,
    val reason3250: String,
    val windows3250: List<AgwsWindow3250> = emptyList()
)

internal data class AgwsPose3250(
    val dx3250: Float,
    val dy3250: Float,
    val rotDeg3250: Float,
    val medianDist3250: Float,
    val p90Dist3250: Float
)
