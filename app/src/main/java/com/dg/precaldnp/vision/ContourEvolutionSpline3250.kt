package com.dg.precaldnp.vision

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Reparación LOCAL de excursiones de la primera captura FIL.
 *
 * Sólo sustituye puntos entre dos flancos observados estables cuando:
 *  - hay giro abrupto de tangente en ambos sentidos (salida y retorno);
 *  - los flancos y su evolución XY son compatibles;
 *  - los puntos intermedios se apartan de un Hermite bidireccional.
 *
 * No reescala, no modifica el centro de calibración, no retoca curvas sanas.
 * Mantiene la misma cantidad y orden circular de puntos. Todo se expresa en px,
 * con umbrales físicos independientes de la resolución mediante pxPerMm3250.
 */
internal object ContourEvolutionSpline3250 {
    private const val SUPPORT3250 = 7
    private const val MIN_SPAN3250 = 6
    private const val MAX_SPAN3250 = 20
    private const val MIN_EXCURSION_MM3250 = 0.28
    private const val MAX_EXCURSION_MM3250 = 2.50
    private const val TURN_RAD3250 = 22.0 * PI / 180.0
    private const val FLANK_TURN_RAD3250 = 18.0 * PI / 180.0
    private const val MAX_FLANK_ANGLE_RAD3250 = 35.0 * PI / 180.0
    private const val MIN_RADIAL_EXCURSION_MM3250 = 0.12
    private const val MIN_RADIAL_SWING_MM3250 = 0.07
    private const val MAX_RADIAL_FLANK_SLOPE_CHANGE_MM3250 = 0.06

    data class Run3250(
        val firstAnchor3250: Int,
        val lastAnchor3250: Int,
        val peakDeviationMm3250: Double
    )
    data class Result3250(
        val points3250: List<SignedEdgeGeometry3250.Point3250>,
        val runs3250: List<Run3250>,
        val reason3250: String
    )

    private data class V3250(val x: Double, val y: Double) {
        operator fun plus(b: V3250) = V3250(x + b.x, y + b.y)
        operator fun minus(b: V3250) = V3250(x - b.x, y - b.y)
        operator fun times(k: Double) = V3250(x * k, y * k)
        fun norm() = hypot(x, y)
        fun dot(b: V3250) = x * b.x + y * b.y
        fun cross(b: V3250) = x * b.y - y * b.x
    }
    private data class Candidate3250(
        val start3250: Int,
        val span3250: Int,
        val peakPx3250: Double,
        val replacement3250: List<V3250>
    )

