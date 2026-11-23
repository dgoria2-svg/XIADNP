package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Debug preview displayed directly in ResultsActivity.
 * Precal/FIL source vertices remain at their original calibrated coordinates.
 * Only the observed Face binary is inversely transformed into that reference.
 * Strictly visual: never used as a measurement authority.
 */
internal object MatchNetLiveDebugRenderer3250 {
    fun render3250(
        ctx: Context,
        evidence: WorkMaskRgbEvidence3250.Evidence3250,
        sourceFils: List<List<PointF>>,
        before: WorkMaskPrecalGeometry3250.Fit3250,
        after: WorkMaskPrecalGeometry3250.Fit3250,
        precalBridge: PointF
    ): String {
        require(sourceFils.size == 2 && sourceFils.all { it.size >= 100 })
        val source = sourceFils.flatten()
        val xMin = source.minOf { it.x } - 55f
        val xMax = source.maxOf { it.x } + 55f
        val yMin = source.minOf { it.y } - 55f
        val yMax = source.maxOf { it.y } + 55f
        val faceW = evidence.roi3250.width()
        val faceH = evidence.roi3250.height()
        require(evidence.edges3250.size == faceW * faceH)
        val pixels = IntArray(faceW * faceH) { i ->
            if ((evidence.edges3250[i].toInt() and 255) != 0)
                Color.rgb(112, 120, 133) else Color.TRANSPARENT
        }
        val observed = Bitmap.createBitmap(pixels, faceW, faceH, Bitmap.Config.ARGB_8888)
        val out = Bitmap.createBitmap(1720, 590, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(out)
            canvas.drawColor(Color.rgb(8, 14, 24))
            val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = 25f
            }
            val fine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.LTGRAY; textSize = 17f
            }
            val edgePaint = Paint().apply { isFilterBitmap = false; alpha = 225 }
            val cyan = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.CYAN; style = Paint.Style.STROKE
            }
            val yellow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 215, 46); style = Paint.Style.FILL
            }
            val red = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 80, 91); style = Paint.Style.STROKE
            }
            val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(80, 93, 109); style = Paint.Style.STROKE; strokeWidth = 1f
            }

            fun panel(index: Int, caption: String, fit: WorkMaskPrecalGeometry3250.Fit3250) {
                val left = if (index == 0) 14f else 868f
                val top = 85f
                val panelW = 838f
                val panelH = 438f
                canvas.drawText(caption, left + 10f, 36f, label)
                canvas.drawText(
                    "X fijo; Face x " + (1f / fit.pose.sx) +
                    "  Y ROI " + fit.pose.ty + "  cobertura " + fit.coverage,
                    left + 10f, 63f, fine
                )
                canvas.drawRect(left, top, left + panelW, top + panelH, pLine)
                val factor = min((panelW - 28f) / (xMax - xMin),
                                 (panelH - 28f) / (yMax - yMin))
                val dx = left + (panelW - (xMax - xMin) * factor) / 2f
                val dy = top + (panelH - (yMax - yMin) * factor) / 2f
                canvas.save()
                canvas.clipRect(left + 2f, top + 2f, left + panelW - 2f, top + panelH - 2f)
                canvas.translate(dx, dy)
                canvas.scale(factor, factor)
                canvas.translate(-xMin, -yMin)

                // Pose is Precal -> Face; invert so Face binary is drawn on fixed Precal.
                val a = fit.pose.matrix()
                val toFace = Matrix().apply {
                    setValues(floatArrayOf(a[0], a[1], a[2], a[3], a[4], a[5], 0f, 0f, 1f))
                }
                val toPrecal = Matrix()
                check(toFace.invert(toPrecal)) { "MATCHNET_NON_INVERTIBLE_POSE" }
                canvas.drawBitmap(observed, toPrecal, edgePaint)

                cyan.strokeWidth = 2.1f / factor
                red.strokeWidth = 1.3f / factor
                canvas.drawLine(precalBridge.x, yMin, precalBridge.x, yMax, red)
                for (rim in sourceFils) {
                    val path = Path()
                    path.moveTo(rim.first().x, rim.first().y)
                    for (i in 1 until rim.size) path.lineTo(rim[i].x, rim[i].y)
                    path.close()
                    canvas.drawPath(path, cyan)

                    for (i in rim.indices step 2) {
                        val p = rim[i]
                        val q = fit.pose.map(p)
                        val x = q.x.roundToInt()
                        val y = q.y.roundToInt()
                        if (x !in 0 until faceW || y !in 0 until faceH) continue
                        val d = evidence.distances3250[y * faceW + x]
                        if (d.isFinite() && d <= 2f) canvas.drawCircle(
                            p.x, p.y, 2.6f / factor, yellow
                        )
                    }
                }
                canvas.restore()
            }

            panel(0, "ANTES: origen X puente/midline", before)
            panel(1, "DESPUES: solo desplazamiento Y", after)
            canvas.drawText(
                "CELESTE Precal fijo   |   GRIS Face reescalado   |   AMARILLO proximidad <=2px   |   ROJO puente Precal",
                28f, 565f, fine
            )
            val folder = File(ctx.cacheDir, "matchnet_live").apply { check(isDirectory || mkdirs()) }
            val file = File(folder, "matchnet_y_preview.png")
            FileOutputStream(file).use { stream ->
                check(out.compress(Bitmap.CompressFormat.PNG, 100, stream))
            }
            return Uri.fromFile(file).toString()
        } finally {
            observed.recycle()
            out.recycle()
        }
    }
}
