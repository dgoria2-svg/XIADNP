package com.dg.precaldnp.facepipeline.seed

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * HoleBoundaryResolver3250
 *
 * Contrato:
 * - Consume la salida radial first/second.
 * - Puede hacer un barrido horizontal limpio sobre las mismas polilíneas oficiales.
 * - No usa proposal.
 * - No usa grid.
 * - No usa scanner viejo.
 * - No clasifica inner/outer.
 *
 * Devuelve métricas útiles para seed:
 * - left/right/nasal/temporal boundary
 * - yPx
 * - widthPx
 * - centerX
 * - pxPerMmSeed
 * - FIL colocado inferido desde la línea de ancho del agujero
 */
object HoleBoundaryResolver3250 {

    private const val TAG = "HoleBoundaryResolver3250"

     class Input3250(
        val eye3250: String,
        val roiW3250: Int,
        val roiH3250: Int,

        val radial3250: IrisRadialHole3250.RadialFirstSecondResult3250,
        val sourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,

        val pupilLocal3250: PointF,

        /**
         * FIL en mm, sin clasificar. Se usa solo después de encontrar el agujero
         * para inferir escala y posición.
         */
        val filPtsMm3250: List<PointF>,

        /**
         * Sólo tolerancias / bandas. No es autoridad final.
         */
        val pxPerMmGuess3250: Float,
        val hboxInnerMm3250: Float,
        val vboxInnerMm3250: Float,

        val ctx3250: Context? = null,
        val grayRoiU83250: ByteArray? = null,
        val debugDump3250: Boolean = false,
        val dumpName3250: String = "HOLE_BOUNDARY_SEED.png"
    )

    data class Result3250(
        val valid3250: Boolean,

        val yPx3250: Float,
        val leftX3250: Float,
        val rightX3250: Float,
        val nasalX3250: Float,
        val temporalX3250: Float,
        val widthPx3250: Float,
        val centerX3250: Float,

        val topY3250: Float,
        val bottomY3250: Float,

        val filReferenceYmm3250: Float,
        val filReferenceCenterMm3250: Float,
        val filReferenceWidthMm3250: Float,

        val pxPerMmSeed3250: Float,

        /**
         * Punto local donde cae el origen mm del FIL: mm(0,0).
         * Esto reemplaza el viejo seed/anchor ambiguo.
         */
        val filOriginLocal3250: PointF?,

        /**
         * Punto local observado correspondiente al centro de la línea FIL usada.
         */
        val filReferenceLocal3250: PointF?,

        /**
         * FIL ya colocado en coordenadas ROI-local con pxPerMmSeed.
         */
        val placedFilPtsLocal3250: List<PointF>,

        val source3250: String,
        val leftSupport3250: Int,
        val rightSupport3250: Int,
        val horizontalSupport3250: Int,
        val radialVerticalSupport3250: Int,

        val reason3250: String
    )

    private data class BoundarySample3250(
        val yPx3250: Float,
        val leftX3250: Float,
        val rightX3250: Float,
        val widthPx3250: Float,
        val centerX3250: Float,
        val leftSupport3250: Int,
        val rightSupport3250: Int,
        val horizontalSupport3250: Int,
        val radialVerticalSupport3250: Int,
        val score3250: Float,
        val source3250: String
    )

    private data class PolySegment3250(
        val a3250: PointF,
        val b3250: PointF,
        val polyIndex3250: Int,
        val segIndex3250: Int
    )

    private data class FilWidthLine3250(
        val yMm3250: Float,
        val leftMm3250: Float,
        val rightMm3250: Float,
        val widthMm3250: Float,
        val centerMm3250: Float
    )

