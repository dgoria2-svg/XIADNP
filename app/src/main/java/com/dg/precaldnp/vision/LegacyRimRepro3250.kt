package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.core.Core
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Camino experimental DNP rescatado desde los viejos rim_*.
 *
 * Ya no se conserva como "repro exacta" para comparar.
 * En esta rama es el camino que estamos desarrollando:
 *
 * gray
 *   -> Scharr X/Y
 *   -> separación direccional H/V
 *   -> normalización robusta + lift
 *   -> HARD / SOFT anatómico
 *   -> histéresis H/V combinada
 *   -> edge binario
 *
 * Sigue siendo AUDIT ONLY: todavía no cambia detectorInput ni métricas.
 */
object LegacyRimRepro3250 {

    private const val ORIENTATION_PENALTY_3250 = 0.60

    // Más fuerza para evidencia tenue/translúcida:
    // se evita que unos pocos máximos especulares aplasten todo el score.
    private const val SCORE_CAP_PCTL_3250 = 0.990f
    private const val SCORE_GAMMA_3250 = 0.70

    // Política anatómica existente del DNP:
    // HARD elimina; SOFT conserva sólo el 40%.
    private const val SOFT_KEEP_3250 = 0.40

    // Reconstrucción sobre max(H,V).
    // Reutilizamos la banda que ya existe en el EdgeMap DNP.
    private const val EDGE_STRONG_3250 = 85
    private const val EDGE_WEAK_3250 = 45

    data class Result3250(
        val hScoreU83250: ByteArray,
        val vScoreU83250: ByteArray,
        val edgesU83250: ByteArray,
        val hCapRaw3250: Float,
        val vCapRaw3250: Float,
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

        // ---------------------------------------------------------
        // H RAW
        //
        // Horizontal = domina Gy y penaliza Gx.
        // ---------------------------------------------------------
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

        // ---------------------------------------------------------
        // V RAW
        //
        // Vertical = domina Gx y penaliza Gy.
        // ---------------------------------------------------------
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

        // ---------------------------------------------------------
        // SCORE ROBUSTO
        //
        // Antes: NORM_MINMAX.
        //
        // Ahora:
        // - cap P99
        // - gamma 0.70 para levantar evidencia tenue
        // - HARD = 0
        // - SOFT = 40%
        // ---------------------------------------------------------
        val hBoosted3250 =
            robustDirectionalScore3250(
                raw32F3250 = hRaw3250,
                hardVetoMaskU83250 = hardVetoMaskU83250,
                softVetoMaskU83250 = softVetoMaskU83250
            )

        val vBoosted3250 =
            robustDirectionalScore3250(
                raw32F3250 = vRaw3250,
                hardVetoMaskU83250 = hardVetoMaskU83250,
                softVetoMaskU83250 = softVetoMaskU83250
            )

        // ---------------------------------------------------------
        // EDGE FINAL DE ESTA PRUEBA
        //
        // max(H,V) conserva cualquiera de las dos familias.
        // La histéresis sólo deja WEAK conectado a STRONG.
        // ---------------------------------------------------------
        val combinedScoreU83250 =
            ByteArray(n3250)

        for (i3250 in 0 until n3250) {

            val h3250 =
                hBoosted3250.scoreU83250[i3250].toInt() and 0xFF

            val v3250 =
                vBoosted3250.scoreU83250[i3250].toInt() and 0xFF

            combinedScoreU83250[i3250] =
                max(h3250, v3250).toByte()
        }

        val reconstructedU83250 =
            hysteresis8250(
                scoreU83250 = combinedScoreU83250,
                w3250 = w3250,
                h3250 = h3250,
                weak3250 = EDGE_WEAK_3250,
                strong3250 = EDGE_STRONG_3250
            )

        // Mantener el grosor visual del viejo rim_edges:
        // CROSS 3x3, pero HARD se reaplica después para no regenerar anatomía.
        val edgeMat3250 =
            Mat(h3250, w3250, CvType.CV_8UC1).apply {
                put(0, 0, reconstructedU83250)
            }

        val cross3250 =
            Imgproc.getStructuringElement(
                Imgproc.MORPH_CROSS,
                Size(3.0, 3.0)
            )

        val dilated3250 = Mat()

        Imgproc.dilate(
            edgeMat3250,
            dilated3250,
            cross3250
        )

        val edgesU83250 =
            readU83250(dilated3250)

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

        val result3250 =
            Result3250(
                hScoreU83250 = hBoosted3250.scoreU83250,
                vScoreU83250 = vBoosted3250.scoreU83250,
                edgesU83250 = edgesU83250,
                hCapRaw3250 = hBoosted3250.capRaw3250,
                vCapRaw3250 = vBoosted3250.capRaw3250,
                edgeNz3250 = edgeNz3250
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
        edgeMat3250.release()
        cross3250.release()
        dilated3250.release()

        return result3250
    }


    fun runAuditFromBitmap3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        roi3250: android.graphics.Rect,
        debugTag3250: String,
        hardVetoMaskU83250: ByteArray?,
        softVetoMaskU83250: ByteArray?
    ) {

        require(roi3250.width() > 0 && roi3250.height() > 0)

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
                    "LEGACY_RIM_REPRO3250 channels inesperados=${rgba3250.channels()}"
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
                    "pctl=99.0 gamma=0.70 softKeep=0.40 " +
                    "hCapRaw=${String.format(java.util.Locale.US, "%.1f", result3250.hCapRaw3250)} " +
                    "vCapRaw=${String.format(java.util.Locale.US, "%.1f", result3250.vCapRaw3250)} " +
                    "edgeNZ=${result3250.edgeNz3250}"
        )

