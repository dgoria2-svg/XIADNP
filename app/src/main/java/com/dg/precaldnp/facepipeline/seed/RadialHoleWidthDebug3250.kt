package com.dg.precaldnp.facepipeline.seed

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250

private const val V9_DEBUG_TAG_3250 = "V9PreClean3250"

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
    v9Fit3250: RadialHoleV9FilFit3250? = null,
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
        v9ForRender3250 = v9Fit3250,
        selection3250 = selection3250,
        scannerRawLine3250 = scannerRawLine3250,
        drawAllCandidates3250 = drawAllCandidates3250,
        drawRejectedFirstContacts3250 = drawRejectedFirstContacts3250
    )

    return bmp3250
}
fun drawV9PreCleanEvidence3250(
    eyeLabel3250: String,
    roiW3250: Int,
    roiH3250: Int,
    grayRoiU83250: ByteArray?,
    rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    keptPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    pupilLocal3250: PointF
): Bitmap {

    val bmp3250 =
        createBitmap(roiW3250, roiH3250)

    // --------------------------------------------------------
    // Fondo: ROI gris real
    // --------------------------------------------------------
    if (
        grayRoiU83250 != null &&
        grayRoiU83250.size >= roiW3250 * roiH3250
    ) {
        val pixels3250 =
            IntArray(roiW3250 * roiH3250)

        var i3250 = 0

        while (i3250 < pixels3250.size) {
            val g3250 =
                grayRoiU83250[i3250].toInt() and 0xFF

            pixels3250[i3250] =
                Color.rgb(
                    g3250,
                    g3250,
                    g3250
                )

            i3250++
        }

        bmp3250.setPixels(
            pixels3250,
            0,
            roiW3250,
            0,
            0,
            roiW3250,
            roiH3250
        )
    } else {
        bmp3250.eraseColor(Color.BLACK)
    }

    val canvas3250 =
        Canvas(bmp3250)

    val paint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

    fun drawPoly3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        color3250: Int,
        width3250: Float
    ) {
        val pts3250 =
            poly3250.pointsLocal

        if (pts3250.size < 2) return

        paint3250.color = color3250
        paint3250.strokeWidth = width3250

        var previous3250 =
            pts3250.first()

        for (i3250 in 1 until pts3250.size) {
            val current3250 =
                pts3250[i3250]

            if (
                previous3250.x.isFinite() &&
                previous3250.y.isFinite() &&
                current3250.x.isFinite() &&
                current3250.y.isFinite()
            ) {
                canvas3250.drawLine(
                    previous3250.x,
                    previous3250.y,
                    current3250.x,
                    current3250.y,
                    paint3250
                )
            }

            previous3250 =
                current3250
        }
    }

    // --------------------------------------------------------
    // 1) Universo original, gris tenue.
    // --------------------------------------------------------
    rawPolys3250.forEach { poly3250 ->
        drawPoly3250(
            poly3250 = poly3250,
            color3250 = Color.argb(
                100,
                180,
                180,
                180
            ),
            width3250 = 1.0f
        )
    }

    // --------------------------------------------------------
    // 2) Eliminadas por PRESEED -> ROJO
    // --------------------------------------------------------
    rawPolys3250.forEach { poly3250 ->

        val survived3250 =
            keptPolys3250.any { kept3250 ->
                kept3250 === poly3250
            }

        if (!survived3250) {
            drawPoly3250(
                poly3250 = poly3250,
                color3250 = Color.RED,
                width3250 = 2.2f
            )
        }
    }

    // --------------------------------------------------------
    // 3) Sobrevivientes -> VERDE
    // Se dibujan al final para que queden visibles.
    // --------------------------------------------------------
    keptPolys3250.forEach { poly3250 ->
        drawPoly3250(
            poly3250 = poly3250,
            color3250 = Color.GREEN,
            width3250 = 2.2f
        )
    }

    // --------------------------------------------------------
    // 4) Pupila -> AZUL
    // --------------------------------------------------------
    paint3250.color = Color.BLUE
    paint3250.strokeWidth = 2.5f
    paint3250.style = Paint.Style.STROKE

    canvas3250.drawCircle(
        pupilLocal3250.x,
        pupilLocal3250.y,
        7f,
        paint3250
    )

    canvas3250.drawLine(
        pupilLocal3250.x - 10f,
        pupilLocal3250.y,
        pupilLocal3250.x + 10f,
        pupilLocal3250.y,
        paint3250
    )

    canvas3250.drawLine(
        pupilLocal3250.x,
        pupilLocal3250.y - 10f,
        pupilLocal3250.x,
        pupilLocal3250.y + 10f,
        paint3250
    )

    val rawPts3250 =
        rawPolys3250.sumOf {
            it.pointsLocal.size
        }

    val keptPts3250 =
        keptPolys3250.sumOf {
            it.pointsLocal.size
        }

    Log.d(
        V9_DEBUG_TAG_3250,
        "V9_PRECLEAN_AUDIT3250[$eyeLabel3250] " +
                "rawPolys=${rawPolys3250.size} " +
                "keptPolys=${keptPolys3250.size} " +
                "removedPolys=${rawPolys3250.size - keptPolys3250.size} " +
                "rawPts=$rawPts3250 " +
                "keptPts=$keptPts3250 " +
                "removedPts=${rawPts3250 - keptPts3250}"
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
    v9ForRender3250: RadialHoleV9FilFit3250? = null,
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
    // V8 + V9 FIL FIT
    //
    // V7 queda deliberadamente fuera del render.
    // V8 = NEGRO
    // V9 FIL colocado = rojo
    // RADIAL seleccionado = VERDE (se dibuja después, sin cambios)
    // ============================================================
    val auditV83250 = selection3250.arcLimitsAudit3250
    val v8PairForRender3250 = auditV83250?.localV8SelectedPair3250

    fun drawObserverPair3250(
        leftX3250: Float,
        leftY3250: Float,
        rightX3250: Float,
        rightY3250: Float,
        color3250: Int
    ) {
        if (
            !leftX3250.isFinite() ||
            !leftY3250.isFinite() ||
            !rightX3250.isFinite() ||
            !rightY3250.isFinite()
        ) {
            return
        }

        paint3250.color = color3250
        paint3250.strokeWidth = 1.5f

        // X observadas: se conservan visibles a toda la altura.
        canvas3250.drawLine(
            leftX3250,
            0f,
            leftX3250,
            roiH3250.toFloat(),
            paint3250
        )
        canvas3250.drawLine(
            rightX3250,
            0f,
            rightX3250,
            roiH3250.toFloat(),
            paint3250
        )

        // Segmento REAL entre los dos contactos; puede quedar inclinado.
        paint3250.strokeWidth = 3.0f
        canvas3250.drawLine(
            leftX3250,
            leftY3250,
            rightX3250,
            rightY3250,
            paint3250
        )

        fillPaint3250.color = color3250
        canvas3250.drawCircle(leftX3250, leftY3250, 5.0f, fillPaint3250)
        canvas3250.drawCircle(rightX3250, rightY3250, 5.0f, fillPaint3250)
    }

    if (v8PairForRender3250 != null) {
        val v8Left3250 = v8PairForRender3250.leftContact3250
        val v8Right3250 = v8PairForRender3250.rightContact3250

        drawObserverPair3250(
            leftX3250 = v8Left3250.xPx3250,
            leftY3250 = v8Left3250.yPx3250,
            rightX3250 = v8Right3250.xPx3250,
            rightY3250 = v8Right3250.yPx3250,
            color3250 = Color.BLACK
        )

        fillPaint3250.color = Color.BLACK
        canvas3250.drawText(
            "ARC V8 X=${debugFmt13250(v8PairForRender3250.widthPx3250)} " +
                    "YL=${debugFmt13250(v8Left3250.yPx3250)} " +
                    "YR=${debugFmt13250(v8Right3250.yPx3250)} " +
                    "L=${debugFmt13250(v8Left3250.xPx3250)} " +
                    "R=${debugFmt13250(v8Right3250.xPx3250)}",
            12f,
            48f,
            fillPaint3250
        )
    }

    if (v9ForRender3250?.available3250 == true) {
        val v9Color3250 = Color.RED
        val filPlaced3250 = v9ForRender3250.transformedFilPtsPx3250

        // FIL completo colocado por la solución V9. No se fuerza cierre:
        // el formato U del FIL conserva el orden real recibido.
        paint3250.color = v9Color3250
        paint3250.strokeWidth = 2.6f

        var previous3250: PointF? = null
        for (p3250 in filPlaced3250) {
            if (!p3250.x.isFinite() || !p3250.y.isFinite()) {
                previous3250 = null
                continue
            }

            val prev3250 = previous3250
            if (prev3250 != null) {
                canvas3250.drawLine(
                    prev3250.x,
                    prev3250.y,
                    p3250.x,
                    p3250.y,
                    paint3250
                )
            }
            previous3250 = p3250
        }

        val v9Left3250 = v9ForRender3250.leftPoint3250
        val v9Right3250 = v9ForRender3250.rightPoint3250

        if (
            v9Left3250 != null &&
            v9Right3250 != null &&
            v9Left3250.x.isFinite() &&
            v9Left3250.y.isFinite() &&
            v9Right3250.x.isFinite() &&
            v9Right3250.y.isFinite()
        ) {
            // Eje HBOX que resolvió el giro.
            paint3250.strokeWidth = 4.5f
            canvas3250.drawLine(
                v9Left3250.x,
                v9Left3250.y,
                v9Right3250.x,
                v9Right3250.y,
                paint3250
            )

            fillPaint3250.color = v9Color3250
            canvas3250.drawCircle(v9Left3250.x, v9Left3250.y, 6f, fillPaint3250)
            canvas3250.drawCircle(v9Right3250.x, v9Right3250.y, 6f, fillPaint3250)
        }

        fillPaint3250.color = v9Color3250
        canvas3250.drawText(
            "V9 FIL YL=${debugFmt13250(v9ForRender3250.yLeftPx3250)} " +
                    "YR=${debugFmt13250(v9ForRender3250.yRightPx3250)} " +
                    "ROT=${debugFmt33250(v9ForRender3250.rotationDeg3250)}deg " +
                    "X=${debugFmt13250(v9ForRender3250.horizontalWidthPx3250)}",
            12f,
            70f,
            fillPaint3250
        )

        canvas3250.drawText(
            "V9 pxmm=${debugFmt33250(v9ForRender3250.pxPerMm3250)} " +
                    "Haxis=${debugFmt13250(v9ForRender3250.hboxAxisWidthPx3250)} " +
                    "fit=${debugFmt33250(v9ForRender3250.medianResidualMm3250)}/" +
                    "${debugFmt33250(v9ForRender3250.p80ResidualMm3250)}mm " +
                    "cov=${debugFmt33250(v9ForRender3250.leftCoverage3250)}/" +
                    "${debugFmt33250(v9ForRender3250.rightCoverage3250)} " +
                    "strong=${v9ForRender3250.fitStrong3250}",
            12f,
            92f,
            fillPaint3250
        )
    } else {
        fillPaint3250.color = Color.rgb(255, 165, 0)
        canvas3250.drawText(
            "V9 FIL: ${v9ForRender3250?.reason3250 ?: "v9_not_provided"}",
            12f,
            70f,
            fillPaint3250
        )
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
