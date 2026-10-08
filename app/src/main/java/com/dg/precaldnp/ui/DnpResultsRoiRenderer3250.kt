package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.util.Log
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

object DnpResultsRoiRenderer3250 {

    private const val TAG = "DnpResultsRoiRenderer3250"

    // Colores acordados
    private const val ORANGE = 0xFFFF9800.toInt()   // armazón / métricas de aro
    private const val CYAN = 0xFF00BCD4.toInt()     // pupilas / referencias

    private data class Tile3250(
        val label: String,
        val roi: Rect,
        val bmp: Bitmap,
        val pupil: PointF?,
        val placed: List<PointF>?,
        val rimBottomY: Float?,
        val source3250: String,
        val eyeCenterX: Float,
        var dstX: Float = 0f,
        var dstY: Float = 0f
    )

    /**
     * Devuelve un content:// (string) de la imagen FINAL:
     * - 2 ROIs (OD/OI) en un solo PNG
     * - ambos PEGADOS en midline
     * - ambos ALINEADOS por irisline (yRef)
     * - círculo Ø útil + radio usado (sin texto)
     * - línea pupilar + marcadores pupila
     * - altura pupila->bottom rim (si existe)
     * - puente (línea + ticks en nasales) en la línea pupilar
     *
     * NO dibuja el FIL.
     */
    fun renderAndSaveFinalRois3250(
        ctx: Context,
        stillBmp: Bitmap,
        pm: DnpFacePipeline3250.PupilsMidPack3250,
        fit: DnpFacePipeline3250.FitPack3250,
        metrics: DnpMetrics3250,
        orderId3250: String,
        drawPlacedFil3250: Boolean = false,
        // Segunda geometría VISUAL, no participa en medidas ni share.
        normalizedOdPtsGlobal3250: List<PointF>? = null,
        normalizedOiPtsGlobal3250: List<PointF>? = null,
        experimentalTitle3250: String? = null
    ): String? {
        val wFull = stillBmp.width
        val hFull = stillBmp.height
        if (wFull <= 8 || hFull <= 8) return null

        val pxPerMm = metrics.pxPerMmFaceD.takeIf { it.isFinite() && it > 1e-6 }
            ?: fit.pxPerMmFaceD.takeIf { it.isFinite() && it > 1e-6 }
            ?: run {
                Log.w(
                    TAG,
                    "RENDER_NO_SCALE_AUTHORITY3250 metricPxmm=${metrics.pxPerMmFaceD} " +
                        "fitPxmm=${fit.pxPerMmFaceD} action=use_safe_roi_padding_only"
                )
                4.7
            }
        val padPx = ((10.0 * pxPerMm).coerceIn(30.0, 160.0)).toFloat()

        val odPupil = if (pm.odOkReal) pm.pupilOdDet else null
        val oiPupil = if (pm.oiOkReal) pm.pupilOiDet else null

        // yRef = irisline / pupil line oficial
        val yRef = run {
            val y = when {
                odPupil != null && oiPupil != null -> 0.5f * (odPupil.y + oiPupil.y)
                odPupil != null -> odPupil.y
                oiPupil != null -> oiPupil.y
                else -> (0.55f * hFull)
            }
            y.coerceIn(0f, (hFull - 1).toFloat())
        }

        // midline oficial en esa irisline
        val midRef = pm.midline3250.xAt(yRef, wFull).coerceIn(0f, (wFull - 1).toFloat())

        fun boundsOf(pts: List<PointF>?): RectF? {
            if (pts.isNullOrEmpty()) return null
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (p in pts) {
                if (!p.x.isFinite() || !p.y.isFinite()) continue
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
            }
            if (!minX.isFinite() || !minY.isFinite() || !maxX.isFinite() || !maxY.isFinite()) return null
            if (maxX - minX < 6f || maxY - minY < 6f) return null
            return RectF(minX, minY, maxX, maxY)
        }

        fun fallbackBaseFromPupil(p: PointF): RectF {
            return RectF(
                p.x - 260f,
                p.y - 220f,
                p.x + 260f,
                p.y + 340f
            )
        }

        fun buildMidlineAnchoredRoi3250(
            base: RectF,
            eyeCenterX: Float,
            midX: Float,
            yRefGlobal: Float,
            pad: Float,
            w: Int,
            h: Int
        ): Rect {
            val eyeIsLeftOfMid = eyeCenterX < midX
            val midI = midX.roundToInt().coerceIn(1, w - 1)

            var l = (base.left - pad).roundToInt()
            var t = (minOf(base.top - pad, yRefGlobal - pad * 0.35f)).roundToInt()
            var r = (base.right + pad).roundToInt()
            var b = (maxOf(base.bottom + pad, yRefGlobal + pad * 0.35f)).roundToInt()

            if (eyeIsLeftOfMid) {
                // el ROI izquierdo termina EXACTO en midline
                r = midI
                if (l >= r - 2) {
                    l = (r - max(120, (pad * 2f).roundToInt())).coerceAtLeast(0)
                }
            } else {
                // el ROI derecho empieza EXACTO en midline
                l = midI
                if (r <= l + 2) {
                    r = (l + max(120, (pad * 2f).roundToInt())).coerceAtMost(w)
                }
            }

            l = l.coerceIn(0, w - 2)
            t = t.coerceIn(0, h - 2)
            r = r.coerceIn(l + 2, w)
            b = b.coerceIn(t + 2, h)

            return Rect(l, t, r, b)
        }

        val bOd = boundsOf(fit.placedOdUsed)
        val bOi = boundsOf(fit.placedOiUsed)

        val baseOd = bOd ?: odPupil?.let(::fallbackBaseFromPupil)
        val baseOi = bOi ?: oiPupil?.let(::fallbackBaseFromPupil)

        val roiOd0 = baseOd?.let {
            buildMidlineAnchoredRoi3250(
                base = it,
                eyeCenterX = odPupil?.x ?: it.centerX(),
                midX = midRef,
                yRefGlobal = yRef,
                pad = padPx,
                w = wFull,
                h = hFull
            )
        }

        val roiOi0 = baseOi?.let {
            buildMidlineAnchoredRoi3250(
                base = it,
                eyeCenterX = oiPupil?.x ?: it.centerX(),
                midX = midRef,
                yRefGlobal = yRef,
                pad = padPx,
                w = wFull,
                h = hFull
            )
        }

        if (roiOd0 == null && roiOi0 == null) return null

        // Fallback: si falta uno, duplicamos el otro para no romper UI
        val rOd = roiOd0 ?: roiOi0!!
        val rOi = roiOi0 ?: roiOd0!!

        val bmpOd = Bitmap.createBitmap(stillBmp, rOd.left, rOd.top, rOd.width(), rOd.height())
        val bmpOi = Bitmap.createBitmap(stillBmp, rOi.left, rOi.top, rOi.width(), rOi.height())

        val tileOd = Tile3250(
            label = "OD",
            roi = rOd,
            bmp = bmpOd,
            pupil = odPupil,
            placed = fit.placedOdUsed,
            rimBottomY = fit.finalBottomOdYpx3250,
            source3250 = fit.fitSourceOd3250,
            eyeCenterX = odPupil?.x ?: rOd.exactCenterX()
        )

        val tileOi = Tile3250(
            label = "OI",
            roi = rOi,
            bmp = bmpOi,
            pupil = oiPupil,
            placed = fit.placedOiUsed,
            rimBottomY = fit.finalBottomOiYpx3250,
            source3250 = fit.fitSourceOi3250,
            eyeCenterX = oiPupil?.x ?: rOi.exactCenterX()
        )

        // Orden VISUAL izquierda->derecha según la foto
        val tilesVisual = listOf(tileOd, tileOi).sortedBy { it.eyeCenterX }

        // Pegados en midline: sin gap
        tilesVisual[0].dstX = 0f
        tilesVisual[1].dstX = tilesVisual[0].bmp.width.toFloat()

        // Alineación vertical por irisline
        fun localIrisY(tile: Tile3250): Float = (yRef - tile.roi.top)

        val irisLocal0 = localIrisY(tilesVisual[0])
        val irisLocal1 = localIrisY(tilesVisual[1])

        val topNeed = max(irisLocal0, irisLocal1)
        val bottomNeed = max(
            tilesVisual[0].bmp.height - irisLocal0,
            tilesVisual[1].bmp.height - irisLocal1
        )

        tilesVisual[0].dstY = topNeed - irisLocal0
        tilesVisual[1].dstY = topNeed - irisLocal1

        val outW = tilesVisual[0].bmp.width + tilesVisual[1].bmp.width
        val outH = (topNeed + bottomNeed).roundToInt().coerceAtLeast(max(bmpOd.height, bmpOi.height))

        val outBmp = createBitmap(outW, outH)
        val c = Canvas(outBmp)
        c.drawColor(Color.BLACK)

        // Pegamos los crops ya alineados por irisline
        for (tile in tilesVisual) {
            c.drawBitmap(tile.bmp, tile.dstX, tile.dstY, null)
        }

        fun mapX(globalX: Float, tile: Tile3250): Float = tile.dstX + (globalX - tile.roi.left)
        fun mapY(globalY: Float, tile: Tile3250): Float = tile.dstY + (globalY - tile.roi.top)

        // strokes adaptativos
        val baseStroke = (max(outW, outH) / 260f).coerceIn(3f, 7f)
        val paintCyan = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = CYAN
            strokeWidth = baseStroke
        }
        val paintOrange = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = ORANGE
            strokeWidth = baseStroke * 1.10f
        }
        val paintDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = CYAN
        }
        val paintFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.GREEN
            strokeWidth = baseStroke * 0.95f
        }
        val paintFilNormalized3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.MAGENTA
            strokeWidth = baseStroke * 0.85f
            pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
        }

        // Línea pupilar única, ya horizontal porque alineamos por irisline
        c.drawLine(0f, topNeed, (outW - 1).toFloat(), topNeed, paintCyan)

        // Marcadores pupila
        fun drawPupil(p: PointF?, tile: Tile3250) {
            if (p == null) return
            val x = mapX(p.x, tile)
            val y = mapY(p.y, tile)
            c.drawCircle(x, y, baseStroke * 1.8f, paintDot)
            c.drawCircle(x, y, baseStroke * 3.0f, paintCyan)
        }
        drawPupil(tileOd.pupil, tileOd)
        drawPupil(tileOi.pupil, tileOi)

        if (drawPlacedFil3250) {
            fun drawPlacedFil3250(tile3250: Tile3250) {
                val pts3250 = tile3250.placed ?: return
                if (pts3250.size < 2) return
                for (i3250 in pts3250.indices) {
                    val a3250 = pts3250[i3250]
                    val b3250 = pts3250[(i3250 + 1) % pts3250.size]
                    if (
                        !a3250.x.isFinite() || !a3250.y.isFinite() ||
                        !b3250.x.isFinite() || !b3250.y.isFinite()
                    ) {
                        continue
                    }
                    c.drawLine(
                        mapX(a3250.x, tile3250),
                        mapY(a3250.y, tile3250),
                        mapX(b3250.x, tile3250),
                        mapY(b3250.y, tile3250),
                        paintFil3250
                    )
                }
            }
            drawPlacedFil3250(tileOd)
            drawPlacedFil3250(tileOi)

            // Magenta = corrección fotográfica REAL del mismo FIL de Precal.
            // La curva verde anterior se conserva sin modificar.
            fun drawNormalizedFil3250(
                tile3250: Tile3250,
                pts3250: List<PointF>?
            ) {
                if (pts3250 == null || pts3250.size < 8) return
                // Path continuo: DashPathEffect debe conservar la fase
                // entre los segmentos (800 muestras), no reiniciarse cada punto.
                val path3250 = Path()
                var started3250 = false
                for (p3250 in pts3250) {
                    if (!p3250.x.isFinite() || !p3250.y.isFinite()) continue
                    val x3250 = mapX(p3250.x, tile3250)
                    val y3250 = mapY(p3250.y, tile3250)
                    if (!started3250) {
                        path3250.moveTo(x3250, y3250)
                        started3250 = true
                    } else {
                        path3250.lineTo(x3250, y3250)
                    }
                }
                if (started3250) {
                    path3250.close()
                    c.drawPath(path3250, paintFilNormalized3250)
                }
            }
            drawNormalizedFil3250(tileOd, normalizedOdPtsGlobal3250)
            drawNormalizedFil3250(tileOi, normalizedOiPtsGlobal3250)
        }

        // Altura (pupila -> bottom rim)
        fun drawHeight(p: PointF?, bottomY: Float?, tile: Tile3250) {
            if (p == null || bottomY == null || !bottomY.isFinite()) return
            if (bottomY <= p.y - 1f) return
            val x = mapX(p.x, tile)
            val y0 = mapY(p.y, tile)
            val y1 = mapY(bottomY, tile)
            c.drawLine(x, y0, x, y1, paintOrange)
            c.drawLine(x - 16f, y1, x + 16f, y1, paintOrange)
        }
        drawHeight(tileOd.pupil, tileOd.rimBottomY, tileOd)
        drawHeight(tileOi.pupil, tileOi.rimBottomY, tileOi)

        // Ø útil + radio usado
        fun drawDiamUtil(
            pupil: PointF?,
            placed: List<PointF>?,
            tile: Tile3250,
            eyePxPerMm3250: Double
        ) {
            if (pupil == null) return
            if (placed.isNullOrEmpty()) return

            val drawScale3250 =
                if (
                    drawPlacedFil3250 &&
                    eyePxPerMm3250.isFinite() &&
                    eyePxPerMm3250 > 1e-6
                ) {
                    eyePxPerMm3250
                } else {
                    pxPerMm
                }

            if (!drawScale3250.isFinite() || drawScale3250 <= 1e-6) return

            val cx = mapX(pupil.x, tile)
            val cy = mapY(pupil.y, tile)

            val far = farthestPointFromPupil3250(pupil, placed) ?: return

            val fx = mapX(far.x, tile)
            val fy = mapY(far.y, tile)

            val rBasePx = hypot((far.x - pupil.x).toDouble(), (far.y - pupil.y).toDouble()).toFloat()
            val extraPx = drawScale3250.toFloat() // +1 mm de radio = +2 mm de diámetro
            val rPx = (rBasePx + extraPx).coerceIn(6f, 2000f)

            c.drawCircle(cx, cy, rPx, paintOrange)
            c.drawLine(cx, cy, fx, fy, paintOrange)
            c.drawCircle(fx, fy, baseStroke * 1.8f, paintOrange)
        }

        drawDiamUtil(
            pupil = tileOd.pupil,
            placed = tileOd.placed,
            tile = tileOd,
            eyePxPerMm3250 = metrics.pxPerMmOd3250
        )

        drawDiamUtil(
            pupil = tileOi.pupil,
            placed = tileOi.placed,
            tile = tileOi,
            eyePxPerMm3250 = metrics.pxPerMmOi3250
        )

        val odSideSign = when {
            odPupil != null && odPupil.x < midRef -> -1f
            odPupil != null && odPupil.x >= midRef -> +1f
            else -> -1f
        }

        val oiSideSign = when {
            oiPupil != null && oiPupil.x < midRef -> -1f
            oiPupil != null && oiPupil.x >= midRef -> +1f
            else -> +1f
        }

        val bandHalfPx = (3.0 * pxPerMm).toFloat()

        fun nasalFromPlaced(
            placed: List<PointF>?,
            sideSign: Float,
            midX: Float,
            yRefGlobal: Float,
            bandHalf: Float,
            pupilX: Float?
        ): Float? {
            val pts = placed ?: return null
            if (pts.size < 6) return null

            val pupilDistToMid = pupilX?.takeIf { it.isFinite() }?.let { abs(it - midX) }
            val maxFromMid = (pupilDistToMid?.let { (it * 1.20f).coerceIn(30f, 260f) } ?: 220f)

            val xs = ArrayList<Float>(64)
            for (p in pts) {
                if (!p.x.isFinite() || !p.y.isFinite()) continue
                if (abs(p.y - yRefGlobal) > bandHalf) continue
                val dFromMidSigned = (p.x - midX) * sideSign
                if (dFromMidSigned < -2f) continue
                if (dFromMidSigned > maxFromMid) continue
                xs.add(p.x)
            }
            if (xs.isEmpty()) return null

            xs.sort()
            val q = if (sideSign > 0f) 0.12f else 0.88f
            val idx = (q * (xs.size - 1)).toInt().coerceIn(0, xs.size - 1)
            val i0 = (idx - 1).coerceAtLeast(0)
            val i2 = (idx + 1).coerceAtMost(xs.size - 1)
            return (xs[i0] + xs[idx] + xs[i2]) / 3f
        }

        val nasalOdX = nasalFromPlaced(
            placed = fit.placedOdUsed,
            sideSign = odSideSign,
            midX = midRef,
            yRefGlobal = yRef,
            bandHalf = bandHalfPx,
            pupilX = odPupil?.x
        )

        val nasalOiX = nasalFromPlaced(
            placed = fit.placedOiUsed,
            sideSign = oiSideSign,
            midX = midRef,
            yRefGlobal = yRef,
            bandHalf = bandHalfPx,
            pupilX = oiPupil?.x
        )

        if (nasalOdX != null && nasalOiX != null) {
            val xOd = mapX(nasalOdX, tileOd)
            val xOi = mapX(nasalOiX, tileOi)

            // puente ya horizontal porque ambos tiles quedaron alineados por yRef
            c.drawLine(xOd, topNeed, xOi, topNeed, paintOrange)

            val tick = 22f.coerceIn(14f, 34f)
            c.drawLine(xOd, topNeed - tick, xOd, topNeed + tick, paintOrange)
            c.drawLine(xOi, topNeed - tick, xOi, topNeed + tick, paintOrange)
        } else {
            Log.w(TAG, "bridge draw skipped: nasalOdX=$nasalOdX nasalOiX=$nasalOiX")
        }

        if (drawPlacedFil3250) {
            val panelPaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.argb(190, 0, 0, 0)
                }

            val textPaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = Color.WHITE
                    textSize =
                        (max(outW, outH) / 42f)
                            .coerceIn(17f, 28f)
                }

            fun fmtMm3250(v3250: Double): String =
                if (v3250.isFinite()) {
                    String.format(Locale.US, "%.2f", v3250)
                } else {
                    "-"
                }

            fun fmtScale3250(v3250: Double): String =
                if (v3250.isFinite()) {
                    String.format(Locale.US, "%.4f", v3250)
                } else {
                    "-"
                }

            val title3250 =
                experimentalTitle3250
                    ?.takeIf { it.isNotBlank() }
                    ?: "EXPERIMENTAL"

            val lines3250 =
                listOfNotNull(
                    title3250 + "  GREEN=FIL",
                    if (
                        !normalizedOdPtsGlobal3250.isNullOrEmpty() ||
                        !normalizedOiPtsGlobal3250.isNullOrEmpty()
                    ) "MAGENTA=FIL NORMALIZADO PRECAL - SOLO VISUAL" else null,
                    "px/mm OD=" + fmtScale3250(metrics.pxPerMmOd3250) +
                            "  OI=" + fmtScale3250(metrics.pxPerMmOi3250),
                    "DNP OD=" + fmtMm3250(metrics.dnpOdMm) +
                            "  OI=" + fmtMm3250(metrics.dnpOiMm) +
                            "  TOTAL=" + fmtMm3250(metrics.dnpTotalMm),
                    "Puente=" + fmtMm3250(metrics.bridgeMm) +
                            "  Alt OD=" + fmtMm3250(metrics.heightOdMm) +
                            "  Alt OI=" + fmtMm3250(metrics.heightOiMm),
                    "Diam OD=" + fmtMm3250(metrics.diamUtilOdMm) +
                            "  Diam OI=" + fmtMm3250(metrics.diamUtilOiMm)
                )

            val lineH3250 =
                textPaint3250.textSize * 1.28f

            val panelH3250 =
                lineH3250 * lines3250.size +
                        textPaint3250.textSize * 0.8f

            c.drawRect(
                0f,
                0f,
                outW.toFloat(),
                panelH3250,
                panelPaint3250
            )

            var textY3250 =
                textPaint3250.textSize * 1.15f

            lines3250.forEach { line3250 ->
                c.drawText(
                    line3250,
                    textPaint3250.textSize * 0.45f,
                    textY3250,
                    textPaint3250
                )
                textY3250 += lineH3250
            }
        }

        Log.d(
            TAG,
            "render final rois: midRef=$midRef yRef=$yRef " +
                    "roiOd=(${rOd.left},${rOd.top},${rOd.right},${rOd.bottom}) " +
                    "roiOi=(${rOi.left},${rOi.top},${rOi.right},${rOi.bottom}) " +
                    "dstOd=(${tileOd.dstX},${tileOd.dstY}) dstOi=(${tileOi.dstX},${tileOi.dstY})"
        )

        // Guardar sólo en cache interno. ResultsActivity lo muestra/compartirá
        // y lo elimina al salir mediante cleanupOnExit.
        val uriStr = savePngToCache3250(ctx, outBmp, orderId3250)

        try {
            bmpOd.recycle()
        } catch (_: Throwable) {
        }
        try {
            bmpOi.recycle()
        } catch (_: Throwable) {
        }

        return uriStr
    }

    private fun savePngToCache3250(
        ctx: Context,
        bmp: Bitmap,
        orderId: String
    ): String? {
        return try {
            val dir3250 =
                File(
                    ctx.cacheDir,
                    "dnp_results_3250"
                ).apply {
                    mkdirs()
                }

            val file3250 =
                File(
                    dir3250,
                    "DNP_${orderId}_${System.currentTimeMillis()}.png"
                )

            FileOutputStream(file3250).use { out3250 ->
                check(
                    bmp.compress(
                        Bitmap.CompressFormat.PNG,
                        100,
                        out3250
                    )
                ) {
                    "result_png_compress_failed"
                }
            }

            Uri.fromFile(file3250).toString()

        } catch (t: Throwable) {
            Log.e(
                TAG,
                "savePngToCache3250 error",
                t
            )
            null
        }
    }

    private fun farthestPointFromPupil3250(
        pupilPx: PointF,
        placedFilPx: List<PointF>?
    ): PointF? {
        if (placedFilPx.isNullOrEmpty()) return null

        var bestPt: PointF? = null
        var bestD2 = -1.0

        for (p in placedFilPx) {
            if (!p.x.isFinite() || !p.y.isFinite()) continue
            val dx = (p.x - pupilPx.x).toDouble()
            val dy = (p.y - pupilPx.y).toDouble()
            val d2 = dx * dx + dy * dy
            if (d2 > bestD2) {
                bestD2 = d2
                bestPt = p
            }
        }
        return bestPt
    }

}