    fun resolve3250(input3250: Input3250): Result3250 {
        val invalid3250 = invalidReason3250(input3250)
        if (invalid3250 != null) {
            val result3250 = emptyResult3250(invalid3250)
            logResult3250(input3250.eye3250, result3250)
            return result3250
        }

        val topBottom3250 =
            inferTopBottomFromRadialHorizontalFirst3250(
                radial3250 = input3250.radial3250,
                pupil3250 = input3250.pupilLocal3250
            )

        val observedProfile3250 =
            buildObservedWidthProfileByVerticalSweep3250(
                input3250 = input3250,
                topY3250 = topBottom3250.first,
                bottomY3250 = topBottom3250.second
            )

        val sample3250 =
            selectObservedHboxCoherentMax3250(
                samples3250 = observedProfile3250,
                input3250 = input3250
            )

               if (sample3250 == null) {
            val result3250 =
                emptyResult3250("no_hole_boundary_sample").copy(
                    topY3250 = topBottom3250.first,
                    bottomY3250 = topBottom3250.second
                )
            logResult3250(input3250.eye3250, result3250)
            return result3250
        }

        val filLine3250 =
            findMaxWidthFilLine3250(
                filPtsMm3250 = input3250.filPtsMm3250,
                fallbackHboxMm3250 = input3250.hboxInnerMm3250
            )

        if (filLine3250 == null || filLine3250.widthMm3250 <= 1f) {
            val result3250 =
                emptyResult3250("no_fil_width_line").copy(
                    yPx3250 = sample3250.yPx3250,
                    leftX3250 = sample3250.leftX3250,
                    rightX3250 = sample3250.rightX3250,
                    widthPx3250 = sample3250.widthPx3250,
                    centerX3250 = sample3250.centerX3250,
                    topY3250 = topBottom3250.first,
                    bottomY3250 = topBottom3250.second,
                    source3250 = sample3250.source3250
                )
            logResult3250(input3250.eye3250, result3250)
            return result3250
        }

        val pxmm3250 =
            sample3250.widthPx3250 / filLine3250.widthMm3250

        val pxmmOk3250 =
            pxmm3250.isFinite() && pxmm3250 > 0.5f

        if (!pxmmOk3250) {
            val result3250 =
                emptyResult3250("invalid_pxmm_from_boundary").copy(
                    yPx3250 = sample3250.yPx3250,
                    leftX3250 = sample3250.leftX3250,
                    rightX3250 = sample3250.rightX3250,
                    widthPx3250 = sample3250.widthPx3250,
                    centerX3250 = sample3250.centerX3250,
                    topY3250 = topBottom3250.first,
                    bottomY3250 = topBottom3250.second,
                    filReferenceYmm3250 = filLine3250.yMm3250,
                    filReferenceCenterMm3250 = filLine3250.centerMm3250,
                    filReferenceWidthMm3250 = filLine3250.widthMm3250,
                    source3250 = sample3250.source3250
                )
            logResult3250(input3250.eye3250, result3250)
            return result3250
        }

        val referenceLocal3250 =
            PointF(sample3250.centerX3250, sample3250.yPx3250)

        val originLocal3250 =
            PointF(
                sample3250.centerX3250 + (0f - filLine3250.centerMm3250) * pxmm3250,
                sample3250.yPx3250 - (0f - filLine3250.yMm3250) * pxmm3250
            )

        val placedFil3250 =
            input3250.filPtsMm3250.map { p3250 ->
                PointF(
                    sample3250.centerX3250 + (p3250.x - filLine3250.centerMm3250) * pxmm3250,
                    sample3250.yPx3250 - (p3250.y - filLine3250.yMm3250) * pxmm3250
                )
            }

        val nasalIsRight3250 =
            input3250.eye3250.startsWith("OD", ignoreCase = true)

        val nasalX3250 =
            if (nasalIsRight3250) sample3250.rightX3250 else sample3250.leftX3250

        val temporalX3250 =
            if (nasalIsRight3250) sample3250.leftX3250 else sample3250.rightX3250

        val result3250 =
            Result3250(
                valid3250 = true,

                yPx3250 = sample3250.yPx3250,
                leftX3250 = sample3250.leftX3250,
                rightX3250 = sample3250.rightX3250,
                nasalX3250 = nasalX3250,
                temporalX3250 = temporalX3250,
                widthPx3250 = sample3250.widthPx3250,
                centerX3250 = sample3250.centerX3250,

                topY3250 = topBottom3250.first,
                bottomY3250 = topBottom3250.second,

                filReferenceYmm3250 = filLine3250.yMm3250,
                filReferenceCenterMm3250 = filLine3250.centerMm3250,
                filReferenceWidthMm3250 = filLine3250.widthMm3250,

                pxPerMmSeed3250 = pxmm3250,

                filOriginLocal3250 = originLocal3250,
                filReferenceLocal3250 = referenceLocal3250,
                placedFilPtsLocal3250 = placedFil3250,

                source3250 = sample3250.source3250,
                leftSupport3250 = sample3250.leftSupport3250,
                rightSupport3250 = sample3250.rightSupport3250,
                horizontalSupport3250 = sample3250.horizontalSupport3250,
                radialVerticalSupport3250 = sample3250.radialVerticalSupport3250,

                reason3250 = "ok_hole_boundary_seed_metrics"
            )
        if (
            input3250.debugDump3250 &&
            input3250.ctx3250 != null &&
            input3250.grayRoiU83250 != null
        ) {
            dump3250(
                input3250 = input3250,
                result3250 = result3250,
                observedProfile3250 = observedProfile3250,
                name3250 = input3250.dumpName3250
            )
        }

        logResult3250(input3250.eye3250, result3250)

        return result3250
    }


    private fun invalidReason3250(input3250: Input3250): String? {
        return when {
            input3250.roiW3250 <= 4 || input3250.roiH3250 <= 4 -> "invalid_roi"
            !input3250.pupilLocal3250.x.isFinite() ||
                    !input3250.pupilLocal3250.y.isFinite() -> "invalid_pupil"
            input3250.filPtsMm3250.size < 8 -> "invalid_fil_pts"
            input3250.radial3250.rays3250.isEmpty() &&
                    input3250.sourcePolys3250.isEmpty() -> "no_radial_or_polys"
            else -> null
        }
    }

