package com.dg.precaldnp.vision

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.graphics.Rect
import android.provider.MediaStore
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Auditoría aislada del EdgeMap histórico de dnpapp que alimentaba
 * RimDetectorBlock3250.
 *
 * IMPORTANTE:
 * - No participa de la autoridad actual.
 * - 07/09/10/11 siguen siendo auditoría visual; 12 puede alimentar V10 en el camino experimental.
 * - Reproduce el edgePostU8 / "07_detector_input" histórico SIN aplicar máscaras.
 * - Las máscaras anatómicas actuales se usan solamente como overlay visual:
 *   SOFT verde transparente suave, HARD verde transparente más intenso.
 * - Ninguna máscara altera edgePostU8.
 *
 * Camino histórico:
 * gray -> Gaussian 3x3 -> Scharr X/Y -> max(absGx,absGy)
 * -> threshold adaptativo P95/minFrac 0.12
 * + Canny adaptativo
 * -> OR/max
 * -> close r=1 -> bridge horizontal gap<=5 (runs>=2)
 * -> dilate 1
 */
object DetectorBinaryEdgeAudit3250 {

    private const val TAG = "DetectorBinaryEdgeAudit3250"

    private const val BLUR_K_3250 = 3
    private const val SCHARR_WEIGHT_3250 = 1.0
    private const val CANNY_LOW_FRAC_3250 = 0.55
    private const val CANNY_HIGH_FRAC_3250 = 1.00
    private const val SCORE_PERCENTILE_3250 = 95.0
    private const val SCORE_MIN_FRAC_3250 = 0.12
    private const val CLOSE_RADIUS_3250 = 0
    private const val DILATE_ITERS_3250 = 0
    private const val BRIDGE_GAP_PX_3250 = 0
    private const val BRIDGE_MIN_RUN_PX_3250 = 2

    // EdgeMap RGB vectorial: cap P99, NMS, histeresis.
    // Umbrales iguales para ambos ojos; no elegir segun una captura aislada.
    private const val RGB_VECTOR_CAP_PCTL_3250 = 0.99
    private const val RGB_VECTOR_WEAK_3250 = 30
    private const val RGB_VECTOR_STRONG_3250 = 60

    // Experimento RGB V10: comprimir altas luces ANTES de Scharr/Di Zenzo.
    // Transformacion tonal monotona, sin inpainting ni borrado de pixeles.
    // La saturacion ya recortada por el sensor no puede recuperarse.
    private const val RGB_HIGHLIGHT_KNEE_3250 = 200.0
    private const val RGB_HIGHLIGHT_SLOPE_3250 = 0.30
    // Prueba pedida: comprimir altas luces antes de Scharr/Di Zenzo.
    // NO modificar la rama base; solo esta rama experimental.
    private const val RGB_HIGHLIGHT_COMPRESSION_ENABLED_3250 = true

    private fun compressRgbHighlights3250(
        bgr3250: Mat,
        n3250: Int
    ) {
        require(bgr3250.type() == CvType.CV_8UC3)
        val data3250 = ByteArray(n3250 * 3)
        bgr3250.get(0, 0, data3250)

        var brightRaw3250 = 0
        var clippedRaw3250 = 0
        var adjusted3250 = 0

        for (i3250 in 0 until n3250) {
            val k3250 = i3250 * 3
            val b3250 = data3250[k3250].toInt() and 0xff
            val g3250 = data3250[k3250 + 1].toInt() and 0xff
            val r3250 = data3250[k3250 + 2].toInt() and 0xff
            val y3250 = 0.114 * b3250 + 0.587 * g3250 + 0.299 * r3250

            if (y3250 >= 245.0) brightRaw3250++
            if (b3250 == 255 && g3250 == 255 && r3250 == 255) clippedRaw3250++

            if (y3250 <= RGB_HIGHLIGHT_KNEE_3250) continue

            val targetY3250 =
                RGB_HIGHLIGHT_KNEE_3250 +
                        RGB_HIGHLIGHT_SLOPE_3250 * (y3250 - RGB_HIGHLIGHT_KNEE_3250)

            // Un solo factor B/G/R para preservar la proporcion cromatica.
            val factor3250 = targetY3250 / y3250
            data3250[k3250] = (b3250 * factor3250).roundToInt().coerceIn(0, 255).toByte()
            data3250[k3250 + 1] = (g3250 * factor3250).roundToInt().coerceIn(0, 255).toByte()
            data3250[k3250 + 2] = (r3250 * factor3250).roundToInt().coerceIn(0, 255).toByte()
            adjusted3250++
        }

        bgr3250.put(0, 0, data3250)

        Log.d(
            TAG,
            "DNPAPP_RGB_HIGHLIGHT_COMPRESSION3250 " +
                    "knee=$RGB_HIGHLIGHT_KNEE_3250 slope=$RGB_HIGHLIGHT_SLOPE_3250 " +
                    "roiPx=$n3250 changedPx=$adjusted3250 " +
                    "originalLuma245Plus=$brightRaw3250 clippedWhite255=$clippedRaw3250 " +
                    "input=RGB output=RGB_COMPRESSED stage=BEFORE_SCHARR " +
                    "recoveryOfClippedDetail=false"
        )
    }

    data class Result3250(
        val edgePostU83250: ByteArray,
        val w3250: Int,
        val h3250: Int,
        val thrScore3250: Int,
        val rawNz3250: Int,
        val postNz3250: Int,
        val hardOverlapNz3250: Int,
        val softOverlapNz3250: Int
    )

    data class ColorResult3250(
        val edgePostU83250: ByteArray,
        val w3250: Int,
        val h3250: Int,
        val thrB3250: Int,
        val thrG3250: Int,
        val thrR3250: Int,
        val rawNz3250: Int,
        val postNz3250: Int
    )

    data class VectorColorResult3250(
        val edgePostU83250: ByteArray,
        val w3250: Int,
        val h3250: Int,
        val capMagnitude3250: Double,
        val weakNz3250: Int,
        val strongNz3250: Int,
        val rawNz3250: Int,
        val postNz3250: Int,
        // Magnitud RGB después de NMS, antes de normalizar/binzar.
        // Se expone sólo para construir el experimento 12 sin alterar el 10.
        val nmsMagnitude3250: FloatArray
    )
    data class CorridorResult3250(
        val edgeU83250: ByteArray,
        val w3250: Int,
        val h3250: Int,
        val inputNz3250: Int,
        val keptNz3250: Int,
        val halfWidthPx3250: Float
    )

