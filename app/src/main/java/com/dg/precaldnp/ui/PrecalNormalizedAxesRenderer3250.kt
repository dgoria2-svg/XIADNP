package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.*
import android.net.Uri
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import kotlin.math.*

/** Exact normalized source and fitted FIL axes, before any facial registration. */
object PrecalNormalizedAxesRenderer3250 {
    fun saveFace3250(ctx:Context,binary:ByteArray,mask:ByteArray,w:Int,h:Int,
        od:com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250,
        oi:com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250,
        bridge:com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250,
        midlineXAt:(Float)->Float,lines:List<String>,
        stage3250:String = "FINAL", pivot3250:com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250? = null,
        target3250:com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250? = null) {
        val pixels=IntArray(w*h) { i -> when {
            binary[i].toInt()!=0&&mask[i].toInt()!=0->Color.GREEN
            mask[i].toInt()!=0->Color.CYAN
            binary[i].toInt()!=0->Color.WHITE
            else->Color.BLACK
        } }
        // createBitmap(IntArray, ...) puede devolver Bitmap immutable; Canvas exige mutable.
        val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        out.setPixels(pixels,0,w,0,0,w,h)
        try {
            val canvas=Canvas(out);val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.YELLOW;strokeWidth=1.5f}
            canvas.drawLine(od.x3250,od.y3250,oi.x3250,oi.y3250,paint)
            paint.color=Color.BLUE
            for(y in 0 until h-1)canvas.drawLine(midlineXAt(y.toFloat()),y.toFloat(),midlineXAt(y+1f),y+1f,paint)
            // Referencias geometricas de posicion: pivote pupilar, target y puente estimado.
            paint.style=Paint.Style.STROKE
            pivot3250?.let {
                paint.color=Color.RED
                canvas.drawCircle(it.x3250,it.y3250,7f,paint)
            }
            target3250?.let {
                paint.color=Color.rgb(255,165,0)
                canvas.drawCircle(it.x3250,it.y3250,8f,paint)
            }
            paint.color=Color.MAGENTA
            canvas.drawCircle(bridge.x3250,bridge.y3250,7f,paint)
            PrecalRigidRadialAudit3250.savePanel(ctx,out,
                "PRECAL_NORMALIZED_FACE_${stage3250}_${System.currentTimeMillis()}.png",lines)
        }finally{out.recycle()}
    }
    fun save3250(ctx:Context,prior:PrecalFrontalPrior3250) {
        val source=ctx.contentResolver.openInputStream(Uri.parse(prior.binaryUri3250))?.use{
            checkNotNull(BitmapFactory.decodeStream(it))}?:return
        val out=source.copy(Bitmap.Config.ARGB_8888,true)
        try {
            val canvas=Canvas(out)
            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeWidth=2f;style=Paint.Style.STROKE;color=Color.MAGENTA}
            for((label,fit) in listOf("OI interno" to prior.left3250,"OD interno" to prior.right3250)) {
                val co=cos(fit.angleRad3250);val si=sin(fit.angleRad3250)
                val path=Path()
                prior.template3250.forEachIndexed { i,p ->
                    val x=p.x3250*(if(fit.mirrored3250)-1 else 1)
                    val xx=fit.center3250.x3250+co*x-si*p.y3250;val yy=fit.center3250.y3250+si*x+co*p.y3250
                    if(i==0)path.moveTo(xx,yy)else path.lineTo(xx,yy)
                }
                path.close();paint.color=Color.MAGENTA;canvas.drawPath(path,paint)
                val half=prior.template3250.maxOf{abs(it.x3250)}
                paint.color=Color.GREEN
                canvas.drawLine(fit.center3250.x3250-half*co,fit.center3250.y3250-half*si,
                    fit.center3250.x3250+half*co,fit.center3250.y3250+half*si,paint)
                paint.style=Paint.Style.FILL;paint.textSize=18f
                canvas.drawText("$label 0–180: %.2f°".format(java.util.Locale.US,fit.angleRad3250*180/PI),
                    max(4f,fit.center3250.x3250-half),max(20f,fit.center3250.y3250-half),paint)
                paint.style=Paint.Style.STROKE
            }
            prior.bridgeCenter3250?.let { b ->
                paint.color=Color.CYAN;canvas.drawLine(b.x3250,0f,b.x3250,out.height.toFloat(),paint)
                paint.style=Paint.Style.FILL;paint.textSize=20f
                canvas.drawText("Puente %.2f mm; normalización %.2f°".format(java.util.Locale.US,
                    prior.bridgeGapMm3250,prior.normalizationRollRad3250*180/PI),8f,out.height-12f,paint)
            }
            PrecalRigidRadialAudit3250.savePng(ctx,out,"PRECAL_FIL_AXES_${System.currentTimeMillis()}.png")
        }finally{source.recycle();out.recycle()}
    }
}
