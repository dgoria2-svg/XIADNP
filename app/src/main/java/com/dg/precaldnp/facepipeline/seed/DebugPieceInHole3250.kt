package com.dg.precaldnp.facepipeline.seed
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Fix rígido monocular del FIL contra el multihit radial clasificado.
 *
 * Contrato 3250:
 * - la escala/pxmm llega provisionalmente resuelta por ojo y queda bloqueada;
 * - la rotación se busca uniformemente en 360 grados; no se recompone escala;
 * - FIRST y SECOND indexados compiten juntos para resolver Y + rotación;
 * - los residuos Y, medidos en las mismas X del FIL seed, entregan dy + rotación;
 * - los saltos de Y se eliminan por consenso robusto;
 * - se aplica una única transformación rígida alrededor de la línea HBOX seed;
 * - el FIRST completo vuelve a validar el FIL ya colocado sobre sus mismos rayos;
 * - el fix sólo es válido si FIRST cae dentro de un corredor interior que no
 *   supera ni 3% de escala ni 0.50 mm físicos;
 * - dy y rotación son grados de libertad sin prior, penalización ni techo;
 * - el 8% limita sólo evidencia discordante, nunca magnitud de pose;
 * - como máximo 8% de rayos pueden quedar sin resolver o fuera del corredor;
 * - ONNX sólo audita paredes/margen y nunca coloca ni transforma otro FIL;
 * - los dumps de entrada y salida se guardan en imágenes separadas.
 */
@Suppress("SameParameterValue")
object DebugPieceInHole3250 {
    private const val TAG = "DebugPieceInHole3250"

    private const val MIN_FIL_POINTS_3250 = 8
    private const val MIN_DIRECT_ANCHORS_3250 = 8
    private const val MIN_DIRECT_COVERAGE_3250 = 0.06f
    private const val MIN_FIRST_INLIERS_3250 = 4
    private const val MIN_X_SUPPORT_FRAC_3250 = 0.20f
    private const val MIN_FIT_INLIER_FRAC_3250 = 0.92f
    private const val MAX_FIL_TOLERANCE_MM_3250 = 0.50f
    private const val X_GATE_MM_3250 = MAX_FIL_TOLERANCE_MM_3250
    private const val MIN_FRAGMENT_ARC_MM_3250 = 1.50f
    private const val PLACED_FIL_INNER_SCALE_3250 = 0.97f
    private const val MIN_PLACED_FIRST_RAYS_3250 = 8
    private const val MIN_PLACED_EVALUATED_FRAC_3250 = 0.92f
    private const val MIN_PLACED_SUPPORT_FRAC_3250 = 0.92f
    private const val MIN_PLACED_ANGULAR_SPAN_DEG_3250 = 12.0f
    private const val RAY_INTERSECTION_EPS_3250 = 1.0e-4f
    private const val CORRIDOR_NUMERIC_EPS_PX_3250 = 1.0e-4f

    private enum class HitRank3250 {
        FIRST,
        SECOND
    }

    data class FilOnnxGuide3250(
        val valid3250: Boolean,
        val filPtsLocal3250: List<PointF>,
        val observedWalls3250: String,
        val marginPx3250: Float,
        val reason3250: String
    )

    private data class FilSeedPivot3250(
        val x3250: Float,
        val y3250: Float,
        val widthPx3250: Float,
        val source3250: String
    )

    private data class ObservedSegment3250(
        val rank3250: HitRank3250,
        val a3250: PointF,
        val b3250: PointF,
        val tangentX3250: Float,
        val tangentY3250: Float,
        val minX3250: Float,
        val maxX3250: Float,
        val sourcePolyIndex3250: Int,
        val fragmentIndex3250: Int,
        val sourceSegIndex3250: Int
    )

    private data class DirectAnchor3250(
        val filIndex3250: Int,
        val rank3250: HitRank3250,
        val filBase3250: PointF,
        val observed3250: PointF,
        val dyPx3250: Float,
        val xErrorPx3250: Float,
        val observedTangentX3250: Float,
        val observedTangentY3250: Float,
        val sourcePolyIndex3250: Int,
        val fragmentIndex3250: Int,
        val sourceSegIndex3250: Int,
        val sector3250: String
    )

    private data class RigidFit3250(
        val valid3250: Boolean,
        val dyPx3250: Float,
        val rotRad3250: Float,
        val rotDeg3250: Float,
        val inlierFilIndices3250: Set<Int>,
        val residualByFilIndex3250: Map<Int, Float>,
        val medianAbsResidualPx3250: Float,
        val p90AbsResidualPx3250: Float,
        val xSupportFrac3250: Float,
        val residualGatePx3250: Float,
        val reason3250: String
    )

    private data class PoseAwareFitSolution3250(
        val anchors3250: List<DirectAnchor3250>,
        val fit3250: RigidFit3250
    )

    private data class FirstRaySample3250(
        val rayIndex3250: Int,
        val firstPoint3250: PointF,
        val sourcePolyIndex3250: Int,
        val firstRadiusPx3250: Float
    )

    data class PlacedFilRayCheck3250(
        val rayIndex3250: Int,
        val firstPoint3250: PointF,
        val sourcePolyIndex3250: Int,
        val firstRadiusPx3250: Float,
        val fil097RadiusPx3250: Float,
        val fil100RadiusPx3250: Float,
        val insideCorridor3250: Boolean,
        val reason3250: String,
        val corridorWidthMm3250: Float = Float.NaN
    )

    data class PlacedFilValidation3250(
        val valid3250: Boolean = false,
        val raysAvailable3250: Int = 0,
        val raysEvaluated3250: Int = 0,
        val raysInsideCorridor3250: Int = 0,
        val evaluatedFraction3250: Float = 0f,
        val supportFraction3250: Float = 0f,
        val angularSupportDeg3250: Float = 0f,
        val sourcePolysEvaluated3250: Int = 0,
        val sourcePolysInside3250: Int = 0,
        val candidatePtsLocal3250: List<PointF> = emptyList(),
        val checks3250: List<PlacedFilRayCheck3250> = emptyList(),
        val failedRayIndices3250: List<Int> = emptyList(),
        val innerScale3250: Float = 1f,
        val maxCorridorMm3250: Float = Float.NaN,
        val reason3250: String = "placed_fil_validation_not_run"
    )

    data class CorrespondencePair3250(val greenPoint3250: PointF, val filPoint3250: PointF, val dist3250: Float, val signedResidual3250: Float, val pupilPoint3250: PointF?, val dirIn3250: PointF?, val gapSignedPx3250: Float, val gapSignedMm3250: Float, val perpErrorPx3250: Float, val usedForFit3250: Boolean, val reason3250: String, val debugTag3250: String, val sector3250: String = "unknown", val distToEye3250: Float = Float.NaN, val distToIris3250: Float = Float.NaN, val distToPupilCenter3250: Float = Float.NaN, val distToPupilLine3250: Float = Float.NaN, val eyeMaskOverlap3250: Float = 0f, val eyelidBandOverlap3250: Float = 0f, val tangentAgreementWithFil3250: Float = 0f, val sideOfFil3250: String = "unknown", val parallelSiblingDistance3250: Float = Float.NaN, val innerEdgeLikelihood3250: Float = 0f, val outerEdgePenalty3250: Float = 0f, val anatomyPenalty3250: Float = 0f)

    data class CorrespondencePose3250(val dx3250: Float, val dy3250: Float, val rotDeg3250: Float, val scale3250: Float, val coverage3250: Float, val medianDist3250: Float, val p90Dist3250: Float, val score3250: Float)

    data class CorrespondenceSeedVector3250(val pairs3250: Int = 0, val used3250: Int = 0, val outliers3250: Int = 0, val seedDx3250: Float = 0f, val seedDy3250: Float = 0f, val medianGapSignedPx3250: Float = Float.NaN, val medianCorrectionX3250: Float = Float.NaN, val medianCorrectionY3250: Float = Float.NaN, val p90CorrectionAbs3250: Float = Float.NaN, val beforeSignedMedian3250: Float = Float.NaN, val afterSeedSignedMedian3250: Float = Float.NaN, val afterMicroSignedMedian3250: Float = Float.NaN, val beforeCoverage3250: Float = Float.NaN, val afterSeedCoverage3250: Float = Float.NaN, val afterMicroCoverage3250: Float = Float.NaN, val beforeMedianDist3250: Float = Float.NaN, val afterSeedMedianDist3250: Float = Float.NaN, val afterMicroMedianDist3250: Float = Float.NaN, val beforeP90Dist3250: Float = Float.NaN, val afterSeedP90Dist3250: Float = Float.NaN, val afterMicroP90Dist3250: Float = Float.NaN, val searchDxAbs3250: Float = 0f, val searchDyAbs3250: Float = 0f, val searchRotAbs3250: Float = 0f, val microDx3250: Float = 0f, val microDy3250: Float = 0f, val microRotDeg3250: Float = 0f)

    data class CorrPhysicalScore3250(val enabled3250: Boolean = false, val oldScore3250: Float = 0f, val innerEdgePreferenceScore3250: Float = 0f, val tangentAgreementScore3250: Float = 0f, val nasalTemporalBottomSupport3250: Float = 0f, val outerEdgePenalty3250: Float = 0f, val eyeMaskPenalty3250: Float = 0f, val eyelidBandPenalty3250: Float = 0f, val topDominancePenalty3250: Float = 0f, val poseCoherencePenalty3250: Float = 0f, val scalePenalty3250: Float = 0f, val physicalAdjustedScore3250: Float = 0f, val accepted3250: Boolean = false, val reason3250: String = "physical_score_disabled")

    data class CorrespondenceResult3250(val valid3250: Boolean, val ptsLocal3250: List<PointF>, val pairs3250: List<CorrespondencePair3250>, val greenPts3250: Int, val filBasePts3250: Int, val dx3250: Float, val dy3250: Float, val rotDeg3250: Float, val scale3250: Float, val coverage3250: Float, val medianDist3250: Float, val p90Dist3250: Float, val signedMeanResidual3250: Float, val signedMedianResidual3250: Float, val insideRatio3250: Float, val outsideRatio3250: Float, val overshootRatio3250: Float, val overshootPenalty3250: Float, val outlierFrac3250: Float, val score3250: Float, val reason3250: String, val scaleLocked3250: Boolean, val usedForScale3250: Boolean, val coverageOnly3250: CorrespondencePose3250, val seedVector3250: CorrespondenceSeedVector3250 = CorrespondenceSeedVector3250(), val physicalScore3250: CorrPhysicalScore3250 = CorrPhysicalScore3250(), val placedFilValidation3250: PlacedFilValidation3250 = PlacedFilValidation3250())

