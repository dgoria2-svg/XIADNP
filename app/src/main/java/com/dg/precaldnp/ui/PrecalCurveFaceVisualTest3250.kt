package com.dg.precaldnp.ui

import android.content.Context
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
 * DEBUG-ONLY, observational: compare the REAL Precal/FIL projected curves with
 * Face binary and RGB-Lab contrast. The optional scale sweep is diagnostic ONLY.
 * Does not change projection, fitted pose, official edge, polylines or measurements.
 * Precal shape is fixed; no symmetric construction or filling missing Face pixels.
 */
object PrecalCurveFaceVisualTest3250 {
    private const val TAG = "PRECAL_CURVE_FACE_TEST3250"
    private val scaleCandidates = (90..110).map { it / 100f }.toFloatArray()
    private const val binaryRadius = 2
    private const val labMinDelta = 14f

    private data class Report(
        val label:String, val scale:Float, val hits:Int, val chroma:Int,
        val n:Int, val binaryPct:Float, val labOnlyPct:Float,
        val combinedPct:Float
    )

    fun run(
        ctx:Context, photo:Bitmap, roi:Rect, binary:ByteArray,
        w:Int, h:Int, od:List<PointF>?, oi:List<PointF>?,
        pupilOd:PointF, pupilOi:PointF, captureId:String
    ) {
        if (od.isNullOrEmpty() || oi.isNullOrEmpty() ||
            w<=0 || h<=0 || binary.size!=w*h ||
            roi.left<0 || roi.top<0 ||
            roi.right>photo.width || roi.bottom>photo.height) {
            Log.w(TAG,"capture=$captureId skipped=missing_curve_or_geometry")
            return
        }
        val rgba=Mat();val rgb=Mat();val lab=Mat()
        try {
            Utils.bitmapToMat(photo,rgba)
            Imgproc.cvtColor(rgba,rgb,Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgb,lab,Imgproc.COLOR_RGB2Lab)
            val labData=ByteArray(photo.width*photo.height*3)
            lab.get(0,0,labData)

            fun labAt(x:Int,y:Int):IntArray? {
                if(x !in 0 until photo.width || y !in 0 until photo.height)return null
                val i=(y*photo.width+x)*3
                return intArrayOf(labData[i].toInt() and 255,
                    labData[i+1].toInt() and 255,labData[i+2].toInt() and 255)
            }
            fun pointAt(points:List<PointF>,i:Int,center:PointF,s:Float):PointF {
                val p=points[i]
                return PointF(center.x+(p.x-center.x)*s,center.y+(p.y-center.y)*s)
            }
            fun status(points:List<PointF>,i:Int,center:PointF,s:Float):Int {
                val p=pointAt(points,i,center,s)
                val x=p.x.roundToInt();val y=p.y.roundToInt()
                if(x !in 0 until w||y !in 0 until h)return 0
                var binaryHit=false
                for(dy in -binaryRadius..binaryRadius)for(dx in -binaryRadius..binaryRadius) {
                    if(dx*dx+dy*dy>binaryRadius*binaryRadius)continue
                    val xx=x+dx;val yy=y+dy
                    if(xx in 0 until w && yy in 0 until h &&
                        binary[yy*w+xx].toInt()!=0)binaryHit=true
                }
                if(binaryHit)return 2
                // Opposite points across the contour normal: weak LAB boundary
                // can exist even where official binary has no detected edge.
                val before=pointAt(points,(i+points.size-2)%points.size,center,s)
                val after=pointAt(points,(i+2)%points.size,center,s)
                val tx=after.x-before.x;val ty=after.y-before.y
                val len=hypot(tx,ty)
                if(len<.001f)return 0
                val nx=-ty/len;val ny=tx/len
                val a=labAt((p.x+nx*3f+roi.left).roundToInt(),
                    (p.y+ny*3f+roi.top).roundToInt())?:return 0
                val b=labAt((p.x-nx*3f+roi.left).roundToInt(),
                    (p.y-ny*3f+roi.top).roundToInt())?:return 0
                val delta=sqrt((a[0]-b[0]).toFloat().pow(2)+
                    1.5f*(a[1]-b[1]).toFloat().pow(2)+
                    1.5f*(a[2]-b[2]).toFloat().pow(2))
                return if(delta>=labMinDelta)1 else 0
            }
            fun evaluate(label:String,points:List<PointF>,center:PointF,s:Float):Report {
                var bin=0;var chroma=0;var valid=0
                for(i in points.indices) {
                    val p=pointAt(points,i,center,s)
                    if(p.x !in 0f..(w-1).toFloat() ||
                       p.y !in 0f..(h-1).toFloat())continue
                    valid++
                    when(status(points,i,center,s)){2->bin++;1->chroma++}
                }
                val den=valid.coerceAtLeast(1).toFloat()
                return Report(label,s,bin,chroma,valid,100f*bin/den,
                    100f*chroma/den,100f*(bin+chroma)/den)
            }
            val curves=listOf(Triple("OD",od,pupilOd),Triple("OI",oi,pupilOi))
            val reports=curves.associate { (name,points,pupil) ->
                name to scaleCandidates.map { evaluate(name,points,pupil,it) }
            }
            for ((name,all) in reports) {
                val best=all.maxWithOrNull(compareBy<Report>({it.combinedPct},{it.binaryPct}))!!
                val base=all.first { it.scale==1f }
                for (r in all) Log.i(TAG,
                    "capture=$captureId eye=$name scale=${r.scale} " +
                    "observedBinaryPct=${r.binaryPct} labOnlyCandidatePct=${r.labOnlyPct} " +
                    "combinedCandidatePct=${r.combinedPct} samples=${r.n} " +
                    "bestDiagnostic=${r.scale==best.scale} baseline=${r.scale==1f} " +
                    "measurementsChanged=false")
                Log.i(TAG,"capture=$captureId eye=$name baselineBinary=${base.binaryPct} " +
                    "bestScale=${best.scale} bestBinary=${best.binaryPct} " +
                    "bestLabOnly=${best.labOnlyPct} scaleDiagnosticOnly=true")
            }
            fun saveOverlay(useBest:Boolean) {
                val bmp=photo.copy(Bitmap.Config.ARGB_8888,true)
                try {
                    val canvas=Canvas(bmp)
                    val dot=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style=Paint.Style.FILL
                        strokeWidth=2f
                    }
                    val line=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style=Paint.Style.STROKE
                        color=Color.YELLOW
                        strokeWidth=1.2f
                    }
                    val text=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color=Color.WHITE;textSize=22f
                    }
                    curves.forEach { (name,points,pupil) ->
                        val scores=reports[name]!!
                        val selected=if(useBest)
                            scores.maxWithOrNull(compareBy<Report>({it.combinedPct},{it.binaryPct}))!!
                            else scores.first{it.scale==1f}
                        val s=selected.scale
                        for(i in points.indices) {
                            val p=pointAt(points,i,pupil,s)
                            dot.color=when(status(points,i,pupil,s)) {
                                2->Color.GREEN // binary observed
                                1->Color.CYAN  // LAB-only candidate, NOT confirmed
                                else->Color.rgb(255,160,40) // projected only
                            }
                            canvas.drawCircle(p.x+roi.left,p.y+roi.top,1.8f,dot)
                        }
                        val anchor=pointAt(points,0,pupil,s)
                        canvas.drawText("$name s=$s BIN=${"%.1f".format(selected.binaryPct)}% " +
                            "LAB?=${"%.1f".format(selected.labOnlyPct)}%",
                            anchor.x+roi.left,anchor.y+roi.top-12f,text)
                    }
                    PrecalRigidRadialAudit3250.savePng(ctx,bmp,
                        "FACE_PRECAL_CURVE_${if(useBest)"BEST_SCALE_DIAGNOSTIC" else "SCALE_1000"}_${System.currentTimeMillis()}.png")
                }finally { bmp.recycle() }
            }
            saveOverlay(false)
            saveOverlay(true)
        }catch(t:Throwable){
            Log.e(TAG,"capture=$captureId visualTestFailed=${t.message}",t)
        }finally{
            lab.release();rgb.release();rgba.release()
        }
    }
}
