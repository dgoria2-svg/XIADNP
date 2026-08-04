package com.dg.precaldnp.vision

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Auditoria previa al EdgeMap.
 *
 * VERSION CORREGIDA 3 PAREDES + BARRIDO HORIZONTAL DESDE MIDLINE
 * + BARRIDO VERTICAL DENTRO DEL HUECO HORIZONTAL.
 * ONNX aporta evidencia parcial de paredes por ojo. Con tres paredes se
 * reconstruye el box HBOX x VBOX del FIL, conservando rigidamente su forma:
 * solo recibe una escala uniforme y una traslacion. No produce px/mm oficial
 * ni alimenta metricas.
 */
object FilOnnxFrontGuide3250 {

    data class EyeBounds3250(
        val valid3250: Boolean,
        val eye3250: String,
        val outerRect3250: RectF,
        val innerRect3250: RectF,
        val targetRect3250: RectF,
        val sourcePixels3250: Int,
        val reason3250: String,
        val observedWalls3250: String = "",
        val observedWallCount3250: Int = 0,
        val marginPx3250: Float = Float.NaN,
        val maxResidualPx3250: Float = Float.NaN
    )

    data class EyePlacement3250(
        val bounds3250: EyeBounds3250,
        val filPtsCrop3250: List<PointF>,
        val uniformScale3250: Float,
        val centerCrop3250: PointF
    )

    data class Result3250(
        val valid3250: Boolean,
        val od3250: EyePlacement3250?,
        val oi3250: EyePlacement3250?,
        val frontMask3250: FrontMaskResult3250?,
        val debugBitmap3250: Bitmap,
        val reason3250: String,
        val odBounds3250: EyeBounds3250? = null,
        val oiBounds3250: EyeBounds3250? = null
    )

    private data class AxisRun3250(
        val start3250: Int,
        val end3250: Int,
        val support3250: Int,
        val orthMin3250: Int,
        val orthMax3250: Int
    ) {
        val center3250: Float
            get() = (start3250 + end3250) * 0.5f

        val orthSpan3250: Int
            get() = (orthMax3250 - orthMin3250 + 1).coerceAtLeast(0)
    }

