package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

object ObservedHoleBuilder3250 {
    private const val TAG = "ObservedHoleBuilder3250"

    enum class AroState3250 {
        SEMANTIC_ARO_INNER_CONFIRMED,
        SEMANTIC_ARO_OUTER_CONFIRMED,
        SEMANTIC_ARO_OBSERVED,
        INTERIOR_REJECTED,
        OUTSIDE_REJECTED,
        UNKNOWN_REJECTED
    }

    data class ContinuityGroup3250(
        val id3250: Int,
        val polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val bbox3250: RectF?,
        val connectedLength3250: Float,
        val horizontalCoverage3250: Float,
        val verticalCoverage3250: Float,
        val dominantAngleDeg3250: Float
    )

    data class Result3250(
        val observedArcPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val strongInnerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val scaleAuthorityPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val continuityGroups3250: List<ContinuityGroup3250>,
        val connectedArcs3250: Int,
        val inferredLoop3250: Boolean,
        val hasHorizontalArc3250: Boolean,
        val hasVerticalArc3250: Boolean,
        val hasWidthAuthority3250: Boolean,
        val hasHeightAuthority3250: Boolean,
        val connectedLength3250: Float,
        val horizontalCoverage3250: Float,
        val verticalCoverage3250: Float,
        val observedWidthPx3250: Float,
        val observedHeightPx3250: Float,
        val bboxDebugOnly3250: RectF?,
        val strongInnerCount3250: Int,
        val observedCount3250: Int,
        val rejectedCount3250: Int,
        val source3250: String = "SEMANTIC_POLYLINE_CONTINUITY"
    )

    fun build3250(
        eyeLabel3250: DnpEyeLabel3250,
        semanticAroPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        rejectedPolys3250: Int,
        roiW3250: Int,
        roiH3250: Int,
        expectedFilBox3250: RectF?
    ): Result3250 {
        val observedPolys3250 = semanticAroPolys3250.filter { isObservedArcPolyline3250(it, roiW3250, roiH3250) }
        val groups3250 = continuityGroups3250(observedPolys3250, roiW3250, roiH3250)
        val bbox3250 = bboxOf3250(observedPolys3250.flatMap { it.pointsLocal })
        val expectedW3250 = expectedFilBox3250?.width()?.takeIf { it.isFinite() && it > 1f }
        val expectedH3250 = expectedFilBox3250?.height()?.takeIf { it.isFinite() && it > 1f }
        val connectedLength3250 = groups3250.sumOf { it.connectedLength3250.toDouble() }.toFloat()
        val observedWidthPx3250 = bbox3250?.width()?.takeIf { it.isFinite() } ?: Float.NaN
        val observedHeightPx3250 = bbox3250?.height()?.takeIf { it.isFinite() } ?: Float.NaN
        val horizontalCoverage3250 = groups3250.maxOfOrNull { it.horizontalCoverage3250 } ?: 0f
        val verticalCoverage3250 = groups3250.maxOfOrNull { it.verticalCoverage3250 } ?: 0f
        val hasHorizontalArc3250 = horizontalCoverage3250 >= 0.26f ||
            observedWidthPx3250.isFinite() && observedWidthPx3250 >= max(32f, roiW3250 * 0.28f)
        val hasVerticalArc3250 = verticalCoverage3250 >= 0.22f ||
            observedHeightPx3250.isFinite() && observedHeightPx3250 >= max(24f, roiH3250 * 0.18f)
        val broadWidth3250 = observedWidthPx3250.isFinite() &&
            observedWidthPx3250 >= max(36f, (expectedW3250 ?: roiW3250.toFloat()) * 0.42f) &&
            observedWidthPx3250 <= max(48f, roiW3250 * 1.02f)
        val coherentLength3250 = connectedLength3250 >= max(55f, min(roiW3250, roiH3250) * 0.22f)
        val hasWidthAuthority3250 = broadWidth3250 && coherentLength3250 && hasVerticalArc3250
        val hasHeightAuthority3250 = hasHorizontalArc3250 &&
            observedHeightPx3250.isFinite() &&
            observedHeightPx3250 >= max(22f, (expectedH3250 ?: roiH3250.toFloat()) * 0.25f)
        val inferredLoop3250 = hasHorizontalArc3250 && hasVerticalArc3250 && groups3250.isNotEmpty()
        val scaleAuthorityPolys3250 = if (hasWidthAuthority3250) observedPolys3250 else emptyList()
        val strongInnerPolys3250 = observedPolys3250.filter { poly3250 ->
            val b3250 = bboxOf3250(poly3250.pointsLocal) ?: return@filter false
            val arc3250 = arcLength3250(poly3250.pointsLocal)
            arc3250 >= max(30f, min(roiW3250, roiH3250) * 0.10f) &&
                expectedFilBox3250?.let { rectsOverlapEnough3250(b3250, it) } != false
        }
        val result3250 = Result3250(
            observedArcPolys3250 = observedPolys3250,
            strongInnerPolys3250 = strongInnerPolys3250,
            scaleAuthorityPolys3250 = scaleAuthorityPolys3250,
            continuityGroups3250 = groups3250,
            connectedArcs3250 = groups3250.size,
            inferredLoop3250 = inferredLoop3250,
            hasHorizontalArc3250 = hasHorizontalArc3250,
            hasVerticalArc3250 = hasVerticalArc3250,
            hasWidthAuthority3250 = hasWidthAuthority3250,
            hasHeightAuthority3250 = hasHeightAuthority3250,
            connectedLength3250 = connectedLength3250,
            horizontalCoverage3250 = horizontalCoverage3250,
            verticalCoverage3250 = verticalCoverage3250,
            observedWidthPx3250 = observedWidthPx3250,
            observedHeightPx3250 = observedHeightPx3250,
            bboxDebugOnly3250 = bbox3250,
            strongInnerCount3250 = strongInnerPolys3250.size,
            observedCount3250 = observedPolys3250.size,
            rejectedCount3250 = rejectedPolys3250 + (semanticAroPolys3250.size - observedPolys3250.size).coerceAtLeast(0)
        )
        logResult3250(eyeLabel3250, result3250)
        return result3250
    }

