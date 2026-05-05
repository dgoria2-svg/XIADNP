package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.hypot

object PupilFilStage3250 {

    private const val SUPPORT_DIST_MAX_PX_3250 = 35f
    private const val MIN_POINTS_3250 = 8
    private const val MIN_SPAN_PX_3250 = 6f
    private const val MIN_SUPPORT_POINTS_3250 = 24

    data class PupilFilInput3250(
        val eyeLabel3250: String,
        val rawPolylines3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val vetoMaskU83250: ByteArray?,
        val roiW3250: Int,
        val roiH3250: Int,
        val pupilLocal: PointF,
        val pupilGlobal: PointF,
        val filPolylineLocal3250: List<PointF>
    )

    data class PupilFilFit3250(
        val cleanPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val rejectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val centroidPupilFilXLocal3250: Float,
        val centroidPupilFilYLocal3250: Float,
        val centroidDxFromPupil3250: Float,
        val centroidDyFromPupil3250: Float,
        val centroidConfidence3250: Float,
        val centroidReason3250: String,
        val coverage: Float,
        val bottomSupport: Float,
        val lateralSupport: Float,
        val topSupport: Float,
        val medianDist: Float,
        val medianDistSupport3250: Float,
        val nearFilFrac3250: Float,
        val supportPoints3250: Int,
        val scoreFinal: Float
    )

    fun classifyRawPolylinesForPupilFil3250(
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        vetoMaskU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int,
        filPolylineLocal3250: List<PointF>
    ): Pair<List<EdgeMapPolylineDebug3250.Polyline3250>, List<EdgeMapPolylineDebug3250.Polyline3250>> {
        if (rawPolys3250.isEmpty()) return emptyList<EdgeMapPolylineDebug3250.Polyline3250>() to emptyList()
        if (filPolylineLocal3250.isEmpty()) return emptyList<EdgeMapPolylineDebug3250.Polyline3250>() to rawPolys3250

        val clean = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val rejected = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val canUseVeto = vetoMaskU83250 != null && vetoMaskU83250.size >= roiW3250 * roiH3250

        for (poly in rawPolys3250) {
            var vetoHits = 0
            var nearFilHits = 0
            var distSamples = ArrayList<Float>(poly.pointsLocal.size)
            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            var sumY = 0f
            for (p in poly.pointsLocal) {
                val x = p.x.toInt()
                val y = p.y.toInt()
                if (x !in 0 until roiW3250 || y !in 0 until roiH3250) continue
                if (canUseVeto && (vetoMaskU83250!![y * roiW3250 + x].toInt() and 0xFF) != 0) vetoHits++
                val d = minDistancePointToPolyline3250(p, filPolylineLocal3250)
                distSamples.add(d)
                if (d <= SUPPORT_DIST_MAX_PX_3250) nearFilHits++
                minX = minOf(minX, p.x)
                maxX = maxOf(maxX, p.x)
                minY = minOf(minY, p.y)
                maxY = maxOf(maxY, p.y)
                sumY += p.y
            }
            val pointCount = poly.pointCount.coerceAtLeast(1)
            val vetoRatio = vetoHits.toFloat() / pointCount
            val medianDistToFilPx = medianOf3250(distSamples)
            val nearFilFrac = nearFilHits.toFloat() / pointCount
            val spanX = if (minX.isFinite() && maxX.isFinite()) (maxX - minX) else 0f
            val spanY = if (minY.isFinite() && maxY.isFinite()) (maxY - minY) else 0f
            val yMean = if (pointCount > 0) sumY / pointCount else 0f
            val probableKind = when {
                nearFilFrac >= 0.60f -> "fil_aligned"
                spanX < MIN_SPAN_PX_3250 && spanY < MIN_SPAN_PX_3250 -> "tiny_blob"
                yMean > roiH3250 * 0.65f -> "inferior_noise"
                else -> "off_fil"
            }
            val accepted = vetoRatio <= 0.35f &&
                pointCount >= MIN_POINTS_3250 &&
                (spanX >= MIN_SPAN_PX_3250 || spanY >= MIN_SPAN_PX_3250) &&
                (medianDistToFilPx <= SUPPORT_DIST_MAX_PX_3250 || nearFilFrac >= 0.25f)

            @Suppress("UNUSED_VARIABLE")
            val debugTuple3250 = arrayOf(medianDistToFilPx, nearFilFrac, vetoRatio, pointCount.toFloat(), spanX, spanY, yMean)
            @Suppress("UNUSED_VARIABLE")
            val debugKind3250 = probableKind

            if (accepted) clean.add(poly) else rejected.add(poly)
        }
        return clean to rejected
    }