    fun computeFirstHitRadialFitAudit3250(
        side3250: String,
        principalInnerStructure3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filBaseLocal3250: List<PointF>,
        pupilLocal3250: PointF,
        pxmmForGap3250: Float,
        roiW3250: Int,
        roiH3250: Int,
        targetAnchorX3250: Float? = null,
        targetAnchorY3250: Float? = null,
        xAuthorityHint3250: String? = null,
        scannerXIsFallback3250: Boolean = false,
        secondaryInnerStructure3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        firstIndexedFragments3250: List<IrisRadialHole3250.RadialIndexedFragment3250> = emptyList(),
        secondIndexedFragments3250: List<IrisRadialHole3250.RadialIndexedFragment3250> = emptyList(),
        filOnnxGuide3250: FilOnnxGuide3250? = null
    ): CorrespondenceResult3250 {
        val pxmm3250 = pxmmForGap3250.takeIf {
            it.isFinite() && it > 0.1f
        }
        val xAuthority3250 = when {
            scannerXIsFallback3250 -> "RADIAL_HOLE_WIDTH_FALLBACK_NOT_OFFICIAL"
            !xAuthorityHint3250.isNullOrBlank() -> xAuthorityHint3250
            else -> "FIL_BASE_RADIAL_HOLE_WIDTH_PER_EYE"
        }

        if (
            pxmm3250 == null ||
            filBaseLocal3250.size < MIN_FIL_POINTS_3250 ||
            !pupilLocal3250.x.isFinite() ||
            !pupilLocal3250.y.isFinite()
        ) {
            val reason3250 = when {
                pxmm3250 == null -> "rigid_fix_no_per_eye_scale"
                filBaseLocal3250.size < MIN_FIL_POINTS_3250 -> "rigid_fix_no_fil"
                else -> "rigid_fix_no_pupil"
            }
            return emptyResult3250(filBaseLocal3250, 0, reason3250)
        }

        val derivedPivot3250 =
            findFilSeedHboxPivot3250(filBaseLocal3250)
                ?: return emptyResult3250(
                    filBase3250 = filBaseLocal3250,
                    observedCount3250 = 0,
                    reason3250 = "rigid_fix_no_seed_hbox_pivot"
                )

        val pivotX3250 =
            targetAnchorX3250
                ?.takeIf { it.isFinite() }
                ?: derivedPivot3250.x3250

        val pivotY3250 =
            targetAnchorY3250
                ?.takeIf { it.isFinite() }
                ?: derivedPivot3250.y3250

        val pivotSource3250 =
            if (
                targetAnchorX3250?.isFinite() == true &&
                targetAnchorY3250?.isFinite() == true
            ) {
                "ROW_PROBE_EXPLICIT"
            } else {
                derivedPivot3250.source3250
            }

        val indexedFirstAvailable3250 =
            firstIndexedFragments3250.any {
                it.accepted3250 &&
                        it.pointsLocal3250.size >= 3
            }

        val firstSegments3250 =
            if (indexedFirstAvailable3250) {
                buildObservedSegmentsFromIndexed3250(
                    fragments3250 = firstIndexedFragments3250,
                    rank3250 = HitRank3250.FIRST,
                    pxmm3250 = pxmm3250,
                    roiW3250 = roiW3250,
                    roiH3250 = roiH3250
                )
            } else {
                buildObservedSegments3250(
                    polys3250 = principalInnerStructure3250,
                    rank3250 = HitRank3250.FIRST,
                    pxmm3250 = pxmm3250,
                    roiW3250 = roiW3250,
                    roiH3250 = roiH3250
                )
            }

        val indexedSecondAvailable3250 =
            secondIndexedFragments3250.any {
                it.accepted3250 &&
                        it.pointsLocal3250.size >= 3
            }

        val secondSegments3250 =
            if (indexedSecondAvailable3250) {
                buildObservedSegmentsFromIndexed3250(
                    fragments3250 = secondIndexedFragments3250,
                    rank3250 = HitRank3250.SECOND,
                    pxmm3250 = pxmm3250,
                    roiW3250 = roiW3250,
                    roiH3250 = roiH3250
                )
            } else {
                buildObservedSegments3250(
                    polys3250 = secondaryInnerStructure3250,
                    rank3250 = HitRank3250.SECOND,
                    pxmm3250 = pxmm3250,
                    roiW3250 = roiW3250,
                    roiH3250 = roiH3250
                )
            }

        if (firstSegments3250.isEmpty()) {
            return emptyResult3250(
                filBase3250 = filBaseLocal3250,
                observedCount3250 = secondSegments3250.size,
                reason3250 = "rigid_fix_no_first_evidence"
            )
        }



        val xGatePx3250 = max(2f, X_GATE_MM_3250 * pxmm3250)
        val poseAwareSolution3250 =
            estimatePoseAwareRigidFit3250(
                filBase3250 = filBaseLocal3250,
                firstSegments3250 = firstSegments3250,
                secondSegments3250 = secondSegments3250,
                xGatePx3250 = xGatePx3250,
                pivotX3250 = pivotX3250,
                pivotY3250 = pivotY3250,
                pxmm3250 = pxmm3250
            )
        val anchors3250 = poseAwareSolution3250.anchors3250
        val fit3250 = poseAwareSolution3250.fit3250

        val adjustedCandidate3250 =
            if (fit3250.valid3250) {
                applyRigidPose3250(
                    points3250 = filBaseLocal3250,
                    pivotX3250 = pivotX3250,
                    pivotY3250 = pivotY3250,
                    dyPx3250 = fit3250.dyPx3250,
                    rotRad3250 = fit3250.rotRad3250
                )
            } else {
                filBaseLocal3250
            }

        val rigidInvariantOk3250 =
            fit3250.valid3250 &&
                    rigidInvariantOk3250(
                        before3250 = filBaseLocal3250,
                        after3250 = adjustedCandidate3250
                    )

        val insideRoiOk3250 =
            adjustedCandidate3250.all {
                it.x.isFinite() &&
                        it.y.isFinite() &&
                        it.x >= -2f &&
                        it.y >= -2f &&
                        it.x <= roiW3250 + 2f &&
                        it.y <= roiH3250 + 2f
            }

        val onnxGeometrySame3250 =
            onnxGuideUsesSameFil3250(
                guide3250 = filOnnxGuide3250,
                filBase3250 = filBaseLocal3250
            )

        /*
         * Juez físico posterior.
         *
         * La evidencia usada para estimar dy + rotación no se valida mediante
         * sus propios residuos. Una vez colocado rígidamente el FIL, cada rayo
         * FIRST indexado vuelve a intersectar FIL 0.97 y FIL 1.00. El impacto
         * FIRST debe quedar entre ambas intersecciones sobre ese mismo rayo.
         */
        val placedFilValidation3250 =
            if (
                fit3250.valid3250 &&
                rigidInvariantOk3250 &&
                insideRoiOk3250
            ) {
                validatePlacedFilAgainstFirst3250(
                    placedFil1003250 = adjustedCandidate3250,
                    pupilLocal3250 = pupilLocal3250,
                    pxmm3250 = pxmm3250,
                    firstIndexedFragments3250 =
                        firstIndexedFragments3250
                )
            } else {
                PlacedFilValidation3250(
                    valid3250 = false,
                    reason3250 =
                        "placed_fil_validation_not_run_invalid_rigid_candidate"
                )
            }

        val valid3250 =
            fit3250.valid3250 &&
                    rigidInvariantOk3250 &&
                    insideRoiOk3250 &&
                    placedFilValidation3250.valid3250

        val adjustedFil3250 =
            if (valid3250) adjustedCandidate3250 else filBaseLocal3250

        val pairs3250 =
            anchorsToPairs3250(
                anchors3250 = anchors3250,
                adjustedFil3250 = adjustedCandidate3250,
                pupil3250 = pupilLocal3250,
                pxmm3250 = pxmm3250,
                inlierFilIndices3250 = fit3250.inlierFilIndices3250
            )

        val inlierAnchors3250 =
            anchors3250.filter {
                it.filIndex3250 in fit3250.inlierFilIndices3250
            }

        val coverage3250 =
            inlierAnchors3250.size.toFloat() /
                    filBaseLocal3250.size.toFloat()

        val firstUsed3250 =
            inlierAnchors3250.count {
                it.rank3250 == HitRank3250.FIRST
            }

        val secondUsed3250 =
            inlierAnchors3250.size - firstUsed3250

        val signedResiduals3250 =
            inlierAnchors3250.mapNotNull {
                fit3250.residualByFilIndex3250[it.filIndex3250]
            }

        val signedMeanResidual3250 =
            mean3250(signedResiduals3250)
                .takeIf { it.isFinite() }
                ?: 0f

        val signedMedianResidual3250 =
            median3250(signedResiduals3250)

        val insideRatio3250 =
            ratio3250(signedResiduals3250) { it >= 0f }

        val outsideRatio3250 =
            ratio3250(signedResiduals3250) { it < 0f }

        val allFiniteResiduals3250 =
            fit3250.residualByFilIndex3250.values
                .filter { it.isFinite() }

        val overshootRatio3250 =
            ratio3250(allFiniteResiduals3250) {
                abs(it) > fit3250.residualGatePx3250
            }

        val residualScore3250 =
            if (
                fit3250.p90AbsResidualPx3250.isFinite() &&
                fit3250.residualGatePx3250 > 0f
            ) {
                1f -
                        (
                                fit3250.p90AbsResidualPx3250 /
                                        fit3250.residualGatePx3250
                                ).coerceIn(0f, 1f)
            } else {
                0f
            }

        val score3250 =
            (
                    coverage3250 * 0.40f +
                            fit3250.xSupportFrac3250.coerceIn(0f, 1f) * 0.40f +
                            residualScore3250 * 0.20f
                    ).coerceIn(0f, 1f)

        val reason3250 =
            when {
                !fit3250.valid3250 ->
                    fit3250.reason3250
                !rigidInvariantOk3250 ->
                    "rigid_fix_invariant_failed"
                !insideRoiOk3250 ->
                    "rigid_fix_outside_roi"
                !placedFilValidation3250.valid3250 ->
                    placedFilValidation3250.reason3250
                else ->
                    "rigid_fix_dy_rotation_placed_fil_ok"
            }

        val onnxAudit3250 =
            when {
                filOnnxGuide3250 == null -> "unavailable"
                !filOnnxGuide3250.valid3250 ->
                    "invalid:${filOnnxGuide3250.reason3250}"
                !onnxGeometrySame3250 -> "same_seed=false"
                else ->
                    "same_seed=true,walls=${filOnnxGuide3250.observedWalls3250}," +
                            "margin=${fmt13250(filOnnxGuide3250.marginPx3250)}"
            }

        Log.d(
            TAG,
            "DEBUG_PIECE_RIGID_FIX3250[$side3250] " +
                    "contract=PXMM_LOCKED_DY_ROTATION_PER_EYE " +
                    "xAuthority=$xAuthority3250 " +
                    "pivotSource=$pivotSource3250 " +
                    "pivotX=${fmt13250(pivotX3250)} " +
                    "pivotY=${fmt13250(pivotY3250)} " +
                    "pxmmProvisional=${fmt33250(pxmm3250)} " +
                    "multihitAuthority=FIRST_${if (indexedFirstAvailable3250) "INDEXED" else "POLY_FALLBACK"}" +
                    "+SECOND_${if (indexedSecondAvailable3250) "INDEXED" else "POLY_FALLBACK"} " +
                    "firstSegments=${firstSegments3250.size} " +
                    "secondSegments=${secondSegments3250.size} " +
                    "anchors=${anchors3250.size} " +
                    "inliers=${inlierAnchors3250.size} " +
                    "firstUsed=$firstUsed3250 secondUsed=$secondUsed3250 " +
                    "coverage=${fmt33250(coverage3250)} " +
                    "xSupport=${fmt33250(fit3250.xSupportFrac3250)} " +
                    "dyPx=${fmt13250(fit3250.dyPx3250)} " +
                    "rotDeg=${fmt33250(fit3250.rotDeg3250)} " +
                    "medianAbsResidual=${fmt13250(fit3250.medianAbsResidualPx3250)} " +
                    "p90AbsResidual=${fmt13250(fit3250.p90AbsResidualPx3250)} " +
                    "residualGate=${fmt13250(fit3250.residualGatePx3250)} " +
                    "rigidInvariant=$rigidInvariantOk3250 " +
                    "placedRays=${placedFilValidation3250.raysInsideCorridor3250}/" +
                    "${placedFilValidation3250.raysEvaluated3250}/" +
                    "${placedFilValidation3250.raysAvailable3250} " +
                    "placedEvaluatedFrac=" +
                    "${fmt33250(placedFilValidation3250.evaluatedFraction3250)} " +
                    "placedSupport=" +
                    "${fmt33250(placedFilValidation3250.supportFraction3250)} " +
                    "placedAngularDeg=" +
                    "${fmt13250(placedFilValidation3250.angularSupportDeg3250)} " +
                    "placedInnerScale=" +
                    "${fmt33250(placedFilValidation3250.innerScale3250)} " +
                    "placedMaxCorridorMm=" +
                    "${fmt33250(placedFilValidation3250.maxCorridorMm3250)} " +
                    "placedSources=${placedFilValidation3250.sourcePolysInside3250}/" +
                    "${placedFilValidation3250.sourcePolysEvaluated3250} " +
                    "placedReason=${placedFilValidation3250.reason3250} " +
                    "onnxAudit=$onnxAudit3250 " +
                    "dxParameter=0.0 scale=1.0 pxmmRecomputed=false " +
                    "valid=$valid3250 reason=$reason3250"
        )

        return CorrespondenceResult3250(
            valid3250 = valid3250,
            ptsLocal3250 = adjustedFil3250,
            pairs3250 = pairs3250,
            greenPts3250 =
                firstSegments3250.size +
                        secondSegments3250.size,
            filBasePts3250 = filBaseLocal3250.size,
            dx3250 = 0f,
            dy3250 = if (valid3250) fit3250.dyPx3250 else 0f,
            rotDeg3250 = if (valid3250) fit3250.rotDeg3250 else 0f,
            scale3250 = 1f,
            coverage3250 = coverage3250,
            medianDist3250 = fit3250.medianAbsResidualPx3250,
            p90Dist3250 = fit3250.p90AbsResidualPx3250,
            signedMeanResidual3250 = signedMeanResidual3250,
            signedMedianResidual3250 = signedMedianResidual3250,
            insideRatio3250 = insideRatio3250,
            outsideRatio3250 = outsideRatio3250,
            overshootRatio3250 = overshootRatio3250,
            overshootPenalty3250 = overshootRatio3250,
            outlierFrac3250 =
                if (anchors3250.isEmpty()) {
                    1f
                } else {
                    1f -
                            inlierAnchors3250.size.toFloat() /
                            anchors3250.size.toFloat()
                },
            score3250 = score3250,
            reason3250 = reason3250,
            scaleLocked3250 = true,
            usedForScale3250 = false,
            coverageOnly3250 =
                CorrespondencePose3250(
                    dx3250 = 0f,
                    dy3250 = if (valid3250) fit3250.dyPx3250 else 0f,
                    rotDeg3250 = if (valid3250) fit3250.rotDeg3250 else 0f,
                    scale3250 = 1f,
                    coverage3250 = coverage3250,
                    medianDist3250 = fit3250.medianAbsResidualPx3250,
                    p90Dist3250 = fit3250.p90AbsResidualPx3250,
                    score3250 = score3250
                ),
            seedVector3250 =
                CorrespondenceSeedVector3250(
                    pairs3250 = anchors3250.size,
                    used3250 = inlierAnchors3250.size,
                    outliers3250 =
                        anchors3250.size -
                                inlierAnchors3250.size,
                    seedDx3250 = 0f,
                    seedDy3250 =
                        if (valid3250) fit3250.dyPx3250 else 0f,
                    medianGapSignedPx3250 =
                        median3250(
                            inlierAnchors3250.map {
                                it.dyPx3250
                            }
                        ),
                    medianCorrectionX3250 = 0f,
                    medianCorrectionY3250 =
                        if (valid3250) fit3250.dyPx3250 else 0f,
                    p90CorrectionAbs3250 =
                        percentile3250(
                            inlierAnchors3250.map {
                                abs(it.dyPx3250)
                            },
                            0.90f
                        ),
                    beforeSignedMedian3250 =
                        median3250(
                            inlierAnchors3250.map {
                                it.dyPx3250
                            }
                        ),
                    afterSeedSignedMedian3250 =
                        signedMedianResidual3250,
                    afterMicroSignedMedian3250 =
                        signedMedianResidual3250,
                    beforeCoverage3250 =
                        anchors3250.size.toFloat() /
                                filBaseLocal3250.size.toFloat(),
                    afterSeedCoverage3250 = coverage3250,
                    afterMicroCoverage3250 = coverage3250,
                    beforeMedianDist3250 =
                        median3250(
                            inlierAnchors3250.map {
                                abs(it.dyPx3250)
                            }
                        ),
                    afterSeedMedianDist3250 =
                        fit3250.medianAbsResidualPx3250,
                    afterMicroMedianDist3250 =
                        fit3250.medianAbsResidualPx3250,
                    beforeP90Dist3250 =
                        percentile3250(
                            inlierAnchors3250.map {
                                abs(it.dyPx3250)
                            },
                            0.90f
                        ),
                    afterSeedP90Dist3250 =
                        fit3250.p90AbsResidualPx3250,
                    afterMicroP90Dist3250 =
                        fit3250.p90AbsResidualPx3250,
                    searchDxAbs3250 = 0f,
                    searchDyAbs3250 = abs(fit3250.dyPx3250),
                    searchRotAbs3250 = abs(fit3250.rotDeg3250),
                    microDx3250 = 0f,
                    microDy3250 = 0f,
                    microRotDeg3250 = 0f
                ),
            placedFilValidation3250 = placedFilValidation3250
        )
    }

