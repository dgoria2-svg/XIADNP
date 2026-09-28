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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Auditoría pura de evidencia legacy.
 *
 * Objetivo actual:
 * reproducir desde cero los H/V score históricos ANTES de cualquier
 * máscara, binarización, ridge, chain, anchor o detector.
 *
 * Flujo exacto buscado:
 * ROI -> BGR -> gray -> CLAHE(1.5, 8x8)
 * -> DoG RAW = abs(Gaussian sigma1 - Gaussian sigma6), SIN normalizar
 * -> Scharr Gx/Gy
 * -> grad = sqrt(gx^2 + gy^2)
 * -> vForce = max(|Gx| - 0.60|Gy|, 0)
 * -> hForce = max(|Gy| - 0.60|Gx|, 0)
 * -> grad/vForce/hForce normalizados P99.5
 * -> H = 0.70*DoGraw + 0.22*vForce + 0.08*hForce
 * -> V = 0.10*DoGraw + 0.42*grad + 0.16*vForce + 0.02*hForce
 *
 * Sólo se guardan H_EVIDENCE y V_EVIDENCE.
 */
object LegacyRimRepro3250 {

    private const val TAG = "LegacyRimRepro3250"
    private const val ORIENTATION_PENALTY_3250 = 0.60f
    private const val EVIDENCE_PCTL_3250 = 99.5

    data class Evidence3250(
        val hEvidenceU83250: ByteArray,
        val vEvidenceU83250: ByteArray
    )

