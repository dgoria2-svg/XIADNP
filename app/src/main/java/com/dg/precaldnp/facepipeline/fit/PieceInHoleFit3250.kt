package com.dg.precaldnp.facepipeline.fit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.content.ContentValues
import android.provider.MediaStore
import android.util.Log
import com.dg.precaldnp.facepipeline.common.CommonHole3250
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.facepipeline.common.MetricAuthorityStatus3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import org.opencv.core.Rect as CvRect3250
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class PieceInHoleSeedPose3250(
    val dx3250: Float,
    val dy3250: Float,
    val rotDeg3250: Float,
    val scale3250: Float = 1f,
    val accepted3250: Boolean = true,
    val reason3250: String = "agws_seed",
    val filSeedLocal3250: List<PointF> = emptyList(),
    val windows3250: List<PieceAgwsWindowDebug3250> = emptyList(),
    val hits3250: List<PieceAgwsHitDebug3250> = emptyList(),
    val nasalHits3250: Int = 0,
    val temporalHits3250: Int = 0,
    val bottomHits3250: Int = 0,
    val topHits3250: Int = 0,
    val xGateNasalX3250: Float = Float.NaN,
    val xGateTemporalX3250: Float = Float.NaN,
    val midlineXLocal3250: Float = Float.NaN
)

data class PieceAgwsWindowDebug3250(
    val sector3250: String,
    val rect3250: RectF,
    val verticalScan3250: Boolean,
    val expectedSide3250: Float
)

data class PieceAgwsHitDebug3250(
    val sector3250: String,
    val point3250: PointF,
    val expected3250: PointF,
    val accepted3250: Boolean,
    val rejectReason3250: String
)

data class PieceInHoleFitInput3250(
    val ctx3250: Context? = null,
    val eye3250: DnpEyeLabel3250,
    val filPresentedLocal3250: List<PointF>,
    val agwsSeedPose3250: PieceInHoleSeedPose3250,
    val rimInput3250: CommonHole3250?,
    val officialEdgeU83250: ByteArray?,
    val anatomyHardMaskU83250: ByteArray? = null,
    val seedInjectionPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val periocularPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val protectedNasalFromAgws3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val holeEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val pupilLocal3250: PointF?,
    val grayRoiU83250: ByteArray? = null,
    val pxPerMmSeed3250: Float,
    val hboxMm3250: Float,
    val vboxMm3250: Float
)

data class PieceInHoleFitResult3250(
    val eye3250: DnpEyeLabel3250,
    val ptsLocal3250: List<PointF>,
    val bboxLocal3250: RectF,
    val dx3250: Float,
    val dy3250: Float,
    val rotDeg3250: Float,
    val scale3250: Float,
    val pxPerMm3250: Float,
    val coverage3250: Float,
    val medianDist3250: Float,
    val p90Dist3250: Float,
    val nasalSupport3250: Float,
    val temporalSupport3250: Float,
    val bottomSupport3250: Float,
    val topSupport3250: Float,
    val valid3250: Boolean,
    val metricValid3250: Boolean,
    val status3250: MetricAuthorityStatus3250,
    val reason3250: String
)

object PieceInHoleFit3250 {
    private const val TAG = "DnpFacePipeline3250"
    private const val SOURCE_3250 = "piece_in_hole_fit"
    private const val MAX_EVIDENCE_POINTS_3250 = 1400
    private const val MAX_FIL_SAMPLES_3250 = 160
    private const val HIT_DIST_PX_3250 = 12f
    private const val OBSERVED_BAND_PX_3250 = 12f
    private const val OBSERVED_CONTRADICTION_PX_3250 = 30f
    private const val OBSERVED_SECTOR_MIN_PTS_3250 = 6
    private const val GRID_CELL_PX_3250 = 8f

