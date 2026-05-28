package com.dg.precaldnp.vision

import android.graphics.PointF
import android.util.Log
import org.opencv.core.Rect
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

object PostFusionAnatomyPolylineVeto3250 {
    private const val TAG = "PostFusionAnatomyVeto3250"
    private const val ANATOMY_MARGIN_PX_3250 = 3.5f
    private const val MAX_TANGENT_ANGLE_DIFF_DEG_3250 = 28f
    private const val MAX_BRIDGE_GAP_PX_3250 = 10f
    private const val MAX_CORRIDOR_DIST_PX_3250 = 12f
    private const val MIN_SAFE_NEIGHBOR_LEN_PX_3250 = 14f
    private const val TAG_ONLY_3250 = true

    data class Result3250(
        val polylines3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val beforePolys3250: Int,
        val afterPolys3250: Int,
        val removedPts3250: Int,
        val keptPts3250: Int,
        val splitPolys3250: Int
    )

    fun apply3250(
        side3250: String,
        polylines3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        anatomyPolysLocal3250: List<List<PointF>>,
        filPtsLocal3250: List<PointF>
    ): Result3250 {
        if (polylines3250.isEmpty() || anatomyPolysLocal3250.isEmpty()) {
            val pts3250 = polylines3250.sumOf { it.pointsLocal.size }
            Log.d(
                TAG,
                "POST_FUSION_ANATOMY_VETO3250 side=$side3250 beforePolys=${polylines3250.size} afterPolys=${polylines3250.size} " +
                    "removedPts=0 keptPts=$pts3250 splitPolys=0"
            )
            return Result3250(polylines3250, polylines3250.size, polylines3250.size, 0, pts3250, 0)
        }
        if (TAG_ONLY_3250) {
            var suspectRuns3250 = 0
            var suspectPts3250 = 0
            var keptThroughAnatomy3250 = 0
            var rejectedTangentMismatch3250 = 0
            val pts3250 = polylines3250.sumOf { it.pointsLocal.size }

            polylines3250.forEachIndexed { polyId3250, poly3250 ->
                val runs3250 = buildRuns3250(poly3250.pointsLocal, anatomyPolysLocal3250)
                runs3250.forEachIndexed { runIdx3250, run3250 ->
                    if (!run3250.suspect3250) return@forEachIndexed

                    suspectRuns3250++
                    suspectPts3250 += run3250.end3250 - run3250.start3250 + 1

                    val decision3250 = classifySuspectRun3250(
                        poly3250 = poly3250,
                        runs3250 = runs3250,
                        runIndex3250 = runIdx3250,
                        filPtsLocal3250 = filPtsLocal3250
                    )

                    if (decision3250.keep3250) {
                        keptThroughAnatomy3250++
                    } else {
                        rejectedTangentMismatch3250++
                    }

                    Log.d(
                        TAG,
                        "ANATOMY_TANGENT_VETO3250 side=$side3250 polyId=$polyId3250 runId=$runIdx3250 suspect=true kept=true " +
                                "mode=TAG_ONLY decisionWouldKeep=${decision3250.keep3250} reasonWouldBe=${decision3250.reason3250} " +
                                "anglePrev=${fmt13250(decision3250.anglePrev3250)} angleNext=${fmt13250(decision3250.angleNext3250)} " +
                                "angleFil=${fmt13250(decision3250.angleFil3250)} gapPrev=${fmt13250(decision3250.gapPrev3250)} " +
                                "gapNext=${fmt13250(decision3250.gapNext3250)} corridorDist=${fmt13250(decision3250.corridorDist3250)}"
                    )
                }
            }

            Log.d(
                TAG,
                "POST_FUSION_ANATOMY_VETO3250 side=$side3250 mode=TAG_ONLY beforePolys=${polylines3250.size} afterPolys=${polylines3250.size} " +
                        "suspectRuns=$suspectRuns3250 keptThroughAnatomy=$keptThroughAnatomy3250 rejectedTangentMismatch=$rejectedTangentMismatch3250 " +
                        "suspectPts=$suspectPts3250 removedPts=0 keptPts=$pts3250 splitPolys=0"
            )

            return Result3250(
                polylines3250 = polylines3250,
                beforePolys3250 = polylines3250.size,
                afterPolys3250 = polylines3250.size,
                removedPts3250 = 0,
                keptPts3250 = pts3250,
                splitPolys3250 = 0
            )
        }
        val out3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        var removedPts3250 = 0
        var keptPts3250 = 0
        var splitPolys3250 = 0
        var suspectRuns3250 = 0
        var keptThroughAnatomy3250 = 0
        var rejectedTangentMismatch3250 = 0

        polylines3250.forEachIndexed { polyId3250, poly3250 ->
            val localRun3250 = ArrayList<PointF>()
            val globalRun3250 = ArrayList<PointF>()
            var hadSplit3250 = false

            fun flushRun3250() {
                val length3250 = arcLength3250(localRun3250)
                if (localRun3250.size >= 5 && length3250 >= 14f && continuity3250(localRun3250) >= 0.18f) {
                    out3250 += toPolyline3250(localRun3250, globalRun3250)
                    keptPts3250 += localRun3250.size
                }
                localRun3250.clear()
                globalRun3250.clear()
            }

            val runs3250 = buildRuns3250(poly3250.pointsLocal, anatomyPolysLocal3250)
            runs3250.forEachIndexed { runIdx3250, run3250 ->
                if (!run3250.suspect3250) {
                    for (i3250 in run3250.start3250..run3250.end3250) {
                        localRun3250 += poly3250.pointsLocal[i3250]
                        globalRun3250 += poly3250.pointsGlobal.getOrNull(i3250) ?: poly3250.pointsLocal[i3250]
                    }
                    return@forEachIndexed
                }
                suspectRuns3250++
                val decision3250 = classifySuspectRun3250(
                    poly3250 = poly3250,
                    runs3250 = runs3250,
                    runIndex3250 = runIdx3250,
                    filPtsLocal3250 = filPtsLocal3250
                )
                Log.d(
                    TAG,
                    "ANATOMY_TANGENT_VETO3250 side=$side3250 polyId=$polyId3250 runId=$runIdx3250 suspect=true kept=${decision3250.keep3250} " +
                        "reason=${decision3250.reason3250} anglePrev=${fmt13250(decision3250.anglePrev3250)} angleNext=${fmt13250(decision3250.angleNext3250)} " +
                        "angleFil=${fmt13250(decision3250.angleFil3250)} gapPrev=${fmt13250(decision3250.gapPrev3250)} " +
                        "gapNext=${fmt13250(decision3250.gapNext3250)} corridorDist=${fmt13250(decision3250.corridorDist3250)}"
                )
                if (decision3250.keep3250) {
                    keptThroughAnatomy3250++
                    for (i3250 in run3250.start3250..run3250.end3250) {
                        localRun3250 += poly3250.pointsLocal[i3250]
                        globalRun3250 += poly3250.pointsGlobal.getOrNull(i3250) ?: poly3250.pointsLocal[i3250]
                    }
                } else {
                    rejectedTangentMismatch3250++
                    removedPts3250 += run3250.end3250 - run3250.start3250 + 1
                    if (localRun3250.isNotEmpty()) {
                        hadSplit3250 = true
                        flushRun3250()
                    }
                }
            }
            flushRun3250()
            if (hadSplit3250) splitPolys3250++
        }

        Log.d(
            TAG,
            "POST_FUSION_ANATOMY_VETO3250 side=$side3250 beforePolys=${polylines3250.size} afterPolys=${out3250.size} " +
                "suspectRuns=$suspectRuns3250 keptThroughAnatomy=$keptThroughAnatomy3250 rejectedTangentMismatch=$rejectedTangentMismatch3250 " +
                "removedPts=$removedPts3250 keptPts=$keptPts3250 splitPolys=$splitPolys3250"
        )
        return Result3250(out3250, polylines3250.size, out3250.size, removedPts3250, keptPts3250, splitPolys3250)
    }

