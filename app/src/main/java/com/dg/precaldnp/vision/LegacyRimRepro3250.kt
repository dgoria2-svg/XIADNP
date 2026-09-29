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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt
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
 * -> Gaussian opcional (sigma configurable)
 * -> Sobel X/Y 3x3
 * -> V = |Gx| / 2, clip 0..255
 * -> H = |Gy| / 2, clip 0..255
 *
 * H y V conservan amplitud física relativa entre capturas.
 * No hay normalización por imagen ni mezcla entre canales.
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
    // Score direccional base, deliberadamente simple y comparable con la referencia Python:
    // V = |Sobel_x(gray)| / 2
    // H = |Sobel_y(gray)| / 2
    //
    // El Gaussian previo queda como único ajuste de limpieza de textura.
    // 0.0 = gris RAW. Arrancamos en 0.8 para no borrar la doble pared del aro.
    private const val SCORE_GAUSS_SIGMA_3250 = 0.8
    private const val SOBEL_SCORE_SCALE_3250 = 0.5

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

        val grayForScore3250 =
            Mat()

        val gx3250 =
            Mat()

        val gy3250 =
            Mat()

        return try {

            // Único prefiltrado permitido en esta etapa.
            // Si sigma=0, usamos el gris RAW.
            if (SCORE_GAUSS_SIGMA_3250 > 0.0) {

                Imgproc.GaussianBlur(
                    gray3250,
                    grayForScore3250,
                    Size(0.0, 0.0),
                    SCORE_GAUSS_SIGMA_3250,
                    SCORE_GAUSS_SIGMA_3250
                )

            } else {

                gray3250.copyTo(
                    grayForScore3250
                )
            }

            // Referencia directa:
            // Vscore ~= |Sobel_x(gray)| / 2
            // Hscore ~= |Sobel_y(gray)| / 2
            Imgproc.Sobel(
                grayForScore3250,
                gx3250,
                CvType.CV_32F,
                1,
                0,
                3,
                SOBEL_SCORE_SCALE_3250,
                0.0
            )

            Imgproc.Sobel(
                grayForScore3250,
                gy3250,
                CvType.CV_32F,
                0,
                1,
                3,
                SOBEL_SCORE_SCALE_3250,
                0.0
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
                    vEvidenceU83250
            )

        } finally {

            gray3250.release()
            grayForScore3250.release()
            gx3250.release()
            gy3250.release()
        }
    }

    private fun applyTangentialPersistence3250(
        baseF3250: FloatArray,
        normalXF3250: FloatArray,
        normalYF3250: FloatArray,
        w3250: Int,
        h3250: Int
    ): ByteArray {

        val n3250 =
            w3250 * h3250

        require(baseF3250.size == n3250)
        require(normalXF3250.size == n3250)
        require(normalYF3250.size == n3250)

        val outU83250 =
            ByteArray(n3250)

        val eps3250 =
            1e-6f

        fun sideSupport3250(
            x3250: Int,
            y3250: Int,
            centerScore3250: Float,
            centerNx3250: Float,
            centerNy3250: Float,
            side3250: Int
        ): Float {

            // Tangente = normal rotada 90°.
            val tx3250 =
                -centerNy3250

            val ty3250 =
                centerNx3250

            var accumulated3250 =
                0f

            var samples3250 =
                0

            for (distancePx3250 in TANGENT_DISTANCES_PX_3250) {

                val direction3250 =
                    side3250.toFloat()

                val baseX3250 =
                    x3250.toFloat() +
                            tx3250 *
                            distancePx3250.toFloat() *
                            direction3250

                val baseY3250 =
                    y3250.toFloat() +
                            ty3250 *
                            distancePx3250.toFloat() *
                            direction3250

                var best3250 =
                    0f

                for (
                    normalOffset3250 in
                    -TANGENT_NORMAL_TOLERANCE_PX_3250..
                    TANGENT_NORMAL_TOLERANCE_PX_3250
                ) {

                    val xx3250 =
                        (
                                baseX3250 +
                                        centerNx3250 *
                                        normalOffset3250.toFloat()
                                )
                            .roundToInt()

                    val yy3250 =
                        (
                                baseY3250 +
                                        centerNy3250 *
                                        normalOffset3250.toFloat()
                                )
                            .roundToInt()

                    if (
                        xx3250 !in 0 until w3250 ||
                        yy3250 !in 0 until h3250
                    ) {
                        continue
                    }

                    val j3250 =
                        yy3250 *
                                w3250 +
                                xx3250

                    val neighborScore3250 =
                        baseF3250[j3250]

                    if (neighborScore3250 <= eps3250) {
                        continue
                    }

                    val neighborNx3250 =
                        normalXF3250[j3250]

                    val neighborNy3250 =
                        normalYF3250[j3250]

                    val orientationDot3250 =
                        abs(
                            centerNx3250 *
                                    neighborNx3250 +
                                    centerNy3250 *
                                    neighborNy3250
                        )
                            .coerceIn(
                                0f,
                                1f
                            )

                    var orientationCompat3250 =
                        1f

                    repeat(
                        TANGENT_ORIENTATION_POWER_3250
                    ) {
                        orientationCompat3250 *=
                            orientationDot3250
                    }

                    val amplitudeCompat3250 =
                        (
                                neighborScore3250 /
                                        centerScore3250
                                            .coerceAtLeast(1f)
                                )
                            .coerceIn(
                                0f,
                                1f
                            )

                    val support3250 =
                        amplitudeCompat3250 *
                                orientationCompat3250

                    if (support3250 > best3250) {
                        best3250 =
                            support3250
                    }
                }

                accumulated3250 +=
                    best3250

                samples3250++
            }

            return if (samples3250 > 0) {

                accumulated3250 /
                        samples3250.toFloat()

            } else {

                0f
            }
        }

        for (y3250 in 0 until h3250) {

            for (x3250 in 0 until w3250) {

                val i3250 =
                    y3250 *
                            w3250 +
                            x3250

                val centerScore3250 =
                    baseF3250[i3250]

                if (centerScore3250 <= eps3250) {
                    continue
                }

                val centerNx3250 =
                    normalXF3250[i3250]

                val centerNy3250 =
                    normalYF3250[i3250]

                val leftSupport3250 =
                    sideSupport3250(
                        x3250 = x3250,
                        y3250 = y3250,
                        centerScore3250 = centerScore3250,
                        centerNx3250 = centerNx3250,
                        centerNy3250 = centerNy3250,
                        side3250 = -1
                    )

                val rightSupport3250 =
                    sideSupport3250(
                        x3250 = x3250,
                        y3250 = y3250,
                        centerScore3250 = centerScore3250,
                        centerNx3250 = centerNx3250,
                        centerNy3250 = centerNy3250,
                        side3250 = 1
                    )

                // Se exige persistencia bilateral de forma continua,
                // no un umbral binario. La media geométrica castiga
                // con fuerza la evidencia aislada de un solo lado.
                val tangentSupport3250 =
                    sqrt(
                        leftSupport3250 *
                                rightSupport3250
                    )
                        .coerceIn(
                            0f,
                            1f
                        )

                val cleanScore3250 =
                    (
                            centerScore3250 *
                                    tangentSupport3250
                            )
                        .roundToInt()
                        .coerceIn(
                            0,
                            255
                        )

                outU83250[i3250] =
                    cleanScore3250.toByte()
            }
        }

        return outU83250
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

            Log.d(
                TAG,
                "LEGACY_DIRECTIONAL_EVIDENCE3250[$outputTag3250] " +
                        "source=SHARP_RAW_GRAD_TENSOR_TANGENT_PERSISTENCE " +
                        "scharrScale=$SCHARR_SCALE_3250 " +
                        "tensorSigma=$TENSOR_SIGMA_3250 " +
                        "exclusiveHV=true " +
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