    fun run(input3250: PieceInHoleFitInput3250): PieceInHoleFitResult3250 {
        val eye3250 = input3250.eye3250
        val seed3250 = input3250.agwsSeedPose3250
        val seedBoxForProtection3250 = bbox3250(seed3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 })
        val seedInjectionCountsForProtection3250 =
            polySectorCounts3250(input3250.seedInjectionPolys3250, seedBoxForProtection3250, eye3250)
        val protectedNasalFromAgws3250 =
            (input3250.protectedNasalFromAgws3250 + buildProtectedNasalFromAgws3250(input3250, seedBoxForProtection3250))
                .distinctBy { poly3250 ->
                    val p3250 = poly3250.pointsLocal.firstOrNull()
                    "${p3250?.x?.roundToInt()}:${p3250?.y?.roundToInt()}:${poly3250.pointCount}"
                }
        val useProtectedNasal3250 =
            seed3250.nasalHits3250 > 0 && seedInjectionCountsForProtection3250.nasalPts3250 > 0
        val evidencePolys3250 =
            input3250.holeEvidencePolys3250 +
                input3250.evidencePolys3250 +
                protectedNasalFromAgws3250.takeIf { useProtectedNasal3250 }.orEmpty()
        val evidencePts3250 = downsample3250(
            evidencePolys3250.flatMap { it.pointsLocal }.filter { it.x.isFinite() && it.y.isFinite() },
            MAX_EVIDENCE_POINTS_3250
        )
        val inputPts3250 = evidencePts3250.size
        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_START3250[${eye3250.wireName3250}] " +
                "seedDx=${fmt13250(seed3250.dx3250)} seedDy=${fmt13250(seed3250.dy3250)} " +
                "seedRot=${fmt13250(seed3250.rotDeg3250)} seedScale=${fmt33250(seed3250.scale3250)} " +
                "pxmmSeed=${fmt33250(input3250.pxPerMmSeed3250)} inputPolys=${evidencePolys3250.size} inputPts=$inputPts3250 " +
                "protectedNasalFromAgws=${protectedNasalFromAgws3250.size} protectedApplied=$useProtectedNasal3250"
        )
        logAndDumpInputPolys3250(input3250, evidencePolys3250)
        logAndDumpSeed3250(input3250)

        if (input3250.filPresentedLocal3250.size < 8 || evidencePts3250.size < 8) {
            return invalidResult3250(
                input3250 = input3250,
                reason3250 = "insufficient_fil_or_evidence",
                pieceEvidencePolys3250 = evidencePolys3250,
                evidencePts3250 = inputPts3250
            )
        }

        val filSamples3250 = downsample3250(input3250.filPresentedLocal3250, MAX_FIL_SAMPLES_3250)
        val index3250 = EvidenceIndex3250(evidencePts3250)

        data class Scored3250(
            val candidate3250: PoseCandidate3250,
            val coverage3250: Float,
            val median3250: Float,
            val p903250: Float,
            val nasal3250: Float,
            val temporal3250: Float,
            val bottom3250: Float,
            val top3250: Float,
            val nasalErr3250: Float,
            val temporalErr3250: Float,
            val bottomErr3250: Float,
            val topErr3250: Float,
            val wallCrossPenalty3250: Float,
            val insideRatio3250: Float,
            val outsideRatio3250: Float,
            val score3250: Float
        )

        fun scoreCandidate3250(candidate3250: PoseCandidate3250): Scored3250 {
            val fitted3250 = transform3250(input3250.filPresentedLocal3250, candidate3250)
            val fittedSamples3250 = downsample3250(fitted3250, MAX_FIL_SAMPLES_3250)
            val fittedBox3250 = bbox3250(fitted3250) ?: RectF()
            val pairs3250 = fittedSamples3250.map { p3250 ->
                val nearest3250 = index3250.nearestPoint3250(p3250)
                PairDebug3250(
                    fil3250 = p3250,
                    evidence3250 = nearest3250,
                    dist3250 = nearest3250?.let { hypot(p3250.x - it.x, p3250.y - it.y) } ?: Float.POSITIVE_INFINITY,
                    sector3250 = sectorOfPoint3250(p3250, fittedBox3250, input3250.eye3250)
                )
            }
            val distances3250 = pairs3250.map { it.dist3250 }
            val coverage3250 = distances3250.count { it <= HIT_DIST_PX_3250 }.toFloat() /
                distances3250.size.coerceAtLeast(1).toFloat()
            val median3250 = percentile3250(distances3250, 0.50f)
            val p903250 = percentile3250(distances3250, 0.90f)
            val supports3250 = supports3250(fittedSamples3250, distances3250, fittedBox3250, input3250.eye3250)
            val sectorErr3250 = sectorErrorMedians3250(pairs3250)
            val wall3250 = WallStats3250(0f, 0f, 0f)
            val transformPenalty3250 =
                abs(candidate3250.dx3250 - seed3250.dx3250) * 0.0035f +
                    abs(candidate3250.dy3250 - seed3250.dy3250) * 0.0035f +
                    abs(candidate3250.rotDeg3250 - seed3250.rotDeg3250) * 0.020f +
                    abs(candidate3250.scale3250 - 1f) * 0.55f
            val supportBalance3250 =
                min(supports3250.nasal3250, supports3250.temporal3250) * 0.18f +
                    max(supports3250.bottom3250, supports3250.top3250) * 0.10f
            val score3250 =
                coverage3250 * 1.45f +
                    supportBalance3250 -
                    (median3250 / 24f).coerceIn(0f, 2f) * 0.34f -
                    (p903250 / 48f).coerceIn(0f, 2f) * 0.20f -
                    transformPenalty3250
            return Scored3250(
                candidate3250 = candidate3250,
                coverage3250 = coverage3250,
                median3250 = median3250,
                p903250 = p903250,
                nasal3250 = supports3250.nasal3250,
                temporal3250 = supports3250.temporal3250,
                bottom3250 = supports3250.bottom3250,
                top3250 = supports3250.top3250,
                nasalErr3250 = sectorErr3250.nasal3250,
                temporalErr3250 = sectorErr3250.temporal3250,
                bottomErr3250 = sectorErr3250.bottom3250,
                topErr3250 = sectorErr3250.top3250,
                wallCrossPenalty3250 = wall3250.wallCrossPenalty3250,
                insideRatio3250 = wall3250.insideRatio3250,
                outsideRatio3250 = wall3250.outsideRatio3250,
                score3250 = score3250
            )
        }

        fun candidatesAround3250(
            center3250: PoseCandidate3250,
            dxValues3250: FloatArray,
            dyValues3250: FloatArray,
            rotValues3250: FloatArray,
            scaleValues3250: FloatArray
        ): Sequence<PoseCandidate3250> = sequence {
            dxValues3250.forEach { dxDelta3250 ->
                dyValues3250.forEach { dyDelta3250 ->
                    rotValues3250.forEach { rotDelta3250 ->
                        scaleValues3250.forEach {
                            val scale3250 = 1.000f
                            yield(
                                PoseCandidate3250(
                                    dx3250 = center3250.dx3250 + dxDelta3250,
                                    dy3250 = center3250.dy3250 + dyDelta3250,
                                    rotDeg3250 = center3250.rotDeg3250 + rotDelta3250,
                                    scale3250 = scale3250
                                )
                            )
                        }
                    }
                }
            }
        }

        val seedCandidate3250 = PoseCandidate3250(
            dx3250 = seed3250.dx3250.takeIf { it.isFinite() } ?: 0f,
            dy3250 = seed3250.dy3250.takeIf { it.isFinite() } ?: 0f,
            rotDeg3250 = seed3250.rotDeg3250.takeIf { it.isFinite() } ?: 0f,
            scale3250 = 1.000f
        )
        var best3250: Scored3250? = null
        fun keepIfBest3250(scored3250: Scored3250) {
            val current3250 = best3250
            if (current3250 == null || scored3250.score3250 > current3250.score3250) {
                best3250 = scored3250
            }
        }
        val coarse3250 = candidatesAround3250(
            center3250 = seedCandidate3250.copy(scale3250 = 1f),
            dxValues3250 = range3250(-32f, 32f, 4f),
            dyValues3250 = range3250(-24f, 24f, 4f),
            rotValues3250 = floatArrayOf(-2f, -1f, 0f, 1f, 2f),
            scaleValues3250 = floatArrayOf(0f)
        )
        coarse3250.forEach { candidate3250 ->
            val scored3250 = scoreCandidate3250(candidate3250)
            keepIfBest3250(scored3250)
        }

        val coarseBest3250 = best3250
        if (coarseBest3250 != null) {
            val fineCenter3250 = coarseBest3250.candidate3250
            candidatesAround3250(
                center3250 = fineCenter3250,
                dxValues3250 = range3250(-4f, 4f, 1f),
                dyValues3250 = range3250(-4f, 4f, 1f),
                rotValues3250 = range3250(-0.75f, 0.75f, 0.25f),
                scaleValues3250 = floatArrayOf(0f)
            ).forEach { candidate3250 ->
                val scored3250 = scoreCandidate3250(candidate3250)
                keepIfBest3250(scored3250)
            }
        }

        var bestFinal3250 = best3250 ?: scoreCandidate3250(seedCandidate3250)
        val poseBaseCandidate3250 = bestFinal3250.candidate3250.copy(scale3250 = 1.000f)
        val observedPts3250 = observedUsefulPoints3250(evidencePolys3250, input3250)
        val observedBase3250 = scoreObservedCandidate3250(input3250, observedPts3250, poseBaseCandidate3250)
        var observedSelected3250 = observedBase3250
        for (scale3250 in range3250(1.000f, 1.040f, 0.005f)) {
            val candidate3250 = poseBaseCandidate3250.copy(scale3250 = scale3250)
            val observed3250 = scoreObservedCandidate3250(input3250, observedPts3250, candidate3250)
            val clearImprove3250 =
                observed3250.observedCoverage3250 > observedSelected3250.observedCoverage3250 + 0.0001f
            val p90NotWorse3250 =
                !observedSelected3250.observedP903250.isFinite() ||
                    !observed3250.observedP903250.isFinite() ||
                    observed3250.observedP903250 <= observedSelected3250.observedP903250 + 8.0f
            val selected3250 =
                scale3250 == 1.000f ||
                    (clearImprove3250 && p90NotWorse3250)
            Log.d(
                TAG,
                "PIECE_FINAL_SCALE_PROBE3250[${eye3250.wireName3250}] " +
                    "scale=${fmt33250(scale3250)} observedCoverage=${fmt33250(observed3250.observedCoverage3250)} " +
                    "observedMedian=${fmt13250(observed3250.observedMedian3250)} observedP90=${fmt13250(observed3250.observedP903250)} " +
                    "contradictions=${observed3250.contradictionPts3250} outerOrFramePts=${observed3250.outerOrFramePts3250} " +
                    "nasal=${observed3250.nasal3250.state3250} " +
                    "temporal=${observed3250.temporal3250.state3250} top=${observed3250.top3250.state3250} " +
                    "bottom=${observed3250.bottom3250.state3250} selected=$selected3250 " +
                    "reason=${if (scale3250 == 1.000f) "baseline_scale_1" else if (selected3250) "global_coverage_improved" else "not_selected"}"
            )
            if (selected3250 && scale3250 > 1.000f) {
                observedSelected3250 = observed3250
            }
        }
        val c3250 = observedSelected3250.candidate3250
        bestFinal3250 = scoreCandidate3250(c3250)
        val scaleEvidenceOk3250 = true
        val scaleSuggested3250 = c3250.scale3250
        val scaleApplied3250 = c3250.scale3250
        val scaleGuardReason3250 = "observed_to_fil_final_scale_probe"
        val fittedLocal3250 = transform3250(input3250.filPresentedLocal3250, c3250)
        val bbox3250 = bbox3250(fittedLocal3250) ?: RectF()
        logGreenRedScaleAudit3250(
            eye3250 = eye3250,
            stage3250 = "piece_in_hole_corrected",
            scaleSuggested3250 = scaleSuggested3250,
            scaleApplied3250 = c3250.scale3250,
            bboxBefore3250 = bbox3250(input3250.filPresentedLocal3250),
            bboxAfter3250 = bbox3250,
            reason3250 = scaleGuardReason3250
        )
        val pxPerMmFromScale3250 =
            input3250.pxPerMmSeed3250.takeIf { it.isFinite() && it > 1e-6f }?.let { it * c3250.scale3250 }
        val pxPerMmFromWidth3250 =
            bbox3250.width()
                .takeIf { it.isFinite() && it > 1f && input3250.hboxMm3250.isFinite() && input3250.hboxMm3250 > 1f }
                ?.let { it / input3250.hboxMm3250 }
        val pxmm3250 = pxPerMmFromScale3250 ?: pxPerMmFromWidth3250 ?: Float.NaN
        val pupilOk3250 = input3250.pupilLocal3250?.let { it.x.isFinite() && it.y.isFinite() } == true
        logObservedScore3250(input3250.eye3250, observedSelected3250)
        val drawableFit3250 =
            fittedLocal3250.size >= 8 &&
                observedSelected3250.observedUsefulPts3250 >= 8 &&
                observedSelected3250.observedCoverage3250 >= 0.25f &&
                observedSelected3250.observedMedian3250 <= 32f &&
                observedSelected3250.observedP903250 <= 70f
        val estimatedFit3250 =
            drawableFit3250 &&
                observedSelected3250.observedCoverage3250 < 0.70f &&
                pupilOk3250
        val scaleAtMax3250 = c3250.scale3250 >= 1.0395f
        val officialFitOk3250 =
            drawableFit3250 &&
                scaleEvidenceOk3250 &&
                pxmm3250.isFinite() &&
                pxmm3250 > 1e-6f &&
                observedSelected3250.observedCoverage3250 >= 0.70f &&
                pupilOk3250
        val metricValid3250 = officialFitOk3250
        val status3250 = when {
            officialFitOk3250 -> MetricAuthorityStatus3250.OFFICIAL_VALID
            estimatedFit3250 -> MetricAuthorityStatus3250.ESTIMATED
            drawableFit3250 -> MetricAuthorityStatus3250.DEBUG_ONLY
            else -> MetricAuthorityStatus3250.INVALID_PHYSICAL
        }
        val reason3250 = when {
            officialFitOk3250 -> "ok_piece_in_hole_fit"
            !pupilOk3250 -> "no_pupil_landmark"
            !scaleEvidenceOk3250 -> "scale_evidence_insufficient_locked_1"
            observedSelected3250.observedCoverage3250 < 0.70f -> "estimated_observed_coverage_below_official"
            !drawableFit3250 -> "invalid_physical_piece_in_hole_fit"
            else -> "estimated_piece_in_hole_fit"
        }
        logAndDumpNasalTransfer3250(input3250, evidencePolys3250, c3250)
        dumpCorrected3250(input3250, c3250)

        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_SEARCH3250[${eye3250.wireName3250}] " +
                "coarseDxRange=-32..32 coarseDyRange=-24..24 rotRange=-2..2 scaleRange=1.000..1.000 " +
                "finalScaleProbe=1.000..1.040 " +
                "bestDx=${fmt13250(c3250.dx3250)} bestDy=${fmt13250(c3250.dy3250)} " +
                "bestRot=${fmt13250(c3250.rotDeg3250)} bestScale=${fmt33250(c3250.scale3250)} " +
                "coverage=${fmt33250(observedSelected3250.observedCoverage3250)} median=${fmt13250(observedSelected3250.observedMedian3250)} " +
                "p90=${fmt13250(observedSelected3250.observedP903250)} reason=$reason3250"
        )
        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_RESULT3250[${eye3250.wireName3250}] " +
                "dx=${fmt13250(c3250.dx3250)} dy=${fmt13250(c3250.dy3250)} " +
                "rot=${fmt13250(c3250.rotDeg3250)} scale=${fmt33250(c3250.scale3250)} " +
                "pxmm=${fmt33250(pxmm3250)} coverage=${fmt33250(observedSelected3250.observedCoverage3250)} " +
                "median=${fmt13250(observedSelected3250.observedMedian3250)} p90=${fmt13250(observedSelected3250.observedP903250)} " +
                "nasalSupport=${fmt33250(observedSelected3250.nasal3250.coverage3250)} temporalSupport=${fmt33250(observedSelected3250.temporal3250.coverage3250)} " +
                "bottomSupport=${fmt33250(observedSelected3250.bottom3250.coverage3250)} topSupport=${fmt33250(observedSelected3250.top3250.coverage3250)} " +
                "valid=$drawableFit3250 metricValid=$metricValid3250 status=$status3250 reason=$reason3250"
        )
        Log.d(
            TAG,
            "PIECE_OFFICIAL_VALIDATION3250[${eye3250.wireName3250}] " +
                "coverageOk=${observedSelected3250.observedCoverage3250 >= 0.70f} coverageThreshold=0.700 " +
                "p90Debug=${fmt13250(observedSelected3250.observedP903250)} " +
                "nasalState=${observedSelected3250.nasal3250.state3250} " +
                "temporalState=${observedSelected3250.temporal3250.state3250} " +
                "bottomState=${observedSelected3250.bottom3250.state3250} topState=${observedSelected3250.top3250.state3250} " +
                "scaleAtMax=$scaleAtMax3250 sectorsDebugOnly=true " +
                "official=$officialFitOk3250 metricValid=$metricValid3250 reason=$reason3250"
        )
        return PieceInHoleFitResult3250(
            eye3250 = eye3250,
            ptsLocal3250 = fittedLocal3250,
            bboxLocal3250 = bbox3250,
            dx3250 = c3250.dx3250,
            dy3250 = c3250.dy3250,
            rotDeg3250 = c3250.rotDeg3250,
            scale3250 = c3250.scale3250,
            pxPerMm3250 = pxmm3250,
            coverage3250 = observedSelected3250.observedCoverage3250,
            medianDist3250 = observedSelected3250.observedMedian3250,
            p90Dist3250 = observedSelected3250.observedP903250,
            nasalSupport3250 = observedSelected3250.nasal3250.coverage3250,
            temporalSupport3250 = observedSelected3250.temporal3250.coverage3250,
            bottomSupport3250 = observedSelected3250.bottom3250.coverage3250,
            topSupport3250 = observedSelected3250.top3250.coverage3250,
            valid3250 = drawableFit3250,
            metricValid3250 = metricValid3250,
            status3250 = status3250,
            reason3250 = reason3250
        )
    }

    private fun invalidResult3250(
        input3250: PieceInHoleFitInput3250,
        reason3250: String,
        pieceEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        evidencePts3250: Int
    ): PieceInHoleFitResult3250 {
        val seed3250 = input3250.agwsSeedPose3250
        val candidate3250 = PoseCandidate3250(
            dx3250 = seed3250.dx3250.takeIf { it.isFinite() } ?: 0f,
            dy3250 = seed3250.dy3250.takeIf { it.isFinite() } ?: 0f,
            rotDeg3250 = seed3250.rotDeg3250.takeIf { it.isFinite() } ?: 0f,
            scale3250 = 1f
        )
        val pts3250 = transform3250(input3250.filPresentedLocal3250, candidate3250)
        val box3250 = bbox3250(pts3250) ?: RectF()
        logGreenRedScaleAudit3250(
            eye3250 = input3250.eye3250,
            stage3250 = "piece_in_hole_corrected_invalid",
            scaleSuggested3250 = candidate3250.scale3250,
            scaleApplied3250 = candidate3250.scale3250,
            bboxBefore3250 = bbox3250(input3250.filPresentedLocal3250),
            bboxAfter3250 = box3250,
            reason3250 = reason3250
        )
        logAndDumpNasalTransfer3250(input3250, pieceEvidencePolys3250, candidate3250)
        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_SEARCH3250[${input3250.eye3250.wireName3250}] " +
                "coarseDxRange=-32..32 coarseDyRange=-24..24 rotRange=-2..2 scaleRange=1.000..1.000 " +
                "finalScaleProbe=not_run " +
                "bestDx=${fmt13250(candidate3250.dx3250)} bestDy=${fmt13250(candidate3250.dy3250)} " +
                "bestRot=${fmt13250(candidate3250.rotDeg3250)} bestScale=1.000 coverage=0.000 median=NaN p90=NaN reason=$reason3250"
        )
        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_RESULT3250[${input3250.eye3250.wireName3250}] " +
                "dx=${fmt13250(candidate3250.dx3250)} dy=${fmt13250(candidate3250.dy3250)} " +
                "rot=${fmt13250(candidate3250.rotDeg3250)} scale=1.000 pxmm=NaN coverage=0.000 median=NaN p90=NaN " +
                "nasalSupport=0.000 temporalSupport=0.000 bottomSupport=0.000 topSupport=0.000 " +
                "valid=false metricValid=false status=${MetricAuthorityStatus3250.INVALID_PHYSICAL} " +
                "reason=${reason3250}_polys=${pieceEvidencePolys3250.size}_pts=${evidencePts3250}"
        )
        return PieceInHoleFitResult3250(
            eye3250 = input3250.eye3250,
            ptsLocal3250 = pts3250,
            bboxLocal3250 = box3250,
            dx3250 = candidate3250.dx3250,
            dy3250 = candidate3250.dy3250,
            rotDeg3250 = candidate3250.rotDeg3250,
            scale3250 = 1f,
            pxPerMm3250 = Float.NaN,
            coverage3250 = 0f,
            medianDist3250 = Float.NaN,
            p90Dist3250 = Float.NaN,
            nasalSupport3250 = 0f,
            temporalSupport3250 = 0f,
            bottomSupport3250 = 0f,
            topSupport3250 = 0f,
            valid3250 = false,
            metricValid3250 = false,
            status3250 = MetricAuthorityStatus3250.INVALID_PHYSICAL,
            reason3250 = reason3250
        )
    }

    private data class PoseCandidate3250(
        val dx3250: Float,
        val dy3250: Float,
        val rotDeg3250: Float,
        val scale3250: Float
    )

    private data class Supports3250(
        val nasal3250: Float,
        val temporal3250: Float,
        val bottom3250: Float,
        val top3250: Float
    )

    private data class SectorFloat3250(
        val nasal3250: Float,
        val temporal3250: Float,
        val bottom3250: Float,
        val top3250: Float
    )

    private data class WallStats3250(
        val wallCrossPenalty3250: Float,
        val insideRatio3250: Float,
        val outsideRatio3250: Float
    )

    private data class PairDebug3250(
        val fil3250: PointF,
        val evidence3250: PointF?,
        val dist3250: Float,
        val sector3250: String
    )

    private enum class ObservedSectorState3250 {
        NOT_OBSERVED,
        OBSERVED_OK,
        OBSERVED_WEAK,
        CONTRADICTS_FIL
    }

    private data class ObservedSectorScore3250(
        val sector3250: String,
        val state3250: ObservedSectorState3250,
        val observedPts3250: Int,
        val coveredPts3250: Int,
        val contradictionPts3250: Int,
        val contradictionRatio3250: Float,
        val outerOrFramePts3250: Int,
        val coverage3250: Float,
        val median3250: Float,
        val p903250: Float
    )

    private data class ObservedScore3250(
        val candidate3250: PoseCandidate3250,
        val observedUsefulPts3250: Int,
        val observedCoveredPts3250: Int,
        val contradictionPts3250: Int,
        val outerOrFramePts3250: Int,
        val observedCoverage3250: Float,
        val observedMedian3250: Float,
        val observedP903250: Float,
        val nasal3250: ObservedSectorScore3250,
        val temporal3250: ObservedSectorScore3250,
        val bottom3250: ObservedSectorScore3250,
        val top3250: ObservedSectorScore3250
    )

    private enum class ObservedPointClass3250 {
        INNER_CANDIDATE,
        OUTER_OR_FRAME_BODY
    }

    private data class ObservedPointEval3250(
        val sector3250: String,
        val dist3250: Float,
        val class3250: ObservedPointClass3250
    )

    private fun observedUsefulPoints3250(
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        input3250: PieceInHoleFitInput3250
    ): List<PointF> {
        val pts3250 = ArrayList<PointF>()
        evidencePolys3250.forEach { poly3250 ->
            poly3250.pointsLocal.forEach { p3250 ->
                if (!p3250.x.isFinite() || !p3250.y.isFinite()) return@forEach
                if (hardMaskHit3250(input3250, p3250)) return@forEach
                pts3250 += p3250
            }
        }
        return downsample3250(pts3250, MAX_EVIDENCE_POINTS_3250)
    }

    private fun scoreObservedCandidate3250(
        input3250: PieceInHoleFitInput3250,
        observedPts3250: List<PointF>,
        candidate3250: PoseCandidate3250
    ): ObservedScore3250 {
        val fitted3250 = transform3250(input3250.filPresentedLocal3250, candidate3250)
        val fittedBox3250 = bbox3250(fitted3250)
        val fittedSamples3250 = downsample3250(fitted3250, MAX_FIL_SAMPLES_3250)
        val fittedIndex3250 = EvidenceIndex3250(fittedSamples3250)
        val evals3250 = observedPts3250.map { p3250 ->
            val sector3250 = sectorOfPoint3250(p3250, fittedBox3250, input3250.eye3250)
            val dist3250 = fittedIndex3250.nearest3250(p3250)
            ObservedPointEval3250(
                sector3250 = sector3250,
                dist3250 = dist3250,
                class3250 = if (
                    isOuterOrFrameBody3250(
                        p3250 = p3250,
                        sector3250 = sector3250,
                        dist3250 = dist3250,
                        fittedBox3250 = fittedBox3250,
                        fittedPts3250 = fitted3250,
                        eye3250 = input3250.eye3250
                    )
                ) {
                    ObservedPointClass3250.OUTER_OR_FRAME_BODY
                } else {
                    ObservedPointClass3250.INNER_CANDIDATE
                }
            )
        }
        val usefulEvals3250 = evals3250.filter { it.class3250 == ObservedPointClass3250.INNER_CANDIDATE }
        val dists3250 = usefulEvals3250.map { it.dist3250 }
        val covered3250 = dists3250.count { it <= OBSERVED_BAND_PX_3250 }
        val nasal3250 = observedSectorScore3250("NASAL", usefulEvals3250, evals3250)
        val temporal3250 = observedSectorScore3250("TEMPORAL", usefulEvals3250, evals3250)
        val bottom3250 = observedSectorScore3250("BOTTOM", usefulEvals3250, evals3250)
        val top3250 = observedSectorScore3250("TOP", usefulEvals3250, evals3250)
        val contradictionPts3250 =
            nasal3250.contradictionPts3250 +
                temporal3250.contradictionPts3250 +
                bottom3250.contradictionPts3250 +
                top3250.contradictionPts3250
        return ObservedScore3250(
            candidate3250 = candidate3250,
            observedUsefulPts3250 = usefulEvals3250.size,
            observedCoveredPts3250 = covered3250,
            contradictionPts3250 = contradictionPts3250,
            outerOrFramePts3250 = evals3250.size - usefulEvals3250.size,
            observedCoverage3250 = covered3250.toFloat() / usefulEvals3250.size.coerceAtLeast(1).toFloat(),
            observedMedian3250 = percentile3250(dists3250, 0.50f),
            observedP903250 = percentile3250(dists3250, 0.90f),
            nasal3250 = nasal3250,
            temporal3250 = temporal3250,
            bottom3250 = bottom3250,
            top3250 = top3250
        )
    }

    private fun observedSectorScore3250(
        sector3250: String,
        evals3250: List<ObservedPointEval3250>,
        allEvals3250: List<ObservedPointEval3250>
    ): ObservedSectorScore3250 {
        val sectorEvals3250 = evals3250.filter { it.sector3250 == sector3250 }
        val outerOrFramePts3250 = allEvals3250.count {
            it.sector3250 == sector3250 && it.class3250 == ObservedPointClass3250.OUTER_OR_FRAME_BODY
        }
        if (sectorEvals3250.size < OBSERVED_SECTOR_MIN_PTS_3250) {
            return ObservedSectorScore3250(
                sector3250 = sector3250,
                state3250 = ObservedSectorState3250.NOT_OBSERVED,
                observedPts3250 = sectorEvals3250.size,
                coveredPts3250 = sectorEvals3250.count { it.dist3250 <= OBSERVED_BAND_PX_3250 },
                contradictionPts3250 = 0,
                contradictionRatio3250 = 0f,
                outerOrFramePts3250 = outerOrFramePts3250,
                coverage3250 = Float.NaN,
                median3250 = percentile3250(sectorEvals3250.map { it.dist3250 }, 0.50f),
                p903250 = percentile3250(sectorEvals3250.map { it.dist3250 }, 0.90f)
            )
        }
        val dists3250 = sectorEvals3250.map { it.dist3250 }
        val covered3250 = dists3250.count { it <= OBSERVED_BAND_PX_3250 }
        val contradiction3250 = dists3250.count { it > OBSERVED_CONTRADICTION_PX_3250 }
        val coverage3250 = covered3250.toFloat() / sectorEvals3250.size.toFloat()
        val median3250 = percentile3250(dists3250, 0.50f)
        val p903250 = percentile3250(dists3250, 0.90f)
        val contradictionRatio3250 = contradiction3250.toFloat() / sectorEvals3250.size.toFloat()
        val severeContradiction3250 =
            contradictionRatio3250 >= 0.20f ||
                (contradictionRatio3250 > 0.15f && coverage3250 < 0.75f)
        val state3250 = when {
            severeContradiction3250 -> ObservedSectorState3250.CONTRADICTS_FIL
            coverage3250 >= 0.75f && contradictionRatio3250 < 0.10f -> ObservedSectorState3250.OBSERVED_OK
            coverage3250 >= 0.55f && p903250 <= 24f -> ObservedSectorState3250.OBSERVED_OK
            else -> ObservedSectorState3250.OBSERVED_WEAK
        }
        return ObservedSectorScore3250(
            sector3250 = sector3250,
            state3250 = state3250,
            observedPts3250 = sectorEvals3250.size,
            coveredPts3250 = covered3250,
            contradictionPts3250 = contradiction3250,
            contradictionRatio3250 = contradictionRatio3250,
            outerOrFramePts3250 = outerOrFramePts3250,
            coverage3250 = coverage3250,
            median3250 = median3250,
            p903250 = p903250
        )
    }

    private fun isOuterOrFrameBody3250(
        p3250: PointF,
        sector3250: String,
        dist3250: Float,
        fittedBox3250: RectF?,
        fittedPts3250: List<PointF>,
        eye3250: DnpEyeLabel3250
    ): Boolean {
        val box3250 = fittedBox3250 ?: return false
        if (!dist3250.isFinite() || dist3250 <= OBSERVED_BAND_PX_3250) return false
        val insideFil3250 = pointInPolygon3250(p3250, fittedPts3250)
        if (insideFil3250) return false

        val cx3250 = box3250.centerX()
        val cy3250 = box3250.centerY()
        val xMargin3250 = max(8f, box3250.width() * 0.025f)
        val yMargin3250 = max(8f, box3250.height() * 0.030f)
        val lateralBand3250 = abs(p3250.y - cy3250) <= box3250.height() * 0.62f
        val verticalBand3250 = abs(p3250.x - cx3250) <= box3250.width() * 0.62f
        val outwardLateral3250 = when (sector3250) {
            "NASAL" -> if (eye3250 == DnpEyeLabel3250.OD) p3250.x >= box3250.right - xMargin3250 else p3250.x <= box3250.left + xMargin3250
            "TEMPORAL" -> if (eye3250 == DnpEyeLabel3250.OD) p3250.x <= box3250.left + xMargin3250 else p3250.x >= box3250.right - xMargin3250
            else -> false
        }
        val outwardVertical3250 = when (sector3250) {
            "TOP" -> p3250.y <= box3250.top + yMargin3250
            "BOTTOM" -> p3250.y >= box3250.bottom - yMargin3250
            else -> false
        }
        return (outwardLateral3250 && lateralBand3250) || (outwardVertical3250 && verticalBand3250)
    }

    private fun pointInPolygon3250(p3250: PointF, poly3250: List<PointF>): Boolean {
        if (poly3250.size < 3) return false
        var inside3250 = false
        var j3250 = poly3250.lastIndex
        for (i3250 in poly3250.indices) {
            val a3250 = poly3250[i3250]
            val b3250 = poly3250[j3250]
            val crosses3250 =
                (a3250.y > p3250.y) != (b3250.y > p3250.y) &&
                    p3250.x < (b3250.x - a3250.x) * (p3250.y - a3250.y) / ((b3250.y - a3250.y).takeIf { abs(it) > 1e-6f } ?: 1e-6f) + a3250.x
            if (crosses3250) inside3250 = !inside3250
            j3250 = i3250
        }
        return inside3250
    }

    private fun logObservedScore3250(
        eye3250: DnpEyeLabel3250,
        observed3250: ObservedScore3250
    ) {
        Log.d(
            TAG,
            "PIECE_OBSERVED_SCORE3250[${eye3250.wireName3250}] " +
                "usefulPts=${observed3250.observedUsefulPts3250} coveredPts=${observed3250.observedCoveredPts3250} " +
                "observedCoverage=${fmt33250(observed3250.observedCoverage3250)} " +
                "observedMedian=${fmt13250(observed3250.observedMedian3250)} observedP90=${fmt13250(observed3250.observedP903250)} " +
                "contradictions=${observed3250.contradictionPts3250} outerOrFramePts=${observed3250.outerOrFramePts3250} " +
                "scale=${fmt33250(observed3250.candidate3250.scale3250)} " +
                "reason=observed_green_to_fil"
        )
        listOf(observed3250.nasal3250, observed3250.temporal3250, observed3250.top3250, observed3250.bottom3250)
            .forEach { sector3250 ->
                Log.d(
                    TAG,
                    "PIECE_OBSERVED_SECTOR3250[${eye3250.wireName3250}] " +
                        "sector=${sector3250.sector3250} state=${sector3250.state3250} " +
                        "observedPts=${sector3250.observedPts3250} coveredPts=${sector3250.coveredPts3250} " +
                        "coverage=${fmt33250(sector3250.coverage3250)} median=${fmt13250(sector3250.median3250)} " +
                        "p90=${fmt13250(sector3250.p903250)} contradictions=${sector3250.contradictionPts3250} " +
                        "contradictionRatio=${fmt33250(sector3250.contradictionRatio3250)} " +
                        "outerOrFramePts=${sector3250.outerOrFramePts3250}"
                )
            }
    }

    private fun logAndDumpInputPolys3250(
        input3250: PieceInHoleFitInput3250,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ) {
        val filBox3250 = bbox3250(input3250.agwsSeedPose3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 })
        val counts3250 = polySectorCounts3250(evidencePolys3250, filBox3250, input3250.eye3250)
        Log.d(
            TAG,
            "PIECE_INPUT_POLYS3250[${input3250.eye3250.wireName3250}] " +
                "inputPolys=${evidencePolys3250.size} inputPts=${evidencePolys3250.sumOf { it.pointsLocal.size }} " +
                "nasalPolys=${counts3250.nasalPolys3250} temporalPolys=${counts3250.temporalPolys3250} " +
                "bottomPolys=${counts3250.bottomPolys3250} topPolys=${counts3250.topPolys3250} rejectedPolys=0 " +
                "nasalPts=${counts3250.nasalPts3250} temporalPts=${counts3250.temporalPts3250} " +
                "bottomPts=${counts3250.bottomPts3250} topPts=${counts3250.topPts3250}"
        )
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        drawPolysBySector3250(c3250, evidencePolys3250, filBox3250, input3250.eye3250)
        drawPolyline3250(c3250, input3250.agwsSeedPose3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 }, Color.CYAN, 2.2f)
        saveDebug3250(input3250.ctx3250, bmp3250, "PIECE_INPUT_POLYS3250_${input3250.eye3250.wireName3250}")
    }

    private fun logAndDumpSeed3250(input3250: PieceInHoleFitInput3250) {
        val seed3250 = input3250.agwsSeedPose3250
        val seedFil3250 = seed3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 }
        Log.d(
            TAG,
            "PIECE_SEED_OUTPUT3250[${input3250.eye3250.wireName3250}] " +
                "seedDx=${fmt13250(seed3250.dx3250)} seedDy=${fmt13250(seed3250.dy3250)} " +
                "seedRot=${fmt13250(seed3250.rotDeg3250)} seedScale=${fmt33250(seed3250.scale3250)} " +
                "xGateAccepted=${seed3250.accepted3250} xGateNasalX=${fmt13250(seed3250.xGateNasalX3250)} " +
                "xGateTemporalX=${fmt13250(seed3250.xGateTemporalX3250)} nasalHits=${seed3250.nasalHits3250} " +
                "temporalHits=${seed3250.temporalHits3250} bottomHits=${seed3250.bottomHits3250} " +
                "topHits=${seed3250.topHits3250} reason=${seed3250.reason3250}"
        )
        logGreenRedScaleAudit3250(
            eye3250 = input3250.eye3250,
            stage3250 = "piece_seed_output",
            scaleSuggested3250 = seed3250.scale3250,
            scaleApplied3250 = seed3250.scale3250.coerceAtLeast(1.000f),
            bboxBefore3250 = bbox3250(input3250.filPresentedLocal3250),
            bboxAfter3250 = bbox3250(seedFil3250),
            reason3250 = "piece_seed_output_compares_presented_cyan_to_agws_seed_yellow"
        )
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        drawPolyline3250(c3250, input3250.filPresentedLocal3250, Color.CYAN, 2.0f)
        drawPolyline3250(c3250, seedFil3250, Color.YELLOW, 2.8f)
        drawAgwsWindows3250(c3250, seed3250.windows3250)
        drawAgwsHits3250(c3250, seed3250.hits3250)
        drawPupilAndDirections3250(c3250, input3250)
        saveDebug3250(input3250.ctx3250, bmp3250, "PIECE_SEED_OUTPUT3250_${input3250.eye3250.wireName3250}")
    }

    private fun dumpCorrected3250(
        input3250: PieceInHoleFitInput3250,
        candidate3250: PoseCandidate3250
    ) {
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        val evidence3250 = input3250.holeEvidencePolys3250 + input3250.evidencePolys3250
        val finalPts3250 = transform3250(input3250.filPresentedLocal3250, candidate3250)
        drawPolysBySector3250(c3250, evidence3250, bbox3250(finalPts3250), input3250.eye3250)
        drawPolyline3250(c3250, input3250.agwsSeedPose3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 }, Color.rgb(0, 120, 255), 2.2f)
        drawPolyline3250(c3250, finalPts3250, Color.RED, 2.8f)
        saveDebug3250(input3250.ctx3250, bmp3250, "PIECE_IN_HOLE_CORRECTED3250_${input3250.eye3250.wireName3250}")
    }

    private fun logAndDumpNasalTransfer3250(
        input3250: PieceInHoleFitInput3250,
        pieceEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        candidate3250: PoseCandidate3250
    ) {
        val seedFil3250 = input3250.agwsSeedPose3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 }
        val seedBox3250 = bbox3250(seedFil3250)
        val seedInjectionCounts3250 =
            polySectorCounts3250(input3250.seedInjectionPolys3250, seedBox3250, input3250.eye3250)
        val periocularCounts3250 =
            polySectorCounts3250(input3250.periocularPolys3250, seedBox3250, input3250.eye3250)
        val pieceCounts3250 =
            polySectorCounts3250(pieceEvidencePolys3250, seedBox3250, input3250.eye3250)
        val agwsNasalPts3250 = input3250.agwsSeedPose3250.hits3250
            .filter { it.accepted3250 && it.sector3250 == "NASAL" }
            .map { it.point3250 }
            .filter { it.x.isFinite() && it.y.isFinite() }
        val pieceNasalPts3250 = nasalPoints3250(pieceEvidencePolys3250, seedBox3250, input3250.eye3250)
        val lostAgwsNasal3250 = agwsNasalPts3250.filter { p3250 ->
            nearestDistance3250(p3250, pieceNasalPts3250) > HIT_DIST_PX_3250
        }
        val lostAt3250 = when {
            seedInjectionCounts3250.nasalPts3250 <= 0 && agwsNasalPts3250.isNotEmpty() -> "seed_guided_injection"
            periocularCounts3250.nasalPts3250 < seedInjectionCounts3250.nasalPts3250 -> "periocular_killer"
            pieceCounts3250.nasalPts3250 < periocularCounts3250.nasalPts3250 -> "piece_role_classifier"
            lostAgwsNasal3250.isNotEmpty() -> "agws_to_piece_nearest_nasal_gap"
            else -> "none"
        }
        val reason3250 = when (lostAt3250) {
            "seed_guided_injection" -> "agws_nasal_hits_not_represented_after_seed_guided_injection"
            "periocular_killer" -> "nasal_points_dropped_by_periocular_filter"
            "piece_role_classifier" -> "nasal_points_reclassified_or_missing_in_piece_input"
            "agws_to_piece_nearest_nasal_gap" -> "agws_nasal_hits_without_piece_nasal_neighbor"
            else -> "nasal_transfer_preserved"
        }
        Log.d(
            TAG,
            "PIECE_NASAL_TRANSFER3250[${input3250.eye3250.wireName3250}] " +
                "agwsNasalHits=${input3250.agwsSeedPose3250.nasalHits3250} " +
                "agwsNasalPts=${agwsNasalPts3250.size} " +
                "afterSeedInjectionNasalPolys=${seedInjectionCounts3250.nasalPolys3250} " +
                "afterSeedInjectionNasalPts=${seedInjectionCounts3250.nasalPts3250} " +
                "afterPeriocularNasalPolys=${periocularCounts3250.nasalPolys3250} " +
                "afterPeriocularNasalPts=${periocularCounts3250.nasalPts3250} " +
                "afterPieceRoleNasalPolys=${pieceCounts3250.nasalPolys3250} " +
                "afterPieceRoleNasalPts=${pieceCounts3250.nasalPts3250} " +
                "lostAt=$lostAt3250 reason=$reason3250"
        )

        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        val finalFil3250 = transform3250(input3250.filPresentedLocal3250, candidate3250)
        drawPoints3250(c3250, agwsNasalPts3250, Color.rgb(0, 255, 60), 4.0f)
        drawPoints3250(c3250, pieceNasalPts3250, Color.WHITE, 2.3f)
        drawPoints3250(c3250, lostAgwsNasal3250, Color.RED, 5.2f)
        drawPolyline3250(c3250, seedFil3250, Color.CYAN, 2.0f)
        drawPolyline3250(c3250, finalFil3250, Color.RED, 2.6f)
        saveDebug3250(input3250.ctx3250, bmp3250, "PIECE_NASAL_TRANSFER3250_${input3250.eye3250.wireName3250}")
    }

    private fun logGreenRedScaleAudit3250(
        eye3250: DnpEyeLabel3250,
        stage3250: String,
        scaleSuggested3250: Float,
        scaleApplied3250: Float,
        bboxBefore3250: RectF?,
        bboxAfter3250: RectF?,
        reason3250: String
    ) {
        val wBefore3250 = bboxBefore3250?.width() ?: Float.NaN
        val hBefore3250 = bboxBefore3250?.height() ?: Float.NaN
        val wAfter3250 = bboxAfter3250?.width() ?: Float.NaN
        val hAfter3250 = bboxAfter3250?.height() ?: Float.NaN
        Log.d(
            TAG,
            "GREEN_RED_SCALE_AUDIT3250[${eye3250.wireName3250}] " +
                "stage=$stage3250 scaleSuggested=${fmt33250(scaleSuggested3250)} " +
                "scaleApplied=${fmt33250(scaleApplied3250)} " +
                "bboxWBefore=${fmt13250(wBefore3250)} bboxWAfter=${fmt13250(wAfter3250)} " +
                "bboxHBefore=${fmt13250(hBefore3250)} bboxHAfter=${fmt13250(hAfter3250)} reason=$reason3250"
        )
        val shrink3250 =
            (wBefore3250.isFinite() && wAfter3250.isFinite() && wAfter3250 < wBefore3250 * 0.999f) ||
                (hBefore3250.isFinite() && hAfter3250.isFinite() && hAfter3250 < hBefore3250 * 0.999f) ||
                scaleSuggested3250 < 0.999f ||
                scaleApplied3250 < 0.999f
        if (shrink3250) {
            Log.w(
                TAG,
                "FIL_SHRINK_DETECTED3250[${eye3250.wireName3250}] " +
                    "stage=$stage3250 bboxWBefore=${fmt13250(wBefore3250)} bboxWAfter=${fmt13250(wAfter3250)} " +
                    "scaleSuggested=${fmt33250(scaleSuggested3250)} scaleApplied=${fmt33250(scaleApplied3250)}"
            )
        }
    }

    private data class PolySectorCounts3250(
        val nasalPolys3250: Int,
        val temporalPolys3250: Int,
        val bottomPolys3250: Int,
        val topPolys3250: Int,
        val nasalPts3250: Int,
        val temporalPts3250: Int,
        val bottomPts3250: Int,
        val topPts3250: Int
    )

    private fun buildProtectedNasalFromAgws3250(
        input3250: PieceInHoleFitInput3250,
        filBox3250: RectF?
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (input3250.agwsSeedPose3250.nasalHits3250 <= 0) return emptyList()
        val filPts3250 = input3250.agwsSeedPose3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 }
        if (filPts3250.isEmpty()) return emptyList()
        val nearPx3250 = max(14f, (input3250.pxPerMmSeed3250.takeIf { it.isFinite() && it > 0f } ?: 5f) * 2.5f)
        val xGateTol3250 = max(nearPx3250 * 1.5f, (filBox3250?.width() ?: 0f) * 0.10f)
        val nasalWindows3250 = input3250.agwsSeedPose3250.windows3250.filter { it.sector3250 == "NASAL" }
        val out3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        input3250.agwsSeedPose3250.hits3250
            .filter { it.accepted3250 && it.sector3250 == "NASAL" }
            .forEach { hit3250 ->
                val p3250 = hit3250.point3250
                if (!p3250.x.isFinite() || !p3250.y.isFinite()) return@forEach
                if (hardMaskHit3250(input3250, p3250)) return@forEach
                val nearFil3250 = nearestDistance3250(p3250, filPts3250) <= nearPx3250 ||
                    nearestDistance3250(hit3250.expected3250, filPts3250) <= nearPx3250
                val inWindow3250 = nasalWindows3250.any { it.rect3250.contains(p3250.x, p3250.y) }
                val inXGate3250 =
                    inWindow3250 ||
                        (
                            input3250.agwsSeedPose3250.xGateNasalX3250.isFinite() &&
                                abs(p3250.x - input3250.agwsSeedPose3250.xGateNasalX3250) <= xGateTol3250
                        )
                val nasalByGeom3250 = sectorOfPoint3250(p3250, filBox3250, input3250.eye3250) == "NASAL"
                if (nearFil3250 && inXGate3250 && nasalByGeom3250) {
                    out3250 += protectedPointPolyline3250(p3250)
                }
            }
        return out3250
    }

    private fun protectedPointPolyline3250(p3250: PointF): EdgeMapPolylineDebug3250.Polyline3250 {
        val pts3250 = listOf(
            PointF(p3250.x, p3250.y - 3f),
            PointF(p3250.x, p3250.y - 2f),
            PointF(p3250.x, p3250.y - 1f),
            PointF(p3250.x, p3250.y),
            PointF(p3250.x, p3250.y + 1f),
            PointF(p3250.x, p3250.y + 2f),
            PointF(p3250.x, p3250.y + 3f)
        )
        val l3250 = pts3250.minOf { it.x }.roundToInt()
        val t3250 = pts3250.minOf { it.y }.roundToInt()
        val r3250 = pts3250.maxOf { it.x }.roundToInt()
        val b3250 = pts3250.maxOf { it.y }.roundToInt()
        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal = pts3250,
            pointsGlobal = pts3250.map { PointF(it.x, it.y) },
            areaPx = 0.0,
            perimeterPx = 6.0,
            bboxLocal = CvRect3250(l3250, t3250, max(1, r3250 - l3250 + 1), max(1, b3250 - t3250 + 1)),
            pointCount = pts3250.size
        )
    }

    private fun hardMaskHit3250(input3250: PieceInHoleFitInput3250, p3250: PointF): Boolean {
        val mask3250 = input3250.anatomyHardMaskU83250 ?: return false
        val rim3250 = input3250.rimInput3250 ?: return false
        val w3250 = rim3250.roiW3250
        val h3250 = rim3250.roiH3250
        if (w3250 <= 0 || h3250 <= 0 || mask3250.size < w3250 * h3250) return false
        val x3250 = p3250.x.roundToInt()
        val y3250 = p3250.y.roundToInt()
        if (x3250 !in 0 until w3250 || y3250 !in 0 until h3250) return false
        return (mask3250[y3250 * w3250 + x3250].toInt() and 0xFF) != 0
    }

    private fun polySectorCounts3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filBox3250: RectF?,
        eye3250: DnpEyeLabel3250
    ): PolySectorCounts3250 {
        var np3250 = 0
        var tp3250 = 0
        var bp3250 = 0
        var topPolys3250 = 0
        var nPts3250 = 0
        var tPts3250 = 0
        var bPts3250 = 0
        var topPts3250 = 0
        polys3250.forEach { poly3250 ->
            val sectorCounts3250 = poly3250.pointsLocal.groupingBy { sectorOfPoint3250(it, filBox3250, eye3250) }.eachCount()
            val sector3250 = sectorCounts3250.maxByOrNull { it.value }?.key ?: "TEMPORAL"
            when (sector3250) {
                "NASAL" -> np3250++
                "TEMPORAL" -> tp3250++
                "BOTTOM" -> bp3250++
                "TOP" -> topPolys3250++
            }
            nPts3250 += sectorCounts3250["NASAL"] ?: 0
            tPts3250 += sectorCounts3250["TEMPORAL"] ?: 0
            bPts3250 += sectorCounts3250["BOTTOM"] ?: 0
            topPts3250 += sectorCounts3250["TOP"] ?: 0
        }
        return PolySectorCounts3250(np3250, tp3250, bp3250, topPolys3250, nPts3250, tPts3250, bPts3250, topPts3250)
    }

    private fun nasalPoints3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filBox3250: RectF?,
        eye3250: DnpEyeLabel3250
    ): List<PointF> =
        polys3250.flatMap { poly3250 ->
            poly3250.pointsLocal.filter { p3250 ->
                p3250.x.isFinite() &&
                    p3250.y.isFinite() &&
                    sectorOfPoint3250(p3250, filBox3250, eye3250) == "NASAL"
            }
        }

    private fun nearestDistance3250(p3250: PointF, pts3250: List<PointF>): Float =
        pts3250.minOfOrNull { q3250 -> hypot(p3250.x - q3250.x, p3250.y - q3250.y) } ?: Float.POSITIVE_INFINITY

    private fun correspondencePairs3250(
        input3250: PieceInHoleFitInput3250,
        index3250: EvidenceIndex3250,
        candidate3250: PoseCandidate3250
    ): List<PairDebug3250> {
        val fitted3250 = transform3250(input3250.filPresentedLocal3250, candidate3250)
        val box3250 = bbox3250(fitted3250)
        return downsample3250(fitted3250, MAX_FIL_SAMPLES_3250).map { p3250 ->
            val q3250 = index3250.nearestPoint3250(p3250)
            PairDebug3250(
                fil3250 = p3250,
                evidence3250 = q3250,
                dist3250 = q3250?.let { hypot(p3250.x - it.x, p3250.y - it.y) } ?: Float.POSITIVE_INFINITY,
                sector3250 = sectorOfPoint3250(p3250, box3250, input3250.eye3250)
            )
        }
    }

    private fun sectorErrorMedians3250(pairs3250: List<PairDebug3250>): SectorFloat3250 =
        SectorFloat3250(
            nasal3250 = percentile3250(pairs3250.filter { it.sector3250 == "NASAL" }.map { it.dist3250 }, 0.50f),
            temporal3250 = percentile3250(pairs3250.filter { it.sector3250 == "TEMPORAL" }.map { it.dist3250 }, 0.50f),
            bottom3250 = percentile3250(pairs3250.filter { it.sector3250 == "BOTTOM" }.map { it.dist3250 }, 0.50f),
            top3250 = percentile3250(pairs3250.filter { it.sector3250 == "TOP" }.map { it.dist3250 }, 0.50f)
        )

    private fun wallStats3250(evidencePts3250: List<PointF>, fittedSamples3250: List<PointF>, box3250: RectF): WallStats3250 {
        if (evidencePts3250.isEmpty() || fittedSamples3250.isEmpty() || box3250.width() <= 1f || box3250.height() <= 1f) {
            return WallStats3250(0f, 0f, 0f)
        }
        val loose3250 = RectF(box3250.left - 10f, box3250.top - 10f, box3250.right + 10f, box3250.bottom + 10f)
        var inside3250 = 0
        var outside3250 = 0
        var wallCross3250 = 0
        evidencePts3250.forEach { p3250 ->
            if (loose3250.contains(p3250.x, p3250.y)) inside3250++ else outside3250++
            val minD3250 = fittedSamples3250.minOfOrNull { hypot(p3250.x - it.x, p3250.y - it.y) } ?: Float.POSITIVE_INFINITY
            if (box3250.contains(p3250.x, p3250.y) && minD3250 > HIT_DIST_PX_3250) wallCross3250++
        }
        val total3250 = (inside3250 + outside3250).coerceAtLeast(1).toFloat()
        return WallStats3250(
            wallCrossPenalty3250 = wallCross3250.toFloat() / total3250,
            insideRatio3250 = inside3250.toFloat() / total3250,
            outsideRatio3250 = outside3250.toFloat() / total3250
        )
    }

    private fun supports3250(
        pts3250: List<PointF>,
        distances3250: List<Float>,
        box3250: RectF,
        eye3250: DnpEyeLabel3250
    ): Supports3250 {
        if (pts3250.isEmpty() || distances3250.isEmpty() || box3250.width() <= 1f || box3250.height() <= 1f) {
            return Supports3250(0f, 0f, 0f, 0f)
        }
        val cx3250 = box3250.centerX()
        val cy3250 = box3250.centerY()
        val totals3250 = IntArray(4)
        val hits3250 = IntArray(4)
        pts3250.forEachIndexed { index3250, p3250 ->
            val sector3250 = when (sectorOfPoint3250(p3250, box3250, eye3250)) {
                "NASAL" -> 0
                "TEMPORAL" -> 1
                "BOTTOM" -> 2
                else -> 3
            }
            totals3250[sector3250]++
            if ((distances3250.getOrNull(index3250) ?: Float.POSITIVE_INFINITY) <= HIT_DIST_PX_3250) {
                hits3250[sector3250]++
            }
        }
        fun ratio3250(index3250: Int): Float =
            if (totals3250[index3250] <= 0) 0f else hits3250[index3250].toFloat() / totals3250[index3250].toFloat()
        return Supports3250(ratio3250(0), ratio3250(1), ratio3250(2), ratio3250(3))
    }

    private fun sectorOfPoint3250(p3250: PointF, box3250: RectF?, eye3250: DnpEyeLabel3250): String {
        val b3250 = box3250 ?: return "TEMPORAL"
        val cy3250 = b3250.centerY()
        val cx3250 = b3250.centerX()
        val lateralWall3250 = abs(p3250.x - cx3250) >= b3250.width() * 0.30f
        if (lateralWall3250) {
            return if (isNasal3250(p3250.x, cx3250, eye3250)) "NASAL" else "TEMPORAL"
        }
        return when {
            p3250.y >= cy3250 + b3250.height() * 0.18f -> "BOTTOM"
            p3250.y <= cy3250 - b3250.height() * 0.18f -> "TOP"
            isNasal3250(p3250.x, cx3250, eye3250) -> "NASAL"
            else -> "TEMPORAL"
        }
    }

    private fun isNasal3250(x3250: Float, cx3250: Float, eye3250: DnpEyeLabel3250): Boolean =
        when (eye3250) {
            DnpEyeLabel3250.OD -> x3250 > cx3250
            DnpEyeLabel3250.OI -> x3250 < cx3250
        }

    private fun nasalDirection3250(eye3250: DnpEyeLabel3250): Float =
        if (eye3250 == DnpEyeLabel3250.OD) 1f else -1f

    private fun expectedNasalX3250(box3250: RectF?, eye3250: DnpEyeLabel3250): Float =
        box3250?.let { if (eye3250 == DnpEyeLabel3250.OD) it.right else it.left } ?: Float.NaN

    private fun observedNasalX3250(evidencePts3250: List<PointF>, box3250: RectF?, eye3250: DnpEyeLabel3250): Float {
        val b3250 = box3250 ?: return Float.NaN
        val cy3250 = b3250.centerY()
        val lateral3250 = evidencePts3250.filter { abs(it.y - cy3250) <= b3250.height() * 0.35f }
        return when (eye3250) {
            DnpEyeLabel3250.OD -> lateral3250.maxOfOrNull { it.x } ?: Float.NaN
            DnpEyeLabel3250.OI -> lateral3250.minOfOrNull { it.x } ?: Float.NaN
        }
    }

    private fun transform3250(pts3250: List<PointF>, c3250: PoseCandidate3250): List<PointF> {
        val box3250 = bbox3250(pts3250) ?: return pts3250
        val cx3250 = box3250.centerX()
        val cy3250 = box3250.centerY()
        val a3250 = Math.toRadians(c3250.rotDeg3250.toDouble())
        val ca3250 = cos(a3250).toFloat()
        val sa3250 = sin(a3250).toFloat()
        return pts3250.map { p3250 ->
            val x03250 = (p3250.x - cx3250) * c3250.scale3250
            val y03250 = (p3250.y - cy3250) * c3250.scale3250
            PointF(
                cx3250 + x03250 * ca3250 - y03250 * sa3250 + c3250.dx3250,
                cy3250 + x03250 * sa3250 + y03250 * ca3250 + c3250.dy3250
            )
        }
    }

    private fun baseBitmap3250(input3250: PieceInHoleFitInput3250): Bitmap? {
        val w3250 = input3250.rimInput3250?.roiW3250 ?: return null
        val h3250 = input3250.rimInput3250.roiH3250
        if (w3250 <= 0 || h3250 <= 0) return null
        val bmp3250 = Bitmap.createBitmap(w3250, h3250, Bitmap.Config.ARGB_8888)
        val pixels3250 = IntArray(w3250 * h3250)
        val gray3250 = input3250.grayRoiU83250
        for (i3250 in pixels3250.indices) {
            val g3250 = gray3250?.getOrNull(i3250)?.toInt()?.and(0xFF) ?: 24
            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }
        bmp3250.setPixels(pixels3250, 0, w3250, 0, 0, w3250, h3250)
        return bmp3250
    }

    private fun drawPolysBySector3250(
        c3250: Canvas,
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        box3250: RectF?,
        eye3250: DnpEyeLabel3250
    ) {
        polys3250.forEach { poly3250 ->
            val sector3250 = poly3250.pointsLocal
                .groupingBy { sectorOfPoint3250(it, box3250, eye3250) }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key ?: "TEMPORAL"
            val color3250 = when (sector3250) {
                "NASAL" -> Color.rgb(0, 255, 80)
                "TEMPORAL" -> Color.rgb(255, 180, 0)
                "BOTTOM" -> Color.rgb(80, 170, 255)
                "TOP" -> Color.rgb(255, 80, 220)
                else -> Color.WHITE
            }
            drawPolyline3250(c3250, poly3250.pointsLocal, color3250, 1.7f)
        }
    }

    private fun drawPolyline3250(c3250: Canvas, pts3250: List<PointF>, color3250: Int, width3250: Float) {
        if (pts3250.size < 2) return
        val p3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = width3250
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (i3250 in 1 until pts3250.size) {
            val a3250 = pts3250[i3250 - 1]
            val b3250 = pts3250[i3250]
            c3250.drawLine(a3250.x, a3250.y, b3250.x, b3250.y, p3250)
        }
    }

    private fun drawPoints3250(c3250: Canvas, pts3250: List<PointF>, color3250: Int, radius3250: Float) {
        val p3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.FILL
        }
        pts3250.forEach { point3250 ->
            c3250.drawCircle(point3250.x, point3250.y, radius3250, p3250)
        }
    }

    private fun drawPupilAndDirections3250(c3250: Canvas, input3250: PieceInHoleFitInput3250) {
        val w3250 = c3250.width.toFloat()
        val h3250 = c3250.height.toFloat()
        val pPupil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.CYAN
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val pupil3250 = input3250.pupilLocal3250
        if (pupil3250 != null && pupil3250.x.isFinite() && pupil3250.y.isFinite()) {
            c3250.drawCircle(pupil3250.x, pupil3250.y, 5f, pPupil3250)
            c3250.drawLine(0f, pupil3250.y, w3250, pupil3250.y, pPupil3250)
        }
        val pMid3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        val midX3250 = input3250.agwsSeedPose3250.midlineXLocal3250
        if (midX3250.isFinite()) c3250.drawLine(midX3250, 0f, midX3250, h3250, pMid3250)
        val pNasal3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 255, 80)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        val y3250 = (pupil3250?.y ?: (h3250 * 0.5f)).coerceIn(10f, h3250 - 10f)
        val x03250 = (pupil3250?.x ?: (w3250 * 0.5f)).coerceIn(16f, w3250 - 16f)
        val dir3250 = nasalDirection3250(input3250.eye3250)
        c3250.drawLine(x03250, y3250 - 14f, x03250 + dir3250 * 30f, y3250 - 14f, pNasal3250)
        c3250.drawLine(x03250 + dir3250 * 30f, y3250 - 14f, x03250 + dir3250 * 22f, y3250 - 20f, pNasal3250)
        c3250.drawLine(x03250 + dir3250 * 30f, y3250 - 14f, x03250 + dir3250 * 22f, y3250 - 8f, pNasal3250)
    }

    private fun drawAgwsHits3250(c3250: Canvas, hits3250: List<PieceAgwsHitDebug3250>) {
        val pOk3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0, 255, 80); style = Paint.Style.FILL }
        val pBad3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 60, 60); style = Paint.Style.FILL }
        val pExpected3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 1.1f }
        hits3250.forEach { hit3250 ->
            c3250.drawLine(hit3250.expected3250.x, hit3250.expected3250.y, hit3250.point3250.x, hit3250.point3250.y, pExpected3250)
            c3250.drawCircle(hit3250.expected3250.x, hit3250.expected3250.y, 2.4f, pExpected3250)
            c3250.drawCircle(hit3250.point3250.x, hit3250.point3250.y, if (hit3250.accepted3250) 3.0f else 2.2f, if (hit3250.accepted3250) pOk3250 else pBad3250)
        }
    }

    private fun drawAgwsWindows3250(c3250: Canvas, windows3250: List<PieceAgwsWindowDebug3250>) {
        val pWindow3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.3f
        }
        val pExpected3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 0, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.0f
        }
        windows3250.forEach { window3250 ->
            c3250.drawRect(window3250.rect3250, pWindow3250)
            if (window3250.verticalScan3250) {
                c3250.drawLine(window3250.expectedSide3250, window3250.rect3250.top, window3250.expectedSide3250, window3250.rect3250.bottom, pExpected3250)
            } else {
                c3250.drawLine(window3250.rect3250.left, window3250.expectedSide3250, window3250.rect3250.right, window3250.expectedSide3250, pExpected3250)
            }
        }
    }

    private fun drawPairs3250(c3250: Canvas, pairs3250: List<PairDebug3250>) {
        val pPair3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(145, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val pReject3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 80, 40)
            style = Paint.Style.STROKE
            strokeWidth = 1.1f
        }
        pairs3250.forEach { pair3250 ->
            val q3250 = pair3250.evidence3250 ?: return@forEach
            c3250.drawLine(pair3250.fil3250.x, pair3250.fil3250.y, q3250.x, q3250.y, if (pair3250.dist3250 <= HIT_DIST_PX_3250) pPair3250 else pReject3250)
        }
        val pTop3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 0, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.0f
        }
        pairs3250.sortedByDescending { it.dist3250 }.take(20).forEach { pair3250 ->
            c3250.drawCircle(pair3250.fil3250.x, pair3250.fil3250.y, 4.0f, pTop3250)
        }
    }

    private fun saveDebug3250(ctx3250: Context?, bmp3250: Bitmap, name3250: String): String? {
        val ctxSafe3250 = ctx3250 ?: return null
        return try {
            val time3250 = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val fileName3250 = "${name3250}_$time3250.png"
            val values3250 = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName3250)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/medirDNP")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver3250 = ctxSafe3250.contentResolver
            val uri3250 = resolver3250.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values3250)
                ?: return null
            resolver3250.openOutputStream(uri3250)?.use { out3250 ->
                bmp3250.compress(Bitmap.CompressFormat.PNG, 100, out3250)
            } ?: return null
            values3250.clear()
            values3250.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver3250.update(uri3250, values3250, null, null)
            Log.d(TAG, "DBG saved medirDNP: $uri3250 name=$fileName3250")
            uri3250.toString()
        } catch (t3250: Throwable) {
            Log.w(TAG, "PieceInHole debug save failed name=$name3250", t3250)
            null
        }
    }

    private fun range3250(start3250: Float, end3250: Float, step3250: Float): FloatArray {
        val values3250 = ArrayList<Float>()
        var v3250 = start3250
        while (v3250 <= end3250 + 1e-4f) {
            values3250.add(v3250)
            v3250 += step3250
        }
        return values3250.toFloatArray()
    }

    private fun downsample3250(pts3250: List<PointF>, max3250: Int): List<PointF> {
        if (pts3250.size <= max3250) return pts3250
        val step3250 = pts3250.size.toFloat() / max3250.toFloat()
        return List(max3250) { idx3250 -> pts3250[(idx3250 * step3250).roundToInt().coerceIn(0, pts3250.lastIndex)] }
    }

    private fun bbox3250(pts3250: List<PointF>): RectF? {
        if (pts3250.isEmpty()) return null
        var l3250 = Float.POSITIVE_INFINITY
        var t3250 = Float.POSITIVE_INFINITY
        var r3250 = Float.NEGATIVE_INFINITY
        var b3250 = Float.NEGATIVE_INFINITY
        pts3250.forEach { p3250 ->
            if (p3250.x < l3250) l3250 = p3250.x
            if (p3250.y < t3250) t3250 = p3250.y
            if (p3250.x > r3250) r3250 = p3250.x
            if (p3250.y > b3250) b3250 = p3250.y
        }
        return RectF(l3250, t3250, r3250, b3250)
    }

    private fun percentile3250(values3250: List<Float>, q3250: Float): Float {
        val clean3250 = values3250.filter { it.isFinite() }.sorted()
        if (clean3250.isEmpty()) return Float.NaN
        val idx3250 = ((clean3250.size - 1) * q3250).roundToInt().coerceIn(0, clean3250.lastIndex)
        return clean3250[idx3250]
    }

    private fun fmt13250(v3250: Float): String =
        if (!v3250.isFinite()) "NaN" else String.format(Locale.US, "%.1f", v3250)

    private fun fmt33250(v3250: Float): String =
        if (!v3250.isFinite()) "NaN" else String.format(Locale.US, "%.3f", v3250)

    private class EvidenceIndex3250(points3250: List<PointF>) {
        private val grid3250 = HashMap<Long, MutableList<PointF>>()

        init {
            points3250.forEach { p3250 ->
                grid3250.getOrPut(key3250(ix3250(p3250.x), iy3250(p3250.y))) { ArrayList() }.add(p3250)
            }
        }

        fun nearest3250(p3250: PointF): Float {
            val q3250 = nearestPoint3250(p3250)
            return q3250?.let { hypot(p3250.x - it.x, p3250.y - it.y) } ?: Float.POSITIVE_INFINITY
        }

        fun nearestPoint3250(p3250: PointF): PointF? {
            val ix3250 = ix3250(p3250.x)
            val iy3250 = iy3250(p3250.y)
            var best3250 = Float.POSITIVE_INFINITY
            var bestPoint3250: PointF? = null
            for (radius3250 in 1..5) {
                var visited3250 = false
                for (gx3250 in ix3250 - radius3250..ix3250 + radius3250) {
                    for (gy3250 in iy3250 - radius3250..iy3250 + radius3250) {
                        val bucket3250 = grid3250[key3250(gx3250, gy3250)] ?: continue
                        visited3250 = true
                        bucket3250.forEach { q3250 ->
                            val d3250 = hypot(p3250.x - q3250.x, p3250.y - q3250.y)
                            if (d3250 < best3250) {
                                best3250 = d3250
                                bestPoint3250 = q3250
                            }
                        }
                    }
                }
                if (visited3250 && bestPoint3250 != null) return bestPoint3250
            }
            return bestPoint3250
        }

        private fun ix3250(x3250: Float): Int = kotlin.math.floor((x3250 / GRID_CELL_PX_3250).toDouble()).toInt()
        private fun iy3250(y3250: Float): Int = kotlin.math.floor((y3250 / GRID_CELL_PX_3250).toDouble()).toInt()
        private fun key3250(x3250: Int, y3250: Int): Long =
            (x3250.toLong() shl 32) xor (y3250.toLong() and 0xffffffffL)
    }
}