    fun build3250(
        crop3250: Bitmap,
        onnx3250: GlassesPriorSegmenter3250.Result3250,
        cropRectGlobal3250: Rect,
        roiOdGlobal3250: Rect,
        roiOiGlobal3250: Rect,
        pupilOdGlobal3250: PointF,
        pupilOiGlobal3250: PointF,
        midlineXGlobal3250: Float,
        filOd3250: FilContourBuilder3250.ContourMm3250,
        filOi3250: FilContourBuilder3250.ContourMm3250,
        pxPerMmGuess3250: Float
    ): Result3250 {
        val cropW3250 = crop3250.width
        val cropH3250 = crop3250.height
        val guideCrop3250 = resizeMask3250(onnx3250, cropW3250, cropH3250)

        if (guideCrop3250.size != cropW3250 * cropH3250) {
            return Result3250(
                valid3250 = false,
                od3250 = null,
                oi3250 = null,
                frontMask3250 = null,
                debugBitmap3250 = crop3250.copy(Bitmap.Config.ARGB_8888, true),
                reason3250 = "bad_onnx_mask_size"
            )
        }

        fun pointToCrop3250(p3250: PointF): PointF =
            PointF(
                p3250.x - cropRectGlobal3250.left.toFloat(),
                p3250.y - cropRectGlobal3250.top.toFloat()
            )

        fun rectToCrop3250(r3250: Rect): RectF =
            RectF(
                (r3250.left - cropRectGlobal3250.left).toFloat().coerceIn(0f, cropW3250.toFloat()),
                (r3250.top - cropRectGlobal3250.top).toFloat().coerceIn(0f, cropH3250.toFloat()),
                (r3250.right - cropRectGlobal3250.left).toFloat().coerceIn(0f, cropW3250.toFloat()),
                (r3250.bottom - cropRectGlobal3250.top).toFloat().coerceIn(0f, cropH3250.toFloat())
            )

        val pupilOdCrop3250 = pointToCrop3250(pupilOdGlobal3250)
        val pupilOiCrop3250 = pointToCrop3250(pupilOiGlobal3250)
        val midlineXCrop3250 =
            midlineXGlobal3250 - cropRectGlobal3250.left.toFloat()
        val roiOdCrop3250 = rectToCrop3250(roiOdGlobal3250)
        val roiOiCrop3250 = rectToCrop3250(roiOiGlobal3250)

        if (!midlineXCrop3250.isFinite()) {
            return Result3250(
                valid3250 = false,
                od3250 = null,
                oi3250 = null,
                frontMask3250 = null,
                debugBitmap3250 = crop3250.copy(Bitmap.Config.ARGB_8888, true),
                reason3250 = "bad_midline_x"
            )
        }

        val boundsOd3250 = findEyeBounds3250(
            eye3250 = "OD",
            guide3250 = guideCrop3250,
            w3250 = cropW3250,
            h3250 = cropH3250,
            search3250 = roiOdCrop3250,
            pupil3250 = pupilOdCrop3250,
            pxPerMmGuess3250 = pxPerMmGuess3250,
            midlineXCrop3250 = midlineXCrop3250,
            filHbox3250 = filOd3250.hboxFromPts.toFloat(),
            filVbox3250 = filOd3250.vboxFromPts.toFloat()
        )

        val boundsOi3250 = findEyeBounds3250(
            eye3250 = "OI",
            guide3250 = guideCrop3250,
            w3250 = cropW3250,
            h3250 = cropH3250,
            search3250 = roiOiCrop3250,
            pupil3250 = pupilOiCrop3250,
            pxPerMmGuess3250 = pxPerMmGuess3250,
            midlineXCrop3250 = midlineXCrop3250,
            filHbox3250 = filOi3250.hboxFromPts.toFloat(),
            filVbox3250 = filOi3250.vboxFromPts.toFloat()
        )

        val placementOd3250 =
            placeFilInsideBounds3250(
                filOd3250,
                boundsOd3250,
                pxPerMmGuess3250
            )

        val placementOi3250 =
            placeFilInsideBounds3250(
                filOi3250,
                boundsOi3250,
                pxPerMmGuess3250
            )
        val front3250 =
            if (placementOd3250 != null && placementOi3250 != null) {
                GlassesFrontMasker3250.build(
                    src = crop3250,
                    pLeft = null,
                    pRight = null,
                    growPx = 4,
                    filPolysGlobal3250 = listOf(
                        placementOd3250.filPtsCrop3250,
                        placementOi3250.filPtsCrop3250
                    )
                )
            } else {
                null
            }

        val debug3250 = renderDebug3250(
            crop3250 = crop3250,
            guide3250 = guideCrop3250,
            od3250 = placementOd3250,
            oi3250 = placementOi3250,
            odBounds3250 = boundsOd3250,
            oiBounds3250 = boundsOi3250
        )

        val bothOk3250 =
            placementOd3250 != null &&
                    placementOi3250 != null

        return Result3250(
            valid3250 = bothOk3250 && front3250?.ok == true,
            od3250 = placementOd3250,
            oi3250 = placementOi3250,
            frontMask3250 = front3250,
            debugBitmap3250 = debug3250,
            odBounds3250 = boundsOd3250,
            oiBounds3250 = boundsOi3250,
            reason3250 = when {
                placementOd3250 == null -> "od_${boundsOd3250.reason3250}"
                placementOi3250 == null -> "oi_${boundsOi3250.reason3250}"
                front3250?.ok != true -> "front_mask_from_fil_failed"
                else -> "ok_onnx_limits_fil_inside_passive"
            }
        )
    }

    private fun resizeMask3250(
        src3250: GlassesPriorSegmenter3250.Result3250,
        dstW3250: Int,
        dstH3250: Int
    ): ByteArray {
        if (
            dstW3250 <= 0 || dstH3250 <= 0 ||
            src3250.w3250 <= 0 || src3250.h3250 <= 0
        ) {
            return ByteArray(0)
        }

        val out3250 = ByteArray(dstW3250 * dstH3250)
        for (y3250 in 0 until dstH3250) {
            val sy3250 =
                ((y3250 + 0.5f) * src3250.h3250 / dstH3250)
                    .toInt()
                    .coerceIn(0, src3250.h3250 - 1)

            for (x3250 in 0 until dstW3250) {
                val sx3250 =
                    ((x3250 + 0.5f) * src3250.w3250 / dstW3250)
                        .toInt()
                        .coerceIn(0, src3250.w3250 - 1)

                out3250[y3250 * dstW3250 + x3250] =
                    src3250.maskU83250.getOrNull(
                        sy3250 * src3250.w3250 + sx3250
                    ) ?: 0
            }
        }
        return out3250
    }

