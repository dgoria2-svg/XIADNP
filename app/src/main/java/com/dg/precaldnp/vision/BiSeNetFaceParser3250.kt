package com.dg.precaldnp.vision

import android.content.Context
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import java.nio.FloatBuffer

data class FaceParseMasks3250(
    val w3250: Int,
    val h3250: Int,
    val skinU83250: ByteArray,
    val eyeglassU83250: ByteArray
)

class BiSeNetFaceParser3250(
    private val ctx3250: Context
) : AutoCloseable {

    private val env3250: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val session3250: OrtSession

    init {
        val modelFile3250 = copyAssetToCache3250(
            assetName3250 = "bisenet_faceparse_3250_android.onnx",
            outName3250 = "bisenet_faceparse_3250_android.onnx"
        )

        val opts3250 = OrtSession.SessionOptions().apply {
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            setIntraOpNumThreads(2)
        }

        session3250 = env3250.createSession(modelFile3250.absolutePath, opts3250)
    }

    fun parseGrayRoi3250(
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int
    ): FaceParseMasks3250 {
        require(roiW3250 > 0)
        require(roiH3250 > 0)
        require(grayRoiU83250.size == roiW3250 * roiH3250)

        val input3250 = buildInputFromGrayRoi3250(
            grayRoiU83250 = grayRoiU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        )

        val inputName3250 = session3250.inputNames.iterator().next()

        OnnxTensor.createTensor(
            env3250,
            FloatBuffer.wrap(input3250),
            longArrayOf(1L, 3L, 512L, 512L)
        ).use { tensor3250 ->
            session3250.run(mapOf(inputName3250 to tensor3250)).use { result3250 ->
                @Suppress("UNCHECKED_CAST")
                val logits3250 = result3250[0].value as Array<Array<Array<FloatArray>>>

                val skin512U83250 = ByteArray(512 * 512)
                val eyeglass512U83250 = ByteArray(512 * 512)

                var p3250 = 0

                for (y3250 in 0 until 512) {
                    for (x3250 in 0 until 512) {
                        var bestClass3250 = 0
                        var bestValue3250 = logits3250[0][0][y3250][x3250]

                        for (c3250 in 1 until 19) {
                            val v3250 = logits3250[0][c3250][y3250][x3250]
                            if (v3250 > bestValue3250) {
                                bestValue3250 = v3250
                                bestClass3250 = c3250
                            }
                        }

                        if (bestClass3250 == 1) {
                            skin512U83250[p3250] = 255.toByte()
                        }

                        if (bestClass3250 == 6) {
                            eyeglass512U83250[p3250] = 255.toByte()
                        }

                        p3250++
                    }
                }

                return FaceParseMasks3250(
                    w3250 = roiW3250,
                    h3250 = roiH3250,
                    skinU83250 = resizeMaskNearest3250(
                        srcU83250 = skin512U83250,
                        srcW3250 = 512,
                        srcH3250 = 512,
                        dstW3250 = roiW3250,
                        dstH3250 = roiH3250
                    ),
                    eyeglassU83250 = resizeMaskNearest3250(
                        srcU83250 = eyeglass512U83250,
                        srcW3250 = 512,
                        srcH3250 = 512,
                        dstW3250 = roiW3250,
                        dstH3250 = roiH3250
                    )
                )
            }
        }
    }

    override fun close() {
        session3250.close()
    }

    private fun buildInputFromGrayRoi3250(
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int
    ): FloatArray {
        val src3250 = Mat(roiH3250, roiW3250, CvType.CV_8UC1)
        src3250.put(0, 0, grayRoiU83250)

        val resized3250 = Mat()

        Imgproc.resize(
            src3250,
            resized3250,
            Size(512.0, 512.0),
            0.0,
            0.0,
            Imgproc.INTER_LINEAR
        )

        val resizedBytes3250 = ByteArray(512 * 512)
        resized3250.get(0, 0, resizedBytes3250)

        src3250.release()
        resized3250.release()

        val out3250 = FloatArray(3 * 512 * 512)

        val mean3250 = floatArrayOf(0.485f, 0.456f, 0.406f)
        val std3250 = floatArrayOf(0.229f, 0.224f, 0.225f)

        for (y3250 in 0 until 512) {
            for (x3250 in 0 until 512) {
                val pix3250 = resizedBytes3250[y3250 * 512 + x3250].toInt() and 0xFF
                val v3250 = pix3250 / 255.0f

                for (c3250 in 0 until 3) {
                    val idx3250 = c3250 * 512 * 512 + y3250 * 512 + x3250
                    out3250[idx3250] = (v3250 - mean3250[c3250]) / std3250[c3250]
                }
            }
        }

        return out3250
    }

    private fun resizeMaskNearest3250(
        srcU83250: ByteArray,
        srcW3250: Int,
        srcH3250: Int,
        dstW3250: Int,
        dstH3250: Int
    ): ByteArray {
        val src3250 = Mat(srcH3250, srcW3250, CvType.CV_8UC1)
        src3250.put(0, 0, srcU83250)

        val dst3250 = Mat()

        Imgproc.resize(
            src3250,
            dst3250,
            Size(dstW3250.toDouble(), dstH3250.toDouble()),
            0.0,
            0.0,
            Imgproc.INTER_NEAREST
        )

        val out3250 = ByteArray(dstW3250 * dstH3250)
        dst3250.get(0, 0, out3250)

        src3250.release()
        dst3250.release()

        return out3250
    }

    private fun copyAssetToCache3250(
        assetName3250: String,
        outName3250: String
    ): File {
        val out3250 = File(ctx3250.cacheDir, outName3250)

        if (out3250.exists() && out3250.length() > 0L) {
            return out3250
        }

        ctx3250.assets.open(assetName3250).use { input3250 ->
            out3250.outputStream().use { output3250 ->
                input3250.copyTo(output3250)
            }
        }

        return out3250
    }
}