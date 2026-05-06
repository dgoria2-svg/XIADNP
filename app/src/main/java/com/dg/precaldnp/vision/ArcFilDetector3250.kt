package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.atan2
import kotlin.math.hypot

object ArcFilDetector3250 {
    data class ArcFilInput3250(
        val cleanPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val supportPoints3250: List<PointF>,
        val filPolylineLocal3250: List<PointF>,
        val pupilLocal3250: PointF,
        val pxPerMmSeed3250: Float
    )

    data class ArcFilResult3250(
        val coverage3250: Float,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val supportDistribution3250: String,
        val dx3250: Float,
        val dy3250: Float,
        val scale3250: Float,
        val rotation3250: Float,
        val score3250: Float,
        val valid3250: Boolean,
        val reason3250: String,
        val supportCentroid3250: PointF?
    )

    fun evaluate3250(input3250: ArcFilInput3250): ArcFilResult3250 {
        val fil = input3250.filPolylineLocal3250
        val support = input3250.supportPoints3250

        if (fil.size < 2 || support.size < 6) {
            return ArcFilResult3250(
                coverage3250 = 0f,
                medianDist3250 = 999f,
                p90Dist3250 = 999f,
                supportDistribution3250 = "none",
                dx3250 = 0f,
                dy3250 = 0f,
                scale3250 = input3250.pxPerMmSeed3250,
                rotation3250 = 0f,
                score3250 = 0f,
                valid3250 = false,
                reason3250 = "insufficient_points",
                supportCentroid3250 = null
            )
        }

        val dists = fil.map { p ->
            support.minOf { q -> hypot(p.x - q.x, p.y - q.y) }
        }.sorted()

        val coverage = dists.count { it <= 12f }.toFloat() / dists.size.toFloat()
        val median = dists[dists.size / 2]
        val p90 = dists[(dists.lastIndex * 0.9f).toInt().coerceIn(0, dists.lastIndex)]
        val supportCentroid = centroid3250(support)
        val filCentroid = centroid3250(fil)
        val dx = supportCentroid.x - filCentroid.x
        val dy = supportCentroid.y - filCentroid.y
        val rotation = estimateRotation3250(support)
        val distribution = supportDistribution3250(support, input3250.pupilLocal3250)
        val score = (
            coverage * 0.50f +
                (1f - (median / 30f).coerceIn(0f, 1f)) * 0.30f +
                (1f - (p90 / 45f).coerceIn(0f, 1f)) * 0.20f
            ).coerceIn(0f, 1f)

        return ArcFilResult3250(
            coverage3250 = coverage,
            medianDist3250 = median,
            p90Dist3250 = p90,
            supportDistribution3250 = distribution,
            dx3250 = dx,
            dy3250 = dy,
            scale3250 = input3250.pxPerMmSeed3250,
            rotation3250 = rotation,
            score3250 = score,
            valid3250 = true,
            reason3250 = "ok",
            supportCentroid3250 = supportCentroid
        )
    }

    private fun centroid3250(points: List<PointF>): PointF {
        return PointF(
            points.sumOf { it.x.toDouble() }.toFloat() / points.size.toFloat(),
            points.sumOf { it.y.toDouble() }.toFloat() / points.size.toFloat()
        )
    }

    private fun estimateRotation3250(points: List<PointF>): Float {
        if (points.size < 10) return 0f
        val first = points.first()
        val last = points.last()
        return atan2(last.y - first.y, last.x - first.x)
    }

    private fun supportDistribution3250(points: List<PointF>, pupil: PointF): String {
        var left = 0
        var right = 0
        for (p in points) {
            if (p.x < pupil.x) left++ else right++
        }
        return "L=$left,R=$right"
    }
}