    fun correct3250(
        input3250: List<SignedEdgeGeometry3250.Point3250>,
        pxPerMm3250: Double,
        referenceCenterPx3250: SignedEdgeGeometry3250.Point3250? = null
    ): Result3250 {
        val n3250 = input3250.size
        if (n3250 < 80 || !pxPerMm3250.isFinite() || pxPerMm3250 <= 0.0 ||
            input3250.any { !it.x3250.isFinite() || !it.y3250.isFinite() }
        ) return Result3250(input3250, emptyList(), "invalid_input")

        // Centro de calibración de la captura, no un FIL-modelo precargado.
        // En tests antiguos, el centro del BOX mantiene compatibilidad.
        val radialOrigin3250 = referenceCenterPx3250 ?:
            SignedEdgeGeometry3250.Point3250(
                (input3250.minOf { it.x3250 } + input3250.maxOf { it.x3250 }) * 0.5,
                (input3250.minOf { it.y3250 } + input3250.maxOf { it.y3250 }) * 0.5
            )
        val originalRadiiMm3250 = DoubleArray(n3250) { i3250 ->
            val p3250 = input3250[i3250]
            hypot(p3250.x3250 - radialOrigin3250.x3250,
                p3250.y3250 - radialOrigin3250.y3250) / pxPerMm3250
        }
        fun radiusAt3250(i3250: Int) =
            originalRadiiMm3250[((i3250 % n3250) + n3250) % n3250]
        fun radialSlope3250(from3250: Int, to3250: Int): Double {
            var total3250 = 0.0
            for (i3250 in from3250 until to3250) {
                total3250 += radiusAt3250(i3250 + 1) - radiusAt3250(i3250)
            }
            return total3250 / (to3250 - from3250)
        }
        fun flankNoiseMm3250(start3250: Int, end3250: Int): Double {
            val local3250 = ArrayList<Double>(10)
            for (i3250 in start3250 - 5 until start3250) {
                local3250 += abs(radiusAt3250(i3250 + 1) -
                    2.0 * radiusAt3250(i3250) + radiusAt3250(i3250 - 1))
            }
            for (i3250 in end3250 + 1 until end3250 + 6) {
                local3250 += abs(radiusAt3250(i3250 + 1) -
                    2.0 * radiusAt3250(i3250) + radiusAt3250(i3250 - 1))
            }
            return local3250.sorted()[local3250.size / 2]
        }

        fun at3250(i: Int): V3250 {
            val p3250 = input3250[((i % n3250) + n3250) % n3250]
            return V3250(p3250.x3250, p3250.y3250)
        }
        fun regression3250(a: Int, b: Int): V3250 {
            val count3250 = b - a + 1
            val mean3250 = (count3250 - 1) * 0.5
            var sx3250 = 0.0
            var sy3250 = 0.0
            var denominator3250 = 0.0
            for (k3250 in 0 until count3250) {
                val t3250 = k3250 - mean3250
                val p3250 = at3250(a + k3250)
                sx3250 += t3250 * p3250.x
                sy3250 += t3250 * p3250.y
                denominator3250 += t3250 * t3250
            }
            return V3250(sx3250 / denominator3250, sy3250 / denominator3250)
        }
        fun stable3250(from3250: Int, to3250: Int): Boolean {
            for (i3250 in from3250 until to3250 - 1) {
                val u3250 = at3250(i3250 + 1) - at3250(i3250)
                val v3250 = at3250(i3250 + 2) - at3250(i3250 + 1)
                if (u3250.norm() <= 1e-8 || v3250.norm() <= 1e-8) return false
                if (abs(atan2(u3250.cross(v3250), u3250.dot(v3250))) >
                    FLANK_TURN_RAD3250) return false
            }
            return true
        }
        fun hermite3250(p0: V3250, p1: V3250, m0: V3250, m1: V3250, t: Double): V3250 {
            val t23250 = t * t
            val t33250 = t23250 * t
            return p0 * (2.0 * t33250 - 3.0 * t23250 + 1.0) +
                m0 * (t33250 - 2.0 * t23250 + t) +
                p1 * (-2.0 * t33250 + 3.0 * t23250) +
                m1 * (t33250 - t23250)
        }

        val candidates3250 = ArrayList<Candidate3250>()
        for (start3250 in 0 until n3250) {
            if (!stable3250(start3250 - SUPPORT3250 + 1, start3250)) continue
            val p03250 = at3250(start3250)
            val v03250 = regression3250(start3250 - SUPPORT3250 + 1, start3250)
            if (v03250.norm() <= 1e-7) continue
            for (span3250 in MIN_SPAN3250..MAX_SPAN3250 step 2) {
                val end3250 = start3250 + span3250
                if (!stable3250(end3250, end3250 + SUPPORT3250 - 1)) continue
                val p13250 = at3250(end3250)
                val v13250 = regression3250(end3250, end3250 + SUPPORT3250 - 1)
                val chord3250 = p13250 - p03250
                val chordLength3250 = chord3250.norm()
                if (v13250.norm() <= 1e-7 || chordLength3250 <= 1e-7) continue
                val flankAngle3250 = abs(atan2(v03250.cross(v13250), v03250.dot(v13250)))
                if (flankAngle3250 > MAX_FLANK_ANGLE_RAD3250 ||
                    v03250.dot(chord3250) / (v03250.norm() * chordLength3250) < 0.70 ||
                    v13250.dot(chord3250) / (v13250.norm() * chordLength3250) < 0.70
                ) continue

                var abruptLeft3250 = false
                var abruptRight3250 = false
                for (k3250 in start3250 + 1 until end3250) {
                    val u3250 = at3250(k3250) - at3250(k3250 - 1)
                    val v3250 = at3250(k3250 + 1) - at3250(k3250)
                    if (u3250.norm() <= 1e-8 || v3250.norm() <= 1e-8) continue
                    val turn3250 = atan2(u3250.cross(v3250), u3250.dot(v3250))
                    if (turn3250 > TURN_RAD3250) abruptLeft3250 = true
                    if (turn3250 < -TURN_RAD3250) abruptRight3250 = true
                }
                // Un salto radial puede ser pequeño en ángulo XY.
                // La aceptación se decide con ambas evidencias abajo.

                val replacement3250 = ArrayList<V3250>(span3250 - 1)
                var peak3250 = 0.0
                var positive3250 = 0
                var negative3250 = 0
                var peakRadialMm3250 = 0.0
                var peakRadialStep3250 = 0
                var radialPositive3250 = 0
                var radialNegative3250 = 0
                var invalid3250 = false
                val m03250 = v03250 * span3250.toDouble()
                val m13250 = v13250 * span3250.toDouble()
                for (step3250 in 1 until span3250) {
                    val t3250 = step3250.toDouble() / span3250.toDouble()
                    val fit3250 = hermite3250(p03250, p13250, m03250, m13250, t3250)
                    val delta3250 = at3250(start3250 + step3250) - fit3250
                    val dist3250 = delta3250.norm()
                    if (dist3250 > MAX_EXCURSION_MM3250 * pxPerMm3250) {
                        invalid3250 = true
                        break
                    }
                    val tang3250 = hermite3250(p03250, p13250, m03250, m13250,
                        min(1.0, t3250 + 0.001)) -
                        hermite3250(p03250, p13250, m03250, m13250, max(0.0, t3250 - 0.001))
                    if (tang3250.norm() <= 1e-10 ||
                        tang3250.dot(chord3250) < 0.45 * tang3250.norm() * chordLength3250
                    ) { invalid3250 = true; break }
                    val ray3250 = fit3250 - V3250(
                        radialOrigin3250.x3250, radialOrigin3250.y3250
                    )
                    if (ray3250.norm() <= 1e-8) { invalid3250 = true; break }
                    val radialDeltaMm3250 =
                        delta3250.dot(ray3250) / (ray3250.norm() * pxPerMm3250)
                    if (radialDeltaMm3250 >= 0.04) radialPositive3250++
                    if (radialDeltaMm3250 <= -0.04) radialNegative3250++
                    if (abs(radialDeltaMm3250) > peakRadialMm3250) {
                        peakRadialMm3250 = abs(radialDeltaMm3250)
                        peakRadialStep3250 = step3250
                    }
                    val signed3250 = tang3250.cross(delta3250) / tang3250.norm()
                    if (signed3250 >= 0.12 * pxPerMm3250) positive3250++
                    if (signed3250 <= -0.12 * pxPerMm3250) negative3250++
                    peak3250 = max(peak3250, abs(signed3250))
                    replacement3250 += fit3250
                }
                if (invalid3250) continue

                val xyEvidence3250 =
                    peak3250 >= MIN_EXCURSION_MM3250 * pxPerMm3250 &&
                    abruptLeft3250 && abruptRight3250 &&
                    positive3250 + negative3250 > 0 &&
                    min(positive3250, negative3250) <=
                        (positive3250 + negative3250) * 0.20

                // Segunda vía: un radio se aparta de su tendencia LOCAL y
                // retorna. No necesita un giro XY >22 grados (el FIL real
                // mostró una muesca suave sin ese giro).
                val slopeBefore3250 =
                    radialSlope3250(start3250 - SUPPORT3250 + 1, start3250)
                val slopeAfter3250 =
                    radialSlope3250(end3250, end3250 + SUPPORT3250 - 1)
                val trendSlope3250 = (slopeBefore3250 + slopeAfter3250) * 0.5
                var minSlope3250 = Double.POSITIVE_INFINITY
                var maxSlope3250 = Double.NEGATIVE_INFINITY
                for (i3250 in start3250 until end3250) {
                    val diff3250 = radiusAt3250(i3250 + 1) - radiusAt3250(i3250)
                    minSlope3250 = min(minSlope3250, diff3250)
                    maxSlope3250 = max(maxSlope3250, diff3250)
                }
                val reverseSlope3250 = when {
                    trendSlope3250 > 0.005 -> minSlope3250 < -0.007
                    trendSlope3250 < -0.005 -> maxSlope3250 > 0.007
                    else -> max(abs(minSlope3250 - trendSlope3250),
                        abs(maxSlope3250 - trendSlope3250)) > 0.075
                }
                val radialCount3250 = radialPositive3250 + radialNegative3250
                val radialThresholdMm3250 = max(
                    MIN_RADIAL_EXCURSION_MM3250,
                    min(0.35, 6.0 * flankNoiseMm3250(start3250, end3250))
                )
                val radialEvidence3250 =
                    peakRadialMm3250 >= radialThresholdMm3250 &&
                    peak3250 >= 0.10 * pxPerMm3250 &&
                    peakRadialMm3250 * pxPerMm3250 >= 0.80 * peak3250 &&
                    peakRadialStep3250 >= 2 && peakRadialStep3250 <= span3250 - 2 &&
                    radialCount3250 > 0 &&
                    min(radialPositive3250, radialNegative3250) <=
                        radialCount3250 * 0.20 &&
                    abs(slopeBefore3250 - slopeAfter3250) <=
                        MAX_RADIAL_FLANK_SLOPE_CHANGE_MM3250 &&
                    maxSlope3250 - minSlope3250 >= MIN_RADIAL_SWING_MM3250 &&
                    reverseSlope3250
                if (!xyEvidence3250 && !radialEvidence3250) continue
                candidates3250 += Candidate3250(
                    start3250, span3250,
                    max(peak3250, peakRadialMm3250 * pxPerMm3250),
                    replacement3250
                )
            }
        }
        if (candidates3250.isEmpty()) return Result3250(input3250, emptyList(), "no_excursions")

        val output3250 = input3250.toMutableList()
        val occupied3250 = BooleanArray(n3250)
        val selected3250 = ArrayList<Run3250>()
        var changed3250 = 0
        val cap3250 = (n3250 * 0.08).toInt()
        for (c3250 in candidates3250.sortedWith(
            compareByDescending<Candidate3250> { it.peakPx3250 / sqrt(it.span3250.toDouble()) }
                .thenBy { it.span3250 }
        )) {
            if (selected3250.size >= 10 || changed3250 + c3250.span3250 - 1 > cap3250) continue
            val indices3250 = (1 until c3250.span3250).map {
                (c3250.start3250 + it) % n3250
            }
            // Evitar que una reconstrucción use como flanco otra ya intervenida.
            val neighborhood3250 = (-SUPPORT3250..c3250.span3250 + SUPPORT3250).map {
                ((c3250.start3250 + it) % n3250 + n3250) % n3250
            }
            if (neighborhood3250.any { occupied3250[it] }) continue
            for (i3250 in indices3250.indices) {
                val target3250 = indices3250[i3250]
                val p3250 = c3250.replacement3250[i3250]
                output3250[target3250] = SignedEdgeGeometry3250.Point3250(p3250.x, p3250.y)
            }
            for (index3250 in neighborhood3250) occupied3250[index3250] = true
            changed3250 += indices3250.size
            selected3250 += Run3250(
                c3250.start3250,
                (c3250.start3250 + c3250.span3250) % n3250,
                c3250.peakPx3250 / pxPerMm3250
            )
        }
        if (selected3250.isEmpty()) return Result3250(input3250, emptyList(), "not_confident")

        // Protección global: ninguna reconstrucción local puede deformar la forma total.
        val originalArea3250 = abs(SignedEdgeGeometry3250.signedArea(input3250))
        val finalArea3250 = abs(SignedEdgeGeometry3250.signedArea(output3250))
        if (originalArea3250 <= 1e-9 ||
            abs(finalArea3250 - originalArea3250) / originalArea3250 > 0.006
        ) return Result3250(input3250, emptyList(), "area_guard")

        fun box3250(p3250: List<SignedEdgeGeometry3250.Point3250>): Pair<Double, Double> =
            Pair(p3250.maxOf { it.x3250 } - p3250.minOf { it.x3250 },
                p3250.maxOf { it.y3250 } - p3250.minOf { it.y3250 })
        val boxBefore3250 = box3250(input3250)
        val boxAfter3250 = box3250(output3250)
        if (max(abs(boxBefore3250.first - boxAfter3250.first),
                abs(boxBefore3250.second - boxAfter3250.second)) > 0.45 * pxPerMm3250
        ) return Result3250(input3250, emptyList(), "box_guard")

        return Result3250(output3250, selected3250, "corrected")
    }
}
