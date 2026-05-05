package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.hypot

object PupilFilStage3250 {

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
        val scoreFinal: Float
    )

    fun classifyRawPolylinesForPupilFil3250(
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        vetoMaskU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int
    ): Pair<List<EdgeMapPolylineDebug3250.Polyline3250>, List<EdgeMapPolylineDebug3250.Polyline3250>> {
        if (rawPolys3250.isEmpty()) return emptyList<EdgeMapPolylineDebug3250.Polyline3250>() to emptyList()
        if (vetoMaskU83250 == null || vetoMaskU83250.size < roiW3250 * roiH3250) return rawPolys3250 to emptyList()

        val clean = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val rejected = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()

        for (poly in rawPolys3250) {
            var vetoHits = 0
            for (p in poly.pointsLocal) {
                val x = p.x.toInt()
                val y = p.y.toInt()
                if (x !in 0 until roiW3250 || y !in 0 until roiH3250) continue
                if ((vetoMaskU83250[y * roiW3250 + x].toInt() and 0xFF) != 0) vetoHits++
            }
            val vetoRatio = vetoHits.toFloat() / poly.pointCount.coerceAtLeast(1)
            if (vetoRatio <= 0.35f) clean.add(poly) else rejected.add(poly)
        }
        return clean to rejected
    }

    fun runPupilFilMatch3250(input3250: PupilFilInput3250): PupilFilFit3250 {
        val (clean, rejected) = classifyRawPolylinesForPupilFil3250(
            rawPolys3250 = input3250.rawPolylines3250,
            vetoMaskU83250 = input3250.vetoMaskU83250,
            roiW3250 = input3250.roiW3250,
            roiH3250 = input3250.roiH3250
        )

        val centroid = centroidFromPolys(clean) ?: input3250.pupilLocal
        val dx = centroid.x - input3250.pupilLocal.x
        val dy = centroid.y - input3250.pupilLocal.y

        val medDist = medianDistanceToFil3250(centroid, input3250.filPolylineLocal3250)
        val cov = clean.size.toFloat() / input3250.rawPolylines3250.size.coerceAtLeast(1)
        val bottom = supportBand(clean, 0.60f, 1.0f)
        val lateral = lateralSupport(clean, input3250.pupilLocal)
        val top = supportBand(clean, 0.0f, 0.40f)
        val distScore = (1f - (medDist / 48f)).coerceIn(0f, 1f)
        val score = (0.30f * cov + 0.20f * bottom + 0.20f * lateral + 0.10f * top + 0.20f * distScore)
            .coerceIn(0f, 1f)

        val reason = if (clean.isEmpty()) "no_clean_polylines" else "ok"
        return PupilFilFit3250(
            cleanPolys3250 = clean,
            rejectedPolys3250 = rejected,
            centroidPupilFilXLocal3250 = centroid.x,
            centroidPupilFilYLocal3250 = centroid.y,
            centroidDxFromPupil3250 = dx,
            centroidDyFromPupil3250 = dy,
            centroidConfidence3250 = score,
            centroidReason3250 = reason,
            coverage = cov,
            bottomSupport = bottom,
            lateralSupport = lateral,
            topSupport = top,
            medianDist = medDist,
            scoreFinal = score
        )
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
}
