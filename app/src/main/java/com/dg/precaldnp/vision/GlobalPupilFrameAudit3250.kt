package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Auditoría geométrica del frame global definido por las dos pupilas.
 *
 * No detecta aro, no elige límites, no usa FIL, HBOX/VBOX, bridgeY,
 * binario ni findContours.
 *
 * Toma la evidencia H/V continua de LegacyRimRepro3250 y la expresa
 * en un sistema cuyo eje U es la línea real OD -> OI y cuyo eje V
 * es perpendicular y positivo aproximadamente hacia abajo en imagen.
 */
object GlobalPupilFrameAudit3250 {

    private const val TAG = "GlobalPupilFrameAudit3250"

    data class Frame3250(
        val centerGlobal3250: PointF,
        val axisUx3250: Float,
        val axisUy3250: Float,
        val axisVx3250: Float,
        val axisVy3250: Float,
        val pupilDistancePx3250: Float
    )

    private data class SectorStats3250(
        var sum3250: Double = 0.0,
        var count3250: Int = 0,
        var nonZero3250: Int = 0
    ) {
        fun add3250(value3250: Int) {
            sum3250 += value3250.toDouble()
            count3250++
            if (value3250 > 0) nonZero3250++
        }

        fun meanAll3250(): Double =
            if (count3250 > 0) sum3250 / count3250.toDouble() else 0.0

        fun meanNonZero3250(): Double =
            if (nonZero3250 > 0) sum3250 / nonZero3250.toDouble() else 0.0
    }

