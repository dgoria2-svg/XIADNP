package com.dg.precaldnp.facepipeline.seed

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.provider.MediaStore
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

object SeedObservedLateralScanner3250 {

    private const val TAG = "SeedObservedLateralScanner3250"
    private const val DIR_DONT_CARE3250 = 255

    data class Result3250(
        val valid3250: Boolean,
        val eye3250: String,
        val seedXInside3250: Int,
        val y0Scan3250: Int,
        val y1Scan3250: Int,
        val seedRowY3250: Int,
        val seedLeftX3250: Int,
        val seedRightX3250: Int,
        val seedReason3250: String,
        val innerLeft3250: List<PointF>,
        val innerRight3250: List<PointF>,
        val widths3250: List<Float>,
        val widthMaxPx3250: Float,
        val widthMaxY3250: Int,
        val widthMaxCenterX3250: Float,
        val arcCenterY3250: Float,
        val pxPerMmSeed3250: Float,
        val selectedXLineSource3250: String = "NONE",
        val confidence3250: Float,
        val reason3250: String,
        val selectedXLine3250: ScannerXLine3250? = null,
        val cirBottomLimitYRaw3250: Float = Float.NaN,
        val cirTopLimitYRaw3250: Float = Float.NaN,
        val cirBottomLimitY3250: Float = Float.NaN,
        val cirTopLimitY3250: Float = Float.NaN,
        val yAuthority3250: String = "NO_Y_AUTHORITY",
        val yReason3250: String = "no_bottom_observed",
        val widthSamplesAudit3250: List<WidthSampleAudit3250> = emptyList()
    )

    private data class InnerSeedRow3250(
        val y: Int,
        val leftX: Int,
        val rightX: Int
    )

    private data class SideArcCandidatesLocal3250(
        val innerLeft: List<PointF>,
        val innerRight: List<PointF>,
        val y0: Int,
        val y1: Int,
        val seedY: Int = -1,
        val seedLeftX: Int = -1,
        val seedRightX: Int = -1,
        val seedReason: String = "unset"
    )

    data class WidthSampleAudit3250(
        val yPx3250: Int,
        val leftX3250: Float,
        val rightX3250: Float,
        val widthPx3250: Float,
        val centerX3250: Float
    )

    private data class WidthSample3250(
        val y: Int,
        val leftX: Float,
        val rightX: Float,
        val widthPx: Float
    )

    private data class FilSectionAtY3250(
        val yMm3250: Float,
        val leftMm3250: Float,
        val rightMm3250: Float,
        val centerMm3250: Float,
        val widthMm3250: Float
    )

    private data class RadialGuideSection3250(
        val yPx3250: Float,
        val leftX3250: Float,
        val rightX3250: Float,
        val centerX3250: Float,
        val widthPx3250: Float,
        val leftSource3250: String = "NA",
        val rightSource3250: String = "NA",
        val candidateCount3250: Int = 0,
        val score3250: Float = Float.NaN
    )

    private data class ScannerGuideBuckets3250(
        val legacy3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val officialInner3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val officialOuter3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val unclassified3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val raw3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    )

    private data class GuideHitAtY3250(
        val x3250: Float,
        val source3250: String
    )

    fun run3250(
        eye3250: String,
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        filPtsMm3250: List<PointF> = emptyList(),
        pupilLocal3250: PointF,
        midlineXLocal3250: Float,
        pxPerMmGuess3250: Float,
        hboxInnerMm3250: Float,
        vboxInnerMm3250: Float,
        filAxisToHboxDyMm3250: Float = Float.NaN,

        // Compatibilidad vieja:
        // si no se pasan listas nuevas, el scanner sigue usando esto.
        radialGuidePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),

