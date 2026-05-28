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
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object EdgeMapBuilder3250 {

    private const val TAG = "EdgeMapBuilder3250"

    fun officialEdgeMode3250(): String = "FULL_BUILDER_DETECTOR_INPUT"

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
        val scoreGuideMaskU83250 = buildScoreGuideMask3250(
            rimBodyMaskU83250 = rimBodyMaskRoiU83250,
            innerBoundaryMaskU83250 = innerBoundaryMaskRoiU83250
        )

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

        val blurSoft = Mat()
        val blurStrong = Mat()

        val blurKSoft = ensureOdd3250(max(1, params3250.blurK3250))
        val blurKStrong = ensureOdd3250(max(blurKSoft + 6, 11))

        if (blurKSoft > 1) {
            Imgproc.GaussianBlur(
                gray,
                blurSoft,
                Size(blurKSoft.toDouble(), blurKSoft.toDouble()),
                0.0
            )
        } else {
            gray.copyTo(blurSoft)
        }

        Imgproc.GaussianBlur(
            gray,
            blurStrong,
            Size(blurKStrong.toDouble(), blurKStrong.toDouble()),
            0.0
        )

        val graySrcU83250 = grayRawU83250
        val blurSoftU83250 = matU8ToByteArray3250(blurSoft)
        val blurStrongU83250 = matU8ToByteArray3250(blurStrong)

        val guidedGrayU83250 = buildGuidedGray3250(
            graySrcU83250 = graySrcU83250,
            blurSoftU83250 = blurSoftU83250,
            blurStrongU83250 = blurStrongU83250,
            workMaskU83250 = workMaskRoiU83250,
            rimBodyMaskU83250 = rimBodyMaskRoiU83250,
            innerBoundaryMaskU83250 = innerBoundaryMaskRoiU83250,
            lensInteriorMaskU83250 = lensInteriorMaskRoiU83250,
            flattenMaskU83250 = flattenMaskRoiU83250
        )

        val blur = Mat(gray.rows(), gray.cols(), CvType.CV_8UC1)
        blur.put(0, 0, guidedGrayU83250)

        val gx16 = Mat()
        val gy16 = Mat()
        Imgproc.Scharr(blur, gx16, CvType.CV_16S, 1, 0, params3250.scharrWeight3250, 0.0)
        Imgproc.Scharr(blur, gy16, CvType.CV_16S, 0, 1, params3250.scharrWeight3250, 0.0)

        val absGx = Mat()
        val absGy = Mat()
        Core.convertScaleAbs(gx16, absGx)
        Core.convertScaleAbs(gy16, absGy)

        val score = Mat()
        Core.max(absGx, absGy, score)

        val absGx32 = Mat()
        val absGy32 = Mat()
        absGx.convertTo(absGx32, CvType.CV_32F)
        absGy.convertTo(absGy32, CvType.CV_32F)

        val hScore32 = Mat()
        val vScore32 = Mat()
        Core.addWeighted(
            absGy32,
            1.0,
            absGx32,
            -params3250.hvSuppressCross3250,
            0.0,
            hScore32
        )
        Core.addWeighted(
            absGx32,
            1.0,
            absGy32,
            -params3250.hvSuppressCross3250,
            0.0,
            vScore32
        )

        Imgproc.threshold(hScore32, hScore32, 0.0, 0.0, Imgproc.THRESH_TOZERO)
        Imgproc.threshold(vScore32, vScore32, 0.0, 0.0, Imgproc.THRESH_TOZERO)

        val hScore = Mat()
        val vScore = Mat()
        Core.convertScaleAbs(hScore32, hScore)
        Core.convertScaleAbs(vScore32, vScore)

        val vetoRoiU83250 = buildVetoRoi3250(
            vetoMaskRoiU83250 = hardAnatomyMaskRoiU83250,
            log3250 = true
        )
        val scorePreHardU8 = matU8ToByteArray3250(score)
        val hScorePreHardU8 = matU8ToByteArray3250(hScore)
        val vScorePreHardU8 = matU8ToByteArray3250(vScore)
        val scoreThrPreHard3250 = computeScoreThreshold3250(
            scoreU83250 = scorePreHardU8,
            percentile3250 = params3250.scorePercentile3250,
            minFrac3250 = params3250.scoreMinFrac3250,
            guideMaskU83250 = scoreGuideMaskU83250
        )

        val scoreBinPreHard3250 = Mat(score.rows(), score.cols(), CvType.CV_8UC1)
        Imgproc.threshold(score, scoreBinPreHard3250, scoreThrPreHard3250.toDouble(), 255.0, Imgproc.THRESH_BINARY)

        val cannyHighBasePreHard3250 = computePercentileU83250(
            valuesU83250 = scorePreHardU8,
            percentile3250 = params3250.cannyHighPercentile3250,
            ignoreZeros3250 = params3250.cannyIgnoreZeros3250
        ).coerceAtLeast(10.0)
        val cannyHighPreHard3250 = (cannyHighBasePreHard3250 * params3250.cannyHighFrac3250).coerceAtLeast(10.0)
        val cannyLowPreHard3250 = (cannyHighPreHard3250 * params3250.cannyLowFrac3250).coerceAtLeast(5.0)

        val cannyPreHard3250 = Mat()
        Imgproc.Canny(blur, cannyPreHard3250, cannyLowPreHard3250, cannyHighPreHard3250, 3, false)

        val edgeRawPreHard3250 = Mat()
        Core.addWeighted(
            scoreBinPreHard3250,
            params3250.scoreMixWeight3250,
            cannyPreHard3250,
            params3250.cannyMixWeight3250,
            0.0,
            edgeRawPreHard3250
        )

        val edgePostPreHard3250 = postProcessEdgeU83250(
            srcU83250 = edgeRawPreHard3250,
            closeRadius3250 = params3250.closeRadius3250,
            bridgeGapPx3250 = params3250.bridgeGapPx3250,
            bridgeMinRunPx3250 = params3250.bridgeMinRunPx3250,
            dilateIters3250 = params3250.dilateIters3250
        )

        val dirU8 = buildDirMap3250(gx16, gy16)
        val cannyPreHardU8 = matU8ToByteArray3250(cannyPreHard3250)
        val edgeRawPreHardU8 = matU8ToByteArray3250(edgeRawPreHard3250)
        val edgeRawColdU8 = edgeRawPreHardU8.copyOf()
        val edgePostPreHardU8 = matU8ToByteArray3250(edgePostPreHard3250)
        val scoreU8 = applyVeto3250(scorePreHardU8, vetoRoiU83250, zeroValue3250 = 0)
        val hScoreU8 = applyVeto3250(hScorePreHardU8, vetoRoiU83250, zeroValue3250 = 0)
        val vScoreU8 = applyVeto3250(vScorePreHardU8, vetoRoiU83250, zeroValue3250 = 0)

        score.put(0, 0, scoreU8)
        hScore.put(0, 0, hScoreU8)
        vScore.put(0, 0, vScoreU8)

        val scoreThr = computeScoreThreshold3250(
            scoreU83250 = scoreU8,
            percentile3250 = params3250.scorePercentile3250,
            minFrac3250 = params3250.scoreMinFrac3250,
            guideMaskU83250 = scoreGuideMaskU83250
        )

        val scoreBin = Mat(score.rows(), score.cols(), CvType.CV_8UC1)
        Imgproc.threshold(score, scoreBin, scoreThr.toDouble(), 255.0, Imgproc.THRESH_BINARY)

        val cannyHighBase = computePercentileU83250(
            valuesU83250 = scoreU8,
            percentile3250 = params3250.cannyHighPercentile3250,
            ignoreZeros3250 = params3250.cannyIgnoreZeros3250
        ).coerceAtLeast(10.0)

        val cannyHigh = (cannyHighBase * params3250.cannyHighFrac3250).coerceAtLeast(10.0)
        val cannyLow = (cannyHigh * params3250.cannyLowFrac3250).coerceAtLeast(5.0)

        val canny = Mat()
        Imgproc.Canny(blur, canny, cannyLow, cannyHigh, 3, false)

        val edgeRaw = Mat()
        Core.addWeighted(
            scoreBin,
            params3250.scoreMixWeight3250,
            canny,
            params3250.cannyMixWeight3250,
            0.0,
            edgeRaw
        )

        val edgePost = postProcessEdgeU83250(
            srcU83250 = edgeRaw,
            closeRadius3250 = params3250.closeRadius3250,
            bridgeGapPx3250 = params3250.bridgeGapPx3250,
            bridgeMinRunPx3250 = params3250.bridgeMinRunPx3250,
            dilateIters3250 = params3250.dilateIters3250
        )

        val conditionedSoftVetoU83250 =
            buildConditionedSoftVetoMask3250(
                softVetoMaskRoiU83250 = softAnatomyMaskRoiU83250,
                hardVetoMaskRoiU83250 = vetoRoiU83250,
                edgePostPreHardU83250 = edgePostPreHardU8,
                scorePreHardU83250 = scorePreHardU8,
                hScorePreHardU83250 = hScorePreHardU8,
                vScorePreHardU83250 = vScorePreHardU8,
                scoreThr3250 = scoreThr,
                w3250 = roi.width(),
                h3250 = roi.height(),
                debugTag3250 = debugTag3250
            )
        val combinedVetoU83250 = mergeVetoMasks3250(vetoRoiU83250, conditionedSoftVetoU83250)
        val cannyU8 = applyVeto3250(cannyPreHardU8, combinedVetoU83250, zeroValue3250 = 0)
        val edgeRawU8 = applyVeto3250(edgeRawPreHardU8, combinedVetoU83250, zeroValue3250 = 0)
        val detectorInputU8 = applyVeto3250(edgePostPreHardU8, combinedVetoU83250, zeroValue3250 = 0)
        val dirU8Clean = applyVeto3250(dirU8, combinedVetoU83250, zeroValue3250 = 255)
        val pack = RoiEdgePack3250(
            roiRectGlobal3250 = roi,
            w3250 = roi.width(),
            h3250 = roi.height(),
            grayU83250 = graySrcU83250,
            scoreU83250 = scoreU8,
            hScoreU83250 = hScoreU8,
            vScoreU83250 = vScoreU8,
            cannyU83250 = cannyU8,
            edgeRawColdU83250 = edgeRawColdU8,
            edgeRawU83250 = edgeRawU8,
            edgePostU83250 = edgePostPreHardU8,
            detectorInputU83250 = detectorInputU8,
            dirU83250 = dirU8Clean,
            thrScore3250 = scoreThr,
            pctlScore3250 = params3250.scorePercentile3250,
            nonZeroRaw3250 = countNonZero3250(edgeRawU8),
            nonZeroPost3250 = countNonZero3250(detectorInputU8),
            rimMaskU83250 = rimBodyMaskRoiU83250,
            innerMaskU83250 = innerBoundaryMaskRoiU83250,
            flattenMaskU83250 = flattenMaskRoiU83250,
            lensInteriorMaskU83250 = lensInteriorMaskRoiU83250,
            vetoMaskU83250 = vetoRoiU83250
        )

        Log.d(
            TAG,
            String.format(
                Locale.US,
                "EDGE3250[%s] roi=(%d,%d %dx%d) thr=%d pctl=%.1f rawNZ=%d postNZ=%d cannyLow=%.1f cannyHigh=%.1f",
                debugTag3250,
                roi.left,
                roi.top,
                roi.width(),
                roi.height(),
                pack.thrScore3250,
                pack.pctlScore3250,
                pack.nonZeroRaw3250,
                pack.nonZeroPost3250,
                cannyLow,
                cannyHigh
            )
        )
        Log.d(
            TAG,
            "PREDET_ORDER3250[$debugTag3250] candidateBeforeAnatomy=true edgeCandidateNZ=${countNonZero3250(edgePostPreHardU8)} detectorInputNZ=${countNonZero3250(detectorInputU8)}"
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
            gray,
            blur,
            gx16,
            gy16,
            absGx,
            absGy,
            score,
            scoreBin,
            canny,
            edgeRaw,
            edgePost,
            absGx32,
            absGy32,
            hScore32,
            vScore32,
            hScore,
            vScore,
            blurSoft,
            blurStrong,
            scoreBinPreHard3250,
            cannyPreHard3250,
            edgeRawPreHard3250,
            edgePostPreHard3250
        ).forEach { it.release() }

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
