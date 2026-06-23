package com.dg.precaldnp.facepipeline.seed

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.facepipeline.detection.EyeRimEvidence3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import org.opencv.core.Rect
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object IrisRadialHole3250 {
    private const val TAG = "IrisRadialHole3250"

    private data class RadialPolylineSegment3250(
        val a3250: PointF,
        val b3250: PointF,
        val polyIndex3250: Int,
        val segIndex3250: Int
    )

    private data class RayPolyHit3250(
        val p3250: PointF,
        val r3250: Float,
        val seg3250: RadialPolylineSegment3250
    )

    private data class RayScanResult3250(
        val hits3250: List<RayPolyHit3250>
    )

    data class Ray3250(
        val angleDeg: Float,
        val sector: String,
        val firstHit: PointF?,
        val secondHit: PointF?,
        val expectedFilPoint: PointF?,
        val firstHitDistPx: Float,
        val secondHitDistPx: Float,
        val gapPx: Float,
        val distToFilSeedPx: Float,
        val deltaToExpectedPx: Float,
        val hitTangentDeg3250: Float,
        val filTangentDeg3250: Float,
        val tangentDeltaDeg3250: Float,
        val tangentOk3250: Boolean,
        val acceptedInner: Boolean,
        val rejectReason: String,

        // Auditoría: todos los cruces encontrados en este rayo.
        val allHits3250: List<PointF> = emptyList(),
        val allHitCount3250: Int = 0,
        val chosenHitIndex3250: Int = -1
    )

    data class SectorSupports3250(
        val nasalSupport: Int,
        val temporalSupport: Int,
        val bottomSupport: Int,
        val topSupport: Int
    )

    data class PlacedFilSuggestion3250(
        val ptsLocal3250: List<PointF>,
        val dx3250: Float,
        val dy3250: Float,
        val rotDeg3250: Float,
        val scale3250: Float,
        val coverageLike3250: Float,
        val medianResidual3250: Float,
        val p90Residual3250: Float,
        val nasalResidual3250: Float,
        val temporalResidual3250: Float,
        val bottomResidual3250: Float,
        val topResidual3250: Float,
        val targetCoverPx3250: Float,
        val medianCoverPx3250: Float,
        val underCoverPts3250: Int,
        val overCoverPts3250: Int,
        val coverValid3250: Boolean,
        val fitValid3250: Boolean,
        val metricValid3250: Boolean,
        val official3250: Boolean,
        val reason3250: String
    )

    private data class HitEval3250(
        val hit3250: RayPolyHit3250,
        val hitIndex3250: Int,
        val tangent3250: TangentAudit3250,
        val maskReject3250: Boolean,
        val tooClose3250: Boolean,
        val baseScore3250: Float
    ) {
        val r3250: Float
            get() = hit3250.r3250
    }

    private data class RayWork3250(
        val rayIndex3250: Int,
        val angleDeg3250: Float,
        val expected3250: ExpectedHit3250?,
        val sector3250: String,
        val scan3250: RayScanResult3250,
        val evals3250: List<HitEval3250>
    )

    private data class TrackNode3250(
        val rayIndex3250: Int,
        val eval3250: HitEval3250
    )

    private data class HitTrack3250(
        val nodes3250: List<TrackNode3250>,
        val score3250: Float,
        val coverage3250: Float
    )

    data class IrisRadialHoleResult3250(
        val rays: List<Ray3250>,
        val acceptedInnerPts: List<PointF>,
        val possibleOuterPts: List<PointF>,
        val rejectedPts: List<PointF>,
        val sectorSupports: SectorSupports3250,
        val medianDistToFilSeedPx: Float,
        val p90DistToFilSeedPx: Float,
        val passStructural: Boolean,
        val reason: String,
        val inferredInnerFragments: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val placedFilSuggestion: PlacedFilSuggestion3250?,
        val radialFilGuessPts3250: List<PointF> = emptyList(),
        val metricStatus: String,
        val dumpName: String?
    )

    data class Input3250(
        val ctx3250: Context?,
        val side3250: String,
        val roiW3250: Int,
        val roiH3250: Int,
        val grayRoiU83250: ByteArray,
        val edgeU83250: ByteArray,
        val radialSourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        val rimEvidence3250: EyeRimEvidence3250? = null,
        val radialSourceMaskU83250: ByteArray? = null,
        val edgeFallbackAllowed3250: Boolean = false,
        val hardEyeMaskU83250: ByteArray?,
        val softEyeMaskU83250: ByteArray?,
        val pupilLocal3250: PointF?,
        val filSeedPtsLocal3250: List<PointF>,
        val pxPerMmSeed3250: Float,
        val hboxMm3250: Float,
        val vboxMm3250: Float,
        val debugDump3250: Boolean,
        val dumpName3250: String
    )

    private data class ExpectedHit3250(
        val p3250: PointF,
        val r3250: Float
    )

    private data class PosePair3250(
        val expected3250: PointF,
        val observed3250: PointF,
        val outwardX3250: Float,
        val outwardY3250: Float,
        val sector3250: String
    )

    private data class PoseFit3250(
        val dx3250: Float,
        val dy3250: Float,
        val rotDeg3250: Float,
        val medianResidual3250: Float,
        val p90Residual3250: Float,
        val nasalResidual3250: Float,
        val temporalResidual3250: Float,
        val bottomResidual3250: Float,
        val topResidual3250: Float,
        val targetCoverPx3250: Float,
        val medianCoverPx3250: Float,
        val underCoverPts3250: Int,
        val overCoverPts3250: Int,
        val coverValid3250: Boolean,
        val reason3250: String
    )

    fun run3250(input3250: Input3250): IrisRadialHoleResult3250 {
        val invalid3250 = invalidReason3250(input3250)
        if (invalid3250 != null) {
            val result3250 = emptyResult3250(invalid3250)
            logSummary3250(input3250.side3250, result3250)
            return result3250
        }

        val radialSourcePolys3250 =
            input3250.rimEvidence3250?.rawPolys3250
                ?: input3250.radialSourcePolys3250

        val radialSegments3250 =
            buildRadialPolylineSegments3250(
                polys3250 = radialSourcePolys3250
            )

        Log.d(
            TAG,
            "IRIS_RADIAL_POLY_SOURCE3250[${input3250.side3250}] " +
                    "source=${if (input3250.rimEvidence3250 != null) "official_raw_rim_evidence" else "legacy_radial_source"} " +
                    "rawPolys=${radialSourcePolys3250.size} " +
                    "rawPts=${radialSourcePolys3250.sumOf { it.pointsLocal.size }} " +
                    "segments=${radialSegments3250.size} " +
                    "classifierInner=${input3250.rimEvidence3250?.innerAllPolys3250?.size ?: 0} " +
                    "classifierOuter=${input3250.rimEvidence3250?.outerAllPolys3250?.size ?: 0} " +
                    "classifierUnclassified=${input3250.rimEvidence3250?.unclassifiedPolys3250?.size ?: 0} " +
                    "validHoleClassification=${input3250.rimEvidence3250?.validHoleClassification3250 ?: false} " +
                    "edgeFallbackAllowed=${input3250.edgeFallbackAllowed3250}"
        )

        val pupil3250 = input3250.pupilLocal3250!!
        val filBox3250 = bboxOf3250(input3250.filSeedPtsLocal3250)!!
        val filCenter3250 = PointF(filBox3250.centerX(), filBox3250.centerY())
        val pxmm3250 = resolvePxMm3250(input3250, filBox3250)

        val rayCount3250 = 180
        val minStartR3250 = max(5f, pxmm3250 * 1.0f)
        val minOuterGap3250 = max(4f, pxmm3250 * 0.55f)
        val rMax3250 = maxDistanceToRoiEdge3250(pupil3250, input3250.roiW3250, input3250.roiH3250)

        val rays3250 = ArrayList<Ray3250>(rayCount3250)
        val accepted3250 = ArrayList<PointF>()
        val outer3250 = ArrayList<PointF>()
        val rejected3250 = ArrayList<PointF>()
        val posePairs3250 = ArrayList<PosePair3250>()

        val rayWorks3250 = ArrayList<RayWork3250>(rayCount3250)

        for (i3250 in 0 until rayCount3250) {
            val angleRad3250 = (-PI + (2.0 * PI * i3250 / rayCount3250)).toFloat()
            val dx3250 = cos(angleRad3250)
            val dy3250 = sin(angleRad3250)

            val expected3250 =
                intersectRayWithFil3250(
                    origin3250 = pupil3250,
                    dirX3250 = dx3250,
                    dirY3250 = dy3250,
                    filPts3250 = input3250.filSeedPtsLocal3250
                )

            val scan3250 =
                scanRay3250(
                    input3250 = input3250,
                    pupil3250 = pupil3250,
                    dirX3250 = dx3250,
                    dirY3250 = dy3250,
                    minStartR3250 = minStartR3250,
                    rMax3250 = rMax3250,
                    radialSegments3250 = radialSegments3250
                )

            val sectorPoint3250 =
                expected3250?.p3250
                    ?: scan3250.hits3250.firstOrNull()?.p3250
                    ?: pointOnRay3250(
                        origin3250 = pupil3250,
                        dx3250 = dx3250,
                        dy3250 = dy3250,
                        r3250 = minStartR3250
                    )

            val sector3250 =
                sectorForPoint3250(
                    p3250 = sectorPoint3250,
                    filBox3250 = filBox3250,
                    side3250 = input3250.side3250
                )

            val evals3250 =
                scan3250.hits3250.mapIndexed { hitIndex3250, hit3250 ->
                    val maskReject3250 =
                        maskOn3250(
                            input3250.hardEyeMaskU83250,
                            input3250.roiW3250,
                            input3250.roiH3250,
                            hit3250.p3250
                        )

                    val tooClose3250 =
                        hit3250.r3250 < max(5f, filBox3250.width() * 0.08f)

                    val tangent3250 =
                        tangentAudit3250(
                            hit3250 = hit3250,
                            expected3250 = expected3250,
                            filPts3250 = input3250.filSeedPtsLocal3250,
                            sector3250 = sector3250
                        )

                    var baseScore3250 = 0f

                    if (maskReject3250) baseScore3250 += 100f
                    if (tooClose3250) baseScore3250 += 50f

                    baseScore3250 +=
                        if (tangent3250.deltaDeg3250.isFinite()) {
                            tangent3250.deltaDeg3250 * 0.40f
                        } else {
                            35f
                        }

                    if (!tangent3250.ok3250) {
                        baseScore3250 += 35f
                    }

                    // Desempate suave: si dos cruces son parecidos,
                    // preferir el más interno. No es autoridad absoluta.
                    baseScore3250 += hitIndex3250 * 1.0f

                    HitEval3250(
                        hit3250 = hit3250,
                        hitIndex3250 = hitIndex3250,
                        tangent3250 = tangent3250,
                        maskReject3250 = maskReject3250,
                        tooClose3250 = tooClose3250,
                        baseScore3250 = baseScore3250
                    )
                }

            rayWorks3250 += RayWork3250(
                rayIndex3250 = i3250,
                angleDeg3250 = Math.toDegrees(angleRad3250.toDouble()).toFloat(),
                expected3250 = expected3250,
                sector3250 = sector3250,
                scan3250 = scan3250,
                evals3250 = evals3250
            )
        }

        fun transitionCost3250(
            prev3250: HitEval3250,
            curr3250: HitEval3250
        ): Float {
            val radialJump3250 =
                abs(curr3250.r3250 - prev3250.r3250)

            val maxJumpPx3250 =
                max(18f, pxmm3250 * 4.0f)

            if (radialJump3250 > maxJumpPx3250) {
                return Float.POSITIVE_INFINITY
            }

            val tangentJump3250 =
                angleDeltaDeg3250(
                    a3250 = prev3250.tangent3250.hitDeg3250,
                    b3250 = curr3250.tangent3250.hitDeg3250
                ).let { if (it.isFinite()) it else 45f }

            // Corte conceptual: si cambia mucho la tangente observada,
            // este punto ya no pertenece al mismo arco.
            if (tangentJump3250 > 42f) {
                return Float.POSITIVE_INFINITY
            }

            val indexJump3250 =
                abs(curr3250.hitIndex3250 - prev3250.hitIndex3250).toFloat()

            return radialJump3250 * 0.25f +
                    tangentJump3250 * 0.18f +
                    indexJump3250 * 1.20f
        }

        val dp3250 =
            Array(rayWorks3250.size) { i3250 ->
                FloatArray(rayWorks3250[i3250].evals3250.size) {
                    Float.POSITIVE_INFINITY
                }
            }

        val len3250 =
            Array(rayWorks3250.size) { i3250 ->
                IntArray(rayWorks3250[i3250].evals3250.size)
            }

        val prevRay3250 =
            Array(rayWorks3250.size) { i3250 ->
                IntArray(rayWorks3250[i3250].evals3250.size) { -1 }
            }

        val prevHit3250 =
            Array(rayWorks3250.size) { i3250 ->
                IntArray(rayWorks3250[i3250].evals3250.size) { -1 }
            }

        for (i3250 in rayWorks3250.indices) {
            val evals3250 = rayWorks3250[i3250].evals3250

            for (j3250 in evals3250.indices) {
                val curr3250 = evals3250[j3250]

                dp3250[i3250][j3250] = curr3250.baseScore3250
                len3250[i3250][j3250] = 1

                val from3250 = max(0, i3250 - 3)

                for (pi3250 in from3250 until i3250) {
                    val prevEvals3250 = rayWorks3250[pi3250].evals3250
                    val missedRays3250 = i3250 - pi3250 - 1

                    for (pj3250 in prevEvals3250.indices) {
                        val prevCost3250 = dp3250[pi3250][pj3250]
                        if (!prevCost3250.isFinite()) continue

                        val stepCost3250 =
                            transitionCost3250(
                                prev3250 = prevEvals3250[pj3250],
                                curr3250 = curr3250
                            )

                        if (!stepCost3250.isFinite()) continue

                        val candidateCost3250 =
                            prevCost3250 +
                                    curr3250.baseScore3250 +
                                    stepCost3250 +
                                    missedRays3250 * 5f

                        if (candidateCost3250 < dp3250[i3250][j3250]) {
                            dp3250[i3250][j3250] = candidateCost3250
                            len3250[i3250][j3250] = len3250[pi3250][pj3250] + 1
                            prevRay3250[i3250][j3250] = pi3250
                            prevHit3250[i3250][j3250] = pj3250
                        }
                    }
                }
            }
        }

        var bestI3250 = -1
        var bestJ3250 = -1
        var bestRank3250 = Float.POSITIVE_INFINITY

        for (i3250 in rayWorks3250.indices) {
            for (j3250 in rayWorks3250[i3250].evals3250.indices) {
                val l3250 = len3250[i3250][j3250]
                if (l3250 < 10) continue

                val cost3250 = dp3250[i3250][j3250]
                if (!cost3250.isFinite()) continue

                val coverage3250 =
                    l3250.toFloat() / max(1, rayWorks3250.size).toFloat()

                val rank3250 =
                    (cost3250 / l3250.toFloat()) -
                            coverage3250 * 20f

                if (rank3250 < bestRank3250) {
                    bestRank3250 = rank3250
                    bestI3250 = i3250
                    bestJ3250 = j3250
                }
            }
        }

        val bestTrack3250 =
            if (bestI3250 >= 0) {
                val nodesReversed3250 = ArrayList<TrackNode3250>()

                var ci3250 = bestI3250
                var cj3250 = bestJ3250

                while (ci3250 >= 0 && cj3250 >= 0) {
                    nodesReversed3250 += TrackNode3250(
                        rayIndex3250 = ci3250,
                        eval3250 = rayWorks3250[ci3250].evals3250[cj3250]
                    )

                    val ni3250 = prevRay3250[ci3250][cj3250]
                    val nj3250 = prevHit3250[ci3250][cj3250]

                    ci3250 = ni3250
                    cj3250 = nj3250
                }

                val nodes3250 = nodesReversed3250.asReversed()

                HitTrack3250(
                    nodes3250 = nodes3250,
                    score3250 = bestRank3250,
                    coverage3250 = nodes3250.size.toFloat() /
                            max(1, rayWorks3250.size).toFloat()
                )
            } else {
                null
            }

        val chosenByRay3250 =
            bestTrack3250
                ?.nodes3250
                ?.associate { it.rayIndex3250 to it.eval3250 }
                ?: emptyMap()

        Log.d(
            TAG,
            "IRIS_RADIAL_TRACK3250[${input3250.side3250}] " +
                    "rays=${rayWorks3250.size} " +
                    "raysWithHits=${rayWorks3250.count { it.scan3250.hits3250.isNotEmpty() }} " +
                    "totalHits=${rayWorks3250.sumOf { it.scan3250.hits3250.size }} " +
                    "trackPts=${bestTrack3250?.nodes3250?.size ?: 0} " +
                    "trackCoverage=${fmt33250(bestTrack3250?.coverage3250)} " +
                    "trackScore=${fmt13250(bestTrack3250?.score3250)}"
        )

        for (work3250 in rayWorks3250) {
            val chosen3250 = chosenByRay3250[work3250.rayIndex3250]
            val chosenHit3250 = chosen3250?.hit3250

            val outerAfterChosen3250 =
                if (chosenHit3250 != null) {
                    work3250.scan3250.hits3250.firstOrNull { h3250 ->
                        h3250.r3250 >= chosenHit3250.r3250 + minOuterGap3250
                    }
                } else {
                    null
                }

            val firstHitForDump3250 =
                chosenHit3250 ?: work3250.scan3250.hits3250.firstOrNull()

            val secondHitForDump3250 =
                if (chosenHit3250 != null) outerAfterChosen3250 else null

            val first3250 = firstHitForDump3250?.p3250
            val second3250 = secondHitForDump3250?.p3250

            val firstR3250 = firstHitForDump3250?.r3250 ?: Float.NaN
            val secondR3250 = secondHitForDump3250?.r3250 ?: Float.NaN

            val gap3250 =
                if (firstR3250.isFinite() && secondR3250.isFinite()) {
                    secondR3250 - firstR3250
                } else {
                    Float.NaN
                }

            val acceptedInner3250 =
                chosen3250 != null &&
                        !chosen3250.maskReject3250 &&
                        !chosen3250.tooClose3250 &&
                        chosen3250.tangent3250.ok3250

            if (acceptedInner3250 && first3250 != null) {
                accepted3250 += first3250

                val expectedPoint3250 = work3250.expected3250?.p3250
                if (expectedPoint3250 != null) {
                    val vx3250 = expectedPoint3250.x - filCenter3250.x
                    val vy3250 = expectedPoint3250.y - filCenter3250.y
                    val vn3250 = hypot(vx3250, vy3250)

                    val outwardX3250 =
                        if (vn3250 > 1e-3f) vx3250 / vn3250 else 0f

                    val outwardY3250 =
                        if (vn3250 > 1e-3f) vy3250 / vn3250 else 0f

                    posePairs3250 += PosePair3250(
                        expected3250 = expectedPoint3250,
                        observed3250 = first3250,
                        outwardX3250 = outwardX3250,
                        outwardY3250 = outwardY3250,
                        sector3250 = work3250.sector3250
                    )
                }

                outerAfterChosen3250?.p3250?.let { outer3250 += it }
            } else {
                first3250?.let { rejected3250 += it }
            }

            val tangent3250 =
                chosen3250?.tangent3250
                    ?: firstHitForDump3250?.let {
                        tangentAudit3250(
                            hit3250 = it,
                            expected3250 = work3250.expected3250,
                            filPts3250 = input3250.filSeedPtsLocal3250,
                            sector3250 = work3250.sector3250
                        )
                    }
                    ?: TangentAudit3250(
                        hitDeg3250 = Float.NaN,
                        filDeg3250 = Float.NaN,
                        deltaDeg3250 = Float.NaN,
                        ok3250 = false
                    )

            val reason3250 =
                when {
                    bestTrack3250 == null -> "no_radial_track"
                    chosen3250 == null -> "ray_not_in_track"
                    chosen3250.maskReject3250 -> "mask_reject"
                    chosen3250.tooClose3250 -> "too_close_to_pupil"
                    !chosen3250.tangent3250.ok3250 -> "tangent_weak_track"
                    else -> "ok_radial_track"
                }

            rays3250 += Ray3250(
                angleDeg = work3250.angleDeg3250,
                sector = work3250.sector3250,
                firstHit = first3250,
                secondHit = second3250,
                expectedFilPoint = work3250.expected3250?.p3250,
                firstHitDistPx = firstR3250,
                secondHitDistPx = secondR3250,
                gapPx = gap3250,

                // Antes del seed no usamos distancia al FIL como autoridad.
                distToFilSeedPx = Float.NaN,
                deltaToExpectedPx = Float.NaN,

                hitTangentDeg3250 = tangent3250.hitDeg3250,
                filTangentDeg3250 = tangent3250.filDeg3250,
                tangentDeltaDeg3250 = tangent3250.deltaDeg3250,
                tangentOk3250 = tangent3250.ok3250,
                acceptedInner = acceptedInner3250,
                rejectReason = reason3250,
                allHits3250 = work3250.scan3250.hits3250.map { it.p3250 },
                allHitCount3250 = work3250.scan3250.hits3250.size,
                chosenHitIndex3250 = chosen3250?.hitIndex3250 ?: -1
            )
        }

        val supports3250 = SectorSupports3250(
            nasalSupport = rays3250.count { it.acceptedInner && it.sector == "nasal" },
            temporalSupport = rays3250.count { it.acceptedInner && it.sector == "temporal" },
            bottomSupport = rays3250.count { it.acceptedInner && it.sector == "bottom" },
            topSupport = rays3250.count { it.acceptedInner && it.sector == "top" }
        )

        val acceptedNonTop3250 =
            supports3250.nasalSupport +
                    supports3250.temporalSupport +
                    supports3250.bottomSupport

        val hasLateralAndBottom3250 =
            supports3250.nasalSupport >= 3 &&
                    supports3250.temporalSupport >= 3 &&
                    supports3250.bottomSupport >= 3

        val topDominant3250 =
            supports3250.topSupport > acceptedNonTop3250 &&
                    supports3250.topSupport >= 8

        val trackCoverage3250 =
            bestTrack3250?.coverage3250 ?: 0f

        val pass3250 =
            accepted3250.size >= 12 &&
                    trackCoverage3250 >= 0.08f &&
                    hasLateralAndBottom3250 &&
                    !topDominant3250

        val reason3250 = when {
            bestTrack3250 == null -> "no_radial_track"
            accepted3250.size < 12 -> "insufficient_radial_inner_hits"
            trackCoverage3250 < 0.08f -> "insufficient_radial_track_coverage"
            !hasLateralAndBottom3250 -> "missing_nasal_temporal_bottom_support"
            topDominant3250 -> "top_dominant_not_physical"
            else -> "ok_radial_structural_support"
        }

        val fragments3250 =
            buildFragments3250(rays3250)

        val suggestion3250 =
            buildPlacedFilSuggestion3250(
                input3250 = input3250,
                pass3250 = pass3250,
                reason3250 = reason3250,
                posePairs3250 = posePairs3250,
                rayCount3250 = rays3250.size
            )

        val median3250 =
            suggestion3250?.medianResidual3250 ?: Float.NaN

        val p903250 =
            suggestion3250?.p90Residual3250 ?: Float.NaN

        val metricStatus3250 =
            when {
                bestTrack3250 == null -> "no radial track"
                accepted3250.isNotEmpty() -> "radial track audit drawable"
                else -> "debug-based radial"
            }

        var dumpUri3250: String? = null

        val result3250 =
            IrisRadialHoleResult3250(
                rays = rays3250,
                acceptedInnerPts = accepted3250,
                possibleOuterPts = outer3250,
                rejectedPts = rejected3250,
                sectorSupports = supports3250,
                medianDistToFilSeedPx = median3250,
                p90DistToFilSeedPx = p903250,
                passStructural = pass3250,
                reason = reason3250,
                inferredInnerFragments = fragments3250,
                placedFilSuggestion = suggestion3250,
                metricStatus = metricStatus3250,
                dumpName = input3250.dumpName3250,
                radialFilGuessPts3250 = emptyList()
            )

        if (input3250.debugDump3250 && input3250.ctx3250 != null) {
            dumpUri3250 =
                dump3250(
                    input3250 = input3250,
                    result3250 = result3250,
                    name3250 = input3250.dumpName3250,
                    finalMode3250 = true
                )
        }

        logSummary3250(
            input3250.side3250,
            result3250.copy(dumpName = dumpUri3250 ?: input3250.dumpName3250)
        )

        return result3250.copy(dumpName = dumpUri3250 ?: input3250.dumpName3250)
    }

    private fun invalidReason3250(input3250: Input3250): String? {
        val n3250 = input3250.roiW3250 * input3250.roiH3250

        return when {
            input3250.roiW3250 <= 4 || input3250.roiH3250 <= 4 -> "invalid_roi"
            input3250.grayRoiU83250.size < n3250 -> "invalid_gray"
            input3250.edgeU83250.size < n3250 -> "invalid_edge"
            input3250.pupilLocal3250 == null -> "no_pupil"
            !input3250.pupilLocal3250.x.isFinite() || !input3250.pupilLocal3250.y.isFinite() -> "invalid_pupil"
            input3250.filSeedPtsLocal3250.size < 8 -> "invalid_fil_seed"
            bboxOf3250(input3250.filSeedPtsLocal3250) == null -> "invalid_fil_box"
            else -> null
        }
    }

    private fun emptyResult3250(reason3250: String): IrisRadialHoleResult3250 =
        IrisRadialHoleResult3250(
            rays = emptyList(),
            acceptedInnerPts = emptyList(),
            possibleOuterPts = emptyList(),
            rejectedPts = emptyList(),
            sectorSupports = SectorSupports3250(0, 0, 0, 0),
            medianDistToFilSeedPx = Float.NaN,
            p90DistToFilSeedPx = Float.NaN,
            passStructural = false,
            reason = reason3250,
            inferredInnerFragments = emptyList(),
            placedFilSuggestion = null,
            radialFilGuessPts3250 = emptyList(),
            metricStatus = "debug-based radial",
            dumpName = null
        )

    private fun buildRadialPolylineSegments3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): List<RadialPolylineSegment3250> {
        val out3250 = ArrayList<RadialPolylineSegment3250>()

        polys3250.forEachIndexed { polyIndex3250, poly3250 ->
            val pts3250 = poly3250.pointsLocal

            if (pts3250.size < 2) return@forEachIndexed

            for (i3250 in 1 until pts3250.size) {
                val a3250 = pts3250[i3250 - 1]
                val b3250 = pts3250[i3250]

                if (
                    a3250.x.isFinite() &&
                    a3250.y.isFinite() &&
                    b3250.x.isFinite() &&
                    b3250.y.isFinite()
                ) {
                    out3250 += RadialPolylineSegment3250(
                        a3250 = a3250,
                        b3250 = b3250,
                        polyIndex3250 = polyIndex3250,
                        segIndex3250 = i3250 - 1
                    )
                }
            }
        }

        return out3250
    }

    private fun scanRay3250(
        input3250: Input3250,
        pupil3250: PointF,
        dirX3250: Float,
        dirY3250: Float,
        minStartR3250: Float,
        rMax3250: Float,
        radialSegments3250: List<RadialPolylineSegment3250>
    ): RayScanResult3250 {
        val hits3250 = ArrayList<RayPolyHit3250>()

        for (seg3250 in radialSegments3250) {
            val p3250 =
                intersectRaySegment3250(
                    origin3250 = pupil3250,
                    dirX3250 = dirX3250,
                    dirY3250 = dirY3250,
                    a3250 = seg3250.a3250,
                    b3250 = seg3250.b3250
                ) ?: continue

            if (!inside3250(p3250, input3250.roiW3250, input3250.roiH3250)) continue

            val rHit3250 = dist3250(pupil3250, p3250)

            if (!rHit3250.isFinite()) continue
            if (rHit3250 < minStartR3250) continue
            if (rHit3250 > rMax3250) continue

            if (hits3250.any { abs(it.r3250 - rHit3250) < 0.75f }) continue

            hits3250 += RayPolyHit3250(
                p3250 = p3250,
                r3250 = rHit3250,
                seg3250 = seg3250
            )
        }

        return RayScanResult3250(
            hits3250 = hits3250.sortedBy { it.r3250 }
        )
    }

    private fun intersectRaySegment3250(
        origin3250: PointF,
        dirX3250: Float,
        dirY3250: Float,
        a3250: PointF,
        b3250: PointF
    ): PointF? {
        val sx3250 = b3250.x - a3250.x
        val sy3250 = b3250.y - a3250.y

        val qx3250 = a3250.x - origin3250.x
        val qy3250 = a3250.y - origin3250.y

        val det3250 =
            cross3250(
                ax3250 = dirX3250,
                ay3250 = dirY3250,
                bx3250 = sx3250,
                by3250 = sy3250
            )

        if (abs(det3250) < 1e-4f) return null

        val t3250 =
            cross3250(
                ax3250 = qx3250,
                ay3250 = qy3250,
                bx3250 = sx3250,
                by3250 = sy3250
            ) / det3250

        val u3250 =
            cross3250(
                ax3250 = qx3250,
                ay3250 = qy3250,
                bx3250 = dirX3250,
                by3250 = dirY3250
            ) / det3250

        if (t3250 < 0f) return null
        if (u3250 < 0f || u3250 > 1f) return null

        return PointF(
            origin3250.x + dirX3250 * t3250,
            origin3250.y + dirY3250 * t3250
        )
    }

    private data class TangentAudit3250(
        val hitDeg3250: Float,
        val filDeg3250: Float,
        val deltaDeg3250: Float,
        val ok3250: Boolean
    )

    private fun tangentAudit3250(
        hit3250: RayPolyHit3250?,
        expected3250: ExpectedHit3250?,
        filPts3250: List<PointF>,
        sector3250: String
    ): TangentAudit3250 {
        if (hit3250 == null || expected3250 == null || filPts3250.size < 3) {
            return TangentAudit3250(
                hitDeg3250 = Float.NaN,
                filDeg3250 = Float.NaN,
                deltaDeg3250 = Float.NaN,
                ok3250 = false
            )
        }

        val hitDeg3250 =
            segmentAngleDeg3250(
                a3250 = hit3250.seg3250.a3250,
                b3250 = hit3250.seg3250.b3250
            )

        val filSeg3250 =
            nearestFilSegment3250(
                p3250 = expected3250.p3250,
                filPts3250 = filPts3250
            ) ?: return TangentAudit3250(
                hitDeg3250 = hitDeg3250,
                filDeg3250 = Float.NaN,
                deltaDeg3250 = Float.NaN,
                ok3250 = false
            )

        val filDeg3250 =
            segmentAngleDeg3250(
                a3250 = filSeg3250.first,
                b3250 = filSeg3250.second
            )

        val delta3250 =
            angleDeltaDeg3250(
                a3250 = hitDeg3250,
                b3250 = filDeg3250
            )

        val tol3250 =
            when (sector3250) {
                "nasal", "temporal" -> 28f
                "top", "bottom" -> 35f
                else -> 35f
            }

        return TangentAudit3250(
            hitDeg3250 = hitDeg3250,
            filDeg3250 = filDeg3250,
            deltaDeg3250 = delta3250,
            ok3250 = delta3250.isFinite() && delta3250 <= tol3250
        )
    }

    private fun segmentAngleDeg3250(
        a3250: PointF,
        b3250: PointF
    ): Float {
        return Math.toDegrees(
            atan2(
                (b3250.y - a3250.y).toDouble(),
                (b3250.x - a3250.x).toDouble()
            )
        ).toFloat()
    }

    private fun angleDeltaDeg3250(
        a3250: Float,
        b3250: Float
    ): Float {
        if (!a3250.isFinite() || !b3250.isFinite()) return Float.NaN

        var d3250 = abs(a3250 - b3250) % 180f

        if (d3250 > 90f) {
            d3250 = 180f - d3250
        }

        return d3250
    }

    private fun nearestFilSegment3250(
        p3250: PointF,
        filPts3250: List<PointF>
    ): Pair<PointF, PointF>? {
        if (filPts3250.size < 2) return null

        var best3250: Pair<PointF, PointF>? = null
        var bestDist3250 = Float.POSITIVE_INFINITY

        for (i3250 in filPts3250.indices) {
            val a3250 = filPts3250[i3250]
            val b3250 = filPts3250[(i3250 + 1) % filPts3250.size]

            if (
                !a3250.x.isFinite() ||
                !a3250.y.isFinite() ||
                !b3250.x.isFinite() ||
                !b3250.y.isFinite()
            ) {
                continue
            }

            val d3250 =
                pointToSegmentDistance3250(
                    p3250 = p3250,
                    a3250 = a3250,
                    b3250 = b3250
                )

            if (d3250 < bestDist3250) {
                bestDist3250 = d3250
                best3250 = a3250 to b3250
            }
        }

        return best3250
    }

    private fun pointToSegmentDistance3250(
        p3250: PointF,
        a3250: PointF,
        b3250: PointF
    ): Float {
        val vx3250 = b3250.x - a3250.x
        val vy3250 = b3250.y - a3250.y
        val wx3250 = p3250.x - a3250.x
        val wy3250 = p3250.y - a3250.y

        val c13250 = vx3250 * wx3250 + vy3250 * wy3250
        val c23250 = vx3250 * vx3250 + vy3250 * vy3250

        val t3250 =
            if (c23250 > 1e-6f) {
                (c13250 / c23250).coerceIn(0f, 1f)
            } else {
                0f
            }

        val q3250 =
            PointF(
                a3250.x + vx3250 * t3250,
                a3250.y + vy3250 * t3250
            )

        return dist3250(p3250, q3250)
    }

    private fun buildPlacedFilSuggestion3250(
        input3250: Input3250,
        pass3250: Boolean,
        reason3250: String,
        posePairs3250: List<PosePair3250>,
        rayCount3250: Int
    ): PlacedFilSuggestion3250? {
        if (input3250.filSeedPtsLocal3250.isEmpty()) return null

        if (posePairs3250.isEmpty()) {
            Log.d(
                TAG,
                "RADIAL_POSE_FIT3250[${input3250.side3250}] " +
                        "acceptedHits=0 usedPairs=0 dx=NaN dy=NaN rotDeg=NaN scale=1.000 " +
                        "medianResidual=NaN p90Residual=NaN fitValid=false metricValid=false " +
                        "reason=no_accepted_radial_pairs"
            )
            return null
        }

        val filBox3250 =
            bboxOf3250(input3250.filSeedPtsLocal3250)

        val center3250 =
            filBox3250?.let { PointF(it.centerX(), it.centerY()) }
                ?: input3250.pupilLocal3250
                ?: PointF(0f, 0f)

        val pose3250 =
            fitRadialPose3250(
                pairs3250 = posePairs3250,
                center3250 = center3250,
                pxPerMmSeed3250 = input3250.pxPerMmSeed3250
            )

        val fitValid3250 =
            pose3250.medianResidual3250.isFinite() &&
                    pose3250.p90Residual3250.isFinite()

        val pts3250 =
            input3250.filSeedPtsLocal3250.map { p3250 ->
                transformPoint3250(
                    p3250 = p3250,
                    center3250 = center3250,
                    dx3250 = pose3250.dx3250,
                    dy3250 = pose3250.dy3250,
                    rotDeg3250 = pose3250.rotDeg3250
                )
            }

        val coverage3250 =
            if (rayCount3250 > 0) {
                posePairs3250.size.toFloat() / rayCount3250.toFloat()
            } else {
                0f
            }

        val fitReason3250 =
            when {
                !fitValid3250 -> pose3250.reason3250
                pass3250 -> "audit_structural_radial_pose_suggestion"
                else -> "audit_drawable_radial_pose_suggestion"
            }

        Log.d(
            TAG,
            "RADIAL_POSE_FIT3250[${input3250.side3250}] " +
                    "acceptedHits=${posePairs3250.size} usedPairs=${posePairs3250.size} " +
                    "dx=${fmt13250(pose3250.dx3250)} dy=${fmt13250(pose3250.dy3250)} " +
                    "rotDeg=${fmt13250(pose3250.rotDeg3250)} scale=1.000 " +
                    "medianResidual=${fmt13250(pose3250.medianResidual3250)} p90Residual=${fmt13250(pose3250.p90Residual3250)} " +
                    "nasalResidual=${fmt13250(pose3250.nasalResidual3250)} temporalResidual=${fmt13250(pose3250.temporalResidual3250)} " +
                    "bottomResidual=${fmt13250(pose3250.bottomResidual3250)} topResidual=${fmt13250(pose3250.topResidual3250)} " +
                    "targetCoverPx=${fmt13250(pose3250.targetCoverPx3250)} medianCoverPx=${fmt13250(pose3250.medianCoverPx3250)} " +
                    "underCoverPts=${pose3250.underCoverPts3250} overCoverPts=${pose3250.overCoverPts3250} coverValid=${pose3250.coverValid3250} " +
                    "fitValid=$fitValid3250 metricValid=false reason=${pose3250.reason3250}"
        )

        if (!fitValid3250) return null

        return PlacedFilSuggestion3250(
            ptsLocal3250 = pts3250,
            dx3250 = pose3250.dx3250,
            dy3250 = pose3250.dy3250,
            rotDeg3250 = pose3250.rotDeg3250,
            scale3250 = 1f,
            coverageLike3250 = coverage3250,
            medianResidual3250 = pose3250.medianResidual3250,
            p90Residual3250 = pose3250.p90Residual3250,
            nasalResidual3250 = pose3250.nasalResidual3250,
            temporalResidual3250 = pose3250.temporalResidual3250,
            bottomResidual3250 = pose3250.bottomResidual3250,
            topResidual3250 = pose3250.topResidual3250,
            targetCoverPx3250 = pose3250.targetCoverPx3250,
            medianCoverPx3250 = pose3250.medianCoverPx3250,
            underCoverPts3250 = pose3250.underCoverPts3250,
            overCoverPts3250 = pose3250.overCoverPts3250,
            coverValid3250 = pose3250.coverValid3250,
            fitValid3250 = true,
            metricValid3250 = false,
            official3250 = false,
            reason3250 = fitReason3250
        )
    }

    private fun fitRadialPose3250(
        pairs3250: List<PosePair3250>,
        center3250: PointF,
        pxPerMmSeed3250: Float
    ): PoseFit3250 {
        val pxmm3250 =
            pxPerMmSeed3250.takeIf { it.isFinite() && it > 1e-3f } ?: 5f

        val targetCoverPx3250 =
            (pxmm3250 * 0.65f).coerceIn(2.0f, 6.0f)

        val minCoverPx3250 =
            (pxmm3250 * 0.30f).coerceAtLeast(1.2f)

        val maxCoverPx3250 =
            (pxmm3250 * 1.00f).coerceAtLeast(minCoverPx3250 + 0.5f)

        val maxMovePx3250 =
            max(30f, pxmm3250 * 10.0f)

        var best3250: PoseFit3250? = null
        var bestScore3250 = Float.POSITIVE_INFINITY

        val rotSteps3250 =
            if (pairs3250.size >= 3) {
                (-6..6).map { it * 0.5f }
            } else {
                listOf(0f)
            }

        for (rot3250 in rotSteps3250) {
            val rotated3250 =
                pairs3250.map { pair3250 ->
                    pair3250 to rotatePoint3250(pair3250.expected3250, center3250, rot3250)
                }

            val dx3250 =
                median3250(
                    rotated3250.map { (pair3250, expected3250) ->
                        pair3250.observed3250.x - expected3250.x
                    }
                ).let { if (it.isFinite()) it.coerceIn(-maxMovePx3250, maxMovePx3250) else 0f }

            val dy3250 =
                median3250(
                    rotated3250.map { (pair3250, expected3250) ->
                        pair3250.observed3250.y - expected3250.y
                    }
                ).let { if (it.isFinite()) it.coerceIn(-maxMovePx3250, maxMovePx3250) else 0f }

            val residuals3250 =
                rotated3250.map { (pair3250, expected3250) ->
                    dist3250(
                        pair3250.observed3250,
                        PointF(expected3250.x + dx3250, expected3250.y + dy3250)
                    )
                }

            val covers3250 =
                rotated3250.map { (pair3250, expected3250) ->
                    val placed3250 =
                        PointF(expected3250.x + dx3250, expected3250.y + dy3250)

                    (placed3250.x - pair3250.observed3250.x) * pair3250.outwardX3250 +
                            (placed3250.y - pair3250.observed3250.y) * pair3250.outwardY3250
                }

            val medianResidual3250 =
                median3250(residuals3250)

            val p90Residual3250 =
                percentile3250(residuals3250, 0.90f)

            val medianCover3250 =
                median3250(covers3250)

            val underCover3250 =
                covers3250.count { it.isFinite() && it < minCoverPx3250 }

            val overCover3250 =
                covers3250.count { it.isFinite() && it > maxCoverPx3250 }

            val coverValid3250 =
                medianCover3250.isFinite() &&
                        medianCover3250 in minCoverPx3250..maxCoverPx3250 &&
                        underCover3250 <= max(1, pairs3250.size / 5) &&
                        overCover3250 <= max(1, pairs3250.size / 4)

            val score3250 =
                (if (medianResidual3250.isFinite()) medianResidual3250 else 999f) +
                        (if (p90Residual3250.isFinite()) p90Residual3250 * 0.12f else 99f) +
                        abs(rot3250) * 0.08f

            if (score3250 < bestScore3250) {
                bestScore3250 = score3250
                best3250 =
                    PoseFit3250(
                        dx3250 = dx3250,
                        dy3250 = dy3250,
                        rotDeg3250 = rot3250,
                        medianResidual3250 = medianResidual3250,
                        p90Residual3250 = p90Residual3250,
                        nasalResidual3250 = sectorPoseResidual3250(pairs3250, center3250, dx3250, dy3250, rot3250, "nasal"),
                        temporalResidual3250 = sectorPoseResidual3250(pairs3250, center3250, dx3250, dy3250, rot3250, "temporal"),
                        bottomResidual3250 = sectorPoseResidual3250(pairs3250, center3250, dx3250, dy3250, rot3250, "bottom"),
                        topResidual3250 = sectorPoseResidual3250(pairs3250, center3250, dx3250, dy3250, rot3250, "top"),
                        targetCoverPx3250 = targetCoverPx3250,
                        medianCoverPx3250 = medianCover3250,
                        underCoverPts3250 = underCover3250,
                        overCoverPts3250 = overCover3250,
                        coverValid3250 = coverValid3250,
                        reason3250 =
                            if (pairs3250.size >= 3) {
                                "ok_radial_pose_grid_dxdyrot_audit"
                            } else {
                                "ok_radial_pose_dxdy_audit"
                            }
                    )
            }
        }

        return best3250
            ?: PoseFit3250(
                dx3250 = 0f,
                dy3250 = 0f,
                rotDeg3250 = 0f,
                medianResidual3250 = Float.NaN,
                p90Residual3250 = Float.NaN,
                nasalResidual3250 = Float.NaN,
                temporalResidual3250 = Float.NaN,
                bottomResidual3250 = Float.NaN,
                topResidual3250 = Float.NaN,
                targetCoverPx3250 = targetCoverPx3250,
                medianCoverPx3250 = Float.NaN,
                underCoverPts3250 = 0,
                overCoverPts3250 = 0,
                coverValid3250 = false,
                reason3250 = "pose_grid_failed"
            )
    }

    private fun sectorPoseResidual3250(
        pairs3250: List<PosePair3250>,
        center3250: PointF,
        dx3250: Float,
        dy3250: Float,
        rotDeg3250: Float,
        sector3250: String
    ): Float {
        val residuals3250 =
            pairs3250.filter { it.sector3250 == sector3250 }.map { pair3250 ->
                val expected3250 =
                    transformPoint3250(
                        p3250 = pair3250.expected3250,
                        center3250 = center3250,
                        dx3250 = dx3250,
                        dy3250 = dy3250,
                        rotDeg3250 = rotDeg3250
                    )

                dist3250(pair3250.observed3250, expected3250)
            }

        return median3250(residuals3250)
    }

    private fun transformPoint3250(
        p3250: PointF,
        center3250: PointF,
        dx3250: Float,
        dy3250: Float,
        rotDeg3250: Float
    ): PointF {
        val rotated3250 =
            rotatePoint3250(
                p3250 = p3250,
                center3250 = center3250,
                rotDeg3250 = rotDeg3250
            )

        return PointF(rotated3250.x + dx3250, rotated3250.y + dy3250)
    }

    private fun rotatePoint3250(
        p3250: PointF,
        center3250: PointF,
        rotDeg3250: Float
    ): PointF {
        if (!rotDeg3250.isFinite() || abs(rotDeg3250) < 1e-4f) {
            return PointF(p3250.x, p3250.y)
        }

        val a3250 = Math.toRadians(rotDeg3250.toDouble())
        val c3250 = cos(a3250).toFloat()
        val s3250 = sin(a3250).toFloat()

        val x3250 = p3250.x - center3250.x
        val y3250 = p3250.y - center3250.y

        return PointF(
            center3250.x + x3250 * c3250 - y3250 * s3250,
            center3250.y + x3250 * s3250 + y3250 * c3250
        )
    }

    private fun buildFragments3250(
        rays3250: List<Ray3250>
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        val fragments3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        var current3250 = ArrayList<PointF>()

        fun flush3250() {
            if (current3250.size >= 2) {
                fragments3250 += polylineFromPts3250(current3250)
            }
            current3250 = ArrayList()
        }

        for (ray3250 in rays3250) {
            val p3250 = ray3250.firstHit

            if (ray3250.acceptedInner && p3250 != null) {
                current3250 += p3250
            } else {
                flush3250()
            }
        }

        flush3250()

        return fragments3250
    }

    private fun polylineFromPts3250(
        pts3250: List<PointF>
    ): EdgeMapPolylineDebug3250.Polyline3250 {
        val box3250 = bboxOf3250(pts3250) ?: RectF()
        var per3250 = 0.0

        for (i3250 in 1 until pts3250.size) {
            per3250 += dist3250(pts3250[i3250 - 1], pts3250[i3250]).toDouble()
        }

        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal = pts3250.toList(),
            pointsGlobal = pts3250.toList(),
            areaPx = 0.0,
            perimeterPx = per3250,
            bboxLocal = Rect(
                box3250.left.roundToInt(),
                box3250.top.roundToInt(),
                max(1, box3250.width().roundToInt()),
                max(1, box3250.height().roundToInt())
            ),
            pointCount = pts3250.size
        )
    }

    private fun dump3250(
        input3250: Input3250,
        result3250: IrisRadialHoleResult3250,
        name3250: String,
        finalMode3250: Boolean
    ): String? {
        val ctx3250 = input3250.ctx3250 ?: return null
        if (input3250.roiW3250 <= 0 || input3250.roiH3250 <= 0) return null

        val bmp3250 =
            createBitmap(input3250.roiW3250, input3250.roiH3250)

        val canvas3250 =
            Canvas(bmp3250)

        val pixels3250 =
            IntArray(input3250.roiW3250 * input3250.roiH3250)

        for (i3250 in pixels3250.indices) {
            val g3250 =
                if (i3250 in input3250.grayRoiU83250.indices) {
                    input3250.grayRoiU83250[i3250].toInt() and 0xFF
                } else {
                    0
                }

            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }

        bmp3250.setPixels(
            pixels3250,
            0,
            input3250.roiW3250,
            0,
            0,
            input3250.roiW3250,
            input3250.roiH3250
        )

        val pRay3250 = stroke3250(Color.argb(70, 0, 255, 180), 0.8f)
        val pSeed3250 = stroke3250(Color.rgb(0, 120, 255), 2.3f)
        val pFit3250 = stroke3250(Color.rgb(255, 30, 30), 2.8f)
        val pResidual3250 = stroke3250(Color.argb(150, 255, 255, 255), 1.1f)
        val pAllHit3250 = fill3250(Color.argb(110, 180, 180, 180))
        val pGreen3250 = fill3250(Color.rgb(0, 255, 80))
        val pYellow3250 = fill3250(Color.rgb(255, 220, 0))
        val pRed3250 = fill3250(Color.rgb(255, 40, 40))
        val pCyan3250 = stroke3250(Color.CYAN, 2.0f)

        val pText3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = max(12f, min(input3250.roiW3250, input3250.roiH3250) / 32f)
                style = Paint.Style.FILL
            }

        val pupil3250 =
            input3250.pupilLocal3250

        if (pupil3250 != null) {
            result3250.rays
                .filterIndexed { idx3250, _ -> idx3250 % 4 == 0 }
                .forEach { ray3250 ->
                    val end3250 =
                        ray3250.firstHit
                            ?: ray3250.secondHit
                            ?: pointOnRay3250(
                                origin3250 = pupil3250,
                                dx3250 = cos(Math.toRadians(ray3250.angleDeg.toDouble()).toFloat()),
                                dy3250 = sin(Math.toRadians(ray3250.angleDeg.toDouble()).toFloat()),
                                r3250 = max(input3250.roiW3250, input3250.roiH3250).toFloat()
                            )

                    canvas3250.drawLine(
                        pupil3250.x,
                        pupil3250.y,
                        end3250.x,
                        end3250.y,
                        pRay3250
                    )
                }

            canvas3250.drawCircle(pupil3250.x, pupil3250.y, 5f, pCyan3250)
            canvas3250.drawCircle(pupil3250.x, pupil3250.y, 2.5f, fill3250(Color.CYAN))
        }

        val sourcePolysForDump3250 =
            input3250.rimEvidence3250?.rawPolys3250
                ?: input3250.radialSourcePolys3250

        val pSourcePoly3250 =
            stroke3250(Color.argb(150, 0, 255, 0), 1.1f)

        for (poly3250 in sourcePolysForDump3250) {
            drawPath3250(
                canvas3250 = canvas3250,
                pts3250 = poly3250.pointsLocal,
                paint3250 = pSourcePoly3250,
                close3250 = false
            )
        }

        // Azul: FIL seed original. Sirve sólo como referencia visual.
        drawPath3250(
            canvas3250 = canvas3250,
            pts3250 = input3250.filSeedPtsLocal3250,
            paint3250 = pSeed3250,
            close3250 = true
        )

        if (finalMode3250) {
            result3250.placedFilSuggestion?.ptsLocal3250?.let { pts3250 ->
                // Rojo: sugerencia audit-only calculada desde pares aceptados.
                drawPath3250(
                    canvas3250 = canvas3250,
                    pts3250 = pts3250,
                    paint3250 = pFit3250,
                    close3250 = true
                )
            }

            val fit3250 = result3250.placedFilSuggestion
            val filCenter3250 =
                bboxOf3250(input3250.filSeedPtsLocal3250)?.let {
                    PointF(it.centerX(), it.centerY())
                }

            if (fit3250 != null && filCenter3250 != null) {
                result3250.rays
                    .filter { it.acceptedInner && it.firstHit != null && it.expectedFilPoint != null }
                    .forEach { ray3250 ->
                        val expected3250 =
                            transformPoint3250(
                                p3250 = ray3250.expectedFilPoint!!,
                                center3250 = filCenter3250,
                                dx3250 = fit3250.dx3250,
                                dy3250 = fit3250.dy3250,
                                rotDeg3250 = fit3250.rotDeg3250
                            )

                        val hit3250 = ray3250.firstHit!!

                        canvas3250.drawLine(
                            hit3250.x,
                            hit3250.y,
                            expected3250.x,
                            expected3250.y,
                            pResidual3250
                        )
                    }
            }
        }

        // Gris: todos los cruces detectados por rayo.
        result3250.rays.forEach { ray3250 ->
            ray3250.allHits3250.forEach { p3250 ->
                canvas3250.drawCircle(p3250.x, p3250.y, 1.25f, pAllHit3250)
            }
        }

        // Verde: cruce aceptado como inner audit.
        // Rojo: cruce elegido/fallback rechazado.
        // Amarillo: posible outer posterior al cruce aceptado.
        result3250.rays.forEach { ray3250 ->
            ray3250.firstHit?.let { p3250 ->
                canvas3250.drawCircle(
                    p3250.x,
                    p3250.y,
                    2.2f,
                    if (ray3250.acceptedInner) pGreen3250 else pRed3250
                )
            }

            ray3250.secondHit?.let { p3250 ->
                canvas3250.drawCircle(p3250.x, p3250.y, 2.1f, pYellow3250)
            }
        }

        val filBox3250 =
            bboxOf3250(input3250.filSeedPtsLocal3250)

        val pxmmUsed3250 =
            resolvePxMm3250(input3250, filBox3250)

        val summary3250 =
            listOf(
                "IRIS_RADIAL_HOLE ${input3250.side3250}",
                "nasal=${result3250.sectorSupports.nasalSupport} temporal=${result3250.sectorSupports.temporalSupport} bottom=${result3250.sectorSupports.bottomSupport} top=${result3250.sectorSupports.topSupport}",
                "pass=${result3250.passStructural} reason=${result3250.reason}",
                "metricStatus=${result3250.metricStatus}",
                "sourcePolys=${sourcePolysForDump3250.size} sourcePts=${sourcePolysForDump3250.sumOf { it.pointsLocal.size }}",
                "pxPerMmSeed=${fmt33250(input3250.pxPerMmSeed3250)} pxPerMmUsed=${fmt33250(pxmmUsed3250)}",
                "suggestion=${result3250.placedFilSuggestion != null} fitValid=${result3250.placedFilSuggestion?.fitValid3250 == true}"
            )

        var y3250 = 18f

        for (line3250 in summary3250) {
            canvas3250.drawText(line3250, 8f, y3250, pText3250)
            y3250 += pText3250.textSize + 2f
        }

        if (finalMode3250) {
            result3250.placedFilSuggestion?.let { fit3250 ->
                canvas3250.drawText(
                    "pose dx=${fmt13250(fit3250.dx3250)} dy=${fmt13250(fit3250.dy3250)} rot=${fmt13250(fit3250.rotDeg3250)} med=${fmt13250(fit3250.medianResidual3250)} p90=${fmt13250(fit3250.p90Residual3250)}",
                    8f,
                    y3250,
                    pText3250
                )
            }
        }

        val uri3250 =
            EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
                ctx3250,
                bmp3250,
                name3250
            )

        Log.d(
            TAG,
            "IRIS_RADIAL_HOLE_DUMP3250[${input3250.side3250}] name=$name3250 uri=$uri3250 finalMode=$finalMode3250"
        )

        return uri3250
    }

    private fun logSummary3250(
        side3250: String,
        result3250: IrisRadialHoleResult3250
    ) {
        Log.d(
            TAG,
            "IRIS_RADIAL_HOLE3250[$side3250] " +
                    "rays=${result3250.rays.size} " +
                    "firstHits=${result3250.rays.count { it.firstHit != null }} " +
                    "secondHits=${result3250.rays.count { it.secondHit != null }} " +
                    "acceptedInner=${result3250.acceptedInnerPts.size} rejected=${result3250.rejectedPts.size} " +
                    "nasalSupport=${result3250.sectorSupports.nasalSupport} temporalSupport=${result3250.sectorSupports.temporalSupport} " +
                    "bottomSupport=${result3250.sectorSupports.bottomSupport} topSupport=${result3250.sectorSupports.topSupport} " +
                    "medianResidualSuggestion=${fmt13250(result3250.medianDistToFilSeedPx)} " +
                    "p90ResidualSuggestion=${fmt13250(result3250.p90DistToFilSeedPx)} " +
                    "passStructural=${result3250.passStructural} reason=${result3250.reason} " +
                    "metricStatus=${result3250.metricStatus} dumpName=${result3250.dumpName}"
        )

        val fit3250 = result3250.placedFilSuggestion

        Log.d(
            TAG,
            "IRIS_RADIAL_FIT3250[$side3250] " +
                    "source=radial_pose_suggestion_audit_only " +
                    "seedDx=0.0 seedDy=0.0 appliedDx=${fmt13250(fit3250?.dx3250)} appliedDy=${fmt13250(fit3250?.dy3250)} " +
                    "appliedRot=${fmt13250(fit3250?.rotDeg3250)} appliedScale=${fmt33250(fit3250?.scale3250)} " +
                    "coverageLike=${fmt33250(fit3250?.coverageLike3250)} medianResidual=${fmt13250(fit3250?.medianResidual3250)} " +
                    "p90Residual=${fmt13250(fit3250?.p90Residual3250)} " +
                    "structuralGate=${result3250.passStructural} fitValid=${fit3250?.fitValid3250 == true} " +
                    "metricValid=false official=false " +
                    "reason=${fit3250?.reason3250 ?: result3250.reason}"
        )
    }

    private fun intersectRayWithFil3250(
        origin3250: PointF,
        dirX3250: Float,
        dirY3250: Float,
        filPts3250: List<PointF>
    ): ExpectedHit3250? {
        if (filPts3250.size < 2) return null

        var bestT3250 = Float.POSITIVE_INFINITY
        var bestP3250: PointF? = null

        for (i3250 in filPts3250.indices) {
            val a3250 = filPts3250[i3250]
            val b3250 = filPts3250[(i3250 + 1) % filPts3250.size]

            val sx3250 = b3250.x - a3250.x
            val sy3250 = b3250.y - a3250.y

            val denom3250 =
                cross3250(dirX3250, dirY3250, sx3250, sy3250)

            if (abs(denom3250) < 1e-4f) continue

            val qx3250 = a3250.x - origin3250.x
            val qy3250 = a3250.y - origin3250.y

            val t3250 =
                cross3250(qx3250, qy3250, sx3250, sy3250) / denom3250

            val u3250 =
                cross3250(qx3250, qy3250, dirX3250, dirY3250) / denom3250

            if (t3250 > 1f && u3250 >= 0f && u3250 <= 1f && t3250 < bestT3250) {
                bestT3250 = t3250
                bestP3250 =
                    PointF(
                        origin3250.x + dirX3250 * t3250,
                        origin3250.y + dirY3250 * t3250
                    )
            }
        }

        return bestP3250?.let { ExpectedHit3250(it, bestT3250) }
    }

    private fun cross3250(
        ax3250: Float,
        ay3250: Float,
        bx3250: Float,
        by3250: Float
    ): Float =
        ax3250 * by3250 - ay3250 * bx3250

    private fun sectorForPoint3250(
        p3250: PointF,
        filBox3250: RectF,
        side3250: String
    ): String {
        val cx3250 = filBox3250.centerX()
        val cy3250 = filBox3250.centerY()

        val nx3250 =
            (p3250.x - cx3250) / max(1f, filBox3250.width() * 0.5f)

        val ny3250 =
            (p3250.y - cy3250) / max(1f, filBox3250.height() * 0.5f)

        if (ny3250 > 0.42f && abs(nx3250) < 0.78f) return "bottom"
        if (ny3250 < -0.42f && abs(nx3250) < 0.88f) return "top"

        val nasalIsRight3250 =
            side3250.startsWith("OD", ignoreCase = true)

        return if (
            (nasalIsRight3250 && nx3250 >= 0f) ||
            (!nasalIsRight3250 && nx3250 < 0f)
        ) {
            "nasal"
        } else {
            "temporal"
        }
    }

    private fun pointOnRay3250(
        origin3250: PointF,
        dx3250: Float,
        dy3250: Float,
        r3250: Float
    ): PointF =
        PointF(
            origin3250.x + dx3250 * r3250,
            origin3250.y + dy3250 * r3250
        )

    private fun maxDistanceToRoiEdge3250(
        p3250: PointF,
        w3250: Int,
        h3250: Int
    ): Float =
        max(
            max(p3250.x, w3250 - p3250.x),
            max(p3250.y, h3250 - p3250.y)
        ) * 1.45f

    private fun inside3250(
        p3250: PointF,
        w3250: Int,
        h3250: Int
    ): Boolean =
        p3250.x >= 0f &&
                p3250.y >= 0f &&
                p3250.x < w3250 &&
                p3250.y < h3250

    private fun maskOn3250(
        mask3250: ByteArray?,
        w3250: Int,
        h3250: Int,
        p3250: PointF
    ): Boolean {
        if (mask3250 == null || mask3250.size < w3250 * h3250) return false

        val x3250 = p3250.x.roundToInt()
        val y3250 = p3250.y.roundToInt()

        if (x3250 !in 0 until w3250 || y3250 !in 0 until h3250) return false

        return (mask3250[y3250 * w3250 + x3250].toInt() and 0xFF) != 0
    }

    private fun bboxOf3250(
        points3250: List<PointF>
    ): RectF? {
        if (points3250.isEmpty()) return null

        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        for (p3250 in points3250) {
            if (!p3250.x.isFinite() || !p3250.y.isFinite()) continue

            if (p3250.x < minX3250) minX3250 = p3250.x
            if (p3250.y < minY3250) minY3250 = p3250.y
            if (p3250.x > maxX3250) maxX3250 = p3250.x
            if (p3250.y > maxY3250) maxY3250 = p3250.y
        }

        if (
            !minX3250.isFinite() ||
            !minY3250.isFinite() ||
            !maxX3250.isFinite() ||
            !maxY3250.isFinite()
        ) {
            return null
        }

        if (maxX3250 - minX3250 < 1f || maxY3250 - minY3250 < 1f) {
            return null
        }

        return RectF(minX3250, minY3250, maxX3250, maxY3250)
    }

    private fun resolvePxMm3250(
        input3250: Input3250,
        filBox3250: RectF?
    ): Float {
        input3250.pxPerMmSeed3250
            .takeIf { it.isFinite() && it > 1e-3f }
            ?.let { return it }

        val wPx3250 =
            filBox3250?.width()?.coerceAtLeast(1f) ?: Float.NaN

        val hMm3250 =
            input3250.hboxMm3250
                .takeIf { it.isFinite() && it > 1f }
                ?: 55f

        val pxmm3250 =
            wPx3250 / hMm3250

        return if (pxmm3250.isFinite() && pxmm3250 > 1e-3f) {
            pxmm3250
        } else {
            5f
        }
    }

    private fun dist3250(
        a3250: PointF,
        b3250: PointF
    ): Float =
        hypot(a3250.x - b3250.x, a3250.y - b3250.y)

    private fun median3250(
        values3250: List<Float>
    ): Float {
        val clean3250 =
            values3250.filter { it.isFinite() }.sorted()

        if (clean3250.isEmpty()) return Float.NaN

        val mid3250 =
            clean3250.size / 2

        return if (clean3250.size % 2 == 1) {
            clean3250[mid3250]
        } else {
            (clean3250[mid3250 - 1] + clean3250[mid3250]) * 0.5f
        }
    }

    private fun percentile3250(
        values3250: List<Float>,
        q3250: Float
    ): Float {
        val clean3250 =
            values3250.filter { it.isFinite() }.sorted()

        if (clean3250.isEmpty()) return Float.NaN

        val idx3250 =
            (q3250.coerceIn(0f, 1f) * (clean3250.size - 1))
                .roundToInt()
                .coerceIn(0, clean3250.size - 1)

        return clean3250[idx3250]
    }

    private fun stroke3250(
        color3250: Int,
        width3250: Float
    ): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = width3250
        }

    private fun fill3250(
        color3250: Int
    ): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.FILL
        }

    private fun drawPath3250(
        canvas3250: Canvas,
        pts3250: List<PointF>,
        paint3250: Paint,
        close3250: Boolean
    ) {
        if (pts3250.size < 2) return

        for (i3250 in 1 until pts3250.size) {
            canvas3250.drawLine(
                pts3250[i3250 - 1].x,
                pts3250[i3250 - 1].y,
                pts3250[i3250].x,
                pts3250[i3250].y,
                paint3250
            )
        }

        if (close3250 && pts3250.size > 2) {
            canvas3250.drawLine(
                pts3250.last().x,
                pts3250.last().y,
                pts3250.first().x,
                pts3250.first().y,
                paint3250
            )
        }
    }

    private fun fmt13250(v3250: Float?): String =
        if (v3250 != null && v3250.isFinite()) {
            String.format(Locale.US, "%.1f", v3250)
        } else {
            "NaN"
        }

    private fun fmt33250(v3250: Float?): String =
        if (v3250 != null && v3250.isFinite()) {
            String.format(Locale.US, "%.3f", v3250)
        } else {
            "NaN"
        }
}
