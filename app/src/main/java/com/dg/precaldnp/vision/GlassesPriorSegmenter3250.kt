package com.dg.precaldnp.vision

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.scale
import java.nio.ByteBuffer

object GlassesPriorSegmenter3250 {

    private const val MODEL_NAME_3250 = "glasses_prior_3250.onnx"
    private const val INPUT_W_3250 = 512
    private const val INPUT_H_3250 = 512
    private const val INPUT_NAME_3250 = "input_rgb_uint8"
    private const val OUTPUT_NAME_3250 = "mask_probability"
    private const val THR_3250 = 0.50f

    data class Result3250(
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
        val env = env3250 ?: OrtEnvironment.getEnvironment().also {
            env3250 = it
        }

        val session = session3250 ?: run {
            val modelBytes = ctx3250.assets.open(MODEL_NAME_3250).use { it.readBytes() }
            env.createSession(modelBytes).also { session3250 = it }
        }

        val resized = crop3250.scale(INPUT_W_3250, INPUT_H_3250)

        val input = ByteBuffer.allocateDirect(INPUT_W_3250 * INPUT_H_3250 * 3)

        val px = IntArray(INPUT_W_3250 * INPUT_H_3250)
        resized.getPixels(px, 0, INPUT_W_3250, 0, 0, INPUT_W_3250, INPUT_H_3250)

        for (p in px) {
            input.put(((p shr 16) and 0xFF).toByte())
            input.put(((p shr 8) and 0xFF).toByte())
            input.put((p and 0xFF).toByte())
        }

        input.rewind()

        val tensor = OnnxTensor.createTensor(
            env,
            input,
            longArrayOf(1, INPUT_H_3250.toLong(), INPUT_W_3250.toLong(), 3),
            OnnxJavaType.UINT8
        )

        tensor.use { t ->
            session.run(mapOf(INPUT_NAME_3250 to t)).use { out ->
                val raw = out[OUTPUT_NAME_3250].get().value as Array<Array<Array<FloatArray>>>
                val prob = raw[0][0]

                val mask = ByteArray(INPUT_W_3250 * INPUT_H_3250)
                var i = 0
                for (y in 0 until INPUT_H_3250) {
                    for (x in 0 until INPUT_W_3250) {
                        mask[i++] = if (prob[y][x] >= THR_3250) 255.toByte() else 0.toByte()
                    }
                }

                return Result3250(mask, INPUT_W_3250, INPUT_H_3250)
            }
        }
    }
}
