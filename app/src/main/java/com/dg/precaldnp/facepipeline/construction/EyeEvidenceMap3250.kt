package com.dg.precaldnp.facepipeline.construction

import android.graphics.PointF
import android.graphics.RectF
import com.dg.precaldnp.facepipeline.common.DnpCoordinateContract3250
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.facepipeline.common.DnpStageTrace3250

data class EyeEvidenceMap3250(
    val eyeLabel3250: DnpEyeLabel3250,
    val roiGlobal3250: RectF,
    val roiW3250: Int,
    val roiH3250: Int,
    val grayRoiU83250: ByteArray?,
    val edgeRoiU83250: ByteArray?,
    val pupilLocal3250: PointF?,
    val filLocal3250: List<PointF>,
    val pxPerMmGuess3250: Float,
    val rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val coordinateContract3250: DnpCoordinateContract3250,
    val source3250: String,
    val trace3250: DnpStageTrace3250? = null,
    val reason3250: String = "ok"
)
