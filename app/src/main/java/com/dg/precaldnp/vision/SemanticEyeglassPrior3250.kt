package com.dg.precaldnp.vision

import android.graphics.PointF
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.hypot
import kotlin.math.roundToInt

data class SemanticPriorParams3250(
    val eyeglassProtectPx3250: Int = 4,
    val eyeglassBandPx3250: Int = 5,
    val hardDropSkinFrac3250: Float = 0.82f,
    val hardDropOutsideFrac3250: Float = 0.88f,
    val bonusBand3250: Float = 4.0f,
    val bonusEyeglass3250: Float = 2.0f,
    val penaltySkinVeto3250: Float = 4.0f,
    val penaltyOutside3250: Float = 3.0f,
    val penaltyInterior3250: Float = 0.35f,
    val lengthWeight3250: Float = 0.01f
)

data class SemanticPriorMasks3250(
    val w3250: Int,
    val h3250: Int,
    val skinU83250: ByteArray,
    val eyeglassU83250: ByteArray,
    val eyeglassProtectU83250: ByteArray,
    val skinVetoU83250: ByteArray,
    val eyeglassBoundaryU83250: ByteArray,
    val eyeglassBandU83250: ByteArray,
    val eyeglassInteriorU83250: ByteArray,
    val workU83250: ByteArray
)

data class SemanticPolylineScore3250(
    val index3250: Int,
    val points3250: List<PointF>,
    val score3250: Float,
    val lengthPx3250: Float,
    val eyeglassFrac3250: Float,
    val bandFrac3250: Float,
    val skinVetoFrac3250: Float,
    val interiorFrac3250: Float,
    val outsideFrac3250: Float,
    val dropHard3250: Boolean,
    val reason3250: String
)

object SemanticEyeglassPrior3250 {

    fun buildMasks3250(
        w3250: Int,
        h3250: Int,
        skinU83250: ByteArray,
        eyeglassU83250: ByteArray,
        params3250: SemanticPriorParams3250 = SemanticPriorParams3250()
    ): SemanticPriorMasks3250 {
        require(w3250 > 0)
        require(h3250 > 0)
        require(skinU83250.size == w3250 * h3250)
        require(eyeglassU83250.size == w3250 * h3250)

        val skin = byteArrayToBinaryMat3250(skinU83250, w3250, h3250)
        val eyeglass = byteArrayToBinaryMat3250(eyeglassU83250, w3250, h3250)

        val eyeglassProtect = dilate3250(eyeglass, params3250.eyeglassProtectPx3250)

        val notEyeglassProtect = Mat()
        Core.bitwise_not(eyeglassProtect, notEyeglassProtect)

        val skinVeto = Mat()
        Core.bitwise_and(skin, notEyeglassProtect, skinVeto)

        val eyeglassDil = dilate3250(eyeglass, 1)
        val eyeglassEro = erode3250(eyeglass, 1)

        val eyeglassBoundary = Mat()
        Core.subtract(eyeglassDil, eyeglassEro, eyeglassBoundary)

        val eyeglassBand = dilate3250(eyeglassBoundary, params3250.eyeglassBandPx3250)

        val notBand = Mat()
        Core.bitwise_not(eyeglassBand, notBand)

        val eyeglassInterior = Mat()
        Core.bitwise_and(eyeglass, notBand, eyeglassInterior)

        val work = Mat()
        Core.bitwise_or(skin, eyeglassProtect, work)

        val out = SemanticPriorMasks3250(
            w3250 = w3250,
            h3250 = h3250,
            skinU83250 = matToByteArray3250(skin),
            eyeglassU83250 = matToByteArray3250(eyeglass),
            eyeglassProtectU83250 = matToByteArray3250(eyeglassProtect),
            skinVetoU83250 = matToByteArray3250(skinVeto),
            eyeglassBoundaryU83250 = matToByteArray3250(eyeglassBoundary),
            eyeglassBandU83250 = matToByteArray3250(eyeglassBand),
            eyeglassInteriorU83250 = matToByteArray3250(eyeglassInterior),
            workU83250 = matToByteArray3250(work)
        )

        skin.release()
        eyeglass.release()
        eyeglassProtect.release()
        notEyeglassProtect.release()
        skinVeto.release()
        eyeglassDil.release()
        eyeglassEro.release()
        eyeglassBoundary.release()
        eyeglassBand.release()
        notBand.release()
        eyeglassInterior.release()
        work.release()

        return out
    }

    fun rankPolylines3250(
        polylines3250: List<List<PointF>>,
        masks3250: SemanticPriorMasks3250,
        params3250: SemanticPriorParams3250 = SemanticPriorParams3250()
    ): List<SemanticPolylineScore3250> {
        return polylines3250.mapIndexed { index, poly ->
            scorePolyline3250(
                index3250 = index,
                poly3250 = poly,
                masks3250 = masks3250,
                params3250 = params3250
            )
        }.sortedByDescending { it.score3250 }
    }

