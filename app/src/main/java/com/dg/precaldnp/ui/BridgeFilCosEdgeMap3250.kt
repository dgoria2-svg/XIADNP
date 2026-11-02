package com.dg.precaldnp.ui

import android.graphics.PointF
import kotlin.math.*

/**
 * FIL-curvature-guided RGB EdgeMap. The source FIL describes the complete
 * contour of each rim, including smooth arcs and angular vertices. It supplies
 * an expected normal and expected turning angle, not synthetic RGB evidence.
 *
 * Global Di Zenzo evidence is retained unchanged. WorkMask is never a gate.
 * The projected pose is a search hypothesis, not a calibrated metric scale.
 */
internal object BridgeFilCosEdgeMap3250 {
    data class Vertex3250(
        val eyeIndex3250: Int,
        val x3250: Float,
        val y3250: Float,
        val turnDeg3250: Float,
        val interiorDeg3250: Float
    )

    data class Result3250(
        val guided3250: ByteArray,
        val combined3250: ByteArray,
        val corridorPixels3250: Int,
        val orientationCompatible3250: Int,
        val nmsCandidates3250: Int,
        val guidedPixels3250: Int,
        val addedPixels3250: Int,
        val outsideWorkMaskAdded3250: Int,
        val radiusPx3250: Int,
        val vertices3250: List<Vertex3250>
    )

