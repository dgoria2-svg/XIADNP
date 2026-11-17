package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.util.Log
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.FileOutputStream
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
     * Experimento: dibuja el FIL en magenta punteado para auditar alturas.
     */
    fun renderAndSaveFinalRois3250(
        ctx: Context,
        stillBmp: Bitmap,
        pm: DnpFacePipeline3250.PupilsMidPack3250,
        fit: DnpFacePipeline3250.FitPack3250,
        metrics: DnpMetrics3250,
        orderId3250: String,
        metricFrame3250: WorkMaskMetricFrame3250? = null,
        bridgeContactsGlobal3250: List<PointF> = emptyList()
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

        // Results: do not draw FIL. Retain source FIL coordinates internally
        // to calculate fitting height and useful diameter from the real shape.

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

        // Altura de montaje: intersección INFERIOR real del FIL en X pupilar.
        // Usa la misma función que V10OutputSelection y el BOX manual.
        fun drawHeight(p: PointF?, bottomY: Float?, tile: Tile3250) {
            if (p == null) return
            // Photo overlay: height is drawn on the GLOBAL IMAGE vertical
            // through the actual pupil. Its lower end intersects the FIL at
            // this same X; never use a rotated metric-frame X for the drawing.
            // Numeric metrics, WorkMatch pose and FIL geometry are unchanged.
            val verticalBottomY3250 =
                DnpFilVerticalHeight3250.lowerYAtPupilX3250(tile.placed, p)
            val metricBottom3250 = metricFrame3250?.bottom3250(tile.placed.orEmpty(), p)
            Log.d(TAG, "RENDER_ALT_CONTRACT3250[${tile.label}] " +
                "metricBottomY=$bottomY metricFrameBottomY=${metricBottom3250?.y} " +
                "imageVerticalBottomY=$verticalBottomY3250 " +
                "deltaVsMetricPx=${if (bottomY != null && verticalBottomY3250 != null) verticalBottomY3250-bottomY else Float.NaN} " +
                "pupilX=${p.x} pupilY=${p.y} imageVertical=true")
            if (verticalBottomY3250 == null) return
            val x = mapX(p.x, tile)
            val y0 = mapY(p.y, tile)
            val y1 = mapY(verticalBottomY3250, tile)
            c.drawLine(x, y0, x, y1, paintOrange)
            c.drawLine(x - 16f, y1, x + 16f, y1, paintOrange)
        }
        if(metrics.heightOdMm.isFinite()) drawHeight(tileOd.pupil, tileOd.rimBottomY, tileOd)
        if(metrics.heightOiMm.isFinite()) drawHeight(tileOi.pupil, tileOi.rimBottomY, tileOi)

        // Ø útil + radio usado
        fun drawDiamUtil(
            pupil: PointF?,
            placed: List<PointF>?,
            eyePxPerMm: Double,
            tile: Tile3250
        ) {
            if (pupil == null) return
            if (placed.isNullOrEmpty()) return
            if (!eyePxPerMm.isFinite() || eyePxPerMm <= 1e-6) return

            val cx = mapX(pupil.x, tile)
            val cy = mapY(pupil.y, tile)

            val far = farthestPointFromPupil3250(pupil, placed) ?: return

            val fx = mapX(far.x, tile)
            val fy = mapY(far.y, tile)

            if(metricFrame3250!=null) {
                val pMm3250=metricFrame3250.toMm3250(pupil)
                val source3250=placed.map(metricFrame3250::toMm3250)
                val farMm3250=source3250.maxByOrNull {hypot((it.x-pMm3250.x).toDouble(),(it.y-pMm3250.y).toDouble())}?:return
                val radiusMm3250=hypot((farMm3250.x-pMm3250.x).toDouble(),(farMm3250.y-pMm3250.y).toDouble())+1.0
                val path3250=Path()
                for(k3250 in 0..128) {
                    val angle3250=k3250*2.0*Math.PI/128
                    val global3250=metricFrame3250.toGlobal3250(PointF(
                        (pMm3250.x+radiusMm3250*kotlin.math.cos(angle3250)).toFloat(),
                        (pMm3250.y+radiusMm3250*kotlin.math.sin(angle3250)).toFloat()))
                    if(k3250==0)path3250.moveTo(mapX(global3250.x,tile),mapY(global3250.y,tile))
                    else path3250.lineTo(mapX(global3250.x,tile),mapY(global3250.y,tile))
                }
                path3250.close();c.drawPath(path3250,paintOrange)
                val farGlobal3250=metricFrame3250.toGlobal3250(farMm3250)
                c.drawLine(cx,cy,mapX(farGlobal3250.x,tile),mapY(farGlobal3250.y,tile),paintOrange)
                return
            }
            val rBasePx = hypot((far.x - pupil.x).toDouble(), (far.y - pupil.y).toDouble()).toFloat()
            val extraPx = eyePxPerMm.toFloat() // +1 mm de radio = +2 mm de diámetro
            val rPx = (rBasePx + extraPx).coerceIn(6f, 2000f)

            c.drawCircle(cx, cy, rPx, paintOrange)
            c.drawLine(cx, cy, fx, fy, paintOrange)
            c.drawCircle(fx, fy, baseStroke * 1.8f, paintOrange)
        }

        drawDiamUtil(
            pupil = tileOd.pupil,
            placed = tileOd.placed,
            eyePxPerMm = metrics.pxPerMmOd3250,
            tile = tileOd
        )

        drawDiamUtil(
            pupil = tileOi.pupil,
            placed = tileOi.placed,
            eyePxPerMm = metrics.pxPerMmOi3250,
            tile = tileOi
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

        fun bandHalfPx3250(eyePxPerMm: Double): Float =
            (3.0 * eyePxPerMm)
                .takeIf { it.isFinite() && it > 0.0 }
                ?.toFloat()
                ?.coerceIn(4f, 80f)
                ?: 12f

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
            bandHalf = bandHalfPx3250(metrics.pxPerMmOd3250),
            pupilX = odPupil?.x
        )

        val nasalOiX = nasalFromPlaced(
            placed = fit.placedOiUsed,
            sideSign = oiSideSign,
            midX = midRef,
            yRefGlobal = yRef,
            bandHalf = bandHalfPx3250(metrics.pxPerMmOi3250),
            pupilX = oiPupil?.x
        )

        if(metricFrame3250!=null&&bridgeContactsGlobal3250.size==2 &&
            metrics.bridgeMm.isFinite() && metrics.bridgeMm>0.0) {
            // The two real nasal extrema are allowed to have DIFFERENT Y.
            // Connecting their 2-D positions makes a hypotenuse, not DBL.
            // Draw the measured/estimated Precal boxing bridge as a horizontal
            // dimension in the photo plane. The source FIL and raw pose remain
            // untouched; no artificial nasal edge is inserted.
            val pair3250=bridgeContactsGlobal3250.map {p3250->
                val tile3250=if(p3250.x<midRef)tilesVisual[0]else tilesVisual[1]
                PointF(mapX(p3250.x,tile3250),mapY(p3250.y,tile3250))
            }
            val originGlobal3250=metricFrame3250.toGlobal3250(PointF(0f,0f))
            val oneMmGlobal3250=metricFrame3250.toGlobal3250(PointF(1f,0f))
            val horizontalPxPerMm3250=abs(oneMmGlobal3250.x-originGlobal3250.x)
            val bridgeWidthPx3250=(metrics.bridgeMm*horizontalPxPerMm3250).toFloat()
            val midX3250=(pair3250[0].x+pair3250[1].x)*.5f
            val yDimension3250=(pair3250[0].y+pair3250[1].y)*.5f
            if(bridgeWidthPx3250.isFinite() && bridgeWidthPx3250>0f) {
                val leftX3250=midX3250-bridgeWidthPx3250*.5f
                val rightX3250=midX3250+bridgeWidthPx3250*.5f
                c.drawLine(leftX3250,yDimension3250,rightX3250,yDimension3250,paintOrange)
                c.drawLine(leftX3250,yDimension3250-12f,leftX3250,yDimension3250+12f,paintOrange)
                c.drawLine(rightX3250,yDimension3250-12f,rightX3250,yDimension3250+12f,paintOrange)
                Log.i(TAG,"RENDER_BRIDGE_HORIZONTAL3250 valueMm=${metrics.bridgeMm} "+
                    "lengthPx=$bridgeWidthPx3250 horizontalPxPerMm=$horizontalPxPerMm3250 "+
                    "sourceContactDyPx=${abs(pair3250[1].y-pair3250[0].y)} "+
                    "drawDyPx=0 source=PRECAL_CORRECTED_BOXING_GAP "+
                    "rawPhotoAndFilUnchanged=true")
            }
        } else if (metrics.bridgeRawMm3250.isFinite() && nasalOdX != null && nasalOiX != null) {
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

