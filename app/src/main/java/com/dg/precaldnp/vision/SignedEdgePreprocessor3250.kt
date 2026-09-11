package com.dg.precaldnp.vision

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Prepara evidencia fotométrica; los reflejos se enmascaran, nunca se rellenan. */
object SignedEdgePreprocessor3250 {

    data class Params3250(
        val searchRadiusMm3250: Double = 45.0,
        val exclusionWidthMm3250: Double = 25.0,
        val exclusionHeightMm3250: Double = 18.0,
        val blurMm3250: Double = 0.12,
        val coarseScale3250: Double = 0.5,
        val glareResidualThreshold3250: Double = 12.0,
        val glareAbsoluteThreshold3250: Double = 245.0,
        val glareDilateMm3250: Double = 0.50
    )

    data class Prepared3250(
        val normalizedFull3250: Mat,
        val coarseGray3250: Mat,
        val gxFull3250: Mat,
        val gyFull3250: Mat,
        val magnitudeFull3250: Mat,
        val validMaskFull3250: Mat,
        val validMaskCoarse3250: Mat,
        val glareMaskFull3250: Mat,
        val glareMaskCoarse3250: Mat,
        val gxCoarse3250: Mat,
        val gyCoarse3250: Mat,
        val magnitudeCoarse3250: Mat,
        val gradientThreshold3250: Int,
        val anchorThreshold3250: Int,
        val magnitudeP9983250: Double,
        val coarseScale3250: Double
    ) {
        fun release3250() {
            normalizedFull3250.release()
            coarseGray3250.release()
            gxFull3250.release()
            gyFull3250.release()
            magnitudeFull3250.release()
            validMaskFull3250.release()
            validMaskCoarse3250.release()
            glareMaskFull3250.release()
            glareMaskCoarse3250.release()
            gxCoarse3250.release()
            gyCoarse3250.release()
            magnitudeCoarse3250.release()
        }
    }

    fun prepare(
        grayInput3250: Mat,
        centerX3250: Double,
        centerY3250: Double,
        pxPerMm3250: Double,
        params3250: Params3250 = Params3250()
    ): Prepared3250 {
        require(!grayInput3250.empty()) { "empty gray image" }
        require(pxPerMm3250.isFinite() && pxPerMm3250 > 0.0) { "invalid px/mm" }

        val gray3250 = Mat()
        when (grayInput3250.channels()) {
            1 -> grayInput3250.copyTo(gray3250)
            3 -> Imgproc.cvtColor(grayInput3250, gray3250, Imgproc.COLOR_BGR2GRAY)
            4 -> Imgproc.cvtColor(grayInput3250, gray3250, Imgproc.COLOR_RGBA2GRAY)
            else -> error("unsupported channel count")
        }

        val validMask3250 = Mat.zeros(gray3250.rows(), gray3250.cols(), CvType.CV_8UC1)
        Imgproc.circle(
            validMask3250,
            Point(centerX3250, centerY3250),
            (params3250.searchRadiusMm3250 * pxPerMm3250).roundToInt(),
            Scalar(255.0),
            -1
        )
        Imgproc.ellipse(
            validMask3250,
            Point(centerX3250, centerY3250),
            Size(
                params3250.exclusionWidthMm3250 * pxPerMm3250 * 0.5,
                params3250.exclusionHeightMm3250 * pxPerMm3250 * 0.5
            ),
            0.0,
            0.0,
            360.0,
            Scalar(0.0),
            -1
        )

        val grayF3250 = Mat()
        gray3250.convertTo(grayF3250, CvType.CV_32FC1)
        val illumination3250 = Mat()
        val illuminationSigma3250 = max(8.0, 3.0 * pxPerMm3250)
        val illuminationSmall3250 = Mat()
        Imgproc.resize(
            grayF3250,
            illuminationSmall3250,
            Size(max(2.0, grayF3250.cols() * 0.25), max(2.0, grayF3250.rows() * 0.25)),
            0.0,
            0.0,
            Imgproc.INTER_AREA
        )
        Imgproc.GaussianBlur(
            illuminationSmall3250,
            illuminationSmall3250,
            Size(0.0, 0.0),
            max(2.0, illuminationSigma3250 * 0.25)
        )
        Imgproc.resize(
            illuminationSmall3250,
            illumination3250,
            Size(grayF3250.cols().toDouble(), grayF3250.rows().toDouble()),
            0.0,
            0.0,
            Imgproc.INTER_LINEAR
        )
        Core.max(illumination3250, Scalar(1.0), illumination3250)

        val meanIllumination3250 = Core.mean(illumination3250, validMask3250).`val`[0]
            .takeIf { it.isFinite() && it > 1.0 } ?: 200.0
        val normalizedF3250 = Mat()
        Core.divide(grayF3250, illumination3250, normalizedF3250, meanIllumination3250)
        Core.min(normalizedF3250, Scalar(255.0), normalizedF3250)
        Core.max(normalizedF3250, Scalar(0.0), normalizedF3250)

        val normalized3250 = Mat()
        normalizedF3250.convertTo(normalized3250, CvType.CV_8UC1)
        val blurSigma3250 = max(0.45, params3250.blurMm3250 * pxPerMm3250)
        Imgproc.GaussianBlur(normalized3250, normalized3250, Size(0.0, 0.0), blurSigma3250)

        val residual3250 = Mat()
        Core.subtract(grayF3250, illumination3250, residual3250)
        val residualMask3250 = Mat()
        val absoluteMask3250 = Mat()
        Imgproc.threshold(
            residual3250,
            residualMask3250,
            params3250.glareResidualThreshold3250,
            255.0,
            Imgproc.THRESH_BINARY
        )
        residualMask3250.convertTo(residualMask3250, CvType.CV_8UC1)
        Imgproc.threshold(
            gray3250,
            absoluteMask3250,
            params3250.glareAbsoluteThreshold3250,
            255.0,
            Imgproc.THRESH_BINARY
        )
        val glare3250 = Mat()
        Core.bitwise_and(residualMask3250, absoluteMask3250, glare3250)
        Core.bitwise_and(glare3250, validMask3250, glare3250)

        val glareRadiusPx3250 = (params3250.glareDilateMm3250 * pxPerMm3250).roundToInt()
            .coerceAtLeast(1)
        val glareKernel3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((2 * glareRadiusPx3250 + 1).toDouble(), (2 * glareRadiusPx3250 + 1).toDouble())
        )
        Imgproc.dilate(glare3250, glare3250, glareKernel3250)