    private fun findEyeBounds3250(
        eye3250: String,
        guide3250: ByteArray,
        w3250: Int,
        h3250: Int,
        search3250: RectF,
        pupil3250: PointF,
        midlineXCrop3250: Float,
        pxPerMmGuess3250: Float,
        filHbox3250: Float,
        filVbox3250: Float
    ): EyeBounds3250 {
        val invalidRect3250 = RectF()
        if (
            guide3250.size != w3250 * h3250 ||
            search3250.width() < 40f ||
            search3250.height() < 40f ||
            !pupil3250.x.isFinite() ||
            !pupil3250.y.isFinite() ||
            !midlineXCrop3250.isFinite() ||
            !filHbox3250.isFinite() ||
            !filVbox3250.isFinite() ||
            !pxPerMmGuess3250.isFinite() ||
            pxPerMmGuess3250 <= 0.1f ||
            filHbox3250 <= 1f ||
            filVbox3250 <= 1f
        ) {
            return EyeBounds3250(
                false,
                eye3250,
                invalidRect3250,
                invalidRect3250,
                invalidRect3250,
                0,
                "bad_bounds_input"
            )
        }

        val x03250 = floor(search3250.left.toDouble()).toInt().coerceIn(0, w3250 - 1)
        val x13250 = ceil(search3250.right.toDouble()).toInt().coerceIn(x03250 + 1, w3250)
        val y03250 = floor(search3250.top.toDouble()).toInt().coerceIn(0, h3250 - 1)
        val y13250 = ceil(search3250.bottom.toDouble()).toInt().coerceIn(y03250 + 1, h3250)

        val xCount3250 = IntArray(w3250)
        val xOrthMin3250 = IntArray(w3250) { Int.MAX_VALUE }
        val xOrthMax3250 = IntArray(w3250) { Int.MIN_VALUE }
        // Zona ocular protegida:
// conjunto iris-pupila aproximado de 14 mm de diámetro.
        val ocularRadiusPx3250 =
            7f * pxPerMmGuess3250

        val excludeRx3250 = ocularRadiusPx3250
        val excludeRy3250 = ocularRadiusPx3250
        var sourcePixels3250 = 0

        // Primero se leen solamente las paredes laterales en un corredor
        // horizontal que cruza el ojo. La lectura vertical se construye
        // despues, dentro del hueco delimitado por esas dos paredes.
        val horizontalCorridorHalf3250 = max(8f, search3250.height() * 0.15f)

        for (y3250 in y03250 until y13250) {
            for (x3250 in x03250 until x13250) {
                if ((guide3250[y3250 * w3250 + x3250].toInt() and 0xFF) == 0) continue

                val dx3250 = (x3250 - pupil3250.x) / excludeRx3250
                val dy3250 = (y3250 - pupil3250.y) / excludeRy3250
                if (dx3250 * dx3250 + dy3250 * dy3250 <= 1f) continue

                sourcePixels3250++

                if (abs(y3250 - pupil3250.y) <= horizontalCorridorHalf3250) {
                    xCount3250[x3250]++
                    xOrthMin3250[x3250] = min(xOrthMin3250[x3250], y3250)
                    xOrthMax3250[x3250] = max(xOrthMax3250[x3250], y3250)
                }
            }
        }

        val minXSupport3250 = max(2, (horizontalCorridorHalf3250 * 0.08f).roundToInt())

        val xRuns3250 = buildAxisRuns3250(
            counts3250 = xCount3250,
            orthMin3250 = xOrthMin3250,
            orthMax3250 = xOrthMax3250,
            start3250 = x03250,
            endExclusive3250 = x13250,
            minSupport3250 = minXSupport3250,
            joinGap3250 = 3
        )

        val sideExclusion3250 = search3250.width() * 0.02f

        // La evidencia horizontal se ordena desde el midline hacia el lado
        // temporal del ojo. Ya no se elige una pared por una distancia ideal
        // alrededor de la pupila.
        //
        // Recorrido esperado:
        // midline -> pared nasal -> hueco/pupila -> pared temporal.
        val horizontalWalls3250 = selectHorizontalWallsFromMidline3250(
            runs3250 = xRuns3250,
            pupilX3250 = pupil3250.x,
            midlineX3250 = midlineXCrop3250,
            exclusion3250 = sideExclusion3250
        )

        val leftRun3250 = horizontalWalls3250.first
        val rightRun3250 = horizontalWalls3250.second

        // TOP/BOTTOM sólo pueden buscarse cuando las dos paredes laterales
        // ya definieron qué hueco corresponde a este ojo.
        val yRuns3250 =
            if (leftRun3250 != null && rightRun3250 != null) {
                val holeLeft3250 =
                    (leftRun3250.end3250 + 1)
                        .coerceIn(x03250, x13250 - 1)

                val holeRightExclusive3250 =
                    rightRun3250.start3250
                        .coerceIn(holeLeft3250 + 1, x13250)

                val holeWidth3250 =
                    holeRightExclusive3250 - holeLeft3250

                if (holeWidth3250 >= 8) {
                    val holeCenterX3250 =
                        (holeLeft3250 + holeRightExclusive3250 - 1) * 0.5f

                    // Se usa la zona central del hueco. Queda siempre entre
                    // las paredes nasal/temporal y evita sus trazos verticales.
                    val verticalCorridorHalf3250 =
                        min(
                            max(10f, search3250.width() * 0.15f),
                            holeWidth3250 * 0.30f
                        ).coerceAtLeast(4f)

                    val verticalX03250 =
                        floor(
                            max(
                                holeLeft3250.toFloat(),
                                holeCenterX3250 - verticalCorridorHalf3250
                            ).toDouble()
                        ).toInt().coerceIn(holeLeft3250, holeRightExclusive3250 - 1)

                    val verticalX13250 =
                        ceil(
                            min(
                                holeRightExclusive3250.toFloat(),
                                holeCenterX3250 + verticalCorridorHalf3250
                            ).toDouble()
                        ).toInt().coerceIn(verticalX03250 + 1, holeRightExclusive3250)

                    val yCount3250 = IntArray(h3250)
                    val yOrthMin3250 = IntArray(h3250) { Int.MAX_VALUE }
                    val yOrthMax3250 = IntArray(h3250) { Int.MIN_VALUE }

                    for (y3250 in y03250 until y13250) {
                        for (x3250 in verticalX03250 until verticalX13250) {
                            if (
                                (guide3250[y3250 * w3250 + x3250].toInt() and 0xFF) == 0
                            ) {
                                continue
                            }

                            val dx3250 =
                                (x3250 - pupil3250.x) / excludeRx3250
                            val dy3250 =
                                (y3250 - pupil3250.y) / excludeRy3250

                            if (dx3250 * dx3250 + dy3250 * dy3250 <= 1f) {
                                continue
                            }

                            yCount3250[y3250]++
                            yOrthMin3250[y3250] =
                                min(yOrthMin3250[y3250], x3250)
                            yOrthMax3250[y3250] =
                                max(yOrthMax3250[y3250], x3250)
                        }
                    }

                    val verticalCorridorWidth3250 =
                        verticalX13250 - verticalX03250

                    val minYSupport3250 =
                        max(
                            3,
                            (verticalCorridorWidth3250 * 0.08f).roundToInt()
                        )

                    buildAxisRuns3250(
                        counts3250 = yCount3250,
                        orthMin3250 = yOrthMin3250,
                        orthMax3250 = yOrthMax3250,
                        start3250 = y03250,
                        endExclusive3250 = y13250,
                        minSupport3250 = minYSupport3250,
                        joinGap3250 = 3
                    )
                } else {
                    emptyList()
                }
            } else {
                emptyList()
            }

        val verticalExclusion3250 = search3250.height() * 0.02f

        // pupilY está dentro del hueco. Se toma el primer tramo ONNX estable
        // encontrado al salir hacia arriba y hacia abajo; no se puntúan ni se
        // prefieren paredes más lejanas.
        val topRun3250 = selectFirstVerticalWallFromPupil3250(
            runs3250 = yRuns3250,
            pupilY3250 = pupil3250.y,
            exclusion3250 = verticalExclusion3250,
            upward3250 = true
        )

        val bottomRun3250 = selectFirstVerticalWallFromPupil3250(
            runs3250 = yRuns3250,
            pupilY3250 = pupil3250.y,
            exclusion3250 = verticalExclusion3250,
            upward3250 = false
        )

        val wallCount3250 =
            listOf(
                leftRun3250,
                rightRun3250,
                topRun3250,
                bottomRun3250
            ).count { it != null }

        val hasHorizontalPair3250 =
            leftRun3250 != null && rightRun3250 != null

        val hasVerticalPair3250 =
            topRun3250 != null && bottomRun3250 != null

        val wallNames3250 = buildString {
            if (leftRun3250 != null) append('L')
            if (rightRun3250 != null) append('R')
            if (topRun3250 != null) append('T')
            if (bottomRun3250 != null) append('B')
        }

        // Tres paredes siempre contienen por lo menos un par opuesto.
        // Ese par define la escala uniforme del BOX FIL. La tercera pared
        // ubica el eje perpendicular. La pared ausente se reconstruye con
        // HBOX/VBOX, nunca con el puente ni con el otro ojo.
        if (
            wallCount3250 < 3 ||
            (!hasHorizontalPair3250 && !hasVerticalPair3250)
        ) {
            return EyeBounds3250(
                valid3250 = false,
                eye3250 = eye3250,
                outerRect3250 = invalidRect3250,
                innerRect3250 = invalidRect3250,
                targetRect3250 = invalidRect3250,
                sourcePixels3250 = sourcePixels3250,
                reason3250 = "need_three_onnx_walls",
                observedWalls3250 = wallNames3250,
                observedWallCount3250 = wallCount3250
            )
        }

        val scaleFromHorizontal3250 =
            if (leftRun3250 != null && rightRun3250 != null) {
                (rightRun3250.center3250 - leftRun3250.center3250) /
                        filHbox3250
            } else {
                Float.NaN
            }

        val scaleFromVertical3250 =
            if (topRun3250 != null && bottomRun3250 != null) {
                (bottomRun3250.center3250 - topRun3250.center3250) /
                        filVbox3250
            } else {
                Float.NaN
            }

        fun pairWeight3250(a3250: AxisRun3250, b3250: AxisRun3250): Float {
            val aWeight3250 =
                a3250.orthSpan3250.toFloat() +
                        a3250.support3250.toFloat() * 0.04f

            val bWeight3250 =
                b3250.orthSpan3250.toFloat() +
                        b3250.support3250.toFloat() * 0.04f

            return kotlin.math.sqrt(
                aWeight3250.coerceAtLeast(1f) *
                        bWeight3250.coerceAtLeast(1f)
            )
        }

        val horizontalWeight3250 =
            if (leftRun3250 != null && rightRun3250 != null) {
                pairWeight3250(leftRun3250, rightRun3250)
            } else {
                0f
            }

        val verticalWeight3250 =
            if (topRun3250 != null && bottomRun3250 != null) {
                pairWeight3250(topRun3250, bottomRun3250)
            } else {
                0f
            }

        val uniformScale3250 =
            when {
                scaleFromHorizontal3250.isFinite() &&
                        scaleFromVertical3250.isFinite() -> {
                    val relativeDifference3250 =
                        abs(scaleFromHorizontal3250 - scaleFromVertical3250) /
                                min(
                                    scaleFromHorizontal3250,
                                    scaleFromVertical3250
                                ).coerceAtLeast(1e-6f)

                    if (relativeDifference3250 <= 0.15f) {
                        (
                                scaleFromHorizontal3250 * horizontalWeight3250 +
                                        scaleFromVertical3250 * verticalWeight3250
                                ) /
                                (horizontalWeight3250 + verticalWeight3250)
                                    .coerceAtLeast(1e-6f)
                    } else if (horizontalWeight3250 >= verticalWeight3250) {
                        scaleFromHorizontal3250
                    } else {
                        scaleFromVertical3250
                    }
                }

                scaleFromHorizontal3250.isFinite() ->
                    scaleFromHorizontal3250

                else ->
                    scaleFromVertical3250
            }

        if (!uniformScale3250.isFinite() || uniformScale3250 <= 0.1f) {
            return EyeBounds3250(
                valid3250 = false,
                eye3250 = eye3250,
                outerRect3250 = invalidRect3250,
                innerRect3250 = invalidRect3250,
                targetRect3250 = invalidRect3250,
                sourcePixels3250 = sourcePixels3250,
                reason3250 = "invalid_three_wall_scale",
                observedWalls3250 = wallNames3250,
                observedWallCount3250 = wallCount3250
            )
        }

        val boxWidth3250 =
            filHbox3250 * uniformScale3250

        val boxHeight3250 =
            filVbox3250 * uniformScale3250

        val centerX3250 =
            when {
                leftRun3250 != null && rightRun3250 != null ->
                    (leftRun3250.center3250 + rightRun3250.center3250) * 0.5f

                leftRun3250 != null ->
                    leftRun3250.center3250 + boxWidth3250 * 0.5f

                rightRun3250 != null ->
                    rightRun3250.center3250 - boxWidth3250 * 0.5f

                else ->
                    return EyeBounds3250(
                        false,
                        eye3250,
                        invalidRect3250,
                        invalidRect3250,
                        invalidRect3250,
                        sourcePixels3250,
                        "missing_horizontal_anchor_after_three_wall_gate",
                        wallNames3250,
                        wallCount3250
                    )
            }

        val centerY3250 =
            when {
                topRun3250 != null && bottomRun3250 != null ->
                    (topRun3250.center3250 + bottomRun3250.center3250) * 0.5f

                topRun3250 != null ->
                    topRun3250.center3250 + boxHeight3250 * 0.5f

                bottomRun3250 != null ->
                    bottomRun3250.center3250 - boxHeight3250 * 0.5f

                else ->
                    return EyeBounds3250(
                        false,
                        eye3250,
                        invalidRect3250,
                        invalidRect3250,
                        invalidRect3250,
                        sourcePixels3250,
                        "missing_vertical_anchor_after_three_wall_gate",
                        wallNames3250,
                        wallCount3250
                    )
            }

        val target3250 = RectF(
            centerX3250 - boxWidth3250 * 0.5f,
            centerY3250 - boxHeight3250 * 0.5f,
            centerX3250 + boxWidth3250 * 0.5f,
            centerY3250 + boxHeight3250 * 0.5f
        )

        val observedRuns3250 =
            listOfNotNull(
                leftRun3250,
                rightRun3250,
                topRun3250,
                bottomRun3250
            )

        val thicknesses3250 =
            observedRuns3250
                .map { (it.end3250 - it.start3250 + 1).toFloat() }
                .sorted()

        val medianThickness3250 =
            thicknesses3250[thicknesses3250.size / 2]

        val marginPx3250 =
            max(
                6f,
                max(
                    medianThickness3250 * 0.75f,
                    min(boxWidth3250, boxHeight3250) * 0.03f
                )
            )

        val residuals3250 = ArrayList<Float>(4)
        leftRun3250?.let {
            residuals3250 += abs(it.center3250 - target3250.left)
        }
        rightRun3250?.let {
            residuals3250 += abs(it.center3250 - target3250.right)
        }
        topRun3250?.let {
            residuals3250 += abs(it.center3250 - target3250.top)
        }
        bottomRun3250?.let {
            residuals3250 += abs(it.center3250 - target3250.bottom)
        }

        val maxResidual3250 =
            residuals3250.maxOrNull() ?: Float.POSITIVE_INFINITY

        val outer3250 = RectF(target3250).apply {
            inset(-marginPx3250, -marginPx3250)
        }

        val inner3250 = RectF(target3250).apply {
            inset(marginPx3250, marginPx3250)
        }

        val geometryOk3250 =
            target3250.width() >= search3250.width() * 0.30f &&
                    target3250.height() >= search3250.height() * 0.22f &&
                    target3250.left >= 0f &&
                    target3250.top >= 0f &&
                    target3250.right <= w3250.toFloat() &&
                    target3250.bottom <= h3250.toFloat()

        val residualOk3250 =
            maxResidual3250 <= marginPx3250 * 3f

        val valid3250 =
            geometryOk3250 && residualOk3250

        return EyeBounds3250(
            valid3250 = valid3250,
            eye3250 = eye3250,
            outerRect3250 = outer3250,
            innerRect3250 = inner3250,
            targetRect3250 = target3250,
            sourcePixels3250 = sourcePixels3250,
            reason3250 = when {
                !geometryOk3250 -> "three_wall_box_out_of_bounds"
                !residualOk3250 -> "three_wall_residual_exceeds_margin"
                wallCount3250 == 4 -> "ok_fil_box_four_walls_margin"
                else -> "ok_fil_box_three_walls_reconstructed"
            },
            observedWalls3250 = wallNames3250,
            observedWallCount3250 = wallCount3250,
            marginPx3250 = marginPx3250,
            maxResidualPx3250 = maxResidual3250
        )
    }