    fun runAuditFromBitmap3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        pupilOdGlobal3250: PointF,
        pupilOiGlobal3250: PointF,
        roiOdGlobal3250: Rect,
        roiOiGlobal3250: Rect,
        runTag3250: String? = null
    ) {
        val frame3250 =
            buildFrame3250(
                pupilOdGlobal3250 = pupilOdGlobal3250,
                pupilOiGlobal3250 = pupilOiGlobal3250
            ) ?: run {
                Log.w(TAG, "PUPIL_FRAME3250 unavailable reason=invalid_pupil_baseline")
                return
            }

        val angleDeg3250 =
            atan2(
                frame3250.axisUy3250.toDouble(),
                frame3250.axisUx3250.toDouble()
            ) * 180.0 / Math.PI

        Log.d(
            TAG,
            String.format(
                Locale.US,
                "PUPIL_FRAME3250 baselinePx=%.2f angleDeg=%.3f " +
                        "center=(%.2f,%.2f) U=(%.5f,%.5f) V=(%.5f,%.5f) " +
                        "source=REAL_PUPILS noBridgeY=true noFil=true",
                frame3250.pupilDistancePx3250,
                angleDeg3250,
                frame3250.centerGlobal3250.x,
                frame3250.centerGlobal3250.y,
                frame3250.axisUx3250,
                frame3250.axisUy3250,
                frame3250.axisVx3250,
                frame3250.axisVy3250
            )
        )

        auditEye3250(
            ctx3250 = ctx3250,
            stillBmp3250 = stillBmp3250,
            eye3250 = "OD",
            pupilGlobal3250 = pupilOdGlobal3250,
            otherPupilGlobal3250 = pupilOiGlobal3250,
            roiGlobal3250 = roiOdGlobal3250,
            frame3250 = frame3250,
            runTag3250 = runTag3250
        )

        auditEye3250(
            ctx3250 = ctx3250,
            stillBmp3250 = stillBmp3250,
            eye3250 = "OI",
            pupilGlobal3250 = pupilOiGlobal3250,
            otherPupilGlobal3250 = pupilOdGlobal3250,
            roiGlobal3250 = roiOiGlobal3250,
            frame3250 = frame3250,
            runTag3250 = runTag3250
        )
    }

    private fun buildFrame3250(
        pupilOdGlobal3250: PointF,
        pupilOiGlobal3250: PointF
    ): Frame3250? {
        val dx3250 = pupilOiGlobal3250.x - pupilOdGlobal3250.x
        val dy3250 = pupilOiGlobal3250.y - pupilOdGlobal3250.y
        val length3250 = hypot(dx3250, dy3250)

        if (!length3250.isFinite() || length3250 <= 1f) return null

        val ux3250 = dx3250 / length3250
        val uy3250 = dy3250 / length3250

        var vx3250 = -uy3250
        var vy3250 = ux3250

        if (vy3250 < 0f) {
            vx3250 = -vx3250
            vy3250 = -vy3250
        }

        return Frame3250(
            centerGlobal3250 = PointF(
                (pupilOdGlobal3250.x + pupilOiGlobal3250.x) * 0.5f,
                (pupilOdGlobal3250.y + pupilOiGlobal3250.y) * 0.5f
            ),
            axisUx3250 = ux3250,
            axisUy3250 = uy3250,
            axisVx3250 = vx3250,
            axisVy3250 = vy3250,
            pupilDistancePx3250 = length3250
        )
    }

    private fun auditEye3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        eye3250: String,
        pupilGlobal3250: PointF,
        otherPupilGlobal3250: PointF,
        roiGlobal3250: Rect,
        frame3250: Frame3250,
        runTag3250: String?
    ) {
        if (roiGlobal3250.width() <= 0 || roiGlobal3250.height() <= 0) return

        val roiBmp3250 =
            Bitmap.createBitmap(
                stillBmp3250,
                roiGlobal3250.left,
                roiGlobal3250.top,
                roiGlobal3250.width(),
                roiGlobal3250.height()
            )

        val rgba3250 = Mat()
        val gray3250 = Mat()

        try {
            Utils.bitmapToMat(roiBmp3250, rgba3250)

            when (rgba3250.channels()) {
                4 -> Imgproc.cvtColor(rgba3250, gray3250, Imgproc.COLOR_RGBA2GRAY)
                3 -> Imgproc.cvtColor(rgba3250, gray3250, Imgproc.COLOR_RGB2GRAY)
                1 -> rgba3250.copyTo(gray3250)
                else -> error(
                    "GLOBAL_PUPIL_FRAME3250 channels inesperados=" +
                            rgba3250.channels()
                )
            }

            val evidence3250 =
                LegacyRimRepro3250.buildEvidence3250(
                    grayU83250 = readU83250(gray3250),
                    w3250 = roiGlobal3250.width(),
                    h3250 = roiGlobal3250.height()
                )

            val pupilLocal3250 =
                PointF(
                    pupilGlobal3250.x - roiGlobal3250.left.toFloat(),
                    pupilGlobal3250.y - roiGlobal3250.top.toFloat()
                )

            val towardOtherU3250 =
                (
                        (otherPupilGlobal3250.x - pupilGlobal3250.x) *
                                frame3250.axisUx3250 +
                                (otherPupilGlobal3250.y - pupilGlobal3250.y) *
                                frame3250.axisUy3250
                        ).let { if (it >= 0f) 1f else -1f }

            val topH3250 = SectorStats3250()
            val bottomH3250 = SectorStats3250()
            val nasalV3250 = SectorStats3250()
            val temporalV3250 = SectorStats3250()

            val w3250 = roiGlobal3250.width()
            val h3250 = roiGlobal3250.height()

            for (y3250 in 0 until h3250) {
                val gy3250 = roiGlobal3250.top.toFloat() + y3250.toFloat()

                for (x3250 in 0 until w3250) {
                    val gx3250 = roiGlobal3250.left.toFloat() + x3250.toFloat()
                    val dx3250 = gx3250 - pupilGlobal3250.x
                    val dy3250 = gy3250 - pupilGlobal3250.y

                    val u3250 =
                        dx3250 * frame3250.axisUx3250 +
                                dy3250 * frame3250.axisUy3250

                    val v3250 =
                        dx3250 * frame3250.axisVx3250 +
                                dy3250 * frame3250.axisVy3250

                    val i3250 = y3250 * w3250 + x3250

                    val hValue3250 =
                        evidence3250.hEvidenceU83250[i3250].toInt() and 0xFF

                    val vValue3250 =
                        evidence3250.vEvidenceU83250[i3250].toInt() and 0xFF

                    if (v3250 < 0f) {
                        topH3250.add3250(hValue3250)
                    } else {
                        bottomH3250.add3250(hValue3250)
                    }

                    if (u3250 * towardOtherU3250 >= 0f) {
                        nasalV3250.add3250(vValue3250)
                    } else {
                        temporalV3250.add3250(vValue3250)
                    }
                }
            }

            Log.d(
                TAG,
                String.format(
                    Locale.US,
                    "PUPIL_FRAME_EVIDENCE3250[%s] " +
                            "HtopMean=%.4f HtopNz=%d HbottomMean=%.4f HbottomNz=%d " +
                            "VnasalMean=%.4f VnasalNz=%d VtemporalMean=%.4f VtemporalNz=%d " +
                            "HtopNzMean=%.2f HbottomNzMean=%.2f " +
                            "VnasalNzMean=%.2f VtemporalNzMean=%.2f " +
                            "noThreshold=true noContours=true noFil=true",
                    eye3250,
                    topH3250.meanAll3250(),
                    topH3250.nonZero3250,
                    bottomH3250.meanAll3250(),
                    bottomH3250.nonZero3250,
                    nasalV3250.meanAll3250(),
                    nasalV3250.nonZero3250,
                    temporalV3250.meanAll3250(),
                    temporalV3250.nonZero3250,
                    topH3250.meanNonZero3250(),
                    bottomH3250.meanNonZero3250(),
                    nasalV3250.meanNonZero3250(),
                    temporalV3250.meanNonZero3250()
                )
            )

            val auditBmp3250 =
                renderAudit3250(
                    evidence3250 = evidence3250,
                    w3250 = w3250,
                    h3250 = h3250,
                    pupilLocal3250 = pupilLocal3250,
                    towardOtherU3250 = towardOtherU3250,
                    frame3250 = frame3250
                )

            try {
                EdgeMapPolylineDebugRenderer3250
                    .saveBitmapToGallery3250(
                        context = ctx3250,
                        bitmap = auditBmp3250,
                        name =
                            "GLOBAL_PUPIL_FRAME_" +
                                    eye3250 +
                                    (
                                            runTag3250
                                                ?.takeIf {
                                                    it.isNotBlank()
                                                }
                                                ?.let {
                                                    "_" + it
                                                }
                                                ?: ""
                                            ) +
                                    "_3250.png"
                    )
            } finally {
                auditBmp3250.recycle()
            }
        } finally {
            gray3250.release()
            rgba3250.release()
            roiBmp3250.recycle()
        }
    }

    private fun renderAudit3250(
        evidence3250: LegacyRimRepro3250.Evidence3250,
        w3250: Int,
        h3250: Int,
        pupilLocal3250: PointF,
        towardOtherU3250: Float,
        frame3250: Frame3250
    ): Bitmap {
        val pixels3250 = IntArray(w3250 * h3250)

        for (i3250 in pixels3250.indices) {
            val hValue3250 =
                evidence3250.hEvidenceU83250[i3250].toInt() and 0xFF

            val vValue3250 =
                evidence3250.vEvidenceU83250[i3250].toInt() and 0xFF

            // H rojo, V cyan. La amplitud no se modifica.
            pixels3250[i3250] =
                Color.rgb(
                    hValue3250,
                    vValue3250,
                    vValue3250
                )
        }

        val out3250 =
            Bitmap.createBitmap(
                w3250,
                h3250,
                Bitmap.Config.ARGB_8888
            )

        out3250.setPixels(
            pixels3250,
            0,
            w3250,
            0,
            0,
            w3250,
            h3250
        )

        val canvas3250 = Canvas(out3250)

        val axisPaint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(150, 255, 255, 255)
                strokeWidth = 1.5f
                style = Paint.Style.STROKE
            }

        val pupilPaint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                strokeWidth = 2.5f
                style = Paint.Style.STROKE
            }

        val textPaint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                style = Paint.Style.FILL
            }

        val span3250 =
            hypot(
                w3250.toFloat(),
                h3250.toFloat()
            )

        canvas3250.drawLine(
            pupilLocal3250.x - frame3250.axisUx3250 * span3250,
            pupilLocal3250.y - frame3250.axisUy3250 * span3250,
            pupilLocal3250.x + frame3250.axisUx3250 * span3250,
            pupilLocal3250.y + frame3250.axisUy3250 * span3250,
            axisPaint3250
        )

        canvas3250.drawLine(
            pupilLocal3250.x - frame3250.axisVx3250 * span3250,
            pupilLocal3250.y - frame3250.axisVy3250 * span3250,
            pupilLocal3250.x + frame3250.axisVx3250 * span3250,
            pupilLocal3250.y + frame3250.axisVy3250 * span3250,
            axisPaint3250
        )

        canvas3250.drawCircle(
            pupilLocal3250.x,
            pupilLocal3250.y,
            7f,
            pupilPaint3250
        )

        val labelDist3250 = 34f

        fun drawLabel3250(
            label3250: String,
            directionX3250: Float,
            directionY3250: Float
        ) {
            canvas3250.drawText(
                label3250,
                pupilLocal3250.x + directionX3250 * labelDist3250 + 4f,
                pupilLocal3250.y + directionY3250 * labelDist3250 - 4f,
                textPaint3250
            )
        }

        drawLabel3250(
            "N",
            frame3250.axisUx3250 * towardOtherU3250,
            frame3250.axisUy3250 * towardOtherU3250
        )

        drawLabel3250(
            "T",
            -frame3250.axisUx3250 * towardOtherU3250,
            -frame3250.axisUy3250 * towardOtherU3250
        )

        drawLabel3250(
            "SUP",
            -frame3250.axisVx3250,
            -frame3250.axisVy3250
        )

        drawLabel3250(
            "INF",
            frame3250.axisVx3250,
            frame3250.axisVy3250
        )

        return out3250
    }

    private fun readU83250(
        mat3250: Mat
    ): ByteArray {
        val out3250 =
            ByteArray(
                mat3250.rows() * mat3250.cols()
            )

        mat3250.get(
            0,
            0,
            out3250
        )

        return out3250
    }
}
