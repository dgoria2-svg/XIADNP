package com.dg.precaldnp.facepipeline.seed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object DebugPieceInHole3250 {
    private const val TAG = "DebugPieceInHole3250"

    private data class Fit3250(
        val dx3250: Float,
        val dy3250: Float,
        val rotDeg3250: Float,
        val scaleMicro3250: Float,
        val pts3250: List<PointF>,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val coverage3250: Float,
        val score3250: Float
    )

    private data class EdgeSupportSample3250(
        val p3250: PointF,
        val supported3250: Boolean,
        val dist3250: Float
    )

    private data class EdgeSupportStats3250(
        val samples3250: List<EdgeSupportSample3250>,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val coverage3250: Float
    )

    private data class ResidualVector3250(
        val fromFil3250: PointF,
        val toHole3250: PointF,
        val dx3250: Float,
        val dy3250: Float,
        val dist3250: Float
    )

    private data class ResidualFieldStats3250(
        val count3250: Int,
        val used3250: Int,
        val meanDx3250: Float,
        val meanDy3250: Float,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val meanAbsDx3250: Float,
        val meanAbsDy3250: Float,
        val leftMeanDx3250: Float,
        val rightMeanDx3250: Float,
        val topMeanDy3250: Float,
        val bottomMeanDy3250: Float,
        val radialBias3250: Float,
        val rotationBiasDeg3250: Float,
        val suggestedTx3250: Float,
        val suggestedTy3250: Float,
        val diagnosis3250: String
    )

    private data class WidthScanline3250(
        val y3250: Float,
        val xMin3250: Float,
        val xMax3250: Float,
        val width3250: Float,
        val pointCount3250: Int,
        val edgeSupportCoverage3250: Float,
        val accepted3250: Boolean,
        val rejectReason3250: String
    )

    private data class WidthDiagnosis3250(
        val observedWidthMedianPx3250: Float,
        val observedWidthP75Px3250: Float,
        val observedWidthP90Px3250: Float,
        val observedWidthMaxCoherentPx3250: Float,
        val observedWidthUsedPx3250: Float,
        val pxmmFromObservedWidth3250: Float,
        val widthRatioUsed3250: Float,
        val widthDiagnosis3250: String,
        val recommendedAction3250: String,
        val maxScanline3250: WidthScanline3250?
    )

    private data class FilHboxDebug3250(
        val valid3250: Boolean,
        val leftIndex3250: Int,
        val rightIndex3250: Int,
        val hboxFromPointsMm3250: Float,
        val leftMm3250: PointF,
        val rightMm3250: PointF,
        val leftRoi3250: PointF,
        val rightRoi3250: PointF,
        val projectedWidthPx3250: Float
    )

    private data class HboxAnchorDebug3250(
        val hasAnchor3250: Boolean,
        val pts3250: List<PointF>,
        val innerLeftRoi3250: PointF?,
        val innerRightRoi3250: PointF?,
        val innerWidthPx3250: Float,
        val filLeftLocal3250: PointF?,
        val filRightLocal3250: PointF?,
        val filHBoxLenLocalPx3250: Float,
        val scaleFromPair3250: Float,
        val rotFromPairDeg3250: Float,
        val filMidLocal3250: PointF?,
        val roiMid3250: PointF?,
        val leftAnchoredRoi3250: PointF?,
        val rightAnchoredRoi3250: PointF?,
        val reason3250: String
    )
    data class PieceInHoleResult3250(
        val valid3250: Boolean,
        val dx3250: Float,
        val dy3250: Float,
        val rotDeg3250: Float,
        val scale3250: Float,
        val suggestedTx3250: Float,
        val suggestedTy3250: Float,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val coverage3250: Float,
        val reason3250: String
    )

    data class CorrespondencePair3250(
        val greenPoint3250: PointF,
        val filPoint3250: PointF,
        val dist3250: Float,
        val signedResidual3250: Float,
        val pupilPoint3250: PointF?,
        val dirIn3250: PointF?,
        val gapSignedPx3250: Float,
        val gapSignedMm3250: Float,
        val perpErrorPx3250: Float,
        val usedForFit3250: Boolean,
        val reason3250: String,
        val debugTag3250: String,
        val sector3250: String = "unknown",
        val distToEye3250: Float = Float.NaN,
        val distToIris3250: Float = Float.NaN,
        val distToPupilCenter3250: Float = Float.NaN,
        val distToPupilLine3250: Float = Float.NaN,
        val eyeMaskOverlap3250: Float = 0f,
        val eyelidBandOverlap3250: Float = 0f,
        val tangentAgreementWithFil3250: Float = 0f,
        val sideOfFil3250: String = "unknown",
        val parallelSiblingDistance3250: Float = Float.NaN,
        val innerEdgeLikelihood3250: Float = 0f,
        val outerEdgePenalty3250: Float = 0f,
        val anatomyPenalty3250: Float = 0f
    )

    data class CorrespondencePose3250(
        val dx3250: Float,
        val dy3250: Float,
        val rotDeg3250: Float,
        val scale3250: Float,
        val coverage3250: Float,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val score3250: Float
    )

    data class CorrespondenceSeedVector3250(
        val pairs3250: Int = 0,
        val used3250: Int = 0,
        val outliers3250: Int = 0,
        val seedDx3250: Float = 0f,
        val seedDy3250: Float = 0f,
        val medianGapSignedPx3250: Float = Float.NaN,
        val medianCorrectionX3250: Float = Float.NaN,
        val medianCorrectionY3250: Float = Float.NaN,
        val p90CorrectionAbs3250: Float = Float.NaN,
        val beforeSignedMedian3250: Float = Float.NaN,
        val afterSeedSignedMedian3250: Float = Float.NaN,
        val afterMicroSignedMedian3250: Float = Float.NaN,
        val beforeCoverage3250: Float = Float.NaN,
        val afterSeedCoverage3250: Float = Float.NaN,
        val afterMicroCoverage3250: Float = Float.NaN,
        val beforeMedianDist3250: Float = Float.NaN,
        val afterSeedMedianDist3250: Float = Float.NaN,
        val afterMicroMedianDist3250: Float = Float.NaN,
        val beforeP90Dist3250: Float = Float.NaN,
        val afterSeedP90Dist3250: Float = Float.NaN,
        val afterMicroP90Dist3250: Float = Float.NaN,
        val searchDxAbs3250: Float = 0f,
        val searchDyAbs3250: Float = 0f,
        val searchRotAbs3250: Float = 0f,
        val microDx3250: Float = 0f,
        val microDy3250: Float = 0f,
        val microRotDeg3250: Float = 0f
    )

    data class CorrPhysicalScore3250(
        val enabled3250: Boolean = false,
        val oldScore3250: Float = 0f,
        val innerEdgePreferenceScore3250: Float = 0f,
        val tangentAgreementScore3250: Float = 0f,
        val nasalTemporalBottomSupport3250: Float = 0f,
        val outerEdgePenalty3250: Float = 0f,
        val eyeMaskPenalty3250: Float = 0f,
        val eyelidBandPenalty3250: Float = 0f,
        val topDominancePenalty3250: Float = 0f,
        val poseCoherencePenalty3250: Float = 0f,
        val scalePenalty3250: Float = 0f,
        val physicalAdjustedScore3250: Float = 0f,
        val accepted3250: Boolean = false,
        val reason3250: String = "physical_score_disabled"
    )

    data class CorrespondenceResult3250(
        val valid3250: Boolean,
        val ptsLocal3250: List<PointF>,
        val pairs3250: List<CorrespondencePair3250>,
        val greenPts3250: Int,
        val filBasePts3250: Int,
        val dx3250: Float,
        val dy3250: Float,
        val rotDeg3250: Float,
        val scale3250: Float,
        val coverage3250: Float,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val signedMeanResidual3250: Float,
        val signedMedianResidual3250: Float,
        val insideRatio3250: Float,
        val outsideRatio3250: Float,
        val overshootRatio3250: Float,
        val overshootPenalty3250: Float,
        val outlierFrac3250: Float,
        val score3250: Float,
        val reason3250: String,
        val scaleLocked3250: Boolean,
        val usedForScale3250: Boolean,
        val coverageOnly3250: CorrespondencePose3250,
        val seedVector3250: CorrespondenceSeedVector3250 = CorrespondenceSeedVector3250(),
        val physicalScore3250: CorrPhysicalScore3250 = CorrPhysicalScore3250()
    )

    fun dump3250(
        ctx3250: Context,
        side3250: String,
        grayRoiU83250: ByteArray,
        edgeBinaryU83250: ByteArray? = null,
        roiW3250: Int,
        roiH3250: Int,
        principalInnerStructure3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF>,
        filPtsLocalFull3250: List<PointF> = emptyList(),
        filPtsMm3250: List<PointF> = emptyList(),
        hboxFilMm3250: Float,
        vboxFilMm3250: Float,
        pxmmInner3250: Float,
        scaleLocked3250: Boolean = false,
        correspondence3250: CorrespondenceResult3250,
        name3250: String
    ): String? {
        val hasInnerScale3250 = pxmmInner3250.isFinite() && pxmmInner3250 > 0.1f
        val innerWidthPx3250 = if (hasInnerScale3250 && hboxFilMm3250.isFinite()) pxmmInner3250 * hboxFilMm3250 else Float.NaN
        if (!hasInnerScale3250 || filPtsLocal3250.size < 8 || principalInnerStructure3250.isEmpty()) {
            val reason3250 = when {
                !hasInnerScale3250 -> "no_inner_scale"
                else -> "no_principal_inner_structure"
            }
            Log.d(
                TAG,
                "DEBUG_PIECE_IN_HOLE3250[$side3250] hasInnerScale=$hasInnerScale3250 pxmmInner=${fmt33250(pxmmInner3250)} " +
                    "hboxFil=${fmt13250(hboxFilMm3250)} vboxFil=${fmt13250(vboxFilMm3250)} innerWidthPx=${fmt13250(innerWidthPx3250)} " +
                    "bestDx=0.0 bestDy=0.0 bestRot=0.0 bestScale=1.000 " +
                    "polyMedianDist=NaN polyP90Dist=NaN polyCoverage=0.000 " +
                    "edgeMedianDist=NaN edgeP90Dist=NaN edgeCoverage=0.000 polySupportOnEdgeCoverage=0.000 " +
                    "validPolyFit=false validEdgeFit=false validDebug=false reason=$reason3250"
            )
            return null
        }
        val filBox3250 = bbox3250(filPtsLocal3250) ?: return null
        val origin3250 = PointF(filBox3250.centerX(), filBox3250.centerY())
        val currentPxmm3250 = (filBox3250.width() / hboxFilMm3250).takeIf { it.isFinite() && it > 0.1f } ?: pxmmInner3250
        val baseScale3250 = pxmmInner3250 / currentPxmm3250
        val initialPts3250 = transform3250(filPtsLocal3250, origin3250, baseScale3250, 0f, 0f, 0f)
        val hasFullGeometry3250 = filPtsLocalFull3250.size == filPtsMm3250.size && filPtsLocalFull3250.size >= 8
        Log.d(
            TAG,
            "DEBUG_PIECE_FIL_POINTS_CONTRACT3250[$side3250] filPtsMmCount=${filPtsMm3250.size} " +
                "filPtsLocalCount=${filPtsLocal3250.size} filPtsLocalFullCount=${filPtsLocalFull3250.size} " +
                "usesFullLocalForGeometry=${hasFullGeometry3250} usesDownsampleForGeometry=false usesDownsampleForScore=true"
        )
        val filHboxDebug3250 = buildFilHboxDebug3250(
            filPtsMm3250 = filPtsMm3250,
            filPtsLocalFull3250 = filPtsLocalFull3250,
            origin3250 = origin3250,
            scale3250 = baseScale3250,
            allowGeometry3250 = hasFullGeometry3250
        )
        val allHolePts3250 = principalInnerStructure3250.flatMap { it.pointsLocal }
        val holePts3250 = downsample3250(allHolePts3250, 320)
        val widthDiagnosis3250 = computeObservedWidthDiagnosis3250(
            holePts3250 = allHolePts3250,
            edgeU83250 = edgeBinaryU83250,
            w3250 = roiW3250,
            h3250 = roiH3250,
            hboxFilMm3250 = hboxFilMm3250,
            pxmmInner3250 = pxmmInner3250
        )
        val observedWidthScale3250 = widthDiagnosis3250.pxmmFromObservedWidth3250
            .takeIf { it.isFinite() && it > 0.1f }
            ?.let { it / currentPxmm3250 }
        val observedWidthFilPts3250 = observedWidthScale3250
            ?.let { transform3250(filPtsLocal3250, origin3250, it, 0f, 0f, 0f) }
            ?: emptyList()
        val hboxAnchor3250 = buildHboxPairAnchor3250(
            filPtsLocalFull3250 = filPtsLocalFull3250,
            filHboxDebug3250 = filHboxDebug3250,
            widthDiagnosis3250 = widthDiagnosis3250
        )
        val best = Fit3250(
            dx3250 = correspondence3250.dx3250,
            dy3250 = correspondence3250.dy3250,
            rotDeg3250 = correspondence3250.rotDeg3250,
            scaleMicro3250 = correspondence3250.scale3250,
            pts3250 = correspondence3250.ptsLocal3250,
            medianDist3250 = correspondence3250.medianDist3250,
            p90Dist3250 = correspondence3250.p90Dist3250,
            coverage3250 = correspondence3250.coverage3250,
            score3250 = correspondence3250.score3250
        )
        val hasEdgeMap3250 = edgeBinaryU83250 != null && edgeBinaryU83250.size >= roiW3250 * roiH3250
        val edgeStats3250 = edgeSupportStats3250(best.pts3250, edgeBinaryU83250, roiW3250, roiH3250, radiusPx3250 = 3, maxSamples3250 = 260)
        val polySupportStats3250 = edgeSupportStats3250(holePts3250, edgeBinaryU83250, roiW3250, roiH3250, radiusPx3250 = 3, maxSamples3250 = 320)
        val initialCenteredScore3250 = score3250(initialPts3250, holePts3250, 0f, 0f, 0f, 1f)
        val observedCenteredScore3250 = observedWidthFilPts3250
            .takeIf { it.isNotEmpty() }
            ?.let { score3250(it, holePts3250, 0f, 0f, 0f, 1f) }
        val anchorScore3250 = hboxAnchor3250.pts3250
            .takeIf { hboxAnchor3250.hasAnchor3250 && it.isNotEmpty() }
            ?.let { score3250(it, holePts3250, 0f, 0f, 0f, 1f) }
        val anchorEdgeStats3250 = hboxAnchor3250.pts3250
            .takeIf { hboxAnchor3250.hasAnchor3250 && it.isNotEmpty() }
            ?.let { edgeSupportStats3250(it, edgeBinaryU83250, roiW3250, roiH3250, radiusPx3250 = 3, maxSamples3250 = 260) }
            ?: EdgeSupportStats3250(emptyList(), Float.NaN, Float.NaN, 0f)
        val adjustedResidualStats3250 = computeResidualFieldStats3250(best.pts3250, holePts3250)
        logResidualField3250(side3250, "adjusted", adjustedResidualStats3250)
        if (hboxAnchor3250.hasAnchor3250 && hboxAnchor3250.pts3250.isNotEmpty()) {
            val hboxResidualStats3250 = computeResidualFieldStats3250(hboxAnchor3250.pts3250, holePts3250)
            logResidualField3250(side3250, "hboxAnchored", hboxResidualStats3250)
        }
        val validPolyFit3250 = best.coverage3250 >= 0.18f && best.medianDist3250 <= 22f
        val validEdgeFit3250 = hasEdgeMap3250 && edgeStats3250.coverage3250 >= 0.16f && edgeStats3250.medianDist3250 <= 3f
        val polylineSupportedByEdge3250 = hasEdgeMap3250 && polySupportStats3250.coverage3250 >= 0.25f
        val scaleMicroExpected3250 = best.scaleMicro3250 >= 1.0f && best.scaleMicro3250 <= 1.04f
        val validDebug3250 = validPolyFit3250 && validEdgeFit3250 && polylineSupportedByEdge3250 && scaleMicroExpected3250
        val reason3250 = when {
            !hasEdgeMap3250 -> "no_edge_map"
            !scaleMicroExpected3250 -> "scale_micro_outside_expected"
            !validPolyFit3250 -> "poly_fit_bad"
            !polylineSupportedByEdge3250 -> "polyline_not_supported_by_edge"
            !validEdgeFit3250 -> "edge_support_bad"
            best.coverage3250 < 0.18f || edgeStats3250.coverage3250 < 0.16f -> "insufficient_coverage"
            else -> "ok"
        }
        Log.d(
            TAG,
            "DEBUG_PIECE_WIDTH3250[$side3250] widthSource=max_coherent " +
                "hboxFilMm=${fmt13250(hboxFilMm3250)} pxmmInner=${fmt33250(pxmmInner3250)} " +
                "filWidthInitialPx=${fmt13250(innerWidthPx3250)} " +
                "observedWidthMedianPx=${fmt13250(widthDiagnosis3250.observedWidthMedianPx3250)} " +
                "observedWidthP75Px=${fmt13250(widthDiagnosis3250.observedWidthP75Px3250)} " +
                "observedWidthP90Px=${fmt13250(widthDiagnosis3250.observedWidthP90Px3250)} " +
                "observedWidthMaxCoherentPx=${fmt13250(widthDiagnosis3250.observedWidthMaxCoherentPx3250)} " +
                "observedWidthUsedPx=${fmt13250(widthDiagnosis3250.observedWidthUsedPx3250)} " +
                "pxmmFromObservedWidth=${fmt33250(widthDiagnosis3250.pxmmFromObservedWidth3250)} " +
                "widthRatioUsed=${fmt33250(widthDiagnosis3250.widthRatioUsed3250)} " +
                "widthDiagnosis=${widthDiagnosis3250.widthDiagnosis3250} recommendedAction=${widthDiagnosis3250.recommendedAction3250}"
        )
        logFilHbox3250(side3250, hboxFilMm3250, pxmmInner3250, filHboxDebug3250)
        logRoiHboxMatch3250(side3250, widthDiagnosis3250, filHboxDebug3250)
        logHboxAnchor3250(side3250, hboxAnchor3250, filHboxDebug3250)
        logHboxAnchorScore3250(
            side3250 = side3250,
            anchor3250 = hboxAnchor3250,
            anchorScore3250 = anchorScore3250,
            anchorEdgeStats3250 = anchorEdgeStats3250,
            initialCenteredScore3250 = initialCenteredScore3250,
            observedCenteredScore3250 = observedCenteredScore3250
        )
        Log.d(
            TAG,
            "DEBUG_PIECE_IN_HOLE3250[$side3250] hasInnerScale=true pxmmInner=${fmt33250(pxmmInner3250)} " +
                "hboxFil=${fmt13250(hboxFilMm3250)} vboxFil=${fmt13250(vboxFilMm3250)} innerWidthPx=${fmt13250(innerWidthPx3250)} " +
                "bestDx=${fmt13250(best.dx3250)} bestDy=${fmt13250(best.dy3250)} bestRot=${fmt13250(best.rotDeg3250)} " +
                "bestScale=${fmt33250(best.scaleMicro3250)} " +
                "polyMedianDist=${fmt13250(best.medianDist3250)} polyP90Dist=${fmt13250(best.p90Dist3250)} " +
                "polyCoverage=${fmt33250(best.coverage3250)} " +
                "edgeMedianDist=${fmt13250(edgeStats3250.medianDist3250)} edgeP90Dist=${fmt13250(edgeStats3250.p90Dist3250)} " +
                "edgeCoverage=${fmt33250(edgeStats3250.coverage3250)} " +
                "polySupportOnEdgeCoverage=${fmt33250(polySupportStats3250.coverage3250)} " +
                "validPolyFit=$validPolyFit3250 validEdgeFit=$validEdgeFit3250 validDebug=$validDebug3250 reason=$reason3250"
        )
        val bmp3250 = render3250(
            gray3250 = grayRoiU83250,
            w3250 = roiW3250,
            h3250 = roiH3250,
            initialFil3250 = initialPts3250,
            adjustedFil3250 = best.pts3250,
            corrPairs3250 = correspondence3250.pairs3250
        )
        val uri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(ctx3250, bmp3250, name3250)
        Log.d(TAG, "DEBUG_PIECE_IN_HOLE_DUMP3250[$side3250] uri=$uri3250 name=$name3250")
        return uri3250
    }
    fun compute3250(
        side3250: String,
        edgeBinaryU83250: ByteArray? = null,
        roiW3250: Int,
        roiH3250: Int,
        principalInnerStructure3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF>,
        hboxFilMm3250: Float,
        pxmmInner3250: Float,
        scaleLocked3250: Boolean = false
    ): PieceInHoleResult3250 {
        val hasInnerScale3250 = pxmmInner3250.isFinite() && pxmmInner3250 > 0.1f

        if (!hasInnerScale3250 || filPtsLocal3250.size < 8 || principalInnerStructure3250.isEmpty()) {
            val reason3250 = when {
                !hasInnerScale3250 -> "no_inner_scale"
                filPtsLocal3250.size < 8 -> "no_fil_points"
                else -> "no_principal_inner_structure"
            }

            Log.d(
                TAG,
                "DEBUG_PIECE_COMPUTE3250[$side3250] valid=false dx=0.0 dy=0.0 rot=0.0 scale=1.000 " +
                        "suggestedTx=NaN suggestedTy=NaN medianDist=NaN p90Dist=NaN coverage=0.000 reason=$reason3250"
            )

            return PieceInHoleResult3250(
                valid3250 = false,
                dx3250 = 0f,
                dy3250 = 0f,
                rotDeg3250 = 0f,
                scale3250 = 1f,
                suggestedTx3250 = Float.NaN,
                suggestedTy3250 = Float.NaN,
                medianDist3250 = Float.NaN,
                p90Dist3250 = Float.NaN,
                coverage3250 = 0f,
                reason3250 = reason3250
            )
        }

        val filBox3250 = bbox3250(filPtsLocal3250)
            ?: return PieceInHoleResult3250(
                valid3250 = false,
                dx3250 = 0f,
                dy3250 = 0f,
                rotDeg3250 = 0f,
                scale3250 = 1f,
                suggestedTx3250 = Float.NaN,
                suggestedTy3250 = Float.NaN,
                medianDist3250 = Float.NaN,
                p90Dist3250 = Float.NaN,
                coverage3250 = 0f,
                reason3250 = "no_fil_bbox"
            )

        val origin3250 = PointF(filBox3250.centerX(), filBox3250.centerY())

        val currentPxmm3250 = (filBox3250.width() / hboxFilMm3250)
            .takeIf { it.isFinite() && it > 0.1f }
            ?: pxmmInner3250

        val baseScale3250 = pxmmInner3250 / currentPxmm3250

        val allHolePts3250 = principalInnerStructure3250.flatMap { it.pointsLocal }

        if (allHolePts3250.size < 8) {
            Log.d(
                TAG,
                "DEBUG_PIECE_COMPUTE3250[$side3250] valid=false dx=0.0 dy=0.0 rot=0.0 scale=1.000 " +
                        "suggestedTx=NaN suggestedTy=NaN medianDist=NaN p90Dist=NaN coverage=0.000 reason=not_enough_hole_points"
            )

            return PieceInHoleResult3250(
                valid3250 = false,
                dx3250 = 0f,
                dy3250 = 0f,
                rotDeg3250 = 0f,
                scale3250 = 1f,
                suggestedTx3250 = Float.NaN,
                suggestedTy3250 = Float.NaN,
                medianDist3250 = Float.NaN,
                p90Dist3250 = Float.NaN,
                coverage3250 = 0f,
                reason3250 = "not_enough_hole_points"
            )
        }

        val holePts3250 = downsample3250(allHolePts3250, 320)
        val initialPts3250 = transform3250(
            points3250 = filPtsLocal3250,
            origin3250 = origin3250,
            scale3250 = baseScale3250,
            rotDeg3250 = 0f,
            dx3250 = 0f,
            dy3250 = 0f
        )
        val corr3250 = computeCorrespondence3250(
            side3250 = side3250,
            filBaseLocal3250 = initialPts3250,
            principalInnerStructure3250 = principalInnerStructure3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            scaleLocked3250 = scaleLocked3250
        )
        val best = Fit3250(
            dx3250 = corr3250.dx3250,
            dy3250 = corr3250.dy3250,
            rotDeg3250 = corr3250.rotDeg3250,
            scaleMicro3250 = corr3250.scale3250,
            pts3250 = corr3250.ptsLocal3250,
            medianDist3250 = corr3250.medianDist3250,
            p90Dist3250 = corr3250.p90Dist3250,
            coverage3250 = corr3250.coverage3250,
            score3250 = corr3250.score3250
        )

        val hasEdgeMap3250 = edgeBinaryU83250 != null && edgeBinaryU83250.size >= roiW3250 * roiH3250

        val edgeStats3250 = edgeSupportStats3250(
            points3250 = best.pts3250,
            edgeU83250 = edgeBinaryU83250,
            w3250 = roiW3250,
            h3250 = roiH3250,
            radiusPx3250 = 3,
            maxSamples3250 = 260
        )

        val polySupportStats3250 = edgeSupportStats3250(
            points3250 = holePts3250,
            edgeU83250 = edgeBinaryU83250,
            w3250 = roiW3250,
            h3250 = roiH3250,
            radiusPx3250 = 3,
            maxSamples3250 = 320
        )

        val residualStats3250 = computeResidualFieldStats3250(best.pts3250, holePts3250)

        val validPolyFit3250 = best.coverage3250 >= 0.18f && best.medianDist3250 <= 22f
        val validEdgeFit3250 = hasEdgeMap3250 && edgeStats3250.coverage3250 >= 0.16f && edgeStats3250.medianDist3250 <= 3f
        val polylineSupportedByEdge3250 = hasEdgeMap3250 && polySupportStats3250.coverage3250 >= 0.25f
        val scaleMicroExpected3250 = best.scaleMicro3250 >= 1.0f && best.scaleMicro3250 <= 1.04f

        val valid3250 = validPolyFit3250 && scaleMicroExpected3250

        val reason3250 = when {
            !scaleMicroExpected3250 -> "scale_micro_outside_expected"
            !validPolyFit3250 -> "poly_fit_bad"
            hasEdgeMap3250 && !polylineSupportedByEdge3250 -> "polyline_not_supported_by_edge"
            hasEdgeMap3250 && !validEdgeFit3250 -> "edge_support_bad"
            best.coverage3250 < 0.18f -> "insufficient_coverage"
            else -> "ok"
        }

        Log.d(
            TAG,
            "DEBUG_PIECE_COMPUTE3250[$side3250] valid=$valid3250 " +
                    "dx=${fmt13250(best.dx3250)} dy=${fmt13250(best.dy3250)} rot=${fmt13250(best.rotDeg3250)} " +
                    "scale=${fmt33250(best.scaleMicro3250)} suggestedTx=${fmt13250(residualStats3250.suggestedTx3250)} " +
                    "suggestedTy=${fmt13250(residualStats3250.suggestedTy3250)} medianDist=${fmt13250(best.medianDist3250)} " +
                    "p90Dist=${fmt13250(best.p90Dist3250)} coverage=${fmt33250(best.coverage3250)} " +
                    "edgeCoverage=${fmt33250(edgeStats3250.coverage3250)} polySupport=${fmt33250(polySupportStats3250.coverage3250)} " +
                    "reason=$reason3250"
        )

        return PieceInHoleResult3250(
            valid3250 = valid3250,
            dx3250 = best.dx3250,
            dy3250 = best.dy3250,
            rotDeg3250 = best.rotDeg3250,
            scale3250 = best.scaleMicro3250,
            suggestedTx3250 = residualStats3250.suggestedTx3250,
            suggestedTy3250 = residualStats3250.suggestedTy3250,
            medianDist3250 = best.medianDist3250,
            p90Dist3250 = best.p90Dist3250,
            coverage3250 = best.coverage3250,
            reason3250 = reason3250
        )
    }

    fun computeCorrespondence3250(
        side3250: String,
        principalInnerStructure3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filBaseLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        scaleLocked3250: Boolean,
        pupilLocal3250: PointF? = null,
        pxmmForGap3250: Float = Float.NaN,
        physicalInnerEdgeMode3250: Boolean = false,
        eyeHardMaskU83250: ByteArray? = null,
        eyelidSoftMaskU83250: ByteArray? = null
    ): CorrespondenceResult3250 {
        val greenSamples3250 = downsample3250(
            buildGreenSamples3250(principalInnerStructure3250)
                .filter { it.p3250.x.isFinite() && it.p3250.y.isFinite() && it.p3250.x >= -2f && it.p3250.y >= -2f && it.p3250.x <= roiW3250 + 2f && it.p3250.y <= roiH3250 + 2f },
            700
        )
        val greenPts3250 = greenSamples3250.map { it.p3250 }
        if (greenPts3250.size < 8 || filBaseLocal3250.size < 8) {
            val reason3250 = if (filBaseLocal3250.size < 8) "no_fil_base_pts" else "no_green_pts"
            Log.d(
                TAG,
                "DEBUG_PIECE_CORRESPONDENCE3250[$side3250] valid=false greenPts=${greenPts3250.size} " +
                    "filBasePts=${filBaseLocal3250.size} dx=0.0 dy=0.0 rot=0.0 scale=1.000 " +
                    "coverage=0.000 medianDist=999.0 p90Dist=999.0 score=0.000 " +
                    "scaleLocked=$scaleLocked3250 usedForScale=${!scaleLocked3250} reason=$reason3250"
            )
            return emptyCorrespondence3250(filBaseLocal3250, greenPts3250.size, scaleLocked3250, reason3250)
        }

        val basePose3250 = evaluateCorrespondencePose3250(
            filPts3250 = filBaseLocal3250,
            greenSamples3250 = greenSamples3250,
            greenCount3250 = greenPts3250.size,
            filBaseCount3250 = filBaseLocal3250.size,
            dx3250 = 0f,
            dy3250 = 0f,
            rotDeg3250 = 0f,
            scale3250 = 1f,
            scaleLocked3250 = scaleLocked3250,
            pupilLocal3250 = pupilLocal3250,
            pxmmForGap3250 = pxmmForGap3250,
            physicalInnerEdgeMode3250 = physicalInnerEdgeMode3250,
            eyeHardMaskU83250 = eyeHardMaskU83250,
            eyelidSoftMaskU83250 = eyelidSoftMaskU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            side3250 = side3250
        )
        val seedVectorBase3250 = computeSeedVectorFromPairs3250(
            side3250 = side3250,
            pairs3250 = basePose3250.pairs3250
        )
        val filSeedCorrected3250 = translatePoints3250(
            points3250 = filBaseLocal3250,
            dx3250 = seedVectorBase3250.seedDx3250,
            dy3250 = seedVectorBase3250.seedDy3250
        )
        val afterSeedPose3250 = evaluateCorrespondencePose3250(
            filPts3250 = filSeedCorrected3250,
            greenSamples3250 = greenSamples3250,
            greenCount3250 = greenPts3250.size,
            filBaseCount3250 = filBaseLocal3250.size,
            dx3250 = seedVectorBase3250.seedDx3250,
            dy3250 = seedVectorBase3250.seedDy3250,
            rotDeg3250 = 0f,
            scale3250 = 1f,
            scaleLocked3250 = scaleLocked3250,
            pupilLocal3250 = pupilLocal3250,
            pxmmForGap3250 = pxmmForGap3250,
            physicalInnerEdgeMode3250 = physicalInnerEdgeMode3250,
            eyeHardMaskU83250 = eyeHardMaskU83250,
            eyelidSoftMaskU83250 = eyelidSoftMaskU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            side3250 = side3250
        )
        val center3250 = bbox3250(filSeedCorrected3250)?.let { PointF(it.centerX(), it.centerY()) } ?: PointF()
        val dxs3250 = floatArrayOf(-8f, -4f, 0f, 4f, 8f)
        val dys3250 = floatArrayOf(-8f, -4f, 0f, 4f, 8f)
        val rots3250 = floatArrayOf(-3f, -1.5f, 0f, 1.5f, 3f)
        val scales3250 =
            if (scaleLocked3250) floatArrayOf(1.00f)
            else floatArrayOf(1.00f, 1.01f, 1.02f, 1.03f, 1.04f)
        var best3250: CorrespondenceResult3250? = null
        var bestCoverageOnly3250: CorrespondenceResult3250? = null

        for (scale3250 in scales3250) {
            for (rot3250 in rots3250) {
                for (dx3250 in dxs3250) {
                    for (dy3250 in dys3250) {
                        val pts3250 = filSeedCorrected3250.map {
                            transform3250(listOf(it), center3250, scale3250, rot3250, dx3250, dy3250).first()
                        }
                        val totalDx3250 = seedVectorBase3250.seedDx3250 + dx3250
                        val totalDy3250 = seedVectorBase3250.seedDy3250 + dy3250
                        val candidate3250 = evaluateCorrespondencePose3250(
                            filPts3250 = pts3250,
                            greenSamples3250 = greenSamples3250,
                            greenCount3250 = greenPts3250.size,
                            filBaseCount3250 = filBaseLocal3250.size,
                            dx3250 = totalDx3250,
                            dy3250 = totalDy3250,
                            rotDeg3250 = rot3250,
                            scale3250 = scale3250,
                            scaleLocked3250 = scaleLocked3250,
                            pupilLocal3250 = pupilLocal3250,
                            pxmmForGap3250 = pxmmForGap3250,
                            physicalInnerEdgeMode3250 = physicalInnerEdgeMode3250,
                            eyeHardMaskU83250 = eyeHardMaskU83250,
                            eyelidSoftMaskU83250 = eyelidSoftMaskU83250,
                            roiW3250 = roiW3250,
                            roiH3250 = roiH3250,
                            side3250 = side3250
                        )
                        if (betterCoverageOnly3250(candidate3250, bestCoverageOnly3250)) bestCoverageOnly3250 = candidate3250
                        if (best3250 == null || candidate3250.score3250 > best3250.score3250) best3250 = candidate3250
                    }
                }
            }
        }

        val best = best3250 ?: emptyCorrespondence3250(filBaseLocal3250, greenPts3250.size, scaleLocked3250, "no_green_fit")
        val coverageOnly = bestCoverageOnly3250 ?: best
        val microDx3250 = best.dx3250 - seedVectorBase3250.seedDx3250
        val microDy3250 = best.dy3250 - seedVectorBase3250.seedDy3250
        val seedVector3250 = seedVectorBase3250.copy(
            beforeSignedMedian3250 = medianGapSigned3250(basePose3250.pairs3250),
            afterSeedSignedMedian3250 = medianGapSigned3250(afterSeedPose3250.pairs3250),
            afterMicroSignedMedian3250 = medianGapSigned3250(best.pairs3250),
            beforeCoverage3250 = basePose3250.coverage3250,
            afterSeedCoverage3250 = afterSeedPose3250.coverage3250,
            afterMicroCoverage3250 = best.coverage3250,
            beforeMedianDist3250 = basePose3250.medianDist3250,
            afterSeedMedianDist3250 = afterSeedPose3250.medianDist3250,
            afterMicroMedianDist3250 = best.medianDist3250,
            beforeP90Dist3250 = basePose3250.p90Dist3250,
            afterSeedP90Dist3250 = afterSeedPose3250.p90Dist3250,
            afterMicroP90Dist3250 = best.p90Dist3250,
            searchDxAbs3250 = 8f,
            searchDyAbs3250 = 8f,
            searchRotAbs3250 = 3f,
            microDx3250 = microDx3250,
            microDy3250 = microDy3250,
            microRotDeg3250 = best.rotDeg3250
        )
        val result3250 = best.copy(
            coverageOnly3250 = CorrespondencePose3250(
                dx3250 = coverageOnly.dx3250,
                dy3250 = coverageOnly.dy3250,
                rotDeg3250 = coverageOnly.rotDeg3250,
                scale3250 = coverageOnly.scale3250,
                coverage3250 = coverageOnly.coverage3250,
                medianDist3250 = coverageOnly.medianDist3250,
                p90Dist3250 = coverageOnly.p90Dist3250,
                score3250 = coverageOnly.score3250
            ),
            seedVector3250 = seedVector3250
        )
        Log.d(
            TAG,
            "DEBUG_PIECE_CORRESPONDENCE3250[$side3250] valid=${result3250.valid3250} greenPts=${result3250.greenPts3250} " +
                "filBasePts=${result3250.filBasePts3250} pairs=${result3250.pairs3250.size} " +
                "dx=${fmt13250(result3250.dx3250)} dy=${fmt13250(result3250.dy3250)} rot=${fmt13250(result3250.rotDeg3250)} " +
                "scale=${fmt33250(result3250.scale3250)} coverage=${fmt33250(result3250.coverage3250)} " +
                "medianDist=${fmt13250(result3250.medianDist3250)} p90Dist=${fmt13250(result3250.p90Dist3250)} " +
                "signedMean=${fmt13250(result3250.signedMeanResidual3250)} insideRatio=${fmt33250(result3250.insideRatio3250)} " +
                "outsideRatio=${fmt33250(result3250.outsideRatio3250)} score=${fmt33250(result3250.score3250)} " +
                "scaleLocked=${result3250.scaleLocked3250} usedForScale=${result3250.usedForScale3250} reason=${result3250.reason3250}"
        )
        logPupilGap3250(side3250, result3250.pairs3250)
        if (physicalInnerEdgeMode3250) {
            logInnerEdgeChoice3250(side3250, result3250.pairs3250)
            logPhysicalScore3250(side3250, result3250.physicalScore3250)
        }
        return result3250
    }

    private data class CorrSegment3250(
        val a3250: PointF,
        val b3250: PointF,
        val minX3250: Float,
        val maxX3250: Float,
        val minY3250: Float,
        val maxY3250: Float,
        val tangentX3250: Float,
        val tangentY3250: Float,
        val normalX3250: Float,
        val normalY3250: Float
    )

    private data class GreenSample3250(
        val p3250: PointF,
        val tangentX3250: Float,
        val tangentY3250: Float
    )

    private fun evaluateCorrespondencePose3250(
        filPts3250: List<PointF>,
        greenSamples3250: List<GreenSample3250>,
        greenCount3250: Int,
        filBaseCount3250: Int,
        dx3250: Float,
        dy3250: Float,
        rotDeg3250: Float,
        scale3250: Float,
        scaleLocked3250: Boolean,
        pupilLocal3250: PointF?,
        pxmmForGap3250: Float,
        physicalInnerEdgeMode3250: Boolean,
        eyeHardMaskU83250: ByteArray?,
        eyelidSoftMaskU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int,
        side3250: String
    ): CorrespondenceResult3250 {
        val tubePx3250 = 12f
        val signedTolPx3250 = 1.5f
        val segments3250 = buildCorrSegments3250(filPts3250, close3250 = true)
        val filBox3250 = bbox3250(filPts3250)
        val pairs3250 = greenSamples3250.mapNotNull {
            closestGreenToFilPair3250(
                sample3250 = it,
                segments3250 = segments3250,
                pupilLocal3250 = pupilLocal3250,
                pxmmForGap3250 = pxmmForGap3250,
                physicalInnerEdgeMode3250 = physicalInnerEdgeMode3250,
                eyeHardMaskU83250 = eyeHardMaskU83250,
                eyelidSoftMaskU83250 = eyelidSoftMaskU83250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250,
                side3250 = side3250,
                filBox3250 = filBox3250
            )
        }
        val scoringPairs3250 =
            if (physicalInnerEdgeMode3250) pairs3250.filter { it.usedForFit3250 } else pairs3250
        val dists3250 = scoringPairs3250.map { it.dist3250 }
        val signed3250 = scoringPairs3250.map { it.signedResidual3250 }
        val coverage3250 = dists3250.count { it <= tubePx3250 }.toFloat() / greenSamples3250.size.coerceAtLeast(1).toFloat()
        val median3250 = percentile3250(dists3250, 0.50f)
        val p903250 = percentile3250(dists3250, 0.90f)
        val signedMean3250 = mean3250(signed3250).takeIf { it.isFinite() } ?: 0f
        val signedMedian3250 = percentile3250(signed3250, 0.50f).takeIf { it != 999f } ?: 0f
        val insideRatio3250 = signed3250.count { it < -signedTolPx3250 }.toFloat() / signed3250.size.coerceAtLeast(1).toFloat()
        val outsideRatio3250 = signed3250.count { it > signedTolPx3250 }.toFloat() / signed3250.size.coerceAtLeast(1).toFloat()
        val overshootRatio3250 = insideRatio3250
        val transformPenalty3250 = (
            abs(dx3250) / 12f +
                abs(dy3250) / 12f +
                abs(rotDeg3250) / 3f +
                abs(scale3250 - 1f) / 0.04f
            ) / 4f
        val overshootPenalty3250 = if (!scaleLocked3250 && overshootRatio3250 > 0.65f && scale3250 > 1.0001f) {
            ((overshootRatio3250 - 0.65f) / 0.35f).coerceIn(0f, 1f) * 0.18f +
                ((scale3250 - 1f) / 0.04f).coerceIn(0f, 1f) * 0.07f
        } else {
            0f
        }
        val oldScore3250 =
            0.55f * coverage3250 -
                0.15f * (median3250 / tubePx3250).coerceIn(0f, 1f) -
                0.10f * (p903250 / (tubePx3250 * 2f)).coerceIn(0f, 1f) -
                0.15f * (abs(signedMean3250) / tubePx3250).coerceIn(0f, 1f) -
                0.05f * transformPenalty3250 -
                overshootPenalty3250
        val physicalScore3250 = if (physicalInnerEdgeMode3250) {
            computePhysicalScore3250(
                pairs3250 = pairs3250,
                scoringPairs3250 = scoringPairs3250,
                oldScore3250 = oldScore3250,
                dx3250 = dx3250,
                dy3250 = dy3250,
                rotDeg3250 = rotDeg3250,
                scale3250 = scale3250,
                coverage3250 = coverage3250,
                median3250 = median3250,
                p903250 = p903250
            )
        } else {
            CorrPhysicalScore3250(oldScore3250 = oldScore3250, physicalAdjustedScore3250 = oldScore3250)
        }
        val score3250 = if (physicalInnerEdgeMode3250) physicalScore3250.physicalAdjustedScore3250 else oldScore3250
        val coverageOk3250 = coverage3250 >= 0.68f
        val distOk3250 = median3250 <= tubePx3250 * 0.75f && p903250 <= tubePx3250 * 1.85f
        val signedOk3250 = abs(signedMean3250) <= tubePx3250 * 0.75f
        val overshootOk3250 = overshootPenalty3250 <= 0f
        val valid3250 =
            if (physicalInnerEdgeMode3250) physicalScore3250.accepted3250
            else coverageOk3250 && distOk3250 && signedOk3250 && overshootOk3250
        val reason3250 = when {
            physicalInnerEdgeMode3250 -> physicalScore3250.reason3250
            valid3250 -> "ok_green_covered"
            !coverageOk3250 -> "green_coverage_below_threshold"
            !distOk3250 -> "green_distance_above_threshold"
            !signedOk3250 -> "signed_bias_too_high"
            !overshootOk3250 -> "overshoot_after_over"
            else -> "green_coverage_below_threshold"
        }
        return CorrespondenceResult3250(
            valid3250 = valid3250,
            ptsLocal3250 = filPts3250,
            pairs3250 = pairs3250,
            greenPts3250 = greenCount3250,
            filBasePts3250 = filBaseCount3250,
            dx3250 = dx3250,
            dy3250 = dy3250,
            rotDeg3250 = rotDeg3250,
            scale3250 = scale3250,
            coverage3250 = coverage3250,
            medianDist3250 = median3250,
            p90Dist3250 = p903250,
            signedMeanResidual3250 = signedMean3250,
            signedMedianResidual3250 = signedMedian3250,
            insideRatio3250 = insideRatio3250,
            outsideRatio3250 = outsideRatio3250,
            overshootRatio3250 = overshootRatio3250,
            overshootPenalty3250 = overshootPenalty3250,
            outlierFrac3250 = 1f - coverage3250,
            score3250 = score3250,
            reason3250 = reason3250,
            scaleLocked3250 = scaleLocked3250,
            usedForScale3250 = !scaleLocked3250,
            coverageOnly3250 = CorrespondencePose3250(dx3250, dy3250, rotDeg3250, scale3250, coverage3250, median3250, p903250, oldScore3250),
            physicalScore3250 = physicalScore3250
        )
    }

    private fun emptyCorrespondence3250(
        filBaseLocal3250: List<PointF>,
        greenCount3250: Int,
        scaleLocked3250: Boolean,
        reason3250: String
    ): CorrespondenceResult3250 =
        CorrespondenceResult3250(
            valid3250 = false,
            ptsLocal3250 = filBaseLocal3250,
            pairs3250 = emptyList(),
            greenPts3250 = greenCount3250,
            filBasePts3250 = filBaseLocal3250.size,
            dx3250 = 0f,
            dy3250 = 0f,
            rotDeg3250 = 0f,
            scale3250 = 1f,
            coverage3250 = 0f,
            medianDist3250 = 999f,
            p90Dist3250 = 999f,
            signedMeanResidual3250 = 0f,
            signedMedianResidual3250 = 0f,
            insideRatio3250 = 0f,
            outsideRatio3250 = 0f,
            overshootRatio3250 = 0f,
            overshootPenalty3250 = 0f,
            outlierFrac3250 = 1f,
            score3250 = 0f,
            reason3250 = reason3250,
            scaleLocked3250 = scaleLocked3250,
            usedForScale3250 = !scaleLocked3250,
            coverageOnly3250 = CorrespondencePose3250(0f, 0f, 0f, 1f, 0f, 999f, 999f, 0f)
        )

    private fun logPupilGap3250(side3250: String, pairs3250: List<CorrespondencePair3250>) {
        val total3250 = pairs3250.size
        val used3250 = pairs3250.count { it.usedForFit3250 }
        val signedPos3250 = pairs3250.count { it.gapSignedPx3250.isFinite() && it.gapSignedPx3250 > 0f }
        val signedNeg3250 = pairs3250.count { it.gapSignedPx3250.isFinite() && it.gapSignedPx3250 < 0f }
        val perpReject3250 = pairs3250.count { it.reason3250 == "perp_reject" }
        val gapReject3250 = pairs3250.count { it.reason3250 == "gap_reject" }
        val noPupil3250 = pairs3250.count { it.pupilPoint3250 == null || it.dirIn3250 == null }
        Log.d(
            TAG,
            "CORR_PUPIL_GAP3250[$side3250] total=$total3250 used=$used3250 " +
                "signedPos=$signedPos3250 signedNeg=$signedNeg3250 " +
                "perpReject=$perpReject3250 gapReject=$gapReject3250 noPupil=$noPupil3250"
            )
    }

    private fun computeSeedVectorFromPairs3250(
        side3250: String,
        pairs3250: List<CorrespondencePair3250>
    ): CorrespondenceSeedVector3250 {
        data class Correction3250(
            val x3250: Float,
            val y3250: Float,
            val abs3250: Float,
            val gapSigned3250: Float
        )
        var outliers3250 = 0
        val corrections3250 = pairs3250.mapNotNull { pair3250 ->
            val dir3250 = pair3250.dirIn3250 ?: return@mapNotNull null
            val gap3250 = pair3250.gapSignedPx3250
            if (!gap3250.isFinite() || !dir3250.x.isFinite() || !dir3250.y.isFinite()) return@mapNotNull null
            val absurdGap3250 = abs(gap3250) > 96f
            val highPerp3250 = pair3250.perpErrorPx3250.isFinite() && pair3250.perpErrorPx3250 > 32f
            if (absurdGap3250 || highPerp3250) {
                outliers3250++
                return@mapNotNull null
            }
            val cx3250 = -gap3250 * dir3250.x
            val cy3250 = -gap3250 * dir3250.y
            if (!cx3250.isFinite() || !cy3250.isFinite()) return@mapNotNull null
            Correction3250(
                x3250 = cx3250,
                y3250 = cy3250,
                abs3250 = hypot(cx3250, cy3250),
                gapSigned3250 = gap3250
            )
        }
        fun cleanStat3250(v3250: Float): Float = v3250.takeIf { it.isFinite() && it != 999f } ?: Float.NaN
        val medianCorrectionX3250 = cleanStat3250(median3250(corrections3250.map { it.x3250 }))
        val medianCorrectionY3250 = cleanStat3250(median3250(corrections3250.map { it.y3250 }))
        val seedDx3250 = medianCorrectionX3250.takeIf { it.isFinite() } ?: 0f
        val seedDy3250 = medianCorrectionY3250.takeIf { it.isFinite() } ?: 0f
        val result3250 = CorrespondenceSeedVector3250(
            pairs3250 = pairs3250.size,
            used3250 = corrections3250.size,
            outliers3250 = outliers3250,
            seedDx3250 = seedDx3250,
            seedDy3250 = seedDy3250,
            medianGapSignedPx3250 = cleanStat3250(median3250(corrections3250.map { it.gapSigned3250 })),
            medianCorrectionX3250 = medianCorrectionX3250,
            medianCorrectionY3250 = medianCorrectionY3250,
            p90CorrectionAbs3250 = cleanStat3250(percentile3250(corrections3250.map { it.abs3250 }, 0.90f))
        )
        Log.d(
            TAG,
            "GREEN_TO_FIL_SEED_VECTOR3250[$side3250] pairs=${result3250.pairs3250} used=${result3250.used3250} " +
                "seedDx=${fmt13250(result3250.seedDx3250)} seedDy=${fmt13250(result3250.seedDy3250)} " +
                "medianGapSignedPx=${fmt13250(result3250.medianGapSignedPx3250)} " +
                "medianCorrectionX=${fmt13250(result3250.medianCorrectionX3250)} " +
                "medianCorrectionY=${fmt13250(result3250.medianCorrectionY3250)} " +
                "p90CorrectionAbs=${fmt13250(result3250.p90CorrectionAbs3250)} outliers=${result3250.outliers3250} " +
                "source=green_to_pupil_signed_gap"
        )
        return result3250
    }

    private fun medianGapSigned3250(pairs3250: List<CorrespondencePair3250>): Float =
        median3250(pairs3250.map { it.gapSignedPx3250 }).takeIf { it.isFinite() && it != 999f } ?: Float.NaN

    private fun betterCoverageOnly3250(a3250: CorrespondenceResult3250, b3250: CorrespondenceResult3250?): Boolean {
        if (b3250 == null) return true
        if (a3250.coverage3250 > b3250.coverage3250 + 0.0001f) return true
        if (abs(a3250.coverage3250 - b3250.coverage3250) <= 0.0001f && a3250.medianDist3250 < b3250.medianDist3250 - 0.001f) return true
        if (abs(a3250.coverage3250 - b3250.coverage3250) <= 0.0001f &&
            abs(a3250.medianDist3250 - b3250.medianDist3250) <= 0.001f &&
            a3250.p90Dist3250 < b3250.p90Dist3250 - 0.001f
        ) return true
        return false
    }

    private fun buildCorrSegments3250(pts3250: List<PointF>, close3250: Boolean): List<CorrSegment3250> {
        if (pts3250.size < 2) return emptyList()
        val out3250 = ArrayList<CorrSegment3250>()
        for (i3250 in 1 until pts3250.size) addCorrSegment3250(out3250, pts3250[i3250 - 1], pts3250[i3250])
        if (close3250 && pts3250.size > 2) addCorrSegment3250(out3250, pts3250.last(), pts3250.first())
        return out3250
    }

    private fun addCorrSegment3250(out3250: MutableList<CorrSegment3250>, a3250: PointF, b3250: PointF) {
        val dx3250 = b3250.x - a3250.x
        val dy3250 = b3250.y - a3250.y
        val len3250 = hypot(dx3250, dy3250)
        if (len3250 <= 1e-3f) return
        out3250 += CorrSegment3250(
            a3250 = a3250,
            b3250 = b3250,
            minX3250 = min(a3250.x, b3250.x),
            maxX3250 = max(a3250.x, b3250.x),
            minY3250 = min(a3250.y, b3250.y),
            maxY3250 = max(a3250.y, b3250.y),
            tangentX3250 = dx3250 / len3250,
            tangentY3250 = dy3250 / len3250,
            normalX3250 = -dy3250 / len3250,
            normalY3250 = dx3250 / len3250
        )
    }

    private fun buildGreenSamples3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): List<GreenSample3250> {
        val out3250 = ArrayList<GreenSample3250>()
        polys3250.forEach { poly3250 ->
            val pts3250 = poly3250.pointsLocal
            pts3250.forEachIndexed { idx3250, p3250 ->
                val prev3250 = pts3250.getOrNull((idx3250 - 1).coerceAtLeast(0)) ?: p3250
                val next3250 = pts3250.getOrNull((idx3250 + 1).coerceAtMost(pts3250.lastIndex)) ?: p3250
                val tx3250 = next3250.x - prev3250.x
                val ty3250 = next3250.y - prev3250.y
                val len3250 = hypot(tx3250, ty3250)
                val ux3250 = if (len3250 > 1e-3f) tx3250 / len3250 else 1f
                val uy3250 = if (len3250 > 1e-3f) ty3250 / len3250 else 0f
                out3250 += GreenSample3250(PointF(p3250.x, p3250.y), ux3250, uy3250)
            }
        }
        return out3250
    }

    private fun closestGreenToFilPair3250(
        sample3250: GreenSample3250,
        segments3250: List<CorrSegment3250>,
        pupilLocal3250: PointF?,
        pxmmForGap3250: Float,
        physicalInnerEdgeMode3250: Boolean,
        eyeHardMaskU83250: ByteArray?,
        eyelidSoftMaskU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int,
        side3250: String,
        filBox3250: RectF?
    ): CorrespondencePair3250? {
        val p3250 = sample3250.p3250
        var best23250 = Float.POSITIVE_INFINITY
        var bestPoint3250: PointF? = null
        var bestSigned3250 = 0f
        var bestSegment3250: CorrSegment3250? = null
        for (seg3250 in segments3250) {
            val bboxDx3250 = when {
                p3250.x < seg3250.minX3250 -> seg3250.minX3250 - p3250.x
                p3250.x > seg3250.maxX3250 -> p3250.x - seg3250.maxX3250
                else -> 0f
            }
            val bboxDy3250 = when {
                p3250.y < seg3250.minY3250 -> seg3250.minY3250 - p3250.y
                p3250.y > seg3250.maxY3250 -> p3250.y - seg3250.maxY3250
                else -> 0f
            }
            val bboxD23250 = bboxDx3250 * bboxDx3250 + bboxDy3250 * bboxDy3250
            if (bboxD23250 >= best23250) continue
            val closest3250 = closestPointOnSegment3250(p3250, seg3250.a3250, seg3250.b3250)
            val dx3250 = p3250.x - closest3250.x
            val dy3250 = p3250.y - closest3250.y
            val d23250 = dx3250 * dx3250 + dy3250 * dy3250
            if (d23250 < best23250) {
                best23250 = d23250
                bestPoint3250 = closest3250
                bestSigned3250 = dx3250 * seg3250.normalX3250 + dy3250 * seg3250.normalY3250
                bestSegment3250 = seg3250
            }
        }
        val point3250 = bestPoint3250 ?: return null
        val seg3250 = bestSegment3250
        val pupil3250 = pupilLocal3250?.takeIf { it.x.isFinite() && it.y.isFinite() }
        val dir3250 = pupil3250?.let { pupil ->
            val vx3250 = pupil.x - p3250.x
            val vy3250 = pupil.y - p3250.y
            val len3250 = hypot(vx3250, vy3250)
            if (len3250 > 1e-3f) PointF(vx3250 / len3250, vy3250 / len3250) else null
        }
        val rx3250 = point3250.x - p3250.x
        val ry3250 = point3250.y - p3250.y
        val gapSignedPx3250 =
            dir3250?.let { rx3250 * it.x + ry3250 * it.y } ?: Float.NaN
        val perpErrorPx3250 =
            dir3250?.let { abs(rx3250 * (-it.y) + ry3250 * it.x) } ?: kotlin.math.sqrt(best23250)
        val gapSignedMm3250 =
            if (gapSignedPx3250.isFinite() && pxmmForGap3250.isFinite() && pxmmForGap3250 > 1e-3f) {
                gapSignedPx3250 / pxmmForGap3250
            } else {
                Float.NaN
            }
        val gapAbsurd3250 = gapSignedPx3250.isFinite() && abs(gapSignedPx3250) > 96f
        val perpReject3250 = dir3250 != null && perpErrorPx3250 > 32f
        val distToEye3250 = pupil3250?.let { dist3250(p3250, it) } ?: Float.NaN
        val eyeMaskOverlap3250 = maskHit3250(p3250, eyeHardMaskU83250, roiW3250, roiH3250)
        val eyelidBandOverlap3250 = maskHit3250(p3250, eyelidSoftMaskU83250, roiW3250, roiH3250)
        val tangentAgreement3250 = seg3250?.let {
            abs(sample3250.tangentX3250 * it.tangentX3250 + sample3250.tangentY3250 * it.tangentY3250).coerceIn(0f, 1f)
        } ?: 0f
        val sector3250 = sectorForPoint3250(p3250, filBox3250, side3250)
        val sideOfFil3250 = when {
            bestSigned3250 < -1.5f -> "inside"
            bestSigned3250 > 1.5f -> "outside"
            else -> "crossing"
        }
        val innerEdgeLikelihood3250 = innerEdgeLikelihood3250(
            p3250 = p3250,
            filPoint3250 = point3250,
            pupil3250 = pupil3250,
            filBox3250 = filBox3250,
            sector3250 = sector3250,
            tangentAgreement3250 = tangentAgreement3250,
            eyeMaskOverlap3250 = eyeMaskOverlap3250,
            eyelidBandOverlap3250 = eyelidBandOverlap3250,
            distToFil3250 = kotlin.math.sqrt(best23250)
        )
        val outerEdgePenalty3250 = outerEdgePenalty3250(
            p3250 = p3250,
            pupil3250 = pupil3250,
            filBox3250 = filBox3250,
            sector3250 = sector3250,
            tangentAgreement3250 = tangentAgreement3250
        )
        val anatomyPenalty3250 = (eyeMaskOverlap3250 * 1.0f + eyelidBandOverlap3250 * 0.55f).coerceIn(0f, 1f)
        val physicalReject3250 =
            physicalInnerEdgeMode3250 &&
                (eyeMaskOverlap3250 > 0f || tangentAgreement3250 < 0.35f || innerEdgeLikelihood3250 < 0.18f)
        val usedForFit3250 = !gapAbsurd3250 && !perpReject3250 && !physicalReject3250
        val reason3250 = when {
            dir3250 == null -> "no_pupil"
            gapAbsurd3250 -> "gap_reject"
            perpReject3250 -> "perp_reject"
            physicalInnerEdgeMode3250 && eyeMaskOverlap3250 > 0f -> "rejected_eye_mask"
            physicalInnerEdgeMode3250 && tangentAgreement3250 < 0.35f -> "rejected_tangent_mismatch"
            physicalInnerEdgeMode3250 && outerEdgePenalty3250 > 0.55f && innerEdgeLikelihood3250 < 0.35f -> "rejected_outer_parallel"
            physicalInnerEdgeMode3250 && sector3250 == "temporal" && outerEdgePenalty3250 > 0.45f -> "rejected_temporal_exterior"
            physicalInnerEdgeMode3250 && innerEdgeLikelihood3250 >= 0.50f -> "inner_closest_to_eye"
            gapSignedPx3250 >= 0f -> "used_toward_pupil"
            else -> "used_outward"
        }
        return CorrespondencePair3250(
            greenPoint3250 = p3250,
            filPoint3250 = point3250,
            dist3250 = kotlin.math.sqrt(best23250),
            signedResidual3250 = bestSigned3250,
            pupilPoint3250 = pupil3250,
            dirIn3250 = dir3250,
            gapSignedPx3250 = gapSignedPx3250,
            gapSignedMm3250 = gapSignedMm3250,
            perpErrorPx3250 = perpErrorPx3250,
            usedForFit3250 = usedForFit3250,
            reason3250 = reason3250,
            debugTag3250 = "green_to_fil_pupil_gap",
            sector3250 = sector3250,
            distToEye3250 = distToEye3250,
            distToIris3250 = distToEye3250,
            distToPupilCenter3250 = distToEye3250,
            distToPupilLine3250 = perpErrorPx3250,
            eyeMaskOverlap3250 = eyeMaskOverlap3250,
            eyelidBandOverlap3250 = eyelidBandOverlap3250,
            tangentAgreementWithFil3250 = tangentAgreement3250,
            sideOfFil3250 = sideOfFil3250,
            parallelSiblingDistance3250 = Float.NaN,
            innerEdgeLikelihood3250 = innerEdgeLikelihood3250,
            outerEdgePenalty3250 = outerEdgePenalty3250,
            anatomyPenalty3250 = anatomyPenalty3250
        )
    }

    private fun computePhysicalScore3250(
        pairs3250: List<CorrespondencePair3250>,
        scoringPairs3250: List<CorrespondencePair3250>,
        oldScore3250: Float,
        dx3250: Float,
        dy3250: Float,
        rotDeg3250: Float,
        scale3250: Float,
        coverage3250: Float,
        median3250: Float,
        p903250: Float
    ): CorrPhysicalScore3250 {
        if (pairs3250.isEmpty() || scoringPairs3250.isEmpty()) {
            return CorrPhysicalScore3250(
                enabled3250 = true,
                oldScore3250 = oldScore3250,
                physicalAdjustedScore3250 = oldScore3250 - 1f,
                accepted3250 = false,
                reason3250 = if (pairs3250.isEmpty()) "no_correspondence_pairs" else "no_inner_edge_pairs"
            )
        }
        val usable3250 = scoringPairs3250.filter {
            it.dist3250 <= 18f &&
                it.tangentAgreementWithFil3250 >= 0.35f &&
                it.eyeMaskOverlap3250 <= 0f &&
                it.innerEdgeLikelihood3250 >= 0.18f
        }
        if (usable3250.isEmpty()) {
            return CorrPhysicalScore3250(
                enabled3250 = true,
                oldScore3250 = oldScore3250,
                eyeMaskPenalty3250 = mean3250(pairs3250.map { it.eyeMaskOverlap3250 }).coerceIn(0f, 1f),
                eyelidBandPenalty3250 = mean3250(pairs3250.map { it.eyelidBandOverlap3250 }).coerceIn(0f, 1f),
                scalePenalty3250 = (abs(scale3250 - 1f) / 0.006f).coerceIn(0f, 1f),
                physicalAdjustedScore3250 = oldScore3250 * 0.35f - 1f,
                accepted3250 = false,
                reason3250 = "no_inner_edge_pairs"
            )
        }
        val weightSum3250 = usable3250.sumOf { it.innerEdgeLikelihood3250.toDouble() }.toFloat().coerceAtLeast(1e-3f)
        fun sectorSupport3250(name3250: String): Float =
            (usable3250.filter { it.sector3250 == name3250 }.sumOf { it.innerEdgeLikelihood3250.toDouble() }.toFloat() / weightSum3250).coerceIn(0f, 1f)

        val nasal3250 = sectorSupport3250("nasal")
        val temporal3250 = sectorSupport3250("temporal")
        val bottom3250 = sectorSupport3250("bottom")
        val top3250 = sectorSupport3250("top")
        val minThreeTopes3250 = min(nasal3250, min(temporal3250, bottom3250))
        val nasalTemporalBottomSupport3250 = (
            minThreeTopes3250 * 1.8f +
                min(0.35f, nasal3250) +
                min(0.35f, temporal3250) +
                min(0.35f, bottom3250)
            ).coerceIn(0f, 1f)
        val innerEdgePreference3250 = mean3250(usable3250.map { it.innerEdgeLikelihood3250 }).coerceIn(0f, 1f)
        val tangentScore3250 = mean3250(usable3250.map { it.tangentAgreementWithFil3250 }).coerceIn(0f, 1f)
        val outerPenalty3250 = mean3250(usable3250.map { it.outerEdgePenalty3250 }).coerceIn(0f, 1f)
        val eyePenalty3250 = mean3250(pairs3250.map { it.eyeMaskOverlap3250 }).coerceIn(0f, 1f)
        val eyelidPenalty3250 = mean3250(pairs3250.map { it.eyelidBandOverlap3250 }).coerceIn(0f, 1f)
        val topDominancePenalty3250 = ((top3250 - 0.42f) / 0.38f).coerceIn(0f, 1f)
        val poseCoherencePenalty3250 = (
            hypot(dx3250, dy3250) / 36f +
                abs(rotDeg3250) / 6f
            ).coerceIn(0f, 1.5f) / 1.5f
        val scalePenalty3250 = (abs(scale3250 - 1f) / 0.006f).coerceIn(0f, 1f)
        val adjusted3250 =
            oldScore3250 * 0.35f +
                innerEdgePreference3250 * 0.28f +
                tangentScore3250 * 0.16f +
                nasalTemporalBottomSupport3250 * 0.30f -
                outerPenalty3250 * 0.32f -
                eyePenalty3250 * 0.40f -
                eyelidPenalty3250 * 0.22f -
                topDominancePenalty3250 * 0.30f -
                poseCoherencePenalty3250 * 0.24f -
                scalePenalty3250 * 1.00f
        val accepted3250 =
            coverage3250 >= 0.25f &&
                median3250 <= 24f &&
                p903250 <= 54f &&
                scalePenalty3250 <= 0.001f &&
                eyePenalty3250 < 0.22f &&
                topDominancePenalty3250 < 0.65f &&
                nasal3250 >= 0.08f &&
                temporal3250 >= 0.06f &&
                bottom3250 >= 0.06f &&
                innerEdgePreference3250 >= 0.32f &&
                poseCoherencePenalty3250 < 0.95f
        val reason3250 = when {
            accepted3250 -> "ok_inner_edge_physical_score"
            scalePenalty3250 > 0.001f -> "scale_not_allowed_for_hole_evidence"
            eyePenalty3250 >= 0.22f -> "rejected_eye_mask"
            topDominancePenalty3250 >= 0.65f -> "top_dominant_not_physical_encastre"
            nasal3250 < 0.08f || temporal3250 < 0.06f || bottom3250 < 0.06f -> "insufficient_nasal_temporal_bottom_inner_topes"
            innerEdgePreference3250 < 0.32f -> "inner_edge_likelihood_low"
            poseCoherencePenalty3250 >= 0.95f -> "pose_too_far_from_fil_seed"
            median3250 > 24f || p903250 > 54f -> "inner_edge_distance_above_limit"
            else -> "physical_score_rejected"
        }
        return CorrPhysicalScore3250(
            enabled3250 = true,
            oldScore3250 = oldScore3250,
            innerEdgePreferenceScore3250 = innerEdgePreference3250,
            tangentAgreementScore3250 = tangentScore3250,
            nasalTemporalBottomSupport3250 = nasalTemporalBottomSupport3250,
            outerEdgePenalty3250 = outerPenalty3250,
            eyeMaskPenalty3250 = eyePenalty3250,
            eyelidBandPenalty3250 = eyelidPenalty3250,
            topDominancePenalty3250 = topDominancePenalty3250,
            poseCoherencePenalty3250 = poseCoherencePenalty3250,
            scalePenalty3250 = scalePenalty3250,
            physicalAdjustedScore3250 = adjusted3250,
            accepted3250 = accepted3250,
            reason3250 = reason3250
        )
    }

    private fun sectorForPoint3250(p3250: PointF, filBox3250: RectF?, side3250: String): String {
        val box3250 = filBox3250 ?: return "unknown"
        val cx3250 = box3250.centerX()
        val cy3250 = box3250.centerY()
        val halfW3250 = max(1f, box3250.width() * 0.5f)
        val halfH3250 = max(1f, box3250.height() * 0.5f)
        val nx3250 = (p3250.x - cx3250) / halfW3250
        val ny3250 = (p3250.y - cy3250) / halfH3250
        if (ny3250 > 0.42f && abs(nx3250) < 0.78f) return "bottom"
        if (ny3250 < -0.42f && abs(nx3250) < 0.88f) return "top"
        val nasalIsRight3250 = side3250.startsWith("OD", ignoreCase = true)
        return if ((nasalIsRight3250 && nx3250 >= 0f) || (!nasalIsRight3250 && nx3250 < 0f)) "nasal" else "temporal"
    }

    private fun innerEdgeLikelihood3250(
        p3250: PointF,
        filPoint3250: PointF,
        pupil3250: PointF?,
        filBox3250: RectF?,
        sector3250: String,
        tangentAgreement3250: Float,
        eyeMaskOverlap3250: Float,
        eyelidBandOverlap3250: Float,
        distToFil3250: Float
    ): Float {
        val box3250 = filBox3250 ?: return 0f
        val pupilDist3250 = pupil3250?.let { dist3250(p3250, it) } ?: return 0.25f
        val filToPupil3250 = pupil3250?.let { dist3250(filPoint3250, it) } ?: pupilDist3250
        val innerSideScore3250 = ((filToPupil3250 - pupilDist3250) / max(10f, box3250.width() * 0.09f)).coerceIn(-1f, 1f)
        val eyeNear3250 = (1f - ((pupilDist3250 - box3250.width() * 0.12f) / max(1f, box3250.width() * 0.58f))).coerceIn(0f, 1f)
        val distScore3250 = (1f - distToFil3250 / 24f).coerceIn(0f, 1f)
        val sectorScore3250 = when (sector3250) {
            "nasal", "temporal", "bottom" -> 1f
            "top" -> 0.55f
            else -> 0.45f
        }
        return (
            0.30f * ((innerSideScore3250 + 1f) * 0.5f) +
                0.24f * eyeNear3250 +
                0.22f * tangentAgreement3250 +
                0.14f * distScore3250 +
                0.10f * sectorScore3250 -
                0.85f * eyeMaskOverlap3250 -
                0.38f * eyelidBandOverlap3250
            ).coerceIn(0f, 1f)
    }

    private fun outerEdgePenalty3250(
        p3250: PointF,
        pupil3250: PointF?,
        filBox3250: RectF?,
        sector3250: String,
        tangentAgreement3250: Float
    ): Float {
        val box3250 = filBox3250 ?: return 0f
        val pupilDist3250 = pupil3250?.let { dist3250(p3250, it) } ?: return 0f
        val farFromEye3250 = ((pupilDist3250 - box3250.width() * 0.40f) / max(1f, box3250.width() * 0.35f)).coerceIn(0f, 1f)
        val temporalBoost3250 = if (sector3250 == "temporal") 0.18f else 0f
        val topBoost3250 = if (sector3250 == "top") 0.12f else 0f
        val tangentWeak3250 = (1f - tangentAgreement3250).coerceIn(0f, 1f) * 0.20f
        return (farFromEye3250 * 0.70f + temporalBoost3250 + topBoost3250 + tangentWeak3250).coerceIn(0f, 1f)
    }

    private fun maskHit3250(p3250: PointF, maskU83250: ByteArray?, roiW3250: Int, roiH3250: Int): Float {
        val mask3250 = maskU83250 ?: return 0f
        if (roiW3250 <= 0 || roiH3250 <= 0 || mask3250.size < roiW3250 * roiH3250) return 0f
        val x3250 = p3250.x.roundToInt()
        val y3250 = p3250.y.roundToInt()
        if (x3250 !in 0 until roiW3250 || y3250 !in 0 until roiH3250) return 0f
        return if ((mask3250[y3250 * roiW3250 + x3250].toInt() and 0xFF) != 0) 1f else 0f
    }

    private fun logInnerEdgeChoice3250(side3250: String, pairs3250: List<CorrespondencePair3250>) {
        listOf("nasal", "temporal", "bottom", "top").forEach { sector3250 ->
            val sectorPairs3250 = pairs3250.filter { it.sector3250 == sector3250 }
            if (sectorPairs3250.isEmpty()) {
                Log.d(TAG, "CORR_INNER_EDGE_CHOICE3250[$side3250] sector=$sector3250 candidates=0 reason=no_candidates")
                return@forEach
            }
            val chosen3250 = sectorPairs3250
                .filter { it.eyeMaskOverlap3250 <= 0f && it.tangentAgreementWithFil3250 >= 0.35f }
                .maxByOrNull { it.innerEdgeLikelihood3250 }
            val rejected3250 = sectorPairs3250.maxByOrNull { it.outerEdgePenalty3250 }
            val reason3250 = when {
                chosen3250 == null -> "rejected_eye_mask_or_tangent_mismatch"
                chosen3250.reason3250 == "inner_closest_to_eye" -> "inner_closest_to_eye"
                rejected3250 != null && rejected3250.outerEdgePenalty3250 > chosen3250.outerEdgePenalty3250 + 0.20f -> "rejected_outer_parallel"
                chosen3250.tangentAgreementWithFil3250 < 0.55f -> "rejected_tangent_mismatch"
                sector3250 == "temporal" && chosen3250.outerEdgePenalty3250 > 0.45f -> "rejected_temporal_exterior"
                else -> chosen3250.reason3250
            }
            Log.d(
                TAG,
                "CORR_INNER_EDGE_CHOICE3250[$side3250] sector=$sector3250 candidates=${sectorPairs3250.size} " +
                    "chosenInnerDistToEye=${fmt13250(chosen3250?.distToEye3250 ?: Float.NaN)} " +
                    "rejectedOuterDistToEye=${fmt13250(rejected3250?.distToEye3250 ?: Float.NaN)} " +
                    "chosenDistToFil=${fmt13250(chosen3250?.dist3250 ?: Float.NaN)} " +
                    "rejectedDistToFil=${fmt13250(rejected3250?.dist3250 ?: Float.NaN)} " +
                    "tangentAgreement=${fmt33250(chosen3250?.tangentAgreementWithFil3250 ?: Float.NaN)} " +
                    "eyeMaskOverlap=${fmt33250(chosen3250?.eyeMaskOverlap3250 ?: Float.NaN)} " +
                    "eyelidBandOverlap=${fmt33250(chosen3250?.eyelidBandOverlap3250 ?: Float.NaN)} " +
                    "innerEdgeLikelihood=${fmt33250(chosen3250?.innerEdgeLikelihood3250 ?: Float.NaN)} " +
                    "outerEdgePenalty=${fmt33250(rejected3250?.outerEdgePenalty3250 ?: Float.NaN)} reason=$reason3250"
            )
        }
    }

    private fun logPhysicalScore3250(side3250: String, s3250: CorrPhysicalScore3250) {
        Log.d(
            TAG,
            "CORR_PHYSICAL_SCORE3250[$side3250] oldScore=${fmt33250(s3250.oldScore3250)} " +
                "innerEdgePreferenceScore=${fmt33250(s3250.innerEdgePreferenceScore3250)} " +
                "tangentAgreementScore=${fmt33250(s3250.tangentAgreementScore3250)} " +
                "nasalTemporalBottomSupport=${fmt33250(s3250.nasalTemporalBottomSupport3250)} " +
                "outerEdgePenalty=${fmt33250(s3250.outerEdgePenalty3250)} " +
                "eyeMaskPenalty=${fmt33250(s3250.eyeMaskPenalty3250)} " +
                "eyelidBandPenalty=${fmt33250(s3250.eyelidBandPenalty3250)} " +
                "topDominancePenalty=${fmt33250(s3250.topDominancePenalty3250)} " +
                "poseCoherencePenalty=${fmt33250(s3250.poseCoherencePenalty3250)} " +
                "scalePenalty=${fmt33250(s3250.scalePenalty3250)} " +
                "physicalAdjustedScore=${fmt33250(s3250.physicalAdjustedScore3250)} " +
                "accepted=${s3250.accepted3250} reason=${s3250.reason3250}"
        )
    }

    private fun closestPointOnSegment3250(p3250: PointF, a3250: PointF, b3250: PointF): PointF {
        val vx3250 = b3250.x - a3250.x
        val vy3250 = b3250.y - a3250.y
        val len23250 = vx3250 * vx3250 + vy3250 * vy3250
        if (len23250 <= 1e-6f) return PointF(a3250.x, a3250.y)
        val t3250 = (((p3250.x - a3250.x) * vx3250 + (p3250.y - a3250.y) * vy3250) / len23250).coerceIn(0f, 1f)
        return PointF(a3250.x + t3250 * vx3250, a3250.y + t3250 * vy3250)
    }

    private fun score3250(
        filPts3250: List<PointF>,
        holePts3250: List<PointF>,
        dx3250: Float,
        dy3250: Float,
        rot3250: Float,
        scaleMicro3250: Float
    ): Fit3250 {
        val filSample3250 = downsample3250(filPts3250, 260)
        val dists3250 = filSample3250.map { nearestDist3250(it, holePts3250) }
        val median3250 = median3250(dists3250)
        val p903250 = percentile3250(dists3250, 0.90f)
        val coverage3250 = dists3250.count { it <= 9f }.toFloat() / dists3250.size.coerceAtLeast(1).toFloat()
        val transformPenalty3250 = abs(scaleMicro3250 - 1f) * 1.2f + abs(rot3250) * 0.020f + hypot(dx3250, dy3250) * 0.004f
        val score3250 = coverage3250 * 1.3f - (median3250 / 34f).coerceAtMost(1.5f) * 0.45f -
            (p903250 / 72f).coerceAtMost(1.5f) * 0.22f - transformPenalty3250
        return Fit3250(dx3250, dy3250, rot3250, scaleMicro3250, filPts3250, median3250, p903250, coverage3250, score3250)
    }

    private fun render3250(
        gray3250: ByteArray,
        w3250: Int,
        h3250: Int,
        initialFil3250: List<PointF>,
        adjustedFil3250: List<PointF>,
        corrPairs3250: List<CorrespondencePair3250>
    ): Bitmap {
        val bmp3250 = Bitmap.createBitmap(w3250, h3250, Bitmap.Config.ARGB_8888)
        val pixels3250 = IntArray(w3250 * h3250)
        for (i3250 in pixels3250.indices) {
            val g3250 = if (i3250 in gray3250.indices) gray3250[i3250].toInt() and 0xFF else 0
            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }
        bmp3250.setPixels(pixels3250, 0, w3250, 0, 0, w3250, h3250)
        val canvas3250 = Canvas(bmp3250)
        val greenUsed3250 = fillPaint3250(Color.rgb(0, 255, 80))
        val greenRejected3250 = fillPaint3250(Color.rgb(255, 190, 0))
        val redInitial3250 = paint3250(Color.argb(190, 255, 80, 80), 1.5f)
        val redFinal3250 = paint3250(Color.rgb(255, 20, 20), 2.8f)
        val pairUsed3250 = paint3250(Color.argb(155, 255, 255, 255), 1f)
        val pairRejected3250 = paint3250(Color.argb(205, 255, 130, 0), 1.4f)
        val pupilRay3250 = paint3250(Color.argb(95, 0, 255, 80), 0.8f)
        val text3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = max(12f, min(w3250, h3250) / 34f)
            style = Paint.Style.FILL
        }

        draw3250(canvas3250, initialFil3250, redInitial3250, close3250 = true)
        downsample3250(corrPairs3250, 260).forEach { pair3250 ->
            val p3250 = if (pair3250.usedForFit3250) greenUsed3250 else greenRejected3250
            canvas3250.drawCircle(pair3250.greenPoint3250.x, pair3250.greenPoint3250.y, 2.4f, p3250)
        }
        downsample3250(corrPairs3250.filter { it.pupilPoint3250 != null }, 36).forEach { pair3250 ->
            val pupil3250 = pair3250.pupilPoint3250 ?: return@forEach
            canvas3250.drawLine(
                pair3250.greenPoint3250.x,
                pair3250.greenPoint3250.y,
                pupil3250.x,
                pupil3250.y,
                pupilRay3250
            )
        }
        corrPairs3250
            .filter { it.dist3250 <= 30f }
            .let { downsample3250(it, 120) }
            .forEach { pair3250 ->
                val paint3250 = if (pair3250.usedForFit3250) pairUsed3250 else pairRejected3250
                canvas3250.drawLine(
                    pair3250.greenPoint3250.x,
                    pair3250.greenPoint3250.y,
                    pair3250.filPoint3250.x,
                    pair3250.filPoint3250.y,
                    paint3250
                )
        }
        downsample3250(corrPairs3250.filter { it.gapSignedPx3250.isFinite() }, 18).forEach { pair3250 ->
            val midX3250 = (pair3250.greenPoint3250.x + pair3250.filPoint3250.x) * 0.5f
            val midY3250 = (pair3250.greenPoint3250.y + pair3250.filPoint3250.y) * 0.5f
            val mm3250 = if (pair3250.gapSignedMm3250.isFinite()) {
                "/${fmt13250(pair3250.gapSignedMm3250)}mm"
            } else {
                ""
            }
            canvas3250.drawText(
                "${fmt13250(pair3250.gapSignedPx3250)}px$mm3250",
                midX3250 + 2f,
                midY3250 - 2f,
                text3250
            )
        }
        draw3250(canvas3250, adjustedFil3250, redFinal3250, close3250 = true)
        return bmp3250
    }

    private fun transform3250(points3250: List<PointF>, origin3250: PointF, scale3250: Float, rotDeg3250: Float, dx3250: Float, dy3250: Float): List<PointF> {
        val th3250 = Math.toRadians(rotDeg3250.toDouble())
        val ct3250 = cos(th3250).toFloat()
        val st3250 = sin(th3250).toFloat()
        return points3250.map {
            val x3250 = (it.x - origin3250.x) * scale3250
            val y3250 = (it.y - origin3250.y) * scale3250
            PointF(origin3250.x + x3250 * ct3250 - y3250 * st3250 + dx3250, origin3250.y + x3250 * st3250 + y3250 * ct3250 + dy3250)
        }
    }

    private fun translatePoints3250(points3250: List<PointF>, dx3250: Float, dy3250: Float): List<PointF> =
        points3250.map { PointF(it.x + dx3250, it.y + dy3250) }

    private fun bbox3250(points3250: List<PointF>): RectF? {
        if (points3250.isEmpty()) return null
        var l3250 = Float.POSITIVE_INFINITY
        var t3250 = Float.POSITIVE_INFINITY
        var r3250 = Float.NEGATIVE_INFINITY
        var b3250 = Float.NEGATIVE_INFINITY
        points3250.forEach {
            l3250 = min(l3250, it.x)
            r3250 = max(r3250, it.x)
            t3250 = min(t3250, it.y)
            b3250 = max(b3250, it.y)
        }
        return RectF(l3250, t3250, r3250, b3250)
    }

    private fun draw3250(c3250: Canvas, pts3250: List<PointF>, p3250: Paint, close3250: Boolean = false) {
        for (i3250 in 1 until pts3250.size) c3250.drawLine(pts3250[i3250 - 1].x, pts3250[i3250 - 1].y, pts3250[i3250].x, pts3250[i3250].y, p3250)
        if (close3250 && pts3250.size > 2) c3250.drawLine(pts3250.last().x, pts3250.last().y, pts3250.first().x, pts3250.first().y, p3250)
    }

    private fun drawTick3250(c3250: Canvas, p3250: PointF, paint3250: Paint) {
        val r3250 = 5f
        c3250.drawLine(p3250.x - r3250, p3250.y, p3250.x + r3250, p3250.y, paint3250)
        c3250.drawLine(p3250.x, p3250.y - r3250, p3250.x, p3250.y + r3250, paint3250)
    }

    private fun paint3250(color3250: Int, stroke3250: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = stroke3250
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

    private fun fillPaint3250(color3250: Int): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.FILL
        }

    private fun <T> downsample3250(points3250: List<T>, max3250: Int): List<T> {
        if (points3250.size <= max3250) return points3250
        val step3250 = max(1, points3250.size / max3250)
        return points3250.filterIndexed { idx3250, _ -> idx3250 % step3250 == 0 }.take(max3250)
    }

    private fun nearestDist3250(p3250: PointF, points3250: List<PointF>): Float =
        nearestPoint3250(p3250, points3250)?.let { hypot(p3250.x - it.x, p3250.y - it.y) } ?: 999f

    private fun nearestPoint3250(p3250: PointF, points3250: List<PointF>): PointF? =
        points3250.minByOrNull { hypot(p3250.x - it.x, p3250.y - it.y) }

    private fun dist3250(a3250: PointF, b3250: PointF): Float =
        hypot(a3250.x - b3250.x, a3250.y - b3250.y)

    private fun computeResidualFieldStats3250(
        filPts3250: List<PointF>,
        holePts3250: List<PointF>,
        maxDistPx3250: Float = 40f,
        maxSamples3250: Int = 260
    ): ResidualFieldStats3250 {
        val sample3250 = downsample3250(filPts3250, maxSamples3250)
        if (sample3250.isEmpty() || holePts3250.isEmpty()) {
            return emptyResidualFieldStats3250(sample3250.size, 0, "insufficient_residual_vectors")
        }
        val vectors3250 = sample3250.mapNotNull { p3250 ->
            val q3250 = nearestPoint3250(p3250, holePts3250) ?: return@mapNotNull null
            val dx3250 = q3250.x - p3250.x
            val dy3250 = q3250.y - p3250.y
            ResidualVector3250(
                fromFil3250 = p3250,
                toHole3250 = q3250,
                dx3250 = dx3250,
                dy3250 = dy3250,
                dist3250 = hypot(dx3250, dy3250)
            )
        }
        val used3250 = vectors3250.filter { it.dist3250 <= maxDistPx3250 }
        if (used3250.size < 12) {
            return emptyResidualFieldStats3250(vectors3250.size, used3250.size, "insufficient_residual_vectors")
        }

        val center3250 = meanPoint3250(sample3250)
        val meanDx3250 = mean3250(used3250.map { it.dx3250 })
        val meanDy3250 = mean3250(used3250.map { it.dy3250 })
        val medianDist3250 = median3250(used3250.map { it.dist3250 })
        val p90Dist3250 = percentile3250(used3250.map { it.dist3250 }, 0.90f)
        val meanAbsDx3250 = mean3250(used3250.map { abs(it.dx3250) })
        val meanAbsDy3250 = mean3250(used3250.map { abs(it.dy3250) })
        val leftMeanDx3250 = mean3250(used3250.filter { it.fromFil3250.x < center3250.x }.map { it.dx3250 })
        val rightMeanDx3250 = mean3250(used3250.filter { it.fromFil3250.x >= center3250.x }.map { it.dx3250 })
        val topMeanDy3250 = mean3250(used3250.filter { it.fromFil3250.y < center3250.y }.map { it.dy3250 })
        val bottomMeanDy3250 = mean3250(used3250.filter { it.fromFil3250.y >= center3250.y }.map { it.dy3250 })

        val radialComponents3250 = ArrayList<Float>(used3250.size)
        val tangentOverRadius3250 = ArrayList<Float>(used3250.size)
        used3250.forEach { v3250 ->
            val rx3250 = v3250.fromFil3250.x - center3250.x
            val ry3250 = v3250.fromFil3250.y - center3250.y
            val r3250 = hypot(rx3250, ry3250)
            if (r3250 > 1f && r3250.isFinite()) {
                val ux3250 = rx3250 / r3250
                val uy3250 = ry3250 / r3250
                radialComponents3250 += v3250.dx3250 * ux3250 + v3250.dy3250 * uy3250
                val tx3250 = -uy3250
                val ty3250 = ux3250
                tangentOverRadius3250 += (v3250.dx3250 * tx3250 + v3250.dy3250 * ty3250) / r3250
            }
        }
        val radialBias3250 = mean3250(radialComponents3250)
        val rotationBiasDeg3250 = Math.toDegrees(mean3250(tangentOverRadius3250).toDouble()).toFloat()
        val translationMag3250 = hypot(meanDx3250, meanDy3250)
        val diagnosis3250 = when {
            translationMag3250 > 6f && medianDist3250 <= 24f -> "translation_bias"
            abs(radialBias3250) > 4f -> "scale_bias"
            abs(rotationBiasDeg3250) > 2f -> "rotation_bias"
            medianDist3250 < 8f && p90Dist3250 < 20f -> "low_residual"
            else -> "mixed_residual"
        }
        return ResidualFieldStats3250(
            count3250 = vectors3250.size,
            used3250 = used3250.size,
            meanDx3250 = meanDx3250,
            meanDy3250 = meanDy3250,
            medianDist3250 = medianDist3250,
            p90Dist3250 = p90Dist3250,
            meanAbsDx3250 = meanAbsDx3250,
            meanAbsDy3250 = meanAbsDy3250,
            leftMeanDx3250 = leftMeanDx3250,
            rightMeanDx3250 = rightMeanDx3250,
            topMeanDy3250 = topMeanDy3250,
            bottomMeanDy3250 = bottomMeanDy3250,
            radialBias3250 = radialBias3250,
            rotationBiasDeg3250 = rotationBiasDeg3250,
            suggestedTx3250 = meanDx3250,
            suggestedTy3250 = meanDy3250,
            diagnosis3250 = diagnosis3250
        )
    }

    private fun emptyResidualFieldStats3250(
        count3250: Int,
        used3250: Int,
        diagnosis3250: String
    ): ResidualFieldStats3250 =
        ResidualFieldStats3250(
            count3250 = count3250,
            used3250 = used3250,
            meanDx3250 = Float.NaN,
            meanDy3250 = Float.NaN,
            medianDist3250 = Float.NaN,
            p90Dist3250 = Float.NaN,
            meanAbsDx3250 = Float.NaN,
            meanAbsDy3250 = Float.NaN,
            leftMeanDx3250 = Float.NaN,
            rightMeanDx3250 = Float.NaN,
            topMeanDy3250 = Float.NaN,
            bottomMeanDy3250 = Float.NaN,
            radialBias3250 = Float.NaN,
            rotationBiasDeg3250 = Float.NaN,
            suggestedTx3250 = Float.NaN,
            suggestedTy3250 = Float.NaN,
            diagnosis3250 = diagnosis3250
        )

    private fun meanPoint3250(points3250: List<PointF>): PointF {
        if (points3250.isEmpty()) return PointF(Float.NaN, Float.NaN)
        var sx3250 = 0f
        var sy3250 = 0f
        points3250.forEach { p3250 ->
            sx3250 += p3250.x
            sy3250 += p3250.y
        }
        return PointF(sx3250 / points3250.size.toFloat(), sy3250 / points3250.size.toFloat())
    }

    private fun mean3250(values3250: List<Float>): Float {
        val finite3250 = values3250.filter { it.isFinite() }
        if (finite3250.isEmpty()) return Float.NaN
        return finite3250.sum() / finite3250.size.toFloat()
    }

    private fun buildFilHboxDebug3250(
        filPtsMm3250: List<PointF>,
        filPtsLocalFull3250: List<PointF>,
        origin3250: PointF,
        scale3250: Float,
        allowGeometry3250: Boolean
    ): FilHboxDebug3250? {
        if (!allowGeometry3250) return null
        if (filPtsMm3250.size < 2 || filPtsLocalFull3250.size != filPtsMm3250.size) return null
        val count3250 = filPtsMm3250.size
        val leftIndex3250 = (0 until count3250).minByOrNull { filPtsMm3250[it].x } ?: return null
        val rightIndex3250 = (0 until count3250).maxByOrNull { filPtsMm3250[it].x } ?: return null
        val leftMm3250 = filPtsMm3250[leftIndex3250]
        val rightMm3250 = filPtsMm3250[rightIndex3250]
        val hboxFromPoints3250 = rightMm3250.x - leftMm3250.x
        if (!hboxFromPoints3250.isFinite() || hboxFromPoints3250 <= 0f) return null
        val projected3250 = transform3250(
            points3250 = listOf(filPtsLocalFull3250[leftIndex3250], filPtsLocalFull3250[rightIndex3250]),
            origin3250 = origin3250,
            scale3250 = scale3250,
            rotDeg3250 = 0f,
            dx3250 = 0f,
            dy3250 = 0f
        )
        val leftRoi3250 = projected3250[0]
        val rightRoi3250 = projected3250[1]
        return FilHboxDebug3250(
            valid3250 = true,
            leftIndex3250 = leftIndex3250,
            rightIndex3250 = rightIndex3250,
            hboxFromPointsMm3250 = hboxFromPoints3250,
            leftMm3250 = leftMm3250,
            rightMm3250 = rightMm3250,
            leftRoi3250 = leftRoi3250,
            rightRoi3250 = rightRoi3250,
            projectedWidthPx3250 = abs(rightRoi3250.x - leftRoi3250.x)
        )
    }

    private fun buildHboxPairAnchor3250(
        filPtsLocalFull3250: List<PointF>,
        filHboxDebug3250: FilHboxDebug3250?,
        widthDiagnosis3250: WidthDiagnosis3250
    ): HboxAnchorDebug3250 {
        val scan3250 = widthDiagnosis3250.maxScanline3250
        if (filHboxDebug3250 == null || !filHboxDebug3250.valid3250) {
            return emptyHboxAnchor3250("no_full_fil_local_geometry")
        }
        if (scan3250 == null) {
            return emptyHboxAnchor3250("missing_inner_max")
        }
        val leftIdx3250 = filHboxDebug3250.leftIndex3250
        val rightIdx3250 = filHboxDebug3250.rightIndex3250
        if (leftIdx3250 !in filPtsLocalFull3250.indices || rightIdx3250 !in filPtsLocalFull3250.indices) {
            return emptyHboxAnchor3250("hbox_index_out_of_range")
        }
        val innerLeftRoi3250 = PointF(scan3250.xMin3250, scan3250.y3250)
        val innerRightRoi3250 = PointF(scan3250.xMax3250, scan3250.y3250)
        val filLeftLocal3250 = filPtsLocalFull3250[leftIdx3250]
        val filRightLocal3250 = filPtsLocalFull3250[rightIdx3250]
        val filVecX3250 = filRightLocal3250.x - filLeftLocal3250.x
        val filVecY3250 = filRightLocal3250.y - filLeftLocal3250.y
        val roiVecX3250 = innerRightRoi3250.x - innerLeftRoi3250.x
        val roiVecY3250 = innerRightRoi3250.y - innerLeftRoi3250.y
        val filLen3250 = hypot(filVecX3250, filVecY3250)
        val roiLen3250 = hypot(roiVecX3250, roiVecY3250)
        if (!filLen3250.isFinite() || !roiLen3250.isFinite() || filLen3250 <= 1f || roiLen3250 <= 1f) {
            return emptyHboxAnchor3250("invalid_pair_lengths")
        }
        val scale3250 = roiLen3250 / filLen3250
        val rotRad3250 = atan2(roiVecY3250, roiVecX3250) - atan2(filVecY3250, filVecX3250)
        val rotDeg3250 = Math.toDegrees(rotRad3250.toDouble()).toFloat()
        val filMid3250 = PointF((filLeftLocal3250.x + filRightLocal3250.x) * 0.5f, (filLeftLocal3250.y + filRightLocal3250.y) * 0.5f)
        val roiMid3250 = PointF((innerLeftRoi3250.x + innerRightRoi3250.x) * 0.5f, (innerLeftRoi3250.y + innerRightRoi3250.y) * 0.5f)
        val anchoredPts3250 = transformHboxPairAnchored3250(filPtsLocalFull3250, filMid3250, roiMid3250, scale3250, rotRad3250)
        val hboxAnchored3250 = transformHboxPairAnchored3250(listOf(filLeftLocal3250, filRightLocal3250), filMid3250, roiMid3250, scale3250, rotRad3250)
        return HboxAnchorDebug3250(
            hasAnchor3250 = true,
            pts3250 = anchoredPts3250,
            innerLeftRoi3250 = innerLeftRoi3250,
            innerRightRoi3250 = innerRightRoi3250,
            innerWidthPx3250 = roiLen3250,
            filLeftLocal3250 = filLeftLocal3250,
            filRightLocal3250 = filRightLocal3250,
            filHBoxLenLocalPx3250 = filLen3250,
            scaleFromPair3250 = scale3250,
            rotFromPairDeg3250 = rotDeg3250,
            filMidLocal3250 = filMid3250,
            roiMid3250 = roiMid3250,
            leftAnchoredRoi3250 = hboxAnchored3250.getOrNull(0),
            rightAnchoredRoi3250 = hboxAnchored3250.getOrNull(1),
            reason3250 = "ok"
        )
    }

    private fun transformHboxPairAnchored3250(
        points3250: List<PointF>,
        filMid3250: PointF,
        roiMid3250: PointF,
        scale3250: Float,
        rotRad3250: Float
    ): List<PointF> {
        val ct3250 = cos(rotRad3250)
        val st3250 = sin(rotRad3250)
        return points3250.map { p3250 ->
            val x03250 = (p3250.x - filMid3250.x) * scale3250
            val y03250 = (p3250.y - filMid3250.y) * scale3250
            PointF(
                roiMid3250.x + x03250 * ct3250 - y03250 * st3250,
                roiMid3250.y + x03250 * st3250 + y03250 * ct3250
            )
        }
    }

    private fun emptyHboxAnchor3250(reason3250: String): HboxAnchorDebug3250 =
        HboxAnchorDebug3250(
            hasAnchor3250 = false,
            pts3250 = emptyList(),
            innerLeftRoi3250 = null,
            innerRightRoi3250 = null,
            innerWidthPx3250 = Float.NaN,
            filLeftLocal3250 = null,
            filRightLocal3250 = null,
            filHBoxLenLocalPx3250 = Float.NaN,
            scaleFromPair3250 = Float.NaN,
            rotFromPairDeg3250 = Float.NaN,
            filMidLocal3250 = null,
            roiMid3250 = null,
            leftAnchoredRoi3250 = null,
            rightAnchoredRoi3250 = null,
            reason3250 = reason3250
        )

    private fun logFilHbox3250(
        side3250: String,
        hboxFilMm3250: Float,
        pxmmInner3250: Float,
        hbox3250: FilHboxDebug3250?
    ) {
        Log.d(
            TAG,
            "DEBUG_PIECE_FIL_HBOX3250[$side3250] hboxFilMm=${fmt13250(hboxFilMm3250)} " +
                "hboxFromPointsMm=${fmt13250(hbox3250?.hboxFromPointsMm3250 ?: Float.NaN)} " +
                "filHBoxLeftMm=${fmtPoint3250(hbox3250?.leftMm3250)} filHBoxRightMm=${fmtPoint3250(hbox3250?.rightMm3250)} " +
                "filHBoxLeftRoi=${fmtPoint3250(hbox3250?.leftRoi3250)} filHBoxRightRoi=${fmtPoint3250(hbox3250?.rightRoi3250)} " +
                "filHBoxProjectedWidthPx=${fmt13250(hbox3250?.projectedWidthPx3250 ?: Float.NaN)} " +
                "pxmmInner=${fmt33250(pxmmInner3250)} expectedHBoxWidthPx=${fmt13250(hboxFilMm3250 * pxmmInner3250)}"
        )
    }

    private fun logResidualField3250(
        side3250: String,
        target3250: String,
        stats3250: ResidualFieldStats3250
    ) {
        Log.d(
            TAG,
            "DEBUG_PIECE_RESIDUAL_FIELD3250[$side3250] target=$target3250 " +
                "count=${stats3250.count3250} used=${stats3250.used3250} " +
                "meanDx=${fmt13250(stats3250.meanDx3250)} meanDy=${fmt13250(stats3250.meanDy3250)} " +
                "medianDist=${fmt13250(stats3250.medianDist3250)} p90Dist=${fmt13250(stats3250.p90Dist3250)} " +
                "meanAbsDx=${fmt13250(stats3250.meanAbsDx3250)} meanAbsDy=${fmt13250(stats3250.meanAbsDy3250)} " +
                "leftMeanDx=${fmt13250(stats3250.leftMeanDx3250)} rightMeanDx=${fmt13250(stats3250.rightMeanDx3250)} " +
                "topMeanDy=${fmt13250(stats3250.topMeanDy3250)} bottomMeanDy=${fmt13250(stats3250.bottomMeanDy3250)} " +
                "radialBias=${fmt13250(stats3250.radialBias3250)} rotationBiasDeg=${fmt13250(stats3250.rotationBiasDeg3250)} " +
                "suggestedTx=${fmt13250(stats3250.suggestedTx3250)} suggestedTy=${fmt13250(stats3250.suggestedTy3250)} " +
                "diagnosis=${stats3250.diagnosis3250}"
        )
    }

    private fun logRoiHboxMatch3250(
        side3250: String,
        widthDiagnosis3250: WidthDiagnosis3250,
        hbox3250: FilHboxDebug3250?
    ) {
        val scan3250 = widthDiagnosis3250.maxScanline3250
        val innerLeft3250 = scan3250?.let { PointF(it.xMin3250, it.y3250) }
        val innerRight3250 = scan3250?.let { PointF(it.xMax3250, it.y3250) }
        val innerWidth3250 = widthDiagnosis3250.observedWidthUsedPx3250
        val deltaLeft3250 = if (innerLeft3250 != null && hbox3250 != null) dist3250(innerLeft3250, hbox3250.leftRoi3250) else Float.NaN
        val deltaRight3250 = if (innerRight3250 != null && hbox3250 != null) dist3250(innerRight3250, hbox3250.rightRoi3250) else Float.NaN
        val deltaWidth3250 = if (hbox3250 != null && innerWidth3250.isFinite()) hbox3250.projectedWidthPx3250 - innerWidth3250 else Float.NaN
        val widthRatio3250 = if (hbox3250 != null && innerWidth3250.isFinite() && innerWidth3250 > 0f) {
            hbox3250.projectedWidthPx3250 / innerWidth3250
        } else {
            Float.NaN
        }
        val diagnosis3250 = when {
            !widthRatio3250.isFinite() -> "no_hbox_match"
            widthRatio3250 < 0.94f -> "fil_hbox_too_small_vs_inner"
            widthRatio3250 > 1.06f -> "fil_hbox_too_large_vs_inner"
            max(deltaLeft3250.takeIf { it.isFinite() } ?: 0f, deltaRight3250.takeIf { it.isFinite() } ?: 0f) > 14f -> "fil_hbox_shifted_vs_inner"
            else -> "ok"
        }
        Log.d(
            TAG,
            "DEBUG_PIECE_ROI_HBOX_MATCH3250[$side3250] innerObservedLeftRoi=${fmtPoint3250(innerLeft3250)} " +
                "innerObservedRightRoi=${fmtPoint3250(innerRight3250)} innerObservedWidthPx=${fmt13250(innerWidth3250)} " +
                "filHBoxLeftRoi=${fmtPoint3250(hbox3250?.leftRoi3250)} filHBoxRightRoi=${fmtPoint3250(hbox3250?.rightRoi3250)} " +
                "filHBoxProjectedWidthPx=${fmt13250(hbox3250?.projectedWidthPx3250 ?: Float.NaN)} " +
                "deltaLeftPx=${fmt13250(deltaLeft3250)} deltaRightPx=${fmt13250(deltaRight3250)} " +
                "deltaWidthPx=${fmt13250(deltaWidth3250)} widthRatio=${fmt33250(widthRatio3250)} diagnosis=$diagnosis3250"
        )
    }

    private fun logHboxAnchor3250(
        side3250: String,
        anchor3250: HboxAnchorDebug3250,
        hbox3250: FilHboxDebug3250?
    ) {
        Log.d(
            TAG,
            "DEBUG_PIECE_HBOX_ANCHOR3250[$side3250] hasAnchor=${anchor3250.hasAnchor3250} " +
                "innerLeftRoi=${fmtPoint3250(anchor3250.innerLeftRoi3250)} innerRightRoi=${fmtPoint3250(anchor3250.innerRightRoi3250)} " +
                "innerWidthPx=${fmt13250(anchor3250.innerWidthPx3250)} " +
                "filLeftLocal=${fmtPoint3250(anchor3250.filLeftLocal3250)} filRightLocal=${fmtPoint3250(anchor3250.filRightLocal3250)} " +
                "filLeftMm=${fmtPoint3250(hbox3250?.leftMm3250)} filRightMm=${fmtPoint3250(hbox3250?.rightMm3250)} " +
                "filHBoxLenLocalPx=${fmt13250(anchor3250.filHBoxLenLocalPx3250)} " +
                "scaleFromPair=${fmt33250(anchor3250.scaleFromPair3250)} rotFromPairDeg=${fmt13250(anchor3250.rotFromPairDeg3250)} " +
                "filMidLocal=${fmtPoint3250(anchor3250.filMidLocal3250)} roiMid=${fmtPoint3250(anchor3250.roiMid3250)} " +
                "anchorMode=hbox_pair_midpoint reason=${anchor3250.reason3250}"
        )
    }

    private fun logHboxAnchorScore3250(
        side3250: String,
        anchor3250: HboxAnchorDebug3250,
        anchorScore3250: Fit3250?,
        anchorEdgeStats3250: EdgeSupportStats3250,
        initialCenteredScore3250: Fit3250,
        observedCenteredScore3250: Fit3250?
    ) {
        val betterThanCenteredInitial3250 = anchorScore3250 != null && improvesFit3250(anchorScore3250, initialCenteredScore3250)
        val betterThanCenteredObserved3250 = anchorScore3250 != null && observedCenteredScore3250 != null && improvesFit3250(anchorScore3250, observedCenteredScore3250)
        val diagnosis3250 = when {
            anchorScore3250 == null && anchor3250.reason3250 == "no_full_fil_local_geometry" -> "no_full_fil_local_geometry"
            anchorScore3250 == null -> "no_hbox_anchor"
            betterThanCenteredObserved3250 || betterThanCenteredInitial3250 -> "center_origin_was_wrong"
            else -> "scale_or_shape_or_inner_points_issue"
        }
        Log.d(
            TAG,
            "DEBUG_PIECE_HBOX_ANCHOR_SCORE3250[$side3250] " +
                "polyMedianDist=${fmt13250(anchorScore3250?.medianDist3250 ?: Float.NaN)} " +
                "polyP90Dist=${fmt13250(anchorScore3250?.p90Dist3250 ?: Float.NaN)} " +
                "polyCoverage=${fmt33250(anchorScore3250?.coverage3250 ?: Float.NaN)} " +
                "edgeMedianDist=${fmt13250(anchorEdgeStats3250.medianDist3250)} edgeP90Dist=${fmt13250(anchorEdgeStats3250.p90Dist3250)} " +
                "edgeCoverage=${fmt33250(anchorEdgeStats3250.coverage3250)} " +
                "betterThanCenteredInitial=$betterThanCenteredInitial3250 betterThanCenteredObserved=$betterThanCenteredObserved3250 " +
                "diagnosis=$diagnosis3250"
        )
        Log.d(
            TAG,
            "DEBUG_PIECE_JARDIN3250[$side3250] centeredTransformSuspect=${diagnosis3250 == "center_origin_was_wrong"} " +
                "diagnosis=$diagnosis3250 anchorMode=hbox_pair_midpoint"
        )
    }

    private fun improvesFit3250(candidate3250: Fit3250, baseline3250: Fit3250): Boolean {
        val coverageGain3250 = candidate3250.coverage3250 - baseline3250.coverage3250
        val medianGain3250 = baseline3250.medianDist3250 - candidate3250.medianDist3250
        return coverageGain3250 >= 0.035f || medianGain3250 >= 3f
    }

    private fun computeObservedWidthDiagnosis3250(
        holePts3250: List<PointF>,
        edgeU83250: ByteArray?,
        w3250: Int,
        h3250: Int,
        hboxFilMm3250: Float,
        pxmmInner3250: Float
    ): WidthDiagnosis3250 {
        val box3250 = bbox3250(holePts3250)
        if (box3250 == null || holePts3250.size < 12 || !hboxFilMm3250.isFinite() || hboxFilMm3250 <= 0f) {
            return WidthDiagnosis3250(
                observedWidthMedianPx3250 = Float.NaN,
                observedWidthP75Px3250 = Float.NaN,
                observedWidthP90Px3250 = Float.NaN,
                observedWidthMaxCoherentPx3250 = Float.NaN,
                observedWidthUsedPx3250 = Float.NaN,
                pxmmFromObservedWidth3250 = Float.NaN,
                widthRatioUsed3250 = Float.NaN,
                widthDiagnosis3250 = "no_width_scanlines",
                recommendedAction3250 = "inspect_principal_inner_structure",
                maxScanline3250 = null
            )
        }
        val edgeMap3250 = edgeU83250?.takeIf { it.size >= w3250 * h3250 }
        val hasEdgeMap3250 = edgeMap3250 != null
        val yTol3250 = max(2f, (box3250.height() * 0.012f).coerceAtMost(5f))
        val scanCount3250 = 64
        val top3250 = box3250.top + box3250.height() * 0.08f
        val bottom3250 = box3250.bottom - box3250.height() * 0.08f
        val minPointCount3250 = 6
        val minWidthPx3250 = max(28f, box3250.width() * 0.38f)
        val maxWidthPx3250 = min(w3250.toFloat(), box3250.width() * 1.06f)
        val scans3250 = ArrayList<WidthScanline3250>()
        for (i3250 in 0 until scanCount3250) {
            val t3250 = if (scanCount3250 <= 1) 0.5f else i3250.toFloat() / (scanCount3250 - 1).toFloat()
            val y3250 = top3250 + (bottom3250 - top3250) * t3250
            val near3250 = holePts3250.filter { abs(it.y - y3250) <= yTol3250 }
            if (near3250.size < minPointCount3250) {
                scans3250 += WidthScanline3250(y3250, Float.NaN, Float.NaN, Float.NaN, near3250.size, 0f, false, "too_few_points")
                continue
            }
            val xs3250 = near3250.map { it.x }.sorted()
            val xMin3250 = robustEndpoint3250(xs3250, low3250 = true)
            val xMax3250 = robustEndpoint3250(xs3250, low3250 = false)
            val width3250 = xMax3250 - xMin3250
            val edgeCoverage3250 = if (edgeMap3250 != null) {
                near3250.count { nearestEdgeDist3250(it, edgeMap3250, w3250, h3250, 3) <= 3f }
                    .toFloat() / near3250.size.toFloat()
            } else {
                1f
            }
            val accepted3250 = when {
                !width3250.isFinite() || width3250 <= 0f -> false
                width3250 < minWidthPx3250 -> false
                width3250 > maxWidthPx3250 -> false
                hasEdgeMap3250 && edgeCoverage3250 < 0.12f -> false
                !endpointHasNeighbor3250(xs3250, xMin3250) -> false
                !endpointHasNeighbor3250(xs3250, xMax3250) -> false
                else -> true
            }
            val reason3250 = when {
                accepted3250 -> "accepted"
                !width3250.isFinite() || width3250 <= 0f -> "invalid_width"
                width3250 < minWidthPx3250 -> "partial_too_short"
                width3250 > maxWidthPx3250 -> "outlier_too_wide"
                hasEdgeMap3250 && edgeCoverage3250 < 0.12f -> "weak_edge_support"
                !endpointHasNeighbor3250(xs3250, xMin3250) || !endpointHasNeighbor3250(xs3250, xMax3250) -> "endpoint_isolated"
                else -> "rejected"
            }
            scans3250 += WidthScanline3250(y3250, xMin3250, xMax3250, width3250, near3250.size, edgeCoverage3250, accepted3250, reason3250)
        }
        val accepted3250 = scans3250.filter { it.accepted3250 && it.width3250.isFinite() }
        if (accepted3250.isEmpty()) {
            return WidthDiagnosis3250(
                observedWidthMedianPx3250 = Float.NaN,
                observedWidthP75Px3250 = Float.NaN,
                observedWidthP90Px3250 = Float.NaN,
                observedWidthMaxCoherentPx3250 = Float.NaN,
                observedWidthUsedPx3250 = Float.NaN,
                pxmmFromObservedWidth3250 = Float.NaN,
                widthRatioUsed3250 = Float.NaN,
                widthDiagnosis3250 = "no_coherent_width",
                recommendedAction3250 = "inspect_inner_scanline_width_seed_too_small",
                maxScanline3250 = null
            )
        }
        val widths3250 = accepted3250.map { it.width3250 }
        val maxScan3250 = accepted3250.maxByOrNull { it.width3250 }
        val maxWidth3250 = maxScan3250?.width3250 ?: Float.NaN
        val pxmmFromObservedWidth3250 = if (maxWidth3250.isFinite()) maxWidth3250 / hboxFilMm3250 else Float.NaN
        val filWidthInitialPx3250 = if (pxmmInner3250.isFinite()) pxmmInner3250 * hboxFilMm3250 else Float.NaN
        val widthRatio3250 = if (filWidthInitialPx3250.isFinite() && maxWidth3250.isFinite() && maxWidth3250 > 0f) {
            filWidthInitialPx3250 / maxWidth3250
        } else {
            Float.NaN
        }
        val diagnosis3250 = when {
            !widthRatio3250.isFinite() -> "no_width_ratio"
            widthRatio3250 < 0.94f -> "fil_too_small_vs_hole"
            widthRatio3250 > 1.06f -> "fil_too_large_vs_hole"
            else -> "fil_width_close_to_hole"
        }
        val recommended3250 = if (diagnosis3250 == "fil_too_small_vs_hole") {
            "inspect_inner_scanline_width_seed_too_small"
        } else {
            "none"
        }
        return WidthDiagnosis3250(
            observedWidthMedianPx3250 = median3250(widths3250),
            observedWidthP75Px3250 = percentile3250(widths3250, 0.75f),
            observedWidthP90Px3250 = percentile3250(widths3250, 0.90f),
            observedWidthMaxCoherentPx3250 = maxWidth3250,
            observedWidthUsedPx3250 = maxWidth3250,
            pxmmFromObservedWidth3250 = pxmmFromObservedWidth3250,
            widthRatioUsed3250 = widthRatio3250,
            widthDiagnosis3250 = diagnosis3250,
            recommendedAction3250 = recommended3250,
            maxScanline3250 = maxScan3250
        )
    }

    private fun robustEndpoint3250(xs3250: List<Float>, low3250: Boolean): Float {
        if (xs3250.isEmpty()) return Float.NaN
        if (xs3250.size < 12) return if (low3250) xs3250.first() else xs3250.last()
        val q3250 = if (low3250) 0.04f else 0.96f
        return percentile3250(xs3250, q3250)
    }

    private fun endpointHasNeighbor3250(xs3250: List<Float>, endpoint3250: Float): Boolean {
        if (!endpoint3250.isFinite()) return false
        if (xs3250.size < 8) return true
        return xs3250.count { abs(it - endpoint3250) <= 7f } >= 2
    }

    private fun edgeSupportStats3250(
        points3250: List<PointF>,
        edgeU83250: ByteArray?,
        w3250: Int,
        h3250: Int,
        radiusPx3250: Int,
        maxSamples3250: Int
    ): EdgeSupportStats3250 {
        if (edgeU83250 == null || edgeU83250.size < w3250 * h3250 || points3250.isEmpty()) {
            return EdgeSupportStats3250(emptyList(), Float.NaN, Float.NaN, 0f)
        }
        val samples3250 = downsample3250(points3250, maxSamples3250).map { p3250 ->
            val dist3250 = nearestEdgeDist3250(p3250, edgeU83250, w3250, h3250, radiusPx3250)
            EdgeSupportSample3250(p3250, dist3250.isFinite() && dist3250 <= radiusPx3250.toFloat(), dist3250)
        }
        val dists3250 = samples3250.map { if (it.supported3250) it.dist3250 else 999f }
        val coverage3250 = samples3250.count { it.supported3250 }.toFloat() / samples3250.size.coerceAtLeast(1).toFloat()
        return EdgeSupportStats3250(samples3250, median3250(dists3250), percentile3250(dists3250, 0.90f), coverage3250)
    }

    private fun nearestEdgeDist3250(
        p3250: PointF,
        edgeU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        radiusPx3250: Int
    ): Float {
        val cx3250 = p3250.x.roundToInt()
        val cy3250 = p3250.y.roundToInt()
        var best3250 = Float.POSITIVE_INFINITY
        val x03250 = max(0, cx3250 - radiusPx3250)
        val x13250 = min(w3250 - 1, cx3250 + radiusPx3250)
        val y03250 = max(0, cy3250 - radiusPx3250)
        val y13250 = min(h3250 - 1, cy3250 + radiusPx3250)
        for (y3250 in y03250..y13250) {
            val row3250 = y3250 * w3250
            for (x3250 in x03250..x13250) {
                if ((edgeU83250[row3250 + x3250].toInt() and 0xFF) == 0) continue
                best3250 = min(best3250, hypot(p3250.x - x3250.toFloat(), p3250.y - y3250.toFloat()))
            }
        }
        return if (best3250.isFinite()) best3250 else 999f
    }

    private fun median3250(values3250: List<Float>): Float {
        val sorted3250 = values3250.filter { it.isFinite() }.sorted()
        if (sorted3250.isEmpty()) return 999f
        return sorted3250[sorted3250.size / 2]
    }

    private fun percentile3250(values3250: List<Float>, q3250: Float): Float {
        val sorted3250 = values3250.filter { it.isFinite() }.sorted()
        if (sorted3250.isEmpty()) return 999f
        val idx3250 = ((sorted3250.size - 1) * q3250.coerceIn(0f, 1f)).roundToInt().coerceIn(0, sorted3250.lastIndex)
        return sorted3250[idx3250]
    }

    private fun fmt13250(v3250: Float): String = if (v3250.isFinite()) String.format(Locale.US, "%.1f", v3250) else "NaN"
    private fun fmt33250(v3250: Float): String = if (v3250.isFinite()) String.format(Locale.US, "%.3f", v3250) else "NaN"
    private fun fmtPoint3250(p3250: PointF?): String =
        if (p3250 != null && p3250.x.isFinite() && p3250.y.isFinite()) "(${fmt13250(p3250.x)},${fmt13250(p3250.y)})" else "(NaN,NaN)"
}