    private fun buildAxisRuns3250(
        counts3250: IntArray,
        orthMin3250: IntArray,
        orthMax3250: IntArray,
        start3250: Int,
        endExclusive3250: Int,
        minSupport3250: Int,
        joinGap3250: Int
    ): List<AxisRun3250> {
        val active3250 = (start3250 until endExclusive3250)
            .filter { counts3250[it] >= minSupport3250 }

        if (active3250.isEmpty()) return emptyList()

        val out3250 = ArrayList<AxisRun3250>()
        var runStart3250 = active3250.first()
        var runEnd3250 = runStart3250
        var support3250 = counts3250[runStart3250]
        var orthMinRun3250 = orthMin3250[runStart3250]
        var orthMaxRun3250 = orthMax3250[runStart3250]

        fun flush3250() {
            if (orthMinRun3250 <= orthMaxRun3250) {
                out3250 += AxisRun3250(
                    start3250 = runStart3250,
                    end3250 = runEnd3250,
                    support3250 = support3250,
                    orthMin3250 = orthMinRun3250,
                    orthMax3250 = orthMaxRun3250
                )
            }
        }

        for (i3250 in 1 until active3250.size) {
            val axis3250 = active3250[i3250]
            if (axis3250 - runEnd3250 <= joinGap3250 + 1) {
                runEnd3250 = axis3250
                support3250 += counts3250[axis3250]
                orthMinRun3250 = min(orthMinRun3250, orthMin3250[axis3250])
                orthMaxRun3250 = max(orthMaxRun3250, orthMax3250[axis3250])
            } else {
                flush3250()
                runStart3250 = axis3250
                runEnd3250 = axis3250
                support3250 = counts3250[axis3250]
                orthMinRun3250 = orthMin3250[axis3250]
                orthMaxRun3250 = orthMax3250[axis3250]
            }
        }
        flush3250()
        return out3250
    }

