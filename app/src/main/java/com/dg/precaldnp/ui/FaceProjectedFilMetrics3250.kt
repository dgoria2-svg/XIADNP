package com.dg.precaldnp.ui

import android.graphics.PointF
import android.graphics.Rect
import android.util.Log
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Medicion directa en la MISMA captura FACE que contiene las pupilas.
 * No llama al radial ni a V7/V8/V9/V10. Trabaja con los pixeles del FIL FIT
 * realmente proyectado; no con los colores ni dimensiones de la miniatura PNG.
 *
 * La escala calculada es la escala IMPLICITA en esa proyeccion. Solo se autoriza
 * como metrica si el registro sobre RGB esta validado por evidencia independiente.
 */
object FaceProjectedFilMetrics3250 {
    data class Eye3250(
        val id3250: String, val roi3250: Rect, val pupil3250: PointF,
        val pupilReal3250: Boolean
    )
    data class EyeResult3250(
        val id3250: String, val valid3250: Boolean, val reason3250: String,
        val hboxProjectedPx3250: Float = Float.NaN,
        val pxmmPose3250: Float = Float.NaN,
        val leftGlobal3250: Float = Float.NaN,
        val rightGlobal3250: Float = Float.NaN,
        val bottomGlobalAtPupil3250: Float = Float.NaN,
        val pupilGlobal3250: PointF = PointF(Float.NaN, Float.NaN)
    )
    data class Result3250(
        val od3250: EyeResult3250,
        val oi3250: EyeResult3250,
        val bridgeGapAtPupilPx3250: Float,
        val bridgeGapAtPupilMm3250: Float,
        val bridgePrecalMm3250: Float,
        val bridgePrecalProjectedPx3250: Float,
        val metrics3250: DnpMetrics3250,
        val validatedAgainstRgb3250: Boolean
    )
    fun measure3250(
        frame3250: PrecalGuidedEvidence3250.Frame3250,
        pupils3250: DnpFacePipeline3250.PupilsMidPack3250,
        odRoi3250: Rect, oiRoi3250: Rect,
        filHboxMm3250: Float, filBridgeMm3250: Float,
        source3250: String
    ): Result3250 {
        val w3250=frame3250.width3250
        val h3250=frame3250.height3250
        val fit3250=frame3250.fitMaskU83250
        require(w3250>0&&h3250>0&&fit3250.size==w3250*h3250)
        require(filHboxMm3250.isFinite()&&filHboxMm3250>0f)

        fun xSpan3250(rect3250: Rect, y3250: Int?): Pair<Int,Int>? {
            val x0=max(0,rect3250.left-frame3250.roiLeft3250)
            val x1=min(w3250-1,rect3250.right-1-frame3250.roiLeft3250)
            val y0=if(y3250!=null)y3250 else max(0,rect3250.top-frame3250.roiTop3250)
            val y1=if(y3250!=null)y3250 else min(h3250-1,rect3250.bottom-1-frame3250.roiTop3250)
            if(x0>x1||y0>y1||y0<0||y1>=h3250)return null
            var low3250=Int.MAX_VALUE;var high3250=Int.MIN_VALUE
            for(y in y0..y1)for(x in x0..x1)if(fit3250[y*w3250+x].toInt()!=0) {
                low3250=min(low3250,x);high3250=max(high3250,x)
            }
            return if(low3250<high3250)low3250 to high3250 else null
        }
        fun eye3250(id3250:String,rect3250:Rect,pupil3250:PointF,real3250:Boolean):EyeResult3250 {
            val xs3250=xSpan3250(rect3250,null)
                ?:return EyeResult3250(id3250,false,"no_projected_fil_in_eye_roi")
            val width3250=(xs3250.second-xs3250.first).toFloat()
            val pxmm3250=width3250/filHboxMm3250
            if(!pxmm3250.isFinite()||pxmm3250<=0f)
                return EyeResult3250(id3250,false,"invalid_projected_scale")
            var bottom3250=Float.NaN
            if(real3250&&pupil3250.x.isFinite()&&pupil3250.y.isFinite()) {
                val xp3250=(pupil3250.x-frame3250.roiLeft3250).roundToInt()
                val yMin3250=max(0,rect3250.top-frame3250.roiTop3250)
                val yMax3250=min(h3250-1,rect3250.bottom-1-frame3250.roiTop3250)
                if(xp3250 in 0 until w3250&&yMin3250<=yMax3250) {
                    for(y in yMin3250..yMax3250)
                        if(fit3250[y*w3250+xp3250].toInt()!=0)
                            bottom3250=(y+frame3250.roiTop3250).toFloat()
                }
            }
            return EyeResult3250(id3250,true,"projected_fil_mask",
                width3250,pxmm3250,
                xs3250.first+frame3250.roiLeft3250.toFloat(),
                xs3250.second+frame3250.roiLeft3250.toFloat(),
                bottom3250,pupil3250)
        }
        val od3250=eye3250("OD",odRoi3250,pupils3250.pupilOdForRoi,pupils3250.odOkReal)
        val oi3250=eye3250("OI",oiRoi3250,pupils3250.pupilOiForRoi,pupils3250.oiOkReal)
        val both3250=od3250.valid3250&&oi3250.valid3250
        val mean3250=if(both3250)(od3250.pxmmPose3250+oi3250.pxmmPose3250)/2f else Float.NaN
        val yRef3250=when {
            pupils3250.odOkReal&&pupils3250.oiOkReal ->
                (pupils3250.pupilOdForRoi.y+pupils3250.pupilOiForRoi.y)*0.5f
            pupils3250.odOkReal->pupils3250.pupilOdForRoi.y
            pupils3250.oiOkReal->pupils3250.pupilOiForRoi.y
            else->Float.NaN
        }
        val yLocal3250=if(yRef3250.isFinite())
            (yRef3250-frame3250.roiTop3250).roundToInt() else -1
        val odAtY3250=xSpan3250(odRoi3250,yLocal3250)
        val oiAtY3250=xSpan3250(oiRoi3250,yLocal3250)
        val mid3250=pupils3250.midline3250.xAt(
            if(yRef3250.isFinite())yRef3250 else 0f,Int.MAX_VALUE/2)
        fun nasal3250(span3250:Pair<Int,Int>?,isLeftEye3250:Boolean):Float =
            if(span3250==null) Float.NaN else
                (if(isLeftEye3250)span3250.second else span3250.first).toFloat()+
                    frame3250.roiLeft3250
        // Determinar cual abertura es izquierda/derecha por las pupilas reales.
        val odLeft3250=pupils3250.pupilOdForRoi.x<pupils3250.pupilOiForRoi.x
        val odNasal3250=nasal3250(odAtY3250,odLeft3250)
        val oiNasal3250=nasal3250(oiAtY3250,!odLeft3250)
        val gap3250=if(odNasal3250.isFinite()&&oiNasal3250.isFinite())
            abs(odNasal3250-oiNasal3250) else Float.NaN
        val gapMm3250=if(gap3250.isFinite()&&mean3250.isFinite()&&mean3250>0f)
            gap3250/mean3250 else Float.NaN
        val bridgePredicted3250=if(filBridgeMm3250.isFinite()&&mean3250.isFinite())
            filBridgeMm3250*mean3250 else Float.NaN

        // No confundir escala implicita en la proyeccion con escala validada por RGB.
        // Esta clase NO dispone de correspondencias RGB independientes; fail closed.
        val rgbValidated3250=false
        fun dnp3250(e3250:EyeResult3250,real3250:Boolean):Double {
            if(!e3250.valid3250||!real3250||!e3250.pxmmPose3250.isFinite())return Double.NaN
            val p3250=e3250.pupilGlobal3250
            val midX3250=pupils3250.midline3250.xAt(p3250.y,Int.MAX_VALUE/2)
            return (abs(p3250.x-midX3250)/e3250.pxmmPose3250).toDouble()
        }
        val odDnp3250=dnp3250(od3250,pupils3250.odOkReal)
        val oiDnp3250=dnp3250(oi3250,pupils3250.oiOkReal)
        fun height3250(e3250:EyeResult3250,real3250:Boolean):Double =
            if(real3250&&e3250.valid3250&&e3250.bottomGlobalAtPupil3250.isFinite())
                ((e3250.bottomGlobalAtPupil3250-e3250.pupilGlobal3250.y)/e3250.pxmmPose3250).toDouble()
            else Double.NaN
        val mode3250=when {
            pupils3250.odOkReal&&pupils3250.oiOkReal->"BINOC"
            pupils3250.odOkReal->"MONO_OD"
            pupils3250.oiOkReal->"MONO_OI"
            else->"NO_PUPIL"
        }
        // Estimaciones crudas de pose; valores NO validados quedan en NaN
        // para evitar publicar medidas dependientes de una proyeccion no verificada.
        val allow3250=rgbValidated3250
        fun metric3250(v3250:Double):Double=if(allow3250)v3250 else Double.NaN
        val metrics3250=DnpMetrics3250(
            mode3250=mode3250,pupilSrc=pupils3250.pupilPick.src,
            pxPerMmFaceD=Double.NaN,
            pxPerMmOd3250=metric3250(od3250.pxmmPose3250.toDouble()),
            pxPerMmOi3250=metric3250(oi3250.pxmmPose3250.toDouble()),
            dnpOdMm=metric3250(odDnp3250),dnpOiMm=metric3250(oiDnp3250),
            dnpTotalMm=metric3250(if(odDnp3250.isFinite()&&oiDnp3250.isFinite())odDnp3250+oiDnp3250 else Double.NaN),
            npdMm=Double.NaN,
            bridgeMm=metric3250(gapMm3250.toDouble()),
            bridgeOmaMm=metric3250(gapMm3250.toDouble()),
            bridgePupilLineMm=metric3250(gapMm3250.toDouble()),
            bridgeDnpMm=Double.NaN,pnOdMm=Double.NaN,pnOiMm=Double.NaN,
            heightOdMm=metric3250(height3250(od3250,pupils3250.odOkReal)),
            heightOiMm=metric3250(height3250(oi3250,pupils3250.oiOkReal)),
            diamUtilOdMm=Double.NaN,diamUtilOiMm=Double.NaN,
            bridgeRawMm3250=metric3250(gapMm3250.toDouble()),
            bridgeSource3250="FACE_PROJECTED_FIL_NOT_RGB_VALIDATED",
            metricStatusOd3250="UNAVAILABLE",metricStatusOi3250="UNAVAILABLE",
            metricSourceOd3250="FACE_PROJECTED_FIL",metricSourceOi3250="FACE_PROJECTED_FIL",
            metricReasonOd3250="PROJECTED_SCALE_REQUIRES_RGB_VALIDATION",
            metricReasonOi3250="PROJECTED_SCALE_REQUIRES_RGB_VALIDATION"
        )
        Log.i("FACE_POSE_FIL_PIXELS3250",
            "authority=PROJECTED_ONLY rgbValidated=$rgbValidated3250 " +
            "filHboxMm=$filHboxMm3250 bridgePrecalMm=$filBridgeMm3250 " +
            "odHboxPx=${od3250.hboxProjectedPx3250} oiHboxPx=${oi3250.hboxProjectedPx3250} " +
            "odProjectedPxmm=${od3250.pxmmPose3250} oiProjectedPxmm=${oi3250.pxmmPose3250} " +
            "bridgeAtPupilPx=$gap3250 bridgeAtPupilMm=$gapMm3250 " +
            "bridgePredictedPx=$bridgePredicted3250 " +
            "pupilOdX=${pupils3250.pupilOdForRoi.x} pupilOiX=${pupils3250.pupilOiForRoi.x} " +
            "dnpOdCandidateMm=$odDnp3250 dnpOiCandidateMm=$oiDnp3250 " +
            "status=DIAGNOSTIC_NOT_AUTHORIZED")
        return Result3250(od3250,oi3250,gap3250,gapMm3250,filBridgeMm3250,bridgePredicted3250,
            metrics3250,rgbValidated3250)
    }
}
