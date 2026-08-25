package com.dg.precaldnp.facepipeline.seed

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.createBitmap

private fun debugActiveRadialContacts3250(
    input3250: RadialHoleWidthInputProposal3250
): List<RadialHoleContactProposal3250> =
    input3250.firstContacts3250

private fun debugRadialHypothesisEligible3250(
    contact3250: RadialHoleContactProposal3250
): Boolean =
    contact3250.accepted3250 || contact3250.hitRank3250 == 1

private fun debugFmt13250(v3250: Float): String =
    if (!v3250.isFinite()) "NaN" else "%.1f".format(java.util.Locale.US, v3250)

private fun debugFmt33250(v3250: Float): String =
    if (!v3250.isFinite()) "NaN" else "%.3f".format(java.util.Locale.US, v3250)

data class ScannerHoleWidthDebugLine3250(
    val exists3250: Boolean,
    val valid3250: Boolean,
    val yPx3250: Float,
    val leftX3250: Float,
    val rightX3250: Float,
    val reason3250: String
)

fun drawRadialHoleWidthDebugBitmap3250(
    roiW3250: Int,
    roiH3250: Int,
    input3250: RadialHoleWidthInputProposal3250,
    selection3250: RadialHoleWidthSelection3250,
    scannerRawLine3250: ScannerHoleWidthDebugLine3250? = null,
    grayRoiU83250: ByteArray? = null,
    drawAllCandidates3250: Boolean = true,
    drawRejectedFirstContacts3250: Boolean = false
): Bitmap {
    val safeW3250 =
        roiW3250.coerceAtLeast(1)

    val safeH3250 =
        roiH3250.coerceAtLeast(1)

    val bmp3250 =
        createBitmap(safeW3250, safeH3250)

    if (grayRoiU83250 != null && grayRoiU83250.size >= safeW3250 * safeH3250) {
        val pixels3250 =
            IntArray(safeW3250 * safeH3250)

        for (i3250 in pixels3250.indices) {
            val g3250 =
                grayRoiU83250[i3250].toInt() and 0xFF

            pixels3250[i3250] =
                Color.argb(255, g3250, g3250, g3250)
        }

        bmp3250.setPixels(
            pixels3250,
            0,
            safeW3250,
            0,
            0,
            safeW3250,
            safeH3250
        )
    } else {
        bmp3250.eraseColor(Color.BLACK)
    }

    val canvas3250 =
        Canvas(bmp3250)

    drawRadialHoleWidthOverlay3250(
        canvas3250 = canvas3250,
        roiW3250 = safeW3250,
        roiH3250 = safeH3250,
        input3250 = input3250,
        selection3250 = selection3250,
        scannerRawLine3250 = scannerRawLine3250,
        drawAllCandidates3250 = drawAllCandidates3250,
        drawRejectedFirstContacts3250 = drawRejectedFirstContacts3250
    )

    return bmp3250
}

