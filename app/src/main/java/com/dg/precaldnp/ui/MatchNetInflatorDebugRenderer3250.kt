package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.os.Environment
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/** Exact Face-space inspection: raw RGB, anatomical RGB, 80% galga, inflated RGB.
 * Unlike the previous inverse-precal picture, the real RGB pixels are never
 * geometrically transformed. The stored PNG is diagnostic, never metric.
 */
internal object MatchNetInflatorDebugRenderer3250 {
    fun save3250(
        ctx: Context,
        original: WorkMaskRgbEvidence3250.Evidence3250,
        result: MatchNetInflator3250.Result3250,
        poseEvidence:WorkMaskRgbEvidence3250.Evidence3250=original
    ): String {
        val w=original.roi3250.width()
        val h=original.roi3250.height()
        val n=w*h
        require(original.edges3250.size==n &&
            result.cleaned3250.edges3250.size==n &&
            result.eyeMask3250.size==n &&
            result.browMask3250.size==n)
        val rawPixels=IntArray(n) { i ->
            if(original.edges3250[i].toInt()!=0) Color.rgb(180,189,204)
            else Color.rgb(8,14,24)
        }
        val cleanedPixels=IntArray(n) { i ->
            when {
                original.edges3250[i].toInt()!=0 && result.eyeMask3250[i].toInt()!=0 ->
                    Color.rgb(235,70,125) // true original edge deliberately removed
                result.cleaned3250.edges3250[i].toInt()!=0 && result.browMask3250[i].toInt()!=0 ->
                    Color.rgb(241,162,72) // brow: soft, still present
                result.cleaned3250.edges3250[i].toInt()!=0 -> Color.rgb(180,189,204)
                else -> Color.rgb(8,14,24)
            }
        }
        val cleanOnlyPixels=IntArray(n) { i ->
            if(result.cleaned3250.edges3250[i].toInt()!=0) Color.rgb(145,154,166)
            else Color.rgb(8,14,24)
        }
        val raw=Bitmap.createBitmap(rawPixels,w,h,Bitmap.Config.ARGB_8888)
        val marked=Bitmap.createBitmap(cleanedPixels,w,h,Bitmap.Config.ARGB_8888)
        val cleaned=Bitmap.createBitmap(cleanOnlyPixels,w,h,Bitmap.Config.ARGB_8888)
        val posePixels=IntArray(n){i->
            when{
                poseEvidence.edges3250[i].toInt()!=0->Color.rgb(180,189,204)
                original.edges3250[i].toInt()!=0->Color.rgb(235,70,125)
                else->Color.rgb(8,14,24)
            }
        }
        val poseBitmap=Bitmap.createBitmap(posePixels,w,h,Bitmap.Config.ARGB_8888)
        val output=Bitmap.createBitmap(4294,590,Bitmap.Config.ARGB_8888)
        try {
            val canvas=Canvas(output)
            canvas.drawColor(Color.rgb(8,14,24))
            val title=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.WHITE;textSize=24f }
            val detail=Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.LTGRAY;textSize=16f }
            val frame=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.rgb(65,81,101);style=Paint.Style.STROKE;strokeWidth=1f
            }
            val cyan=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.CYAN;style=Paint.Style.STROKE;strokeWidth=2.2f
            }
            val green=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.rgb(66,248,159);style=Paint.Style.STROKE;strokeWidth=2.8f
            }
            val observed=Paint().apply { isFilterBitmap=false }
            val captions=listOf(
                "A · RGB ORIGINAL",
                "B · SIN OJO / CEJA SUAVE",
                "C · GALGA INTERIOR 80%",
                "D · INFLADO / RGB REAL",
                "E · RGB ACTIVO PARA MATCH"
            )
            val metrics=listOf(
                "bordes originales: ${result.originalEdges3250}",
                "ojo eliminado: ${result.removedEyeEdges3250}  ceja conservada: ${result.browsObserved3250}",
                "estimacion fotografica; FIL original intacto",
                "ojo 1: ${result.eyes3250[0].coherentPoints3250}/${result.eyes3250[0].seedPoints3250.size} " +
                    "ojo 2: ${result.eyes3250[1].coherentPoints3250}/${result.eyes3250[1].seedPoints3250.size}",
                "bordes activos: ${poseEvidence.edgeCount3250}  "+if(poseEvidence===original)"RGB original explicitamente" else "sin ojo y ceja"
            )
            val bitmaps=listOf(raw,marked,cleaned,cleaned,poseBitmap)
            for(panel in 0..4) {
                val left=14f+854f*panel
                val panelTop=83f
                val panelW=838f
                val panelH=435f
                canvas.drawText(captions[panel],left+10f,35f,title)
                canvas.drawText(metrics[panel],left+10f,62f,detail)
                canvas.drawRect(left,panelTop,left+panelW,panelTop+panelH,frame)
                val s=min((panelW-14f)/w,(panelH-14f)/h)
                val dx=left+(panelW-w*s)/2f
                val dy=panelTop+(panelH-h*s)/2f
                canvas.drawBitmap(bitmaps[panel],null,
                    RectF(dx,dy,dx+w*s,dy+h*s),observed)
                if(panel==2||panel==3) {
                    canvas.save()
                    canvas.translate(dx,dy)
                    canvas.scale(s,s)
                    cyan.strokeWidth=2.2f/s
                    green.strokeWidth=2.6f/s
                    if(panel==2) {
                        for(eye in result.eyes3250) {
                            val points=eye.seedPoints3250
                            val line=Path()
                            line.moveTo(points[0].x,points[0].y)
                            for(i in 1 until points.size)line.lineTo(points[i].x,points[i].y)
                            line.close()
                            canvas.drawPath(line,cyan)
                        }
                    } else {
                        for(eye in result.eyes3250) {
                            val points=eye.observedPoints3250
                            for(p in points) {
                                if(p==null)continue
                                // Mark only the actual sampled RGB edge pixel.
                                // Never draw a synthetic interpolated segment.
                                canvas.drawCircle(p.x,p.y,2.0f/s,green)
                            }
                        }
                    }
                    canvas.restore()
                }
            }
            canvas.drawText(
                "MAGENTA: bordes de ojo eliminados   |   NARANJA: ceja no borrada   |   CIAN: galga 80%   |   VERDE: fragmentos RGB reales continuos   |   Sin medir DNP",
                23f,565f,detail
            )
            val name="MatchNet_INFLADOR_"+SimpleDateFormat(
                "yyyyMMdd_HHmmss_SSS",Locale.US).format(Date())+".png"
            val values=ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME,name)
                put(MediaStore.Images.Media.MIME_TYPE,"image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES+"/DNPxIA/MatchNet")
                put(MediaStore.Images.Media.IS_PENDING,1)
            }
            val resolver=ctx.contentResolver
            val uri=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values)
                ?:error("MATCHNET_INFLADOR_GALLERY_INSERT_FAILED")
            try {
                resolver.openOutputStream(uri,"w")?.use { stream ->
                    check(output.compress(Bitmap.CompressFormat.PNG,100,stream)) {
                        "MATCHNET_INFLADOR_GALLERY_COMPRESS_FAILED"
                    }
                } ?:error("MATCHNET_INFLADOR_GALLERY_OPEN_FAILED")
                val published=ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING,0)
                }
                check(resolver.update(uri,published,null,null)==1) {
                    "MATCHNET_INFLADOR_GALLERY_PUBLISH_FAILED"
                }
                return uri.toString()
            } catch(error:Exception) {
                resolver.delete(uri,null,null)
                throw error
            }
        } finally {
            raw.recycle()
            marked.recycle()
            cleaned.recycle()
            poseBitmap.recycle()
            output.recycle()
        }
    }
}
