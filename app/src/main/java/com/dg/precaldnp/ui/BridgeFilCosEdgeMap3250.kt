package com.dg.precaldnp.ui

import android.graphics.PointF
import kotlin.math.*

/**
 * Bridge-only FIL-cosine-guided EdgeMap. Uses actual RGB Di Zenzo pre-NMS
 * scores, never draws or rasterizes a FIL curve as an observed edge.
 *
 * The reference FIL pose is a search hypothesis, NOT a physical scale source.
 * WorkMask is deliberately ignored here: it may omit the nasal bridge.
 * The ordinary, unmodified full-ROI EdgeMap remains available independently.
 */
internal object BridgeFilCosEdgeMap3250 {
    data class Result3250(
        val guided3250: ByteArray,
        val combined3250: ByteArray,
        val corridorPixels3250: Int,
        val orientationCompatible3250: Int,
        val nmsCandidates3250: Int,
        val guidedPixels3250: Int,
        val addedPixels3250: Int,
        val outsideWorkMaskAdded3250: Int,
        val radiusPx3250: Int
    )

    fun build3250(
        evidence3250: WorkMaskRgbEvidence3250.Evidence3250,
        sourceFils3250: List<List<PointF>>,
        nasalAnchors3250: List<PointF>,
        pose3250: WorkMaskPrecalGeometry3250.Pose3250,
        nominalPxPerMm3250: Float
    ): Result3250 {
        require(sourceFils3250.size == 2 && nasalAnchors3250.size == 2) {
            "BRIDGE_FIL_COS_TWO_EYES_REQUIRED"
        }
        val w = evidence3250.roi3250.width()
        val h = evidence3250.roi3250.height()
        val n = w * h
        val scores = evidence3250.preNmsScore3250
        require(scores.size == n && evidence3250.angles3250.size == n &&
            evidence3250.edges3250.size == n && evidence3250.mask3250.size == n) {
            "BRIDGE_FIL_COS_RGB_GRID_MISMATCH"
        }
        require(nominalPxPerMm3250.isFinite() && nominalPxPerMm3250 > 0f) {
            "BRIDGE_FIL_COS_INVALID_SEARCH_SCALE"
        }
        // Search corridor only. Does not calibrate the image.
        val radius = (3f * nominalPxPerMm3250).roundToInt().coerceIn(8, 24)
        val radiusSquared = radius.toFloat() * radius
        val bestDistSquared = FloatArray(n) { Float.POSITIVE_INFINITY }
        val normalX = FloatArray(n)
        val normalY = FloatArray(n)

        for (eye in 0..1) {
            val source = sourceFils3250[eye]
            require(source.size >= 16) { "BRIDGE_FIL_COS_MISSING_SOURCE_CONTOUR" }
            val points = source.map(pose3250::map)
            val anchor = pose3250.map(nasalAnchors3250[eye])
            val nearest = points.indices.minByOrNull { j ->
                val dx = points[j].x - anchor.x
                val dy = points[j].y - anchor.y
                dx * dx + dy * dy
            } ?: continue
            // Nasal contiguous arc, rather than all FIL edges (avoids pupil/eyebrow).
            val halfSpan = (points.size / 9).coerceIn(12, 90)
            for (step in -halfSpan until halfSpan) {
                val i = ((nearest + step) % points.size + points.size) % points.size
                val j = (i + 1) % points.size
                val a = points[i]
                val b = points[j]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val lenSquared = dx * dx + dy * dy
                if (lenSquared < .01f) continue
                val invLen = 1f / sqrt(lenSquared)
                val nx = -dy * invLen
                val ny = dx * invLen
                val l = floor(min(a.x, b.x) - radius).toInt().coerceAtLeast(1)
                val r = ceil(max(a.x, b.x) + radius).toInt().coerceAtMost(w - 2)
                val t = floor(min(a.y, b.y) - radius).toInt().coerceAtLeast(1)
                val bot = ceil(max(a.y, b.y) + radius).toInt().coerceAtMost(h - 2)
                if (l > r || t > bot) continue
                for (y in t..bot) for (x in l..r) {
                    val px = x - a.x
                    val py = y - a.y
                    val u = ((px * dx + py * dy) / lenSquared).coerceIn(0f, 1f)
                    val ex = a.x + u * dx
                    val ey = a.y + u * dy
                    val dX = x - ex
                    val dY = y - ey
                    val d2 = dX * dX + dY * dY
                    val at = y * w + x
                    if (d2 <= radiusSquared && d2 < bestDistSquared[at]) {
                        bestDistSquared[at] = d2
                        normalX[at] = nx
                        normalY[at] = ny
                    }
                }
            }
        }

        // Angle is Di Zenzo gradient normal, not FIL tangent. Compare normals.
        // A 55-degree tolerance uses the same cos threshold as the original
        // oriented hysteresis, now relative to the FIL's local curvature.
        val cosMin = .5735764
        val compatible = BooleanArray(n)
        var corridorCount = 0
        var compatibleCount = 0
        for (i in 0 until n) {
            if (!bestDistSquared[i].isFinite()) continue
            corridorCount++
            val theta = Math.toRadians(evidence3250.angles3250[i].toDouble())
            val cosine = abs(cos(theta) * normalX[i] + sin(theta) * normalY[i])
            if (cosine >= cosMin) {
                compatible[i] = true
                compatibleCount++
            }
        }

        // FIL-guided nonmaximum suppression on REAL pre-NMS RGB scores.
        // No synthetic white pixels; the FIL is only the expected direction.
        val guidedNms = FloatArray(n)
        var nmsCount = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (!compatible[i] || scores[i] < 40f) continue
            val stepX = normalX[i].roundToInt()
            val stepY = normalY[i].roundToInt()
            if (stepX == 0 && stepY == 0) continue
            val delta = stepY * w + stepX
            val v = scores[i]
            if (v > 0f && v >= scores[i - delta] && v >= scores[i + delta]) {
                guidedNms[i] = v
                nmsCount++
            }
        }

