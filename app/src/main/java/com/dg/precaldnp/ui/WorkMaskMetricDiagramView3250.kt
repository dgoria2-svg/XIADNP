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
    /**
     * Exactly the flat-FIL coordinate contract of DnpPdfExporter3250.drawFilProjection3250:
     * same FIL text, optical bridge positioning, centered common Y axis, DNP pupils
     * and bottom-plus-height. Only ptPerMm is replaced by a single fit-to-view px/mm.
     * Never reads or mutates WorkMask, the editable BOX or a compensated Face FIL.
     */
    fun bindFlatFil3250(flatFilText3250:String?,r:MeasurementResult) {
        val flat3250=flatFilText3250?.takeIf { it.isNotBlank() }?.let { text3250->
            runCatching {
                com.dg.precaldnp.vision.FilContourBuilder3250
                    .buildOdOiFromFilTextAsIs3250(text3250)
            }.onFailure {
                android.util.Log.e("PDF_PARITY_RESULTS3250","invalid_flat_fil",it)
            }.getOrNull()
        }
        val gap3250=r.puenteFilPlanoMm3250
        if(flat3250==null||!gap3250.isFinite()||gap3250<0.0) {
            android.util.Log.w("PDF_PARITY_RESULTS3250",
                "diagramUnavailable flatFilValid=${flat3250!=null} gapMm=$gap3250 noFallback=true")
            diagram3250=null
            visibility=GONE
            invalidate()
            return
        }
        // Same placement as PDF, in the same millimetre Y-up reference.
        val od3250=flat3250.od
        val oi3250=flat3250.oi
        val odTx3250=-gap3250*.5-od3250.maxX
        val oiTx3250=gap3250*.5-oi3250.minX
        val ty3250=-od3250.bboxCenterMm.y.toDouble()
        fun eye3250(
            side3250:String,
            contour3250:com.dg.precaldnp.vision.FilContourBuilder3250.ContourMm3250,
            tx3250:Double,
            dnp3250:Double,
            height3250:Double,
            diam3250:Double,
            isOd3250:Boolean
        ):WorkMaskMetricDiagram3250.Eye3250 {
            val contourPt3250=contour3250.ptsMm.map { p3250->
                PointF((p3250.x+tx3250).toFloat(),(p3250.y+ty3250).toFloat())
            }
            val bottomMm3250=contour3250.minY+ty3250
            val pupilX3250=if(isOd3250)-dnp3250 else dnp3250
            val pupilY3250=if(height3250.isFinite())bottomMm3250+height3250 else 0.0
            val pupil3250=if(dnp3250.isFinite())PointF(pupilX3250.toFloat(),pupilY3250.toFloat())
                else null
            val bottom3250=if(pupil3250!=null&&height3250.isFinite())
                PointF(pupil3250.x,bottomMm3250.toFloat()) else null
            return WorkMaskMetricDiagram3250.Eye3250(
                side3250,contourPt3250,pupil3250,
                pupil3250?.let { PointF(0f,it.y) },bottom3250,
                dnp3250,height3250,diam3250
            )
        }
        diagram3250=WorkMaskMetricDiagram3250.Diagram3250(
            eyes3250=listOf(
                eye3250("OD",od3250,odTx3250,r.dnpOdMm,r.altOdMm,r.diamUtilOdMm,true),
                eye3250("OI",oi3250,oiTx3250,r.dnpOiMm,r.altOiMm,r.diamUtilOiMm,false)
            ),
            contacts3250=emptyList(),
            bridge3250=r.puenteNominalMm3250,
            midA3250=PointF(0f,-25f),
            midB3250=PointF(0f,25f),
            mirrorDisplay3250=false,
            bridgeSource3250=r.bridgeSource3250
        )
        android.util.Log.i("PDF_PARITY_RESULTS3250",
            "source=SAME_FLAT_FIL_AS_PDF gapMm=$gap3250 odTx=$odTx3250 oiTx=$oiTx3250 " +
            "tyMm=$ty3250 metricValuesUnchanged=true manualBoxUnchanged=true")
        visibility=VISIBLE
        invalidate()
    }
    override fun onDraw(c:Canvas) {
        super.onDraw(c)
        val d=diagram3250?:return
        c.drawColor(Color.rgb(247,248,251))
        // Same dimension construction as PDF: measured bridge label centered
        // at x=0, y=0; the flat FIL spacing is a separate, unchanged value.
        val bridgeDim3250=if(d.bridge3250.isFinite()&&d.bridge3250>0.0)
            listOf(PointF((-d.bridge3250*.5).toFloat(),0f),
                PointF((d.bridge3250*.5).toFloat(),0f))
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
            header+plotHeight3250*.5f-(p.y-cy)*scale)
        fun line(a:PointF,b:PointF,color:Int) {
            ink3250.color=color;ink3250.style=Paint.Style.STROKE;ink3250.strokeWidth=1.5f*resources.displayMetrics.density
            val p=map(a);val q=map(b);c.drawLine(p.x,p.y,q.x,q.y,ink3250)
        }
        fun number(v:Double)=if(v.isFinite())String.format(resources.configuration.locales[0],"%.2f",v)
            else context.getString(R.string.results_value_unverified)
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
            // Exact flat Precal FIL, same contour and coordinate convention as PDF.
            // WorkMask and the official/manual FIL remain unchanged.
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
                line(p,PointF(p.x,p.y-e.height3250.toFloat()),orange)
            ink3250.style=Paint.Style.FILL;ink3250.color=cyan;c.drawCircle(q.x,q.y,3f,ink3250)
            val columnX3250=if(q.x<width*.5f)width*.25f else width*.75f
            label(context.getString(R.string.results_diagram_diameter_fmt,
                e.side3250,number(e.diameter3250)),columnX3250,44f*dp3250)
            label(context.getString(R.string.results_diagram_dnp_fmt,
                e.side3250,number(e.dnp3250)),columnX3250,63f*dp3250)
            label(context.getString(R.string.results_diagram_height_fmt,
                e.side3250,number(e.height3250)),
                columnX3250,height-13f*dp3250)
        }
        if(bridgeDim3250.size==2) {
            val a=bridgeDim3250[0];val b=bridgeDim3250[1]
            line(a,b,orange) // y is IDENTICAL for both ends.
            line(PointF(a.x,a.y-1.3f),PointF(a.x,a.y+1.3f),orange)
            line(PointF(b.x,b.y-1.3f),PointF(b.x,b.y+1.3f),orange)
            // No duplicate caption: the Results frame cell below this diagram
            // shows the single official bridge value and its estimated/source label.
            // Keep the horizontal dimension line and endpoints unchanged.
        }
    }
}
