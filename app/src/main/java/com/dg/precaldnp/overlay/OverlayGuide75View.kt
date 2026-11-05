package com.dg.precaldnp.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.dg.precaldnp.R
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

class OverlayGuide75View @JvmOverloads constructor(
    ctx: Context,
    attrs: AttributeSet? = null
) : View(ctx, attrs) {

    companion object {
        /** Cu├ínto puede alejarse el centro detectado del objetivo, sobre el lado menor de la vista. */
        private const val CENTER_TOLERANCE3250 = 0.06

        /** Cu├ínto puede diferir el radio detectado del objetivo, en proporci├│n. Es la distancia a la hoja. */
        // Nominal 400 mm visual guide. Acceptance remains broader than the visual reference:
        // photos. This is a preview tolerance only; JPEG calibration is independent.
        private const val RADIUS_TOLERANCE3250 = 0.35

        // Preview rectangle: live four-marker homography is authoritative
        // for drawing. If unavailable, a dashed 1:1 provisional A4 appears
        // using the unmodified circle geometry. Never silently use 1.40.
    }

    private var targetCxPx3250 = 0f
    private var targetCyPx3250 = 0f
    private var targetRPx3250 = 0f
    private var hasTarget3250 = false

    // LIVE marker projection is visual only; never used by setDetected...,
    // readiness, countdown, photo rectification or metric calibration.
    private var markerPaperView3250:FloatArray?=null
    private var markerFrameView3250:FloatArray?=null

    private var detectedCxPx3250 = 0f
    private var detectedCyPx3250 = 0f
    private var detectedRPx3250 = 0f
    private var hasDetected3250 = false

    private var ready3250 = false

    private var bufW3250 = 0
    private var bufH3250 = 0

    private val density3250 = resources.displayMetrics.density
    private fun dp3250(v3250: Float) = v3250 * density3250

    private val brand3250 = ContextCompat.getColor(context, R.color.md_secondary)
    private val white3250 = 0xFFFFFFFF.toInt()

    /** Borde oscuro debajo de cada trazo: la gu├¡a tiene que verse sobre la hoja blanca y sobre cualquier fondo. */
    private val haloPaint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = 0x59000000
        }

    private val targetPaint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp3250(2.5f)
        }

    private val targetDash3250 = DashPathEffect(floatArrayOf(dp3250(9f), dp3250(7f)), 0f)

    private val detectedPaint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }

    private val trackPaint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp3250(5f)
            color = 0x66FFFFFF
        }

    private val arcPaint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp3250(5f)
            strokeCap = Paint.Cap.ROUND
            color = brand3250
        }

    // Contorno fisico de nuestra plantilla A4, NO cambia la decision ni la medicion.
    private val paperGuidePaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp3250(1.5f)
        color = 0xAAFFFFFF.toInt()
    }
    private val frameGuidePaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp3250(3f)
        color = 0xFF00BFA5.toInt()
    }
    private val captionGuidePaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        textSize = dp3250(13f)
        isFakeBoldText = true
        color = 0xFF00BFA5.toInt()
    }
    private val arcRect3250 = RectF()

    /** 0 = buscando, 1 = alineado. Se anima para que el cambio no sea un salto de color. */
    private var alignProgress3250 = 0f
    private var alignAnimator3250: ValueAnimator? = null

    /** Cuenta del autodisparo: se dibuja como un arco que se llena alrededor del objetivo. */
    private var countdownStartMs3250 = 0L
    private var countdownDurationMs3250 = 0L

    /** Mientras saca las tomas: anillo completo y quieto. */
    private var shooting3250 = false

    init {
        setWillNotDraw(false)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t3250 = if (shooting3250) 1f else alignProgress3250

        if (hasTarget3250) {
            // ONLY rectangular guide geometry may change. The reference
            // circle is rendered below with its ORIGINAL targetRPx3250.
            val observedPaper3250=markerPaperView3250
            val observedFrame3250=markerFrameView3250
            fun outline3250(pts3250:FloatArray,paint3250:Paint) {
                val path3250=Path().apply {
                    moveTo(pts3250[0],pts3250[1])
                    lineTo(pts3250[2],pts3250[3])
                    lineTo(pts3250[4],pts3250[5])
                    lineTo(pts3250[6],pts3250[7])
                    close()
                }
                canvas.drawPath(path3250,paint3250)
            }
            if(observedPaper3250!=null && observedFrame3250!=null) {
                // Two genuinely observed rectangles: marker-centre 150 mm
                // homography, including small tilt/perspective in PreviewView.
                paperGuidePaint3250.pathEffect=null
                frameGuidePaint3250.pathEffect=null
                outline3250(observedPaper3250,paperGuidePaint3250)
                outline3250(observedFrame3250,frameGuidePaint3250)
                val left3250=min(observedFrame3250[0],observedFrame3250[6])
                val bottom3250=maxOf(observedFrame3250[5],observedFrame3250[7])
                canvas.drawText("ARO + PUENTE COMPLETOS",
                    left3250+dp3250(4f),
                    (bottom3250+dp3250(18f)).coerceAtMost(height-dp3250(8f)),
                    captionGuidePaint3250)
            } else {
                // EXPLICIT provisional rectangle based on 100mm circle (no
                // multiplier). Dashed lines distinguish it from marker-locked
                // projection. This never changes autodisparo.
                // When available, the OBSERVED 100 mm circle supplies
                // the provisional A4 size (never the old fixed nominal or
                // 1.40 fudge). This changes rectangles ONLY, not circles,
                // readiness, autoshot or physical calibration.
                val mm3250=(if(hasDetected3250)detectedRPx3250 else targetRPx3250)/50f
                val cx3250=if(hasDetected3250)detectedCxPx3250 else targetCxPx3250
                val cy3250=if(hasDetected3250)detectedCyPx3250 else targetCyPx3250
                paperGuidePaint3250.pathEffect=targetDash3250
                frameGuidePaint3250.pathEffect=targetDash3250
                canvas.drawRect(
                    cx3250-105f*mm3250,cy3250-91.805f*mm3250,
                    cx3250+105f*mm3250,cy3250+(297f-91.805f)*mm3250,
                    paperGuidePaint3250)
                val frameTop3250=cy3250+(190f-91.805f)*mm3250
                val frameBottom3250=cy3250+(270f-91.805f)*mm3250
                canvas.drawRect(cx3250-90f*mm3250,frameTop3250,
                    cx3250+90f*mm3250,frameBottom3250,frameGuidePaint3250)
                canvas.drawText("ARO + PUENTE (A4 provisional)",
                    cx3250-88f*mm3250,
                    (frameBottom3250+dp3250(18f)).coerceAtMost(height-dp3250(8f)),
                    captionGuidePaint3250)
            }
            // Anillo punteado/solido y halo propios de jugoprex.
            // Buscando: anillo blanco punteado ("and├í ac├í"). Alineado: se vuelve s├│lido y del color de la marca.
            targetPaint3250.color = ColorUtils.blendARGB(white3250, brand3250, t3250)
            targetPaint3250.pathEffect = if (t3250 < 0.5f) targetDash3250 else null
            haloPaint3250.strokeWidth = targetPaint3250.strokeWidth + dp3250(2f)
            haloPaint3250.pathEffect = targetPaint3250.pathEffect
            canvas.drawCircle(targetCxPx3250, targetCyPx3250, targetRPx3250, haloPaint3250)
            canvas.drawCircle(targetCxPx3250, targetCyPx3250, targetRPx3250, targetPaint3250)
        }

        if (hasDetected3250 && !shooting3250) {
            detectedPaint3250.color = ColorUtils.blendARGB(white3250, brand3250, t3250)
            detectedPaint3250.strokeWidth = dp3250(3f + t3250)
            haloPaint3250.strokeWidth = detectedPaint3250.strokeWidth + dp3250(2f)
            haloPaint3250.pathEffect = null
            canvas.drawCircle(detectedCxPx3250, detectedCyPx3250, detectedRPx3250, haloPaint3250)
            canvas.drawCircle(detectedCxPx3250, detectedCyPx3250, detectedRPx3250, detectedPaint3250)
        }

        if (hasTarget3250 && (shooting3250 || countdownDurationMs3250 > 0L)) {
            val sweep3250 = if (shooting3250) {
                1f
            } else {
                ((SystemClock.uptimeMillis() - countdownStartMs3250).toFloat() /
                    countdownDurationMs3250).coerceIn(0f, 1f)
            }
            val r3250 = targetRPx3250 + dp3250(12f)
            arcRect3250.set(
                targetCxPx3250 - r3250, targetCyPx3250 - r3250,
                targetCxPx3250 + r3250, targetCyPx3250 + r3250
            )
            canvas.drawOval(arcRect3250, trackPaint3250)
            canvas.drawArc(arcRect3250, -90f, 360f * sweep3250, false, arcPaint3250)
            if (!shooting3250 && sweep3250 < 1f) postInvalidateOnAnimation()
        }
    }

    /** Arranca el arco del autodisparo; se cancela con [cancelCountdown3250]. */
    fun startCountdown3250(durationMs3250: Long) {
        countdownStartMs3250 = SystemClock.uptimeMillis()
        countdownDurationMs3250 = durationMs3250
        postInvalidateOnAnimation()
    }

    fun cancelCountdown3250() {
        countdownDurationMs3250 = 0L
        postInvalidateOnAnimation()
    }

    fun setShooting3250(shooting3250: Boolean) {
        this.shooting3250 = shooting3250
        if (!shooting3250) countdownDurationMs3250 = 0L
        postInvalidateOnAnimation()
    }

    private var alignTarget3250 = 0f

    /** Se llama en cada frame del an├ílisis: s├│lo arranca una animaci├│n cuando cambia el destino. */
    private fun animateAlign3250(ready3250: Boolean) {
        val target3250 = if (ready3250) 1f else 0f
        if (target3250 != alignTarget3250) {
            alignTarget3250 = target3250
            alignAnimator3250?.cancel()
            alignAnimator3250 = ValueAnimator.ofFloat(alignProgress3250, target3250).apply {
                duration = 220L
                addUpdateListener {
                    alignProgress3250 = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }
    }

    fun setBufferSize(
        bufferW: Int,
        bufferH: Int
    ) {
        bufW3250 = bufferW
        bufH3250 = bufferH
    }

    /**
     * Coordenadas reales de PreviewView: no aplicar una segunda regla FIT_CENTER.
     * Las transforma CameraX desde el sensor antes de invocar esta funcion.
     */
    fun clearTargetCircle3250() {
        markerPaperView3250=null
        markerFrameView3250=null
        hasTarget3250 = false
        hasDetected3250 = false
        ready3250 = false
        animateAlign3250(false)
        postInvalidateOnAnimation()
    }

    /**
     * Optional projected A4 + lens frame from FOUR real live marker centers.
     * Calling with null explicitly reverts to dashed provisional rectangles.
     * Main thread only; values are in PreviewView pixel coordinates.
     */
    fun setMarkerProjectedGuideInView3250(
        paper3250:FloatArray?,frame3250:FloatArray?
    ) {
        val valid3250=paper3250?.size==8&&frame3250?.size==8&&
            paper3250?.all{it.isFinite()}==true&&frame3250?.all{it.isFinite()}==true
        markerPaperView3250=if(valid3250)paper3250?.copyOf()else null
        markerFrameView3250=if(valid3250)frame3250?.copyOf()else null
        postInvalidateOnAnimation()
    }

    fun setTargetCircleInView3250(cx3250: Float, cy3250: Float, radius3250: Float) {
        if (!cx3250.isFinite() || !cy3250.isFinite() ||
            !radius3250.isFinite() || radius3250 <= 0f) return
        targetCxPx3250 = cx3250
        targetCyPx3250 = cy3250
        targetRPx3250 = radius3250
        hasTarget3250 = true
        postInvalidateOnAnimation()
    }

    fun setDetectedCircleInView3250(cx3250: Float, cy3250: Float, radius3250: Float): Boolean {
        if (!cx3250.isFinite() || !cy3250.isFinite() ||
            !radius3250.isFinite() || radius3250 <= 0f || !hasTarget3250) {
            clearDetectedCircle3250()
            return false
        }
        detectedCxPx3250 = cx3250
        detectedCyPx3250 = cy3250
        detectedRPx3250 = radius3250
        hasDetected3250 = true
        val positionError3250 = hypot(
            (detectedCxPx3250 - targetCxPx3250).toDouble(),
            (detectedCyPx3250 - targetCyPx3250).toDouble()
        ) / min(width, height).coerceAtLeast(1).toDouble()
        val radiusError3250 = abs(detectedRPx3250 - targetRPx3250) / targetRPx3250
        // At a non-nominal distance accept a real circle ONLY if the printed
        // complete A4 still fits the shared PreviewView field. No invented
        // radius lock: the dimensions come from the 100 mm circle in this frame.
        val pxPerMm3250 = detectedRPx3250 / 50f
        val margin3250 = min(width, height).toFloat() * .01f
        val paperFits3250 =
            detectedCxPx3250 - 105f * pxPerMm3250 >= margin3250 &&
            detectedCxPx3250 + 105f * pxPerMm3250 <= width - margin3250 &&
            detectedCyPx3250 - 91.805f * pxPerMm3250 >= margin3250 &&
            detectedCyPx3250 + (297f - 91.805f) * pxPerMm3250 <= height - margin3250
        ready3250 = positionError3250 < CENTER_TOLERANCE3250 &&
            radiusError3250 < RADIUS_TOLERANCE3250 && paperFits3250
        animateAlign3250(ready3250)
        postInvalidateOnAnimation()
        return ready3250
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
            animateAlign3250(false)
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

        // Tolerancias de encuadre, no de medici├│n: esto s├│lo habilita el obturador. La
        // calibraci├│n real se calcula despu├®s sobre la foto en alta resoluci├│n
        // (RefCalibrator75 + TemplateGeometryRectifier3250), que adem├ís rectifica la
        // perspectiva, as├¡ que un encuadre aproximado no degrada el trazado.
        //
        // Los valores originales (2 % y 3 %) exig├¡an pulso de tr├¡pode: el t├®rmino del radio
        // obliga a acertar la distancia a la hoja con un ┬▒3 %, que a mano es lo m├ís dif├¡cil.
        // Por eso el radio se afloja bastante m├ís que el centrado.
        ready3250 =
            relativePosition3250 < CENTER_TOLERANCE3250 &&
                    relativeRadius3250 < RADIUS_TOLERANCE3250

        animateAlign3250(ready3250)
        postInvalidateOnAnimation()

        return ready3250
    }

    fun clearDetectedCircle3250() {
        markerPaperView3250=null
        markerFrameView3250=null
        hasDetected3250 = false
        ready3250 = false
        animateAlign3250(false)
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
