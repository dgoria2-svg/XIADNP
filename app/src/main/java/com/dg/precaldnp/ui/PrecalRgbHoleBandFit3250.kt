package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.util.Log
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * EXPERIMENTO RGB solamente, reversible. NO alimenta V8/V9/V10 ni resultados.
 * FIRST/SECOND definen banda de busqueda; el FIL completo OD+OI es una sola pieza.
 * La rampa Y se estima DESPUES de ubicar el conjunto, no para encontrarlo.
 */
object PrecalRgbHoleBandFit3250 {
    private data class Hit(val x: Float, val y: Float)
    private data class Ray(val first: Hit?, val second: Hit?, val origin: PointF, val dx: Float, val dy: Float)
    private data class Candidate(val dx: Float, val dy: Float, val scale: Float, val angle: Float,
        val support: Int, val sectors: Int, val edgeMean: Float, val score: Float)
    private fun map(p: PointF, pivot: PointF, c: Candidate): PointF {
        val a=c.angle*PI/180.0
        val ca=cos(a).toFloat(); val sa=sin(a).toFloat()
        val x=p.x-pivot.x;val y=p.y-pivot.y
        return PointF(pivot.x+c.dx+c.scale*(ca*x-sa*y),
            pivot.y+c.dy+c.scale*(sa*x+ca*y))
    }
    private fun path(points: List<PointF>): Path {
        val out=Path()
        points.forEachIndexed { i,p->if(i==0)out.moveTo(p.x,p.y)else out.lineTo(p.x,p.y)}
        out.close();return out
    }
    fun save3250(ctx: Context, frame: PrecalGuidedEvidence3250.Frame3250,
        eyes: List<PrecalRgbRadialFusionDebug3250.Eye3250>,
        rgb: ByteArray, eyeHard: ByteArray) {
        val w=frame.width3250;val h=frame.height3250
        if(w<2||h<2||rgb.size!=w*h||eyeHard.size!=w*h)return
        val polys=eyes.mapNotNull { eye ->
            val poly=if(eye.name3250=="OD")frame.neutralFilOdRoi3250 else frame.neutralFilOiRoi3250
            if(eye.pupilReal3250&&poly!=null&&poly.size>=16)
                eye to poly else null
        }
        if(polys.size!=2) {
            Log.i("RGB_HOLE_BAND3250","status=NO_BILATERAL_REFERENCE diagnosticOnly=true")
            return
        }
        val rays=ArrayList<Pair<String,Ray>>()
        val band=ByteArray(w*h)
        val walls=ByteArray(w*h)
        val pupilPoints=polys.map { (_,eyePoly)->
            PointF(eyePoly.map{it.x}.average().toFloat(),eyePoly.map{it.y}.average().toFloat())
        }
        val pivot=PointF(pupilPoints.map{it.x}.average().toFloat(),pupilPoints.map{it.y}.average().toFloat())
        for((eye,_) in polys) {
            val px=eye.pupilGlobal3250.x-frame.roiLeft3250
            val py=eye.pupilGlobal3250.y-frame.roiTop3250
            val roi=eye.roiGlobal3250
            for(deg in 0 until 360 step 3) {
                val a=deg*PI/180.0
                val dx=cos(a).toFloat();val dy=sin(a).toFloat()
                val hits=ArrayList<Hit>(2)
                var inside=false;var lastX=Int.MIN_VALUE;var lastY=Int.MIN_VALUE
                for(r in 4..hypot(w.toDouble(),h.toDouble()).roundToInt()) {
                    val x=(px+dx*r).roundToInt();val y=(py+dy*r).roundToInt()
                    if(x !in 0 until w||y !in 0 until h||
                        x+frame.roiLeft3250 !in roi.left until roi.right||
                        y+frame.roiTop3250 !in roi.top until roi.bottom)break
                    if(x==lastX&&y==lastY)continue
                    lastX=x;lastY=y
                    val idx=y*w+x
                    val active=rgb[idx].toInt()!=0&&eyeHard[idx].toInt()==0
                    if(active&&!inside) {
                        if(hits.isEmpty()||hypot((x-hits.last().x).toDouble(),
                            (y-hits.last().y).toDouble())>=3.0)hits.add(Hit(x.toFloat(),y.toFloat()))
                        if(hits.size>=2)break
                    }
                    inside=active
                }
                val first=hits.getOrNull(0);val second=hits.getOrNull(1)
                rays.add(eye.name3250 to Ray(first,second,PointF(px,py),dx,dy))
                if(first!=null){
                    walls[first.y.toInt()*w+first.x.toInt()]=1
                    if(second!=null) {
                        walls[second.y.toInt()*w+second.x.toInt()]=2
                        val r1=hypot((first.x-px).toDouble(),(first.y-py).toDouble()).roundToInt()
                        val r2=hypot((second.x-px).toDouble(),(second.y-py).toDouble()).roundToInt()
                        for(r in r1..r2){
                            val x=(px+dx*r).roundToInt();val y=(py+dy*r).roundToInt()
                            if(x in 0 until w&&y in 0 until h)band[y*w+x]=1
                        }
                    } else {
                        // FIRST sin SECOND: solo el impacto observado, no inventar agujero.
                        band[first.y.toInt()*w+first.x.toInt()]=1
                    }
                }
            }
        }
        // Una unica transformacion compartida para OD+OI. Se evalua sobre el
        // conjunto de agujeros y las bandas, sin usar la cercania a la pose
        // inicial para descartar impactos RGB.
        val samples=polys.map { (_,poly)->poly.indices.step(6).map{poly[it]} }
        val offsets=(-30..30 step 6).toList()
        val scales=listOf(0.94f,0.97f,1.00f,1.03f,1.06f,1.09f)
        var best:Candidate?=null
        fun evaluate(dx:Float,dy:Float,scale:Float,angle:Float):Candidate {
            val candidate=Candidate(dx,dy,scale,angle,0,0,0f,0f)
            var support=0;var total=0;var edgeSum=0f;var sectorMask=0
            for((side,poly) in samples.withIndex()) for(p in poly) {
                val q=map(p,pivot,candidate);val x=q.x.roundToInt();val y=q.y.roundToInt()
                total++
                if(x !in 2 until w-2||y !in 2 until h-2)continue
                var nearBand=false;var nearRgb=false
                for(yy in y-2..y+2)for(xx in x-2..x+2){
                    val at=yy*w+xx
                    if(band[at].toInt()!=0)nearBand=true
                    if(rgb[at].toInt()!=0&&eyeHard[at].toInt()==0)nearRgb=true
                }
                if(nearBand) {
                    support++
                    val center=polys[side].second
                    val midX=center.map{it.x}.average().toFloat()
                    val midY=center.map{it.y}.average().toFloat()
                    val sector=if(abs(p.y-midY)>abs(p.x-midX)) {
                        if(p.y<midY)0 else 1
                    }else if(p.x<midX)2 else 3
                    sectorMask=sectorMask or (1 shl (side*4+sector))
                }
                if(nearRgb)edgeSum+=1f
            }
            val coverage=support.toFloat()/total.coerceAtLeast(1)
            val edgeFraction=edgeSum/total.coerceAtLeast(1)
            val sectorCount=Integer.bitCount(sectorMask)
            // La banda es permisiva; no da autoridad por si sola. Premiar
            // sectores distintos y proximidad al borde RGB observado.
            val score=coverage*.55f+edgeFraction*.35f+sectorCount/8f*.10f
            return candidate.copy(support=support,sectors=sectorCount,
                edgeMean=edgeFraction,score=score)
        }
        for(dx in offsets)for(dy in offsets)for(scale in scales)
            for(angle in -4..4 step 2) {
                val c=evaluate(dx.toFloat(),dy.toFloat(),scale,angle.toFloat())
                if(best==null||c.score>best!!.score)best=c
            }
        val winning=best?:return
        val firstCount=rays.count{it.second.first!=null}
        val secondCount=rays.count{it.second.second!=null}
        Log.i("RGB_HOLE_BAND3250","first=$firstCount second=$secondCount " +
            "dx=${winning.dx} dy=${winning.dy} scale=${winning.scale} rot=${winning.angle} " +
            "support=${winning.support} sectors=${winning.sectors}/8 " +
            "edgeFraction=${winning.edgeMean} score=${winning.score} " +
            "source=RGB_FIRST_SECOND_PLUS_PRECAL_HOLES " +
            "officialPoseUnchanged=true appliedToMetrics=false")

        // Estimar RAMP_Y solo DESPUES del encaje global, a partir de
        // discrepancias con bordes RGB reales. Si falta soporte, rampa=0.
        val dyPairs=ArrayList<Pair<Float,Float>>()
        for(poly in samples)for(p in poly) {
            val q=map(p,pivot,winning)
            val x=q.x.roundToInt();val y=q.y.roundToInt()
            if(x !in 3 until w-3||y !in 9 until h-9)continue
            var bestOffset:Int?=null
            for(d in -8..8) {
                if(rgb[(y+d)*w+x].toInt()!=0&&eyeHard[(y+d)*w+x].toInt()==0&&
                    (bestOffset==null||abs(d)<abs(bestOffset)))bestOffset=d
            }
            if(bestOffset!=null)dyPairs.add(q.y to bestOffset.toFloat())
        }
        val upper=dyPairs.filter{it.first<pivot.y}
        val lower=dyPairs.filter{it.first>=pivot.y}
        fun median(v:List<Pair<Float,Float>>):Float {
            if(v.isEmpty())return 0f
            val sorted=v.map{it.second}.sorted();return sorted[sorted.size/2]
        }
        val rampValid=upper.size>=8&&lower.size>=8
        val rampUpper=if(rampValid)median(upper).coerceIn(-5f,5f)else 0f
        val rampLower=if(rampValid)median(lower).coerceIn(-5f,5f)else 0f
        val halfHeight=polys.flatMap{it.second}.maxOf{abs(it.y-pivot.y)}.coerceAtLeast(1f)
        fun ramp(p:PointF):PointF{
            val t=((p.y-pivot.y)/halfHeight).coerceIn(-1f,1f)
            val dy=rampUpper*(1f-t)/2f+rampLower*(1f+t)/2f
            return PointF(p.x,p.y+dy)
        }
        Log.i("RGB_HOLE_RAMP_Y3250","upper=$rampUpper lower=$rampLower " +
            "upperPairs=${upper.size} lowerPairs=${lower.size} eligible=$rampValid " +
            "diagnosticOnly=true appliedToPipeline=false")
        val stamp=System.currentTimeMillis()
        val colors=intArrayOf(Color.MAGENTA,Color.CYAN,Color.GREEN,Color.YELLOW)
        for(panel in 0..3) {
            val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            try {
                val canvas=Canvas(out);canvas.drawColor(Color.BLACK)
                val point=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeWidth=1.5f}
                for(i in rgb.indices) {
                    if(rgb[i].toInt()!=0&&eyeHard[i].toInt()==0){
                        point.color=Color.rgb(15,77,90)
                        canvas.drawPoint((i%w).toFloat(),(i/w).toFloat(),point)
                    }
                    if(panel==0||panel==2) {
                        if(band[i].toInt()!=0){
                            point.color=Color.rgb(85,60,138)
                            canvas.drawPoint((i%w).toFloat(),(i/w).toFloat(),point)
                        }
                    }
                }
                if(panel==1||panel==2) {
                    // Mascara COMPLETA de Precal en su proyeccion neutra.
                    // Es referencia visual; no se altera la mascara ni los agujeros.
                    val precalMask=frame.neutralPrecalMaskU83250
                    if(precalMask!=null&&precalMask.size==w*h) {
                        point.color=Color.rgb(116,30,81)
                        for(i in precalMask.indices)if(precalMask[i].toInt()!=0)
                            canvas.drawPoint((i%w).toFloat(),(i/w).toFloat(),point)
                    }
                }
                if(panel==0){
                    for((_,ray) in rays) {
                        ray.first?.let{point.color=Color.GREEN;canvas.drawCircle(it.x,it.y,2f,point)}
                        ray.second?.let{point.color=Color.MAGENTA;canvas.drawCircle(it.x,it.y,2f,point)}
                    }
                } else {
                    for((_,poly) in polys) {
                        fun draw(trans:(PointF)->PointF,color:Int,stroke:Float) {
                            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                                this.color=color;style=Paint.Style.STROKE;strokeWidth=stroke}
                            canvas.drawPath(path(poly.map(trans)),paint)
                        }
                        if(panel==1||panel==2)draw({it},Color.MAGENTA,2f)
                        draw({map(it,pivot,winning)},Color.GREEN,2.5f)
                        if(panel==3)draw({ramp(map(it,pivot,winning))},Color.YELLOW,2.5f)
                    }
                }
                val label=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=14f}
                canvas.drawText(when(panel){
                    0->"RGB FIRST GREEN / SECOND MAGENTA / BAND PURPLE"
                    1->"PRECAL NEUTRAL MAGENTA / SHARED GLOBAL GREEN"
                    2->"PRECAL HOLES IN RGB FIRST+SECOND BAND"
                    else->"GLOBAL GREEN / OPTIONAL RAMP_Y YELLOW"
                },8f,20f,label)
                if(panel==3)canvas.drawText("upper=$rampUpper lower=$rampLower eligible=$rampValid",8f,38f,label)
                PrecalRigidRadialAudit3250.savePng(ctx,out,
                    "${listOf("RGB_FIRST_SECOND_BAND","PRECAL_FRAME_HOLE_FIL",
                        "HOLE_IN_RGB_BAND","RGB_REFINED_FIL")[panel]}_${stamp}.png")
            }finally{out.recycle()}
        }
    }
}