    fun buildAndDump3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        roiRectGlobal3250: Rect,
        eyeLabel3250: String,
        hardVetoMaskU83250: ByteArray? = null,
        softVetoMaskU83250: ByteArray? = null
    ): Result3250 {
        val result3250 =
            build3250(
                stillBmp3250 = stillBmp3250,
                roiRectGlobal3250 = roiRectGlobal3250,
                hardVetoMaskU83250 = hardVetoMaskU83250,
                softVetoMaskU83250 = softVetoMaskU83250
            )

        saveU8Png3250(
            ctx3250 = ctx3250,
            dataU83250 = result3250.edgePostU83250,
            w3250 = result3250.w3250,
            h3250 = result3250.h3250,
            baseName3250 =
                "${eyeLabel3250}_EDGE_DNPAPP_07_DETECTOR_INPUT_NOMASK_3250"
        )

        val colorResult3250 =
            buildColorFused3250(
                stillBmp3250 = stillBmp3250,
                roiRectGlobal3250 = roiRectGlobal3250
            )

        saveU8Png3250(
            ctx3250 = ctx3250,
            dataU83250 = colorResult3250.edgePostU83250,
            w3250 = colorResult3250.w3250,
            h3250 = colorResult3250.h3250,
            baseName3250 =
                "${eyeLabel3250}_EDGE_DNPAPP_09_RGB_FUSED_BINARY_NOMASK_3250"
        )

        Log.d(
            TAG,
            "DNPAPP_RGB_EDGE3250[$eyeLabel3250] " +
                    "roi=${colorResult3250.w3250}x${colorResult3250.h3250} " +
                    "thrB=${colorResult3250.thrB3250} " +
                    "thrG=${colorResult3250.thrG3250} " +
                    "thrR=${colorResult3250.thrR3250} " +
                    "rawNZ=${colorResult3250.rawNz3250} " +
                    "postNZ=${colorResult3250.postNz3250} " +
                    "fusion=OR_BGR masksApplied=false"
        )

        val weakThreshold3250 = RGB_VECTOR_WEAK_3250
        val vectorResult3250 =
            buildVectorColorEdge3250(
                stillBmp3250 = stillBmp3250,
                roiRectGlobal3250 = roiRectGlobal3250,
                weakThreshold3250 = weakThreshold3250
            )

        saveU8Png3250(
            ctx3250 = ctx3250,
            dataU83250 = vectorResult3250.edgePostU83250,
            w3250 = vectorResult3250.w3250,
            h3250 = vectorResult3250.h3250,
            baseName3250 =
                "${eyeLabel3250}_EDGE_DNPAPP_10_RGB_VECTOR_P99_W${weakThreshold3250}_S${RGB_VECTOR_STRONG_3250}_NMS_NOMASK_3250"
        )

        Log.d(
            TAG,
            "DNPAPP_RGB_VECTOR_EDGE3250[$eyeLabel3250] " +
                    "roi=${vectorResult3250.w3250}x${vectorResult3250.h3250} " +
                    "capPctl=$RGB_VECTOR_CAP_PCTL_3250 " +
                    "capMag=${"%.3f".format(Locale.US, vectorResult3250.capMagnitude3250)} " +
                    "weak=$weakThreshold3250 " +
                    "strong=$RGB_VECTOR_STRONG_3250 " +
                    "weakNZ=${vectorResult3250.weakNz3250} " +
                    "strongNZ=${vectorResult3250.strongNz3250} " +
                    "rawNZ=${vectorResult3250.rawNz3250} " +
                    "postNZ=${vectorResult3250.postNz3250} " +
                    "fusion=DI_ZENZO_RGB nms=4dir masksApplied=false"
        )

        Log.d(
            TAG,
            "DNPAPP_EDGE3250[$eyeLabel3250] " +
                    "roi=${result3250.w3250}x${result3250.h3250} " +
                    "thr=${result3250.thrScore3250} " +
                    "pctl=$SCORE_PERCENTILE_3250 " +
                    "rawNZ=${result3250.rawNz3250} " +
                    "postNZ=${result3250.postNz3250} " +
                    "hardOverlap=${result3250.hardOverlapNz3250} " +
                    "softOverlap=${result3250.softOverlapNz3250} " +
                    "masksApplied=false"
        )

        return result3250
    }

    fun build3250(
        stillBmp3250: Bitmap,
        roiRectGlobal3250: Rect,
        hardVetoMaskU83250: ByteArray? = null,
        softVetoMaskU83250: ByteArray? = null
    ): Result3250 {

        val roi3250 =
            clampRect3250(
                roiRectGlobal3250,
                stillBmp3250.width,
                stillBmp3250.height
            )

        require(roi3250.width() > 4 && roi3250.height() > 4) {
            "DNPAPP_EDGE3250 ROI invalido ${roi3250.width()}x${roi3250.height()}"
        }

        val n3250 = roi3250.width() * roi3250.height()

        require(
            hardVetoMaskU83250 == null ||
                    hardVetoMaskU83250.size == n3250
        ) {
            "DNPAPP_EDGE3250 hard mask size mismatch expected=$n3250 actual=${hardVetoMaskU83250?.size}"
        }

        require(
            softVetoMaskU83250 == null ||
                    softVetoMaskU83250.size == n3250
        ) {
            "DNPAPP_EDGE3250 soft mask size mismatch expected=$n3250 actual=${softVetoMaskU83250?.size}"
        }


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
        val blur3250 = Mat()
        val gx163250 = Mat()
        val gy163250 = Mat()
        val absGx3250 = Mat()
        val absGy3250 = Mat()
        val score3250 = Mat()
        val scoreBin3250 = Mat()
        val canny3250 = Mat()
        val edgeRaw3250 = Mat()

        try {
            Utils.bitmapToMat(roiBmp3250, rgba3250)

            when (rgba3250.channels()) {
                4 -> Imgproc.cvtColor(rgba3250, bgr3250, Imgproc.COLOR_RGBA2BGR)
                3 -> rgba3250.copyTo(bgr3250)
                1 -> Imgproc.cvtColor(rgba3250, bgr3250, Imgproc.COLOR_GRAY2BGR)
                else -> error(
                    "DNPAPP_EDGE3250 channels inesperados=${rgba3250.channels()}"
                )
            }

            Imgproc.cvtColor(
                bgr3250,
                gray3250,
                Imgproc.COLOR_BGR2GRAY
            )

            Imgproc.GaussianBlur(
                gray3250,
                blur3250,
                Size(
                    BLUR_K_3250.toDouble(),
                    BLUR_K_3250.toDouble()
                ),
                0.0
            )

            Imgproc.Scharr(
                blur3250,
                gx163250,
                CvType.CV_16S,
                1,
                0,
                SCHARR_WEIGHT_3250,
                0.0
            )

            Imgproc.Scharr(
                blur3250,
                gy163250,
                CvType.CV_16S,
                0,
                1,
                SCHARR_WEIGHT_3250,
                0.0
            )

            org.opencv.core.Core.convertScaleAbs(
                gx163250,
                absGx3250
            )

            org.opencv.core.Core.convertScaleAbs(
                gy163250,
                absGy3250
            )

            org.opencv.core.Core.max(
                absGx3250,
                absGy3250,
                score3250
            )

            val scoreU83250 =
                matU8ToByteArray3250(score3250)

            val scoreThr3250 =
                computeScoreThreshold3250(
                    scoreU83250 = scoreU83250,
                    percentile3250 = SCORE_PERCENTILE_3250,
                    minFrac3250 = SCORE_MIN_FRAC_3250
                )

            Imgproc.threshold(
                score3250,
                scoreBin3250,
                scoreThr3250.toDouble(),
                255.0,
                Imgproc.THRESH_BINARY
            )

            val cannyHigh3250 =
                max(
                    10.0,
                    scoreThr3250 * CANNY_HIGH_FRAC_3250
                )

            val cannyLow3250 =
                max(
                    5.0,
                    cannyHigh3250 * CANNY_LOW_FRAC_3250
                )

            Imgproc.Canny(
                blur3250,
                canny3250,
                cannyLow3250,
                cannyHigh3250,
                3,
                false
            )

            org.opencv.core.Core.max(
                scoreBin3250,
                canny3250,
                edgeRaw3250
            )

            val edgePost3250 =
                postProcessEdgeU83250(
                    srcU83250 = edgeRaw3250,
                    closeRadius3250 = CLOSE_RADIUS_3250,
                    bridgeGapPx3250 = BRIDGE_GAP_PX_3250,
                    bridgeMinRunPx3250 = BRIDGE_MIN_RUN_PX_3250,
                    dilateIters3250 = DILATE_ITERS_3250
                )

            return try {
                val rawU83250 =
                    matU8ToByteArray3250(edgeRaw3250)

                // CONTRATO DE ESTA AUDITORÍA:
                // edgePostU8 queda EXACTAMENTE como sale del generador histórico.
                // HARD/SOFT no modifican ningún píxel.
                val postU83250 =
                    matU8ToByteArray3250(edgePost3250)

                var hardOverlap3250 = 0
                var softOverlap3250 = 0

                for (i3250 in postU83250.indices) {
                    if ((postU83250[i3250].toInt() and 0xFF) == 0) {
                        continue
                    }

                    if (
                        hardVetoMaskU83250 != null &&
                        (hardVetoMaskU83250[i3250].toInt() and 0xFF) != 0
                    ) {
                        hardOverlap3250++
                    }

                    if (
                        softVetoMaskU83250 != null &&
                        (softVetoMaskU83250[i3250].toInt() and 0xFF) != 0
                    ) {
                        softOverlap3250++
                    }
                }

                Result3250(
                    edgePostU83250 = postU83250,
                    w3250 = roi3250.width(),
                    h3250 = roi3250.height(),
                    thrScore3250 = scoreThr3250,
                    rawNz3250 = countNonZero3250(rawU83250),
                    postNz3250 = countNonZero3250(postU83250),
                    hardOverlapNz3250 = hardOverlap3250,
                    softOverlapNz3250 = softOverlap3250
                )
            } finally {
                edgePost3250.release()
            }
        } finally {
            listOf(
                rgba3250,
                bgr3250,
                gray3250,
                blur3250,
                gx163250,
                gy163250,
                absGx3250,
                absGy3250,
                score3250,
                scoreBin3250,
                canny3250,
                edgeRaw3250
            ).forEach {
                it.release()
            }

            roiBmp3250.recycle()
        }
    }



    /**
     * EdgeMap alternativo RGB vectorial.
     *
     * BGR -> Gaussian 3x3 por canal -> Scharr X/Y CV_32F ->
     * tensor de estructura de color (Di Zenzo) -> magnitud + dirección dominante ->
     * NMS 4-direcciones -> normalización P99 -> histéresis 30/60 en OD y OI.
     *
     * En este snapshot close=0, bridge=0 y dilate=0, por lo que la salida
     * refleja únicamente gradiente vectorial + NMS + histéresis.
     *
     * No usa GRAY, Canny, máscaras ni polilíneas.
     * Produce solamente el binario final de auditoría.
     */
    private fun buildVectorColorEdge3250(
        stillBmp3250: Bitmap,
        roiRectGlobal3250: Rect,
        weakThreshold3250: Int
    ): VectorColorResult3250 {
        require(weakThreshold3250 in 1 until RGB_VECTOR_STRONG_3250)

        val roi3250 =
            clampRect3250(
                roiRectGlobal3250,
                stillBmp3250.width,
                stillBmp3250.height
            )

        require(
            roi3250.width() > 4 &&
                    roi3250.height() > 4
        )

        val w3250 = roi3250.width()
        val h3250 = roi3250.height()
        val n3250 = w3250 * h3250

        val roiBmp3250 =
            Bitmap.createBitmap(
                stillBmp3250,
                roi3250.left,
                roi3250.top,
                w3250,
                h3250
            )

        val rgba3250 = Mat()
        val bgr3250 = Mat()
        val channels3250 = ArrayList<Mat>(3)

        val blurredChannels3250 = ArrayList<Mat>(3)
        val gxChannels3250 = ArrayList<Mat>(3)
        val gyChannels3250 = ArrayList<Mat>(3)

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
                        "DNPAPP_RGB_VECTOR_EDGE3250 channels inesperados=${rgba3250.channels()}"
                    )
            }

            // Compresion tonal activa: altas luces a gris claro, sin recuperar saturaciones.
            if (RGB_HIGHLIGHT_COMPRESSION_ENABLED_3250) {
                compressRgbHighlights3250(
                    bgr3250 = bgr3250,
                    n3250 = n3250
                )
            }

            org.opencv.core.Core.split(
                bgr3250,
                channels3250
            )

            require(channels3250.size == 3) {
                "DNPAPP_RGB_VECTOR_EDGE3250 esperaba BGR de 3 canales actual=${channels3250.size}"
            }

            for (channel3250 in channels3250) {
                val blur3250 = Mat()
                val gx3250 = Mat()
                val gy3250 = Mat()

                Imgproc.GaussianBlur(
                    channel3250,
                    blur3250,
                    Size(
                        BLUR_K_3250.toDouble(),
                        BLUR_K_3250.toDouble()
                    ),
                    0.0
                )

                Imgproc.Scharr(
                    blur3250,
                    gx3250,
                    CvType.CV_32F,
                    1,
                    0,
                    SCHARR_WEIGHT_3250,
                    0.0
                )

                Imgproc.Scharr(
                    blur3250,
                    gy3250,
                    CvType.CV_32F,
                    0,
                    1,
                    SCHARR_WEIGHT_3250,
                    0.0
                )

                blurredChannels3250.add(
                    blur3250
                )
                gxChannels3250.add(
                    gx3250
                )
                gyChannels3250.add(
                    gy3250
                )
            }

            val gxB3250 = FloatArray(n3250)
            val gxG3250 = FloatArray(n3250)
            val gxR3250 = FloatArray(n3250)

            val gyB3250 = FloatArray(n3250)
            val gyG3250 = FloatArray(n3250)
            val gyR3250 = FloatArray(n3250)

            gxChannels3250[0].get(0, 0, gxB3250)
            gxChannels3250[1].get(0, 0, gxG3250)
            gxChannels3250[2].get(0, 0, gxR3250)

            gyChannels3250[0].get(0, 0, gyB3250)
            gyChannels3250[1].get(0, 0, gyG3250)
            gyChannels3250[2].get(0, 0, gyR3250)

            val magnitude3250 =
                FloatArray(n3250)

            // Dirección del autovector dominante del tensor de color.
            // Es la dirección NORMAL al borde y, por lo tanto,
            // la dirección correcta para hacer Non-Maximum Suppression.
            val directionDeg3250 =
                FloatArray(n3250)

            for (i3250 in 0 until n3250) {
                val bx3250 =
                    gxB3250[i3250].toDouble()
                val gx3250 =
                    gxG3250[i3250].toDouble()
                val rx3250 =
                    gxR3250[i3250].toDouble()

                val by3250 =
                    gyB3250[i3250].toDouble()
                val gy3250 =
                    gyG3250[i3250].toDouble()
                val ry3250 =
                    gyR3250[i3250].toDouble()

                val gxx3250 =
                    bx3250 * bx3250 +
                            gx3250 * gx3250 +
                            rx3250 * rx3250

                val gyy3250 =
                    by3250 * by3250 +
                            gy3250 * gy3250 +
                            ry3250 * ry3250

                val gxy3250 =
                    bx3250 * by3250 +
                            gx3250 * gy3250 +
                            rx3250 * ry3250

                val diff3250 =
                    gxx3250 - gyy3250

                val disc3250 =
                    sqrt(
                        max(
                            0.0,
                            diff3250 * diff3250 +
                                    4.0 * gxy3250 * gxy3250
                        )
                    )

                val lambdaMax3250 =
                    0.5 * (
                            gxx3250 +
                                    gyy3250 +
                                    disc3250
                            )

                magnitude3250[i3250] =
                    sqrt(
                        max(
                            0.0,
                            lambdaMax3250
                        )
                    ).toFloat()

                // Di Zenzo: orientación del autovector asociado a lambdaMax.
                // atan2 devuelve [-PI, PI]; como una dirección de gradiente
                // es equivalente a +180 grados, normalizamos a [0, 180).
                var directionDegValue3250 =
                    Math.toDegrees(
                        0.5 *
                                atan2(
                                    2.0 * gxy3250,
                                    diff3250
                                )
                    )

                if (directionDegValue3250 < 0.0) {
                    directionDegValue3250 += 180.0
                }

                directionDeg3250[i3250] =
                    directionDegValue3250.toFloat()
            }

            // Conservamos exactamente el mismo cap robusto que en el snapshot
            // pre-NMS para no mover dos variables a la vez.
            val capMagnitude3250 =
                percentileFloat3250(
                    values3250 = magnitude3250,
                    percentile3250 = RGB_VECTOR_CAP_PCTL_3250
                )
                    .coerceAtLeast(
                        1e-6
                    )

            val nmsMagnitude3250 =
                nonMaximumSuppress4Dir3250(
                    magnitude3250 = magnitude3250,
                    directionDeg3250 = directionDeg3250,
                    w3250 = w3250,
                    h3250 = h3250
                )

            val normalizedU83250 =
                ByteArray(n3250)

            var weakNz3250 = 0
            var strongNz3250 = 0

            for (i3250 in 0 until n3250) {
                val normalized3250 =
                    (
                        nmsMagnitude3250[i3250].toDouble() /
                                capMagnitude3250 *
                                255.0
                        )
                        .coerceIn(
                            0.0,
                            255.0
                        )
                        .roundToInt()

                normalizedU83250[i3250] =
                    normalized3250
                        .toByte()

                if (
                    normalized3250 >=
                    weakThreshold3250
                ) {
                    weakNz3250++
                }

                if (
                    normalized3250 >=
                    RGB_VECTOR_STRONG_3250
                ) {
                    strongNz3250++
                }
            }

            val edgeRawU83250 =
                hysteresis8Connected3250(
                    normalizedU83250 = normalizedU83250,
                    w3250 = w3250,
                    h3250 = h3250,
                    weak3250 = weakThreshold3250,
                    strong3250 = RGB_VECTOR_STRONG_3250
                )

            val edgeRaw3250 =
                Mat(
                    h3250,
                    w3250,
                    CvType.CV_8UC1
                ).apply {
                    put(
                        0,
                        0,
                        edgeRawU83250
                    )
                }

            val edgePost3250 =
                try {
                    postProcessEdgeU83250(
                        srcU83250 = edgeRaw3250,
                        closeRadius3250 = CLOSE_RADIUS_3250,
                        bridgeGapPx3250 = BRIDGE_GAP_PX_3250,
                        bridgeMinRunPx3250 = BRIDGE_MIN_RUN_PX_3250,
                        dilateIters3250 = DILATE_ITERS_3250
                    )
                } finally {
                    edgeRaw3250.release()
                }

            return try {
                val postU83250 =
                    matU8ToByteArray3250(
                        edgePost3250
                    )

                VectorColorResult3250(
                    edgePostU83250 =
                        postU83250,
                    w3250 =
                        w3250,
                    h3250 =
                        h3250,
                    capMagnitude3250 =
                        capMagnitude3250,
                    weakNz3250 =
                        weakNz3250,
                    strongNz3250 =
                        strongNz3250,
                    rawNz3250 =
                        countNonZero3250(
                            edgeRawU83250
                        ),
                    postNz3250 =
                        countNonZero3250(
                            postU83250
                        ),
                    nmsMagnitude3250 =
                        nmsMagnitude3250
                )
            } finally {
                edgePost3250.release()
            }
        } finally {
            gyChannels3250.forEach {
                it.release()
            }

            gxChannels3250.forEach {
                it.release()
            }

            blurredChannels3250.forEach {
                it.release()
            }

            channels3250.forEach {
                it.release()
            }

            rgba3250.release()
            bgr3250.release()
            roiBmp3250.recycle()
        }
    }

    /**
     * SOLO V10 EXPERIMENTAL: normalizar la DENSIDAD antes de Di Zenzo/NMS.
     *
     * Nunca se estira ni se recorta el contenido: INTER_AREA en RGBA (misma
     * proporcion por ambos ejes) y reconstruccion de magnitud NMS en la
     * cuadricula ORIGINAL del ROI (INTER_LINEAR) para conservar V9/pupilas.
     *
     * No se debe confundir la magnitud reinterpolada con precision subpixel:
     * este camino prueba si la limpieza aporta evidencia util a V10.
     * La foto original sigue inalterada y el registro sigue en sus pixeles.
     */
    private fun buildSpatialNormalizedVector3250(
        stillBmp3250: Bitmap,
        roiRectGlobal3250: Rect,
        weakThreshold3250: Int,
        eyeLabel3250: String
    ): VectorColorResult3250 {

        val roi3250 = clampRect3250(
            roiRectGlobal3250,
            stillBmp3250.width,
            stillBmp3250.height
        )
        val sourceW3250 = roi3250.width()
        val sourceH3250 = roi3250.height()
        require(sourceW3250 > 4 && sourceH3250 > 4)

        // Equivalente a una imagen completa 2016x1512 (horizontal)
        // o 1512x2016 (vertical). No forzar 4:3 si el sensor no lo es.
        val frameTargetW3250 =
            if (stillBmp3250.width >= stillBmp3250.height) 2016 else 1512
        val frameTargetH3250 =
            if (stillBmp3250.width >= stillBmp3250.height) 1512 else 2016

        val scale3250 = min(
            1.0,
            min(
                frameTargetW3250.toDouble() / stillBmp3250.width.toDouble(),
                frameTargetH3250.toDouble() / stillBmp3250.height.toDouble()
            )
        )

        val scaledW3250 =
            (sourceW3250 * scale3250).roundToInt().coerceIn(5, sourceW3250)
        val scaledH3250 =
            (sourceH3250 * scale3250).roundToInt().coerceIn(5, sourceH3250)

        if (scaledW3250 == sourceW3250 && scaledH3250 == sourceH3250) {
            Log.d(
                TAG,
                "DNPAPP_RGB_SPATIAL_NORM3250[$eyeLabel3250] " +
                        "skipped=true frame=${stillBmp3250.width}x${stillBmp3250.height} " +
                        "roi=${sourceW3250}x${sourceH3250} reason=no_downscale_needed"
            )
            return buildVectorColorEdge3250(
                stillBmp3250,
                roi3250,
                weakThreshold3250
            )
        }

        val originalRoiBmp3250 = Bitmap.createBitmap(
            stillBmp3250,
            roi3250.left,
            roi3250.top,
            sourceW3250,
            sourceH3250
        )
        val inputRgba3250 = Mat()
        val scaledRgba3250 = Mat()
        var normalizedBmp3250: Bitmap? = null

        try {
            Utils.bitmapToMat(originalRoiBmp3250, inputRgba3250)
            Imgproc.resize(
                inputRgba3250,
                scaledRgba3250,
                Size(scaledW3250.toDouble(), scaledH3250.toDouble()),
                0.0,
                0.0,
                Imgproc.INTER_AREA
            )

            val smallBmp3250 = Bitmap.createBitmap(
                scaledW3250,
                scaledH3250,
                Bitmap.Config.ARGB_8888
            )
            normalizedBmp3250 = smallBmp3250
            Utils.matToBitmap(scaledRgba3250, smallBmp3250)

            // Mismo detector vectorial de siempre, en la resolucion normalizada.
            val smallVector3250 = buildVectorColorEdge3250(
                stillBmp3250 = smallBmp3250,
                roiRectGlobal3250 = Rect(0, 0, scaledW3250, scaledH3250),
                weakThreshold3250 = weakThreshold3250
            )

            val smallNms3250 = Mat(
                scaledH3250,
                scaledW3250,
                CvType.CV_32FC1
            )
            val fullNms3250 = Mat()
            val smallEdge3250 = Mat(
                scaledH3250,
                scaledW3250,
                CvType.CV_8UC1
            )
            val fullEdge3250 = Mat()

            try {
                smallNms3250.put(0, 0, smallVector3250.nmsMagnitude3250)
                Imgproc.resize(
                    smallNms3250,
                    fullNms3250,
                    Size(sourceW3250.toDouble(), sourceH3250.toDouble()),
                    0.0,
                    0.0,
                    Imgproc.INTER_LINEAR
                )

                smallEdge3250.put(0, 0, smallVector3250.edgePostU83250)
                Imgproc.resize(
                    smallEdge3250,
                    fullEdge3250,
                    Size(sourceW3250.toDouble(), sourceH3250.toDouble()),
                    0.0,
                    0.0,
                    Imgproc.INTER_NEAREST
                )

                val nmsOriginalCoords3250 = FloatArray(sourceW3250 * sourceH3250)
                fullNms3250.get(0, 0, nmsOriginalCoords3250)
                val edgeOriginalCoords3250 = ByteArray(sourceW3250 * sourceH3250)
                fullEdge3250.get(0, 0, edgeOriginalCoords3250)

                Log.d(
                    TAG,
                    "DNPAPP_RGB_SPATIAL_NORM3250[$eyeLabel3250] " +
                            "frame=${stillBmp3250.width}x${stillBmp3250.height} " +
                            "roiOriginal=${sourceW3250}x${sourceH3250} " +
                            "roiWorking=${scaledW3250}x${scaledH3250} " +
                            "scaleX=${scaledW3250.toDouble() / sourceW3250} " +
                            "scaleY=${scaledH3250.toDouble() / sourceH3250} " +
                            "returned=${sourceW3250}x${sourceH3250} " +
                            "down=INTER_AREA nmsBack=INTER_LINEAR " +
                            "binBack=INTER_NEAREST highlights=ON " +
                            "geometryV9Changed=false"
                )

                // Solo el vector NMS vuelve a la cuadricula original; el
                // P99 LOCAL y el corredor siguen en coordenadas de V9.
                return smallVector3250.copy(
                    w3250 = sourceW3250,
                    h3250 = sourceH3250,
                    nmsMagnitude3250 = nmsOriginalCoords3250,
                    edgePostU83250 = edgeOriginalCoords3250
                )
            } finally {
                fullEdge3250.release()
                smallEdge3250.release()
                fullNms3250.release()
                smallNms3250.release()
            }
        } finally {
            normalizedBmp3250?.recycle()
            scaledRgba3250.release()
            inputRgba3250.release()
            originalRoiBmp3250.recycle()
        }
    }

    /**
     * Non-Maximum Suppression clásico, cuantizado a 4 direcciones.
     *
     * Para cada píxel conserva la magnitud sólo si es un máximo local
     * a lo largo de la dirección del gradiente (normal al borde).
     *
     * No conecta, no dilata, no cierra huecos y no usa máscaras.
     */
    private fun nonMaximumSuppress4Dir3250(
        magnitude3250: FloatArray,
        directionDeg3250: FloatArray,
        w3250: Int,
        h3250: Int
    ): FloatArray {

        require(
            magnitude3250.size ==
                    w3250 * h3250
        )

        require(
            directionDeg3250.size ==
                    magnitude3250.size
        )

        val out3250 =
            FloatArray(
                magnitude3250.size
            )

        // Dejamos el borde exterior del ROI en cero porque no tiene
        // dos vecinos válidos para comparar.
        for (y3250 in 1 until h3250 - 1) {
            for (x3250 in 1 until w3250 - 1) {

                val idx3250 =
                    y3250 * w3250 +
                            x3250

                val m3250 =
                    magnitude3250[idx3250]

                if (m3250 <= 0.0f) {
                    continue
                }

                val angle3250 =
                    directionDeg3250[idx3250]
                        .toDouble()

                val n1Index3250: Int
                val n2Index3250: Int

                when {
                    angle3250 < 22.5 ||
                            angle3250 >= 157.5 -> {
                        // Gradiente horizontal.
                        n1Index3250 =
                            idx3250 - 1
                        n2Index3250 =
                            idx3250 + 1
                    }

                    angle3250 < 67.5 -> {
                        // Gradiente diagonal \.
                        n1Index3250 =
                            idx3250 - w3250 - 1
                        n2Index3250 =
                            idx3250 + w3250 + 1
                    }

                    angle3250 < 112.5 -> {
                        // Gradiente vertical.
                        n1Index3250 =
                            idx3250 - w3250
                        n2Index3250 =
                            idx3250 + w3250
                    }

                    else -> {
                        // Gradiente diagonal /.
                        n1Index3250 =
                            idx3250 - w3250 + 1
                        n2Index3250 =
                            idx3250 + w3250 - 1
                    }
                }

                if (
                    m3250 >=
                    magnitude3250[n1Index3250] &&
                    m3250 >=
                    magnitude3250[n2Index3250]
                ) {
                    out3250[idx3250] =
                        m3250
                }
            }
        }

        return out3250
    }

    /**
     * Auditoría 11: conserva del EdgeMap vectorial/NMS únicamente la evidencia
     * situada dentro de un corredor físico alrededor del FIL ya colocado por V9.
     *
     * No modifica el EdgeMap 10 ni la autoridad. No usa máscaras faciales.
     */
    fun buildAndDumpV9Corridor3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        roiRectGlobal3250: Rect,
        eyeLabel3250: String,
        v9FilPtsLocal3250: List<PointF>,
        v9PxPerMm3250: Float,
        corridorHalfWidthMm3250: Float = 5.0f
    ): CorridorResult3250? {
        if (
            v9FilPtsLocal3250.size < 8 ||
            !v9PxPerMm3250.isFinite() ||
            v9PxPerMm3250 <= 0.1f ||
            !corridorHalfWidthMm3250.isFinite() ||
            corridorHalfWidthMm3250 <= 0f
        ) {
            Log.w(
                TAG,
                "DNPAPP_RGB_VECTOR_CORRIDOR3250[$eyeLabel3250] skipped invalid_v9"
            )
            return null
        }

        val weakThreshold3250 = RGB_VECTOR_WEAK_3250
        val vector3250 =
            buildVectorColorEdge3250(
                stillBmp3250 = stillBmp3250,
                roiRectGlobal3250 = roiRectGlobal3250,
                weakThreshold3250 = weakThreshold3250
            )

        val w3250 = vector3250.w3250
        val h3250 = vector3250.h3250

        val edge3250 =
            Mat(
                h3250,
                w3250,
                CvType.CV_8UC1
            ).apply {
                put(
                    0,
                    0,
                    vector3250.edgePostU83250
                )
            }

        val corridorMask3250 =
            Mat.zeros(
                h3250,
                w3250,
                CvType.CV_8UC1
            )

        val filtered3250 =
            Mat()

        try {
            val halfWidthPx3250 =
                corridorHalfWidthMm3250 *
                        v9PxPerMm3250

            // Imgproc.line recibe espesor total. Para una banda aproximada
            // de +/-halfWidthPx usamos 2*halfWidth + 1.
            val strokePx3250 =
                (
                    2f *
                            halfWidthPx3250 +
                            1f
                    )
                    .roundToInt()
                    .coerceAtLeast(1)

            val cleanPts3250 =
                v9FilPtsLocal3250
                    .filter {
                        it.x.isFinite() &&
                                it.y.isFinite()
                    }

            if (cleanPts3250.size < 8) {
                Log.w(
                    TAG,
                    "DNPAPP_RGB_VECTOR_CORRIDOR3250[$eyeLabel3250] skipped insufficient_clean_v9"
                )
                return null
            }

            for (i3250 in cleanPts3250.indices) {
                val a3250 =
                    cleanPts3250[i3250]

                val b3250 =
                    cleanPts3250[
                        (i3250 + 1) %
                                cleanPts3250.size
                    ]

                Imgproc.line(
                    corridorMask3250,
                    Point(
                        a3250.x.toDouble(),
                        a3250.y.toDouble()
                    ),
                    Point(
                        b3250.x.toDouble(),
                        b3250.y.toDouble()
                    ),
                    Scalar(255.0),
                    strokePx3250,
                    Imgproc.LINE_8
                )
            }

            org.opencv.core.Core.bitwise_and(
                edge3250,
                corridorMask3250,
                filtered3250
            )

            val filteredU83250 =
                matU8ToByteArray3250(
                    filtered3250
                )

            val keptNz3250 =
                countNonZero3250(
                    filteredU83250
                )

            saveU8Png3250(
                ctx3250 = ctx3250,
                dataU83250 = filteredU83250,
                w3250 = w3250,
                h3250 = h3250,
                baseName3250 =
                    "${eyeLabel3250}_EDGE_DNPAPP_11_RGB_VECTOR_NMS_V9_CORRIDOR_5MM_3250"
            )

            Log.d(
                TAG,
                "DNPAPP_RGB_VECTOR_CORRIDOR3250[$eyeLabel3250] " +
                        "halfWidthMm=$corridorHalfWidthMm3250 " +
                        "halfWidthPx=${"%.2f".format(Locale.US, halfWidthPx3250)} " +
                        "inputNZ=${vector3250.postNz3250} " +
                        "keptNZ=$keptNz3250 " +
                        "removedNZ=${vector3250.postNz3250 - keptNz3250} " +
                        "authorityChanged=false"
            )

            return CorridorResult3250(
                edgeU83250 = filteredU83250,
                w3250 = w3250,
                h3250 = h3250,
                inputNz3250 = vector3250.postNz3250,
                keptNz3250 = keptNz3250,
                halfWidthPx3250 = halfWidthPx3250
            )
        } finally {
            filtered3250.release()
            corridorMask3250.release()
            edge3250.release()
        }
    }


    /**
     * Auditoría 12:
     *
     * RGB -> Di Zenzo -> NMS FLOAT -> corredor V9 +/-5 mm ->
     * P99 calculado SOLAMENTE dentro del corredor ->
     * normalización -> histéresis 30/85.
     *
     * A diferencia del 11, el threshold no nace del ROI completo.
     * La ceja/pelo/reflejos externos ya no elevan la escala antes de mirar
     * el sector nasal del aro.
     *
     * No usa máscaras, Canny, close, bridge, dilate ni findContours.
     */
    fun buildAndDumpV9CorridorLocalNormalized3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        roiRectGlobal3250: Rect,
        eyeLabel3250: String,
        v9FilPtsLocal3250: List<PointF>,
        v9PxPerMm3250: Float,
        corridorHalfWidthMm3250: Float = 5.0f,
        spatialNormalized3250: Boolean = false
    ): CorridorResult3250? {

        if (
            v9FilPtsLocal3250.size < 8 ||
            !v9PxPerMm3250.isFinite() ||
            v9PxPerMm3250 <= 0.1f ||
            !corridorHalfWidthMm3250.isFinite() ||
            corridorHalfWidthMm3250 <= 0f
        ) {
            Log.w(
                TAG,
                "DNPAPP_RGB_VECTOR_LOCAL_CORRIDOR3250[$eyeLabel3250] skipped invalid_v9"
            )
            return null
        }

        val weakThreshold3250 = RGB_VECTOR_WEAK_3250
        val vector3250 =
            if (spatialNormalized3250) {
                buildSpatialNormalizedVector3250(
                    stillBmp3250 = stillBmp3250,
                    roiRectGlobal3250 = roiRectGlobal3250,
                    weakThreshold3250 = weakThreshold3250,
                    eyeLabel3250 = eyeLabel3250
                )
            } else {
                buildVectorColorEdge3250(
                    stillBmp3250 = stillBmp3250,
                    roiRectGlobal3250 = roiRectGlobal3250,
                    weakThreshold3250 = weakThreshold3250
                )
            }

        val w3250 = vector3250.w3250
        val h3250 = vector3250.h3250
        val n3250 = w3250 * h3250

        val halfWidthPx3250 =
            corridorHalfWidthMm3250 *
                    v9PxPerMm3250

        val strokePx3250 =
            (
                2f *
                        halfWidthPx3250 +
                        1f
                )
                .roundToInt()
                .coerceAtLeast(1)

        val cleanPts3250 =
            v9FilPtsLocal3250
                .filter {
                    it.x.isFinite() &&
                            it.y.isFinite()
                }

        if (cleanPts3250.size < 8) {
            Log.w(
                TAG,
                "DNPAPP_RGB_VECTOR_LOCAL_CORRIDOR3250[$eyeLabel3250] skipped insufficient_clean_v9"
            )
            return null
        }

        val corridorMask3250 =
            Mat.zeros(
                h3250,
                w3250,
                CvType.CV_8UC1
            )

        try {
            for (i3250 in cleanPts3250.indices) {
                val a3250 =
                    cleanPts3250[i3250]

                val b3250 =
                    cleanPts3250[
                        (i3250 + 1) %
                                cleanPts3250.size
                    ]

                Imgproc.line(
                    corridorMask3250,
                    Point(
                        a3250.x.toDouble(),
                        a3250.y.toDouble()
                    ),
                    Point(
                        b3250.x.toDouble(),
                        b3250.y.toDouble()
                    ),
                    Scalar(255.0),
                    strokePx3250,
                    Imgproc.LINE_8
                )
            }

            val corridorMaskU83250 =
                matU8ToByteArray3250(
                    corridorMask3250
                )

            var corridorCount3250 = 0
            for (i3250 in 0 until n3250) {
                if (
                    (corridorMaskU83250[i3250].toInt() and 0xFF) != 0
                ) {
                    corridorCount3250++
                }
            }

            if (corridorCount3250 <= 0) {
                Log.w(
                    TAG,
                    "DNPAPP_RGB_VECTOR_LOCAL_CORRIDOR3250[$eyeLabel3250] skipped empty_corridor"
                )
                return null
            }

            // Incluimos también ceros NMS que caen dentro del corredor.
            // Así P99 representa al corredor completo y no sólo al 1% superior
            // de las crestas que ya sobrevivieron.
            val corridorMagnitudes3250 =
                FloatArray(
                    corridorCount3250
                )

            var j3250 = 0
            for (i3250 in 0 until n3250) {
                if (
                    (corridorMaskU83250[i3250].toInt() and 0xFF) == 0
                ) {
                    continue
                }

                corridorMagnitudes3250[j3250++] =
                    vector3250.nmsMagnitude3250[i3250]
            }

            val localCapMagnitude3250 =
                percentileFloat3250(
                    values3250 = corridorMagnitudes3250,
                    percentile3250 = RGB_VECTOR_CAP_PCTL_3250
                )
                    .coerceAtLeast(
                        1e-6
                    )

            val normalizedU83250 =
                ByteArray(
                    n3250
                )

            var weakNz3250 = 0
            var strongNz3250 = 0

            for (i3250 in 0 until n3250) {
                if (
                    (corridorMaskU83250[i3250].toInt() and 0xFF) == 0
                ) {
                    continue
                }

                val normalized3250 =
                    (
                        vector3250.nmsMagnitude3250[i3250].toDouble() /
                                localCapMagnitude3250 *
                                255.0
                        )
                        .coerceIn(
                            0.0,
                            255.0
                        )
                        .roundToInt()

                normalizedU83250[i3250] =
                    normalized3250
                        .toByte()

                if (
                    normalized3250 >=
                    weakThreshold3250
                ) {
                    weakNz3250++
                }

                if (
                    normalized3250 >=
                    RGB_VECTOR_STRONG_3250
                ) {
                    strongNz3250++
                }
            }

            // La histéresis corre sobre una imagen donde fuera del corredor = 0.
            // Por lo tanto nada exterior puede conectar o rescatar evidencia.
            val edgeU83250 =
                hysteresis8Connected3250(
                    normalizedU83250 = normalizedU83250,
                    w3250 = w3250,
                    h3250 = h3250,
                    weak3250 = weakThreshold3250,
                    strong3250 = RGB_VECTOR_STRONG_3250
                )

            val keptNz3250 =
                countNonZero3250(
                    edgeU83250
                )

            saveU8Png3250(
                ctx3250 = ctx3250,
                dataU83250 = edgeU83250,
                w3250 = w3250,
                h3250 = h3250,
                baseName3250 =
                    if (spatialNormalized3250) {
                        "${eyeLabel3250}_EDGE_DNPAPP_13_RGB_SPATIAL_2016_LOCALP99_W${weakThreshold3250}_S${RGB_VECTOR_STRONG_3250}_3250"
                    } else {
                        "${eyeLabel3250}_EDGE_DNPAPP_12_RGB_VECTOR_NMS_V9_CORRIDOR_LOCALP99_W${weakThreshold3250}_S${RGB_VECTOR_STRONG_3250}_3250"
                    }
            )

            Log.d(
                TAG,
                "DNPAPP_RGB_VECTOR_LOCAL_CORRIDOR3250[$eyeLabel3250] " +
                        "halfWidthMm=$corridorHalfWidthMm3250 " +
                        "spatialNormalized=$spatialNormalized3250 " +
                        "halfWidthPx=${"%.2f".format(Locale.US, halfWidthPx3250)} " +
                        "corridorPx=$corridorCount3250 " +
                        "globalCap=${"%.3f".format(Locale.US, vector3250.capMagnitude3250)} " +
                        "localCap=${"%.3f".format(Locale.US, localCapMagnitude3250)} " +
                        "weak=$weakThreshold3250 strong=$RGB_VECTOR_STRONG_3250 " +
                        "weakNZ=$weakNz3250 strongNZ=$strongNz3250 keptNZ=$keptNz3250 " +
                        "source=NMS_FLOAT_THEN_CORRIDOR_THEN_LOCAL_P99"
            )

            return CorridorResult3250(
                edgeU83250 = edgeU83250,
                w3250 = w3250,
                h3250 = h3250,
                inputNz3250 =
                    countNonZeroFloat3250(
                        vector3250.nmsMagnitude3250
                    ),
                keptNz3250 = keptNz3250,
                halfWidthPx3250 = halfWidthPx3250
            )
        } finally {
            corridorMask3250.release()
        }
    }

    private fun countNonZeroFloat3250(
        values3250: FloatArray
    ): Int {
        var n3250 = 0

        values3250.forEach {
            if (
                it.isFinite() &&
                it > 0f
            ) {
                n3250++
            }
        }

        return n3250
    }

    private fun percentileFloat3250(
        values3250: FloatArray,
        percentile3250: Double
    ): Double {

        require(values3250.isNotEmpty())

        val sorted3250 =
            values3250.copyOf()

        sorted3250.sort()

        val p3250 =
            percentile3250
                .coerceIn(
                    0.0,
                    1.0
                )

        val index3250 =
            (
                (sorted3250.size - 1) *
                        p3250
                )
                .roundToInt()
                .coerceIn(
                    0,
                    sorted3250.size - 1
                )

        return sorted3250[index3250]
            .toDouble()
    }

    /**
     * Histéresis clásica sin adelgazar:
     * STRONG entra seguro; WEAK entra sólo si está 8-conectado a algún STRONG.
     *
     * La salida sigue siendo binaria 0/255 y conserva el espesor que luego
     * controla el postproceso histórico.
     */
    private fun hysteresis8Connected3250(
        normalizedU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        weak3250: Int,
        strong3250: Int
    ): ByteArray {

        require(
            normalizedU83250.size ==
                    w3250 * h3250
        )

        require(
            weak3250 in 1..254 &&
                    strong3250 in (weak3250 + 1)..255
        )

        val n3250 =
            normalizedU83250.size

        val out3250 =
            ByteArray(n3250)

        val weakMask3250 =
            BooleanArray(n3250)

        val queue3250 =
            IntArray(n3250)

        var head3250 = 0
        var tail3250 = 0

        for (i3250 in 0 until n3250) {
            val v3250 =
                normalizedU83250[i3250]
                    .toInt() and 0xFF

            if (v3250 >= weak3250) {
                weakMask3250[i3250] = true
            }

            if (v3250 >= strong3250) {
                out3250[i3250] =
                    0xFF.toByte()

                queue3250[tail3250++] =
                    i3250
            }
        }

        val dx3250 =
            intArrayOf(
                -1, 0, 1,
                -1,    1,
                -1, 0, 1
            )

        val dy3250 =
            intArrayOf(
                -1, -1, -1,
                 0,      0,
                 1,  1,  1
            )

        while (head3250 < tail3250) {
            val idx3250 =
                queue3250[head3250++]

            val x3250 =
                idx3250 % w3250

            val y3250 =
                idx3250 / w3250

            for (k3250 in 0 until 8) {
                val xx3250 =
                    x3250 + dx3250[k3250]

                val yy3250 =
                    y3250 + dy3250[k3250]

                if (
                    xx3250 !in 0 until w3250 ||
                    yy3250 !in 0 until h3250
                ) {
                    continue
                }

                val nIdx3250 =
                    yy3250 * w3250 +
                            xx3250

                if (
                    !weakMask3250[nIdx3250] ||
                    (
                        out3250[nIdx3250]
                            .toInt() and 0xFF
                    ) != 0
                ) {
                    continue
                }

                out3250[nIdx3250] =
                    0xFF.toByte()

                queue3250[tail3250++] =
                    nIdx3250
            }
        }

        return out3250
    }

    private data class ChannelRawEdge3250(
        val edgeRaw3250: Mat,
        val threshold3250: Int
    )

    /**
     * Auditoría COLOR:
     * - mismo ROI, misma resolución;
     * - B, G y R se procesan por separado con el detector histórico;
     * - se fusionan los TRES binarios RAW por OR/max;
     * - el postproceso se ejecuta UNA sola vez sobre la fusión;
     * - no usa máscaras.
     *
     * No produce imágenes intermedias por canal. Sólo el binario final.
     */
    private fun buildColorFused3250(
        stillBmp3250: Bitmap,
        roiRectGlobal3250: Rect
    ): ColorResult3250 {

        val roi3250 =
            clampRect3250(
                roiRectGlobal3250,
                stillBmp3250.width,
                stillBmp3250.height
            )

        require(
            roi3250.width() > 4 &&
                    roi3250.height() > 4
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
        val channels3250 = ArrayList<Mat>(3)

        var bRaw3250: ChannelRawEdge3250? = null
        var gRaw3250: ChannelRawEdge3250? = null
        var rRaw3250: ChannelRawEdge3250? = null

        val bgMax3250 = Mat()
        val rgbRaw3250 = Mat()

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
                        "DNPAPP_RGB_EDGE3250 channels inesperados=${rgba3250.channels()}"
                    )
            }

            org.opencv.core.Core.split(
                bgr3250,
                channels3250
            )

            require(channels3250.size == 3) {
                "DNPAPP_RGB_EDGE3250 esperaba BGR de 3 canales actual=${channels3250.size}"
            }

            // OpenCV BGR:
            // 0 = B
            // 1 = G
            // 2 = R
            val bBuilt3250 =
                buildHistoricalRawEdgeFromSingleChannel3250(
                    channels3250[0]
                )
            bRaw3250 = bBuilt3250

            val gBuilt3250 =
                buildHistoricalRawEdgeFromSingleChannel3250(
                    channels3250[1]
                )
            gRaw3250 = gBuilt3250

            val rBuilt3250 =
                buildHistoricalRawEdgeFromSingleChannel3250(
                    channels3250[2]
                )
            rRaw3250 = rBuilt3250

            org.opencv.core.Core.max(
                bBuilt3250.edgeRaw3250,
                gBuilt3250.edgeRaw3250,
                bgMax3250
            )

            org.opencv.core.Core.max(
                bgMax3250,
                rBuilt3250.edgeRaw3250,
                rgbRaw3250
            )

            val rgbPost3250 =
                postProcessEdgeU83250(
                    srcU83250 = rgbRaw3250,
                    closeRadius3250 = CLOSE_RADIUS_3250,
                    bridgeGapPx3250 = BRIDGE_GAP_PX_3250,
                    bridgeMinRunPx3250 = BRIDGE_MIN_RUN_PX_3250,
                    dilateIters3250 = DILATE_ITERS_3250
                )

            return try {
                val rawU83250 =
                    matU8ToByteArray3250(
                        rgbRaw3250
                    )

                val postU83250 =
                    matU8ToByteArray3250(
                        rgbPost3250
                    )

                ColorResult3250(
                    edgePostU83250 = postU83250,
                    w3250 = roi3250.width(),
                    h3250 = roi3250.height(),
                    thrB3250 = bBuilt3250.threshold3250,
                    thrG3250 = gBuilt3250.threshold3250,
                    thrR3250 = rBuilt3250.threshold3250,
                    rawNz3250 =
                        countNonZero3250(
                            rawU83250
                        ),
                    postNz3250 =
                        countNonZero3250(
                            postU83250
                        )
                )
            } finally {
                rgbPost3250.release()
            }
        } finally {
            bRaw3250
                ?.edgeRaw3250
                ?.release()

            gRaw3250
                ?.edgeRaw3250
                ?.release()

            rRaw3250
                ?.edgeRaw3250
                ?.release()

            bgMax3250.release()
            rgbRaw3250.release()

            channels3250.forEach {
                it.release()
            }

            rgba3250.release()
            bgr3250.release()
            roiBmp3250.recycle()
        }
    }

    /**
     * Detector histórico aplicado a UN canal U8.
     *
     * channel -> Gaussian 3x3 -> Scharr -> score P95/minFrac
     * + Canny adaptativo -> OR.
     *
     * No hace close/bridge/dilate: eso se hace después de fusionar B/G/R.
     */
    private fun buildHistoricalRawEdgeFromSingleChannel3250(
        channelU83250: Mat
    ): ChannelRawEdge3250 {

        require(
            channelU83250.type() ==
                    CvType.CV_8UC1
        ) {
            "DNPAPP_RGB_EDGE3250 esperaba canal CV_8UC1 type=${channelU83250.type()}"
        }

        val blur3250 = Mat()
        val gx163250 = Mat()
        val gy163250 = Mat()
        val absGx3250 = Mat()
        val absGy3250 = Mat()
        val score3250 = Mat()
        val scoreBin3250 = Mat()
        val canny3250 = Mat()
        val edgeRaw3250 = Mat()

        try {
            Imgproc.GaussianBlur(
                channelU83250,
                blur3250,
                Size(
                    BLUR_K_3250.toDouble(),
                    BLUR_K_3250.toDouble()
                ),
                0.0
            )

            Imgproc.Scharr(
                blur3250,
                gx163250,
                CvType.CV_16S,
                1,
                0,
                SCHARR_WEIGHT_3250,
                0.0
            )

            Imgproc.Scharr(
                blur3250,
                gy163250,
                CvType.CV_16S,
                0,
                1,
                SCHARR_WEIGHT_3250,
                0.0
            )

            org.opencv.core.Core.convertScaleAbs(
                gx163250,
                absGx3250
            )

            org.opencv.core.Core.convertScaleAbs(
                gy163250,
                absGy3250
            )

            org.opencv.core.Core.max(
                absGx3250,
                absGy3250,
                score3250
            )

            val scoreU83250 =
                matU8ToByteArray3250(
                    score3250
                )

            val threshold3250 =
                computeScoreThreshold3250(
                    scoreU83250 = scoreU83250,
                    percentile3250 = SCORE_PERCENTILE_3250,
                    minFrac3250 = SCORE_MIN_FRAC_3250
                )

            Imgproc.threshold(
                score3250,
                scoreBin3250,
                threshold3250.toDouble(),
                255.0,
                Imgproc.THRESH_BINARY
            )

            val cannyHigh3250 =
                max(
                    10.0,
                    threshold3250 *
                            CANNY_HIGH_FRAC_3250
                )

            val cannyLow3250 =
                max(
                    5.0,
                    cannyHigh3250 *
                            CANNY_LOW_FRAC_3250
                )

            Imgproc.Canny(
                blur3250,
                canny3250,
                cannyLow3250,
                cannyHigh3250,
                3,
                false
            )

            org.opencv.core.Core.max(
                scoreBin3250,
                canny3250,
                edgeRaw3250
            )

            return ChannelRawEdge3250(
                edgeRaw3250 = edgeRaw3250,
                threshold3250 = threshold3250
            )
        } finally {
            listOf(
                blur3250,
                gx163250,
                gy163250,
                absGx3250,
                absGy3250,
                score3250,
                scoreBin3250,
                canny3250
            ).forEach {
                it.release()
            }
        }
    }

    private fun postProcessEdgeU83250(
        srcU83250: Mat,
        closeRadius3250: Int,
        bridgeGapPx3250: Int,
        bridgeMinRunPx3250: Int,
        dilateIters3250: Int
    ): Mat {

        val work3250 = Mat()
        srcU83250.copyTo(work3250)

        if (closeRadius3250 > 0) {
            val k3250 =
                2 * closeRadius3250 + 1

            val kernel3250 =
                Imgproc.getStructuringElement(
                    Imgproc.MORPH_ELLIPSE,
                    Size(
                        k3250.toDouble(),
                        k3250.toDouble()
                    )
                )

            Imgproc.morphologyEx(
                work3250,
                work3250,
                Imgproc.MORPH_CLOSE,
                kernel3250
            )

            kernel3250.release()
        }

        val bridged3250 =
            bridgeHorizontalGaps3250(
                srcU83250 = work3250,
                maxGapPx3250 = bridgeGapPx3250,
                minRunPx3250 = bridgeMinRunPx3250
            )

        work3250.release()

        if (dilateIters3250 > 0) {
            val kernel3250 =
                Imgproc.getStructuringElement(
                    Imgproc.MORPH_ELLIPSE,
                    Size(3.0, 3.0)
                )

            Imgproc.dilate(
                bridged3250,
                bridged3250,
                kernel3250,
                Point(-1.0, -1.0),
                dilateIters3250
            )

            kernel3250.release()
        }

        return bridged3250
    }

    private fun bridgeHorizontalGaps3250(
        srcU83250: Mat,
        maxGapPx3250: Int,
        minRunPx3250: Int
    ): Mat {

        val w3250 = srcU83250.cols()
        val h3250 = srcU83250.rows()

        val arr3250 =
            ByteArray(
                w3250 * h3250
            )

        srcU83250.get(
            0,
            0,
            arr3250
        )

        fun isOn3250(
            x3250: Int,
            y3250: Int
        ): Boolean =
            (
                arr3250[
                    y3250 * w3250 +
                            x3250
                ].toInt() and 0xFF
            ) != 0

        fun setOn3250(
            x3250: Int,
            y3250: Int
        ) {
            arr3250[
                y3250 * w3250 +
                        x3250
            ] = 0xFF.toByte()
        }

        for (y3250 in 0 until h3250) {

            var x3250 = 0

            while (x3250 < w3250) {

                if (!isOn3250(x3250, y3250)) {
                    x3250++
                    continue
                }

                var run1End3250 = x3250

                while (
                    run1End3250 + 1 < w3250 &&
                    isOn3250(
                        run1End3250 + 1,
                        y3250
                    )
                ) {
                    run1End3250++
                }

                val run1Len3250 =
                    run1End3250 - x3250 + 1

                val gapStart3250 =
                    run1End3250 + 1

                var gapEnd3250 =
                    gapStart3250

                while (
                    gapEnd3250 < w3250 &&
                    !isOn3250(
                        gapEnd3250,
                        y3250
                    )
                ) {
                    gapEnd3250++
                }

                if (gapEnd3250 >= w3250) {
                    x3250 =
                        run1End3250 + 1
                    continue
                }

                val run2Start3250 =
                    gapEnd3250

                var run2End3250 =
                    run2Start3250

                while (
                    run2End3250 + 1 < w3250 &&
                    isOn3250(
                        run2End3250 + 1,
                        y3250
                    )
                ) {
                    run2End3250++
                }

                val run2Len3250 =
                    run2End3250 - run2Start3250 + 1

                val gapLen3250 =
                    run2Start3250 - gapStart3250

                if (
                    run1Len3250 >= minRunPx3250 &&
                    run2Len3250 >= minRunPx3250 &&
                    gapLen3250 in 1..maxGapPx3250
                ) {
                    for (
                        xx3250 in
                        gapStart3250 until run2Start3250
                    ) {
                        setOn3250(
                            xx3250,
                            y3250
                        )
                    }
                }

                x3250 =
                    run2End3250 + 1
            }
        }

        return Mat(
            h3250,
            w3250,
            CvType.CV_8UC1
        ).apply {
            put(
                0,
                0,
                arr3250
            )
        }
    }

    private fun computeScoreThreshold3250(
        scoreU83250: ByteArray,
        percentile3250: Double,
        minFrac3250: Double
    ): Int {

        val hist3250 =
            IntArray(256)

        var maxV3250 = 0

        for (b3250 in scoreU83250) {

            val v3250 =
                b3250.toInt() and 0xFF

            hist3250[v3250]++

            if (v3250 > maxV3250) {
                maxV3250 = v3250
            }
        }

        if (maxV3250 <= 0) {
            return 1
        }

        val target3250 =
            (
                scoreU83250.size *
                        (
                            percentile3250 /
                                    100.0
                        )
            ).roundToInt()

        var acc3250 = 0
        var pctl3250 = maxV3250

        for (v3250 in 0..255) {

            acc3250 +=
                hist3250[v3250]

            if (acc3250 >= target3250) {
                pctl3250 = v3250
                break
            }
        }

        val minThr3250 =
            max(
                1,
                (
                    maxV3250 *
                            minFrac3250
                ).roundToInt()
            )

        return max(
            pctl3250,
            minThr3250
        )
    }

    private fun matU8ToByteArray3250(
        mat3250: Mat
    ): ByteArray {

        require(
            mat3250.type() ==
                    CvType.CV_8UC1
        ) {
            "DNPAPP_EDGE3250 esperaba CV_8UC1 type=${mat3250.type()}"
        }

        return ByteArray(
            mat3250.rows() *
                    mat3250.cols()
        ).also {
            mat3250.get(
                0,
                0,
                it
            )
        }
    }

    private fun countNonZero3250(
        arr3250: ByteArray
    ): Int {

        var count3250 = 0

        for (b3250 in arr3250) {
            if (
                (
                    b3250.toInt() and
                            0xFF
                ) != 0
            ) {
                count3250++
            }
        }

        return count3250
    }

    private fun clampRect3250(
        rect3250: Rect,
        maxW3250: Int,
        maxH3250: Int
    ): Rect {

        val left3250 =
            rect3250.left.coerceIn(
                0,
                maxW3250 - 1
            )

        val top3250 =
            rect3250.top.coerceIn(
                0,
                maxH3250 - 1
            )

        val right3250 =
            rect3250.right.coerceIn(
                left3250 + 1,
                maxW3250
            )

        val bottom3250 =
            rect3250.bottom.coerceIn(
                top3250 + 1,
                maxH3250
            )

        return Rect(
            left3250,
            top3250,
            right3250,
            bottom3250
        )
    }

    private fun saveMaskOverlayPng3250(
        ctx3250: Context,
        edgeU83250: ByteArray,
        hardMaskU83250: ByteArray?,
        softMaskU83250: ByteArray?,
        w3250: Int,
        h3250: Int,
        baseName3250: String
    ) {
        val n3250 = w3250 * h3250

        require(edgeU83250.size == n3250)
        require(hardMaskU83250 == null || hardMaskU83250.size == n3250)
        require(softMaskU83250 == null || softMaskU83250.size == n3250)

        val pixels3250 = IntArray(n3250)

        // Ambas máscaras son verdes.
        // HARD usa mayor alpha sólo para distinguir intensidad visual.
        val softAlpha3250 = 60
        val hardAlpha3250 = 120

        for (i3250 in 0 until n3250) {
            val base3250 =
                edgeU83250[i3250].toInt() and 0xFF

            val hard3250 =
                hardMaskU83250 != null &&
                        (hardMaskU83250[i3250].toInt() and 0xFF) != 0

            val soft3250 =
                softMaskU83250 != null &&
                        (softMaskU83250[i3250].toInt() and 0xFF) != 0

            val alpha3250 =
                when {
                    hard3250 -> hardAlpha3250
                    soft3250 -> softAlpha3250
                    else -> 0
                }

            if (alpha3250 == 0) {
                pixels3250[i3250] =
                    Color.argb(
                        255,
                        base3250,
                        base3250,
                        base3250
                    )
            } else {
                val invAlpha3250 = 255 - alpha3250

                val red3250 =
                    (
                        base3250 *
                                invAlpha3250
                    ) / 255

                val green3250 =
                    (
                        base3250 *
                                invAlpha3250 +
                                255 *
                                alpha3250
                    ) / 255

                val blue3250 =
                    (
                        base3250 *
                                invAlpha3250
                    ) / 255

                pixels3250[i3250] =
                    Color.argb(
                        255,
                        red3250,
                        green3250,
                        blue3250
                    )
            }
        }

        val bmp3250 =
            Bitmap.createBitmap(
                pixels3250,
                w3250,
                h3250,
                Bitmap.Config.ARGB_8888
            )

        try {
            saveBitmapPng3250(
                ctx3250 = ctx3250,
                bmp3250 = bmp3250,
                baseName3250 = baseName3250
            )
        } finally {
            bmp3250.recycle()
        }
    }

    private fun saveBitmapPng3250(
        ctx3250: Context,
        bmp3250: Bitmap,
        baseName3250: String
    ) {
        val stamp3250 =
            SimpleDateFormat(
                "yyyyMMdd_HHmmss_SSS",
                Locale.US
            ).format(
                Date()
            )

        val fileName3250 =
            "${baseName3250}_$stamp3250.png"

        val values3250 =
            ContentValues().apply {
                put(
                    MediaStore.Images.Media.DISPLAY_NAME,
                    fileName3250
                )
                put(
                    MediaStore.Images.Media.MIME_TYPE,
                    "image/png"
                )
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/medirDNP"
                )
                put(
                    MediaStore.Images.Media.IS_PENDING,
                    1
                )
            }

        val resolver3250 =
            ctx3250.contentResolver

        val uri3250 =
            resolver3250.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values3250
            ) ?: return

        try {
            resolver3250
                .openOutputStream(uri3250)
                ?.use { out3250 ->
                    bmp3250.compress(
                        Bitmap.CompressFormat.PNG,
                        100,
                        out3250
                    )
                }

            val done3250 =
                ContentValues().apply {
                    put(
                        MediaStore.Images.Media.IS_PENDING,
                        0
                    )
                }

            resolver3250.update(
                uri3250,
                done3250,
                null,
                null
            )

            Log.d(
                TAG,
                "saved $fileName3250"
            )
        } catch (t3250: Throwable) {
            Log.e(
                TAG,
                "save failed $fileName3250",
                t3250
            )

            try {
                resolver3250.delete(
                    uri3250,
                    null,
                    null
                )
            } catch (_: Throwable) {
            }
        }
    }

    private fun saveU8Png3250(
        ctx3250: Context,
        dataU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        baseName3250: String
    ) {
        require(
            dataU83250.size ==
                    w3250 * h3250
        )

        val pixels3250 =
            IntArray(
                dataU83250.size
            )

        for (
            i3250 in
            dataU83250.indices
        ) {
            val v3250 =
                dataU83250[i3250]
                    .toInt() and
                        0xFF

            pixels3250[i3250] =
                Color.argb(
                    255,
                    v3250,
                    v3250,
                    v3250
                )
        }

        val bmp3250 =
            Bitmap.createBitmap(
                pixels3250,
                w3250,
                h3250,
                Bitmap.Config.ARGB_8888
            )

        try {
            saveBitmapPng3250(
                ctx3250 = ctx3250,
                bmp3250 = bmp3250,
                baseName3250 = baseName3250
            )
        } finally {
            bmp3250.recycle()
        }
    }

}