    private fun emptyResult3250(reason3250: String): Result3250 =
        Result3250(
            valid3250 = false,

            yPx3250 = Float.NaN,
            leftX3250 = Float.NaN,
            rightX3250 = Float.NaN,
            nasalX3250 = Float.NaN,
            temporalX3250 = Float.NaN,
            widthPx3250 = Float.NaN,
            centerX3250 = Float.NaN,

            topY3250 = Float.NaN,
            bottomY3250 = Float.NaN,

            filReferenceYmm3250 = Float.NaN,
            filReferenceCenterMm3250 = Float.NaN,
            filReferenceWidthMm3250 = Float.NaN,

            pxPerMmSeed3250 = Float.NaN,

            filOriginLocal3250 = null,
            filReferenceLocal3250 = null,
            placedFilPtsLocal3250 = emptyList(),

            source3250 = "NONE",
            leftSupport3250 = 0,
            rightSupport3250 = 0,
            horizontalSupport3250 = 0,
            radialVerticalSupport3250 = 0,

            reason3250 = reason3250
        )

    /**
     * Usa first horizontales sólo para inferir banda vertical útil.
     * No valida escala.
     */
    private fun inferTopBottomFromRadialHorizontalFirst3250(
        radial3250: IrisRadialHole3250.RadialFirstSecondResult3250,
        pupil3250: PointF
    ): Pair<Float, Float> {
        val topYs3250 =
            radial3250.rays3250
                .filter {
                    it.firstHit3250 != null &&
                            it.firstOrientation3250 == "HORIZONTAL" &&
                            it.firstHit3250.y < pupil3250.y
                }
                .mapNotNull { it.firstHit3250?.y }

        val bottomYs3250 =
            radial3250.rays3250
                .filter {
                    it.firstHit3250 != null &&
                            it.firstOrientation3250 == "HORIZONTAL" &&
                            it.firstHit3250.y > pupil3250.y
                }
                .mapNotNull { it.firstHit3250?.y }

        return median3250(topYs3250) to median3250(bottomYs3250)
    }
    private fun buildObservedWidthProfileByVerticalSweep3250(
        input3250: Input3250,
        topY3250: Float,
        bottomY3250: Float
    ): List<BoundarySample3250> {
        val segments3250 =
            buildSegments3250(input3250.sourcePolys3250)

        if (segments3250.isEmpty()) return emptyList()

        val pxmm3250 =
            input3250.pxPerMmGuess3250
                .takeIf { it.isFinite() && it > 0.5f }
                ?: 5f

        val vboxPxGuess3250 =
            input3250.vboxInnerMm3250
                .takeIf { it.isFinite() && it > 1f }
                ?.let { it * pxmm3250 }
                ?: (input3250.roiH3250 * 0.45f)

        val yMin3250 =
            if (topY3250.isFinite()) {
                topY3250
            } else {
                input3250.pupilLocal3250.y - vboxPxGuess3250 * 0.45f
            }.coerceIn(0f, (input3250.roiH3250 - 1).toFloat())

        val yMax3250 =
            if (bottomY3250.isFinite()) {
                bottomY3250
            } else {
                input3250.pupilLocal3250.y + vboxPxGuess3250 * 0.65f
            }.coerceIn(0f, (input3250.roiH3250 - 1).toFloat())

        if (yMax3250 <= yMin3250 + 4f) return emptyList()

        val out3250 =
            ArrayList<BoundarySample3250>()

        val startY3250 = yMin3250.roundToInt()
        val endY3250 = yMax3250.roundToInt()

        val radialYBand3250 =
            max(4f, pxmm3250 * 0.85f)

        for (yInt3250 in startY3250..endY3250) {
            val y3250 = yInt3250.toFloat()

            val xs3250 =
                horizontalIntersections3250(
                    y3250 = y3250,
                    segments3250 = segments3250
                ).sorted()

            if (xs3250.size < 2) continue

            val leftCandidates3250 =
                xs3250.filter { it < input3250.pupilLocal3250.x }

            val rightCandidates3250 =
                xs3250.filter { it > input3250.pupilLocal3250.x }

            if (leftCandidates3250.isEmpty() || rightCandidates3250.isEmpty()) continue

            val leftX3250 =
                leftCandidates3250.maxOrNull() ?: continue

            val rightX3250 =
                rightCandidates3250.minOrNull() ?: continue

            if (rightX3250 <= leftX3250) continue

            val width3250 =
                rightX3250 - leftX3250

            if (width3250 < 20f) continue

            val radialVerticalSupport3250 =
                input3250.radial3250.rays3250.count { ray3250 ->
                    ray3250.firstHit3250 != null &&
                            ray3250.firstOrientation3250 == "VERTICAL" &&
                            abs(ray3250.firstHit3250.y - y3250) <= radialYBand3250
                }

            out3250 += BoundarySample3250(
                yPx3250 = y3250,
                leftX3250 = leftX3250,
                rightX3250 = rightX3250,
                widthPx3250 = width3250,
                centerX3250 = (leftX3250 + rightX3250) * 0.5f,
                leftSupport3250 = leftCandidates3250.size,
                rightSupport3250 = rightCandidates3250.size,
                horizontalSupport3250 = xs3250.size,
                radialVerticalSupport3250 = radialVerticalSupport3250,
                score3250 = width3250,
                source3250 = "VERTICAL_SWEEP_WIDTH_PROFILE"
            )
        }

        return out3250
    }

