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
    // Separate stroke paints; a text label must never fill the next eye's ring.
    private val diameterStroke3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=Color.rgb(220,133,0)
        style=Paint.Style.STROKE
        strokeWidth=1.5f*resources.displayMetrics.density
    }
    private val filStroke3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=Color.rgb(25,35,65)
        style=Paint.Style.STROKE
        strokeWidth=1.5f*resources.displayMetrics.density
        strokeJoin=Paint.Join.ROUND
    }
    fun bind3250(s:ManualBoxSession3250.Session3250?,r:MeasurementResult) {
        diagram3250=s?.let {WorkMaskMetricDiagram3250.build3250(it,r)}
        visibility=if(diagram3250==null)GONE else VISIBLE
        invalidate()
    }
    override fun onDraw(c:Canvas) {
        super.onDraw(c)
        val d=diagram3250?:return
        c.drawColor(Color.rgb(247,248,251))
        val sorted3250=d.eyes3250.filter{it.fil3250.size>=3}
            .sortedBy { it.fil3250.map { p3250->p3250.x.toDouble() }.average() }
        // Boxing reference is HORIZONTAL across the nasal X extrema, not
        // the sloping segment between two different extrema Y coordinates.
        // The displayed corrected Precal DBL is a separate measurement
        // (rim half-wall estimate), not the Euclidean distance of those tips.
        val nasalTips3250=if(sorted3250.size==2)listOf(
            sorted3250[0].fil3250.maxBy {it.x},
            sorted3250[1].fil3250.minBy {it.x}
        )else emptyList()
        val bridgeDim3250=if(nasalTips3250.size==2)
            WorkMaskMetricDiagram3250.horizontalBridge3250(
                nasalTips3250[0],nasalTips3250[1],d.bridge3250)
            else emptyList()
        val all=d.eyes3250.flatMap {e->
            val p=e.pupil3250;val radius=e.diameter3250*.5
            e.fil3250+listOfNotNull(p,e.mid3250,e.bottom3250)+if(p!=null&&radius.isFinite()&&radius>0)
                listOf(PointF(p.x-radius.toFloat(),p.y-radius.toFloat()),PointF(p.x+radius.toFloat(),p.y+radius.toFloat()))else emptyList()
        }+bridgeDim3250
        if(all.isEmpty())return
        val minX=all.minOf {it.x};val maxX=all.maxOf {it.x}
        val minY=all.minOf {it.y};val maxY=all.maxOf {it.y}

        // Separate measurement labels from the two lens diagrams.
        val dp3250=resources.displayMetrics.density
        val pad=14f*dp3250
        val header=80f*dp3250
        val footer=56f*dp3250
        val plotHeight3250=(height-header-footer).coerceAtLeast(1f)
        val scale=min((width-2*pad)/(maxX-minX).coerceAtLeast(1f),
            plotHeight3250/(maxY-minY).coerceAtLeast(1f)).coerceAtLeast(.01f)
        val cx=(minX+maxX)*.5f;val cy=(minY+maxY)*.5f
        fun map(p:PointF)=PointF(width*.5f+(p.x-cx)*scale*(if(d.mirrorDisplay3250)-1 else 1),
            header+plotHeight3250*.5f+(p.y-cy)*scale)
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
        label(context.getString(R.string.results_metric_projection_title),pad,20f*dp3250,Paint.Align.LEFT)
        val cyan=Color.rgb(0,167,185);val orange=Color.rgb(220,133,0)
        val midDy=d.midB3250.y-d.midA3250.y
        if(abs(midDy)>1e-5f) {
            fun midAt(y:Float)=PointF(d.midA3250.x+(y-d.midA3250.y)*(d.midB3250.x-d.midA3250.x)/midDy,y)
            line(midAt(minY),midAt(maxY),cyan)
        }
        for(e in d.eyes3250) {
            // Render the normalized Precal FIL only in this schematic.
            // The original FIL and metric frame remain unchanged.
            if(e.fil3250.size>=3) {
                val first3250=map(e.fil3250.first())
                val path3250=Path().apply {
                    moveTo(first3250.x,first3250.y)
                    for(i3250 in 1 until e.fil3250.size) {
                        val q3250=map(e.fil3250[i3250])
                        lineTo(q3250.x,q3250.y)
                    }
                    close()
                }
                c.drawPath(path3250,filStroke3250)
            }
            val p=e.pupil3250?:continue
            val q=map(p)
            if(e.diameter3250.isFinite()&&e.diameter3250>0) {
                c.drawCircle(q.x,q.y,(e.diameter3250*.5*scale).toFloat(),diameterStroke3250)
            }

            // Display-only dimensions in the normalized R0 coordinate system.
            // DNP remains horizontal and height vertical, with the original
            // numeric values preserved from WorkMatch/Precal (no remeasurement).
            if(e.mid3250!=null && e.dnp3250.isFinite() && e.dnp3250>=0) {
                val midSign3250=if(e.mid3250.x>=p.x)1f else -1f
                line(PointF(p.x+midSign3250*e.dnp3250.toFloat(),p.y),p,cyan)
            }
            if(e.height3250.isFinite() && e.height3250>=0)
                line(p,PointF(p.x,p.y+e.height3250.toFloat()),orange)
            ink3250.style=Paint.Style.FILL;ink3250.color=cyan;c.drawCircle(q.x,q.y,3f,ink3250)
            val columnX3250=if(q.x<width*.5f)width*.25f else width*.75f
            label("${e.side3250} Ø ${number(e.diameter3250)} mm",columnX3250,44f*dp3250)
            label("DNP ${e.side3250} ${number(e.dnp3250)} mm",columnX3250,63f*dp3250)
            label("${context.getString(R.string.results_row_height)} ${e.side3250} ${number(e.height3250)} mm",
                columnX3250,height-13f*dp3250)
        }
        if(bridgeDim3250.size==2) {
            val a=bridgeDim3250[0];val b=bridgeDim3250[1]
            line(a,b,orange) // y is IDENTICAL for both ends.
            line(PointF(a.x,a.y-1.3f),PointF(a.x,a.y+1.3f),orange)
            line(PointF(b.x,b.y-1.3f),PointF(b.x,b.y+1.3f),orange)
            val bridgeText3250=when(d.bridgeSource3250) {
                "PRECAL_NASAL_HALF_WALL_ESTIMATE_UNVALIDATED",
                "PRECAL_NASAL_SYMMETRY_ESTIMATE_ONE_SIDE" -> "Puente est."
                "PRECAL_UNCORRECTED_NASAL_WALL_NOT_VERIFIED" -> "Puente sin corr."
                else -> context.getString(R.string.results_frame_bridge)
            }
            label("$bridgeText3250 ${number(d.bridge3250)} mm",
                width*.5f,height-36f*dp3250)
        }
    }
}
