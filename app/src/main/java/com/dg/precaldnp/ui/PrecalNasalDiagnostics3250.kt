package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.provider.MediaStore
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Exactly THREE requested Precal diagnostics:
 * 1) original Precal binary with its rigidly placed FILs
 * 2) cropped/filtered Precal search mask
 * 3) zoomed observed nasal 3mm paired-edge spans with numeric thicknesses
 *
 * Never contributes to any detector, FIL transform, scale or metric decision.
 */
internal object PrecalNasalDiagnostics3250 {
    private const val PREFIX3250="PRECAL_NASAL_CURVAS"
    private fun bitmap3250(b3250:ByteArray,w3250:Int,h3250:Int):Bitmap {
        require(b3250.size==w3250*h3250)
        val rgb3250=IntArray(b3250.size){if(b3250[it].toInt()!=0)Color.WHITE else Color.BLACK}
        return Bitmap.createBitmap(rgb3250,w3250,h3250,Bitmap.Config.ARGB_8888)
    }
    private fun save3250(ctx3250:Context,bmp3250:Bitmap,name3250:String):Uri {
        val res3250=ctx3250.contentResolver
        val values3250=ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,name3250)
            put(MediaStore.Images.Media.MIME_TYPE,"image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/medirDNP")
            put(MediaStore.Images.Media.IS_PENDING,1)
        }
        val uri3250=checkNotNull(res3250.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values3250))
        try {
            checkNotNull(res3250.openOutputStream(uri3250)).use {
                check(bmp3250.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            res3250.update(uri3250,ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING,0)
            },null,null)
            return uri3250
        } catch(t3250:Throwable) {
            res3250.delete(uri3250,null,null)
            throw t3250
        }
    }

    private fun fil3250(c3250:Canvas,
        polys3250:List<List<PrecalNasalThickness3250.Point3250>>,
        scale3250:Float,x0:Float,y0:Float) {
        val paint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color=Color.YELLOW;style=Paint.Style.STROKE;strokeWidth=2f
        }
        for(poly3250 in polys3250) {
            if(poly3250.size<3)continue
            val path3250=Path()
            poly3250.forEachIndexed {i3250,pt3250 ->
                val x3250=x0+pt3250.x3250*scale3250
                val y3250=y0+pt3250.y3250*scale3250
                if(i3250==0)path3250.moveTo(x3250,y3250)
                else path3250.lineTo(x3250,y3250)
            }
            path3250.close()
            c3250.drawPath(path3250,paint3250)
        }
    }

    private fun caption3250(c3250:Canvas,label3250:String,x3250:Float,y3250:Float,
                            color3250:Int=Color.WHITE,size3250:Float=18f) {
        c3250.drawText(label3250,x3250,y3250,Paint(Paint.ANTI_ALIAS_FLAG).apply{
            color=color3250;textSize=size3250;style=Paint.Style.FILL
        })
    }

    fun saveThree3250(
        ctx3250:Context,raw3250:ByteArray,clean3250:ByteArray,
        w3250:Int,h3250:Int,ppm3250:Float,
        fils3250:List<List<PrecalNasalThickness3250.Point3250>>,
        measured3250:PrecalNasalThickness3250.Estimate3250,
        physical3250:PrecalPhysicalBridge3250.Result3250?=null
    ):List<Uri> {
        require(fils3250.size==2&&raw3250.size==w3250*h3250&&
            clean3250.size==w3250*h3250)
        val stamp3250=System.currentTimeMillis()
        val rawBmp3250=bitmap3250(raw3250,w3250,h3250)
        val cleanedBmp3250=bitmap3250(clean3250,w3250,h3250)
        val results3250=ArrayList<Uri>(3)
        try {
            val panelH3250=h3250+75
            val first3250=Bitmap.createBitmap(w3250,panelH3250,Bitmap.Config.ARGB_8888)
            try {
                val c3250=Canvas(first3250)
                c3250.drawColor(Color.BLACK)
                c3250.drawBitmap(rawBmp3250,0f,75f,null)
                fil3250(c3250,fils3250,1f,0f,75f)
                caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_original_title),8f,27f)
                caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_original_source),
                    8f,54f,Color.LTGRAY,14f)
                results3250.add(save3250(ctx3250,first3250,
                    "${PREFIX3250}_01_FIL_EN_PRECAL_${stamp3250}.png"))
            } finally {first3250.recycle()}
            val second3250=Bitmap.createBitmap(w3250,panelH3250,Bitmap.Config.ARGB_8888)
            try {
                val c3250=Canvas(second3250)
                c3250.drawColor(Color.BLACK)
                c3250.drawBitmap(cleanedBmp3250,0f,75f,null)
                caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_mask_title),8f,27f)
                caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_mask_detail),8f,54f,Color.LTGRAY,14f)
                results3250.add(save3250(ctx3250,second3250,
                    "${PREFIX3250}_02_MASCARA_RECORTADA_${stamp3250}.png"))
            } finally {second3250.recycle()}

            val leftTip3250=fils3250[0].maxBy {it.x3250}
            val rightTip3250=fils3250[1].minBy {it.x3250}
            val searchMarginMm3250=if(physical3250!=null)
                physical3250.filBridgeMm3250*.5f else 6f
            val xMin3250=max(0f,min(leftTip3250.x3250,rightTip3250.x3250)-
                searchMarginMm3250*ppm3250)
            val xMax3250=min(w3250.toFloat(),
                max(leftTip3250.x3250,rightTip3250.x3250)+
                    searchMarginMm3250*ppm3250)
            val yMin3250=if(physical3250!=null)0f else
                max(0f,min(leftTip3250.y3250,rightTip3250.y3250)-4f*ppm3250)
            val yMax3250=if(physical3250!=null)h3250.toFloat() else
                min(h3250.toFloat(),
                    max(leftTip3250.y3250,rightTip3250.y3250)+4f*ppm3250)
            val thirdW3250=max(840,w3250)
            val thirdH3250=if(physical3250!=null)700 else 590
            val third3250=Bitmap.createBitmap(thirdW3250,thirdH3250,Bitmap.Config.ARGB_8888)
            try {
                val c3250=Canvas(third3250)
                c3250.drawColor(Color.BLACK)
                caption3250(c3250,if(physical3250!=null)
                    ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_physical_title)
                    else ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_legacy_title),12f,27f)
                caption3250(c3250,if(physical3250!=null)
                    ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_legend)
                    else ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_legacy_subtitle),
                    12f,54f,Color.LTGRAY,15f)
                val src3250=Rect(xMin3250.toInt(),yMin3250.toInt(),
                    xMax3250.toInt().coerceAtLeast(xMin3250.toInt()+1),
                    yMax3250.toInt().coerceAtLeast(yMin3250.toInt()+1))
                val k3250=min((thirdW3250-24f)/src3250.width(),
                    (thirdH3250-225f)/src3250.height())
                val left3250=(thirdW3250-src3250.width()*k3250)*.5f
                val top3250=72f
                fun px3250(x3250:Float)=left3250+(x3250-src3250.left)*k3250
                fun py3250(y3250:Float)=top3250+(y3250-src3250.top)*k3250
                c3250.drawBitmap(rawBmp3250,src3250,
                    RectF(left3250,top3250,left3250+src3250.width()*k3250,
                        top3250+src3250.height()*k3250),
                    Paint().apply{isFilterBitmap=false})
                if(physical3250==null) {
                    fil3250(c3250,fils3250,k3250,
                        left3250-src3250.left*k3250,top3250-src3250.top*k3250)
                } else {
                    val projectionPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                        color=Color.YELLOW;strokeWidth=1.4f;alpha=160
                    }
                    for(x3250 in listOf(physical3250.left3250.originXPx3250,
                                      physical3250.right3250.originXPx3250)) {
                        c3250.drawLine(px3250(x3250),top3250,px3250(x3250),
                            top3250+src3250.height()*k3250,projectionPaint3250)
                    }
                }
                val innerPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=Color.CYAN;strokeWidth=2f
                }
                val outerPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=Color.MAGENTA;strokeWidth=2f
                }
                val spanPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=Color.GREEN;strokeWidth=2f
                }
                if(physical3250==null) {
                for(side3250 in listOf(measured3250.left3250,measured3250.right3250)) {
                    val ordered3250=side3250.pairs3250.sortedBy{it.yPx3250}
                    val accepted3250=side3250.accepted3250
                    val line3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style=Paint.Style.STROKE
                        strokeWidth=2.7f
                    }
                    // Draw two visibly CURVED, paired nasal boundary traces.
                    // RED bars are rejected candidates; green are measurements.
                    spanPaint3250.color=if(accepted3250)Color.GREEN else Color.RED
                    val innerPath3250=Path()
                    val outerPath3250=Path()
                    ordered3250.forEachIndexed{i3250,pair3250->
                        val yy3250=py3250(pair3250.yPx3250)
                        val inner3250=px3250(pair3250.innerXPx3250)
                        val outer3250=px3250(pair3250.outerXPx3250)
                        c3250.drawLine(inner3250,yy3250,outer3250,yy3250,spanPaint3250)
                        if(i3250==0) {
                            innerPath3250.moveTo(inner3250,yy3250)
                            outerPath3250.moveTo(outer3250,yy3250)
                        } else {
                            innerPath3250.lineTo(inner3250,yy3250)
                            outerPath3250.lineTo(outer3250,yy3250)
                        }
                        c3250.drawCircle(inner3250,yy3250,2.8f,innerPaint3250)
                        c3250.drawCircle(outer3250,yy3250,2.8f,outerPaint3250)
                        // Horizontal proof: actual consecutive BLACK after
                        // last white, in the direction of the bridge.
                        val towardBridge3250=if(side3250===measured3250.left3250)1f else -1f
                        val endDark3250=px3250(pair3250.outerXPx3250+
                            towardBridge3250*pair3250.blackAfterMm3250*ppm3250)
                        val darkPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color=if(pair3250.blackEnough3250)Color.rgb(90,255,120)
                                else Color.RED
                            strokeWidth=1.5f
                        }
                        c3250.drawLine(outer3250,yy3250+4f,endDark3250,yy3250+4f,
                            darkPaint3250)
                    }
                    line3250.color=Color.CYAN
                    c3250.drawPath(innerPath3250,line3250)
                    line3250.color=Color.MAGENTA
                    c3250.drawPath(outerPath3250,line3250)
                }
                fun mm3250(value3250:Float)=
                    if(value3250.isFinite())String.format(ctx3250.resources.configuration.locales[0],
                        "%.3f",value3250)else ctx3250.getString(com.dg.precaldnp.R.string.results_value_unverified)
                val l3250=measured3250.left3250
                val r3250=measured3250.right3250
                caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_legacy_wall_fmt,
                    ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_left),
                    mm3250(l3250.thicknessMm3250),l3250.supportRows3250,l3250.testedRows3250,
                    ctx3250.getString(if(l3250.accepted3250)com.dg.precaldnp.R.string.precal_diag_accepted
                        else com.dg.precaldnp.R.string.precal_diag_rejected)),
                    12f,thirdH3250-136f,Color.CYAN,16f)
                caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_technical_details),
                    12f,thirdH3250-111f,Color.LTGRAY,14f)
                caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_legacy_wall_fmt,
                    ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_right),
                    mm3250(r3250.thicknessMm3250),r3250.supportRows3250,r3250.testedRows3250,
                    ctx3250.getString(if(r3250.accepted3250)com.dg.precaldnp.R.string.precal_diag_accepted
                        else com.dg.precaldnp.R.string.precal_diag_rejected)),
                    12f,thirdH3250-85f,Color.MAGENTA,16f)
                caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_technical_details),
                    12f,thirdH3250-60f,Color.LTGRAY,14f)
                caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_legacy_fil_fmt,
                    mm3250(measured3250.bridgePrecalMm3250)),
                    12f,thirdH3250-35f,Color.WHITE,14f)
                caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_legacy_correction_fmt,
                    mm3250(measured3250.correctionMm3250)),
                    12f,thirdH3250-15f,Color.WHITE,14f)
                } else {
                    val physicalSpans3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                        color=Color.GREEN;strokeWidth=2f
                    }
                    val physicalInner3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                        color=Color.CYAN;strokeWidth=2.5f
                    }
                    val physicalOuter3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                        color=Color.MAGENTA;strokeWidth=2.5f
                    }
                    for(side3250 in listOf(physical3250.left3250,physical3250.right3250)) {
                        for(p3250 in side3250.observed3250) {
                            val yy3250=py3250(p3250.yPx3250.toFloat())
                            val inner3250=px3250(p3250.innerXPx3250.toFloat())
                            val outer3250=px3250(p3250.outerXPx3250.toFloat())
                            c3250.drawLine(inner3250,yy3250,outer3250,yy3250,physicalSpans3250)
                            c3250.drawCircle(inner3250,yy3250,2f,physicalInner3250)
                            c3250.drawCircle(outer3250,yy3250,2f,physicalOuter3250)
                        }
                    }
                    // Draw only measured SAME-Y internal-wall gap. No path
                    // interpolation across missing or nonmatching rows.
                    val gapY3250=physical3250.minInternalAtYPx3250
                    val ll3250=physical3250.left3250.observed3250
                        .firstOrNull{it.yPx3250==gapY3250}
                    val rr3250=physical3250.right3250.observed3250
                        .firstOrNull{it.yPx3250==gapY3250}
                    if(ll3250!=null&&rr3250!=null) {
                        val actualGap3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                            color=Color.rgb(255,165,0);strokeWidth=3.5f
                        }
                        c3250.drawLine(px3250(ll3250.innerXPx3250.toFloat()),
                            py3250(gapY3250.toFloat()),
                            px3250(rr3250.innerXPx3250.toFloat()),
                            py3250(gapY3250.toFloat()),actualGap3250)
                    }
                    fun format3250(v3250:Float)=
                        if(v3250.isFinite())String.format(ctx3250.resources.configuration.locales[0],
                            "%.3f",v3250)else "NO VERIFICADO"
                    caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_optical_fil_fmt,
                        format3250(physical3250.filBridgeMm3250)),
                        12f,thirdH3250-167f,Color.WHITE,15f)
                    caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_internal_min_fmt,
                        format3250(physical3250.minInternalWallsMm3250),physical3250.minInternalAtYPx3250),
                        12f,thirdH3250-144f,Color.rgb(255,190,60),15f)
                    caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_free_min_fmt,
                        format3250(physical3250.minNasalFreeMm3250)),
                        12f,thirdH3250-121f,Color.LTGRAY,15f)
                    caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_physical_wall_fmt,
                        ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_left),
                        format3250(physical3250.left3250.thicknessMm3250),
                        physical3250.left3250.supportRows3250,
                        format3250(physical3250.left3250.correctionMm3250)),
                        12f,thirdH3250-98f,Color.CYAN,15f)
                    caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_physical_wall_fmt,
                        ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_right),
                        format3250(physical3250.right3250.thicknessMm3250),
                        physical3250.right3250.supportRows3250,
                        format3250(physical3250.right3250.correctionMm3250)),
                        12f,thirdH3250-75f,Color.MAGENTA,15f)
                    caption3250(c3250,ctx3250.getString(com.dg.precaldnp.R.string.precal_diag_diff_fmt,
                        format3250(physical3250.filMinusInternalMm3250),
                        format3250(physical3250.proposedCorrectionMm3250)),
                        12f,thirdH3250-52f,Color.WHITE,15f)
                    val nominal3250=physical3250.minInternalWallsMm3250
                        .takeIf{it.isFinite()}?.let{it.roundToInt()}
                    val oma3250=physical3250.physicalOmaBridgeMm3250
                    caption3250(c3250,ctx3250.getString(
                        com.dg.precaldnp.R.string.precal_audit_bridges_fmt,
                        nominal3250?.toString() ?: ctx3250.getString(com.dg.precaldnp.R.string.results_value_unverified),
                        if(oma3250.isFinite())String.format(
                            ctx3250.resources.configuration.locales[0],"%.1f",oma3250)
                        else ctx3250.getString(com.dg.precaldnp.R.string.results_value_unverified),
                         ctx3250.getString(if(physical3250.bilateral3250)
                             com.dg.precaldnp.R.string.precal_diag_accepted
                         else com.dg.precaldnp.R.string.precal_diag_rejected)),
                        12f,thirdH3250-27f,Color.WHITE,15f)
                }
                results3250.add(save3250(ctx3250,third3250,
                    "${PREFIX3250}_03_PUENTE_FISICO_${stamp3250}.png"))
            } finally {third3250.recycle()}
        } finally {
            rawBmp3250.recycle()
            cleanedBmp3250.recycle()
        }
        return results3250
    }
}