    private fun selectFirstVerticalWallFromPupil3250(
        runs3250: List<AxisRun3250>,
        pupilY3250: Float,
        exclusion3250: Float,
        upward3250: Boolean
    ): AxisRun3250? {
        if (
            runs3250.isEmpty() ||
            !pupilY3250.isFinite() ||
            !exclusion3250.isFinite() ||
            exclusion3250 < 0f
        ) {
            return null
        }

        return if (upward3250) {
            runs3250
                .filter { run3250 ->
                    run3250.end3250 < pupilY3250 - exclusion3250
                }
                .maxByOrNull { it.end3250 }
        } else {
            runs3250
                .filter { run3250 ->
                    run3250.start3250 > pupilY3250 + exclusion3250
                }
                .minByOrNull { it.start3250 }
        }
    }

    /**
     * Devuelve las paredes horizontales en coordenadas de imagen:
     * first = LEFT y second = RIGHT.
     *
     * La busqueda no depende de OD/OI. La posicion de la pupila respecto del
     * midline define automaticamente la direccion nasal -> temporal.
     */
    private fun selectHorizontalWallsFromMidline3250(
        runs3250: List<AxisRun3250>,
        pupilX3250: Float,
        midlineX3250: Float,
        exclusion3250: Float
    ): Pair<AxisRun3250?, AxisRun3250?> {
        if (
            runs3250.isEmpty() ||
            !pupilX3250.isFinite() ||
            !midlineX3250.isFinite() ||
            !exclusion3250.isFinite() ||
            exclusion3250 < 0f ||
            abs(pupilX3250 - midlineX3250) < 1f
        ) {
            return Pair(null, null)
        }

        val pupilIsRightOfMidline3250 =
            pupilX3250 > midlineX3250

        return if (pupilIsRightOfMidline3250) {
            // Barrido creciente en X:
            // midline -> nasal -> pupila -> temporal.
            val nasalRun3250 = runs3250
                .filter { run3250 ->
                    run3250.end3250 > midlineX3250 &&
                            run3250.end3250 < pupilX3250 - exclusion3250
                }
                .maxByOrNull { it.end3250 }

            val temporalRun3250 = runs3250
                .filter { run3250 ->
                    run3250.start3250 > pupilX3250 + exclusion3250
                }
                .minByOrNull { it.start3250 }

            // A la derecha del midline: nasal = LEFT, temporal = RIGHT.
            Pair(nasalRun3250, temporalRun3250)
        } else {
            // Barrido decreciente en X:
            // midline -> nasal -> pupila -> temporal.
            val nasalRun3250 = runs3250
                .filter { run3250 ->
                    run3250.start3250 < midlineX3250 &&
                            run3250.start3250 > pupilX3250 + exclusion3250
                }
                .minByOrNull { it.start3250 }

            val temporalRun3250 = runs3250
                .filter { run3250 ->
                    run3250.end3250 < pupilX3250 - exclusion3250
                }
                .maxByOrNull { it.end3250 }

            // A la izquierda del midline: temporal = LEFT, nasal = RIGHT.
            Pair(temporalRun3250, nasalRun3250)
        }
    }