    fun scorePolyline3250(
        index3250: Int,
        poly3250: List<PointF>,
        masks3250: SemanticPriorMasks3250,
        params3250: SemanticPriorParams3250 = SemanticPriorParams3250()
    ): SemanticPolylineScore3250 {
        if (poly3250.isEmpty()) {
            return SemanticPolylineScore3250(
                index3250 = index3250,
                points3250 = poly3250,
                score3250 = Float.NEGATIVE_INFINITY,
                lengthPx3250 = 0f,
                eyeglassFrac3250 = 0f,
                bandFrac3250 = 0f,
                skinVetoFrac3250 = 0f,
                interiorFrac3250 = 0f,
                outsideFrac3250 = 1f,
                dropHard3250 = true,
                reason3250 = "empty"
            )
        }

        var n = 0
        var hitEyeglass = 0
        var hitBand = 0
        var hitSkinVeto = 0
        var hitInterior = 0
        var hitOutside = 0

        for (p in poly3250) {
            val x = p.x.roundToInt()
            val y = p.y.roundToInt()

            if (x !in 0 until masks3250.w3250 || y !in 0 until masks3250.h3250) {
                hitOutside++
                n++
                continue
            }

            val idx = y * masks3250.w3250 + x

            val eyeglass = isOn3250(masks3250.eyeglassU83250, idx)
            val band = isOn3250(masks3250.eyeglassBandU83250, idx)
            val skinVeto = isOn3250(masks3250.skinVetoU83250, idx)
            val interior = isOn3250(masks3250.eyeglassInteriorU83250, idx)
            val work = isOn3250(masks3250.workU83250, idx)

            if (eyeglass) hitEyeglass++
            if (band) hitBand++
            if (skinVeto) hitSkinVeto++
            if (interior) hitInterior++
            if (!work) hitOutside++

            n++
        }

        val denom = n.coerceAtLeast(1).toFloat()
        val eyeglassFrac = hitEyeglass / denom
        val bandFrac = hitBand / denom
        val skinVetoFrac = hitSkinVeto / denom
        val interiorFrac = hitInterior / denom
        val outsideFrac = hitOutside / denom
        val lengthPx = polylineLength3250(poly3250)

        val dropSkin = skinVetoFrac >= params3250.hardDropSkinFrac3250 && bandFrac < 0.10f
        val dropOutside = outsideFrac >= params3250.hardDropOutsideFrac3250 && eyeglassFrac < 0.10f
        val dropHard = dropSkin || dropOutside

        val score =
            lengthPx * params3250.lengthWeight3250 +
                    bandFrac * params3250.bonusBand3250 +
                    eyeglassFrac * params3250.bonusEyeglass3250 -
                    skinVetoFrac * params3250.penaltySkinVeto3250 -
                    outsideFrac * params3250.penaltyOutside3250 -
                    interiorFrac * params3250.penaltyInterior3250

        val reason = when {
            dropSkin -> "skin_veto"
            dropOutside -> "outside_work"
            bandFrac >= 0.20f -> "band_bonus"
            eyeglassFrac >= 0.35f -> "eyeglass_bonus"
            skinVetoFrac >= 0.35f -> "skin_penalty"
            else -> "neutral"
        }

        return SemanticPolylineScore3250(
            index3250 = index3250,
            points3250 = poly3250,
            score3250 = score,
            lengthPx3250 = lengthPx,
            eyeglassFrac3250 = eyeglassFrac,
            bandFrac3250 = bandFrac,
            skinVetoFrac3250 = skinVetoFrac,
            interiorFrac3250 = interiorFrac,
            outsideFrac3250 = outsideFrac,
            dropHard3250 = dropHard,
            reason3250 = reason
        )
    }

    fun applySkinVetoToEdgeMap3250(
        edgeMapU83250: ByteArray,
        masks3250: SemanticPriorMasks3250
    ): ByteArray {
        require(edgeMapU83250.size == masks3250.w3250 * masks3250.h3250)

        val out = edgeMapU83250.copyOf()

        for (i in out.indices) {
            if (isOn3250(masks3250.skinVetoU83250, i) && !isOn3250(masks3250.eyeglassBandU83250, i)) {
                out[i] = 0
            }
        }

        return out
    }

    private fun byteArrayToBinaryMat3250(
        src3250: ByteArray,
        w3250: Int,
        h3250: Int
    ): Mat {
        val mat = Mat(h3250, w3250, CvType.CV_8UC1)
        mat.put(0, 0, src3250)
        Imgproc.threshold(mat, mat, 127.0, 255.0, Imgproc.THRESH_BINARY)
        return mat
    }

    private fun matToByteArray3250(mat3250: Mat): ByteArray {
        val out = ByteArray((mat3250.total() * mat3250.channels()).toInt())
        mat3250.get(0, 0, out)
        return out
    }

    private fun dilate3250(src3250: Mat, radius3250: Int): Mat {
        if (radius3250 <= 0) return src3250.clone()

        val dst = Mat()
        val k = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((radius3250 * 2 + 1).toDouble(), (radius3250 * 2 + 1).toDouble())
        )

        Imgproc.dilate(src3250, dst, k)
        k.release()

        return dst
    }

    private fun erode3250(src3250: Mat, radius3250: Int): Mat {
        if (radius3250 <= 0) return src3250.clone()

        val dst = Mat()
        val k = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((radius3250 * 2 + 1).toDouble(), (radius3250 * 2 + 1).toDouble())
        )

        Imgproc.erode(src3250, dst, k)
        k.release()

        return dst
    }

    private fun isOn3250(mask3250: ByteArray, idx3250: Int): Boolean {
        return (mask3250[idx3250].toInt() and 0xFF) > 0
    }

    private fun polylineLength3250(poly3250: List<PointF>): Float {
        var acc = 0f

        for (i in 1 until poly3250.size) {
            val a = poly3250[i - 1]
            val b = poly3250[i]
            acc += hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
        }

        return acc
    }
}