    private fun isAnatomyPoint3250(p3250: PointF, anatomyPolys3250: List<List<PointF>>): Boolean {
        return anatomyPolys3250.any { poly3250 ->
            poly3250.size >= 3 &&
                (pointInPoly3250(p3250, poly3250) || distanceToPolyline3250(p3250, poly3250) <= ANATOMY_MARGIN_PX_3250)
        }
    }

    private data class Run3250(val start3250: Int, val end3250: Int, val suspect3250: Boolean)

    private data class TangentDecision3250(
        val keep3250: Boolean,
        val reason3250: String,
        val anglePrev3250: Float,
        val angleNext3250: Float,
        val angleFil3250: Float,
        val gapPrev3250: Float,
        val gapNext3250: Float,
        val corridorDist3250: Float
    )

    private fun buildRuns3250(points3250: List<PointF>, anatomyPolys3250: List<List<PointF>>): List<Run3250> {
        if (points3250.isEmpty()) return emptyList()
        val out3250 = ArrayList<Run3250>()
        var start3250 = 0
        var suspect3250 = isAnatomyPoint3250(points3250.first(), anatomyPolys3250)
        for (i3250 in 1 until points3250.size) {
            val s3250 = isAnatomyPoint3250(points3250[i3250], anatomyPolys3250)
            if (s3250 != suspect3250) {
                out3250 += Run3250(start3250, i3250 - 1, suspect3250)
                start3250 = i3250
                suspect3250 = s3250
            }
        }
        out3250 += Run3250(start3250, points3250.lastIndex, suspect3250)
        return out3250
    }

