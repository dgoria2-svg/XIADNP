package com.dg.precaldnp.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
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
        // Igual que Jugoprex: coincidencia entre radios con tolerancia del 12 %.
        private const val RADIUS_TOLERANCE3250 = 0.12

    }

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

    // PRECAL experimental lateral guide, hidden by default in every other screen.
    private var lateralVisible3250=false
    private var lateralSingle3250=false
    private var lateralLeftX3250=0f
    private var lateralLeftY3250=0f
    private var lateralRightX3250=0f
    private var lateralRightY3250=0f
    private var lateralFraction3250=0f
    private var lateralPoseOk3250=false
    private val lateralTrack3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xDD00A5AF.toInt();style=Paint.Style.STROKE
        strokeWidth=dp3250(2f)
    }
    private val lateralProgress3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xFFF59E0B.toInt();style=Paint.Style.STROKE
        strokeWidth=dp3250(5f);strokeCap=Paint.Cap.ROUND
    }
    private val lateralEndpoint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xFF008E95.toInt();style=Paint.Style.STROKE
        strokeWidth=dp3250(2.5f)
    }
    private val lateralCursor3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=0xFFF59E0B.toInt();style=Paint.Style.FILL
    }

    fun setLateralMotionGuide3250(
        lx3250:Float,ly3250:Float,rx3250:Float,ry3250:Float,
        fraction3250:Float,poseOk3250:Boolean
    ) {
        if(listOf(lx3250,ly3250,rx3250,ry3250,fraction3250).any{!it.isFinite()}) {
            clearLateralMotionGuide3250()
            return
        }
        lateralLeftX3250=lx3250;lateralLeftY3250=ly3250
        lateralRightX3250=rx3250;lateralRightY3250=ry3250
        lateralFraction3250=fraction3250.coerceIn(0f,1f)
        lateralPoseOk3250=poseOk3250
        lateralSingle3250=false
        lateralVisible3250=true
        postInvalidateOnAnimation()
    }

    /** Display the ONE lateral ring really seen in this frame. Do not
     * fabricate the missing second ring or a two-ring baseline. */
    fun setSingleLateralCircleGuide3250(
        x3250:Float,y3250:Float,fraction3250:Float,poseOk3250:Boolean
    ) {
        if(listOf(x3250,y3250,fraction3250).any{!it.isFinite()}) {
            clearLateralMotionGuide3250()
            return
        }
        lateralLeftX3250=x3250;lateralLeftY3250=y3250
        lateralFraction3250=fraction3250.coerceIn(0f,1f)
        lateralPoseOk3250=poseOk3250
        lateralSingle3250=true
        lateralVisible3250=true
        postInvalidateOnAnimation()
    }

    fun clearLateralMotionGuide3250() {
        lateralVisible3250=false
        postInvalidateOnAnimation()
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

        if (hasTarget3250 && !lateralVisible3250) {
            // Anillo punteado/solido y halo propios de jugoprex.
            // Buscando: anillo blanco punteado ("and├í ac├í"). Alineado: se vuelve s├│lido y del color de la marca.
            targetPaint3250.color = ColorUtils.blendARGB(white3250, brand3250, t3250)
            targetPaint3250.pathEffect = if (t3250 < 0.5f) targetDash3250 else null
            haloPaint3250.strokeWidth = targetPaint3250.strokeWidth + dp3250(2f)
            haloPaint3250.pathEffect = targetPaint3250.pathEffect
            canvas.drawCircle(targetCxPx3250, targetCyPx3250, targetRPx3250, haloPaint3250)
            canvas.drawCircle(targetCxPx3250, targetCyPx3250, targetRPx3250, targetPaint3250)
        }

        if (hasDetected3250 && !shooting3250 && !lateralVisible3250) {
            detectedPaint3250.color = ColorUtils.blendARGB(white3250, brand3250, t3250)
            detectedPaint3250.strokeWidth = dp3250(3f + t3250)
            haloPaint3250.strokeWidth = detectedPaint3250.strokeWidth + dp3250(2f)
            haloPaint3250.pathEffect = null
            canvas.drawCircle(detectedCxPx3250, detectedCyPx3250, detectedRPx3250, haloPaint3250)
            canvas.drawCircle(detectedCxPx3250, detectedCyPx3250, detectedRPx3250, detectedPaint3250)
        }

        drawLateralMotionGuide3250(canvas)

        if (hasTarget3250 && !lateralVisible3250 && (shooting3250 || countdownDurationMs3250 > 0L)) {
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

    // The two observed Hough rings anchor the direction of travel.
    // Cursor position is NOT screen motion: it represents PnP mm / target mm.
    // No optical or FIL decision reads this overlay.
    private fun drawLateralMotionGuide3250(canvas3250:Canvas) {
        if(!lateralVisible3250)return
        if(lateralSingle3250) {
            val cx3250=lateralLeftX3250
            val cy3250=lateralLeftY3250
            val r3250=dp3250(19f)
            lateralEndpoint3250.color=if(lateralPoseOk3250)0xFFF59E0B.toInt()
                else 0xFFEF4444.toInt()
            canvas3250.drawCircle(cx3250,cy3250,r3250,lateralEndpoint3250)
            arcRect3250.set(cx3250-r3250,cy3250-r3250,
                cx3250+r3250,cy3250+r3250)
            canvas3250.drawArc(arcRect3250,-90f,
                360f*lateralFraction3250,false,lateralProgress3250)
            return
        }
        lateralTrack3250.color=if(lateralPoseOk3250)0xCC00A5AF.toInt()
            else 0xCCF59E0B.toInt()
        canvas3250.drawLine(lateralLeftX3250,lateralLeftY3250,
            lateralRightX3250,lateralRightY3250,lateralTrack3250)
        val x3250=lateralLeftX3250+
            (lateralRightX3250-lateralLeftX3250)*lateralFraction3250
        val y3250=lateralLeftY3250+
            (lateralRightY3250-lateralLeftY3250)*lateralFraction3250
        canvas3250.drawLine(lateralLeftX3250,lateralLeftY3250,
            x3250,y3250,lateralProgress3250)
        val radius3250=dp3250(11f)
        canvas3250.drawCircle(lateralLeftX3250,lateralLeftY3250,
            radius3250,lateralEndpoint3250)
        canvas3250.drawCircle(lateralRightX3250,lateralRightY3250,
            radius3250,lateralEndpoint3250)
        // During PRECAL 3D, one circular guide follows the A4-calibrated sweep.
        // Start exactly at the LEFT Hough circle; never infer movement from pixels.
        val sweepRadius3250=dp3250(18f)
        haloPaint3250.strokeWidth=dp3250(5f)
        haloPaint3250.pathEffect=null
        canvas3250.drawCircle(x3250,y3250,sweepRadius3250,haloPaint3250)
        lateralEndpoint3250.color=if(lateralPoseOk3250)0xFFF59E0B.toInt()
            else 0xFFEF4444.toInt()
        canvas3250.drawCircle(x3250,y3250,sweepRadius3250,lateralEndpoint3250)
        lateralEndpoint3250.color=0xFF008E95.toInt()
        canvas3250.drawCircle(x3250,y3250,dp3250(5f),lateralCursor3250)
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
        hasTarget3250 = false
        hasDetected3250 = false
        ready3250 = false
        animateAlign3250(false)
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
        // Jugoprex: SOLO coincidencia de centro y radio del círculo.
        // La rectificación de alta resolución decide después sobre la foto.
        ready3250 = positionError3250 < CENTER_TOLERANCE3250 &&
            radiusError3250 < RADIUS_TOLERANCE3250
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