    private fun selectObservedHboxCoherentMax3250(
        samples3250: List<BoundarySample3250>,
        input3250: Input3250
    ): BoundarySample3250? {
        val clean3250 =
            samples3250
                .filter {
                    it.yPx3250.isFinite() &&
                            it.leftX3250.isFinite() &&
                            it.rightX3250.isFinite() &&
                            it.widthPx3250.isFinite() &&
                            it.centerX3250.isFinite() &&
                            it.widthPx3250 >= 20f &&
                            it.rightX3250 > it.leftX3250
                }
                .sortedBy { it.yPx3250 }

        if (clean3250.isEmpty()) return null

        val pxmm3250 =
            input3250.pxPerMmGuess3250
                .takeIf { it.isFinite() && it > 0.5f }
                ?: 5f

        val yWindow3250 =
            max(6f, pxmm3250 * 1.25f)

        val sideTol3250 =
            max(8f, pxmm3250 * 1.75f)

        val centerTol3250 =
            max(6f, pxmm3250 * 1.25f)

        val widthTieTol3250 =
            max(1.5f, pxmm3250 * 0.30f)

        var best3250: BoundarySample3250? = null
        var bestCoherentNeighbors3250 = -1
        var bestSupport3250 = -1

        for (sample3250 in clean3250) {
            val neighbors3250 =
                clean3250.filter { other3250 ->
                    other3250 !== sample3250 &&
                            abs(other3250.yPx3250 - sample3250.yPx3250) <= yWindow3250
                }

            val coherentNeighbors3250 =
                neighbors3250.count { other3250 ->
                    abs(other3250.leftX3250 - sample3250.leftX3250) <= sideTol3250 &&
                            abs(other3250.rightX3250 - sample3250.rightX3250) <= sideTol3250 &&
                            abs(other3250.centerX3250 - sample3250.centerX3250) <= centerTol3250
                }

            /*
             * Regla:
             * - no aceptamos un pico único aislado
             * - necesitamos al menos dos vecinos coherentes cerca
             */
            if (coherentNeighbors3250 < 2) continue

            val support3250 =
                sample3250.leftSupport3250 +
                        sample3250.rightSupport3250 +
                        sample3250.horizontalSupport3250 +
                        sample3250.radialVerticalSupport3250

            val currentBest3250 = best3250

            val winsByWidth3250 =
                currentBest3250 == null ||
                        sample3250.widthPx3250 > currentBest3250.widthPx3250 + widthTieTol3250

            val winsByTie3250 =
                currentBest3250 != null &&
                        abs(sample3250.widthPx3250 - currentBest3250.widthPx3250) <= widthTieTol3250 &&
                        (
                                coherentNeighbors3250 > bestCoherentNeighbors3250 ||
                                        (
                                                coherentNeighbors3250 == bestCoherentNeighbors3250 &&
                                                        support3250 > bestSupport3250
                                                )
                                )

            if (winsByWidth3250 || winsByTie3250) {
                best3250 = sample3250
                bestCoherentNeighbors3250 = coherentNeighbors3250
                bestSupport3250 = support3250
            }
        }

        val selected3250 =
            best3250 ?: return null

        return selected3250.copy(
            source3250 = "VERTICAL_SWEEP_OBSERVED_HBOX_COHERENT_MAX",
            score3250 =
                selected3250.widthPx3250 +
                        bestCoherentNeighbors3250 * 0.10f +
                        bestSupport3250 * 0.01f
        )
    }