    fun dump3250(ctx3250: Context, side3250: String, grayRoiU83250: ByteArray, edgeBinaryU83250: ByteArray? = null, roiW3250: Int, roiH3250: Int, principalInnerStructure3250: List<EdgeMapPolylineDebug3250.Polyline3250>, filPtsLocal3250: List<PointF>, filPtsLocalFull3250: List<PointF> = emptyList(), filPtsMm3250: List<PointF> = emptyList(), hboxFilMm3250: Float, vboxFilMm3250: Float, pxmmInner3250: Float, scaleLocked3250: Boolean = false, correspondence3250: CorrespondenceResult3250, name3250: String, secondaryInnerStructure3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList()): String? {
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < roiW3250 * roiH3250) {
            Log.w(TAG, "DEBUG_PIECE_DUMP3250[$side3250] invalid_gray_roi")
            return null
        }

        val stem3250 = name3250.substringBeforeLast('.', name3250)
        val inputName3250 = "${stem3250}_INPUT.png"
        val outputName3250 = "${stem3250}_OUTPUT.png"
        val inputBitmap3250 = renderInput3250(gray3250 = grayRoiU83250, w3250 = roiW3250, h3250 = roiH3250, firstEvidence3250 = principalInnerStructure3250, secondEvidence3250 = secondaryInnerStructure3250, filSeed3250 = filPtsLocal3250, side3250 = side3250, pxmm3250 = pxmmInner3250)
        val outputBitmap3250 = renderOutput3250(gray3250 = grayRoiU83250, w3250 = roiW3250, h3250 = roiH3250, firstEvidence3250 = principalInnerStructure3250, secondEvidence3250 = secondaryInnerStructure3250, filSeed3250 = filPtsLocal3250, filAdjusted3250 = correspondence3250.ptsLocal3250, pairs3250 = correspondence3250.pairs3250, side3250 = side3250, result3250 = correspondence3250)
        val inputUri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(ctx3250, inputBitmap3250, inputName3250)
        val outputUri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(ctx3250, outputBitmap3250, outputName3250)

