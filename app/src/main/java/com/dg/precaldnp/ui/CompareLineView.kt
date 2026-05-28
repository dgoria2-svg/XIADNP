package com.dg.precaldnp.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class CompareLineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var leftShape: List<PointF> = emptyList()
    private var rightShape: List<PointF> = emptyList()
    private var showFixedAxis: Boolean = false
    private var rotationDeg: Float = 0f

    private val paintLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.RED
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
    }

    private val paintRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLUE
        style = Paint.Style.STROKE
        strokeWidth = 2f * resources.displayMetrics.density
    }

    private val paintAxis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GREEN
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
    }

    fun setTraces(leftPx: List<PointF>, rightPx: List<PointF>) {
        leftShape = leftPx
        rightShape = rightPx
        invalidate()
    }

    fun setRotationDegrees(degrees: Float) {
        rotationDeg = degrees
        invalidate()
    }

    fun setRightReferenceLineMm(lineMm: Pair<PointF, PointF>?) {
        showFixedAxis = lineMm != null
        invalidate()
    }

    @SuppressLint("DrawAllocation")
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (leftShape.size < 2 || rightShape.size < 2) return

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val halfW = w / 2f
        val margin = 16f * resources.displayMetrics.density

        val lBounds = boundsOf(leftShape)
        val rBounds = boundsOf(rightShape)

        val lW = lBounds.maxX - lBounds.minX
        val lH = lBounds.maxY - lBounds.minY
        val rW = rBounds.maxX - rBounds.minX
        val rH = rBounds.maxY - rBounds.minY

        if (lW <= 0f || lH <= 0f || rW <= 0f || rH <= 0f) return

        val leftScale = 0.9f * min((halfW - 2 * margin) / lW, (h - 2 * margin) / lH)
        val rightScale = 0.9f * min((halfW - 2 * margin) / rW, (h - 2 * margin) / rH)

        val leftCenterX = halfW / 2f
        val rightCenterX = halfW + halfW / 2f
        val centerY = h / 2f

        val lCx = (lBounds.minX + lBounds.maxX) / 2f
        val lCy = (lBounds.minY + lBounds.maxY) / 2f
        val rCx = (rBounds.minX + rBounds.maxX) / 2f
        val rCy = (rBounds.minY + rBounds.maxY) / 2f

        val pathLeft = Path()
        var first = true
        for (p in leftShape) {
            val sx = leftCenterX + (p.x - lCx) * leftScale
            val sy = centerY - (p.y - lCy) * leftScale
            if (first) {
                pathLeft.moveTo(sx, sy)
                first = false
            } else {
                pathLeft.lineTo(sx, sy)
            }
        }
        leftShape.firstOrNull()?.let { p0 ->
            pathLeft.lineTo(
                leftCenterX + (p0.x - lCx) * leftScale,
                centerY - (p0.y - lCy) * leftScale
            )
        }
        canvas.drawPath(pathLeft, paintLeft)

        val rad = Math.toRadians(rotationDeg.toDouble()).toFloat()
        val cosA = cos(rad)
        val sinA = sin(rad)

        fun mapRightMmToScreen3250(p: PointF): PointF {
            val dx = p.x - rCx
            val dy = p.y - rCy
            val rx = dx * cosA - dy * sinA
            val ry = dx * sinA + dy * cosA
            return PointF(rightCenterX + rx * rightScale, centerY - ry * rightScale)
        }

        val pathRight = Path()
        var rightScreenMinX = Float.POSITIVE_INFINITY
        var rightScreenMaxX = Float.NEGATIVE_INFINITY
        first = true
        for (p in rightShape) {
            val sp = mapRightMmToScreen3250(p)
            if (sp.x < rightScreenMinX) rightScreenMinX = sp.x
            if (sp.x > rightScreenMaxX) rightScreenMaxX = sp.x
            if (first) {
                pathRight.moveTo(sp.x, sp.y)
                first = false
            } else {
                pathRight.lineTo(sp.x, sp.y)
            }
        }
        rightShape.firstOrNull()?.let { p0 ->
            val sp = mapRightMmToScreen3250(p0)
            pathRight.lineTo(sp.x, sp.y)
        }

        canvas.drawPath(pathRight, paintRight)

        if (showFixedAxis && rightScreenMinX.isFinite() && rightScreenMaxX.isFinite()) {
            val overhangPx = 8f * resources.displayMetrics.density
            canvas.drawLine(
                rightScreenMinX - overhangPx,
                centerY,
                rightScreenMaxX + overhangPx,
                centerY,
                paintAxis
            )
        }
    }

    private data class Bounds(
        val minX: Float,
        val maxX: Float,
        val minY: Float,
        val maxY: Float
    )

    private fun boundsOf(pts: List<PointF>): Bounds {
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in pts) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
        }
        return Bounds(minX, maxX, minY, maxY)
    }
}
