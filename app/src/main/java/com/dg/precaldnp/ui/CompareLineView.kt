package com.dg.precaldnp.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.dg.precaldnp.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class CapturedLensSide3250 {
    OD,
    OI
}

class CompareLineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var odShape3250: List<PointF> = emptyList()

    private var oiShape3250: List<PointF> = emptyList()

    private var capturedSide3250: CapturedLensSide3250 =
        CapturedLensSide3250.OD

    private var rotationDeg3250: Float =
        0f

    private var showCapturedAxis3250: Boolean =
        true

    private val paintLens3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.trace_detected)
            style = Paint.Style.STROKE
            strokeWidth = 2.4f * resources.displayMetrics.density
        }

    private val paintCapturedAxis3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.trace_axis)
            style = Paint.Style.STROKE
            strokeWidth = 2.0f * resources.displayMetrics.density
        }

    /**
     * API vieja: la dejamos para no romper llamadas anteriores.
     * Usa una sola forma y la carga en ambos lados.
     */
    fun setTraces(
        leftPx: List<PointF>,
        rightPx: List<PointF>
    ) {
        val source3250 =
            if (rightPx.size >= 2) {
                rightPx
            } else {
                leftPx
            }

        odShape3250 =
            source3250

        oiShape3250 =
            source3250

        capturedSide3250 =
            CapturedLensSide3250.OD

        invalidate()
    }

    /**
     * API principal actual.
     * Recibe OD y OI ya construidos.
     */
    fun setLensTraces3250(
        odPtsMm3250: List<PointF>,
        oiPtsMm3250: List<PointF>,
        capturedSide3250: CapturedLensSide3250
    ) {
        odShape3250 =
            odPtsMm3250

        oiShape3250 =
            oiPtsMm3250

        this.capturedSide3250 = capturedSide3250

        invalidate()
    }

    /**
     * API vieja de compatibilidad.
     * Si recibe una sola lente, la muestra en ambos lados.
     */
    fun setCapturedTrace3250(
        capturedPtsMm3250: List<PointF>,
        capturedSide3250: CapturedLensSide3250
    ) {
        odShape3250 =
            capturedPtsMm3250

        oiShape3250 =
            capturedPtsMm3250

        this.capturedSide3250 =
            capturedSide3250

        invalidate()
    }
    fun setRotationDegrees(
        degrees: Float
    ) {
        rotationDeg3250 =
            degrees

        invalidate()
    }

    fun setRightReferenceLineMm(
        lineMm: Pair<PointF, PointF>?
    ) {
        showCapturedAxis3250 =
            lineMm != null

        invalidate()
    }

    @SuppressLint("DrawAllocation")
    override fun onDraw(
        canvas: Canvas
    ) {
        super.onDraw(canvas)

        if (
            odShape3250.size < 2 ||
            oiShape3250.size < 2
        ) return

        val viewW3250 =
            width.toFloat()

        val viewH3250 =
            height.toFloat()

        if (viewW3250 <= 0f || viewH3250 <= 0f) return

        val halfW3250 =
            viewW3250 / 2f

        val margin3250 =
            16f * resources.displayMetrics.density

        val allPts3250 =
            odShape3250 + oiShape3250

        val bounds3250 =
            boundsOf3250(allPts3250)

        val shapeW3250 =
            bounds3250.maxX - bounds3250.minX

        val shapeH3250 =
            bounds3250.maxY - bounds3250.minY

        if (shapeW3250 <= 0f || shapeH3250 <= 0f) return

        // Keep visible FIL contours below the floating captured-lens selector.
        // Display coordinates only: do not change measured or exported FIL.
        val usableTop3250 = paddingTop.toFloat().coerceIn(0f, viewH3250 * 0.5f)
        val usableH3250 = viewH3250 - usableTop3250 - paddingBottom
        if (usableH3250 <= 2f * margin3250) return

        val scale3250 =
            0.9f * min(
                (halfW3250 - 2f * margin3250) / shapeW3250,
                (usableH3250 - 2f * margin3250) / shapeH3250
            )

        val odScreenCenterX3250 =
            halfW3250 / 2f

        val oiScreenCenterX3250 =
            halfW3250 + halfW3250 / 2f

        val screenCenterY3250 =
            usableTop3250 + usableH3250 / 2f

        drawLens3250(
            canvas3250 = canvas,
            shape3250 = odShape3250,
            side3250 = CapturedLensSide3250.OD,
            screenCenterX3250 = odScreenCenterX3250,
            screenCenterY3250 = screenCenterY3250,
            scale3250 = scale3250,
            bounds3250 = bounds3250
        )

        drawLens3250(
            canvas3250 = canvas,
            shape3250 = oiShape3250,
            side3250 = CapturedLensSide3250.OI,
            screenCenterX3250 = oiScreenCenterX3250,
            screenCenterY3250 = screenCenterY3250,
            scale3250 = scale3250,
            bounds3250 = bounds3250
        )
    }


    private fun drawLens3250(
        canvas3250: Canvas,
        shape3250: List<PointF>,
        side3250: CapturedLensSide3250,
        screenCenterX3250: Float,
        screenCenterY3250: Float,
        scale3250: Float,
        bounds3250: Bounds3250
    ) {
        val centerX3250 =
            (bounds3250.minX + bounds3250.maxX) / 2f

        val centerY3250 =
            (bounds3250.minY + bounds3250.maxY) / 2f

        val sideIsCaptured3250 =
            side3250 == capturedSide3250

        val sideRotationDeg3250 =
            when (side3250) {
                CapturedLensSide3250.OD -> rotationDeg3250
                CapturedLensSide3250.OI -> -rotationDeg3250
            }

        val radians3250 =
            Math.toRadians(
                sideRotationDeg3250.toDouble()
            ).toFloat()

        val cosA3250 =
            cos(radians3250)

        val sinA3250 =
            sin(radians3250)

        fun mapMmToScreen3250(
            p3250: PointF
        ): PointF {
            val dx3250 =
                p3250.x - centerX3250

            val dy3250 =
                p3250.y - centerY3250

            val rx3250 =
                dx3250 * cosA3250 - dy3250 * sinA3250

            val ry3250 =
                dx3250 * sinA3250 + dy3250 * cosA3250

            return PointF(
                screenCenterX3250 + rx3250 * scale3250,
                screenCenterY3250 - ry3250 * scale3250
            )
        }

        val path3250 =
            Path()

        var first3250 =
            true

        for (p3250 in shape3250) {
            val sp3250 =
                mapMmToScreen3250(p3250)

            if (first3250) {
                path3250.moveTo(
                    sp3250.x,
                    sp3250.y
                )
                first3250 = false
            } else {
                path3250.lineTo(
                    sp3250.x,
                    sp3250.y
                )
            }
        }

        shape3250.firstOrNull()?.let { firstPoint3250 ->
            val sp3250 =
                mapMmToScreen3250(firstPoint3250)

            path3250.lineTo(
                sp3250.x,
                sp3250.y
            )
        }

        canvas3250.drawPath(
            path3250,
            paintLens3250
        )

        if (
            showCapturedAxis3250 &&
            sideIsCaptured3250
        ) {
            val overhangMm3250 =
                2.0f

            val a3250 =
                mapMmToScreen3250(
                    PointF(
                        bounds3250.minX - overhangMm3250,
                        centerY3250
                    )
                )

            val b3250 =
                mapMmToScreen3250(
                    PointF(
                        bounds3250.maxX + overhangMm3250,
                        centerY3250
                    )
                )

            canvas3250.drawLine(
                a3250.x,
                a3250.y,
                b3250.x,
                b3250.y,
                paintCapturedAxis3250
            )
        }
    }

    private data class Bounds3250(
        val minX: Float,
        val maxX: Float,
        val minY: Float,
        val maxY: Float
    )

    private fun boundsOf3250(
        pts3250: List<PointF>
    ): Bounds3250 {
        var minX3250 =
            Float.POSITIVE_INFINITY

        var maxX3250 =
            Float.NEGATIVE_INFINITY

        var minY3250 =
            Float.POSITIVE_INFINITY

        var maxY3250 =
            Float.NEGATIVE_INFINITY

        for (p3250 in pts3250) {
            if (p3250.x < minX3250) minX3250 = p3250.x
            if (p3250.x > maxX3250) maxX3250 = p3250.x
            if (p3250.y < minY3250) minY3250 = p3250.y
            if (p3250.y > maxY3250) maxY3250 = p3250.y
        }

        return Bounds3250(
            minX = minX3250,
            maxX = maxX3250,
            minY = minY3250,
            maxY = maxY3250
        )
    }
}
