package com.dg.precaldnp.vision

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Refinamiento local inspirado en la cadena observada en Essilor:
 *
 * contorno grueso -> recentrado -> corredor radial -> Sobel firmado -> corredor
 * mas estrecho -> Sobel firmado final.
 *
 * No genera el contorno desde cero. Recibe los radios Canny como semilla y solo
 * busca evidencia dentro de un corredor local. Cuando un angulo no tiene
 * evidencia Sobel coherente conserva su radio semilla.
 */
object PolarSobelFilRefiner3250 {

    data class Config3250(
        val coarseCorridorMm3250: Double = 1.50,
        val fineCorridorMm3250: Double = 0.60,
        val sampleStepPx3250: Double = 0.50,
        val minSignedGradient3250: Double = 6.0,
        val maxRecenteringMm3250: Double = 5.0,
        // Borde pintado oscuro sobre papel claro:
        // desde el centro hacia afuera la intensidad debe subir.
        val preferredPolarity3250: Int = 1
    )

    class Result3250(
        val centerXPx3250: Float,
        val centerYPx3250: Float,
        val radiiPx3250: DoubleArray,
        val polarity3250: Int,
        val evidenceFraction3250: Float,
        val medianOffsetPx3250: Float
    )

    private class GradientField3250(
        val gx3250: FloatArray,
        val gy3250: FloatArray,
        val width3250: Int,
        val height3250: Int,
        val originX3250: Int,
        val originY3250: Int
    )

    private data class PolarityProbe3250(
        val polarity3250: Int,
        val robustStrength3250: Double
    )

    private class SearchPass3250(
        val radiiPx3250: DoubleArray,
        val evidence3250: BooleanArray
    )

