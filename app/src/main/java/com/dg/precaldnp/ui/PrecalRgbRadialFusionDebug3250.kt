package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Auditoria visual exclusivamente. No modifica evidencia, registro ni metricas.
 * Tres dibujos con la MISMA pupila real y los MISMOS angulos por ojo:
 * impactos RGB, impactos FIL proyectado, correspondencias sobre RGB.
 */
object PrecalRgbRadialFusionDebug3250 {
    data class Eye3250(
        val name3250: String,
        val pupilGlobal3250: PointF,
        val pupilReal3250: Boolean,
        val roiGlobal3250: Rect,
        val rgbEdgeU83250: ByteArray,
        val eyeVetoU83250: ByteArray?,
        val browVetoU83250: ByteArray?
    )
    private data class Impact3250(val x: Float, val y: Float)

    fun save3250(
        ctx3250: Context,
        frame3250: PrecalGuidedEvidence3250.Frame3250,
        eyes3250: List<Eye3250>
    ) {
        val w3250 = frame3250.width3250
        val h3250 = frame3250.height3250
        require(w3250 > 0 && h3250 > 0)
        val rgb3250 = ByteArray(w3250 * h3250)
        val veto3250 = ByteArray(w3250 * h3250)
        eyes3250.forEach { eye3250 ->
            val ew3250 = eye3250.roiGlobal3250.width()
            val eh3250 = eye3250.roiGlobal3250.height()
            require(eye3250.rgbEdgeU83250.size == ew3250 * eh3250)
            for (y3250 in 0 until eh3250) for (x3250 in 0 until ew3250) {
                val local3250 = y3250 * ew3250 + x3250
                val xx3250 = eye3250.roiGlobal3250.left + x3250 - frame3250.roiLeft3250
                val yy3250 = eye3250.roiGlobal3250.top + y3250 - frame3250.roiTop3250
                if (xx3250 !in 0 until w3250 || yy3250 !in 0 until h3250) continue
                val target3250 = yy3250 * w3250 + xx3250
                if (eye3250.rgbEdgeU83250[local3250].toInt() != 0) rgb3250[target3250] = 1
                if ((eye3250.eyeVetoU83250?.getOrNull(local3250)?.toInt() ?: 0) != 0 ||
                    (eye3250.browVetoU83250?.getOrNull(local3250)?.toInt() ?: 0) != 0)
                    veto3250[target3250] = 1
            }
        }
        // Los dos inputs se consultan por separado, no desde la banda fusionada.
        fun hit3250(mask3250: ByteArray, x3250: Float, y3250: Float,
            dx3250: Float, dy3250: Float, isRgb3250: Boolean, roi3250: Rect): Impact3250? {
            val max3250 = hypot(w3250.toDouble(), h3250.toDouble()).roundToInt()
            var lastX3250 = Int.MIN_VALUE
            var lastY3250 = Int.MIN_VALUE
            for (r3250 in 4..max3250) {
                val xx3250 = (x3250 + dx3250 * r3250).roundToInt()
                val yy3250 = (y3250 + dy3250 * r3250).roundToInt()
                if (xx3250 !in 0 until w3250 || yy3250 !in 0 until h3250 ||
                    xx3250 + frame3250.roiLeft3250 !in roi3250.left until roi3250.right ||
                    yy3250 + frame3250.roiTop3250 !in roi3250.top until roi3250.bottom) break
                if (xx3250 == lastX3250 && yy3250 == lastY3250) continue
                lastX3250 = xx3250; lastY3250 = yy3250
                val idx3250 = yy3250 * w3250 + xx3250
                if (mask3250[idx3250].toInt() == 0) continue
                if (isRgb3250 && veto3250[idx3250].toInt() != 0) continue
                return Impact3250(xx3250.toFloat(), yy3250.toFloat())
            }
            return null
        }
        val stamp3250 = System.currentTimeMillis()
        val colorRgb3250 = Color.rgb(50, 170, 255)
        val colorFil3250 = Color.rgb(255, 60, 200)
        val pupilColor3250 = Color.YELLOW
        // Los tres paneles tienen idéntico origen de coordenadas: ROI bilateral.
        for (panel3250 in 0..2) {
            val bitmap3250 = Bitmap.createBitmap(w3250, h3250, Bitmap.Config.ARGB_8888)
            try {
                val canvas3250 = Canvas(bitmap3250)
                canvas3250.drawColor(Color.BLACK)
                val pixel3250 = Paint().apply { style = Paint.Style.FILL }
                for (i3250 in rgb3250.indices) {
                    val showRgb3250 = panel3250 != 1 && rgb3250[i3250].toInt() != 0 &&
                        veto3250[i3250].toInt() == 0
                    val showFil3250 = panel3250 != 0 && frame3250.fitMaskU83250[i3250].toInt() != 0
                    if (!showRgb3250 && !showFil3250) continue
                    pixel3250.color = when {
                        showRgb3250 && showFil3250 -> Color.WHITE
                        showRgb3250 -> colorRgb3250
                        else -> colorFil3250
                    }
                    canvas3250.drawPoint((i3250 % w3250).toFloat(), (i3250 / w3250).toFloat(), pixel3250)
                }
                val ray3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.GRAY; strokeWidth = 0.8f; alpha = 100
                }
                val dotRgb3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorRgb3250; style = Paint.Style.FILL }
                val dotFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorFil3250; style = Paint.Style.FILL }
                val pair3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.GREEN; strokeWidth = 1.5f; alpha = 220
                }
                val pupil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pupilColor3250; style = Paint.Style.FILL }
                for (eye3250 in eyes3250) {
                    if (!eye3250.pupilReal3250) continue
                    val px3250 = eye3250.pupilGlobal3250.x - frame3250.roiLeft3250
                    val py3250 = eye3250.pupilGlobal3250.y - frame3250.roiTop3250
                    if (!px3250.isFinite() || !py3250.isFinite() ||
                        px3250 < 0f || px3250 >= w3250.toFloat() || py3250 < 0f || py3250 >= h3250.toFloat()) continue
                    // Rayos idénticos para ambos inputs: pares por ángulo.
                    for (degree3250 in 0 until 360 step 3) {
                        val a3250 = degree3250 * PI / 180.0
                        val dx3250 = cos(a3250).toFloat()
                        val dy3250 = sin(a3250).toFloat()
                        val rgbHit3250 = hit3250(rgb3250, px3250, py3250, dx3250, dy3250, true, eye3250.roiGlobal3250)
                        val filHit3250 = hit3250(frame3250.fitMaskU83250, px3250, py3250,
                            dx3250, dy3250, false, eye3250.roiGlobal3250)
                        if (panel3250 != 1 && rgbHit3250 != null) {
                            canvas3250.drawLine(px3250,py3250,rgbHit3250.x,rgbHit3250.y,ray3250)
                            canvas3250.drawCircle(rgbHit3250.x,rgbHit3250.y,2.2f,dotRgb3250)
                        }
                        if (panel3250 != 0 && filHit3250 != null) {
                            if (panel3250 == 1)
                                canvas3250.drawLine(px3250,py3250,filHit3250.x,filHit3250.y,ray3250)
                            canvas3250.drawCircle(filHit3250.x,filHit3250.y,2.2f,dotFil3250)
                        }
                        if (panel3250 == 2 && rgbHit3250 != null && filHit3250 != null)
                            canvas3250.drawLine(rgbHit3250.x,rgbHit3250.y,
                                filHit3250.x,filHit3250.y,pair3250)
                    }
                    canvas3250.drawCircle(px3250,py3250,4.5f,pupil3250)
                }
                val name3250 = when(panel3250) {
                    0 -> "RADIAL_RGB_INPUT"
                    1 -> "RADIAL_PRECAL_FIL_INPUT"
                    else -> "RADIAL_RGB_PRECAL_FUSION"
                }
                PrecalRigidRadialAudit3250.savePng(ctx3250,bitmap3250,
                    "${name3250}_${stamp3250}.png")
            } finally { bitmap3250.recycle() }
        }
    }
}