        // Nueva entrada auditada:
        // nombres alineados con EyeRimEvidence3250.
        radialGuideOfficialInnerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        radialGuideOfficialOuterPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        radialGuideUnclassifiedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        radialGuideRawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),

        ctx3250: Context? = null,
        grayRoiU83250: ByteArray? = null,
        dump3250: Boolean = false
    ): Result3250 {
        if (w <= 0 || h <= 0 || edgesU8.size != w * h) {
            return fail3250(eye3250, "bad_input_size")
        }
        val hasOfficialBuckets3250 =
            radialGuideOfficialInnerPolys3250.isNotEmpty() ||
                    radialGuideOfficialOuterPolys3250.isNotEmpty() ||
                    radialGuideUnclassifiedPolys3250.isNotEmpty()

        val scannerGuideBuckets3250 =
            ScannerGuideBuckets3250(
                legacy3250 = radialGuidePolys3250,
                officialInner3250 = radialGuideOfficialInnerPolys3250,
                officialOuter3250 = radialGuideOfficialOuterPolys3250,
                unclassified3250 = radialGuideUnclassifiedPolys3250,
                raw3250 = radialGuideRawPolys3250
            )

        val scannerGuidePolysCount3250 =
            countScannerGuidePolys3250(scannerGuideBuckets3250)

        val scannerGuidePtsCount3250 =
            countScannerGuidePts3250(scannerGuideBuckets3250)

        Log.d(
            TAG,
            "SEED_SCANNER_GUIDE_SOURCE3250[$eye3250] " +
                    "mode=" + when {
                hasOfficialBuckets3250 -> "official_buckets_tagged"
                radialGuideRawPolys3250.isNotEmpty() -> "official_raw_fallback"
                else -> "legacy_single_list"
            } + " " +
                    "legacyPolys=${radialGuidePolys3250.size} " +
                    "officialInner=${radialGuideOfficialInnerPolys3250.size} " +
                    "officialOuter=${radialGuideOfficialOuterPolys3250.size} " +
                    "unclassified=${radialGuideUnclassifiedPolys3250.size} " +
                    "raw=${radialGuideRawPolys3250.size} " +
                    "usedPolys=$scannerGuidePolysCount3250 " +
                    "usedPts=$scannerGuidePtsCount3250"
        )

        if (!pxPerMmGuess3250.isFinite() || pxPerMmGuess3250 <= 0f) {
            return fail3250(eye3250, "bad_pxmm_guess")
        }

        if (!hboxInnerMm3250.isFinite() || hboxInnerMm3250 <= 1f) {
            return fail3250(eye3250, "bad_hbox")
        }

        if (scannerGuidePtsCount3250 < 8) {
            return fail3250(eye3250, "missing_radial_guide")
        }

        val pupilX3250 = pupilLocal3250.x.coerceIn(0f, (w - 1).toFloat())
        val pupilY3250 = pupilLocal3250.y.coerceIn(0f, (h - 1).toFloat())

        val sideSign3250 = if (pupilX3250 < midlineXLocal3250) -1f else +1f

        val vboxPxGuess3250 =
            (vboxInnerMm3250 * pxPerMmGuess3250)
                .takeIf { it.isFinite() && it > 20f }
                ?: (h * 0.55f)

        val yMarginPx3250 =
            (0.35f * vboxPxGuess3250).roundToInt()
                .coerceAtLeast(12)

        val yReachUp3250 =
            ((0.40f * vboxPxGuess3250).roundToInt() + yMarginPx3250)
                .coerceAtLeast(1)

        val yReachDown3250 =
            ((0.60f * vboxPxGuess3250).roundToInt() + yMarginPx3250)
                .coerceAtLeast(1)

        val expWpxGuess3250 = hboxInnerMm3250 * pxPerMmGuess3250

        val radialGuideInsideBandPx3250 =
            (hboxInnerMm3250 * 0.03f * pxPerMmGuess3250)
                .coerceIn(4f, 12f)

        val radialGuideOutsideBandPx3250 =
            (hboxInnerMm3250 * 0.02f * pxPerMmGuess3250)
                .coerceIn(3f, 8f)

        val midX3250 = midlineXLocal3250.coerceIn(0f, (w - 1).toFloat())
        val gapPx3250 = max(18f, 0.10f * expWpxGuess3250)

        val seedExpectedX3250 =
            midX3250 + sideSign3250 * (gapPx3250 + 0.50f * expWpxGuess3250)

        val seedXInside3250 =
            seedExpectedX3250.roundToInt().coerceIn(0, w - 1)

        val ySeeds3250 = listOf(
            pupilY3250.roundToInt().coerceIn(0, h - 1)
        )

        var best3250: Result3250? = null

        Log.d(
            TAG,
            "SEED_LATERAL_YSEEDS3250[$eye3250] " +
                    "mode=PUPIL_Y_ONLY_GUIDED_TANGENT " +
                    "pupilY=$pupilY3250 " +
                    "vboxPxGuess=$vboxPxGuess3250 " +
                    "guidePolys=$scannerGuidePolysCount3250 " +
                    "guidePts=$scannerGuidePtsCount3250 " +
                    "insidePx=${fmt13250(radialGuideInsideBandPx3250)} " +
                    "outsidePx=${fmt13250(radialGuideOutsideBandPx3250)} " +
                    "ySeeds=$ySeeds3250"
        )

        for (yRef3250 in ySeeds3250) {
            val candidate3250 = buildSideArcCandidatesForSeed3250(
                edgesU8 = edgesU8,
                dirU8 = dirU8,
                maskU8 = maskU8,
                vScoreU8 = vScoreU8,
                w = w,
                h = h,
                yRef = yRef3250,
                yReachUpPx = yReachUp3250,
                yReachDownPx = yReachDown3250,
                stepY = 1,
                scannerGuideBuckets3250 = scannerGuideBuckets3250,
                radialGuideInsideBandPx3250 = radialGuideInsideBandPx3250,
                radialGuideOutsideBandPx3250 = radialGuideOutsideBandPx3250,
                expectedGuideWidthPx3250 = expWpxGuess3250
            )

            Log.d(
                TAG,
                "SEED_LATERAL_ROW3250[$eye3250] " +
                        "yRef=$yRef3250 " +
                        "y0=${candidate3250.y0} y1=${candidate3250.y1} " +
                        "seedY=${candidate3250.seedY} " +
                        "seedL=${candidate3250.seedLeftX} " +
                        "seedR=${candidate3250.seedRightX} " +
                        "seedReason=${candidate3250.seedReason} " +
                        "leftPts=${candidate3250.innerLeft.size} " +
                        "rightPts=${candidate3250.innerRight.size}"
            )

            val widthSamples3250 = computeExactWidthSamplesByY3250(
                left3250 = candidate3250.innerLeft,
                right3250 = candidate3250.innerRight
            )

            val widths3250 = widthSamples3250.map { it.widthPx }

            val widthSamplesAudit3250 =
                widthSamples3250.map { s3250 ->
                    WidthSampleAudit3250(
                        yPx3250 = s3250.y,
                        leftX3250 = s3250.leftX,
                        rightX3250 = s3250.rightX,
                        widthPx3250 = s3250.widthPx,
                        centerX3250 = (s3250.leftX + s3250.rightX) * 0.5f
                    )
                }

            val expectedHboxY3250 =
                if (
                    filAxisToHboxDyMm3250.isFinite() &&
                    pxPerMmGuess3250.isFinite() &&
                    pxPerMmGuess3250 > 0f &&
                    candidate3250.seedY >= 0
                ) {
                    candidate3250.seedY.toFloat() -
                            filAxisToHboxDyMm3250 * pxPerMmGuess3250
                } else {
                    Float.NaN
                }

            val expectedHboxTolPx3250 =
                if (vboxPxGuess3250.isFinite() && vboxPxGuess3250 > 20f) {
                    (0.12f * vboxPxGuess3250).coerceAtLeast(10f)
                } else {
                    14f
                }

            val widthSamplesForHbox3250 =
                if (expectedHboxY3250.isFinite()) {
                    widthSamples3250.filter { s3250 ->
                        abs(s3250.y.toFloat() - expectedHboxY3250) <= expectedHboxTolPx3250
                    }
                } else {
                    widthSamples3250
                }

            Log.d(
                TAG,
                "SEED_LATERAL_FIL_BRIDGE3250[$eye3250] " +
                        "seedRowY=${candidate3250.seedY} " +
                        "filAxisToHboxDyMm=$filAxisToHboxDyMm3250 " +
                        "pxmmGuess=$pxPerMmGuess3250 " +
                        "expectedHboxY=$expectedHboxY3250 " +
                        "tol=$expectedHboxTolPx3250 " +
                        "samplesAll=${widthSamples3250.size} " +
                        "samplesNear=${widthSamplesForHbox3250.size}"
            )

            val coherentSample3250 =
                coherentMaxWidthSample3250(widthSamplesForHbox3250)

            val maxSample3250 =
                coherentSample3250 ?: widthSamplesForHbox3250.maxByOrNull { it.widthPx }

            val selectedXLineSource3250 =
                when {
                    coherentSample3250 != null -> "GUIDED_TANGENT_COHERENT_MAX"
                    maxSample3250 != null -> "GUIDED_TANGENT_MAX"
                    expectedHboxY3250.isFinite() -> "NO_FIL_HBOX_EXPECTED_MATCH"
                    else -> "NONE"
                }

            val widthMaxPx3250 =
                maxSample3250?.widthPx ?: Float.NaN

            val selectedYmm3250 =
                if (
                    maxSample3250 != null &&
                    pxPerMmGuess3250.isFinite() &&
                    pxPerMmGuess3250 > 0f
                ) {
                    (maxSample3250.y.toFloat() - candidate3250.seedY.toFloat()) / pxPerMmGuess3250
                } else {
                    Float.NaN
                }

            val filSection3250 =
                filSectionAtY3250(
                    ptsMm3250 = filPtsMm3250,
                    yMm3250 = selectedYmm3250
                )

            val expectedWidthPx3250 =
                if (filSection3250 != null) {
                    filSection3250.widthMm3250 * pxPerMmGuess3250
                } else {
                    hboxInnerMm3250 * pxPerMmGuess3250
                }

            val widthRatioVsFil3250 =
                if (
                    widthMaxPx3250.isFinite() &&
                    expectedWidthPx3250.isFinite() &&
                    expectedWidthPx3250 > 20f
                ) {
                    widthMaxPx3250 / expectedWidthPx3250
                } else {
                    Float.NaN
                }

            val widthCompatibleWithFil3250 =
                widthRatioVsFil3250.isFinite() &&
                        widthRatioVsFil3250 in 0.88f..1.12f

            val widthMaxCenterX3250 =
                if (maxSample3250 != null) {
                    (maxSample3250.leftX + maxSample3250.rightX) * 0.5f
                } else {
                    Float.NaN
                }

            val guideAtSelectedY3250 =
                maxSample3250?.let { s3250 ->
                    radialGuideSectionAtY3250(
                        scannerGuideBuckets3250 = scannerGuideBuckets3250,
                        yPx3250 = s3250.y.toFloat(),
                        expectedWidthPx3250 = expectedWidthPx3250
                    )
                }

            val expectedCenterX3250 =
                guideAtSelectedY3250?.centerX3250 ?: Float.NaN

            val expectedLeftX3250 =
                guideAtSelectedY3250?.leftX3250 ?: Float.NaN

            val expectedRightX3250 =
                guideAtSelectedY3250?.rightX3250 ?: Float.NaN

            val observedLeftX3250 =
                maxSample3250?.leftX ?: Float.NaN

            val observedRightX3250 =
                maxSample3250?.rightX ?: Float.NaN

            val centerDeltaVsGuide3250 =
                if (
                    widthMaxCenterX3250.isFinite() &&
                    expectedCenterX3250.isFinite()
                ) {
                    abs(widthMaxCenterX3250 - expectedCenterX3250)
                } else {
                    Float.NaN
                }

            val leftDeltaVsGuide3250 =
                if (
                    observedLeftX3250.isFinite() &&
                    expectedLeftX3250.isFinite()
                ) {
                    abs(observedLeftX3250 - expectedLeftX3250)
                } else {
                    Float.NaN
                }

            val rightDeltaVsGuide3250 =
                if (
                    observedRightX3250.isFinite() &&
                    expectedRightX3250.isFinite()
                ) {
                    abs(observedRightX3250 - expectedRightX3250)
                } else {
                    Float.NaN
                }

            val centerTolPx3250 =
                max(7f, expectedWidthPx3250 * 0.03f)

            val sideTolPx3250 =
                max(8f, expectedWidthPx3250 * 0.04f)

            val centerCompatibleWithGuide3250 =
                centerDeltaVsGuide3250.isFinite() &&
                        centerDeltaVsGuide3250 <= centerTolPx3250

            val sidesCompatibleWithGuide3250 =
                leftDeltaVsGuide3250.isFinite() &&
                        rightDeltaVsGuide3250.isFinite() &&
                        leftDeltaVsGuide3250 <= sideTolPx3250 &&
                        rightDeltaVsGuide3250 <= sideTolPx3250

            val xLineCompatible3250 =
                widthCompatibleWithFil3250 &&
                        centerCompatibleWithGuide3250 &&
                        sidesCompatibleWithGuide3250

            Log.d(
                TAG,
                "SEED_LATERAL_XLINE_GUIDED_COMPAT3250[$eye3250] " +
                        "obsL=${fmt13250(observedLeftX3250)} " +
                        "obsR=${fmt13250(observedRightX3250)} " +
                        "obsC=${fmt13250(widthMaxCenterX3250)} " +
                        "obsW=${fmt13250(widthMaxPx3250)} " +
                        "guideL=${fmt13250(expectedLeftX3250)} " +
                        "guideR=${fmt13250(expectedRightX3250)} " +
                        "guideC=${fmt13250(expectedCenterX3250)} " +
                        "guideSrc=${guideAtSelectedY3250?.leftSource3250 ?: "NA"}/${guideAtSelectedY3250?.rightSource3250 ?: "NA"} " +
                        "guideCand=${guideAtSelectedY3250?.candidateCount3250 ?: 0} " +
                        "guideScore=${fmt13250(guideAtSelectedY3250?.score3250 ?: Float.NaN)} " +
                        "filWpx=${fmt13250(expectedWidthPx3250)} " +
                        "ratio=${fmt33250(widthRatioVsFil3250)} " +
                        "dL=${fmt13250(leftDeltaVsGuide3250)} " +
                        "dR=${fmt13250(rightDeltaVsGuide3250)} " +
                        "dC=${fmt13250(centerDeltaVsGuide3250)} " +
                        "widthOk=$widthCompatibleWithFil3250 " +
                        "centerOk=$centerCompatibleWithGuide3250 " +
                        "sidesOk=$sidesCompatibleWithGuide3250 " +
                        "accepted=$xLineCompatible3250"
            )

            val selectedXLine3250 =
                if (
                    maxSample3250 != null &&
                    selectedXLineSource3250 != "NONE" &&
                    widthMaxPx3250.isFinite() &&
                    widthMaxPx3250 > 20f &&
                    widthMaxCenterX3250.isFinite() &&
                    xLineCompatible3250
                ) {
                    val leftX3250 = maxSample3250.leftX
                    val rightX3250 = maxSample3250.rightX
                    val yPx3250 = maxSample3250.y.toFloat()

                    val nasalX3250: Float
                    val temporalX3250: Float

                    if (sideSign3250 < 0f) {
                        nasalX3250 = rightX3250
                        temporalX3250 = leftX3250
                    } else {
                        nasalX3250 = leftX3250
                        temporalX3250 = rightX3250
                    }

                    ScannerXLine3250(
                        yPx3250 = yPx3250,
                        leftX3250 = leftX3250,
                        rightX3250 = rightX3250,
                        nasalX3250 = nasalX3250,
                        temporalX3250 = temporalX3250,
                        widthPx3250 = widthMaxPx3250,
                        centerX3250 = widthMaxCenterX3250
                    )
                } else {
                    null
                }

            val arcCenterY3250 = medianFloat3250(
                (candidate3250.innerLeft + candidate3250.innerRight).map { it.y }
            )

            val leftYs3250 = candidate3250.innerLeft
                .map { it.y }
                .filter { it.isFinite() }

            val rightYs3250 = candidate3250.innerRight
                .map { it.y }
                .filter { it.isFinite() }

            val leftBottomY3250 = leftYs3250.maxOrNull() ?: Float.NaN
            val rightBottomY3250 = rightYs3250.maxOrNull() ?: Float.NaN

            val leftTopY3250 = leftYs3250.minOrNull() ?: Float.NaN
            val rightTopY3250 = rightYs3250.minOrNull() ?: Float.NaN

            val cirBottomLimitYRaw3250 =
                listOf(leftBottomY3250, rightBottomY3250)
                    .filter { it.isFinite() }
                    .maxOrNull() ?: Float.NaN

            val cirTopLimitYRaw3250 =
                listOf(leftTopY3250, rightTopY3250)
                    .filter { it.isFinite() }
                    .minOrNull() ?: Float.NaN

            val bottomPairTolPx3250 = 12f

            val bottomPairCoherent3250 =
                leftBottomY3250.isFinite() &&
                        rightBottomY3250.isFinite() &&
                        abs(leftBottomY3250 - rightBottomY3250) <= bottomPairTolPx3250

            val cirBottomLimitY3250 =
                if (bottomPairCoherent3250) cirBottomLimitYRaw3250 else Float.NaN

            val yAuthority3250 =
                if (cirBottomLimitY3250.isFinite()) {
                    "CIR_BOTTOM_LIMIT_Y"
                } else {
                    "NO_Y_AUTHORITY"
                }

            val yReason3250 =
                if (cirBottomLimitY3250.isFinite()) {
                    "cir_bottom_limit_observed"
                } else {
                    "no_bottom_observed_or_not_coherent"
                }

            val pxmm3250 =
                if (widthMaxPx3250.isFinite() && widthMaxPx3250 > 20f) {
                    widthMaxPx3250 / hboxInnerMm3250
                } else {
                    Float.NaN
                }

            Log.d(
                TAG,
                "SEED_LATERAL_WIDTH_MAX3250[$eye3250] " +
                        "samples=${widthSamples3250.size} " +
                        "samplesNear=${widthSamplesForHbox3250.size} " +
                        "max=${fmt13250(widthMaxPx3250)} " +
                        "maxY=${maxSample3250?.y ?: -1} " +
                        "maxL=${fmt13250(maxSample3250?.leftX ?: Float.NaN)} " +
                        "maxR=${fmt13250(maxSample3250?.rightX ?: Float.NaN)} " +
                        "centerX=${fmt13250(widthMaxCenterX3250)} " +
                        "arcCenterY=${fmt13250(arcCenterY3250)} " +
                        "maxCoherent=${fmt13250(coherentSample3250?.widthPx ?: Float.NaN)} " +
                        "selectedSource=$selectedXLineSource3250 " +
                        "pxmmMax=${fmt33250(pxmm3250)}"
            )

            val valid3250 =
                candidate3250.seedReason == "seed_row_ok" &&
                        candidate3250.innerLeft.size >= 10 &&
                        candidate3250.innerRight.size >= 10 &&
                        widths3250.size >= 8 &&
                        widthMaxPx3250.isFinite() &&
                        widthMaxPx3250 > 20f &&
                        pxmm3250.isFinite() &&
                        pxmm3250 > 1f &&
                        selectedXLine3250 != null &&
                        xLineCompatible3250

            val conf3250 = if (valid3250) 1f else 0f

            val reason3250 = when {
                valid3250 -> "ok_guided_tangent_width_max"
                candidate3250.seedReason != "seed_row_ok" -> candidate3250.seedReason
                candidate3250.innerLeft.isEmpty() && candidate3250.innerRight.isEmpty() -> "trace_no_laterals"
                candidate3250.innerLeft.isEmpty() -> "trace_no_left"
                candidate3250.innerRight.isEmpty() -> "trace_no_right"
                widths3250.size < 8 -> "insufficient_exact_width_pairs"
                !xLineCompatible3250 -> "xline_incompatible_with_guide_or_fil"
                !widthMaxPx3250.isFinite() -> "bad_width_max"
                !pxmm3250.isFinite() -> "bad_pxmm_from_width_max"
                else -> "insufficient_lateral_runs"
            }

            val result3250 = Result3250(
                valid3250 = valid3250,
                eye3250 = eye3250,
                seedXInside3250 = seedXInside3250,
                y0Scan3250 = candidate3250.y0,
                y1Scan3250 = candidate3250.y1,
                seedRowY3250 = candidate3250.seedY,
                seedLeftX3250 = candidate3250.seedLeftX,
                seedRightX3250 = candidate3250.seedRightX,
                seedReason3250 = candidate3250.seedReason,
                innerLeft3250 = candidate3250.innerLeft,
                innerRight3250 = candidate3250.innerRight,
                selectedXLine3250 = selectedXLine3250,
                selectedXLineSource3250 = selectedXLineSource3250,
                widths3250 = widths3250,
                widthMaxPx3250 = widthMaxPx3250,
                widthMaxY3250 = maxSample3250?.y ?: -1,
                widthSamplesAudit3250 = widthSamplesAudit3250,
                pxPerMmSeed3250 = pxmm3250,
                widthMaxCenterX3250 = widthMaxCenterX3250,
                arcCenterY3250 = arcCenterY3250,
                confidence3250 = conf3250,
                reason3250 = reason3250,
                cirBottomLimitYRaw3250 = cirBottomLimitYRaw3250,
                cirTopLimitYRaw3250 = cirTopLimitYRaw3250,
                cirBottomLimitY3250 = cirBottomLimitY3250,
                cirTopLimitY3250 = cirTopLimitYRaw3250,
                yAuthority3250 = yAuthority3250,
                yReason3250 = yReason3250
            )

            val bestNow3250 = best3250
            if (bestNow3250 == null || result3250.confidence3250 > bestNow3250.confidence3250) {
                best3250 = result3250
            }
        }

        val out3250 = best3250 ?: fail3250(eye3250, "no_candidate")

        Log.d(
            TAG,
            "SEED_LATERAL_SCANNER3250[$eye3250] " +
                    "valid=${out3250.valid3250} " +
                    "seedX=${out3250.seedXInside3250} " +
                    "pupil=(${pupilX3250.roundToInt()},${pupilY3250.roundToInt()}) " +
                    "y0=${out3250.y0Scan3250} y1=${out3250.y1Scan3250} " +
                    "seedRowY=${out3250.seedRowY3250} " +
                    "seedL=${out3250.seedLeftX3250} " +
                    "seedR=${out3250.seedRightX3250} " +
                    "seedReason=${out3250.seedReason3250} " +
                    "leftPts=${out3250.innerLeft3250.size} " +
                    "rightPts=${out3250.innerRight3250.size} " +
                    "widthsN=${out3250.widths3250.size} " +
                    "widthMax=${fmt13250(out3250.widthMaxPx3250)} " +
                    "widthMaxY=${out3250.widthMaxY3250} " +
                    "selectedXLineSource=${out3250.selectedXLineSource3250} " +
                    "selectedXLineY=${out3250.selectedXLine3250?.yPx3250 ?: Float.NaN} " +
                    "pxmm=${fmt33250(out3250.pxPerMmSeed3250)} " +
                    "conf=${fmt33250(out3250.confidence3250)} " +
                    "reason=${out3250.reason3250}"
        )

        if (dump3250 && ctx3250 != null && grayRoiU83250 != null && grayRoiU83250.size == w * h) {
            dumpScanner3250(
                ctx3250 = ctx3250,
                eye3250 = eye3250,
                grayU83250 = grayRoiU83250,
                edgeU83250 = edgesU8,
                maskU83250 = maskU8,
                w = w,
                h = h,
                pupil3250 = PointF(pupilX3250, pupilY3250),
                midlineX3250 = midX3250,
                seedX3250 = seedXInside3250,
                result3250 = out3250,
                guideBuckets3250 = scannerGuideBuckets3250
            )
        }

        return out3250
    }

    private fun buildSideArcCandidatesForSeed3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        yRef: Int,
        yReachUpPx: Int,
        yReachDownPx: Int,
        stepY: Int,
        scannerGuideBuckets3250: ScannerGuideBuckets3250,
        radialGuideInsideBandPx3250: Float,
        radialGuideOutsideBandPx3250: Float,
        expectedGuideWidthPx3250: Float
    ): SideArcCandidatesLocal3250 {
        val y0Inner3250 = (yRef - yReachUpPx).coerceIn(0, h - 1)
        val y1Inner3250 = (yRef + yReachDownPx).coerceIn(0, h - 1)

        if (y1Inner3250 <= y0Inner3250) {
            return SideArcCandidatesLocal3250(
                innerLeft = emptyList(),
                innerRight = emptyList(),
                y0 = y0Inner3250,
                y1 = y1Inner3250,
                seedReason = "bad_y_window"
            )
        }

        val radialGuidePtsCountLocal3250 =
            countScannerGuidePts3250(scannerGuideBuckets3250)

        if (
            radialGuidePtsCountLocal3250 < 8 ||
            !radialGuideInsideBandPx3250.isFinite() ||
            radialGuideInsideBandPx3250 <= 0f ||
            !radialGuideOutsideBandPx3250.isFinite() ||
            radialGuideOutsideBandPx3250 <= 0f
        ) {
            return SideArcCandidatesLocal3250(
                innerLeft = emptyList(),
                innerRight = emptyList(),
                y0 = y0Inner3250,
                y1 = y1Inner3250,
                seedY = yRef.coerceIn(y0Inner3250, y1Inner3250),
                seedReason = "missing_radial_guide"
            )
        }

        return buildSideArcCandidatesRadialBand3250(
            edgesU8 = edgesU8,
            dirU8 = dirU8,
            maskU8 = maskU8,
            vScoreU8 = vScoreU8,
            w = w,
            h = h,
            yRef = yRef.coerceIn(y0Inner3250, y1Inner3250),
            y0 = y0Inner3250,
            y1 = y1Inner3250,
            stepY = stepY,
            scannerGuideBuckets3250 = scannerGuideBuckets3250,
            insideBandPx3250 = radialGuideInsideBandPx3250,
            outsideBandPx3250 = radialGuideOutsideBandPx3250,
            expectedGuideWidthPx3250 = expectedGuideWidthPx3250
        )
    }

    private fun buildSideArcCandidatesRadialBand3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        yRef: Int,
        y0: Int,
        y1: Int,
        stepY: Int,
        scannerGuideBuckets3250: ScannerGuideBuckets3250,
        insideBandPx3250: Float,
        outsideBandPx3250: Float,
        expectedGuideWidthPx3250: Float
    ): SideArcCandidatesLocal3250 {
        val safeStep3250 = stepY.coerceAtLeast(1)

        val seedRow3250 =
            buildGuidedSeedRow3250(
                edgesU8 = edgesU8,
                dirU8 = dirU8,
                maskU8 = maskU8,
                vScoreU8 = vScoreU8,
                w = w,
                h = h,
                yRef = yRef,
                y0 = y0,
                y1 = y1,
                scannerGuideBuckets3250 = scannerGuideBuckets3250,
                insideBandPx3250 = insideBandPx3250,
                outsideBandPx3250 = outsideBandPx3250,
                expectedGuideWidthPx3250 = expectedGuideWidthPx3250
            ) ?: return SideArcCandidatesLocal3250(
                innerLeft = emptyList(),
                innerRight = emptyList(),
                y0 = y0,
                y1 = y1,
                seedY = yRef,
                seedLeftX = -1,
                seedRightX = -1,
                seedReason = "guided_no_seed_row"
            )

        val leftPts3250 =
            traceGuidedSideFromSeed3250(
                edgesU8 = edgesU8,
                dirU8 = dirU8,
                maskU8 = maskU8,
                vScoreU8 = vScoreU8,
                w = w,
                h = h,
                seedX = seedRow3250.leftX,
                seedY = seedRow3250.y,
                sideSign = -1,
                y0 = y0,
                y1 = y1,
                stepY = safeStep3250,
                scannerGuideBuckets3250 = scannerGuideBuckets3250,
                insideBandPx3250 = insideBandPx3250,
                outsideBandPx3250 = outsideBandPx3250,
                expectedGuideWidthPx3250 = expectedGuideWidthPx3250
            )

        val rightPts3250 =
            traceGuidedSideFromSeed3250(
                edgesU8 = edgesU8,
                dirU8 = dirU8,
                maskU8 = maskU8,
                vScoreU8 = vScoreU8,
                w = w,
                h = h,
                seedX = seedRow3250.rightX,
                seedY = seedRow3250.y,
                sideSign = +1,
                y0 = y0,
                y1 = y1,
                stepY = safeStep3250,
                scannerGuideBuckets3250 = scannerGuideBuckets3250,
                insideBandPx3250 = insideBandPx3250,
                outsideBandPx3250 = outsideBandPx3250,
                expectedGuideWidthPx3250 = expectedGuideWidthPx3250
            )

        val pairedRows3250 =
            leftPts3250
                .map { it.y.roundToInt() }
                .toSet()
                .intersect(rightPts3250.map { it.y.roundToInt() }.toSet())
                .size

        val seedReason3250 =
            if (
                leftPts3250.size >= 10 &&
                rightPts3250.size >= 10 &&
                pairedRows3250 >= 8 &&
                seedRow3250.rightX > seedRow3250.leftX
            ) {
                "seed_row_ok"
            } else {
                "guided_tangent_insufficient_laterals"
            }

        Log.d(
            TAG,
            "SEED_LATERAL_GUIDED_TANGENT3250 " +
                    "y0=$y0 y1=$y1 yRef=$yRef " +
                    "seedY=${seedRow3250.y} " +
                    "seedL=${seedRow3250.leftX} seedR=${seedRow3250.rightX} " +
                    "leftPts=${leftPts3250.size} rightPts=${rightPts3250.size} " +
                    "pairedRows=$pairedRows3250 " +
                    "insidePx=${fmt13250(insideBandPx3250)} " +
                    "outsidePx=${fmt13250(outsideBandPx3250)} " +
                    "reason=$seedReason3250"
        )

        return SideArcCandidatesLocal3250(
            innerLeft = leftPts3250,
            innerRight = rightPts3250,
            y0 = y0,
            y1 = y1,
            seedY = seedRow3250.y,
            seedLeftX = seedRow3250.leftX,
            seedRightX = seedRow3250.rightX,
            seedReason = seedReason3250
        )
    }

    private fun buildGuidedSeedRow3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        yRef: Int,
        y0: Int,
        y1: Int,
        scannerGuideBuckets3250: ScannerGuideBuckets3250,
        insideBandPx3250: Float,
        outsideBandPx3250: Float,
        expectedGuideWidthPx3250: Float
    ): InnerSeedRow3250? {
        val yyRef3250 = yRef.coerceIn(y0, y1)

        val ys3250 = ArrayList<Int>()
        ys3250 += yyRef3250

        for (d3250 in 1..18) {
            val yu3250 = yyRef3250 - d3250
            val yd3250 = yyRef3250 + d3250

            if (yu3250 in y0..y1) ys3250 += yu3250
            if (yd3250 in y0..y1) ys3250 += yd3250
        }

        for (y3250 in ys3250.distinct()) {
            val guide3250 =
                radialGuideSectionAtY3250(
                    scannerGuideBuckets3250 = scannerGuideBuckets3250,
                    yPx3250 = y3250.toFloat(),
                    expectedWidthPx3250 = expectedGuideWidthPx3250
                ) ?: continue

            val leftX3250 =
                searchBestInnerGuidedByTangentBand3250(
                    edgesU8 = edgesU8,
                    dirU8 = dirU8,
                    maskU8 = maskU8,
                    vScoreU8 = vScoreU8,
                    w = w,
                    h = h,
                    y = y3250,
                    guideX3250 = guide3250.leftX3250,
                    sideSign = -1,
                    prevX3250 = guide3250.leftX3250.roundToInt(),
                    prevDxPerStep3250 = 0f,
                    rowsSinceLast3250 = 1,
                    acceptedCount3250 = 0,
                    missCount3250 = 0,
                    insideBandPx3250 = insideBandPx3250,
                    outsideBandPx3250 = outsideBandPx3250
                )

            val rightX3250 =
                searchBestInnerGuidedByTangentBand3250(
                    edgesU8 = edgesU8,
                    dirU8 = dirU8,
                    maskU8 = maskU8,
                    vScoreU8 = vScoreU8,
                    w = w,
                    h = h,
                    y = y3250,
                    guideX3250 = guide3250.rightX3250,
                    sideSign = +1,
                    prevX3250 = guide3250.rightX3250.roundToInt(),
                    prevDxPerStep3250 = 0f,
                    rowsSinceLast3250 = 1,
                    acceptedCount3250 = 0,
                    missCount3250 = 0,
                    insideBandPx3250 = insideBandPx3250,
                    outsideBandPx3250 = outsideBandPx3250
                )

            if (
                leftX3250 != null &&
                rightX3250 != null &&
                rightX3250 > leftX3250 &&
                rightX3250 - leftX3250 > 40
            ) {
                return InnerSeedRow3250(
                    y = y3250,
                    leftX = leftX3250,
                    rightX = rightX3250
                )
            }
        }

        return null
    }

    private fun traceGuidedSideFromSeed3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        seedX: Int,
        seedY: Int,
        sideSign: Int,
        y0: Int,
        y1: Int,
        stepY: Int,
        scannerGuideBuckets3250: ScannerGuideBuckets3250,
        insideBandPx3250: Float,
        outsideBandPx3250: Float,
        expectedGuideWidthPx3250: Float
    ): List<PointF> {
        val safeStep3250 = stepY.coerceAtLeast(1)

        val up3250 =
            traceGuidedHalf3250(
                edgesU8 = edgesU8,
                dirU8 = dirU8,
                maskU8 = maskU8,
                vScoreU8 = vScoreU8,
                w = w,
                h = h,
                startX = seedX,
                sideSign = sideSign,
                yStart = seedY - safeStep3250,
                yEndInclusive = y0,
                yStep = -safeStep3250,
                scannerGuideBuckets3250 = scannerGuideBuckets3250,
                insideBandPx3250 = insideBandPx3250,
                outsideBandPx3250 = outsideBandPx3250,
                expectedGuideWidthPx3250 = expectedGuideWidthPx3250
            )

        val down3250 =
            traceGuidedHalf3250(
                edgesU8 = edgesU8,
                dirU8 = dirU8,
                maskU8 = maskU8,
                vScoreU8 = vScoreU8,
                w = w,
                h = h,
                startX = seedX,
                sideSign = sideSign,
                yStart = seedY + safeStep3250,
                yEndInclusive = y1,
                yStep = +safeStep3250,
                scannerGuideBuckets3250 = scannerGuideBuckets3250,
                insideBandPx3250 = insideBandPx3250,
                outsideBandPx3250 = outsideBandPx3250,
                expectedGuideWidthPx3250 = expectedGuideWidthPx3250
            )

        val out3250 = ArrayList<PointF>(up3250.size + 1 + down3250.size)
        out3250.addAll(up3250.reversed())
        out3250.add(PointF(seedX.toFloat(), seedY.toFloat()))
        out3250.addAll(down3250)

        return out3250.sortedBy { it.y }
    }

    private fun traceGuidedHalf3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        startX: Int,
        sideSign: Int,
        yStart: Int,
        yEndInclusive: Int,
        yStep: Int,
        scannerGuideBuckets3250: ScannerGuideBuckets3250,
        insideBandPx3250: Float,
        outsideBandPx3250: Float,
        expectedGuideWidthPx3250: Float
    ): List<PointF> {
        val out3250 = ArrayList<PointF>()

        var prevX3250 = startX.coerceIn(0, w - 1)
        var prevDxPerStep3250 = 0f
        var missCount3250 = 0
        var acceptedCount3250 = 0

        val stepAbs3250 = abs(yStep).coerceAtLeast(1)
        val maxMissCount3250 = (8 / stepAbs3250).coerceAtLeast(3)

        var y3250 = yStart

        while (if (yStep > 0) y3250 <= yEndInclusive else y3250 >= yEndInclusive) {
            if (y3250 !in 0 until h) {
                y3250 += yStep
                continue
            }

            val guide3250 =
                radialGuideSectionAtY3250(
                    scannerGuideBuckets3250 = scannerGuideBuckets3250,
                    yPx3250 = y3250.toFloat(),
                    expectedWidthPx3250 = expectedGuideWidthPx3250
                )

            if (guide3250 == null) {
                missCount3250++
                if (missCount3250 > maxMissCount3250) break
                y3250 += yStep
                continue
            }

            val guideX3250 =
                if (sideSign < 0) guide3250.leftX3250 else guide3250.rightX3250

            val rowsSinceLast3250 = missCount3250 + 1

            val xFound3250 =
                searchBestInnerGuidedByTangentBand3250(
                    edgesU8 = edgesU8,
                    dirU8 = dirU8,
                    maskU8 = maskU8,
                    vScoreU8 = vScoreU8,
                    w = w,
                    h = h,
                    y = y3250,
                    guideX3250 = guideX3250,
                    sideSign = sideSign,
                    prevX3250 = prevX3250,
                    prevDxPerStep3250 = prevDxPerStep3250,
                    rowsSinceLast3250 = rowsSinceLast3250,
                    acceptedCount3250 = acceptedCount3250,
                    missCount3250 = missCount3250,
                    insideBandPx3250 = insideBandPx3250,
                    outsideBandPx3250 = outsideBandPx3250
                )

            if (xFound3250 != null) {
                val dxTotal3250 = xFound3250 - prevX3250
                val dxPerStepNow3250 =
                    dxTotal3250.toFloat() / rowsSinceLast3250.toFloat()

                out3250 += PointF(xFound3250.toFloat(), y3250.toFloat())

                prevDxPerStep3250 =
                    if (acceptedCount3250 < 2) {
                        dxPerStepNow3250
                    } else {
                        prevDxPerStep3250 * 0.75f + dxPerStepNow3250 * 0.25f
                    }.coerceIn(-5f, 5f)

                prevX3250 = xFound3250
                missCount3250 = 0
                acceptedCount3250++
            } else {
                missCount3250++
                if (missCount3250 > maxMissCount3250) break
            }

            y3250 += yStep
        }

        return out3250
    }

    private fun searchBestInnerGuidedByTangentBand3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        y: Int,
        guideX3250: Float,
        sideSign: Int,
        prevX3250: Int,
        prevDxPerStep3250: Float,
        rowsSinceLast3250: Int,
        acceptedCount3250: Int,
        missCount3250: Int,
        insideBandPx3250: Float,
        outsideBandPx3250: Float
    ): Int? {
        if (y !in 0 until h) return null
        if (!guideX3250.isFinite()) return null

        val insideDir3250 = if (sideSign < 0) +1 else -1

        val gx3250 = guideX3250.roundToInt().coerceIn(0, w - 1)

        val insideMax3250 = insideBandPx3250.roundToInt().coerceAtLeast(1)
        val outsideMax3250 = outsideBandPx3250.roundToInt().coerceAtLeast(1)

        val bandMin3250: Int
        val bandMax3250: Int

        if (sideSign < 0) {
            bandMin3250 = (gx3250 - outsideMax3250).coerceAtLeast(0)
            bandMax3250 = (gx3250 + insideMax3250).coerceAtMost(w - 1)
        } else {
            bandMin3250 = (gx3250 - insideMax3250).coerceAtLeast(0)
            bandMax3250 = (gx3250 + outsideMax3250).coerceAtMost(w - 1)
        }

        val predictedX3250 =
            (prevX3250 + prevDxPerStep3250 * rowsSinceLast3250.toFloat())
                .roundToInt()
                .coerceIn(0, w - 1)

        val tangentRadius3250 =
            when {
                acceptedCount3250 < 2 -> 6
                missCount3250 == 0 -> 4
                missCount3250 <= 2 -> 6
                else -> 8
            }

        val searchMin3250 =
            maxOf(bandMin3250, predictedX3250 - tangentRadius3250)
                .coerceAtLeast(0)

        val searchMax3250 =
            minOf(bandMax3250, predictedX3250 + tangentRadius3250)
                .coerceAtMost(w - 1)

        if (searchMax3250 < searchMin3250) return null

        var bestX3250: Int? = null
        var bestScore3250 = Float.NEGATIVE_INFINITY

        val bootstrap3250 = acceptedCount3250 < 2

        val maxDxPerStep3250 =
            when {
                bootstrap3250 -> 5f
                rowsSinceLast3250 <= 1 -> 3.5f
                else -> 6f
            }

        val maxDeltaDx3250 =
            when {
                bootstrap3250 -> 5f
                rowsSinceLast3250 <= 1 -> 2.2f
                else -> 3.5f
            }

        for (x3250 in searchMin3250..searchMax3250) {
            val idx3250 = y * w + x3250

            if (isMaskedPx3250(maskU8, idx3250)) continue
            if ((edgesU8[idx3250].toInt() and 0xFF) == 0) continue

            val support3250 =
                verticalSupportAt3250(
                    edgesU8 = edgesU8,
                    dirU8 = dirU8,
                    maskU8 = maskU8,
                    w = w,
                    h = h,
                    x = x3250,
                    y = y,
                    halfY = 2
                )

            if (support3250 < 2) continue

            val d3250 =
                if (dirU8 == null) DIR_DONT_CARE3250
                else dirU8[idx3250].toInt() and 0xFF

            if (!isVertEdgeDir3250(d3250)) continue

            val vScore3250 =
                if (vScoreU8 != null && vScoreU8.size == w * h) {
                    vScoreU8[idx3250].toInt() and 0xFF
                } else {
                    0
                }

            val dxTotal3250 = x3250 - prevX3250
            val dxPerStepNow3250 =
                dxTotal3250.toFloat() / rowsSinceLast3250.toFloat()

            val deltaDx3250 = abs(dxPerStepNow3250 - prevDxPerStep3250)

            val signFlip3250 =
                !bootstrap3250 &&
                        prevDxPerStep3250 != 0f &&
                        dxPerStepNow3250 != 0f &&
                        (prevDxPerStep3250 > 0f) != (dxPerStepNow3250 > 0f) &&
                        abs(dxPerStepNow3250) >= 2f

            if (abs(dxPerStepNow3250) > maxDxPerStep3250) continue
            if (deltaDx3250 > maxDeltaDx3250) continue
            if (signFlip3250) continue

            val distToPred3250 = abs(x3250 - predictedX3250).toFloat()
            val distToGuide3250 = abs(x3250 - guideX3250)

            val insideBias3250 =
                if ((x3250 - gx3250) * insideDir3250 >= 0) 55f else 0f

            val score3250 =
                support3250 * 120f +
                        vScore3250 * 2f +
                        insideBias3250 -
                        distToPred3250 * 80f -
                        distToGuide3250 * 45f -
                        deltaDx3250 * 130f -
                        abs(dxPerStepNow3250) * 20f

            if (score3250 > bestScore3250) {
                bestScore3250 = score3250
                bestX3250 = x3250
            }
        }

        return bestX3250
    }

    private fun computeExactWidthSamplesByY3250(
        left3250: List<PointF>,
        right3250: List<PointF>
    ): List<WidthSample3250> {
        if (left3250.isEmpty() || right3250.isEmpty()) return emptyList()

        val leftByY3250 = left3250
            .groupBy { it.y.roundToInt() }
            .mapValues { (_, pts3250) ->
                pts3250.minByOrNull { it.x } ?: pts3250.first()
            }

        val rightByY3250 = right3250
            .groupBy { it.y.roundToInt() }
            .mapValues { (_, pts3250) ->
                pts3250.maxByOrNull { it.x } ?: pts3250.first()
            }

        val ys3250 = leftByY3250.keys
            .intersect(rightByY3250.keys)
            .sorted()

        val out3250 = ArrayList<WidthSample3250>()

        for (y3250 in ys3250) {
            val l3250 = leftByY3250[y3250] ?: continue
            val r3250 = rightByY3250[y3250] ?: continue

            val width3250 = r3250.x - l3250.x

            if (width3250.isFinite() && width3250 > 30f) {
                out3250.add(
                    WidthSample3250(
                        y = y3250,
                        leftX = l3250.x,
                        rightX = r3250.x,
                        widthPx = width3250
                    )
                )
            }
        }

        return out3250
    }

    private fun coherentMaxWidthSample3250(
        samples3250: List<WidthSample3250>,
        yNeighborPx3250: Int = 6,
        widthTolPx3250: Float = 12f,
        minSupport3250: Int = 3
    ): WidthSample3250? {
        if (samples3250.isEmpty()) return null

        return samples3250
            .filter { s3250 ->
                samples3250.count { t3250 ->
                    abs(t3250.y - s3250.y) <= yNeighborPx3250 &&
                            abs(t3250.widthPx - s3250.widthPx) <= widthTolPx3250
                } >= minSupport3250
            }
            .maxByOrNull { it.widthPx }
    }

    private fun filSectionAtY3250(
        ptsMm3250: List<PointF>,
        yMm3250: Float
    ): FilSectionAtY3250? {
        if (!yMm3250.isFinite() || ptsMm3250.size < 3) return null

        val xs3250 = ArrayList<Float>()

        for (i3250 in ptsMm3250.indices) {
            val a3250 = ptsMm3250[i3250]
            val b3250 = ptsMm3250[(i3250 + 1) % ptsMm3250.size]

            val ay3250 = a3250.y
            val by3250 = b3250.y

            if (!ay3250.isFinite() || !by3250.isFinite()) continue
            if (abs(by3250 - ay3250) < 1e-4f) continue

            val minY3250 = minOf(ay3250, by3250)
            val maxY3250 = maxOf(ay3250, by3250)

            if (yMm3250 < minY3250 || yMm3250 > maxY3250) continue

            val t3250 = (yMm3250 - ay3250) / (by3250 - ay3250)
            if (t3250 < 0f || t3250 > 1f) continue

            val x3250 = a3250.x + t3250 * (b3250.x - a3250.x)
            if (x3250.isFinite()) xs3250 += x3250
        }

        if (xs3250.size < 2) return null

        xs3250.sort()

        val left3250 = xs3250.first()
        val right3250 = xs3250.last()
        val width3250 = right3250 - left3250

        if (!width3250.isFinite() || width3250 <= 1f) return null

        return FilSectionAtY3250(
            yMm3250 = yMm3250,
            leftMm3250 = left3250,
            rightMm3250 = right3250,
            centerMm3250 = (left3250 + right3250) * 0.5f,
            widthMm3250 = width3250
        )
    }

    private fun radialGuideSectionAtY3250(
        scannerGuideBuckets3250: ScannerGuideBuckets3250,
        yPx3250: Float,
        expectedWidthPx3250: Float
    ): RadialGuideSection3250? {
        if (!yPx3250.isFinite()) return null

        val hits3250 = ArrayList<GuideHitAtY3250>()

        fun collect3250(
            polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
            source3250: String
        ) {
            for (poly3250 in polys3250) {
                val pts3250 = poly3250.pointsLocal
                if (pts3250.size < 2) continue

                for (i3250 in 1 until pts3250.size) {
                    val a3250 = pts3250[i3250 - 1]
                    val b3250 = pts3250[i3250]

                    val ay3250 = a3250.y
                    val by3250 = b3250.y

                    if (!ay3250.isFinite() || !by3250.isFinite()) continue
                    if (abs(by3250 - ay3250) < 1e-4f) continue

                    val minY3250 = minOf(ay3250, by3250)
                    val maxY3250 = maxOf(ay3250, by3250)

                    if (yPx3250 < minY3250 || yPx3250 > maxY3250) continue

                    val t3250 = (yPx3250 - ay3250) / (by3250 - ay3250)
                    if (t3250 < 0f || t3250 > 1f) continue

                    val x3250 = a3250.x + t3250 * (b3250.x - a3250.x)
                    if (x3250.isFinite()) {
                        hits3250 += GuideHitAtY3250(
                            x3250 = x3250,
                            source3250 = source3250
                        )
                    }
                }
            }
        }

        val hasOfficial3250 =
            scannerGuideBuckets3250.officialInner3250.isNotEmpty() ||
                    scannerGuideBuckets3250.officialOuter3250.isNotEmpty() ||
                    scannerGuideBuckets3250.unclassified3250.isNotEmpty()

        when {
            hasOfficial3250 -> {
                collect3250(scannerGuideBuckets3250.officialInner3250, "INNER")
                collect3250(scannerGuideBuckets3250.officialOuter3250, "OUTER")
                collect3250(scannerGuideBuckets3250.unclassified3250, "UNCLASSIFIED")
            }

            scannerGuideBuckets3250.raw3250.isNotEmpty() -> {
                collect3250(scannerGuideBuckets3250.raw3250, "RAW")
            }

            else -> {
                collect3250(scannerGuideBuckets3250.legacy3250, "LEGACY")
            }
        }

        if (hits3250.size < 2) return null

        val uniqueHits3250 = ArrayList<GuideHitAtY3250>()

        for (hit3250 in hits3250.sortedBy { it.x3250 }) {
            val lastIdx3250 = uniqueHits3250.lastIndex
            if (
                lastIdx3250 >= 0 &&
                abs(uniqueHits3250[lastIdx3250].x3250 - hit3250.x3250) < 1.5f
            ) {
                val prev3250 = uniqueHits3250[lastIdx3250]
                if (sourcePenalty3250(hit3250.source3250) < sourcePenalty3250(prev3250.source3250)) {
                    uniqueHits3250[lastIdx3250] = hit3250
                }
            } else {
                uniqueHits3250 += hit3250
            }
        }

        if (uniqueHits3250.size < 2) return null

        val expectedUsable3250 =
            expectedWidthPx3250.isFinite() && expectedWidthPx3250 > 20f

        if (expectedUsable3250) {
            val minWidth3250 = max(20f, expectedWidthPx3250 * 0.70f)
            val maxWidth3250 = expectedWidthPx3250 * 1.30f

            var bestL3250: GuideHitAtY3250? = null
            var bestR3250: GuideHitAtY3250? = null
            var bestScore3250 = Float.POSITIVE_INFINITY

            for (i3250 in 0 until uniqueHits3250.size - 1) {
                for (j3250 in i3250 + 1 until uniqueHits3250.size) {
                    val l3250 = uniqueHits3250[i3250]
                    val r3250 = uniqueHits3250[j3250]

                    val width3250 = r3250.x3250 - l3250.x3250
                    if (!width3250.isFinite() || width3250 <= 10f) continue
                    if (width3250 < minWidth3250 || width3250 > maxWidth3250) continue

                    val score3250 =
                        abs(width3250 - expectedWidthPx3250) +
                                sourcePenalty3250(l3250.source3250) +
                                sourcePenalty3250(r3250.source3250)

                    if (score3250 < bestScore3250) {
                        bestScore3250 = score3250
                        bestL3250 = l3250
                        bestR3250 = r3250
                    }
                }
            }

            val l3250 = bestL3250 ?: return null
            val r3250 = bestR3250 ?: return null
            val width3250 = r3250.x3250 - l3250.x3250

            return RadialGuideSection3250(
                yPx3250 = yPx3250,
                leftX3250 = l3250.x3250,
                rightX3250 = r3250.x3250,
                centerX3250 = (l3250.x3250 + r3250.x3250) * 0.5f,
                widthPx3250 = width3250,
                leftSource3250 = l3250.source3250,
                rightSource3250 = r3250.source3250,
                candidateCount3250 = uniqueHits3250.size,
                score3250 = bestScore3250
            )
        }

        val l3250 = uniqueHits3250.first()
        val r3250 = uniqueHits3250.last()
        val width3250 = r3250.x3250 - l3250.x3250

        if (!width3250.isFinite() || width3250 <= 10f) return null

        return RadialGuideSection3250(
            yPx3250 = yPx3250,
            leftX3250 = l3250.x3250,
            rightX3250 = r3250.x3250,
            centerX3250 = (l3250.x3250 + r3250.x3250) * 0.5f,
            widthPx3250 = width3250,
            leftSource3250 = l3250.source3250,
            rightSource3250 = r3250.source3250,
            candidateCount3250 = uniqueHits3250.size,
            score3250 = Float.NaN
        )
    }

    private fun sourcePenalty3250(source3250: String): Float =
        when (source3250) {
            "INNER" -> 0f
            "UNCLASSIFIED" -> 10f
            "OUTER" -> 18f
            "LEGACY" -> 8f
            "RAW" -> 28f
            else -> 30f
        }

    private fun countScannerGuidePolys3250(
        buckets3250: ScannerGuideBuckets3250
    ): Int {
        val official3250 =
            buckets3250.officialInner3250.size +
                    buckets3250.officialOuter3250.size +
                    buckets3250.unclassified3250.size

        return when {
            official3250 > 0 -> official3250
            buckets3250.raw3250.isNotEmpty() -> buckets3250.raw3250.size
            else -> buckets3250.legacy3250.size
        }
    }

    private fun countScannerGuidePts3250(
        buckets3250: ScannerGuideBuckets3250
    ): Int {
        val officialPts3250 =
            buckets3250.officialInner3250.sumOf { it.pointsLocal.size } +
                    buckets3250.officialOuter3250.sumOf { it.pointsLocal.size } +
                    buckets3250.unclassified3250.sumOf { it.pointsLocal.size }

        return when {
            officialPts3250 > 0 -> officialPts3250
            buckets3250.raw3250.isNotEmpty() -> buckets3250.raw3250.sumOf { it.pointsLocal.size }
            else -> buckets3250.legacy3250.sumOf { it.pointsLocal.size }
        }
    }

    private fun verticalSupportAt3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        w: Int,
        h: Int,
        x: Int,
        y: Int,
        halfY: Int = 2
    ): Int {
        if (x !in 0 until w || y !in 0 until h) return 0

        var s3250 = 0
        val y03250 = (y - halfY).coerceIn(0, h - 1)
        val y13250 = (y + halfY).coerceIn(0, h - 1)

        for (yy3250 in y03250..y13250) {
            val idx3250 = yy3250 * w + x
            if (isMaskedPx3250(maskU8, idx3250)) continue
            if ((edgesU8[idx3250].toInt() and 0xFF) == 0) continue

            val d3250 =
                if (dirU8 == null) DIR_DONT_CARE3250
                else dirU8[idx3250].toInt() and 0xFF

            if (isVertEdgeDir3250(d3250)) s3250++
        }

        return s3250
    }

    private fun medianFloat3250(values3250: List<Float>): Float {
        val clean3250 = values3250.filter { it.isFinite() }.sorted()
        if (clean3250.isEmpty()) return Float.NaN

        val mid3250 = clean3250.size / 2

        return if (clean3250.size % 2 == 1) {
            clean3250[mid3250]
        } else {
            (clean3250[mid3250 - 1] + clean3250[mid3250]) * 0.5f
        }
    }

    private fun isMaskedPx3250(maskU8: ByteArray?, idx3250: Int): Boolean {
        if (maskU8 == null) return false
        if (idx3250 !in maskU8.indices) return false
        return (maskU8[idx3250].toInt() and 0xFF) != 0
    }

    private fun isVertEdgeDir3250(d3250: Int): Boolean {
        if (d3250 == DIR_DONT_CARE3250) return true
        return d3250 == 0 || d3250 == 1 || d3250 == 3
    }

    private fun fmt13250(v3250: Float): String =
        if (!v3250.isFinite()) "NaN" else String.format(Locale.US, "%.1f", v3250)

    private fun fmt33250(v3250: Float): String =
        if (!v3250.isFinite()) "NaN" else String.format(Locale.US, "%.3f", v3250)

    private fun fail3250(
        eye3250: String,
        reason3250: String
    ): Result3250 {
        return Result3250(
            valid3250 = false,
            eye3250 = eye3250,
            seedXInside3250 = -1,
            y0Scan3250 = -1,
            y1Scan3250 = -1,
            seedRowY3250 = -1,
            seedLeftX3250 = -1,
            seedRightX3250 = -1,
            seedReason3250 = reason3250,
            innerLeft3250 = emptyList(),
            innerRight3250 = emptyList(),
            widths3250 = emptyList(),
            widthMaxPx3250 = Float.NaN,
            widthMaxCenterX3250 = Float.NaN,
            arcCenterY3250 = Float.NaN,
            widthMaxY3250 = -1,
            pxPerMmSeed3250 = Float.NaN,
            confidence3250 = 0f,
            reason3250 = reason3250
        )
    }

    private fun dumpScanner3250(
        ctx3250: Context,
        eye3250: String,
        grayU83250: ByteArray,
        edgeU83250: ByteArray,
        maskU83250: ByteArray?,
        w: Int,
        h: Int,
        pupil3250: PointF,
        midlineX3250: Float,
        seedX3250: Int,
        result3250: Result3250,
        guideBuckets3250: ScannerGuideBuckets3250
    ) {
        try {
            val bmp3250 = createBitmap(w, h)
            val px3250 = IntArray(w * h)

            for (i3250 in 0 until w * h) {
                val g3250 = grayU83250[i3250].toInt() and 0xFF
                px3250[i3250] = Color.rgb(g3250, g3250, g3250)
            }

            bmp3250.setPixels(px3250, 0, w, 0, 0, w, h)

            val canvas3250 = Canvas(bmp3250)

            val pMask3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(70, 255, 0, 0)
                style = Paint.Style.FILL
            }

            val pEdge3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(105, 0, 255, 0)
                style = Paint.Style.FILL
                strokeWidth = 1f
            }

            val pBucketInner3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(95, 255, 90, 40)
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }

            val pBucketOuter3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(80, 255, 210, 0)
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
            }

            val pBucketUnclassified3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(85, 0, 220, 255)
                style = Paint.Style.STROKE
                strokeWidth = 1.4f
            }

            val pBucketRaw3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(55, 230, 230, 230)
                style = Paint.Style.STROKE
                strokeWidth = 1.0f
            }

            val pBucketLegacy3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(85, 255, 120, 120)
                style = Paint.Style.STROKE
                strokeWidth = 1.3f
            }

            val pLeft3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 0, 140, 255)
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }

            val pRight3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 255, 0, 220)
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }

            val pGuide3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(0, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }

            val pSeed3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 180, 0)
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }

            val pSeedRow3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 230, 0)
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }

            val pBox3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(180, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }

            val pText3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                style = Paint.Style.FILL
            }

            val nasalPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.CYAN
                strokeWidth = 3f
                style = Paint.Style.STROKE
            }

            val temporalPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.MAGENTA
                strokeWidth = 3f
                style = Paint.Style.STROKE
            }

            val topPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.YELLOW
                strokeWidth = 3f
                style = Paint.Style.STROKE
            }

            val bottomPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GREEN
                strokeWidth = 3f
                style = Paint.Style.STROKE
            }

            val labelPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                strokeWidth = 2f
                style = Paint.Style.FILL
            }

            if (maskU83250 != null && maskU83250.size == w * h) {
                for (y3250 in 0 until h) {
                    val row3250 = y3250 * w
                    for (x3250 in 0 until w) {
                        val i3250 = row3250 + x3250
                        if ((maskU83250[i3250].toInt() and 0xFF) != 0) {
                            canvas3250.drawPoint(x3250.toFloat(), y3250.toFloat(), pMask3250)
                        }
                    }
                }
            }

            if (edgeU83250.size == w * h) {
                for (y3250 in 0 until h) {
                    val row3250 = y3250 * w
                    for (x3250 in 0 until w) {
                        val i3250 = row3250 + x3250
                        if ((edgeU83250[i3250].toInt() and 0xFF) != 0) {
                            canvas3250.drawPoint(x3250.toFloat(), y3250.toFloat(), pEdge3250)
                        }
                    }
                }
            }

            drawScannerGuideBuckets3250(
                canvas3250 = canvas3250,
                buckets3250 = guideBuckets3250,
                pInner3250 = pBucketInner3250,
                pOuter3250 = pBucketOuter3250,
                pUnclassified3250 = pBucketUnclassified3250,
                pRaw3250 = pBucketRaw3250,
                pLegacy3250 = pBucketLegacy3250
            )

            if (result3250.y0Scan3250 >= 0 && result3250.y1Scan3250 >= 0) {
                canvas3250.drawRect(
                    0f,
                    result3250.y0Scan3250.toFloat(),
                    (w - 1).toFloat(),
                    result3250.y1Scan3250.toFloat(),
                    pBox3250
                )
            }

            canvas3250.drawLine(midlineX3250, 0f, midlineX3250, h.toFloat(), pGuide3250)
            canvas3250.drawLine(seedX3250.toFloat(), 0f, seedX3250.toFloat(), h.toFloat(), pSeed3250)

            if (result3250.seedRowY3250 >= 0) {
                val sy3250 = result3250.seedRowY3250.toFloat()
                canvas3250.drawLine(0f, sy3250, w.toFloat(), sy3250, pSeedRow3250)

                if (result3250.seedLeftX3250 >= 0) {
                    canvas3250.drawCircle(result3250.seedLeftX3250.toFloat(), sy3250, 7f, pSeedRow3250)
                }

                if (result3250.seedRightX3250 >= 0) {
                    canvas3250.drawCircle(result3250.seedRightX3250.toFloat(), sy3250, 7f, pSeedRow3250)
                }
            }

            canvas3250.drawCircle(pupil3250.x, pupil3250.y, 6f, pGuide3250)
            canvas3250.drawLine(pupil3250.x - 10f, pupil3250.y, pupil3250.x + 10f, pupil3250.y, pGuide3250)
            canvas3250.drawLine(pupil3250.x, pupil3250.y - 10f, pupil3250.x, pupil3250.y + 10f, pGuide3250)

            drawPolyline3250(canvas3250, result3250.innerLeft3250, pLeft3250)
            drawPolyline3250(canvas3250, result3250.innerRight3250, pRight3250)

            // No se dibujan todas las líneas de ancho por fila:
            // generaban una mancha amarilla que tapaba la evidencia.
            // El ancho aceptado se muestra sólo como XLINE si fue validado.
            result3250.selectedXLine3250?.let { xLine3250 ->
                canvas3250.drawLine(
                    xLine3250.temporalX3250,
                    xLine3250.yPx3250,
                    xLine3250.nasalX3250,
                    xLine3250.yPx3250,
                    nasalPaint3250
                )

                drawCross3250(
                    canvas3250 = canvas3250,
                    x3250 = xLine3250.nasalX3250,
                    y3250 = xLine3250.yPx3250,
                    paint3250 = nasalPaint3250
                )

                canvas3250.drawText(
                    "NASAL_X",
                    xLine3250.nasalX3250 + 8f,
                    xLine3250.yPx3250 - 8f,
                    labelPaint3250
                )

                drawCross3250(
                    canvas3250 = canvas3250,
                    x3250 = xLine3250.temporalX3250,
                    y3250 = xLine3250.yPx3250,
                    paint3250 = temporalPaint3250
                )

                canvas3250.drawText(
                    "TEMP_X",
                    xLine3250.temporalX3250 + 8f,
                    xLine3250.yPx3250 + 18f,
                    labelPaint3250
                )

                canvas3250.drawText(
                    "XLINE ${result3250.selectedXLineSource3250}",
                    xLine3250.centerX3250 + 8f,
                    xLine3250.yPx3250 - 24f,
                    labelPaint3250
                )
            }

            val yMarkerX3250 =
                result3250.selectedXLine3250?.centerX3250
                    ?: result3250.widthMaxCenterX3250

            val topY3250 = result3250.cirTopLimitY3250

            if (topY3250.isFinite() && topY3250 >= 0f && topY3250 < h.toFloat() && yMarkerX3250.isFinite()) {
                canvas3250.drawLine(0f, topY3250, w.toFloat(), topY3250, topPaint3250)
                drawCross3250(canvas3250, yMarkerX3250, topY3250, topPaint3250)
                canvas3250.drawText("TOP_Y", yMarkerX3250 + 8f, topY3250 - 8f, labelPaint3250)
            }

            val bottomY3250 = result3250.cirBottomLimitY3250

            if (bottomY3250.isFinite() && bottomY3250 >= 0f && bottomY3250 < h.toFloat() && yMarkerX3250.isFinite()) {
                canvas3250.drawLine(0f, bottomY3250, w.toFloat(), bottomY3250, bottomPaint3250)
                drawCross3250(canvas3250, yMarkerX3250, bottomY3250, bottomPaint3250)
                canvas3250.drawText("BOTTOM_Y", yMarkerX3250 + 8f, bottomY3250 + 18f, labelPaint3250)
            }

            canvas3250.drawText(
                "GUIDE inner=${guideBuckets3250.officialInner3250.size} " +
                        "outer=${guideBuckets3250.officialOuter3250.size} " +
                        "unk=${guideBuckets3250.unclassified3250.size} " +
                        "raw=${guideBuckets3250.raw3250.size} " +
                        "legacy=${guideBuckets3250.legacy3250.size}",
                12f,
                48f,
                pText3250
            )

            canvas3250.drawText(
                "SEED_LATERAL[$eye3250] valid=${result3250.valid3250} " +
                        "MAX=${fmt13250(result3250.widthMaxPx3250)} " +
                        "maxY=${result3250.widthMaxY3250} " +
                        "pxmm=${fmt33250(result3250.pxPerMmSeed3250)} " +
                        "pts=${result3250.innerLeft3250.size}/${result3250.innerRight3250.size} " +
                        "seed=${result3250.seedReason3250}",
                12f,
                24f,
                pText3250
            )

            saveBitmapToPictures3250(
                ctx3250 = ctx3250,
                bmp3250 = bmp3250,
                name3250 = "SEED_LATERAL_SCANNER3250_${eye3250}.png"
            )

            bmp3250.recycle()
        } catch (t3250: Throwable) {
            Log.e(TAG, "SEED_LATERAL_SCANNER_DUMP3250[$eye3250] failed", t3250)
        }
    }

    private fun drawScannerGuideBuckets3250(
        canvas3250: Canvas,
        buckets3250: ScannerGuideBuckets3250,
        pInner3250: Paint,
        pOuter3250: Paint,
        pUnclassified3250: Paint,
        pRaw3250: Paint,
        pLegacy3250: Paint
    ) {
        val hasOfficial3250 =
            buckets3250.officialInner3250.isNotEmpty() ||
                    buckets3250.officialOuter3250.isNotEmpty() ||
                    buckets3250.unclassified3250.isNotEmpty()

        if (hasOfficial3250) {
            for (poly3250 in buckets3250.unclassified3250) {
                drawPolyline3250(canvas3250, poly3250.pointsLocal, pUnclassified3250)
            }

            for (poly3250 in buckets3250.officialOuter3250) {
                drawPolyline3250(canvas3250, poly3250.pointsLocal, pOuter3250)
            }

            for (poly3250 in buckets3250.officialInner3250) {
                drawPolyline3250(canvas3250, poly3250.pointsLocal, pInner3250)
            }
            return
        }

        if (buckets3250.raw3250.isNotEmpty()) {
            for (poly3250 in buckets3250.raw3250) {
                drawPolyline3250(canvas3250, poly3250.pointsLocal, pRaw3250)
            }
            return
        }

        for (poly3250 in buckets3250.legacy3250) {
            drawPolyline3250(canvas3250, poly3250.pointsLocal, pLegacy3250)
        }
    }

    private fun drawPolyline3250(
        canvas3250: Canvas,
        pts3250: List<PointF>,
        paint3250: Paint
    ) {
        if (pts3250.size < 2) return
        for (i3250 in 1 until pts3250.size) {
            val a3250 = pts3250[i3250 - 1]
            val b3250 = pts3250[i3250]
            canvas3250.drawLine(a3250.x, a3250.y, b3250.x, b3250.y, paint3250)
        }
    }

    private fun drawCross3250(
        canvas3250: Canvas,
        x3250: Float,
        y3250: Float,
        paint3250: Paint,
        r3250: Float = 7f
    ) {
        if (!x3250.isFinite() || !y3250.isFinite()) return

        canvas3250.drawLine(x3250 - r3250, y3250, x3250 + r3250, y3250, paint3250)
        canvas3250.drawLine(x3250, y3250 - r3250, x3250, y3250 + r3250, paint3250)
        canvas3250.drawCircle(x3250, y3250, r3250 * 0.65f, paint3250)
    }

    private fun saveBitmapToPictures3250(
        ctx3250: Context,
        bmp3250: Bitmap,
        name3250: String
    ) {
        val resolver3250 = ctx3250.contentResolver
        val values3250 = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name3250)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/medirDNP")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri3250 = resolver3250.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values3250
        ) ?: return

        resolver3250.openOutputStream(uri3250)?.use { out3250 ->
            bmp3250.compress(Bitmap.CompressFormat.PNG, 100, out3250)
        }

        values3250.clear()
        values3250.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver3250.update(uri3250, values3250, null, null)

        Log.d(TAG, "SEED_LATERAL_SCANNER_DUMP3250 saved=$uri3250 name=$name3250")
    }
}
