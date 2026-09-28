package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.core.graphics.createBitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Auditoría pura de evidencia direccional H/V.
 *
 * Objetivo:
 * verificar que los canales horizontal y vertical nazcan realmente separados
 * ANTES de cualquier score compuesto, máscara, binario o detector.
 *
 * Basado en el camino RIM_ONLY_ABLATION de 33494e4:
 *
 * gray RAW
 * -> Gaussian 3x3
 * -> Scharr X/Y
 * -> |Gx| / |Gy|
 * -> H = max(|Gy| - 0.60*|Gx|, 0)
 * -> V = max(|Gx| - 0.60*|Gy|, 0)
 *
 * No CLAHE.
 * No DoG.
 * No grad total.
 * No mezcla scoreTrans/scoreDark.
 * No máscaras.
 * No binario.
 * No ridges/chains.
 *
 * Sólo se guardan H_EVIDENCE y V_EVIDENCE.
 */
object LegacyRimRepro3250 {

    private const val TAG = "LegacyRimRepro3250"
    private const val ORIENTATION_PENALTY_3250 = 0.60

    data class Evidence3250(
        val hEvidenceU83250: ByteArray,
        val vEvidenceU83250: ByteArray
    )

    fun buildEvidence3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): Evidence3250 {

        val n3250 =
            w3250 * h3250

        require(w3250 > 0 && h3250 > 0)
        require(grayU83250.size == n3250)

        val gray3250 =
            Mat(h3250, w3250, CvType.CV_8UC1).apply {
                put(
                    0,
                    0,
                    grayU83250
                )
            }

        val blur3250 = Mat()
        val gx163250 = Mat()
        val gy163250 = Mat()
        val absGxU83250 = Mat()
        val absGyU83250 = Mat()
        val absGxF3250 = Mat()
        val absGyF3250 = Mat()
        val hForceF3250 = Mat()
        val vForceF3250 = Mat()
        val hEvidence3250 = Mat()
        val vEvidence3250 = Mat()

        return try {

            Imgproc.GaussianBlur(
                gray3250,
                blur3250,
                Size(
                    3.0,
                    3.0
                ),
                0.0
            )

            Imgproc.Scharr(
                blur3250,
                gx163250,
                CvType.CV_16S,
                1,
                0,
                1.0,
                0.0
            )

            Imgproc.Scharr(
                blur3250,
                gy163250,
                CvType.CV_16S,
                0,
                1,
                1.0,
                0.0
            )

            Core.convertScaleAbs(
                gx163250,
                absGxU83250
            )

            Core.convertScaleAbs(
                gy163250,
                absGyU83250
            )

            absGxU83250.convertTo(
                absGxF3250,
                CvType.CV_32F
            )

            absGyU83250.convertTo(
                absGyF3250,
                CvType.CV_32F
            )

            // H: borde aproximadamente horizontal => gradiente vertical.
            Core.addWeighted(
                absGyF3250,
                1.0,
                absGxF3250,
                -ORIENTATION_PENALTY_3250,
                0.0,
                hForceF3250
            )

            // V: borde aproximadamente vertical => gradiente horizontal.
            Core.addWeighted(
                absGxF3250,
                1.0,
                absGyF3250,
                -ORIENTATION_PENALTY_3250,
                0.0,
                vForceF3250
            )

            Imgproc.threshold(
                hForceF3250,
                hForceF3250,
                0.0,
                0.0,
                Imgproc.THRESH_TOZERO
            )

            Imgproc.threshold(
                vForceF3250,
                vForceF3250,
                0.0,
                0.0,
                Imgproc.THRESH_TOZERO
            )

            // Mismo comportamiento del camino histórico 33494e4:
            // no se renormaliza cada canal a 0..255.
            Core.convertScaleAbs(
                hForceF3250,
                hEvidence3250
            )

            Core.convertScaleAbs(
                vForceF3250,
                vEvidence3250
            )

            Evidence3250(
                hEvidenceU83250 =
                    readU83250(
                        hEvidence3250
                    ),
                vEvidenceU83250 =
                    readU83250(
                        vEvidence3250
                    )
            )

        } finally {

            gray3250.release()
            blur3250.release()
            gx163250.release()
            gy163250.release()
            absGxU83250.release()
            absGyU83250.release()
            absGxF3250.release()
            absGyF3250.release()
            hForceF3250.release()
            vForceF3250.release()
            hEvidence3250.release()
            vEvidence3250.release()
        }
    }

    fun runAuditFromBitmap3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        roi3250: android.graphics.Rect,
        debugTag3250: String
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

        try {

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

            val evidence3250 =
                buildEvidence3250(
                    grayU83250 =
                        readU83250(
                            gray3250
                        ),
                    w3250 =
                        roi3250.width(),
                    h3250 =
                        roi3250.height()
                )

            saveU83250(
                ctx3250 = ctx3250,
                dataU83250 =
                    evidence3250.hEvidenceU83250,
                w3250 =
                    roi3250.width(),
                h3250 =
                    roi3250.height(),
                name3250 =
                    "LEGACY_REPRO_${debugTag3250}_H_EVIDENCE.png"
            )

            saveU83250(
                ctx3250 = ctx3250,
                dataU83250 =
                    evidence3250.vEvidenceU83250,
                w3250 =
                    roi3250.width(),
                h3250 =
                    roi3250.height(),
                name3250 =
                    "LEGACY_REPRO_${debugTag3250}_V_EVIDENCE.png"
            )

            Log.d(
                TAG,
                "LEGACY_DIRECTIONAL_EVIDENCE3250[$debugTag3250] " +
                        "source=RAW_GRAY_GAUSS3_SCHARR " +
                        "crossPenalty=$ORIENTATION_PENALTY_3250 " +
                        "hNZ=${countNonZero3250(evidence3250.hEvidenceU83250)} " +
                        "vNZ=${countNonZero3250(evidence3250.vEvidenceU83250)}"
            )

        } finally {

            gray3250.release()
            rgba3250.release()
            roiBmp3250.recycle()
        }
    }

    private fun saveU83250(
        ctx3250: Context,
        dataU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        name3250: String
    ) {

        val bmp3250 =
            u8ToBitmap3250(
                dataU83250 = dataU83250,
                w3250 = w3250,
                h3250 = h3250
            )

        try {

            EdgeMapPolylineDebugRenderer3250
                .saveBitmapToGallery3250(
                    context = ctx3250,
                    bitmap = bmp3250,
                    name = name3250
                )

        } finally {

            bmp3250.recycle()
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
                dataU83250[i3250]
                    .toInt() and 0xFF

            pixels3250[i3250] =
                Color.rgb(
                    v3250,
                    v3250,
                    v3250
                )
        }

        return createBitmap(
            w3250,
            h3250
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

    private fun countNonZero3250(
        dataU83250: ByteArray
    ): Int {

        var count3250 = 0

        for (b3250 in dataU83250) {

            if (
                (b3250.toInt() and 0xFF) != 0
            ) {
                count3250++
            }
        }

        return count3250
    }
}