    fun refine3250(
        gray3250: Mat,
        coarseCenterXPx3250: Float,
        coarseCenterYPx3250: Float,
        coarseRadiiPx3250: DoubleArray,
        pxPerMm3250: Float,
        config3250: Config3250 = Config3250()
    ): Result3250? {

        val n3250 = coarseRadiiPx3250.size

        if (
            gray3250.empty() ||
            n3250 < 16 ||
            pxPerMm3250 <= 0f ||
            coarseRadiiPx3250.any { !it.isFinite() || it <= 1.0 }
        ) {
            return null
        }

        val coarseX3250 = DoubleArray(n3250)
        val coarseY3250 = DoubleArray(n3250)

        var minX3250 = Double.POSITIVE_INFINITY
        var maxX3250 = Double.NEGATIVE_INFINITY
        var minY3250 = Double.POSITIVE_INFINITY
        var maxY3250 = Double.NEGATIVE_INFINITY

        for (i3250 in 0 until n3250) {
            val theta3250 =
                -2.0 * Math.PI * i3250.toDouble() / n3250.toDouble()

            val x3250 =
                coarseCenterXPx3250.toDouble() +
                        coarseRadiiPx3250[i3250] * cos(theta3250)

            val y3250 =
                coarseCenterYPx3250.toDouble() +
                        coarseRadiiPx3250[i3250] * sin(theta3250)

            coarseX3250[i3250] = x3250
            coarseY3250[i3250] = y3250

            minX3250 = min(minX3250, x3250)
            maxX3250 = max(maxX3250, x3250)
            minY3250 = min(minY3250, y3250)
            maxY3250 = max(maxY3250, y3250)
        }

        val requestedCx3250 = (minX3250 + maxX3250) * 0.5
        val requestedCy3250 = (minY3250 + maxY3250) * 0.5

        val deltaCx3250 =
            requestedCx3250 - coarseCenterXPx3250.toDouble()

        val deltaCy3250 =
            requestedCy3250 - coarseCenterYPx3250.toDouble()

        val deltaCenter3250 =
            hypot(deltaCx3250, deltaCy3250)

        val maxRecenteringPx3250 =
            max(
                1.0,
                config3250.maxRecenteringMm3250 *
                        pxPerMm3250.toDouble()
            )

        val centerScale3250 =
            if (deltaCenter3250 > maxRecenteringPx3250) {
                maxRecenteringPx3250 / deltaCenter3250
            } else {
                1.0
            }

        val centerX3250 =
            coarseCenterXPx3250.toDouble() +
                    deltaCx3250 * centerScale3250

        val centerY3250 =
            coarseCenterYPx3250.toDouble() +
                    deltaCy3250 * centerScale3250

        val recenteredSeeds3250 =
            reprojectPolygonToCenter3250(
                polygonX3250 = coarseX3250,
                polygonY3250 = coarseY3250,
                centerX3250 = centerX3250,
                centerY3250 = centerY3250
            )

        val coarseCorridorPx3250 =
            max(
                2.0,
                config3250.coarseCorridorMm3250 *
                        pxPerMm3250.toDouble()
            )

        val fineCorridorPx3250 =
            max(
                1.0,
                config3250.fineCorridorMm3250 *
                        pxPerMm3250.toDouble()
            )

        val padding3250 =
            ceil(coarseCorridorPx3250 + 4.0).toInt()

        val roiX03250 =
            floor(minX3250).toInt()
                .minus(padding3250)
                .coerceIn(0, gray3250.cols() - 2)

        val roiY03250 =
            floor(minY3250).toInt()
                .minus(padding3250)
                .coerceIn(0, gray3250.rows() - 2)

        val roiX13250 =
            ceil(maxX3250).toInt()
                .plus(padding3250)
                .coerceIn(roiX03250 + 2, gray3250.cols())

        val roiY13250 =
            ceil(maxY3250).toInt()
                .plus(padding3250)
                .coerceIn(roiY03250 + 2, gray3250.rows())

        val grayRoi3250 =
            gray3250.submat(
                roiY03250,
                roiY13250,
                roiX03250,
                roiX13250
            )

        val gx3250 = Mat()
        val gy3250 = Mat()

        try {
            Imgproc.Sobel(
                grayRoi3250,
                gx3250,
                CvType.CV_32F,
                1,
                0,
                3,
                1.0,
                0.0,
                Core.BORDER_DEFAULT
            )

            Imgproc.Sobel(
                grayRoi3250,
                gy3250,
                CvType.CV_32F,
                0,
                1,
                3,
                1.0,
                0.0,
                Core.BORDER_DEFAULT
            )

            val total3250 =
                gx3250.rows() * gx3250.cols()

            val gxData3250 = FloatArray(total3250)
            val gyData3250 = FloatArray(total3250)

            gx3250.get(0, 0, gxData3250)
            gy3250.get(0, 0, gyData3250)

            val field3250 =
                GradientField3250(
                    gx3250 = gxData3250,
                    gy3250 = gyData3250,
                    width3250 = gx3250.cols(),
                    height3250 = gx3250.rows(),
                    originX3250 = roiX03250,
                    originY3250 = roiY03250
                )

            val polarityProbe3250 =
                choosePolarity3250(
                    field3250 = field3250,
                    centerX3250 = centerX3250,
                    centerY3250 = centerY3250,
                    seeds3250 = recenteredSeeds3250,
                    corridorPx3250 = coarseCorridorPx3250,
                    stepPx3250 = config3250.sampleStepPx3250,
                    preferredPolarity3250 =
                        config3250.preferredPolarity3250,
                    minimumGradient3250 =
                        config3250.minSignedGradient3250
                )

            if (
                polarityProbe3250.robustStrength3250 <
                config3250.minSignedGradient3250
            ) {
                return null
            }

            val adaptiveMinimum3250 =
                max(
                    config3250.minSignedGradient3250,
                    polarityProbe3250.robustStrength3250 * 0.18
                )

            val coarsePass3250 =
                searchPass3250(
                    field3250 = field3250,
                    centerX3250 = centerX3250,
                    centerY3250 = centerY3250,
                    seeds3250 = recenteredSeeds3250,
                    corridorPx3250 = coarseCorridorPx3250,
                    stepPx3250 = config3250.sampleStepPx3250,
                    polarity3250 = polarityProbe3250.polarity3250,
                    minimumGradient3250 = adaptiveMinimum3250
                )

            val coarseRegularized3250 =
                medianOffsets3Circular3250(
                    seeds3250 = recenteredSeeds3250,
                    selected3250 = coarsePass3250.radiiPx3250
                )

            val finePass3250 =
                searchPass3250(
                    field3250 = field3250,
                    centerX3250 = centerX3250,
                    centerY3250 = centerY3250,
                    seeds3250 = coarseRegularized3250,
                    corridorPx3250 = fineCorridorPx3250,
                    stepPx3250 = config3250.sampleStepPx3250,
                    polarity3250 = polarityProbe3250.polarity3250,
                    minimumGradient3250 =
                        max(
                            config3250.minSignedGradient3250,
                            adaptiveMinimum3250 * 0.75
                        )
                )

            val finalRadii3250 =
                medianOffsets3Circular3250(
                    seeds3250 = coarseRegularized3250,
                    selected3250 = finePass3250.radiiPx3250
                )

            var evidenceCount3250 = 0
            val offsets3250 = DoubleArray(n3250)

            for (i3250 in 0 until n3250) {
                if (
                    coarsePass3250.evidence3250[i3250] ||
                    finePass3250.evidence3250[i3250]
                ) {
                    evidenceCount3250++
                }

                offsets3250[i3250] =
                    finalRadii3250[i3250] -
                            recenteredSeeds3250[i3250]
            }

            if (evidenceCount3250 == 0) {
                return null
            }

            offsets3250.sort()

            val medianOffset3250 =
                if (n3250 % 2 == 1) {
                    offsets3250[n3250 / 2]
                } else {
                    (
                            offsets3250[n3250 / 2 - 1] +
                                    offsets3250[n3250 / 2]
                            ) * 0.5
                }

            return Result3250(
                centerXPx3250 = centerX3250.toFloat(),
                centerYPx3250 = centerY3250.toFloat(),
                radiiPx3250 = finalRadii3250,
                polarity3250 = polarityProbe3250.polarity3250,
                evidenceFraction3250 =
                    evidenceCount3250.toFloat() / n3250.toFloat(),
                medianOffsetPx3250 = medianOffset3250.toFloat()
            )

        } finally {
            gx3250.release()
            gy3250.release()
            grayRoi3250.release()
        }
    }