        val gx3250 = Mat()
        val gy3250 = Mat()
        val magnitude3250 = Mat()
        Imgproc.Sobel(normalized3250, gx3250, CvType.CV_32FC1, 1, 0, 3, 1.0, 0.0)
        Imgproc.Sobel(normalized3250, gy3250, CvType.CV_32FC1, 0, 1, 3, 1.0, 0.0)
        Core.magnitude(gx3250, gy3250, magnitude3250)

        val coarseSize3250 = Size(
            max(2.0, normalized3250.cols() * params3250.coarseScale3250),
            max(2.0, normalized3250.rows() * params3250.coarseScale3250)
        )
        val coarseGray3250 = Mat()
        val validCoarse3250 = Mat()
        val glareCoarse3250 = Mat()
        Imgproc.resize(normalized3250, coarseGray3250, coarseSize3250, 0.0, 0.0, Imgproc.INTER_AREA)
        Imgproc.resize(validMask3250, validCoarse3250, coarseSize3250, 0.0, 0.0, Imgproc.INTER_NEAREST)
        Imgproc.resize(glare3250, glareCoarse3250, coarseSize3250, 0.0, 0.0, Imgproc.INTER_NEAREST)

        val coarseGx3250 = Mat()
        val coarseGy3250 = Mat()
        val coarseMagnitude3250 = Mat()
        Imgproc.Sobel(coarseGray3250, coarseGx3250, CvType.CV_32FC1, 1, 0, 3, 1.0, 0.0)
        Imgproc.Sobel(coarseGray3250, coarseGy3250, CvType.CV_32FC1, 0, 1, 3, 1.0, 0.0)
        Core.magnitude(coarseGx3250, coarseGy3250, coarseMagnitude3250)

        val robust3250 = robustGradientStats3250(coarseMagnitude3250, validCoarse3250)
        val gradientThreshold3250 = (robust3250.median3250 + 4.5 * robust3250.mad3250)
            .roundToInt()
            .coerceIn(10, 80)
        val anchorThreshold3250 = (gradientThreshold3250 * 0.45).roundToInt().coerceIn(3, 36)

        gray3250.release()
        grayF3250.release()
        illumination3250.release()
        illuminationSmall3250.release()
        normalizedF3250.release()
        residual3250.release()
        residualMask3250.release()
        absoluteMask3250.release()
        glareKernel3250.release()
        return Prepared3250(
            normalizedFull3250 = normalized3250,
            coarseGray3250 = coarseGray3250,
            gxFull3250 = gx3250,
            gyFull3250 = gy3250,
            magnitudeFull3250 = magnitude3250,
            validMaskFull3250 = validMask3250,
            validMaskCoarse3250 = validCoarse3250,
            glareMaskFull3250 = glare3250,
            glareMaskCoarse3250 = glareCoarse3250,
            gxCoarse3250 = coarseGx3250,
            gyCoarse3250 = coarseGy3250,
            magnitudeCoarse3250 = coarseMagnitude3250,
            gradientThreshold3250 = gradientThreshold3250,
            anchorThreshold3250 = anchorThreshold3250,
            magnitudeP9983250 = robust3250.p9983250,
            coarseScale3250 = params3250.coarseScale3250
        )
    }

    private data class RobustStats3250(
        val median3250: Double,
        val mad3250: Double,
        val p9983250: Double
    )

    private fun robustGradientStats3250(magnitude3250: Mat, mask3250: Mat): RobustStats3250 {
        val values3250 = ArrayList<Double>(magnitude3250.rows() * magnitude3250.cols() / 4)
        val rowMagnitude3250 = FloatArray(magnitude3250.cols())
        val rowMask3250 = ByteArray(mask3250.cols())
        for (y3250 in 0 until magnitude3250.rows()) {
            magnitude3250.get(y3250, 0, rowMagnitude3250)
            mask3250.get(y3250, 0, rowMask3250)
            for (x3250 in rowMagnitude3250.indices) {
                if ((rowMask3250[x3250].toInt() and 0xff) != 0) {
                    val value3250 = rowMagnitude3250[x3250].toDouble()
                    if (value3250.isFinite()) values3250 += value3250
                }
            }
        }
        if (values3250.isEmpty()) return RobustStats3250(10.0, 2.0, 40.0)
        values3250.sort()
        val median3250 = percentileSorted3250(values3250, 0.50)
        val deviations3250 = values3250.mapTo(ArrayList(values3250.size)) { abs(it - median3250) }
        deviations3250.sort()
        return RobustStats3250(
            median3250 = median3250,
            mad3250 = percentileSorted3250(deviations3250, 0.50).coerceAtLeast(1.0),
            p9983250 = percentileSorted3250(values3250, 0.998)
        )
    }

    private fun percentileSorted3250(values3250: List<Double>, fraction3250: Double): Double {
        val index3250 = ((values3250.size - 1) * fraction3250).roundToInt()
            .coerceIn(0, values3250.lastIndex)
        return values3250[index3250]
    }
}
