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
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Auditoría pura de evidencia direccional H/V.
 *
 * Objetivo:
 * limpiar la evidencia ANTES de cualquier score compuesto, máscara,
 * binario o detector.
 *
 * Flujo actual:
 * gray RAW
 * -> Gaussian 3x3
 * -> Scharr X/Y con escala física 1/32
 * -> tensor de estructura local Jxx/Jyy/Jxy
 * -> integración Gaussiana local
 * -> coherencia = (lambda1-lambda2)/(lambda1+lambda2)
 * -> energía coherente proyectada por orientación
 *
 * H recibe energía cuya normal dominante es vertical.
 * V recibe energía cuya normal dominante es horizontal.
 *
 * La textura local casi isotrópica tiende a coherencia baja y se apaga.
 *
 * No CLAHE.
 * No DoG.
 * No grad total mezclado.
 * No máscaras.
 * No binario.
 * No ridges/chains.
 *
 * Sólo se guardan H_EVIDENCE y V_EVIDENCE.
 */
object LegacyRimRepro3250 {

    private const val TAG = "LegacyRimRepro3250"
    private const val SCHARR_SCALE_3250 = 1.0 / 32.0
    private const val TENSOR_SIGMA_3250 = 2.0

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
        val gx3250 = Mat()
        val gy3250 = Mat()

        val jxxRaw3250 = Mat()
        val jyyRaw3250 = Mat()
        val jxyRaw3250 = Mat()

        val jxx3250 = Mat()
        val jyy3250 = Mat()
        val jxy3250 = Mat()

        return try {

            // Suavizado mínimo. No intentamos borrar textura acá;
            // la discriminación la hace la coherencia local.
            Imgproc.GaussianBlur(
                gray3250,
                blur3250,
                Size(
                    3.0,
                    3.0
                ),
                0.0
            )

            // Scharr normalizado por la suma de pesos (32) para conservar
            // una escala aproximadamente ligada al contraste de intensidad,
            // evitando renormalizar la imagen completa.
            Imgproc.Scharr(
                blur3250,
                gx3250,
                CvType.CV_32F,
                1,
                0,
                SCHARR_SCALE_3250,
                0.0
            )

            Imgproc.Scharr(
                blur3250,
                gy3250,
                CvType.CV_32F,
                0,
                1,
                SCHARR_SCALE_3250,
                0.0
            )

            Core.multiply(
                gx3250,
                gx3250,
                jxxRaw3250
            )

            Core.multiply(
                gy3250,
                gy3250,
                jyyRaw3250
            )

            Core.multiply(
                gx3250,
                gy3250,
                jxyRaw3250
            )

            // Integración local del tensor: la piel con microgradientes
            // en muchas direcciones tiende a Jxx ~= Jyy y baja coherencia.
            Imgproc.GaussianBlur(
                jxxRaw3250,
                jxx3250,
                Size(0.0, 0.0),
                TENSOR_SIGMA_3250
            )

            Imgproc.GaussianBlur(
                jyyRaw3250,
                jyy3250,
                Size(0.0, 0.0),
                TENSOR_SIGMA_3250
            )

            Imgproc.GaussianBlur(
                jxyRaw3250,
                jxy3250,
                Size(0.0, 0.0),
                TENSOR_SIGMA_3250
            )

            val jxxF3250 =
                readF323250(
                    jxx3250
                )

            val jyyF3250 =
                readF323250(
                    jyy3250
                )

            val jxyF3250 =
                readF323250(
                    jxy3250
                )

            val hEvidenceU83250 =
                ByteArray(n3250)

            val vEvidenceU83250 =
                ByteArray(n3250)

            val eps3250 =
                1e-6f

            for (i3250 in 0 until n3250) {

                val jxxV3250 =
                    jxxF3250[i3250]
                        .coerceAtLeast(0f)

                val jyyV3250 =
                    jyyF3250[i3250]
                        .coerceAtLeast(0f)

                val jxyV3250 =
                    jxyF3250[i3250]

                val trace3250 =
                    jxxV3250 +
                            jyyV3250

                if (trace3250 <= eps3250) {
                    continue
                }

                val diff3250 =
                    jxxV3250 -
                            jyyV3250

                val disc3250 =
                    sqrt(
                        diff3250 * diff3250 +
                                4f *
                                jxyV3250 *
                                jxyV3250
                    )

                val lambda13250 =
                    (
                            trace3250 +
                                    disc3250
                            ) *
                            0.5f

                val coherence3250 =
                    (
                            disc3250 /
                                    (trace3250 + eps3250)
                            )
                        .coerceIn(
                            0f,
                            1f
                        )

                // Ángulo de la normal dominante (eigenvector principal).
                val theta3250 =
                    0.5 *
                            atan2(
                                2.0 *
                                        jxyV3250.toDouble(),
                                diff3250.toDouble()
                            )

                val cos3250 =
                    cos(theta3250)
                        .toFloat()

                val sin3250 =
                    sin(theta3250)
                        .toFloat()

                // Proyección energética:
                // normal vertical => borde horizontal => H.
                // normal horizontal => borde vertical => V.
                val hWeight3250 =
                    sin3250 *
                            sin3250

                val vWeight3250 =
                    cos3250 *
                            cos3250

                val coherentStrength3250 =
                    sqrt(
                        lambda13250
                            .coerceAtLeast(0f)
                    ) *
                            coherence3250

                val h3250 =
                    (
                            coherentStrength3250 *
                                    hWeight3250
                            )
                        .toInt()
                        .coerceIn(
                            0,
                            255
                        )

                val v3250 =
                    (
                            coherentStrength3250 *
                                    vWeight3250
                            )
                        .toInt()
                        .coerceIn(
                            0,
                            255
                        )

                hEvidenceU83250[i3250] =
                    h3250.toByte()

                vEvidenceU83250[i3250] =
                    v3250.toByte()
            }

            Evidence3250(
                hEvidenceU83250 =
                    hEvidenceU83250,
                vEvidenceU83250 =
                    vEvidenceU83250
            )

        } finally {

            gray3250.release()
            blur3250.release()
            gx3250.release()
            gy3250.release()

            jxxRaw3250.release()
            jyyRaw3250.release()
            jxyRaw3250.release()

            jxx3250.release()
            jyy3250.release()
            jxy3250.release()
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
                        "source=STRUCTURE_TENSOR_RAW_GRAY " +
                        "scharrScale=$SCHARR_SCALE_3250 " +
                        "tensorSigma=$TENSOR_SIGMA_3250 " +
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