        gray3250.release()
        rgba3250.release()
        roiBmp3250.recycle()
    }

    private fun u8ToBitmap3250(
        dataU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): Bitmap {

        require(dataU83250.size == w3250 * h3250)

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

    private data class BoostedScore3250(
        val scoreU83250: ByteArray,
        val capRaw3250: Float
    )

    private fun robustDirectionalScore3250(
        raw32F3250: Mat,
        hardVetoMaskU83250: ByteArray?,
        softVetoMaskU83250: ByteArray?
    ): BoostedScore3250 {

        require(raw32F3250.type() == CvType.CV_32FC1)

        val n3250 =
            raw32F3250.rows() *
                    raw32F3250.cols()

        val raw3250 =
            FloatArray(n3250)

        raw32F3250.get(
            0,
            0,
            raw3250
        )

        var positiveCount3250 = 0

        for (value3250 in raw3250) {
            if (value3250 > 0f && value3250.isFinite()) {
                positiveCount3250++
            }
        }

        if (positiveCount3250 == 0) {
            return BoostedScore3250(
                scoreU83250 = ByteArray(n3250),
                capRaw3250 = 1f
            )
        }

        val positives3250 =
            FloatArray(positiveCount3250)

        var p3250 = 0

        for (value3250 in raw3250) {
            if (value3250 > 0f && value3250.isFinite()) {
                positives3250[p3250++] = value3250
            }
        }

        positives3250.sort()

        val capIndex3250 =
            (
                    (positives3250.lastIndex.toDouble() *
                            SCORE_CAP_PCTL_3250.toDouble())
                    )
                .roundToInt()
                .coerceIn(
                    0,
                    positives3250.lastIndex
                )

        val capRaw3250 =
            positives3250[capIndex3250]
                .coerceAtLeast(1e-6f)

        val out3250 =
            ByteArray(n3250)

        for (i3250 in 0 until n3250) {

            val hardHit3250 =
                hardVetoMaskU83250 != null &&
                        (
                                hardVetoMaskU83250[i3250].toInt() and 0xFF
                                ) != 0

            if (hardHit3250) {
                out3250[i3250] = 0
                continue
            }

            val rawValue3250 =
                raw3250[i3250]
                    .coerceAtLeast(0f)

            val frac3250 =
                (
                        rawValue3250 /
                                capRaw3250
                        )
                    .coerceIn(
                        0f,
                        1f
                    )

            var score3250 =
                (
                        frac3250
                            .toDouble()
                            .pow(SCORE_GAMMA_3250) *
                                255.0
                        )
                    .roundToInt()
                    .coerceIn(
                        0,
                        255
                    )

            val softHit3250 =
                softVetoMaskU83250 != null &&
                        (
                                softVetoMaskU83250[i3250].toInt() and 0xFF
                                ) != 0

            if (softHit3250) {
                score3250 =
                    (
                            score3250 *
                                    SOFT_KEEP_3250
                            )
                        .roundToInt()
                        .coerceIn(
                            0,
                            255
                        )
            }

            out3250[i3250] =
                score3250.toByte()
        }

        return BoostedScore3250(
            scoreU83250 = out3250,
            capRaw3250 = capRaw3250
        )
    }

    private fun hysteresis8250(
        scoreU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        weak3250: Int,
        strong3250: Int
    ): ByteArray {

        val n3250 =
            w3250 * h3250

        require(scoreU83250.size == n3250)

        val output3250 =
            ByteArray(n3250)

        val queue3250 =
            IntArray(n3250)

        var head3250 = 0
        var tail3250 = 0

        for (i3250 in 0 until n3250) {

            val score3250 =
                scoreU83250[i3250].toInt() and 0xFF

            if (score3250 >= strong3250) {
                output3250[i3250] =
                    0xFF.toByte()

                queue3250[tail3250++] =
                    i3250
            }
        }

        while (head3250 < tail3250) {

            val i3250 =
                queue3250[head3250++]

            val x3250 =
                i3250 % w3250

            val y3250 =
                i3250 / w3250

            for (dy3250 in -1..1) {
                for (dx3250 in -1..1) {

                    if (
                        dx3250 == 0 &&
                        dy3250 == 0
                    ) {
                        continue
                    }

                    val xx3250 =
                        x3250 + dx3250

                    val yy3250 =
                        y3250 + dy3250

                    if (
                        xx3250 !in 0 until w3250 ||
                        yy3250 !in 0 until h3250
                    ) {
                        continue
                    }

                    val j3250 =
                        yy3250 * w3250 + xx3250

                    if (
                        (output3250[j3250].toInt() and 0xFF) != 0
                    ) {
                        continue
                    }

                    val score3250 =
                        scoreU83250[j3250].toInt() and 0xFF

                    if (score3250 < weak3250) {
                        continue
                    }

                    output3250[j3250] =
                        0xFF.toByte()

                    queue3250[tail3250++] =
                        j3250
                }
            }
        }

        return output3250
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