    private fun choosePolarity3250(
        field3250: GradientField3250,
        centerX3250: Double,
        centerY3250: Double,
        seeds3250: DoubleArray,
        corridorPx3250: Double,
        stepPx3250: Double,
        preferredPolarity3250: Int,
        minimumGradient3250: Double
    ): PolarityProbe3250 {

        val n3250 = seeds3250.size
        val positive3250 = DoubleArray(n3250)
        val negative3250 = DoubleArray(n3250)

        for (i3250 in 0 until n3250) {
            val theta3250 =
                -2.0 * Math.PI * i3250.toDouble() / n3250.toDouble()

            val cos3250 = cos(theta3250)
            val sin3250 = sin(theta3250)

            var offset3250 = -corridorPx3250

            while (offset3250 <= corridorPx3250 + 1e-6) {
                val radius3250 =
                    seeds3250[i3250] + offset3250

                val gradient3250 =
                    radialGradient3250(
                        field3250 = field3250,
                        x3250 = centerX3250 + radius3250 * cos3250,
                        y3250 = centerY3250 + radius3250 * sin3250,
                        cos3250 = cos3250,
                        sin3250 = sin3250
                    )

                if (gradient3250 != null) {
                    positive3250[i3250] =
                        max(positive3250[i3250], gradient3250)

                    negative3250[i3250] =
                        max(negative3250[i3250], -gradient3250)
                }

                offset3250 += stepPx3250
            }
        }

        val positiveStrength3250 =
            robustUpperHalfMean3250(positive3250)

        val negativeStrength3250 =
            robustUpperHalfMean3250(negative3250)

        val preferPositive3250 =
            preferredPolarity3250 >= 0

        val preferredStrength3250 =
            if (preferPositive3250) {
                positiveStrength3250
            } else {
                negativeStrength3250
            }

        val alternateStrength3250 =
            if (preferPositive3250) {
                negativeStrength3250
            } else {
                positiveStrength3250
            }

        // Conservamos la polaridad física del borde exterior siempre que tenga
        // evidencia util. Solo invertimos si esa polaridad prácticamente no
        // existe y la contraria es claramente dominante.
        val usePreferred3250 =
            preferredStrength3250 >= minimumGradient3250 ||
                    preferredStrength3250 >= alternateStrength3250 * 0.55

        return if (
            (preferPositive3250 && usePreferred3250) ||
            (!preferPositive3250 && !usePreferred3250)
        ) {
            PolarityProbe3250(
                polarity3250 = 1,
                robustStrength3250 = positiveStrength3250
            )
        } else {
            PolarityProbe3250(
                polarity3250 = -1,
                robustStrength3250 = negativeStrength3250
            )
        }
    }

