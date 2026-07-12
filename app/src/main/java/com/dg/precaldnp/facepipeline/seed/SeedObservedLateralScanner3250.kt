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
import kotlin.math.roundToInt

object SeedObservedLateralScanner3250 {

    private const val TAG = "SeedObservedLateralScanner3250"

    // Guardas contra "teleport" de arco: si una polilínea pierde continuidad,
    // se corta el tramo. No se interpola ni se cose hacia otra evidencia cercana.
    private const val TANGENT_MIN_RUN_POINTS_3250 = 4
    private const val TANGENT_MIN_RUN_YSPAN_3250 = 8f
    private const val TANGENT_MAX_STEP_DY_3250 = 3.25f
    private const val TANGENT_MAX_STEP_DX_3250 = 7.0f
    private const val TANGENT_MAX_DX_DELTA_3250 = 4.0f
    private const val TANGENT_MAX_EVIDENCE_LINK_DY_3250 = 3.25f
    private const val TANGENT_MAX_EVIDENCE_LINK_DX_3250 = 8.0f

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
        val yReason3250: String = "height_not_measured_fil_inferred",
        val widthSamplesAudit3250: List<WidthSampleAudit3250> = emptyList()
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

    private data class FragmentSide3250(
        val pts3250: List<PointF>,
        val side3250: Int,
        val medX3250: Float,
        val minY3250: Float,
        val maxY3250: Float,
        val ySpan3250: Float,
        val count3250: Int
    )

    private data class TangentRun3250(
        val pts3250: List<PointF>,
        val minY3250: Float,
        val maxY3250: Float,
        val ySpan3250: Float,
        val medX3250: Float,
        val nearSeedCount3250: Int,
        val score3250: Float
    )

    /* Autoridad de medición:
    * - radialFirstFragments3250 queda como prior/fallback y para abrir ventana.
    * - radialFirstIndexedFragments3250 selecciona sourcePolyIndex3250 confiables.
    * - radialSourcePolysFull3250 asociadas aportan el universo de evidencia completo.
    * - La X no se hereda de la polilínea completa: HBOX guess fija el riel.
    * - La XLine se mide con outside->inside y último prendido bilateral.
    * - NO mide alto; Y/VBOX sólo abre ventana y puntúa/desempata.
    */