    private fun placeFilInsideBounds3250(
        contour3250: FilContourBuilder3250.ContourMm3250,
        bounds3250: EyeBounds3250,
        pxPerMmGuess3250: Float
    ): EyePlacement3250? {
        if (!bounds3250.valid3250 || contour3250.ptsMm.size < 8) return null

        val hbox3250 = contour3250.hboxFromPts.toFloat()
        val vbox3250 = contour3250.vboxFromPts.toFloat()
        if (
            !hbox3250.isFinite() || !vbox3250.isFinite() ||
            hbox3250 <= 1f || vbox3250 <= 1f
        ) {
            return null
        }

        if (!pxPerMmGuess3250.isFinite() || pxPerMmGuess3250 <= 0.1f) return null

        val target3250 = bounds3250.targetRect3250
        val center3250 = PointF(target3250.centerX(), target3250.centerY())
        val bboxCenterMm3250 = contour3250.bboxCenterMm

        val placed3250 = contour3250.ptsMm.map { p3250 ->
            PointF(
                center3250.x + (p3250.x - bboxCenterMm3250.x) * pxPerMmGuess3250,
                center3250.y - (p3250.y - bboxCenterMm3250.y) * pxPerMmGuess3250
            )
        }

        return EyePlacement3250(
            bounds3250 = bounds3250,
            filPtsCrop3250 = placed3250,
            uniformScale3250 = pxPerMmGuess3250,
            centerCrop3250 = center3250
        )
    }

