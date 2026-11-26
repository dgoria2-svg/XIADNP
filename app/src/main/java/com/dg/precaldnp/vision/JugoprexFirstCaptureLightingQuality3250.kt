package com.dg.precaldnp.vision

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.imgproc.Imgproc
import kotlin.math.max

/** Calidad fotométrica usada sólo para ordenar tomas geométricamente válidas. */
object JugoprexFirstCaptureLightingQuality3250 {

    data class Score3250(
        val score3250: Double,
        val glareFraction3250: Double,
        val maxGlareSpanMm3250: Double,
        val darkClipFraction3250: Double,
        val contrast3250: Double
    )

    fun measure(
        bitmap3250: Bitmap,
        centerX3250: Double,
        centerY3250: Double,
        pxPerMm3250: Double
    ): Score3250 {
        val rgba3250 = Mat()
        Utils.bitmapToMat(bitmap3250, rgba3250)
        val gray3250 = Mat()
        Imgproc.cvtColor(rgba3250, gray3250, Imgproc.COLOR_RGBA2GRAY)
        rgba3250.release()

        val longestSide3250 = max(gray3250.cols(), gray3250.rows())
        val analysisScale3250 = if (longestSide3250 > 1000) 1000.0 / longestSide3250 else 1.0
        val analysisGray3250 =
            if (analysisScale3250 < 1.0) {
                Mat().also {
                    Imgproc.resize(
                        gray3250,
                        it,
                        org.opencv.core.Size(
                            gray3250.cols() * analysisScale3250,
                            gray3250.rows() * analysisScale3250
                        ),
                        0.0,
                        0.0,
                        Imgproc.INTER_AREA
                    )
                }
            } else {
                gray3250
            }

        val prepared3250 = JugoprexFirstCapturePreprocessor3250.prepare(
            analysisGray3250,
            centerX3250 * analysisScale3250,
            centerY3250 * analysisScale3250,
            pxPerMm3250 * analysisScale3250
        )
        if (analysisGray3250 !== gray3250) analysisGray3250.release()
        gray3250.release()

        val validPixels3250 = Core.countNonZero(prepared3250.validMaskFull3250).coerceAtLeast(1)
        val glareFraction3250 = Core.countNonZero(prepared3250.glareMaskFull3250).toDouble() / validPixels3250

        val darkMask3250 = Mat()
        Imgproc.threshold(prepared3250.normalizedFull3250, darkMask3250, 4.0, 255.0, Imgproc.THRESH_BINARY_INV)
        Core.bitwise_and(darkMask3250, prepared3250.validMaskFull3250, darkMask3250)
        val darkFraction3250 = Core.countNonZero(darkMask3250).toDouble() / validPixels3250

        val mean3250 = MatOfDouble()
        val std3250 = MatOfDouble()
        Core.meanStdDev(prepared3250.normalizedFull3250, mean3250, std3250, prepared3250.validMaskFull3250)
        val contrast3250 = std3250.toArray().firstOrNull() ?: 0.0
        val glareSpanMm3250 = maxComponentSpanMm3250(
            prepared3250.glareMaskFull3250,
            pxPerMm3250 * analysisScale3250
        )

        val score3250 = (
                1.0 + (contrast3250 / 80.0).coerceIn(0.0, 0.5) -
                        (glareFraction3250 * 25.0).coerceAtMost(1.5) -
                        (darkFraction3250 * 8.0).coerceAtMost(1.0) -
                        (glareSpanMm3250 / 12.0).coerceAtMost(1.0)
                )

        darkMask3250.release()
        mean3250.release()
        std3250.release()
        prepared3250.release3250()

        return Score3250(
            score3250 = score3250,
            glareFraction3250 = glareFraction3250,
            maxGlareSpanMm3250 = glareSpanMm3250,
            darkClipFraction3250 = darkFraction3250,
            contrast3250 = contrast3250
        )
    }

    private fun maxComponentSpanMm3250(mask3250: Mat, pxPerMm3250: Double): Double {
        if (Core.countNonZero(mask3250) == 0) return 0.0
        val labels3250 = Mat()
        val stats3250 = Mat()
        val centroids3250 = Mat()
        val componentCount3250 = Imgproc.connectedComponentsWithStats(mask3250, labels3250, stats3250, centroids3250)
        var maxSpanPx3250 = 0.0
        for (label3250 in 1 until componentCount3250) {
            val width3250 = stats3250.get(label3250, Imgproc.CC_STAT_WIDTH)[0]
            val height3250 = stats3250.get(label3250, Imgproc.CC_STAT_HEIGHT)[0]
            maxSpanPx3250 = max(maxSpanPx3250, max(width3250, height3250))
        }
        labels3250.release()
        stats3250.release()
        centroids3250.release()
        return maxSpanPx3250 / pxPerMm3250
    }
}