    fun run3250(
        eye3250: String,

        w: Int,
        h: Int,

        radialFirstPts3250: List<PointF>,
        radialFirstFragments3250: List<*> = emptyList<Any>(),
        radialFirstIndexedFragments3250: List<IrisRadialHole3250.RadialIndexedFragment3250> = emptyList(),
        radialSourcePolysFull3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        radialFirstVerticalFragments3250: List<*> = emptyList<Any>(),
        radialFirstHorizontalFragments3250: List<*> = emptyList<Any>(),
        radialFirstDiagonalFragments3250: List<*> = emptyList<Any>(),

        radialFirstVerticalPts3250: List<PointF> = emptyList(),
        radialFirstHorizontalPts3250: List<PointF> = emptyList(),
        radialFirstDiagonalPts3250: List<PointF> = emptyList(),

        filPtsMm3250: List<PointF> = emptyList(),
        pupilLocal3250: PointF,
        midlineXLocal3250: Float,
        pxPerMmGuess3250: Float = Float.NaN,
        hboxInnerMm3250: Float = Float.NaN,
        vboxInnerMm3250: Float = Float.NaN,
        filAxisToHboxDyMm3250: Float = Float.NaN,

        ctx3250: Context? = null,
        grayRoiU83250: ByteArray? = null,
        dump3250: Boolean = false
    ): Result3250 {
        if (w <= 0 || h <= 0) {
            return fail3250(eye3250, "bad_input_size")
        }

        val evidencePts3250 =
            radialFirstPts3250
                .filter { it.x.isFinite() && it.y.isFinite() }
                .filter { it.x >= 0f && it.x < w.toFloat() && it.y >= 0f && it.y < h.toFloat() }

        if (evidencePts3250.size < 12) {
            return fail3250(eye3250, "RADIAL_FIRST_HIT_INSUFFICIENT")
        }

        val evidenceFragmentsAll3250 =
            normalizeFirstFragments3250(
                fragments3250 = radialFirstFragments3250,
                w = w,
                h = h
            )

        val evidenceFragmentsVertical3250 =
            normalizeFirstFragments3250(
                fragments3250 = radialFirstVerticalFragments3250,
                w = w,
                h = h
            )

        val evidenceFragmentsDiagonal3250 =
            normalizeFirstFragments3250(
                fragments3250 = radialFirstDiagonalFragments3250,
                w = w,
                h = h
            )

        val evidenceFragmentsVerticalDiagonal3250 =
            evidenceFragmentsVertical3250 + evidenceFragmentsDiagonal3250

        val evidenceVerticalPts3250 = evidenceFragmentsVertical3250.flatten()
        val evidenceDiagonalPts3250 = evidenceFragmentsDiagonal3250.flatten()
        val evidenceVerticalDiagonalPts3250 = evidenceFragmentsVerticalDiagonal3250.flatten()
        val evidenceAllPts3250 = evidenceFragmentsAll3250.flatten()

        val useVerticalDiagonalFragments3250 =
            evidenceFragmentsVerticalDiagonal3250.isNotEmpty() &&
                    evidenceVerticalDiagonalPts3250.size >= 12

        val evidenceFragments3250 =
            if (useVerticalDiagonalFragments3250) {
                evidenceFragmentsVerticalDiagonal3250
            } else {
                evidenceFragmentsAll3250
            }

        val evidenceSource3250 =
            if (useVerticalDiagonalFragments3250) {
                "FIRST_VERTICAL_DIAGONAL_FRAGMENTS"
            } else {
                "FIRST_ALL_FRAGMENTS_FALLBACK"
            }

        val evidenceFragmentPts3250 = evidenceFragments3250.flatten()

        if (evidenceFragments3250.isEmpty() || evidenceFragmentPts3250.size < 12) {
            return fail3250(
                eye3250,
                "RADIAL_FIRST_FRAGMENTS_INSUFFICIENT_$evidenceSource3250"
            )
        }

        val hboxMm3250 =
            if (hboxInnerMm3250.isFinite() && hboxInnerMm3250 > 1f) {
                hboxInnerMm3250
            } else {
                bboxWidthMm3250(filPtsMm3250)
            }

        if (!hboxMm3250.isFinite() || hboxMm3250 <= 1f) {
            return fail3250(eye3250, "bad_hbox")
        }

        val firstHitMinX3250 = evidenceFragmentPts3250.minOf { it.x }
        val firstHitMaxX3250 = evidenceFragmentPts3250.maxOf { it.x }
        val firstHitWidthPx3250 = firstHitMaxX3250 - firstHitMinX3250

        val pxPerMmFromFirstHit3250 =
            if (firstHitWidthPx3250.isFinite() && firstHitWidthPx3250 > 20f) {
                firstHitWidthPx3250 / hboxMm3250
            } else {
                Float.NaN
            }

        val pxPerMmForWindow3250 =
            when {
                pxPerMmGuess3250.isFinite() && pxPerMmGuess3250 > 0.1f ->
                    pxPerMmGuess3250

                pxPerMmFromFirstHit3250.isFinite() && pxPerMmFromFirstHit3250 > 0.1f ->
                    pxPerMmFromFirstHit3250

                else ->
                    Float.NaN
            }

        val pxPerMmWindowSource3250 =
            when {
                pxPerMmGuess3250.isFinite() && pxPerMmGuess3250 > 0.1f ->
                    "PXMM_GUESS"

                pxPerMmFromFirstHit3250.isFinite() && pxPerMmFromFirstHit3250 > 0.1f ->
                    "FIRST_HIT_FALLBACK"

                else ->
                    "NONE"
            }

        if (!pxPerMmForWindow3250.isFinite() || pxPerMmForWindow3250 <= 0.1f) {
            return fail3250(eye3250, "bad_pxmm_from_first_hit")
        }

        val pupilX3250 = pupilLocal3250.x.coerceIn(0f, (w - 1).toFloat())
        val pupilY3250 = pupilLocal3250.y.coerceIn(0f, (h - 1).toFloat())

        val sideSign3250 = if (pupilX3250 < midlineXLocal3250) -1f else +1f

        val vboxMmInferredFromFil3250 =
            when {
                vboxInnerMm3250.isFinite() && vboxInnerMm3250 > 1f ->
                    vboxInnerMm3250

                else ->
                    bboxHeightMm3250(filPtsMm3250)
            }

        val vboxPxInferredFromFil3250 =
            if (vboxMmInferredFromFil3250.isFinite() && vboxMmInferredFromFil3250 > 1f) {
                vboxMmInferredFromFil3250 * pxPerMmForWindow3250
            } else {
                Float.NaN
            }

        val vboxPxWindow3250 =
            vboxPxInferredFromFil3250
                .takeIf { it.isFinite() && it > 20f }
                ?: (h * 0.55f)

        val yMarginPx3250 =
            (0.35f * vboxPxWindow3250).roundToInt()
                .coerceAtLeast(12)

        val yReachUp3250 =
            ((0.40f * vboxPxWindow3250).roundToInt() + yMarginPx3250)
                .coerceAtLeast(1)

        val yReachDown3250 =
            ((0.60f * vboxPxWindow3250).roundToInt() + yMarginPx3250)
                .coerceAtLeast(1)

        val midX3250 = midlineXLocal3250.coerceIn(0f, (w - 1).toFloat())
        val seedXInside3250 =
            ((firstHitMinX3250 + firstHitMaxX3250) * 0.5f)
                .roundToInt()
                .coerceIn(0, w - 1)

        val seedYBase3250 =
            pupilY3250
                .roundToInt()
                .coerceIn(0, h - 1)

        val seedSearchBandPx3250 =
            if (pxPerMmForWindow3250.isFinite() && pxPerMmForWindow3250 > 0.1f) {
                (2.0f * pxPerMmForWindow3250)
                    .roundToInt()
                    .coerceIn(8, 18)
            } else {
                12
            }

        val ySeeds3250 =
            yOffsetsAroundZero3250(seedSearchBandPx3250)
                .map { dy3250 ->
                    (seedYBase3250 + dy3250).coerceIn(0, h - 1)
                }
                .distinct()

        var best3250: Result3250? = null

        Log.d(
            TAG,
            "SEED_LATERAL_YSEEDS_FIRSTHIT3250[$eye3250] " +
                    "mode=RADIAL_FIRST_HIT_WIDTH_ONLY_TANGENT_GUARD " +
                    "evidenceSource=$evidenceSource3250 " +
                    "allFragments=${evidenceFragmentsAll3250.size} " +
                    "allPts=${evidenceAllPts3250.size} " +
                    "verticalFragments=${evidenceFragmentsVertical3250.size} " +
                    "verticalPts=${evidenceVerticalPts3250.size} " +
                    "diagonalFragments=${evidenceFragmentsDiagonal3250.size} " +
                    "diagonalPts=${evidenceDiagonalPts3250.size} " +
                    "verticalDiagonalFragments=${evidenceFragmentsVerticalDiagonal3250.size} " +
                    "verticalDiagonalPts=${evidenceVerticalDiagonalPts3250.size} " +
                    "usedFragments=${evidenceFragments3250.size} " +
                    "usedPts=${evidenceFragmentPts3250.size} " +
                    "pupilY=${fmt13250(pupilY3250)} " +
                    "firstHitPts=${evidencePts3250.size} " +
                    "firstHitWidth=${fmt13250(firstHitWidthPx3250)} " +
                    "hboxMm=${fmt13250(hboxMm3250)} " +
                    "pxmmFirst=${fmt33250(pxPerMmFromFirstHit3250)} " +
                    "pxmmWindowSource=$pxPerMmWindowSource3250 " +
                    "vboxPxWindowFilInferred=${fmt13250(vboxPxWindow3250)} " +
                    "heightMeasured=false " +
                    "ySeeds=$ySeeds3250"
        )

        for (yRef3250 in ySeeds3250) {
            val candidate3250 = buildSideArcCandidatesFromFirstHitFragments3250(
                fragments3250 = evidenceFragments3250,
                w = w,
                h = h,
                yRef = yRef3250,
                yReachUpPx = yReachUp3250,
                yReachDownPx = yReachDown3250,
                pupilX3250 = pupilX3250
            )

            val activeCandidate3250 = candidate3250
            val activeEvidenceSource3250 = evidenceSource3250

            Log.d(
                TAG,
                "SEED_LATERAL_ROW_FIRSTHIT3250[$eye3250] " +
                        "yRef=$yRef3250 " +
                        "source=$activeEvidenceSource3250 " +
                        "y0=${activeCandidate3250.y0} y1=${activeCandidate3250.y1} " +
                        "seedY=${activeCandidate3250.seedY} " +
                        "seedL=${activeCandidate3250.seedLeftX} " +
                        "seedR=${activeCandidate3250.seedRightX} " +
                        "seedReason=${activeCandidate3250.seedReason} " +
                        "leftPts=${activeCandidate3250.innerLeft.size} " +
                        "rightPts=${activeCandidate3250.innerRight.size}"
            )

            val expectedHboxY3250 =
                if (
                    filAxisToHboxDyMm3250.isFinite() &&
                    pxPerMmForWindow3250.isFinite() &&
                    pxPerMmForWindow3250 > 0f &&
                    activeCandidate3250.seedY >= 0
                ) {
                    activeCandidate3250.seedY.toFloat() -
                            filAxisToHboxDyMm3250 * pxPerMmForWindow3250
                } else {
                    Float.NaN
                }

            val expectedHboxTolPx3250 =
                if (vboxPxWindow3250.isFinite() && vboxPxWindow3250 > 20f) {
                    (0.12f * vboxPxWindow3250).coerceAtLeast(10f)
                } else {
                    14f
                }

            val expectedHboxWidthPx3250 =
                if (
                    hboxMm3250.isFinite() &&
                    hboxMm3250 > 1f &&
                    pxPerMmForWindow3250.isFinite() &&
                    pxPerMmForWindow3250 > 0.1f
                ) {
                    hboxMm3250 * pxPerMmForWindow3250
                } else {
                    Float.NaN
                }

            val expectedHboxWidthTolPx3250 =
                if (expectedHboxWidthPx3250.isFinite() && expectedHboxWidthPx3250 > 20f) {
                    maxOf(8f, expectedHboxWidthPx3250 * 0.070f)
                } else {
                    Float.NaN
                }

            val innerArcMarginPx3250 =
                if (pxPerMmForWindow3250.isFinite() && pxPerMmForWindow3250 > 0.1f) {
                    (0.80f * pxPerMmForWindow3250)
                        .roundToInt()
                        .coerceIn(3, 8)
                } else {
                    5
                }

            val innerArcYs3250 =
                (activeCandidate3250.innerLeft + activeCandidate3250.innerRight)
                    .map { it.y.roundToInt() }
                    .filter { it in 0 until h }

            val innerArcY03250 =
                if (innerArcYs3250.size >= 4) {
                    ((innerArcYs3250.minOrNull() ?: 0) - innerArcMarginPx3250)
                        .coerceIn(0, h - 1)
                } else {
                    -1
                }

            val innerArcY13250 =
                if (innerArcYs3250.size >= 4) {
                    ((innerArcYs3250.maxOrNull() ?: 0) + innerArcMarginPx3250)
                        .coerceIn(0, h - 1)
                } else {
                    -1
                }

            val evidenceY03250 =
                if (innerArcY03250 >= 0 && innerArcY13250 >= innerArcY03250) {
                    innerArcY03250
                } else {
                    activeCandidate3250.y0
                }

            val evidenceY13250 =
                if (innerArcY03250 >= 0 && innerArcY13250 >= innerArcY03250) {
                    innerArcY13250
                } else {
                    activeCandidate3250.y1
                }

            val evidenceRowsSource3250 =
                buildEvidenceRowsFromIndexedSourcePolys3250(
                    priorFragments3250 = radialFirstIndexedFragments3250,
                    sourcePolys3250 = radialSourcePolysFull3250,
                    fallbackFragments3250 = evidenceFragments3250,
                    fallbackSource3250 = evidenceSource3250,
                    w = w,
                    h = h,
                    y0 = evidenceY03250,
                    y1 = evidenceY13250
                )

            val evidenceRows3250 = evidenceRowsSource3250.rows3250
            val scannerEvidenceSource3250 = evidenceRowsSource3250.source3250

            Log.d(
                TAG,
                "SEED_LATERAL_EVIDENCE_SOURCE3250[$eye3250] " +
                        "yRef=$yRef3250 " +
                        "priorSource=$activeEvidenceSource3250 " +
                        "scannerEvidence=$scannerEvidenceSource3250 " +
                        "indexedFragments=${radialFirstIndexedFragments3250.size} " +
                        "sourcePolys=${radialSourcePolysFull3250.size} " +
                        "selectedPolys=${evidenceRowsSource3250.selectedPolys3250} " +
                        "selectedPts=${evidenceRowsSource3250.selectedPts3250} " +
                        "rowCount=${evidenceRows3250.size} " +
                        "innerArcY=$innerArcY03250..$innerArcY13250 " +
                        "evidenceY=$evidenceY03250..$evidenceY13250 " +
                        "fallback=${evidenceRowsSource3250.fallbackUsed3250}"
            )

            val yCandidates3250 =
                if (innerArcY03250 >= 0 && innerArcY13250 >= innerArcY03250) {
                    (innerArcY03250..innerArcY13250).toList()
                } else if (activeCandidate3250.y0 >= 0 && activeCandidate3250.y1 >= activeCandidate3250.y0) {
                    (activeCandidate3250.y0..activeCandidate3250.y1).toList()
                } else {
                    yRangeAround3250(
                        centerY3250 = yRef3250.toFloat(),
                        tolPx3250 = 12f,
                        h = h
                    )
                }

            Log.d(
                TAG,
                "SEED_LATERAL_Y_CANDIDATES_OUTSIDE_IN3250[$eye3250] " +
                        "yRef=$yRef3250 " +
                        "mode=INNER_ARC_LIMIT_EXPECTED_Y_SCORE_ONLY_TANGENT_GUARD " +
                        "candidateY=${activeCandidate3250.y0}..${activeCandidate3250.y1} " +
                        "innerArcY=$innerArcY03250..$innerArcY13250 " +
                        "margin=$innerArcMarginPx3250 " +
                        "expectedHboxY=${fmt13250(expectedHboxY3250)} " +
                        "expectedTol=${fmt13250(expectedHboxTolPx3250)} " +
                        "candidates=${yCandidates3250.size}"
            )

            val expectedHboxCenterX3250 =
                if (
                    activeCandidate3250.seedLeftX >= 0 &&
                    activeCandidate3250.seedRightX > activeCandidate3250.seedLeftX
                ) {
                    (activeCandidate3250.seedLeftX + activeCandidate3250.seedRightX) * 0.5f
                } else {
                    seedXInside3250.toFloat()
                }

            val outsideInSamples3250 =
                buildOutsideInHboxSamples3250(
                    evidenceRows3250 = evidenceRows3250,
                    yCandidates3250 = yCandidates3250,
                    expectedCenterX3250 = expectedHboxCenterX3250,
                    expectedWidthPx3250 = expectedHboxWidthPx3250,
                    expectedWidthTolPx3250 = expectedHboxWidthTolPx3250,
                    expectedY3250 = expectedHboxY3250,
                    expectedYTolPx3250 = expectedHboxTolPx3250,
                    w = w,
                    h = h
                )

            val selectedOutsideIn3250 =
                outsideInSamples3250.maxWithOrNull(
                    compareBy<OutsideInHboxSample3250> { it.score3250 }
                        .thenBy { it.bilateralScore3250 }
                        .thenBy { -it.widthErr3250 }
                        .thenBy { -it.yErr3250 }
                )

            val widths3250 = outsideInSamples3250.map { it.widthPx3250 }

            val widthSamplesAudit3250 =
                outsideInSamples3250.map { s3250 ->
                    WidthSampleAudit3250(
                        yPx3250 = s3250.y3250,
                        leftX3250 = s3250.leftX3250,
                        rightX3250 = s3250.rightX3250,
                        widthPx3250 = s3250.widthPx3250,
                        centerX3250 = (s3250.leftX3250 + s3250.rightX3250) * 0.5f
                    )
                }

            val maxSample3250 = selectedOutsideIn3250
            val widthMaxPx3250 = maxSample3250?.widthPx3250 ?: Float.NaN
            val widthMaxCenterX3250 =
                if (maxSample3250 != null) {
                    (maxSample3250.leftX3250 + maxSample3250.rightX3250) * 0.5f
                } else {
                    Float.NaN
                }

            val observedLeftX3250 = maxSample3250?.leftX3250 ?: Float.NaN
            val observedRightX3250 = maxSample3250?.rightX3250 ?: Float.NaN

            val pxmm3250 =
                if (widthMaxPx3250.isFinite() && widthMaxPx3250 > 20f) {
                    widthMaxPx3250 / hboxMm3250
                } else {
                    Float.NaN
                }

            val selectedXLineSource3250 =
                when {
                    selectedOutsideIn3250 != null ->
                        "OUTSIDE_IN_LAST_ON_HBOX_GUESS_MAXIMIN_${scannerEvidenceSource3250}"

                    outsideInSamples3250.isEmpty() ->
                        "NO_OUTSIDE_IN_HBOX_MATCH_${scannerEvidenceSource3250}"

                    else ->
                        "NO_OUTSIDE_IN_SELECTED_${scannerEvidenceSource3250}"
                }

            val xLineCompatible3250 =
                maxSample3250 != null &&
                        observedLeftX3250.isFinite() &&
                        observedRightX3250.isFinite() &&
                        observedRightX3250 > observedLeftX3250 &&
                        widthMaxCenterX3250.isFinite() &&
                        widthMaxPx3250.isFinite() &&
                        widthMaxPx3250 > 20f &&
                        pxmm3250.isFinite() &&
                        pxmm3250 > 0.1f

            Log.d(
                TAG,
                "SEED_LATERAL_XLINE_OUTSIDE_IN3250[$eye3250] " +
                        "obsL=${fmt13250(observedLeftX3250)} " +
                        "obsR=${fmt13250(observedRightX3250)} " +
                        "obsC=${fmt13250(widthMaxCenterX3250)} " +
                        "obsW=${fmt13250(widthMaxPx3250)} " +
                        "expC=${fmt13250(expectedHboxCenterX3250)} " +
                        "expW=${fmt13250(expectedHboxWidthPx3250)} " +
                        "expWTol=${fmt13250(expectedHboxWidthTolPx3250)} " +
                        "hboxMm=${fmt13250(hboxMm3250)} " +
                        "pxmmWindow=${fmt33250(pxPerMmForWindow3250)} " +
                        "pxmmWindowSource=$pxPerMmWindowSource3250 " +
                        "pxmm=${fmt33250(pxmm3250)} " +
                        "bilateral=${fmt33250(selectedOutsideIn3250?.bilateralScore3250 ?: Float.NaN)} " +
                        "leftSupport=${fmt33250(selectedOutsideIn3250?.leftSupport3250 ?: Float.NaN)} " +
                        "rightSupport=${fmt33250(selectedOutsideIn3250?.rightSupport3250 ?: Float.NaN)} " +
                        "yErr=${fmt13250(selectedOutsideIn3250?.yErr3250 ?: Float.NaN)} " +
                        "wErr=${fmt13250(selectedOutsideIn3250?.widthErr3250 ?: Float.NaN)} " +
                        "source=$selectedXLineSource3250 " +
                        "scannerEvidence=$scannerEvidenceSource3250 " +
                        "accepted=$xLineCompatible3250"
            )

            val selectedXLine3250 =
                if (xLineCompatible3250 && maxSample3250 != null) {
                    val leftX3250 = maxSample3250.leftX3250
                    val rightX3250 = maxSample3250.rightX3250
                    val yPx3250 = maxSample3250.y3250.toFloat()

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
                (activeCandidate3250.innerLeft + activeCandidate3250.innerRight).map { it.y }
            )

            val valid3250 =
                activeCandidate3250.seedReason == "seed_row_ok" &&
                        widths3250.isNotEmpty() &&
                        selectedXLine3250 != null &&
                        pxmm3250.isFinite() &&
                        pxmm3250 > 0.1f

            val conf3250 =
                if (valid3250 && selectedOutsideIn3250 != null) {
                    selectedOutsideIn3250.score3250.coerceIn(0f, 1f)
                } else {
                    0f
                }

            val reason3250 = when {
                valid3250 ->
                    "ok_indexed_first_fragments_outside_in_last_on_hbox_guess_maximin"

                activeCandidate3250.seedReason != "seed_row_ok" ->
                    activeCandidate3250.seedReason

                outsideInSamples3250.isEmpty() ->
                    "outside_in_no_bilateral_hbox_match"

                selectedXLine3250 == null ->
                    "outside_in_no_selected_xline"

                !pxmm3250.isFinite() ->
                    "bad_pxmm_from_outside_in_hbox"

                else ->
                    "outside_in_rejected"
            }

            val result3250 = Result3250(
                valid3250 = valid3250,
                eye3250 = eye3250,
                seedXInside3250 = seedXInside3250,
                y0Scan3250 = activeCandidate3250.y0,
                y1Scan3250 = activeCandidate3250.y1,
                seedRowY3250 = activeCandidate3250.seedY,
                seedLeftX3250 = activeCandidate3250.seedLeftX,
                seedRightX3250 = activeCandidate3250.seedRightX,
                seedReason3250 = activeCandidate3250.seedReason,
                innerLeft3250 = activeCandidate3250.innerLeft,
                innerRight3250 = activeCandidate3250.innerRight,
                selectedXLine3250 = selectedXLine3250,
                selectedXLineSource3250 = selectedXLineSource3250,
                widths3250 = widths3250,
                widthMaxPx3250 = widthMaxPx3250,
                widthMaxY3250 = maxSample3250?.y3250 ?: -1,
                widthSamplesAudit3250 = widthSamplesAudit3250,
                pxPerMmSeed3250 = pxmm3250,
                widthMaxCenterX3250 = widthMaxCenterX3250,
                arcCenterY3250 = arcCenterY3250,
                confidence3250 = conf3250,
                reason3250 = reason3250,
                cirBottomLimitYRaw3250 = Float.NaN,
                cirTopLimitYRaw3250 = Float.NaN,
                cirBottomLimitY3250 = Float.NaN,
                cirTopLimitY3250 = Float.NaN,
                yAuthority3250 = "NO_Y_AUTHORITY",
                yReason3250 = "height_not_measured_fil_inferred"
            )

            val bestNow3250 = best3250
            if (bestNow3250 == null || result3250.confidence3250 > bestNow3250.confidence3250) {
                best3250 = result3250
            }
        }

        val out3250 = best3250 ?: fail3250(eye3250, "no_candidate")

        Log.d(
            TAG,
            "SEED_LATERAL_SCANNER_FIRSTHIT3250[$eye3250] " +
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
                    "heightMeasured=false " +
                    "conf=${fmt33250(out3250.confidence3250)} " +
                    "reason=${out3250.reason3250}"
        )

        if (dump3250 && ctx3250 != null && grayRoiU83250 != null && grayRoiU83250.size == w * h) {
            dumpScanner3250(
                ctx3250 = ctx3250,
                eye3250 = eye3250,
                grayU83250 = grayRoiU83250,
                radialFirstPts3250 = evidencePts3250,
                w = w,
                h = h,
                pupil3250 = PointF(pupilX3250, pupilY3250),
                midlineX3250 = midX3250,
                seedX3250 = seedXInside3250,
                result3250 = out3250
            )
        }

        return out3250
    }