    private fun renderDebug3250(
        crop3250: Bitmap,
        guide3250: ByteArray,
        od3250: EyePlacement3250?,
        oi3250: EyePlacement3250?,
        odBounds3250: EyeBounds3250,
        oiBounds3250: EyeBounds3250
    ): Bitmap {
        val out3250 = crop3250.copy(Bitmap.Config.ARGB_8888, true)
        val w3250 = out3250.width
        val h3250 = out3250.height
        val n3250 = w3250 * h3250
        val pixels3250 = IntArray(n3250)
        out3250.getPixels(pixels3250, 0, w3250, 0, 0, w3250, h3250)

        for (i3250 in 0 until n3250) {
            var c3250 = pixels3250[i3250]
            if (i3250 in guide3250.indices && (guide3250[i3250].toInt() and 0xFF) > 0) {
                c3250 = blend3250(c3250, Color.GREEN, 0.35f)
            }
            pixels3250[i3250] = c3250
        }

        out3250.setPixels(pixels3250, 0, w3250, 0, 0, w3250, h3250)
        val canvas3250 = Canvas(out3250)

        val targetPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.MAGENTA
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val filPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val centerPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.CYAN
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val textPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            textSize = 18f
            setShadowLayer(4f, 1f, 1f, Color.BLACK)
        }

