package com.dg.precaldnp.facepipeline.fit

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.provider.MediaStore
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.facepipeline.common.CommonHole3250
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.facepipeline.common.MetricAuthorityStatus3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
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
    val reason3250: String = "piece_seed",
    val filSeedLocal3250: List<PointF> = emptyList(),
    val windows3250: List<PieceSeedWindowDebug3250> = emptyList(),
    val hits3250: List<PieceSeedHitDebug3250> = emptyList(),
    val nasalHits3250: Int = 0,
    val temporalHits3250: Int = 0,
    val bottomHits3250: Int = 0,
    val topHits3250: Int = 0,
    val xGateNasalX3250: Float = Float.NaN,
    val xGateTemporalX3250: Float = Float.NaN,
    val midlineXLocal3250: Float = Float.NaN
)

 data class PieceSeedWindowDebug3250(
    val sector3250: String,
    val rect3250: RectF,
    val verticalScan3250: Boolean,
    val expectedSide3250: Float
)

data class PieceSeedHitDebug3250(
    val sector3250: String,
    val point3250: PointF,
    val expected3250: PointF,
    val accepted3250: Boolean,
    val rejectReason3250: String
)

 class PieceInHoleFitInput3250(
    val ctx3250: Context? = null,
    val eye3250: DnpEyeLabel3250,
    val filPresentedLocal3250: List<PointF>,
    val filPtsMm3250: List<PointF> = emptyList(),
    val filCenterMm3250: PointF = PointF(0f, 0f),
    val seedPose3250: PieceInHoleSeedPose3250,
    val rimInput3250: CommonHole3250?,
    val officialEdgeU83250: ByteArray?,
    val anatomyHardMaskU83250: ByteArray? = null,
    val seedInjectionPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val periocularPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val protectedNasalFromSeed3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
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
    private const val MAX_FIL_SAMPLES_3250 = 266
    private const val HIT_DIST_PX_3250 = 12f
    private const val OBSERVED_BAND_PX_3250 = 12f
    private const val OBSERVED_CONTRADICTION_PX_3250 = 30f
    private const val OBSERVED_SECTOR_MIN_PTS_3250 = 6
    private const val GRID_CELL_PX_3250 = 8f
    private const val PHYSICAL_SIDE_SEPARATION_PX_3250 = 6f
    private const val INNER_SCALE_MIN_3250 = 0.98f
    private const val INNER_SCALE_MAX_3250 = 1.05f
    private const val DEBUG_PIECE_LEGACY_DUMPS_3250 = false
    private const val DEBUG_SEED_FIL_AUDIT_DUMPS_3250 = true
    private const val DEBUG_PIECE_IO_DUMPS_3250 = true

    fun run(input3250: PieceInHoleFitInput3250): PieceInHoleFitResult3250 {
        val eye3250 = input3250.eye3250

        val seedDx3250 = 0f
        val seedDy3250 = 0f
        val seedRotDeg3250 = 0f
        val seedScale3250 = 1f

        val seedFilLocal3250 = input3250.filPresentedLocal3250

        val sourcedEvidencePolys3250 = buildSourcedEvidencePolys3250(
            input3250 = input3250
            )

        val allEvidencePolys3250 = sourcedEvidencePolys3250.map { it.poly3250 }

        val physicalAudit3250 = buildPhysicalPolyAudit3250(
            input3250 = input3250,
            sourcedPolys3250 = sourcedEvidencePolys3250,
            referenceFilLocal3250 = seedFilLocal3250
        )

        val authorityAudits3250 = fitAuthorityAudits3250(physicalAudit3250)
        val evidencePolys3250 = authorityAudits3250.map { it.poly3250 }

        dumpPieceInput3250(input3250, physicalAudit3250, authorityAudits3250)

        logPhysicalPolyAudit3250(
            input3250 = input3250,
            audits3250 = physicalAudit3250,
            stage3250 = "pre_score",
            contributions3250 = emptyMap()
        )

        val evidencePts3250 = downsample3250(
            evidencePolys3250
                .flatMap { it.pointsLocal }
                .filter { p3250 ->
                    p3250.x.isFinite() &&
                            p3250.y.isFinite() &&
                            !hardMaskHit3250(input3250, p3250)
                },
            MAX_EVIDENCE_POINTS_3250
        )

        val inputPts3250 = evidencePts3250.size

        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_START3250[${eye3250.wireName3250}] " +
                    "seedDx=${fmt13250(seedDx3250)} seedDy=${fmt13250(seedDy3250)} " +
                    "seedRot=${fmt13250(seedRotDeg3250)} seedScale=${fmt33250(seedScale3250)} " +
                    "pxmmSeed=${fmt33250(input3250.pxPerMmSeed3250)} " +
                    "inputPolys=${allEvidencePolys3250.size} inputPts=$inputPts3250 " +
                    "authorityPolys=${authorityAudits3250.size}"
        )

        logAndDumpInputPolys3250(input3250, allEvidencePolys3250)
        logAndDumpSeed3250(input3250)

        if (input3250.filPresentedLocal3250.size < 8 || evidencePts3250.size < 8) {
            return invalidResult3250(
                input3250 = input3250,
                reason3250 = "insufficient_fil_or_evidence",
                pieceEvidencePolys3250 = allEvidencePolys3250,
                evidencePts3250 = inputPts3250
            )
        }

        /*
         * Agujero sectorizado.
         *
         * Importante:
         * - authorityAudits3250 ya es la evidencia que Piece aceptó para mover.
         * - No usamos una bolsa global.
         * - Cada pared del FIL va a consultar sólo su pared equivalente del agujero.
         */
        fun evidencePtsForSector3250(sector3250: String): List<PointF> =
            downsample3250(
                authorityAudits3250
                    .filter { it.sector3250 == sector3250 }
                    .flatMap { it.poly3250.pointsLocal }
                    .filter { p3250 ->
                        p3250.x.isFinite() &&
                                p3250.y.isFinite() &&
                                !hardMaskHit3250(input3250, p3250)
                    },
                MAX_EVIDENCE_POINTS_3250
            )

        val nasalEvidencePts3250 = evidencePtsForSector3250("NASAL")
        val temporalEvidencePts3250 = evidencePtsForSector3250("TEMPORAL")
        val bottomEvidencePts3250 = evidencePtsForSector3250("BOTTOM")
        val topEvidencePts3250 = evidencePtsForSector3250("TOP")

        val nasalIndex3250 = EvidenceIndex3250(nasalEvidencePts3250)
        val temporalIndex3250 = EvidenceIndex3250(temporalEvidencePts3250)
        val bottomIndex3250 = EvidenceIndex3250(bottomEvidencePts3250)
        val topIndex3250 = EvidenceIndex3250(topEvidencePts3250)

        fun nearestForSector3250(
            sector3250: String,
            p3250: PointF
        ): PointF? =
            when (sector3250) {
                "NASAL" -> nasalIndex3250.nearestPoint3250(p3250)
                "TEMPORAL" -> temporalIndex3250.nearestPoint3250(p3250)
                "BOTTOM" -> bottomIndex3250.nearestPoint3250(p3250)
                "TOP" -> topIndex3250.nearestPoint3250(p3250)
                else -> null
            }

        Log.d(
            TAG,
            "PIECE_SECTOR_INDEX3250[${eye3250.wireName3250}] " +
                    "nasalPts=${nasalEvidencePts3250.size} " +
                    "temporalPts=${temporalEvidencePts3250.size} " +
                    "bottomPts=${bottomEvidencePts3250.size} " +
                    "topPts=${topEvidencePts3250.size} " +
                    "source=authorityAudits"
        )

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
                val sector3250 = sectorOfPoint3250(
                    p3250 = p3250,
                    box3250 = fittedBox3250,
                    eye3250 = input3250.eye3250
                )

                val nearest3250 = nearestForSector3250(
                    sector3250 = sector3250,
                    p3250 = p3250
                )

                PairDebug3250(
                    fil3250 = p3250,
                    evidence3250 = nearest3250,
                    dist3250 = nearest3250?.let {
                        hypot(p3250.x - it.x, p3250.y - it.y)
                    } ?: Float.POSITIVE_INFINITY,
                    sector3250 = sector3250
                )
            }

            val allDistances3250 = pairs3250.map { it.dist3250 }

            val supports3250 = supports3250(
                pts3250 = fittedSamples3250,
                distances3250 = allDistances3250,
                box3250 = fittedBox3250,
                eye3250 = input3250.eye3250
            )

            val nasalPairs3250 = pairs3250.filter { it.sector3250 == "NASAL" }
            val temporalPairs3250 = pairs3250.filter { it.sector3250 == "TEMPORAL" }
            val bottomPairs3250 = pairs3250.filter { it.sector3250 == "BOTTOM" }

            val lateralPairs3250 = nasalPairs3250 + temporalPairs3250
            val lateralDistances3250 = lateralPairs3250.map { it.dist3250 }

            /*
             * BOTTOM existe por evidencia real del agujero + soporte real.
             * No por cantidad de puntos bottom del FIL.
             */
            val hasBottom3250 =
                bottomEvidencePts3250.size >= OBSERVED_SECTOR_MIN_PTS_3250 &&
                        bottomPairs3250.size >= OBSERVED_SECTOR_MIN_PTS_3250 &&
                        supports3250.bottom3250 >= 0.25f

            val lateralWeight3250 = if (hasBottom3250) 0.69f else 0.99f
            val bottomWeight3250 = if (hasBottom3250) 0.30f else 0.00f
            val topWeight3250 = 0.01f

            val lateralScore3250 =
                min(supports3250.nasal3250, supports3250.temporal3250)

            val bottomScore3250 =
                if (hasBottom3250) supports3250.bottom3250 else 0f

            val topScore3250 =
                supports3250.top3250

            val shapeScore3250 =
                lateralScore3250 * lateralWeight3250 +
                        bottomScore3250 * bottomWeight3250 +
                        topScore3250 * topWeight3250

            /*
             * En esta función coverage = score geométrico útil para movimiento.
             * No es coverage global observada.
             */
            val coverage3250 = shapeScore3250

            val median3250 = percentile3250(lateralDistances3250, 0.50f)
            val p903250 = percentile3250(lateralDistances3250, 0.90f)

            val lateralMedianPenalty3250 =
                (median3250 / 24f)
                    .takeIf { it.isFinite() }
                    ?.coerceIn(0f, 2f)
                    ?.times(0.34f)
                    ?: 0.68f

            val lateralP90Penalty3250 =
                (p903250 / 48f)
                    .takeIf { it.isFinite() }
                    ?.coerceIn(0f, 2f)
                    ?.times(0.20f)
                    ?: 0.40f

            val sectorErr3250 = sectorErrorMedians3250(pairs3250)
            val wall3250 = WallStats3250(0f, 0f, 0f)

            val transformPenalty3250 =
                abs(candidate3250.dx3250 - seedDx3250) * 0.0035f +
                        abs(candidate3250.dy3250 - seedDy3250) * 0.0035f +
                        abs(candidate3250.rotDeg3250 - seedRotDeg3250) * 0.006f +
                        abs(candidate3250.scale3250 - 1f) * 0.55f

            val score3250 =
                shapeScore3250 * 1.45f -
                        lateralMedianPenalty3250 -
                        lateralP90Penalty3250 -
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
                        scaleValues3250.forEach { scale3250 ->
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
            dx3250 = seedDx3250,
            dy3250 = seedDy3250,
            rotDeg3250 = seedRotDeg3250,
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
            rotValues3250 = floatArrayOf(-8f, -7f, -6f, -5f, -4f,-3f, -2f, 0f, 2f, 3f, 4f, 5f, 6f,7f, 8f),
            scaleValues3250 = floatArrayOf(1.000f)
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
                scaleValues3250 = floatArrayOf(1.000f)
            ).forEach { candidate3250 ->
                val scored3250 = scoreCandidate3250(candidate3250)
                keepIfBest3250(scored3250)
            }
        }

        var bestFinal3250 = best3250 ?: scoreCandidate3250(seedCandidate3250)
        val poseBaseCandidate3250 = bestFinal3250.candidate3250.copy(scale3250 = 1.000f)
        val observedPts3250 = observedUsefulPoints3250(evidencePolys3250, input3250)
        val observedBase3250 = scoreObservedCandidate3250(input3250, observedPts3250, poseBaseCandidate3250)
        val innerScale3250 = computeInnerScaleAuthority3250(
            input3250 = input3250,
            audits3250 = physicalAudit3250,
            authorityAudits3250 = authorityAudits3250,
            poseBaseCandidate3250 = poseBaseCandidate3250
        )
        data class ScaleEval3250(
            val candidate3250: PoseCandidate3250,
            val observed3250: ObservedScore3250,
            val authority3250: PiecePhysicalAuthorityScore3250,
            val score3250: Float
        )
        fun scaleAuthorityScore3250(
            scale3250: Float,
            authority3250: PiecePhysicalAuthorityScore3250
        ): Float {
            if (!authority3250.usedForOfficial3250) return Float.NEGATIVE_INFINITY
            val medianPenalty3250 = (authority3250.innerMedian3250 / 24f).takeIf { it.isFinite() } ?: 4f
            val p90Penalty3250 = (authority3250.innerP903250 / 60f).takeIf { it.isFinite() } ?: 4f
            val targetPenalty3250 =
                abs(scale3250 - innerScale3250.scaleFromInner3250).coerceAtMost(0.08f) * 4.0f
            val lateralBonus3250 =
                (if (authority3250.nasal3250.authoritative3250) 0.12f else 0f) +
                    (if (authority3250.temporal3250.authoritative3250) 0.12f else 0f)
            val bottomBonus3250 = if (authority3250.bottom3250.authoritative3250) 0.08f else 0f
            return authority3250.innerCoverage3250 * 2.0f +
                lateralBonus3250 +
                bottomBonus3250 -
                medianPenalty3250 -
                p90Penalty3250 -
                targetPenalty3250
        }
        val scaleValuesForSearch3250 =
            if (innerScale3250.valid3250) {
                floatArrayOf(innerScale3250.scaleFromInner3250)
            } else {
                floatArrayOf(1.000f)
            }
        val scaleEvals3250 = ArrayList<ScaleEval3250>()
        for (scale3250 in scaleValuesForSearch3250) {
            val candidate3250 = poseBaseCandidate3250.copy(scale3250 = scale3250)
            val observed3250 = scoreObservedCandidate3250(input3250, observedPts3250, candidate3250)
            val fittedForScale3250 = transform3250(input3250.filPresentedLocal3250, candidate3250)
            val authorityForScale3250 = scorePhysicalAuthority3250(
                input3250 = input3250,
                audits3250 = physicalAudit3250,
                authorityAudits3250 = authorityAudits3250,
                fittedLocal3250 = fittedForScale3250
            )
            val scoreForScale3250 = scaleAuthorityScore3250(scale3250, authorityForScale3250)
            scaleEvals3250 += ScaleEval3250(candidate3250, observed3250, authorityForScale3250, scoreForScale3250)
        }
        val selectedScaleEval3250 =
            scaleEvals3250
                .filter { it.score3250.isFinite() }
                .maxByOrNull { it.score3250 }
                ?: ScaleEval3250(
                    candidate3250 = poseBaseCandidate3250,
                    observed3250 = observedBase3250,
                    authority3250 = scorePhysicalAuthority3250(
                        input3250 = input3250,
                        audits3250 = physicalAudit3250,
                        authorityAudits3250 = authorityAudits3250,
                        fittedLocal3250 = transform3250(input3250.filPresentedLocal3250, poseBaseCandidate3250)
                    ),
                    score3250 = Float.NEGATIVE_INFINITY
                )
        for (eval3250 in scaleEvals3250) {
            val scale3250 = eval3250.candidate3250.scale3250
            val selected3250 =
                abs(scale3250 - selectedScaleEval3250.candidate3250.scale3250) <= 0.0001f &&
                    eval3250.score3250 == selectedScaleEval3250.score3250
            Log.d(
                TAG,
                "PIECE_FINAL_SCALE_PROBE3250[${eye3250.wireName3250}] " +
                    "scale=${fmt33250(scale3250)} observedCoverage=${fmt33250(eval3250.observed3250.observedCoverage3250)} " +
                    "observedMedian=${fmt13250(eval3250.observed3250.observedMedian3250)} observedP90=${fmt13250(eval3250.observed3250.observedP903250)} " +
                    "innerCoverage=${fmt33250(eval3250.authority3250.innerCoverage3250)} " +
                    "innerMedian=${fmt13250(eval3250.authority3250.innerMedian3250)} innerP90=${fmt13250(eval3250.authority3250.innerP903250)} " +
                    "contradictions=${eval3250.observed3250.contradictionPts3250} outerOrFramePts=${eval3250.observed3250.outerOrFramePts3250} " +
                    "nasal=${eval3250.observed3250.nasal3250.state3250} " +
                    "temporal=${eval3250.observed3250.temporal3250.state3250} top=${eval3250.observed3250.top3250.state3250} " +
                    "bottom=${eval3250.observed3250.bottom3250.state3250} selected=$selected3250 " +
                    "reason=${if (!innerScale3250.valid3250) "no_inner_width_for_scale" else if (eval3250.authority3250.usedForOfficial3250) "inner_physical_scale_candidate" else "inner_fit_not_authoritative"}"
            )
        }
        val c3250 = selectedScaleEval3250.candidate3250
        val observedSelected3250 = scoreObservedCandidate3250(input3250, observedPts3250, c3250)
        bestFinal3250 = scoreCandidate3250(c3250)
        val scaleSuggested3250 = innerScale3250.scaleFromInner3250
        val scaleApplied3250 = c3250.scale3250
        val scaleGuardReason3250 =
            if (innerScale3250.valid3250) "final_scale_authorized_by_inner_physical_xpair"
            else "final_scale_locked_1_no_inner_width_for_scale"
        val fittedLocal3250 = transform3250(input3250.filPresentedLocal3250, c3250)
        val bbox3250 = bbox3250(fittedLocal3250) ?: RectF()
        logGreenRedScaleAudit3250(
            eye3250 = eye3250,
            stage3250 = "piece_in_hole_corrected",
            scaleSuggested3250 = scaleSuggested3250,
            scaleApplied3250 = scaleApplied3250,
            bboxBefore3250 = bbox3250(input3250.filPresentedLocal3250),
            bboxAfter3250 = bbox3250,
            reason3250 = scaleGuardReason3250
        )
        val pupilOk3250 = input3250.pupilLocal3250?.let { it.x.isFinite() && it.y.isFinite() } == true
        logObservedScore3250(input3250.eye3250, observedSelected3250)
        val physicalAuthority3250 = scorePhysicalAuthority3250(
            input3250 = input3250,
            audits3250 = physicalAudit3250,
            authorityAudits3250 = authorityAudits3250,
            fittedLocal3250 = fittedLocal3250
        )
        val bboxFilPxmmDebug3250 =
            if (bbox3250.width().isFinite() &&
                bbox3250.width() > 1f &&
                input3250.hboxMm3250.isFinite() &&
                input3250.hboxMm3250 > 1f
            ) {
                bbox3250.width() / input3250.hboxMm3250
            } else {
                Float.NaN
            }
        val innerPhysicalPxmmAllowed3250 =
            innerScale3250.valid3250 &&
                    physicalAuthority3250.usedForOfficial3250 &&
                    innerScale3250.pxmmOfficial3250.isFinite() &&
                    innerScale3250.pxmmOfficial3250 > 1e-6f

        val seedPxmmAllowed3250 =
            input3250.pxPerMmSeed3250.isFinite() &&
                    input3250.pxPerMmSeed3250 > 1e-6f

        val pxmm3250 = when {
            innerPhysicalPxmmAllowed3250 -> innerScale3250.pxmmOfficial3250
            seedPxmmAllowed3250 -> input3250.pxPerMmSeed3250
            else -> Float.NaN
        }

        val pxmmSource3250 = when {
            innerPhysicalPxmmAllowed3250 -> "INNER_PHYSICAL_XPAIR"
            seedPxmmAllowed3250 -> "INNER_SCANLINE_WIDTH_SEED"
            else -> "NO_SCALE_AUTHORITY"
        }
        logPieceInnerScale3250(
            input3250 = input3250,
            innerScale3250 = innerScale3250,
            bboxFilPxmmDebug3250 = bboxFilPxmmDebug3250,
            selectedPxmm3250 = pxmm3250,
            selectedScale3250 = c3250.scale3250,
            usedForOfficial3250 = innerPhysicalPxmmAllowed3250 || seedPxmmAllowed3250
        )
        logPieceScaleAuthority3250(
            input3250 = input3250,
            source3250 = pxmmSource3250,
            official3250 = innerPhysicalPxmmAllowed3250 || seedPxmmAllowed3250
        )
        val drawableFitDebug3250 =
            fittedLocal3250.size >= 8 &&
                observedSelected3250.observedUsefulPts3250 >= 8 &&
                observedSelected3250.observedCoverage3250 >= 0.25f &&
                observedSelected3250.observedMedian3250 <= 32f &&
                observedSelected3250.observedP903250 <= 70f
        val coverageOfficialOk3250 =
            physicalAuthority3250.usedForOfficial3250 ||
                    seedPxmmAllowed3250
        val pxmmOk3250 = pxmm3250.isFinite() && pxmm3250 > 1e-6f
        val officialByCoverage3250 =
            coverageOfficialOk3250 &&
                pxmmOk3250 &&
                pupilOk3250
        val valid3250 = officialByCoverage3250 || drawableFitDebug3250
        val estimatedFit3250 =
            drawableFitDebug3250 &&
                observedSelected3250.observedCoverage3250 < 0.70f &&
                pupilOk3250
        val scaleGuessOnly3250 =
            drawableFitDebug3250 &&
                !physicalAuthority3250.usedForOfficial3250
        val scaleAtMax3250 = false
        val status3250 = when {
            officialByCoverage3250 -> MetricAuthorityStatus3250.OFFICIAL_VALID
            drawableFitDebug3250 && !innerScale3250.valid3250 && !seedPxmmAllowed3250 -> MetricAuthorityStatus3250.SCALE_GUESS_ONLY
            physicalAuthority3250.outerDominated3250 -> MetricAuthorityStatus3250.OUTER_DOMINATED_FIT
            scaleGuessOnly3250 && !seedPxmmAllowed3250 -> MetricAuthorityStatus3250.SCALE_GUESS_ONLY
            estimatedFit3250 -> MetricAuthorityStatus3250.ESTIMATED
            drawableFitDebug3250 -> MetricAuthorityStatus3250.DEBUG_ONLY
            else -> MetricAuthorityStatus3250.INVALID_PHYSICAL
        }
        val reason3250 = when {
            officialByCoverage3250 && innerPhysicalPxmmAllowed3250 -> "ok_inner_physical_xpair_piece_in_hole"
            officialByCoverage3250 && seedPxmmAllowed3250 -> "ok_seed_inner_scanline_width_piece_in_hole"
            !pupilOk3250 -> "no_pupil_landmark"
            !innerScale3250.valid3250 && !seedPxmmAllowed3250 -> "no_inner_width_for_scale"
            !innerScale3250.valid3250 && seedPxmmAllowed3250 -> "seed_inner_scanline_width_scale"
            physicalAuthority3250.outerDominated3250 -> "inner_physical_not_authoritative_outer_dominated"
            scaleGuessOnly3250 && !seedPxmmAllowed3250 -> "inner_physical_not_authoritative"
            !pxmmOk3250 -> "no_metric_scale"
            observedSelected3250.observedCoverage3250 < 0.70f -> "estimated_observed_coverage_below_official"
            !drawableFitDebug3250 -> "debug_drawable_fit_failed"
            else -> "estimated_piece_in_hole_fit"
        }
        val winnerContributions3250 = computePhysicalCoverageContributions3250(
            input3250 = input3250,
            audits3250 = physicalAudit3250,
            fittedLocal3250 = fittedLocal3250
        )
        logPhysicalPolyAudit3250(
            input3250 = input3250,
            audits3250 = physicalAudit3250,
            stage3250 = "winner",
            contributions3250 = winnerContributions3250
        )
        logPhysicalCoverageSummary3250(
            input3250 = input3250,
            audits3250 = physicalAudit3250,
            contributions3250 = winnerContributions3250,
            candidate3250 = c3250
        )
        logPieceAuthority3250(input3250, physicalAuthority3250)
        dumpCorrected3250(input3250, c3250)
        dumpPieceOutput3250(input3250, physicalAudit3250, authorityAudits3250, fittedLocal3250, physicalAuthority3250)

        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_SEARCH3250[${eye3250.wireName3250}] " +
                "coarseDxRange=-32..32 coarseDyRange=-24..24 rotRange=-2..2 scaleRange=1.000..1.000 " +
                "finalScaleProbe=inner_physical_observed_width scaleRange=${fmt33250(INNER_SCALE_MIN_3250)}..${fmt33250(INNER_SCALE_MAX_3250)} " +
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
                "pxmm=${fmt33250(pxmm3250)} pxmmSource=$pxmmSource3250 " +
                "coverage=${fmt33250(observedSelected3250.observedCoverage3250)} " +
                "median=${fmt13250(observedSelected3250.observedMedian3250)} p90=${fmt13250(observedSelected3250.observedP903250)} " +
                "nasalSupport=${fmt33250(observedSelected3250.nasal3250.coverage3250)} temporalSupport=${fmt33250(observedSelected3250.temporal3250.coverage3250)} " +
                "bottomSupport=${fmt33250(observedSelected3250.bottom3250.coverage3250)} topSupport=${fmt33250(observedSelected3250.top3250.coverage3250)} " +
                "valid=$valid3250 metricValid=$officialByCoverage3250 status=$status3250 reason=$reason3250 " +
                "drawableFitDebug=$drawableFitDebug3250"
        )
        Log.d(
            TAG,
                "PIECE_FINAL_AUTHORITY3250[${eye3250.wireName3250}] " +
                "coverage=${fmt33250(physicalAuthority3250.innerCoverage3250)} threshold=inner_physical " +
                "pxmmOk=$pxmmOk3250 pupilOk=$pupilOk3250 " +
                "scaleAuthorizedByInnerPhysical=${physicalAuthority3250.usedForOfficial3250 && innerScale3250.valid3250} " +
                "officialByCoverage=$officialByCoverage3250 " +
                "p90Debug=${fmt13250(observedSelected3250.observedP903250)} " +
                "medianDebug=${fmt13250(observedSelected3250.observedMedian3250)} " +
                "usefulPtsDebug=${observedSelected3250.observedUsefulPts3250} " +
                "drawableFitDebug=$drawableFitDebug3250 metricValid=$officialByCoverage3250 status=$status3250"
        )
        Log.d(
            TAG,
            "PIECE_OFFICIAL_VALIDATION3250[${eye3250.wireName3250}] " +
                "coverageOk=$coverageOfficialOk3250 coverageThreshold=0.700 " +
                "p90Debug=${fmt13250(observedSelected3250.observedP903250)} " +
                "nasalState=${observedSelected3250.nasal3250.state3250} " +
                "temporalState=${observedSelected3250.temporal3250.state3250} " +
                "bottomState=${observedSelected3250.bottom3250.state3250} topState=${observedSelected3250.top3250.state3250} " +
                "scaleAtMax=$scaleAtMax3250 sectorsDebugOnly=true " +
                "innerPhysicalOfficial=${physicalAuthority3250.usedForOfficial3250} outerDominated=${physicalAuthority3250.outerDominated3250} " +
                "official=$officialByCoverage3250 metricValid=$officialByCoverage3250 reason=$reason3250"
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
            valid3250 = valid3250,
            metricValid3250 = officialByCoverage3250,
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
        val seed3250 = input3250.seedPose3250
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

    private enum class PhysicalSide3250 {
        INNER_PHYSICAL,
        PROBABLE_INNER,
        OUTER_OR_BODY,
        AMBIGUOUS
    }

    private data class SourcedEvidencePoly3250(
        val polyId3250: Int,
        val source3250: String,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250
    )

    private data class PhysicalPolyAudit3250(
        val polyId3250: Int,
        val source3250: String,
        val sector3250: String,
        val distanceToPupil3250: Float,
        val distanceToFil3250: Float,
        val closeToFil3250: Boolean,
        val observedUsablePts3250: Int,
        val physicalSide3250: PhysicalSide3250,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250
    )

    private data class PhysicalCoverageContribution3250(
        var candidateHitSamples3250: Int = 0,
        var observedCoveredPts3250: Int = 0
    )

    private data class PhysicalAuthoritySector3250(
        val pts3250: Int,
        val covered3250: Int,
        val coverage3250: Float,
        val median3250: Float,
        val p903250: Float,
        val authoritative3250: Boolean
    )

    private data class PiecePhysicalAuthorityScore3250(
        val innerPts3250: Int,
        val outerPts3250: Int,
        val innerCoverage3250: Float,
        val outerCoverage3250: Float,
        val innerMedian3250: Float,
        val innerP903250: Float,
        val outerDominated3250: Boolean,
        val usedForMove3250: Boolean,
        val usedForOfficial3250: Boolean,
        val reason3250: String,
        val nasal3250: PhysicalAuthoritySector3250,
        val temporal3250: PhysicalAuthoritySector3250,
        val bottom3250: PhysicalAuthoritySector3250,
        val top3250: PhysicalAuthoritySector3250
    )

    private data class InnerXPairSide3250(
        val x3250: Float,
        val y3250: Float,
        val source3250: String,
        val pts3250: Int
    )

    private data class InnerScaleAuthority3250(
        val tested3250: Int,
        val selected3250: Boolean,
        val innerObservedWidthPx3250: Float,
        val filSeedWidthPx3250: Float,
        val filComparableWidthPx3250: Float,
        val filComparableWidthMm3250: Float,
        val hboxMm3250: Float,
        val scaleFromInner3250: Float,
        val pxmmOfficial3250: Float,
        val valid3250: Boolean,
        val reason3250: String,
        val nasalInnerX3250: Float,
        val temporalInnerX3250: Float,
        val nasalSource3250: String,
        val temporalSource3250: String,
        val score3250: Float
    )

    private data class AuditPoint3250(
        val p3250: PointF,
        val polyId3250: Int
    )

    private data class NearestAuditPoint3250(
        val polyId3250: Int,
        val dist3250: Float
    )

    private data class SeedFilValidationStats3250(
        val matches3250: Boolean,
        val meanDist3250: Float,
        val p903250: Float,
        val reason3250: String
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

        val nasalFilSamples3250 = fittedSamples3250.filter {
            sectorOfPoint3250(it, fittedBox3250, input3250.eye3250) == "NASAL"
        }
        val temporalFilSamples3250 = fittedSamples3250.filter {
            sectorOfPoint3250(it, fittedBox3250, input3250.eye3250) == "TEMPORAL"
        }
        val bottomFilSamples3250 = fittedSamples3250.filter {
            sectorOfPoint3250(it, fittedBox3250, input3250.eye3250) == "BOTTOM"
        }
        val topFilSamples3250 = fittedSamples3250.filter {
            sectorOfPoint3250(it, fittedBox3250, input3250.eye3250) == "TOP"
        }

        val nasalFilIndex3250 = EvidenceIndex3250(nasalFilSamples3250)
        val temporalFilIndex3250 = EvidenceIndex3250(temporalFilSamples3250)
        val bottomFilIndex3250 = EvidenceIndex3250(bottomFilSamples3250)
        val topFilIndex3250 = EvidenceIndex3250(topFilSamples3250)

        fun nearestFilDistForSector3250(
            sector3250: String,
            p3250: PointF
        ): Float =
            when (sector3250) {
                "NASAL" -> nasalFilIndex3250.nearest3250(p3250)
                "TEMPORAL" -> temporalFilIndex3250.nearest3250(p3250)
                "BOTTOM" -> bottomFilIndex3250.nearest3250(p3250)
                "TOP" -> topFilIndex3250.nearest3250(p3250)
                else -> Float.POSITIVE_INFINITY
            }

        val evals3250 = observedPts3250.map { p3250 ->
            val sector3250 = sectorOfPoint3250(p3250, fittedBox3250, input3250.eye3250)
            val dist3250 = nearestFilDistForSector3250(sector3250, p3250)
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
        val filBox3250 = bbox3250(input3250.seedPose3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 })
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
        if (!DEBUG_PIECE_LEGACY_DUMPS_3250) return
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        drawPolysBySector3250(c3250, evidencePolys3250, filBox3250, input3250.eye3250)
        drawPolyline3250(c3250, input3250.seedPose3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 }, Color.CYAN, 2.2f)
        saveDebug3250(input3250.ctx3250, bmp3250, "PIECE_INPUT_POLYS3250_${input3250.eye3250.wireName3250}")
    }

    private fun logAndDumpSeed3250(input3250: PieceInHoleFitInput3250) {
        val seed3250 = input3250.seedPose3250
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
            reason3250 = "piece_seed_output_compares_presented_cyan_to_seed_yellow"
        )
        dumpSeedFilValidation3250(input3250)
        dumpSeedFilRecalcCompare3250(input3250)
        if (!DEBUG_PIECE_LEGACY_DUMPS_3250) return
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        drawPolyline3250(c3250, input3250.filPresentedLocal3250, Color.CYAN, 2.0f)
        drawPolyline3250(c3250, seedFil3250, Color.YELLOW, 2.8f)
        drawSeedWindows3250(c3250, seed3250.windows3250)
        drawSeedHits3250(c3250, seed3250.hits3250)
        drawPupilAndDirections3250(c3250, input3250)
        saveDebug3250(input3250.ctx3250, bmp3250, "PIECE_SEED_OUTPUT3250_${input3250.eye3250.wireName3250}")
    }

    private fun dumpCorrected3250(
        input3250: PieceInHoleFitInput3250,
        candidate3250: PoseCandidate3250
    ) {
        if (!DEBUG_PIECE_LEGACY_DUMPS_3250) return
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        val evidence3250 = input3250.holeEvidencePolys3250 + input3250.evidencePolys3250
        val finalPts3250 = transform3250(input3250.filPresentedLocal3250, candidate3250)
        drawPolysBySector3250(c3250, evidence3250, bbox3250(finalPts3250), input3250.eye3250)
        drawPolyline3250(c3250, input3250.seedPose3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 }, Color.rgb(0, 120, 255), 2.2f)
        drawPolyline3250(c3250, finalPts3250, Color.RED, 2.8f)
        saveDebug3250(input3250.ctx3250, bmp3250, "PIECE_IN_HOLE_CORRECTED3250_${input3250.eye3250.wireName3250}")
    }

    private fun dumpPieceInput3250(
        input3250: PieceInHoleFitInput3250,
        audits3250: List<PhysicalPolyAudit3250>,
        authorityAudits3250: List<PhysicalPolyAudit3250>
    ) {
        if (!DEBUG_PIECE_IO_DUMPS_3250) return
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        drawPhysicalEvidence3250(c3250, audits3250, authorityAudits3250)
        drawPolyline3250(c3250, input3250.filPresentedLocal3250, Color.rgb(0, 230, 255), 3.0f)
        drawPupilAndDirections3250(c3250, input3250)
        val name3250 = "PIECE_IN_HOLE_INPUT3250_${input3250.eye3250.wireName3250}"
        saveDebug3250(input3250.ctx3250, bmp3250, name3250, exactName3250 = true)
        Log.d(
            TAG,
            "PIECE_IN_HOLE_DUMP3250[${input3250.eye3250.wireName3250}] kind=input name=$name3250 " +
                "filPts=${input3250.filPresentedLocal3250.size} evidencePolys=${audits3250.size} authorityPolys=${authorityAudits3250.size}"
        )
    }

    private fun dumpPieceOutput3250(
        input3250: PieceInHoleFitInput3250,
        audits3250: List<PhysicalPolyAudit3250>,
        authorityAudits3250: List<PhysicalPolyAudit3250>,
        fittedLocal3250: List<PointF>,
        authority3250: PiecePhysicalAuthorityScore3250
    ) {
        if (!DEBUG_PIECE_IO_DUMPS_3250) return
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        drawPhysicalEvidence3250(c3250, audits3250, authorityAudits3250)
        val filColor3250 =
            if (authority3250.usedForOfficial3250) Color.rgb(0, 235, 80)
            else if (authority3250.outerDominated3250) Color.rgb(255, 80, 40)
            else Color.rgb(40, 130, 255)
        drawPolyline3250(c3250, fittedLocal3250, filColor3250, 3.4f)
        drawPupilAndDirections3250(c3250, input3250)
        val name3250 = "PIECE_IN_HOLE_OUTPUT3250_${input3250.eye3250.wireName3250}"
        saveDebug3250(input3250.ctx3250, bmp3250, name3250, exactName3250 = true)
        Log.d(
            TAG,
            "PIECE_IN_HOLE_DUMP3250[${input3250.eye3250.wireName3250}] kind=output name=$name3250 " +
                "filPts=${fittedLocal3250.size} official=${authority3250.usedForOfficial3250} reason=${authority3250.reason3250}"
        )
    }

    private fun drawPhysicalEvidence3250(
        c3250: Canvas,
        audits3250: List<PhysicalPolyAudit3250>,
        authorityAudits3250: List<PhysicalPolyAudit3250>
    ) {
        val authorityById3250 = authorityAudits3250.associateBy { it.polyId3250 }
        audits3250.forEach { audit3250 ->
            val selected3250 = authorityById3250[audit3250.polyId3250]
            val side3250 = selected3250?.physicalSide3250 ?: audit3250.physicalSide3250
            val color3250 = when (side3250) {
                PhysicalSide3250.INNER_PHYSICAL -> Color.rgb(0, 245, 80)
                PhysicalSide3250.PROBABLE_INNER -> Color.rgb(0, 170, 255)
                PhysicalSide3250.OUTER_OR_BODY -> Color.rgb(255, 110, 35)
                PhysicalSide3250.AMBIGUOUS -> Color.rgb(170, 170, 170)
            }
            val width3250 = when (side3250) {
                PhysicalSide3250.INNER_PHYSICAL -> 3.0f
                PhysicalSide3250.PROBABLE_INNER -> 2.4f
                PhysicalSide3250.OUTER_OR_BODY -> 1.7f
                PhysicalSide3250.AMBIGUOUS -> 1.2f
            }
            drawPolyline3250(c3250, audit3250.poly3250.pointsLocal, color3250, width3250)
        }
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

    private fun buildSourcedEvidencePolys3250(
        input3250: PieceInHoleFitInput3250
    ): List<SourcedEvidencePoly3250> {
        val out3250 = ArrayList<SourcedEvidencePoly3250>()

        fun addAll3250(
            source3250: String,
            polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
        ) {
            polys3250.forEach { poly3250 ->
                out3250 += SourcedEvidencePoly3250(
                    polyId3250 = out3250.size,
                    source3250 = source3250,
                    poly3250 = poly3250
                )
            }
        }

        addAll3250("officialOuter", input3250.holeEvidencePolys3250)
        addAll3250("officialInner", input3250.evidencePolys3250)

        return out3250
    }

    private fun buildPhysicalPolyAudit3250(
        input3250: PieceInHoleFitInput3250,
        sourcedPolys3250: List<SourcedEvidencePoly3250>,
        referenceFilLocal3250: List<PointF>
    ): List<PhysicalPolyAudit3250> {
        val filBox3250 = bbox3250(referenceFilLocal3250)
        val preliminary3250 = sourcedPolys3250.map { sourced3250 ->
            val poly3250 = sourced3250.poly3250
            val sector3250 = dominantSector3250(poly3250, filBox3250, input3250.eye3250)
            val distanceToPupil3250 = input3250.pupilLocal3250?.let { pupil3250 ->
                medianDistanceToPoint3250(poly3250.pointsLocal, pupil3250)
            } ?: Float.NaN
            val distanceToFil3250 =
                minDistanceToPolyline3250(poly3250.pointsLocal, referenceFilLocal3250)
            PhysicalPolyAudit3250(
                polyId3250 = sourced3250.polyId3250,
                source3250 = sourced3250.source3250,
                sector3250 = sector3250,
                distanceToPupil3250 = distanceToPupil3250,
                distanceToFil3250 = distanceToFil3250,
                closeToFil3250 = distanceToFil3250.isFinite() && distanceToFil3250 <= HIT_DIST_PX_3250,
                observedUsablePts3250 = poly3250.pointsLocal.count { p3250 ->
                    p3250.x.isFinite() && p3250.y.isFinite() && !hardMaskHit3250(input3250, p3250)
                },
                physicalSide3250 = when (sourced3250.source3250) {
                    "officialInner" -> PhysicalSide3250.INNER_PHYSICAL
                    "officialOuter" -> PhysicalSide3250.OUTER_OR_BODY
                    else -> PhysicalSide3250.AMBIGUOUS
                },
                poly3250 = poly3250
            )
        }
        val sideByPolyId3250 = HashMap<Int, PhysicalSide3250>()
        preliminary3250.groupBy { it.sector3250 }.forEach { (_, sectorAudits3250) ->
            val finite3250 = sectorAudits3250.filter { it.distanceToPupil3250.isFinite() }
            val minDistance3250 = finite3250.minOfOrNull { it.distanceToPupil3250 } ?: Float.NaN
            val maxDistance3250 = finite3250.maxOfOrNull { it.distanceToPupil3250 } ?: Float.NaN
            val separated3250 =
                minDistance3250.isFinite() &&
                        maxDistance3250.isFinite() &&
                        maxDistance3250 - minDistance3250 >= PHYSICAL_SIDE_SEPARATION_PX_3250
            sectorAudits3250.forEach { audit3250 ->
                val side3250 = when {
                    separated3250 && audit3250.distanceToPupil3250 <= minDistance3250 + PHYSICAL_SIDE_SEPARATION_PX_3250 ->
                        PhysicalSide3250.INNER_PHYSICAL

                    separated3250 && audit3250.distanceToPupil3250.isFinite() ->
                        PhysicalSide3250.OUTER_OR_BODY

                    else ->
                        physicalSideByReferenceBox3250(
                            sector3250 = audit3250.sector3250,
                            poly3250 = audit3250.poly3250,
                            filBox3250 = filBox3250,
                            eye3250 = input3250.eye3250
                        )
                }
                sideByPolyId3250[audit3250.polyId3250] = side3250
            }
        }
        return preliminary3250

    }

    private fun fitAuthorityAudits3250(
        audits3250: List<PhysicalPolyAudit3250>
    ): List<PhysicalPolyAudit3250> {
        val out3250 = ArrayList<PhysicalPolyAudit3250>()
        audits3250.groupBy { it.sector3250 }.forEach { (_, sectorAudits3250) ->
            val inner3250 = sectorAudits3250
                .filter {
                    it.physicalSide3250 == PhysicalSide3250.INNER_PHYSICAL &&
                        it.closeToFil3250 &&
                        it.observedUsablePts3250 > 0
                }
            if (inner3250.isNotEmpty()) {
                out3250 += inner3250
                return@forEach
            }

            val compatibleSingleLine3250 = sectorAudits3250
                .filter {
                    it.physicalSide3250 != PhysicalSide3250.OUTER_OR_BODY &&
                        it.closeToFil3250 &&
                        it.observedUsablePts3250 > 0 &&
                        lineOrientationCompatibleWithSector3250(it)
                }
            if (compatibleSingleLine3250.size == 1) {
                out3250 += compatibleSingleLine3250.first().copy(physicalSide3250 = PhysicalSide3250.PROBABLE_INNER)
            } else if (
                compatibleSingleLine3250.size > 1 &&
                sectorAudits3250.none { it.physicalSide3250 == PhysicalSide3250.OUTER_OR_BODY }
            ) {
                out3250 += compatibleSingleLine3250.minBy { it.distanceToFil3250 }.copy(physicalSide3250 = PhysicalSide3250.PROBABLE_INNER)
            }
        }
        return out3250.ifEmpty {
            audits3250
                .filter {
                    it.physicalSide3250 != PhysicalSide3250.OUTER_OR_BODY &&
                        it.closeToFil3250 &&
                        it.observedUsablePts3250 > 0
                }
                .map { it.copy(physicalSide3250 = PhysicalSide3250.PROBABLE_INNER) }
        }
    }

    private fun lineOrientationCompatibleWithSector3250(audit3250: PhysicalPolyAudit3250): Boolean {
        val box3250 = bbox3250(audit3250.poly3250.pointsLocal) ?: return false
        val spanX3250 = box3250.width().coerceAtLeast(1f)
        val spanY3250 = box3250.height().coerceAtLeast(1f)
        return when (audit3250.sector3250) {
            "TOP", "BOTTOM" -> spanX3250 >= spanY3250 * 1.05f
            "NASAL", "TEMPORAL" -> spanY3250 >= spanX3250 * 0.80f
            else -> false
        }
    }

    private fun computePhysicalCoverageContributions3250(
        input3250: PieceInHoleFitInput3250,
        audits3250: List<PhysicalPolyAudit3250>,
        fittedLocal3250: List<PointF>
    ): Map<Int, PhysicalCoverageContribution3250> {
        val out3250 = audits3250.associate { it.polyId3250 to PhysicalCoverageContribution3250() }.toMutableMap()
        val auditPoints3250 = audits3250.flatMap { audit3250 ->
            audit3250.poly3250.pointsLocal
                .filter { it.x.isFinite() && it.y.isFinite() }
                .map { p3250 -> AuditPoint3250(p3250, audit3250.polyId3250) }
        }
        val fittedSamples3250 = downsample3250(fittedLocal3250, MAX_FIL_SAMPLES_3250)
        fittedSamples3250.forEach { filPoint3250 ->
            val nearest3250 = nearestAuditPoint3250(filPoint3250, auditPoints3250) ?: return@forEach
            if (nearest3250.dist3250 <= HIT_DIST_PX_3250) {
                out3250[nearest3250.polyId3250]?.candidateHitSamples3250 =
                    (out3250[nearest3250.polyId3250]?.candidateHitSamples3250 ?: 0) + 1
            }
        }
        auditPoints3250.forEach { auditPoint3250 ->
            if (hardMaskHit3250(input3250, auditPoint3250.p3250)) return@forEach
            val dist3250 = nearestDistance3250(auditPoint3250.p3250, fittedSamples3250)
            if (dist3250 <= OBSERVED_BAND_PX_3250) {
                out3250[auditPoint3250.polyId3250]?.observedCoveredPts3250 =
                    (out3250[auditPoint3250.polyId3250]?.observedCoveredPts3250 ?: 0) + 1
            }
        }
        return out3250
    }

    private fun logPhysicalPolyAudit3250(
        input3250: PieceInHoleFitInput3250,
        audits3250: List<PhysicalPolyAudit3250>,
        stage3250: String,
        contributions3250: Map<Int, PhysicalCoverageContribution3250>
    ) {
        audits3250.forEach { audit3250 ->
            val contribution3250 = contributions3250[audit3250.polyId3250]
            val usedForCandidate3250 =
                contribution3250?.let { it.candidateHitSamples3250 > 0 } ?: audit3250.closeToFil3250
            val usedForObserved3250 =
                contribution3250?.let { it.observedCoveredPts3250 > 0 } ?: (audit3250.closeToFil3250 && audit3250.observedUsablePts3250 > 0)
            Log.d(
                TAG,
                "PIECE_PHYSICAL_POLY_AUDIT3250[${input3250.eye3250.wireName3250}] " +
                    "stage=$stage3250 polyId=${audit3250.polyId3250} source=${audit3250.source3250} " +
                    "sector=${audit3250.sector3250} distanceToPupil=${fmt13250(audit3250.distanceToPupil3250)} " +
                    "distanceToFil=${fmt13250(audit3250.distanceToFil3250)} physicalSide=${audit3250.physicalSide3250} " +
                    "closeToFil=${audit3250.closeToFil3250} usedForCandidateCoverage=$usedForCandidate3250 " +
                    "usedForObservedCoverage=$usedForObserved3250 pts=${audit3250.poly3250.pointsLocal.size} " +
                    "observedUsablePts=${audit3250.observedUsablePts3250} " +
                    "candidateHitSamples=${contribution3250?.candidateHitSamples3250 ?: 0} " +
                    "observedCoveredPts=${contribution3250?.observedCoveredPts3250 ?: 0} " +
                    "conceptualAuthority=${audit3250.physicalSide3250 == PhysicalSide3250.INNER_PHYSICAL} " +
                    "scoreChanged=true rule=inner_physical_and_probable_inner_move_outer_debug"
            )
        }
    }

    private fun logPhysicalCoverageSummary3250(
        input3250: PieceInHoleFitInput3250,
        audits3250: List<PhysicalPolyAudit3250>,
        contributions3250: Map<Int, PhysicalCoverageContribution3250>,
        candidate3250: PoseCandidate3250
    ) {
        fun candidateSum3250(side3250: PhysicalSide3250): Int =
            audits3250.filter { it.physicalSide3250 == side3250 }
                .sumOf { contributions3250[it.polyId3250]?.candidateHitSamples3250 ?: 0 }

        fun observedSum3250(side3250: PhysicalSide3250): Int =
            audits3250.filter { it.physicalSide3250 == side3250 }
                .sumOf { contributions3250[it.polyId3250]?.observedCoveredPts3250 ?: 0 }

        val outerCandidate3250 = candidateSum3250(PhysicalSide3250.OUTER_OR_BODY)
        val innerCandidate3250 = candidateSum3250(PhysicalSide3250.INNER_PHYSICAL)
        val ambiguousCandidate3250 = candidateSum3250(PhysicalSide3250.AMBIGUOUS)
        val outerObserved3250 = observedSum3250(PhysicalSide3250.OUTER_OR_BODY)
        val innerObserved3250 = observedSum3250(PhysicalSide3250.INNER_PHYSICAL)
        val ambiguousObserved3250 = observedSum3250(PhysicalSide3250.AMBIGUOUS)
        Log.d(
            TAG,
            "PIECE_PHYSICAL_COVERAGE_SUMMARY3250[${input3250.eye3250.wireName3250}] " +
                "dx=${fmt13250(candidate3250.dx3250)} dy=${fmt13250(candidate3250.dy3250)} rot=${fmt13250(candidate3250.rotDeg3250)} " +
                "candidateInnerHitSamples=$innerCandidate3250 candidateOuterHitSamples=$outerCandidate3250 " +
                "candidateAmbiguousHitSamples=$ambiguousCandidate3250 observedInnerCoveredPts=$innerObserved3250 " +
                "observedOuterCoveredPts=$outerObserved3250 observedAmbiguousCoveredPts=$ambiguousObserved3250 " +
                "outerCanInfluenceCurrentScore=false outerDebugHits=${outerCandidate3250 > 0 || outerObserved3250 > 0} " +
                "scoreChanged=true weightsChanged=true finalAcceptanceChanged=true"
        )
    }

    private fun scorePhysicalAuthority3250(
        input3250: PieceInHoleFitInput3250,
        audits3250: List<PhysicalPolyAudit3250>,
        authorityAudits3250: List<PhysicalPolyAudit3250>,
        fittedLocal3250: List<PointF>
    ): PiecePhysicalAuthorityScore3250 {
        val fittedSamples3250 = downsample3250(fittedLocal3250, MAX_FIL_SAMPLES_3250)
        val authorityIds3250 = authorityAudits3250.map { it.polyId3250 }.toSet()
        val innerAudits3250 = audits3250.filter { it.physicalSide3250 == PhysicalSide3250.INNER_PHYSICAL }
        val outerAudits3250 = audits3250.filter { it.physicalSide3250 == PhysicalSide3250.OUTER_OR_BODY }
        val innerDistsBySector3250 =
            pointDistancesBySector3250(input3250, innerAudits3250, fittedSamples3250)

        val outerDistsBySector3250 =
            pointDistancesBySector3250(input3250, outerAudits3250, fittedSamples3250)

        val moveDistsBySector3250 =
            pointDistancesBySector3250(
                input3250,
                authorityAudits3250.filter { it.polyId3250 in authorityIds3250 },
                fittedSamples3250
            )

        /*
         * Autoridad física oficial:
         * TOP NO participa.
         *
         * TOP puede existir, se loguea como sector,
         * pero no mejora innerCoverage / median / p90 / usedForOfficial.
         */
        val innerCoreDists3250 =
            innerDistsBySector3250["NASAL"].orEmpty() +
                    innerDistsBySector3250["TEMPORAL"].orEmpty() +
                    innerDistsBySector3250["BOTTOM"].orEmpty()

        val outerCoreDists3250 =
            outerDistsBySector3250["NASAL"].orEmpty() +
                    outerDistsBySector3250["TEMPORAL"].orEmpty() +
                    outerDistsBySector3250["BOTTOM"].orEmpty()

        val moveCorePts3250 =
            moveDistsBySector3250["NASAL"].orEmpty() +
                    moveDistsBySector3250["TEMPORAL"].orEmpty() +
                    moveDistsBySector3250["BOTTOM"].orEmpty()

        val innerCoverage3250 =
            coverage3250(innerCoreDists3250, OBSERVED_BAND_PX_3250)

        val outerCoverage3250 =
            coverage3250(outerCoreDists3250, OBSERVED_BAND_PX_3250)
        val nasal3250 = authoritySector3250(innerDistsBySector3250["NASAL"].orEmpty())
        val temporal3250 = authoritySector3250(innerDistsBySector3250["TEMPORAL"].orEmpty())
        val bottom3250 = authoritySector3250(innerDistsBySector3250["BOTTOM"].orEmpty())
        val top3250 = authoritySector3250(innerDistsBySector3250["TOP"].orEmpty())
        val lateralOk3250 = nasal3250.authoritative3250 || temporal3250.authoritative3250
        val lateralPairOk3250 = nasal3250.authoritative3250 && temporal3250.authoritative3250
        val bottomOk3250 = bottom3250.authoritative3250
        val innerPhysicalEnough3250 =
            innerCoreDists3250.size >= 12 &&
                    lateralOk3250 &&
                    (bottomOk3250 || lateralPairOk3250)

        val fitAgainstInnerGood3250 =
            innerCoverage3250 >= 0.58f &&
                    percentile3250(innerCoreDists3250, 0.50f).let { it.isFinite() && it <= 18f } &&
                    percentile3250(innerCoreDists3250, 0.90f).let { it.isFinite() && it <= 40f }

        val outerDominated3250 =
            outerCoreDists3250.size >= 8 &&
                    (
                            outerCoreDists3250.size > innerCoreDists3250.size * 3 / 2 ||
                                    outerCoverage3250 > innerCoverage3250 + 0.12f
                            )

        val usedForMove3250 = moveCorePts3250.size >= 8
        val usedForOfficial3250 =
            usedForMove3250 &&
                innerPhysicalEnough3250 &&
                fitAgainstInnerGood3250
        val reason3250 = when {
            usedForOfficial3250 -> "ok_inner_physical_piece_in_hole"
            innerCoreDists3250.isEmpty() -> "no_inner_physical_evidence"
            !lateralOk3250 -> "inner_lateral_not_authoritative"
            !innerPhysicalEnough3250 -> "inner_physical_not_enough"
            !fitAgainstInnerGood3250 -> "fit_against_inner_not_good"
            outerDominated3250 -> "outer_dominated_debug_inner_not_authoritative"
            !usedForMove3250 -> "no_authority_evidence_for_move"
            else -> "inner_physical_not_authoritative"
        }
        return PiecePhysicalAuthorityScore3250(
            innerPts3250 = innerCoreDists3250.size,
            outerPts3250 = outerCoreDists3250.size,
            innerCoverage3250 = innerCoverage3250,
            outerCoverage3250 = outerCoverage3250,
            innerMedian3250 = percentile3250(innerCoreDists3250, 0.50f),
            innerP903250 = percentile3250(innerCoreDists3250, 0.90f),
            outerDominated3250 = outerDominated3250,
            usedForMove3250 = usedForMove3250,
            usedForOfficial3250 = usedForOfficial3250,
            reason3250 = reason3250,
            nasal3250 = nasal3250,
            temporal3250 = temporal3250,
            bottom3250 = bottom3250,
            top3250 = top3250
        )
    }

    private fun computeInnerScaleAuthority3250(
        input3250: PieceInHoleFitInput3250,
        audits3250: List<PhysicalPolyAudit3250>,
        authorityAudits3250: List<PhysicalPolyAudit3250>,
        poseBaseCandidate3250: PoseCandidate3250
    ): InnerScaleAuthority3250 {
        val fittedSeed3250 = transform3250(
            input3250.filPresentedLocal3250,
            poseBaseCandidate3250.copy(scale3250 = 1.000f)
        )
        val fittedSeedBox3250 = bbox3250(fittedSeed3250)
        val filSeedWidthPx3250 = fittedSeedBox3250?.width() ?: Float.NaN
        val hboxMm3250 = input3250.hboxMm3250
        val pupilY3250 = input3250.pupilLocal3250?.y
        val yLine3250 =
            if (pupilY3250 != null && pupilY3250.isFinite()) pupilY3250
            else fittedSeedBox3250?.centerY() ?: Float.NaN
        val bandPx3250 =
            fittedSeedBox3250?.height()
                ?.takeIf { it.isFinite() && it > 1f }
                ?.let { max(10f, it * 0.20f) }
                ?: 18f
        val innerAudits3250 = audits3250.filter {
            it.physicalSide3250 == PhysicalSide3250.INNER_PHYSICAL &&
                it.observedUsablePts3250 > 0
        }
        val nasalCandidates3250 = innerXPairSideCandidates3250(input3250, innerAudits3250, "NASAL", yLine3250, bandPx3250)
        val temporalCandidates3250 = innerXPairSideCandidates3250(input3250, innerAudits3250, "TEMPORAL", yLine3250, bandPx3250)
        data class PairCandidate3250(
            val nasal3250: InnerXPairSide3250,
            val temporal3250: InnerXPairSide3250,
            val observedWidthPx3250: Float,
            val filComparableWidthPx3250: Float,
            val filComparableWidthMm3250: Float,
            val scaleCandidate3250: Float,
            val pxmmCandidate3250: Float,
            val score3250: Float,
            val valid3250: Boolean,
            val reason3250: String
        )
        fun invalidAuthority3250(tested3250: Int, reason3250: String): InnerScaleAuthority3250 =
            InnerScaleAuthority3250(
                tested3250 = tested3250,
                selected3250 = false,
                innerObservedWidthPx3250 = Float.NaN,
                filSeedWidthPx3250 = filSeedWidthPx3250,
                filComparableWidthPx3250 = Float.NaN,
                filComparableWidthMm3250 = Float.NaN,
                hboxMm3250 = hboxMm3250,
                scaleFromInner3250 = Float.NaN,
                pxmmOfficial3250 = Float.NaN,
                valid3250 = false,
                reason3250 = reason3250,
                nasalInnerX3250 = Float.NaN,
                temporalInnerX3250 = Float.NaN,
                nasalSource3250 = "none",
                temporalSource3250 = "none",
                score3250 = Float.NEGATIVE_INFINITY
            )
        if (nasalCandidates3250.isEmpty() || temporalCandidates3250.isEmpty()) {
            return invalidAuthority3250(
                tested3250 = 0,
                reason3250 = "no_inner_lateral_pair_for_scale"
            )
        }
        if (!hboxMm3250.isFinite() || hboxMm3250 <= 1f) {
            return invalidAuthority3250(
                tested3250 = nasalCandidates3250.size * temporalCandidates3250.size,
                reason3250 = "invalid_hbox_for_inner_xpair"
            )
        }
        if (!filSeedWidthPx3250.isFinite() || filSeedWidthPx3250 <= 1f) {
            return invalidAuthority3250(
                tested3250 = nasalCandidates3250.size * temporalCandidates3250.size,
                reason3250 = "invalid_fil_seed_width"
            )
        }

        val testedPairs3250 = ArrayList<PairCandidate3250>()
        nasalCandidates3250.forEach { nasal3250 ->
            temporalCandidates3250.forEach { temporal3250 ->
                val observedWidthPx3250 = abs(temporal3250.x3250 - nasal3250.x3250)
                val pairY3250 = listOf(nasal3250.y3250, temporal3250.y3250)
                    .filter { it.isFinite() }
                    .let { if (it.isEmpty()) Float.NaN else it.average().toFloat() }
                val pairDeltaY3250 =
                    if (nasal3250.y3250.isFinite() && temporal3250.y3250.isFinite()) abs(nasal3250.y3250 - temporal3250.y3250)
                    else Float.POSITIVE_INFINITY
                val filComparableWidthPx3250 = filWidthAtY3250(fittedSeed3250, pairY3250, bandPx3250)
                val filComparableWidthMm3250 =
                    if (filComparableWidthPx3250.isFinite() &&
                        filComparableWidthPx3250 > 1f &&
                        filSeedWidthPx3250.isFinite() &&
                        filSeedWidthPx3250 > 1f &&
                        hboxMm3250.isFinite() &&
                        hboxMm3250 > 1f
                    ) {
                        hboxMm3250 * (filComparableWidthPx3250 / filSeedWidthPx3250)
                    } else {
                        Float.NaN
                    }
                val scaleCandidate3250 =
                    if (observedWidthPx3250.isFinite() &&
                        observedWidthPx3250 > 1f &&
                        filComparableWidthPx3250.isFinite() &&
                        filComparableWidthPx3250 > 1f
                    ) {
                        observedWidthPx3250 / filComparableWidthPx3250
                    } else {
                        Float.NaN
                    }
                val pxmmCandidate3250 =
                    if (observedWidthPx3250.isFinite() &&
                        observedWidthPx3250 > 1f &&
                        filComparableWidthMm3250.isFinite() &&
                        filComparableWidthMm3250 > 1f
                    ) {
                        observedWidthPx3250 / filComparableWidthMm3250
                    } else {
                        Float.NaN
                    }
                val crossed3250 = when (input3250.eye3250) {
                    DnpEyeLabel3250.OD -> nasal3250.x3250 <= temporal3250.x3250
                    DnpEyeLabel3250.OI -> nasal3250.x3250 >= temporal3250.x3250
                }
                val maxPairDeltaY3250 =
                    fittedSeedBox3250?.height()
                        ?.takeIf { it.isFinite() && it > 1f }
                        ?.let { max(16f, it * 0.18f) }
                        ?: 24f
                val reason3250 = when {
                    crossed3250 -> "crossed_inner_xpair"
                    !observedWidthPx3250.isFinite() || observedWidthPx3250 <= 1f -> "invalid_observed_width"
                    pairDeltaY3250 > maxPairDeltaY3250 -> "pair_y_incoherent"
                    !filComparableWidthPx3250.isFinite() || filComparableWidthPx3250 <= 1f -> "invalid_fil_comparable_width_px"
                    !filComparableWidthMm3250.isFinite() || filComparableWidthMm3250 <= 1f -> "invalid_fil_comparable_width_mm"
                    !scaleCandidate3250.isFinite() -> "invalid_scale_candidate"
                    scaleCandidate3250 !in INNER_SCALE_MIN_3250..INNER_SCALE_MAX_3250 -> "inner_xpair_scale_out_of_bounds"
                    !pxmmCandidate3250.isFinite() || pxmmCandidate3250 <= 1e-6f -> "invalid_pxmm_candidate"
                    else -> "ok_inner_physical_xpair"
                }
                val pairAuthority3250 =
                    if (reason3250 == "ok_inner_physical_xpair") {
                        val fittedForPair3250 = transform3250(
                            input3250.filPresentedLocal3250,
                            poseBaseCandidate3250.copy(scale3250 = scaleCandidate3250)
                        )
                        scorePhysicalAuthority3250(
                            input3250 = input3250,
                            audits3250 = audits3250,
                            authorityAudits3250 = authorityAudits3250,
                            fittedLocal3250 = fittedForPair3250
                        )
                    } else {
                        null
                    }
                val fitReason3250 = when {
                    reason3250 != "ok_inner_physical_xpair" -> reason3250
                    pairAuthority3250?.usedForOfficial3250 == true -> "ok_inner_physical_xpair"
                    else -> "xpair_scale_does_not_fit_inner"
                }
                val valid3250 = fitReason3250 == "ok_inner_physical_xpair"
                val yClosenessPenalty3250 =
                    if (pairY3250.isFinite() && yLine3250.isFinite()) abs(pairY3250 - yLine3250) / bandPx3250.coerceAtLeast(1f)
                    else 2.5f
                val yDeltaPenalty3250 = pairDeltaY3250 / maxPairDeltaY3250.coerceAtLeast(1f)
                val scalePenalty3250 =
                    if (scaleCandidate3250.isFinite()) abs(scaleCandidate3250 - 1f) * 6f else 10f
                val ptsScore3250 = min(1.0f, (nasal3250.pts3250 + temporal3250.pts3250).toFloat() / 36f)
                val score3250 =
                    if (valid3250) {
                        2.0f +
                            (pairAuthority3250?.innerCoverage3250 ?: 0f) * 2.0f +
                            ptsScore3250 -
                            ((pairAuthority3250?.innerMedian3250 ?: 48f) / 32f).coerceIn(0f, 3f) -
                            ((pairAuthority3250?.innerP903250 ?: 96f) / 80f).coerceIn(0f, 3f) -
                            yClosenessPenalty3250 * 0.35f -
                            yDeltaPenalty3250 * 0.50f -
                            scalePenalty3250
                    } else {
                        Float.NEGATIVE_INFINITY
                    }
                testedPairs3250 += PairCandidate3250(
                    nasal3250 = nasal3250,
                    temporal3250 = temporal3250,
                    observedWidthPx3250 = observedWidthPx3250,
                    filComparableWidthPx3250 = filComparableWidthPx3250,
                    filComparableWidthMm3250 = filComparableWidthMm3250,
                    scaleCandidate3250 = scaleCandidate3250,
                    pxmmCandidate3250 = pxmmCandidate3250,
                    score3250 = score3250,
                    valid3250 = valid3250,
                    reason3250 = fitReason3250
                )
            }
        }
        val best3250 = testedPairs3250
            .filter { it.valid3250 }
            .maxByOrNull { it.score3250 }
        if (best3250 == null) {
            val reason3250 = testedPairs3250
                .groupingBy { it.reason3250 }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key ?: "no_valid_inner_xpair"
            return invalidAuthority3250(testedPairs3250.size, reason3250)
        }
        return InnerScaleAuthority3250(
            tested3250 = testedPairs3250.size,
            selected3250 = true,
            innerObservedWidthPx3250 = best3250.observedWidthPx3250,
            filSeedWidthPx3250 = filSeedWidthPx3250,
            filComparableWidthPx3250 = best3250.filComparableWidthPx3250,
            filComparableWidthMm3250 = best3250.filComparableWidthMm3250,
            hboxMm3250 = hboxMm3250,
            scaleFromInner3250 = best3250.scaleCandidate3250,
            pxmmOfficial3250 = best3250.pxmmCandidate3250,
            valid3250 = true,
            reason3250 = best3250.reason3250,
            nasalInnerX3250 = best3250.nasal3250.x3250,
            temporalInnerX3250 = best3250.temporal3250.x3250,
            nasalSource3250 = best3250.nasal3250.source3250,
            temporalSource3250 = best3250.temporal3250.source3250,
            score3250 = best3250.score3250
        )
    }

    private fun innerXPairSideCandidates3250(
        input3250: PieceInHoleFitInput3250,
        innerAudits3250: List<PhysicalPolyAudit3250>,
        sector3250: String,
        yLine3250: Float,
        bandPx3250: Float
    ): List<InnerXPairSide3250> {
        val out3250 = ArrayList<InnerXPairSide3250>()
        innerAudits3250
            .filter { it.sector3250 == sector3250 }
            .forEach { audit3250 ->
                val bandPts3250 = ArrayList<PointF>()
                val allPts3250 = ArrayList<PointF>()
            audit3250.poly3250.pointsLocal.forEach { p3250 ->
                if (!p3250.x.isFinite() || !p3250.y.isFinite()) return@forEach
                if (hardMaskHit3250(input3250, p3250)) return@forEach
                allPts3250 += p3250
                if (yLine3250.isFinite() && abs(p3250.y - yLine3250) <= bandPx3250) {
                    bandPts3250 += p3250
                }
            }
                val selectedPts3250 = if (bandPts3250.size >= 3) bandPts3250 else allPts3250
                if (selectedPts3250.size < 3) return@forEach
                out3250 += InnerXPairSide3250(
                    x3250 = percentile3250(selectedPts3250.map { it.x }, 0.50f),
                    y3250 = percentile3250(selectedPts3250.map { it.y }, 0.50f),
                    source3250 = "${audit3250.source3250}#${audit3250.polyId3250}",
                    pts3250 = selectedPts3250.size
                )
            }
        return out3250
            .filter { it.x3250.isFinite() && it.y3250.isFinite() }
            .distinctBy { "${(it.x3250 * 2f).roundToInt()}:${(it.y3250 * 2f).roundToInt()}:${it.source3250}" }
            .sortedByDescending { it.pts3250 }
            .take(8)
    }

    private fun filWidthAtY3250(
        filPts3250: List<PointF>,
        y3250: Float,
        fallbackBandPx3250: Float
    ): Float {
        if (filPts3250.size < 3 || !y3250.isFinite()) return Float.NaN
        val xs3250 = ArrayList<Float>()
        for (i3250 in filPts3250.indices) {
            val a3250 = filPts3250[i3250]
            val b3250 = filPts3250[(i3250 + 1) % filPts3250.size]
            if (!a3250.x.isFinite() || !a3250.y.isFinite() || !b3250.x.isFinite() || !b3250.y.isFinite()) continue
            val dy3250 = b3250.y - a3250.y
            if (abs(dy3250) <= 1e-5f) {
                if (abs(a3250.y - y3250) <= 0.75f) {
                    xs3250 += a3250.x
                    xs3250 += b3250.x
                }
                continue
            }
            val t3250 = (y3250 - a3250.y) / dy3250
            if (t3250 in 0f..1f) {
                xs3250 += a3250.x + (b3250.x - a3250.x) * t3250
            }
        }
        if (xs3250.size >= 2) {
            return xs3250.maxOrNull()!! - xs3250.minOrNull()!!
        }
        val nearPts3250 = filPts3250.filter { abs(it.y - y3250) <= fallbackBandPx3250.coerceAtLeast(4f) }
        return if (nearPts3250.size >= 2) {
            nearPts3250.maxOf { it.x } - nearPts3250.minOf { it.x }
        } else {
            Float.NaN
        }
    }

    private fun logPieceInnerScale3250(
        input3250: PieceInHoleFitInput3250,
        innerScale3250: InnerScaleAuthority3250,
        bboxFilPxmmDebug3250: Float,
        selectedPxmm3250: Float,
        selectedScale3250: Float,
        usedForOfficial3250: Boolean
    ) {
        Log.d(
            TAG,
            "INNER_XPAIR_PIECE3250[${input3250.eye3250.wireName3250}] " +
                "tested=${innerScale3250.tested3250} selected=${innerScale3250.selected3250} " +
                "nasalX=${fmt13250(innerScale3250.nasalInnerX3250)} " +
                "temporalX=${fmt13250(innerScale3250.temporalInnerX3250)} " +
                "observedWidthPx=${fmt13250(innerScale3250.innerObservedWidthPx3250)} " +
                "filComparableWidthPx=${fmt13250(innerScale3250.filComparableWidthPx3250)} " +
                "filComparableWidthMm=${fmt13250(innerScale3250.filComparableWidthMm3250)} " +
                "scaleCandidate=${fmt33250(innerScale3250.scaleFromInner3250)} " +
                "pxmmCandidate=${fmt33250(innerScale3250.pxmmOfficial3250)} " +
                "reason=${innerScale3250.reason3250}"
        )
        Log.d(
            TAG,
            "PIECE_INNER_SCALE3250[${input3250.eye3250.wireName3250}] " +
                "tested=${innerScale3250.tested3250} selected=${innerScale3250.selected3250} " +
                "innerObservedWidthPx=${fmt13250(innerScale3250.innerObservedWidthPx3250)} " +
                "filSeedWidthPx=${fmt13250(innerScale3250.filSeedWidthPx3250)} " +
                "filComparableWidthPx=${fmt13250(innerScale3250.filComparableWidthPx3250)} " +
                "filComparableWidthMm=${fmt13250(innerScale3250.filComparableWidthMm3250)} " +
                "hboxMm=${fmt13250(innerScale3250.hboxMm3250)} " +
                "scaleFromInner=${fmt33250(innerScale3250.scaleFromInner3250)} " +
                "pxmmOfficial=${fmt33250(innerScale3250.pxmmOfficial3250)} " +
                "valid=${innerScale3250.valid3250} reason=${innerScale3250.reason3250} " +
                "nasalInnerX=${fmt13250(innerScale3250.nasalInnerX3250)} " +
                "temporalInnerX=${fmt13250(innerScale3250.temporalInnerX3250)} " +
                "nasalSource=${innerScale3250.nasalSource3250} temporalSource=${innerScale3250.temporalSource3250} " +
                "seedPxmm=${fmt33250(input3250.pxPerMmSeed3250)} " +
                "bboxFilPxmm=${fmt33250(bboxFilPxmmDebug3250)} " +
                "selectedPxmm=${fmt33250(selectedPxmm3250)} selectedScale=${fmt33250(selectedScale3250)} " +
                "usedForOfficial=$usedForOfficial3250"
        )
    }

    private fun logPieceScaleAuthority3250(
        input3250: PieceInHoleFitInput3250,
        source3250: String,
        official3250: Boolean
    ) {
        Log.d(
            TAG,
            "PIECE_SCALE_AUTHORITY3250[${input3250.eye3250.wireName3250}] " +
                "source=$source3250 bboxFilPxmmAllowed=false seedPxmmAllowed=false official=$official3250"
        )
    }

    private fun pointDistancesBySector3250(
        input3250: PieceInHoleFitInput3250,
        audits3250: List<PhysicalPolyAudit3250>,
        fittedSamples3250: List<PointF>
    ): Map<String, List<Float>> {
        val out3250 = linkedMapOf(
            "NASAL" to ArrayList<Float>(),
            "TEMPORAL" to ArrayList<Float>(),
            "BOTTOM" to ArrayList<Float>(),
            "TOP" to ArrayList<Float>()
        )

        val fittedBox3250 = bbox3250(fittedSamples3250)

        val nasalFilSamples3250 = fittedSamples3250.filter {
            sectorOfPoint3250(it, fittedBox3250, input3250.eye3250) == "NASAL"
        }
        val temporalFilSamples3250 = fittedSamples3250.filter {
            sectorOfPoint3250(it, fittedBox3250, input3250.eye3250) == "TEMPORAL"
        }
        val bottomFilSamples3250 = fittedSamples3250.filter {
            sectorOfPoint3250(it, fittedBox3250, input3250.eye3250) == "BOTTOM"
        }
        val topFilSamples3250 = fittedSamples3250.filter {
            sectorOfPoint3250(it, fittedBox3250, input3250.eye3250) == "TOP"
        }

        val nasalFilIndex3250 = EvidenceIndex3250(nasalFilSamples3250)
        val temporalFilIndex3250 = EvidenceIndex3250(temporalFilSamples3250)
        val bottomFilIndex3250 = EvidenceIndex3250(bottomFilSamples3250)
        val topFilIndex3250 = EvidenceIndex3250(topFilSamples3250)

        fun nearestToFilSector3250(
            sector3250: String,
            p3250: PointF
        ): Float =
            when (sector3250) {
                "NASAL" -> nasalFilIndex3250.nearest3250(p3250)
                "TEMPORAL" -> temporalFilIndex3250.nearest3250(p3250)
                "BOTTOM" -> bottomFilIndex3250.nearest3250(p3250)
                "TOP" -> topFilIndex3250.nearest3250(p3250)
                else -> Float.POSITIVE_INFINITY
            }

        audits3250.forEach { audit3250 ->
            val bucket3250 = out3250[audit3250.sector3250] ?: return@forEach

            audit3250.poly3250.pointsLocal.forEach { p3250 ->
                if (!p3250.x.isFinite() || !p3250.y.isFinite()) return@forEach
                if (hardMaskHit3250(input3250, p3250)) return@forEach

                bucket3250 += nearestToFilSector3250(
                    sector3250 = audit3250.sector3250,
                    p3250 = p3250
                )
            }
        }

        return out3250
    }
    private fun authoritySector3250(dists3250: List<Float>): PhysicalAuthoritySector3250 {
        val coverage3250 = coverage3250(dists3250, OBSERVED_BAND_PX_3250)
        val median3250 = percentile3250(dists3250, 0.50f)
        val p903250 = percentile3250(dists3250, 0.90f)
        val authoritative3250 =
            dists3250.size >= 6 &&
                coverage3250 >= 0.55f &&
                median3250.isFinite() &&
                median3250 <= 18f &&
                (!p903250.isFinite() || p903250 <= 42f)
        return PhysicalAuthoritySector3250(
            pts3250 = dists3250.size,
            covered3250 = dists3250.count { it <= OBSERVED_BAND_PX_3250 },
            coverage3250 = coverage3250,
            median3250 = median3250,
            p903250 = p903250,
            authoritative3250 = authoritative3250
        )
    }

    private fun coverage3250(dists3250: List<Float>, bandPx3250: Float): Float =
        if (dists3250.isEmpty()) 0f else dists3250.count { it <= bandPx3250 }.toFloat() / dists3250.size.toFloat()

    private fun logPieceAuthority3250(
        input3250: PieceInHoleFitInput3250,
        authority3250: PiecePhysicalAuthorityScore3250
    ) {
        Log.d(
            TAG,
            "PIECE_IN_HOLE_AUTHORITY3250[${input3250.eye3250.wireName3250}] " +
                "innerPts=${authority3250.innerPts3250} outerPts=${authority3250.outerPts3250} " +
                "innerCoverage=${fmt33250(authority3250.innerCoverage3250)} outerCoverage=${fmt33250(authority3250.outerCoverage3250)} " +
                "innerMedian=${fmt13250(authority3250.innerMedian3250)} innerP90=${fmt13250(authority3250.innerP903250)} " +
                "outerDominated=${authority3250.outerDominated3250} usedForMove=${authority3250.usedForMove3250} " +
                "usedForOfficial=${authority3250.usedForOfficial3250} reason=${authority3250.reason3250}"
        )
        listOf(
            "NASAL" to authority3250.nasal3250,
            "TEMPORAL" to authority3250.temporal3250,
            "BOTTOM" to authority3250.bottom3250,
            "TOP" to authority3250.top3250
        ).forEach { (sector3250, score3250) ->
            Log.d(
                TAG,
                "PIECE_IN_HOLE_AUTHORITY_SECTOR3250[${input3250.eye3250.wireName3250}] " +
                    "sector=$sector3250 innerPts=${score3250.pts3250} covered=${score3250.covered3250} " +
                    "coverage=${fmt33250(score3250.coverage3250)} median=${fmt13250(score3250.median3250)} " +
                    "p90=${fmt13250(score3250.p903250)} authoritative=${score3250.authoritative3250}"
            )
        }
    }

    private fun dominantSector3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        filBox3250: RectF?,
        eye3250: DnpEyeLabel3250
    ): String =
        poly3250.pointsLocal
            .filter { it.x.isFinite() && it.y.isFinite() }
            .groupingBy { sectorOfPoint3250(it, filBox3250, eye3250) }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key ?: "TEMPORAL"

    private fun physicalSideByReferenceBox3250(
        sector3250: String,
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        filBox3250: RectF?,
        eye3250: DnpEyeLabel3250
    ): PhysicalSide3250 {
        val box3250 = filBox3250 ?: return PhysicalSide3250.AMBIGUOUS
        val center3250 = bbox3250(poly3250.pointsLocal)?.let { PointF(it.centerX(), it.centerY()) }
            ?: return PhysicalSide3250.AMBIGUOUS
        val tol3250 = max(PHYSICAL_SIDE_SEPARATION_PX_3250, min(box3250.width(), box3250.height()) * 0.025f)
        return when (sector3250) {
            "TOP" -> when {
                center3250.y < box3250.top - tol3250 -> PhysicalSide3250.OUTER_OR_BODY
                center3250.y > box3250.top + tol3250 -> PhysicalSide3250.INNER_PHYSICAL
                else -> PhysicalSide3250.AMBIGUOUS
            }
            "BOTTOM" -> when {
                center3250.y > box3250.bottom + tol3250 -> PhysicalSide3250.OUTER_OR_BODY
                center3250.y < box3250.bottom - tol3250 -> PhysicalSide3250.INNER_PHYSICAL
                else -> PhysicalSide3250.AMBIGUOUS
            }
            "NASAL" -> when (eye3250) {
                DnpEyeLabel3250.OD -> when {
                    center3250.x > box3250.right + tol3250 -> PhysicalSide3250.OUTER_OR_BODY
                    center3250.x < box3250.right - tol3250 -> PhysicalSide3250.INNER_PHYSICAL
                    else -> PhysicalSide3250.AMBIGUOUS
                }
                DnpEyeLabel3250.OI -> when {
                    center3250.x < box3250.left - tol3250 -> PhysicalSide3250.OUTER_OR_BODY
                    center3250.x > box3250.left + tol3250 -> PhysicalSide3250.INNER_PHYSICAL
                    else -> PhysicalSide3250.AMBIGUOUS
                }
            }
            "TEMPORAL" -> when (eye3250) {
                DnpEyeLabel3250.OD -> when {
                    center3250.x < box3250.left - tol3250 -> PhysicalSide3250.OUTER_OR_BODY
                    center3250.x > box3250.left + tol3250 -> PhysicalSide3250.INNER_PHYSICAL
                    else -> PhysicalSide3250.AMBIGUOUS
                }
                DnpEyeLabel3250.OI -> when {
                    center3250.x > box3250.right + tol3250 -> PhysicalSide3250.OUTER_OR_BODY
                    center3250.x < box3250.right - tol3250 -> PhysicalSide3250.INNER_PHYSICAL
                    else -> PhysicalSide3250.AMBIGUOUS
                }
            }
            else -> PhysicalSide3250.AMBIGUOUS
        }
    }

    private fun medianDistanceToPoint3250(pts3250: List<PointF>, point3250: PointF): Float =
        percentile3250(
            pts3250
                .filter { it.x.isFinite() && it.y.isFinite() }
                .map { p3250 -> hypot(p3250.x - point3250.x, p3250.y - point3250.y) },
            0.50f
        )

    private fun minDistanceToPolyline3250(
        pts3250: List<PointF>,
        filPts3250: List<PointF>
    ): Float {
        if (pts3250.isEmpty() || filPts3250.isEmpty()) return Float.NaN
        return pts3250
            .filter { it.x.isFinite() && it.y.isFinite() }
            .minOfOrNull { p3250 -> nearestDistance3250(p3250, filPts3250) }
            ?: Float.NaN
    }

    private fun nearestAuditPoint3250(
        p3250: PointF,
        auditPoints3250: List<AuditPoint3250>
    ): NearestAuditPoint3250? {
        var bestDist3250 = Float.POSITIVE_INFINITY
        var bestPolyId3250 = -1
        auditPoints3250.forEach { auditPoint3250 ->
            val d3250 = hypot(p3250.x - auditPoint3250.p3250.x, p3250.y - auditPoint3250.p3250.y)
            if (d3250 < bestDist3250) {
                bestDist3250 = d3250
                bestPolyId3250 = auditPoint3250.polyId3250
            }
        }
        return if (bestPolyId3250 >= 0) NearestAuditPoint3250(bestPolyId3250, bestDist3250) else null
    }

    private fun dumpSeedFilValidation3250(input3250: PieceInHoleFitInput3250) {
        if (!DEBUG_SEED_FIL_AUDIT_DUMPS_3250) return
        val eye3250 = input3250.eye3250.wireName3250
        val currentFil3250 = input3250.filPresentedLocal3250
        val seedFil3250 = input3250.seedPose3250.filSeedLocal3250
        val stats3250 = validateCurrentFilAgainstSeed3250(input3250)
        Log.d(
            TAG,
            "SEED_FIL_VALIDATION3250[$eye3250] matches=${stats3250.matches3250} " +
                "meanDist=${fmt13250(stats3250.meanDist3250)} p90=${fmt13250(stats3250.p903250)} reason=${stats3250.reason3250}"
        )
        if (currentFil3250.size < 2) return
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        drawSeedEvidence3250(c3250, input3250, seedFil3250)
        drawPolyline3250(
            c3250,
            currentFil3250,
            if (stats3250.matches3250) Color.rgb(0, 235, 80) else Color.rgb(255, 35, 35),
            3.2f
        )
        saveDebug3250(input3250.ctx3250, bmp3250, "SEED_FIL_VALIDATION3250_$eye3250", exactName3250 = true)
    }

    private fun dumpSeedFilRecalcCompare3250(input3250: PieceInHoleFitInput3250) {
        if (!DEBUG_SEED_FIL_AUDIT_DUMPS_3250) return
        val eye3250 = input3250.eye3250.wireName3250
        val currentFil3250 = input3250.filPresentedLocal3250
        val seed3250 = input3250.seedPose3250
        val seedFil3250 = seed3250.filSeedLocal3250
        val currentBox3250 = bbox3250(currentFil3250)
        val seedBox3250 = bbox3250(seedFil3250)
        val deltaCenter3250 = if (currentBox3250 != null && seedBox3250 != null) {
            hypot(currentBox3250.centerX() - seedBox3250.centerX(), currentBox3250.centerY() - seedBox3250.centerY())
        } else {
            Float.NaN
        }
        val currentW3250 = currentBox3250?.width() ?: Float.NaN
        val seedW3250 = seedBox3250?.width() ?: Float.NaN
        val deltaScale3250 =
            if (currentW3250.isFinite() && currentW3250 > 1f && seedW3250.isFinite() && seedW3250 > 1f) {
                seedW3250 / currentW3250 - 1f
            } else {
                Float.NaN
            }
        Log.d(
            TAG,
            "SEED_FIL_RECALC_COMPARE3250[$eye3250] currentDx=0.0 currentDy=0.0 currentRot=0.0 currentScale=1.000 " +
                "seedDx=${fmt13250(seed3250.dx3250)} seedDy=${fmt13250(seed3250.dy3250)} " +
                "seedRot=${fmt13250(seed3250.rotDeg3250)} seedScale=${fmt33250(seed3250.scale3250)} " +
                "deltaCenter=${fmt13250(deltaCenter3250)} deltaScale=${fmt33250(deltaScale3250)} debugOnly=true"
        )
        if (currentFil3250.size < 2 || seedFil3250.size < 2) return
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        drawSeedEvidence3250(c3250, input3250, seedFil3250)
        drawPolyline3250(c3250, currentFil3250, Color.rgb(255, 35, 35), 3.0f)
        drawPolyline3250(c3250, seedFil3250, Color.rgb(0, 120, 255), 3.0f)
        saveDebug3250(input3250.ctx3250, bmp3250, "SEED_FIL_RECALC_COMPARE3250_$eye3250", exactName3250 = true)
    }

    private fun drawSeedEvidence3250(
        c3250: Canvas,
        input3250: PieceInHoleFitInput3250,
        seedFil3250: List<PointF>
    ) {
        val seedBox3250 = bbox3250(seedFil3250.ifEmpty { input3250.filPresentedLocal3250 })
        drawEdgePointsFromInput3250(c3250, input3250.officialEdgeU83250, c3250.width, c3250.height)
        drawPolysBySector3250(c3250, input3250.seedInjectionPolys3250, seedBox3250, input3250.eye3250)
        drawPolysBySector3250(c3250, input3250.protectedNasalFromSeed3250, seedBox3250, input3250.eye3250)
        drawSeedWindows3250(c3250, input3250.seedPose3250.windows3250)
        drawSeedHits3250(c3250, input3250.seedPose3250.hits3250)
        drawPupilAndDirections3250(c3250, input3250)
    }

    private fun drawEdgePointsFromInput3250(c3250: Canvas, edgeU83250: ByteArray?, w3250: Int, h3250: Int) {
        val edge3250 = edgeU83250 ?: return
        if (w3250 <= 0 || h3250 <= 0 || edge3250.size < w3250 * h3250) return
        val p3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(140, 255, 255, 255)
            style = Paint.Style.FILL
            strokeWidth = 1f
        }
        for (y3250 in 0 until h3250 step 2) {
            val row3250 = y3250 * w3250
            for (x3250 in 0 until w3250 step 2) {
                if ((edge3250[row3250 + x3250].toInt() and 0xFF) != 0) {
                    c3250.drawPoint(x3250.toFloat(), y3250.toFloat(), p3250)
                }
            }
        }
    }

    private fun validateCurrentFilAgainstSeed3250(input3250: PieceInHoleFitInput3250): SeedFilValidationStats3250 {
        val currentFil3250 = input3250.filPresentedLocal3250
        val seedFil3250 = input3250.seedPose3250.filSeedLocal3250
        if (currentFil3250.size < 8) return SeedFilValidationStats3250(false, Float.NaN, Float.NaN, "current_fil_insufficient")
        if (seedFil3250.size < 8) return SeedFilValidationStats3250(false, Float.NaN, Float.NaN, "seed_fil_insufficient")
        val currentSamples3250 = downsample3250(currentFil3250, MAX_FIL_SAMPLES_3250)
        val seedSamples3250 = downsample3250(seedFil3250, MAX_FIL_SAMPLES_3250)
        val dists3250 = currentSamples3250.map { p3250 -> nearestDistance3250(p3250, seedSamples3250) }
        val mean3250 = dists3250.filter { it.isFinite() }.takeIf { it.isNotEmpty() }?.average()?.toFloat() ?: Float.NaN
        val p903250 = percentile3250(dists3250, 0.90f)
        val currentBox3250 = bbox3250(currentFil3250)
        val seedBox3250 = bbox3250(seedFil3250)
        val widthRatio3250 =
            if (currentBox3250 != null && seedBox3250 != null && currentBox3250.width() > 1f && seedBox3250.width() > 1f) {
                seedBox3250.width() / currentBox3250.width()
            } else {
                Float.NaN
            }
        val sectorOk3250 = seedSectorCompatibility3250(input3250, currentFil3250, seedFil3250)
        val meanLimit3250 = max(8f, input3250.pxPerMmSeed3250.takeIf { it.isFinite() && it > 0f }?.times(1.6f) ?: 8f)
        val p90Limit3250 = max(18f, input3250.pxPerMmSeed3250.takeIf { it.isFinite() && it > 0f }?.times(3.2f) ?: 18f)
        val scaleOk3250 = widthRatio3250.isFinite() && widthRatio3250 in 0.94f..1.06f
        val matches3250 =
            mean3250.isFinite() &&
                p903250.isFinite() &&
                mean3250 <= meanLimit3250 &&
                p903250 <= p90Limit3250 &&
                scaleOk3250 &&
                sectorOk3250
        val reason3250 = when {
            !mean3250.isFinite() || !p903250.isFinite() -> "no_distance_stats"
            mean3250 > meanLimit3250 -> "mean_dist_high"
            p903250 > p90Limit3250 -> "p90_dist_high"
            !scaleOk3250 -> "seed_current_scale_mismatch"
            !sectorOk3250 -> "sector_compatibility_low"
            else -> "ok"
        }
        return SeedFilValidationStats3250(matches3250, mean3250, p903250, reason3250)
    }

    private fun seedSectorCompatibility3250(
        input3250: PieceInHoleFitInput3250,
        currentFil3250: List<PointF>,
        seedFil3250: List<PointF>
    ): Boolean {
        val currentBox3250 = bbox3250(currentFil3250) ?: return false
        val seedBox3250 = bbox3250(seedFil3250) ?: return false
        var checked3250 = 0
        var compatible3250 = 0
        listOf("NASAL", "TEMPORAL", "BOTTOM", "TOP").forEach { sector3250 ->
            val currentPts3250 = currentFil3250.filter { sectorOfPoint3250(it, currentBox3250, input3250.eye3250) == sector3250 }
            val seedPts3250 = seedFil3250.filter { sectorOfPoint3250(it, seedBox3250, input3250.eye3250) == sector3250 }
            if (currentPts3250.size < 4 || seedPts3250.size < 4) return@forEach
            checked3250++
            val sectorDists3250 = downsample3250(currentPts3250, 40).map { p3250 -> nearestDistance3250(p3250, seedPts3250) }
            val sectorP903250 = percentile3250(sectorDists3250, 0.90f)
            val sectorLimit3250 = max(22f, input3250.pxPerMmSeed3250.takeIf { it.isFinite() && it > 0f }?.times(3.8f) ?: 22f)
            if (sectorP903250.isFinite() && sectorP903250 <= sectorLimit3250) compatible3250++
        }
        return checked3250 == 0 || compatible3250 >= max(1, checked3250 - 1)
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
    private fun sectorOfPoint3250(
        p3250: PointF,
        box3250: RectF?,
        eye3250: DnpEyeLabel3250
    ): String {
        val b3250 = box3250 ?: return "TEMPORAL"

        val w3250 = b3250.width()
        val h3250 = b3250.height()

        if (!w3250.isFinite() || !h3250.isFinite() || w3250 <= 1f || h3250 <= 1f) {
            return "TEMPORAL"
        }

        val cx3250 = b3250.centerX()
        val cy3250 = b3250.centerY()

        /*
         * Coordenadas normalizadas contra la caja del FIL.
         *
         * nx = -1..+1 aprox de izquierda a derecha
         * ny = -1..+1 aprox de arriba a abajo
         */
        val nx3250 = (p3250.x - cx3250) / (w3250 * 0.5f)
        val ny3250 = (p3250.y - cy3250) / (h3250 * 0.5f)

        val ax3250 = abs(nx3250)
        val ay3250 = abs(ny3250)

        /*
         * Regla crítica:
         * TOP/BOTTOM se deciden antes que lateral cuando el punto
         * está claramente en una tapa vertical.
         *
         * Esto evita que las esquinas superiores del aro entren como NASAL/TEMPORAL.
         */
        val clearlyTopOrBottom3250 =
            ay3250 >= 0.36f &&
                    ay3250 >= ax3250 * 0.45f

        if (clearlyTopOrBottom3250) {
            return if (ny3250 >= 0f) "BOTTOM" else "TOP"
        }

        /*
         * Lateral verdadero:
         * lejos del centro en X, pero no dominado por vertical.
         */
        val clearlyLateral3250 =
            ax3250 >= 0.60f

        if (clearlyLateral3250) {
            return if (isNasal3250(p3250.x, cx3250, eye3250)) "NASAL" else "TEMPORAL"
        }

        /*
         * Zona central restante.
         * Acá usamos una decisión suave para no dejar puntos sin sector.
         */
        return when {
            ny3250 >= 0.36f -> "BOTTOM"
            ny3250 <= -0.36f -> "TOP"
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
        val bmp3250 = createBitmap(w3250, h3250)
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
        val midX3250 = input3250.seedPose3250.midlineXLocal3250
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

    private fun drawSeedHits3250(
        c3250: Canvas,
        hits3250: List<PieceSeedHitDebug3250>
    ) {
        val pOk3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 255, 80)
            style = Paint.Style.FILL
        }
        val pBad3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 60, 60)
            style = Paint.Style.FILL
        }
        val pExpected3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.1f
        }

        hits3250.forEach { hit3250 ->
            c3250.drawLine(
                hit3250.expected3250.x,
                hit3250.expected3250.y,
                hit3250.point3250.x,
                hit3250.point3250.y,
                pExpected3250
            )

            c3250.drawCircle(
                hit3250.expected3250.x,
                hit3250.expected3250.y,
                2.4f,
                pExpected3250
            )

            c3250.drawCircle(
                hit3250.point3250.x,
                hit3250.point3250.y,
                if (hit3250.accepted3250) 3.0f else 2.2f,
                if (hit3250.accepted3250) pOk3250 else pBad3250
            )
        }
    }
    private fun drawSeedWindows3250(
        c3250: Canvas,
        windows3250: List<PieceSeedWindowDebug3250>
    ) {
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
                c3250.drawLine(
                    window3250.expectedSide3250,
                    window3250.rect3250.top,
                    window3250.expectedSide3250,
                    window3250.rect3250.bottom,
                    pExpected3250
                )
            } else {
                c3250.drawLine(
                    window3250.rect3250.left,
                    window3250.expectedSide3250,
                    window3250.rect3250.right,
                    window3250.expectedSide3250,
                    pExpected3250
                )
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

    private fun saveDebug3250(
        ctx3250: Context?,
        bmp3250: Bitmap,
        name3250: String,
        exactName3250: Boolean = false
    ): String? {
        val ctxSafe3250 = ctx3250 ?: return null
        return try {
            val time3250 = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val fileName3250 = if (exactName3250) "$name3250.png" else "${name3250}_$time3250.png"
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