    /**
     * Barrido horizontal limpio, dentro del resolver.
     * No es el scanner viejo.
     *
     * Para cada Y, toma:
     * - leftX = primer cruce hacia la izquierda desde pupila
     * - rightX = primer cruce hacia la derecha desde pupila
     */
    private fun bestSampleFromHorizontalPolylineScan3250(
        input3250: Input3250,
        topY3250: Float,
        bottomY3250: Float
    ): BoundarySample3250? {
        val segments3250 =
            buildSegments3250(input3250.sourcePolys3250)

        if (segments3250.isEmpty()) return null

        val pxmm3250 =
            input3250.pxPerMmGuess3250
                .takeIf { it.isFinite() && it > 0.5f }
                ?: 5f

        val vboxPxGuess3250 =
            input3250.vboxInnerMm3250
                .takeIf { it.isFinite() && it > 1f }
                ?.let { it * pxmm3250 }
                ?: (input3250.roiH3250 * 0.45f)

        val yMin3250 =
            if (topY3250.isFinite()) {
                topY3250
            } else {
                input3250.pupilLocal3250.y - vboxPxGuess3250 * 0.45f
            }.coerceIn(0f, (input3250.roiH3250 - 1).toFloat())

        val yMax3250 =
            if (bottomY3250.isFinite()) {
                bottomY3250
            } else {
                input3250.pupilLocal3250.y + vboxPxGuess3250 * 0.65f
            }.coerceIn(0f, (input3250.roiH3250 - 1).toFloat())

        if (yMax3250 <= yMin3250 + 4f) return null

        var best3250: BoundarySample3250? = null

        val startY3250 = yMin3250.roundToInt()
        val endY3250 = yMax3250.roundToInt()

        for (yInt3250 in startY3250..endY3250) {
            val y3250 = yInt3250.toFloat()

            val xs3250 =
                horizontalIntersections3250(
                    y3250 = y3250,
                    segments3250 = segments3250
                ).sorted()

            if (xs3250.size < 2) continue

            val leftCandidates3250 =
                xs3250.filter { it < input3250.pupilLocal3250.x }

            val rightCandidates3250 =
                xs3250.filter { it > input3250.pupilLocal3250.x }

            if (leftCandidates3250.isEmpty() || rightCandidates3250.isEmpty()) continue

            val leftX3250 =
                leftCandidates3250.maxOrNull() ?: continue

            val rightX3250 =
                rightCandidates3250.minOrNull() ?: continue

            if (rightX3250 <= leftX3250) continue

            val width3250 =
                rightX3250 - leftX3250

            if (width3250 < 20f) continue

            val radialVerticalSupport3250 =
                input3250.radial3250.rays3250.count { ray3250 ->
                    ray3250.firstHit3250 != null &&
                            ray3250.firstOrientation3250 == "VERTICAL" &&
                            abs(ray3250.firstHit3250.y - y3250) <= max(4f, pxmm3250 * 0.85f)
                }

            val score3250 =
                width3250 +
                        xs3250.size * 0.35f +
                        radialVerticalSupport3250 * 1.50f

            val sample3250 =
                BoundarySample3250(
                    yPx3250 = y3250,
                    leftX3250 = leftX3250,
                    rightX3250 = rightX3250,
                    widthPx3250 = width3250,
                    centerX3250 = (leftX3250 + rightX3250) * 0.5f,
                    leftSupport3250 = leftCandidates3250.size,
                    rightSupport3250 = rightCandidates3250.size,
                    horizontalSupport3250 = xs3250.size,
                    radialVerticalSupport3250 = radialVerticalSupport3250,
                    score3250 = score3250,
                    source3250 = "POLY_HORIZONTAL_FIRST_SCAN_WIDTH"
                )

            if (
                best3250 == null ||
                sample3250.score3250 > best3250.score3250
            ) {
                best3250 = sample3250
            }
        }

        return best3250
    }

    private fun findMaxWidthFilLine3250(
        filPtsMm3250: List<PointF>,
        fallbackHboxMm3250: Float
    ): FilWidthLine3250? {
        if (filPtsMm3250.size < 3) return null

        val box3250 =
            bboxOf3250(filPtsMm3250) ?: return null

        val yMin3250 = box3250.top
        val yMax3250 = box3250.bottom

        if (!yMin3250.isFinite() || !yMax3250.isFinite()) return null

        val step3250 =
            max(0.10f, (yMax3250 - yMin3250) / 180f)

        var y3250 = yMin3250
        var best3250: FilWidthLine3250? = null

        val segments3250 =
            buildPointSegmentsClosed3250(filPtsMm3250)

        while (y3250 <= yMax3250) {
            val xs3250 =
                horizontalIntersectionsPointSegments3250(
                    y3250 = y3250,
                    segments3250 = segments3250
                ).sorted()

            if (xs3250.size >= 2) {
                val left3250 = xs3250.first()
                val right3250 = xs3250.last()
                val width3250 = right3250 - left3250

                if (width3250.isFinite() && width3250 > 1f) {
                    val line3250 =
                        FilWidthLine3250(
                            yMm3250 = y3250,
                            leftMm3250 = left3250,
                            rightMm3250 = right3250,
                            widthMm3250 = width3250,
                            centerMm3250 = (left3250 + right3250) * 0.5f
                        )

                    if (
                        best3250 == null ||
                        line3250.widthMm3250 > best3250.widthMm3250
                    ) {
                        best3250 = line3250
                    }
                }
            }

            y3250 += step3250
        }

        if (best3250 != null) return best3250

        val widthFallback3250 =
            fallbackHboxMm3250.takeIf { it.isFinite() && it > 1f }
                ?: box3250.width()

        return FilWidthLine3250(
            yMm3250 = 0f,
            leftMm3250 = -widthFallback3250 * 0.5f,
            rightMm3250 = widthFallback3250 * 0.5f,
            widthMm3250 = widthFallback3250,
            centerMm3250 = 0f
        )
    }

