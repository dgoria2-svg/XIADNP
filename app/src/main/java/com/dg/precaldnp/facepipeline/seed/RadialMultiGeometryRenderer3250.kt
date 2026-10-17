package com.dg.precaldnp.facepipeline.seed

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.util.Log
import kotlin.math.max

/**
 * Tres dibujos multihit SHADOW sobre fotografia, no sobre el binario.
 * No modifica ni devuelve metricas. Los IDs quedan solamente en logs.
 */
object RadialMultiGeometryRenderer3250 {
    private const val TAG = "RadialMultiGeometryRenderer3250"
    private const val HEADER_3250 = 44f

    private val RANK_COLORS_3250 = intArrayOf(
        Color.rgb(255, 211, 76), Color.rgb(59, 208, 247),
        Color.rgb(255, 136, 65), Color.rgb(230, 100, 239)
    )
    private val WALL_3250 = Color.rgb(55, 220, 242)
    private val CONTACT_3250 = Color.rgb(72, 248, 144)
    private val FIL_3250 = Color.rgb(251, 238, 95)

    fun dump3250(
        still3250: Bitmap,
        roi3250: Rect,
        input3250: RadialHoleWidthInputProposal3250,
        result3250: RadialMultiGeometryAudit3250.Result3250,
        save3250: (Bitmap, String) -> Boolean
    ) {
        if (roi3250.left < 0 || roi3250.top < 0 ||
            roi3250.right > still3250.width || roi3250.bottom > still3250.height ||
            roi3250.width() < 2 || roi3250.height() < 2
        ) {
            Log.w(TAG, "MULTIHIT_DRAW_SKIP3250[" + input3250.eye3250 + "] invalid ROI")
            return
        }
        val eye3250 = input3250.eye3250
        val w3250 = roi3250.width()
        val h3250 = roi3250.height()
        val photo3250 = Bitmap.createBitmap(
            still3250, roi3250.left, roi3250.top, w3250, h3250
        )
        try {
            fun paint3250(color3250: Int, width3250: Float = 2f, filled3250: Boolean = false): Paint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = color3250
                    strokeWidth = width3250
                    style = if (filled3250) Paint.Style.FILL else Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }

            fun vertical3250(canvas3250: Canvas, x3250: Float, brush3250: Paint) {
                if (x3250.isFinite()) canvas3250.drawLine(
                    x3250, HEADER_3250, x3250, HEADER_3250 + h3250, brush3250
                )
            }

            fun dot3250(canvas3250: Canvas, x3250: Float, y3250: Float,
                        brush3250: Paint, radius3250: Float = 2.1f) {
                if (x3250.isFinite() && y3250.isFinite() &&
                    x3250 >= 0f && x3250 < w3250 && y3250 >= 0f && y3250 < h3250
                ) canvas3250.drawCircle(x3250, y3250 + HEADER_3250, radius3250, brush3250)
            }

            fun render3250(suffix3250: String, title3250: String, draw3250: (Canvas) -> Unit) {
                val image3250 = Bitmap.createBitmap(
                    w3250, h3250 + HEADER_3250.toInt(), Bitmap.Config.ARGB_8888
                )
                try {
                    val canvas3250 = Canvas(image3250)
                    canvas3250.drawColor(Color.BLACK)
                    canvas3250.drawBitmap(photo3250, 0f, HEADER_3250, null)
                    val titlePaint3250 = paint3250(Color.WHITE, filled3250 = true).apply {
                        textSize = 13f
                    }
                    canvas3250.drawText(title3250, 5f, 18f, titlePaint3250)
                    draw3250(canvas3250)
                    val saved3250 = save3250(image3250, "MULTIHIT_" + suffix3250 + "_" + eye3250)
                    Log.d(TAG, "MULTIHIT_DRAW3250[" + eye3250 + "] file=" + suffix3250 +
                        " saved=" + saved3250 +
                        " available=" + result3250.available3250 + " authority=false")
                } finally {
                    image3250.recycle()
                }
            }

            render3250("ALL", "MULTIHIT ALL " + eye3250 +
                "  1 AMARILLO  2 CELESTE  3 NARANJA  4 ROSA") { canvas3250 ->
                val brush3250 = paint3250(Color.WHITE, filled3250 = true)
                input3250.radialContacts3250.forEach { hit3250 ->
                    if (hit3250.hitRank3250 in 1..4) {
                        brush3250.color = RANK_COLORS_3250[hit3250.hitRank3250 - 1]
                        dot3250(canvas3250, hit3250.x3250, hit3250.y3250, brush3250, 1.8f)
                    }
                }
                dot3250(
                    canvas3250, input3250.pupilX3250, input3250.pupilY3250,
                    paint3250(Color.WHITE, 1.6f), 5f
                )
            }

            render3250("XY", "MULTIHIT XY " + eye3250 +
                "   HIPOTESIS X / CONTACTOS TOP-BOTTOM") { canvas3250 ->
                val candidate3250 = paint3250(Color.argb(110, 255, 164, 92), 1f)
                val row3250 = paint3250(Color.argb(85, 255, 164, 92), 1f)
                result3250.wallHypotheses3250.forEach { hyp3250 ->
                    vertical3250(canvas3250, hyp3250.leftXPx3250, candidate3250)
                    vertical3250(canvas3250, hyp3250.rightXPx3250, candidate3250)
                    if (hyp3250.commonYPx3250.isFinite()) canvas3250.drawLine(
                        hyp3250.leftXPx3250, hyp3250.commonYPx3250 + HEADER_3250,
                        hyp3250.rightXPx3250, hyp3250.commonYPx3250 + HEADER_3250,
                        row3250
                    )
                }
                if (result3250.available3250) {
                    val wall3250 = paint3250(WALL_3250, 2.7f)
                    vertical3250(canvas3250, result3250.leftX3250, wall3250)
                    vertical3250(canvas3250, result3250.rightX3250, wall3250)
                    canvas3250.drawLine(
                        result3250.leftX3250, result3250.wallYPx3250 + HEADER_3250,
                        result3250.rightX3250, result3250.wallYPx3250 + HEADER_3250,
                        paint3250(WALL_3250, 1.5f)
                    )
                    val verticalSegment3250 = paint3250(Color.argb(125, 72, 248, 144), 1.2f)
                    val hit3250 = paint3250(CONTACT_3250, filled3250 = true)
                    result3250.matchedColumns3250.forEach { sample3250 ->
                        canvas3250.drawLine(
                            sample3250.xPx3250, sample3250.topYPx3250 + HEADER_3250,
                            sample3250.xPx3250, sample3250.bottomYPx3250 + HEADER_3250,
                            verticalSegment3250
                        )
                        dot3250(canvas3250, sample3250.xPx3250, sample3250.topYPx3250, hit3250)
                        dot3250(canvas3250, sample3250.xPx3250, sample3250.bottomYPx3250, hit3250)
                    }
                }
            }

            render3250("WINNER",
                if (result3250.available3250)
                    "MULTIHIT WINNER " + eye3250 + "   FIL AMARILLO / EVIDENCIA VERDE"
                else "MULTIHIT WINNER " + eye3250 + "   SIN CONSENSO"
            ) { canvas3250 ->
                if (result3250.available3250 &&
                    result3250.scalePxPerMm3250.isFinite() &&
                    result3250.yOffsetPx3250.isFinite() &&
                    input3250.filPtsMm3250.size >= 3
                ) {
                    val scale3250 = result3250.scalePxPerMm3250
                    val minFilX3250 = input3250.filPtsMm3250.minOf { it.x }
                    val filPath3250 = Path()
                    input3250.filPtsMm3250.forEachIndexed { index3250, pt3250 ->
                        val x3250 = result3250.leftX3250 + (pt3250.x - minFilX3250) * scale3250
                        val y3250 = result3250.yOffsetPx3250 - pt3250.y * scale3250 + HEADER_3250
                        if (index3250 == 0) filPath3250.moveTo(x3250, y3250)
                        else filPath3250.lineTo(x3250, y3250)
                    }
                    filPath3250.close()
                    canvas3250.drawPath(filPath3250, paint3250(FIL_3250, 2.6f))
                    vertical3250(canvas3250, result3250.leftX3250, paint3250(WALL_3250, 2f))
                    vertical3250(canvas3250, result3250.rightX3250, paint3250(WALL_3250, 2f))
                    val point3250 = paint3250(CONTACT_3250, filled3250 = true)
                    val line3250 = paint3250(CONTACT_3250, 1.4f)
                    var previous3250: RadialMultiGeometryAudit3250.MatchedColumn3250? = null
                    for (sample3250 in result3250.matchedColumns3250.sortedBy { it.xPx3250 }) {
                        val prev3250 = previous3250
                        if (prev3250 != null &&
                            sample3250.xPx3250 - prev3250.xPx3250 <= max(3f, 0.75f * scale3250)
                        ) {
                            canvas3250.drawLine(
                                prev3250.xPx3250, prev3250.topYPx3250 + HEADER_3250,
                                sample3250.xPx3250, sample3250.topYPx3250 + HEADER_3250,
                                line3250
                            )
                            canvas3250.drawLine(
                                prev3250.xPx3250, prev3250.bottomYPx3250 + HEADER_3250,
                                sample3250.xPx3250, sample3250.bottomYPx3250 + HEADER_3250,
                                line3250
                            )
                        }
                        dot3250(canvas3250, sample3250.xPx3250, sample3250.topYPx3250, point3250)
                        dot3250(canvas3250, sample3250.xPx3250, sample3250.bottomYPx3250, point3250)
                        previous3250 = sample3250
                    }
                }
            }
        } finally {
            photo3250.recycle()
        }
    }
}