        // Same strong/weak thresholds and 8-connected angular continuity as
        // the supplied Python (85/40, minimum six pixels).
        val visited = BooleanArray(n)
        val out = ByteArray(n)
        val queue = IntArray(n)
        for (seed in 0 until n) {
            if (visited[seed] || guidedNms[seed] < 85f) continue
            var used = 1
            var cursor = 0
            queue[0] = seed
            visited[seed] = true
            while (cursor < used) {
                val at = queue[cursor++]
                val py = at / w
                val px = at % w
                val a = Math.toRadians(evidence3250.angles3250[at].toDouble())
                for (oy in -1..1) for (ox in -1..1) {
                    if (oy == 0 && ox == 0) continue
                    val xx = px + ox
                    val yy = py + oy
                    if (xx !in 0 until w || yy !in 0 until h) continue
                    val next = yy * w + xx
                    if (visited[next] || guidedNms[next] < 40f) continue
                    val b = Math.toRadians(evidence3250.angles3250[next].toDouble())
                    if (abs(cos(a - b)) < cosMin) continue
                    visited[next] = true
                    queue[used++] = next
                }
            }
            if (used >= 6) for (k in 0 until used) out[queue[k]] = 255.toByte()
        }

        val combined = evidence3250.edges3250.copyOf()
        var guidedCount = 0
        var added = 0
        var outside = 0
        for (i in 0 until n) {
            if (out[i].toInt() == 0) continue
            guidedCount++
            if (combined[i].toInt() == 0) {
                added++
                if (evidence3250.mask3250[i].toInt() == 0) outside++
                combined[i] = 255.toByte()
            }
        }
        return Result3250(out, combined, corridorCount, compatibleCount,
            nmsCount, guidedCount, added, outside, radius)
    }
}