    private fun normalizeFirstFragments3250(
        fragments3250: List<*>,
        w: Int,
        h: Int
    ): List<List<PointF>> {
        return fragments3250.mapNotNull { frag3250 ->
            val pts3250 =
                when (frag3250) {
                    is List<*> ->
                        frag3250.filterIsInstance<PointF>()

                    else -> {
                        val pointsField3250 =
                            runCatching {
                                frag3250
                                    ?.javaClass
                                    ?.methods
                                    ?.firstOrNull { it.name == "getPointsLocal" || it.name == "getPointsLocal3250" }
                                    ?.invoke(frag3250)
                            }.getOrNull()

                        @Suppress("UNCHECKED_CAST")
                        pointsField3250 as? List<PointF> ?: emptyList()
                    }
                }

            pts3250
                .filter { p3250 ->
                    p3250.x.isFinite() &&
                            p3250.y.isFinite() &&
                            p3250.x >= 0f &&
                            p3250.x < w.toFloat() &&
                            p3250.y >= 0f &&
                            p3250.y < h.toFloat()
                }
                .takeIf { it.size >= 2 }
        }
    }

    private fun buildSideArcCandidatesFromFirstHitFragments3250(
        fragments3250: List<List<PointF>>,
        w: Int,
        h: Int,
        yRef: Int,
        yReachUpPx: Int,
        yReachDownPx: Int,
        pupilX3250: Float
    ): SideArcCandidatesLocal3250 {
        val y0Inner3250 = (yRef - yReachUpPx).coerceIn(0, h - 1)
        val y1Inner3250 = (yRef + yReachDownPx).coerceIn(0, h - 1)

        if (y1Inner3250 <= y0Inner3250) {
            return SideArcCandidatesLocal3250(
                innerLeft = emptyList(),
                innerRight = emptyList(),
                y0 = y0Inner3250,
                y1 = y1Inner3250,
                seedY = yRef.coerceIn(0, h - 1),
                seedReason = "bad_y_window"
            )
        }

        val sideCandidates3250 = ArrayList<FragmentSide3250>()
        var rawSideParts3250 = 0
        var acceptedRuns3250 = 0
        var rejectedByTangent3250 = 0

        for (frag3250 in fragments3250) {
            val inWindow3250 =
                frag3250
                    .filter { p3250 ->
                        p3250.y >= y0Inner3250.toFloat() &&
                                p3250.y <= y1Inner3250.toFloat()
                    }
                    .sortedBy { it.y }

            if (inWindow3250.size < 4) continue

            val leftPart3250 = inWindow3250.filter { it.x < pupilX3250 }
            val rightPart3250 = inWindow3250.filter { it.x > pupilX3250 }

            fun addSide3250(
                pts3250: List<PointF>,
                side3250: Int
            ) {
                if (pts3250.size < 4) return
                rawSideParts3250++

                val runs3250 = splitIntoTangentRuns3250(
                    pts3250 = pts3250,
                    yRef3250 = yRef,
                    side3250 = side3250
                )

                if (runs3250.isEmpty()) {
                    rejectedByTangent3250++
                    return
                }

                for (run3250 in runs3250) {
                    val ptsRun3250 = run3250.pts3250
                    if (ptsRun3250.size < TANGENT_MIN_RUN_POINTS_3250) continue

                    sideCandidates3250 += FragmentSide3250(
                        pts3250 = ptsRun3250,
                        side3250 = side3250,
                        medX3250 = run3250.medX3250,
                        minY3250 = run3250.minY3250,
                        maxY3250 = run3250.maxY3250,
                        ySpan3250 = run3250.ySpan3250,
                        count3250 = ptsRun3250.size
                    )
                    acceptedRuns3250++
                }
            }

            addSide3250(leftPart3250, -1)
            addSide3250(rightPart3250, +1)
        }

        val leftCandidates3250 = sideCandidates3250.filter { it.side3250 < 0 }
        val rightCandidates3250 = sideCandidates3250.filter { it.side3250 > 0 }

        Log.d(
            TAG,
            "SEED_LATERAL_TANGENT_RUNS3250 " +
                    "yRef=$yRef rawSideParts=$rawSideParts3250 " +
                    "acceptedRuns=$acceptedRuns3250 rejectedParts=$rejectedByTangent3250 " +
                    "left=${leftCandidates3250.size} right=${rightCandidates3250.size} " +
                    "maxStepDx=$TANGENT_MAX_STEP_DX_3250 maxDxDelta=$TANGENT_MAX_DX_DELTA_3250"
        )

        if (leftCandidates3250.isEmpty() || rightCandidates3250.isEmpty()) {
            return SideArcCandidatesLocal3250(
                innerLeft = emptyList(),
                innerRight = emptyList(),
                y0 = y0Inner3250,
                y1 = y1Inner3250,
                seedY = yRef.coerceIn(y0Inner3250, y1Inner3250),
                seedReason = "firsthit_fragments_missing_pair_tangent_guard"
            )
        }

        var bestScore3250 = Float.NEGATIVE_INFINITY
        var bestSamples3250: List<WidthSample3250> = emptyList()
        var selectedOverlapY03250 = -1
        var selectedOverlapY13250 = -1
        var selectedLeftCount3250 = 0
        var selectedRightCount3250 = 0

        for (leftCandidate3250 in leftCandidates3250) {
            for (rightCandidate3250 in rightCandidates3250) {
                val pairOverlapY03250 =
                    maxOf(
                        y0Inner3250.toFloat(),
                        leftCandidate3250.minY3250,
                        rightCandidate3250.minY3250
                    ).roundToInt().coerceIn(y0Inner3250, y1Inner3250)

                val pairOverlapY13250 =
                    minOf(
                        y1Inner3250.toFloat(),
                        leftCandidate3250.maxY3250,
                        rightCandidate3250.maxY3250
                    ).roundToInt().coerceIn(y0Inner3250, y1Inner3250)

                if (pairOverlapY13250 <= pairOverlapY03250) continue

                val samples3250 = ArrayList<WidthSample3250>()

                for (y3250 in pairOverlapY03250..pairOverlapY13250) {
                    val lx3250 =
                        interpolateXAtY3250(leftCandidate3250.pts3250, y3250.toFloat())
                            ?: continue

                    val rx3250 =
                        interpolateXAtY3250(rightCandidate3250.pts3250, y3250.toFloat())
                            ?: continue

                    val width3250 = rx3250 - lx3250

                    if (width3250.isFinite() && width3250 > 30f) {
                        samples3250 += WidthSample3250(
                            y = y3250,
                            leftX = lx3250,
                            rightX = rx3250,
                            widthPx = width3250
                        )
                    }
                }

                if (samples3250.size < 4) continue

                val seedSamples3250 =
                    samples3250.count { s3250 ->
                        abs(s3250.y.toFloat() - yRef.toFloat()) <= 8f
                    }

                val overlapSpan3250 =
                    (pairOverlapY13250 - pairOverlapY03250).toFloat()

                val seedPenalty3250 =
                    samples3250.minOfOrNull { abs(it.y.toFloat() - yRef.toFloat()) } ?: 999f

                val score3250 =
                    seedSamples3250 * 1000f +
                            samples3250.size * 20f +
                            overlapSpan3250 +
                            minOf(
                                leftCandidate3250.ySpan3250,
                                rightCandidate3250.ySpan3250
                            ) -
                            seedPenalty3250 * 2f

                if (score3250 > bestScore3250) {
                    bestScore3250 = score3250
                    bestSamples3250 = samples3250
                    selectedOverlapY03250 = pairOverlapY03250
                    selectedOverlapY13250 = pairOverlapY13250
                    selectedLeftCount3250 = leftCandidate3250.count3250
                    selectedRightCount3250 = rightCandidate3250.count3250
                }
            }
        }

        if (bestSamples3250.isEmpty() || selectedOverlapY03250 < 0 || selectedOverlapY13250 < 0) {
            return SideArcCandidatesLocal3250(
                innerLeft = emptyList(),
                innerRight = emptyList(),
                y0 = y0Inner3250,
                y1 = y1Inner3250,
                seedY = yRef.coerceIn(y0Inner3250, y1Inner3250),
                seedReason = "firsthit_fragments_no_valid_pair_tangent_guard"
            )
        }

        val overlapY03250 = selectedOverlapY03250
        val overlapY13250 = selectedOverlapY13250

        val left3250 =
            bestSamples3250.map { s3250 ->
                PointF(s3250.leftX, s3250.y.toFloat())
            }

        val right3250 =
            bestSamples3250.map { s3250 ->
                PointF(s3250.rightX, s3250.y.toFloat())
            }

        Log.d(
            TAG,
            "SEED_LATERAL_PAIR_SELECTED3250 " +
                    "yRef=$yRef " +
                    "leftCandidates=${leftCandidates3250.size} " +
                    "rightCandidates=${rightCandidates3250.size} " +
                    "leftRunPts=$selectedLeftCount3250 " +
                    "rightRunPts=$selectedRightCount3250 " +
                    "bestSamples=${bestSamples3250.size} " +
                    "overlap=$overlapY03250..$overlapY13250 " +
                    "score=${fmt13250(bestScore3250)} " +
                    "guard=TANGENT_NO_TELEPORT"
        )

        val seedY3250 = yRef.coerceIn(overlapY03250, overlapY13250)

        val seedLeftX3250 =
            left3250
                .minByOrNull { abs(it.y - seedY3250.toFloat()) }
                ?.x
                ?.roundToInt()
                ?: -1

        val seedRightX3250 =
            right3250
                .minByOrNull { abs(it.y - seedY3250.toFloat()) }
                ?.x
                ?.roundToInt()
                ?: -1

        val seedReason3250 =
            if (
                left3250.size >= 4 &&
                right3250.size >= 4 &&
                seedRightX3250 > seedLeftX3250
            ) {
                "seed_row_ok"
            } else {
                "firsthit_fragment_pair_bad_seed_tangent_guard"
            }

        return SideArcCandidatesLocal3250(
            innerLeft = left3250,
            innerRight = right3250,
            y0 = y0Inner3250,
            y1 = y1Inner3250,
            seedY = seedY3250,
            seedLeftX = seedLeftX3250,
            seedRightX = seedRightX3250,
            seedReason = seedReason3250
        )
    }

