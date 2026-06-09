package com.dg.precaldnp.facepipeline.common

import android.graphics.PointF
import android.graphics.RectF
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250


enum class DnpAuthority3250 {
    FACE_REFERENCE,
    ANATOMY_POSITION,
    OBSERVED_EVIDENCE,
    FIL_PRESENTATION,
    SEED_REPOSITION,
    HINT_ONLY,
    COMPATIBILITY,
    FINAL_FIT,
    METRIC,
    DEBUG_ONLY
}

data class DnpStageTrace3250(
    val stage3250: DnpPipelineStage3250,
    val authority3250: DnpAuthority3250,
    val source3250: String,
    val reason3250: String
)
data class AnatomyPositionGuide3250(
    val eye3250: DnpEyeLabel3250,

    val roiW3250: Int,
    val roiH3250: Int,

    val pupilLocal3250: PointF?,
    val pupilLineY3250: Float,

    val midlineXLocal3250: Float?,
    val pxPerMmGuess3250: Float,

    val expectedCenterX3250: Float?,
    val expectedCenterY3250: Float?,

    val trace3250: DnpStageTrace3250
)

data class CommonHole3250(
    val eye3250: DnpEyeLabel3250,
    val roiW3250: Int,
    val roiH3250: Int,
    val edgeU83250: ByteArray?,
    val rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val trace3250: DnpStageTrace3250
)

data class FilPresentation3250(
    val eye3250: DnpEyeLabel3250,
    val filPresentedLocal3250: List<PointF>,
    val bboxLocal3250: RectF?,
    val pxPerMmGuess3250: Float,

    val pupilLocal3250: PointF?,
    val pupilLineY3250: Float,
    val midlineXLocal3250: Float?,

    val expectedNasalX3250: Float?,
    val expectedTemporalX3250: Float?,

    val trace3250: DnpStageTrace3250
)
data class XProbe3250(
    val eye3250: DnpEyeLabel3250,

    val pupilLineY3250: Float,

    val expectedNasalX3250: Float?,
    val expectedTemporalX3250: Float?,

    val nasalHits3250: List<PointF>,
    val temporalHits3250: List<PointF>,
    val bottomHits3250: List<PointF>,
    val topHits3250: List<PointF>,

    val selectedNasalHit3250: PointF?,
    val selectedTemporalHit3250: PointF?,

    val dxFromXPair3250: Float?,
    val dyFromXPair3250: Float?,

    val trace3250: DnpStageTrace3250
)

data class PreArcSeedReposition3250(
    val eye3250: DnpEyeLabel3250,
    val dx3250: Float,
    val dy3250: Float,
    val rotDeg3250: Float,
    val scaleFactor3250: Float,
    val accepted3250: Boolean,
    val trace3250: DnpStageTrace3250
)

data class FilMoved3250(
    val eye3250: DnpEyeLabel3250,
    val filMovedLocal3250: List<PointF>,
    val bboxLocal3250: RectF?,
    val dx3250: Float,
    val dy3250: Float,
    val rotDeg3250: Float,
    val scaleFactor3250: Float,
    val trace3250: DnpStageTrace3250
)

data class SeededFrameMask3250(
    val eye3250: DnpEyeLabel3250,
    val frontWorkMaskRoiU83250: ByteArray?,
    val rimBodyHintRoiU83250: ByteArray?,
    val innerBoundaryHintRoiU83250: ByteArray?,
    val lensInteriorMaskRoiU83250: ByteArray?,
    val lensInteriorFlattenWeightRoiU83250: ByteArray?,
    val ok3250: Boolean,
    val trace3250: DnpStageTrace3250
)

data class ArcCompatibility3250(
    val eye3250: DnpEyeLabel3250,
    val compatiblePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val rejectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val coverage3250: Float,
    val medianDist3250: Float,
    val p90Dist3250: Float,
    val accepted3250: Boolean,
    val trace3250: DnpStageTrace3250
)

data class PolylineContainment3250(
    val eye3250: DnpEyeLabel3250,
    val totalCoverage3250: Float,
    val nasalCoverage3250: Float,
    val temporalCoverage3250: Float,
    val bottomCoverage3250: Float,
    val topCoverage3250: Float,
    val outlierCount3250: Int,
    val trace3250: DnpStageTrace3250
)

enum class MetricAuthorityStatus3250 {
    OFFICIAL_VALID,
    SCALE_GUESS_ONLY,
    OUTER_DOMINATED_FIT,
    ESTIMATED,
    DEBUG_ONLY,
    INVALID_PHYSICAL
}

data class MetricAuthority3250(
    val eye3250: DnpEyeLabel3250,
    val status3250: MetricAuthorityStatus3250,
    val pxPerMmOfficial3250: Float,
    val trace3250: DnpStageTrace3250
)