    fun build3250(
        evidence3250: WorkMaskRgbEvidence3250.Evidence3250,
        sourceFils3250: List<List<PointF>>,
        nasalAnchors3250: List<PointF>,
        pose3250: WorkMaskPrecalGeometry3250.Pose3250,
        nominalPxPerMm3250: Float
    ): Result3250 {
        require(sourceFils3250.size == 2 && nasalAnchors3250.size == 2) {
            "FIL_CURVE_COS_TWO_EYES_REQUIRED"
        }
        val w = evidence3250.roi3250.width()
        val h = evidence3250.roi3250.height()
        val n = w * h
        val scores = evidence3250.preNmsScore3250
        require(scores.size == n && evidence3250.angles3250.size == n &&
            evidence3250.edges3250.size == n && evidence3250.mask3250.size == n) {
            "FIL_CURVE_COS_RGB_GRID_MISMATCH"
        }
        require(nominalPxPerMm3250.isFinite() && nominalPxPerMm3250 > 0f) {
            "FIL_CURVE_COS_INVALID_SEARCH_SCALE"
        }
        // Same corridor as the initial experiment. It defines where to
        // examine original RGB responses; it does not define observed edges.
        val radius = (3f * nominalPxPerMm3250).roundToInt().coerceIn(8, 24)
        val radiusSquared = radius.toFloat() * radius
        val nearestD2 = FloatArray(n) { Float.POSITIVE_INFINITY }
        val normalX = FloatArray(n)
        val normalY = FloatArray(n)
        val vertices = ArrayList<Vertex3250>()

        for (eye in 0..1) {
            val points = sourceFils3250[eye].map(pose3250::map)
            require(points.size >= 16) { "FIL_CURVE_COS_MISSING_CONTOUR" }
            val count = points.size

            // Estimate turning on an approximately 2mm neighborhood rather
            // than on one pixel-sized segment. A round rim has distributed
            // curvature; a squarer rim has concentrated peaks at its corners.
            var length = 0.0
            for (i in 0 until count) {
                val a = points[i]
                val b = points[(i + 1) % count]
                length += hypot((b.x-a.x).toDouble(), (b.y-a.y).toDouble())
            }
            val meanStep = (length / count).coerceAtLeast(.1)
            val halfSpan = (nominalPxPerMm3250 * 2.0 / meanStep)
                .roundToInt().coerceIn(2, max(2, count / 16))
            val turn = FloatArray(count)
            for (i in 0 until count) {
                val prev = points[(i - halfSpan + count) % count]
                val cur = points[i]
                val next = points[(i + halfSpan) % count]
                val ax = cur.x - prev.x
                val ay = cur.y - prev.y
                val bx = next.x - cur.x
                val by = next.y - cur.y
                val an = hypot(ax.toDouble(), ay.toDouble())
                val bn = hypot(bx.toDouble(), by.toDouble())
                if (an < .01 || bn < .01) continue
                val dot = ((ax * bx + ay * by) / (an * bn)).coerceIn(-1.0, 1.0)
                turn[i] = Math.toDegrees(acos(dot)).toFloat()
            }

            // Log actual FIL vertices, not inferred RGB corner locations.
            // Nonmaximum suppression avoids reporting one corner many times.
            val ranked = turn.indices.sortedByDescending { turn[it] }
            val selected = ArrayList<Int>()
            for (i in ranked) {
                if (turn[i] < 30f) break
                if (selected.any { k ->
                        val cyclicDistance = min(abs(k-i), count-abs(k-i))
                        cyclicDistance <= halfSpan
                    }) continue
                selected.add(i)
                vertices.add(Vertex3250(eye, points[i].x, points[i].y,
                    turn[i], 180f - turn[i]))
                if (selected.size >= 12) break
            }

            // All FIL segments, not just a nasal subset. Corners retain
            // separate normals on either arm; no smoothing across a vertex.
            for (i in 0 until count) {
                val a = points[i]
                val b = points[(i + 1) % count]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val len2 = dx * dx + dy * dy
                if (len2 < .01f) continue
                val invLen = 1f / sqrt(len2)
                val nx = -dy * invLen
                val ny = dx * invLen
                val left = floor(min(a.x, b.x) - radius).toInt().coerceAtLeast(1)
                val right = ceil(max(a.x, b.x) + radius).toInt().coerceAtMost(w - 2)
                val top = floor(min(a.y, b.y) - radius).toInt().coerceAtLeast(1)
                val bottom = ceil(max(a.y, b.y) + radius).toInt().coerceAtMost(h - 2)
                if (left > right || top > bottom) continue
                for (y in top..bottom) for (x in left..right) {
                    val vx = x - a.x
                    val vy = y - a.y
                    val u = ((vx * dx + vy * dy) / len2).coerceIn(0f, 1f)
                    val ex = a.x + u * dx
                    val ey = a.y + u * dy
                    val dX = x - ex
                    val dY = y - ey
                    val d2 = dX * dX + dY * dY
                    val at = y * w + x
                    if (d2 <= radiusSquared && d2 < nearestD2[at]) {
                        nearestD2[at] = d2
                        normalX[at] = nx
                        normalY[at] = ny
                    }
                }
            }
        }

        // Di Zenzo orientation is a gradient NORMAL, while the FIL derivative
        // is a TANGENT. Compare the RGB normal with the FIL segment normal.
        val cosMin = .5735764 // original 55-degree compatibility
        val compatible = BooleanArray(n)
        var corridor = 0
        var compatibleCount = 0
        for (i in 0 until n) {
            if (!nearestD2[i].isFinite()) continue
            corridor++
            val a = Math.toRadians(evidence3250.angles3250[i].toDouble())
            if (abs(cos(a) * normalX[i] + sin(a) * normalY[i]) >= cosMin) {
                compatible[i] = true
                compatibleCount++
            }
        }

        // Real RGB responses, NMS along the local FIL normal.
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
            if (v > 0f && v >= scores[i-delta] && v >= scores[i+delta]) {
                guidedNms[i] = v
                nmsCount++
            }
        }

        // Follow each observed line through smooth arcs AND angular vertices.
        // Compare the observed turn to the turn predicted by the two FIL arms.
        // Smooth portions retain the original 55-degree rule; at a true corner
        // a larger directional change is accepted only if the FIL also turns.
        val visited = BooleanArray(n)
        val out = ByteArray(n)
        val queue = IntArray(n)
        val cornerAllowanceDeg = 55.0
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
                    val observedTurn = Math.toDegrees(
                        acos(abs(cos(a-b)).coerceIn(0.0, 1.0)))
                    val expectedDot = (normalX[at]*normalX[next] +
                        normalY[at]*normalY[next]).toDouble()
                    val expectedTurn = Math.toDegrees(
                        acos(abs(expectedDot).coerceIn(0.0, 1.0)))
                    if (abs(observedTurn - expectedTurn) > cornerAllowanceDeg) continue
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
        return Result3250(out,combined,corridor,compatibleCount,nmsCount,
            guidedCount,added,outside,radius,vertices)
    }
}
