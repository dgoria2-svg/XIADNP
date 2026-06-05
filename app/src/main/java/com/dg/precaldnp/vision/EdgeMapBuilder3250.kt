@file:Suppress("SameParameterValue", "MemberVisibilityCanBePrivate")

package com.dg.precaldnp.vision

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object EdgeMapBuilder3250 {

    private const val TAG = "EdgeMapBuilder3250"

    private const val USE_FEBV2_EDGE_MAP_3250 = true
    private const val FEBV2_K_H_3250 = 0.60f
    private const val FEBV2_K_V_3250 = 0.60f
    private const val FEBV2_EDGE_THR_FRAC_3250 = 0.16f
    private const val FEBV2_EDGE_THR_MIN_3250 = 6
    private const val FEBV2_HYST_LOW_FRAC_3250 = 0.85f
    private const val FEBV2_P95_CAP_K_3250 = 1.10f
    private const val FEBV2_TAN22_NUM_3250 = 41
    private const val FEBV2_TAN22_DEN_3250 = 100
    private const val FEBV2_TAN67_NUM_3250 = 241
    private const val FEBV2_TAN67_DEN_3250 = 100
    private const val FEBV2_TOPKILL_MIN_WEIGHT_3250 = 0.10f
    private const val FEBV2_THICKEN_RADIUS_PX_3250 = 1
    private const val FEBV2_THICKEN_ITERS_3250 = 1
    private const val FEBV2_MIN_EDGE_COMPONENT_AREA_PX_3250 = 25

    fun officialEdgeMode3250(): String =
        if (USE_FEBV2_EDGE_MAP_3250) "EDGE_FEBV2_3250" else "EDGE_BASE_3250"

    class RoiEdgePack3250(
        val roiRectGlobal3250: Rect,
        val w3250: Int,
        val h3250: Int,
        val grayU83250: ByteArray,
        val scoreU83250: ByteArray,
        val hScoreU83250: ByteArray,
        val vScoreU83250: ByteArray,
        val cannyU83250: ByteArray,
        val edgeRawColdU83250: ByteArray,
        val edgeRawU83250: ByteArray,
        val edgePostU83250: ByteArray, // candidate_before_anatomy
        val detectorInputU83250: ByteArray, // after anatomy masks
        val dirU83250: ByteArray,
        val thrScore3250: Int,
        val pctlScore3250: Double,
        val nonZeroRaw3250: Int,
        val nonZeroPost3250: Int,
        val rimMaskU83250: ByteArray?,
        val innerMaskU83250: ByteArray?,
        val flattenMaskU83250: ByteArray?,
        val lensInteriorMaskU83250: ByteArray?,
        val vetoMaskU83250: ByteArray?
    )

    data class BaseEdgeMapResult3250(
        val w3250: Int,
        val h3250: Int,
        val edgeRawU83250: ByteArray,
        val edgeFinalU83250: ByteArray,
        val scoreSupportU83250: ByteArray,
        val scoreTransU83250: ByteArray,
        val scoreDarkU83250: ByteArray,
        val edgeTransU83250: ByteArray,
        val edgeDarkGatedU83250: ByteArray,
        val vetoMaskU83250: ByteArray?
    )

    data class Params3250(
        val blurK3250: Int = 3,
        val detectorToneMap3250: Boolean = true,
        val detectorContrast3250: Float = 1.75f,
        val detectorExposureShift3250: Float = -55f,
        val scharrWeight3250: Double = 1.0,
        val hvSuppressCross3250: Double = 0.60,
        val cannyHighFrac3250: Double = 1.00,
        val scorePercentile3250: Double = 99.0,
        val scoreMinFrac3250: Double = 0.20,
        val closeRadius3250: Int = 1,
        val dilateIters3250: Int = 1,
        val bridgeGapPx3250: Int = 5,
        val bridgeMinRunPx3250: Int = 2,
        val cannyIgnoreZeros3250: Boolean = true,
        val cannyHighPercentile3250: Double = 99.0,
        val cannyLowFrac3250: Double = 0.50,
        val scoreMixWeight3250: Double = 0.85,
        val cannyMixWeight3250: Double = 0.15,
        val debugSaveToGallery3250: Boolean = false,
        val diagnosticNoFilGuidance3250: Boolean = false,
        val captureProfile3250: String = "GOOD",
        val pxPerMmGuess3250: Float = Float.NaN,
        val lapVar3250: Double = Double.NaN,
        val contrastRange3250: Double = Double.NaN
    )
    class FrontMaskPackRoi3250(
        val workMaskRoiU83250: ByteArray,
        val rimBodyMaskRoiU83250: ByteArray,
        val innerBoundaryMaskRoiU83250: ByteArray,
        val lensInteriorMaskRoiU83250: ByteArray,
        val flattenMaskRoiU83250: ByteArray
    )

    fun buildBaseEdgeMapFromRoiMat3250(
        roiMat3250: Mat,
        hardVetoMaskRoiU83250: ByteArray? = null,
        softVetoMaskRoiU83250: ByteArray? = null,
        debugTag3250: String = "ROI"
    ): BaseEdgeMapResult3250 {
        require(!roiMat3250.empty()) { "BASE_EDGE3250: roiMat vacio" }

        val bgr3250 = Mat()
        when (roiMat3250.channels()) {
            4 -> Imgproc.cvtColor(roiMat3250, bgr3250, Imgproc.COLOR_RGBA2BGR)
            3 -> roiMat3250.copyTo(bgr3250)
            1 -> Imgproc.cvtColor(roiMat3250, bgr3250, Imgproc.COLOR_GRAY2BGR)
            else -> error("BASE_EDGE3250: channels inesperados=${roiMat3250.channels()}")
        }

        val w3250 = bgr3250.cols()
        val h3250 = bgr3250.rows()
        val n3250 = w3250 * h3250
        require(n3250 > 0) { "BASE_EDGE3250: ROI invalido ${w3250}x${h3250}" }
        validateMaskSize3250(hardVetoMaskRoiU83250, n3250, "hardVetoMaskRoiU83250")
        validateMaskSize3250(softVetoMaskRoiU83250, n3250, "softVetoMaskRoiU83250")

        val gray3250 = Mat()
        val claheGray3250 = Mat()
        val small3250 = Mat()
        val large3250 = Mat()
        val dog3250 = Mat()
        val gx3250 = Mat()
        val gy3250 = Mat()
        val scoreTrans3250 = Mat(h3250, w3250, CvType.CV_8UC1)
        val scoreDark3250 = Mat(h3250, w3250, CvType.CV_8UC1)
        val edgeTrans3250 = Mat()
        val edgeDark3250 = Mat()
        val transSupport3250 = Mat(h3250, w3250, CvType.CV_8UC1)
        val darkSupport3250 = Mat(h3250, w3250, CvType.CV_8UC1)
        val transOrSupport3250 = Mat()
        val halo3250 = Mat()
        val edgeDarkGated3250 = Mat()
        val edgeRawMat3250 = Mat()
        val kernel3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size(3.0, 3.0)
        )

        try {
            Imgproc.cvtColor(bgr3250, gray3250, Imgproc.COLOR_BGR2GRAY)
            val clahe3250 = Imgproc.createCLAHE(1.5, Size(8.0, 8.0))
            clahe3250.apply(gray3250, claheGray3250)
            clahe3250.collectGarbage()

            Imgproc.GaussianBlur(claheGray3250, small3250, Size(0.0, 0.0), 1.0)
            Imgproc.GaussianBlur(claheGray3250, large3250, Size(0.0, 0.0), 6.0)
            Core.absdiff(small3250, large3250, dog3250)

            Imgproc.Scharr(claheGray3250, gx3250, CvType.CV_32F, 1, 0)
            Imgproc.Scharr(claheGray3250, gy3250, CvType.CV_32F, 0, 1)

            val dogU83250 = matU8ToByteArray3250(dog3250)
            val gxF3250 = FloatArray(n3250)
            val gyF3250 = FloatArray(n3250)
            gx3250.get(0, 0, gxF3250)
            gy3250.get(0, 0, gyF3250)

            val gradF3250 = FloatArray(n3250)
            val vForceF3250 = FloatArray(n3250)
            val hForceF3250 = FloatArray(n3250)
            for (i3250 in 0 until n3250) {
                val gxV3250 = gxF3250[i3250]
                val gyV3250 = gyF3250[i3250]
                val ax3250 = kotlin.math.abs(gxV3250)
                val ay3250 = kotlin.math.abs(gyV3250)
                gradF3250[i3250] = kotlin.math.sqrt(gxV3250 * gxV3250 + gyV3250 * gyV3250)
                vForceF3250[i3250] = (ax3250 - 0.60f * ay3250).coerceAtLeast(0f)
                hForceF3250[i3250] = (ay3250 - 0.60f * ax3250).coerceAtLeast(0f)
            }

            val gradU83250 = normalizeFloatToU8Pctl3250(gradF3250, 99.5)
            val vForceU83250 = normalizeFloatToU8Pctl3250(vForceF3250, 99.5)
            val hForceU83250 = normalizeFloatToU8Pctl3250(hForceF3250, 99.5)
            val scoreTransU83250 = ByteArray(n3250)
            val scoreDarkU83250 = ByteArray(n3250)
            val scoreSupportU83250 = ByteArray(n3250)

            for (i3250 in 0 until n3250) {
                val dogV3250 = dogU83250[i3250].toInt() and 0xFF
                val gradV3250 = gradU83250[i3250].toInt() and 0xFF
                val vfV3250 = vForceU83250[i3250].toInt() and 0xFF
                val hfV3250 = hForceU83250[i3250].toInt() and 0xFF
                val trans3250 = (0.70f * dogV3250 + 0.22f * vfV3250 + 0.08f * hfV3250)
                    .roundToInt()
                    .coerceIn(0, 255)
                val dark3250 = (0.10f * dogV3250 + 0.42f * gradV3250 + 0.16f * vfV3250 + 0.02f * hfV3250)
                    .roundToInt()
                    .coerceIn(0, 255)
                scoreTransU83250[i3250] = trans3250.toByte()
                scoreDarkU83250[i3250] = dark3250.toByte()
                scoreSupportU83250[i3250] = max(trans3250, (0.75f * dark3250).roundToInt()).coerceIn(0, 255).toByte()
            }

            scoreTrans3250.put(0, 0, scoreTransU83250)
            scoreDark3250.put(0, 0, scoreDarkU83250)
            Imgproc.Canny(scoreTrans3250, edgeTrans3250, 50.0, 100.0, 3, true)
            Imgproc.Canny(scoreDark3250, edgeDark3250, 92.0, 180.0, 3, true)

            val transThr3250 = percentileNonZeroU83250(scoreTransU83250, 75.0)
            val darkThr3250 = percentileNonZeroU83250(scoreDarkU83250, 78.0)
            thresholdSupportU83250(scoreTransU83250, transSupport3250, transThr3250)
            thresholdSupportU83250(scoreDarkU83250, darkSupport3250, darkThr3250)

            Core.bitwise_or(edgeTrans3250, transSupport3250, transOrSupport3250)
            Imgproc.dilate(transOrSupport3250, halo3250, kernel3250, Point(-1.0, -1.0), 2)
            Core.bitwise_and(edgeDark3250, halo3250, edgeDarkGated3250)
            Core.bitwise_and(edgeDarkGated3250, darkSupport3250, edgeDarkGated3250)
            Core.bitwise_or(edgeTrans3250, edgeDarkGated3250, edgeRawMat3250)

            val edgeRawU83250 = cleanBaseComponents3250(
                matU8ToByteArray3250(edgeRawMat3250),
                w3250,
                h3250,
                minArea3250 = 3,
                minSpan3250 = 7
            )
            val combinedVetoU83250 = mergeBaseVetoMasks3250(
                hardVetoMaskRoiU83250,
                softVetoMaskRoiU83250,
                n3250
            )
            val edgeFinalU83250 = cleanBaseComponents3250(
                applyVeto3250(edgeRawU83250, combinedVetoU83250, zeroValue3250 = 0),
                w3250,
                h3250,
                minArea3250 = 3,
                minSpan3250 = 7
            )

            Log.d(
                TAG,
                "BASE_EDGE3250[$debugTag3250] w=$w3250 h=$h3250 " +
                        "rawNZ=${countNonZero3250(edgeRawU83250)} finalNZ=${countNonZero3250(edgeFinalU83250)} " +
                        "transThr=$transThr3250 darkThr=$darkThr3250 " +
                        "hardVetoNZ=${countNonZero3250(hardVetoMaskRoiU83250 ?: ByteArray(0))} " +
                        "softVetoNZ=${countNonZero3250(softVetoMaskRoiU83250 ?: ByteArray(0))} " +
                        "mode=base_dark_strict_3x3x2_post_veto"
            )

            return BaseEdgeMapResult3250(
                w3250 = w3250,
                h3250 = h3250,
                edgeRawU83250 = edgeRawU83250,
                edgeFinalU83250 = edgeFinalU83250,
                scoreSupportU83250 = scoreSupportU83250,
                scoreTransU83250 = scoreTransU83250,
                scoreDarkU83250 = scoreDarkU83250,
                edgeTransU83250 = matU8ToByteArray3250(edgeTrans3250),
                edgeDarkGatedU83250 = matU8ToByteArray3250(edgeDarkGated3250),
                vetoMaskU83250 = combinedVetoU83250
            )
        } finally {
            listOf(
                bgr3250,
                gray3250,
                claheGray3250,
                small3250,
                large3250,
                dog3250,
                gx3250,
                gy3250,
                scoreTrans3250,
                scoreDark3250,
                edgeTrans3250,
                edgeDark3250,
                transSupport3250,
                darkSupport3250,
                transOrSupport3250,
                halo3250,
                edgeDarkGated3250,
                edgeRawMat3250,
                kernel3250
            ).forEach { it.release() }
        }
    }

    fun buildBaseEdgeMapFromRoiBitmap3250(
        roiBmp3250: Bitmap,
        hardVetoMaskRoiU83250: ByteArray? = null,
        softVetoMaskRoiU83250: ByteArray? = null,
        debugTag3250: String = "ROI"
    ): BaseEdgeMapResult3250 {
        val rgba3250 = Mat()
        return try {
            Utils.bitmapToMat(roiBmp3250, rgba3250)
            buildBaseEdgeMapFromRoiMat3250(
                roiMat3250 = rgba3250,
                hardVetoMaskRoiU83250 = hardVetoMaskRoiU83250,
                softVetoMaskRoiU83250 = softVetoMaskRoiU83250,
                debugTag3250 = debugTag3250
            )
        } finally {
            rgba3250.release()
        }
    }

    private data class FebV2EdgeResult3250(
        val edgePreMaskU83250: ByteArray,
        val edgeFinalU83250: ByteArray,
        val dirU83250: ByteArray,
        val scoreU83250: ByteArray,
        val thrHigh3250: Int,
        val p95Score3250: Int,
        val strong3250: Int,
        val candidates3250: Int,
        val preMaskNz3250: Int,
        val maskNz3250: Int,
        val finalNz3250: Int
    )

    private fun buildFebV2EdgeFromGrayU83250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        hardVetoMaskU83250: ByteArray?,
        debugTag3250: String
    ): FebV2EdgeResult3250 {
        val n3250 = w3250 * h3250
        require(grayU83250.size == n3250) {
            "EDGE_FEBV2_3250: gray size mismatch expected=$n3250 actual=${grayU83250.size}"
        }
        validateMaskSize3250(hardVetoMaskU83250, n3250, "hardVetoMaskU83250")

        val border3250 = 1.coerceIn(0, min(w3250, h3250) / 3)
        val score3250 = ShortArray(n3250)
        val dir3250 = ByteArray(n3250) { 255.toByte() }
        val kH1003250 = (FEBV2_K_H_3250 * 100f).toInt()
        val kV1003250 = (FEBV2_K_V_3250 * 100f).toInt()
        var maxScore3250 = 0
        var validCount3250 = 0

        fun u83250(i3250: Int): Int = grayU83250[i3250].toInt() and 0xFF

        for (y3250 in 1 until h3250 - 1) {
            if (y3250 < border3250 || y3250 >= h3250 - border3250) continue
            val off3250 = y3250 * w3250
            val offUp3250 = (y3250 - 1) * w3250
            val offDn3250 = (y3250 + 1) * w3250
            for (x3250 in 1 until w3250 - 1) {
                if (x3250 < border3250 || x3250 >= w3250 - border3250) continue
                val i3250 = off3250 + x3250
                val p00 = u83250(offUp3250 + x3250 - 1)
                val p01 = u83250(offUp3250 + x3250)
                val p02 = u83250(offUp3250 + x3250 + 1)
                val p10 = u83250(off3250 + x3250 - 1)
                val p12 = u83250(off3250 + x3250 + 1)
                val p20 = u83250(offDn3250 + x3250 - 1)
                val p21 = u83250(offDn3250 + x3250)
                val p22 = u83250(offDn3250 + x3250 + 1)
                val gx3250 = 3 * (p02 - p00) + 10 * (p12 - p10) + 3 * (p22 - p20)
                val gy3250 = 3 * (p20 - p00) + 10 * (p21 - p01) + 3 * (p22 - p02)
                val ax3250 = abs(gx3250)
                val ay3250 = abs(gy3250)
                val hScore1003250 = ay3250 * 100 - kH1003250 * ax3250
                val vScore1003250 = ax3250 * 100 - kV1003250 * ay3250
                val score1003250 = max(0, max(hScore1003250, vScore1003250))
                val s3250 = (score1003250 / 100).coerceIn(0, 32767)
                if (s3250 == 0) continue
                score3250[i3250] = s3250.toShort()
                dir3250[i3250] = febV2QuantizeDir3250(gx3250, gy3250, ax3250, ay3250).toByte()
                validCount3250++
                if (s3250 > maxScore3250) maxScore3250 = s3250
            }
        }

        if (validCount3250 < 256 || maxScore3250 <= 0) {
            val empty3250 = ByteArray(n3250)
            return FebV2EdgeResult3250(
                edgePreMaskU83250 = empty3250,
                edgeFinalU83250 = empty3250.copyOf(),
                dirU83250 = dir3250,
                scoreU83250 = ByteArray(n3250),
                thrHigh3250 = 0,
                p95Score3250 = 0,
                strong3250 = 0,
                candidates3250 = 0,
                preMaskNz3250 = 0,
                maskNz3250 = countNonZero3250(hardVetoMaskU83250 ?: ByteArray(0)),
                finalNz3250 = 0
            )
        }

        val hist3250 = IntArray(2048)
        var histN3250 = 0
        for (sRaw3250 in score3250) {
            val s3250 = sRaw3250.toInt()
            if (s3250 <= 0) continue
            val bin3250 = (s3250 * (hist3250.size - 1)) / maxScore3250.coerceAtLeast(1)
            hist3250[bin3250]++
            histN3250++
        }
        val p95Score3250 = febV2PercentileFromHist3250(hist3250, maxScore3250, 0.995f)
        val thrHigh3250 = febV2ComputeThrHigh3250(maxScore3250, p95Score3250)
        val thrLow3250 = max(FEBV2_EDGE_THR_MIN_3250, (thrHigh3250 * FEBV2_HYST_LOW_FRAC_3250).toInt())
        val classMap3250 = ByteArray(n3250)
        var candidates3250 = 0
        var strong3250 = 0

        for (y3250 in 1 until h3250 - 1) {
            if (y3250 < border3250 || y3250 >= h3250 - border3250) continue
            val off3250 = y3250 * w3250
            for (x3250 in 1 until w3250 - 1) {
                if (x3250 < border3250 || x3250 >= w3250 - border3250) continue
                val i3250 = off3250 + x3250
                val s3250 = score3250[i3250].toInt()
                if (s3250 < thrLow3250) continue
                val dirQ3250 = dir3250[i3250].toInt() and 0xFF
                val neighbors3250 = febV2NmsNeighbors3250(i3250, w3250, dirQ3250)
                if (s3250 < score3250[neighbors3250.first].toInt() ||
                    s3250 < score3250[neighbors3250.second].toInt()
                ) continue
                if (s3250 >= thrHigh3250) {
                    classMap3250[i3250] = 2
                    strong3250++
                } else {
                    classMap3250[i3250] = 1
                }
                candidates3250++
            }
        }

        val hysteresisU83250 = ByteArray(n3250)
        if (strong3250 > 0 && candidates3250 > 0) {
            val queue3250 = IntArray(candidates3250)
            var qh3250 = 0
            var qt3250 = 0
            for (i3250 in 0 until n3250) {
                if (classMap3250[i3250].toInt() == 2) {
                    hysteresisU83250[i3250] = 0xFF.toByte()
                    queue3250[qt3250++] = i3250
                }
            }
            while (qh3250 < qt3250) {
                val i3250 = queue3250[qh3250++]
                val x3250 = i3250 % w3250
                val y3250 = i3250 / w3250
                for (dy3250 in -1..1) {
                    for (dx3250 in -1..1) {
                        if (dx3250 == 0 && dy3250 == 0) continue
                        val xx3250 = x3250 + dx3250
                        val yy3250 = y3250 + dy3250
                        if (xx3250 <= 0 || xx3250 >= w3250 - 1) continue
                        if (yy3250 <= 0 || yy3250 >= h3250 - 1) continue
                        if (xx3250 < border3250 || xx3250 >= w3250 - border3250) continue
                        if (yy3250 < border3250 || yy3250 >= h3250 - border3250) continue
                        val j3250 = yy3250 * w3250 + xx3250
                        if (classMap3250[j3250].toInt() == 1) {
                            classMap3250[j3250] = 2
                            hysteresisU83250[j3250] = 0xFF.toByte()
                            queue3250[qt3250++] = j3250
                        }
                    }
                }
            }
        }

        val cleanPreMaskU83250 = removeSmallFebV2ComponentsU83250(
            srcU83250 = hysteresisU83250,
            w3250 = w3250,
            h3250 = h3250,
            minArea3250 = FEBV2_MIN_EDGE_COMPONENT_AREA_PX_3250
        )
        val maskedU83250 = applyHardVetoToBinary3250(cleanPreMaskU83250, hardVetoMaskU83250)
        val cleanMaskedU83250 = removeSmallFebV2ComponentsU83250(
            srcU83250 = maskedU83250,
            w3250 = w3250,
            h3250 = h3250,
            minArea3250 = FEBV2_MIN_EDGE_COMPONENT_AREA_PX_3250
        )
        val finalU83250 = thickenFebV2EdgeMapU83250(
            srcU83250 = cleanMaskedU83250,
            w3250 = w3250,
            h3250 = h3250,
            radius3250 = FEBV2_THICKEN_RADIUS_PX_3250,
            iters3250 = FEBV2_THICKEN_ITERS_3250,
            hardVetoMaskU83250 = hardVetoMaskU83250
        )
        val dirFinalU83250 = dir3250.copyOf()
        for (i3250 in 0 until n3250) {
            val isFinal3250 = (finalU83250[i3250].toInt() and 0xFF) != 0
            val wasClean3250 = (cleanMaskedU83250[i3250].toInt() and 0xFF) != 0
            if (isFinal3250 && !wasClean3250) dirFinalU83250[i3250] = 255.toByte()
        }
        val preMaskNz3250 = countNonZero3250(cleanPreMaskU83250)
        val maskNz3250 = countNonZero3250(hardVetoMaskU83250 ?: ByteArray(0))
        val finalNz3250 = countNonZero3250(finalU83250)

        Log.d(
            TAG,
            "EDGE_FEBV2_3250[$debugTag3250] max=$maxScore3250 histN=$histN3250 p995=$p95Score3250 " +
                "thrH=$thrHigh3250 thrL=$thrLow3250 strong=$strong3250 cand=$candidates3250 " +
                "preMaskNZ=$preMaskNz3250 maskNZ=$maskNz3250 finalNZ=$finalNz3250 " +
                "ccMin=$FEBV2_MIN_EDGE_COMPONENT_AREA_PX_3250 thickPostMask=true thickR=$FEBV2_THICKEN_RADIUS_PX_3250"
        )

        return FebV2EdgeResult3250(
            edgePreMaskU83250 = cleanPreMaskU83250,
            edgeFinalU83250 = finalU83250,
            dirU83250 = dirFinalU83250,
            scoreU83250 = normalizeShortScoreToU83250(score3250, maxScore3250),
            thrHigh3250 = thrHigh3250,
            p95Score3250 = p95Score3250,
            strong3250 = strong3250,
            candidates3250 = candidates3250,
            preMaskNz3250 = preMaskNz3250,
            maskNz3250 = maskNz3250,
            finalNz3250 = finalNz3250
        )
    }

    fun buildRoiEdgePackFromBitmap3250(
        ctx: Context?,
        stillBmp: Bitmap,
        roiRectGlobal3250: Rect,
        params3250: Params3250 = Params3250(),
        debugTag3250: String = "ROI",
        filGeometryPtsGlobal3250: List<PointF>? = null,
        softVetoMaskRoiU83250: ByteArray? = null,
        vetoMaskRoiU83250: ByteArray? = null
    ): RoiEdgePack3250 {
        val roi = clampRect3250(roiRectGlobal3250, stillBmp.width, stillBmp.height)
        require(roi.width() > 4 && roi.height() > 4) {
            "EDGE3250: ROI invalido ${roi.width()}x${roi.height()}"
        }
        val filGeometryEffective3250 =
            if (params3250.diagnosticNoFilGuidance3250) null else filGeometryPtsGlobal3250

        val frontMasksRoi3250 = buildFilMasksRoiLocal3250(
            w3250 = roi.width(),
            h3250 = roi.height(),
            filGeometryPtsGlobal3250 = filGeometryEffective3250,
            roiRectGlobal3250 = roi
        )

        val workMaskRoiU83250 = frontMasksRoi3250?.workMaskRoiU83250
        val rimBodyMaskRoiU83250 = frontMasksRoi3250?.rimBodyMaskRoiU83250
        val innerBoundaryMaskRoiU83250 = frontMasksRoi3250?.innerBoundaryMaskRoiU83250
        val lensInteriorMaskRoiU83250 = frontMasksRoi3250?.lensInteriorMaskRoiU83250
        val flattenMaskRoiU83250 = frontMasksRoi3250?.flattenMaskRoiU83250
        val hardAnatomyMaskRoiU83250 = vetoMaskRoiU83250
        val softAnatomyMaskRoiU83250 = softVetoMaskRoiU83250
        Log.d(
            TAG,
            "EDGE_MASKS[$debugTag3250] flatten=${countNonZero3250(flattenMaskRoiU83250 ?: ByteArray(0))} " +
                    "eyeBrow=${countNonZero3250(softAnatomyMaskRoiU83250 ?: ByteArray(0))} " +
                    "nose=${countNonZero3250(hardAnatomyMaskRoiU83250 ?: ByteArray(0))} " +
                    "roiLocalHard=${vetoMaskRoiU83250 != null} roiLocalSoft=${softVetoMaskRoiU83250 != null} " +
                    "appliedBeforePolyline=false mode=roi_local_surgical_veto"
        )
        val roiBmp = Bitmap.createBitmap(
            stillBmp,
            roi.left,
            roi.top,
            roi.width(),
            roi.height()
        )

        val rgba = Mat()
        Utils.bitmapToMat(roiBmp, rgba)

        val bgr = Mat()
        when (rgba.channels()) {
            4 -> Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            3 -> rgba.copyTo(bgr)
            1 -> Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_GRAY2BGR)
            else -> error("EDGE3250: channels inesperados=${rgba.channels()}")
        }

        val gray = Mat()
        Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)
        val grayRawU83250 = matU8ToByteArray3250(gray)

        val rawCannyLooseU83250 = buildRawCannyLooseU83250(
            grayRawU83250 = grayRawU83250,
            w3250 = roi.width(),
            h3250 = roi.height()
        )

        if (params3250.debugSaveToGallery3250 && ctx != null) {
            debugDumpRawDiagnostics3250(
                ctx = ctx,
                grayRawU83250 = grayRawU83250,
                rawCannyLooseU83250 = rawCannyLooseU83250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                debugTag3250 = debugTag3250
            )
        }

        val pack = if (USE_FEBV2_EDGE_MAP_3250) {
            val febV2Edge3250 = buildFebV2EdgeFromGrayU83250(
                grayU83250 = grayRawU83250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                hardVetoMaskU83250 = hardAnatomyMaskRoiU83250,
                debugTag3250 = debugTag3250
            )
            RoiEdgePack3250(
                roiRectGlobal3250 = roi,
                w3250 = roi.width(),
                h3250 = roi.height(),
                grayU83250 = grayRawU83250,
                scoreU83250 = febV2Edge3250.scoreU83250,
                hScoreU83250 = febV2Edge3250.scoreU83250,
                vScoreU83250 = febV2Edge3250.scoreU83250,
                cannyU83250 = febV2Edge3250.edgeFinalU83250,
                edgeRawColdU83250 = febV2Edge3250.edgePreMaskU83250,
                edgeRawU83250 = febV2Edge3250.edgePreMaskU83250,
                edgePostU83250 = febV2Edge3250.edgeFinalU83250,
                detectorInputU83250 = febV2Edge3250.edgeFinalU83250,
                dirU83250 = febV2Edge3250.dirU83250,
                thrScore3250 = febV2Edge3250.thrHigh3250,
                pctlScore3250 = febV2Edge3250.p95Score3250.toDouble(),
                nonZeroRaw3250 = febV2Edge3250.preMaskNz3250,
                nonZeroPost3250 = febV2Edge3250.finalNz3250,
                rimMaskU83250 = rimBodyMaskRoiU83250,
                innerMaskU83250 = innerBoundaryMaskRoiU83250,
                flattenMaskU83250 = flattenMaskRoiU83250,
                lensInteriorMaskU83250 = lensInteriorMaskRoiU83250,
                vetoMaskU83250 = hardAnatomyMaskRoiU83250
            )
        } else {
            val baseEdge3250 = buildBaseEdgeMapFromRoiMat3250(
                roiMat3250 = bgr,
                hardVetoMaskRoiU83250 = hardAnatomyMaskRoiU83250,
                softVetoMaskRoiU83250 = softAnatomyMaskRoiU83250,
                debugTag3250 = debugTag3250
            )
            val dirU8Clean = ByteArray(baseEdge3250.w3250 * baseEdge3250.h3250) { 255.toByte() }
            val scoreThr = computeScoreThreshold3250(
                scoreU83250 = baseEdge3250.scoreSupportU83250,
                percentile3250 = 75.0,
                minFrac3250 = 0.0
            )
            RoiEdgePack3250(
                roiRectGlobal3250 = roi,
                w3250 = roi.width(),
                h3250 = roi.height(),
                grayU83250 = grayRawU83250,
                scoreU83250 = baseEdge3250.scoreSupportU83250,
                hScoreU83250 = baseEdge3250.scoreTransU83250,
                vScoreU83250 = baseEdge3250.scoreDarkU83250,
                cannyU83250 = baseEdge3250.edgeFinalU83250,
                edgeRawColdU83250 = baseEdge3250.edgeRawU83250,
                edgeRawU83250 = baseEdge3250.edgeRawU83250,
                edgePostU83250 = baseEdge3250.edgeFinalU83250,
                detectorInputU83250 = baseEdge3250.edgeFinalU83250,
                dirU83250 = dirU8Clean,
                thrScore3250 = scoreThr,
                pctlScore3250 = params3250.scorePercentile3250,
                nonZeroRaw3250 = countNonZero3250(baseEdge3250.edgeRawU83250),
                nonZeroPost3250 = countNonZero3250(baseEdge3250.edgeFinalU83250),
                rimMaskU83250 = rimBodyMaskRoiU83250,
                innerMaskU83250 = innerBoundaryMaskRoiU83250,
                flattenMaskU83250 = flattenMaskRoiU83250,
                lensInteriorMaskU83250 = lensInteriorMaskRoiU83250,
                vetoMaskU83250 = baseEdge3250.vetoMaskU83250
            )
        }

        Log.d(
            TAG,
            String.format(
                Locale.US,
                "EDGE3250[%s] mode=%s roi=(%d,%d %dx%d) thr=%d pctl=%.1f rawNZ=%d postNZ=%d",
                debugTag3250,
                officialEdgeMode3250(),
                roi.left,
                roi.top,
                roi.width(),
                roi.height(),
                pack.thrScore3250,
                pack.pctlScore3250,
                pack.nonZeroRaw3250,
                pack.nonZeroPost3250
            )
        )
        Log.d(
            TAG,
            "PREDET_ORDER3250[$debugTag3250] uniqueTruth=${officialEdgeMode3250()} edgeCandidateNZ=${countNonZero3250(pack.edgePostU83250)} detectorInputNZ=${countNonZero3250(pack.detectorInputU83250)}"
        )

        if (params3250.debugSaveToGallery3250 && ctx != null) {
            debugDumpRoiEdgePack3250(
                ctx = ctx,
                pack3250 = pack,
                debugTag3250 = debugTag3250,
                filGeometryPtsGlobal3250 = filGeometryEffective3250
            )
        }

        listOf(
            rgba,
            bgr,
            gray
        ).forEach { it.release() }
        roiBmp.recycle()

        return pack
    }

    fun debugDumpRoiEdgePack3250(
        ctx: Context,
        pack3250: RoiEdgePack3250,
        debugTag3250: String,
        filGeometryPtsGlobal3250: List<PointF>? = null
    ) {
        saveBitmapPng3250(
            ctx = ctx,
            bmp = u8ToBitmap3250(pack3250.grayU83250, pack3250.w3250, pack3250.h3250),
            baseName3250 = "rim_${debugTag3250}_gray"
        )
        saveBitmapPng3250(
            ctx = ctx,
            bmp = u8ToBitmap3250(pack3250.hScoreU83250, pack3250.w3250, pack3250.h3250),
            baseName3250 = "rim_${debugTag3250}_Hscore"
        )
        saveBitmapPng3250(
            ctx = ctx,
            bmp = u8ToBitmap3250(pack3250.vScoreU83250, pack3250.w3250, pack3250.h3250),
            baseName3250 = "rim_${debugTag3250}_Vscore"
        )

        val labels = listOf(
            "candidate_before_anatomy",
            "detector_input_after_anatomy"
        )

        val data = listOf(
            pack3250.edgePostU83250,
            pack3250.detectorInputU83250
        )
        var postBmp: Bitmap? = null

        data.forEachIndexed { i, bytes ->
            val bmp = u8ToBitmap3250(bytes, pack3250.w3250, pack3250.h3250)
            if (labels[i] == "detector_input_after_anatomy") postBmp = bmp
            val baseName3250 = if (labels[i] == "detector_input_after_anatomy") {
                "rim_${debugTag3250}_edges"
            } else {
                "EDGE3250_${debugTag3250}_${(i + 1).toString().padStart(2, '0')}_${labels[i]}"
            }
            saveBitmapPng3250(
                ctx = ctx,
                bmp = bmp,
                baseName3250 = baseName3250
            )
        }

        postBmp?.let { bmp ->
            val overlayBmp = bmp.copy(Bitmap.Config.ARGB_8888, true)

            val ptsRoi = filGeometryPtsGlobal3250
                ?.map {
                    PointF(
                        it.x - pack3250.roiRectGlobal3250.left,
                        it.y - pack3250.roiRectGlobal3250.top
                    )
                }
                ?.filter {
                    it.x in 0f..(pack3250.w3250 - 1).toFloat() &&
                            it.y in 0f..(pack3250.h3250 - 1).toFloat()
                }
            if (!ptsRoi.isNullOrEmpty()) {
                drawPolylineOnBitmap3250(
                    bmp = overlayBmp,
                    pts = ptsRoi,
                    color = Color.RED,
                    strokePx = 2.0f,
                    closed = true
                )

                drawFilDebugMarks3250(
                    bmp = overlayBmp,
                    pts = ptsRoi
                )
            }



            saveBitmapPng3250(
                ctx = ctx,
                bmp = overlayBmp,
                baseName3250 = "EDGE3250_${debugTag3250}_05_detector_input_plus_fil"
            )
        }
        postBmp?.let { bmp ->
            val maskOverlay = bmp.copy(Bitmap.Config.ARGB_8888, true)

            drawMaskOverlay3250(
                bmp = maskOverlay,
                pack3250 = pack3250
            )

            saveBitmapPng3250(
                ctx = ctx,
                bmp = maskOverlay,
                baseName3250 = "EDGE3250_${debugTag3250}_06_mask_overlay"
            )
        }
    }

    private data class DivineRimEdge3250(
        val edgePreVetoU83250: ByteArray,
        val edgeFinalU83250: ByteArray,
        val vValidU83250: ByteArray,
        val hValidU83250: ByteArray,
        val rejectedAmbiguousU83250: ByteArray,
        val vThr3250: Int,
        val hThr3250: Int
    )

    private fun buildDivineRimEdge3250(
        hScoreU83250: ByteArray,
        vScoreU83250: ByteArray,
        absGxU83250: ByteArray,
        absGyU83250: ByteArray,
        vetoU83250: ByteArray?,
        w3250: Int,
        h3250: Int,
        percentile3250: Double,
        minFrac3250: Double,
        debugTag3250: String
    ): DivineRimEdge3250 {
        val n3250 = w3250 * h3250
        require(hScoreU83250.size >= n3250 && vScoreU83250.size >= n3250) {
            "EDGE_DIVINO3250: score size inválido"
        }
        require(absGxU83250.size >= n3250 && absGyU83250.size >= n3250) {
            "EDGE_DIVINO3250: grad size inválido"
        }

        // No cerrar tanto el percentil: si queda demasiado alto se corta la continuidad.
        val pctl3250 = percentile3250.coerceIn(90.0, 96.0)
        val vThr3250 = computeScoreThreshold3250(
            scoreU83250 = vScoreU83250,
            percentile3250 = pctl3250,
            minFrac3250 = minFrac3250.coerceIn(0.08, 0.45)
        )
        val hThr3250 = computeScoreThreshold3250(
            scoreU83250 = hScoreU83250,
            percentile3250 = pctl3250,
            minFrac3250 = minFrac3250.coerceIn(0.08, 0.45)
        )

        val vRaw3250 = ByteArray(n3250)
        val hRaw3250 = ByteArray(n3250)
        val ambiguous3250 = ByteArray(n3250)

        var vCandidates3250 = 0
        var hCandidates3250 = 0
        var ambiguousRejected3250 = 0
        var vetoRejected3250 = 0

        // Dominancia direccional moderada: suficiente para sacar diagonales,
        // pero no tan dura como para destruir laterales/bottom del aro translúcido.
        val dominanceNum3250 = 14
        val dominanceDen3250 = 10
        val weakStrongThr3250 = min(vThr3250, hThr3250)

        for (i3250 in 0 until n3250) {
            val vetoed3250 = vetoU83250 != null &&
                    i3250 < vetoU83250.size &&
                    ((vetoU83250[i3250].toInt() and 0xFF) != 0)

            val ax3250 = absGxU83250[i3250].toInt() and 0xFF
            val ay3250 = absGyU83250[i3250].toInt() and 0xFF
            val v3250 = vScoreU83250[i3250].toInt() and 0xFF
            val hh3250 = hScoreU83250[i3250].toInt() and 0xFF

            val vertical3250 =
                v3250 >= vThr3250 &&
                        ax3250 * dominanceDen3250 >= ay3250 * dominanceNum3250 &&
                        v3250 >= hh3250

            val horizontal3250 =
                hh3250 >= hThr3250 &&
                        ay3250 * dominanceDen3250 >= ax3250 * dominanceNum3250 &&
                        hh3250 >= v3250

            val strongButAmbiguous3250 =
                max(v3250, hh3250) >= weakStrongThr3250 &&
                        !vertical3250 &&
                        !horizontal3250

            if (vetoed3250) {
                if (vertical3250 || horizontal3250 || strongButAmbiguous3250) vetoRejected3250++
                continue
            }

            if (vertical3250) {
                vRaw3250[i3250] = 0xFF.toByte()
                vCandidates3250++
            }

            if (horizontal3250) {
                hRaw3250[i3250] = 0xFF.toByte()
                hCandidates3250++
            }

            if (strongButAmbiguous3250) {
                ambiguous3250[i3250] = 0xFF.toByte()
                ambiguousRejected3250++
            }
        }

        val vPost3250 = postProcessDirectionalMask3250(
            srcU83250 = vRaw3250,
            w3250 = w3250,
            h3250 = h3250,
            vertical3250 = true
        )
        val hPost3250 = postProcessDirectionalMask3250(
            srcU83250 = hRaw3250,
            w3250 = w3250,
            h3250 = h3250,
            vertical3250 = false
        )

        val finalRaw3250 = ByteArray(n3250)
        var finalRawNz3250 = 0
        for (i3250 in 0 until n3250) {
            val on3250 =
                ((vPost3250[i3250].toInt() and 0xFF) != 0) ||
                        ((hPost3250[i3250].toInt() and 0xFF) != 0)
            if (on3250) {
                finalRaw3250[i3250] = 0xFF.toByte()
                finalRawNz3250++
            }
        }

        val final3250 = keepStructuralComponents3250(
            srcU83250 = finalRaw3250,
            w3250 = w3250,
            h3250 = h3250,
            minArea3250 = 5,
            minSpan3250 = 8
        )
        val finalNz3250 = countNonZero3250(final3250)

        Log.d(
            TAG,
            "EDGE_DIVINO3250[$debugTag3250] " +
                    "vThr=$vThr3250 hThr=$hThr3250 " +
                    "vRaw=$vCandidates3250 hRaw=$hCandidates3250 " +
                    "ambiguousRejected=$ambiguousRejected3250 vetoRejected=$vetoRejected3250 " +
                    "rawFinalNZ=$finalRawNz3250 finalNZ=$finalNz3250 " +
                    "source=hscore_vscore_directional_no_mask_gradient_post_veto"
        )

        return DivineRimEdge3250(
            edgePreVetoU83250 = finalRaw3250,
            edgeFinalU83250 = final3250,
            vValidU83250 = vPost3250,
            hValidU83250 = hPost3250,
            rejectedAmbiguousU83250 = ambiguous3250,
            vThr3250 = vThr3250,
            hThr3250 = hThr3250
        )
    }

    private fun postProcessDirectionalMask3250(
        srcU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        vertical3250: Boolean
    ): ByteArray {
        val bridged3250 = bridgeDirectionalGapsU83250(
            srcU83250 = srcU83250,
            w3250 = w3250,
            h3250 = h3250,
            vertical3250 = vertical3250,
            maxGapPx3250 = 7,
            minRunPx3250 = 2
        )

        val mat3250 = Mat(h3250, w3250, CvType.CV_8UC1)
        mat3250.put(0, 0, bridged3250)

        val kernelClose3250 = if (vertical3250) {
            Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(1.0, 5.0))
        } else {
            Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 1.0))
        }
        Imgproc.morphologyEx(mat3250, mat3250, Imgproc.MORPH_CLOSE, kernelClose3250)
        kernelClose3250.release()

        // Espesor leve, orientado: no engorda todo el mapa.
        val kernelThick3250 = if (vertical3250) {
            Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 1.0))
        } else {
            Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(1.0, 3.0))
        }
        Imgproc.dilate(mat3250, mat3250, kernelThick3250, Point(-1.0, -1.0), 1)
        kernelThick3250.release()

        val out3250 = matU8ToByteArray3250(mat3250)
        mat3250.release()
        return out3250
    }

    private fun bridgeDirectionalGapsU83250(
        srcU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        vertical3250: Boolean,
        maxGapPx3250: Int,
        minRunPx3250: Int
    ): ByteArray {
        val n3250 = w3250 * h3250
        if (srcU83250.size < n3250) return srcU83250
        val out3250 = srcU83250.copyOf()

        if (vertical3250) {
            for (x3250 in 0 until w3250) {
                var y3250 = 0
                while (y3250 < h3250) {
                    if ((out3250[y3250 * w3250 + x3250].toInt() and 0xFF) == 0) {
                        y3250++
                        continue
                    }
                    var run1End3250 = y3250
                    while (run1End3250 + 1 < h3250 &&
                        (out3250[(run1End3250 + 1) * w3250 + x3250].toInt() and 0xFF) != 0
                    ) {
                        run1End3250++
                    }
                    val run1Len3250 = run1End3250 - y3250 + 1
                    val gapStart3250 = run1End3250 + 1
                    var gapEnd3250 = gapStart3250
                    while (gapEnd3250 < h3250 &&
                        (out3250[gapEnd3250 * w3250 + x3250].toInt() and 0xFF) == 0
                    ) {
                        gapEnd3250++
                    }
                    if (gapEnd3250 >= h3250) {
                        y3250 = run1End3250 + 1
                        continue
                    }
                    val run2Start3250 = gapEnd3250
                    var run2End3250 = run2Start3250
                    while (run2End3250 + 1 < h3250 &&
                        (out3250[(run2End3250 + 1) * w3250 + x3250].toInt() and 0xFF) != 0
                    ) {
                        run2End3250++
                    }
                    val run2Len3250 = run2End3250 - run2Start3250 + 1
                    val gapLen3250 = run2Start3250 - gapStart3250
                    if (run1Len3250 >= minRunPx3250 && run2Len3250 >= minRunPx3250 && gapLen3250 in 1..maxGapPx3250) {
                        for (yy3250 in gapStart3250 until run2Start3250) {
                            out3250[yy3250 * w3250 + x3250] = 0xFF.toByte()
                        }
                    }
                    y3250 = run2End3250 + 1
                }
            }
        } else {
            for (y3250 in 0 until h3250) {
                val rowOff3250 = y3250 * w3250
                var x3250 = 0
                while (x3250 < w3250) {
                    if ((out3250[rowOff3250 + x3250].toInt() and 0xFF) == 0) {
                        x3250++
                        continue
                    }
                    var run1End3250 = x3250
                    while (run1End3250 + 1 < w3250 &&
                        (out3250[rowOff3250 + run1End3250 + 1].toInt() and 0xFF) != 0
                    ) {
                        run1End3250++
                    }
                    val run1Len3250 = run1End3250 - x3250 + 1
                    val gapStart3250 = run1End3250 + 1
                    var gapEnd3250 = gapStart3250
                    while (gapEnd3250 < w3250 &&
                        (out3250[rowOff3250 + gapEnd3250].toInt() and 0xFF) == 0
                    ) {
                        gapEnd3250++
                    }
                    if (gapEnd3250 >= w3250) {
                        x3250 = run1End3250 + 1
                        continue
                    }
                    val run2Start3250 = gapEnd3250
                    var run2End3250 = run2Start3250
                    while (run2End3250 + 1 < w3250 &&
                        (out3250[rowOff3250 + run2End3250 + 1].toInt() and 0xFF) != 0
                    ) {
                        run2End3250++
                    }
                    val run2Len3250 = run2End3250 - run2Start3250 + 1
                    val gapLen3250 = run2Start3250 - gapStart3250
                    if (run1Len3250 >= minRunPx3250 && run2Len3250 >= minRunPx3250 && gapLen3250 in 1..maxGapPx3250) {
                        for (xx3250 in gapStart3250 until run2Start3250) {
                            out3250[rowOff3250 + xx3250] = 0xFF.toByte()
                        }
                    }
                    x3250 = run2End3250 + 1
                }
            }
        }

        return out3250
    }

    private fun keepStructuralComponents3250(
        srcU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        minArea3250: Int,
        minSpan3250: Int
    ): ByteArray {
        val n3250 = w3250 * h3250
        if (srcU83250.size < n3250) return srcU83250

        val labels3250 = IntArray(n3250)
        val queue3250 = IntArray(n3250)
        val out3250 = ByteArray(n3250)
        var label3250 = 0

        for (start3250 in 0 until n3250) {
            if ((srcU83250[start3250].toInt() and 0xFF) == 0) continue
            if (labels3250[start3250] != 0) continue

            label3250++
            var qHead3250 = 0
            var qTail3250 = 0
            queue3250[qTail3250++] = start3250
            labels3250[start3250] = label3250

            var area3250 = 0
            var minX3250 = w3250
            var maxX3250 = 0
            var minY3250 = h3250
            var maxY3250 = 0

            while (qHead3250 < qTail3250) {
                val i3250 = queue3250[qHead3250++]
                area3250++

                val y3250 = i3250 / w3250
                val x3250 = i3250 - y3250 * w3250

                if (x3250 < minX3250) minX3250 = x3250
                if (x3250 > maxX3250) maxX3250 = x3250
                if (y3250 < minY3250) minY3250 = y3250
                if (y3250 > maxY3250) maxY3250 = y3250

                for (dy3250 in -1..1) {
                    val yy3250 = y3250 + dy3250
                    if (yy3250 < 0 || yy3250 >= h3250) continue

                    for (dx3250 in -1..1) {
                        if (dx3250 == 0 && dy3250 == 0) continue
                        val xx3250 = x3250 + dx3250
                        if (xx3250 < 0 || xx3250 >= w3250) continue

                        val j3250 = yy3250 * w3250 + xx3250
                        if (labels3250[j3250] != 0) continue
                        if ((srcU83250[j3250].toInt() and 0xFF) == 0) continue

                        labels3250[j3250] = label3250
                        queue3250[qTail3250++] = j3250
                    }
                }
            }

            val spanX3250 = maxX3250 - minX3250 + 1
            val spanY3250 = maxY3250 - minY3250 + 1
            val keep3250 = area3250 >= minArea3250 && max(spanX3250, spanY3250) >= minSpan3250

            if (keep3250) {
                for (q3250 in 0 until qTail3250) {
                    out3250[queue3250[q3250]] = 0xFF.toByte()
                }
            }
        }

        return out3250
    }

    private fun ensureOddClamped3250(value3250: Int, min3250: Int, max3250: Int): Int {
        var out3250 = value3250.coerceIn(min3250, max3250)
        if (out3250 % 2 == 0) out3250++
        if (out3250 > max3250) out3250 -= 2
        return out3250.coerceAtLeast(3)
    }

    private fun debugDumpRawDiagnostics3250(
        ctx: Context,
        grayRawU83250: ByteArray,
        rawCannyLooseU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        debugTag3250: String
    ) {
        val grayBmp = u8ToBitmap3250(grayRawU83250, w3250, h3250)
        saveBitmapPng3250(
            ctx = ctx,
            bmp = grayBmp,
            baseName3250 = "EDGE3250_${debugTag3250}_00_gray_roi_raw"
        )

        val grayMat = Mat(h3250, w3250, CvType.CV_8UC1)
        grayMat.put(0, 0, grayRawU83250)

        val gx16 = Mat()
        val gy16 = Mat()
        Imgproc.Scharr(grayMat, gx16, CvType.CV_16S, 1, 0, 1.0, 0.0)
        Imgproc.Scharr(grayMat, gy16, CvType.CV_16S, 0, 1, 1.0, 0.0)
        val absGx = Mat()
        val absGy = Mat()
        Core.convertScaleAbs(gx16, absGx)
        Core.convertScaleAbs(gy16, absGy)
        val score = Mat()
        Core.max(absGx, absGy, score)
        val rawScoreU8 = matU8ToByteArray3250(score)
        saveBitmapPng3250(
            ctx = ctx,
            bmp = u8ToBitmap3250(rawScoreU8, w3250, h3250),
            baseName3250 = "EDGE3250_${debugTag3250}_00_raw_scharr_score"
        )

        saveBitmapPng3250(
            ctx = ctx,
            bmp = u8ToBitmap3250(rawCannyLooseU83250, w3250, h3250),
            baseName3250 = "EDGE3250_${debugTag3250}_00_raw_canny_loose"
        )

        Log.d(
            TAG,
            "RAW_EDGE3250[$debugTag3250] gray=${countNonZero3250(grayRawU83250)} " +
                    "rawCannyNZ=${countNonZero3250(rawCannyLooseU83250)} rawAllPolyDump=false " +
                    "reason=preseed_binary_is_official_debug"
        )
        listOf(grayMat, gx16, gy16, absGx, absGy, score).forEach { it.release() }
    }


    private fun buildRawCannyLooseU83250(
        grayRawU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): ByteArray {
        val grayMat = Mat(h3250, w3250, CvType.CV_8UC1)
        grayMat.put(0, 0, grayRawU83250)
        val rawCanny = Mat()
        Imgproc.Canny(grayMat, rawCanny, 20.0, 60.0, 3, false)
        val out = matU8ToByteArray3250(rawCanny)
        grayMat.release()
        rawCanny.release()
        return out
    }

    private fun postProcessEdgeU83250(
        srcU83250: Mat,
        closeRadius3250: Int,
        bridgeGapPx3250: Int,
        bridgeMinRunPx3250: Int,
        dilateIters3250: Int
    ): Mat {
        val work = Mat()
        srcU83250.copyTo(work)

        if (closeRadius3250 > 0) {
            val k = 2 * closeRadius3250 + 1
            val kernel = Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE,
                Size(k.toDouble(), k.toDouble())
            )
            Imgproc.morphologyEx(work, work, Imgproc.MORPH_CLOSE, kernel)
            kernel.release()
        }

        val tmpBridge = bridgeHorizontalGaps3250(
            srcU83250 = work,
            maxGapPx3250 = bridgeGapPx3250,
            minRunPx3250 = bridgeMinRunPx3250
        )
        work.release()

        if (dilateIters3250 > 0) {
            val kernel = Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE,
                Size(3.0, 3.0)
            )
            Imgproc.dilate(tmpBridge, tmpBridge, kernel, Point(-1.0, -1.0), dilateIters3250)
            kernel.release()
        }

        return tmpBridge
    }

    private fun bridgeHorizontalGaps3250(
        srcU83250: Mat,
        maxGapPx3250: Int,
        minRunPx3250: Int
    ): Mat {
        val w = srcU83250.cols()
        val h = srcU83250.rows()
        val arr = ByteArray(w * h)
        srcU83250.get(0, 0, arr)

        for (y in 0 until h) {
            val rowOff = y * w
            var x = 0

            while (x < w) {
                if ((arr[rowOff + x].toInt() and 0xFF) == 0) {
                    x++
                    continue
                }

                var run1End = x
                while (run1End + 1 < w && (arr[rowOff + run1End + 1].toInt() and 0xFF) != 0) {
                    run1End++
                }
                val run1Len = run1End - x + 1

                val gapStart = run1End + 1
                var gapEnd = gapStart
                while (gapEnd < w && (arr[rowOff + gapEnd].toInt() and 0xFF) == 0) {
                    gapEnd++
                }

                if (gapEnd >= w) {
                    x = run1End + 1
                    continue
                }

                val run2Start = gapEnd
                var run2End = run2Start
                while (run2End + 1 < w && (arr[rowOff + run2End + 1].toInt() and 0xFF) != 0) {
                    run2End++
                }
                val run2Len = run2End - run2Start + 1
                val gapLen = run2Start - gapStart

                if (run1Len >= minRunPx3250 && run2Len >= minRunPx3250 && gapLen in 1..maxGapPx3250) {
                    for (xx in gapStart until run2Start) {
                        arr[rowOff + xx] = 0xFF.toByte()
                    }
                }

                x = run2End + 1
            }
        }

        val out = Mat(h, w, CvType.CV_8UC1)
        out.put(0, 0, arr)
        return out
    }

    private fun buildDirMap3250(gx16: Mat, gy16: Mat): ByteArray {
        val w = gx16.cols()
        val h = gx16.rows()

        val gxArr = ShortArray(w * h)
        val gyArr = ShortArray(w * h)
        gx16.get(0, 0, gxArr)
        gy16.get(0, 0, gyArr)

        val out = ByteArray(w * h)

        val r225 = 22.5 * PI / 180.0
        val r675 = 67.5 * PI / 180.0
        val r1125 = 112.5 * PI / 180.0
        val r1575 = 157.5 * PI / 180.0

        for (i in out.indices) {
            val gx = gxArr[i].toInt()
            val gy = gyArr[i].toInt()

            if (gx == 0 && gy == 0) {
                out[i] = 255.toByte()
                continue
            }

            var ang = atan2(gy.toDouble(), gx.toDouble())
            if (ang < 0.0) ang += PI

            out[i] = when {
                ang < r225 -> 0
                ang < r675 -> 1
                ang < r1125 -> 2
                ang < r1575 -> 3
                else -> 0
            }.toByte()
        }

        return out
    }
    private fun buildScoreGuideMask3250(
        rimBodyMaskU83250: ByteArray?,
        innerBoundaryMaskU83250: ByteArray?
    ): ByteArray? {

        if (rimBodyMaskU83250 == null && innerBoundaryMaskU83250 == null) return null

        val n = rimBodyMaskU83250?.size ?: innerBoundaryMaskU83250?.size ?: return null
        if (rimBodyMaskU83250 != null && rimBodyMaskU83250.size != n) return null
        if (innerBoundaryMaskU83250 != null && innerBoundaryMaskU83250.size != n) return null

        val out = ByteArray(n)

        for (i in 0 until n) {
            val av = rimBodyMaskU83250?.get(i)?.toInt()?.and(0xFF) ?: 0
            val bv = innerBoundaryMaskU83250?.get(i)?.toInt()?.and(0xFF) ?: 0

            if (av != 0 || bv != 0) {
                out[i] = 255.toByte()
            }
        }

        return out
    }

    private fun febV2PercentileFromHist3250(hist3250: IntArray, maxScore3250: Int, q3250: Float): Int {
        var total3250 = 0
        for (c3250 in hist3250) total3250 += c3250
        if (total3250 <= 0) return 0
        val target3250 = (total3250 * q3250).toInt().coerceIn(0, total3250 - 1)
        var acc3250 = 0
        for (bin3250 in hist3250.indices) {
            acc3250 += hist3250[bin3250]
            if (acc3250 > target3250) {
                return (bin3250 * maxScore3250) / (hist3250.size - 1).coerceAtLeast(1)
            }
        }
        return maxScore3250
    }

    private fun febV2ComputeThrHigh3250(maxScore3250: Int, p95Score3250: Int): Int {
        val thrBase3250 = max(
            FEBV2_EDGE_THR_MIN_3250,
            (FEBV2_EDGE_THR_FRAC_3250 * maxScore3250.toFloat()).toInt()
        )
        val thrCap3250 = max(
            FEBV2_EDGE_THR_MIN_3250,
            (FEBV2_P95_CAP_K_3250 * p95Score3250.toFloat()).toInt()
        )
        return min(thrBase3250, thrCap3250).coerceAtLeast(FEBV2_EDGE_THR_MIN_3250)
    }

    private fun febV2QuantizeDir3250(gx3250: Int, gy3250: Int, ax3250: Int, ay3250: Int): Int {
        if (ax3250 == 0 && ay3250 == 0) return 0
        if (ay3250 * FEBV2_TAN22_DEN_3250 <= ax3250 * FEBV2_TAN22_NUM_3250) return 0
        if (ay3250 * FEBV2_TAN67_DEN_3250 >= ax3250 * FEBV2_TAN67_NUM_3250) return 2
        return if ((gx3250 xor gy3250) >= 0) 1 else 3
    }

    private fun febV2NmsNeighbors3250(i3250: Int, w3250: Int, dir3250: Int): Pair<Int, Int> {
        return when (dir3250) {
            0 -> (i3250 - 1) to (i3250 + 1)
            2 -> (i3250 - w3250) to (i3250 + w3250)
            1 -> (i3250 - w3250 - 1) to (i3250 + w3250 + 1)
            else -> (i3250 - w3250 + 1) to (i3250 + w3250 - 1)
        }
    }

    private fun applyHardVetoToBinary3250(edgeU83250: ByteArray, hardVetoMaskU83250: ByteArray?): ByteArray {
        val out3250 = edgeU83250.copyOf()
        if (hardVetoMaskU83250 == null || hardVetoMaskU83250.size != out3250.size) return out3250
        for (i3250 in out3250.indices) {
            if ((hardVetoMaskU83250[i3250].toInt() and 0xFF) != 0) out3250[i3250] = 0
        }
        return out3250
    }

    private fun thickenFebV2EdgeMapU83250(
        srcU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        radius3250: Int,
        iters3250: Int,
        hardVetoMaskU83250: ByteArray?
    ): ByteArray {
        val n3250 = w3250 * h3250
        if (srcU83250.size != n3250 || radius3250 <= 0 || iters3250 <= 0) return srcU83250
        var src3250 = srcU83250
        repeat(iters3250) {
            val dst3250 = ByteArray(n3250)
            for (y3250 in 0 until h3250) {
                val y03250 = max(0, y3250 - radius3250)
                val y13250 = min(h3250 - 1, y3250 + radius3250)
                val rowOut3250 = y3250 * w3250
                for (x3250 in 0 until w3250) {
                    val i3250 = rowOut3250 + x3250
                    if (hardVetoMaskU83250 != null &&
                        (hardVetoMaskU83250[i3250].toInt() and 0xFF) != 0
                    ) continue
                    val x03250 = max(0, x3250 - radius3250)
                    val x13250 = min(w3250 - 1, x3250 + radius3250)
                    var hit3250 = false
                    run {
                        var yy3250 = y03250
                        while (yy3250 <= y13250) {
                            val row3250 = yy3250 * w3250
                            var xx3250 = x03250
                            while (xx3250 <= x13250) {
                                if ((src3250[row3250 + xx3250].toInt() and 0xFF) != 0) {
                                    hit3250 = true
                                    return@run
                                }
                                xx3250++
                            }
                            yy3250++
                        }
                    }
                    if (hit3250) dst3250[i3250] = 0xFF.toByte()
                }
            }
            src3250 = dst3250
        }
        return src3250
    }

    private fun removeSmallFebV2ComponentsU83250(
        srcU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        minArea3250: Int
    ): ByteArray {
        val n3250 = w3250 * h3250
        if (srcU83250.size != n3250 || minArea3250 <= 1) return srcU83250
        val out3250 = ByteArray(n3250)
        val seen3250 = ByteArray(n3250)
        val queue3250 = IntArray(n3250)
        val comp3250 = IntArray(n3250)
        for (start3250 in 0 until n3250) {
            if (seen3250[start3250].toInt() != 0) continue
            if ((srcU83250[start3250].toInt() and 0xFF) == 0) continue
            var head3250 = 0
            var tail3250 = 0
            var count3250 = 0
            seen3250[start3250] = 1
            queue3250[tail3250++] = start3250
            while (head3250 < tail3250) {
                val i3250 = queue3250[head3250++]
                comp3250[count3250++] = i3250
                val x3250 = i3250 % w3250
                val y3250 = i3250 / w3250
                for (dy3250 in -1..1) {
                    val yy3250 = y3250 + dy3250
                    if (yy3250 < 0 || yy3250 >= h3250) continue
                    for (dx3250 in -1..1) {
                        if (dx3250 == 0 && dy3250 == 0) continue
                        val xx3250 = x3250 + dx3250
                        if (xx3250 < 0 || xx3250 >= w3250) continue
                        val j3250 = yy3250 * w3250 + xx3250
                        if (seen3250[j3250].toInt() != 0) continue
                        if ((srcU83250[j3250].toInt() and 0xFF) == 0) continue
                        seen3250[j3250] = 1
                        queue3250[tail3250++] = j3250
                    }
                }
            }
            if (count3250 >= minArea3250) {
                for (k3250 in 0 until count3250) out3250[comp3250[k3250]] = 0xFF.toByte()
            }
        }
        return out3250
    }

    private fun normalizeShortScoreToU83250(score3250: ShortArray, maxScore3250: Int): ByteArray {
        val out3250 = ByteArray(score3250.size)
        if (maxScore3250 <= 0) return out3250
        for (i3250 in score3250.indices) {
            val v3250 = ((score3250[i3250].toInt().coerceAtLeast(0) * 255.0f) / maxScore3250.toFloat())
                .roundToInt()
                .coerceIn(0, 255)
            out3250[i3250] = v3250.toByte()
        }
        return out3250
    }

    private fun computeScoreThreshold3250(
        scoreU83250: ByteArray,
        percentile3250: Double,
        minFrac3250: Double,
        guideMaskU83250: ByteArray? = null
    ): Int {
        val hist = IntArray(256)
        var maxV = 0
        var total = 0

        for (i in scoreU83250.indices) {
            if (guideMaskU83250 != null) {
                val m = guideMaskU83250[i].toInt() and 0xFF
                if (m == 0) continue
            }

            val v = scoreU83250[i].toInt() and 0xFF
            hist[v]++
            total++
            if (v > maxV) maxV = v
        }

        if (total <= 0 || maxV <= 0) return 1

        val target = (total * (percentile3250 / 100.0))
            .roundToInt()
            .coerceIn(1, total)

        var acc = 0
        var pctl = maxV

        for (v in 0..255) {
            acc += hist[v]
            if (acc >= target) {
                pctl = v
                break
            }
        }

        val minThr = max(1, (maxV * minFrac3250).roundToInt())
        return max(pctl, minThr)
    }
    private fun computePercentileU83250(
        valuesU83250: ByteArray,
        percentile3250: Double,
        ignoreZeros3250: Boolean
    ): Double {
        val hist = IntArray(256)
        var total = 0

        for (b in valuesU83250) {
            val v = b.toInt() and 0xFF
            if (ignoreZeros3250 && v == 0) continue
            hist[v]++
            total++
        }

        if (total <= 0) return 0.0

        val p = percentile3250.coerceIn(0.0, 100.0)
        val target = kotlin.math.ceil(total * (p / 100.0)).toInt().coerceAtLeast(1)

        var acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= target) return v.toDouble()
        }

        return 255.0
    }

    private fun matU8ToByteArray3250(mat: Mat): ByteArray {
        require(mat.type() == CvType.CV_8UC1) {
            "EDGE3250: matU8ToByteArray espera CV_8UC1, llegó type=${mat.type()}"
        }
        val arr = ByteArray(mat.rows() * mat.cols())
        mat.get(0, 0, arr)
        return arr
    }

    private fun u8ToBitmap3250(u8: ByteArray, w: Int, h: Int): Bitmap {
        require(u8.size == w * h) {
            "EDGE3250: u8ToBitmap size mismatch expected=${w * h} actual=${u8.size}"
        }

        val pixels = IntArray(w * h)
        for (i in u8.indices) {
            val v = u8[i].toInt() and 0xFF
            pixels[i] = Color.argb(255, v, v, v)
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun countNonZero3250(arr: ByteArray): Int {
        var c = 0
        for (b in arr) {
            if ((b.toInt() and 0xFF) != 0) c++
        }
        return c
    }

    private fun validateMaskSize3250(maskU83250: ByteArray?, n3250: Int, name3250: String) {
        require(maskU83250 == null || maskU83250.size == n3250) {
            "BASE_EDGE3250: $name3250 size mismatch expected=$n3250 actual=${maskU83250?.size}"
        }
    }

    private fun normalizeFloatToU8Pctl3250(values3250: FloatArray, percentile3250: Double): ByteArray {
        val nonZero3250 = FloatArray(values3250.size)
        var count3250 = 0
        for (v3250 in values3250) {
            if (v3250 > 0f) {
                nonZero3250[count3250++] = v3250
            }
        }
        if (count3250 == 0) return ByteArray(values3250.size)

        val trimmed3250 = nonZero3250.copyOf(count3250)
        java.util.Arrays.sort(trimmed3250)
        val p3250 = percentile3250.coerceIn(0.0, 100.0)
        val idx3250 = kotlin.math.ceil((count3250 - 1) * (p3250 / 100.0))
            .toInt()
            .coerceIn(0, count3250 - 1)
        val q3250 = trimmed3250[idx3250].coerceAtLeast(1e-6f)
        val out3250 = ByteArray(values3250.size)

        for (i3250 in values3250.indices) {
            val scaled3250 = (values3250[i3250] * 255.0f / q3250)
                .roundToInt()
                .coerceIn(0, 255)
            out3250[i3250] = scaled3250.toByte()
        }

        return out3250
    }

    private fun percentileNonZeroU83250(valuesU83250: ByteArray, percentile3250: Double): Int {
        val hist3250 = IntArray(256)
        var total3250 = 0
        for (b3250 in valuesU83250) {
            val v3250 = b3250.toInt() and 0xFF
            if (v3250 == 0) continue
            hist3250[v3250]++
            total3250++
        }
        if (total3250 == 0) return 256

        val p3250 = percentile3250.coerceIn(0.0, 100.0)
        val target3250 = kotlin.math.ceil(total3250 * (p3250 / 100.0))
            .toInt()
            .coerceIn(1, total3250)
        var acc3250 = 0
        for (v3250 in 1..255) {
            acc3250 += hist3250[v3250]
            if (acc3250 >= target3250) return v3250
        }
        return 255
    }

    private fun thresholdSupportU83250(srcU83250: ByteArray, dst3250: Mat, threshold3250: Int) {
        val out3250 = ByteArray(srcU83250.size)
        if (threshold3250 <= 255) {
            for (i3250 in srcU83250.indices) {
                if ((srcU83250[i3250].toInt() and 0xFF) >= threshold3250) {
                    out3250[i3250] = 0xFF.toByte()
                }
            }
        }
        dst3250.put(0, 0, out3250)
    }

    private fun mergeBaseVetoMasks3250(
        hardVetoU83250: ByteArray?,
        softVetoU83250: ByteArray?,
        n3250: Int
    ): ByteArray? {
        if (hardVetoU83250 == null && softVetoU83250 == null) return null
        validateMaskSize3250(hardVetoU83250, n3250, "hardVetoMaskRoiU83250")
        validateMaskSize3250(softVetoU83250, n3250, "softVetoMaskRoiU83250")

        val out3250 = ByteArray(n3250)
        for (i3250 in 0 until n3250) {
            val hard3250 = hardVetoU83250 != null && ((hardVetoU83250[i3250].toInt() and 0xFF) != 0)
            val soft3250 = softVetoU83250 != null && ((softVetoU83250[i3250].toInt() and 0xFF) != 0)
            if (hard3250 || soft3250) out3250[i3250] = 0xFF.toByte()
        }
        return out3250
    }

    private fun cleanBaseComponents3250(
        srcU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        minArea3250: Int,
        minSpan3250: Int
    ): ByteArray {
        val n3250 = w3250 * h3250
        require(srcU83250.size == n3250) {
            "BASE_EDGE3250: component input size mismatch expected=$n3250 actual=${srcU83250.size}"
        }
        val labels3250 = IntArray(n3250)
        val queue3250 = IntArray(n3250)
        val out3250 = ByteArray(n3250)
        var label3250 = 0

        for (start3250 in 0 until n3250) {
            if ((srcU83250[start3250].toInt() and 0xFF) == 0 || labels3250[start3250] != 0) continue

            label3250++
            var qHead3250 = 0
            var qTail3250 = 0
            queue3250[qTail3250++] = start3250
            labels3250[start3250] = label3250
            var area3250 = 0
            var minX3250 = w3250
            var maxX3250 = 0
            var minY3250 = h3250
            var maxY3250 = 0

            while (qHead3250 < qTail3250) {
                val i3250 = queue3250[qHead3250++]
                area3250++
                val y3250 = i3250 / w3250
                val x3250 = i3250 - y3250 * w3250
                if (x3250 < minX3250) minX3250 = x3250
                if (x3250 > maxX3250) maxX3250 = x3250
                if (y3250 < minY3250) minY3250 = y3250
                if (y3250 > maxY3250) maxY3250 = y3250

                for (dy3250 in -1..1) {
                    val yy3250 = y3250 + dy3250
                    if (yy3250 < 0 || yy3250 >= h3250) continue
                    for (dx3250 in -1..1) {
                        if (dx3250 == 0 && dy3250 == 0) continue
                        val xx3250 = x3250 + dx3250
                        if (xx3250 < 0 || xx3250 >= w3250) continue
                        val j3250 = yy3250 * w3250 + xx3250
                        if (labels3250[j3250] != 0) continue
                        if ((srcU83250[j3250].toInt() and 0xFF) == 0) continue
                        labels3250[j3250] = label3250
                        queue3250[qTail3250++] = j3250
                    }
                }
            }

            val spanX3250 = maxX3250 - minX3250 + 1
            val spanY3250 = maxY3250 - minY3250 + 1
            val keep3250 = area3250 >= minArea3250 || max(spanX3250, spanY3250) >= minSpan3250
            if (keep3250) {
                for (q3250 in 0 until qTail3250) {
                    out3250[queue3250[q3250]] = 0xFF.toByte()
                }
            }
        }

        return out3250
    }

    private fun clampRect3250(r: Rect, maxW: Int, maxH: Int): Rect {
        val l = r.left.coerceIn(0, maxW - 1)
        val t = r.top.coerceIn(0, maxH - 1)
        val rr = r.right.coerceIn(l + 1, maxW)
        val bb = r.bottom.coerceIn(t + 1, maxH)
        return Rect(l, t, rr, bb)
    }

    private fun ensureOdd3250(v: Int): Int {
        return if (v % 2 == 0) v + 1 else v
    }

    private fun buildGuidedGray3250(
        graySrcU83250: ByteArray,
        blurSoftU83250: ByteArray,
        blurStrongU83250: ByteArray,
        workMaskU83250: ByteArray?,
        rimBodyMaskU83250: ByteArray?,
        lensInteriorMaskU83250: ByteArray?,
        innerBoundaryMaskU83250: ByteArray?,
        flattenMaskU83250: ByteArray?
    ): ByteArray {
        val n = graySrcU83250.size
        val out = ByteArray(n)

        val hasWork = workMaskU83250 != null
        val hasRim = rimBodyMaskU83250 != null
        val hasInner = innerBoundaryMaskU83250 != null
        val hasFlatten = flattenMaskU83250 != null
        val hasLensInterior = lensInteriorMaskU83250 != null

        for (i in 0 until n) {
            val gray = graySrcU83250[i].toInt() and 0xFF
            val soft = blurSoftU83250[i].toInt() and 0xFF
            val strong = blurStrongU83250[i].toInt() and 0xFF

            val inLensInterior =
                hasLensInterior && ((lensInteriorMaskU83250[i].toInt() and 0xFF) != 0)

            val inInner =
                hasInner && ((innerBoundaryMaskU83250[i].toInt() and 0xFF) != 0)

            val inRim =
                hasRim && ((rimBodyMaskU83250[i].toInt() and 0xFF) != 0)

            val inWork =
                hasWork && ((workMaskU83250[i].toInt() and 0xFF) != 0)

            val flattenW =
                if (hasFlatten) {
                    ((flattenMaskU83250[i].toInt() and 0xFF) / 255f).coerceIn(0f, 1f)
                } else {
                    0f
                }

            val v = when {
                inInner -> {
                    ((gray * 0.88f) + (soft * 0.12f)).roundToInt()
                }

                inRim -> {
                    ((gray * 0.72f) + (soft * 0.28f)).roundToInt()
                }

                inWork || inLensInterior || flattenW > 0f -> {
                    val base =
                        (soft * 0.35f) + (strong * 0.65f)

                    val mixed =
                        (base * (1f - flattenW)) + (strong * flattenW)

                    mixed.roundToInt()
                }

                else -> {
                    ((gray * 0.12f) + (strong * 0.88f)).roundToInt()
                }
            }

            out[i] = v.coerceIn(0, 255).toByte()
        }

        return out
    }
    private fun buildVetoRoi3250(
        vetoMaskRoiU83250: ByteArray?,
        log3250: Boolean = true
    ): ByteArray? {
        val n = vetoMaskRoiU83250?.size ?: return null
        val out = ByteArray(n)
        var cDetectorVeto = 0
        for (i in 0 until n) {
            if ((vetoMaskRoiU83250[i].toInt() and 0xFF) != 0) {
                out[i] = 0xFF.toByte()
                cDetectorVeto++
            }
        }
        if (log3250) {
            Log.d(
                TAG,
                "EDGE_VETO hardAnatomy=$cDetectorVeto out=$cDetectorVeto " +
                        "policy=hard_eyeInterior_iris_immediateNose_only noLensInterior=true noFilProtection=true"
            )
        }
        return out
    }

    private fun applyVeto3250(
        srcU83250: ByteArray,
        vetoU83250: ByteArray?,
        zeroValue3250: Int
    ): ByteArray {
        if (vetoU83250 == null || vetoU83250.size < srcU83250.size) return srcU83250

        val out = srcU83250.copyOf()
        val z = zeroValue3250.coerceIn(0, 255).toByte()

        for (i in out.indices) {
            if ((vetoU83250[i].toInt() and 0xFF) != 0) {
                out[i] = z
            }
        }


        return out
    }
    private fun buildConditionedSoftVetoMask3250(
        softVetoMaskRoiU83250: ByteArray?,
        hardVetoMaskRoiU83250: ByteArray?,
        edgePostPreHardU83250: ByteArray,
        scorePreHardU83250: ByteArray,
        hScorePreHardU83250: ByteArray,
        vScorePreHardU83250: ByteArray,
        scoreThr3250: Int,
        w3250: Int,
        h3250: Int,
        debugTag3250: String
    ): ByteArray? {
        if (softVetoMaskRoiU83250 == null || softVetoMaskRoiU83250.size < edgePostPreHardU83250.size) return null
        if (hScorePreHardU83250.size < edgePostPreHardU83250.size) return null
        if (vScorePreHardU83250.size < edgePostPreHardU83250.size) return null

        val n = edgePostPreHardU83250.size
        val out = ByteArray(n)

        var soft = 0
        var keepOld = 0
        var keepTopScore = 0
        var conditioned = 0
        var hard = 0

        val hMin3250 = (scoreThr3250 * 0.62f)
            .roundToInt()
            .coerceIn(1, 255)

        for (i in 0 until n) {
            val isHard =
                hardVetoMaskRoiU83250 != null &&
                        i < hardVetoMaskRoiU83250.size &&
                        ((hardVetoMaskRoiU83250[i].toInt() and 0xFF) != 0)

            if (isHard) hard++

            if ((softVetoMaskRoiU83250[i].toInt() and 0xFF) == 0) continue

            soft++

            val edgeOn = (edgePostPreHardU83250[i].toInt() and 0xFF) != 0
            val scoreV = scorePreHardU83250[i].toInt() and 0xFF
            val hV = hScorePreHardU83250[i].toInt() and 0xFF
            val vV = vScorePreHardU83250[i].toInt() and 0xFF

            val y = i / w3250
            val x = i - y * w3250

            var neigh3 = 0
            for (dy in -1..1) {
                for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue

                    val xx = x + dx
                    val yy = y + dy

                    if (xx < 0 || yy < 0 || xx >= w3250 || yy >= h3250) continue

                    val j = yy * w3250 + xx
                    if ((edgePostPreHardU83250[j].toInt() and 0xFF) != 0) {
                        neigh3++
                    }
                }
            }

            var horiz = 0
            for (dx in -5..5) {
                if (dx == 0) continue

                val xx = x + dx
                if (xx < 0 || xx >= w3250) continue

                val j = y * w3250 + xx
                if ((edgePostPreHardU83250[j].toInt() and 0xFF) != 0) {
                    horiz++
                }
            }

            var horizNear = 0
            for (dy in -1..1) {
                val yy = y + dy
                if (yy < 0 || yy >= h3250) continue

                for (dx in -5..5) {
                    if (dx == 0 && dy == 0) continue

                    val xx = x + dx
                    if (xx < 0 || xx >= w3250) continue

                    val j = yy * w3250 + xx
                    if ((edgePostPreHardU83250[j].toInt() and 0xFF) != 0) {
                        horizNear++
                    }
                }
            }

            val edgeStrong =
                edgeOn &&
                        scoreV >= scoreThr3250

            val continuous =
                neigh3 >= 2

            val topScoreEvidence =
                !isHard &&
                        edgeOn &&
                        hV >= hMin3250 &&
                        hV >= vV &&
                        horiz >= 3

            val topLineEvidence =
                !isHard &&
                        edgeOn &&
                        hV >= hMin3250 &&
                        hV >= (vV * 0.85f).roundToInt().coerceIn(0, 255) &&
                        horizNear >= 5

            when {
                topScoreEvidence || topLineEvidence -> {
                    keepTopScore++
                }

                edgeStrong || continuous -> {
                    keepOld++
                }

                else -> {
                    out[i] = 0xFF.toByte()
                    conditioned++
                }
            }
        }

        Log.d(
            TAG,
            "EDGE_BROW_TOP_CONGRUENCE3250[$debugTag3250] " +
                    "soft=$soft keepOld=$keepOld keepTopScore=$keepTopScore " +
                    "conditioned=$conditioned hard=$hard hMin=$hMin3250 thr=$scoreThr3250"
        )

        return out
    }
    private fun mergeVetoMasks3250(hard: ByteArray?, conditioned: ByteArray?): ByteArray? {
        val n = hard?.size ?: conditioned?.size ?: return null
        val out = ByteArray(n)
        for (i in 0 until n) {
            val h = hard != null && i < hard.size && (hard[i].toInt() and 0xFF) != 0
            val c = conditioned != null && i < conditioned.size && (conditioned[i].toInt() and 0xFF) != 0
            if (h || c) out[i] = 0xFF.toByte()
        }
        return out
    }
    private fun drawPolylineOnBitmap3250(
        bmp: Bitmap,
        pts: List<PointF>,
        color: Int,
        strokePx: Float,
        closed: Boolean
    ) {
        if (pts.size < 2) return

        val canvas = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = strokePx
        }

        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            canvas.drawLine(a.x, a.y, b.x, b.y, p)
        }

        if (closed) {
            val a = pts.last()
            val b = pts.first()
            canvas.drawLine(a.x, a.y, b.x, b.y, p)
        }
    }

    private fun saveBitmapPng3250(
        ctx: Context,
        bmp: Bitmap,
        baseName3250: String
    ): Uri? {
        val resolver = ctx.contentResolver
        val fileName = "${baseName3250}_${System.currentTimeMillis()}.png"

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PrecalDNP")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null

        return try {
            resolver.openOutputStream(uri)?.use { os ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, os)
            }
            resolver.update(
                uri,
                ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                },
                null,
                null
            )
            uri
        } catch (t: Throwable) {
            Log.e(TAG, "EDGE3250: saveBitmapPng falló $baseName3250", t)
            null
        }

    }
    private fun drawFilDebugMarks3250(
        bmp: Bitmap,
        pts: List<PointF>
    ) {
        if (pts.isEmpty()) return

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        for (p in pts) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }

        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f

        val canvas = Canvas(bmp)

        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.YELLOW
            style = Paint.Style.STROKE
            strokeWidth = 2.0f
        }

        val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.CYAN
            style = Paint.Style.STROKE
            strokeWidth = 2.0f
        }

        canvas.drawRect(minX, minY, maxX, maxY, boxPaint)

        canvas.drawLine(cx - 10f, cy, cx + 10f, cy, centerPaint)
        canvas.drawLine(cx, cy - 10f, cx, cy + 10f, centerPaint)
    }
    private fun drawMaskOverlay3250(
        bmp: Bitmap,
        pack3250: RoiEdgePack3250
    ) {
        val w = pack3250.w3250
        val h = pack3250.h3250

        fun on(mask: ByteArray?, i: Int): Boolean {
            return mask != null &&
                    mask.size > i &&
                    ((mask[i].toInt() and 0xFF) != 0)
        }

        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)

        for (i in pixels.indices) {
            val base = pixels[i]

            val color = when {
                on(pack3250.rimMaskU83250, i) -> Color.argb(160, 0, 255, 0)
                on(pack3250.innerMaskU83250, i) -> Color.argb(180, 0, 255, 255)
                on(pack3250.flattenMaskU83250, i) -> Color.argb(120, 255, 0, 255)
                on(pack3250.lensInteriorMaskU83250, i) -> Color.argb(100, 255, 255, 0)
                on(pack3250.vetoMaskU83250, i) -> Color.argb(130, 255, 0, 0)
                else -> null
            }

            if (color != null) {
                pixels[i] = blendArgb3250(base, color)
            }
        }

        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    }
    private fun buildFilMasksRoiLocal3250(
        w3250: Int,
        h3250: Int,
        filGeometryPtsGlobal3250: List<PointF>?,
        roiRectGlobal3250: Rect
    ): FrontMaskPackRoi3250? {
        val ptsGlobal3250 = filGeometryPtsGlobal3250
            ?.takeIf { it.size >= 8 }
            ?: return null

        if (w3250 <= 0 || h3250 <= 0) return null

        val ptsLocal3250 = ptsGlobal3250.mapNotNull { p3250 ->
            val x3250 = p3250.x - roiRectGlobal3250.left
            val y3250 = p3250.y - roiRectGlobal3250.top

            if (
                x3250 < -8f || y3250 < -8f ||
                x3250 > w3250 + 8f || y3250 > h3250 + 8f
            ) {
                null
            } else {
                Point(
                    x3250.roundToInt().coerceIn(0, w3250 - 1).toDouble(),
                    y3250.roundToInt().coerceIn(0, h3250 - 1).toDouble()
                )
            }
        }

        if (ptsLocal3250.size < 8) return null

        val contour3250 = MatOfPoint()
        contour3250.fromList(ptsLocal3250)

        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        for (p3250 in ptsLocal3250) {
            val x3250 = p3250.x.toFloat()
            val y3250 = p3250.y.toFloat()

            if (x3250 < minX3250) minX3250 = x3250
            if (y3250 < minY3250) minY3250 = y3250
            if (x3250 > maxX3250) maxX3250 = x3250
            if (y3250 > maxY3250) maxY3250 = y3250
        }

        val base3250 = min(
            (maxX3250 - minX3250).coerceAtLeast(1f),
            (maxY3250 - minY3250).coerceAtLeast(1f)
        )

        val rimThicknessPx3250 = max(4, (base3250 * 0.040f).roundToInt())
        val innerBandPx3250 = max(2, (base3250 * 0.018f).roundToInt())
        val lensInsetPx3250 = max(rimThicknessPx3250 + 2, (base3250 * 0.075f).roundToInt())

        val contours3250 = listOf(contour3250)

        val lensFill3250 = Mat.zeros(h3250, w3250, CvType.CV_8U)
        val rimBody3250 = Mat.zeros(h3250, w3250, CvType.CV_8U)

        Imgproc.fillPoly(lensFill3250, contours3250, Scalar(255.0))

        Imgproc.drawContours(
            rimBody3250,
            contours3250,
            -1,
            Scalar(255.0),
            rimThicknessPx3250 * 2 + 1
        )

        val work3250 = Mat()
        Core.bitwise_or(lensFill3250, rimBody3250, work3250)

        val lensK3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((lensInsetPx3250 * 2 + 1).toDouble(), (lensInsetPx3250 * 2 + 1).toDouble())
        )

        val innerK3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((innerBandPx3250 * 2 + 1).toDouble(), (innerBandPx3250 * 2 + 1).toDouble())
        )

        val lensInterior3250 = Mat()
        Imgproc.erode(lensFill3250, lensInterior3250, lensK3250)

        val dilatedInner3250 = Mat()
        Imgproc.dilate(lensFill3250, dilatedInner3250, innerK3250)

        val erodedInner3250 = Mat()
        Imgproc.erode(lensFill3250, erodedInner3250, innerK3250)

        val innerBoundary3250 = Mat()
        Core.subtract(dilatedInner3250, erodedInner3250, innerBoundary3250)
        Core.bitwise_and(innerBoundary3250, work3250, innerBoundary3250)

        Core.bitwise_or(rimBody3250, innerBoundary3250, rimBody3250)

        val flatten3250 = buildFlattenWeightFromLensInterior3250(lensInterior3250)

        val workOut3250 = ByteArray(w3250 * h3250)
        val rimOut3250 = ByteArray(w3250 * h3250)
        val innerOut3250 = ByteArray(w3250 * h3250)
        val lensOut3250 = ByteArray(w3250 * h3250)
        val flattenOut3250 = ByteArray(w3250 * h3250)

        work3250.get(0, 0, workOut3250)
        rimBody3250.get(0, 0, rimOut3250)
        innerBoundary3250.get(0, 0, innerOut3250)
        lensInterior3250.get(0, 0, lensOut3250)
        flatten3250.get(0, 0, flattenOut3250)

        flatten3250.release()
        innerBoundary3250.release()
        erodedInner3250.release()
        dilatedInner3250.release()
        lensInterior3250.release()
        innerK3250.release()
        lensK3250.release()
        work3250.release()
        rimBody3250.release()
        lensFill3250.release()
        contour3250.release()

        return FrontMaskPackRoi3250(
            workMaskRoiU83250 = workOut3250,
            rimBodyMaskRoiU83250 = rimOut3250,
            innerBoundaryMaskRoiU83250 = innerOut3250,
            lensInteriorMaskRoiU83250 = lensOut3250,
            flattenMaskRoiU83250 = flattenOut3250
        )
    }
    private fun buildFlattenWeightFromLensInterior3250(
        lensInteriorRoi: Mat
    ): Mat {
        val dist = Mat()
        Imgproc.distanceTransform(lensInteriorRoi, dist, Imgproc.DIST_L2, 3)

        val mm = Core.minMaxLoc(dist)
        val maxDist = mm.maxVal.toFloat().coerceAtLeast(1f)

        val startFrac = 0.10f
        val fullFrac = 0.50f

        val startDist = maxDist * startFrac
        val fullDist = maxDist * fullFrac

        val w = lensInteriorRoi.cols()
        val h = lensInteriorRoi.rows()

        val dist32 = FloatArray(w * h)
        dist.get(0, 0, dist32)

        val lensU8 = ByteArray(w * h)
        lensInteriorRoi.get(0, 0, lensU8)

        val outU8 = ByteArray(w * h)

        for (i in dist32.indices) {
            val inside = (lensU8[i].toInt() and 0xFF) != 0

            if (!inside) {
                outU8[i] = 0
                continue
            }

            val d = dist32[i]
            val t = when {
                d <= startDist -> 0f
                d >= fullDist -> 1f
                else -> (d - startDist) / (fullDist - startDist)
            }

            val smooth = t * t * (3f - 2f * t)
            outU8[i] = (smooth * 255f).roundToInt().coerceIn(0, 255).toByte()
        }

        val out = Mat(h, w, CvType.CV_8U)
        out.put(0, 0, outU8)

        dist.release()
        return out
    }
    private fun applyDetectorToneMap3250(
        grayU83250: ByteArray,
        contrast3250: Float,
        exposureShift3250: Float
    ): ByteArray {
        val out3250 = ByteArray(grayU83250.size)

        for (i3250 in grayU83250.indices) {
            val g3250 = grayU83250[i3250].toInt() and 0xFF
            val v3250 = ((g3250.toFloat() - 128f) * contrast3250 + 128f + exposureShift3250)
                .roundToInt()
                .coerceIn(0, 255)

            out3250[i3250] = v3250.toByte()
        }

        return out3250
    }
    private fun blendArgb3250(
        base: Int,
        over: Int
    ): Int {
        val a = Color.alpha(over) / 255f

        val r = (Color.red(base) * (1f - a) + Color.red(over) * a).roundToInt()
        val g = (Color.green(base) * (1f - a) + Color.green(over) * a).roundToInt()
        val b = (Color.blue(base) * (1f - a) + Color.blue(over) * a).roundToInt()

        return Color.rgb(r, g, b)
    }
}