        fun drawEye3250(placement3250: EyePlacement3250?) {
            val p3250 = placement3250 ?: return
            canvas3250.drawRect(p3250.bounds3250.targetRect3250, targetPaint3250)

            val pts3250 = p3250.filPtsCrop3250
            for (i3250 in pts3250.indices) {
                val a3250 = pts3250[i3250]
                val b3250 = pts3250[(i3250 + 1) % pts3250.size]
                canvas3250.drawLine(a3250.x, a3250.y, b3250.x, b3250.y, filPaint3250)
            }

            val cx3250 = p3250.centerCrop3250.x
            val cy3250 = p3250.centerCrop3250.y
            canvas3250.drawLine(cx3250 - 8f, cy3250, cx3250 + 8f, cy3250, centerPaint3250)
            canvas3250.drawLine(cx3250, cy3250 - 8f, cx3250, cy3250 + 8f, centerPaint3250)
        }

        drawEye3250(od3250)
        drawEye3250(oi3250)

        canvas3250.drawText(
            "ONNX=verde  BOX_FIL=magenta  FIL=blanco",
            12f,
            24f,
            textPaint3250
        )
        canvas3250.drawText(
            "OD ${formatEye3250(od3250, odBounds3250)}  " +
                    "OI ${formatEye3250(oi3250, oiBounds3250)}  PASIVO",
            12f,
            48f,
            textPaint3250
        )
        return out3250
    }

    private fun formatEye3250(
        placement3250: EyePlacement3250?,
        bounds3250: EyeBounds3250
    ): String {
        val p3250 = placement3250
            ?: return "walls=${bounds3250.observedWalls3250.ifEmpty { "-" }} " +
                    "s=NA ${bounds3250.reason3250}"
        val scale3250 =
            "%.3f".format(java.util.Locale.US, p3250.uniformScale3250)
        val margin3250 =
            "%.1f".format(java.util.Locale.US, p3250.bounds3250.marginPx3250)
        return "walls=${p3250.bounds3250.observedWalls3250} " +
                "s=$scale3250 m=$margin3250"
    }

    private fun blend3250(base3250: Int, overlay3250: Int, alpha3250: Float): Int {
        val a3250 = alpha3250.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(base3250) * (1f - a3250) + Color.red(overlay3250) * a3250).roundToInt(),
            (Color.green(base3250) * (1f - a3250) + Color.green(overlay3250) * a3250).roundToInt(),
            (Color.blue(base3250) * (1f - a3250) + Color.blue(overlay3250) * a3250).roundToInt()
        )
    }
}
