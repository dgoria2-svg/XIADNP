package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.provider.MediaStore
import android.util.Log
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.vision.DnpRgbHvScoreIdentifier3250
import com.dg.precaldnp.vision.PrecalFrontProjection3250
import kotlin.math.cos
import kotlin.math.sin

/** Nominal control and ONE bilateral fit; its registered fit mask guides subsequent real-image evidence. */
object PrecalFrontGuessRenderer3250 {
    fun save3250(ctx3250: Context,still3250: Bitmap,roi3250: Rect,prior3250: PrecalFrontalPrior3250,
        od3250: Point3250,oi3250: Point3250,guess3250: Float,
        faceDepth3250: com.dg.precaldnp.vision.FaceDepthAudit3250? = null,
        poseRadialVeto3250: ByteArray? = null,
        onRegistered3250:(com.dg.precaldnp.vision.PrecalGuidedEvidence3250.Frame3250)->Unit = {}): String? = runCatching {
        require(prior3250.width3250>0 && prior3250.height3250>0 &&
            prior3250.filScaleY3250.isFinite() && prior3250.filScaleY3250>0)
        val transform3250=checkNotNull(PrecalFrontProjection3250.build3250(prior3250.crossLeft3250 ?: prior3250.left3250.center3250,
            prior3250.crossRight3250 ?: prior3250.right3250.center3250,prior3250.pxPerMm3250,od3250,oi3250,guess3250))
        val source3250=ctx3250.contentResolver.openInputStream(android.net.Uri.parse(prior3250.binaryUri3250))
            ?.use { checkNotNull(BitmapFactory.decodeStream(it)) } ?: error("precal_front_file_missing")
        try {
            require(source3250.width==prior3250.width3250 && source3250.height==prior3250.height3250)
            val raw3250=DnpRgbHvScoreIdentifier3250.build3250(ctx3250,still3250,roi3250,"PRECAL_FRONT_GUESS")
            val w3250=raw3250.width3250;val h3250=raw3250.height3250
            runCatching {
                PrecalRigidRadialAudit3250.save3250(ctx3250,raw3250.identifiedEdgeU83250,
                    w3250,h3250,source3250,prior3250,od3250,oi3250,guess3250,roi3250,faceDepth3250,
                    poseRadialVeto3250,onRegistered3250,
                    saveDiagnosticImages3250=false)
            }.onFailure { Log.w("PRECAL_BILATERAL3250","registered=false reason=${it.message}",it) }

            // The nominal GUESS PNG is a retired comparison aid. V10 still
            // receives the registered Frame through onRegistered3250 above.
            // Do not allocate or save another oversized image every capture.
            return@runCatching null

            @Suppress("UNREACHABLE_CODE")
            val pixels3250=IntArray(w3250*h3250) { if(raw3250.identifiedEdgeU83250[it].toInt()!=0) Color.WHITE else Color.BLACK }
            val background3250=Bitmap.createBitmap(pixels3250,w3250,h3250,Bitmap.Config.ARGB_8888)
            val header3250=100
            val output3250=Bitmap.createBitmap(w3250,h3250+header3250,Bitmap.Config.ARGB_8888)
            try {
                val canvas3250=Canvas(output3250);canvas3250.drawColor(Color.BLACK)
                canvas3250.drawBitmap(background3250,0f,header3250.toFloat(),null)
                val paint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.WHITE;textSize=19f }
                canvas3250.drawText("CONTROL NOMINAL SIN 2.5% | GUESS ${"%.3f".format(java.util.Locale.US,guess3250)} px/mm",8f,24f,paint3250)
                canvas3250.drawText("Blanco DNP | Cian aro observado | Magenta FIL | Y=${"%.5f".format(java.util.Locale.US,prior3250.filScaleY3250)}",8f,49f,paint3250)
                canvas3250.drawText("Control inicial. Para ajuste unico completo: PRECAL_BILATERAL_BEFORE / AFTER.",8f,74f,paint3250)
                canvas3250.save();canvas3250.translate(0f,header3250.toFloat())
                val colors3250=IntArray(source3250.width*source3250.height)
                source3250.getPixels(colors3250,0,source3250.width,0,0,source3250.width,source3250.height)
                for(i3250 in colors3250.indices) colors3250[i3250]=if((colors3250[i3250] and 255)>127)
                    0xc000dfff.toInt() else Color.TRANSPARENT
                val overlay3250=Bitmap.createBitmap(colors3250,source3250.width,source3250.height,Bitmap.Config.ARGB_8888)
                try {
                    val matrix3250=Matrix().apply { setValues(floatArrayOf(transform3250.a3250,transform3250.b3250,
                        transform3250.tx3250-roi3250.left,transform3250.c3250,transform3250.d3250,
                        transform3250.ty3250-roi3250.top,0f,0f,1f)) }
                    canvas3250.drawBitmap(overlay3250,matrix3250,Paint().apply { isFilterBitmap=false })
                } finally { overlay3250.recycle() }
                for(fit3250 in listOf(prior3250.left3250,prior3250.right3250)) {
                    val path3250=Path()
                    prior3250.template3250.forEachIndexed { i3250,p3250 ->
                        val x3250=p3250.x3250*(if(fit3250.mirrored3250)-1f else 1f)
                        val y3250=p3250.y3250*prior3250.filScaleY3250
                        val co3250=cos(fit3250.angleRad3250);val si3250=sin(fit3250.angleRad3250)
                        val q3250=transform3250.map3250(Point3250(fit3250.center3250.x3250+x3250*co3250-y3250*si3250,
                            fit3250.center3250.y3250+x3250*si3250+y3250*co3250))
                        val xx3250=q3250.x3250-roi3250.left;val yy3250=q3250.y3250-roi3250.top
                        if(i3250==0)path3250.moveTo(xx3250,yy3250) else path3250.lineTo(xx3250,yy3250)
                    }
                    path3250.close();paint3250.color=Color.MAGENTA;paint3250.style=Paint.Style.STROKE;paint3250.strokeWidth=1.5f
                    canvas3250.drawPath(path3250,paint3250)
                }
                canvas3250.restore()
                val name3250="PRECAL_FRONT_GUESS_${System.currentTimeMillis()}.png"
                val values3250=ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME,name3250);put(MediaStore.Images.Media.MIME_TYPE,"image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/medirDNP");put(MediaStore.Images.Media.IS_PENDING,1)
                }
                val resolver3250=ctx3250.contentResolver
                val uri3250=checkNotNull(resolver3250.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values3250))
                try {
                    resolver3250.openOutputStream(uri3250)?.use { check(output3250.compress(Bitmap.CompressFormat.PNG,100,it)) }
                        ?: error("precal_front_guess_output_failed")
                    resolver3250.update(uri3250,ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING,0) },null,null)
                } catch(t3250: Throwable) { resolver3250.delete(uri3250,null,null);throw t3250 }
                Log.d("PRECAL_FRONT_GUESS3250","saved=true uri=$uri3250 guess=$guess3250 sourcePxmm=${prior3250.pxPerMm3250} "+
                    "mirrorX=once view=INTERNAL_TO_FRONTAL roi=$roi3250 frame=${prior3250.width3250}x${prior3250.height3250} "+
                    "leftSupport=${prior3250.left3250.support3250} rightSupport=${prior3250.right3250.support3250} authority=false")
                uri3250.toString()
            } finally { output3250.recycle();background3250.recycle() }
        } finally { source3250.recycle() }
    }.getOrElse { Log.w("PRECAL_FRONT_GUESS3250","saved=false reason=${it.message}",it);null }
}