    private fun classifySuspectRun3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        runs3250: List<Run3250>,
        runIndex3250: Int,
        filPtsLocal3250: List<PointF>
    ): TangentDecision3250 {
        val run3250 = runs3250[runIndex3250]
        val pts3250 = poly3250.pointsLocal.subList(run3250.start3250, run3250.end3250 + 1)
        val prev3250 = previousSafeRun3250(runs3250, runIndex3250)
        val next3250 = nextSafeRun3250(runs3250, runIndex3250)
        val prevPts3250 = prev3250?.let { poly3250.pointsLocal.subList(it.start3250, it.end3250 + 1) }.orEmpty()
        val nextPts3250 = next3250?.let { poly3250.pointsLocal.subList(it.start3250, it.end3250 + 1) }.orEmpty()
        val runAngle3250 = tangentAngle3250(pts3250)
        val anglePrev3250 = prev3250?.let { angleDiff3250(runAngle3250, tangentAngle3250(prevPts3250)) } ?: 999f
        val angleNext3250 = next3250?.let { angleDiff3250(runAngle3250, tangentAngle3250(nextPts3250)) } ?: 999f
        val filAngle3250 = tangentAngle3250(nearestFilWindow3250(centerPoint3250(pts3250), filPtsLocal3250))
        val angleFil3250 = angleDiff3250(runAngle3250, filAngle3250)
        val gapPrev3250 = prev3250?.let { dist3250(poly3250.pointsLocal[it.end3250], poly3250.pointsLocal[run3250.start3250]) } ?: 999f
        val gapNext3250 = next3250?.let { dist3250(poly3250.pointsLocal[run3250.end3250], poly3250.pointsLocal[it.start3250]) } ?: 999f
        val corridorDist3250 = pts3250.minOfOrNull { nearestFilDist3250(it, filPtsLocal3250) } ?: Float.POSITIVE_INFINITY
        val prevLen3250 = arcLength3250(prevPts3250)
        val nextLen3250 = arcLength3250(nextPts3250)
        val hasSafeNeighbor3250 = prevLen3250 >= MIN_SAFE_NEIGHBOR_LEN_PX_3250 || nextLen3250 >= MIN_SAFE_NEIGHBOR_LEN_PX_3250
        val tangentNeighborOk3250 =
            (anglePrev3250 <= MAX_TANGENT_ANGLE_DIFF_DEG_3250 && gapPrev3250 <= MAX_BRIDGE_GAP_PX_3250) ||
                (angleNext3250 <= MAX_TANGENT_ANGLE_DIFF_DEG_3250 && gapNext3250 <= MAX_BRIDGE_GAP_PX_3250)
        val tangentFilOk3250 = angleFil3250 <= MAX_TANGENT_ANGLE_DIFF_DEG_3250
        val corridorOk3250 = corridorDist3250 <= MAX_CORRIDOR_DIST_PX_3250
        val topLike3250 = filPtsLocal3250.isNotEmpty() && centerPoint3250(pts3250).y < (bbox3250(filPtsLocal3250)?.let { it.top + it.height() * 0.38f } ?: Float.NEGATIVE_INFINITY)
        val keep3250 = if (topLike3250) {
            corridorOk3250 && tangentFilOk3250 && tangentNeighborOk3250 && hasSafeNeighbor3250
        } else {
            corridorOk3250 && tangentFilOk3250 && (tangentNeighborOk3250 || !hasSafeNeighbor3250)
        }
        val reason3250 = when {
            keep3250 -> "RIM_THROUGH_ANATOMY"
            !corridorOk3250 -> "REJECT_ANATOMY_TANGENT_MISMATCH:far_corridor"
            !tangentFilOk3250 -> "REJECT_ANATOMY_TANGENT_MISMATCH:fil_tangent"
            !tangentNeighborOk3250 -> "REJECT_ANATOMY_TANGENT_MISMATCH:neighbor_break"
            else -> "REJECT_ANATOMY_TANGENT_MISMATCH"
        }
        return TangentDecision3250(keep3250, reason3250, anglePrev3250, angleNext3250, angleFil3250, gapPrev3250, gapNext3250, corridorDist3250)
    }

    private fun previousSafeRun3250(runs3250: List<Run3250>, idx3250: Int): Run3250? {
        for (i3250 in idx3250 - 1 downTo 0) if (!runs3250[i3250].suspect3250) return runs3250[i3250]
        return null
    }

    private fun nextSafeRun3250(runs3250: List<Run3250>, idx3250: Int): Run3250? {
        for (i3250 in idx3250 + 1 until runs3250.size) if (!runs3250[i3250].suspect3250) return runs3250[i3250]
        return null
    }

    private fun toPolyline3250(local3250: List<PointF>, global3250: List<PointF>): EdgeMapPolylineDebug3250.Polyline3250 {
        val box3250 = bbox3250(local3250)
        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal = local3250.toList(),
            pointsGlobal = global3250.toList(),
            areaPx = 0.0,
            perimeterPx = arcLength3250(local3250).toDouble(),
            bboxLocal = Rect(
                (box3250?.left ?: 0f).roundToInt(),
                (box3250?.top ?: 0f).roundToInt(),
                max(1, (box3250?.width() ?: 1f).roundToInt()),
                max(1, (box3250?.height() ?: 1f).roundToInt())
            ),
            pointCount = local3250.size
        )
    }

    private fun pointInPoly3250(p3250: PointF, poly3250: List<PointF>): Boolean {
        var inside3250 = false
        var j3250 = poly3250.lastIndex
        for (i3250 in poly3250.indices) {
            val pi3250 = poly3250[i3250]
            val pj3250 = poly3250[j3250]
            if ((pi3250.y > p3250.y) != (pj3250.y > p3250.y)) {
                val x3250 = (pj3250.x - pi3250.x) * (p3250.y - pi3250.y) / ((pj3250.y - pi3250.y).takeIf { it != 0f } ?: 1e-6f) + pi3250.x
                if (p3250.x < x3250) inside3250 = !inside3250
            }
            j3250 = i3250
        }
        return inside3250
    }

    private fun nearestFilDist3250(p3250: PointF, filPts3250: List<PointF>): Float {
        if (filPts3250.isEmpty()) return Float.POSITIVE_INFINITY
        var best3250 = Float.POSITIVE_INFINITY
        val step3250 = max(1, filPts3250.size / 160)
        var i3250 = 0
        while (i3250 < filPts3250.size) {
            val d3250 = dist3250(p3250, filPts3250[i3250])
            if (d3250 < best3250) best3250 = d3250
            i3250 += step3250
        }
        return best3250
    }

    private fun nearestFilWindow3250(p3250: PointF, filPts3250: List<PointF>): List<PointF> {
        if (filPts3250.size < 3) return filPts3250
        var bestIdx3250 = 0
        var best3250 = Float.POSITIVE_INFINITY
        filPts3250.forEachIndexed { idx3250, f3250 ->
            val d3250 = dist3250(p3250, f3250)
            if (d3250 < best3250) {
                best3250 = d3250
                bestIdx3250 = idx3250
            }
        }
        val out3250 = ArrayList<PointF>()
        for (offset3250 in -4..4) {
            val idx3250 = (bestIdx3250 + offset3250).floorMod3250(filPts3250.size)
            out3250 += filPts3250[idx3250]
        }
        return out3250
    }

    private fun distanceToPolyline3250(p3250: PointF, poly3250: List<PointF>): Float {
        var best3250 = Float.POSITIVE_INFINITY
        for (i3250 in 1 until poly3250.size) {
            val d3250 = distancePointSegment3250(p3250, poly3250[i3250 - 1], poly3250[i3250])
            if (d3250 < best3250) best3250 = d3250
        }
        return best3250
    }

    private fun distancePointSegment3250(p3250: PointF, a3250: PointF, b3250: PointF): Float {
        val vx3250 = b3250.x - a3250.x
        val vy3250 = b3250.y - a3250.y
        val len23250 = vx3250 * vx3250 + vy3250 * vy3250
        if (len23250 <= 1e-6f) return dist3250(p3250, a3250)
        val t3250 = (((p3250.x - a3250.x) * vx3250 + (p3250.y - a3250.y) * vy3250) / len23250).coerceIn(0f, 1f)
        return dist3250(p3250, PointF(a3250.x + vx3250 * t3250, a3250.y + vy3250 * t3250))
    }

    private fun bbox3250(points3250: List<PointF>): android.graphics.RectF? {
        if (points3250.isEmpty()) return null
        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY
        points3250.forEach {
            minX3250 = kotlin.math.min(minX3250, it.x)
            minY3250 = kotlin.math.min(minY3250, it.y)
            maxX3250 = max(maxX3250, it.x)
            maxY3250 = max(maxY3250, it.y)
        }
        return android.graphics.RectF(minX3250, minY3250, maxX3250, maxY3250)
    }

    private fun centerPoint3250(points3250: List<PointF>): PointF {
        if (points3250.isEmpty()) return PointF(0f, 0f)
        return PointF(
            points3250.sumOf { it.x.toDouble() }.toFloat() / points3250.size.toFloat(),
            points3250.sumOf { it.y.toDouble() }.toFloat() / points3250.size.toFloat()
        )
    }

    private fun tangentAngle3250(points3250: List<PointF>): Float {
        if (points3250.size < 2) return 0f
        val n3250 = points3250.size
        val a3250 = points3250[(n3250 * 0.18f).toInt().coerceIn(0, n3250 - 1)]
        val b3250 = points3250[(n3250 * 0.82f).toInt().coerceIn(0, n3250 - 1)]
        return Math.toDegrees(atan2((b3250.y - a3250.y).toDouble(), (b3250.x - a3250.x).toDouble())).toFloat()
    }

    private fun angleDiff3250(a3250: Float, b3250: Float): Float {
        var d3250 = abs(a3250 - b3250) % 180f
        if (d3250 > 90f) d3250 = 180f - d3250
        return d3250
    }

    private fun Int.floorMod3250(mod3250: Int): Int {
        val r3250 = this % mod3250
        return if (r3250 < 0) r3250 + mod3250 else r3250
    }

    private fun continuity3250(points3250: List<PointF>): Float {
        if (points3250.size < 2) return 0f
        val len3250 = arcLength3250(points3250).coerceAtLeast(1f)
        val direct3250 = dist3250(points3250.first(), points3250.last())
        return (direct3250 / len3250).coerceIn(0f, 1f)
    }

    private fun arcLength3250(points3250: List<PointF>): Float {
        var sum3250 = 0f
        for (i3250 in 1 until points3250.size) sum3250 += dist3250(points3250[i3250 - 1], points3250[i3250])
        return sum3250
    }

    private fun dist3250(a3250: PointF, b3250: PointF): Float = hypot(a3250.x - b3250.x, a3250.y - b3250.y)

    private fun fmt13250(v3250: Float): String = String.format(java.util.Locale.US, "%.1f", v3250)

}
