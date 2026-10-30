package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.util.AttributeSet
import android.view.View
import com.dg.precaldnp.R
import com.dg.precaldnp.model.MeasurementResult
import java.util.Locale
import kotlin.math.*

/** One uniform display px/mm for the complete physical diagram. */
class WorkMaskMetricDiagramView3250 @JvmOverloads constructor(
    context:Context,attrs:AttributeSet?=null):View(context,attrs) {
    private var diagram3250:WorkMaskMetricDiagram3250.Diagram3250?=null
    private val ink3250=Paint(Paint.ANTI_ALIAS_FLAG)
    fun bind3250(s:ManualBoxSession3250.Session3250?,r:MeasurementResult) {
        diagram3250=s?.let {WorkMaskMetricDiagram3250.build3250(it,r)}
        visibility=if(diagram3250==null)GONE else VISIBLE
        invalidate()
    }
    override fun onDraw(c:Canvas) {
        super.onDraw(c)
        val d=diagram3250?:return
        c.drawColor(Color.rgb(247,248,251))
        val all=d.eyes3250.flatMap {e->
            val p=e.pupil3250;val radius=e.diameter3250*.5
            e.fil3250+listOfNotNull(p,e.mid3250,e.bottom3250)+if(p!=null&&radius.isFinite()&&radius>0)
                listOf(PointF(p.x-radius.toFloat(),p.y-radius.toFloat()),PointF(p.x+radius.toFloat(),p.y+radius.toFloat()))else emptyList()
        }+d.contacts3250
        if(all.isEmpty())return
        val minX=all.minOf {it.x};val maxX=all.maxOf {it.x}
        val minY=all.minOf {it.y};val maxY=all.maxOf {it.y}
        val pad=14f*resources.displayMetrics.density
        val header=30f*resources.displayMetrics.density
        val scale=min((width-2*pad)/(maxX-minX).coerceAtLeast(1f),
            (height-header-2*pad)/(maxY-minY).coerceAtLeast(1f)).coerceAtLeast(.01f)
        val cx=(minX+maxX)*.5f;val cy=(minY+maxY)*.5f
        fun map(p:PointF)=PointF(width*.5f+(p.x-cx)*scale*(if(d.mirrorDisplay3250)-1 else 1),
            header+(height-header)*.5f+(p.y-cy)*scale)
        fun line(a:PointF,b:PointF,color:Int) {
            ink3250.color=color;ink3250.style=Paint.Style.STROKE;ink3250.strokeWidth=1.5f*resources.displayMetrics.density
            val p=map(a);val q=map(b);c.drawLine(p.x,p.y,q.x,q.y,ink3250)
        }
        fun number(v:Double)=if(v.isFinite())String.format(Locale.US,"%.2f",v)else "—"
        fun label(text:String,x:Float,y:Float,align:Paint.Align=Paint.Align.CENTER) {
            ink3250.style=Paint.Style.FILL;ink3250.color=Color.rgb(25,35,65)
            ink3250.textSize=10f*resources.displayMetrics.scaledDensity;ink3250.textAlign=align
            c.drawText(text,x,y,ink3250)
        }
        label(context.getString(R.string.results_metric_projection_title),pad,header*.65f,Paint.Align.LEFT)
        val cyan=Color.rgb(0,167,185);val orange=Color.rgb(220,133,0)
        val midDy=d.midB3250.y-d.midA3250.y
        if(abs(midDy)>1e-5f) {
            fun midAt(y:Float)=PointF(d.midA3250.x+(y-d.midA3250.y)*(d.midB3250.x-d.midA3250.x)/midDy,y)
            line(midAt(minY),midAt(maxY),cyan)
        }
        for(e in d.eyes3250) {
            val path=Path()
            e.fil3250.forEachIndexed {i,p->val q=map(p);if(i==0)path.moveTo(q.x,q.y)else path.lineTo(q.x,q.y)}
            path.close();ink3250.color=Color.rgb(25,35,65);ink3250.style=Paint.Style.STROKE
            ink3250.strokeWidth=1.5f*resources.displayMetrics.density;c.drawPath(path,ink3250)
            val p=e.pupil3250?:continue
            val q=map(p)
            if(e.diameter3250.isFinite()&&e.diameter3250>0) {
                ink3250.color=orange;c.drawCircle(q.x,q.y,(e.diameter3250*.5*scale).toFloat(),ink3250)
            }
            e.mid3250?.let {mid->line(mid,p,cyan)
                val m=map(mid);label("DNP ${e.side3250} ${number(e.dnp3250)} mm",(m.x+q.x)*.5f,q.y-6f)}
            e.bottom3250?.let {bottom->line(p,bottom,orange)
                val b=map(bottom);val left=q.x<width*.5f
                label("${context.getString(R.string.results_row_height)} ${number(e.height3250)} mm",
                    q.x+(if(left)5 else -5),(q.y+b.y)*.5f,if(left)Paint.Align.LEFT else Paint.Align.RIGHT)}
            ink3250.style=Paint.Style.FILL;ink3250.color=cyan;c.drawCircle(q.x,q.y,3f,ink3250)
            label("${e.side3250} Ø ${number(e.diameter3250)} mm",q.x,
                (q.y-(e.diameter3250.takeIf {it.isFinite()}?:0.0).toFloat()*.5f*scale-5f).coerceAtLeast(header+10f))
        }
        if(d.contacts3250.size==2&&d.bridge3250.isFinite()) {
            val a=d.contacts3250[0];val b=d.contacts3250[1];line(a,b,orange)
            val p=map(a);val q=map(b)
            label("${context.getString(R.string.results_frame_bridge)} ${number(d.bridge3250)} mm",(p.x+q.x)*.5f,(p.y+q.y)*.5f+15f)
        }
    }
}
