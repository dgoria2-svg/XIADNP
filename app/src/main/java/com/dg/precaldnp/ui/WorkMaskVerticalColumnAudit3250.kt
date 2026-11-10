package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Diagnostic ONLY: DebugPieceInHole's TOP/BOTTOM column idea, applied to
 * the already placed experimental FIL and the existing filtered RGB band.
 * The RGB selection depends on that pose: this is NOT an independent validation.
 * No edits to pose, metrics, FIL/OMA, manual BOX or Y/Z compensation.
 * One composite diagnostic PNG (OD + OI), no intermediate bitmaps exported.
 */
internal object WorkMaskVerticalColumnAudit3250 {
    private const val TAG = "WORKMATCH_Y_COLUMNS3250"

    private data class Column(
        val x:Float, val topFil:Float, val bottomFil:Float,
        val topRgb:Float, val bottomRgb:Float
    ) {
        val topDy get() = topRgb-topFil
        val bottomDy get() = bottomRgb-bottomFil
        val dy get() = (topDy+bottomDy)*.5f
        val disagreement get() = abs(topDy-bottomDy)
    }

    data class Eye(
        val side:String, val valid:Boolean, val reason:String,
        val columnsTested:Int, val pairs:Int, val used:List<ColumnPublic>,
        val xSpanFraction:Float, val dyPx:Float, val dyMm:Float,
        val topMedian:Float, val bottomMedian:Float,
        val disagreementMedian:Float, val beforeError:Float, val afterError:Float
    ) {
        fun json():JSONObject = JSONObject()
            .put("side",side).put("valid",valid).put("reason",reason)
            .put("columnsTested",columnsTested).put("pairs",pairs)
            .put("columnsUsed",used.size)
            .put("xSpanFraction",num(xSpanFraction))
            .put("dyPx",num(dyPx)).put("dyMm",num(dyMm))
            .put("topMedianPx",num(topMedian))
            .put("bottomMedianPx",num(bottomMedian))
            .put("topBottomDisagreementMedianPx",num(disagreementMedian))
            .put("beforeErrorPx",num(beforeError)).put("afterErrorPx",num(afterError))
    }

    data class ColumnPublic(
        val x:Float,val topFil:Float,val bottomFil:Float,
        val topRgb:Float,val bottomRgb:Float,val dy:Float
    )

    data class Report(val od:Eye,val oi:Eye,val imageName:String,val rgbCount:Int) {
        fun json():JSONObject=JSONObject()
            .put("source","EXISTING_POSE_DEPENDENT_RGB_BAND_ANATOMY_VETO")
            .put("auditOnly",true).put("image",imageName).put("selectedRgbPixels",rgbCount)
            .put("od",od.json()).put("oi",oi.json())
            .put("poseChanged",false).put("metricsChanged",false)
    }

    private fun num(v:Float):Any=if(v.isFinite())v.toDouble() else JSONObject.NULL
    private fun median(v:List<Float>):Float {
        if(v.isEmpty()) return Float.NaN
        val a=v.sorted()
        return if(a.size%2==0)(a[a.size/2-1]+a[a.size/2])*.5f else a[a.size/2]
    }

    private fun eye(
        side:String,fil:List<PointF>,edges:ByteArray,w:Int,h:Int,pxmm:Float
    ):Eye {
        val minX=fil.minOf {it.x}
        val maxX=fil.maxOf {it.x}
        val width=maxX-minX
        val start=ceil(max(1f,minX+width*.12f)).toInt()
        val end=floor(min((w-2).toFloat(),maxX-width*.12f)).toInt()
        val radius=1.5f*pxmm
        val pairs=ArrayList<Column>()
        var columnsTested=0

        if(start<=end) for(x in start..end step 3) {
            val ys=WorkMaskPrecalGeometry3250.intersections3250(fil,x.toFloat(),true)
            if(ys.size<2||ys.last()-ys.first()<8f*pxmm)continue
            columnsTested++
            fun hits(target:Float):List<Float> {
                val first=max(1,floor(target-radius).toInt())
                val last=min(h-2,ceil(target+radius).toInt())
                if(first>last)return emptyList()
                val list=ArrayList<Float>()
                for(y in first..last) {
                    var found=false
                    for(xx in max(0,x-1)..min(w-1,x+1)) {
                        if(edges[y*w+xx].toInt()!=0){found=true;break}
                    }
                    if(found)list.add(y.toFloat())
                }
                return list
            }
            val top=hits(ys.first())
            val bottom=hits(ys.last())
            var best:Column?=null
            var bestScore=Float.POSITIVE_INFINITY
            for(t in top)for(b in bottom) {
                if(b<=t)continue
                val c=Column(x.toFloat(),ys.first(),ys.last(),t,b)
                // Prioritize matching TOP and BOTTOM translation, not shape change.
                val score=c.disagreement+abs(c.dy)*.03f
                if(score<bestScore){best=c;bestScore=score}
            }
            if(best!=null)pairs.add(best)
        }

        val coherent=pairs.filter {it.disagreement<=max(1.5f,pxmm*.5f)}
        val provisional=median(coherent.map{it.dy})
        val robust=coherent.filter {
            provisional.isFinite()&&abs(it.dy-provisional)<=max(1.25f,pxmm*.35f)
        }
        val span=if(robust.size>=2&&width>0f)
            (robust.maxOf{it.x}-robust.minOf{it.x})/width else 0f
        val dy=median(robust.map{it.dy})
        val topMed=median(robust.map{it.topDy})
        val bottomMed=median(robust.map{it.bottomDy})
        val pairMed=median(robust.map{it.disagreement})
        val before=if(robust.isNotEmpty())
            robust.map{(abs(it.topDy)+abs(it.bottomDy))*.5f}.average().toFloat()
            else Float.NaN
        val after=if(robust.isNotEmpty()&&dy.isFinite())
            robust.map{(abs(it.topDy-dy)+abs(it.bottomDy-dy))*.5f}.average().toFloat()
            else Float.NaN
        val reason=when {
            robust.size<8->"NOT_ENOUGH_TOP_BOTTOM_COLUMNS"
            span<.30f->"INSUFFICIENT_HORIZONTAL_SPAN"
            !dy.isFinite()->"INVALID_DY"
            !after.isFinite()||after>before+1e-4f->"NO_RIGID_IMPROVEMENT"
            else->"DY_PROPOSAL_ONLY"
        }
        val ok=reason=="DY_PROPOSAL_ONLY"
        val used=robust.map {ColumnPublic(it.x,it.topFil,it.bottomFil,it.topRgb,it.bottomRgb,it.dy)}
        val result=Eye(side,ok,reason,columnsTested,pairs.size,used,span,
            if(ok)dy else Float.NaN,if(ok)dy/pxmm else Float.NaN,
            topMed,bottomMed,pairMed,before,after)
        Log.i(TAG,"side="+side+" valid="+ok+" reason="+reason+
            " columns="+robust.size+"/"+pairs.size+"/"+columnsTested+
            " spanX="+span+" dyPx="+result.dyPx+" dyMm="+result.dyMm+
            " topDyPx="+topMed+" bottomDyPx="+bottomMed+
            " topBottomErrorPx="+pairMed+" beforePx="+before+" afterPx="+after+
            " poseChanged=false scaleChanged=false rotationChanged=false")
        return result
    }