    fun buildEvidence3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): Evidence3250 {

        val n3250 = w3250 * h3250

        require(w3250 > 0 && h3250 > 0)
        require(grayU83250.size == n3250)

        val gray3250 =
            Mat(h3250, w3250, CvType.CV_8UC1).apply {
                put(0, 0, grayU83250)
            }

        val claheGray3250 = Mat()
        val small3250 = Mat()
        val large3250 = Mat()
        val dog3250 = Mat()
        val gx3250 = Mat()
        val gy3250 = Mat()

        return try {

            val clahe3250 =
                Imgproc.createCLAHE(
                    1.5,
                    Size(8.0, 8.0)
                )

            clahe3250.apply(
                gray3250,
                claheGray3250
            )

            clahe3250.collectGarbage()

            // DoG histórico: ambos blur siguen siendo U8.
            // El absdiff resultante entra RAW al score, SIN P99.
            Imgproc.GaussianBlur(
                claheGray3250,
                small3250,
                Size(0.0, 0.0),
                1.0
            )

            Imgproc.GaussianBlur(
                claheGray3250,
                large3250,
                Size(0.0, 0.0),
                6.0
            )

            Core.absdiff(
                small3250,
                large3250,
                dog3250
            )

            Imgproc.Scharr(
                claheGray3250,
                gx3250,
                CvType.CV_32F,
                1,
                0
            )

            Imgproc.Scharr(
                claheGray3250,
                gy3250,
                CvType.CV_32F,
                0,
                1
            )

            val dogU83250 =
                readU83250(dog3250)

            val gxF3250 =
                readF323250(gx3250)

            val gyF3250 =
                readF323250(gy3250)

            val gradF3250 =
                FloatArray(n3250)

            val vForceF3250 =
                FloatArray(n3250)

            val hForceF3250 =
                FloatArray(n3250)

            for (i3250 in 0 until n3250) {

                val gxV3250 =
                    gxF3250[i3250]

                val gyV3250 =
                    gyF3250[i3250]

                val ax3250 =
                    abs(gxV3250)

                val ay3250 =
                    abs(gyV3250)

                gradF3250[i3250] =
                    sqrt(
                        gxV3250 * gxV3250 +
                                gyV3250 * gyV3250
                    )

                vForceF3250[i3250] =
                    (
                            ax3250 -
                                    ORIENTATION_PENALTY_3250 * ay3250
                            )
                        .coerceAtLeast(0f)

                hForceF3250[i3250] =
                    (
                            ay3250 -
                                    ORIENTATION_PENALTY_3250 * ax3250
                            )
                        .coerceAtLeast(0f)
            }

            val gradU83250 =
                normalizeFloatToU8Pctl3250(
                    gradF3250,
                    EVIDENCE_PCTL_3250
                )

            val vForceU83250 =
                normalizeFloatToU8Pctl3250(
                    vForceF3250,
                    EVIDENCE_PCTL_3250
                )

            val hForceU83250 =
                normalizeFloatToU8Pctl3250(
                    hForceF3250,
                    EVIDENCE_PCTL_3250
                )

            val hEvidenceU83250 =
                ByteArray(n3250)

            val vEvidenceU83250 =
                ByteArray(n3250)

            for (i3250 in 0 until n3250) {

                val dogV3250 =
                    dogU83250[i3250].toInt() and 0xFF

                val gradV3250 =
                    gradU83250[i3250].toInt() and 0xFF

                val vForceV3250 =
                    vForceU83250[i3250].toInt() and 0xFF

                val hForceV3250 =
                    hForceU83250[i3250].toInt() and 0xFF

                val h3250 =
                    (
                            0.70f * dogV3250 +
                                    0.22f * vForceV3250 +
                                    0.08f * hForceV3250
                            )
                        .roundToInt()
                        .coerceIn(0, 255)

                val v3250 =
                    (
                            0.10f * dogV3250 +
                                    0.42f * gradV3250 +
                                    0.16f * vForceV3250 +
                                    0.02f * hForceV3250
                            )
                        .roundToInt()
                        .coerceIn(0, 255)

                hEvidenceU83250[i3250] =
                    h3250.toByte()

                vEvidenceU83250[i3250] =
                    v3250.toByte()
            }

            Evidence3250(
                hEvidenceU83250 = hEvidenceU83250,
                vEvidenceU83250 = vEvidenceU83250
            )

        } finally {

            gray3250.release()
            claheGray3250.release()
            small3250.release()
            large3250.release()
            dog3250.release()
            gx3250.release()
            gy3250.release()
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
        val bgr3250 = Mat()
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
                        bgr3250,
                        Imgproc.COLOR_RGBA2BGR
                    )

                3 ->
                    rgba3250.copyTo(
                        bgr3250
                    )

                1 ->
                    Imgproc.cvtColor(
                        rgba3250,
                        bgr3250,
                        Imgproc.COLOR_GRAY2BGR
                    )

                else ->
                    error(
                        "LEGACY_RIM_REPRO3250 channels inesperados=" +
                                rgba3250.channels()
                    )
            }

            Imgproc.cvtColor(
                bgr3250,
                gray3250,
                Imgproc.COLOR_BGR2GRAY
            )

            val evidence3250 =
                buildEvidence3250(
                    grayU83250 = readU83250(gray3250),
                    w3250 = roi3250.width(),
                    h3250 = roi3250.height()
                )

            saveU83250(
                ctx3250 = ctx3250,
                dataU83250 = evidence3250.hEvidenceU83250,
                w3250 = roi3250.width(),
                h3250 = roi3250.height(),
                name3250 =
                    "LEGACY_REPRO_${debugTag3250}_H_EVIDENCE.png"
            )

            saveU83250(
                ctx3250 = ctx3250,
                dataU83250 = evidence3250.vEvidenceU83250,
                w3250 = roi3250.width(),
                h3250 = roi3250.height(),
                name3250 =
                    "LEGACY_REPRO_${debugTag3250}_V_EVIDENCE.png"
            )

            Log.d(
                TAG,
                "LEGACY_EVIDENCE3250[$debugTag3250] " +
                        "mode=RAW_DOG_P995_FORCES_ONLY " +
                        "hNZ=${countNonZero3250(evidence3250.hEvidenceU83250)} " +
                        "vNZ=${countNonZero3250(evidence3250.vEvidenceU83250)}"
            )

        } finally {

            gray3250.release()
            bgr3250.release()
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

    private fun normalizeFloatToU8Pctl3250(
        values3250: FloatArray,
        percentile3250: Double
    ): ByteArray {

        val nonZero3250 =
            FloatArray(values3250.size)

        var count3250 = 0

        for (v3250 in values3250) {

            if (v3250 > 0f) {
                nonZero3250[count3250++] =
                    v3250
            }
        }

        if (count3250 == 0) {
            return ByteArray(values3250.size)
        }

        val trimmed3250 =
            nonZero3250.copyOf(count3250)

        java.util.Arrays.sort(
            trimmed3250
        )

        val p3250 =
            percentile3250.coerceIn(
                0.0,
                100.0
            )

        val idx3250 =
            ceil(
                (count3250 - 1) *
                        (p3250 / 100.0)
            )
                .toInt()
                .coerceIn(
                    0,
                    count3250 - 1
                )

        val q3250 =
            trimmed3250[idx3250]
                .coerceAtLeast(1e-6f)

        val out3250 =
            ByteArray(values3250.size)

        for (i3250 in values3250.indices) {

            val scaled3250 =
                (
                        values3250[i3250] *
                                255.0f /
                                q3250
                        )
                    .roundToInt()
                    .coerceIn(
                        0,
                        255
                    )

            out3250[i3250] =
                scaled3250.toByte()
        }

        return out3250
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
