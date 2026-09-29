package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.core.graphics.createBitmap
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Auditoría pura de evidencia direccional H/V.
 *
 * Objetivo:
 * limpiar la evidencia ANTES de cualquier score compuesto, máscara,
 * binario o detector.
 *
 * Flujo actual:
 * gray RAW
 * -> Sobel X/Y 3x3
 * -> V = |Gx| / 2, clip 0..255
 * -> H = |Gy| / 2, clip 0..255
 * -> Canny(gray, 60, 150, L2=true)
 *
 * H y V conservan amplitud física relativa entre capturas.
 * El binario nace del gray, no de binarizar H/V.
 * No hay normalización por imagen ni mezcla entre canales.
 *
 * No CLAHE.
 * No DoG.
 * No grad total mezclado.
 * No máscaras.
 * No ridges/chains.
 *
 * Se generan H_EVIDENCE, V_EVIDENCE y EDGE_BINARY desde el mismo gray.
 */
object LegacyRimRepro3250 {

    private const val TAG = "LegacyRimRepro3250"
    // Referencia directa de bordes_desde_foto.py:
    // V = |Sobel_x(gray)| / 2
    // H = |Sobel_y(gray)| / 2
    // EDGE = Canny(gray, 60, 150, L2gradient=true)
    private const val SOBEL_SCORE_SCALE_3250 = 0.5
    private const val CANNY_LOW_3250 = 60.0
    private const val CANNY_HIGH_3250 = 150.0

    data class Evidence3250(
        val hEvidenceU83250: ByteArray,
        val vEvidenceU83250: ByteArray,
        val edgeBinaryU83250: ByteArray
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

        val gx3250 =
            Mat()

        val gy3250 =
            Mat()

        val edge3250 =
            Mat()

        return try {

            // Exactamente la idea de bordes_desde_foto.py:
            // score sobre gray RAW, sin normalización por imagen.
            Imgproc.Sobel(
                gray3250,
                gx3250,
                CvType.CV_32F,
                1,
                0,
                3,
                SOBEL_SCORE_SCALE_3250,
                0.0
            )

            Imgproc.Sobel(
                gray3250,
                gy3250,
                CvType.CV_32F,
                0,
                1,
                3,
                SOBEL_SCORE_SCALE_3250,
                0.0
            )

            // El borde fino nace del gray, no del H/V fusionado.
            Imgproc.Canny(
                gray3250,
                edge3250,
                CANNY_LOW_3250,
                CANNY_HIGH_3250,
                3,
                true
            )

            val gxF3250 =
                readF323250(
                    gx3250
                )

            val gyF3250 =
                readF323250(
                    gy3250
                )

            val hEvidenceU83250 =
                ByteArray(n3250)

            val vEvidenceU83250 =
                ByteArray(n3250)

            for (i3250 in 0 until n3250) {

                val vScore3250 =
                    abs(
                        gxF3250[i3250]
                    )
                        .coerceIn(
                            0f,
                            255f
                        )
                        .roundToInt()

                val hScore3250 =
                    abs(
                        gyF3250[i3250]
                    )
                        .coerceIn(
                            0f,
                            255f
                        )
                        .roundToInt()

                vEvidenceU83250[i3250] =
                    vScore3250.toByte()

                hEvidenceU83250[i3250] =
                    hScore3250.toByte()
            }

            Evidence3250(
                hEvidenceU83250 =
                    hEvidenceU83250,
                vEvidenceU83250 =
                    vEvidenceU83250,
                edgeBinaryU83250 =
                    readU83250(
                        edge3250
                    )
            )

        } finally {

            gray3250.release()
            gx3250.release()
            gy3250.release()
            edge3250.release()
        }
    }

    fun runAuditFromBitmap3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        roi3250: android.graphics.Rect,
        debugTag3250: String,
        runTag3250: String? = null
    ) {

        val outputTag3250 =
            runTag3250
                ?.takeIf {
                    it.isNotBlank()
                }
                ?.let {
                    debugTag3250 +
                            "_" +
                            it
                }
                ?: debugTag3250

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
                    "LEGACY_REPRO_${outputTag3250}_H_EVIDENCE.png"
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
                    "LEGACY_REPRO_${outputTag3250}_V_EVIDENCE.png"
            )

            saveU83250(
                ctx3250 = ctx3250,
                dataU83250 =
                    evidence3250.edgeBinaryU83250,
                w3250 =
                    roi3250.width(),
                h3250 =
                    roi3250.height(),
                name3250 =
                    "LEGACY_REPRO_${outputTag3250}_EDGE_BINARY.png"
            )

            Log.d(
                TAG,
                "LEGACY_DIRECTIONAL_EVIDENCE3250[$outputTag3250] " +
                        "source=SOBEL_CANNY_REFERENCE " +
                        "sobelScale=$SOBEL_SCORE_SCALE_3250 " +
                        "canny=$CANNY_LOW_3250/$CANNY_HIGH_3250 " +
                        "formula=V_absGx_H_absGy " +
                        "hNZ=${countNonZero3250(evidence3250.hEvidenceU83250)} " +
                        "vNZ=${countNonZero3250(evidence3250.vEvidenceU83250)} " +
                        "edgeNZ=${countNonZero3250(evidence3250.edgeBinaryU83250)}"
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

    private fun readF323250(
        mat3250: Mat
    ): FloatArray {

        require(
            mat3250.type() ==
                    CvType.CV_32FC1
        )

        val out3250 =
            FloatArray(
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
