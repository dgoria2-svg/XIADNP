package com.dg.precaldnp.vision

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Reproducción aislada del viejo experimento rim_*.
 *
 * Contrato de esta rama:
 * - sólo auditoría visual;
 * - no modifica detectorInput ni ninguna autoridad del pipeline;
 * - usa exactamente el gray ROI recibido;
 * - genera Hscore, Vscore y edges para comparar contra los PNG históricos.
 *
 * Fórmulas verificadas pixel-a-pixel contra:
 *   rim_OD_Hscore / rim_OD_Vscore / rim_OD_edges
 *   rim_OI_Hscore / rim_OI_Vscore / rim_OI_edges
 */
object LegacyRimRepro3250 {

    private const val ORIENTATION_PENALTY_3250 = 0.60
    private const val CANNY_LOW_3250 = 50.0
    private const val CANNY_HIGH_3250 = 150.0

    data class Result3250(
        val hScoreU83250: ByteArray,
        val vScoreU83250: ByteArray,
        val edgesU83250: ByteArray
    )

    fun build3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): Result3250 {

        require(w3250 > 0 && h3250 > 0)
        require(grayU83250.size == w3250 * h3250)

        val gray3250 =
            Mat(h3250, w3250, CvType.CV_8UC1).apply {
                put(0, 0, grayU83250)
            }

        val gx3250 = Mat()
        val gy3250 = Mat()

        Imgproc.Scharr(
            gray3250,
            gx3250,
            CvType.CV_32F,
            1,
            0
        )

        Imgproc.Scharr(
            gray3250,
            gy3250,
            CvType.CV_32F,
            0,
            1
        )

        val absGx3250 = Mat()
        val absGy3250 = Mat()

        Core.absdiff(
            gx3250,
            Scalar(0.0),
            absGx3250
        )

        Core.absdiff(
            gy3250,
            Scalar(0.0),
            absGy3250
        )

        // H = max(|Gy| - 0.60 * |Gx|, 0)
        val gxPenalty3250 = Mat()
        Core.multiply(
            absGx3250,
            Scalar(ORIENTATION_PENALTY_3250),
            gxPenalty3250
        )

        val hRaw3250 = Mat()
        Core.subtract(
            absGy3250,
            gxPenalty3250,
            hRaw3250
        )

        Imgproc.threshold(
            hRaw3250,
            hRaw3250,
            0.0,
            0.0,
            Imgproc.THRESH_TOZERO
        )

        val hScore3250 = Mat()
        Core.normalize(
            hRaw3250,
            hScore3250,
            0.0,
            255.0,
            Core.NORM_MINMAX,
            CvType.CV_8U
        )

        // V = max(|Gx| - 0.60 * |Gy|, 0)
        val gyPenalty3250 = Mat()
        Core.multiply(
            absGy3250,
            Scalar(ORIENTATION_PENALTY_3250),
            gyPenalty3250
        )

        val vRaw3250 = Mat()
        Core.subtract(
            absGx3250,
            gyPenalty3250,
            vRaw3250
        )

        Imgproc.threshold(
            vRaw3250,
            vRaw3250,
            0.0,
            0.0,
            Imgproc.THRESH_TOZERO
        )

        val vScore3250 = Mat()
        Core.normalize(
            vRaw3250,
            vScore3250,
            0.0,
            255.0,
            Core.NORM_MINMAX,
            CvType.CV_8U
        )

        // Edges histórico:
        // Canny(gray, 50, 150, aperture=3, L2=false) + dilate CROSS 3x3.
        val canny3250 = Mat()

        Imgproc.Canny(
            gray3250,
            canny3250,
            CANNY_LOW_3250,
            CANNY_HIGH_3250,
            3,
            false
        )

        val cross3250 =
            Imgproc.getStructuringElement(
                Imgproc.MORPH_CROSS,
                Size(3.0, 3.0)
            )

        val edges3250 = Mat()

        Imgproc.dilate(
            canny3250,
            edges3250,
            cross3250
        )

        val result3250 =
            Result3250(
                hScoreU83250 = readU83250(hScore3250),
                vScoreU83250 = readU83250(vScore3250),
                edgesU83250 = readU83250(edges3250)
            )

        gray3250.release()
        gx3250.release()
        gy3250.release()
        absGx3250.release()
        absGy3250.release()
        gxPenalty3250.release()
        gyPenalty3250.release()
        hRaw3250.release()
        vRaw3250.release()
        hScore3250.release()
        vScore3250.release()
        canny3250.release()
        cross3250.release()
        edges3250.release()

        return result3250
    }

    private fun readU83250(mat3250: Mat): ByteArray {
        require(mat3250.type() == CvType.CV_8UC1)

        val out3250 =
            ByteArray(
                mat3250.rows() * mat3250.cols()
            )

        mat3250.get(
            0,
            0,
            out3250
        )

        return out3250
    }
}
