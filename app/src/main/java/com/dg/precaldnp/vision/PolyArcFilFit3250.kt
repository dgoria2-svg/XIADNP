package com.dg.precaldnp.vision

import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object PolyArcFilFit3250 {
    private const val TAG = "PolyArcFilFit3250"
    private const val CAND_SLOT_BOTTOM_WEIGHT_3250 = 0.34f
    private const val CAND_SLOT_SIDE_WEIGHT_3250 = 0.34f
    private const val CAND_SLOT_TOP_WEIGHT_3250 = 0.08f
    private const val CAND_SLOT_GLOBAL_WEIGHT_3250 = 0.14f
    private const val CAND_SLOT_DIST_WEIGHT_3250 = 0.10f
    private const val CAND_SLOT_FILOVER_INNER_TOL_FACTOR_3250 = 0.06f
    private const val SEED_LOCK_MAX_DX_FACTOR_3250 = 0.22f
    private const val SEED_LOCK_MAX_DY_FACTOR_3250 = 0.26f
    private const val SEED_LOCK_MAX_ROT_DEG_3250 = 5.0f
    private const val SEED_LOCK_MAX_SCALE_DELTA_3250 = 0.05f
    private const val SEED_LOCK_STEP_FACTOR_3250 = 0.050f
    private const val TRANSFORM_MIN_DX_RANGE_PX_3250 = 25f
    private const val TRANSFORM_MIN_DY_RANGE_PX_3250 = 30f
    private const val TRANSFORM_SCALE_NORMAL_MIN_3250 = 0.98f
    private const val TRANSFORM_SCALE_NORMAL_MAX_3250 = 1.02f
    private const val TRANSFORM_SCALE_MIN_3250 = 0.95f
    private const val TRANSFORM_SCALE_MAX_3250 = 1.05f
    private const val TRANSFORM_MAX_COARSE_HYPOTHESES_3250 = 180
    private const val TRANSFORM_FINE_TOP_HYPOTHESES_3250 = 3
    private const val TRANSFORM_FINE_DXY_RADIUS_3250 = 6f
    private const val TRANSFORM_FINE_DXY_STEP_3250 = 2f
    private const val TRANSFORM_FINE_ROT_RADIUS_3250 = 1.0f
    private const val TRANSFORM_FINE_ROT_STEP_3250 = 0.25f
    private const val TRANSFORM_FINE_SCALE_RADIUS_3250 = 0.01f
    private const val TRANSFORM_FINE_SCALE_STEP_3250 = 0.005f
    private const val SEED_WEIGHT_SIGMA_X_FACTOR_3250 = 0.34f
    private const val SEED_WEIGHT_SIGMA_Y_FACTOR_3250 = 0.22f
    private const val ANATOMY_SUPPORT_DOWN_WEIGHT_3250 = 0.20f
    private const val SKIN_SUPPORT_DOWN_WEIGHT_3250 = 0.55f
    private const val INNER_RIM_SCORE_WEIGHT_3250 = 1.00f
    private const val OUTER_RIM_SCORE_WEIGHT_3250 = 0.00f
    private const val UNRESOLVED_SCORE_WEIGHT_3250 = 0.00f
    private const val INNER_BOTTOM_WEIGHT_3250 = 1.00f
    private const val INNER_NASAL_WEIGHT_3250 = 0.90f
    private const val INNER_TEMPORAL_WEIGHT_3250 = 0.85f
    private const val INNER_TOP_WEIGHT_3250 = 0.55f
    private const val MIN_INNER_WEIGHTED_SCORE_3250 = 0.20f

    enum class ArcFitProfile3250 { FULL_RIM, RANURADO, PERFORADO, RIMLESS }

    data class Input3250(
        val filLocal3250: List<PointF>,
        val observedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val posePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        val roiW3250: Int,
        val roiH3250: Int,
        val roiLeft3250: Float = 0f,
        val roiTop3250: Float = 0f,
        val pxPerMmSeed3250: Float = Float.NaN,
        val filHboxMm3250: Float = Float.NaN,
        val isLeftEyeInPhoto3250: Boolean,
        val eyeLabel3250: String = if (isLeftEyeInPhoto3250) "LEFT" else "RIGHT",
        val pupilLocal3250: PointF? = null,
        val skinMaskRoiU83250: ByteArray? = null,
        val anatomyMaskRoiU83250: ByteArray? = null,
        val maxShiftPx3250: Int = 70,
        val shiftStepPx3250: Int = 6,
        val fineShiftRadiusPx3250: Int = 10,
        val fineShiftStepPx3250: Int = 2,
        val maxThetaDeg3250: Float = 10f,
        val thetaStepDeg3250: Float = 2f,
        val fineThetaRadiusDeg3250: Float = 2f,
        val fineThetaStepDeg3250: Float = 0.5f,
        val hitDistPx3250: Float = 12f,
        val seedDx3250: Float = 0f,
        val seedDy3250: Float = 0f,
        val seedAccepted3250: Boolean = true,
        val supportWeightRoiU83250: ByteArray? = null,
        val arcFitProfile3250: ArcFitProfile3250 = ArcFitProfile3250.FULL_RIM,
        val usedInnerOnly3250: Boolean = false,
        val usedLockedLocal3250: Boolean = false,
        val lockedLocalMinImprove3250: Float = 0.015f,
        val maxDxFromSeedPx3250: Float = Float.NaN,
        val maxDyFromSeedPx3250: Float = Float.NaN,
        val maxRotFromSeedDeg3250: Float = SEED_LOCK_MAX_ROT_DEG_3250,
        val maxScaleDelta3250: Float = SEED_LOCK_MAX_SCALE_DELTA_3250,
        val localSearchRadiusPx3250: Int = 18,
        val localShiftStepPx3250: Int = 3,
        val maxSupportPoints3250: Int = 1800,
        val maxFilSamples3250: Int = 180
    )

    data class FinalFilFit3250(
        val eye3250: String,
        val fittedFilLocal3250: List<PointF>,
        val fittedFilGlobal3250: List<PointF>,
        val bboxLocal3250: RectF,
        val bboxGlobal3250: RectF,
        val centerLocal3250: PointF,
        val centerGlobal3250: PointF,
        val dx3250: Float,
        val dy3250: Float,
        val rotDeg3250: Float,
        val scale3250: Float,
        val pxPerMm3250: Float,
        val score3250: Float,
        val valid3250: Boolean,
        val reason3250: String,
        val metricValid3250: Boolean = valid3250,
        val source3250: String = "poly_arc_fil_fit_transform_search"
    )

    data class Sample3250(
        val pFil3250: PointF,
        val pFit3250: PointF,
        val nearestEvidence3250: PointF?,
        val dist3250: Float,
        val sector3250: String,
        val supported3250: Boolean,
        val supportWeight3250: Float = 0f
    )

    data class Timing3250(
        val supportBuildMs3250: Long = 0L,
        val candidateLoopMs3250: Long = 0L,
        val scoreMs3250: Long = 0L,
        val renderMs3250: Long = 0L,
        val totalMs3250: Long = 0L
    )

    data class Result3250(
        val dx3250: Float,
        val dy3250: Float,
        val thetaDeg3250: Float,
        val score3250: Float,
        val supportGlobal3250: Float,
        val supportTop3250: Float,
        val supportBottom3250: Float,
        val supportNasal3250: Float,
        val supportTemporal3250: Float,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val maxGapDeg3250: Float,
        val accepted3250: Boolean,
        val partial3250: Boolean,
        val reason3250: String,
        val fittedFilLocal3250: List<PointF>,
        val samples3250: List<Sample3250>,
        val timing3250: Timing3250 = Timing3250(),
        val finalFilFit3250: FinalFilFit3250? = null
    )

    fun fit3250(input3250: Input3250): Result3250 {
        val totalStartNs3250 = System.nanoTime()
        if (input3250.filLocal3250.size < 8) {
            return emptyResult3250(
                "not_enough_fil_points",
                Timing3250(totalMs3250 = elapsedMs3250(totalStartNs3250))
            )
        }
        val supportBuildStartNs3250 = System.nanoTime()
        val innerSupportPolys3250 = input3250.posePolys3250
        val innerSupportPoints3250 = downsample3250(innerSupportPolys3250.flatMap { it.pointsLocal }, input3250.maxSupportPoints3250)
        val outerValidationPoints3250 = if (input3250.usedInnerOnly3250) {
            emptyList()
        } else {
            downsample3250(input3250.observedPolys3250.flatMap { it.pointsLocal }, input3250.maxSupportPoints3250)
        }
        val supportBuildNs3250 = System.nanoTime() - supportBuildStartNs3250
        if (innerSupportPoints3250.size < 8) {
            return emptyResult3250(
                "not_enough_support_points",
                Timing3250(
                    supportBuildMs3250 = nsToMs3250(supportBuildNs3250),
                    totalMs3250 = elapsedMs3250(totalStartNs3250)
                )
            )
        }

        val center3250 = bboxCenter3250(input3250.filLocal3250)
        val filForScore3250 = downsampleByStride3250(input3250.filLocal3250, input3250.maxFilSamples3250)
        var scoreNs3250 = 0L

        fun evalTimed3250(dx3250: Float, dy3250: Float, thetaDeg3250: Float, scale3250: Float = 1f): Candidate3250 {
            val scoreStartNs3250 = System.nanoTime()
            val candidate3250 = evalCandidate3250(input3250, innerSupportPoints3250, outerValidationPoints3250, center3250, filForScore3250, dx3250, dy3250, thetaDeg3250, scale3250)
            scoreNs3250 += System.nanoTime() - scoreStartNs3250
            return candidate3250
        }

        val seedBox3250 = bbox3250(input3250.filLocal3250)
        val seedShortSide3250 = min(seedBox3250[2] - seedBox3250[0], seedBox3250[3] - seedBox3250[1]).coerceAtLeast(1f)
        val maxDxFromSeed3250 = input3250.maxDxFromSeedPx3250
            .takeIf { it.isFinite() && it > 0f }
            ?: max(seedShortSide3250 * SEED_LOCK_MAX_DX_FACTOR_3250, TRANSFORM_MIN_DX_RANGE_PX_3250)
        val maxDyFromSeed3250 = input3250.maxDyFromSeedPx3250
            .takeIf { it.isFinite() && it > 0f }
            ?: max(seedShortSide3250 * SEED_LOCK_MAX_DY_FACTOR_3250, TRANSFORM_MIN_DY_RANGE_PX_3250)
        val maxRotFromSeed3250 = input3250.maxRotFromSeedDeg3250.coerceIn(0.25f, SEED_LOCK_MAX_ROT_DEG_3250)
        val maxScaleDelta3250 = input3250.maxScaleDelta3250.coerceIn(0.001f, SEED_LOCK_MAX_SCALE_DELTA_3250)
        Log.d(
            TAG,
            "SEED_LOCK3250[${input3250.eyeLabel3250}] seedX=${fmt1_3250(center3250.x + input3250.seedDx3250)} " +
                "seedY=${fmt1_3250(center3250.y + input3250.seedDy3250)} maxDx=${fmt1_3250(maxDxFromSeed3250)} " +
                "maxDy=${fmt1_3250(maxDyFromSeed3250)} maxRot=${fmt1_3250(maxRotFromSeed3250)} " +
                "maxScaleDelta=${fmt3_3250(maxScaleDelta3250)}"
        )
        Log.d(
            TAG,
            "POLY_ARC_SEED_LOCK_AUDIT3250[${input3250.eyeLabel3250}] seedLocked=${input3250.usedLockedLocal3250} " +
                "allowDx=${fmt1_3250(maxDxFromSeed3250)} allowDy=${fmt1_3250(maxDyFromSeed3250)} " +
                "allowRot=${fmt1_3250(maxRotFromSeed3250)} allowScale=${fmt3_3250(maxScaleDelta3250)} " +
                "reason=${if (input3250.usedLockedLocal3250) "locked_seed_local_only" else "sector_transform_search"}"
        )
        val posePolys3250 = input3250.posePolys3250
        val seedCandidate3250 = evalTimed3250(
            input3250.seedDx3250,
            input3250.seedDy3250,
            0f,
            1f
        )
        var best3250: Candidate3250? = seedCandidate3250
        var bestRank3250 = -1
        var coarseCandidates3250 = 0
        var fineCandidates3250 = 0
        val candidateLoopStartNs3250 = System.nanoTime()
        val hypotheses3250 = generateTransformHypotheses3250(
            input3250 = input3250,
            posePolys3250 = posePolys3250,
            center3250 = center3250,
            maxDxFromSeed3250 = maxDxFromSeed3250,
            maxDyFromSeed3250 = maxDyFromSeed3250,
            maxRotFromSeed3250 = maxRotFromSeed3250
        )
        val coarseRanked3250 = ArrayList<Pair<TransformHypothesis3250, Candidate3250>>(hypotheses3250.size)
        hypotheses3250.forEachIndexed { hypIdx3250, hyp3250 ->
            coarseCandidates3250++
            val c3250 = evalTimed3250(hyp3250.dx3250, hyp3250.dy3250, hyp3250.rotDeg3250, hyp3250.scale3250)
            coarseRanked3250 += hyp3250 to c3250
            val keep3250 = c3250.score3250 > (best3250?.score3250 ?: Float.NEGATIVE_INFINITY)
            if (keep3250) {
                best3250 = c3250
                bestRank3250 = hypIdx3250
            }
            if (hypIdx3250 < 32 || keep3250) {
                logTransformCandidate3250(input3250, hypIdx3250, hyp3250.source3250, c3250, keep3250)
            }
            if (hypIdx3250 < 40) {
                Log.d(
                    TAG,
                    "POLY_ARC_HYPOTHESIS_SOURCE3250[${input3250.eyeLabel3250}] source=${hyp3250.source3250} " +
                        "dx=${fmt1_3250(hyp3250.dx3250)} dy=${fmt1_3250(hyp3250.dy3250)} rotDeg=${fmt1_3250(hyp3250.rotDeg3250)} " +
                        "scale=${fmt3_3250(hyp3250.scale3250)} supportSectorMask=${hyp3250.supportSectorMask3250} reason=${hyp3250.reason3250}"
                )
            }
        }
        posePolys3250.take(24).forEachIndexed { rank3250, poly3250 ->
            poseFromCandidateArc3250(input3250, poly3250, center3250)?.let { pose3250 ->
                Log.d(
                    TAG,
                    "POLY_ARC_POSE_RANK3250[${input3250.eyeLabel3250}] rank=$rank3250 class=${pose3250.zone3250} " +
                        "dx=${fmt1_3250(pose3250.dx3250)} dy=${fmt1_3250(pose3250.dy3250)} rot=${fmt1_3250(pose3250.rotDeg3250)} " +
                        "scale=${fmt3_3250(pose3250.scale3250)} total=not_scored keep=false"
                )
            }
        }
        val coarseImprove3250 = (best3250?.score3250 ?: Float.NEGATIVE_INFINITY) - seedCandidate3250.score3250
        var earlyStopReason3250 = if (input3250.usedLockedLocal3250) "locked_local_coarse_not_material" else "not_locked_local"
        val runFine3250 = !input3250.usedLockedLocal3250
        if (runFine3250) {
            earlyStopReason3250 = "fine_search_allowed"
            val fineSeeds3250 = coarseRanked3250
                .sortedByDescending { it.second.score3250 }
                .take(TRANSFORM_FINE_TOP_HYPOTHESES_3250)
            val minScaleFromSeed3250 = (1f - maxScaleDelta3250).coerceAtLeast(TRANSFORM_SCALE_MIN_3250)
            val maxScaleFromSeed3250 = (1f + maxScaleDelta3250).coerceAtMost(TRANSFORM_SCALE_MAX_3250)
            fineSeeds3250.forEachIndexed { seedRank3250, pair3250 ->
                val coarseCandidate3250 = pair3250.second
                val fineDx3250 = floatRange3250(
                    (coarseCandidate3250.dx3250 - TRANSFORM_FINE_DXY_RADIUS_3250).coerceAtLeast(input3250.seedDx3250 - maxDxFromSeed3250),
                    (coarseCandidate3250.dx3250 + TRANSFORM_FINE_DXY_RADIUS_3250).coerceAtMost(input3250.seedDx3250 + maxDxFromSeed3250),
                    TRANSFORM_FINE_DXY_STEP_3250
                )
                val fineDy3250 = floatRange3250(
                    (coarseCandidate3250.dy3250 - TRANSFORM_FINE_DXY_RADIUS_3250).coerceAtLeast(input3250.seedDy3250 - maxDyFromSeed3250),
                    (coarseCandidate3250.dy3250 + TRANSFORM_FINE_DXY_RADIUS_3250).coerceAtMost(input3250.seedDy3250 + maxDyFromSeed3250),
                    TRANSFORM_FINE_DXY_STEP_3250
                )
                val fineRot3250 = floatRange3250(
                    (coarseCandidate3250.thetaDeg3250 - TRANSFORM_FINE_ROT_RADIUS_3250).coerceAtLeast(-maxRotFromSeed3250),
                    (coarseCandidate3250.thetaDeg3250 + TRANSFORM_FINE_ROT_RADIUS_3250).coerceAtMost(maxRotFromSeed3250),
                    TRANSFORM_FINE_ROT_STEP_3250
                )
                val fineScale3250 = floatRange3250(
                    (coarseCandidate3250.scale3250 - TRANSFORM_FINE_SCALE_RADIUS_3250).coerceAtLeast(minScaleFromSeed3250),
                    (coarseCandidate3250.scale3250 + TRANSFORM_FINE_SCALE_RADIUS_3250).coerceAtMost(maxScaleFromSeed3250),
                    TRANSFORM_FINE_SCALE_STEP_3250
                )
                for (dx3250 in fineDx3250) {
                    for (dy3250 in fineDy3250) {
                        for (theta3250 in fineRot3250) {
                            for (scale3250 in fineScale3250) {
                                fineCandidates3250++
                                val c3250 = evalTimed3250(dx3250, dy3250, theta3250, scale3250)
                                if (c3250.score3250 > (best3250?.score3250 ?: Float.NEGATIVE_INFINITY)) {
                                    best3250 = c3250
                                    bestRank3250 = -100000 - fineCandidates3250
                                    logTransformCandidate3250(input3250, bestRank3250, "fine:${pair3250.first.source3250}:$seedRank3250", c3250, true)
                                }
                            }
                        }
                    }
                }
            }
        }

        val scoredBest3250 = best3250 ?: return emptyResult3250(
            "not_enough_support_points",
            Timing3250(
                supportBuildMs3250 = nsToMs3250(supportBuildNs3250),
                candidateLoopMs3250 = nsToMs3250(System.nanoTime() - candidateLoopStartNs3250),
                scoreMs3250 = nsToMs3250(scoreNs3250),
                totalMs3250 = elapsedMs3250(totalStartNs3250)
            )
        )
        val finalImprove3250 = scoredBest3250.score3250 - seedCandidate3250.score3250
        val fineBest3250 = if (
            input3250.usedLockedLocal3250 &&
            finalImprove3250 <= input3250.lockedLocalMinImprove3250
        ) {
            earlyStopReason3250 = "seed_kept_no_material_inner_improvement"
            seedCandidate3250
        } else {
            if (input3250.usedLockedLocal3250 && earlyStopReason3250 == "fine_search_allowed") {
                earlyStopReason3250 = "accepted_material_inner_improvement"
            }
            scoredBest3250
        }
        val candidateLoopNs3250 = System.nanoTime() - candidateLoopStartNs3250
        if (input3250.usedLockedLocal3250) {
            val drift3250 = hypot(
                (fineBest3250.dx3250 - input3250.seedDx3250).toDouble(),
                (fineBest3250.dy3250 - input3250.seedDy3250).toDouble()
            ).toFloat()
            Log.d(
                TAG,
                "PREFIT_LOCKED_LOCAL3250[${input3250.eyeLabel3250}] usedLockedLocal=true usedInnerOnly=${input3250.usedInnerOnly3250} " +
                    "driftFromGatePx=${fmt1_3250(drift3250)} localDx=${fmt1_3250(fineBest3250.dx3250)} " +
                    "localDy=${fmt1_3250(fineBest3250.dy3250)} localRot=${fmt1_3250(fineBest3250.thetaDeg3250)} " +
                    "localScale=${fmt3_3250(fineBest3250.scale3250)} seedScore=${fmt3_3250(seedCandidate3250.score3250)} " +
                    "bestScore=${fmt3_3250(scoredBest3250.score3250)} selectedScore=${fmt3_3250(fineBest3250.score3250)} " +
                    "outerPenalty=${fmt3_3250(outerPenaltyScore3250(fineBest3250))} earlyStopReason=$earlyStopReason3250 " +
                    "releaseReason=seed_not_released_inner_first_contract"
            )
        }
        logScaleDiag3250(input3250, innerSupportPoints3250, fineBest3250)
        Log.d(
            TAG,
            "POLY_ARC_TRANSFORM_SEARCH3250[${input3250.eyeLabel3250}] coarseMode=hypothesis_generated coarseCandidates=$coarseCandidates3250 " +
                "fineCandidates=$fineCandidates3250 bestDx=${fmt1_3250(fineBest3250.dx3250)} " +
                "bestDy=${fmt1_3250(fineBest3250.dy3250)} bestRotDeg=${fmt1_3250(fineBest3250.thetaDeg3250)} " +
                "bestScale=${fmt3_3250(fineBest3250.scale3250)} bestScore=${fmt3_3250(fineBest3250.score3250)} " +
                "bestSectorCoverage=${fmt3_3250(sectorCoverageScore3250(fineBest3250))} elapsedMs=${nsToMs3250(candidateLoopNs3250)}"
        )
        val renderStartNs3250 = System.nanoTime()
        val result3250 = toResult3250(fineBest3250, input3250)
        val renderNs3250 = System.nanoTime() - renderStartNs3250
        Log.d(
            TAG,
            "ARCFIL_WIN3250[${input3250.eyeLabel3250}] winnerRank=$bestRank3250 " +
                "dx=${fmt1_3250(fineBest3250.dx3250)} dy=${fmt1_3250(fineBest3250.dy3250)} " +
                "rot=${fmt1_3250(fineBest3250.thetaDeg3250)} scale=${fmt3_3250(fineBest3250.scale3250)} " +
                "total=${fmt3_3250(fineBest3250.score3250)} reason=sector_transform_full_fil_fit"
        )
        return result3250.copy(
            timing3250 = Timing3250(
                supportBuildMs3250 = nsToMs3250(supportBuildNs3250),
                candidateLoopMs3250 = nsToMs3250(candidateLoopNs3250),
                scoreMs3250 = nsToMs3250(scoreNs3250),
                renderMs3250 = nsToMs3250(renderNs3250),
                totalMs3250 = elapsedMs3250(totalStartNs3250)
            )
        )
    }

    private enum class SectorObsState3250 { OBSERVABLE_FIT, OBSERVABLE_MISS, NO_OBSERVABLE }
    private data class SectorEval3250(val coverage3250: Float, val state3250: SectorObsState3250, val contribution3250: Float)
    private data class GreenToFilStats3250(
        val count3250: Int,
        val covered3250: Int,
        val coverage3250: Float,
        val medianDist3250: Float,
        val p90Dist3250: Float
    )
    private data class Candidate3250(val dx3250: Float, val dy3250: Float, val thetaDeg3250: Float, val scale3250: Float, val score3250: Float, val samples3250: List<Sample3250>, val supportGlobal3250: Float, val supportTop3250: Float, val supportBottom3250: Float, val supportNasal3250: Float, val supportTemporal3250: Float, val medianDist3250: Float, val p90Dist3250: Float, val maxGapDeg3250: Float, val fitted3250: List<PointF>, val skinPenalty3250: Float, val anatomyPenalty3250: Float, val supportRaw3250: Float, val supportWeighted3250: Float, val seedWeightAvg3250: Float, val outerValidationScore3250: Float, val outerBonus3250: Float, val greenToFilCount3250: Int, val greenToFilCovered3250: Int, val greenToFilCoverage3250: Float, val greenToFilMedianDist3250: Float, val greenToFilP90Dist3250: Float)

    private data class PoseHypothesis3250(val zone3250: String, val dx3250: Float, val dy3250: Float, val rotDeg3250: Float, val scale3250: Float, val innerFrac3250: Float, val outerPenalty3250: Float)
    private data class TransformHypothesis3250(val source3250: String, val dx3250: Float, val dy3250: Float, val rotDeg3250: Float, val scale3250: Float, val supportSectorMask3250: String, val reason3250: String)
    private data class SectorEvidence3250(val name3250: String, val sectorIds3250: Set<Int>, val points3250: List<PointF>, val filPoints3250: List<PointF>) {
        val available3250: Boolean get() = points3250.size >= 4 && filPoints3250.size >= 4
    }
    private data class AnchorContract3250(
        val nasalPoseCandidates3250: Int,
        val bottomPoseCandidates3250: Int,
        val topPoseCandidates3250: Int,
        val temporalPoseCandidates3250: Int,
        val bottomSupportCandidates3250: Int,
        val bottomPromoted3250: Boolean,
        val bottomPromotedCount3250: Int
    ) {
        val hasNasalAnchor3250: Boolean get() = nasalPoseCandidates3250 > 0
        val hasBottomAnchor3250: Boolean get() = bottomPoseCandidates3250 > 0 || bottomPromoted3250
        val hasTopAnchor3250: Boolean get() = topPoseCandidates3250 > 0
        val hasTemporalAnchor3250: Boolean get() = temporalPoseCandidates3250 > 0
    }
    private data class ExplainedAnchorMask3250(
        val nasalExplained3250: Boolean,
        val bottomExplained3250: Boolean,
        val topExplained3250: Boolean,
        val temporalExplained3250: Boolean
    )
    private data class SectorPoseValidation3250(
        val sector3250: String,
        val state3250: SectorObsState3250,
        val coverage3250: Float,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val maxGapDeg3250: Float
    )
    private data class PoseValidation3250(
        val top3250: SectorPoseValidation3250,
        val bottom3250: SectorPoseValidation3250,
        val nasal3250: SectorPoseValidation3250,
        val temporal3250: SectorPoseValidation3250
    )
    private data class InputCoverage3250(
        val inputPolys3250: Int,
        val totalInputLenPx3250: Float,
        val explainedPolys3250: Int,
        val totalExplainedLenPx3250: Float,
        val globalInputCoverage3250: Float,
        val validByInputCoverage3250: Boolean
    )
    private data class ObservedPoint3250(val p3250: PointF, val polylineId3250: Int, val pointIndex3250: Int)
    private data class ExpectedHit3250(val filIndex3250: Int, val filPoint3250: PointF, val observed3250: ObservedPoint3250?, val dist3250: Float, val sector3250: String) {
        val hit3250: Boolean get() = observed3250 != null
    }
    private data class ExpectedObservedSector3250(
        val sector3250: String,
        val hits3250: Int,
        val bridgeableGaps3250: Int,
        val falseReentries3250: Int,
        val coverage3250: Float,
        val agreement3250: Float,
        val ok3250: Boolean
    )
    private data class ArcExpectedObservedFit3250(
        val sectors3250: List<ExpectedObservedSector3250>,
        val expectedCoverage3250: Float,
        val observedAgreement3250: Float,
        val bridgeableGaps3250: Int,
        val falseReentries3250: Int,
        val globalConcurrence3250: Float,
        val expectedObservedFitOk3250: Boolean,
        val globalConcurrenceOk3250: Boolean,
        val reason3250: String
    )

    private fun generateTransformHypotheses3250(
        input3250: Input3250,
        posePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        center3250: PointF,
        maxDxFromSeed3250: Float,
        maxDyFromSeed3250: Float,
        maxRotFromSeed3250: Float
    ): List<TransformHypothesis3250> {
        val evidence3250 = buildSectorEvidence3250(input3250, posePolys3250, center3250)
        val scaleCandidates3250 = if (input3250.usedLockedLocal3250) {
            listOf(1f - input3250.maxScaleDelta3250, 1f, 1f + input3250.maxScaleDelta3250)
                .filter { it.isFinite() && it in TRANSFORM_SCALE_MIN_3250..TRANSFORM_SCALE_MAX_3250 }
                .distinctBy { (it * 1000f).roundToInt() }
        } else {
            scaleCandidatesFromEvidence3250(input3250, evidence3250)
        }
        val rotCandidates3250 = if (input3250.usedLockedLocal3250) {
            listOf(-maxRotFromSeed3250, -maxRotFromSeed3250 * 0.5f, 0f, maxRotFromSeed3250 * 0.5f, maxRotFromSeed3250)
                .distinctBy { (it * 4f).roundToInt() }
                .sortedBy { abs(it) }
        } else {
            rotCandidatesFromEvidence3250(evidence3250, maxRotFromSeed3250)
        }
        val out3250 = ArrayList<TransformHypothesis3250>()
        val centerSources3250 = linkedSetOf("seed")
        val minScaleFromSeed3250 = (1f - input3250.maxScaleDelta3250).coerceAtLeast(TRANSFORM_SCALE_MIN_3250)
        val maxScaleFromSeed3250 = (1f + input3250.maxScaleDelta3250).coerceAtMost(TRANSFORM_SCALE_MAX_3250)

        fun add3250(source3250: String, dx3250: Float, dy3250: Float, rot3250: Float, scale3250: Float, mask3250: String, reason3250: String) {
            if (abs(dx3250 - input3250.seedDx3250) > maxDxFromSeed3250) return
            if (abs(dy3250 - input3250.seedDy3250) > maxDyFromSeed3250) return
            if (abs(rot3250) > maxRotFromSeed3250) return
            if (scale3250 !in minScaleFromSeed3250..maxScaleFromSeed3250) return
            out3250 += TransformHypothesis3250(source3250, dx3250, dy3250, rot3250, scale3250, mask3250, reason3250)
        }

        fun lockedMicroShiftCandidates3250(maxShift3250: Float): List<Float> {
            val max3250 = maxShift3250.coerceAtLeast(0f)
            if (max3250 <= 0.5f) return listOf(0f)
            return listOf(-max3250, -max3250 * 0.5f, 0f, max3250 * 0.5f, max3250)
                .distinctBy { it.roundToInt() }
                .sortedBy { abs(it) }
        }

        fun addAligned3250(source3250: String, ev3250: SectorEvidence3250, rot3250: Float, scale3250: Float, reason3250: String) {
            if (!ev3250.available3250) return
            val obsCenter3250 = centroid3250(ev3250.points3250)
            val filCenter3250 = centroid3250(ev3250.filPoints3250)
            val movedFilCenter3250 = rotateShift3250(filCenter3250, center3250, rot3250, 0f, 0f, scale3250)
            centerSources3250 += source3250
            add3250(
                source3250 = source3250,
                dx3250 = obsCenter3250.x - movedFilCenter3250.x,
                dy3250 = obsCenter3250.y - movedFilCenter3250.y,
                rot3250 = rot3250,
                scale3250 = scale3250,
                mask3250 = ev3250.name3250,
                reason3250 = reason3250
            )
        }

        for (scale3250 in scaleCandidates3250) {
            for (rot3250 in rotCandidates3250) {
                if (input3250.usedLockedLocal3250) {
                    for (dxDelta3250 in lockedMicroShiftCandidates3250(maxDxFromSeed3250)) {
                        for (dyDelta3250 in lockedMicroShiftCandidates3250(maxDyFromSeed3250)) {
                            add3250(
                                "green_micro_seed",
                                input3250.seedDx3250 + dxDelta3250,
                                input3250.seedDy3250 + dyDelta3250,
                                rot3250,
                                scale3250,
                                "green_to_fil",
                                "green_to_fil_micro_shift"
                            )
                        }
                    }
                    continue
                }
                add3250("seed", input3250.seedDx3250, input3250.seedDy3250, rot3250, scale3250, "seed", "seed_center_physical_scale")
                evidence3250["ALL"]?.let { addAligned3250("center", it, rot3250, scale3250, "observed_inner_center") }
                evidence3250["BOTTOM"]?.let { addAligned3250("bottom", it, rot3250, scale3250, "bottom_anchored_center") }
                evidence3250["NASAL"]?.let { addAligned3250("nasal", it, rot3250, scale3250, "nasal_anchored_center") }
                evidence3250["TOP"]?.let { addAligned3250("top", it, rot3250, scale3250, "top_validation_center") }
                evidence3250["TEMPORAL"]?.let { addAligned3250("temporal", it, rot3250, scale3250, "temporal_validation_center") }
            }
        }
        val unique3250 = out3250
            .distinctBy {
                "${it.source3250}:${(it.dx3250 * 2f).roundToInt()}:${(it.dy3250 * 2f).roundToInt()}:" +
                    "${(it.rotDeg3250 * 4f).roundToInt()}:${(it.scale3250 * 100f).roundToInt()}"
            }
            .sortedWith(compareBy<TransformHypothesis3250> { sourcePriority3250(it.source3250) }
                .thenBy { abs(it.scale3250 - 1f) }
                .thenBy { abs(it.rotDeg3250) })
            .take(TRANSFORM_MAX_COARSE_HYPOTHESES_3250)
        Log.d(
            TAG,
            "POLY_ARC_HYPOTHESIS_GEN3250[${input3250.eyeLabel3250}] profile=${input3250.arcFitProfile3250} " +
                "usedLockedLocal=${input3250.usedLockedLocal3250} usedInnerOnly=${input3250.usedInnerOnly3250} " +
                "scaleNormalMin=${fmt3_3250(TRANSFORM_SCALE_NORMAL_MIN_3250)} scaleNormalMax=${fmt3_3250(TRANSFORM_SCALE_NORMAL_MAX_3250)} " +
                "scaleFallbackMin=${fmt3_3250(TRANSFORM_SCALE_MIN_3250)} scaleFallbackMax=${fmt3_3250(TRANSFORM_SCALE_MAX_3250)} " +
                "scaleCandidates=${scaleCandidates3250.joinToString(",", transform = ::fmt3_3250)} " +
                "rotCandidates=${rotCandidates3250.joinToString(",", transform = ::fmt1_3250)} " +
                "centerCandidates=${centerSources3250.size} hypothesisCount=${unique3250.size}"
        )
        return unique3250
    }

    private fun buildSectorEvidence3250(
        input3250: Input3250,
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        center3250: PointF
    ): Map<String, SectorEvidence3250> {
        val observedBySector3250 = Array(8) { ArrayList<PointF>() }
        polys3250.forEach { poly3250 ->
            downsampleByStride3250(poly3250.pointsLocal, 180).forEach { p3250 ->
                observedBySector3250[rIndexForPoint3250(p3250, center3250, input3250.eyeLabel3250) / 100] += p3250
            }
        }
        val filBySector3250 = Array(8) { ArrayList<PointF>() }
        input3250.filLocal3250.forEach { p3250 ->
            filBySector3250[rIndexForPoint3250(p3250, center3250, input3250.eyeLabel3250) / 100] += p3250
        }
        fun pts3250(src3250: Array<ArrayList<PointF>>, ids3250: Set<Int>): List<PointF> = ids3250.flatMap { src3250[it] }
        fun ev3250(name3250: String, ids3250: Set<Int>): Pair<String, SectorEvidence3250> {
            return name3250 to SectorEvidence3250(name3250, ids3250, pts3250(observedBySector3250, ids3250), pts3250(filBySector3250, ids3250))
        }
        return mapOf(
            ev3250("NASAL", setOf(0, 7)),
            ev3250("TOP", setOf(1, 2)),
            ev3250("TEMPORAL", setOf(3, 4)),
            ev3250("BOTTOM", setOf(5, 6)),
            "ALL" to SectorEvidence3250("ALL", (0..7).toSet(), observedBySector3250.flatMap { it }, filBySector3250.flatMap { it })
        )
    }

    private fun scaleCandidatesFromEvidence3250(input3250: Input3250, evidence3250: Map<String, SectorEvidence3250>): List<Float> {
        val candidates3250 = ArrayList<Pair<String, Float>>()
        fun add3250(source3250: String, value3250: Float) {
            if (value3250.isFinite() && value3250 in TRANSFORM_SCALE_MIN_3250..TRANSFORM_SCALE_MAX_3250) candidates3250 += source3250 to value3250
        }
        listOf(0.98f, 0.99f, 1.00f, 1.01f, 1.02f).forEach { add3250("normal", it) }
        fun spanScale3250(ev3250: SectorEvidence3250?, horizontal3250: Boolean, source3250: String) {
            if (ev3250 == null || !ev3250.available3250) return
            val obsBox3250 = bbox3250(ev3250.points3250)
            val filBox3250 = bbox3250(ev3250.filPoints3250)
            val obsSpan3250 = if (horizontal3250) obsBox3250[2] - obsBox3250[0] else obsBox3250[3] - obsBox3250[1]
            val filSpan3250 = if (horizontal3250) filBox3250[2] - filBox3250[0] else filBox3250[3] - filBox3250[1]
            add3250(source3250, obsSpan3250 / filSpan3250.coerceAtLeast(1f))
        }
        spanScale3250(evidence3250["ALL"], true, "width")
        spanScale3250(evidence3250["ALL"], false, "height")
        spanScale3250(evidence3250["BOTTOM"], true, "bottom")
        spanScale3250(evidence3250["TOP"], true, "top")
        val radialRatios3250 = ArrayList<Float>()
        val center3250 = bboxCenter3250(input3250.filLocal3250)
        evidence3250["ALL"]?.points3250?.forEach { p3250 ->
            val r3250 = rIndexForPoint3250(p3250, center3250, input3250.eyeLabel3250)
            val filIdx3250 = ((r3250 / 800f) * input3250.filLocal3250.size).roundToInt().coerceIn(0, input3250.filLocal3250.lastIndex)
            val filRadius3250 = dist3250(input3250.filLocal3250[filIdx3250], center3250).coerceAtLeast(1f)
            radialRatios3250 += dist3250(p3250, center3250) / filRadius3250
        }
        if (radialRatios3250.isNotEmpty()) add3250("radial", percentile3250(radialRatios3250, 0.5f))
        val evidenceMedian3250 = candidates3250.filter { it.first != "normal" }.map { it.second }.takeIf { it.isNotEmpty() }?.let { percentile3250(it, 0.5f) } ?: 1f
        return candidates3250
            .map { it.second }
            .distinctBy { (it * 1000f).roundToInt() }
            .sortedBy { scaleCandidatePriority3250(it, evidenceMedian3250) }
            .take(7)
            .sorted()
    }

    private fun scaleCandidatePriority3250(scale3250: Float, evidenceMedian3250: Float): Float {
        val normalPenalty3250 = if (scale3250 in TRANSFORM_SCALE_NORMAL_MIN_3250..TRANSFORM_SCALE_NORMAL_MAX_3250) 0f else 0.50f
        return normalPenalty3250 + abs(scale3250 - 1f) * 2f + abs(scale3250 - evidenceMedian3250)
    }

    private fun rotCandidatesFromEvidence3250(evidence3250: Map<String, SectorEvidence3250>, maxRotFromSeed3250: Float): List<Float> {
        val out3250 = ArrayList<Float>()
        fun add3250(v3250: Float) {
            if (v3250.isFinite()) out3250 += normalizeDeg3250(v3250).coerceIn(-maxRotFromSeed3250, maxRotFromSeed3250)
        }
        add3250(0f)
        listOf("TOP", "BOTTOM", "NASAL", "TEMPORAL").forEach { key3250 ->
            val ev3250 = evidence3250[key3250] ?: return@forEach
            if (!ev3250.available3250) return@forEach
            add3250(principalAngle3250(ev3250.points3250) - principalAngle3250(ev3250.filPoints3250))
        }
        val nasal3250 = evidence3250["NASAL"]
        val temporal3250 = evidence3250["TEMPORAL"]
        if (nasal3250?.available3250 == true && temporal3250?.available3250 == true) {
            add3250(angleBetween3250(centroid3250(nasal3250.points3250), centroid3250(temporal3250.points3250)) - angleBetween3250(centroid3250(nasal3250.filPoints3250), centroid3250(temporal3250.filPoints3250)))
        }
        val median3250 = if (out3250.isNotEmpty()) percentile3250(out3250, 0.5f) else 0f
        add3250(median3250 - 1f)
        add3250(median3250)
        add3250(median3250 + 1f)
        return out3250.distinctBy { (it * 4f).roundToInt() }.sortedBy { abs(it) }.take(7).sorted()
    }

    private fun sourcePriority3250(source3250: String): Int {
        return when (source3250) {
            "bottom" -> 0
            "nasal" -> 1
            "center" -> 2
            "top" -> 3
            "temporal" -> 4
            "seed" -> 5
            else -> 6
        }
    }

    private fun rIndexForPoint3250(p3250: PointF, center3250: PointF, eyeLabel3250: String): Int {
        val dx3250 = p3250.x - center3250.x
        val xCanon3250 = if (eyeLabel3250 == "OI") -dx3250 else dx3250
        val yCanon3250 = p3250.y - center3250.y
        var angle3250 = Math.toDegrees(atan2(yCanon3250.toDouble(), xCanon3250.toDouble())).toFloat()
        while (angle3250 < 0f) angle3250 += 360f
        while (angle3250 >= 360f) angle3250 -= 360f
        return ((angle3250 / 0.45f).roundToInt() % 800).coerceIn(0, 799)
    }

    private fun angleBetween3250(a3250: PointF, b3250: PointF): Float {
        return Math.toDegrees(atan2((b3250.y - a3250.y).toDouble(), (b3250.x - a3250.x).toDouble())).toFloat()
    }

    private fun sectorCoverageScore3250(c3250: Candidate3250): Float {
        val strong3250 = listOf(c3250.supportBottom3250, c3250.supportNasal3250, c3250.supportTemporal3250)
        val top3250 = c3250.supportTop3250 * 0.45f
        return ((strong3250.sum() / strong3250.size.coerceAtLeast(1).toFloat()) * 0.82f + top3250 * 0.18f).coerceIn(0f, 1f)
    }

    private fun innerCoverageScore3250(c3250: Candidate3250): Float {
        return (c3250.supportBottom3250 * 0.38f + c3250.supportNasal3250 * 0.32f + c3250.supportTemporal3250 * 0.22f + c3250.supportTop3250 * 0.08f).coerceIn(0f, 1f)
    }

    private fun finalInnerWeightedScore3250(c3250: Candidate3250): Float {
        val denom3250 = INNER_BOTTOM_WEIGHT_3250 + INNER_NASAL_WEIGHT_3250 + INNER_TEMPORAL_WEIGHT_3250 + INNER_TOP_WEIGHT_3250
        return (
            c3250.supportBottom3250 * INNER_BOTTOM_WEIGHT_3250 +
                c3250.supportNasal3250 * INNER_NASAL_WEIGHT_3250 +
                c3250.supportTemporal3250 * INNER_TEMPORAL_WEIGHT_3250 +
                c3250.supportTop3250 * INNER_TOP_WEIGHT_3250
            ) / denom3250.coerceAtLeast(1e-6f)
    }

    private fun outerPenaltyScore3250(c3250: Candidate3250): Float {
        val topOnly3250 = (c3250.supportTop3250 - max(c3250.supportBottom3250, max(c3250.supportNasal3250, c3250.supportTemporal3250))).coerceAtLeast(0f)
        val poorStrongSector3250 = (0.28f - max(c3250.supportBottom3250, c3250.supportNasal3250)).coerceAtLeast(0f)
        return (c3250.skinPenalty3250 * 0.35f + c3250.anatomyPenalty3250 * 0.45f + topOnly3250 * 0.40f + poorStrongSector3250).coerceIn(0f, 1f)
    }

    private fun logTransformCandidate3250(input3250: Input3250, candidateId3250: Int, source3250: String, c3250: Candidate3250, acceptedCandidate3250: Boolean) {
        Log.d(
            TAG,
            "POLY_ARC_TRANSFORM_CAND3250[${input3250.eyeLabel3250}] candidateId=$candidateId3250 " +
                "source=$source3250 dx=${fmt1_3250(c3250.dx3250)} dy=${fmt1_3250(c3250.dy3250)} rotDeg=${fmt1_3250(c3250.thetaDeg3250)} " +
                "scale=${fmt3_3250(c3250.scale3250)} global=${fmt3_3250(c3250.supportGlobal3250)} " +
                "greenToFilCoverage=${fmt3_3250(c3250.greenToFilCoverage3250)} greenMedian=${fmt1_3250(c3250.greenToFilMedianDist3250)} greenP90=${fmt1_3250(c3250.greenToFilP90Dist3250)} " +
                "top=${fmt3_3250(c3250.supportTop3250)} bottom=${fmt3_3250(c3250.supportBottom3250)} " +
                "nasal=${fmt3_3250(c3250.supportNasal3250)} temporal=${fmt3_3250(c3250.supportTemporal3250)} " +
                "sectorCoverage=${fmt3_3250(sectorCoverageScore3250(c3250))} innerCoverage=${fmt3_3250(innerCoverageScore3250(c3250))} " +
                "outerPenalty=${fmt3_3250(outerPenaltyScore3250(c3250))} acceptedCandidate=$acceptedCandidate3250"
        )
    }

    private fun logScaleDiag3250(input3250: Input3250, supportPoints3250: List<PointF>, c3250: Candidate3250) {
        val seedBox3250 = bbox3250(input3250.filLocal3250)
        val supportBox3250 = bbox3250(supportPoints3250)
        val seedW3250 = (seedBox3250[2] - seedBox3250[0]).coerceAtLeast(1f)
        val seedH3250 = (seedBox3250[3] - seedBox3250[1]).coerceAtLeast(1f)
        val supportW3250 = (supportBox3250[2] - supportBox3250[0]).coerceAtLeast(1f)
        val supportH3250 = (supportBox3250[3] - supportBox3250[1]).coerceAtLeast(1f)
        val observedScaleX3250 = (supportW3250 / seedW3250).coerceIn(0f, 9.999f)
        val observedScaleY3250 = (supportH3250 / seedH3250).coerceIn(0f, 9.999f)
        val ratio3250 = if (observedScaleY3250 > 0f) observedScaleX3250 / observedScaleY3250 else 999f
        val warn3250 = ratio3250 < 0.94f || ratio3250 > 1.06f
        Log.d(
            TAG,
            "POLY_ARC_SCALE_DIAG3250[${input3250.eyeLabel3250}] uniformScale=${fmt3_3250(c3250.scale3250)} " +
                "observedScaleX=${fmt3_3250(observedScaleX3250)} observedScaleY=${fmt3_3250(observedScaleY3250)} " +
                "ratioXY=${fmt3_3250(ratio3250)} posePerspectiveWarn=$warn3250"
        )
    }

    private fun buildAnchorContract3250(input3250: Input3250, c3250: Candidate3250): AnchorContract3250 {
        val center3250 = bboxCenter3250(input3250.filLocal3250)
        val poseCounts3250 = countAnchorSectors3250(input3250.posePolys3250, center3250, input3250.eyeLabel3250)
        val supportCounts3250 = countAnchorSectors3250(input3250.observedPolys3250, center3250, input3250.eyeLabel3250)
        val bottomPose3250 = poseCounts3250["BOTTOM"] ?: 0
        val bottomSupport3250 = (supportCounts3250["BOTTOM"] ?: 0) - bottomPose3250
        val promoted3250 = bottomPose3250 == 0 && bottomSupport3250 > 0 && c3250.supportBottom3250 >= 0.20f
        val promotedCount3250 = if (promoted3250) bottomSupport3250.coerceAtLeast(1) else 0
        val rejectReason3250 = when {
            bottomPose3250 > 0 -> "bottom_pose_present"
            bottomSupport3250 <= 0 -> "no_bottom_support_candidates"
            promoted3250 -> "promoted_from_support"
            else -> "bottom_support_not_promoted"
        }
        Log.d(
            TAG,
            "POLY_ARC_BOTTOM_PROMOTE3250[${input3250.eyeLabel3250}] bottomPoseCandidates=$bottomPose3250 " +
                "bottomSupportCandidates=${bottomSupport3250.coerceAtLeast(0)} promoted=$promoted3250 " +
                "promotedCount=$promotedCount3250 rejectReason=$rejectReason3250"
        )
        return AnchorContract3250(
            nasalPoseCandidates3250 = poseCounts3250["NASAL"] ?: 0,
            bottomPoseCandidates3250 = bottomPose3250,
            topPoseCandidates3250 = poseCounts3250["TOP"] ?: 0,
            temporalPoseCandidates3250 = poseCounts3250["TEMPORAL"] ?: 0,
            bottomSupportCandidates3250 = bottomSupport3250.coerceAtLeast(0),
            bottomPromoted3250 = promoted3250,
            bottomPromotedCount3250 = promotedCount3250
        )
    }

    private fun countAnchorSectors3250(polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>, center3250: PointF, eyeLabel3250: String): Map<String, Int> {
        val counts3250 = HashMap<String, Int>()
        polys3250.forEach { poly3250 ->
            val sector3250 = dominantAnchorSector3250(poly3250.pointsLocal, center3250, eyeLabel3250)
            if (sector3250 != "UNKNOWN") counts3250[sector3250] = (counts3250[sector3250] ?: 0) + 1
        }
        return counts3250
    }

    private fun dominantAnchorSector3250(points3250: List<PointF>, center3250: PointF, eyeLabel3250: String): String {
        if (points3250.size < 3) return "UNKNOWN"
        val counts3250 = IntArray(4)
        val step3250 = max(1, points3250.size / 80)
        var i3250 = 0
        while (i3250 < points3250.size) {
            when (rIndexForPoint3250(points3250[i3250], center3250, eyeLabel3250) / 100) {
                0, 7 -> counts3250[0]++
                5, 6 -> counts3250[1]++
                1, 2 -> counts3250[2]++
                3, 4 -> counts3250[3]++
            }
            i3250 += step3250
        }
        val maxIdx3250 = counts3250.indices.maxByOrNull { counts3250[it] } ?: return "UNKNOWN"
        if (counts3250[maxIdx3250] <= 0) return "UNKNOWN"
        return when (maxIdx3250) {
            0 -> "NASAL"
            1 -> "BOTTOM"
            2 -> "TOP"
            3 -> "TEMPORAL"
            else -> "UNKNOWN"
        }
    }

    private fun explainedAnchorMask3250(validation3250: PoseValidation3250): ExplainedAnchorMask3250 {
        return ExplainedAnchorMask3250(
            nasalExplained3250 = validation3250.nasal3250.state3250 == SectorObsState3250.OBSERVABLE_FIT,
            bottomExplained3250 = validation3250.bottom3250.state3250 == SectorObsState3250.OBSERVABLE_FIT,
            topExplained3250 = validation3250.top3250.state3250 == SectorObsState3250.OBSERVABLE_FIT,
            temporalExplained3250 = validation3250.temporal3250.state3250 == SectorObsState3250.OBSERVABLE_FIT
        )
    }

    private fun anchorRejectReason3250(
        profile3250: ArcFitProfile3250,
        contract3250: AnchorContract3250,
        explained3250: ExplainedAnchorMask3250,
        validation3250: PoseValidation3250,
        c3250: Candidate3250
    ): String {
        if (c3250.scale3250 < TRANSFORM_SCALE_MIN_3250 || c3250.scale3250 > TRANSFORM_SCALE_MAX_3250) {
            return "scale_outside_metric_contract"
        }
        if (profile3250 == ArcFitProfile3250.PERFORADO || profile3250 == ArcFitProfile3250.RIMLESS) {
            return "profile_not_apt_for_full_rim_arcfit"
        }
        val temporalDominant3250 =
            c3250.supportTemporal3250 >= 0.55f &&
                !explained3250.nasalExplained3250 &&
                !explained3250.bottomExplained3250 &&
                !explained3250.topExplained3250
        val temporalOverpowersMetricAnchors3250 =
            c3250.supportTemporal3250 > max(c3250.supportNasal3250, max(c3250.supportBottom3250, c3250.supportTop3250)) + 0.35f &&
                (!explained3250.nasalExplained3250 || (!explained3250.bottomExplained3250 && !explained3250.topExplained3250))
        if (temporalDominant3250 || temporalOverpowersMetricAnchors3250) {
            return "temporal_dominated_pose"
        }
        if (profile3250 == ArcFitProfile3250.RANURADO) {
            return "ok"
        }
        if ((c3250.scale3250 < TRANSFORM_SCALE_NORMAL_MIN_3250 || c3250.scale3250 > TRANSFORM_SCALE_NORMAL_MAX_3250) && finalInnerWeightedScore3250(c3250) < 0.26f) {
            return "scale_debug_without_inner_score"
        }
        return "ok"
    }

    private fun logPoseValidation3250(
        input3250: Input3250,
        c3250: Candidate3250,
        validation3250: PoseValidation3250,
        accepted3250: Boolean,
        metricValid3250: Boolean,
        reason3250: String
    ) {
        fun sec3250(v3250: SectorPoseValidation3250): String {
            return "${v3250.state3250}:cov=${fmt3_3250(v3250.coverage3250)},med=${fmt1_3250(v3250.medianDist3250)},p90=${fmt1_3250(v3250.p90Dist3250)},gap=${fmt1_3250(v3250.maxGapDeg3250)}"
        }
        Log.d(
            TAG,
            "POSE_VALIDATE3250[${input3250.eyeLabel3250}] dx=${fmt1_3250(c3250.dx3250)} dy=${fmt1_3250(c3250.dy3250)} " +
                "rot=${fmt1_3250(c3250.thetaDeg3250)} scale=${fmt3_3250(c3250.scale3250)} " +
                "nasal=${sec3250(validation3250.nasal3250)} bottom=${sec3250(validation3250.bottom3250)} " +
                "top=${sec3250(validation3250.top3250)} temporal=${sec3250(validation3250.temporal3250)} " +
                "accepted=$accepted3250 metricValid=$metricValid3250 reason=$reason3250"
        )
    }

    private fun buildPoseValidation3250(input3250: Input3250, c3250: Candidate3250): PoseValidation3250 {
        fun sector3250(name3250: String, weak3250: Boolean = false): SectorPoseValidation3250 {
            val samples3250 = c3250.samples3250.filter { it.sector3250 == name3250 }
            val eval3250 = evalSector3250(
                samples3250 = samples3250,
                hitDist3250 = input3250.hitDistPx3250,
                weight3250 = 1f,
                weak3250 = weak3250
            )
            return SectorPoseValidation3250(
                sector3250 = name3250,
                state3250 = eval3250.state3250,
                coverage3250 = eval3250.coverage3250,
                medianDist3250 = percentile3250(samples3250.map { it.dist3250 }, 0.50f),
                p90Dist3250 = percentile3250(samples3250.map { it.dist3250 }, 0.90f),
                maxGapDeg3250 = sectorMaxGapDeg3250(c3250.fitted3250, samples3250)
            )
        }
        return PoseValidation3250(
            top3250 = sector3250("TOP", weak3250 = true),
            bottom3250 = sector3250("BOTTOM"),
            nasal3250 = sector3250("NASAL"),
            temporal3250 = sector3250("TEMPORAL")
        )
    }

    private fun evaluateInputCoverage3250(input3250: Input3250, c3250: Candidate3250): InputCoverage3250 {
        var totalInputLen3250 = 0f
        var totalExplainedLen3250 = 0f
        var explainedPolys3250 = 0
        val hitDist3250 = input3250.hitDistPx3250.coerceAtLeast(1f)
        input3250.posePolys3250.forEach { poly3250 ->
            val pts3250 = poly3250.pointsLocal
            val polyLen3250 = arcLength3250(pts3250)
            if (pts3250.size < 2 || polyLen3250 <= 0f) return@forEach
            var matchedLen3250 = 0f
            for (i3250 in 1 until pts3250.size) {
                val a3250 = pts3250[i3250 - 1]
                val b3250 = pts3250[i3250]
                val segLen3250 = dist3250(a3250, b3250)
                val aMatch3250 = nearestDistanceToPolyline3250(a3250, c3250.fitted3250) <= hitDist3250
                val bMatch3250 = nearestDistanceToPolyline3250(b3250, c3250.fitted3250) <= hitDist3250
                if (aMatch3250 && bMatch3250) matchedLen3250 += segLen3250
            }
            val coverage3250 = matchedLen3250 / polyLen3250.coerceAtLeast(1f)
            totalInputLen3250 += polyLen3250
            if (coverage3250 >= 0.45f) {
                explainedPolys3250++
                totalExplainedLen3250 += matchedLen3250
            }
        }
        val globalCoverage3250 = if (totalInputLen3250 > 0f) {
            totalExplainedLen3250 / totalInputLen3250
        } else {
            0f
        }
        val valid3250 = totalInputLen3250 > 0f && globalCoverage3250 >= 0.70f
        Log.d(
            TAG,
            "ARCFIT_INPUT_COVERAGE3250[${input3250.eyeLabel3250}] inputPolys=${input3250.posePolys3250.size} " +
                "totalInputLenPx=${fmt1_3250(totalInputLen3250)} explainedPolys=$explainedPolys3250 " +
                "totalExplainedLenPx=${fmt1_3250(totalExplainedLen3250)} globalInputCoverage=${fmt3_3250(globalCoverage3250)} " +
                "validByInputCoverage=$valid3250"
        )
        return InputCoverage3250(
            inputPolys3250 = input3250.posePolys3250.size,
            totalInputLenPx3250 = totalInputLen3250,
            explainedPolys3250 = explainedPolys3250,
            totalExplainedLenPx3250 = totalExplainedLen3250,
            globalInputCoverage3250 = globalCoverage3250,
            validByInputCoverage3250 = valid3250
        )
    }

    private fun nearestDistanceToPolyline3250(p3250: PointF, poly3250: List<PointF>): Float {
        if (poly3250.isEmpty()) return Float.POSITIVE_INFINITY
        var best3250 = Float.POSITIVE_INFINITY
        for (q3250 in poly3250) {
            val d3250 = dist3250(p3250, q3250)
            if (d3250 < best3250) best3250 = d3250
        }
        return best3250
    }

    private fun logAnchorContract3250(input3250: Input3250, contract3250: AnchorContract3250, explained3250: ExplainedAnchorMask3250, reason3250: String) {
        val required3250 = anchorMaskString3250(
            nasal3250 = true,
            bottom3250 = contract3250.hasBottomAnchor3250,
            top3250 = contract3250.hasTopAnchor3250 || !contract3250.hasBottomAnchor3250,
            temporal3250 = false
        )
        val explainedMask3250 = anchorMaskString3250(
            nasal3250 = explained3250.nasalExplained3250,
            bottom3250 = explained3250.bottomExplained3250,
            top3250 = explained3250.topExplained3250,
            temporal3250 = explained3250.temporalExplained3250
        )
        val missing3250 = ArrayList<String>()
        if (!explained3250.nasalExplained3250) missing3250 += "NASAL"
        if (!explained3250.bottomExplained3250 && !explained3250.topExplained3250) missing3250 += "BOTTOM_OR_TOP"
        val missingText3250 = missing3250.ifEmpty { listOf("none") }.joinToString("+")
        Log.d(
            TAG,
            "POLY_ARC_ANCHOR_CONTRACT3250[${input3250.eyeLabel3250}] " +
                "profile=${input3250.arcFitProfile3250} nasalPoseCandidates=${contract3250.nasalPoseCandidates3250} bottomPoseCandidates=${contract3250.bottomPoseCandidates3250} " +
                "topPoseCandidates=${contract3250.topPoseCandidates3250} temporalPoseCandidates=${contract3250.temporalPoseCandidates3250} " +
                "requiredAnchorMask=$required3250 explainedAnchorMask=$explainedMask3250 " +
                "missingRequiredAnchors=$missingText3250 reason=$reason3250"
        )
    }

    private fun anchorMaskString3250(nasal3250: Boolean, bottom3250: Boolean, top3250: Boolean, temporal3250: Boolean): String {
        val parts3250 = ArrayList<String>()
        if (nasal3250) parts3250 += "NASAL"
        if (bottom3250) parts3250 += "BOTTOM"
        if (top3250) parts3250 += "TOP"
        if (temporal3250) parts3250 += "TEMPORAL"
        return parts3250.ifEmpty { listOf("none") }.joinToString("+")
    }

    private fun evalCandidate3250(
        input3250: Input3250,
        innerSupportPoints3250: List<PointF>,
        outerValidationPoints3250: List<PointF>,
        center3250: PointF,
        filForScore3250: List<PointF>,
        dx3250: Float,
        dy3250: Float,
        thetaDeg3250: Float,
        scale3250: Float
    ): Candidate3250 {
        val fittedFull3250 = input3250.filLocal3250.map { rotateShift3250(it, center3250, thetaDeg3250, dx3250, dy3250, scale3250) }
        val fitted3250 = filForScore3250.map { rotateShift3250(it, center3250, thetaDeg3250, dx3250, dy3250, scale3250) }
        val bbox3250 = bbox3250(fitted3250)
        val seedBox3250 = bbox3250(input3250.filLocal3250)
        val shortSide3250 = min(seedBox3250[2] - seedBox3250[0], seedBox3250[3] - seedBox3250[1]).coerceAtLeast(1f)
        val seedSigmaX3250 = (shortSide3250 * SEED_WEIGHT_SIGMA_X_FACTOR_3250).coerceAtLeast(1f)
        val seedSigmaY3250 = (shortSide3250 * SEED_WEIGHT_SIGMA_Y_FACTOR_3250).coerceAtLeast(1f)
        val dists3250 = ArrayList<Float>(fitted3250.size)
        val samples3250 = ArrayList<Sample3250>(fitted3250.size)
        var rawHitSum3250 = 0f
        var weightedHitSum3250 = 0f
        var seedWeightSum3250 = 0f
        for (i in fitted3250.indices) {
            val pFit3250 = fitted3250[i]
            var minD3250 = Float.POSITIVE_INFINITY
            var nearest3250: PointF? = null
            innerSupportPoints3250.forEach { s3250 ->
                val d3250 = dist3250(pFit3250, s3250)
                if (d3250 < minD3250) {
                    minD3250 = d3250
                    nearest3250 = s3250
                }
            }
            val sec3250 = sector3250(pFit3250, bbox3250, input3250.isLeftEyeInPhoto3250)
            val supported3250 = minD3250 <= input3250.hitDistPx3250
            val seedWeight3250 = nearest3250?.let {
                supportWeightFromSeed3250(it, input3250.filLocal3250, seedSigmaX3250, seedSigmaY3250)
            } ?: 0f
            val maskWeight3250 = nearest3250?.let {
                supportMaskWeight3250(it, input3250, ANATOMY_SUPPORT_DOWN_WEIGHT_3250, SKIN_SUPPORT_DOWN_WEIGHT_3250)
            } ?: 0f
            val supportWeight3250 = if (supported3250) (seedWeight3250 * maskWeight3250).coerceIn(0f, 1f) else 0f
            if (supported3250) rawHitSum3250 += 1f
            weightedHitSum3250 += supportWeight3250
            seedWeightSum3250 += seedWeight3250
            dists3250 += minD3250
            samples3250 += Sample3250(filForScore3250[i], pFit3250, nearest3250, minD3250, sec3250, supported3250, supportWeight3250)
        }
        val supportGlobal3250 = fracSupported3250(samples3250)
        val topSector3250 = evalSector3250(samples3250.filter { it.sector3250 == "TOP" }, input3250.hitDistPx3250, CAND_SLOT_TOP_WEIGHT_3250, weak3250 = true)
        val bottomSector3250 = evalSector3250(samples3250.filter { it.sector3250 == "BOTTOM" }, input3250.hitDistPx3250, CAND_SLOT_BOTTOM_WEIGHT_3250)
        val nasalSector3250 = evalSector3250(samples3250.filter { it.sector3250 == "NASAL" }, input3250.hitDistPx3250, CAND_SLOT_SIDE_WEIGHT_3250 * 0.5f)
        val temporalSector3250 = evalSector3250(samples3250.filter { it.sector3250 == "TEMPORAL" }, input3250.hitDistPx3250, CAND_SLOT_SIDE_WEIGHT_3250 * 0.5f)
        val supportTop3250 = topSector3250.coverage3250
        val supportBottom3250 = bottomSector3250.coverage3250
        val supportNasal3250 = nasalSector3250.coverage3250
        val supportTemporal3250 = temporalSector3250.coverage3250
        val supportRaw3250 = rawHitSum3250 / fitted3250.size.coerceAtLeast(1).toFloat()
        val supportWeighted3250 = weightedHitSum3250 / fitted3250.size.coerceAtLeast(1).toFloat()
        val seedWeightAvg3250 = seedWeightSum3250 / fitted3250.size.coerceAtLeast(1).toFloat()
        val med3250 = percentile3250(dists3250, 0.5f)
        val p903250 = percentile3250(dists3250, 0.9f)
        val maxGap3250 = maxGapDeg3250(fitted3250, samples3250)
        val topDominancePenalty3250 = if (supportTop3250 > supportBottom3250 + 0.18f) (supportTop3250 - supportBottom3250) * 0.16f else 0f
        val transformPenalty3250 =
            (abs(thetaDeg3250) / input3250.maxRotFromSeedDeg3250.coerceAtLeast(0.25f)).coerceIn(0f, 1f) * 0.02f +
                (abs(scale3250 - 1f) / input3250.maxScaleDelta3250.coerceAtLeast(0.001f)).coerceIn(0f, 1f) * 0.02f +
                (abs(dy3250 - input3250.seedDy3250) / 1f.coerceAtLeast(input3250.maxDyFromSeedPx3250.takeIf { it.isFinite() && it > 0f } ?: (shortSide3250 * SEED_LOCK_MAX_DY_FACTOR_3250))).coerceIn(0f, 1f) * 0.025f
        val skinPenalty3250 = maskFraction3250(fitted3250, input3250.skinMaskRoiU83250, input3250.roiW3250, input3250.roiH3250)
        val anatomyPenalty3250 = maskFraction3250(fitted3250, input3250.anatomyMaskRoiU83250, input3250.roiW3250, input3250.roiH3250)
        val outerValidationScore3250 = outerValidationScore3250(input3250, fitted3250, outerValidationPoints3250, bbox3250)
        val outerBonus3250 = 0f
        val greenToFil3250 = greenToFilStats3250(innerSupportPoints3250, fittedFull3250, input3250.hitDistPx3250)
        val greenFitScore3250 =
            greenToFil3250.coverage3250 * 1.75f +
                (1f - greenToFil3250.medianDist3250 / 24f).coerceIn(0f, 1f) * 0.55f +
                (1f - greenToFil3250.p90Dist3250 / 48f).coerceIn(0f, 1f) * 0.25f -
                transformPenalty3250 * 0.75f -
                skinPenalty3250 * 0.06f -
                anatomyPenalty3250 * 0.08f
        val legacyScore3250 =
            (bottomSector3250.contribution3250 +
                nasalSector3250.contribution3250 +
                temporalSector3250.contribution3250 +
                topSector3250.contribution3250 +
                supportWeighted3250 * CAND_SLOT_GLOBAL_WEIGHT_3250) * INNER_RIM_SCORE_WEIGHT_3250 +
                outerBonus3250 +
                (1f - med3250 / 30f).coerceIn(0f, 1f) * CAND_SLOT_DIST_WEIGHT_3250 -
                skinPenalty3250 * 0.10f -
                anatomyPenalty3250 * 0.16f -
                topDominancePenalty3250 -
                transformPenalty3250
        val score3250 = greenFitScore3250 + legacyScore3250 * 0.25f
        return Candidate3250(
            dx3250, dy3250, thetaDeg3250, scale3250, score3250, samples3250,
            supportGlobal3250, supportTop3250, supportBottom3250, supportNasal3250, supportTemporal3250,
            med3250, p903250, maxGap3250, fittedFull3250, skinPenalty3250, anatomyPenalty3250,
            supportRaw3250, supportWeighted3250, seedWeightAvg3250, outerValidationScore3250, outerBonus3250,
            greenToFil3250.count3250, greenToFil3250.covered3250, greenToFil3250.coverage3250,
            greenToFil3250.medianDist3250, greenToFil3250.p90Dist3250
        )
    }

    private fun greenToFilStats3250(
        greenPts3250: List<PointF>,
        fittedFil3250: List<PointF>,
        tubePx3250: Float
    ): GreenToFilStats3250 {
        if (greenPts3250.isEmpty() || fittedFil3250.isEmpty()) {
            return GreenToFilStats3250(0, 0, 0f, 999f, 999f)
        }
        val dists3250 = greenPts3250.map { nearestDistanceToPolyline3250(it, fittedFil3250) }
        val covered3250 = dists3250.count { it <= tubePx3250 }
        return GreenToFilStats3250(
            count3250 = greenPts3250.size,
            covered3250 = covered3250,
            coverage3250 = covered3250.toFloat() / greenPts3250.size.coerceAtLeast(1).toFloat(),
            medianDist3250 = percentile3250(dists3250, 0.50f),
            p90Dist3250 = percentile3250(dists3250, 0.90f)
        )
    }

    private fun toResult3250(c3250: Candidate3250, input3250: Input3250): Result3250 {
        val expectedFit3250 = evaluateArcExpectedObservedFit3250(input3250, c3250)
        val metricValidBeforeAnchor3250 = expectedFit3250.expectedObservedFitOk3250 && expectedFit3250.globalConcurrenceOk3250
        val innerGateReason3250 = innerAcceptGateReason3250(c3250)
        val innerGateOk3250 = innerGateReason3250 == "ok"
        val acceptedBeforeAnchor3250 = metricValidBeforeAnchor3250 && innerGateOk3250 && abs(c3250.thetaDeg3250) <= input3250.maxThetaDeg3250
        val contract3250 = buildAnchorContract3250(input3250, c3250)
        val validation3250 = buildPoseValidation3250(input3250, c3250)
        val explained3250 = explainedAnchorMask3250(validation3250)
        val inputCoverage3250 = evaluateInputCoverage3250(input3250, c3250)
        val anchorRejectReason3250 = anchorRejectReason3250(input3250.arcFitProfile3250, contract3250, explained3250, validation3250, c3250)
        val anchorGateOk3250 = anchorRejectReason3250 == "ok"
        val legacyMetricValid3250 = metricValidBeforeAnchor3250 && innerGateOk3250 && anchorGateOk3250 && inputCoverage3250.validByInputCoverage3250
        val legacyAccepted3250 = acceptedBeforeAnchor3250 && anchorGateOk3250 && inputCoverage3250.validByInputCoverage3250
        val greenCoverageFitOk3250 = greenToFilCoverageFitOk3250(input3250, c3250)
        val metricValid3250 = greenCoverageFitOk3250
        val accepted3250 = greenCoverageFitOk3250
        val partialVotes3250 = listOf(c3250.supportBottom3250 >= 0.20f, c3250.supportNasal3250 >= 0.18f, c3250.supportTemporal3250 >= 0.18f).count { it }
        val partialBeforeAnchor3250 = !acceptedBeforeAnchor3250 && metricValidBeforeAnchor3250 && finalInnerWeightedScore3250(c3250) >= 0.16f && partialVotes3250 >= 2
        val partial3250 = !greenCoverageFitOk3250 && partialBeforeAnchor3250 && anchorGateOk3250
        val reason3250 = when {
            greenCoverageFitOk3250 -> "green_to_fil_coverage_fit_3250"
            accepted3250 -> "ok"
            partial3250 -> "partial_support"
            !innerGateOk3250 -> innerGateReason3250
            !anchorGateOk3250 -> anchorRejectReason3250
            !inputCoverage3250.validByInputCoverage3250 -> "input_coverage_below_threshold"
            !expectedFit3250.expectedObservedFitOk3250 -> "expected_observed_mismatch:${expectedFit3250.reason3250}"
            !expectedFit3250.globalConcurrenceOk3250 -> "global_concurrence_mismatch:${expectedFit3250.reason3250}"
            c3250.supportBottom3250 < 0.25f -> "weak_bottom_support"
            c3250.supportNasal3250 < 0.20f -> "weak_nasal_support"
            c3250.supportTemporal3250 < 0.20f -> "weak_temporal_support"
            c3250.supportGlobal3250 < 0.35f -> "weak_global_support"
            else -> "weak_global_support"
        }
        logAnchorContract3250(input3250, contract3250, explained3250, reason3250)
        Log.d(
            TAG,
            "POLY_ARC_ACCEPT_GATE3250[${input3250.eyeLabel3250}] global=${fmt3_3250(c3250.supportGlobal3250)} " +
                "top=${fmt3_3250(c3250.supportTop3250)} bottom=${fmt3_3250(c3250.supportBottom3250)} " +
                "nasal=${fmt3_3250(c3250.supportNasal3250)} temporal=${fmt3_3250(c3250.supportTemporal3250)} " +
                "acceptedBeforeAnchorGate=$acceptedBeforeAnchor3250 acceptedAfterAnchorGate=$accepted3250 " +
                "metricValid=$metricValid3250 rejectReason=$reason3250"
        )
        Log.d(
            TAG,
            "GREEN_TO_FIL_COVERAGE_FIT3250[${input3250.eyeLabel3250}] source=green_to_fil_coverage_fit_3250 " +
                "greenPts=${c3250.greenToFilCount3250} covered=${c3250.greenToFilCovered3250} " +
                "coverage=${fmt3_3250(c3250.greenToFilCoverage3250)} median=${fmt1_3250(c3250.greenToFilMedianDist3250)} " +
                "p90=${fmt1_3250(c3250.greenToFilP90Dist3250)} tubePx=${fmt1_3250(input3250.hitDistPx3250)} " +
                "dx=${fmt1_3250(c3250.dx3250)} dy=${fmt1_3250(c3250.dy3250)} rot=${fmt1_3250(c3250.thetaDeg3250)} " +
                "scale=${fmt3_3250(c3250.scale3250)} acceptedByGreen=$greenCoverageFitOk3250 " +
                "legacyAccepted=$legacyAccepted3250 legacyMetricValid=$legacyMetricValid3250"
        )
        Log.d(
            TAG,
            "INNER_OUTER_WEIGHT_AUDIT3250 side=${input3250.eyeLabel3250} innerWeight=${fmt3_3250(INNER_RIM_SCORE_WEIGHT_3250)} " +
                "outerWeight=${fmt3_3250(OUTER_RIM_SCORE_WEIGHT_3250)} unresolvedWeight=${fmt3_3250(UNRESOLVED_SCORE_WEIGHT_3250)} " +
                "innerScore=${fmt3_3250(c3250.supportWeighted3250)} outerScore=${fmt3_3250(c3250.outerValidationScore3250)} " +
                "finalScore=${fmt3_3250(c3250.score3250)} outerBonus=${fmt3_3250(c3250.outerBonus3250)}"
        )
        Log.d(
            TAG,
            "INNER_SCORE_AUDIT3250 side=${input3250.eyeLabel3250} bottomInner=${fmt3_3250(c3250.supportBottom3250)} " +
                "nasalInner=${fmt3_3250(c3250.supportNasal3250)} temporalInner=${fmt3_3250(c3250.supportTemporal3250)} " +
                "topInner=${fmt3_3250(c3250.supportTop3250)} finalInnerWeightedScore=${fmt3_3250(finalInnerWeightedScore3250(c3250))} outerIgnored=true"
        )
        val driftFromGatePx3250 = hypot(
            (c3250.dx3250 - input3250.seedDx3250).toDouble(),
            (c3250.dy3250 - input3250.seedDy3250).toDouble()
        ).toFloat()
        Log.d(
            TAG,
            "INNER_ONLY_SCORE3250 side=${input3250.eyeLabel3250} usedInnerOnly=${input3250.usedInnerOnly3250} " +
                "usedLockedLocal=${input3250.usedLockedLocal3250} driftFromGatePx=${fmt1_3250(driftFromGatePx3250)} " +
                "localDx=${fmt1_3250(c3250.dx3250)} localDy=${fmt1_3250(c3250.dy3250)} " +
                "localRot=${fmt1_3250(c3250.thetaDeg3250)} localScale=${fmt3_3250(c3250.scale3250)} " +
                "innerScore=${fmt3_3250(finalInnerWeightedScore3250(c3250))} outerPenalty=${fmt3_3250(outerPenaltyScore3250(c3250))} " +
                "outerScore=${fmt3_3250(c3250.outerValidationScore3250)} outerBonus=${fmt3_3250(c3250.outerBonus3250)}"
        )
        Log.d(
            TAG,
            "INNER_ACCEPT_GATE3250 side=${input3250.eyeLabel3250} bottomInner=${fmt3_3250(c3250.supportBottom3250)} " +
                "nasalInner=${fmt3_3250(c3250.supportNasal3250)} temporalInner=${fmt3_3250(c3250.supportTemporal3250)} " +
                "topInner=${fmt3_3250(c3250.supportTop3250)} accepted=$accepted3250 reason=$reason3250"
        )
        val final3250 = buildFinalFilFit3250(input3250, c3250, accepted3250, reason3250, metricValid3250)
        logPoseValidation3250(input3250, c3250, validation3250, accepted3250, metricValid3250, reason3250)
        logPolyArcSectorAudit3250(input3250, c3250)
        Log.d(
            TAG,
            "POLY_ARC_POSE_AUDIT3250[${input3250.eyeLabel3250}] dx=${fmt1_3250(c3250.dx3250)} dy=${fmt1_3250(c3250.dy3250)} " +
                "rot=${fmt1_3250(c3250.thetaDeg3250)} scale=${fmt3_3250(c3250.scale3250)} score=${fmt3_3250(c3250.score3250)} " +
                "accepted=$accepted3250 partial=$partial3250 metricValid=$metricValid3250 reason=$reason3250"
        )
        if (!accepted3250) {
            Log.d(
                TAG,
                "POLY_ARC_REJECT_AUDIT3250[${input3250.eyeLabel3250}] reason=$reason3250 top=${fmt3_3250(c3250.supportTop3250)} " +
                    "bottom=${fmt3_3250(c3250.supportBottom3250)} nasal=${fmt3_3250(c3250.supportNasal3250)} " +
                    "temporal=${fmt3_3250(c3250.supportTemporal3250)} global=${fmt3_3250(c3250.supportGlobal3250)} " +
                    "median=${fmt1_3250(c3250.medianDist3250)} p90=${fmt1_3250(c3250.p90Dist3250)} maxGap=${fmt1_3250(c3250.maxGapDeg3250)}"
            )
        }
        return Result3250(c3250.dx3250, c3250.dy3250, c3250.thetaDeg3250, c3250.score3250, c3250.supportGlobal3250, c3250.supportTop3250, c3250.supportBottom3250, c3250.supportNasal3250, c3250.supportTemporal3250, c3250.medianDist3250, c3250.p90Dist3250, c3250.maxGapDeg3250, accepted3250, partial3250, reason3250, final3250.fittedFilLocal3250, c3250.samples3250, finalFilFit3250 = final3250)
    }

    private fun greenToFilCoverageFitOk3250(input3250: Input3250, c3250: Candidate3250): Boolean {
        if (c3250.greenToFilCount3250 < 12) return false
        if (c3250.greenToFilCoverage3250 < 0.68f) return false
        if (c3250.greenToFilMedianDist3250 > input3250.hitDistPx3250 * 0.75f) return false
        if (c3250.greenToFilP90Dist3250 > input3250.hitDistPx3250 * 1.85f) return false
        if (abs(c3250.thetaDeg3250) > input3250.maxRotFromSeedDeg3250.coerceAtLeast(0.25f)) return false
        if (abs(c3250.scale3250 - 1f) > input3250.maxScaleDelta3250.coerceAtLeast(0.001f) + 0.0001f) return false
        return true
    }

    private fun buildFinalFilFit3250(input3250: Input3250, c3250: Candidate3250, valid3250: Boolean, reason3250: String, metricValid3250: Boolean): FinalFilFit3250 {
        val rawLocalBox3250 = rectFromBbox3250(bbox3250(c3250.fitted3250))
        val greenCoverageSource3250 = reason3250 == "green_to_fil_coverage_fit_3250"
        val pxmm3250 = if (input3250.pxPerMmSeed3250.isFinite() && input3250.pxPerMmSeed3250 > 0f) {
            input3250.pxPerMmSeed3250 * if (greenCoverageSource3250) c3250.scale3250 else 1f
        } else {
            Float.NaN
        }
        val targetWidthPx3250 = if (pxmm3250.isFinite() && pxmm3250 > 0f && input3250.filHboxMm3250.isFinite() && input3250.filHboxMm3250 > 1f) {
            pxmm3250 * input3250.filHboxMm3250
        } else {
            Float.NaN
        }
        val rawWidthPx3250 = rawLocalBox3250.width()
        val metricProjectionScale3250 = if (greenCoverageSource3250) {
            1f
        } else if (targetWidthPx3250.isFinite() && targetWidthPx3250 > 1f && rawWidthPx3250.isFinite() && rawWidthPx3250 > 1f) {
            targetWidthPx3250 / rawWidthPx3250
        } else {
            1f
        }
        val fittedLocal3250 = if (metricProjectionScale3250 != 1f) {
            val cx3250 = rawLocalBox3250.centerX()
            val cy3250 = rawLocalBox3250.centerY()
            c3250.fitted3250.map { p3250 ->
                PointF(
                    cx3250 + (p3250.x - cx3250) * metricProjectionScale3250,
                    cy3250 + (p3250.y - cy3250) * metricProjectionScale3250
                )
            }
        } else {
            c3250.fitted3250
        }
        val localBox3250 = rectFromBbox3250(bbox3250(fittedLocal3250))
        val globalPts3250 = fittedLocal3250.map { PointF(it.x + input3250.roiLeft3250, it.y + input3250.roiTop3250) }
        val globalBox3250 = rectFromBbox3250(bbox3250(globalPts3250))
        val centerLocal3250 = PointF(localBox3250.centerX(), localBox3250.centerY())
        val centerGlobal3250 = PointF(globalBox3250.centerX(), globalBox3250.centerY())
        Log.d(
            TAG,
            "FINAL_FIL_SCALE_FROM_SEED3250 side=${input3250.eyeLabel3250} pxmm=${fmt3_3250(pxmm3250)} " +
                "hboxMm=${fmt3_3250(input3250.filHboxMm3250)} rawW=${fmt1_3250(rawWidthPx3250)} " +
                "targetW=${fmt1_3250(targetWidthPx3250)} projectionScale=${fmt3_3250(metricProjectionScale3250)} " +
                "finalW=${fmt1_3250(localBox3250.width())}"
        )
        return FinalFilFit3250(
            eye3250 = input3250.eyeLabel3250,
            fittedFilLocal3250 = fittedLocal3250,
            fittedFilGlobal3250 = globalPts3250,
            bboxLocal3250 = localBox3250,
            bboxGlobal3250 = globalBox3250,
            centerLocal3250 = centerLocal3250,
            centerGlobal3250 = centerGlobal3250,
            dx3250 = c3250.dx3250,
            dy3250 = c3250.dy3250,
            rotDeg3250 = c3250.thetaDeg3250,
            scale3250 = c3250.scale3250 * metricProjectionScale3250,
            pxPerMm3250 = pxmm3250,
            score3250 = c3250.score3250,
            valid3250 = valid3250 && fittedLocal3250.size >= 8,
            reason3250 = reason3250,
            metricValid3250 = metricValid3250,
            source3250 = if (greenCoverageSource3250) "green_to_fil_coverage_fit_3250" else "poly_arc_fil_fit_seed_pxmm_projection"
        )
    }

    private fun innerAcceptGateReason3250(c3250: Candidate3250): String {
        val innerScore3250 = finalInnerWeightedScore3250(c3250)
        val structuralContinuityOk3250 = c3250.maxGapDeg3250 <= 150f || c3250.supportGlobal3250 >= 0.26f
        return when {
            innerScore3250 < MIN_INNER_WEIGHTED_SCORE_3250 -> "weak_inner_weighted_score"
            !structuralContinuityOk3250 -> "weak_inner_structural_continuity"
            else -> "ok"
        }
    }

    private fun outerValidationScore3250(
        input3250: Input3250,
        fitted3250: List<PointF>,
        outerValidationPoints3250: List<PointF>,
        bbox3250: FloatArray
    ): Float {
        if (fitted3250.isEmpty() || outerValidationPoints3250.isEmpty()) return 0f
        var weighted3250 = 0f
        var count3250 = 0
        fitted3250.forEach { pFit3250 ->
            var minD3250 = Float.POSITIVE_INFINITY
            outerValidationPoints3250.forEach { pObs3250 ->
                val d3250 = dist3250(pFit3250, pObs3250)
                if (d3250 < minD3250) minD3250 = d3250
            }
            val sector3250 = sector3250(pFit3250, bbox3250, input3250.isLeftEyeInPhoto3250)
            val sectorWeight3250 = when (sector3250) {
                "TOP" -> 0.45f
                "BOTTOM" -> 1.0f
                "NASAL" -> 0.90f
                "TEMPORAL" -> 0.65f
                else -> 0.50f
            }
            val hit3250 = (1f - minD3250 / (input3250.hitDistPx3250 * 1.50f).coerceAtLeast(1f)).coerceIn(0f, 1f)
            weighted3250 += hit3250 * sectorWeight3250
            count3250++
        }
        return (weighted3250 / count3250.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    }

    private fun evaluateArcExpectedObservedFit3250(input3250: Input3250, c3250: Candidate3250): ArcExpectedObservedFit3250 {
        val fitted3250 = downsampleByStride3250(c3250.fitted3250, input3250.maxFilSamples3250.coerceAtLeast(48))
        val observed3250 = buildObservedPoints3250(
            input3250.posePolys3250,
            input3250.maxSupportPoints3250.coerceAtLeast(200)
        )
        val seedBox3250 = bbox3250(input3250.filLocal3250)
        val shortSide3250 = min(seedBox3250[2] - seedBox3250[0], seedBox3250[3] - seedBox3250[1]).coerceAtLeast(1f)
        val deltaMatchPx3250 = input3250.hitDistPx3250.coerceIn(4f, shortSide3250 * 0.16f)
        val maxBridgeGapFilPts3250 = max(4, (fitted3250.size * 0.055f).toInt())
        val maxBridgeGapPx3250 = max(deltaMatchPx3250 * 3.0f, shortSide3250 * 0.18f)
        val box3250 = bbox3250(fitted3250)
        val hits3250 = fitted3250.mapIndexed { idx3250, p3250 ->
            val nearest3250 = nearestObservedPoint3250(p3250, observed3250)
            val hit3250 = nearest3250?.takeIf { it.second <= deltaMatchPx3250 }
            ExpectedHit3250(
                filIndex3250 = idx3250,
                filPoint3250 = p3250,
                observed3250 = hit3250?.first,
                dist3250 = hit3250?.second ?: Float.POSITIVE_INFINITY,
                sector3250 = sectorDetailed3250(p3250, box3250, input3250.isLeftEyeInPhoto3250)
            )
        }

        val sectors3250 = listOf("NASAL", "TEMPORAL", "BOTTOM", "TOP", "CORNERS").map { sector3250 ->
            evaluateExpectedObservedSector3250(
                eyeLabel3250 = input3250.eyeLabel3250,
                sector3250 = sector3250,
                hits3250 = if (sector3250 == "CORNERS") hits3250.filter { it.sector3250 == "NASAL" || it.sector3250 == "TEMPORAL" } else hits3250.filter { it.sector3250 == sector3250 },
                maxBridgeGapFilPts3250 = maxBridgeGapFilPts3250,
                maxBridgeGapPx3250 = maxBridgeGapPx3250
            )
        }
        val totalHits3250 = hits3250.count { it.hit3250 }
        val expectedCoverage3250 = totalHits3250.toFloat() / hits3250.size.coerceAtLeast(1).toFloat()
        val observedAgreement3250 = if (totalHits3250 == 0) {
            0f
        } else {
            hits3250.filter { it.hit3250 }.sumOf { (1f - (it.dist3250 / deltaMatchPx3250).coerceIn(0f, 1f)).toDouble() }.toFloat() / totalHits3250.toFloat()
        }
        val bridgeableGaps3250 = sectors3250.sumOf { it.bridgeableGaps3250 }
        val falseReentries3250 = sectors3250.sumOf { it.falseReentries3250 }
        val strongSectors3250 = sectors3250.filter { it.sector3250 != "TOP" && it.ok3250 }.size
        val topOk3250 = sectors3250.firstOrNull { it.sector3250 == "TOP" }?.ok3250 == true
        val cornersOk3250 = sectors3250.firstOrNull { it.sector3250 == "CORNERS" }?.ok3250 == true
        val globalConcurrence3250 = (strongSectors3250 / 3f + if (cornersOk3250) 0.20f else 0f + if (topOk3250) 0.08f else 0f).coerceIn(0f, 1f)
        val expectedObservedOk3250 =
            expectedCoverage3250 >= 0.18f &&
                observedAgreement3250 >= 0.42f &&
                falseReentries3250 <= max(1, bridgeableGaps3250 / 2) &&
                strongSectors3250 >= 2
        val concurrenceOk3250 = globalConcurrence3250 >= 0.56f && (cornersOk3250 || strongSectors3250 >= 2)
        val reason3250 = when {
            observed3250.size < 8 -> "not_enough_observed"
            strongSectors3250 < 2 -> "not_enough_concurrent_sectors"
            falseReentries3250 > max(1, bridgeableGaps3250 / 2) -> "false_reentries"
            expectedCoverage3250 < 0.18f -> "low_expected_coverage"
            observedAgreement3250 < 0.42f -> "low_observed_agreement"
            !concurrenceOk3250 -> "weak_global_concurrence"
            else -> "ok"
        }
        val nasalErr3250 = sectorErr3250(sectors3250, "NASAL")
        val temporalErr3250 = sectorErr3250(sectors3250, "TEMPORAL")
        val bottomErr3250 = sectorErr3250(sectors3250, "BOTTOM")
        val topErr3250 = sectorErr3250(sectors3250, "TOP")
        val cornerErr3250 = sectorErr3250(sectors3250, "CORNERS")
        Log.d(
            TAG,
            "GLOBAL_CONCURRENCE3250[${input3250.eyeLabel3250}] " +
                "nasalPoseErr=$nasalErr3250 " +
                "temporalPoseErr=$temporalErr3250 " +
                "bottomPoseErr=$bottomErr3250 " +
                "topPoseErr=$topErr3250 " +
                "cornerPoseErr=$cornerErr3250 " +
                "concurrent=$concurrenceOk3250 reason=$reason3250"
        )
        return ArcExpectedObservedFit3250(
            sectors3250 = sectors3250,
            expectedCoverage3250 = expectedCoverage3250,
            observedAgreement3250 = observedAgreement3250,
            bridgeableGaps3250 = bridgeableGaps3250,
            falseReentries3250 = falseReentries3250,
            globalConcurrence3250 = globalConcurrence3250,
            expectedObservedFitOk3250 = expectedObservedOk3250,
            globalConcurrenceOk3250 = concurrenceOk3250,
            reason3250 = reason3250
        )
    }

    private fun evaluateExpectedObservedSector3250(
        eyeLabel3250: String,
        sector3250: String,
        hits3250: List<ExpectedHit3250>,
        maxBridgeGapFilPts3250: Int,
        maxBridgeGapPx3250: Float
    ): ExpectedObservedSector3250 {
        if (hits3250.isEmpty()) {
            Log.d(TAG, "EXPECTED_OBSERVED_FIT3250[$eyeLabel3250] sector=${sector3250.lowercase()} hits=0 bridgeableGaps=0 falseReentries=0 coverage=0.000 agreement=0.000 ok=false")
            return ExpectedObservedSector3250(sector3250, 0, 0, 0, 0f, 0f, false)
        }
        val hitList3250 = hits3250.filter { it.hit3250 }
        var bridgeable3250 = 0
        var falseReentries3250 = 0
        var previousHit3250: ExpectedHit3250? = null
        for (hit3250 in hitList3250) {
            val prev3250 = previousHit3250
            if (prev3250 != null) {
                val gapFilPts3250 = hit3250.filIndex3250 - prev3250.filIndex3250 - 1
                if (gapFilPts3250 > 0) {
                    val filGapPx3250 = dist3250(prev3250.filPoint3250, hit3250.filPoint3250)
                    val obsGapPx3250 = dist3250(prev3250.observed3250!!.p3250, hit3250.observed3250!!.p3250)
                    val samePolyline3250 = prev3250.observed3250.polylineId3250 == hit3250.observed3250.polylineId3250
                    val monotonic3250 = !samePolyline3250 || hit3250.observed3250.pointIndex3250 >= prev3250.observed3250.pointIndex3250
                    val bridgeOk3250 = gapFilPts3250 <= maxBridgeGapFilPts3250 || (filGapPx3250 <= maxBridgeGapPx3250 && obsGapPx3250 <= maxBridgeGapPx3250 * 1.7f && monotonic3250)
                    if (bridgeOk3250) bridgeable3250++ else falseReentries3250++
                }
            }
            previousHit3250 = hit3250
        }
        val coverage3250 = hitList3250.size.toFloat() / hits3250.size.coerceAtLeast(1).toFloat()
        val agreement3250 = if (hitList3250.isEmpty()) {
            0f
        } else {
            hitList3250.sumOf { (1f / (1f + it.dist3250)).toDouble() }.toFloat() / hitList3250.size.toFloat()
        }
        val minCoverage3250 = if (sector3250 == "TOP") 0.10f else 0.16f
        val ok3250 = coverage3250 >= minCoverage3250 && agreement3250 >= 0.28f && falseReentries3250 <= max(1, bridgeable3250)
        Log.d(
            TAG,
            "EXPECTED_OBSERVED_FIT3250[$eyeLabel3250] sector=${sector3250.lowercase()} hits=${hitList3250.size} " +
                "bridgeableGaps=$bridgeable3250 falseReentries=$falseReentries3250 " +
                "coverage=${fmt3_3250(coverage3250)} agreement=${fmt3_3250(agreement3250)} ok=$ok3250"
        )
        return ExpectedObservedSector3250(sector3250, hitList3250.size, bridgeable3250, falseReentries3250, coverage3250, agreement3250, ok3250)
    }

    private fun buildObservedPoints3250(polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>, maxPoints3250: Int): List<ObservedPoint3250> {
        val total3250 = polys3250.sumOf { it.pointsLocal.size }.coerceAtLeast(1)
        val step3250 = kotlin.math.ceil(total3250 / maxPoints3250.coerceAtLeast(1).toFloat()).toInt().coerceAtLeast(1)
        val out3250 = ArrayList<ObservedPoint3250>(min(total3250, maxPoints3250))
        polys3250.forEachIndexed { polyIdx3250, poly3250 ->
            var i3250 = 0
            while (i3250 < poly3250.pointsLocal.size) {
                out3250 += ObservedPoint3250(poly3250.pointsLocal[i3250], polyIdx3250, i3250)
                i3250 += step3250
            }
        }
        return out3250
    }

    private fun nearestObservedPoint3250(p3250: PointF, observed3250: List<ObservedPoint3250>): Pair<ObservedPoint3250, Float>? {
        var best3250: ObservedPoint3250? = null
        var bestDist3250 = Float.POSITIVE_INFINITY
        for (obs3250 in observed3250) {
            val d3250 = dist3250(p3250, obs3250.p3250)
            if (d3250 < bestDist3250) {
                bestDist3250 = d3250
                best3250 = obs3250
            }
        }
        return best3250?.let { it to bestDist3250 }
    }

    private fun sectorErr3250(sectors3250: List<ExpectedObservedSector3250>, sector3250: String): String {
        val s3250 = sectors3250.firstOrNull { it.sector3250 == sector3250 } ?: return "1.000"
        return fmt3_3250((1f - (s3250.coverage3250 * s3250.agreement3250).coerceIn(0f, 1f)).coerceIn(0f, 1f))
    }

    private fun poseFromCandidateArc3250(
        input3250: Input3250,
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        center3250: PointF
    ): PoseHypothesis3250? {
        val candPts3250 = downsampleByStride3250(poly3250.pointsLocal, 160)
        if (candPts3250.size < 4) return null
        val filBox3250 = bbox3250(input3250.filLocal3250)
        val zone3250 = candidateZone3250(candPts3250, filBox3250, input3250.isLeftEyeInPhoto3250)
        if (zone3250 == "TOP") {
            // Top can validate a full-FIL pose, but should not be a strong anchor.
            return null
        }
        val filZonePts3250 = input3250.filLocal3250.filter { sector3250(it, filBox3250, input3250.isLeftEyeInPhoto3250) == zone3250 }
            .ifEmpty { input3250.filLocal3250 }
        if (filZonePts3250.size < 4) return null
        val filCentroid3250 = centroid3250(filZonePts3250)
        val candCentroid3250 = centroid3250(candPts3250)
        val filAngle3250 = principalAngle3250(filZonePts3250)
        val candAngle3250 = principalAngle3250(candPts3250)
        val rotDeg3250 = normalizeDeg3250(candAngle3250 - filAngle3250).coerceIn(-SEED_LOCK_MAX_ROT_DEG_3250, SEED_LOCK_MAX_ROT_DEG_3250)
        val filLen3250 = arcLength3250(filZonePts3250).coerceAtLeast(1f)
        val candLen3250 = arcLength3250(candPts3250).coerceAtLeast(1f)
        val scale3250 = (candLen3250 / filLen3250).coerceIn(TRANSFORM_SCALE_MIN_3250, TRANSFORM_SCALE_MAX_3250)
        val movedFilCentroid3250 = rotateShift3250(filCentroid3250, center3250, rotDeg3250, 0f, 0f, scale3250)
        val innerAudit3250 = innerCandidateAudit3250(input3250, candPts3250, filZonePts3250)
        return PoseHypothesis3250(
            zone3250 = zone3250.lowercase(),
            dx3250 = candCentroid3250.x - movedFilCentroid3250.x,
            dy3250 = candCentroid3250.y - movedFilCentroid3250.y,
            rotDeg3250 = rotDeg3250,
            scale3250 = scale3250,
            innerFrac3250 = innerAudit3250.first,
            outerPenalty3250 = innerAudit3250.second
        )
    }

    private fun innerCandidateAudit3250(
        input3250: Input3250,
        candPts3250: List<PointF>,
        filZonePts3250: List<PointF>
    ): Pair<Float, Float> {
        val pupil3250 = input3250.pupilLocal3250 ?: bboxCenter3250(input3250.filLocal3250)
        val filDistances3250 = filZonePts3250.map { dist3250(it, pupil3250) }
        val filMedian3250 = percentile3250(filDistances3250, 0.5f)
        val filBox3250 = bbox3250(input3250.filLocal3250)
        val shortSide3250 = min(filBox3250[2] - filBox3250[0], filBox3250[3] - filBox3250[1]).coerceAtLeast(1f)
        val tol3250 = shortSide3250 * CAND_SLOT_FILOVER_INNER_TOL_FACTOR_3250
        var inner3250 = 0
        val residuals3250 = ArrayList<Float>(candPts3250.size)
        var outer3250 = 0
        for (p3250 in candPts3250) {
            val d3250 = dist3250(p3250, pupil3250)
            val residual3250 = d3250 - filMedian3250
            residuals3250 += residual3250
            if (residual3250 <= tol3250) inner3250++ else outer3250++
        }
        val n3250 = candPts3250.size.coerceAtLeast(1).toFloat()
        val medianResidual3250 = percentile3250(residuals3250, 0.5f)
        val outerFrac3250 = outer3250 / n3250
        val signedOuterPenalty3250 = (medianResidual3250 / (tol3250 * 2f).coerceAtLeast(1f)).coerceIn(0f, 1f)
        return Pair(inner3250 / n3250, max(outerFrac3250, signedOuterPenalty3250))
    }

    private fun candidateZone3250(candPts3250: List<PointF>, filBox3250: FloatArray, isLeftEyeInPhoto3250: Boolean): String {
        val centroid3250 = centroid3250(candPts3250)
        return sector3250(centroid3250, filBox3250, isLeftEyeInPhoto3250)
    }

    private fun centroid3250(points3250: List<PointF>): PointF {
        return PointF(
            points3250.sumOf { it.x.toDouble() }.toFloat() / points3250.size.toFloat(),
            points3250.sumOf { it.y.toDouble() }.toFloat() / points3250.size.toFloat()
        )
    }

    private fun principalAngle3250(points3250: List<PointF>): Float {
        if (points3250.size < 2) return 0f
        val sorted3250 = points3250.sortedBy { it.x }
        val n3250 = sorted3250.size
        val a3250 = sorted3250[(n3250 * 0.15f).toInt().coerceIn(0, n3250 - 1)]
        val b3250 = sorted3250[(n3250 * 0.85f).toInt().coerceIn(0, n3250 - 1)]
        return Math.toDegrees(atan2((b3250.y - a3250.y).toDouble(), (b3250.x - a3250.x).toDouble())).toFloat()
    }

    private fun arcLength3250(points3250: List<PointF>): Float {
        if (points3250.size < 2) return 0f
        var sum3250 = 0f
        for (i3250 in 1 until points3250.size) sum3250 += dist3250(points3250[i3250 - 1], points3250[i3250])
        return sum3250
    }

    private fun normalizeDeg3250(deg3250: Float): Float {
        var out3250 = deg3250
        while (out3250 > 180f) out3250 -= 360f
        while (out3250 < -180f) out3250 += 360f
        return out3250
    }

    private fun fmt1_3250(v3250: Float): String = String.format(Locale.US, "%.1f", v3250)

    private fun fmt3_3250(v3250: Float): String = String.format(Locale.US, "%.3f", v3250)

    private fun downsample3250(points3250: List<PointF>, maxCount3250: Int): List<PointF> = downsampleByStride3250(points3250, maxCount3250)
    private fun downsampleByStride3250(points3250: List<PointF>, maxCount3250: Int): List<PointF> {
        if (maxCount3250 <= 0 || points3250.size <= maxCount3250) return points3250
        val step3250 = kotlin.math.ceil(points3250.size / maxCount3250.toFloat()).toInt().coerceAtLeast(1)
        val out3250 = ArrayList<PointF>((points3250.size / step3250) + 1)
        var i3250 = 0
        while (i3250 < points3250.size) { out3250 += points3250[i3250]; i3250 += step3250 }
        return out3250
    }

    private fun emptyResult3250(reason3250: String, timing3250: Timing3250 = Timing3250()) = Result3250(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 999f, 999f, 360f, false, false, reason3250, emptyList(), emptyList(), timing3250)
    private fun rectFromBbox3250(b3250: FloatArray): RectF = RectF(b3250[0], b3250[1], b3250[2], b3250[3])
    private fun evalSector3250(samples3250: List<Sample3250>, hitDist3250: Float, weight3250: Float, weak3250: Boolean = false): SectorEval3250 {
        if (samples3250.isEmpty()) return SectorEval3250(0f, SectorObsState3250.NO_OBSERVABLE, 0f)
        val observableDist3250 = hitDist3250 * 2.75f
        val observed3250 = samples3250.count { it.dist3250 <= observableDist3250 }
        if (observed3250 == 0) return SectorEval3250(0f, SectorObsState3250.NO_OBSERVABLE, 0f)
        val coverage3250 = samples3250.sumOf { it.supportWeight3250.toDouble() }.toFloat() / samples3250.size.toFloat()
        val fitThreshold3250 = if (weak3250) 0.16f else 0.22f
        val state3250 = if (coverage3250 >= fitThreshold3250) SectorObsState3250.OBSERVABLE_FIT else SectorObsState3250.OBSERVABLE_MISS
        val contribution3250 = if (state3250 == SectorObsState3250.OBSERVABLE_FIT) {
            coverage3250 * weight3250
        } else {
            -weight3250 * if (weak3250) 0.15f else 0.35f
        }
        return SectorEval3250(coverage3250, state3250, contribution3250)
    }

    private fun logPolyArcSectorAudit3250(input3250: Input3250, c3250: Candidate3250) {
        listOf("TOP", "BOTTOM", "NASAL", "TEMPORAL").forEach { sector3250 ->
            val samples3250 = c3250.samples3250.filter { it.sector3250 == sector3250 }
            val observed3250 = samples3250.count { it.dist3250 <= input3250.hitDistPx3250 * 2.75f }
            val coverage3250 = if (samples3250.isEmpty()) 0f else samples3250.count { it.supported3250 }.toFloat() / samples3250.size.toFloat()
            val median3250 = percentile3250(samples3250.map { it.dist3250 }, 0.50f)
            val p903250 = percentile3250(samples3250.map { it.dist3250 }, 0.90f)
            val maxGap3250 = sectorMaxGapDeg3250(c3250.fitted3250, samples3250)
            val state3250 = when {
                samples3250.isEmpty() || observed3250 == 0 -> SectorObsState3250.NO_OBSERVABLE
                coverage3250 >= if (sector3250 == "TOP") 0.16f else 0.22f -> SectorObsState3250.OBSERVABLE_FIT
                else -> SectorObsState3250.OBSERVABLE_MISS
            }
            Log.d(
                TAG,
                "POLY_ARC_SECTOR_AUDIT3250[${input3250.eyeLabel3250}] sector=$sector3250 state=$state3250 " +
                    "samples=${samples3250.size} observed=$observed3250 coverage=${fmt3_3250(coverage3250)} " +
                    "medianDist=${fmt1_3250(median3250)} p90Dist=${fmt1_3250(p903250)} maxGap=${fmt1_3250(maxGap3250)}"
            )
        }
    }

    private fun maskFraction3250(points3250: List<PointF>, maskU83250: ByteArray?, w3250: Int, h3250: Int): Float {
        if (maskU83250 == null || maskU83250.size < w3250 * h3250 || points3250.isEmpty()) return 0f
        var total3250 = 0
        var hit3250 = 0
        val step3250 = max(1, points3250.size / 120)
        var i3250 = 0
        while (i3250 < points3250.size) {
            val p3250 = points3250[i3250]
            val x3250 = p3250.x.toInt()
            val y3250 = p3250.y.toInt()
            if (x3250 in 0 until w3250 && y3250 in 0 until h3250) {
                total3250++
                if ((maskU83250[y3250 * w3250 + x3250].toInt() and 0xFF) != 0) hit3250++
            }
            i3250 += step3250
        }
        return if (total3250 == 0) 0f else hit3250.toFloat() / total3250.toFloat()
    }

    private fun supportWeightFromSeed3250(p3250: PointF, seedPts3250: List<PointF>, sigmaX3250: Float, sigmaY3250: Float): Float {
        if (seedPts3250.isEmpty()) return 0f
        var best3250 = Float.POSITIVE_INFINITY
        val step3250 = max(1, seedPts3250.size / 180)
        var i3250 = 0
        while (i3250 < seedPts3250.size) {
            val s3250 = seedPts3250[i3250]
            val dx3250 = (p3250.x - s3250.x) / sigmaX3250
            val dy3250 = (p3250.y - s3250.y) / sigmaY3250
            val d23250 = dx3250 * dx3250 + dy3250 * dy3250
            if (d23250 < best3250) best3250 = d23250
            i3250 += step3250
        }
        return (1f / (1f + best3250)).coerceIn(0f, 1f)
    }

    private fun supportMaskWeight3250(p3250: PointF, input3250: Input3250, anatomyWeight3250: Float, skinWeight3250: Float): Float {
        val x3250 = p3250.x.toInt()
        val y3250 = p3250.y.toInt()
        if (x3250 !in 0 until input3250.roiW3250 || y3250 !in 0 until input3250.roiH3250) return 0f
        val idx3250 = y3250 * input3250.roiW3250 + x3250
        input3250.supportWeightRoiU83250?.let { w3250 ->
            if (w3250.size > idx3250) return ((w3250[idx3250].toInt() and 0xFF) / 255f).coerceIn(0f, 1f)
        }
        var out3250 = 1f
        input3250.skinMaskRoiU83250?.let { mask3250 ->
            if (mask3250.size > idx3250 && (mask3250[idx3250].toInt() and 0xFF) != 0) out3250 *= skinWeight3250
        }
        input3250.anatomyMaskRoiU83250?.let { mask3250 ->
            if (mask3250.size > idx3250 && (mask3250[idx3250].toInt() and 0xFF) != 0) out3250 *= anatomyWeight3250
        }
        return out3250.coerceIn(0f, 1f)
    }

    private fun floatRange3250(min3250: Float, max3250: Float, step3250: Float): List<Float> {
        val out3250 = ArrayList<Float>()
        val safeStep3250 = step3250.coerceAtLeast(0.001f)
        var v3250 = min3250
        while (v3250 <= max3250 + 0.0001f) {
            out3250 += v3250
            v3250 += safeStep3250
        }
        if (out3250.none { abs(it) < 0.0001f } && min3250 <= 0f && max3250 >= 0f) out3250 += 0f
        return out3250.distinct().sorted()
    }
    private fun nsToMs3250(ns3250: Long): Long = (ns3250 / 1_000_000L).coerceAtLeast(0L)
    private fun elapsedMs3250(startNs3250: Long): Long = nsToMs3250(System.nanoTime() - startNs3250)
    private fun rotateShift3250(p: PointF, c: PointF, thetaDeg: Float, dx: Float, dy: Float, scale: Float): PointF { val th = Math.toRadians(thetaDeg.toDouble()); val ct = cos(th).toFloat(); val st = sin(th).toFloat(); val x = (p.x - c.x) * scale; val y = (p.y - c.y) * scale; return PointF(c.x + (x * ct - y * st) + dx, c.y + (x * st + y * ct) + dy) }
    private fun bboxCenter3250(pts: List<PointF>): PointF { val b = bbox3250(pts); return PointF((b[0] + b[2]) * 0.5f, (b[1] + b[3]) * 0.5f) }
    private fun bbox3250(pts: List<PointF>): FloatArray { var l = Float.POSITIVE_INFINITY; var t = Float.POSITIVE_INFINITY; var r = Float.NEGATIVE_INFINITY; var b = Float.NEGATIVE_INFINITY; pts.forEach { if (it.x < l) l = it.x; if (it.y < t) t = it.y; if (it.x > r) r = it.x; if (it.y > b) b = it.y }; return floatArrayOf(l,t,r,b) }
    private fun dist3250(a: PointF, b: PointF): Float { val dx = a.x - b.x; val dy = a.y - b.y; return sqrt(dx * dx + dy * dy) }
    private fun polyArcLen3250(pts3250: List<PointF>): Float {
        var out3250 = 0f
        for (i3250 in 1 until pts3250.size) out3250 += dist3250(pts3250[i3250 - 1], pts3250[i3250])
        return out3250
    }
    private fun polySpanX3250(pts3250: List<PointF>): Float {
        if (pts3250.isEmpty()) return 0f
        return (pts3250.maxOf { it.x } - pts3250.minOf { it.x }).coerceAtLeast(0f)
    }
    private fun polySpanY3250(pts3250: List<PointF>): Float {
        if (pts3250.isEmpty()) return 0f
        return (pts3250.maxOf { it.y } - pts3250.minOf { it.y }).coerceAtLeast(0f)
    }
    private fun fracSupported3250(samples3250: List<Sample3250>): Float = if (samples3250.isEmpty()) 0f else samples3250.count { it.supported3250 }.toFloat() / samples3250.size.toFloat()
    private fun percentile3250(values3250: List<Float>, p3250: Float): Float { if (values3250.isEmpty()) return 999f; val s = values3250.sorted(); val idx = ((s.size - 1) * p3250).toInt().coerceIn(0, s.size - 1); return s[idx] }
    private fun sector3250(p: PointF, b: FloatArray, isLeftEyeInPhoto3250: Boolean): String { val top = b[1]; val h = (b[3] - b[1]).coerceAtLeast(1f); if (p.y <= top + 0.35f * h) return "TOP"; if (p.y >= top + 0.65f * h) return "BOTTOM"; val midX = (b[0] + b[2]) * 0.5f; val right = p.x >= midX; return if (isLeftEyeInPhoto3250) if (right) "NASAL" else "TEMPORAL" else if (right) "TEMPORAL" else "NASAL" }
    private fun sectorDetailed3250(p: PointF, b: FloatArray, isLeftEyeInPhoto3250: Boolean): String {
        val w3250 = (b[2] - b[0]).coerceAtLeast(1f)
        val h3250 = (b[3] - b[1]).coerceAtLeast(1f)
        val nearLeft3250 = p.x <= b[0] + w3250 * 0.18f
        val nearRight3250 = p.x >= b[2] - w3250 * 0.18f
        val nearTopOrBottom3250 = p.y <= b[1] + h3250 * 0.22f || p.y >= b[3] - h3250 * 0.22f
        if ((nearLeft3250 || nearRight3250) && nearTopOrBottom3250) return "CORNERS"
        return sector3250(p, b, isLeftEyeInPhoto3250)
    }
    private fun maxGapDeg3250(fitted3250: List<PointF>, samples3250: List<Sample3250>): Float {
        if (fitted3250.size < 3) return 360f
        val c = bboxCenter3250(fitted3250)
        val unsupportedAngles = samples3250.filter { !it.supported3250 }.map { Math.toDegrees(atan2((it.pFit3250.y - c.y).toDouble(), (it.pFit3250.x - c.x).toDouble())).toFloat() }.sorted()
        if (unsupportedAngles.isEmpty()) return 0f
        var maxGap = 0f
        for (i in unsupportedAngles.indices) {
            val a = unsupportedAngles[i]
            val b = if (i == unsupportedAngles.lastIndex) unsupportedAngles[0] + 360f else unsupportedAngles[i + 1]
            maxGap = maxOf(maxGap, b - a)
        }
        return maxGap
    }
    private fun sectorMaxGapDeg3250(fitted3250: List<PointF>, samples3250: List<Sample3250>): Float {
        if (samples3250.isEmpty()) return 360f
        val c = bboxCenter3250(fitted3250)
        val unsupportedAngles3250 = samples3250.filter { !it.supported3250 }.map {
            Math.toDegrees(atan2((it.pFit3250.y - c.y).toDouble(), (it.pFit3250.x - c.x).toDouble())).toFloat()
        }.sorted()
        if (unsupportedAngles3250.isEmpty()) return 0f
        if (unsupportedAngles3250.size == 1) return 0f
        var maxGap3250 = 0f
        for (i3250 in 0 until unsupportedAngles3250.lastIndex) {
            maxGap3250 = max(maxGap3250, unsupportedAngles3250[i3250 + 1] - unsupportedAngles3250[i3250])
        }
        return maxGap3250
    }
}

