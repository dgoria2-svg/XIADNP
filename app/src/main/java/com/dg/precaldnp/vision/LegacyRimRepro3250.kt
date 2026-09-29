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
 * -> Scharr X/Y con escala 1/16
 * -> tensor de estructura local Jxx/Jyy/Jxy
 * -> integración Gaussiana local SOLO para orientación/coherencia
 * -> coherencia = (lambda1-lambda2)/(lambda1+lambda2)
 * -> amplitud tomada del gradiente RAW, no del tensor suavizado
 * -> ruteo H/V EXCLUSIVO por eje dominante
 * -> persistencia tangencial continua a ambos lados (2/4/6 px, tolerancia ±1 px)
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
    // Scharr: la suma del lóbulo positivo es 16.
    // 1/16 lleva un salto ideal 0->255 aproximadamente a 255.
    private const val SCHARR_SCALE_3250 = 1.0 / 16.0

    // La ventana del tensor puede ser amplia porque sólo estima orientación/coherencia.
    // NO se usa su energía suavizada para pintar la evidencia.
    private const val TENSOR_SIGMA_3250 = 2.0

    // Persistencia tangencial continua.
    // No binariza: sólo reduce la amplitud de evidencia que no se sostiene
    // a ambos lados siguiendo la tangente local.
    private val TANGENT_DISTANCES_PX_3250 = intArrayOf(2, 4, 6)
    private const val TANGENT_NORMAL_TOLERANCE_PX_3250 = 1
    private const val TANGENT_ORIENTATION_POWER_3250 = 4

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

        val gx3250 = Mat()
        val gy3250 = Mat()

        val jxxRaw3250 = Mat()
        val jyyRaw3250 = Mat()
        val jxyRaw3250 = Mat()

        val jxx3250 = Mat()
        val jyy3250 = Mat()
        val jxy3250 = Mat()

        return try {

            // IMPORTANTE:
            // Scharr trabaja sobre el gris RAW. No hay blur previo.
            // Queremos conservar la localización fina del borde del aro.
            Imgproc.Scharr(
                gray3250,
                gx3250,
                CvType.CV_32F,
                1,
                0,
                SCHARR_SCALE_3250,
                0.0
            )

            Imgproc.Scharr(
                gray3250,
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

            // El tensor sí se integra en una vecindad.
            // Esa suavización decide si la orientación local es coherente,
            // pero NO ensancha la evidencia final.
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

            val gxF3250 =
                readF323250(
                    gx3250
                )

            val gyF3250 =
                readF323250(
                    gy3250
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

            val hBaseF3250 =
                FloatArray(n3250)

            val vBaseF3250 =
                FloatArray(n3250)

            val normalXF3250 =
                FloatArray(n3250)

            val normalYF3250 =
                FloatArray(n3250)

            val eps3250 =
                1e-6f

            for (i3250 in 0 until n3250) {

                val gxV3250 =
                    gxF3250[i3250]

                val gyV3250 =
                    gyF3250[i3250]

                // Amplitud SIN suavizado espacial:
                // esto mantiene el borde fino.
                val rawStrength3250 =
                    sqrt(
                        gxV3250 * gxV3250 +
                                gyV3250 * gyV3250
                    )

                if (rawStrength3250 <= eps3250) {
                    continue
                }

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

                val coherence3250 =
                    (
                            disc3250 /
                                    (trace3250 + eps3250)
                            )
                        .coerceIn(
                            0f,
                            1f
                        )

                // Ángulo de la NORMAL dominante.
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

                // normal vertical -> borde horizontal -> H
                // normal horizontal -> borde vertical -> V
                val hWeight3250 =
                    sin3250 *
                            sin3250

                val vWeight3250 =
                    cos3250 *
                            cos3250

                // Cerca de 45 grados ambos pesos son parecidos.
                // En vez de premiar los dos canales, reducimos la evidencia.
                val axisDominance3250 =
                    kotlin.math.abs(
                        hWeight3250 -
                                vWeight3250
                    )

                val evidenceStrength3250 =
                    rawStrength3250 *
                            coherence3250 *
                            axisDominance3250

                val score3250 =
                    evidenceStrength3250
                        .coerceIn(
                            0f,
                            255f
                        )

                normalXF3250[i3250] =
                    cos3250

                normalYF3250[i3250] =
                    sin3250

                // Ruteo exclusivo:
                // un píxel no puede alimentar H y V simultáneamente.
                if (hWeight3250 >= vWeight3250) {

                    hBaseF3250[i3250] =
                        score3250

                } else {

                    vBaseF3250[i3250] =
                        score3250
                }
            }

            val hEvidenceU83250 =
                applyTangentialPersistence3250(
                    baseF3250 = hBaseF3250,
                    normalXF3250 = normalXF3250,
                    normalYF3250 = normalYF3250,
                    w3250 = w3250,
                    h3250 = h3250
                )

            val vEvidenceU83250 =
                applyTangentialPersistence3250(
                    baseF3250 = vBaseF3250,
                    normalXF3250 = normalXF3250,
                    normalYF3250 = normalYF3250,
                    w3250 = w3250,
                    h3250 = h3250
                )

            Evidence3250(
                hEvidenceU83250 =
                    hEvidenceU83250,
                vEvidenceU83250 =
                    vEvidenceU83250
            )

        } finally {

            gray3250.release()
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