    private fun splitIntoTangentRuns3250(
        pts3250: List<PointF>,
        yRef3250: Int,
        side3250: Int
    ): List<TangentRun3250> {
        if (pts3250.size < TANGENT_MIN_RUN_POINTS_3250) return emptyList()

        val sorted3250 =
            pts3250
                .filter { it.x.isFinite() && it.y.isFinite() }
                .sortedWith(compareBy<PointF> { it.y }.thenBy { it.x })

        if (sorted3250.size < TANGENT_MIN_RUN_POINTS_3250) return emptyList()

        val runs3250 = ArrayList<List<PointF>>()
        var current3250 = ArrayList<PointF>()
        var lastDx3250 = Float.NaN

        fun flush3250() {
            if (current3250.size >= TANGENT_MIN_RUN_POINTS_3250) {
                runs3250 += current3250.toList()
            }
            current3250 = ArrayList()
            lastDx3250 = Float.NaN
        }

        for (p3250 in sorted3250) {
            if (current3250.isEmpty()) {
                current3250.add(p3250)
                continue
            }

            val prev3250 = current3250.last()
            val dx3250 = p3250.x - prev3250.x
            val dy3250 = p3250.y - prev3250.y

            val dyOk3250 = dy3250 >= -0.25f && dy3250 <= TANGENT_MAX_STEP_DY_3250
            val dxOk3250 = abs(dx3250) <= TANGENT_MAX_STEP_DX_3250
            val slopeOk3250 =
                !lastDx3250.isFinite() || abs(dx3250 - lastDx3250) <= TANGENT_MAX_DX_DELTA_3250

            if (dyOk3250 && dxOk3250 && slopeOk3250) {
                current3250.add(p3250)
                if (dy3250 > 0.25f) {
                    lastDx3250 = dx3250
                }
            } else {
                flush3250()
                current3250.add(p3250)
            }
        }

        flush3250()

        return runs3250.mapNotNull { run3250 ->
            val ys3250 = run3250.map { it.y }
            val xs3250 = run3250.map { it.x }
            val minY3250 = ys3250.minOrNull() ?: return@mapNotNull null
            val maxY3250 = ys3250.maxOrNull() ?: return@mapNotNull null
            val ySpan3250 = maxY3250 - minY3250

            if (!ySpan3250.isFinite() || ySpan3250 < TANGENT_MIN_RUN_YSPAN_3250) {
                return@mapNotNull null
            }

            val nearSeed3250 =
                run3250.count { abs(it.y - yRef3250.toFloat()) <= 8f }

            val seedDistance3250 =
                run3250.minOfOrNull { abs(it.y - yRef3250.toFloat()) } ?: 999f

            val score3250 =
                nearSeed3250 * 1000f +
                        run3250.size * 20f +
                        ySpan3250 -
                        seedDistance3250 * 3f

            TangentRun3250(
                pts3250 = run3250,
                minY3250 = minY3250,
                maxY3250 = maxY3250,
                ySpan3250 = ySpan3250,
                medX3250 = medianFloat3250(xs3250),
                nearSeedCount3250 = nearSeed3250,
                score3250 = score3250 + if (side3250 < 0) 0.01f else 0.02f
            )
        }.sortedByDescending { it.score3250 }
    }

