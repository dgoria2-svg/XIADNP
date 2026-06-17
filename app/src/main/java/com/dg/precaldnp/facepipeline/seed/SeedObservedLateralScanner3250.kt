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
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

object SeedObservedLateralScanner3250 {

    private const val TAG = "SeedObservedLateralScanner3250"

    private const val EDGE_ON3250 = 1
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
        val yReason3250: String = "no_bottom_observed"
    )

    private data class InnerWallsResult3250(
        val a: Int,
        val b: Int,
        val hitsL: Int,
        val hitsR: Int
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
    fun run3250(
        eye3250: String,
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        pupilLocal3250: PointF,
        midlineXLocal3250: Float,
        pxPerMmGuess3250: Float,
        hboxInnerMm3250: Float,
        vboxInnerMm3250: Float,
        filAxisToHboxDyMm3250: Float = Float.NaN,
        ctx3250: Context? = null,
        grayRoiU83250: ByteArray? = null,
        dump3250: Boolean = false
    ): Result3250 {
        if (w <= 0 || h <= 0 || edgesU8.size != w * h) {
            return fail3250(eye3250, "bad_input_size")
        }

        if (!pxPerMmGuess3250.isFinite() || pxPerMmGuess3250 <= 0f) {
            return fail3250(eye3250, "bad_pxmm_guess")
        }

        if (!hboxInnerMm3250.isFinite() || hboxInnerMm3250 <= 1f) {
            return fail3250(eye3250, "bad_hbox")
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
        val gapPx3250 = max(18f, 0.10f * expWpxGuess3250)

        val midX3250 = midlineXLocal3250.coerceIn(0f, (w - 1).toFloat())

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
                    "mode=PUPIL_Y_ONLY " +
                    "pupilY=$pupilY3250 " +
                    "vboxPxGuess=$vboxPxGuess3250 " +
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
                seedXInside = seedXInside3250,
                yRef = yRef3250,
                yReachUpPx = yReachUp3250,
                yReachDownPx = yReachDown3250,
                stepY = 1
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

            val maxSampleRaw3250 =
                widthSamplesForHbox3250.maxByOrNull { it.widthPx }

            val maxSample3250 =
                coherentSample3250 ?: maxSampleRaw3250

            val selectedXLineSource3250 =
                when {
                    coherentSample3250 != null -> "FIL_HBOX_EXPECTED_COHERENT_MAX"
                    maxSampleRaw3250 != null -> "FIL_HBOX_EXPECTED_RAW_FALLBACK"
                    expectedHboxY3250.isFinite() -> "NO_FIL_HBOX_EXPECTED_MATCH"
                    else -> "NONE"
                }
            val widthMaxPx3250 =
                maxSample3250?.widthPx ?: Float.NaN

            val widthMaxCenterX3250 =
                if (maxSample3250 != null) {
                    (maxSample3250.leftX + maxSample3250.rightX) * 0.5f
                } else {
                    Float.NaN
                }

            val selectedXLine3250 =
                if (
                    maxSample3250 != null &&
                    selectedXLineSource3250 != "NONE" &&
                    widthMaxPx3250.isFinite() &&
                    widthMaxPx3250 > 20f &&
                    widthMaxCenterX3250.isFinite()
                ) {
                    val leftX3250 = maxSample3250.leftX
                    val rightX3250 = maxSample3250.rightX
                    val yPx3250 = maxSample3250.y.toFloat()

                    val nasalX3250: Float
                    val temporalX3250: Float

                    if (sideSign3250 < 0f) {
                        // Ojo a la izquierda del midline.
                        // Nasal mira hacia el midline: derecha.
                        nasalX3250 = rightX3250
                        temporalX3250 = leftX3250
                    } else {
                        // Ojo a la derecha del midline.
                        // Nasal mira hacia el midline: izquierda.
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

            val cirTopLimitY3250 =
                cirTopLimitYRaw3250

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
                        "max=${fmt13250(widthMaxPx3250)} " +
                        "maxY=${maxSample3250?.y ?: -1} " +
                        "maxL=${fmt13250(maxSample3250?.leftX ?: Float.NaN)} " +
                        "maxR=${fmt13250(maxSample3250?.rightX ?: Float.NaN)} " +
                        "centerX=${fmt13250(widthMaxCenterX3250)} " +
                        "arcCenterY=${fmt13250(arcCenterY3250)} " +
                        "maxRaw=${fmt13250(maxSampleRaw3250?.widthPx ?: Float.NaN)} " +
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
                        (!expectedHboxY3250.isFinite() || maxSample3250 != null)

            val conf3250 =
                if (valid3250) {
                    1f
                } else {
                    0f
                }

            val reason3250 = when {
                valid3250 -> "ok_width_max"
                candidate3250.seedReason != "seed_row_ok" -> candidate3250.seedReason
                candidate3250.innerLeft.isEmpty() && candidate3250.innerRight.isEmpty() -> "trace_no_laterals"
                candidate3250.innerLeft.isEmpty() -> "trace_no_left"
                candidate3250.innerRight.isEmpty() -> "trace_no_right"
                widths3250.size < 8 -> "insufficient_exact_width_pairs"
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
                pxPerMmSeed3250 = pxmm3250,
                widthMaxCenterX3250 = widthMaxCenterX3250,
                arcCenterY3250 = arcCenterY3250,
                confidence3250 = conf3250,
                reason3250 = reason3250,
                cirBottomLimitYRaw3250 = cirBottomLimitYRaw3250,
                cirTopLimitYRaw3250 = cirTopLimitYRaw3250,
                cirBottomLimitY3250 = cirBottomLimitY3250,
                cirTopLimitY3250 = cirTopLimitY3250,
                yAuthority3250 = yAuthority3250,
                yReason3250 = yReason3250
            )
            val bestNow3250 = best3250
            val resultHasSeed3250 = result3250.seedLeftX3250 >= 0 && result3250.seedRightX3250 >= 0
            val bestHasSeed3250 = bestNow3250?.let { it.seedLeftX3250 >= 0 && it.seedRightX3250 >= 0 } ?: false

            if (bestNow3250 == null ||
                result3250.confidence3250 > bestNow3250.confidence3250 ||
                (result3250.confidence3250 == bestNow3250.confidence3250 && resultHasSeed3250 && !bestHasSeed3250)
            ) {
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
                midlineX3250 = midlineXLocal3250,
                seedX3250 = seedXInside3250,
                result3250 = out3250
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
        seedXInside: Int,
        yRef: Int,
        yReachUpPx: Int,
        yReachDownPx: Int,
        stepY: Int
    ): SideArcCandidatesLocal3250 {
        val y0Inner = (yRef - yReachUpPx).coerceIn(0, h - 1)
        val y1Inner = (yRef + yReachDownPx).coerceIn(0, h - 1)

        if (y1Inner <= y0Inner) {
            return SideArcCandidatesLocal3250(
                innerLeft = emptyList(),
                innerRight = emptyList(),
                y0 = y0Inner,
                y1 = y1Inner,
                seedReason = "bad_y_window"
            )
        }

        val seedRow = buildInnerSeedRow3250(
            edgesU8 = edgesU8,
            dirU8 = dirU8,
            maskU8 = maskU8,
            vScoreU8 = vScoreU8,
            w = w,
            h = h,
            seedXInside = seedXInside,
            yRef = yRef.coerceIn(y0Inner, y1Inner),
            minDist = 4,
            maxDist = ((w * 0.42f).roundToInt()).coerceAtLeast(24),
            bandHalf = 3
        ) ?: return SideArcCandidatesLocal3250(
            innerLeft = emptyList(),
            innerRight = emptyList(),
            y0 = y0Inner,
            y1 = y1Inner,
            seedY = yRef.coerceIn(y0Inner, y1Inner),
            seedReason = "no_seed_row"
        )

        val innerLeftRaw = traceInnerPolylineFromSeedRow3250(
            edgesU8 = edgesU8,
            dirU8 = dirU8,
            maskU8 = maskU8,
            vScoreU8 = vScoreU8,
            w = w,
            h = h,
            seedX = seedRow.leftX,
            seedY = seedRow.y,
            centerInsideSeedX = seedXInside,
            sideSign = -1,
            y0 = y0Inner,
            y1 = y1Inner,
            stepY = stepY
        )

        val innerRightRaw = traceInnerPolylineFromSeedRow3250(
            edgesU8 = edgesU8,
            dirU8 = dirU8,
            maskU8 = maskU8,
            vScoreU8 = vScoreU8,
            w = w,
            h = h,
            seedX = seedRow.rightX,
            seedY = seedRow.y,
            centerInsideSeedX = seedXInside,
            sideSign = +1,
            y0 = y0Inner,
            y1 = y1Inner,
            stepY = stepY
        )

        Log.d(
            TAG,
            "SEED_LATERAL_OLD_TRACE3250 " +
                    "seedY=${seedRow.y} seedL=${seedRow.leftX} seedR=${seedRow.rightX} " +
                    "y0=$y0Inner y1=$y1Inner stepY=$stepY " +
                    "rawL=${innerLeftRaw.size} rawR=${innerRightRaw.size} " +
                    "firstL=${innerLeftRaw.firstOrNull()} lastL=${innerLeftRaw.lastOrNull()} " +
                    "firstR=${innerRightRaw.firstOrNull()} lastR=${innerRightRaw.lastOrNull()}"
        )

        // Primera corrida: crudo. No filtrar todavía.
        val innerLeft = innerLeftRaw
        val innerRight = innerRightRaw

        return SideArcCandidatesLocal3250(
            innerLeft = innerLeft,
            innerRight = innerRight,
            y0 = y0Inner,
            y1 = y1Inner,
            seedY = seedRow.y,
            seedLeftX = seedRow.leftX,
            seedRightX = seedRow.rightX,
            seedReason = "seed_row_ok"
        )
    }
    private fun searchNearestEdgeAroundX3250(
        edgesU8: ByteArray,
        maskU8: ByteArray?,
        w: Int,
        h: Int,
        xRef: Int,
        y: Int,
        radiusPx: Int
    ): Int? {
        if (y !in 0 until h) return null

        val yBand3250 = 3

        val x0 = (xRef - radiusPx).coerceAtLeast(0)
        val x1 = (xRef + radiusPx).coerceAtMost(w - 1)

        val y0 = (y - yBand3250).coerceAtLeast(0)
        val y1 = (y + yBand3250).coerceAtMost(h - 1)

        var bestX3250: Int? = null
        var bestScore3250 = Float.POSITIVE_INFINITY

        var yy3250 = y0
        while (yy3250 <= y1) {
            var x3250 = x0
            while (x3250 <= x1) {
                val idx3250 = yy3250 * w + x3250

                val edgeOn3250 = (edgesU8[idx3250].toInt() and 0xFF) > 0
                val masked3250 = maskU8 != null && ((maskU8[idx3250].toInt() and 0xFF) > 0)

                if (edgeOn3250 && !masked3250) {
                    val dx3250 = abs(x3250 - xRef).toFloat()
                    val dy3250 = abs(yy3250 - y).toFloat()

                    // Priorizo seguir X anterior; Y band sólo salva huecos/inclinación.
                    val score3250 = dx3250 + dy3250 * 2.0f

                    if (score3250 < bestScore3250) {
                        bestScore3250 = score3250
                        bestX3250 = x3250
                    }
                }

                x3250++
            }
            yy3250++
        }

        return bestX3250
    }
    private fun buildInnerSeedRow3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        seedXInside: Int,
        yRef: Int,
        minDist: Int,
        maxDist: Int,
        bandHalf: Int
    ): InnerSeedRow3250? {
        val pair = findInnerWallsAtY3250(
            edgesU8 = edgesU8,
            dirU8 = dirU8,
            maskU8 = maskU8,
            vScoreU8 = vScoreU8,
            w = w,
            h = h,
            seedX = seedXInside,
            yRef = yRef,
            bandHalf = bandHalf,
            minDist = minDist,
            maxDist = maxDist
        ) ?: return null

        return InnerSeedRow3250(
            y = yRef.coerceIn(0, h - 1),
            leftX = pair.a,
            rightX = pair.b
        )
    }

    private fun findInnerWallsAtY3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        seedX: Int,
        yRef: Int,
        bandHalf: Int,
        minDist: Int,
        maxDist: Int
    ): InnerWallsResult3250? {
        val ys = ArrayList<Int>(2 * bandHalf + 1)
        for (dy in -bandHalf..bandHalf) {
            ys.add((yRef + dy).coerceIn(0, h - 1))
        }

        val leftHits = ArrayList<Int>()
        val rightHits = ArrayList<Int>()

        val innerMinStep = minDist.coerceAtLeast(1)
        val minSupportInner = 2
        val firstHitWindowPx = 6

        fun isValidInnerAt(x: Int, y: Int): Boolean {
            if (x !in 0 until w || y !in 0 until h) return false

            val idx = y * w + x
            if (isMaskedPx3250(maskU8, idx)) return false
            if ((edgesU8[idx].toInt() and 0xFF) == 0) return false

            val support = verticalSupportAt3250(
                edgesU8 = edgesU8,
                dirU8 = dirU8,
                maskU8 = maskU8,
                w = w,
                h = h,
                x = x,
                y = y,
                halfY = 2
            )
            if (support < minSupportInner) return false

            val d = if (dirU8 == null) DIR_DONT_CARE3250 else (dirU8[idx].toInt() and 0xFF)
            return isVertEdgeDir3250(d)
        }

        fun scanInner(dx: Int, y: Int): Int? {
            val xStart = seedX.coerceIn(0, w - 1)

            var firstHitStep = -1
            var bestX = -1
            var bestScore = Int.MIN_VALUE

            for (step in innerMinStep..maxDist) {
                val x = xStart + dx * step
                if (x !in 0 until w) break

                val idx = y * w + x

                if (isMaskedPx3250(maskU8, idx)) {
                    if (firstHitStep >= 0 && step - firstHitStep > firstHitWindowPx) break
                    continue
                }

                if ((edgesU8[idx].toInt() and 0xFF) == 0) {
                    if (firstHitStep >= 0 && step - firstHitStep > firstHitWindowPx) break
                    continue
                }

                val support = verticalSupportAt3250(
                    edgesU8 = edgesU8,
                    dirU8 = dirU8,
                    maskU8 = maskU8,
                    w = w,
                    h = h,
                    x = x,
                    y = y,
                    halfY = 2
                )

                if (support < minSupportInner) {
                    if (firstHitStep >= 0 && step - firstHitStep > firstHitWindowPx) break
                    continue
                }

                val d = if (dirU8 == null) DIR_DONT_CARE3250 else (dirU8[idx].toInt() and 0xFF)
                if (!isVertEdgeDir3250(d)) {
                    if (firstHitStep >= 0 && step - firstHitStep > firstHitWindowPx) break
                    continue
                }

                if (firstHitStep < 0) firstHitStep = step

                val vScore = if (vScoreU8 != null && vScoreU8.size == w * h) {
                    vScoreU8[idx].toInt() and 0xFF
                } else {
                    0
                }

                val dist = abs(x - xStart)

                val score =
                    support * 100 +
                            vScore * 2 -
                            dist * 4

                if (score > bestScore) {
                    bestScore = score
                    bestX = x
                }

                if (step - firstHitStep >= firstHitWindowPx) break
            }

            return bestX.takeIf { it >= 0 }
        }

        fun countSupportHitsAtX(x: Int): Int {
            var hits = 0
            val y0h = (yRef - bandHalf).coerceIn(0, h - 1)
            val y1h = (yRef + bandHalf).coerceIn(0, h - 1)

            for (yy in y0h..y1h) {
                if (isValidInnerAt(x, yy)) hits++
            }

            return hits
        }

        for (y in ys) {
            scanInner(dx = -1, y = y)?.let { leftHits.add(it) }
            scanInner(dx = +1, y = y)?.let { rightHits.add(it) }
        }

        if (leftHits.isEmpty() || rightHits.isEmpty()) return null

        val left = medianInt3250(leftHits)
        val right = medianInt3250(rightHits)

        if (left >= right) return null
        if (abs(right - left) < 40) return null

        return InnerWallsResult3250(
            a = left,
            b = right,
            hitsL = countSupportHitsAtX(left),
            hitsR = countSupportHitsAtX(right)
        )
    }

    private fun traceInnerPolylineFromSeedRow3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        seedX: Int,
        seedY: Int,
        centerInsideSeedX: Int,
        sideSign: Int,
        y0: Int,
        y1: Int,
        stepY: Int
    ): List<PointF> {
        val up = traceInnerHalf3250(
            edgesU8 = edgesU8,
            dirU8 = dirU8,
            maskU8 = maskU8,
            vScoreU8 = vScoreU8,
            w = w,
            h = h,
            startX = seedX,
            centerInsideSeedX = centerInsideSeedX,
            sideSign = sideSign,
            yStart = seedY - stepY,
            yEndInclusive = y0,
            yStep = -stepY
        )

        val down = traceInnerHalf3250(
            edgesU8 = edgesU8,
            dirU8 = dirU8,
            maskU8 = maskU8,
            vScoreU8 = vScoreU8,
            w = w,
            h = h,
            startX = seedX,
            centerInsideSeedX = centerInsideSeedX,
            sideSign = sideSign,
            yStart = seedY + stepY,
            yEndInclusive = y1,
            yStep = +stepY
        )

        val out = ArrayList<PointF>(up.size + 1 + down.size)
        out.addAll(up.reversed())
        out.add(PointF(seedX.toFloat(), seedY.toFloat()))
        out.addAll(down)

        return out.sortedBy { it.y }
    }

    private fun traceInnerHalf3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        startX: Int,
        centerInsideSeedX: Int,
        sideSign: Int,
        yStart: Int,
        yEndInclusive: Int,
        yStep: Int
    ): List<PointF> {
        val out = ArrayList<PointF>()

        var prevX = startX.coerceIn(0, w - 1)

        // Tangente del arco: cuánto cambia X por cada paso en Y.
        var prevDxPerStep = 0f

        var missCount = 0
        var acceptedCount = 0

        val stepAbs = abs(yStep).coerceAtLeast(1)
        val maxMissCount = (14 / stepAbs).coerceAtLeast(4)

        var y = yStart

        while (if (yStep > 0) y <= yEndInclusive else y >= yEndInclusive) {
            if (y !in 0 until h) {
                y += yStep
                continue
            }

            val rowsSinceLast = missCount + 1

            val expectedX =
                (prevX + prevDxPerStep * rowsSinceLast.toFloat())
                    .roundToInt()
                    .coerceIn(0, w - 1)

            val radius =
                when {
                    missCount == 0 -> 6
                    missCount <= 3 -> 10
                    else -> 16
                }
            val xFound = searchBestInnerByTangent3250(
                edgesU8 = edgesU8,
                dirU8 = dirU8,
                maskU8 = maskU8,
                vScoreU8 = vScoreU8,
                w = w,
                h = h,
                y = y,
                expectedX = expectedX,
                prevX = prevX,
                prevDxPerStep = prevDxPerStep,
                rowsSinceLast = rowsSinceLast,
                acceptedCount = acceptedCount,
                centerInsideSeedX = centerInsideSeedX,
                sideSign = sideSign,
                searchRadiusPx = radius
            )

            if (xFound != null) {
                val dxTotal = xFound - prevX
                val dxPerStepNow = dxTotal.toFloat() / rowsSinceLast.toFloat()

                out.add(PointF(xFound.toFloat(), y.toFloat()))

                prevDxPerStep =
                    if (acceptedCount < 2) {
                        dxPerStepNow
                    } else {
                        prevDxPerStep * 0.75f + dxPerStepNow * 0.25f
                    }.coerceIn(-6f, 6f)

                prevX = xFound
                missCount = 0
                acceptedCount++
            } else {
                missCount++
                if (missCount > maxMissCount) break
            }

            y += yStep
        }

        return out
    }
    private fun searchBestInnerByTangent3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        y: Int,
        expectedX: Int,
        prevX: Int,
        prevDxPerStep: Float,
        rowsSinceLast: Int,
        acceptedCount: Int,
        centerInsideSeedX: Int,
        sideSign: Int,
        searchRadiusPx: Int
    ): Int? {
        if (y !in 0 until h) return null

        fun onCorrectSide(x: Int): Boolean {
            return if (sideSign < 0) {
                x < centerInsideSeedX
            } else {
                x > centerInsideSeedX
            }
        }

        fun evidenceScoreAt(x: Int): Int? {
            if (x !in 0 until w) return null
            if (!onCorrectSide(x)) return null

            val idx = y * w + x

            if (isMaskedPx3250(maskU8, idx)) return null
            if ((edgesU8[idx].toInt() and 0xFF) == 0) return null

            val support = verticalSupportAt3250(
                edgesU8 = edgesU8,
                dirU8 = dirU8,
                maskU8 = maskU8,
                w = w,
                h = h,
                x = x,
                y = y,
                halfY = 2
            )

            if (support < 2) return null

            val dirBonus =
                if (dirU8 != null) {
                    val d = dirU8[idx].toInt() and 0xFF
                    if (!isVertEdgeDir3250(d)) return null
                    100
                } else {
                    0
                }

            val vScore =
                if (vScoreU8 != null && vScoreU8.size == w * h) {
                    vScoreU8[idx].toInt() and 0xFF
                } else {
                    0
                }

            return support * 100 + dirBonus + vScore * 2
        }

        var bestX: Int? = null
        var bestScore = Float.NEGATIVE_INFINITY

        val x0 = (expectedX - searchRadiusPx).coerceAtLeast(0)
        val x1 = (expectedX + searchRadiusPx).coerceAtMost(w - 1)

        val bootstrap = acceptedCount < 2

        val maxDxPerStep =
            when {
                bootstrap -> 6f
                rowsSinceLast <= 1 -> 4f
                else -> 8f
            }

        val maxDeltaDx =
            when {
                bootstrap -> 6f
                rowsSinceLast <= 1 -> 2.5f
                else -> 4.0f
            }

        for (x in x0..x1) {
            val evidence = evidenceScoreAt(x) ?: continue

            val dxTotal = x - prevX
            val dxPerStepNow = dxTotal.toFloat() / rowsSinceLast.toFloat()
            val deltaDx = abs(dxPerStepNow - prevDxPerStep)

            val signFlip =
                !bootstrap &&
                        prevDxPerStep != 0f &&
                        dxPerStepNow != 0f &&
                        (prevDxPerStep > 0f) != (dxPerStepNow > 0f) &&
                        abs(dxPerStepNow) >= 2.0f

            if (abs(dxPerStepNow) > maxDxPerStep) continue
            if (deltaDx > maxDeltaDx) continue
            if (signFlip) continue

            val distToExpected = abs(x - expectedX).toFloat()

            val score =
                evidence.toFloat() -
                        distToExpected * 80f -
                        deltaDx * 130f -
                        abs(dxPerStepNow) * 25f

            if (score > bestScore) {
                bestScore = score
                bestX = x
            }
        }

        return bestX
    }
    private fun searchNearestInnerAroundPrevX3250(
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        maskU8: ByteArray?,
        vScoreU8: ByteArray?,
        w: Int,
        h: Int,
        y: Int,
        prevX: Int,
        centerInsideSeedX: Int,
        sideSign: Int,
        searchRadiusPx: Int
    ): Int? {
        fun onCorrectSide(x: Int): Boolean {
            return if (sideSign < 0) x < centerInsideSeedX else x > centerInsideSeedX
        }

        fun scoreInnerAt(x: Int): Int? {
            if (x !in 0 until w) return null
            if (!onCorrectSide(x)) return null

            val idx = y * w + x
            if (isMaskedPx3250(maskU8, idx)) return null
            if ((edgesU8[idx].toInt() and 0xFF) == 0) return null

            val support = verticalSupportAt3250(
                edgesU8 = edgesU8,
                dirU8 = dirU8,
                maskU8 = maskU8,
                w = w,
                h = h,
                x = x,
                y = y,
                halfY = 2
            )

            if (support < 2) return null

            val dirBonus =
                if (dirU8 != null) {
                    val d = dirU8[idx].toInt() and 0xFF
                    if (!isVertEdgeDir3250(d)) return null
                    100
                } else {
                    0
                }

            val vScore =
                if (vScoreU8 != null && vScoreU8.size == w * h) {
                    vScoreU8[idx].toInt() and 0xFF
                } else {
                    0
                }

            return support * 100 + dirBonus + vScore * 2
        }

        for (d in 0..searchRadiusPx) {
            if (d == 0) {
                val s0 = scoreInnerAt(prevX)
                if (s0 != null) return prevX
            } else {
                val x1 = prevX - d
                val x2 = prevX + d

                val s1 = scoreInnerAt(x1)
                val s2 = scoreInnerAt(x2)

                if (sideSign < 0) {
                    when {
                        s1 != null && s2 != null -> return if (s1 >= s2) x1 else x2
                        s1 != null -> return x1
                        s2 != null -> return x2
                    }
                } else {
                    when {
                        s1 != null && s2 != null -> return if (s2 >= s1) x2 else x1
                        s2 != null -> return x2
                        s1 != null -> return x1
                    }
                }
            }
        }

        return null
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

        var s = 0
        val y0 = (y - halfY).coerceIn(0, h - 1)
        val y1 = (y + halfY).coerceIn(0, h - 1)

        for (yy in y0..y1) {
            val idx = yy * w + x
            if (isMaskedPx3250(maskU8, idx)) continue
            if ((edgesU8[idx].toInt() and 0xFF) == 0) continue

            val d = if (dirU8 == null) DIR_DONT_CARE3250 else (dirU8[idx].toInt() and 0xFF)
            if (isVertEdgeDir3250(d)) s++
        }

        return s
    }

    private fun fillSmallSideGaps3250(
        pts: List<PointF>,
        stepY: Int,
        maxGapRows: Int,
        maxInterpJumpPx: Float
    ): List<PointF> {
        if (pts.isEmpty()) return emptyList()
        if (pts.size == 1) return pts

        val sorted = pts.sortedBy { it.y }
        val out = ArrayList<PointF>()
        out.add(sorted.first())

        for (i in 1 until sorted.size) {
            val a = sorted[i - 1]
            val b = sorted[i]

            val dy = (b.y - a.y).roundToInt()
            val rowsMissing = dy / stepY - 1

            if (rowsMissing in 1..maxGapRows && abs(b.x - a.x) <= maxInterpJumpPx) {
                for (k in 1..rowsMissing) {
                    val t = k.toFloat() / (rowsMissing + 1).toFloat()
                    val x = (1f - t) * a.x + t * b.x
                    val y = a.y + stepY * k
                    out.add(PointF(x, y))
                }
            }

            out.add(b)
        }

        return out
    }

    private fun smoothSidePolyline3250(
        pts: List<PointF>
    ): List<PointF> {
        if (pts.size < 3) return pts

        val sorted = pts.sortedBy { it.y }
        val n = sorted.size
        val medX = FloatArray(n)

        for (i in 0 until n) {
            val xs = ArrayList<Float>(5)
            for (k in -2..2) {
                val j = (i + k).coerceIn(0, n - 1)
                xs.add(sorted[j].x)
            }
            xs.sort()
            medX[i] = xs[xs.size / 2]
        }

        val out = ArrayList<PointF>(n)
        for (i in 0 until n) {
            var sum = 0f
            var cnt = 0
            for (k in -2..2) {
                val j = (i + k).coerceIn(0, n - 1)
                sum += medX[j]
                cnt++
            }
            out.add(PointF(sum / cnt.toFloat(), sorted[i].y))
        }

        return out
    }

    private fun keepBestContinuousRunByYStrict3250(
        pts: List<PointF>,
        maxJumpX: Float,
        maxJumpY: Float,
        minRunPoints: Int,
        maxTotalSecondaryDriftPx: Float
    ): List<PointF> {
        if (pts.isEmpty()) return emptyList()
        if (pts.size == 1) return if (minRunPoints <= 1) pts else emptyList()

        val sorted = pts.sortedWith(compareBy<PointF> { it.y }.thenBy { it.x })

        data class Run(val pts: MutableList<PointF> = mutableListOf()) {
            fun ySpan(): Float =
                if (pts.size >= 2) pts.last().y - pts.first().y else 0f

            fun xSpan(): Float {
                if (pts.isEmpty()) return 0f
                var minX = Float.POSITIVE_INFINITY
                var maxX = Float.NEGATIVE_INFINITY
                for (p in pts) {
                    if (p.x < minX) minX = p.x
                    if (p.x > maxX) maxX = p.x
                }
                return maxX - minX
            }

            fun totalAbsDx(): Float {
                if (pts.size < 2) return 0f
                var acc = 0f
                for (i in 1 until pts.size) {
                    acc += abs(pts[i].x - pts[i - 1].x)
                }
                return acc
            }

            fun score(): Float {
                return pts.size * 100f +
                        ySpan() * 2f -
                        totalAbsDx() * 1.5f -
                        xSpan() * 0.5f
            }
        }

        val runs = ArrayList<Run>()
        var current = Run()
        current.pts.add(sorted.first())

        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val now = sorted[i]

            val dy = now.y - prev.y
            val dx = abs(now.x - prev.x)

            val contiguous =
                dy in 0f..maxJumpY &&
                        dx <= maxJumpX

            if (contiguous) {
                current.pts.add(now)
            } else {
                runs.add(current)
                current = Run()
                current.pts.add(now)
            }
        }

        runs.add(current)

        val filtered = runs.filter { run ->
            run.pts.size >= minRunPoints &&
                    run.ySpan() > 0f &&
                    run.totalAbsDx() <= maxTotalSecondaryDriftPx
        }

        return filtered.maxByOrNull { it.score() }?.pts ?: emptyList()
    }

    private fun computeWidthsByY3250(
        left3250: List<PointF>,
        right3250: List<PointF>,
        yTolerancePx3250: Float
    ): List<Float> {
        if (left3250.isEmpty() || right3250.isEmpty()) return emptyList()

        val rightSorted3250 = right3250.sortedBy { it.y }
        val widths3250 = ArrayList<Float>()

        for (l3250 in left3250) {
            val r3250 = rightSorted3250.minByOrNull { abs(it.y - l3250.y) } ?: continue
            if (abs(r3250.y - l3250.y) > yTolerancePx3250) continue

            val w3250 = r3250.x - l3250.x
            if (w3250.isFinite() && w3250 > 30f) {
                widths3250.add(w3250)
            }
        }

        return widths3250
    }
    private data class WidthSample3250(
        val y: Int,
        val leftX: Float,
        val rightX: Float,
        val widthPx: Float
    )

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
    private fun scannerConfidence3250(
        leftN3250: Int,
        rightN3250: Int,
        widthsN3250: Int,
        widthP85Px3250: Float,
        expWpxGuess3250: Float
    ): Float {
        val ptsScore3250 =
            (minOf(leftN3250, rightN3250).toFloat() / 24f).coerceIn(0f, 1f)

        val widthScore3250 =
            (widthsN3250.toFloat() / 18f).coerceIn(0f, 1f)

        val ratioScore3250 =
            if (widthP85Px3250.isFinite() && expWpxGuess3250.isFinite() && expWpxGuess3250 > 20f) {
                val ratio3250 = widthP85Px3250 / expWpxGuess3250
                (1f - abs(1f - ratio3250)).coerceIn(0f, 1f)
            } else {
                0f
            }

        return (0.45f * ptsScore3250 + 0.35f * widthScore3250 + 0.20f * ratioScore3250)
            .coerceIn(0f, 1f)
    }

    private fun percentile3250(values3250: List<Float>, q3250: Float): Float {
        val clean3250 = values3250.filter { it.isFinite() }.sorted()
        if (clean3250.isEmpty()) return Float.NaN

        val idx3250 =
            ((clean3250.size - 1) * q3250)
                .roundToInt()
                .coerceIn(0, clean3250.lastIndex)

        return clean3250[idx3250]
    }

    private fun medianInt3250(values3250: List<Int>): Int {
        if (values3250.isEmpty()) return 0
        val sorted3250 = values3250.sorted()
        val mid3250 = sorted3250.size / 2
        return if (sorted3250.size % 2 == 1) {
            sorted3250[mid3250]
        } else {
            ((sorted3250[mid3250 - 1] + sorted3250[mid3250]) * 0.5f).roundToInt()
        }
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

    private fun isMaskedPx3250(maskU8: ByteArray?, idx: Int): Boolean {
        if (maskU8 == null) return false
        if (idx !in maskU8.indices) return false
        return (maskU8[idx].toInt() and 0xFF) != 0
    }

    private fun isVertEdgeDir3250(d3250: Int): Boolean {
        if (d3250 == DIR_DONT_CARE3250) return true

        // EdgeMapBuilder3250:
        // dir=0  => gradiente horizontal fuerte => borde visual vertical
        // dir=2  => gradiente vertical fuerte   => borde visual horizontal
        // dir=1/3 => diagonales
        //
        // Para laterales aceptamos vertical puro + diagonales.
        // Rechazamos horizontal puro.
        return d3250 == 0 || d3250 == 1 || d3250 == 3
    }
    private fun fmt13250(v3250: Float): String =
        if (!v3250.isFinite()) "NaN" else String.format(Locale.US, "%.1f", v3250)

    private fun fmt33250(v3250: Float): String =
        if (!v3250.isFinite()) "NaN" else String.format(Locale.US, "%.3f", v3250)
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
        result3250: Result3250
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
                color = Color.argb(120, 0, 255, 0)
                style = Paint.Style.FILL
                strokeWidth = 1f
            }

            val pLeft3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(0, 140, 255)
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }

            val pRight3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 0, 220)
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }

            val pWidth3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 230, 0)
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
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
            // máscara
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

            // edge base muy suave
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

            // scan window
            if (result3250.y0Scan3250 >= 0 && result3250.y1Scan3250 >= 0) {
                canvas3250.drawRect(
                    0f,
                    result3250.y0Scan3250.toFloat(),
                    (w - 1).toFloat(),
                    result3250.y1Scan3250.toFloat(),
                    pBox3250
                )
            }

            // midline y seedX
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

            // pupila
            canvas3250.drawCircle(pupil3250.x, pupil3250.y, 6f, pGuide3250)
            canvas3250.drawLine(pupil3250.x - 10f, pupil3250.y, pupil3250.x + 10f, pupil3250.y, pGuide3250)
            canvas3250.drawLine(pupil3250.x, pupil3250.y - 10f, pupil3250.x, pupil3250.y + 10f, pGuide3250)

            drawPolyline3250(canvas3250, result3250.innerLeft3250, pLeft3250)
            drawPolyline3250(canvas3250, result3250.innerRight3250, pRight3250)

            // width samples
            val rightSorted3250 = result3250.innerRight3250.sortedBy { it.y }
            for (l3250 in result3250.innerLeft3250) {
                val r3250 = rightSorted3250.minByOrNull { abs(it.y - l3250.y) } ?: continue
                if (abs(r3250.y - l3250.y) <= 4f && r3250.x > l3250.x) {
                    canvas3250.drawLine(l3250.x, l3250.y, r3250.x, r3250.y, pWidth3250)
                }
            }
