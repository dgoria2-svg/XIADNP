package com.dg.precaldnp.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/**
 * Experimental pistolet-guided visual audit. No authority over scale, registration,
 * binary, FIL, optical results or acceptance. Per-eye REAL Precal FIL curves only.
 *
 * The Precal geometry supplies tangents and curvature (local drafting-template
 * descriptors). In Face these templates search both official binary and RGB LAB
 * photometric responses, even when binary has no detected pixel.
 *
 * Scale 0.90..1.10 is a diagnostic sweep around each real pupil. Nothing is applied.
 */
object PrecalCurvePistoletVisualAudit3250 {
    private const val TAG="PRECAL_PISTOLET3250"
    private val scales=(90..110).map { it/100f }
    private const val RADIUS=2
    private const val LAB_THRESHOLD=14f
    private data class Node(val index:Int,val p:PointF,val nx:Float,val ny:Float,
        val curvature:Float,val sector:String)
    private data class Result(val eye:String,val scale:Float,val n:Int,val binary:Int,
        val labOnly:Int,val projected:Int,val sectors:Map<String,IntArray>) {
        val binaryPct:Float get()=if(n>0)100f*binary/n else 0f
        val labPct:Float get()=if(n>0)100f*labOnly/n else 0f
        val combinedPct:Float get()=if(n>0)100f*(binary+labOnly)/n else 0f
    }
    private fun scaled(p:PointF,c:PointF,s:Float)=PointF(
        c.x+(p.x-c.x)*s,c.y+(p.y-c.y)*s)
    private fun nodes(pts:List<PointF>,eye:String,c:PointF):List<Node> {
        if(pts.size<24)return emptyList()
        val out=ArrayList<Node>()
        for(i in pts.indices step 4) {
            // Local tangent/curvature are defined exclusively by the Precal FIL;
            // no Face reconstruction or opposite-eye copying.
            val a=pts[(i-4+pts.size)%pts.size]; val b=pts[i]
            val d=pts[(i+4)%pts.size]
            val vx=d.x-a.x;val vy=d.y-a.y
            val mag=hypot(vx,vy)
            if(mag<1e-3f)continue
            val tx=vx/mag;val ty=vy/mag
            val ux=b.x-a.x;val uy=b.y-a.y
            val wx=d.x-b.x;val wy=d.y-b.y
            val cross=ux*wy-uy*wx
            val k=2f*cross/(hypot(ux,uy)*hypot(wx,wy)*hypot(d.x-a.x,d.y-a.y)).coerceAtLeast(1e-5f)
            val dx=b.x-c.x;val dy=b.y-c.y
            val sector=if(abs(dy)>abs(dx)) {
                if(dy<0)"TOP" else "BOTTOM"
            } else if ((eye=="OD" && dx<0)||(eye=="OI" && dx>0)) "NASAL" else "TEMPORAL"
            out.add(Node(i,b,-ty,tx,k,sector))
        }
        return out
    }
    fun run(
        ctx:Context, photo:Bitmap, roi:Rect, binary:ByteArray, w:Int, h:Int,
        od:List<PointF>?, oi:List<PointF>?, pupilOd:PointF,
        pupilOi:PointF, captureId:String
    ) {
        if((ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)==0)return
        if(od.isNullOrEmpty()||oi.isNullOrEmpty()||w<=0||h<=0||
            binary.size!=w*h||roi.left<0||roi.top<0||
            roi.right>photo.width||roi.bottom>photo.height) {
            Log.w(TAG,"capture=$captureId skipped=missing_input")
            return
        }
        val rgba=Mat();val rgb=Mat();val lab=Mat()
        try {
            Utils.bitmapToMat(photo,rgba)
            Imgproc.cvtColor(rgba,rgb,Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgb,lab,Imgproc.COLOR_RGB2Lab)
            val pix=ByteArray(photo.width*photo.height*3)
            lab.get(0,0,pix)
            fun labAt(x:Float,y:Float):IntArray? {
                val xi=x.roundToInt()+roi.left;val yi=y.roundToInt()+roi.top
                if(xi !in 0 until photo.width||yi !in 0 until photo.height)return null
                val j=(yi*photo.width+xi)*3
                return intArrayOf(pix[j].toInt() and 255,pix[j+1].toInt() and 255,
                    pix[j+2].toInt() and 255)
            }
            fun classify(node:Node,center:PointF,s:Float):Int {
                val p=scaled(node.p,center,s)
                val x=p.x.roundToInt();val y=p.y.roundToInt()
                if(x !in 0 until w||y !in 0 until h)return -1
                for(dy in -RADIUS..RADIUS)for(dx in -RADIUS..RADIUS) {
                    if(dx*dx+dy*dy>RADIUS*RADIUS)continue
                    val xx=x+dx;val yy=y+dy
                    if(xx in 0 until w && yy in 0 until h &&
                        binary[yy*w+xx].toInt()!=0)return 2
                }
                // Search the ORIGINAL color image along the Precal normal.
                // Require a peak close to the projected border, and penalize
                // equivalent response on displaced control curves.
                fun contrast(offset:Float):Float {
                    val qx=p.x+node.nx*offset;val qy=p.y+node.ny*offset
                    val a=labAt(qx+node.nx*3f,qy+node.ny*3f)?:return 0f
                    val b=labAt(qx-node.nx*3f,qy-node.ny*3f)?:return 0f
                    return sqrt((a[0]-b[0]).toFloat().pow(2)+
                        1.5f*(a[1]-b[1]).toFloat().pow(2)+
                        1.5f*(a[2]-b[2]).toFloat().pow(2))
                }
                val signal=contrast(0f)
                val controls=max(contrast(-8f),contrast(8f))
                return if(signal>=LAB_THRESHOLD && signal>=controls*1.12f)1 else 0
            }
            val eyes=listOf(Triple("OD",nodes(od,"OD",pupilOd),pupilOd),
                Triple("OI",nodes(oi,"OI",pupilOi),pupilOi))
            val reports=HashMap<String,List<Result>>()
            for((eye,n,c) in eyes) {
                Log.i(TAG,"capture=$captureId eye=$eye templateNodes=${n.size} " +
                    "curvatureMin=${n.minOfOrNull{it.curvature}} curvatureMax=${n.maxOfOrNull{it.curvature}} " +
                    "model=PRECAL_FIL_LOCAL_TANGENT_CURVATURE bilateralCopy=false")
                val all=scales.map { scale ->
                    val sectors=linkedMapOf("TOP" to IntArray(3),"BOTTOM" to IntArray(3),
                        "NASAL" to IntArray(3),"TEMPORAL" to IntArray(3))
                    var valid=0;var bin=0;var chroma=0
                    for(node in n) {
                        val type=classify(node,c,scale)
                        if(type<0)continue
                        valid++
                        val ar=sectors.getValue(node.sector);ar[0]++
                        if(type==2){bin++;ar[1]++}
                        if(type==1){chroma++;ar[2]++}
                    }
                    Result(eye,scale,valid,bin,chroma,valid-bin-chroma,sectors)
                }
                reports[eye]=all
                all.forEach { r ->
                    Log.i(TAG,"capture=$captureId eye=$eye scale=${r.scale} n=${r.n} " +
                        "binaryPct=${r.binaryPct} labOnlyCandidatePct=${r.labPct} " +
                        "combinedCandidatePct=${r.combinedPct} projectedOnly=${r.projected} " +
                        "sectors=${r.sectors.entries.joinToString(";"){(k,v)->"$k:${v[1]}/${v[2]}/${v[0]}"}} " +
                        "diagnosticOnly=true")
                }
                val best=all.maxWithOrNull(compareBy<Result>({it.combinedPct},{it.binaryPct},
                    {-abs(it.scale-1f)}))!!
                Log.i(TAG,"capture=$captureId eye=$eye bestDiagnosticScale=${best.scale} " +
                    "bestCombined=${best.combinedPct} baseCombined=${all.first{it.scale==1f}.combinedPct} " +
                    "scaleApplied=false acceptedChanged=false")
            }
            fun save(best:Boolean) {
                val bmp=photo.copy(Bitmap.Config.ARGB_8888,true)
                try {
                    val canvas=Canvas(bmp)
                    val dot=Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.FILL}
                    val lettering=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                        style=Paint.Style.FILL;color=Color.WHITE;textSize=23f
                    }
                    for((eye,n,c) in eyes) {
                        val all=reports.getValue(eye)
                        val r=if(best)all.maxWithOrNull(compareBy<Result>(
                            {it.combinedPct},{it.binaryPct},{-abs(it.scale-1f)}))!!
                            else all.first{it.scale==1f}
                        for(node in n) {
                            val p=scaled(node.p,c,r.scale)
                            dot.color=when(classify(node,c,r.scale)){
                                2->Color.GREEN
                                1->Color.CYAN
                                0->Color.rgb(255,162,37)
                                else->continue
                            }
                            canvas.drawCircle(p.x+roi.left,p.y+roi.top,2.2f,dot)
                        }
                        canvas.drawText("$eye s=${r.scale} B=${"%.1f".format(r.binaryPct)}% " +
                            "LAB?=${"%.1f".format(r.labPct)}%",
                            c.x+roi.left-100f,c.y+roi.top-35f,lettering)
                    }
                    PrecalRigidRadialAudit3250.savePng(ctx,bmp,
                        "FACE_PRECAL_PISTOLET_${if(best)"BEST_SCALE_DIAGNOSTIC" else "SCALE_1000"}_${System.currentTimeMillis()}.png")
                }finally{bmp.recycle()}
            }
            save(false);save(true)
        } catch(t:Throwable) {
            Log.e(TAG,"capture=$captureId visualTestFailed=${t.message}",t)
        } finally { lab.release();rgb.release();rgba.release() }
    }
}