fun drawRadialHoleWidthOverlay3250(
    canvas3250: Canvas,
    roiW3250: Int,
    roiH3250: Int,
    input3250: RadialHoleWidthInputProposal3250,
    selection3250: RadialHoleWidthSelection3250,
    scannerRawLine3250: ScannerHoleWidthDebugLine3250? = null,
    drawAllCandidates3250: Boolean = true,
    drawRejectedFirstContacts3250: Boolean = false
) {
    val paint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2f
            style = Paint.Style.STROKE
            textSize = 18f
        }

    val fillPaint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            textSize = 18f
        }

    // Contactos por capa: FIRST rojo, SECOND magenta, THIRD+ amarillo.
    for (c3250 in debugActiveRadialContacts3250(input3250)) {
        if (!c3250.x3250.isFinite() || !c3250.y3250.isFinite()) continue

        if (debugRadialHypothesisEligible3250(c3250)) {
            fillPaint3250.color =
                when (c3250.hitRank3250) {
                    1 -> Color.RED
                    2 -> Color.MAGENTA
                    else -> Color.YELLOW
                }
            canvas3250.drawCircle(
                c3250.x3250,
                c3250.y3250,
                2.2f,
                fillPaint3250
            )
        } else if (drawRejectedFirstContacts3250) {
            fillPaint3250.color = Color.DKGRAY
            canvas3250.drawCircle(
                c3250.x3250,
                c3250.y3250,
                1.5f,
                fillPaint3250
            )
        }
    }

    // Y esperada HBOX FIL.
    val expectedY3250 =
        selection3250.candidate3250?.expectedY3250
            ?: debugExpectedHboxY3250(input3250)

    if (expectedY3250.isFinite()) {
        paint3250.color = Color.CYAN
        paint3250.strokeWidth = 2f
        canvas3250.drawLine(
            0f,
            expectedY3250,
            roiW3250.toFloat(),
            expectedY3250,
            paint3250
        )
    }

    // Pupila.
    if (input3250.pupilX3250.isFinite() && input3250.pupilY3250.isFinite()) {
        paint3250.color = Color.BLUE
        paint3250.strokeWidth = 2f

        canvas3250.drawCircle(
            input3250.pupilX3250,
            input3250.pupilY3250,
            7f,
            paint3250
        )

        canvas3250.drawLine(
            input3250.pupilX3250 - 10f,
            input3250.pupilY3250,
            input3250.pupilX3250 + 10f,
            input3250.pupilY3250,
            paint3250
        )

        canvas3250.drawLine(
            input3250.pupilX3250,
            input3250.pupilY3250 - 10f,
            input3250.pupilX3250,
            input3250.pupilY3250 + 10f,
            paint3250
        )
    }

    // Midline.
    if (input3250.midlineX3250.isFinite()) {
        paint3250.color = Color.MAGENTA
        paint3250.strokeWidth = 2f

        canvas3250.drawLine(
            input3250.midlineX3250,
            0f,
            input3250.midlineX3250,
            roiH3250.toFloat(),
            paint3250
        )
    }

    // Dominio radial observado: seed interno, run común y banda de medición.
    selection3250.candidate3250?.let { domain3250 ->
        if (domain3250.seedX3250.isFinite()) {
            paint3250.color = Color.argb(180, 255, 255, 255)
            paint3250.strokeWidth = 1.5f

            canvas3250.drawLine(
                domain3250.seedX3250,
                0f,
                domain3250.seedX3250,
                roiH3250.toFloat(),
                paint3250
            )
        }

        if (
            domain3250.searchYMin3250.isFinite() &&
            domain3250.searchYMax3250.isFinite()
        ) {
            paint3250.color = Color.argb(150, 0, 255, 255)
            paint3250.strokeWidth = 1.5f

            canvas3250.drawLine(
                0f,
                domain3250.searchYMin3250,
                roiW3250.toFloat(),
                domain3250.searchYMin3250,
                paint3250
            )

            canvas3250.drawLine(
                0f,
                domain3250.searchYMax3250,
                roiW3250.toFloat(),
                domain3250.searchYMax3250,
                paint3250
            )
        }

        if (
            domain3250.measureYMin3250.isFinite() &&
            domain3250.measureYMax3250.isFinite()
        ) {
            paint3250.color = Color.argb(150, 255, 255, 255)
            paint3250.strokeWidth = 1.5f

            canvas3250.drawLine(
                0f,
                domain3250.measureYMin3250,
                roiW3250.toFloat(),
                domain3250.measureYMin3250,
                paint3250
            )

            canvas3250.drawLine(
                0f,
                domain3250.measureYMax3250,
                roiW3250.toFloat(),
                domain3250.measureYMax3250,
                paint3250
            )
        }

        // No dibujar una vertical ideal desde top hasta bottom: esa línea no
        // era evidencia y hacía parecer continua una pared cortada. Se pintan
        // exclusivamente los puntos reales que aprobaron SAME_X + MIN_HBOX_Y.
        fillPaint3250.color =
            if (domain3250.valid3250) Color.GREEN else Color.rgb(255, 128, 0)

        for (p3250 in domain3250.leftColumnPtsForDebug3250) {
            if (p3250.x.isFinite() && p3250.y.isFinite()) {
                canvas3250.drawCircle(p3250.x, p3250.y, 2.4f, fillPaint3250)
            }
        }

        for (p3250 in domain3250.rightColumnPtsForDebug3250) {
            if (p3250.x.isFinite() && p3250.y.isFinite()) {
                canvas3250.drawCircle(p3250.x, p3250.y, 2.4f, fillPaint3250)
            }
        }
    }



    // Universo denso autorizado por radial. Blanco: recorte de poli línea real habilitado por runs.
    selection3250.candidate3250?.let { dense3250 ->
        if (dense3250.denseLeftPtsForDebug3250.isNotEmpty() || dense3250.denseRightPtsForDebug3250.isNotEmpty()) {
            fillPaint3250.color = Color.argb(190, 255, 255, 255)
            for (p3250 in dense3250.denseLeftPtsForDebug3250) {
                if (p3250.x.isFinite() && p3250.y.isFinite()) {
                    canvas3250.drawCircle(p3250.x, p3250.y, 1.4f, fillPaint3250)
                }
            }
            for (p3250 in dense3250.denseRightPtsForDebug3250) {
                if (p3250.x.isFinite() && p3250.y.isFinite()) {
                    canvas3250.drawCircle(p3250.x, p3250.y, 1.4f, fillPaint3250)
                }
            }
        }
    }

    // Todos los candidatos, liviano, sólo como auditoría visual.
    if (drawAllCandidates3250) {
        val candidatesToDraw3250 =
            selection3250.candidates3250
                .sortedWith(
                    compareByDescending<RadialHoleWidthCandidate3250> { it.valid3250 }
                        .thenByDescending { it.confidence3250 }
                )
                .take(80)

        paint3250.strokeWidth = 1f

        for (cand3250 in candidatesToDraw3250) {
            if (
                !cand3250.leftInnerWallX3250.isFinite() ||
                !cand3250.rightInnerWallX3250.isFinite() ||
                !cand3250.yPx3250.isFinite()
            ) {
                continue
            }

            paint3250.color =
                if (cand3250.valid3250) {
                    Color.argb(130, 0, 255, 0)
                } else {
                    Color.argb(100, 255, 128, 0)
                }

            canvas3250.drawLine(
                cand3250.leftInnerWallX3250,
                cand3250.yPx3250,
                cand3250.rightInnerWallX3250,
                cand3250.yPx3250,
                paint3250
            )
        }
    }

    // Scanner raw opcional.
    if (
        scannerRawLine3250 != null &&
        scannerRawLine3250.exists3250 &&
        scannerRawLine3250.yPx3250.isFinite() &&
        scannerRawLine3250.leftX3250.isFinite() &&
        scannerRawLine3250.rightX3250.isFinite()
    ) {
        paint3250.color =
            if (scannerRawLine3250.valid3250) {
                Color.YELLOW
            } else {
                Color.rgb(255, 128, 0)
            }

        paint3250.strokeWidth = 4f

        canvas3250.drawLine(
            scannerRawLine3250.leftX3250,
            scannerRawLine3250.yPx3250,
            scannerRawLine3250.rightX3250,
            scannerRawLine3250.yPx3250,
            paint3250
        )

        fillPaint3250.color = paint3250.color
        canvas3250.drawText(
            "SCANNER raw valid=${scannerRawLine3250.valid3250}",
            12f,
            24f,
            fillPaint3250
        )
    }

    // ============================================================
