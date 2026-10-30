package com.dg.precaldnp.ui

import android.graphics.PointF
import com.dg.precaldnp.model.MeasurementResult
import kotlin.math.abs

/** The actual measured geometry in source millimetres. No scalar reconstruction
 * of FIL placement, per-eye normalization, or independent display scaling. */
internal object WorkMaskMetricDiagram3250 {
    data class Eye3250(val side3250:String,val fil3250:List<PointF>,val pupil3250:PointF?,
        val mid3250:PointF?,val bottom3250:PointF?,val dnp3250:Double,
        val height3250:Double,val diameter3250:Double)
    data class Diagram3250(val eyes3250:List<Eye3250>,val contacts3250:List<PointF>,
        val bridge3250:Double,val midA3250:PointF,val midB3250:PointF,val mirrorDisplay3250:Boolean)

    fun build3250(s:ManualBoxSession3250.Session3250,r:MeasurementResult):Diagram3250? {
        val common=ManualBoxSession3250.composition3250(s)?:return null
        val frame=common.frame3250
        val a=frame.toMm3250(s.midA);val b=frame.toMm3250(s.midB)
        fun eye(side:String,poly:List<PointF>,p:PointF,real:Boolean,dnp:Double,height:Double,diam:Double):Eye3250 {
            val fil=poly.map(frame::toMm3250)
            val pupil=if(real)frame.toMm3250(p)else null
            val mid=pupil?.let {if(abs(b.y-a.y)>1e-5f)
                PointF(a.x+(it.y-a.y)*(b.x-a.x)/(b.y-a.y),it.y)else null}
            val bottom=if(pupil!=null&&height.isFinite())
                frame.bottom3250(poly,p)?.let(frame::toMm3250)else null
            return Eye3250(side,fil,pupil,mid,bottom,dnp,height,diam)
        }
        val od=eye("OD",common.od3250,s.od.pupil,s.odReal,r.dnpOdMm,r.altOdMm,r.diamUtilOdMm)
        val oi=eye("OI",common.oi3250,s.oi.pupil,s.oiReal,r.dnpOiMm,r.altOiMm,r.diamUtilOiMm)
        // Front-view OD stays left. Reflect the entire metric drawing together.
        val mirror=od.fil3250.map {it.x}.average()>oi.fil3250.map {it.x}.average()
        return Diagram3250(listOf(od,oi),s.bridgeContactsGlobal3250.map(frame::toMm3250),r.puenteMm,a,b,mirror)
    }
}