    private fun searchPass3250(
        field3250: GradientField3250,
        centerX3250: Double,
        centerY3250: Double,
        seeds3250: DoubleArray,
        corridorPx3250: Double,
        stepPx3250: Double,
        polarity3250: Int,
        minimumGradient3250: Double
    ): SearchPass3250 {

        val n3250 = seeds3250.size
        val selected3250 = seeds3250.copyOf()
        val evidence3250 = BooleanArray(n3250)

        val distancePenalty3250 =
            max(
                0.10,
                minimumGradient3250 /
                        max(2.0, corridorPx3250) *
                        0.20
            )

        for (i3250 in 0 until n3250) {
            val theta3250 =
                -2.0 * Math.PI * i3250.toDouble() / n3250.toDouble()

            val cos3250 = cos(theta3250)
            val sin3250 = sin(theta3250)

            var bestAdjusted3250 = Double.NEGATIVE_INFINITY
            var bestRaw3250 = Double.NEGATIVE_INFINITY
            var bestRadius3250 = seeds3250[i3250]
            var offset3250 = -corridorPx3250

            while (offset3250 <= corridorPx3250 + 1e-6) {
                val radius3250 =
                    seeds3250[i3250] + offset3250

                val gradient3250 =
                    radialGradient3250(
                        field3250 = field3250,
                        x3250 = centerX3250 + radius3250 * cos3250,
                        y3250 = centerY3250 + radius3250 * sin3250,
                        cos3250 = cos3250,
                        sin3250 = sin3250
                    )

                if (gradient3250 != null) {
                    val signed3250 =
                        polarity3250.toDouble() * gradient3250

                    val adjusted3250 =
                        signed3250 -
                                abs(offset3250) * distancePenalty3250

                    if (adjusted3250 > bestAdjusted3250) {
                        bestAdjusted3250 = adjusted3250
                        bestRaw3250 = signed3250
                        bestRadius3250 = radius3250
                    }
                }

                offset3250 += stepPx3250
            }

            if (bestRaw3250 >= minimumGradient3250) {
                selected3250[i3250] = bestRadius3250
                evidence3250[i3250] = true
            }
        }

        return SearchPass3250(
            radiiPx3250 = selected3250,
            evidence3250 = evidence3250
        )
    }

    private fun radialGradient3250(
        field3250: GradientField3250,
        x3250: Double,
        y3250: Double,
        cos3250: Double,
        sin3250: Double
    ): Double? {

        val localX3250 =
            x3250 - field3250.originX3250.toDouble()

        val localY3250 =
            y3250 - field3250.originY3250.toDouble()

        val gx3250 =
            bilinear3250(
                data3250 = field3250.gx3250,
                width3250 = field3250.width3250,
                height3250 = field3250.height3250,
                x3250 = localX3250,
                y3250 = localY3250
            ) ?: return null

        val gy3250 =
            bilinear3250(
                data3250 = field3250.gy3250,
                width3250 = field3250.width3250,
                height3250 = field3250.height3250,
                x3250 = localX3250,
                y3250 = localY3250
            ) ?: return null

        return gx3250 * cos3250 + gy3250 * sin3250
    }

    private fun bilinear3250(
        data3250: FloatArray,
        width3250: Int,
        height3250: Int,
        x3250: Double,
        y3250: Double
    ): Double? {

        val x03250 = floor(x3250).toInt()
        val y03250 = floor(y3250).toInt()

        if (
            x03250 < 0 ||
            y03250 < 0 ||
            x03250 + 1 >= width3250 ||
            y03250 + 1 >= height3250
        ) {
            return null
        }

        val fx3250 = x3250 - x03250.toDouble()
        val fy3250 = y3250 - y03250.toDouble()

        val i003250 = y03250 * width3250 + x03250
        val i103250 = i003250 + 1
        val i013250 = i003250 + width3250
        val i113250 = i013250 + 1

        val v003250 = data3250[i003250].toDouble()
        val v103250 = data3250[i103250].toDouble()
        val v013250 = data3250[i013250].toDouble()
        val v113250 = data3250[i113250].toDouble()

        val top3250 =
            v003250 + (v103250 - v003250) * fx3250

        val bottom3250 =
            v013250 + (v113250 - v013250) * fx3250

        return top3250 + (bottom3250 - top3250) * fy3250
    }

