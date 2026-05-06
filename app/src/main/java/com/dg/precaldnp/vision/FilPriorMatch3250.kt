package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.roundToInt

object FilPriorMatch3250 {

    data class Input3250(
        val eyeLabel3250: String,
        val filPriorLocal3250: List<PointF>,
        val observedPolylines3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val roiW3250: Int,
        val roiH3250: Int,
        val searchRadiusPx3250: Int = 14,
        val acceptanceMinDelta3250: Float = 0.25f
    )

    data class Result3250(
        val dx3250: Float,
        val dy3250: Float,
        val scoreBefore3250: Float,
        val scoreAfter3250: Float,
        val accepted3250: Boolean,
        val filReanchoredLocal3250: List<PointF>
    )

    fun matchByTranslation3250(input3250: Input3250): Result3250 {
        val prior = input3250.filPriorLocal3250
        val evidencePts = input3250.observedPolylines3250.flatMap { it.pointsLocal }

        if (prior.size < 2 || evidencePts.isEmpty()) {
            return Result3250(
                dx3250 = 0f,
                dy3250 = 0f,
                scoreBefore3250 = 0f,
                scoreAfter3250 = 0f,
                accepted3250 = false,
                filReanchoredLocal3250 = prior
            )
        }

        val scoreBefore = score3250(prior, evidencePts, input3250.roiW3250, input3250.roiH3250)

        var bestDx = 0
        var bestDy = 0
        var bestScore = scoreBefore

        for (dy in -input3250.searchRadiusPx3250..input3250.searchRadiusPx3250) {
            for (dx in -input3250.searchRadiusPx3250..input3250.searchRadiusPx3250) {
                if (dx == 0 && dy == 0) continue
                val moved = translate3250(prior, dx.toFloat(), dy.toFloat())
                val candidate = score3250(moved, evidencePts, input3250.roiW3250, input3250.roiH3250)
                if (candidate > bestScore) {
                    bestScore = candidate
                    bestDx = dx
                    bestDy = dy
                }
            }
        }

        val delta = bestScore - scoreBefore
        val accepted = delta >= input3250.acceptanceMinDelta3250
        val outDx = if (accepted) bestDx.toFloat() else 0f
        val outDy = if (accepted) bestDy.toFloat() else 0f

        return Result3250(
            dx3250 = outDx,
            dy3250 = outDy,
            scoreBefore3250 = scoreBefore,
            scoreAfter3250 = if (accepted) bestScore else scoreBefore,
            accepted3250 = accepted,
            filReanchoredLocal3250 = if (accepted) translate3250(prior, outDx, outDy) else prior
        )
    }

    private fun score3250(
        fil: List<PointF>,
        evidencePts: List<PointF>,
        w3250: Int,
        h3250: Int
    ): Float {
        var acc = 0f
        var count = 0

        for (p in fil) {
            val x = p.x.roundToInt()
            val y = p.y.roundToInt()
            if (x !in 0 until w3250 || y !in 0 until h3250) continue

            val d2 = nearestD23250(p, evidencePts)
            val s = when {
                d2 <= 1f -> 1f
                d2 <= 9f -> 0.75f
                d2 <= 25f -> 0.40f
                d2 <= 49f -> 0.15f
                else -> 0f
            }
            acc += s
            count++
        }

        if (count <= 0) return 0f
        return acc / count.toFloat()
    }

    private fun nearestD23250(p: PointF, evidencePts: List<PointF>): Float {
        var best = Float.POSITIVE_INFINITY
        for (q in evidencePts) {
            val dx = p.x - q.x
            val dy = p.y - q.y
            val d2 = dx * dx + dy * dy
            if (d2 < best) best = d2
        }
        return best
    }

    private fun translate3250(src: List<PointF>, dx: Float, dy: Float): List<PointF> =
        src.map { PointF(it.x + dx, it.y + dy) }
}
