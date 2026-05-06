package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object PolyArcFilFit3250 {

    data class Input3250(
        val filLocal3250: List<PointF>,
        val observedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val roiW3250: Int,
        val roiH3250: Int,
        val isLeftEyeInPhoto3250: Boolean,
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
        val localSearchRadiusPx3250: Int = 18,
        val localShiftStepPx3250: Int = 3,
        val maxSupportPoints3250: Int = 1800,
        val maxFilSamples3250: Int = 180
    )

    data class Sample3250(
        val pFil3250: PointF,
        val pFit3250: PointF,
        val nearestEvidence3250: PointF?,
        val dist3250: Float,
        val sector3250: String,
        val supported3250: Boolean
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
        val samples3250: List<Sample3250>
    )

    fun fit3250(input3250: Input3250): Result3250 {
        if (input3250.filLocal3250.size < 8) return emptyResult3250("not_enough_fil_points")
        val supportPoints3250 = downsample3250(input3250.observedPolys3250.flatMap { it.pointsLocal }, input3250.maxSupportPoints3250)
        if (supportPoints3250.size < 8) return emptyResult3250("not_enough_support_points")

        val center3250 = bboxCenter3250(input3250.filLocal3250)
        val filForScore3250 = downsampleByStride3250(input3250.filLocal3250, input3250.maxFilSamples3250)

        if (!input3250.seedAccepted3250) {
            val seedOnly3250 = evalCandidate3250(input3250, supportPoints3250, center3250, filForScore3250, input3250.seedDx3250, input3250.seedDy3250, 0f)
            val seedResult3250 = toResult3250(seedOnly3250, input3250)
            return if (seedResult3250.accepted3250 || seedResult3250.partial3250) seedResult3250 else seedResult3250.copy(reason3250 = "seed_not_accepted")
        }

        var best3250: Candidate3250? = null
        val coarseMinDx3250 = (input3250.seedDx3250 - input3250.localSearchRadiusPx3250).toInt()
        val coarseMaxDx3250 = (input3250.seedDx3250 + input3250.localSearchRadiusPx3250).toInt()
        val coarseMinDy3250 = (input3250.seedDy3250 - input3250.localSearchRadiusPx3250).toInt()
        val coarseMaxDy3250 = (input3250.seedDy3250 + input3250.localSearchRadiusPx3250).toInt()

        for (dx3250 in coarseMinDx3250..coarseMaxDx3250 step input3250.localShiftStepPx3250) {
            for (dy3250 in coarseMinDy3250..coarseMaxDy3250 step input3250.localShiftStepPx3250) {
                var theta3250 = -input3250.maxThetaDeg3250
                while (theta3250 <= input3250.maxThetaDeg3250 + 1e-3f) {
                    val c3250 = evalCandidate3250(input3250, supportPoints3250, center3250, filForScore3250, dx3250.toFloat(), dy3250.toFloat(), theta3250)
                    if (best3250 == null || c3250.score3250 > best3250!!.score3250) best3250 = c3250
                    theta3250 += input3250.thetaStepDeg3250
                }
            }
        }

        val coarse3250 = best3250 ?: return emptyResult3250("not_enough_support_points")
        var fineBest3250 = coarse3250
        for (dx3250 in (coarse3250.dx3250.toInt() - 6)..(coarse3250.dx3250.toInt() + 6) step 2) {
            for (dy3250 in (coarse3250.dy3250.toInt() - 6)..(coarse3250.dy3250.toInt() + 6) step 2) {
                var theta3250 = coarse3250.thetaDeg3250 - 2f
                while (theta3250 <= coarse3250.thetaDeg3250 + 2f + 1e-3f) {
                    val c3250 = evalCandidate3250(input3250, supportPoints3250, center3250, filForScore3250, dx3250.toFloat(), dy3250.toFloat(), theta3250)
                    if (c3250.score3250 > fineBest3250.score3250) fineBest3250 = c3250
                    theta3250 += 0.5f
                }
            }
        }
        return toResult3250(fineBest3250, input3250)
    }

    private data class Candidate3250(val dx3250: Float, val dy3250: Float, val thetaDeg3250: Float, val score3250: Float, val samples3250: List<Sample3250>, val supportGlobal3250: Float, val supportTop3250: Float, val supportBottom3250: Float, val supportNasal3250: Float, val supportTemporal3250: Float, val medianDist3250: Float, val p90Dist3250: Float, val maxGapDeg3250: Float, val fitted3250: List<PointF>)

    private fun evalCandidate3250(input3250: Input3250, supportPoints3250: List<PointF>, center3250: PointF, filForScore3250: List<PointF>, dx3250: Float, dy3250: Float, thetaDeg3250: Float): Candidate3250 {
        val fittedFull3250 = input3250.filLocal3250.map { rotateShift3250(it, center3250, thetaDeg3250, dx3250, dy3250) }
        val fitted3250 = filForScore3250.map { rotateShift3250(it, center3250, thetaDeg3250, dx3250, dy3250) }
        val bbox3250 = bbox3250(fitted3250)
        val dists3250 = ArrayList<Float>(fitted3250.size)
        val samples3250 = ArrayList<Sample3250>(fitted3250.size)
        for (i in fitted3250.indices) {
            val pFit3250 = fitted3250[i]
            var minD3250 = Float.POSITIVE_INFINITY
            var nearest3250: PointF? = null
            supportPoints3250.forEach { s3250 ->
                val d3250 = dist3250(pFit3250, s3250)
                if (d3250 < minD3250) {
                    minD3250 = d3250
                    nearest3250 = s3250
                }
            }
            val sec3250 = sector3250(pFit3250, bbox3250, input3250.isLeftEyeInPhoto3250)
            val supported3250 = minD3250 <= input3250.hitDistPx3250
            dists3250 += minD3250
            samples3250 += Sample3250(filForScore3250[i], pFit3250, nearest3250, minD3250, sec3250, supported3250)
        }
        val supportGlobal3250 = fracSupported3250(samples3250)
        val supportTop3250 = fracSupported3250(samples3250.filter { it.sector3250 == "TOP" })
        val supportBottom3250 = fracSupported3250(samples3250.filter { it.sector3250 == "BOTTOM" })
        val supportNasal3250 = fracSupported3250(samples3250.filter { it.sector3250 == "NASAL" })
        val supportTemporal3250 = fracSupported3250(samples3250.filter { it.sector3250 == "TEMPORAL" })
        val med3250 = percentile3250(dists3250, 0.5f)
        val p903250 = percentile3250(dists3250, 0.9f)
        val maxGap3250 = maxGapDeg3250(fitted3250, samples3250)
        val score3250 = supportGlobal3250 * 0.35f + supportBottom3250 * 0.25f + supportNasal3250 * 0.15f + supportTemporal3250 * 0.15f + (1f - med3250 / 30f).coerceIn(0f, 1f) * 0.10f
        return Candidate3250(dx3250, dy3250, thetaDeg3250, score3250, samples3250, supportGlobal3250, supportTop3250, supportBottom3250, supportNasal3250, supportTemporal3250, med3250, p903250, maxGap3250, fittedFull3250)
    }

    private fun toResult3250(c3250: Candidate3250, input3250: Input3250): Result3250 {
        val accepted3250 = c3250.supportBottom3250 >= 0.25f && c3250.supportNasal3250 >= 0.20f && c3250.supportTemporal3250 >= 0.20f && c3250.supportGlobal3250 >= 0.35f && abs(c3250.thetaDeg3250) <= input3250.maxThetaDeg3250
        val partialVotes3250 = listOf(c3250.supportBottom3250 >= 0.20f, c3250.supportNasal3250 >= 0.18f, c3250.supportTemporal3250 >= 0.18f).count { it }
        val partial3250 = !accepted3250 && c3250.supportGlobal3250 >= 0.25f && partialVotes3250 >= 2
        val reason3250 = when {
            accepted3250 -> "ok"
            partial3250 -> "partial_support"
            c3250.supportBottom3250 < 0.25f -> "weak_bottom_support"
            c3250.supportNasal3250 < 0.20f -> "weak_nasal_support"
            c3250.supportTemporal3250 < 0.20f -> "weak_temporal_support"
            c3250.supportGlobal3250 < 0.35f -> "weak_global_support"
            else -> "weak_global_support"
        }
        return Result3250(c3250.dx3250, c3250.dy3250, c3250.thetaDeg3250, c3250.score3250, c3250.supportGlobal3250, c3250.supportTop3250, c3250.supportBottom3250, c3250.supportNasal3250, c3250.supportTemporal3250, c3250.medianDist3250, c3250.p90Dist3250, c3250.maxGapDeg3250, accepted3250, partial3250, reason3250, c3250.fitted3250, c3250.samples3250)
    }


    private fun downsample3250(points3250: List<PointF>, maxCount3250: Int): List<PointF> = downsampleByStride3250(points3250, maxCount3250)
    private fun downsampleByStride3250(points3250: List<PointF>, maxCount3250: Int): List<PointF> {
        if (maxCount3250 <= 0 || points3250.size <= maxCount3250) return points3250
        val step3250 = kotlin.math.ceil(points3250.size / maxCount3250.toFloat()).toInt().coerceAtLeast(1)
        val out3250 = ArrayList<PointF>((points3250.size / step3250) + 1)
        var i3250 = 0
        while (i3250 < points3250.size) { out3250 += points3250[i3250]; i3250 += step3250 }
        return out3250
    }

    private fun emptyResult3250(reason3250: String) = Result3250(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 999f, 999f, 360f, false, false, reason3250, emptyList(), emptyList())
    private fun rotateShift3250(p: PointF, c: PointF, thetaDeg: Float, dx: Float, dy: Float): PointF { val th = Math.toRadians(thetaDeg.toDouble()); val ct = cos(th).toFloat(); val st = sin(th).toFloat(); val x = p.x - c.x; val y = p.y - c.y; return PointF(c.x + (x * ct - y * st) + dx, c.y + (x * st + y * ct) + dy) }
    private fun bboxCenter3250(pts: List<PointF>): PointF { val b = bbox3250(pts); return PointF((b[0] + b[2]) * 0.5f, (b[1] + b[3]) * 0.5f) }
    private fun bbox3250(pts: List<PointF>): FloatArray { var l = Float.POSITIVE_INFINITY; var t = Float.POSITIVE_INFINITY; var r = Float.NEGATIVE_INFINITY; var b = Float.NEGATIVE_INFINITY; pts.forEach { if (it.x < l) l = it.x; if (it.y < t) t = it.y; if (it.x > r) r = it.x; if (it.y > b) b = it.y }; return floatArrayOf(l,t,r,b) }
    private fun dist3250(a: PointF, b: PointF): Float { val dx = a.x - b.x; val dy = a.y - b.y; return sqrt(dx * dx + dy * dy) }
    private fun fracSupported3250(samples3250: List<Sample3250>): Float = if (samples3250.isEmpty()) 0f else samples3250.count { it.supported3250 }.toFloat() / samples3250.size.toFloat()
    private fun percentile3250(values3250: List<Float>, p3250: Float): Float { if (values3250.isEmpty()) return 999f; val s = values3250.sorted(); val idx = ((s.size - 1) * p3250).toInt().coerceIn(0, s.size - 1); return s[idx] }
    private fun sector3250(p: PointF, b: FloatArray, isLeftEyeInPhoto3250: Boolean): String { val top = b[1]; val h = (b[3] - b[1]).coerceAtLeast(1f); if (p.y <= top + 0.35f * h) return "TOP"; if (p.y >= top + 0.65f * h) return "BOTTOM"; val midX = (b[0] + b[2]) * 0.5f; val right = p.x >= midX; return if (isLeftEyeInPhoto3250) if (right) "NASAL" else "TEMPORAL" else if (right) "TEMPORAL" else "NASAL" }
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
}