    private fun interpolateXAtY3250(
        pts3250: List<PointF>,
        y3250: Float
    ): Float? {
        if (pts3250.size < 2 || !y3250.isFinite()) return null

        for (i3250 in 1 until pts3250.size) {
            val a3250 = pts3250[i3250 - 1]
            val b3250 = pts3250[i3250]

            val ay3250 = a3250.y
            val by3250 = b3250.y

            if (!ay3250.isFinite() || !by3250.isFinite()) continue

            val dx3250 = b3250.x - a3250.x
            val dy3250 = by3250 - ay3250

            if (!segmentCanBeInterpolated3250(dx3250, dy3250)) {
                continue
            }

            if (abs(dy3250) < 1e-4f) {
                if (abs(y3250 - ay3250) <= 0.5f) {
                    return (a3250.x + b3250.x) * 0.5f
                }
                continue
            }

            val minY3250 = minOf(ay3250, by3250)
            val maxY3250 = maxOf(ay3250, by3250)

            if (y3250 < minY3250 || y3250 > maxY3250) continue

            val t3250 = (y3250 - ay3250) / (by3250 - ay3250)

            if (t3250 < 0f || t3250 > 1f) continue

            val x3250 = a3250.x + t3250 * (b3250.x - a3250.x)

            if (x3250.isFinite()) return x3250
        }

        return null
    }

