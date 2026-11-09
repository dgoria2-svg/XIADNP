package com.dg.precaldnp.ui

import android.graphics.PointF
import android.util.Log
import com.dg.precaldnp.model.MeasurementResult
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Results-only geometric diagram. The official FIL, per-eye measurement,
 * common RGB pose, manual BOX and exported OMA remain in their source frame.
 *
 * Precal already removed the COMMON sheet roll. Undo ONLY each eye's
 * independent residual R0 rotation for the schematic (one rigid transform
 * per eye, around its own centroid). Never use normalized diagram positions
 * as an input to any metric.
 */
internal object WorkMaskMetricDiagram3250 {
    data class Eye3250(
        val side3250:String,
        val fil3250:List<PointF>,
        val pupil3250:PointF?,
        val mid3250:PointF?,
        val bottom3250:PointF?,
        val dnp3250:Double,
        val height3250:Double,
        val diameter3250:Double,
        val r0Rad3250:Float=Float.NaN,
        val r0Normalized3250:Boolean=false
    )
    data class Diagram3250(
        val eyes3250:List<Eye3250>,
        val contacts3250:List<PointF>,
        val bridge3250:Double,
        val midA3250:PointF,
        val midB3250:PointF,
        val mirrorDisplay3250:Boolean,
        val bridgeSource3250:String="UNAVAILABLE"
    )

    /** A single rigid display-only unrotation, preserving every lens dimension. */
    internal fun unrotateR03250(
        poly3250:List<PointF>, p3250:PointF, r0Rad3250:Float
    ):PointF {
        require(poly3250.isNotEmpty() && r0Rad3250.isFinite())
        val cx3250=poly3250.map{it.x.toDouble()}.average()
        val cy3250=poly3250.map{it.y.toDouble()}.average()
        val dx3250=p3250.x-cx3250
        val dy3250=p3250.y-cy3250
        val c3250=cos(r0Rad3250.toDouble())
        val s3250=sin(r0Rad3250.toDouble())
        // Rotation -r0; no scale, translation per eye, mirroring or FIL edit.
        return PointF((cx3250+c3250*dx3250+s3250*dy3250).toFloat(),
            (cy3250-s3250*dx3250+c3250*dy3250).toFloat())
    }

    /** Precal-corrected boxing dimension: equal Y and horizontal extent
     * exactly bridgeMm, independent of the different Y of nasal extrema. */
    internal fun horizontalBridge3250(
        leftNasal3250:PointF,rightNasal3250:PointF,bridgeMm3250:Double
    ):List<PointF> {
        if(!bridgeMm3250.isFinite()||bridgeMm3250<=0.0||
            !leftNasal3250.x.isFinite()||!leftNasal3250.y.isFinite()||
            !rightNasal3250.x.isFinite()||!rightNasal3250.y.isFinite())
            return emptyList()
        val cx3250=(leftNasal3250.x+rightNasal3250.x)*.5f
        val cy3250=(leftNasal3250.y+rightNasal3250.y)*.5f
        val r3250=bridgeMm3250.toFloat()*.5f
        return listOf(PointF(cx3250-r3250,cy3250),PointF(cx3250+r3250,cy3250))
    }

