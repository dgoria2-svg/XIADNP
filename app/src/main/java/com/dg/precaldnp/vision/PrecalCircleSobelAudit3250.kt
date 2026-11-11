package com.dg.precaldnp.vision

import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Experimento AISLADO, exclusivamente auditoria: mide el circulo A4 de 100 mm
 * directamente con gradiente radial Sobel, SIN Hough ni Canny.
 *
 * NO tiene autoridad metrica, NO participa del FIL y NO aporta fallback.
 * La lectura se limita al anillo predicho por los cuatro marcadores rectificados;
 * selecciona la transicion exterior de tinta oscura a papel claro.
 */
internal object PrecalCircleSobelAudit3250 {
    private const val AUDIT_SIDE3250 = 1080
    private const val RAYS3250 = 180
    private const val STEP_PX3250 = 0.5
    private const val MIN_GRADIENT3250 = 28.0

    data class Result3250(
        val radiusPx3250: Double,
        val pxPerMm3250: Double,
        val coverage3250: Double,
        val madPx3250: Double,
        val strokeWidthPx3250: Double,
        val acceptedRays3250: Int
    )

    fun measure3250(rectified3250: Mat, markerPxPerMm3250: Double): Result3250? {
        if (rectified3250.empty() || !markerPxPerMm3250.isFinite() ||
            markerPxPerMm3250 <= 0.0
        ) return null

        val gray3250 = Mat()
        val work3250 = Mat()
        val gx3250 = Mat()
        val gy3250 = Mat()
        try {
            when (rectified3250.channels()) {
                4 -> Imgproc.cvtColor(rectified3250, gray3250, Imgproc.COLOR_RGBA2GRAY)
                3 -> Imgproc.cvtColor(rectified3250, gray3250, Imgproc.COLOR_RGB2GRAY)
                1 -> rectified3250.copyTo(gray3250)
                else -> return null
            }
            Imgproc.resize(
                gray3250, work3250, Size(AUDIT_SIDE3250.toDouble(), AUDIT_SIDE3250.toDouble()),
                0.0, 0.0, Imgproc.INTER_AREA
            )
            Imgproc.GaussianBlur(work3250, work3250, Size(3.0, 3.0), 0.8)
            Imgproc.Sobel(work3250, gx3250, CvType.CV_32F, 1, 0, 3)
            Imgproc.Sobel(work3250, gy3250, CvType.CV_32F, 0, 1, 3)

            val width3250 = work3250.cols()
            val height3250 = work3250.rows()
            val gradX3250 = FloatArray(width3250 * height3250)
            val gradY3250 = FloatArray(width3250 * height3250)
            gx3250.get(0, 0, gradX3250)
            gy3250.get(0, 0, gradY3250)

            val imageScale3250 = width3250.toDouble() / rectified3250.cols()
            val cx3250 = width3250 * 0.5
            val cy3250 = height3250 * 0.5
            val expectedRadius3250 = 50.0 * markerPxPerMm3250 * imageScale3250
            val halfWindow3250 = (expectedRadius3250 * 0.035).coerceIn(7.0, 16.0)
            val minRadius3250 = expectedRadius3250 - halfWindow3250
            val maxRadius3250 = expectedRadius3250 + halfWindow3250

            val radii3250 = ArrayList<Double>(RAYS3250)
            val widths3250 = ArrayList<Double>(RAYS3250)
            for (angle3250 in 0 until 360 step 2) {
                val theta3250 = Math.toRadians(angle3250.toDouble())
                val ux3250 = cos(theta3250)
                val uy3250 = sin(theta3250)

                // Proyeccion radial del gradiente, interpolada bilinealmente:
                // positivo = tinta oscura -> papel claro al salir del circulo.
                fun radialGradient3250(radius3250: Double): Double {
                    val x3250 = cx3250 + radius3250 * ux3250
                    val y3250 = cy3250 + radius3250 * uy3250
                    val ix3250 = x3250.toInt()
                    val iy3250 = y3250.toInt()
                    if (ix3250 < 0 || iy3250 < 0 ||
                        ix3250 + 1 >= width3250 || iy3250 + 1 >= height3250
                    ) return 0.0
                    val fx3250 = x3250 - ix3250
                    val fy3250 = y3250 - iy3250
                    val i3250 = iy3250 * width3250 + ix3250
                    val wx0 = 1.0 - fx3250
                    val wy0 = 1.0 - fy3250
                    val ddx3250 =
                        gradX3250[i3250] * wx0 * wy0 +
                        gradX3250[i3250 + 1] * fx3250 * wy0 +
                        gradX3250[i3250 + width3250] * wx0 * fy3250 +
                        gradX3250[i3250 + width3250 + 1] * fx3250 * fy3250
                    val ddy3250 =
                        gradY3250[i3250] * wx0 * wy0 +
                        gradY3250[i3250 + 1] * fx3250 * wy0 +
                        gradY3250[i3250 + width3250] * wx0 * fy3250 +
                        gradY3250[i3250 + width3250 + 1] * fx3250 * fy3250
                    return ddx3250 * ux3250 + ddy3250 * uy3250
                }

                var positiveRadius3250 = Double.NaN
                var positiveStrength3250 = 0.0
                var radius3250 = minRadius3250
                while (radius3250 <= maxRadius3250) {
                    val response3250 = radialGradient3250(radius3250)
                    if (response3250 > positiveStrength3250) {
                        positiveStrength3250 = response3250
                        positiveRadius3250 = radius3250
                    }
                    radius3250 += STEP_PX3250
                }
                if (!positiveRadius3250.isFinite() ||
                    positiveStrength3250 < MIN_GRADIENT3250
                ) continue

                // Confirmacion de pared impresa: flanco interior blanco->negro
                // precediendo al flanco exterior negro->blanco.
                var negativeRadius3250 = Double.NaN
                var negativeStrength3250 = 0.0
                radius3250 = max(minRadius3250, positiveRadius3250 - 8.0)
                while (radius3250 <= positiveRadius3250 - 0.6) {
                    val response3250 = -radialGradient3250(radius3250)
                    if (response3250 > negativeStrength3250) {
                        negativeStrength3250 = response3250
                        negativeRadius3250 = radius3250
                    }
                    radius3250 += STEP_PX3250
                }
                if (!negativeRadius3250.isFinite() ||
                    negativeStrength3250 < MIN_GRADIENT3250
                ) continue

                val left3250 = radialGradient3250(positiveRadius3250 - STEP_PX3250)
                val right3250 = radialGradient3250(positiveRadius3250 + STEP_PX3250)
                val denominator3250 = left3250 - 2.0 * positiveStrength3250 + right3250
                val correction3250 = if (denominator3250 < -1e-3) {
                    (0.5 * STEP_PX3250 * (left3250 - right3250) / denominator3250)
                        .coerceIn(-STEP_PX3250, STEP_PX3250)
                } else 0.0
                val radiusFull3250 =
                    (positiveRadius3250 + correction3250) / imageScale3250
                radii3250 += radiusFull3250
                widths3250 += (positiveRadius3250 - negativeRadius3250) / imageScale3250
            }

            if (radii3250.size < (RAYS3250 * 0.65).toInt()) return null
            val firstMedian3250 = median3250(radii3250)
            val mad3250 = median3250(radii3250.map { abs(it - firstMedian3250) })
            val cutoff3250 = max(2.0, 4.0 * mad3250)
            val inliers3250 = radii3250.filter { abs(it - firstMedian3250) <= cutoff3250 }
            if (inliers3250.size < (RAYS3250 * 0.65).toInt()) return null

            val radiusFull3250 = median3250(inliers3250)
            return Result3250(
                radiusPx3250 = radiusFull3250,
                pxPerMm3250 = (2.0 * radiusFull3250) / 100.0,
                coverage3250 = inliers3250.size.toDouble() / RAYS3250,
                madPx3250 = median3250(inliers3250.map { abs(it - radiusFull3250) }),
                strokeWidthPx3250 = median3250(widths3250),
                acceptedRays3250 = inliers3250.size
            )
        } finally {
            gy3250.release()
            gx3250.release()
            work3250.release()
            gray3250.release()
        }
    }

    private fun median3250(values3250: List<Double>): Double {
        val sorted3250 = values3250.sorted()
        val mid3250 = sorted3250.size / 2
        return if (sorted3250.size % 2 == 0) {
            (sorted3250[mid3250 - 1] + sorted3250[mid3250]) * 0.5
        } else sorted3250[mid3250]
    }
}
