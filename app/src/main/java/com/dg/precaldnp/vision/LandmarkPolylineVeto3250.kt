package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

object LandmarkPolylineVeto3250 {

    private const val ANATOMY_NEAR_PX_3250 = 2.0f
    private const val MIN_NEAR_FRAC_3250 = 0.55f
    private const val MIN_ALIGNED_FRAC_3250 = 0.60f
    private const val MIN_LONG_RUN_FRAC_3250 = 0.35f
    private const val MIN_LONG_RUN_PX_3250 = 12f
    private const val TANGENT_DOT_MIN_3250 = 0.90f

    data class AnatomyCurve3250(
        val kind3250: String,
        val pointsLocal3250: List<PointF>
    )

    data class Result3250(
        val keptPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val rejectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    )

    fun filter3250(
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        anatomyCurves3250: List<AnatomyCurve3250>
    ): Result3250 {
        if (rawPolys3250.isEmpty()) {
            return Result3250(emptyList(), emptyList())
        }

        val curves3250 = anatomyCurves3250.filter { it.pointsLocal3250.size >= 2 }

        if (curves3250.isEmpty()) {
            return Result3250(rawPolys3250, emptyList())
        }

        val kept3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>(rawPolys3250.size)
        val rejected3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()

        for (poly3250 in rawPolys3250) {
            if (shouldReject3250(poly3250, curves3250)) {
                rejected3250 += poly3250
            } else {
                kept3250 += poly3250
            }
        }

        return Result3250(
            keptPolys3250 = kept3250,
            rejectedPolys3250 = rejected3250
        )
    }

    private fun shouldReject3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        curves3250: List<AnatomyCurve3250>
    ): Boolean {
        val pts3250 = poly3250.pointsLocal

        if (pts3250.size < 2) {
            return false
        }

        for (curve3250 in curves3250) {
            if (matchesAnatomyCurve3250(pts3250, curve3250.pointsLocal3250)) {
                return true
            }
        }

        return false
    }

    private fun matchesAnatomyCurve3250(
        polyPts3250: List<PointF>,
        anatomyPts3250: List<PointF>
    ): Boolean {
        var nearCount3250 = 0
        var alignedNearCount3250 = 0

        var currentRunPts3250 = 0
        var bestRunPts3250 = 0

        var currentRunLen3250 = 0f
        var bestRunLen3250 = 0f

        for (i3250 in polyPts3250.indices) {
            val p3250 = polyPts3250[i3250]
            val nearest3250 = nearestCurveSample3250(p3250, anatomyPts3250)

            val isNear3250 = nearest3250.distPx3250 <= ANATOMY_NEAR_PX_3250
            val isAligned3250 =
                isNear3250 && isTangentAligned3250(polyPts3250, i3250, nearest3250.tangent3250)

            if (isNear3250) {
                nearCount3250++

                if (isAligned3250) {
                    alignedNearCount3250++
                }

                currentRunPts3250++

                if (i3250 > 0) {
                    val prev3250 = polyPts3250[i3250 - 1]
                    currentRunLen3250 += hypot(
                        p3250.x - prev3250.x,
                        p3250.y - prev3250.y
                    )
                }
            } else {
                if (currentRunPts3250 > bestRunPts3250) {
                    bestRunPts3250 = currentRunPts3250
                }

                if (currentRunLen3250 > bestRunLen3250) {
                    bestRunLen3250 = currentRunLen3250
                }

                currentRunPts3250 = 0
                currentRunLen3250 = 0f
            }
        }

        if (currentRunPts3250 > bestRunPts3250) {
            bestRunPts3250 = currentRunPts3250
        }

        if (currentRunLen3250 > bestRunLen3250) {
            bestRunLen3250 = currentRunLen3250
        }

        val total3250 = polyPts3250.size.coerceAtLeast(1)
        val nearFrac3250 = nearCount3250.toFloat() / total3250.toFloat()
        val alignedFrac3250 =
            if (nearCount3250 == 0) 0f else alignedNearCount3250.toFloat() / nearCount3250.toFloat()
        val runFrac3250 = bestRunPts3250.toFloat() / total3250.toFloat()

        return nearFrac3250 >= MIN_NEAR_FRAC_3250 &&
            alignedFrac3250 >= MIN_ALIGNED_FRAC_3250 &&
            runFrac3250 >= MIN_LONG_RUN_FRAC_3250 &&
            bestRunLen3250 >= MIN_LONG_RUN_PX_3250
    }

    private data class CurveSample3250(
        val distPx3250: Float,
        val tangent3250: PointF
    )

    private fun nearestCurveSample3250(
        p3250: PointF,
        curve3250: List<PointF>
    ): CurveSample3250 {
        var bestDist3250 = Float.POSITIVE_INFINITY
        var bestTangent3250 = PointF(1f, 0f)

        for (i3250 in 0 until curve3250.lastIndex) {
            val a3250 = curve3250[i3250]
            val b3250 = curve3250[i3250 + 1]

            val dx3250 = b3250.x - a3250.x
            val dy3250 = b3250.y - a3250.y
            val len23250 = dx3250 * dx3250 + dy3250 * dy3250

            if (len23250 <= 1e-6f) {
                continue
            }

            val t3250 = (((p3250.x - a3250.x) * dx3250 + (p3250.y - a3250.y) * dy3250) / len23250)
                .coerceIn(0f, 1f)

            val qx3250 = a3250.x + t3250 * dx3250
            val qy3250 = a3250.y + t3250 * dy3250

            val d3250 = hypot(p3250.x - qx3250, p3250.y - qy3250)

            if (d3250 < bestDist3250) {
                bestDist3250 = d3250

                val inv3250 = 1f / sqrt(len23250)
                bestTangent3250 = PointF(
                    dx3250 * inv3250,
                    dy3250 * inv3250
                )
            }
        }

        return CurveSample3250(
            distPx3250 = if (bestDist3250.isFinite()) bestDist3250 else 999f,
            tangent3250 = bestTangent3250
        )
    }

    private fun isTangentAligned3250(
        polyPts3250: List<PointF>,
        idx3250: Int,
        anatomyTangent3250: PointF
    ): Boolean {
        val prev3250 = polyPts3250.getOrNull((idx3250 - 1).coerceAtLeast(0)) ?: return false
        val next3250 = polyPts3250.getOrNull((idx3250 + 1).coerceAtMost(polyPts3250.lastIndex)) ?: return false

        val dx3250 = next3250.x - prev3250.x
        val dy3250 = next3250.y - prev3250.y
        val len3250 = hypot(dx3250, dy3250)

        if (len3250 <= 1e-6f) {
            return false
        }

        val tx3250 = dx3250 / len3250
        val ty3250 = dy3250 / len3250
        val dot3250 = abs(tx3250 * anatomyTangent3250.x + ty3250 * anatomyTangent3250.y)

        return dot3250 >= TANGENT_DOT_MIN_3250
    }
}
