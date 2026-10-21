package com.dg.precaldnp.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

class OverlayGuide75View @JvmOverloads constructor(
    ctx: Context,
    attrs: AttributeSet? = null
) : View(ctx, attrs) {

    private var targetCxPx3250 = 0f
    private var targetCyPx3250 = 0f
    private var targetRPx3250 = 0f
    private var hasTarget3250 = false

    private var detectedCxPx3250 = 0f
    private var detectedCyPx3250 = 0f
    private var detectedRPx3250 = 0f
    private var hasDetected3250 = false

    private var ready3250 = false

    private var bufW3250 = 0
    private var bufH3250 = 0

    private val targetPaint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = 0xFFFFFFFF.toInt()
        }

    private val detectedPaint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7f
        }

    private val shadowPaint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0x88000000.toInt()
        }

    // Guia A4 real: el circulo esta en (105,91.805) mm; el frontal,
    // en x=15..195, y=190..270 mm. Geometria de PANTALLA, nunca del FIL.
    private val paperGuidePaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = 0xAAFFFFFF.toInt()
    }
    private val frameGuidePaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = 0xFF00BFA5.toInt()
    }
    private val captionGuidePaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textSize = 15f
        isFakeBoldText = true
        color = 0xFF00BFA5.toInt()
    }

    init {
        setWillNotDraw(false)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (hasTarget3250) {
            // Encadre completo de la hoja A4, mas zona inferior del armazon.
            // El centro del circulo NO debe estar en el centro de pantalla.
            // Estas lineas NO son mascaras ni ROI de recorte.
            val pxPerMmGuide3250 = targetRPx3250 / 50f
            val cx3250 = targetCxPx3250
            val cy3250 = targetCyPx3250
            val paperTop3250 = cy3250 - 91.805f * pxPerMmGuide3250
            val paperBottom3250 = cy3250 + (297f - 91.805f) * pxPerMmGuide3250
            val paperHalfWidth3250 = 105f * pxPerMmGuide3250
            canvas.drawRect(
                cx3250 - paperHalfWidth3250, paperTop3250,
                cx3250 + paperHalfWidth3250, paperBottom3250,
                paperGuidePaint3250
            )
            val frameTop3250 = cy3250 + (190f - 91.805f) * pxPerMmGuide3250
            val frameBottom3250 = cy3250 + (270f - 91.805f) * pxPerMmGuide3250
            canvas.drawRect(
                cx3250 - 90f * pxPerMmGuide3250, frameTop3250,
                cx3250 + 90f * pxPerMmGuide3250, frameBottom3250,
                frameGuidePaint3250
            )
            canvas.drawText(
                "ARO + PUENTE COMPLETOS",
                cx3250 - 88f * pxPerMmGuide3250,
                (frameBottom3250 + 18f).coerceAtMost(height - 8f),
                captionGuidePaint3250
            )
            canvas.drawCircle(
                targetCxPx3250,
                targetCyPx3250,
                targetRPx3250 + 2f,
                shadowPaint3250
            )

            canvas.drawCircle(
                targetCxPx3250,
                targetCyPx3250,
                targetRPx3250,
                targetPaint3250
            )
        }

        if (hasDetected3250) {
            detectedPaint3250.color =
                if (ready3250) {
                    0xFF00C853.toInt()
                } else {
                    0xFFFF1744.toInt()
                }

            canvas.drawCircle(
                detectedCxPx3250,
                detectedCyPx3250,
                detectedRPx3250 + 3f,
                shadowPaint3250
            )

            canvas.drawCircle(
                detectedCxPx3250,
                detectedCyPx3250,
                detectedRPx3250,
                detectedPaint3250
            )
        }
    }

    fun setBufferSize(
        bufferW: Int,
        bufferH: Int
    ) {
        bufW3250 = bufferW
        bufH3250 = bufferH
    }

    fun setTargetCircleFromBuffer3250(
        cxBuf3250: Float,
        cyBuf3250: Float,
        rBuf3250: Float
    ) {
        val mapped3250 =
            mapCircleFromBuffer3250(
                cxBuf3250,
                cyBuf3250,
                rBuf3250
            ) ?: return

        targetCxPx3250 = mapped3250.cx3250
        targetCyPx3250 = mapped3250.cy3250
        targetRPx3250 = mapped3250.r3250

        hasTarget3250 = true

        postInvalidateOnAnimation()
    }

    fun setDetectedCircleFromBuffer3250(
        cxBuf3250: Float,
        cyBuf3250: Float,
        rBuf3250: Float
    ): Boolean {

        val mapped3250 =
            mapCircleFromBuffer3250(
                cxBuf3250,
                cyBuf3250,
                rBuf3250
            )

        if (
            mapped3250 == null ||
            !hasTarget3250 ||
            targetRPx3250 <= 0f
        ) {
            hasDetected3250 = false
            ready3250 = false
            postInvalidateOnAnimation()
            return false
        }

        detectedCxPx3250 = mapped3250.cx3250
        detectedCyPx3250 = mapped3250.cy3250
        detectedRPx3250 = mapped3250.r3250

        hasDetected3250 = true

        val centerDistancePx3250 =
            hypot(
                (
                        detectedCxPx3250 -
                                targetCxPx3250
                        ).toDouble(),
                (
                        detectedCyPx3250 -
                                targetCyPx3250
                        ).toDouble()
            )

        val minViewSide3250 =
            min(
                width,
                height
            ).toDouble()

        val relativePosition3250 =
            centerDistancePx3250 /
                    minViewSide3250

        val relativeRadius3250 =
            abs(
                detectedRPx3250 -
                        targetRPx3250
            ) / targetRPx3250

        ready3250 =
            relativePosition3250 < 0.02 &&
                    relativeRadius3250 < 0.03

        postInvalidateOnAnimation()

        return ready3250
    }

    fun clearDetectedCircle3250() {
        hasDetected3250 = false
        ready3250 = false
        postInvalidateOnAnimation()
    }

    private fun mapCircleFromBuffer3250(
        cxBuf3250: Float,
        cyBuf3250: Float,
        rBuf3250: Float
    ): CircleView3250? {

        if (
            bufW3250 <= 0 ||
            bufH3250 <= 0 ||
            width <= 0 ||
            height <= 0 ||
            rBuf3250 <= 0f
        ) {
            return null
        }

        val usableW3250 =
            width -
                    paddingStart -
                    paddingEnd

        val usableH3250 =
            height -
                    paddingTop -
                    paddingBottom

        if (
            usableW3250 <= 0 ||
            usableH3250 <= 0
        ) {
            return null
        }

        val scale3250 =
            min(
                usableW3250.toFloat() / bufW3250.toFloat(),
                usableH3250.toFloat() / bufH3250.toFloat()
            )

        val drawnW3250 =
            bufW3250 *
                    scale3250

        val drawnH3250 =
            bufH3250 *
                    scale3250

        val offsetX3250 =
            paddingStart +
                    (
                            usableW3250 -
                                    drawnW3250
                            ) / 2f

        val offsetY3250 =
            paddingTop +
                    (
                            usableH3250 -
                                    drawnH3250
                            ) / 2f

        return CircleView3250(
            cx3250 =
                offsetX3250 +
                        cxBuf3250 *
                        scale3250,

            cy3250 =
                offsetY3250 +
                        cyBuf3250 *
                        scale3250,

            r3250 =
                rBuf3250 *
                        scale3250
        )
    }

    private data class CircleView3250(
        val cx3250: Float,
        val cy3250: Float,
        val r3250: Float
    )
}
