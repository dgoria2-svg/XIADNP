package com.dg.precaldnp.vision

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import java.nio.ByteBuffer
import kotlin.math.roundToInt

object GlassesPriorSegmenter3250 {

    private const val MODEL_NAME_3250 = "glasses_prior_3250.onnx"
    private const val INPUT_W_3250 = 512
    private const val INPUT_H_3250 = 512
    private const val INPUT_NAME_3250 = "input_rgb_uint8"
    private const val OUTPUT_NAME_3250 = "mask_probability"
    private const val THR_3250 = 0.50f

    class Result3250(
        val maskU83250: ByteArray,
        val w3250: Int,
        val h3250: Int
    )

    private var env3250: OrtEnvironment? = null
    private var session3250: OrtSession? = null

    fun run3250(
        ctx3250: Context,
        crop3250: Bitmap
    ): Result3250 {

        val cropW3250 = crop3250.width
        val cropH3250 = crop3250.height

        require(cropW3250 > 0 && cropH3250 > 0) {
            "GLASSES_PRIOR3250 crop inválido ${cropW3250}x${cropH3250}"
        }

        // El crop bilateral del armazón debe ser horizontal.
        // Este contrato garantiza:
        // - ancho útil = 512 px
        // - alto útil = Y proporcional
        // - negro solamente arriba y abajo
        require(cropW3250 >= cropH3250) {
            "GLASSES_PRIOR3250 crop bilateral no horizontal " +
                    "${cropW3250}x${cropH3250}"
        }

        val env = env3250 ?: OrtEnvironment.getEnvironment().also {
            env3250 = it
        }

        val session = session3250 ?: run {
            val modelBytes3250 =
                ctx3250.assets.open(MODEL_NAME_3250).use { it.readBytes() }

            env.createSession(modelBytes3250).also {
                session3250 = it
            }
        }

        // -------------------------------------------------------------
        // LETTERBOX HORIZONTAL
        // -------------------------------------------------------------
        // El mismo factor se aplica al ancho y al alto.
        // El contenido ocupa siempre los 512 px de ancho.
        // El alto conserva la relación original del crop.
        val scaledW3250 = INPUT_W_3250

        val scaledH3250 =
            (
                    cropH3250.toFloat() *
                            INPUT_W_3250.toFloat() /
                            cropW3250.toFloat()
                    )
                .roundToInt()
                .coerceIn(1, INPUT_H_3250)

        val padLeft3250 = 0
        val padTop3250 =
            (INPUT_H_3250 - scaledH3250) / 2

        val letterbox3250 = createBitmap(INPUT_W_3250, INPUT_H_3250)

        val canvas3250 = Canvas(letterbox3250)
        canvas3250.drawColor(Color.BLACK)

        val paint3250 = Paint(
            Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG
        )

        canvas3250.drawBitmap(
            crop3250,
            null,
            Rect(
                padLeft3250,
                padTop3250,
                padLeft3250 + scaledW3250,
                padTop3250 + scaledH3250
            ),
            paint3250
        )

        // -------------------------------------------------------------
        // TENSOR UINT8 NHWC: [1, 512, 512, 3]
        // -------------------------------------------------------------
        val input3250 = ByteBuffer.allocateDirect(
            INPUT_W_3250 * INPUT_H_3250 * 3
        )

        val pixels3250 =
            IntArray(INPUT_W_3250 * INPUT_H_3250)

        try {
            letterbox3250.getPixels(
                pixels3250,
                0,
                INPUT_W_3250,
                0,
                0,
                INPUT_W_3250,
                INPUT_H_3250
            )
        } finally {
            letterbox3250.recycle()
        }

        for (pixel3250 in pixels3250) {
            input3250.put(
                ((pixel3250 shr 16) and 0xFF).toByte()
            )

            input3250.put(
                ((pixel3250 shr 8) and 0xFF).toByte()
            )

            input3250.put(
                (pixel3250 and 0xFF).toByte()
            )
        }

        input3250.rewind()

        val tensor3250 = OnnxTensor.createTensor(
            env,
            input3250,
            longArrayOf(
                1L,
                INPUT_H_3250.toLong(),
                INPUT_W_3250.toLong(),
                3L
            ),
            OnnxJavaType.UINT8
        )

        tensor3250.use { tensorInput3250 ->
            session.run(
                mapOf(INPUT_NAME_3250 to tensorInput3250)
            ).use { output3250 ->

                @Suppress("UNCHECKED_CAST")
                val raw3250 =
                    output3250[OUTPUT_NAME_3250]
                        .get()
                        .value as Array<Array<Array<FloatArray>>>

                val probability3250 = raw3250[0][0]

                require(
                    probability3250.size == INPUT_H_3250 &&
                            probability3250.all { row3250 ->
                                row3250.size == INPUT_W_3250
                            }
                ) {
                    "GLASSES_PRIOR3250 salida ONNX inesperada " +
                            "h=${probability3250.size} " +
                            "w=${probability3250.firstOrNull()?.size ?: 0}"
                }

                // -----------------------------------------------------
                // MAPEO INVERSO
                // -----------------------------------------------------
                // Sólo se consulta la franja útil de la salida ONNX.
                // El padding negro superior e inferior se descarta.
                // La máscara vuelve al tamaño original del crop.
                val maskCrop3250 =
                    ByteArray(cropW3250 * cropH3250)

                var outputIndex3250 = 0

                for (cropY3250 in 0 until cropH3250) {
                    val contentY3250 =
                        (
                                (cropY3250 + 0.5f) *
                                        scaledH3250.toFloat() /
                                        cropH3250.toFloat()
                                )
                            .toInt()
                            .coerceIn(0, scaledH3250 - 1)

                    val modelY3250 =
                        padTop3250 + contentY3250

                    for (cropX3250 in 0 until cropW3250) {
                        val contentX3250 =
                            (
                                    (cropX3250 + 0.5f) *
                                            scaledW3250.toFloat() /
                                            cropW3250.toFloat()
                                    )
                                .toInt()
                                .coerceIn(0, scaledW3250 - 1)

                        val modelX3250 =
                            padLeft3250 + contentX3250

                        maskCrop3250[outputIndex3250++] =
                            if (
                                probability3250[modelY3250][modelX3250] >=
                                THR_3250
                            ) {
                                255.toByte()
                            } else {
                                0.toByte()
                            }
                    }
                }

                return Result3250(
                    maskU83250 = maskCrop3250,
                    w3250 = cropW3250,
                    h3250 = cropH3250
                )
            }
        }
    }
}
