package com.dg.precaldnp.vision

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Geometría pura del trazador Signed Edge Drawing.
 *
 * No depende de Android ni de OpenCV: las reglas físicas pueden probarse con
 * JUnit local y todas las tolerancias entran en mm a través de pxPerMm3250.
 */
object JugoprexFirstCaptureGeometry3250 {

    data class Point3250(
        val x3250: Double,
        val y3250: Double
    )

    data class Endpoint3250(
        val point3250: Point3250,
        val tangentX3250: Double,
        val tangentY3250: Double,
        val normalX3250: Double,
        val normalY3250: Double,
        val polarity3250: Int
    )

    data class Segment3250(
        val points3250: List<Point3250>,
        val meanSignedStrength3250: Double,
        val positivePolarityFraction3250: Double
    )

    private const val MIN_TANGENT_DOT_3250 = 0.7071067811865476 // 45°
    private const val MIN_GAP_ALIGNMENT_3250 = 0.50             // 60°
    private const val EPS_3250 = 1e-9

    fun canBridge(
        a3250: Endpoint3250,
        b3250: Endpoint3250,
        pxPerMm3250: Double,
        maxGapMm3250: Double
    ): Boolean {
        if (!pxPerMm3250.isFinite() || pxPerMm3250 <= 0.0) return false
        if (a3250.polarity3250 == 0 || a3250.polarity3250 != b3250.polarity3250) return false

        val dx3250 = b3250.point3250.x3250 - a3250.point3250.x3250
        val dy3250 = b3250.point3250.y3250 - a3250.point3250.y3250
        val gapPx3250 = hypot(dx3250, dy3250)
        if (gapPx3250 > maxGapMm3250 * pxPerMm3250 + EPS_3250) return false
        if (gapPx3250 <= EPS_3250) return true

        val at3250 = normalized(a3250.tangentX3250, a3250.tangentY3250)
        val bt3250 = normalized(b3250.tangentX3250, b3250.tangentY3250)
        val an3250 = normalized(a3250.normalX3250, a3250.normalY3250)
        val bn3250 = normalized(b3250.normalX3250, b3250.normalY3250)
        val gx3250 = dx3250 / gapPx3250
        val gy3250 = dy3250 / gapPx3250

        val tangentCompatible3250 = abs(dot(at3250, bt3250)) >= MIN_TANGENT_DOT_3250
        val normalCompatible3250 = abs(dot(an3250, bn3250)) >= MIN_TANGENT_DOT_3250
        val aAligned3250 = abs(at3250.first * gx3250 + at3250.second * gy3250) >= MIN_GAP_ALIGNMENT_3250
        val bAligned3250 = abs(bt3250.first * gx3250 + bt3250.second * gy3250) >= MIN_GAP_ALIGNMENT_3250

        return tangentCompatible3250 && normalCompatible3250 && aAligned3250 && bAligned3250
    }

    fun signedArea(points3250: List<Point3250>): Double {
        if (points3250.size < 3) return 0.0
        var twice3250 = 0.0
        for (i3250 in points3250.indices) {
            val a3250 = points3250[i3250]
            val b3250 = points3250[(i3250 + 1) % points3250.size]
            twice3250 += a3250.x3250 * b3250.y3250 - b3250.x3250 * a3250.y3250
        }
        return 0.5 * twice3250
    }

    fun perimeter(points3250: List<Point3250>): Double {
        if (points3250.size < 2) return 0.0
        var sum3250 = 0.0
        for (i3250 in points3250.indices) {
            sum3250 += distance(points3250[i3250], points3250[(i3250 + 1) % points3250.size])
        }
        return sum3250
    }

    fun boxingCenter(points3250: List<Point3250>): Point3250 {
        require(points3250.isNotEmpty()) { "empty outline" }
        val minX3250 = points3250.minOf { it.x3250 }
        val maxX3250 = points3250.maxOf { it.x3250 }
        val minY3250 = points3250.minOf { it.y3250 }
        val maxY3250 = points3250.maxOf { it.y3250 }
        return Point3250((minX3250 + maxX3250) * 0.5, (minY3250 + maxY3250) * 0.5)
    }

    fun containsEllipse(
        polygon3250: List<Point3250>,
        centerX3250: Double,
        centerY3250: Double,
        radiusX3250: Double,
        radiusY3250: Double,
        samples3250: Int = 48
    ): Boolean {
        if (polygon3250.size < 3 || !pointInPolygon(Point3250(centerX3250, centerY3250), polygon3250)) return false
        for (i3250 in 0 until samples3250) {
            val a3250 = 2.0 * Math.PI * i3250 / samples3250
            val p3250 = Point3250(
                centerX3250 + radiusX3250 * cos(a3250),
                centerY3250 + radiusY3250 * sin(a3250)
            )
            if (!pointInPolygon(p3250, polygon3250)) return false
        }
        return true
    }

    fun pointInPolygon(point3250: Point3250, polygon3250: List<Point3250>): Boolean {
        if (polygon3250.size < 3) return false
        var inside3250 = false
        var j3250 = polygon3250.lastIndex
        for (i3250 in polygon3250.indices) {
            val pi3250 = polygon3250[i3250]
            val pj3250 = polygon3250[j3250]
            val crosses3250 = (pi3250.y3250 > point3250.y3250) != (pj3250.y3250 > point3250.y3250)
            if (crosses3250) {
                val xCross3250 = (pj3250.x3250 - pi3250.x3250) *
                        (point3250.y3250 - pi3250.y3250) /
                        (pj3250.y3250 - pi3250.y3250) + pi3250.x3250
                if (point3250.x3250 < xCross3250) inside3250 = !inside3250
            }
            j3250 = i3250
        }
        return inside3250
    }