        Log.d(TAG, "DEBUG_PIECE_DUMPS3250[$side3250] input=$inputUri3250 output=$outputUri3250 " + "edgeBytes=${edgeBinaryU83250?.size ?: 0} fullFilPts=${filPtsLocalFull3250.size} " + "filMmPts=${filPtsMm3250.size} hboxMm=${fmt13250(hboxFilMm3250)} " + "vboxMm=${fmt13250(vboxFilMm3250)} pxmmPerEye=${fmt33250(pxmmInner3250)} " + "scaleLocked=$scaleLocked3250")
        return outputUri3250
    }

    private fun buildObservedSegments3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        rank3250: HitRank3250,
        pxmm3250: Float,
        roiW3250: Int,
        roiH3250: Int
    ): List<ObservedSegment3250> {
        val out3250 = ArrayList<ObservedSegment3250>()
        val minArcPx3250 = max(4f, MIN_FRAGMENT_ARC_MM_3250 * pxmm3250)

        polys3250.forEachIndexed { polyIndex3250, poly3250 ->
            val points3250 = poly3250.pointsLocal.filter {
                it.x.isFinite() && it.y.isFinite() && it.x >= -2f && it.y >= -2f && it.x <= roiW3250 + 2f && it.y <= roiH3250 + 2f
            }
            if (points3250.size < 3 || polylineLength3250(points3250) < minArcPx3250) {
                return@forEachIndexed
            }
            for (segmentIndex3250 in 0 until points3250.lastIndex) {
                val a3250 = points3250[segmentIndex3250]
                val b3250 = points3250[segmentIndex3250 + 1]
                val dx3250 = b3250.x - a3250.x
                val dy3250 = b3250.y - a3250.y
                val length3250 = hypot(dx3250, dy3250)
                if (!length3250.isFinite() || length3250 < 0.5f || abs(dx3250) < 0.15f) {
                    continue
                }
                out3250 +=
                    ObservedSegment3250(
                        rank3250 = rank3250,
                        a3250 = a3250,
                        b3250 = b3250,
                        tangentX3250 = dx3250 / length3250,
                        tangentY3250 = dy3250 / length3250,
                        minX3250 = min(a3250.x, b3250.x),
                        maxX3250 = max(a3250.x, b3250.x),
                        sourcePolyIndex3250 = -1,
                        fragmentIndex3250 = polyIndex3250,
                        sourceSegIndex3250 = segmentIndex3250
                    )
            }
        }
        return out3250
    }

    private fun buildObservedSegmentsFromIndexed3250(
        fragments3250: List<IrisRadialHole3250.RadialIndexedFragment3250>,
        rank3250: HitRank3250,
        pxmm3250: Float,
        roiW3250: Int,
        roiH3250: Int
    ): List<ObservedSegment3250> {
        val out3250 = ArrayList<ObservedSegment3250>()
        val minArcPx3250 =
            max(4f, MIN_FRAGMENT_ARC_MM_3250 * pxmm3250)

        fragments3250.forEachIndexed { fragmentIndex3250, fragment3250 ->
            if (!fragment3250.accepted3250) {
                return@forEachIndexed
            }

            val points3250 =
                fragment3250.pointsLocal3250.filter {
                    it.x.isFinite() &&
                            it.y.isFinite() &&
                            it.x >= -2f &&
                            it.y >= -2f &&
                            it.x <= roiW3250 + 2f &&
                            it.y <= roiH3250 + 2f
                }

            if (
                points3250.size < 3 ||
                polylineLength3250(points3250) < minArcPx3250
            ) {
                return@forEachIndexed
            }

            for (segmentIndex3250 in 0 until points3250.lastIndex) {
                val a3250 = points3250[segmentIndex3250]
                val b3250 = points3250[segmentIndex3250 + 1]
                val dx3250 = b3250.x - a3250.x
                val dy3250 = b3250.y - a3250.y
                val length3250 = hypot(dx3250, dy3250)

                if (
                    !length3250.isFinite() ||
                    length3250 < 0.5f ||
                    abs(dx3250) < 0.15f
                ) {
                    continue
                }

                out3250 +=
                    ObservedSegment3250(
                        rank3250 = rank3250,
                        a3250 = a3250,
                        b3250 = b3250,
                        tangentX3250 = dx3250 / length3250,
                        tangentY3250 = dy3250 / length3250,
                        minX3250 = min(a3250.x, b3250.x),
                        maxX3250 = max(a3250.x, b3250.x),
                        sourcePolyIndex3250 =
                            fragment3250.sourcePolyIndex3250,
                        fragmentIndex3250 = fragmentIndex3250,
                        sourceSegIndex3250 =
                            fragment3250.sourceSegIndices3250
                                .getOrNull(segmentIndex3250)
                                ?: -1
                    )
            }
        }

        return out3250
    }

    private fun estimatePoseAwareRigidFit3250(
        filBase3250: List<PointF>,
        firstSegments3250: List<ObservedSegment3250>,
        secondSegments3250: List<ObservedSegment3250>,
        xGatePx3250: Float,
        pivotX3250: Float,
        pivotY3250: Float,
        pxmm3250: Float
    ): PoseAwareFitSolution3250 {
        data class PoseAnchorCandidate3250(
            val anchor3250: DirectAnchor3250,
            val translationYPx3250: Float
        )

        data class PoseAnchorEvaluation3250(
            val rotDeg3250: Float,
            val anchors3250: List<DirectAnchor3250>,
            val dyPx3250: Float,
            val firstCount3250: Int,
            val xSpanPx3250: Float,
            val p90ResidualPx3250: Float
        )

        val allSegments3250 = firstSegments3250 + secondSegments3250
        if (allSegments3250.isEmpty()) {
            return PoseAwareFitSolution3250(
                anchors3250 = emptyList(),
                fit3250 = invalidRigidFit3250("rigid_fix_no_segments")
            )
        }

        val residualGatePx3250 =
            MAX_FIL_TOLERANCE_MM_3250 * pxmm3250
        if (!residualGatePx3250.isFinite() || residualGatePx3250 <= 0f) {
            return PoseAwareFitSolution3250(
                anchors3250 = emptyList(),
                fit3250 = invalidRigidFit3250("rigid_fix_bad_residual_gate")
            )
        }

        /*
         * Índice espacial sólo por X observada. La expansión usa exactamente
         * el gate físico de 0.50 mm; no depende de dy ni del ángulo seed.
         */
        val segmentsByXBucket3250 =
            HashMap<Int, MutableList<ObservedSegment3250>>()
        allSegments3250.forEach { segment3250 ->
            val firstBucket3250 =
                kotlin.math.floor(
                    (segment3250.minX3250 - xGatePx3250).toDouble()
                ).toInt()
            val lastBucket3250 =
                kotlin.math.ceil(
                    (segment3250.maxX3250 + xGatePx3250).toDouble()
                ).toInt()
            for (bucket3250 in firstBucket3250..lastBucket3250) {
                segmentsByXBucket3250
                    .getOrPut(bucket3250) { ArrayList() }
                    .add(segment3250)
            }
        }

        fun evaluateAngle3250(
            rotDegCandidate3250: Float
        ): PoseAnchorEvaluation3250? {
            val rotRadCandidate3250 =
                Math.toRadians(rotDegCandidate3250.toDouble()).toFloat()
            val cosCandidate3250 = cos(rotRadCandidate3250)
            val sinCandidate3250 = sin(rotRadCandidate3250)
            val candidates3250 = ArrayList<PoseAnchorCandidate3250>()

            filBase3250.forEachIndexed { filIndex3250, filPoint3250 ->
                val localX3250 = filPoint3250.x - pivotX3250
                val localY3250 = filPoint3250.y - pivotY3250
                val rotatedX3250 =
                    pivotX3250 +
                            cosCandidate3250 * localX3250 -
                            sinCandidate3250 * localY3250
                val rotatedYNoTranslation3250 =
                    pivotY3250 +
                            sinCandidate3250 * localX3250 +
                            cosCandidate3250 * localY3250
                val bucket3250 =
                    kotlin.math.floor(rotatedX3250.toDouble()).toInt()
                val bucketSegments3250 =
                    segmentsByXBucket3250[bucket3250] ?: return@forEachIndexed

                bucketSegments3250.forEach { segment3250 ->
                    val xErrorToSpan3250 =
                        when {
                            rotatedX3250 < segment3250.minX3250 ->
                                segment3250.minX3250 - rotatedX3250
                            rotatedX3250 > segment3250.maxX3250 ->
                                rotatedX3250 - segment3250.maxX3250
                            else -> 0f
                        }
                    if (xErrorToSpan3250 > xGatePx3250) {
                        return@forEach
                    }

                    val segmentDx3250 =
                        segment3250.b3250.x - segment3250.a3250.x
                    if (abs(segmentDx3250) <= 1.0e-6f) {
                        return@forEach
                    }
                    val t3250 =
                        ((rotatedX3250 - segment3250.a3250.x) /
                                segmentDx3250).coerceIn(0f, 1f)
                    val observed3250 =
                        PointF(
                            segment3250.a3250.x +
                                    segmentDx3250 * t3250,
                            segment3250.a3250.y +
                                    (segment3250.b3250.y -
                                            segment3250.a3250.y) * t3250
                        )
                    val actualXError3250 =
                        abs(observed3250.x - rotatedX3250)
                    if (actualXError3250 > xGatePx3250) {
                        return@forEach
                    }

                    candidates3250 +=
                        PoseAnchorCandidate3250(
                            anchor3250 =
                                DirectAnchor3250(
                                    filIndex3250 = filIndex3250,
                                    rank3250 = segment3250.rank3250,
                                    filBase3250 = filPoint3250,
                                    observed3250 = observed3250,
                                    dyPx3250 =
                                        observed3250.y - filPoint3250.y,
                                    xErrorPx3250 = actualXError3250,
                                    observedTangentX3250 =
                                        segment3250.tangentX3250,
                                    observedTangentY3250 =
                                        segment3250.tangentY3250,
                                    sourcePolyIndex3250 =
                                        segment3250.sourcePolyIndex3250,
                                    fragmentIndex3250 =
                                        segment3250.fragmentIndex3250,
                                    sourceSegIndex3250 =
                                        segment3250.sourceSegIndex3250,
                                    sector3250 =
                                        if (filPoint3250.y < pivotY3250) {
                                            "top"
                                        } else {
                                            "bottom"
                                        }
                                ),
                            translationYPx3250 =
                                observed3250.y -
                                        rotatedYNoTranslation3250
                        )
                }
            }

            if (candidates3250.isEmpty()) {
                return null
            }

            val sorted3250 =
                candidates3250.sortedBy { it.translationYPx3250 }
            val countsByFilIndex3250 = HashMap<Int, Int>()
            val firstCountsByFilIndex3250 = HashMap<Int, Int>()
            var left3250 = 0
            var bestLeft3250 = 0
            var bestRight3250 = -1
            var bestUnique3250 = 0
            var bestFirstUnique3250 = 0

            sorted3250.indices.forEach { right3250 ->
                val added3250 = sorted3250[right3250]
                val addedIndex3250 = added3250.anchor3250.filIndex3250
                countsByFilIndex3250[addedIndex3250] =
                    (countsByFilIndex3250[addedIndex3250] ?: 0) + 1
                if (added3250.anchor3250.rank3250 == HitRank3250.FIRST) {
                    firstCountsByFilIndex3250[addedIndex3250] =
                        (firstCountsByFilIndex3250[addedIndex3250] ?: 0) + 1
                }

                while (
                    left3250 <= right3250 &&
                    sorted3250[right3250].translationYPx3250 -
                    sorted3250[left3250].translationYPx3250 >
                    residualGatePx3250 * 2f
                ) {
                    val removed3250 = sorted3250[left3250]
                    val removedIndex3250 =
                        removed3250.anchor3250.filIndex3250
                    val remaining3250 =
                        (countsByFilIndex3250[removedIndex3250] ?: 1) - 1
                    if (remaining3250 <= 0) {
                        countsByFilIndex3250.remove(removedIndex3250)
                    } else {
                        countsByFilIndex3250[removedIndex3250] = remaining3250
                    }
                    if (removed3250.anchor3250.rank3250 == HitRank3250.FIRST) {
                        val firstRemaining3250 =
                            (firstCountsByFilIndex3250[removedIndex3250] ?: 1) - 1
                        if (firstRemaining3250 <= 0) {
                            firstCountsByFilIndex3250.remove(removedIndex3250)
                        } else {
                            firstCountsByFilIndex3250[removedIndex3250] =
                                firstRemaining3250
                        }
                    }
                    left3250 += 1
                }

                val unique3250 = countsByFilIndex3250.size
                val firstUnique3250 = firstCountsByFilIndex3250.size
                if (
                    unique3250 > bestUnique3250 ||
                    (
                            unique3250 == bestUnique3250 &&
                                    firstUnique3250 > bestFirstUnique3250
                            )
                ) {
                    bestUnique3250 = unique3250
                    bestFirstUnique3250 = firstUnique3250
                    bestLeft3250 = left3250
                    bestRight3250 = right3250
                }
            }

            if (bestRight3250 < bestLeft3250) {
                return null
            }

            val bestWindow3250 =
                sorted3250.subList(bestLeft3250, bestRight3250 + 1)
            val windowCenter3250 =
                (
                        bestWindow3250.first().translationYPx3250 +
                                bestWindow3250.last().translationYPx3250
                        ) * 0.5f
            val prelimByFilIndex3250 =
                bestWindow3250.groupBy {
                    it.anchor3250.filIndex3250
                }.mapValues { (_, values3250) ->
                    values3250.minWithOrNull(
                        compareBy<PoseAnchorCandidate3250> {
                            abs(it.translationYPx3250 - windowCenter3250)
                        }.thenBy {
                            if (it.anchor3250.rank3250 == HitRank3250.FIRST) 0 else 1
                        }
                    )!!
                }
            val dyCandidate3250 =
                median3250(
                    prelimByFilIndex3250.values.map {
                        it.translationYPx3250
                    }
                )
            if (!dyCandidate3250.isFinite()) {
                return null
            }

            val chosenCandidates3250 =
                candidates3250.groupBy {
                    it.anchor3250.filIndex3250
                }.mapNotNull { (_, values3250) ->
                    values3250.filter {
                        abs(it.translationYPx3250 - dyCandidate3250) <=
                                residualGatePx3250
                    }.minWithOrNull(
                        compareBy<PoseAnchorCandidate3250> {
                            abs(it.translationYPx3250 - dyCandidate3250)
                        }.thenBy {
                            if (it.anchor3250.rank3250 == HitRank3250.FIRST) 0 else 1
                        }
                    )
                }
            if (chosenCandidates3250.isEmpty()) {
                return null
            }

            val exactDy3250 =
                median3250(
                    chosenCandidates3250.map {
                        it.translationYPx3250
                    }
                )
            val exactCandidates3250 =
                chosenCandidates3250.filter {
                    abs(it.translationYPx3250 - exactDy3250) <=
                            residualGatePx3250
                }
            val exactAnchors3250 =
                exactCandidates3250.map { it.anchor3250 }
            val xValues3250 =
                exactAnchors3250.map { it.filBase3250.x }
                    .filter { it.isFinite() }
            val xSpanPx3250 =
                if (xValues3250.size >= 2) {
                    xValues3250.maxOrNull()!! - xValues3250.minOrNull()!!
                } else {
                    0f
                }

            return PoseAnchorEvaluation3250(
                rotDeg3250 = rotDegCandidate3250,
                anchors3250 = exactAnchors3250,
                dyPx3250 = exactDy3250,
                firstCount3250 =
                    exactAnchors3250.count {
                        it.rank3250 == HitRank3250.FIRST
                    },
                xSpanPx3250 = xSpanPx3250,
                p90ResidualPx3250 =
                    percentile3250(
                        exactCandidates3250.map {
                            abs(it.translationYPx3250 - exactDy3250)
                        },
                        0.90f
                    )
            )
        }

        fun betterEvaluation3250(
            candidate3250: PoseAnchorEvaluation3250,
            current3250: PoseAnchorEvaluation3250?
        ): Boolean {
            if (current3250 == null) return true
            if (candidate3250.anchors3250.size != current3250.anchors3250.size) {
                return candidate3250.anchors3250.size > current3250.anchors3250.size
            }
            if (candidate3250.firstCount3250 != current3250.firstCount3250) {
                return candidate3250.firstCount3250 > current3250.firstCount3250
            }
            if (candidate3250.p90ResidualPx3250 != current3250.p90ResidualPx3250) {
                return candidate3250.p90ResidualPx3250 <
                        current3250.p90ResidualPx3250
            }
            return candidate3250.xSpanPx3250 > current3250.xSpanPx3250
        }

        var bestEvaluation3250: PoseAnchorEvaluation3250? = null
        var coarseRotDeg3250 = -180f
        while (coarseRotDeg3250 < 180f) {
            val evaluated3250 = evaluateAngle3250(coarseRotDeg3250)
            if (
                evaluated3250 != null &&
                betterEvaluation3250(evaluated3250, bestEvaluation3250)
            ) {
                bestEvaluation3250 = evaluated3250
            }
            coarseRotDeg3250 += 0.5f
        }

        val coarseBest3250 =
            bestEvaluation3250 ?: return PoseAwareFitSolution3250(
                anchors3250 = emptyList(),
                fit3250 = invalidRigidFit3250(
                    "rigid_fix_no_pose_aware_consensus",
                    residualGatePx3250
                )
            )
        var refineRotDeg3250 = coarseBest3250.rotDeg3250 - 0.5f
        while (refineRotDeg3250 <= coarseBest3250.rotDeg3250 + 0.5f) {
            val evaluated3250 = evaluateAngle3250(refineRotDeg3250)
            if (
                evaluated3250 != null &&
                betterEvaluation3250(evaluated3250, bestEvaluation3250)
            ) {
                bestEvaluation3250 = evaluated3250
            }
            refineRotDeg3250 += 0.05f
        }

        val poseAwareAnchors3250 = bestEvaluation3250!!.anchors3250
        val fit3250 =
            estimateRigidFit3250(
                anchors3250 = poseAwareAnchors3250,
                filBase3250 = filBase3250,
                pivotX3250 = pivotX3250,
                pivotY3250 = pivotY3250,
                pxmm3250 = pxmm3250
            )
        return PoseAwareFitSolution3250(
            anchors3250 = poseAwareAnchors3250,
            fit3250 = fit3250
        )
    }

    private fun estimateRigidFit3250(
        anchors3250: List<DirectAnchor3250>,
        filBase3250: List<PointF>,
        pivotX3250: Float,
        pivotY3250: Float,
        pxmm3250: Float
    ): RigidFit3250 {
        if (anchors3250.size < MIN_DIRECT_ANCHORS_3250) {
            return invalidRigidFit3250(
                "rigid_fix_insufficient_direct_anchors"
            )
        }

        val filXs3250 =
            filBase3250.map {
                it.x
            }.filter {
                it.isFinite()
            }

        val filWidthPx3250 =
            if (filXs3250.size >= 2) {
                filXs3250.maxOrNull()!! -
                        filXs3250.minOrNull()!!
            } else {
                Float.NaN
            }

        if (!filWidthPx3250.isFinite() || filWidthPx3250 <= 1f) {
            return invalidRigidFit3250("rigid_fix_bad_fil_width")
        }

        val filYs3250 =
            filBase3250.map { it.y }
                .filter { it.isFinite() }

        val filHeightPx3250 =
            if (filYs3250.size >= 2) {
                filYs3250.maxOrNull()!! - filYs3250.minOrNull()!!
            } else {
                Float.NaN
            }

        if (!filHeightPx3250.isFinite() || filHeightPx3250 <= 1f) {
            return invalidRigidFit3250("rigid_fix_bad_fil_height")
        }

        val residualGatePx3250 =
            MAX_FIL_TOLERANCE_MM_3250 * pxmm3250

        if (!residualGatePx3250.isFinite() || residualGatePx3250 <= 0f) {
            return invalidRigidFit3250("rigid_fix_bad_residual_gate")
        }

        data class PoseEvaluation3250(
            val rotDeg3250: Float,
            val rotRad3250: Float,
            val dyPx3250: Float,
            val residualByFilIndex3250: Map<Int, Float>,
            val inliers3250: List<DirectAnchor3250>,
            val firstInliers3250: Int,
            val xSpanPx3250: Float,
            val medianAbsResidualPx3250: Float,
            val p90AbsResidualPx3250: Float
        )

        fun evaluatePose3250(rotDegCandidate3250: Float): PoseEvaluation3250? {
            val rotRadCandidate3250 =
                Math.toRadians(rotDegCandidate3250.toDouble()).toFloat()
            val cosCandidate3250 = cos(rotRadCandidate3250)
            val sinCandidate3250 = sin(rotRadCandidate3250)

            val offsets3250 =
                anchors3250.map { anchor3250 ->
                    val rotatedYWithoutTranslation3250 =
                        pivotY3250 +
                                sinCandidate3250 *
                                (anchor3250.filBase3250.x - pivotX3250) +
                                cosCandidate3250 *
                                (anchor3250.filBase3250.y - pivotY3250)
                    anchor3250.observed3250.y -
                            rotatedYWithoutTranslation3250
                }

            val dyCandidate3250 = median3250(offsets3250)
            if (!dyCandidate3250.isFinite()) {
                return null
            }

            val residualByFilIndexCandidate3250 =
                anchors3250.associate { anchor3250 ->
                    val adjustedY3250 =
                        pivotY3250 +
                                sinCandidate3250 *
                                (anchor3250.filBase3250.x - pivotX3250) +
                                cosCandidate3250 *
                                (anchor3250.filBase3250.y - pivotY3250) +
                                dyCandidate3250
                    anchor3250.filIndex3250 to
                            (anchor3250.observed3250.y - adjustedY3250)
                }

            val inliersCandidate3250 =
                anchors3250.filter { anchor3250 ->
                    abs(
                        residualByFilIndexCandidate3250[
                            anchor3250.filIndex3250
                        ] ?: Float.POSITIVE_INFINITY
                    ) <= residualGatePx3250
                }

            val xValuesCandidate3250 =
                inliersCandidate3250.map {
                    it.filBase3250.x
                }.filter {
                    it.isFinite()
                }
            val xSpanCandidate3250 =
                if (xValuesCandidate3250.size >= 2) {
                    xValuesCandidate3250.maxOrNull()!! -
                            xValuesCandidate3250.minOrNull()!!
                } else {
                    0f
                }
            val absResidualsCandidate3250 =
                inliersCandidate3250.mapNotNull {
                    residualByFilIndexCandidate3250[it.filIndex3250]
                }.map {
                    abs(it)
                }

            return PoseEvaluation3250(
                rotDeg3250 = rotDegCandidate3250,
                rotRad3250 = rotRadCandidate3250,
                dyPx3250 = dyCandidate3250,
                residualByFilIndex3250 =
                    residualByFilIndexCandidate3250,
                inliers3250 = inliersCandidate3250,
                firstInliers3250 =
                    inliersCandidate3250.count {
                        it.rank3250 == HitRank3250.FIRST
                    },
                xSpanPx3250 = xSpanCandidate3250,
                medianAbsResidualPx3250 =
                    median3250(absResidualsCandidate3250),
                p90AbsResidualPx3250 =
                    percentile3250(absResidualsCandidate3250, 0.90f)
            )
        }

        fun betterPose3250(
            candidate3250: PoseEvaluation3250,
            current3250: PoseEvaluation3250?
        ): Boolean {
            if (current3250 == null) return true
            if (candidate3250.inliers3250.size != current3250.inliers3250.size) {
                return candidate3250.inliers3250.size > current3250.inliers3250.size
            }
            if (candidate3250.firstInliers3250 != current3250.firstInliers3250) {
                return candidate3250.firstInliers3250 > current3250.firstInliers3250
            }
            if (candidate3250.p90AbsResidualPx3250 != current3250.p90AbsResidualPx3250) {
                return candidate3250.p90AbsResidualPx3250 < current3250.p90AbsResidualPx3250
            }
            if (candidate3250.medianAbsResidualPx3250 != current3250.medianAbsResidualPx3250) {
                return candidate3250.medianAbsResidualPx3250 <
                        current3250.medianAbsResidualPx3250
            }
            return candidate3250.xSpanPx3250 > current3250.xSpanPx3250
        }

        var bestPose3250: PoseEvaluation3250? = null
        var coarseRotDeg3250 = -180f
        while (coarseRotDeg3250 < 180f) {
            val evaluated3250 = evaluatePose3250(coarseRotDeg3250)
            if (
                evaluated3250 != null &&
                betterPose3250(evaluated3250, bestPose3250)
            ) {
                bestPose3250 = evaluated3250
            }
            coarseRotDeg3250 += 0.5f
        }

        val coarseBest3250 =
            bestPose3250 ?: return invalidRigidFit3250(
                "rigid_fix_no_finite_pose",
                residualGatePx3250
            )

        var refineRotDeg3250 = coarseBest3250.rotDeg3250 - 0.5f
        while (refineRotDeg3250 <= coarseBest3250.rotDeg3250 + 0.5f) {
            val evaluated3250 = evaluatePose3250(refineRotDeg3250)
            if (
                evaluated3250 != null &&
                betterPose3250(evaluated3250, bestPose3250)
            ) {
                bestPose3250 = evaluated3250
            }
            refineRotDeg3250 += 0.05f
        }

        val exactPose3250 = bestPose3250!!
        val rotRad3250 = exactPose3250.rotRad3250
        val rotDeg3250 = exactPose3250.rotDeg3250
        val exactDy3250 = exactPose3250.dyPx3250
        val residualByFilIndex3250 =
            exactPose3250.residualByFilIndex3250
        val exactInliers3250 = exactPose3250.inliers3250

        val inlierFilIndices3250 =
            exactInliers3250.map {
                it.filIndex3250
            }.toSet()

        val firstInliers3250 =
            exactInliers3250.count {
                it.rank3250 == HitRank3250.FIRST
            }

        val xValues3250 =
            exactInliers3250.map {
                it.filBase3250.x
            }.filter {
                it.isFinite()
            }

        val xSpanPx3250 =
            if (xValues3250.size >= 2) {
                xValues3250.maxOrNull()!! -
                        xValues3250.minOrNull()!!
            } else {
                0f
            }

        val xSupportFrac3250 =
            (xSpanPx3250 / filWidthPx3250)
                .takeIf { it.isFinite() }
                ?: 0f

        val coverage3250 =
            exactInliers3250.size.toFloat() /
                    filBase3250.size.toFloat()

        val fitInlierFraction3250 =
            exactInliers3250.size.toFloat() /
                    anchors3250.size.toFloat()

        val absResiduals3250 =
            exactInliers3250.mapNotNull {
                residualByFilIndex3250[it.filIndex3250]
            }.map {
                abs(it)
            }

        val medianAbsResidual3250 =
            median3250(absResiduals3250)

        val p90AbsResidual3250 =
            percentile3250(absResiduals3250, 0.90f)

        val valid3250 =
            exactInliers3250.size >= MIN_DIRECT_ANCHORS_3250 &&
                    firstInliers3250 >= MIN_FIRST_INLIERS_3250 &&
                    coverage3250 >= MIN_DIRECT_COVERAGE_3250 &&
                    xSupportFrac3250 >= MIN_X_SUPPORT_FRAC_3250 &&
                    fitInlierFraction3250 >= MIN_FIT_INLIER_FRAC_3250

        val reason3250 =
            when {
                exactInliers3250.size < MIN_DIRECT_ANCHORS_3250 ->
                    "rigid_fix_insufficient_inliers"
                firstInliers3250 < MIN_FIRST_INLIERS_3250 ->
                    "rigid_fix_insufficient_first_inliers"
                coverage3250 < MIN_DIRECT_COVERAGE_3250 ->
                    "rigid_fix_insufficient_coverage"
                xSupportFrac3250 < MIN_X_SUPPORT_FRAC_3250 ->
                    "rigid_fix_insufficient_x_support"
                fitInlierFraction3250 < MIN_FIT_INLIER_FRAC_3250 ->
                    "rigid_fix_more_than_8pct_outliers"
                else -> "rigid_fit_ok"
            }

        return RigidFit3250(
            valid3250 = valid3250,
            dyPx3250 = exactDy3250,
            rotRad3250 = rotRad3250,
            rotDeg3250 = rotDeg3250,
            inlierFilIndices3250 = inlierFilIndices3250,
            residualByFilIndex3250 = residualByFilIndex3250,
            medianAbsResidualPx3250 = medianAbsResidual3250,
            p90AbsResidualPx3250 = p90AbsResidual3250,
            xSupportFrac3250 = xSupportFrac3250,
            residualGatePx3250 = residualGatePx3250,
            reason3250 = reason3250
        )
    }

    private fun invalidRigidFit3250(
        reason3250: String,
        residualGatePx3250: Float = Float.NaN
    ): RigidFit3250 =
        RigidFit3250(
            valid3250 = false,
            dyPx3250 = 0f,
            rotRad3250 = 0f,
            rotDeg3250 = 0f,
            inlierFilIndices3250 = emptySet(),
            residualByFilIndex3250 = emptyMap(),
            medianAbsResidualPx3250 = Float.NaN,
            p90AbsResidualPx3250 = Float.NaN,
            xSupportFrac3250 = 0f,
            residualGatePx3250 = residualGatePx3250,
            reason3250 = reason3250
        )

    private fun validatePlacedFilAgainstFirst3250(
        placedFil1003250: List<PointF>,
        pupilLocal3250: PointF,
        pxmm3250: Float,
        firstIndexedFragments3250:
        List<IrisRadialHole3250.RadialIndexedFragment3250>
    ): PlacedFilValidation3250 {
        if (
            placedFil1003250.size < MIN_FIL_POINTS_3250 ||
            !pxmm3250.isFinite() ||
            pxmm3250 <= 0f ||
            !pupilLocal3250.x.isFinite() ||
            !pupilLocal3250.y.isFinite()
        ) {
            return PlacedFilValidation3250(
                valid3250 = false,
                candidatePtsLocal3250 = placedFil1003250,
                reason3250 = "placed_fil_invalid_geometry"
            )
        }

        val samplesByRay3250 =
            LinkedHashMap<Int, FirstRaySample3250>()

        firstIndexedFragments3250.forEach { fragment3250 ->
            if (
                !fragment3250.accepted3250 ||
                fragment3250.type3250 !=
                IrisRadialHole3250.RadialContactType3250.FIRST
            ) {
                return@forEach
            }

            fragment3250.pointsLocal3250
                .forEachIndexed { pointIndex3250, point3250 ->
                    val rayIndex3250 =
                        fragment3250.rayIndices3250
                            .getOrNull(pointIndex3250)
                            ?: return@forEachIndexed

                    if (
                        !point3250.x.isFinite() ||
                        !point3250.y.isFinite()
                    ) {
                        return@forEachIndexed
                    }

                    val dx3250 =
                        point3250.x - pupilLocal3250.x
                    val dy3250 =
                        point3250.y - pupilLocal3250.y
                    val radius3250 = hypot(dx3250, dy3250)

                    if (
                        !radius3250.isFinite() ||
                        radius3250 <= RAY_INTERSECTION_EPS_3250
                    ) {
                        return@forEachIndexed
                    }

                    val candidate3250 =
                        FirstRaySample3250(
                            rayIndex3250 = rayIndex3250,
                            firstPoint3250 =
                                PointF(point3250.x, point3250.y),
                            sourcePolyIndex3250 =
                                fragment3250.sourcePolyIndex3250,
                            firstRadiusPx3250 = radius3250
                        )

                    /*
                     * Si por solapamiento de paquetes aparece dos veces el
                     * mismo rayo, FIRST conserva el impacto más cercano a la
                     * pupila. Un rayo nunca cuenta dos votos.
                     */
                    val previous3250 =
                        samplesByRay3250[rayIndex3250]

                    if (
                        previous3250 == null ||
                        candidate3250.firstRadiusPx3250 <
                        previous3250.firstRadiusPx3250
                    ) {
                        samplesByRay3250[rayIndex3250] =
                            candidate3250
                    }
                }
        }

        val samples3250 =
            samplesByRay3250.values
                .sortedBy { it.rayIndex3250 }

        if (samples3250.isEmpty()) {
            return PlacedFilValidation3250(
                valid3250 = false,
                candidatePtsLocal3250 = placedFil1003250,
                reason3250 = "placed_fil_no_indexed_first_rays"
            )
        }

        val innerScale3250 =
            placedFilInnerScale3250(
                points3250 = placedFil1003250,
                pxmm3250 = pxmm3250
            )

        val placedFil0973250 =
            scaleClosedContour3250(
                points3250 = placedFil1003250,
                scale3250 = innerScale3250
            )

        if (placedFil0973250.size != placedFil1003250.size) {
            return PlacedFilValidation3250(
                valid3250 = false,
                raysAvailable3250 = samples3250.size,
                candidatePtsLocal3250 = placedFil1003250,
                innerScale3250 = innerScale3250,
                reason3250 = "placed_fil_097_generation_failed"
            )
        }

        val checks3250 =
            samples3250.map { sample3250 ->
                val dx3250 =
                    sample3250.firstPoint3250.x -
                            pupilLocal3250.x
                val dy3250 =
                    sample3250.firstPoint3250.y -
                            pupilLocal3250.y
                val length3250 = hypot(dx3250, dy3250)

                val dirX3250 = dx3250 / length3250
                val dirY3250 = dy3250 / length3250

                val fil097Radius3250 =
                    rayClosedContourFirstHit3250(
                        origin3250 = pupilLocal3250,
                        dirX3250 = dirX3250,
                        dirY3250 = dirY3250,
                        contour3250 = placedFil0973250
                    )

                val fil100Radius3250 =
                    rayClosedContourFirstHit3250(
                        origin3250 = pupilLocal3250,
                        dirX3250 = dirX3250,
                        dirY3250 = dirY3250,
                        contour3250 = placedFil1003250
                    )

                val intersectionsOk3250 =
                    fil097Radius3250.isFinite() &&
                            fil100Radius3250.isFinite()

                /*
                 * No se intercambian límites. La escala interior nunca baja
                 * de 0.97 y además se acerca a 1.00 cuando hace falta para
                 * no superar 0.50 mm. Si el orden radial falla, el rayo no
                 * puede votar como válido.
                 */
                val orderedCorridor3250 =
                    intersectionsOk3250 &&
                            fil097Radius3250 <=
                            fil100Radius3250 +
                            CORRIDOR_NUMERIC_EPS_PX_3250

                val corridorWidthPx3250 =
                    if (orderedCorridor3250) {
                        fil100Radius3250 - fil097Radius3250
                    } else {
                        Float.NaN
                    }

                val corridorWidthMm3250 =
                    corridorWidthPx3250 / pxmm3250

                val corridorWithinPhysicalLimit3250 =
                    corridorWidthMm3250.isFinite() &&
                            corridorWidthMm3250 <=
                            MAX_FIL_TOLERANCE_MM_3250

                val inside3250 =
                    orderedCorridor3250 &&
                            corridorWithinPhysicalLimit3250 &&
                            sample3250.firstRadiusPx3250 >=
                            fil097Radius3250 -
                            CORRIDOR_NUMERIC_EPS_PX_3250 &&
                            sample3250.firstRadiusPx3250 <=
                            fil100Radius3250 +
                            CORRIDOR_NUMERIC_EPS_PX_3250

                val reason3250 =
                    when {
                        !intersectionsOk3250 ->
                            "no_fil_intersection"
                        !orderedCorridor3250 ->
                            "fil_097_100_not_ordered"
                        !corridorWithinPhysicalLimit3250 ->
                            "fil_corridor_over_0_5mm"
                        sample3250.firstRadiusPx3250 <
                                fil097Radius3250 -
                                CORRIDOR_NUMERIC_EPS_PX_3250 ->
                            "first_before_fil_097"
                        sample3250.firstRadiusPx3250 >
                                fil100Radius3250 +
                                CORRIDOR_NUMERIC_EPS_PX_3250 ->
                            "first_after_fil_100"
                        else -> "first_inside_fil_097_100"
                    }

                PlacedFilRayCheck3250(
                    rayIndex3250 = sample3250.rayIndex3250,
                    firstPoint3250 = sample3250.firstPoint3250,
                    sourcePolyIndex3250 =
                        sample3250.sourcePolyIndex3250,
                    firstRadiusPx3250 =
                        sample3250.firstRadiusPx3250,
                    fil097RadiusPx3250 = fil097Radius3250,
                    fil100RadiusPx3250 = fil100Radius3250,
                    insideCorridor3250 = inside3250,
                    reason3250 = reason3250,
                    corridorWidthMm3250 = corridorWidthMm3250
                )
            }

        val evaluated3250 =
            checks3250.filter {
                it.fil097RadiusPx3250.isFinite() &&
                        it.fil100RadiusPx3250.isFinite() &&
                        it.fil097RadiusPx3250 <=
                        it.fil100RadiusPx3250 +
                        CORRIDOR_NUMERIC_EPS_PX_3250
            }

        val inside3250 =
            evaluated3250.filter {
                it.insideCorridor3250
            }

        val maxCorridorMm3250 =
            evaluated3250.map { it.corridorWidthMm3250 }
                .filter { it.isFinite() }
                .maxOrNull()
                ?: Float.NaN

        val everyEvaluatedCorridorWithinLimit3250 =
            evaluated3250.all {
                it.corridorWidthMm3250.isFinite() &&
                        it.corridorWidthMm3250 <=
                        MAX_FIL_TOLERANCE_MM_3250
            }

        val evaluatedFraction3250 =
            evaluated3250.size.toFloat() /
                    samples3250.size.toFloat()

        val supportFraction3250 =
            if (evaluated3250.isNotEmpty()) {
                inside3250.size.toFloat() /
                        evaluated3250.size.toFloat()
            } else {
                0f
            }

        val angularSupportDeg3250 =
            circularAngularSpanDeg3250(
                inside3250.map { check3250 ->
                    val dx3250 =
                        check3250.firstPoint3250.x -
                                pupilLocal3250.x
                    val dy3250 =
                        check3250.firstPoint3250.y -
                                pupilLocal3250.y

                    normalizeAngleDeg3250(
                        Math.toDegrees(
                            atan2(
                                dy3250.toDouble(),
                                dx3250.toDouble()
                            )
                        ).toFloat()
                    )
                }
            )

        val sourcePolysEvaluated3250 =
            evaluated3250.map {
                it.sourcePolyIndex3250
            }.filter {
                it >= 0
            }.distinct().size

        val sourcePolysInside3250 =
            inside3250.map {
                it.sourcePolyIndex3250
            }.filter {
                it >= 0
            }.distinct().size

        val valid3250 =
            evaluated3250.size >=
                    MIN_PLACED_FIRST_RAYS_3250 &&
                    evaluatedFraction3250 >=
                    MIN_PLACED_EVALUATED_FRAC_3250 &&
                    supportFraction3250 >=
                    MIN_PLACED_SUPPORT_FRAC_3250 &&
                    everyEvaluatedCorridorWithinLimit3250 &&
                    angularSupportDeg3250 >=
                    MIN_PLACED_ANGULAR_SPAN_DEG_3250 &&
                    sourcePolysInside3250 >= 1

        val reason3250 =
            when {
                evaluated3250.size <
                        MIN_PLACED_FIRST_RAYS_3250 ->
                    "placed_fil_insufficient_evaluable_first_rays"
                evaluatedFraction3250 <
                        MIN_PLACED_EVALUATED_FRAC_3250 ->
                    "placed_fil_too_many_unresolved_rays"
                !everyEvaluatedCorridorWithinLimit3250 ->
                    "placed_fil_corridor_over_0_5mm"
                supportFraction3250 <
                        MIN_PLACED_SUPPORT_FRAC_3250 ->
                    "placed_fil_first_outside_097_100"
                angularSupportDeg3250 <
                        MIN_PLACED_ANGULAR_SPAN_DEG_3250 ->
                    "placed_fil_insufficient_angular_support"
                sourcePolysInside3250 < 1 ->
                    "placed_fil_no_source_poly_support"
                else -> "placed_fil_first_inside_097_100"
            }

        return PlacedFilValidation3250(
            valid3250 = valid3250,
            raysAvailable3250 = samples3250.size,
            raysEvaluated3250 = evaluated3250.size,
            raysInsideCorridor3250 = inside3250.size,
            evaluatedFraction3250 = evaluatedFraction3250,
            supportFraction3250 = supportFraction3250,
            angularSupportDeg3250 = angularSupportDeg3250,
            sourcePolysEvaluated3250 =
                sourcePolysEvaluated3250,
            sourcePolysInside3250 = sourcePolysInside3250,
            candidatePtsLocal3250 = placedFil1003250,
            checks3250 = checks3250,
            failedRayIndices3250 =
                checks3250.filter {
                    !it.insideCorridor3250
                }.map {
                    it.rayIndex3250
                },
            innerScale3250 = innerScale3250,
            maxCorridorMm3250 = maxCorridorMm3250,
            reason3250 = reason3250
        )
    }

    private fun placedFilInnerScale3250(
        points3250: List<PointF>,
        pxmm3250: Float
    ): Float {
        val finite3250 = points3250.filter {
            it.x.isFinite() && it.y.isFinite()
        }

        if (
            finite3250.size != points3250.size ||
            finite3250.size < 3 ||
            !pxmm3250.isFinite() ||
            pxmm3250 <= 0f
        ) {
            return Float.NaN
        }

        val centerX3250 =
            (finite3250.minOf { it.x } + finite3250.maxOf { it.x }) * 0.5f
        val centerY3250 =
            (finite3250.minOf { it.y } + finite3250.maxOf { it.y }) * 0.5f
        val maxRadiusPx3250 =
            finite3250.maxOf {
                hypot(it.x - centerX3250, it.y - centerY3250)
            }

        if (!maxRadiusPx3250.isFinite() || maxRadiusPx3250 <= 0f) {
            return Float.NaN
        }

        val absoluteLimitScale3250 =
            1f -
                    (MAX_FIL_TOLERANCE_MM_3250 * pxmm3250) /
                    maxRadiusPx3250

        return max(
            PLACED_FIL_INNER_SCALE_3250,
            absoluteLimitScale3250.coerceIn(0f, 1f)
        )
    }

    private fun scaleClosedContour3250(
        points3250: List<PointF>,
        scale3250: Float
    ): List<PointF> {
        val finite3250 =
            points3250.filter {
                it.x.isFinite() && it.y.isFinite()
            }

        if (
            finite3250.size != points3250.size ||
            finite3250.size < 3 ||
            !scale3250.isFinite() ||
            scale3250 <= 0f
        ) {
            return emptyList()
        }

        val minX3250 = finite3250.minOf { it.x }
        val maxX3250 = finite3250.maxOf { it.x }
        val minY3250 = finite3250.minOf { it.y }
        val maxY3250 = finite3250.maxOf { it.y }
        val centerX3250 = (minX3250 + maxX3250) * 0.5f
        val centerY3250 = (minY3250 + maxY3250) * 0.5f

        return points3250.map { point3250 ->
            PointF(
                centerX3250 +
                        (point3250.x - centerX3250) * scale3250,
                centerY3250 +
                        (point3250.y - centerY3250) * scale3250
            )
        }
    }

    private fun rayClosedContourFirstHit3250(
        origin3250: PointF,
        dirX3250: Float,
        dirY3250: Float,
        contour3250: List<PointF>
    ): Float {
        if (
            contour3250.size < 3 ||
            !origin3250.x.isFinite() ||
            !origin3250.y.isFinite() ||
            !dirX3250.isFinite() ||
            !dirY3250.isFinite()
        ) {
            return Float.NaN
        }

        var bestDistance3250 = Float.POSITIVE_INFINITY

        contour3250.indices.forEach { index3250 ->
            val a3250 = contour3250[index3250]
            val b3250 =
                contour3250[
                    (index3250 + 1) % contour3250.size
                ]

            if (
                !a3250.x.isFinite() ||
                !a3250.y.isFinite() ||
                !b3250.x.isFinite() ||
                !b3250.y.isFinite()
            ) {
                return@forEach
            }

            val segX3250 = b3250.x - a3250.x
            val segY3250 = b3250.y - a3250.y
            val denominator3250 =
                cross23250(
                    dirX3250,
                    dirY3250,
                    segX3250,
                    segY3250
                )

            if (abs(denominator3250) <=
                RAY_INTERSECTION_EPS_3250
            ) {
                return@forEach
            }

            val qx3250 = a3250.x - origin3250.x
            val qy3250 = a3250.y - origin3250.y

            val rayDistance3250 =
                cross23250(
                    qx3250,
                    qy3250,
                    segX3250,
                    segY3250
                ) / denominator3250

            val segmentT3250 =
                cross23250(
                    qx3250,
                    qy3250,
                    dirX3250,
                    dirY3250
                ) / denominator3250

            if (
                rayDistance3250 >=
                -RAY_INTERSECTION_EPS_3250 &&
                segmentT3250 >=
                -RAY_INTERSECTION_EPS_3250 &&
                segmentT3250 <=
                1f + RAY_INTERSECTION_EPS_3250
            ) {
                val positiveDistance3250 =
                    max(0f, rayDistance3250)

                if (positiveDistance3250 <
                    bestDistance3250
                ) {
                    bestDistance3250 =
                        positiveDistance3250
                }
            }
        }

        return bestDistance3250
            .takeIf { it.isFinite() }
            ?: Float.NaN
    }

    private fun cross23250(
        ax3250: Float,
        ay3250: Float,
        bx3250: Float,
        by3250: Float
    ): Float =
        ax3250 * by3250 - ay3250 * bx3250

    private fun normalizeAngleDeg3250(
        angleDeg3250: Float
    ): Float {
        if (!angleDeg3250.isFinite()) {
            return Float.NaN
        }

        var normalized3250 = angleDeg3250 % 360f
        if (normalized3250 < 0f) {
            normalized3250 += 360f
        }
        return normalized3250
    }

    private fun circularAngularSpanDeg3250(
        anglesDeg3250: Collection<Float>
    ): Float {
        val sorted3250 =
            anglesDeg3250.map {
                normalizeAngleDeg3250(it)
            }.filter {
                it.isFinite()
            }.distinct().sorted()

        if (sorted3250.size < 2) {
            return 0f
        }

        var largestGap3250 = 0f

        for (index3250 in 0 until sorted3250.lastIndex) {
            largestGap3250 =
                max(
                    largestGap3250,
                    sorted3250[index3250 + 1] -
                            sorted3250[index3250]
                )
        }

        largestGap3250 =
            max(
                largestGap3250,
                sorted3250.first() +
                        360f -
                        sorted3250.last()
            )

        return (360f - largestGap3250)
            .coerceIn(0f, 360f)
    }

    private fun applyRigidPose3250(
        points3250: List<PointF>,
        pivotX3250: Float,
        pivotY3250: Float,
        dyPx3250: Float,
        rotRad3250: Float
    ): List<PointF> {
        val cos3250 = cos(rotRad3250)
        val sin3250 = sin(rotRad3250)

        return points3250.map { point3250 ->
            val localX3250 = point3250.x - pivotX3250
            val localY3250 = point3250.y - pivotY3250

            PointF(
                pivotX3250 +
                        cos3250 * localX3250 -
                        sin3250 * localY3250,
                pivotY3250 +
                        sin3250 * localX3250 +
                        cos3250 * localY3250 +
                        dyPx3250
            )
        }
    }

    private fun anchorsToPairs3250(
        anchors3250: List<DirectAnchor3250>,
        adjustedFil3250: List<PointF>,
        pupil3250: PointF,
        pxmm3250: Float,
        inlierFilIndices3250: Set<Int>
    ): List<CorrespondencePair3250> = anchors3250.map { anchor3250 ->
        val adjusted3250 = adjustedFil3250[anchor3250.filIndex3250]
        val adjustedTangent3250 =
            filTangent3250(
                adjustedFil3250,
                anchor3250.filIndex3250
            )
        val placedTangentAgreement3250 =
            abs(
                adjustedTangent3250.x *
                        anchor3250.observedTangentX3250 +
                        adjustedTangent3250.y *
                        anchor3250.observedTangentY3250
            ).coerceIn(0f, 1f)
        val dxToPupil3250 = pupil3250.x - anchor3250.observed3250.x
        val dyToPupil3250 = pupil3250.y - anchor3250.observed3250.y
        val pupilDistance3250 = hypot(dxToPupil3250, dyToPupil3250)
        val dirIn3250 = if (pupilDistance3250 > 1e-3f) {
            PointF(dxToPupil3250 / pupilDistance3250, dyToPupil3250 / pupilDistance3250)
        } else {
            null
        }
        val used3250 =
            anchor3250.filIndex3250 in
                    inlierFilIndices3250

        val afterDx3250 =
            anchor3250.observed3250.x -
                    adjusted3250.x

        val afterDy3250 =
            anchor3250.observed3250.y -
                    adjusted3250.y

        val rankName3250 =
            anchor3250.rank3250.name
                .lowercase(Locale.US)

        CorrespondencePair3250(
            greenPoint3250 = anchor3250.observed3250,
            filPoint3250 = adjusted3250,
            dist3250 = hypot(afterDx3250, afterDy3250),
            signedResidual3250 = afterDy3250,
            pupilPoint3250 = pupil3250,
            dirIn3250 = dirIn3250,
            gapSignedPx3250 = anchor3250.dyPx3250,
            gapSignedMm3250 =
                anchor3250.dyPx3250 / pxmm3250,
            perpErrorPx3250 = anchor3250.xErrorPx3250,
            usedForFit3250 = used3250,
            reason3250 =
                if (used3250) {
                    "rigid_${rankName3250}_inlier"
                } else {
                    "rigid_${rankName3250}_y_outlier"
                },
            debugTag3250 = "rigid_$rankName3250",
            sector3250 = anchor3250.sector3250,
            distToEye3250 = pupilDistance3250,
            distToIris3250 = pupilDistance3250,
            distToPupilCenter3250 = pupilDistance3250,
            distToPupilLine3250 =
                abs(
                    anchor3250.observed3250.x -
                            pupil3250.x
                ),
            tangentAgreementWithFil3250 =
                placedTangentAgreement3250,
            sideOfFil3250 =
                if (used3250) {
                    "rigid_inlier"
                } else {
                    "rigid_outlier"
                },
            innerEdgeLikelihood3250 =
                placedTangentAgreement3250
        )
    }

    private fun findFilSeedHboxPivot3250(
        points3250: List<PointF>
    ): FilSeedPivot3250? {
        if (points3250.size < 4) {
            return null
        }

        val finite3250 =
            points3250.filter {
                it.x.isFinite() && it.y.isFinite()
            }

        if (finite3250.size < 4) {
            return null
        }

        val minY3250 = finite3250.minOf { it.y }
        val maxY3250 = finite3250.maxOf { it.y }
        val heightPx3250 = maxY3250 - minY3250

        if (!heightPx3250.isFinite() || heightPx3250 <= 1f) {
            return null
        }

        val stepPx3250 =
            (heightPx3250 / 900f)
                .coerceIn(0.10f, 0.50f)

        var bestY3250 = Float.NaN
        var bestLeft3250 = Float.NaN
        var bestRight3250 = Float.NaN
        var bestWidth3250 = Float.NEGATIVE_INFINITY

        var y3250 = minY3250 + stepPx3250
        while (y3250 < maxY3250 - stepPx3250) {
            val xs3250 =
                horizontalIntersections3250(
                    points3250 = finite3250,
                    y3250 = y3250
                )

            if (xs3250.size >= 2) {
                val left3250 = xs3250.first()
                val right3250 = xs3250.last()
                val width3250 = right3250 - left3250

                if (
                    width3250.isFinite() &&
                    width3250 > bestWidth3250
                ) {
                    bestWidth3250 = width3250
                    bestY3250 = y3250
                    bestLeft3250 = left3250
                    bestRight3250 = right3250
                }
            }

            y3250 += stepPx3250
        }

        if (
            !bestY3250.isFinite() ||
            !bestLeft3250.isFinite() ||
            !bestRight3250.isFinite() ||
            !bestWidth3250.isFinite() ||
            bestWidth3250 <= 1f
        ) {
            return null
        }

        return FilSeedPivot3250(
            x3250 = (bestLeft3250 + bestRight3250) * 0.5f,
            y3250 = bestY3250,
            widthPx3250 = bestWidth3250,
            source3250 = "FIL_SEED_HBOX_DERIVED"
        )
    }

    private fun horizontalIntersections3250(
        points3250: List<PointF>,
        y3250: Float
    ): List<Float> {
        if (points3250.size < 3 || !y3250.isFinite()) {
            return emptyList()
        }

        val xs3250 = ArrayList<Float>()

        for (index3250 in points3250.indices) {
            val a3250 = points3250[index3250]
            val b3250 =
                points3250[
                    (index3250 + 1) % points3250.size
                ]

            if (
                !a3250.x.isFinite() ||
                !a3250.y.isFinite() ||
                !b3250.x.isFinite() ||
                !b3250.y.isFinite()
            ) {
                continue
            }

            val crosses3250 =
                (a3250.y <= y3250 && b3250.y > y3250) ||
                        (b3250.y <= y3250 && a3250.y > y3250)

            if (!crosses3250) {
                continue
            }

            val dy3250 = b3250.y - a3250.y
            if (abs(dy3250) <= 1.0e-6f) {
                continue
            }

            val t3250 = (y3250 - a3250.y) / dy3250
            val x3250 =
                a3250.x +
                        (b3250.x - a3250.x) * t3250

            if (x3250.isFinite()) {
                xs3250 += x3250
            }
        }

        return xs3250.sorted()
    }

    private fun rigidInvariantOk3250(
        before3250: List<PointF>,
        after3250: List<PointF>
    ): Boolean {
        if (
            before3250.size != after3250.size ||
            before3250.size < 2
        ) {
            return false
        }

        val beforePerimeter3250 =
            closedPerimeter3250(before3250)

        val afterPerimeter3250 =
            closedPerimeter3250(after3250)

        if (
            !beforePerimeter3250.isFinite() ||
            !afterPerimeter3250.isFinite() ||
            beforePerimeter3250 <= 1.0e-3f
        ) {
            return false
        }

        val perimeterErrorFrac3250 =
            abs(
                afterPerimeter3250 -
                        beforePerimeter3250
            ) / beforePerimeter3250

        if (perimeterErrorFrac3250 > 1.0e-4f) {
            return false
        }

        val beforeArea3250 = abs(signedArea3250(before3250))
        val afterArea3250 = abs(signedArea3250(after3250))

        if (
            beforeArea3250.isFinite() &&
            afterArea3250.isFinite() &&
            beforeArea3250 > 1.0e-3f
        ) {
            val areaErrorFrac3250 =
                abs(afterArea3250 - beforeArea3250) /
                        beforeArea3250

            if (areaErrorFrac3250 > 2.0e-4f) {
                return false
            }
        }

        return before3250.indices.all { index3250 ->
            val next3250 =
                (index3250 + 1) % before3250.size

            val beforeEdge3250 =
                hypot(
                    before3250[next3250].x -
                            before3250[index3250].x,
                    before3250[next3250].y -
                            before3250[index3250].y
                )

            val afterEdge3250 =
                hypot(
                    after3250[next3250].x -
                            after3250[index3250].x,
                    after3250[next3250].y -
                            after3250[index3250].y
                )

            val tolerance3250 =
                max(0.01f, beforeEdge3250 * 1.0e-4f)

            beforeEdge3250.isFinite() &&
                    afterEdge3250.isFinite() &&
                    abs(afterEdge3250 - beforeEdge3250) <=
                    tolerance3250
        }
    }

    private fun onnxGuideUsesSameFil3250(
        guide3250: FilOnnxGuide3250?,
        filBase3250: List<PointF>
    ): Boolean {
        if (guide3250 == null || !guide3250.valid3250) {
            return true
        }

        if (
            guide3250.filPtsLocal3250.size !=
            filBase3250.size
        ) {
            return false
        }

        return filBase3250.indices.all { index3250 ->
            val a3250 = filBase3250[index3250]
            val b3250 =
                guide3250.filPtsLocal3250[index3250]

            a3250.x.isFinite() &&
                    a3250.y.isFinite() &&
                    b3250.x.isFinite() &&
                    b3250.y.isFinite() &&
                    hypot(
                        a3250.x - b3250.x,
                        a3250.y - b3250.y
                    ) <= 0.25f
        }
    }

    private fun closedPerimeter3250(
        points3250: List<PointF>
    ): Float {
        if (points3250.size < 2) {
            return Float.NaN
        }

        var total3250 = 0f

        points3250.indices.forEach { index3250 ->
            val next3250 =
                (index3250 + 1) % points3250.size

            total3250 +=
                hypot(
                    points3250[next3250].x -
                            points3250[index3250].x,
                    points3250[next3250].y -
                            points3250[index3250].y
                )
        }

        return total3250
    }

    private fun signedArea3250(
        points3250: List<PointF>
    ): Float {
        if (points3250.size < 3) {
            return Float.NaN
        }

        var twiceArea3250 = 0.0

        points3250.indices.forEach { index3250 ->
            val next3250 =
                (index3250 + 1) % points3250.size

            twiceArea3250 +=
                points3250[index3250].x.toDouble() *
                        points3250[next3250].y.toDouble() -
                        points3250[next3250].x.toDouble() *
                        points3250[index3250].y.toDouble()
        }

        return (twiceArea3250 * 0.5).toFloat()
    }

    private fun renderInput3250(gray3250: ByteArray, w3250: Int, h3250: Int, firstEvidence3250: List<EdgeMapPolylineDebug3250.Polyline3250>, secondEvidence3250: List<EdgeMapPolylineDebug3250.Polyline3250>, filSeed3250: List<PointF>, side3250: String, pxmm3250: Float): Bitmap {
        val bitmap3250 = grayBitmap3250(gray3250, w3250, h3250)
        val canvas3250 = Canvas(bitmap3250)
        val firstPaint3250 = strokePaint3250(Color.YELLOW, 2.2f)
        val secondPaint3250 = strokePaint3250(Color.rgb(80, 160, 255), 1.8f)
        val seedPaint3250 = strokePaint3250(Color.CYAN, 2.8f)
        firstEvidence3250.forEach {
            drawPolyline3250(canvas3250, it.pointsLocal, firstPaint3250, false)
        }
        secondEvidence3250.forEach {
            drawPolyline3250(canvas3250, it.pointsLocal, secondPaint3250, false)
        }
        drawPolyline3250(canvas3250, filSeed3250, seedPaint3250, true)
        drawHeader3250(canvas3250, "$side3250 INPUT  FIRST=yellow SECOND=blue FIL seed=cyan px/mm=${fmt33250(pxmm3250)}")
        return bitmap3250
    }

    private fun renderOutput3250(gray3250: ByteArray, w3250: Int, h3250: Int, firstEvidence3250: List<EdgeMapPolylineDebug3250.Polyline3250>, secondEvidence3250: List<EdgeMapPolylineDebug3250.Polyline3250>, filSeed3250: List<PointF>, filAdjusted3250: List<PointF>, pairs3250: List<CorrespondencePair3250>, side3250: String, result3250: CorrespondenceResult3250): Bitmap {
        val bitmap3250 = grayBitmap3250(gray3250, w3250, h3250)
        val canvas3250 = Canvas(bitmap3250)
        val firstEvidencePaint3250 = strokePaint3250(Color.YELLOW, 2.0f)
        val secondEvidencePaint3250 = strokePaint3250(Color.rgb(80, 160, 255), 1.6f)
        val seedGhostPaint3250 = strokePaint3250(Color.argb(100, 0, 255, 255), 1.2f)
        val adjustedPaint3250 = strokePaint3250(Color.MAGENTA, 3.0f)
        val fil097Paint3250 = strokePaint3250(Color.CYAN, 2.0f)
        val movementPaint3250 = strokePaint3250(Color.WHITE, 1.1f)
        val firstPaint3250 = fillPaint3250(Color.GREEN)
        val secondPaint3250 = fillPaint3250(Color.rgb(80, 160, 255))
        val placedPassPaint3250 = fillPaint3250(Color.rgb(0, 255, 80))
        val placedFailPaint3250 = fillPaint3250(Color.RED)
        val placedCandidate3250 =
            result3250.placedFilValidation3250
                .candidatePtsLocal3250
                .takeIf {
                    it.size == filSeed3250.size
                }
                ?: filAdjusted3250

        firstEvidence3250.forEach {
            drawPolyline3250(canvas3250, it.pointsLocal, firstEvidencePaint3250, false)
        }
        secondEvidence3250.forEach {
            drawPolyline3250(canvas3250, it.pointsLocal, secondEvidencePaint3250, false)
        }
        drawPolyline3250(canvas3250, filSeed3250, seedGhostPaint3250, true)
        if (filSeed3250.size == placedCandidate3250.size) {
            val step3250 = max(1, filSeed3250.size / 48)
            filSeed3250.indices.step(step3250).forEach { index3250 ->
                val a3250 = filSeed3250[index3250]
                val b3250 = placedCandidate3250[index3250]
                canvas3250.drawLine(a3250.x, a3250.y, b3250.x, b3250.y, movementPaint3250)
            }
        }
        pairs3250.forEach { pair3250 ->
            val paint3250 = if (pair3250.debugTag3250.endsWith("first")) firstPaint3250 else secondPaint3250
            canvas3250.drawCircle(pair3250.greenPoint3250.x, pair3250.greenPoint3250.y, 2.3f, paint3250)
        }
        val labelPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f
            style = Paint.Style.FILL
            setShadowLayer(2f, 1f, 1f, Color.BLACK)
        }
        val labelStep3250 = max(1, pairs3250.size / 20)
        pairs3250.indices.step(labelStep3250).forEach { index3250 ->
            val pair3250 = pairs3250[index3250]
            canvas3250.drawText(
                "${fmt13250(pair3250.gapSignedPx3250)}px",
                pair3250.filPoint3250.x + 3f,
                pair3250.filPoint3250.y - 3f,
                labelPaint3250
            )
        }

        val fil0973250 =
            scaleClosedContour3250(
                points3250 = placedCandidate3250,
                scale3250 =
                    result3250.placedFilValidation3250
                        .innerScale3250
            )

        drawPolyline3250(
            canvas3250,
            fil0973250,
            fil097Paint3250,
            true
        )

        result3250.placedFilValidation3250.checks3250
            .forEach { check3250 ->
                canvas3250.drawCircle(
                    check3250.firstPoint3250.x,
                    check3250.firstPoint3250.y,
                    2.5f,
                    if (check3250.insideCorridor3250) {
                        placedPassPaint3250
                    } else {
                        placedFailPaint3250
                    }
                )
            }

        drawPolyline3250(
            canvas3250,
            placedCandidate3250,
            adjustedPaint3250,
            true
        )
        drawHeader3250(
            canvas3250,
            "$side3250 OUTPUT FIL_INNER=cyan FIL100=magenta " +
                    "FIRST pass=green fail=red " +
                    "dy=${fmt13250(result3250.dy3250)} " +
                    "rot=${fmt33250(result3250.rotDeg3250)} " +
                    "corridorMm=${fmt33250(result3250.placedFilValidation3250.maxCorridorMm3250)} " +
                    "support=" +
                    fmt33250(
                        result3250
                            .placedFilValidation3250
                            .supportFraction3250
                    )
        )
        return bitmap3250
    }

    private fun grayBitmap3250(gray3250: ByteArray, w3250: Int, h3250: Int): Bitmap {
        val bitmap3250 = createBitmap(w3250, h3250)
        val pixels3250 = IntArray(w3250 * h3250)
        pixels3250.indices.forEach { index3250 ->
            val value3250 = gray3250[index3250].toInt() and 0xFF
            pixels3250[index3250] = Color.rgb(value3250, value3250, value3250)
        }
        bitmap3250.setPixels(pixels3250, 0, w3250, 0, 0, w3250, h3250)
        return bitmap3250
    }

    private fun drawHeader3250(canvas3250: Canvas, text3250: String) {
        val paint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13f
            style = Paint.Style.FILL
            setShadowLayer(2f, 1f, 1f, Color.BLACK)
        }
        canvas3250.drawText(text3250, 8f, 18f, paint3250)
    }

    private fun filTangent3250(points3250: List<PointF>, index3250: Int): PointF {
        val n3250 = points3250.size
        val a3250 = points3250[(index3250 - 2 + n3250) % n3250]
        val b3250 = points3250[(index3250 + 2) % n3250]
        val dx3250 = b3250.x - a3250.x
        val dy3250 = b3250.y - a3250.y
        val length3250 = hypot(dx3250, dy3250)
        return if (length3250 > 1e-3f) {
            PointF(dx3250 / length3250, dy3250 / length3250)
        } else {
            PointF(0f, 0f)
        }
    }

    private fun polylineLength3250(points3250: List<PointF>): Float {
        var total3250 = 0f
        for (index3250 in 0 until points3250.lastIndex) {
            total3250 += hypot(points3250[index3250 + 1].x - points3250[index3250].x, points3250[index3250 + 1].y - points3250[index3250].y)
        }
        return total3250
    }

    private fun emptyResult3250(filBase3250: List<PointF>, observedCount3250: Int, reason3250: String): CorrespondenceResult3250 = CorrespondenceResult3250(valid3250 = false, ptsLocal3250 = filBase3250, pairs3250 = emptyList(), greenPts3250 = observedCount3250, filBasePts3250 = filBase3250.size, dx3250 = 0f, dy3250 = 0f, rotDeg3250 = 0f, scale3250 = 1f, coverage3250 = 0f, medianDist3250 = Float.NaN, p90Dist3250 = Float.NaN, signedMeanResidual3250 = 0f, signedMedianResidual3250 = 0f, insideRatio3250 = 0f, outsideRatio3250 = 0f, overshootRatio3250 = 0f, overshootPenalty3250 = 0f, outlierFrac3250 = 1f, score3250 = 0f, reason3250 = reason3250, scaleLocked3250 = true, usedForScale3250 = false, coverageOnly3250 = CorrespondencePose3250(0f, 0f, 0f, 1f, 0f, Float.NaN, Float.NaN, 0f))

    private fun drawPolyline3250(canvas3250: Canvas, points3250: List<PointF>, paint3250: Paint, close3250: Boolean) {
        if (points3250.size < 2) return
        for (index3250 in 0 until points3250.lastIndex) {
            val a3250 = points3250[index3250]
            val b3250 = points3250[index3250 + 1]
            canvas3250.drawLine(a3250.x, a3250.y, b3250.x, b3250.y, paint3250)
        }
        if (close3250) {
            val a3250 = points3250.last()
            val b3250 = points3250.first()
            canvas3250.drawLine(a3250.x, a3250.y, b3250.x, b3250.y, paint3250)
        }
    }

    private fun strokePaint3250(color3250: Int, width3250: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = color3250
        strokeWidth = width3250
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun fillPaint3250(color3250: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = color3250
        style = Paint.Style.FILL
    }

    private fun mean3250(values3250: List<Float>): Float {
        val finite3250 = values3250.filter {
            it.isFinite()
        }
        return if (finite3250.isEmpty()) Float.NaN else finite3250.sum() / finite3250.size.toFloat()
    }

    private fun median3250(
        values3250: Collection<Float>
    ): Float {
        val sorted3250 =
            values3250.filter {
                it.isFinite()
            }.sorted()

        if (sorted3250.isEmpty()) {
            return Float.NaN
        }

        val middle3250 = sorted3250.size / 2

        return if (sorted3250.size % 2 == 1) {
            sorted3250[middle3250]
        } else {
            (
                    sorted3250[middle3250 - 1] +
                            sorted3250[middle3250]
                    ) * 0.5f
        }
    }

    private inline fun ratio3250(
        values3250: Collection<Float>,
        predicate3250: (Float) -> Boolean
    ): Float {
        val finite3250 =
            values3250.filter {
                it.isFinite()
            }

        if (finite3250.isEmpty()) {
            return 0f
        }

        return finite3250.count(predicate3250).toFloat() /
                finite3250.size.toFloat()
    }

    private fun percentile3250(values3250: List<Float>, q3250: Float): Float {
        val sorted3250 = values3250.filter {
            it.isFinite()
        }.sorted()
        if (sorted3250.isEmpty()) return Float.NaN
        val position3250 = (sorted3250.lastIndex * q3250.coerceIn(0f, 1f)).toInt()
        return sorted3250[position3250]
    }

    private fun fmt13250(value3250: Float): String = if (value3250.isFinite()) {
        String.format(Locale.US, "%.1f", value3250)
    } else {
        "NaN"
    }

    private fun fmt33250(value3250: Float): String = if (value3250.isFinite()) {
        String.format(Locale.US, "%.3f", value3250)
    } else {
        "NaN"
    }
}