    private fun logResult3250(eyeLabel3250: DnpEyeLabel3250, result3250: Result3250) {
        val side3250 = eyeLabel3250.wireName3250
        result3250.continuityGroups3250.forEach { group3250 ->
            Log.d(
                TAG,
                "OBSERVED_ARC_GROUP3250[$side3250] id=${group3250.id3250} polys=${group3250.polys3250.size} " +
                    "connectedLength=${fmt13250(group3250.connectedLength3250)} " +
                    "horizontalCoverage=${fmt33250(group3250.horizontalCoverage3250)} " +
                    "verticalCoverage=${fmt33250(group3250.verticalCoverage3250)} " +
                    "dominantAngleDeg=${fmt13250(group3250.dominantAngleDeg3250)} bbox=${formatRectF3250(group3250.bbox3250)}"
            )
        }
        Log.d(
            TAG,
            "OBSERVED_HOLE_CONTINUITY3250[$side3250] continuityGroups=${result3250.continuityGroups3250.size} " +
                "connectedLength=${fmt13250(result3250.connectedLength3250)} " +
                "horizontalCoverage=${fmt33250(result3250.horizontalCoverage3250)} " +
                "verticalCoverage=${fmt33250(result3250.verticalCoverage3250)} " +
                "widthAuthority=${result3250.hasWidthAuthority3250} heightAuthority=${result3250.hasHeightAuthority3250} " +
                "strongInnerCount=${result3250.strongInnerCount3250} observedCount=${result3250.observedCount3250} " +
                "rejectedCount=${result3250.rejectedCount3250} inferredLoop=${result3250.inferredLoop3250} " +
                "bboxDebugOnly=${formatRectF3250(result3250.bboxDebugOnly3250)}"
        )
        Log.d(
            TAG,
            "SCALE_AUTHORITY_FROM_CONTINUITY3250[$side3250] continuityGroups=${result3250.continuityGroups3250.size} " +
                "connectedLength=${fmt13250(result3250.connectedLength3250)} " +
                "horizontalCoverage=${fmt33250(result3250.horizontalCoverage3250)} " +
                "verticalCoverage=${fmt33250(result3250.verticalCoverage3250)} " +
                "widthAuthority=${result3250.hasWidthAuthority3250} heightAuthority=${result3250.hasHeightAuthority3250} " +
                "strongInnerCount=${result3250.strongInnerCount3250} observedCount=${result3250.observedCount3250} " +
                "rejectedCount=${result3250.rejectedCount3250} observedWidth=${fmt13250(result3250.observedWidthPx3250)} " +
                "observedHeight=${fmt13250(result3250.observedHeightPx3250)}"
        )
    }

