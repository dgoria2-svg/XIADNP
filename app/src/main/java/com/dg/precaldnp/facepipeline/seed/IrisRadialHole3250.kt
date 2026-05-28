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

    data class Ray3250(
        val angleDeg: Float,
        val sector: String,
        val firstHit: PointF?,
        val secondHit: PointF?,
        val firstHitDistPx: Float,
        val secondHitDistPx: Float,
        val gapPx: Float,
        val distToFilSeedPx: Float,
        val deltaToExpectedPx: Float,
        val acceptedInner: Boolean,
        val rejectReason: String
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
        val fitValid3250: Boolean,
        val metricValid3250: Boolean,
        val official3250: Boolean,
        val reason3250: String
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
        val metricStatus: String,
        val dumpName: String?
    ) {
        val inferredInnerPolyline: List<PointF>
            get() = acceptedInnerPts
    }

    data class Input3250(
        val ctx3250: Context?,
        val side3250: String,
        val roiW3250: Int,
        val roiH3250: Int,
        val grayRoiU83250: ByteArray,
        val edgeU83250: ByteArray,
        val radialSourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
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

    fun run3250(input3250: Input3250): IrisRadialHoleResult3250 {
        val invalid3250 = invalidReason3250(input3250)
        if (invalid3250 != null) {
            val result3250 = emptyResult3250(invalid3250)
            logSummary3250(input3250.side3250, result3250)
            return result3250
        }

        val pupil3250 = input3250.pupilLocal3250!!
        val filBox3250 = bboxOf3250(input3250.filSeedPtsLocal3250)!!
        Log.d(
            TAG,
            "IRIS_RADIAL_SOURCE3250[${input3250.side3250}] source=radial_hole_source " +
                "edgeFallbackAllowed=${input3250.edgeFallbackAllowed3250} " +
                "inputPolys=${input3250.radialSourcePolys3250.size} " +
                "inputPts=${input3250.radialSourcePolys3250.sumOf { it.pointsLocal.size }}"
        )
        val pxmm3250 = input3250.pxPerMmSeed3250.takeIf { it.isFinite() && it > 1e-3f } ?: run {
            val wPx3250 = filBox3250.width().coerceAtLeast(1f)
            val hMm3250 = input3250.hboxMm3250.takeIf { it.isFinite() && it > 1f } ?: 55f
            wPx3250 / hMm3250
        }
        val rayCount3250 = 180
        val minStartR3250 = max(5f, pxmm3250 * 1.0f)
        val minMaskExitGap3250 = max(4f, pxmm3250 * 0.75f)
        val minOuterGap3250 = max(4f, pxmm3250 * 0.55f)
        val expectedTol3250 = max(8f, min(24f, filBox3250.width() * 0.075f))
        val rMax3250 = maxDistanceToRoiEdge3250(pupil3250, input3250.roiW3250, input3250.roiH3250)

        val rays3250 = ArrayList<Ray3250>(rayCount3250)
        val accepted3250 = ArrayList<PointF>()
        val outer3250 = ArrayList<PointF>()
        val rejected3250 = ArrayList<PointF>()
        val deltas3250 = ArrayList<PointF>()
        val residuals3250 = ArrayList<Float>()

        for (i3250 in 0 until rayCount3250) {
            val angleRad3250 = (-PI + (2.0 * PI * i3250 / rayCount3250)).toFloat()
            val dx3250 = cos(angleRad3250)
            val dy3250 = sin(angleRad3250)
            val expected3250 = intersectRayWithFil3250(pupil3250, dx3250, dy3250, input3250.filSeedPtsLocal3250)
            val scan3250 = scanRay3250(
                input3250 = input3250,
                pupil3250 = pupil3250,
                dirX3250 = dx3250,
                dirY3250 = dy3250,
                minStartR3250 = minStartR3250,
                minMaskExitGap3250 = minMaskExitGap3250,
                minOuterGap3250 = minOuterGap3250,
                rMax3250 = rMax3250
            )
            val first3250 = scan3250.first
            val second3250 = scan3250.second
            val firstR3250 = first3250?.let { dist3250(pupil3250, it) } ?: Float.NaN
            val secondR3250 = second3250?.let { dist3250(pupil3250, it) } ?: Float.NaN
            val gap3250 = if (firstR3250.isFinite() && secondR3250.isFinite()) secondR3250 - firstR3250 else Float.NaN
            val distToFil3250 = if (first3250 != null && expected3250 != null) dist3250(first3250, expected3250.p3250) else Float.NaN
            val sector3250 = sectorForPoint3250(first3250 ?: expected3250?.p3250 ?: pointOnRay3250(pupil3250, dx3250, dy3250, minStartR3250), filBox3250, input3250.side3250)
            val rejectReason3250 = classifyFirstHit3250(
                first3250 = first3250,
                second3250 = second3250,
                expected3250 = expected3250,
                distToFil3250 = distToFil3250,
                sector3250 = sector3250,
                filBox3250 = filBox3250,
                pupil3250 = pupil3250,
                tol3250 = expectedTol3250,
                input3250 = input3250
            )
            val acceptedInner3250 = rejectReason3250 == "ok"
            if (acceptedInner3250 && first3250 != null && expected3250 != null) {
                accepted3250 += first3250
                deltas3250 += PointF(first3250.x - expected3250.p3250.x, first3250.y - expected3250.p3250.y)
                residuals3250 += distToFil3250
            } else {
                first3250?.let { rejected3250 += it }
            }
            second3250?.let { outer3250 += it }
            rays3250 += Ray3250(
                angleDeg = Math.toDegrees(angleRad3250.toDouble()).toFloat(),
                sector = sector3250,
                firstHit = first3250,
                secondHit = second3250,
                firstHitDistPx = firstR3250,
                secondHitDistPx = secondR3250,
                gapPx = gap3250,
                distToFilSeedPx = distToFil3250,
                deltaToExpectedPx = distToFil3250,
                acceptedInner = acceptedInner3250,
                rejectReason = rejectReason3250
            )
        }

        val supports3250 = SectorSupports3250(
            nasalSupport = rays3250.count { it.acceptedInner && it.sector == "nasal" },
            temporalSupport = rays3250.count { it.acceptedInner && it.sector == "temporal" },
            bottomSupport = rays3250.count { it.acceptedInner && it.sector == "bottom" },
            topSupport = rays3250.count { it.acceptedInner && it.sector == "top" }
        )
        val acceptedNonTop3250 = supports3250.nasalSupport + supports3250.temporalSupport + supports3250.bottomSupport
        val hasLateralAndBottom3250 =
            supports3250.nasalSupport >= 3 &&
                supports3250.temporalSupport >= 3 &&
                supports3250.bottomSupport >= 3
        val topDominant3250 =
            supports3250.topSupport > acceptedNonTop3250 &&
                supports3250.topSupport >= 8
        val median3250 = median3250(residuals3250)
        val p903250 = percentile3250(residuals3250, 0.90f)
        val pass3250 =
            accepted3250.size >= 12 &&
                hasLateralAndBottom3250 &&
                !topDominant3250 &&
                median3250.isFinite() &&
                median3250 <= expectedTol3250 * 1.25f
        val reason3250 = when {
            accepted3250.size < 12 -> "insufficient_radial_inner_hits"
            !hasLateralAndBottom3250 -> "missing_nasal_temporal_bottom_support"
            topDominant3250 -> "top_dominant_not_physical"
            !median3250.isFinite() -> "no_metric_residual"
            median3250 > expectedTol3250 * 1.25f -> "radial_hits_far_from_fil_seed"
            else -> "ok_radial_structural_support"
        }
        val fragments3250 = buildFragments3250(rays3250)
        val suggestion3250 = buildPlacedFilSuggestion3250(
            input3250 = input3250,
            pass3250 = pass3250,
            reason3250 = reason3250,
            deltas3250 = deltas3250,
            residuals3250 = residuals3250,
            rayCount3250 = rays3250.size
        )
        val metricStatus3250 = when {
            pass3250 -> "estimated from radial support"
            accepted3250.isNotEmpty() -> "invalid physically but drawable"
            else -> "debug-based radial"
        }
        var dumpUri3250: String? = null
        val result3250 = IrisRadialHoleResult3250(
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
            dumpName = input3250.dumpName3250
        )
        if (input3250.debugDump3250 && input3250.ctx3250 != null) {
            dumpUri3250 = dump3250(input3250, result3250, input3250.dumpName3250, finalMode3250 = false)
        }
        logSummary3250(input3250.side3250, result3250.copy(dumpName = dumpUri3250 ?: input3250.dumpName3250))
        return result3250.copy(dumpName = dumpUri3250 ?: input3250.dumpName3250)
    }

    fun dumpFit3250(
        input3250: Input3250,
        result3250: IrisRadialHoleResult3250,
        name3250: String
    ): String? {
        val ctx3250 = input3250.ctx3250 ?: return null
        if (!input3250.debugDump3250) return null
        return dump3250(input3250.copy(ctx3250 = ctx3250), result3250, name3250, finalMode3250 = true)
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
            metricStatus = "debug-based radial",
            dumpName = null
        )

    private fun scanRay3250(
        input3250: Input3250,
        pupil3250: PointF,
        dirX3250: Float,
        dirY3250: Float,
        minStartR3250: Float,
        minMaskExitGap3250: Float,
        minOuterGap3250: Float,
        rMax3250: Float
    ): Pair<PointF?, PointF?> {
        var first3250: PointF? = null
        var second3250: PointF? = null
        var r3250 = 0f
        var exitR3250: Float? = null
        while (r3250 <= rMax3250) {
            val p3250 = pointOnRay3250(pupil3250, dirX3250, dirY3250, r3250)
            if (!inside3250(p3250, input3250.roiW3250, input3250.roiH3250)) break
            val masked3250 = maskOn3250(input3250.hardEyeMaskU83250, input3250.roiW3250, input3250.roiH3250, p3250) ||
                maskOn3250(input3250.softEyeMaskU83250, input3250.roiW3250, input3250.roiH3250, p3250)
            if (!masked3250 && r3250 >= minStartR3250 && exitR3250 == null) {
                exitR3250 = r3250
            }
            val canSeeEdge3250 = exitR3250?.let { r3250 >= it + minMaskExitGap3250 } == true
            val edgeHit3250 = edgeNear3250(input3250.edgeU83250, input3250.roiW3250, input3250.roiH3250, p3250, 1)
            val sourceHit3250 = edgeNear3250(input3250.radialSourceMaskU83250, input3250.roiW3250, input3250.roiH3250, p3250, 2)
            if (canSeeEdge3250 && edgeHit3250 && (sourceHit3250 || input3250.edgeFallbackAllowed3250)) {
                if (first3250 == null) {
                    first3250 = p3250
                    r3250 += minOuterGap3250
                    continue
                } else if (dist3250(pupil3250, p3250) - dist3250(pupil3250, first3250) >= minOuterGap3250) {
                    second3250 = p3250
                    break
                }
            }
            r3250 += 1f
        }
        return first3250 to second3250
    }

    private fun classifyFirstHit3250(
        first3250: PointF?,
        second3250: PointF?,
        expected3250: ExpectedHit3250?,
        distToFil3250: Float,
        sector3250: String,
        filBox3250: RectF,
        pupil3250: PointF,
        tol3250: Float,
        input3250: Input3250
    ): String {
        if (first3250 == null) return "no_first_hit"
        if (expected3250 == null) return "no_fil_seed_intersection"
        if (maskOn3250(input3250.hardEyeMaskU83250, input3250.roiW3250, input3250.roiH3250, first3250)) return "inside_eye_mask"
        if (!distToFil3250.isFinite() || distToFil3250 > tol3250) return "far_from_fil_seed"
        val firstR3250 = dist3250(pupil3250, first3250)
        if (firstR3250 < max(5f, filBox3250.width() * 0.08f)) return "too_close_to_pupil"
        if (sector3250 == "top" && second3250 == null && first3250.y < filBox3250.top + filBox3250.height() * 0.18f) return "top_isolated"
        if (sector3250 == "temporal" && abs(first3250.x - filBox3250.centerX()) > filBox3250.width() * 0.72f) return "temporal_exterior"
        return "ok"
    }

    private fun buildPlacedFilSuggestion3250(
        input3250: Input3250,
        pass3250: Boolean,
        reason3250: String,
        deltas3250: List<PointF>,
        residuals3250: List<Float>,
        rayCount3250: Int
    ): PlacedFilSuggestion3250? {
        if (input3250.filSeedPtsLocal3250.isEmpty()) return null
        val dxRaw3250 = median3250(deltas3250.map { it.x })
        val dyRaw3250 = median3250(deltas3250.map { it.y })
        val filBox3250 = bboxOf3250(input3250.filSeedPtsLocal3250)
        val maxMove3250 = max(6f, (filBox3250?.width() ?: 80f) * 0.08f)
        val dx3250 = if (pass3250 && dxRaw3250.isFinite()) dxRaw3250.coerceIn(-maxMove3250, maxMove3250) else 0f
        val dy3250 = if (pass3250 && dyRaw3250.isFinite()) dyRaw3250.coerceIn(-maxMove3250, maxMove3250) else 0f
        val pts3250 = input3250.filSeedPtsLocal3250.map { PointF(it.x + dx3250, it.y + dy3250) }
        val coverage3250 = if (rayCount3250 > 0) deltas3250.size.toFloat() / rayCount3250.toFloat() else 0f
        val medianResidual3250 = median3250(residuals3250)
        val p90Residual3250 = percentile3250(residuals3250, 0.90f)
        val fitReason3250 = when {
            pass3250 -> "estimated_from_radial_support"
            deltas3250.isNotEmpty() -> "invalid_physically_but_drawable"
            else -> reason3250
        }
        return PlacedFilSuggestion3250(
            ptsLocal3250 = pts3250,
            dx3250 = dx3250,
            dy3250 = dy3250,
            rotDeg3250 = 0f,
            scale3250 = 1f,
            coverageLike3250 = coverage3250,
            medianResidual3250 = medianResidual3250,
            p90Residual3250 = p90Residual3250,
            fitValid3250 = pass3250 || deltas3250.isNotEmpty(),
            metricValid3250 = pass3250 && input3250.pxPerMmSeed3250.isFinite() && input3250.pxPerMmSeed3250 > 1e-3f,
            official3250 = false,
            reason3250 = fitReason3250
        )
    }

    private fun buildFragments3250(rays3250: List<Ray3250>): List<EdgeMapPolylineDebug3250.Polyline3250> {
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

    private fun polylineFromPts3250(pts3250: List<PointF>): EdgeMapPolylineDebug3250.Polyline3250 {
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
        val bmp3250 = Bitmap.createBitmap(input3250.roiW3250, input3250.roiH3250, Bitmap.Config.ARGB_8888)
        val canvas3250 = Canvas(bmp3250)
        val pixels3250 = IntArray(input3250.roiW3250 * input3250.roiH3250)
        for (i3250 in pixels3250.indices) {
            val g3250 = if (i3250 in input3250.grayRoiU83250.indices) input3250.grayRoiU83250[i3250].toInt() and 0xFF else 0
            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }
        bmp3250.setPixels(pixels3250, 0, input3250.roiW3250, 0, 0, input3250.roiW3250, input3250.roiH3250)

        val pRay3250 = stroke3250(Color.argb(70, 0, 255, 180), 0.8f)
        val pSeed3250 = stroke3250(Color.rgb(0, 120, 255), 2.3f)
        val pFit3250 = stroke3250(Color.rgb(255, 30, 30), 2.8f)
        val pGreen3250 = fill3250(Color.rgb(0, 255, 80))
        val pYellow3250 = fill3250(Color.rgb(255, 220, 0))
        val pRed3250 = fill3250(Color.rgb(255, 40, 40))
        val pCyan3250 = stroke3250(Color.CYAN, 2.0f)
        val pText3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = max(12f, min(input3250.roiW3250, input3250.roiH3250) / 32f)
            style = Paint.Style.FILL
        }
        val pupil3250 = input3250.pupilLocal3250
        if (pupil3250 != null) {
            result3250.rays.filterIndexed { idx3250, _ -> idx3250 % 4 == 0 }.forEach { ray3250 ->
                val end3250 = ray3250.firstHit ?: ray3250.secondHit ?: pointOnRay3250(
                    pupil3250,
                    cos(Math.toRadians(ray3250.angleDeg.toDouble()).toFloat()),
                    sin(Math.toRadians(ray3250.angleDeg.toDouble()).toFloat()),
                    max(input3250.roiW3250, input3250.roiH3250).toFloat()
                )
                canvas3250.drawLine(pupil3250.x, pupil3250.y, end3250.x, end3250.y, pRay3250)
            }
            canvas3250.drawCircle(pupil3250.x, pupil3250.y, 5f, pCyan3250)
            canvas3250.drawCircle(pupil3250.x, pupil3250.y, 2.5f, fill3250(Color.CYAN))
        }
        drawPath3250(canvas3250, input3250.filSeedPtsLocal3250, pSeed3250, close3250 = true)
        if (finalMode3250) {
            result3250.placedFilSuggestion?.ptsLocal3250?.let { drawPath3250(canvas3250, it, pFit3250, close3250 = true) }
        }
        result3250.rays.forEach { ray3250 ->
            ray3250.firstHit?.let { canvas3250.drawCircle(it.x, it.y, 2.2f, if (ray3250.acceptedInner) pGreen3250 else pRed3250) }
            ray3250.secondHit?.let { canvas3250.drawCircle(it.x, it.y, 2.1f, pYellow3250) }
        }
        val summary3250 = listOf(
            "IRIS_RADIAL_HOLE ${input3250.side3250}",
            "nasal=${result3250.sectorSupports.nasalSupport} temporal=${result3250.sectorSupports.temporalSupport} bottom=${result3250.sectorSupports.bottomSupport} top=${result3250.sectorSupports.topSupport}",
            "pass=${result3250.passStructural} reason=${result3250.reason}",
            "metricStatus=${result3250.metricStatus}",
            "pxPerMmSeed=${fmt33250(input3250.pxPerMmSeed3250)} pxPerMmUsed=${fmt33250(input3250.pxPerMmSeed3250)}"
        )
        var y3250 = 18f
        for (line3250 in summary3250) {
            canvas3250.drawText(line3250, 8f, y3250, pText3250)
            y3250 += pText3250.textSize + 2f
        }
        val uri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(ctx3250, bmp3250, name3250)
        Log.d(TAG, "IRIS_RADIAL_HOLE_DUMP3250[${input3250.side3250}] name=$name3250 uri=$uri3250 finalMode=$finalMode3250")
        return uri3250
    }

    private fun logSummary3250(side3250: String, result3250: IrisRadialHoleResult3250) {
        Log.d(
            TAG,
            "IRIS_RADIAL_HOLE3250[$side3250] " +
                "rays=${result3250.rays.size} " +
                "firstHits=${result3250.rays.count { it.firstHit != null }} " +
                "secondHits=${result3250.rays.count { it.secondHit != null }} " +
                "acceptedInner=${result3250.acceptedInnerPts.size} rejected=${result3250.rejectedPts.size} " +
                "nasalSupport=${result3250.sectorSupports.nasalSupport} temporalSupport=${result3250.sectorSupports.temporalSupport} " +
                "bottomSupport=${result3250.sectorSupports.bottomSupport} topSupport=${result3250.sectorSupports.topSupport} " +
                "medianDistToFilSeed=${fmt13250(result3250.medianDistToFilSeedPx)} " +
                "p90DistToFilSeed=${fmt13250(result3250.p90DistToFilSeedPx)} " +
                "passStructural=${result3250.passStructural} reason=${result3250.reason} " +
                "metricStatus=${result3250.metricStatus} dumpName=${result3250.dumpName}"
        )
        val fit3250 = result3250.placedFilSuggestion
        Log.d(
            TAG,
            "IRIS_RADIAL_FIT3250[$side3250] " +
                "seedDx=0.0 seedDy=0.0 appliedDx=${fmt13250(fit3250?.dx3250)} appliedDy=${fmt13250(fit3250?.dy3250)} " +
                "appliedRot=${fmt13250(fit3250?.rotDeg3250)} appliedScale=${fmt33250(fit3250?.scale3250)} " +
                "coverageLike=${fmt33250(fit3250?.coverageLike3250)} medianResidual=${fmt13250(fit3250?.medianResidual3250)} " +
                "structuralGate=${result3250.passStructural} fitValid=${fit3250?.fitValid3250 == true} " +
                "metricValid=${fit3250?.metricValid3250 == true} official=${fit3250?.official3250 == true} " +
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
            val denom3250 = cross3250(dirX3250, dirY3250, sx3250, sy3250)
            if (abs(denom3250) < 1e-4f) continue
            val qx3250 = a3250.x - origin3250.x
            val qy3250 = a3250.y - origin3250.y
            val t3250 = cross3250(qx3250, qy3250, sx3250, sy3250) / denom3250
            val u3250 = cross3250(qx3250, qy3250, dirX3250, dirY3250) / denom3250
            if (t3250 > 1f && u3250 >= 0f && u3250 <= 1f && t3250 < bestT3250) {
                bestT3250 = t3250
                bestP3250 = PointF(origin3250.x + dirX3250 * t3250, origin3250.y + dirY3250 * t3250)
            }
        }
        return bestP3250?.let { ExpectedHit3250(it, bestT3250) }
    }

    private fun cross3250(ax3250: Float, ay3250: Float, bx3250: Float, by3250: Float): Float =
        ax3250 * by3250 - ay3250 * bx3250

    private fun sectorForPoint3250(p3250: PointF, filBox3250: RectF, side3250: String): String {
        val cx3250 = filBox3250.centerX()
        val cy3250 = filBox3250.centerY()
        val nx3250 = (p3250.x - cx3250) / max(1f, filBox3250.width() * 0.5f)
        val ny3250 = (p3250.y - cy3250) / max(1f, filBox3250.height() * 0.5f)
        if (ny3250 > 0.42f && abs(nx3250) < 0.78f) return "bottom"
        if (ny3250 < -0.42f && abs(nx3250) < 0.88f) return "top"
        val nasalIsRight3250 = side3250.startsWith("OD", ignoreCase = true)
        return if ((nasalIsRight3250 && nx3250 >= 0f) || (!nasalIsRight3250 && nx3250 < 0f)) "nasal" else "temporal"
    }

    private fun pointOnRay3250(origin3250: PointF, dx3250: Float, dy3250: Float, r3250: Float): PointF =
        PointF(origin3250.x + dx3250 * r3250, origin3250.y + dy3250 * r3250)

    private fun maxDistanceToRoiEdge3250(p3250: PointF, w3250: Int, h3250: Int): Float =
        max(max(p3250.x, w3250 - p3250.x), max(p3250.y, h3250 - p3250.y)) * 1.45f

    private fun inside3250(p3250: PointF, w3250: Int, h3250: Int): Boolean =
        p3250.x >= 0f && p3250.y >= 0f && p3250.x < w3250 && p3250.y < h3250

    private fun maskOn3250(mask3250: ByteArray?, w3250: Int, h3250: Int, p3250: PointF): Boolean {
        if (mask3250 == null || mask3250.size < w3250 * h3250) return false
        val x3250 = p3250.x.roundToInt()
        val y3250 = p3250.y.roundToInt()
        if (x3250 !in 0 until w3250 || y3250 !in 0 until h3250) return false
        return (mask3250[y3250 * w3250 + x3250].toInt() and 0xFF) != 0
    }

    private fun edgeNear3250(edge3250: ByteArray?, w3250: Int, h3250: Int, p3250: PointF, rad3250: Int): Boolean {
        if (edge3250 == null || edge3250.size < w3250 * h3250) return false
        val cx3250 = p3250.x.roundToInt()
        val cy3250 = p3250.y.roundToInt()
        for (yy3250 in cy3250 - rad3250..cy3250 + rad3250) {
            if (yy3250 !in 0 until h3250) continue
            for (xx3250 in cx3250 - rad3250..cx3250 + rad3250) {
                if (xx3250 !in 0 until w3250) continue
                if ((edge3250[yy3250 * w3250 + xx3250].toInt() and 0xFF) != 0) return true
            }
        }
        return false
    }

    private fun bboxOf3250(points3250: List<PointF>): RectF? {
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
        if (!minX3250.isFinite() || !minY3250.isFinite() || !maxX3250.isFinite() || !maxY3250.isFinite()) return null
        if (maxX3250 - minX3250 < 1f || maxY3250 - minY3250 < 1f) return null
        return RectF(minX3250, minY3250, maxX3250, maxY3250)
    }

    private fun dist3250(a3250: PointF, b3250: PointF): Float =
        hypot(a3250.x - b3250.x, a3250.y - b3250.y)

    private fun median3250(values3250: List<Float>): Float {
        val clean3250 = values3250.filter { it.isFinite() }.sorted()
        if (clean3250.isEmpty()) return Float.NaN
        val mid3250 = clean3250.size / 2
        return if (clean3250.size % 2 == 1) clean3250[mid3250] else (clean3250[mid3250 - 1] + clean3250[mid3250]) * 0.5f
    }

    private fun percentile3250(values3250: List<Float>, q3250: Float): Float {
        val clean3250 = values3250.filter { it.isFinite() }.sorted()
        if (clean3250.isEmpty()) return Float.NaN
        val idx3250 = (q3250.coerceIn(0f, 1f) * (clean3250.size - 1)).roundToInt().coerceIn(0, clean3250.size - 1)
        return clean3250[idx3250]
    }

    private fun stroke3250(color3250: Int, width3250: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = width3250
        }

    private fun fill3250(color3250: Int): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.FILL
        }

    private fun drawPath3250(canvas3250: Canvas, pts3250: List<PointF>, paint3250: Paint, close3250: Boolean) {
        if (pts3250.size < 2) return
        for (i3250 in 1 until pts3250.size) {
            canvas3250.drawLine(pts3250[i3250 - 1].x, pts3250[i3250 - 1].y, pts3250[i3250].x, pts3250[i3250].y, paint3250)
        }
        if (close3250 && pts3250.size > 2) {
            canvas3250.drawLine(pts3250.last().x, pts3250.last().y, pts3250.first().x, pts3250.first().y, paint3250)
        }
    }

    private fun fmt13250(v3250: Float?): String =
        if (v3250 != null && v3250.isFinite()) String.format(Locale.US, "%.1f", v3250) else "NaN"

    private fun fmt33250(v3250: Float?): String =
        if (v3250 != null && v3250.isFinite()) String.format(Locale.US, "%.3f", v3250) else "NaN"
}
