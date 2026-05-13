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
    private const val ARC_EDGE_MODE_3250 = "RIM_ONLY_ABLATION"
    private const val ARC_EDGE_MODE_RIM_ONLY_ABLATION_3250 = "RIM_ONLY_ABLATION"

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
        val vetoMaskU83250: ByteArray?,
        val rimOnlyEdgeU83250: ByteArray? = null,
        val rimOnlyNormalEdgeU83250: ByteArray? = null,
        val rimOnlyLowContrastEdgeU83250: ByteArray? = null,
        val rimOnlyUltraLowEdgeU83250: ByteArray? = null
    )

    data class Params3250(
        val blurK3250: Int = 3,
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
        workMaskFullU83250: ByteArray? = null,
        rimBodyMaskFullU83250: ByteArray? = null,
        lensInteriorMaskFullU83250: ByteArray? = null,
        innerBoundaryMaskFullU83250: ByteArray? = null,
        flattenMaskFullU83250: ByteArray? = null,
        softVetoMaskFullU83250: ByteArray? = null,
        vetoMaskFullU83250: ByteArray? = null
    ): RoiEdgePack3250 {
        val roi = clampRect3250(roiRectGlobal3250, stillBmp.width, stillBmp.height)
        require(roi.width() > 4 && roi.height() > 4) {
            "EDGE3250: ROI invalido ${roi.width()}x${roi.height()}"
        }
        val rimOnlyAblationMode3250 = ARC_EDGE_MODE_3250 == ARC_EDGE_MODE_RIM_ONLY_ABLATION_3250

        if (rimOnlyAblationMode3250) {
            val roiBmp3250 = Bitmap.createBitmap(
                stillBmp,
                roi.left,
                roi.top,
                roi.width(),
                roi.height()
            )
            val rgba3250 = Mat()
            val bgr3250 = Mat()
            val gray3250 = Mat()
            try {
                Utils.bitmapToMat(roiBmp3250, rgba3250)
                when (rgba3250.channels()) {
                    4 -> Imgproc.cvtColor(rgba3250, bgr3250, Imgproc.COLOR_RGBA2BGR)
                    3 -> rgba3250.copyTo(bgr3250)
                    1 -> Imgproc.cvtColor(rgba3250, bgr3250, Imgproc.COLOR_GRAY2BGR)
                    else -> error("EDGE3250: channels inesperados=${rgba3250.channels()}")
                }
                Imgproc.cvtColor(bgr3250, gray3250, Imgproc.COLOR_BGR2GRAY)
                val grayRawU83250 = matU8ToByteArray3250(gray3250)
                val rimOnlyEdge3250 = buildRimOnlyEdgeAdaptive3250(
                    ctx = ctx,
                    debugTag3250 = debugTag3250,
                    grayRawU83250 = grayRawU83250,
                    captureProfile3250 = params3250.captureProfile3250,
                    pxPerMmGuess3250 = params3250.pxPerMmGuess3250,
                    lapVarInput3250 = params3250.lapVar3250,
                    contrastInput3250 = params3250.contrastRange3250,
                    debugSaveToGallery3250 = params3250.debugSaveToGallery3250,
                    w3250 = roi.width(),
                    h3250 = roi.height()
                )
                if (ctx != null && params3250.debugSaveToGallery3250) {
                    saveRimOnlyResult3250(
                        ctx = ctx,
                        debugTag3250 = debugTag3250,
                        result3250 = rimOnlyEdge3250,
                        w3250 = roi.width(),
                        h3250 = roi.height()
                    )
                } else {
                    logRimOnlyIsolation3250(debugTag3250, rimOnlyEdge3250)
                }
                val n3250 = roi.width() * roi.height()
                val neutral3250 = ByteArray(n3250)
                return RoiEdgePack3250(
                    roiRectGlobal3250 = roi,
                    w3250 = roi.width(),
                    h3250 = roi.height(),
                    grayU83250 = grayRawU83250,
                    scoreU83250 = neutral3250,
                    hScoreU83250 = neutral3250,
                    vScoreU83250 = neutral3250,
                    cannyU83250 = neutral3250,
                    edgeRawColdU83250 = rimOnlyEdge3250.rimOnlyEdgeU83250,
                    edgeRawU83250 = rimOnlyEdge3250.rimOnlyEdgeU83250,
                    edgePostU83250 = rimOnlyEdge3250.rimOnlyEdgeU83250,
                    detectorInputU83250 = rimOnlyEdge3250.rimOnlyEdgeU83250,
                    dirU83250 = ByteArray(n3250) { 255.toByte() },
                    thrScore3250 = rimOnlyEdge3250.highThr3250,
                    pctlScore3250 = 99.0,
                    nonZeroRaw3250 = rimOnlyEdge3250.rawNZ3250,
                    nonZeroPost3250 = rimOnlyEdge3250.structNZ3250,
                    rimMaskU83250 = null,
                    innerMaskU83250 = null,
                    flattenMaskU83250 = null,
                    lensInteriorMaskU83250 = null,
                    vetoMaskU83250 = null,
                    rimOnlyEdgeU83250 = rimOnlyEdge3250.rimOnlyEdgeU83250,
                    rimOnlyNormalEdgeU83250 = rimOnlyEdge3250.normalEdgeU83250,
                    rimOnlyLowContrastEdgeU83250 = rimOnlyEdge3250.lowContrastEdgeU83250,
                    rimOnlyUltraLowEdgeU83250 = rimOnlyEdge3250.ultraLowEdgeU83250
                )
            } finally {
                rgba3250.release()
                bgr3250.release()
                gray3250.release()
            }
        }

        val filGeometryEffective3250 =
    if (params3250.diagnosticNoFilGuidance3250) null else filGeometryPtsGlobal3250

        val frontMasksRoi3250 = buildFilMasksRoiLocal3250(
            w3250 = roi.width(),
            h3250 = roi.height(),
           filGeometryPtsGlobal3250 = filGeometryEffective3250,
            roiRectGlobal3250 = roi
        )

        val workMaskRoiU83250 =
            frontMasksRoi3250?.workMaskRoiU83250
                ?: cropFullMaskToRoi3250(
                    full = workMaskFullU83250,
                    fullW = stillBmp.width,
                    fullH = stillBmp.height,
                    roi = roi
                )

        val rimBodyMaskRoiU83250 =
            frontMasksRoi3250?.rimBodyMaskRoiU83250
                ?: cropFullMaskToRoi3250(
                    full = rimBodyMaskFullU83250,
                    fullW = stillBmp.width,
                    fullH = stillBmp.height,
                    roi = roi
                )

        val innerBoundaryMaskRoiU83250 =
            frontMasksRoi3250?.innerBoundaryMaskRoiU83250
                ?: cropFullMaskToRoi3250(
                    full = innerBoundaryMaskFullU83250,
                    fullW = stillBmp.width,
                    fullH = stillBmp.height,
                    roi = roi
                )

        val lensInteriorMaskRoiU83250 =
            frontMasksRoi3250?.lensInteriorMaskRoiU83250
                ?: cropFullMaskToRoi3250(
                    full = lensInteriorMaskFullU83250,
                    fullW = stillBmp.width,
                    fullH = stillBmp.height,
                    roi = roi
                )

        val flattenMaskRoiU83250 =
            frontMasksRoi3250?.flattenMaskRoiU83250
                ?: cropFullMaskToRoi3250(
                    full = flattenMaskFullU83250,
                    fullW = stillBmp.width,
                    fullH = stillBmp.height,
                    roi = roi
                )
        val vetoMaskRoiU83250 = cropFullMaskToRoi3250(
            full = vetoMaskFullU83250,
            fullW = stillBmp.width,
            fullH = stillBmp.height,
            roi = roi
        )
        val softVetoMaskRoiU83250 = cropFullMaskToRoi3250(
            full = softVetoMaskFullU83250,
            fullW = stillBmp.width,
            fullH = stillBmp.height,
            roi = roi
        )
        Log.d(
            TAG,
            "EDGE_MASKS[$debugTag3250] flatten=${countNonZero3250(flattenMaskRoiU83250 ?: ByteArray(0))} " +
                    "eyeBrow=${countNonZero3250(softVetoMaskRoiU83250 ?: ByteArray(0))} " +
                    "nose=${countNonZero3250(vetoMaskRoiU83250 ?: ByteArray(0))} " +
                    "appliedBeforePolyline=false mode=score_modulation"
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
            lensInteriorMaskU83250 = lensInteriorMaskRoiU83250,
            rimBodyMaskU83250 = rimBodyMaskRoiU83250,
            innerBoundaryMaskU83250 = innerBoundaryMaskRoiU83250,
            vetoMaskRoiU83250 = vetoMaskRoiU83250,
            log3250 = true
        )
        val scoreGuideMaskU83250 = buildScoreGuideMask3250(
            rimBodyMaskU83250 = rimBodyMaskRoiU83250,
            innerBoundaryMaskU83250 = innerBoundaryMaskRoiU83250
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
                softVetoMaskRoiU83250 = softVetoMaskRoiU83250,
                hardVetoMaskRoiU83250 = vetoRoiU83250,
                edgePostPreHardU83250 = edgePostPreHardU8,
                scorePreHardU83250 = scorePreHardU8,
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
            saveBitmapPng3250(
                ctx = ctx,
                bmp = bmp,
                baseName3250 = "EDGE3250_${debugTag3250}_${(i + 1).toString().padStart(2, '0')}_${labels[i]}"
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

    private data class RimOnlyEdge3250(
        val rimOnlyEdgeU83250: ByteArray,
        val rawNZ3250: Int,
        val structNZ3250: Int,
        val keptLong3250: Int,
        val rejectedSmall3250: Int,
        val topCandidatePts3250: Int,
        val bottomCandidatePts3250: Int,
        val lateralCandidatePts3250: Int,
        val highThr3250: Int,
        val lowThr3250: Int,
        val lowFrac3250: Double,
        val contrastRatio3250: Double,
        val normalEdgeU83250: ByteArray? = null,
        val lowContrastEdgeU83250: ByteArray? = null,
        val ultraLowEdgeU83250: ByteArray? = null
    )

    private data class RimComponentFilter3250(
        val maskU83250: ByteArray,
        val keptLong3250: Int,
        val rejectedSmall3250: Int
    )

    private data class EdgeRelaxPolicy3250(
        val relaxed3250: Boolean,
        val relaxLevel3250: Int,
        val cannyLowFactor3250: Double,
        val cannyHighFactor3250: Double,
        val bridgeGapScale3250: Float,
        val minLenScale3250: Float,
        val closeExtra3250: Int,
        val allowWeakContinuousEdges3250: Boolean,
        val lapVar3250: Double,
        val contrastRange3250: Double,
        val reason3250: String
    )

    private data class RimOnlyProfile3250(
        val name3250: String,
        val blurK3250: Int,
        val highPercentile3250: Double,
        val highMin3250: Int,
        val lowFracBias3250: Double,
        val bridgeFactor3250: Float,
        val minPerimFactor3250: Double,
        val minSpanFactor3250: Double,
        val clahe3250: Boolean,
        val unsharp3250: Boolean,
        val cannyLowFactor3250: Double = 0.50,
        val cannyHighFactor3250: Double = 1.00,
        val closeExtra3250: Int = 0,
        val allowWeakContinuousEdges3250: Boolean = false
    )

    private fun buildRimOnlyEdgeAdaptive3250(
        ctx: Context?,
        debugTag3250: String,
        grayRawU83250: ByteArray,
        captureProfile3250: String,
        pxPerMmGuess3250: Float,
        lapVarInput3250: Double,
        contrastInput3250: Double,
        debugSaveToGallery3250: Boolean,
        w3250: Int,
        h3250: Int
    ): RimOnlyEdge3250 {
        val policy3250 = buildEdgeRelaxPolicy3250(
            side3250 = debugTag3250,
            grayRawU83250 = grayRawU83250,
            roiW3250 = w3250,
            roiH3250 = h3250,
            pxPerMmGuess3250 = pxPerMmGuess3250,
            captureProfile3250 = captureProfile3250,
            lapVarInput3250 = lapVarInput3250,
            contrastInput3250 = contrastInput3250
        )
        val profiles3250 = listOf(
            RimOnlyProfile3250("NORMAL", 3, 99.0, 18, 0.00, 0.018f, 0.24, 0.13, false, false),
            RimOnlyProfile3250("LOW_CONTRAST", 3, 98.4, 14, -0.08, 0.026f, 0.20, 0.10, true, false),
            RimOnlyProfile3250("ULTRA_LOW", 5, 97.8, 10, -0.14, 0.036f, 0.16, 0.075, true, true)
        ).map { relaxProfile3250(it, policy3250) }
        val results3250 = profiles3250.map { profile3250 ->
            profile3250 to buildRimOnlyEdgeAblation3250(grayRawU83250, w3250, h3250, profile3250)
        }
        val preferred3250 = when (captureProfile3250.uppercase(Locale.US)) {
            "LOW_CONTRAST", "LOW_LIGHT", "NOISY_HIGH_ISO" -> "LOW_CONTRAST"
            "BAD_CAPTURE", "MOTION_BLUR" -> "ULTRA_LOW"
            else -> "NORMAL"
        }
        fun utility3250(pair3250: Pair<RimOnlyProfile3250, RimOnlyEdge3250>): Double {
            val r3250 = pair3250.second
            val sectorVotes3250 = listOf(
                r3250.topCandidatePts3250 > 0,
                r3250.bottomCandidatePts3250 > 0,
                r3250.lateralCandidatePts3250 > 0
            ).count { it }
            val nzPenalty3250 = (r3250.structNZ3250.toDouble() / (w3250 * h3250).coerceAtLeast(1).toDouble()).coerceAtMost(0.20) * 2.5
            val preferredBonus3250 = if (pair3250.first.name3250 == preferred3250) 0.35 else 0.0
            return r3250.keptLong3250 * 1.4 +
                sectorVotes3250 * 1.2 +
                (r3250.contrastRatio3250.coerceAtMost(4.0) * 0.35) -
                r3250.rejectedSmall3250 * 0.08 -
                nzPenalty3250 +
                preferredBonus3250
        }
        val winner3250 = results3250.maxByOrNull { utility3250(it) } ?: results3250.first()
        val eye3250 = debugTag3250.uppercase(Locale.US).takeIf { it == "OD" || it == "OI" } ?: debugTag3250
        results3250.forEach { (profile3250, result3250) ->
            Log.d(
                TAG,
                "RIM_ONLY_PROFILE3250[$eye3250] profile=${profile3250.name3250} nz=${result3250.structNZ3250} " +
                    "kept=${result3250.keptLong3250} rejected=${result3250.rejectedSmall3250} top=${result3250.topCandidatePts3250} " +
                    "bottom=${result3250.bottomCandidatePts3250} lateral=${result3250.lateralCandidatePts3250} highThr=${result3250.highThr3250} " +
                    "lowThr=${result3250.lowThr3250} lowFrac=${fmt3_3250(result3250.lowFrac3250)} contrast=${fmt3_3250(result3250.contrastRatio3250)} " +
                    "utility=${fmt3_3250(utility3250(profile3250 to result3250))} relaxed=${policy3250.relaxed3250} relaxLevel=${policy3250.relaxLevel3250}"
            )
            if (ctx != null && debugSaveToGallery3250) {
                saveBitmapPng3250(
                    ctx = ctx,
                    bmp = rimOnlyToDebugBitmap3250(result3250.rimOnlyEdgeU83250, w3250, h3250),
                    baseName3250 = when (profile3250.name3250) {
                        "LOW_CONTRAST" -> "RIM_ONLY_EDGE_LOW_CONTRAST3250_$eye3250"
                        "ULTRA_LOW" -> "RIM_ONLY_EDGE_ULTRA_LOW3250_$eye3250"
                        else -> "RIM_ONLY_EDGE_NORMAL3250_$eye3250"
                    }
                )
            }
        }
        Log.d(
            TAG,
            "RIM_ONLY_SELECT3250[$eye3250] captureProfile=$captureProfile3250 preferred=$preferred3250 selected=${winner3250.first.name3250} " +
                "nz=${winner3250.second.structNZ3250} kept=${winner3250.second.keptLong3250} highThr=${winner3250.second.highThr3250} " +
                "lowThr=${winner3250.second.lowThr3250} lowFrac=${fmt3_3250(winner3250.second.lowFrac3250)} " +
                "relaxed=${policy3250.relaxed3250} relaxLevel=${policy3250.relaxLevel3250}"
        )
        fun profileEdge3250(name3250: String): ByteArray? {
            return results3250.firstOrNull { it.first.name3250 == name3250 }?.second?.rimOnlyEdgeU83250
        }
        return winner3250.second.copy(
            normalEdgeU83250 = profileEdge3250("NORMAL"),
            lowContrastEdgeU83250 = profileEdge3250("LOW_CONTRAST"),
            ultraLowEdgeU83250 = profileEdge3250("ULTRA_LOW")
        )
    }

    private fun buildEdgeRelaxPolicy3250(
        side3250: String,
        grayRawU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        pxPerMmGuess3250: Float,
        captureProfile3250: String,
        lapVarInput3250: Double,
        contrastInput3250: Double
    ): EdgeRelaxPolicy3250 {
        val lapVar3250 = lapVarInput3250.takeIf { it.isFinite() && it > 0.0 } ?: estimateLapVar3250(grayRawU83250, roiW3250, roiH3250)
        val contrast3250 = contrastInput3250.takeIf { it.isFinite() && it > 0.0 } ?: estimateContrastRange3250(grayRawU83250)
        val minDim3250 = min(roiW3250, roiH3250)
        val profile3250 = captureProfile3250.uppercase(Locale.US)
        var level3250 = 0
        val reasons3250 = ArrayList<String>()
        fun bump3250(level: Int, reason: String) {
            if (level > level3250) level3250 = level
            reasons3250 += reason
        }
        when (profile3250) {
            "MOTION_BLUR" -> bump3250(2, "profile_motion_blur")
            "BAD_CAPTURE" -> bump3250(3, "profile_bad_capture")
            "LOW_CONTRAST", "LOW_LIGHT", "NOISY_HIGH_ISO" -> bump3250(1, "profile_${profile3250.lowercase(Locale.US)}")
            "LOW_RES" -> bump3250(2, "profile_low_res")
            "LOW_RES_BLUR" -> bump3250(3, "profile_low_res_blur")
        }
        if (minDim3250 < 220) bump3250(3, "small_roi")
        else if (minDim3250 < 280) bump3250(2, "medium_small_roi")
        else if (minDim3250 < 340) bump3250(1, "slightly_small_roi")
        if (pxPerMmGuess3250.isFinite() && pxPerMmGuess3250 > 0f) {
            if (pxPerMmGuess3250 < 5.0f) bump3250(3, "low_pxmm")
            else if (pxPerMmGuess3250 < 6.5f) bump3250(2, "medium_low_pxmm")
            else if (pxPerMmGuess3250 < 8.0f) bump3250(1, "slightly_low_pxmm")
        }
        if (lapVar3250 < 45.0) bump3250(3, "very_low_lapvar")
        else if (lapVar3250 < 85.0) bump3250(2, "low_lapvar")
        else if (lapVar3250 < 140.0) bump3250(1, "soft_lapvar")
        if (contrast3250 < 28.0) bump3250(2, "low_contrast")
        else if (contrast3250 < 42.0) bump3250(1, "soft_contrast")
        val policy3250 = when (level3250.coerceIn(0, 3)) {
            0 -> EdgeRelaxPolicy3250(false, 0, 0.50, 1.00, 1.00f, 1.00f, 0, false, lapVar3250, contrast3250, "good")
            1 -> EdgeRelaxPolicy3250(true, 1, 0.44, 0.94, 1.30f, 0.82f, 0, true, lapVar3250, contrast3250, reasons3250.joinToString("+"))
            2 -> EdgeRelaxPolicy3250(true, 2, 0.38, 0.88, 1.55f, 0.72f, 1, true, lapVar3250, contrast3250, reasons3250.joinToString("+"))
            else -> EdgeRelaxPolicy3250(true, 3, 0.34, 0.82, 1.85f, 0.62f, 1, true, lapVar3250, contrast3250, reasons3250.joinToString("+"))
        }
        Log.d(
            TAG,
            "EDGE_RELAX_POLICY3250 side=$side3250 profile=$captureProfile3250 roiW=$roiW3250 roiH=$roiH3250 " +
                "pxPerMmGuess=${fmt3_3250(pxPerMmGuess3250)} lapVar=${fmt3_3250(policy3250.lapVar3250)} contrast=${fmt3_3250(policy3250.contrastRange3250)} " +
                "relaxed=${policy3250.relaxed3250} relaxLevel=${policy3250.relaxLevel3250} cannyLow=${fmt3_3250(policy3250.cannyLowFactor3250)} " +
                "cannyHigh=${fmt3_3250(policy3250.cannyHighFactor3250)} bridgeGap=${fmt3_3250(policy3250.bridgeGapScale3250)} " +
                "minLen=${fmt3_3250(policy3250.minLenScale3250)} reason=${policy3250.reason3250}"
        )
        return policy3250
    }

    private fun relaxProfile3250(profile3250: RimOnlyProfile3250, policy3250: EdgeRelaxPolicy3250): RimOnlyProfile3250 {
        if (!policy3250.relaxed3250) return profile3250
        val level3250 = policy3250.relaxLevel3250
        return profile3250.copy(
            highPercentile3250 = (profile3250.highPercentile3250 - 0.35 * level3250).coerceAtLeast(96.2),
            highMin3250 = (profile3250.highMin3250 - 2 * level3250).coerceAtLeast(6),
            lowFracBias3250 = profile3250.lowFracBias3250 - 0.035 * level3250,
            bridgeFactor3250 = profile3250.bridgeFactor3250 * policy3250.bridgeGapScale3250,
            minPerimFactor3250 = profile3250.minPerimFactor3250 * policy3250.minLenScale3250,
            minSpanFactor3250 = profile3250.minSpanFactor3250 * policy3250.minLenScale3250,
            cannyLowFactor3250 = policy3250.cannyLowFactor3250,
            cannyHighFactor3250 = policy3250.cannyHighFactor3250,
            closeExtra3250 = policy3250.closeExtra3250,
            allowWeakContinuousEdges3250 = policy3250.allowWeakContinuousEdges3250
        )
    }

    private fun estimateLapVar3250(grayRawU83250: ByteArray, w3250: Int, h3250: Int): Double {
        if (w3250 < 3 || h3250 < 3 || grayRawU83250.size < w3250 * h3250) return Double.NaN
        var sum3250 = 0.0
        var sumSq3250 = 0.0
        var count3250 = 0
        val step3250 = max(1, min(w3250, h3250) / 160)
        var y3250 = 1
        while (y3250 < h3250 - 1) {
            var x3250 = 1
            while (x3250 < w3250 - 1) {
                val idx3250 = y3250 * w3250 + x3250
                val c3250 = grayRawU83250[idx3250].toInt() and 0xFF
                val lap3250 =
                    (grayRawU83250[idx3250 - 1].toInt() and 0xFF) +
                        (grayRawU83250[idx3250 + 1].toInt() and 0xFF) +
                        (grayRawU83250[idx3250 - w3250].toInt() and 0xFF) +
                        (grayRawU83250[idx3250 + w3250].toInt() and 0xFF) -
                        4 * c3250
                sum3250 += lap3250
                sumSq3250 += lap3250.toDouble() * lap3250.toDouble()
                count3250++
                x3250 += step3250
            }
            y3250 += step3250
        }
        if (count3250 <= 0) return Double.NaN
        val mean3250 = sum3250 / count3250
        return (sumSq3250 / count3250 - mean3250 * mean3250).coerceAtLeast(0.0)
    }

    private fun estimateContrastRange3250(grayRawU83250: ByteArray): Double {
        if (grayRawU83250.isEmpty()) return Double.NaN
        val values3250 = grayRawU83250.map { it.toInt() and 0xFF }.sorted()
        val p103250 = values3250[(values3250.lastIndex * 0.10).roundToInt().coerceIn(0, values3250.lastIndex)]
        val p903250 = values3250[(values3250.lastIndex * 0.90).roundToInt().coerceIn(0, values3250.lastIndex)]
        return (p903250 - p103250).toDouble()
    }

    private fun buildRimOnlyEdgeAblation3250(
        grayRawU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        profile3250: RimOnlyProfile3250 = RimOnlyProfile3250("NORMAL", 3, 99.0, 18, 0.0, 0.018f, 0.24, 0.13, false, false)
    ): RimOnlyEdge3250 {
        val n3250 = w3250 * h3250
        val empty3250 = ByteArray(n3250.coerceAtLeast(0))
        if (w3250 <= 0 || h3250 <= 0 || grayRawU83250.size < n3250) {
            return RimOnlyEdge3250(empty3250, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0, 0.0)
        }

        val minDim3250 = min(w3250, h3250).coerceAtLeast(1)
        val gray3250 = Mat(h3250, w3250, CvType.CV_8UC1)
        val blur3250 = Mat()
        val gx163250 = Mat()
        val gy163250 = Mat()
        val absGx3250 = Mat()
        val absGy3250 = Mat()
        val score3250 = Mat()
        val absGx323250 = Mat()
        val absGy323250 = Mat()
        val hScore323250 = Mat()
        val vScore323250 = Mat()
        val hScore3250 = Mat()
        val vScore3250 = Mat()
        val scoreBin3250 = Mat()
        val canny3250 = Mat()
        val edgeRaw3250 = Mat()
        var edgePost3250: Mat? = null
        var closed3250: Mat? = null
        var claheMat3250: Mat? = null
        var unsharpMat3250: Mat? = null
        try {
            gray3250.put(0, 0, grayRawU83250)
            val sourceGray3250 = if (profile3250.clahe3250) {
                val claheOut3250 = Mat()
                val clahe3250 = Imgproc.createCLAHE(if (profile3250.name3250 == "ULTRA_LOW") 2.6 else 1.8, Size(8.0, 8.0))
                clahe3250.apply(gray3250, claheOut3250)
                clahe3250.collectGarbage()
                claheMat3250 = claheOut3250
                claheOut3250
            } else {
                gray3250
            }
            val edgeSource3250 = if (profile3250.unsharp3250) {
                val blurWide3250 = Mat()
                val unsharpOut3250 = Mat()
                Imgproc.GaussianBlur(sourceGray3250, blurWide3250, Size(0.0, 0.0), 2.2)
                Core.addWeighted(sourceGray3250, 1.55, blurWide3250, -0.55, 0.0, unsharpOut3250)
                blurWide3250.release()
                unsharpMat3250 = unsharpOut3250
                unsharpOut3250
            } else {
                sourceGray3250
            }
            val blurK3250 = if (profile3250.blurK3250 % 2 == 1) profile3250.blurK3250 else profile3250.blurK3250 + 1
            Imgproc.GaussianBlur(edgeSource3250, blur3250, Size(blurK3250.toDouble(), blurK3250.toDouble()), 0.0)
            Imgproc.Scharr(blur3250, gx163250, CvType.CV_16S, 1, 0, 1.0, 0.0)
            Imgproc.Scharr(blur3250, gy163250, CvType.CV_16S, 0, 1, 1.0, 0.0)
            Core.convertScaleAbs(gx163250, absGx3250)
            Core.convertScaleAbs(gy163250, absGy3250)
            Core.max(absGx3250, absGy3250, score3250)
            absGx3250.convertTo(absGx323250, CvType.CV_32F)
            absGy3250.convertTo(absGy323250, CvType.CV_32F)
            Core.addWeighted(absGy323250, 1.0, absGx323250, -0.60, 0.0, hScore323250)
            Core.addWeighted(absGx323250, 1.0, absGy323250, -0.60, 0.0, vScore323250)
            Imgproc.threshold(hScore323250, hScore323250, 0.0, 0.0, Imgproc.THRESH_TOZERO)
            Imgproc.threshold(vScore323250, vScore323250, 0.0, 0.0, Imgproc.THRESH_TOZERO)
            Core.convertScaleAbs(hScore323250, hScore3250)
            Core.convertScaleAbs(vScore323250, vScore3250)

            val scoreU83250 = matU8ToByteArray3250(score3250)
            val hScoreU83250 = matU8ToByteArray3250(hScore3250)
            val vScoreU83250 = matU8ToByteArray3250(vScore3250)
            val dirU83250 = buildDirMap3250(gx163250, gy163250)
            val highThr3250 = computePercentileU83250(
                valuesU83250 = scoreU83250,
                percentile3250 = profile3250.highPercentile3250,
                ignoreZeros3250 = true
            ).roundToInt().coerceIn(profile3250.highMin3250, 255)

            Imgproc.threshold(score3250, scoreBin3250, highThr3250.toDouble(), 255.0, Imgproc.THRESH_BINARY)
            val cannyHigh3250 = (highThr3250.toDouble() * profile3250.cannyHighFactor3250).coerceAtLeast(8.0)
            val cannyLow3250 = (cannyHigh3250 * profile3250.cannyLowFactor3250).coerceAtLeast(4.0)
            Imgproc.Canny(blur3250, canny3250, cannyLow3250, cannyHigh3250, 3, false)
            Core.addWeighted(scoreBin3250, 0.85, canny3250, 0.15, 0.0, edgeRaw3250)
            val edgePostMat3250 = postProcessEdgeU83250(
                srcU83250 = edgeRaw3250,
                closeRadius3250 = 1 + profile3250.closeExtra3250,
                bridgeGapPx3250 = max(5, (5f * profile3250.bridgeFactor3250 / 0.018f).roundToInt()),
                bridgeMinRunPx3250 = 2,
                dilateIters3250 = 1
            )
            edgePost3250 = edgePostMat3250
            val base3250 = matU8ToByteArray3250(edgePostMat3250)
            val highMaskU83250 = ByteArray(n3250)
            val lowMaskU83250 = ByteArray(n3250)
            for (i3250 in 0 until n3250) {
                if ((base3250[i3250].toInt() and 0xFF) == 0) continue
                val score3250 = scoreU83250[i3250].toInt() and 0xFF
                val hScore3250 = hScoreU83250[i3250].toInt() and 0xFF
                val vScore3250 = vScoreU83250[i3250].toInt() and 0xFF
                val hasDirection3250 = (dirU83250[i3250].toInt() and 0xFF) != 255
                val oriented3250 = hasDirection3250 && (hScore3250 > 0 || vScore3250 > 0)
                if (score3250 >= highThr3250 && oriented3250) {
                    highMaskU83250[i3250] = 255.toByte()
                }
            }
            val highLong3250 = filterRimOnlyComponents3250(
                maskU83250 = highMaskU83250,
                seedMaskU83250 = null,
                scoreU83250 = scoreU83250,
                w3250 = w3250,
                h3250 = h3250,
                minPerimeter3250 = (minDim3250 * (profile3250.minPerimFactor3250 * 0.85)).coerceAtLeast(22.0),
                minSpan3250 = (minDim3250 * (profile3250.minSpanFactor3250 * 0.80)).coerceAtLeast(13.0)
            )
            val rimStrong3250 = percentileInsideMask3250(scoreU83250, highLong3250.maskU83250, 90.0)
                .coerceAtLeast(highThr3250.toDouble())
            val skinBg3250 = percentileOutsideMask3250(scoreU83250, highLong3250.maskU83250, 88.0)
                .coerceAtLeast(1.0)
            val contrastRatio3250 = rimStrong3250 / skinBg3250
            val lowFrac3250 = (when {
                contrastRatio3250 >= 3.0 -> 0.75
                contrastRatio3250 >= 2.1 -> 0.68
                contrastRatio3250 >= 1.45 -> 0.58
                else -> 0.48
            } + profile3250.lowFracBias3250).coerceIn(if (profile3250.allowWeakContinuousEdges3250) 0.34 else 0.42, 0.75)
            val lowThr3250 = (highThr3250 * lowFrac3250).roundToInt().coerceIn(if (profile3250.allowWeakContinuousEdges3250) 9 else 14, highThr3250)
            for (i3250 in 0 until n3250) {
                if ((base3250[i3250].toInt() and 0xFF) == 0) continue
                val score3250 = scoreU83250[i3250].toInt() and 0xFF
                val hScore3250 = hScoreU83250[i3250].toInt() and 0xFF
                val vScore3250 = vScoreU83250[i3250].toInt() and 0xFF
                val dir3250 = dirU83250[i3250].toInt() and 0xFF
                val directionOk3250 = dir3250 != 255 || score3250 >= highThr3250
                val structuralOk3250 =
                    score3250 >= highThr3250 ||
                            hScore3250 >= lowThr3250 ||
                            vScore3250 >= lowThr3250
                if (score3250 >= lowThr3250 && directionOk3250 && structuralOk3250) {
                    lowMaskU83250[i3250] = 255.toByte()
                }
            }
            val lowMask3250 = Mat(h3250, w3250, CvType.CV_8UC1)
            lowMask3250.put(0, 0, lowMaskU83250)
            val closedMat3250 = postProcessEdgeU83250(
                srcU83250 = lowMask3250,
                closeRadius3250 = 1 + profile3250.closeExtra3250,
                bridgeGapPx3250 = max(3, (minDim3250 * profile3250.bridgeFactor3250).roundToInt()),
                bridgeMinRunPx3250 = 2,
                dilateIters3250 = 0
            )
            lowMask3250.release()
            closed3250 = closedMat3250
            val lowClosedU83250 = matU8ToByteArray3250(closedMat3250)
            val seedForContinuity3250 =
                if (countNonZero3250(highLong3250.maskU83250) > 0) highLong3250.maskU83250 else highMaskU83250
            val finalFilter3250 = filterRimOnlyComponents3250(
                maskU83250 = lowClosedU83250,
                seedMaskU83250 = seedForContinuity3250,
                scoreU83250 = scoreU83250,
                w3250 = w3250,
                h3250 = h3250,
                minPerimeter3250 = (minDim3250 * profile3250.minPerimFactor3250).coerceAtLeast(24.0),
                minSpan3250 = (minDim3250 * profile3250.minSpanFactor3250).coerceAtLeast(if (profile3250.allowWeakContinuousEdges3250) 10.0 else 15.0)
            )
            val counts3250 = countRimSectorPixels3250(finalFilter3250.maskU83250, w3250, h3250)
            val out3250 = RimOnlyEdge3250(
                rimOnlyEdgeU83250 = finalFilter3250.maskU83250,
                rawNZ3250 = countNonZero3250(base3250),
                structNZ3250 = countNonZero3250(finalFilter3250.maskU83250),
                keptLong3250 = finalFilter3250.keptLong3250,
                rejectedSmall3250 = highLong3250.rejectedSmall3250 + finalFilter3250.rejectedSmall3250,
                topCandidatePts3250 = counts3250[0],
                bottomCandidatePts3250 = counts3250[1],
                lateralCandidatePts3250 = counts3250[2],
                highThr3250 = highThr3250,
                lowThr3250 = lowThr3250,
                lowFrac3250 = lowFrac3250,
                contrastRatio3250 = contrastRatio3250
            )
            return out3250
        } finally {
            listOf(
                gray3250,
                blur3250,
                gx163250,
                gy163250,
                absGx3250,
                absGy3250,
                score3250,
                absGx323250,
                absGy323250,
                hScore323250,
                vScore323250,
                hScore3250,
                vScore3250,
                scoreBin3250,
                canny3250,
                edgeRaw3250
            ).forEach { it.release() }
            edgePost3250?.release()
            closed3250?.release()
            claheMat3250?.release()
            unsharpMat3250?.release()
        }
    }

    private fun filterRimOnlyComponents3250(
        maskU83250: ByteArray,
        seedMaskU83250: ByteArray?,
        scoreU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        minPerimeter3250: Double,
        minSpan3250: Double
    ): RimComponentFilter3250 {
        val n3250 = w3250 * h3250
        val out3250 = ByteArray(n3250.coerceAtLeast(0))
        if (w3250 <= 0 || h3250 <= 0 || maskU83250.size < n3250) return RimComponentFilter3250(out3250, 0, 0)
        val src3250 = Mat(h3250, w3250, CvType.CV_8UC1)
        val bin3250 = Mat()
        val draw3250 = Mat.zeros(h3250, w3250, CvType.CV_8UC1)
        val contours3250 = ArrayList<MatOfPoint>()
        val hierarchy3250 = Mat()
        var kept3250 = 0
        var rejected3250 = 0
        try {
            src3250.put(0, 0, maskU83250)
            Imgproc.threshold(src3250, bin3250, 0.0, 255.0, Imgproc.THRESH_BINARY)
            Imgproc.findContours(bin3250.clone(), contours3250, hierarchy3250, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_NONE)
            for (contour3250 in contours3250) {
                val pts3250 = contour3250.toArray()
                if (pts3250.size < 8) {
                    rejected3250++
                    continue
                }
                val per3250 = Imgproc.arcLength(org.opencv.core.MatOfPoint2f(*pts3250), false)
                val box3250 = Imgproc.boundingRect(contour3250)
                val span3250 = max(box3250.width, box3250.height).toDouble()
                val touchesSeed3250 = seedMaskU83250 == null || contourTouchesMask3250(pts3250, seedMaskU83250, w3250, h3250)
                val isPageLine3250 = box3250.y <= 2 && box3250.width > w3250 * 0.55 && box3250.height < h3250 * 0.08
                val isTinyTexture3250 = per3250 < minPerimeter3250 || span3250 < minSpan3250
                val meanScore3250 = meanScoreForContour3250(pts3250, scoreU83250, w3250, h3250)
                val lowEnergy3250 = meanScore3250 < 12.0
                if (!touchesSeed3250 || isPageLine3250 || isTinyTexture3250 || lowEnergy3250) {
                    rejected3250++
                    continue
                }
                Imgproc.drawContours(draw3250, listOf(contour3250), -1, Scalar(255.0), 1)
                kept3250++
            }
            draw3250.get(0, 0, out3250)
            return RimComponentFilter3250(out3250, kept3250, rejected3250)
        } finally {
            src3250.release()
            bin3250.release()
            draw3250.release()
            hierarchy3250.release()
            contours3250.forEach { it.release() }
        }
    }

    private fun saveRimOnlyResult3250(
        ctx: Context,
        debugTag3250: String,
        result3250: RimOnlyEdge3250,
        w3250: Int,
        h3250: Int
    ) {
        val eye3250 = debugTag3250.uppercase(Locale.US).takeIf { it == "OD" || it == "OI" } ?: return
        saveBitmapPng3250(
            ctx = ctx,
            bmp = rimOnlyToDebugBitmap3250(
                rimU83250 = result3250.rimOnlyEdgeU83250,
                w3250 = w3250,
                h3250 = h3250
            ),
            baseName3250 = "RIM_ONLY_EDGE3250_$eye3250"
        )
        logRimOnlyIsolation3250(debugTag3250, result3250)
    }

    private fun logRimOnlyIsolation3250(debugTag3250: String, result3250: RimOnlyEdge3250) {
        val eye3250 = debugTag3250.uppercase(Locale.US).takeIf { it == "OD" || it == "OI" } ?: debugTag3250
        Log.d(
            TAG,
            String.format(
                Locale.US,
                "RIM_ONLY_ISOLATION3250[%s] rawOnly=true usesFilGeometry=false usesGuidedGray=false " +
                    "usesMasks=false usesVeto=false usesBiSeNet=false usesLandmarks=false nz=%d kept=%d",
                eye3250,
                result3250.structNZ3250,
                result3250.keptLong3250
            )
        )
    }

    private fun fmt3_3250(v3250: Double): String = String.format(Locale.US, "%.3f", v3250)

    private fun contourTouchesMask3250(points3250: Array<Point>, maskU83250: ByteArray, w3250: Int, h3250: Int): Boolean {
        for (p3250 in points3250) {
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 in 0 until w3250 && y3250 in 0 until h3250 && (maskU83250[y3250 * w3250 + x3250].toInt() and 0xFF) != 0) {
                return true
            }
        }
        return false
    }

    private fun meanScoreForContour3250(points3250: Array<Point>, scoreU83250: ByteArray, w3250: Int, h3250: Int): Double {
        if (scoreU83250.size < w3250 * h3250 || points3250.isEmpty()) return 0.0
        var sum3250 = 0.0
        var n3250 = 0
        for (p3250 in points3250) {
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 in 0 until w3250 && y3250 in 0 until h3250) {
                sum3250 += (scoreU83250[y3250 * w3250 + x3250].toInt() and 0xFF).toDouble()
                n3250++
            }
        }
        return if (n3250 == 0) 0.0 else sum3250 / n3250.toDouble()
    }

    private fun percentileInsideMask3250(valuesU83250: ByteArray, maskU83250: ByteArray, percentile3250: Double): Double {
        val hist3250 = IntArray(256)
        var total3250 = 0
        val size3250 = min(valuesU83250.size, maskU83250.size)
        for (i3250 in 0 until size3250) {
            if ((maskU83250[i3250].toInt() and 0xFF) == 0) continue
            val v3250 = valuesU83250[i3250].toInt() and 0xFF
            if (v3250 == 0) continue
            hist3250[v3250]++
            total3250++
        }
        return percentileFromHist3250(hist3250, total3250, percentile3250)
    }

    private fun percentileOutsideMask3250(valuesU83250: ByteArray, maskU83250: ByteArray, percentile3250: Double): Double {
        val hist3250 = IntArray(256)
        var total3250 = 0
        val size3250 = min(valuesU83250.size, maskU83250.size)
        for (i3250 in 0 until size3250) {
            if ((maskU83250[i3250].toInt() and 0xFF) != 0) continue
            val v3250 = valuesU83250[i3250].toInt() and 0xFF
            if (v3250 == 0) continue
            hist3250[v3250]++
            total3250++
        }
        return percentileFromHist3250(hist3250, total3250, percentile3250)
    }

    private fun percentileFromHist3250(hist3250: IntArray, total3250: Int, percentile3250: Double): Double {
        if (total3250 <= 0) return 1.0
        val target3250 = kotlin.math.ceil(total3250 * (percentile3250.coerceIn(0.0, 100.0) / 100.0)).toInt().coerceAtLeast(1)
        var acc3250 = 0
        for (v3250 in 0..255) {
            acc3250 += hist3250[v3250]
            if (acc3250 >= target3250) return v3250.toDouble()
        }
        return 255.0
    }

    private fun countRimSectorPixels3250(maskU83250: ByteArray, w3250: Int, h3250: Int): IntArray {
        val out3250 = IntArray(3)
        val n3250 = w3250 * h3250
        if (maskU83250.size < n3250) return out3250
        for (y3250 in 0 until h3250) {
            for (x3250 in 0 until w3250) {
                val idx3250 = y3250 * w3250 + x3250
                if ((maskU83250[idx3250].toInt() and 0xFF) == 0) continue
                if (y3250 < h3250 * 0.35f) out3250[0]++
                if (y3250 > h3250 * 0.65f) out3250[1]++
                if (x3250 < w3250 * 0.20f || x3250 > w3250 * 0.80f) out3250[2]++
            }
        }
        return out3250
    }

    private fun rimOnlyToDebugBitmap3250(rimU83250: ByteArray, w3250: Int, h3250: Int): Bitmap {
        val pixels3250 = IntArray(w3250 * h3250)
        val n3250 = min(pixels3250.size, rimU83250.size)
        for (i3250 in 0 until n3250) {
            pixels3250[i3250] = if ((rimU83250[i3250].toInt() and 0xFF) != 0) {
                Color.argb(255, 255, 255, 0)
            } else {
                Color.argb(255, 0, 0, 0)
            }
        }
        return Bitmap.createBitmap(pixels3250, w3250, h3250, Bitmap.Config.ARGB_8888)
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

        val rawAllPoly = EdgeMapPolylineDebug3250.extractAll3250(
            edgeU8 = rawCannyLooseU83250,
            w = w3250,
            h = h3250,
            roiLeft = 0,
            roiTop = 0,
            minAreaPx = 1.0,
            minPerimeterPx = 10.0,
            minPoints = 6,
            approxEpsilonPx = 0.0
        )
        EdgeMapPolylineDebugRenderer3250.dump3250(
            context = ctx,
            edgeU8 = rawCannyLooseU83250,
            w = w3250,
            h = h3250,
            result = rawAllPoly,
            name = "EDGE3250_${debugTag3250}_00_raw_allpoly",
            drawIndex = true,
            maxItemsToLog = 0
        )
        Log.d(
            TAG,
            "RAW_EDGE3250[$debugTag3250] gray=${countNonZero3250(grayRawU83250)} rawCannyNZ=${countNonZero3250(rawCannyLooseU83250)} rawAllPolyCount=${rawAllPoly.polylines.size}"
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

    private fun cropFullMaskToRoi3250(
        full: ByteArray?,
        fullW: Int,
        fullH: Int,
        roi: Rect
    ): ByteArray? {
        if (full == null) return null
        if (full.size < fullW * fullH) return null

        val w = roi.width()
        val h = roi.height()
        if (w <= 0 || h <= 0) return null

        val out = ByteArray(w * h)
        var dst = 0

        for (y in 0 until h) {
            val srcOff = (roi.top + y) * fullW + roi.left
            full.copyInto(out, dst, srcOff, srcOff + w)
            dst += w
        }


        return out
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
        lensInteriorMaskU83250: ByteArray?,
        rimBodyMaskU83250: ByteArray?,
        innerBoundaryMaskU83250: ByteArray?,
        vetoMaskRoiU83250: ByteArray?,
        log3250: Boolean = true
    ): ByteArray? {
        val n = lensInteriorMaskU83250?.size
            ?: vetoMaskRoiU83250?.size
            ?: return null

        val out = ByteArray(n)

        var cFlatten = 0
        var cLensInterior = 0
        var cDetectorVeto = 0
        var cRim = 0
        var cInner = 0
        var cProtected = 0
        var cVetoOut = 0

        for (i in 0 until n) {
            val inLensInterior =
                lensInteriorMaskU83250 != null &&
                        lensInteriorMaskU83250.size > i &&
                        ((lensInteriorMaskU83250[i].toInt() and 0xFF) != 0)

            val inRim =
                rimBodyMaskU83250 != null &&
                        rimBodyMaskU83250.size > i &&
                        ((rimBodyMaskU83250[i].toInt() and 0xFF) != 0)

            val inInner =
                innerBoundaryMaskU83250 != null &&
                        innerBoundaryMaskU83250.size > i &&
                        ((innerBoundaryMaskU83250[i].toInt() and 0xFF) != 0)

            val inDetectorVeto =
                vetoMaskRoiU83250 != null &&
                        vetoMaskRoiU83250.size > i &&
                        ((vetoMaskRoiU83250[i].toInt() and 0xFF) != 0)

            val protectedRim =
                inRim || inInner

            if (inLensInterior) cLensInterior++
            if (inDetectorVeto) cDetectorVeto++
            if (inRim) cRim++
            if (inInner) cInner++
            if (protectedRim) cProtected++

            if (
                !protectedRim &&
                (inLensInterior || inDetectorVeto)
            ) {
                out[i] = 0xFF.toByte()
                cVetoOut++
            }
        }

        if (log3250) {
            Log.d(
                TAG,
                "EDGE_VETO flatten=$cFlatten lens=$cLensInterior det=$cDetectorVeto rim=$cRim inner=$cInner protected=$cProtected out=$cVetoOut"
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
        scoreThr3250: Int,
        w3250: Int,
        h3250: Int,
        debugTag3250: String
    ): ByteArray? {
        if (softVetoMaskRoiU83250 == null || softVetoMaskRoiU83250.size < edgePostPreHardU83250.size) return null
        val n = edgePostPreHardU83250.size
        val out = ByteArray(n)
        var soft = 0
        var keep = 0
        var conditioned = 0
        var hard = 0
        for (i in 0 until n) {
            if (hardVetoMaskRoiU83250 != null && i < hardVetoMaskRoiU83250.size && (hardVetoMaskRoiU83250[i].toInt() and 0xFF) != 0) hard++
            if ((softVetoMaskRoiU83250[i].toInt() and 0xFF) == 0) continue
            soft++
            val edgeStrong = (edgePostPreHardU83250[i].toInt() and 0xFF) != 0 &&
                    (scorePreHardU83250[i].toInt() and 0xFF) >= scoreThr3250
            val y = i / w3250
            val x = i - y * w3250
            var neigh = 0
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val xx = x + dx
                val yy = y + dy
                if (xx < 0 || yy < 0 || xx >= w3250 || yy >= h3250) continue
                val j = yy * w3250 + xx
                if ((edgePostPreHardU83250[j].toInt() and 0xFF) != 0) neigh++
            }
            val continuous = neigh >= 2
            if (edgeStrong || continuous) {
                keep++
            } else {
                out[i] = 0xFF.toByte()
                conditioned++
            }
        }
        Log.d(TAG, "EDGE_SOFT_VETO[$debugTag3250] soft=$soft keep=$keep conditioned=$conditioned hard=$hard")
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