    /**
     * Intersección del polígono cartesiano con 800 rayos horarios. El raycast
     * ocurre únicamente al final, como conversión al contrato OMA.
     */
    fun toOmaRadii(
        polygon3250: List<Point3250>,
        center3250: Point3250,
        count3250: Int = 800
    ): DoubleArray {
        require(polygon3250.size >= 3) { "outline needs at least three points" }
        require(count3250 > 0) { "count must be positive" }

        return DoubleArray(count3250) { index3250 ->
            val angle3250 = -2.0 * Math.PI * index3250 / count3250
            val dx3250 = cos(angle3250)
            val dy3250 = sin(angle3250)
            var best3250 = Double.POSITIVE_INFINITY

            for (i3250 in polygon3250.indices) {
                val a3250 = polygon3250[i3250]
                val b3250 = polygon3250[(i3250 + 1) % polygon3250.size]
                val sx3250 = b3250.x3250 - a3250.x3250
                val sy3250 = b3250.y3250 - a3250.y3250
                val qx3250 = a3250.x3250 - center3250.x3250
                val qy3250 = a3250.y3250 - center3250.y3250
                val denominator3250 = cross(dx3250, dy3250, sx3250, sy3250)
                if (abs(denominator3250) <= EPS_3250) continue

                val rayT3250 = cross(qx3250, qy3250, sx3250, sy3250) / denominator3250
                val segmentT3250 = cross(qx3250, qy3250, dx3250, dy3250) / denominator3250
                if (rayT3250 > EPS_3250 && segmentT3250 >= -EPS_3250 && segmentT3250 <= 1.0 + EPS_3250) {
                    best3250 = min(best3250, rayT3250)
                }
            }

            if (best3250.isFinite()) best3250 else Double.NaN
        }
    }

    /** Cada true marca el tramo que comienza en ese vértice. */
    fun longestMaskedRunMm(
        polygon3250: List<Point3250>,
        maskedArcStart3250: BooleanArray,
        pxPerMm3250: Double
    ): Double {
        require(polygon3250.size == maskedArcStart3250.size)
        if (polygon3250.isEmpty() || pxPerMm3250 <= 0.0) return 0.0

        val n3250 = polygon3250.size
        var bestPx3250 = 0.0
        var currentPx3250 = 0.0
        for (step3250 in 0 until n3250 * 2) {
            val i3250 = step3250 % n3250
            if (maskedArcStart3250[i3250]) {
                currentPx3250 += distance(polygon3250[i3250], polygon3250[(i3250 + 1) % n3250])
                bestPx3250 = max(bestPx3250, currentPx3250)
                if (step3250 >= n3250 && currentPx3250 >= bestPx3250) break
            } else {
                currentPx3250 = 0.0
            }
        }
        return min(bestPx3250, perimeter(polygon3250)) / pxPerMm3250
    }

    fun resampleClosed(points3250: List<Point3250>, count3250: Int): List<Point3250> {
        require(points3250.size >= 3)
        require(count3250 >= 3)
        val lengths3250 = DoubleArray(points3250.size + 1)
        for (i3250 in points3250.indices) {
            lengths3250[i3250 + 1] = lengths3250[i3250] +
                    distance(points3250[i3250], points3250[(i3250 + 1) % points3250.size])
        }
        val total3250 = lengths3250.last()
        if (total3250 <= EPS_3250) return List(count3250) { points3250.first() }

        var edge3250 = 0
        return List(count3250) { outIndex3250 ->
            val target3250 = total3250 * outIndex3250 / count3250
            while (edge3250 + 1 < lengths3250.size - 1 && lengths3250[edge3250 + 1] < target3250) edge3250++
            val a3250 = points3250[edge3250]
            val b3250 = points3250[(edge3250 + 1) % points3250.size]
            val span3250 = lengths3250[edge3250 + 1] - lengths3250[edge3250]
            val t3250 = if (span3250 <= EPS_3250) 0.0 else (target3250 - lengths3250[edge3250]) / span3250
            Point3250(
                a3250.x3250 + (b3250.x3250 - a3250.x3250) * t3250,
                a3250.y3250 + (b3250.y3250 - a3250.y3250) * t3250
            )
        }
    }

    fun distance(a3250: Point3250, b3250: Point3250): Double =
        hypot(b3250.x3250 - a3250.x3250, b3250.y3250 - a3250.y3250)

    private fun normalized(x3250: Double, y3250: Double): Pair<Double, Double> {
        val length3250 = hypot(x3250, y3250)
        return if (length3250 <= EPS_3250) 0.0 to 0.0 else x3250 / length3250 to y3250 / length3250
    }

    private fun dot(a3250: Pair<Double, Double>, b3250: Pair<Double, Double>): Double =
        a3250.first * b3250.first + a3250.second * b3250.second

    private fun cross(ax3250: Double, ay3250: Double, bx3250: Double, by3250: Double): Double =
        ax3250 * by3250 - ay3250 * bx3250
}