// ARC Y AUDIT V7
//
// BLANCO:
//   exclusivamente los FIRST reales pertenecientes a las
//   dos paredes finalmente elegidas por coherencia HBOX.
//
// NEGRO:
// X representativa elegida de cada pared.
// El Y del marcador negro es sólo visual:
// centro entre Ymin e Ymax de la evidencia.
// Las dos X son las que generan:
//
// widthPx = rightX - leftX
// px/mm   = widthPx / HBOX_mm

// No se dibujan:
// - todas las columnas
// - todas las hipótesis
// - paredes rechazadas
// - progresiones
// - candidatos LEFT/RIGHT no elegidos
// ============================================================
    selection3250.arcLimitsAudit3250?.let { audit3250 ->

        val leftLimit3250 =
            audit3250.leftLimit3250

        val rightLimit3250 =
            audit3250.rightLimit3250

        if (
            audit3250.available3250 &&
            leftLimit3250 != null &&
            rightLimit3250 != null &&
            leftLimit3250.xPx3250.isFinite() &&
            rightLimit3250.xPx3250.isFinite()
        ) {

            /*
             * Recuperamos las dos candidatas exactas seleccionadas.
             *
             * Como el resultado final conserva X de la candidata,
             * hacemos match por:
             *
             *   lado + X
             *
             * con una tolerancia puramente numérica mínima.
             *
             * NO es una tolerancia geométrica.
             */
            val selectedLeftCandidate3250 =
                audit3250.wallCandidates3250
                    .filter {
                        it.sideHint3250 ==
                                "LEFT_WALL"
                    }
                    .minByOrNull {
                        kotlin.math.abs(
                            it.xPx3250 -
                                    leftLimit3250.xPx3250
                        )
                    }

            val selectedRightCandidate3250 =
                audit3250.wallCandidates3250
                    .filter {
                        it.sideHint3250 ==
                                "RIGHT_WALL"
                    }
                    .minByOrNull {
                        kotlin.math.abs(
                            it.xPx3250 -
                                    rightLimit3250.xPx3250
                        )
                    }

            val leftColumn3250 =
                selectedLeftCandidate3250
                    ?.sourceColumnIndex3250
                    ?.let { index3250 ->
                        audit3250.verticalColumns3250
                            .getOrNull(index3250)
                    }

            val rightColumn3250 =
                selectedRightCandidate3250
                    ?.sourceColumnIndex3250
                    ?.let { index3250 ->
                        audit3250.verticalColumns3250
                            .getOrNull(index3250)
                    }

            /*
             * ----------------------------------------------------
             * 1. PAREDES ELEGIDAS = BLANCO
             * ----------------------------------------------------
             *
             * Dibujamos únicamente los FIRST reales que integraron
             * cada banda X seleccionada.
             *
             * No inventamos una vertical continua.
             * Si existe un hueco en Y, visualmente queda el hueco.
             */
            fillPaint3250.color =
                Color.WHITE

            leftColumn3250
                ?.contacts3250
                ?.forEach { contact3250 ->

                    if (
                        contact3250.xPx3250.isFinite() &&
                        contact3250.yPx3250.isFinite()
                    ) {

                        canvas3250.drawCircle(
                            contact3250.xPx3250,
                            contact3250.yPx3250,
                            3.0f,
                            fillPaint3250
                        )
                    }
                }

            rightColumn3250
                ?.contacts3250
                ?.forEach { contact3250 ->

                    if (
                        contact3250.xPx3250.isFinite() &&
                        contact3250.yPx3250.isFinite()
                    ) {

                        canvas3250.drawCircle(
                            contact3250.xPx3250,
                            contact3250.yPx3250,
                            3.0f,
                            fillPaint3250
                        )
                    }
                }

            /*
  * ----------------------------------------------------
  * 2. CORTE HBOX AUDITADO = NEGRO
  * ----------------------------------------------------
  *
  * leftLimit/rightLimit ya contienen el corte de medición
  * publicado por ArcAuditV7.
  *
  * La medición HBOX SIEMPRE se representa en una única Y:
  *
  *      LEFT ●────────────────────● RIGHT
  *                     0°
  *
  * No usamos el centro Y independiente de cada pared.
  */
            val measureY3250 =
                when {
                    leftLimit3250.yPx3250.isFinite() &&
                            rightLimit3250.yPx3250.isFinite() -> {
                        /*
                         * Deberían ser exactamente iguales desde el auditor.
                         * Promediamos sólo para blindar el dibujo frente
                         * a una diferencia numérica residual.
                         */
                        (
                                leftLimit3250.yPx3250 +
                                        rightLimit3250.yPx3250
                                ) * 0.5f
                    }

                    leftLimit3250.yPx3250.isFinite() ->
                        leftLimit3250.yPx3250

                    rightLimit3250.yPx3250.isFinite() ->
                        rightLimit3250.yPx3250

                    else ->
                        Float.NaN
                }

            fillPaint3250.color =
                Color.BLACK

            paint3250.color =
                Color.BLACK

            paint3250.strokeWidth =
                2.5f

            if (
                measureY3250.isFinite() &&
                leftLimit3250.xPx3250.isFinite() &&
                rightLimit3250.xPx3250.isFinite()
            ) {

                /*
                 * Línea HBOX del auditor.
                 *
                 * MISMA Y en ambos extremos:
                 * horizontal 0° por construcción.
                 */
                canvas3250.drawLine(
                    leftLimit3250.xPx3250,
                    measureY3250,

                    rightLimit3250.xPx3250,
                    measureY3250,

                    paint3250
                )

                /*
                 * Puntos negros exactos de medición.
                 */
                canvas3250.drawCircle(
                    leftLimit3250.xPx3250,
                    measureY3250,
                    6.0f,
                    fillPaint3250
                )

                canvas3250.drawCircle(
                    rightLimit3250.xPx3250,
                    measureY3250,
                    6.0f,
                    fillPaint3250
                )

                /*
                 * Cruces negras sobre los mismos XY.
                 */
                fun drawSelectedXY3250(
                    x3250: Float,
                    y3250: Float
                ) {
                    canvas3250.drawLine(
                        x3250 - 7f,
                        y3250,
                        x3250 + 7f,
                        y3250,
                        paint3250
                    )

                    canvas3250.drawLine(
                        x3250,
                        y3250 - 7f,
                        x3250,
                        y3250 + 7f,
                        paint3250
                    )
                }

                drawSelectedXY3250(
                    leftLimit3250.xPx3250,
                    measureY3250
                )

                drawSelectedXY3250(
                    rightLimit3250.xPx3250,
                    measureY3250
                )
            }
            /* ----------------------------------------------------
             * 3. INFORMACIÓN DEL RESULTADO
             * ----------------------------------------------------
             */

            fillPaint3250.color =
                Color.WHITE

            canvas3250.drawText(
                "ARC V7 HBOX=${debugFmt13250(audit3250.hboxWidthPx3250)} pxmm=${debugFmt33250(audit3250.pxPerMmAudit3250)}",
                12f,
                48f,
                fillPaint3250
            )

            canvas3250.drawText(
                "L=(${debugFmt13250(leftLimit3250.xPx3250)},${debugFmt13250(leftLimit3250.yPx3250)}) " +
                        "R=(${debugFmt13250(rightLimit3250.xPx3250)},${debugFmt13250(rightLimit3250.yPx3250)})",
                12f,
                70f,
                fillPaint3250
            )
        }
    }
    // Candidato seleccionado.
    val best3250 =
        selection3250.candidate3250

    if (best3250 != null) {
        paint3250.color =
            if (best3250.valid3250) {
                Color.GREEN
            } else {
                Color.rgb(255, 128, 0)
            }

        paint3250.strokeWidth = 5f

        if (
            best3250.leftInnerWallX3250.isFinite() &&
            best3250.rightInnerWallX3250.isFinite() &&
            best3250.yPx3250.isFinite()
        ) {
            canvas3250.drawLine(
                best3250.leftInnerWallX3250,
                best3250.yPx3250,
                best3250.rightInnerWallX3250,
                best3250.yPx3250,
                paint3250
            )

            fillPaint3250.color = paint3250.color

            canvas3250.drawCircle(
                best3250.leftInnerWallX3250,
                best3250.yPx3250,
                6f,
                fillPaint3250
            )

            canvas3250.drawCircle(
                best3250.rightInnerWallX3250,
                best3250.yPx3250,
                6f,
                fillPaint3250
            )

            fillPaint3250.color = Color.WHITE

            canvas3250.drawText(
                "RADIAL sameY=true y=${debugFmt13250(best3250.yPx3250)} w=${debugFmt13250(best3250.widthPx3250)} pxmm=${debugFmt33250(best3250.pxPerMmFromWidth3250)}",
                12f,
                roiH3250.toFloat() - 42f,
                fillPaint3250
            )

            canvas3250.drawText(
                "conf=${debugFmt33250(best3250.confidence3250)} support=${debugFmt33250(best3250.leftSupport3250)}/${debugFmt33250(best3250.rightSupport3250)} reason=${best3250.reason3250.take(48)}",
                12f,
                roiH3250.toFloat() - 18f,
                fillPaint3250
            )
        }
    } else {
        fillPaint3250.color = Color.WHITE
        canvas3250.drawText(
            "RADIAL hole: no candidate",
            12f,
            roiH3250.toFloat() - 18f,
            fillPaint3250
        )
    }
}

private fun debugExpectedHboxY3250(
    input3250: RadialHoleWidthInputProposal3250
): Float =
    if (
        input3250.pupilY3250.isFinite() &&
        input3250.filAxisToHboxDyMm3250.isFinite() &&
        input3250.pxPerMmGuess3250.isFinite() &&
        input3250.pxPerMmGuess3250 > 0.1f
    ) {
        input3250.pupilY3250 -
                input3250.filAxisToHboxDyMm3250 * input3250.pxPerMmGuess3250
    } else {
        Float.NaN
    }
