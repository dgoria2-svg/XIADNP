package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Camino experimental DNP rescatado desde los viejos rim_*.
 *
 * Base recuperada:
 * - Scharr X/Y
 * - H = max(|Gy| - 0.60*|Gx|, 0)
 * - V = max(|Gx| - 0.60*|Gy|, 0)
 * - NORM_MINMAX
 * - Canny 50/150 + dilate CROSS 3x3
 *
 * Único agregado actual:
 * - máscaras anatómicas DNP
 *
 * Sigue siendo AUDIT ONLY.
 */
object LegacyRimRepro3250 {

    private const val ORIENTATION_PENALTY_3250 = 0.60
    private const val CANNY_LOW_3250 = 50.0
    private const val CANNY_HIGH_3250 = 150.0

    // SOFT no elimina: solamente baja la evidencia.
    private const val SOFT_KEEP_3250 = 0.40

    data class Result3250(
        val hScoreU83250: ByteArray,
        val vScoreU83250: ByteArray,
        val edgesU83250: ByteArray,
        val edgeNz3250: Int
    )

    fun build3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        hardVetoMaskU83250: ByteArray? = null,
        softVetoMaskU83250: ByteArray? = null
    ): Result3250 {

        val n3250 = w3250 * h3250

        require(w3250 > 0 && h3250 > 0)
        require(grayU83250.size == n3250)

        if (hardVetoMaskU83250 != null) {
            require(hardVetoMaskU83250.size == n3250)
        }

        if (softVetoMaskU83250 != null) {
            require(softVetoMaskU83250.size == n3250)
        }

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

        val hScoreU83250 =
            readU83250(
                hScore3250
            )

        val vScoreU83250 =
            readU83250(
                vScore3250
            )

        applyAnatomyMasksToScore3250(
            scoreU83250 = hScoreU83250,
            hardVetoMaskU83250 = hardVetoMaskU83250,
            softVetoMaskU83250 = softVetoMaskU83250
        )

        applyAnatomyMasksToScore3250(
            scoreU83250 = vScoreU83250,
            hardVetoMaskU83250 = hardVetoMaskU83250,
            softVetoMaskU83250 = softVetoMaskU83250
        )

        // Edge histórico intacto:
        // Canny(gray, 50, 150, aperture=3, L2=false) + CROSS 3x3.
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

        val edgesU83250 =
            readU83250(
                edges3250
            )

        // HARD sí se aplica al binario.
        // SOFT no: un edge binario no tiene nivel que atenuar sin cambiar
        // el comportamiento histórico.
        if (hardVetoMaskU83250 != null) {
            for (i3250 in edgesU83250.indices) {
                if (
                    (hardVetoMaskU83250[i3250].toInt() and 0xFF) != 0
                ) {
                    edgesU83250[i3250] = 0
                }
            }
        }

        val edgeNz3250 =
            edgesU83250.count {
                (it.toInt() and 0xFF) != 0
            }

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

        return Result3250(
            hScoreU83250 = hScoreU83250,
            vScoreU83250 = vScoreU83250,
            edgesU83250 = edgesU83250,
            edgeNz3250 = edgeNz3250
        )
    }

    fun runAuditFromBitmap3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        roi3250: android.graphics.Rect,
        debugTag3250: String,
        hardVetoMaskU83250: ByteArray?,
        softVetoMaskU83250: ByteArray?
    ) {

        require(
            roi3250.width() > 0 &&
                    roi3250.height() > 0
        )

        val roiBmp3250 =
            Bitmap.createBitmap(
                stillBmp3250,
                roi3250.left,
                roi3250.top,
                roi3250.width(),
                roi3250.height()
            )

        val rgba3250 = Mat()
        val gray3250 = Mat()

        Utils.bitmapToMat(
            roiBmp3250,
            rgba3250
        )

        when (rgba3250.channels()) {

            4 ->
                Imgproc.cvtColor(
                    rgba3250,
                    gray3250,
                    Imgproc.COLOR_RGBA2GRAY
                )

            3 ->
                Imgproc.cvtColor(
                    rgba3250,
                    gray3250,
                    Imgproc.COLOR_RGB2GRAY
                )

            1 ->
                rgba3250.copyTo(
                    gray3250
                )

            else ->
                error(
                    "LEGACY_RIM_REPRO3250 channels inesperados=" +
                            rgba3250.channels()
                )
        }

        val grayU83250 =
            readU83250(
                gray3250
            )

        val result3250 =
            build3250(
                grayU83250 = grayU83250,
                w3250 = roi3250.width(),
                h3250 = roi3250.height(),
                hardVetoMaskU83250 = hardVetoMaskU83250,
                softVetoMaskU83250 = softVetoMaskU83250
            )

        fun save3250(
            dataU83250: ByteArray,
            name3250: String
        ) {

            val bmp3250 =
                u8ToBitmap3250(
                    dataU83250 = dataU83250,
                    w3250 = roi3250.width(),
                    h3250 = roi3250.height()
                )

            EdgeMapPolylineDebugRenderer3250
                .saveBitmapToGallery3250(
                    context = ctx3250,
                    bitmap = bmp3250,
                    name = name3250
                )

            bmp3250.recycle()
        }

        save3250(
            result3250.hScoreU83250,
            "LEGACY_REPRO_${debugTag3250}_HSCORE.png"
        )

        save3250(
            result3250.vScoreU83250,
            "LEGACY_REPRO_${debugTag3250}_VSCORE.png"
        )

        save3250(
            result3250.edgesU83250,
            "LEGACY_REPRO_${debugTag3250}_EDGES.png"
        )

        Log.d(
            "LegacyRimRepro3250",
            "LEGACY_RIM_REPRO3250[$debugTag3250] " +
                    "source=GRAY_ORIGINAL " +
                    "base=NORM_MINMAX_CANNY_50_150 " +
                    "softKeep=$SOFT_KEEP_3250 " +
                    "edgeNZ=${result3250.edgeNz3250}"
        )

        gray3250.release()
        rgba3250.release()
        roiBmp3250.recycle()
    }

    private fun applyAnatomyMasksToScore3250(
        scoreU83250: ByteArray,
        hardVetoMaskU83250: ByteArray?,
        softVetoMaskU83250: ByteArray?
    ) {

        for (i3250 in scoreU83250.indices) {

            val hardHit3250 =
                hardVetoMaskU83250 != null &&
                        (
                                hardVetoMaskU83250[i3250].toInt() and 0xFF
                                ) != 0

            if (hardHit3250) {
                scoreU83250[i3250] = 0
                continue
            }

            val softHit3250 =
                softVetoMaskU83250 != null &&
                        (
                                softVetoMaskU83250[i3250].toInt() and 0xFF
                                ) != 0

            if (softHit3250) {

                val old3250 =
                    scoreU83250[i3250].toInt() and 0xFF

                val new3250 =
                    (old3250 * SOFT_KEEP_3250)
                        .toInt()
                        .coerceIn(
                            0,
                            255
                        )

                scoreU83250[i3250] =
                    new3250.toByte()
            }
        }
    }

    private fun u8ToBitmap3250(
        dataU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): Bitmap {

        require(
            dataU83250.size ==
                    w3250 * h3250
        )

        val pixels3250 =
            IntArray(
                dataU83250.size
            )

        for (i3250 in dataU83250.indices) {

            val v3250 =
                dataU83250[i3250].toInt() and 0xFF

            pixels3250[i3250] =
                Color.rgb(
                    v3250,
                    v3250,
                    v3250
                )
        }

        return Bitmap
            .createBitmap(
                w3250,
                h3250,
                Bitmap.Config.ARGB_8888
            )
            .apply {
                setPixels(
                    pixels3250,
                    0,
                    w3250,
                    0,
                    0,
                    w3250,
                    h3250
                )
            }
    }

    private fun readU83250(
        mat3250: Mat
    ): ByteArray {

        require(
            mat3250.type() ==
                    CvType.CV_8UC1
        )

        val out3250 =
            ByteArray(
                mat3250.rows() *
                        mat3250.cols()
            )

        mat3250.get(
            0,
            0,
            out3250
        )

        return out3250
    }
}