    private fun buildSegments3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): List<PolySegment3250> {
        val out3250 = ArrayList<PolySegment3250>()

        polys3250.forEachIndexed { polyIndex3250, poly3250 ->
            val pts3250 = poly3250.pointsLocal
            if (pts3250.size < 2) return@forEachIndexed

            for (i3250 in 1 until pts3250.size) {
                val a3250 = pts3250[i3250 - 1]
                val b3250 = pts3250[i3250]

                if (
                    a3250.x.isFinite() &&
                    a3250.y.isFinite() &&
                    b3250.x.isFinite() &&
                    b3250.y.isFinite()
                ) {
                    out3250 += PolySegment3250(
                        a3250 = a3250,
                        b3250 = b3250,
                        polyIndex3250 = polyIndex3250,
                        segIndex3250 = i3250 - 1
                    )
                }
            }
        }

        return out3250
    }

    private fun horizontalIntersections3250(
        y3250: Float,
        segments3250: List<PolySegment3250>
    ): List<Float> {
        val xs3250 = ArrayList<Float>()

        for (seg3250 in segments3250) {
            val y13250 = seg3250.a3250.y
            val y23250 = seg3250.b3250.y

            if ((y3250 < min(y13250, y23250)) || (y3250 > max(y13250, y23250))) {
                continue
            }

            val dy3250 = y23250 - y13250
            if (abs(dy3250) < 1e-4f) continue

            val t3250 = (y3250 - y13250) / dy3250
            if (t3250 < 0f || t3250 > 1f) continue

            val x3250 =
                seg3250.a3250.x + (seg3250.b3250.x - seg3250.a3250.x) * t3250

            if (!x3250.isFinite()) continue
            if (xs3250.any { abs(it - x3250) < 0.75f }) continue

            xs3250 += x3250
        }

        return xs3250
    }

    private fun buildPointSegmentsClosed3250(
        pts3250: List<PointF>
    ): List<Pair<PointF, PointF>> {
        val out3250 = ArrayList<Pair<PointF, PointF>>()

        if (pts3250.size < 2) return out3250

        for (i3250 in pts3250.indices) {
            val a3250 = pts3250[i3250]
            val b3250 = pts3250[(i3250 + 1) % pts3250.size]

            if (
                a3250.x.isFinite() &&
                a3250.y.isFinite() &&
                b3250.x.isFinite() &&
                b3250.y.isFinite()
            ) {
                out3250 += a3250 to b3250
            }
        }

        return out3250
    }

    private fun horizontalIntersectionsPointSegments3250(
        y3250: Float,
        segments3250: List<Pair<PointF, PointF>>
    ): List<Float> {
        val xs3250 = ArrayList<Float>()

        for ((a3250, b3250) in segments3250) {
            val y13250 = a3250.y
            val y23250 = b3250.y

            if ((y3250 < min(y13250, y23250)) || (y3250 > max(y13250, y23250))) {
                continue
            }

            val dy3250 = y23250 - y13250
            if (abs(dy3250) < 1e-4f) continue

            val t3250 = (y3250 - y13250) / dy3250
            if (t3250 < 0f || t3250 > 1f) continue

            val x3250 =
                a3250.x + (b3250.x - a3250.x) * t3250

            if (!x3250.isFinite()) continue
            if (xs3250.any { abs(it - x3250) < 0.01f }) continue

            xs3250 += x3250
        }

        return xs3250
    }

    private fun bboxOf3250(
        points3250: List<PointF>
    ): RectF? {
        if (points3250.isEmpty()) return null

        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        for (p3250 in points3250) {
            if (!p3250.x.isFinite() || !p3250.y.isFinite()) continue

            if (p3250.x < minX3250) minX3250 = p3250.x
            if (p3250.y < minY3250) minY3250 = p3250.y
            if (p3250.x > maxX3250) maxX3250 = p3250.x
            if (p3250.y > maxY3250) maxY3250 = p3250.y
        }

        if (
            !minX3250.isFinite() ||
            !minY3250.isFinite() ||
            !maxX3250.isFinite() ||
            !maxY3250.isFinite()
        ) {
            return null
        }

        if (maxX3250 - minX3250 < 1f || maxY3250 - minY3250 < 1f) {
            return null
        }

        return RectF(minX3250, minY3250, maxX3250, maxY3250)
    }

    private fun median3250(values3250: List<Float>): Float {
        val clean3250 =
            values3250.filter { it.isFinite() }.sorted()

        if (clean3250.isEmpty()) return Float.NaN

        val mid3250 = clean3250.size / 2

        return if (clean3250.size % 2 == 1) {
            clean3250[mid3250]
        } else {
            (clean3250[mid3250 - 1] + clean3250[mid3250]) * 0.5f
        }
    }

    private fun fmt13250(v3250: Float?): String =
        if (v3250 != null && v3250.isFinite()) {
            String.format(Locale.US, "%.1f", v3250)
        } else {
            "NaN"
        }

    private fun fmt33250(v3250: Float?): String =
        if (v3250 != null && v3250.isFinite()) {
            String.format(Locale.US, "%.3f", v3250)
        } else {
            "NaN"
        }

    private fun formatPoint3250(p3250: PointF?): String =
        if (
            p3250 != null &&
            p3250.x.isFinite() &&
            p3250.y.isFinite()
        ) {
            "(${fmt13250(p3250.x)},${fmt13250(p3250.y)})"
        } else {
            "(NaN,NaN)"
        }

    private fun logResult3250(
        eye3250: String,
        result3250: Result3250
    ) {
        Log.d(
            TAG,
            "HOLE_BOUNDARY_RESOLVER3250[$eye3250] " +
                    "valid=${result3250.valid3250} " +
                    "source=${result3250.source3250} " +
                    "y=${fmt13250(result3250.yPx3250)} " +
                    "leftX=${fmt13250(result3250.leftX3250)} " +
                    "rightX=${fmt13250(result3250.rightX3250)} " +
                    "nasalX=${fmt13250(result3250.nasalX3250)} " +
                    "temporalX=${fmt13250(result3250.temporalX3250)} " +
                    "widthPx=${fmt13250(result3250.widthPx3250)} " +
                    "centerX=${fmt13250(result3250.centerX3250)} " +
                    "topY=${fmt13250(result3250.topY3250)} " +
                    "bottomY=${fmt13250(result3250.bottomY3250)} " +
                    "filYmm=${fmt13250(result3250.filReferenceYmm3250)} " +
                    "filWidthMm=${fmt13250(result3250.filReferenceWidthMm3250)} " +
                    "filCenterMm=${fmt13250(result3250.filReferenceCenterMm3250)} " +
                    "pxmm=${fmt33250(result3250.pxPerMmSeed3250)} " +
                    "origin=${formatPoint3250(result3250.filOriginLocal3250)} " +
                    "refLocal=${formatPoint3250(result3250.filReferenceLocal3250)} " +
                    "leftSupport=${result3250.leftSupport3250} " +
                    "rightSupport=${result3250.rightSupport3250} " +
                    "hSupport=${result3250.horizontalSupport3250} " +
                    "radialVSupport=${result3250.radialVerticalSupport3250} " +
                    "reason=${result3250.reason3250}"
        )
    }
    private fun dump3250(
        input3250: Input3250,
        result3250: Result3250,
        observedProfile3250: List<BoundarySample3250>,
        name3250: String
    ): String? {
        val ctx3250 = input3250.ctx3250 ?: return null
        val gray3250 = input3250.grayRoiU83250 ?: return null

        if (input3250.roiW3250 <= 0 || input3250.roiH3250 <= 0) return null
        if (gray3250.size < input3250.roiW3250 * input3250.roiH3250) return null

        val bmp3250 = createBitmap(input3250.roiW3250, input3250.roiH3250)
        val canvas3250 = Canvas(bmp3250)

        val px3250 = IntArray(input3250.roiW3250 * input3250.roiH3250)

        for (i3250 in px3250.indices) {
            val g3250 = gray3250[i3250].toInt() and 0xFF
            px3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }

        bmp3250.setPixels(
            px3250,
            0,
            input3250.roiW3250,
            0,
            0,
            input3250.roiW3250,
            input3250.roiH3250
        )

        val pSource3250 = stroke3250(Color.argb(110, 0, 255, 0), 1.0f)
        val pFirstV3250 = fill3250(Color.rgb(255, 0, 255))
        val pFirstH3250 = fill3250(Color.rgb(0, 255, 255))
        val pSecond3250 = fill3250(Color.rgb(255, 220, 0))
        val pSeedLine3250 = stroke3250(Color.rgb(255, 80, 0), 5.0f)
        val pFil3250 = stroke3250(Color.rgb(0, 120, 255), 2.6f)
        val pCenter3250 = stroke3250(Color.WHITE, 3.0f)
        val pTopBottom3250 = stroke3250(Color.YELLOW, 2.0f)
        val pProfile3250 = stroke3250(Color.argb(90, 255, 255, 255), 1.0f)
        val pProfileStrong3250 = stroke3250(Color.argb(150, 0, 255, 255), 1.6f)

        val pText3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                style = Paint.Style.FILL
            }

        for (poly3250 in input3250.sourcePolys3250) {
            drawPath3250(
                canvas3250 = canvas3250,
                pts3250 = poly3250.pointsLocal,
                paint3250 = pSource3250,
                close3250 = false
            )
        }

        input3250.radial3250.firstVerticalPts3250.forEach { p3250 ->
            canvas3250.drawCircle(p3250.x, p3250.y, 2.4f, pFirstV3250)
        }

        input3250.radial3250.firstHorizontalPts3250.forEach { p3250 ->
            canvas3250.drawCircle(p3250.x, p3250.y, 2.4f, pFirstH3250)
        }

        input3250.radial3250.secondPts3250.forEach { p3250 ->
            canvas3250.drawCircle(p3250.x, p3250.y, 2.2f, pSecond3250)
        }
        for (sample3250 in observedProfile3250) {
            val paint3250 =
                if (sample3250.radialVerticalSupport3250 > 0) {
                    pProfileStrong3250
                } else {
                    pProfile3250
                }

            canvas3250.drawLine(
                sample3250.leftX3250,
                sample3250.yPx3250,
                sample3250.rightX3250,
                sample3250.yPx3250,
                paint3250
            )
        }

        if (result3250.valid3250) {
            canvas3250.drawLine(
                result3250.leftX3250,
                result3250.yPx3250,
                result3250.rightX3250,
                result3250.yPx3250,
                pSeedLine3250
            )

            drawCross3250(canvas3250, PointF(result3250.leftX3250, result3250.yPx3250), pSeedLine3250)
            drawCross3250(canvas3250, PointF(result3250.rightX3250, result3250.yPx3250), pSeedLine3250)
            drawCross3250(canvas3250, PointF(result3250.centerX3250, result3250.yPx3250), pCenter3250)

            if (result3250.topY3250.isFinite()) {
                canvas3250.drawLine(
                    0f,
                    result3250.topY3250,
                    input3250.roiW3250.toFloat(),
                    result3250.topY3250,
                    pTopBottom3250
                )
            }

            if (result3250.bottomY3250.isFinite()) {
                canvas3250.drawLine(
                    0f,
                    result3250.bottomY3250,
                    input3250.roiW3250.toFloat(),
                    result3250.bottomY3250,
                    pTopBottom3250
                )
            }

            drawPath3250(
                canvas3250 = canvas3250,
                pts3250 = result3250.placedFilPtsLocal3250,
                paint3250 = pFil3250,
                close3250 = true
            )
        }

        val lines3250 =
            listOf(
                "HOLE_BOUNDARY_SEED ${input3250.eye3250}",
                "valid=${result3250.valid3250} source=${result3250.source3250}",
                "y=${fmt13250(result3250.yPx3250)} left=${fmt13250(result3250.leftX3250)} right=${fmt13250(result3250.rightX3250)}",
                "widthPx=${fmt13250(result3250.widthPx3250)} centerX=${fmt13250(result3250.centerX3250)}",
                "filWidthMm=${fmt13250(result3250.filReferenceWidthMm3250)} pxmm=${fmt33250(result3250.pxPerMmSeed3250)}",
                "profile=${observedProfile3250.size} firstV=${input3250.radial3250.firstVerticalPts3250.size} firstH=${input3250.radial3250.firstHorizontalPts3250.size} second=${input3250.radial3250.secondPts3250.size}",
                "reason=${result3250.reason3250}"
            )

        var yText3250 = 24f
        for (line3250 in lines3250) {
            canvas3250.drawText(line3250, 10f, yText3250, pText3250)
            yText3250 += 26f
        }

        val uri3250 =
            EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
                context = ctx3250,
                bitmap = bmp3250,
                name = name3250
            )

        Log.d(
            TAG,
            "HOLE_BOUNDARY_SEED_DUMP3250[${input3250.eye3250}] name=$name3250 uri=$uri3250"
        )

        return uri3250
    }
    private fun drawCross3250(
        canvas3250: Canvas,
        p3250: PointF,
        paint3250: Paint,
        r3250: Float = 8f
    ) {
        canvas3250.drawLine(
            p3250.x - r3250,
            p3250.y,
            p3250.x + r3250,
            p3250.y,
            paint3250
        )

        canvas3250.drawLine(
            p3250.x,
            p3250.y - r3250,
            p3250.x,
            p3250.y + r3250,
            paint3250
        )
    }
    private fun stroke3250(
        color3250: Int,
        width3250: Float
    ): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = width3250
        }

    private fun fill3250(
        color3250: Int
    ): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.FILL
        }

    private fun drawPath3250(
        canvas3250: Canvas,
        pts3250: List<PointF>,
        paint3250: Paint,
        close3250: Boolean
    ) {
        if (pts3250.size < 2) return

        for (i3250 in 1 until pts3250.size) {
            canvas3250.drawLine(
                pts3250[i3250 - 1].x,
                pts3250[i3250 - 1].y,
                pts3250[i3250].x,
                pts3250[i3250].y,
                paint3250
            )
        }

        if (close3250 && pts3250.size > 2) {
            canvas3250.drawLine(
                pts3250.last().x,
                pts3250.last().y,
                pts3250.first().x,
                pts3250.first().y,
                paint3250
            )
        }
    }
}
