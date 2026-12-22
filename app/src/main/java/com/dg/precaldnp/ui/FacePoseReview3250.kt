package com.dg.precaldnp.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.*
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.*

/** In memory only. The burst winner travels with its own Face video session. */
class FaceCRecord3250(
    val json:String,
    val overlay:ByteArray?=null,
    private val deferred:(() -> FaceCRecord3250)?=null
) {
    // Single writer serializes PRECAL before FACE. Never block the capture thread.
    internal fun atArchive():FaceCRecord3250 {
        val finish=deferred ?: return this
        return try { finish() } catch(e:Exception) {
            FaceCRecord3250(JSONObject(json).put("status","REVIEW_FAILED")
                .put("reason",e.javaClass.simpleName).toString())
        }
    }
}

internal object FacePoseReview3250 {
    fun enabled(ctx:Context)=(ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)!=0

    fun precal(token:String?,manifest:JSONObject,fil:JSONObject?=null):FaceCRecord3250 {
        val evidence=manifest.optJSONObject("evidenceReconstruction")
        val panorama=evidence?.optJSONObject("reconstruction")?.optJSONObject(FaceSweepC3250.KEY)
        val result=JSONObject().put("format","PRECAL_C_2").put("model","V6")
            .put("metricAuthority",false)
            .put("token",token ?: JSONObject.NULL)
            .put("filSession",evidence?.optJSONObject("demolens_grid")?.opt("fil_session_id") ?: JSONObject.NULL)
            .put("hboxMm",manifest.opt("precalFilFlatWidthMm") ?: JSONObject.NULL)
            .put("bridge00",manifest.optJSONObject("frame00Front")?.opt("bridge") ?: JSONObject.NULL)
        LensBase3250.resolve(token,LensBase3250.evidence(token,manifest)).write(result)
        val points=fil?.optJSONArray("points")
        if(points!=null && points.length()==800){
            val ys=List(points.length()){points.optJSONObject(it)?.optDouble("box_y_mm",Double.NaN) ?: Double.NaN}
            if(ys.all{it.isFinite()})result.put("vboxMm",ys.max()-ys.min())
        }
        try {
            val sweep=FaceSweepC3250.resolveV6(panorama)
            result.put("sweepC",sweep).put("status",sweep.optString("status"))
                .put("angleDeg",sweep.opt("meanDeg") ?: JSONObject.NULL)
        }catch(ex:Exception){
            result.put("status","ERROR_"+ex.javaClass.simpleName)
        }
        return FaceCRecord3250(result.toString())
    }

    fun record(report:FacePoseComparison3250.Report,e:WorkMaskRgbEvidence3250.Evidence3250):FaceCRecord3250 {
        val data=report.json
        if(report.contours.isEmpty())return FaceCRecord3250(data.toString())
        val png=try {
            val w=e.roi3250.width()
            val h=e.roi3250.height()
            val scale=min(1f,1200f/max(w,h))
            val width=max(1,ceil(w*scale).toInt())
            val height=max(1,ceil(h*scale).toInt())
            val bg=IntArray(width*height){0xff101d30.toInt()}
            for(i in 0 until w*h)if(e.edges3250[i].toInt()!=0)
                bg[((i/w)*scale).toInt()*width+((i%w)*scale).toInt()]=0xffa4b1bf.toInt()
            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style=Paint.Style.STROKE
                strokeWidth=1.6f
                color=0xff38f9ca.toInt()
            }
            val bmp=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
            try {
                bmp.setPixels(bg,0,width,0,0,width,height)
                val canvas=Canvas(bmp)
                for(poly in report.contours){
                    val path=Path()
                    poly.forEachIndexed{j,p->
                        if(j==0)path.moveTo(p.x*scale,p.y*scale) else path.lineTo(p.x*scale,p.y*scale)
                    }
                    path.close()
                    canvas.drawPath(path,paint)
                }
                ByteArrayOutputStream().use{
                    check(bmp.compress(Bitmap.CompressFormat.PNG,100,it))
                    it.toByteArray()
                }
            }finally{bmp.recycle()}
        }catch(ex:Exception){
            data.put("overlayError",ex.javaClass.simpleName)
            null
        }
        return FaceCRecord3250(data.toString(),png)
    }

    fun append(zip:ZipOutputStream,manifest:JSONObject,stage:String,record:FaceCRecord3250?){
        val path=if(stage=="PRECAL")"diagnostics/precal_c.json" else "diagnostics/face_c.json"
        val ready=record?.atArchive()
        val json=ready?.json ?: JSONObject().put("status","NO_STILL_C_REPORT")
            .put("model","C").put("metricAuthority",false).toString()
        fun entry(name:String,bytes:ByteArray){
            zip.putNextEntry(ZipEntry(name))
            try{zip.write(bytes)}finally{zip.closeEntry()}
        }
        entry(path,json.toByteArray(Charsets.UTF_8))
        manifest.put("modelCPath",path)
        if(stage=="FACE")ready?.overlay?.let{
            entry("diagnostics/face_c.png",it)
            manifest.put("modelCOverlayPath","diagnostics/face_c.png")
        }
    }
}