// selected X-line: nasal / temporal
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

// Y references: TOP / BOTTOM
            val yMarkerX3250 =
                result3250.selectedXLine3250?.centerX3250
                    ?: result3250.widthMaxCenterX3250

            val topY3250 = result3250.cirTopLimitY3250

            if (topY3250.isFinite() && topY3250 >= 0f && topY3250 < h.toFloat() && yMarkerX3250.isFinite()) {
                canvas3250.drawLine(
                    0f,
                    topY3250,
                    w.toFloat(),
                    topY3250,
                    topPaint3250
                )

                drawCross3250(
                    canvas3250 = canvas3250,
                    x3250 = yMarkerX3250,
                    y3250 = topY3250,
                    paint3250 = topPaint3250
                )

                canvas3250.drawText(
                    "TOP_Y",
                    yMarkerX3250 + 8f,
                    topY3250 - 8f,
                    labelPaint3250
                )
            }

            val bottomY3250 = result3250.cirBottomLimitY3250

            if (bottomY3250.isFinite() && bottomY3250 >= 0f && bottomY3250 < h.toFloat() && yMarkerX3250.isFinite()) {
                canvas3250.drawLine(
                    0f,
                    bottomY3250,
                    w.toFloat(),
                    bottomY3250,
                    bottomPaint3250
                )

                drawCross3250(
                    canvas3250 = canvas3250,
                    x3250 = yMarkerX3250,
                    y3250 = bottomY3250,
                    paint3250 = bottomPaint3250
                )

                canvas3250.drawText(
                    "BOTTOM_Y",
                    yMarkerX3250 + 8f,
                    bottomY3250 + 18f,
                    labelPaint3250
                )
            }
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
}
