package com.dg.precaldnp.ui

import android.graphics.PointF
import org.json.JSONObject
import kotlin.math.*

/** Source axes are the same rectified, unscaled axes used by WorkMatch.
 * Only placement changes on a manual edit. The original vertices stay immutable.
 */
internal object BoxCurve3250 {
    enum class Mode(val label:String){ OFF("Sin FIL"), FLAT("Plano"), CENTER("C · B4"), DOME("Cúpula") }
    data class Overlay(val mm:List<PointF>,val width:Double,val maxDx:Double)
    fun eye(center:PointF,ppm:Float,side:Int,mirror:Boolean,angle:Float):JSONObject =
        JSONObject().put("x",center.x.toDouble()/ppm).put("y",center.y.toDouble()/ppm)
            .put("side",side).put("mirror",mirror).put("roll",angle.toDouble())

    fun update(plan:JSONObject,panorama:JSONObject?,dome:JSONObject?):JSONObject {
        val sweep=FaceSweepC3250.resolve(panorama)
        plan.put("sweepStatus",sweep.optString("status"))
            .put("angle",sweep.opt("meanDeg") ?: JSONObject.NULL)
            .put("dome",dome ?: JSONObject.NULL)
        return plan
    }

    fun project(mm:List<PointF>,plan:JSONObject?,eye:String,mode:Mode):Overlay? {
        if(mode==Mode.OFF || mm.size<3)return null
        fun width(p:List<PointF>)=p.maxOf{it.x}.toDouble()-p.minOf{it.x}
        if(mode==Mode.FLAT)return Overlay(mm,width(mm),0.0)
        val a=plan?.optDouble("angle",Double.NaN) ?: return null
        if(!a.isFinite() || a<0 || a>=90)return null
        val spec=plan.optJSONObject(eye) ?: return null
        val side=spec.optInt("side")
        if(abs(side)!=1)return null
        var cx=spec.optDouble("x",Double.NaN)
        var cy=spec.optDouble("y",Double.NaN)
        if(mode==Mode.DOME){
            val d=plan.optJSONObject("dome") ?: return null
            if(d.optString("status")!=BoxDome3250.READY || d.optDouble("base")!=4.0)return null
            // Video coordinates already use Y down. Mirror the loose lens before R0.
            val x=d.optDouble("dxMm",Double.NaN)*(if(spec.optBoolean("mirror"))-1 else 1)
            val y=d.optDouble("dyMm",Double.NaN)
            val r=spec.optDouble("roll",Double.NaN)
            cx+=x*cos(r)-y*sin(r)
            cy+=x*sin(r)+y*cos(r)
        }
        if(!cx.isFinite() || !cy.isFinite())return null
        val t=Math.toRadians(a)
        val co=cos(t);val si=sin(t)
        val radius=132.5
        // Constant apex height cancels under orthographic rotation + nasal anchoring.
        val u=DoubleArray(mm.size){i->
            val x=(mm[i].x-cx)*side
            val y=mm[i].y-cy
            val rr=x*x+y*y
            if(!rr.isFinite() || rr>=radius*radius)return null
            val sag=rr/(radius+sqrt(radius*radius-rr))
            x*co-sag*si
        }
        val anchor=mm.minOf{it.x.toDouble()*side}-u.min()
        var maxDelta=0.0
        val points=mm.mapIndexed{i,p->
            val x=side*(u[i]+anchor)
            maxDelta=max(maxDelta,abs(x-p.x))
            PointF(x.toFloat(),p.y)
        }
        return Overlay(points,width(points),maxDelta)
    }

    // Same pre-edit pose, distance map and radius for all modes. No local refit.
    fun audit(plan:JSONObject,source:List<List<PointF>>,od:Int,ppm:Float,
              e:WorkMaskRgbEvidence3250.Evidence3250,fit:WorkMaskPrecalGeometry3250.Fit3250):JSONObject {
        val out=JSONObject().put("model",plan).put("metricAuthority",false)
            .put("radiusPx",fit.matchRadiusPx.toDouble()).put("pose","FIXED_BEFORE_BOX_EDIT")
        val w=e.roi3250.width();val h=e.roi3250.height()
        for(i in source.indices){
            val key=if(i==od)"OD" else "OI"
            val mm=source[i].map{PointF(it.x/ppm,it.y/ppm)}
            val result=JSONObject()
            out.put(key,result)
            var centered:Overlay?=null
            for(mode in listOf(Mode.FLAT,Mode.CENTER,Mode.DOME)){
                val layer=project(mm,plan,key,mode) ?: continue
                if(mode==Mode.CENTER)centered=layer
                var hits=0;var sum=0.0
                for(v in layer.mm){
                    val p=fit.pose.map(PointF(v.x*ppm,v.y*ppm))
                    if(p.x<0 || p.y<0 || p.x>=w-1 || p.y>=h-1)continue
                    val x=p.x.toInt();val y=p.y.toInt();val j=y*w+x
                    val fx=p.x-x;val fy=p.y-y;val d=e.distances3250
                    val dist=d[j]*(1-fx)*(1-fy)+d[j+1]*fx*(1-fy)+d[j+w]*(1-fx)*fy+d[j+w+1]*fx*fy
                    if(dist<=fit.matchRadiusPx){hits++;sum+=dist}
                }
                val row=JSONObject().put("widthMm",layer.width).put("maxDxMm",layer.maxDx)
                    .put("hits",hits).put("samples",mm.size).put("coverage",hits.toDouble()/mm.size)
                    .put("matchedErrorPx",if(hits>0)sum/hits else JSONObject.NULL)
                if(mode==Mode.DOME)centered?.let{c->
                    row.put("maxDxVsCenterMm",mm.indices.maxOf{abs(c.mm[it].x-layer.mm[it].x).toDouble()})
                }
                result.put(mode.name,row)
            }
        }
        return out
    }
}
