package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.floor
import kotlin.math.min

/** Current-still evidence producer; preserves full-image coordinates for ROI comparisons. */
internal object EvfSam2Evidence3250 {
    data class Summary(val status:String,val elapsedMs:Long,val reason:String?,val maskUri:String?)
    private const val TAG="EVF_CAPTURE3250"
    @Synchronized
    fun capture3250(ctx:Context,photo:Bitmap,rois:Map<String,Rect>, checkpoint:File?=null):Summary {
        val started=SystemClock.elapsedRealtime();val stamp=System.currentTimeMillis().toString()
        val audit=JSONObject().put("capture",stamp).put("model","YxZhang/evf-sam2-multitask")
            .put("prompt","eyeglass").put("photoWidth",photo.width).put("photoHeight",photo.height)
            .put("maskMeaning","EYEGLASSES_REGION_NOT_VALIDATED_INNER")
            .put("metricsAuthorized",false).put("filModified",false).put("scaleChanged",false)
            .put("rgbEvidenceReplaced",false).put("precalEvidenceReplaced",false)
        return try {
            check(Looper.myLooper()!=Looper.getMainLooper()) { "EVF_REQUIRES_CAPTURE_WORKER" }
            val result=EvfSam2Runtime3250.run(ctx,photo,audit,checkpoint)
            audit.put("quality",JSONArray(result.scores.toList())).put("selectedAlternative",result.winner+1)
                .put("selectionRule","MAX_MODEL_SCORE_AS_OFFICIAL_DEMO")
                .put("modelScoreIsOpticalConfidence",false)
            val alternatives=JSONArray()
            for(i in 0..2) {
                val low=result.logits.copyOfRange(i*65536,(i+1)*65536)
                val bmp=maskBitmap(low,256,256,Rect(0,0,256,256))
                val uri=try { saveBitmap(ctx,bmp,"EVF_${stamp}_A${i+1}_MASK256.png") } finally { bmp.recycle() }
                alternatives.put(JSONObject().put("alternative",i+1).put("mask256Uri",uri)
                    .put("predictedQuality",result.scores[i].toDouble()))
            }
            audit.put("alternatives",alternatives)
            val low=result.logits.copyOfRange(result.winner*65536,(result.winner+1)*65536)
            val full=Rect(0,0,photo.width,photo.height)
            val binary=maskBitmap(low,photo.width,photo.height,full)
            val maskUri=try { saveBitmap(ctx,binary,"EVF_${stamp}_FULL_MASK.png") } finally { binary.recycle() }
            audit.put("fullMaskUri",maskUri).put("maskCoordinates","ORIGINAL_FACE_STILL_PIXELS")
            val scale=min(1.0,1400.0/maxOf(photo.width,photo.height))
            val preview=Bitmap.createScaledBitmap(photo,maxOf(1,(photo.width*scale).toInt()),
                maxOf(1,(photo.height*scale).toInt()),true)
            try {
                val overlay=overlayBitmap(preview,low,photo.width,photo.height,full)
                try { audit.put("fullPreviewUri",saveBitmap(ctx,overlay,"EVF_${stamp}_FULL_RGB.png")) }
                finally { overlay.recycle() }
                audit.put("previewWidth",preview.width).put("previewHeight",preview.height)
            } finally { if(preview!==photo)preview.recycle() }
            val roiAudit=JSONArray();audit.put("rois",roiAudit)
            for((eye,requested) in rois) {
                val bounds=Rect(requested)
                val item=JSONObject().put("eye",eye).put("requested",rect(requested));roiAudit.put(item)
                if(!bounds.intersect(full) || bounds.width()<=0 || bounds.height()<=0) {
                    item.put("status","SKIPPED_INVALID_ROI");continue
                }
                item.put("bounds",rect(bounds)).put("clipped",bounds!=requested)
                val roiMask=maskBitmap(low,photo.width,photo.height,bounds)
                try { item.put("maskUri",saveBitmap(ctx,roiMask,"EVF_${stamp}_${eye}_MASK.png")) }
                finally { roiMask.recycle() }
                val crop=Bitmap.createBitmap(photo,bounds.left,bounds.top,bounds.width(),bounds.height())
                try {
                    val overlay=overlayBitmap(crop,low,photo.width,photo.height,bounds)
                    try { item.put("rgbUri",saveBitmap(ctx,overlay,"EVF_${stamp}_${eye}_RGB.png")) }
                    finally { overlay.recycle() }
                } finally { if(crop!==photo)crop.recycle() }
                item.put("status","OK_EVIDENCE_ONLY")
            }
            val elapsed=SystemClock.elapsedRealtime()-started
            audit.put("status","OK_EVIDENCE_ONLY").put("elapsedMs",elapsed)
            saveText(ctx,"EVF_${stamp}_AUDIT.json",audit.toString(2))
            Log.i(TAG,"status=OK_EVIDENCE_ONLY input=CURRENT_FACE_STILL context=FULL_STILL elapsedMs=$elapsed maskUri=$maskUri metricsAuthorized=false")
            Summary("OK_EVIDENCE_ONLY",elapsed,null,maskUri)
        } catch(e:Exception) {
            val elapsed=SystemClock.elapsedRealtime()-started
            val reason="${e.javaClass.simpleName}: ${e.message}"
            audit.put("status","ERROR").put("reason",reason).put("elapsedMs",elapsed)
            runCatching { saveText(ctx,"EVF_${stamp}_ERROR.json",audit.toString(2)) }
                .onFailure { Log.e(TAG,"auditSaveFailed=true",it) }
            Log.e(TAG,"status=ERROR fallbackModel=false reason=$reason",e)
            Summary("ERROR",elapsed,reason,null)
        }
    }
    internal fun sample(low:FloatArray,x:Float,y:Float):Float {
        val fx=x.coerceIn(0f,255f);val fy=y.coerceIn(0f,255f)
        val x0=floor(fx).toInt();val y0=floor(fy).toInt();val wx=fx-x0;val wy=fy-y0
        val a=low[y0*256+x0]*(1-wx)+low[y0*256+min(x0+1,255)]*wx
        val b=low[min(y0+1,255)*256+x0]*(1-wx)+low[min(y0+1,255)*256+min(x0+1,255)]*wx
        return a*(1-wy)+b*wy
    }
    private fun maskBitmap(low:FloatArray,fullW:Int,fullH:Int,bounds:Rect):Bitmap {
        val out=Bitmap.createBitmap(bounds.width(),bounds.height(),Bitmap.Config.RGB_565)
        val row=IntArray(out.width)
        for(y in 0 until out.height) {
            val fy=(bounds.top+y+.5f)*256/fullH-.5f
            for(x in row.indices) row[x]=if(sample(low,(bounds.left+x+.5f)*256/fullW-.5f,fy)>0f) Color.WHITE else Color.BLACK
            out.setPixels(row,0,out.width,0,y,out.width,1)
        }
        return out
    }
    private fun overlayBitmap(source:Bitmap,low:FloatArray,fullW:Int,fullH:Int,bounds:Rect):Bitmap {
        val out=Bitmap.createBitmap(source.width,source.height,Bitmap.Config.RGB_565)
        val row=IntArray(out.width)
        for(y in 0 until out.height) {
            source.getPixels(row,0,out.width,0,y,out.width,1)
            val fy=(bounds.top+(y+.5f)*bounds.height()/out.height)*256/fullH-.5f
            for(x in row.indices) {
                val fx=(bounds.left+(x+.5f)*bounds.width()/out.width)*256/fullW-.5f
                if(sample(low,fx,fy)>0f) { val c=row[x]
                    row[x]=Color.rgb(((c shr 16 and 255)+50)/2,((c shr 8 and 255)+120)/2,((c and 255)+220)/2) }
            }
            out.setPixels(row,0,out.width,0,y,out.width,1)
        }
        return out
    }
    private fun rect(r:Rect)=JSONArray(listOf(r.left,r.top,r.right,r.bottom))
    private fun saveBitmap(ctx:Context,bmp:Bitmap,name:String)=save(ctx,name,"image/png") {
        check(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) { "EVF_PNG_COMPRESS" } }
    private fun saveText(ctx:Context,name:String,text:String)=save(ctx,name,"application/json") {
        it.write(text.toByteArray(Charsets.UTF_8)) }
    private fun save(ctx:Context,name:String,mime:String,write:(java.io.OutputStream)->Unit):String {
        if(Build.VERSION.SDK_INT<29) {
            val root=File(checkNotNull(ctx.getExternalFilesDir(null)),"evf_capture").apply { check(mkdirs() || isDirectory) }
            val file=File(root,name);file.outputStream().use(write);return file.absolutePath
        }
        val collection=if(mime=="image/png") MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Files.getContentUri("external")
        val values=ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,name);put(MediaStore.MediaColumns.MIME_TYPE,mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH,if(mime=="image/png") "Pictures/PrecalDNP/DEBUG" else "Documents/PrecalDNP/DEBUG")
            put(MediaStore.MediaColumns.IS_PENDING,1)
        }
        val resolver=ctx.contentResolver;val uri=resolver.insert(collection,values) ?: error("EVF_MEDIASTORE_INSERT")
        try {
            checkNotNull(resolver.openOutputStream(uri)).use(write)
            resolver.update(uri,ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) },null,null)
            return uri.toString()
        } catch(e:Exception) { resolver.delete(uri,null,null);throw e }
    }
}
