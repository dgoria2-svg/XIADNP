package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.os.Environment
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Experimental debug stored at full resolution in phone Gallery via MediaStore.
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
        precalBridge: PointF,
        eyeCentres: List<PointF>,
        refinement: MatchNetEyeScaleAudit3250.Result3250?
    ): String {
        require(sourceFils.size == 2 && eyeCentres.size == 2 && sourceFils.all { it.size >= 100 })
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
        val out = Bitmap.createBitmap(2580, 590, Bitmap.Config.ARGB_8888)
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

            fun panel(
                index: Int, caption: String, fit: WorkMaskPrecalGeometry3250.Fit3250,
                perEye: MatchNetEyeScaleAudit3250.Result3250? = null
            ) {
                val left = 14f + index * 854f
                val top = 85f
                val panelW = 838f
                val panelH = 438f
                canvas.drawText(caption, left + 10f, 36f, label)
                val status = if (perEye == null)
                    "X fijo; Face x " + (1f / fit.pose.sx) +
                    "  Y ROI " + fit.pose.ty + "  cobertura " + fit.coverage
                else
                    "Izq " + perEye.factor3250(0) + " / Der " +
                    perEye.factor3250(1) + " (escala relativa). Y fijo."
                canvas.drawText(status, left + 10f, 63f, fine)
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
                if (perEye != null) {
                    // No synthetic edges: local magnification moves the observed Face
                    // edge pixels in their own Precal reference patch.
                    // Two independent patches preserve the global bridge/midline.
                    val background = Paint().apply { color = Color.rgb(8, 14, 24) }
                    for (eye in 0..1) {
                        val rim = sourceFils[eye]
                        val f = perEye.factor3250(eye)
                        if (f == 1f) continue
                        val padding = 12f
                        val boundsLeft = rim.minOf { it.x } - padding
                        val boundsRight = rim.maxOf { it.x } + padding
                        val boundsTop = rim.minOf { it.y } - padding
                        val boundsBottom = rim.maxOf { it.y } + padding
                        // Prevent local patches from crossing the common nasal origin.
                        val centreX = eyeCentres[eye].x
                        val clipLeft = if (centreX < precalBridge.x)
                            boundsLeft else kotlin.math.max(boundsLeft, precalBridge.x + 2f)
                        val clipRight = if (centreX < precalBridge.x)
                            kotlin.math.min(boundsRight, precalBridge.x - 2f) else boundsRight
                        canvas.save()
                        canvas.clipRect(clipLeft, boundsTop, clipRight, boundsBottom)
                        canvas.drawRect(clipLeft, boundsTop, clipRight, boundsBottom, background)
                        val localFaceToPrecal = Matrix(toPrecal)
                        localFaceToPrecal.postScale(
                            1f / f, 1f / f, eyeCentres[eye].x, eyeCentres[eye].y
                        )
                        canvas.drawBitmap(observed, localFaceToPrecal, edgePaint)
                        canvas.restore()
                    }
                }

                cyan.strokeWidth = 2.1f / factor
                red.strokeWidth = 1.3f / factor
                canvas.drawLine(precalBridge.x, yMin, precalBridge.x, yMax, red)
                for (rim in sourceFils) {
                    val path = Path()
                    path.moveTo(rim.first().x, rim.first().y)
                    for (i in 1 until rim.size) path.lineTo(rim[i].x, rim[i].y)
                    path.close()
                    canvas.drawPath(path, cyan)

                    val eyeIndex = sourceFils.indexOf(rim)
                    val fEye = perEye?.factor3250(eyeIndex) ?: 1f
                    for (i in rim.indices step 2) {
                        val p = rim[i]
                        val q = if (perEye != null)
                            MatchNetEyeScaleAudit3250.mapLocal3250(
                                fit.pose, eyeCentres[eyeIndex], p, fEye
                            )
                        else fit.pose.map(p)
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
            panel(1, "GLOBAL: despues del ajuste Y", after)
            panel(2, "FINAL DEBUG: escala local por ojo", after, refinement)
            canvas.drawText(
                "CELESTE Precal fijo   |   GRIS Face proyectado   |   AMARILLO proximidad <=2px   |   ROJO puente   |   Correccion local solo diagnostica",
                28f, 565f, fine
            )
            // Public Pictures album, not private cache and not ResultsActivity.
            // A unique name preserves every capture instead of overwriting it.
            val name = "MatchNet_" +
                SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date()) + ".png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/DNPxIA/MatchNet")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = ctx.contentResolver
            val destination = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MATCHNET_MEDIASTORE_INSERT_FAILED")
            try {
                resolver.openOutputStream(destination, "w")?.use { stream ->
                    check(out.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        "MATCHNET_MEDIASTORE_COMPRESS_FAILED"
                    }
                } ?: error("MATCHNET_MEDIASTORE_OPEN_FAILED")
                val published = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                check(resolver.update(destination, published, null, null) == 1) {
                    "MATCHNET_MEDIASTORE_PUBLISH_FAILED"
                }
                return destination.toString()
            } catch (error: Exception) {
                resolver.delete(destination, null, null)
                throw error
            }
        } finally {
            observed.recycle()
            out.recycle()
        }
    }
}