    private fun reprojectPolygonToCenter3250(
        polygonX3250: DoubleArray,
        polygonY3250: DoubleArray,
        centerX3250: Double,
        centerY3250: Double
    ): DoubleArray {

        val n3250 = polygonX3250.size
        val out3250 = DoubleArray(n3250)

        for (i3250 in 0 until n3250) {
            val theta3250 =
                -2.0 * Math.PI * i3250.toDouble() / n3250.toDouble()

            val rayX3250 = cos(theta3250)
            val rayY3250 = sin(theta3250)

            var bestRadius3250 = Double.POSITIVE_INFINITY

            for (j3250 in 0 until n3250) {
                val k3250 = (j3250 + 1) % n3250

                val ax3250 =
                    polygonX3250[j3250] - centerX3250

                val ay3250 =
                    polygonY3250[j3250] - centerY3250

                val edgeX3250 =
                    polygonX3250[k3250] - polygonX3250[j3250]

                val edgeY3250 =
                    polygonY3250[k3250] - polygonY3250[j3250]

                val denominator3250 =
                    rayX3250 * edgeY3250 -
                            rayY3250 * edgeX3250

                if (abs(denominator3250) < 1e-9) {
                    continue
                }

                val radius3250 =
                    (
                            ax3250 * edgeY3250 -
                                    ay3250 * edgeX3250
                            ) / denominator3250

                val segmentPosition3250 =
                    (
                            ax3250 * rayY3250 -
                                    ay3250 * rayX3250
                            ) / denominator3250

                if (
                    radius3250 > 1.0 &&
                    segmentPosition3250 >= -1e-6 &&
                    segmentPosition3250 <= 1.0 + 1e-6 &&
                    radius3250 < bestRadius3250
                ) {
                    bestRadius3250 = radius3250
                }
            }

            out3250[i3250] =
                if (bestRadius3250.isFinite()) {
                    bestRadius3250
                } else {
                    hypot(
                        polygonX3250[i3250] - centerX3250,
                        polygonY3250[i3250] - centerY3250
                    )
                }
        }

        return out3250
    }

    private fun medianOffsets3Circular3250(
        seeds3250: DoubleArray,
        selected3250: DoubleArray
    ): DoubleArray {

        val n3250 = seeds3250.size

        if (n3250 < 3) {
            return selected3250.copyOf()
        }

        val offsets3250 =
            DoubleArray(n3250) { i3250 ->
                selected3250[i3250] - seeds3250[i3250]
            }

        val out3250 = DoubleArray(n3250)

        for (i3250 in 0 until n3250) {
            val a3250 =
                offsets3250[(i3250 - 1 + n3250) % n3250]

            val b3250 =
                offsets3250[i3250]

            val c3250 =
                offsets3250[(i3250 + 1) % n3250]

            val median3250 =
                a3250 + b3250 + c3250 -
                        min(a3250, min(b3250, c3250)) -
                        max(a3250, max(b3250, c3250))

            out3250[i3250] =
                max(
                    1.0,
                    seeds3250[i3250] + median3250
                )
        }

        return out3250
    }

    private fun robustUpperHalfMean3250(
        values3250: DoubleArray
    ): Double {

        if (values3250.isEmpty()) {
            return 0.0
        }

        val sorted3250 =
            values3250.copyOf()

        sorted3250.sort()

        val start3250 =
            sorted3250.size / 2

        var sum3250 = 0.0
        var count3250 = 0

        for (i3250 in start3250 until sorted3250.size) {
            val value3250 = sorted3250[i3250]

            if (value3250.isFinite() && value3250 > 0.0) {
                sum3250 += value3250
                count3250++
            }
        }

        return if (count3250 > 0) {
            sum3250 / count3250.toDouble()
        } else {
            0.0
        }
    }
}