    private fun segmentCanBeInterpolated3250(
        dx3250: Float,
        dy3250: Float
    ): Boolean {
        if (!dx3250.isFinite() || !dy3250.isFinite()) return false
        if (abs(dy3250) > TANGENT_MAX_STEP_DY_3250) return false
        if (abs(dx3250) > TANGENT_MAX_STEP_DX_3250) return false
        return true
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

    private data class OutsideInHboxSample3250(
        val y3250: Int,
        val leftX3250: Float,
        val rightX3250: Float,
        val widthPx3250: Float,
        val leftSupport3250: Float,
        val rightSupport3250: Float,
        val bilateralScore3250: Float,
        val widthErr3250: Float,
        val yErr3250: Float,
        val score3250: Float
    )

    private fun buildOutsideInHboxSamples3250(
        evidenceRows3250: Map<Int, Set<Int>>,
        yCandidates3250: List<Int>,
        expectedCenterX3250: Float,
        expectedWidthPx3250: Float,
        expectedWidthTolPx3250: Float,
        expectedY3250: Float,
        expectedYTolPx3250: Float,
        w: Int,
        h: Int
    ): List<OutsideInHboxSample3250> {
        if (evidenceRows3250.isEmpty()) return emptyList()
        if (!expectedCenterX3250.isFinite()) return emptyList()
        if (!expectedWidthPx3250.isFinite() || expectedWidthPx3250 <= 20f) return emptyList()
        if (!expectedWidthTolPx3250.isFinite() || expectedWidthTolPx3250 <= 0f) return emptyList()

        val expectedLeft3250 = expectedCenterX3250 - expectedWidthPx3250 * 0.5f
        val expectedRight3250 = expectedCenterX3250 + expectedWidthPx3250 * 0.5f

        val outerTolPx3250 =
            maxOf(6f, expectedWidthPx3250 * 0.060f)
                .roundToInt()
                .coerceIn(6, 18)

        val innerTolPx3250 =
            maxOf(4f, expectedWidthPx3250 * 0.040f)
                .roundToInt()
                .coerceIn(4, 12)

        val out3250 = ArrayList<OutsideInHboxSample3250>()

        for (y3250 in yCandidates3250) {
            val leftX3250 =
                lastOnOutsideToInside3250(
                    evidenceRows3250 = evidenceRows3250,
                    y3250 = y3250,
                    xOutside3250 = (expectedLeft3250 - outerTolPx3250).roundToInt(),
                    xInside3250 = (expectedLeft3250 + innerTolPx3250).roundToInt(),
                    w = w,
                    h = h
                ) ?: continue

            val rightX3250 =
                lastOnOutsideToInside3250(
                    evidenceRows3250 = evidenceRows3250,
                    y3250 = y3250,
                    xOutside3250 = (expectedRight3250 + outerTolPx3250).roundToInt(),
                    xInside3250 = (expectedRight3250 - innerTolPx3250).roundToInt(),
                    w = w,
                    h = h
                ) ?: continue

            if (rightX3250 <= leftX3250) continue

            val width3250 = (rightX3250 - leftX3250).toFloat()

            if (!width3250.isFinite() || width3250 <= 20f) continue

            val widthErr3250 = abs(width3250 - expectedWidthPx3250)

            if (widthErr3250 > expectedWidthTolPx3250) continue

            val yErr3250 =
                if (expectedY3250.isFinite()) {
                    abs(y3250.toFloat() - expectedY3250)
                } else {
                    0f
                }

            val leftSupport3250 =
                supportAround3250(
                    evidenceRows3250 = evidenceRows3250,
                    x3250 = leftX3250,
                    y3250 = y3250,
                    h = h
                )

            val rightSupport3250 =
                supportAround3250(
                    evidenceRows3250 = evidenceRows3250,
                    x3250 = rightX3250,
                    y3250 = y3250,
                    h = h
                )

            val bilateral3250 = minOf(leftSupport3250, rightSupport3250)

            val widthScore3250 =
                (1f - widthErr3250 / expectedWidthTolPx3250)
                    .coerceIn(0f, 1f)

            val yScore3250 =
                if (expectedY3250.isFinite() && expectedYTolPx3250.isFinite() && expectedYTolPx3250 > 0f) {
                    (1f - yErr3250 / expectedYTolPx3250)
                        .coerceIn(0f, 1f)
                } else {
                    0.5f
                }

            val score3250 =
                (
                        bilateral3250 * 0.70f +
                                widthScore3250 * 0.20f +
                                yScore3250 * 0.10f
                        ).coerceIn(0f, 1f)

            out3250 += OutsideInHboxSample3250(
                y3250 = y3250,
                leftX3250 = leftX3250.toFloat(),
                rightX3250 = rightX3250.toFloat(),
                widthPx3250 = width3250,
                leftSupport3250 = leftSupport3250,
                rightSupport3250 = rightSupport3250,
                bilateralScore3250 = bilateral3250,
                widthErr3250 = widthErr3250,
                yErr3250 = yErr3250,
                score3250 = score3250
            )
        }

        return out3250
    }

    private fun lastOnOutsideToInside3250(
        evidenceRows3250: Map<Int, Set<Int>>,
        y3250: Int,
        xOutside3250: Int,
        xInside3250: Int,
        w: Int,
        h: Int,
        rowTol3250: Int = 1
    ): Int? {
        if (w <= 0 || h <= 0) return null

        val xStart3250 = xOutside3250.coerceIn(0, w - 1)
        val xEnd3250 = xInside3250.coerceIn(0, w - 1)
        val step3250 = if (xStart3250 <= xEnd3250) 1 else -1

        var validX3250: Int? = null
        var x3250 = xStart3250

        while (
            if (step3250 > 0) {
                x3250 <= xEnd3250
            } else {
                x3250 >= xEnd3250
            }
        ) {
            if (isEvidenceOn3250(evidenceRows3250, x3250, y3250, h, rowTol3250)) {
                validX3250 = x3250
            }

            x3250 += step3250
        }

        return validX3250
    }

    private fun isEvidenceOn3250(
        evidenceRows3250: Map<Int, Set<Int>>,
        x3250: Int,
        y3250: Int,
        h: Int,
        rowTol3250: Int
    ): Boolean {
        val y03250 = (y3250 - rowTol3250).coerceIn(0, h - 1)
        val y13250 = (y3250 + rowTol3250).coerceIn(0, h - 1)

        for (yy3250 in y03250..y13250) {
            if (evidenceRows3250[yy3250]?.contains(x3250) == true) {
                return true
            }
        }

        return false
    }

    private fun supportAround3250(
        evidenceRows3250: Map<Int, Set<Int>>,
        x3250: Int,
        y3250: Int,
        h: Int,
        xRadius3250: Int = 1,
        yRadius3250: Int = 3
    ): Float {
        val y03250 = (y3250 - yRadius3250).coerceIn(0, h - 1)
        val y13250 = (y3250 + yRadius3250).coerceIn(0, h - 1)

        var total3250 = 0
        var hit3250 = 0

        for (yy3250 in y03250..y13250) {
            total3250++

            val row3250 = evidenceRows3250[yy3250] ?: continue

            var rowHit3250 = false

            for (xx3250 in (x3250 - xRadius3250)..(x3250 + xRadius3250)) {
                if (row3250.contains(xx3250)) {
                    rowHit3250 = true
                    break
                }
            }

            if (rowHit3250) {
                hit3250++
            }
        }

        return if (total3250 > 0) {
            hit3250.toFloat() / total3250.toFloat()
        } else {
            0f
        }
    }

    private fun yRangeAround3250(
        centerY3250: Float,
        tolPx3250: Float,
        h: Int
    ): List<Int> {
        if (h <= 0) return emptyList()

        val cy3250 =
            centerY3250
                .roundToInt()
                .coerceIn(0, h - 1)

        val tol3250 =
            tolPx3250
                .roundToInt()
                .coerceAtLeast(1)

        val y03250 = (cy3250 - tol3250).coerceIn(0, h - 1)
        val y13250 = (cy3250 + tol3250).coerceIn(0, h - 1)

        return (y03250..y13250).toList()
    }

    private data class EvidenceRowsSourceResult3250(
        val rows3250: Map<Int, Set<Int>>,
        val source3250: String,
        val selectedPolys3250: Int,
        val selectedPts3250: Int,
        val fallbackUsed3250: Boolean
    )

    @Suppress("UNUSED_PARAMETER")
    private fun buildEvidenceRowsFromIndexedSourcePolys3250(
        priorFragments3250: List<IrisRadialHole3250.RadialIndexedFragment3250>,
        sourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        fallbackFragments3250: List<List<PointF>>,
        fallbackSource3250: String,
        w: Int,
        h: Int,
        y0: Int,
        y1: Int
    ): EvidenceRowsSourceResult3250 {
        val indexedVerticalDiagonalPrior3250 =
            priorFragments3250.filter { fragment3250 ->
                fragment3250.accepted3250 &&
                        (
                                fragment3250.orientation3250 == "VERTICAL" ||
                                        fragment3250.orientation3250 == "DIAGONAL"
                                )
            }

        val indexedAllPrior3250 =
            priorFragments3250.filter { it.accepted3250 }

        val useVerticalDiagonalPrior3250 =
            indexedVerticalDiagonalPrior3250.sumOf { it.pointsLocal3250.size } >= 12

        val indexedPrior3250 =
            if (useVerticalDiagonalPrior3250) {
                indexedVerticalDiagonalPrior3250
            } else {
                indexedAllPrior3250
            }

        /*
         * Regla oficial:
         * sourcePolyIndex3250 sólo identifica origen/auditoría.
         * NO habilita medir la source poly completa, porque reabre outer/top/patilla.
         *
         * La evidencia medible para XLine son los FIRST-HIT fragments aceptados
         * por radial, ya recortados.
         */
        val selectedIndexedFragmentsPts3250 =
            indexedPrior3250
                .map { fragment3250 -> fragment3250.pointsLocal3250 }
                .filter { pts3250 -> pts3250.size >= 2 }

        if (indexedPrior3250.isNotEmpty()) {
            if (selectedIndexedFragmentsPts3250.isNotEmpty()) {
                val indexedRows3250 =
                    buildEvidenceRows3250(
                        fragments3250 = selectedIndexedFragmentsPts3250,
                        w = w,
                        h = h,
                        y0 = y0,
                        y1 = y1
                    )

                if (indexedRows3250.isNotEmpty()) {
                    val selectedPts3250 =
                        selectedIndexedFragmentsPts3250.sumOf { it.size }

                    val source3250 =
                        if (useVerticalDiagonalPrior3250) {
                            "INDEXED_FIRST_FRAGMENTS_VERTICAL_DIAGONAL"
                        } else {
                            "INDEXED_FIRST_FRAGMENTS_ALL_ACCEPTED"
                        }

                    return EvidenceRowsSourceResult3250(
                        rows3250 = indexedRows3250,
                        source3250 = source3250,
                        selectedPolys3250 = selectedIndexedFragmentsPts3250.size,
                        selectedPts3250 = selectedPts3250,
                        fallbackUsed3250 = false
                    )
                }
            }

            /*
             * Si existe prior indexed aceptado pero no produce rows dentro de la
             * ventana, NO cae al fallback: caer al fallback puede volver a medir
             * source/fallback completo y enganchar exterior.
             */
            return EvidenceRowsSourceResult3250(
                rows3250 = emptyMap(),
                source3250 = "INDEXED_FIRST_FRAGMENTS_EMPTY_NO_FALLBACK",
                selectedPolys3250 = selectedIndexedFragmentsPts3250.size,
                selectedPts3250 = selectedIndexedFragmentsPts3250.sumOf { it.size },
                fallbackUsed3250 = false
            )
        }

        /*
         * Fallback permitido sólo si no hay ningún indexed prior aceptado.
         * Mantiene compatibilidad con llamadas viejas, pero no pisa autoridad radial.
         */
        val fallbackRows3250 =
            buildEvidenceRows3250(
                fragments3250 = fallbackFragments3250,
                w = w,
                h = h,
                y0 = y0,
                y1 = y1
            )

        return EvidenceRowsSourceResult3250(
            rows3250 = fallbackRows3250,
            source3250 = "FALLBACK_FIRST_FRAGMENTS_$fallbackSource3250",
            selectedPolys3250 = 0,
            selectedPts3250 = fallbackFragments3250.sumOf { it.size },
            fallbackUsed3250 = true
        )
    }

    private fun buildEvidenceRows3250(
        fragments3250: List<List<PointF>>,
        w: Int,
        h: Int,
        y0: Int,
        y1: Int
    ): Map<Int, Set<Int>> {
        if (w <= 0 || h <= 0) return emptyMap()

        val y03250 = y0.coerceIn(0, h - 1)
        val y13250 = y1.coerceIn(0, h - 1)

        if (y13250 < y03250) return emptyMap()

        val rows3250 = HashMap<Int, MutableSet<Int>>()

        fun add3250(x3250: Int, y3250: Int) {
            if (x3250 !in 0 until w) return
            if (y3250 !in y03250..y13250) return

            rows3250
                .getOrPut(y3250) { linkedSetOf() }
                .add(x3250)
        }

        for (frag3250 in fragments3250) {
            val pts3250 =
                frag3250
                    .filter { p3250 ->
                        p3250.x.isFinite() &&
                                p3250.y.isFinite() &&
                                p3250.x >= 0f &&
                                p3250.x < w.toFloat() &&
                                p3250.y >= y03250.toFloat() &&
                                p3250.y <= y13250.toFloat()
                    }

            if (pts3250.isEmpty()) continue

            for (i3250 in pts3250.indices) {
                val p3250 = pts3250[i3250]

                add3250(
                    p3250.x.roundToInt(),
                    p3250.y.roundToInt()
                )

                if (i3250 == 0) continue

                val a3250 = pts3250[i3250 - 1]
                val b3250 = pts3250[i3250]

                val dx3250 = b3250.x - a3250.x
                val dy3250 = b3250.y - a3250.y

                val linkOk3250 =
                    abs(dx3250) <= TANGENT_MAX_EVIDENCE_LINK_DX_3250 &&
                            abs(dy3250) <= TANGENT_MAX_EVIDENCE_LINK_DY_3250

                if (!linkOk3250) {
                    // Punto sí, puente falso no. Evita dibujar una continuidad inventada
                    // entre dos tramos de arco separados o entre arco y borde ajeno.
                    continue
                }

                val steps3250 =
                    maxOf(abs(dx3250), abs(dy3250))
                        .roundToInt()
                        .coerceAtLeast(1)

                for (s3250 in 0..steps3250) {
                    val t3250 = s3250.toFloat() / steps3250.toFloat()

                    val x3250 = a3250.x + dx3250 * t3250
                    val y3250 = a3250.y + dy3250 * t3250

                    add3250(
                        x3250.roundToInt(),
                        y3250.roundToInt()
                    )
                }
            }
        }

        return rows3250.mapValues { it.value.toSet() }
    }

    private fun selectExpectedHboxSample3250(
        samples3250: List<WidthSample3250>,
        expectedY3250: Float,
        expectedWidthPx3250: Float,
        expectedWidthTolPx3250: Float
    ): WidthSample3250? {
        if (samples3250.isEmpty()) return null
        if (!expectedY3250.isFinite()) return null
        if (!expectedWidthPx3250.isFinite() || expectedWidthPx3250 <= 20f) return null
        if (!expectedWidthTolPx3250.isFinite() || expectedWidthTolPx3250 <= 0f) return null

        val compatible3250 =
            samples3250.filter { s3250 ->
                s3250.widthPx.isFinite() &&
                        s3250.widthPx > 20f &&
                        abs(s3250.widthPx - expectedWidthPx3250) <= expectedWidthTolPx3250
            }

        if (compatible3250.isEmpty()) return null

        return compatible3250.minByOrNull { s3250 ->
            val yErr3250 = abs(s3250.y.toFloat() - expectedY3250)
            val wErr3250 = abs(s3250.widthPx - expectedWidthPx3250)

            yErr3250 + wErr3250 * 2f
        }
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

    private fun bboxWidthMm3250(ptsMm3250: List<PointF>): Float {
        val xs3250 = ptsMm3250.map { it.x }.filter { it.isFinite() }
        if (xs3250.size < 2) return Float.NaN
        return xs3250.maxOrNull()!! - xs3250.minOrNull()!!
    }

    private fun bboxHeightMm3250(ptsMm3250: List<PointF>): Float {
        val ys3250 = ptsMm3250.map { it.y }.filter { it.isFinite() }
        if (ys3250.size < 2) return Float.NaN
        return ys3250.maxOrNull()!! - ys3250.minOrNull()!!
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
            reason3250 = reason3250,
            cirBottomLimitYRaw3250 = Float.NaN,
            cirTopLimitYRaw3250 = Float.NaN,
            cirBottomLimitY3250 = Float.NaN,
            cirTopLimitY3250 = Float.NaN,
            yAuthority3250 = "NO_Y_AUTHORITY",
            yReason3250 = "height_not_measured_fil_inferred"
        )
    }

    private fun yOffsetsAroundZero3250(
        radius3250: Int
    ): List<Int> {
        val out3250 = ArrayList<Int>()
        out3250 += 0

        for (d3250 in 1..radius3250) {
            out3250 += -d3250
            out3250 += d3250
        }

        return out3250
    }

    private fun dumpScanner3250(
        ctx3250: Context,
        eye3250: String,
        grayU83250: ByteArray,
        radialFirstPts3250: List<PointF>,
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

            val pFirstHit3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 255, 80, 80)
                style = Paint.Style.FILL
                strokeWidth = 2f
            }

            val pLeft3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 0, 140, 255)
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }

            val pRight3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 255, 0, 220)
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

            val labelPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                strokeWidth = 2f
                style = Paint.Style.FILL
            }

            for (p3250 in radialFirstPts3250) {
                canvas3250.drawCircle(
                    p3250.x,
                    p3250.y,
                    2.5f,
                    pFirstHit3250
                )
            }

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

            canvas3250.drawText(
                "FIRST_HIT pts=${radialFirstPts3250.size} HEIGHT=FIL_INFERRED GUARD=TANGENT",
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