    private fun continuityGroups3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        roiW3250: Int,
        roiH3250: Int
    ): List<ContinuityGroup3250> {
        if (polys3250.isEmpty()) return emptyList()
        val parent3250 = IntArray(polys3250.size) { it }
        fun find3250(i3250: Int): Int {
            var x3250 = i3250
            while (parent3250[x3250] != x3250) {
                parent3250[x3250] = parent3250[parent3250[x3250]]
                x3250 = parent3250[x3250]
            }
            return x3250
        }
        fun union3250(a3250: Int, b3250: Int) {
            val ra3250 = find3250(a3250)
            val rb3250 = find3250(b3250)
            if (ra3250 != rb3250) parent3250[rb3250] = ra3250
        }
        val gapPx3250 = max(9f, min(roiW3250, roiH3250) * 0.035f)
        val features3250 = polys3250.map { poly3250 -> endpointFeature3250(poly3250) }
        for (i3250 in polys3250.indices) {
            for (j3250 in i3250 + 1 until polys3250.size) {
                if (canMerge3250(features3250[i3250], features3250[j3250], gapPx3250)) {
                    union3250(i3250, j3250)
                }
            }
        }
        return polys3250.indices
            .groupBy { find3250(it) }
            .values
            .mapIndexed { groupId3250, ids3250 ->
                val groupPolys3250 = ids3250.map { polys3250[it] }
                val pts3250 = groupPolys3250.flatMap { it.pointsLocal }
                val bbox3250 = bboxOf3250(pts3250)
                val length3250 = groupPolys3250.sumOf { arcLength3250(it.pointsLocal).toDouble() }.toFloat()
                val spanX3250 = bbox3250?.width()?.coerceAtLeast(0f) ?: 0f
                val spanY3250 = bbox3250?.height()?.coerceAtLeast(0f) ?: 0f
                ContinuityGroup3250(
                    id3250 = groupId3250,
                    polys3250 = groupPolys3250,
                    bbox3250 = bbox3250,
                    connectedLength3250 = length3250,
                    horizontalCoverage3250 = (spanX3250 / roiW3250.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
                    verticalCoverage3250 = (spanY3250 / roiH3250.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
                    dominantAngleDeg3250 = dominantAngle3250(groupPolys3250)
                )
            }
            .sortedByDescending { it.connectedLength3250 }
    }

    private data class EndpointFeature3250(
        val first3250: PointF?,
        val last3250: PointF?,
        val startTangentDeg3250: Float,
        val endTangentDeg3250: Float,
        val dominantDeg3250: Float
    )

    private fun endpointFeature3250(poly3250: EdgeMapPolylineDebug3250.Polyline3250): EndpointFeature3250 {
        val pts3250 = poly3250.pointsLocal
        val first3250 = pts3250.firstOrNull()
        val last3250 = pts3250.lastOrNull()
        val startTangent3250 = tangentDeg3250(pts3250.take(min(6, pts3250.size)))
        val endTangent3250 = tangentDeg3250(pts3250.takeLast(min(6, pts3250.size)))
        return EndpointFeature3250(
            first3250 = first3250,
            last3250 = last3250,
            startTangentDeg3250 = startTangent3250,
            endTangentDeg3250 = endTangent3250,
            dominantDeg3250 = tangentDeg3250(pts3250)
        )
    }

    private fun canMerge3250(a3250: EndpointFeature3250, b3250: EndpointFeature3250, gapPx3250: Float): Boolean {
        val pairs3250 = listOf(
            a3250.first3250 to (b3250.first3250 to angleDiff3250(a3250.startTangentDeg3250, b3250.startTangentDeg3250)),
            a3250.first3250 to (b3250.last3250 to angleDiff3250(a3250.startTangentDeg3250, b3250.endTangentDeg3250)),
            a3250.last3250 to (b3250.first3250 to angleDiff3250(a3250.endTangentDeg3250, b3250.startTangentDeg3250)),
            a3250.last3250 to (b3250.last3250 to angleDiff3250(a3250.endTangentDeg3250, b3250.endTangentDeg3250))
        )
        val sameOrientation3250 = angleDiff3250(a3250.dominantDeg3250, b3250.dominantDeg3250) <= 45f
        return pairs3250.any { (aPoint3250, bAndAngle3250) ->
            val bPoint3250 = bAndAngle3250.first
            val angle3250 = bAndAngle3250.second
            aPoint3250 != null &&
                bPoint3250 != null &&
                distance3250(aPoint3250, bPoint3250) <= gapPx3250 &&
                (angle3250 <= 62f || sameOrientation3250)
        }
    }

    private fun isObservedArcPolyline3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        roiW3250: Int,
        roiH3250: Int
    ): Boolean {
        val pts3250 = poly3250.pointsLocal
        if (pts3250.size < 5) return false
        val bbox3250 = bboxOf3250(pts3250) ?: return false
        val arc3250 = arcLength3250(pts3250)
        val roiShort3250 = min(roiW3250, roiH3250).coerceAtLeast(1).toFloat()
        val span3250 = max(bbox3250.width(), bbox3250.height())
        val tiny3250 = arc3250 < max(10f, roiShort3250 * 0.030f) || span3250 < max(6f, roiShort3250 * 0.020f)
        val wholeRoiTouch3250 = (bbox3250.left <= 1f || bbox3250.right >= roiW3250 - 2f) &&
            (bbox3250.width() > roiW3250 * 0.82f || bbox3250.height() > roiH3250 * 0.82f)
        return !tiny3250 && !wholeRoiTouch3250
    }

    private fun dominantAngle3250(polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>): Float =
        tangentDeg3250(polys3250.flatMap { it.pointsLocal })

    private fun tangentDeg3250(pts3250: List<PointF>): Float {
        if (pts3250.size < 2) return 0f
        val first3250 = pts3250.first()
        val last3250 = pts3250.last()
        var deg3250 = Math.toDegrees(atan2((last3250.y - first3250.y).toDouble(), (last3250.x - first3250.x).toDouble())).toFloat()
        while (deg3250 < 0f) deg3250 += 180f
        while (deg3250 >= 180f) deg3250 -= 180f
        return deg3250
    }

    private fun angleDiff3250(a3250: Float, b3250: Float): Float {
        val d3250 = abs(a3250 - b3250) % 180f
        return min(d3250, 180f - d3250)
    }

    private fun arcLength3250(pts3250: List<PointF>): Float {
        var acc3250 = 0f
        for (i3250 in 1 until pts3250.size) {
            acc3250 += distance3250(pts3250[i3250 - 1], pts3250[i3250])
        }
        return acc3250
    }

    private fun distance3250(a3250: PointF, b3250: PointF): Float =
        hypot(a3250.x - b3250.x, a3250.y - b3250.y)

    private fun rectsOverlapEnough3250(a3250: RectF, b3250: RectF): Boolean =
        a3250.left <= b3250.right && a3250.right >= b3250.left && a3250.top <= b3250.bottom && a3250.bottom >= b3250.top

    private fun bboxOf3250(points3250: List<PointF>): RectF? {
        if (points3250.isEmpty()) return null
        var left3250 = Float.POSITIVE_INFINITY
        var top3250 = Float.POSITIVE_INFINITY
        var right3250 = Float.NEGATIVE_INFINITY
        var bottom3250 = Float.NEGATIVE_INFINITY
        points3250.forEach { p3250 ->
            left3250 = min(left3250, p3250.x)
            top3250 = min(top3250, p3250.y)
            right3250 = max(right3250, p3250.x)
            bottom3250 = max(bottom3250, p3250.y)
        }
        return if (right3250 >= left3250 && bottom3250 >= top3250) RectF(left3250, top3250, right3250, bottom3250) else null
    }

    private fun formatRectF3250(r3250: RectF?): String =
        if (r3250 == null) "{null}" else "{l=%.1f,t=%.1f,r=%.1f,b=%.1f,w=%.1f,h=%.1f}".format(
            Locale.US,
            r3250.left,
            r3250.top,
            r3250.right,
            r3250.bottom,
            r3250.width(),
            r3250.height()
        )

    private fun fmt13250(v3250: Float): String = String.format(Locale.US, "%.1f", v3250)

    private fun fmt33250(v3250: Float): String = String.format(Locale.US, "%.3f", v3250)
}
