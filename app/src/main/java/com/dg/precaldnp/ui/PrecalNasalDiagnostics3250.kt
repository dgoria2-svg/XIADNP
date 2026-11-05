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

/**
 * Exactly THREE requested Precal diagnostics:
 * 1) original Precal binary with its rigidly placed FILs
 * 2) cropped/filtered Precal search mask
 * 3) zoomed observed nasal 3mm paired-edge spans with numeric thicknesses
 *
 * Never contributes to any detector, FIL transform, scale or metric decision.
 */
internal object PrecalNasalDiagnostics3250 {
    private const val PREFIX3250="PRECAL_3MM"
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
        measured3250:PrecalNasalThickness3250.Estimate3250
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
                caption3250(c3250,"PRECAL ORIGINAL + FIL UBICADO",8f,27f)
                caption3250(c3250,"Fuente: binario frontal, sin transformar el FIL",
                    8f,54f,Color.LTGRAY,14f)
                results3250.add(save3250(ctx3250,first3250,
                    "${PREFIX3250}_01_FIL_EN_PRECAL_${stamp3250}.png"))
            } finally {first3250.recycle()}
            val second3250=Bitmap.createBitmap(w3250,panelH3250,Bitmap.Config.ARGB_8888)
            try {
                val c3250=Canvas(second3250)
                c3250.drawColor(Color.BLACK)
                c3250.drawBitmap(cleanedBmp3250,0f,75f,null)
                caption3250(c3250,"PRECAL MASCARA RECORTADA",8f,27f)
                caption3250(c3250,"180 x 80 mm; veto de marco y cruces",8f,54f,Color.LTGRAY,14f)
                results3250.add(save3250(ctx3250,second3250,
                    "${PREFIX3250}_02_MASCARA_RECORTADA_${stamp3250}.png"))
            } finally {second3250.recycle()}

            val leftTip3250=fils3250[0].maxBy {it.x3250}
            val rightTip3250=fils3250[1].minBy {it.x3250}
            val xMin3250=max(0f,min(leftTip3250.x3250,rightTip3250.x3250)-6f*ppm3250)
            val xMax3250=min(w3250.toFloat(),
                max(leftTip3250.x3250,rightTip3250.x3250)+6f*ppm3250)
            val yMin3250=max(0f,min(leftTip3250.y3250,rightTip3250.y3250)-4f*ppm3250)
            val yMax3250=min(h3250.toFloat(),
                max(leftTip3250.y3250,rightTip3250.y3250)+4f*ppm3250)
            val thirdW3250=max(840,w3250)
            val thirdH3250=520
            val third3250=Bitmap.createBitmap(thirdW3250,thirdH3250,Bitmap.Config.ARGB_8888)
            try {
                val c3250=Canvas(third3250)
                c3250.drawColor(Color.BLACK)
                caption3250(c3250,"PRECAL ESPESOR NASAL / PARES 3 mm Y",12f,27f)
                caption3250(c3250,"Cian=interno | Magenta=externo | Verde=espesor | Amarillo=FIL",
                    12f,54f,Color.LTGRAY,15f)
                val src3250=Rect(xMin3250.toInt(),yMin3250.toInt(),
                    xMax3250.toInt().coerceAtLeast(xMin3250.toInt()+1),
                    yMax3250.toInt().coerceAtLeast(yMin3250.toInt()+1))
                val k3250=min((thirdW3250-24f)/src3250.width(),
                    (thirdH3250-185f)/src3250.height())
                val left3250=(thirdW3250-src3250.width()*k3250)*.5f
                val top3250=72f
                fun px3250(x3250:Float)=left3250+(x3250-src3250.left)*k3250
                fun py3250(y3250:Float)=top3250+(y3250-src3250.top)*k3250
                c3250.drawBitmap(rawBmp3250,src3250,
                    RectF(left3250,top3250,left3250+src3250.width()*k3250,
                        top3250+src3250.height()*k3250),
                    Paint().apply{isFilterBitmap=false})
                fil3250(c3250,fils3250,k3250,
                    left3250-src3250.left*k3250,top3250-src3250.top*k3250)
                val innerPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=Color.CYAN;strokeWidth=2f
                }
                val outerPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=Color.MAGENTA;strokeWidth=2f
                }
                val spanPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=Color.GREEN;strokeWidth=2f
                }
                for(side3250 in listOf(measured3250.left3250,measured3250.right3250)) {
                    for(pair3250 in side3250.pairs3250) {
                        val yy3250=py3250(pair3250.yPx3250)
                        val x13250=px3250(pair3250.innerXPx3250)
                        val x43250=px3250(pair3250.outerXPx3250)
                        c3250.drawLine(x13250,yy3250,x43250,yy3250,spanPaint3250)
                        c3250.drawCircle(x13250,yy3250,2.8f,innerPaint3250)
                        c3250.drawCircle(x43250,yy3250,2.8f,outerPaint3250)
                    }
                }
                fun mm3250(value3250:Float)=
                    if(value3250.isFinite())String.format(java.util.Locale.US,
                        "%.3f",value3250)else "NO VERIFICADO"
                caption3250(c3250,"Aro izquierdo: ${mm3250(measured3250.left3250.thicknessMm3250)} mm " +
                    "(${measured3250.left3250.supportRows3250}/${measured3250.left3250.testedRows3250})",
                    12f,thirdH3250-72f,Color.CYAN,17f)
                caption3250(c3250,"Aro derecho: ${mm3250(measured3250.right3250.thicknessMm3250)} mm " +
                    "(${measured3250.right3250.supportRows3250}/${measured3250.right3250.testedRows3250})",
                    12f,thirdH3250-48f,Color.MAGENTA,17f)
                caption3250(c3250,"Puente Precal: ${mm3250(measured3250.bridgePrecalMm3250)} mm | " +
                    "Correccion: ${mm3250(measured3250.correctionMm3250)} mm",
                    12f,thirdH3250-24f,Color.WHITE,16f)
                results3250.add(save3250(ctx3250,third3250,
                    "${PREFIX3250}_03_PARES_NASALES_${stamp3250}.png"))
            } finally {third3250.recycle()}
        } finally {
            rawBmp3250.recycle()
            cleanedBmp3250.recycle()
        }
        return results3250
    }
}