    fun build3250(s:ManualBoxSession3250.Session3250,r:MeasurementResult):Diagram3250? {
        // A legacy snapshot without a separately persisted flat FIL must
        // not silently display the compensated calculation geometry.
        if(s.od.visibleFlatFilGlobal3250.size<3||
           s.oi.visibleFlatFilGlobal3250.size<3)return null
        val common3250=ManualBoxSession3250.composition3250(s)?:return null
        val frame3250=common3250.frame3250
        val originalFrame3250=s.metricFrame3250?:return null
        val a3250=frame3250.toMm3250(s.midA)
        val b3250=frame3250.toMm3250(s.midB)
        fun eye3250(
            side3250:String,poly3250:List<PointF>,visible3250:List<PointF>,
            p3250:PointF,real3250:Boolean,
            dnp3250:Double,height3250:Double,diam3250:Double,r0Rad3250:Float
        ):Eye3250 {
            // Flat FIL values live in the original Precal millimetre plane.
            // Current manual BOX repositions pupils/pose but never deforms
            // the displayed or exported flat source outline.
            val filOriginal3250=visible3250.map(originalFrame3250::toMm3250)
            val pupilOriginal3250=if(real3250)frame3250.toMm3250(p3250)else null
            val midOriginal3250=pupilOriginal3250?.let{p3250mm->
                if(abs(b3250.y-a3250.y)>1e-5f)
                    PointF(a3250.x+(p3250mm.y-a3250.y)*
                        (b3250.x-a3250.x)/(b3250.y-a3250.y),p3250mm.y)
                else null
            }
            val bottomOriginal3250=if(pupilOriginal3250!=null && height3250.isFinite())
                frame3250.bottom3250(poly3250,p3250)?.let(frame3250::toMm3250)else null
            val doNormalize3250=r0Rad3250.isFinite() && filOriginal3250.size>=3
            // One centroid / trig pair per eye, NOT 800 repeated centroid scans.
            val cx3250=if(doNormalize3250)filOriginal3250.map{it.x.toDouble()}.average() else 0.0
            val cy3250=if(doNormalize3250)filOriginal3250.map{it.y.toDouble()}.average() else 0.0
            val c3250=if(doNormalize3250)cos(r0Rad3250.toDouble()) else 1.0
            val si3250=if(doNormalize3250)sin(r0Rad3250.toDouble()) else 0.0
            fun unrotate3250(pt3250:PointF):PointF {
                if(!doNormalize3250)return pt3250
                val dx3250=pt3250.x-cx3250
                val dy3250=pt3250.y-cy3250
                return PointF((cx3250+c3250*dx3250+si3250*dy3250).toFloat(),
                    (cy3250-si3250*dx3250+c3250*dy3250).toFloat())
            }
            fun point3250(pt3250:PointF?)=pt3250?.let(::unrotate3250)
            val normalizedFil3250=filOriginal3250.map(::unrotate3250)
            // Only the Results schematic uses this reflection. The flat FIL
            // vertices arrive in polar Y-up convention, whereas the drawing
            // presents them in screen Y-down. Reflect inside THIS lens's own
            // vertical bounding box, never around global Y=0: the latter
            // disconnects the contour from pupils, diameter and bridge.
            val filMidY3250=(normalizedFil3250.minOf{it.y}+
                normalizedFil3250.maxOf{it.y})*.5f
            val fil3250=normalizedFil3250.map { p3250->
                PointF(p3250.x,2f*filMidY3250-p3250.y)
            }
            Log.i("R0_RESULTS_DIAGRAM3250","side=$side3250 normalized=$doNormalize3250 "+
                "r0Rad=$r0Rad3250 source=PRECAL_NORMALIZED_PER_EYE_RESIDUAL "+
                "sourceFilUnchanged=true lengthAndMetricsUnchanged=true")
            return Eye3250(side3250,fil3250,point3250(pupilOriginal3250),
                point3250(midOriginal3250),point3250(bottomOriginal3250),
                dnp3250,height3250,diam3250,r0Rad3250,doNormalize3250)
        }
        val od3250=eye3250("OD",common3250.od3250,s.od.visibleFlatFilGlobal3250,
            s.od.pupil,s.odReal,
            r.dnpOdMm,r.altOdMm,r.diamUtilOdMm,s.precalR0OdRad3250)
        val oi3250=eye3250("OI",common3250.oi3250,s.oi.visibleFlatFilGlobal3250,
            s.oi.pupil,s.oiReal,
            r.dnpOiMm,r.altOiMm,r.diamUtilOiMm,s.precalR0OiRad3250)
        val mirror3250=od3250.fil3250.map{it.x}.average()>
            oi3250.fil3250.map{it.x}.average()
        return Diagram3250(listOf(od3250,oi3250),
            s.bridgeContactsGlobal3250.map(frame3250::toMm3250),
            r.puenteNominalMm3250,a3250,b3250,mirror3250,r.bridgeSource3250)
    }
}
