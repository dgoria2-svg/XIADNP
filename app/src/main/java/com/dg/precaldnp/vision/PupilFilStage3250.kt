package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.hypot
import org.opencv.core.Rect

object PupilFilStage3250 {
    private const val SPLIT_GROW_RADIUS_3250 = 2
    private const val MIN_SEGMENT_POINTS_3250 = 6
    private const val MIN_SEGMENT_LENGTH_PX_3250 = 8f
    private const val SUPPORT_DIST_MAX_PX_3250 = 35f

    data class PupilFilInput3250(
        val eyeLabel3250: String,
        val rawPolylines3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val anatomyCurvesLocal3250: List<LandmarkPolylineVeto3250.AnatomyCurve3250>,
        val roiW3250: Int,
        val roiH3250: Int,
        val pupilLocal: PointF,
        val pupilGlobal: PointF,
        val filPolylineLocal3250: List<PointF>
    )

    data class PupilFilFit3250(
        val anatomyCleanSegments3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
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
        val scoreFinal: Float,
        val supportPointsLocal3250: List<PointF>
    )

    fun runPupilFilMatch3250(input3250: PupilFilInput3250): PupilFilFit3250 {
        val vetoResult = LandmarkPolylineVeto3250.filter3250(
            rawPolys3250 = input3250.rawPolylines3250,
            anatomyCurves3250 = input3250.anatomyCurvesLocal3250
        )

        val anatomyCleanSegments = vetoResult.keptPolys3250
        val clean = vetoResult.keptPolys3250
        val rejected = vetoResult.rejectedPolys3250
        val supportPoints = collectSupportPoints3250(clean, input3250.filPolylineLocal3250)
        val centroid = centroidFromPoints3250(supportPoints) ?: input3250.pupilLocal
        val dx = centroid.x - input3250.pupilLocal.x
        val dy = centroid.y - input3250.pupilLocal.y
        val medDist = medianDistancePointToFil3250(centroid, input3250.filPolylineLocal3250)
        val medDistSupport = medianDistanceSupportToFil3250(supportPoints, input3250.filPolylineLocal3250)
        val rawCount = input3250.rawPolylines3250.size.coerceAtLeast(1)
        val cleanPoints = clean.sumOf { it.pointCount }.coerceAtLeast(1)
        val nearFilFrac = supportPoints.size.toFloat() / cleanPoints.toFloat()
        val coverage = clean.size.toFloat() / rawCount.toFloat()
        val distScore = (1f - (medDistSupport / SUPPORT_DIST_MAX_PX_3250).coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val score = ((coverage * 0.35f) + (distScore * 0.65f)).coerceIn(0f, 1f)
        val reason = when {
            clean.isEmpty() -> "no_clean_segments"
            supportPoints.size < MIN_SEGMENT_POINTS_3250 -> "low_support"
            else -> "ok"
        }
        val confidence = if (reason == "ok") score else (score * 0.5f).coerceIn(0f, 0.35f)

        return PupilFilFit3250(
            anatomyCleanSegments3250 = anatomyCleanSegments,
            cleanPolys3250 = clean,
            rejectedPolys3250 = rejected,
            centroidPupilFilXLocal3250 = centroid.x,
            centroidPupilFilYLocal3250 = centroid.y,
            centroidDxFromPupil3250 = dx,
            centroidDyFromPupil3250 = dy,
            centroidConfidence3250 = confidence,
            centroidReason3250 = reason,
            coverage = coverage,
            bottomSupport = 0f,
            lateralSupport = 0f,
            topSupport = 0f,
            medianDist = medDist,
            medianDistSupport3250 = medDistSupport,
            nearFilFrac3250 = nearFilFrac,
            supportPoints3250 = supportPoints.size,
            scoreFinal = score,
            supportPointsLocal3250 = supportPoints
        )
    }

   

    private fun isPointInVetoWithGrow3250(
        p: PointF,
        mask: ByteArray,
        w: Int,
        h: Int,
        growRadius: Int
    ): Boolean {
        val cx = p.x.toInt()
        val cy = p.y.toInt()

        for (dy in -growRadius..growRadius) {
            for (dx in -growRadius..growRadius) {
                val x = cx + dx
                val y = cy + dy
                if (x !in 0 until w || y !in 0 until h) continue
                if ((mask[y * w + x].toInt() and 0xFF) != 0) return true
            }
        }

        return false
    }
fun splitPolylinesOutsideVeto3250(
    rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    vetoMaskU83250: ByteArray?,
    roiW3250: Int,
    roiH3250: Int
): List<EdgeMapPolylineDebug3250.Polyline3250> {
    if (rawPolys3250.isEmpty()) return emptyList()

    val canUseVeto = vetoMaskU83250 != null && vetoMaskU83250.size >= roiW3250 * roiH3250
    val out = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()

    for (poly in rawPolys3250) {
        val seg = ArrayList<PointF>()

        val baseLocal = poly.pointsLocal.firstOrNull()
        val baseGlobal = poly.pointsGlobal.firstOrNull()
        val globalDx = if (baseLocal != null && baseGlobal != null) baseGlobal.x - baseLocal.x else 0f
        val globalDy = if (baseLocal != null && baseGlobal != null) baseGlobal.y - baseLocal.y else 0f

        fun flushSegment() {
            if (seg.size < MIN_SEGMENT_POINTS_3250) {
                seg.clear()
                return
            }

            var len = 0f
            for (i in 1 until seg.size) {
                len += hypot(seg[i].x - seg[i - 1].x, seg[i].y - seg[i - 1].y)
            }

            if (len < MIN_SEGMENT_LENGTH_PX_3250) {
                seg.clear()
                return
            }

            val minX = seg.minOf { it.x }
            val minY = seg.minOf { it.y }
            val maxX = seg.maxOf { it.x }
            val maxY = seg.maxOf { it.y }

            val left = kotlin.math.floor(minX.toDouble()).toInt()
            val top = kotlin.math.floor(minY.toDouble()).toInt()
            val right = kotlin.math.ceil(maxX.toDouble()).toInt()
            val bottom = kotlin.math.ceil(maxY.toDouble()).toInt()

            val pointsLocal = seg.map { PointF(it.x, it.y) }
            val pointsGlobal = seg.map { PointF(it.x + globalDx, it.y + globalDy) }

            out.add(
                EdgeMapPolylineDebug3250.Polyline3250(
                    pointsLocal = pointsLocal,
                    pointsGlobal = pointsGlobal,
                    areaPx = 0.0,
                    perimeterPx = len.toDouble(),
                    bboxLocal = Rect(
                        left,
                        top,
                        (right - left + 1).coerceAtLeast(1),
                        (bottom - top + 1).coerceAtLeast(1)
                    ),
                    pointCount = pointsLocal.size
                )
            )

            seg.clear()
        }

        for (p in poly.pointsLocal) {
            val inVeto = canUseVeto && isPointInVetoWithGrow3250(
                p = p,
                mask = vetoMaskU83250!!,
                w = roiW3250,
                h = roiH3250,
                growRadius = SPLIT_GROW_RADIUS_3250
            )

            if (inVeto) {
                flushSegment()
            } else {
                seg.add(PointF(p.x, p.y))
            }
        }

        flushSegment()
    }

    return out
}
    private fun collectSupportPoints3250(
        polys: List<EdgeMapPolylineDebug3250.Polyline3250>,
        fil: List<PointF>
    ): List<PointF> {
        if (polys.isEmpty() || fil.isEmpty()) return emptyList()
        return polys
            .flatMap { it.pointsLocal }
            .filter { minDistancePointToPolyline3250(it, fil) <= SUPPORT_DIST_MAX_PX_3250 }
    }

    private fun centroidFromPoints3250(points: List<PointF>): PointF? {
        if (points.isEmpty()) return null
        return PointF(
            points.sumOf { it.x.toDouble() }.toFloat() / points.size,
            points.sumOf { it.y.toDouble() }.toFloat() / points.size
        )
    }

    private fun medianDistancePointToFil3250(c: PointF, fil: List<PointF>): Float {
        if (fil.isEmpty()) return 999f
        val d = fil.map { hypot(c.x - it.x, c.y - it.y) }.sorted()
        return d[d.size / 2]
    }

    private fun medianDistanceSupportToFil3250(points: List<PointF>, fil: List<PointF>): Float {
        if (points.isEmpty() || fil.isEmpty()) return 999f
        val d = points.map { minDistancePointToPolyline3250(it, fil) }.sorted()
        return d[d.size / 2]
    }

    private fun minDistancePointToPolyline3250(p: PointF, polyline: List<PointF>): Float {
        if (polyline.isEmpty()) return 999f
        var best = Float.POSITIVE_INFINITY
        for (q in polyline) {
            best = minOf(best, hypot(p.x - q.x, p.y - q.y))
        }
        return if (best.isFinite()) best else 999f
    }
}