    fun runPupilFilMatch3250(input3250: PupilFilInput3250): PupilFilFit3250 {
        val (clean, rejected) = classifyRawPolylinesForPupilFil3250(
            rawPolys3250 = input3250.rawPolylines3250,
            vetoMaskU83250 = input3250.vetoMaskU83250,
            roiW3250 = input3250.roiW3250,
            roiH3250 = input3250.roiH3250,
            filPolylineLocal3250 = input3250.filPolylineLocal3250
        )

        val supportPoints = collectSupportPoints3250(clean, input3250.filPolylineLocal3250)
        val centroid = centroidFromPoints3250(supportPoints) ?: input3250.pupilLocal
        val dx = centroid.x - input3250.pupilLocal.x
        val dy = centroid.y - input3250.pupilLocal.y

        val medDist = medianDistanceToFil3250(centroid, input3250.filPolylineLocal3250)
        val medDistSupport = medianDistanceToFilPoints3250(supportPoints, input3250.filPolylineLocal3250)
        val nearFilFrac = if (clean.isEmpty()) 0f else supportPoints.size.toFloat() /
            clean.sumOf { it.pointCount }.coerceAtLeast(1)
        val cov = clean.size.toFloat() / input3250.rawPolylines3250.size.coerceAtLeast(1)
        val bottom = supportBand(clean, 0.60f, 1.0f)
        val lateral = lateralSupport(clean, input3250.pupilLocal)
        val top = supportBand(clean, 0.0f, 0.40f)
        val distPenalty = when {
            medDist > 120f -> 0.10f
            medDist > 80f -> 0.25f
            medDist > 55f -> 0.55f
            else -> 1f
        }
        val distScore = (1f - (medDist / 40f)).coerceIn(0f, 1f) * distPenalty
        val scoreBase = (0.15f * cov + 0.20f * bottom + 0.15f * lateral + 0.10f * top + 0.40f * distScore)
            .coerceIn(0f, 1f)
        val score = if (supportPoints.size < MIN_SUPPORT_POINTS_3250) (scoreBase * 0.25f).coerceIn(0f, 1f) else scoreBase

        val reason = when {
            clean.isEmpty() -> "no_clean_polylines"
            supportPoints.size < MIN_SUPPORT_POINTS_3250 -> "audit_v0_no_support_points"
            else -> "ok"
        }
        val confidence = if (reason == "ok") score else (score * 0.5f).coerceIn(0f, 0.35f)
        return PupilFilFit3250(
            cleanPolys3250 = clean,
            rejectedPolys3250 = rejected,
            centroidPupilFilXLocal3250 = centroid.x,
            centroidPupilFilYLocal3250 = centroid.y,
            centroidDxFromPupil3250 = dx,
            centroidDyFromPupil3250 = dy,
            centroidConfidence3250 = confidence,
            centroidReason3250 = reason,
            coverage = cov,
            bottomSupport = bottom,
            lateralSupport = lateral,
            topSupport = top,
            medianDist = medDist,
            medianDistSupport3250 = medDistSupport,
            nearFilFrac3250 = nearFilFrac,
            supportPoints3250 = supportPoints.size,
            scoreFinal = score
        )
    }

    private fun collectSupportPoints3250(polys: List<EdgeMapPolylineDebug3250.Polyline3250>, fil: List<PointF>): List<PointF> {
        if (polys.isEmpty() || fil.isEmpty()) return emptyList()
        val out = ArrayList<PointF>()
        for (poly in polys) {
            for (p in poly.pointsLocal) {
                if (minDistancePointToPolyline3250(p, fil) <= SUPPORT_DIST_MAX_PX_3250) out.add(p)
            }
        }
        return out
    }

    private fun centroidFromPoints3250(points: List<PointF>): PointF? {
        if (points.isEmpty()) return null
        var sx = 0f
        var sy = 0f
        for (p in points) {
            sx += p.x
            sy += p.y
        }
        return PointF(sx / points.size, sy / points.size)
    }

    private fun centroidFromPolys(polys: List<EdgeMapPolylineDebug3250.Polyline3250>): PointF? {
        var sx = 0f
        var sy = 0f
        var n = 0
        for (poly in polys) {
            for (p in poly.pointsLocal) {
                sx += p.x
                sy += p.y
                n++
            }
        }
        if (n == 0) return null
        return PointF(sx / n, sy / n)
    }

    private fun supportBand(polys: List<EdgeMapPolylineDebug3250.Polyline3250>, y0: Float, y1: Float): Float {
        if (polys.isEmpty()) return 0f
        var inBand = 0
        var total = 0
        for (poly in polys) {
            val ys = poly.pointsLocal.map { it.y }
            if (ys.isEmpty()) continue
            val minY = ys.minOrNull() ?: continue
            val maxY = ys.maxOrNull() ?: continue
            val lo = minY + (maxY - minY) * y0
            val hi = minY + (maxY - minY) * y1
            for (p in poly.pointsLocal) {
                total++
                if (p.y in lo..hi) inBand++
            }
        }
        return inBand.toFloat() / total.coerceAtLeast(1)
    }

    private fun lateralSupport(polys: List<EdgeMapPolylineDebug3250.Polyline3250>, pupil: PointF): Float {
        if (polys.isEmpty()) return 0f
        var left = 0
        var right = 0
        for (poly in polys) {
            for (p in poly.pointsLocal) {
                if (p.x <= pupil.x) left++ else right++
            }
        }
        val total = left + right
        if (total == 0) return 0f
        return (1f - abs(left - right).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    private fun medianDistanceToFil3250(c: PointF, fil: List<PointF>): Float {
        if (fil.isEmpty()) return 999f
        val d = fil.map { hypot(c.x - it.x, c.y - it.y) }.sorted()
        return d[d.size / 2]
    }

    private fun medianDistanceToFilPoints3250(points: List<PointF>, fil: List<PointF>): Float {
        if (points.isEmpty() || fil.isEmpty()) return 999f
        val d = points.map { minDistancePointToPolyline3250(it, fil) }.sorted()
        return d[d.size / 2]
    }

    private fun minDistancePointToPolyline3250(p: PointF, polyline: List<PointF>): Float {
        if (polyline.isEmpty()) return 999f
        var best = Float.POSITIVE_INFINITY
        for (q in polyline) {
            val d = hypot(p.x - q.x, p.y - q.y)
            if (d < best) best = d
        }
        return if (best.isFinite()) best else 999f
    }

    private fun medianOf3250(samples: List<Float>): Float {
        if (samples.isEmpty()) return 999f
        val s = samples.sorted()
        return s[s.size / 2]
    }
}