    fun run(
        ctx:Context,photoRoi:Bitmap,selectedRgb:ByteArray,
        filOd:List<PointF>,filOi:List<PointF>,
        pxmm:Float,imageName:String
    ):Report {
        val w=photoRoi.width
        val h=photoRoi.height
        require(w>4&&h>4&&selectedRgb.size==w*h)
        require(pxmm.isFinite()&&pxmm>0f)
        require(filOd.size>=16&&filOi.size>=16)
        val od=eye("OD",filOd,selectedRgb,w,h,pxmm)
        val oi=eye("OI",filOi,selectedRgb,w,h,pxmm)
        // Separate caption BELOW the photo; do not hide the upper rim or bridge.
        // Still only one combined PNG, and no transformation of the RGB itself.
        val footerHeight=102
        val bitmap=Bitmap.createBitmap(w,h+footerHeight,Bitmap.Config.ARGB_8888)
        try {
            val c=Canvas(bitmap)
            c.drawColor(Color.BLACK)
            c.drawBitmap(photoRoi,0f,0f,null)
            val green=Paint().apply {
                color=Color.argb(210,98,235,93)
                style=Paint.Style.STROKE
                strokeWidth=1f
            }
            for(i in selectedRgb.indices)if(selectedRgb[i].toInt()!=0)
                c.drawPoint((i%w).toFloat(),(i/w).toFloat(),green)
            fun filPath(poly:List<PointF>,dy:Float,color:Int,dashed:Boolean) {
                val path=Path().apply {
                    moveTo(poly.first().x,poly.first().y+dy)
                    for(i in 1 until poly.size)lineTo(poly[i].x,poly[i].y+dy)
                    close()
                }
                val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color=color;style=Paint.Style.STROKE;strokeWidth=2.5f
                    if(dashed)pathEffect=DashPathEffect(floatArrayOf(8f,6f),0f)
                }
                c.drawPath(path,paint)
            }
            val cyan=Color.rgb(0,218,255)
            val magenta=Color.rgb(255,63,176)
            filPath(filOd,0f,cyan,false)
            filPath(filOi,0f,cyan,false)
            for((e,p) in listOf(od to filOd,oi to filOi)) {
                if(e.valid)filPath(p,e.dyPx,magenta,true)
            }
            val panel=Paint().apply{color=Color.rgb(18,20,26)}
            c.drawRect(0f,h.toFloat(),w.toFloat(),(h+footerHeight).toFloat(),panel)
            val label=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=18f}
            c.drawText("Y AUDIT | green=RGB | cyan=current FIL | magenta=unapplied",8f,h+25f,label)
            for((i,e) in listOf(od,oi).withIndex()) {
                val ytext=if(e.valid)String.format(java.util.Locale.US,
                    "%+.2f px / %+.3f mm",e.dyPx,e.dyMm) else "NO ESTIMATE"
                c.drawText(e.side+": "+ytext+" | cols="+e.used.size+
                    " | "+e.reason,8f,h+51f+i*22f,label)
            }
            PrecalRigidRadialAudit3250.savePng(ctx,bitmap,imageName)
        } finally {
            bitmap.recycle()
        }
        val rgbCount=selectedRgb.count{it.toInt()!=0}
        Log.i(TAG,"singlePng="+imageName+" rgbSelected="+rgbCount+
            " sourceIsPoseDependent=true noIndependentValidation=true "+
            "noPoseOrMetricsMutation=true")
        return Report(od,oi,imageName,rgbCount)
    }
}
