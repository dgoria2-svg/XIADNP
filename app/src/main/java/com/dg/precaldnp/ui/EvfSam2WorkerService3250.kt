package com.dg.precaldnp.ui

import android.app.Service
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.IBinder
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/** Separate Android process. The source photo and eye ROIs are committed to disk before launch. */
class EvfSam2WorkerService3250 : Service() {
    private val worker = Executors.newSingleThreadExecutor()
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val path = intent?.getStringExtra("jobPath") ?: return START_NOT_STICKY
        worker.execute {
            try {
                val folder = File(path).canonicalFile
                val allowed = File(filesDir,"evf_jobs").canonicalFile
                check(folder.parentFile==allowed) { "EVF_JOB_PATH" }
                val snapshot = File(folder,"source.png")
                check(snapshot.isFile) { "EVF_JOB_SOURCE_MISSING" }
                val meta = JSONObject(File(folder,"job.json").readText())
                val rois = mutableMapOf<String,Rect>()
                val saved = meta.getJSONObject("rois")
                for (eye in listOf("OD","OI")) if(saved.has(eye)) {
                    val a=saved.getJSONArray(eye)
                    rois[eye]=Rect(a.getInt(0),a.getInt(1),a.getInt(2),a.getInt(3))
                }
                File(folder,"state.json").writeText(JSONObject().put("status","RUNNING").toString())
                val photo=checkNotNull(BitmapFactory.decodeFile(snapshot.absolutePath)) { "EVF_DECODE" }
                try {
                    val result=EfficientSamTinyBox3250.run(this,photo,rois,folder)
                    val outputs=JSONObject()
                    result.masks.forEach { (eye,file) ->
                        val galleryUri = runCatching { publishToGallery(file, folder.name, eye) }
                            .onFailure { Log.e("EFFSAM_BOX3250", "gallery export failed eye=$eye", it) }
                            .getOrNull()
                        outputs.put(eye, JSONObject()
                            .put("privatePath", file.absolutePath)
                            .put("galleryUri", galleryUri?.toString() ?: JSONObject.NULL))
                    }
                    File(folder,"state.json").writeText(JSONObject()
                        .put("status","OK_EVIDENCE_ONLY")
                        .put("model","EFFICIENTSAM_TI_BOX")
                        .put("elapsedMs",result.elapsedMs)
                        .put("outputs",outputs)
                        .put("metricsAuthorized",false).toString())
                    Log.i("EFFSAM_BOX3250","job=${folder.name} status=OK_EVIDENCE_ONLY elapsedMs=${result.elapsedMs} outputs=$outputs")
                } finally { photo.recycle() }
            } catch(t:Throwable) {
                Log.e("EFFSAM_BOX3250","job=$path failed",t)
                runCatching { File(path,"state.json").writeText(JSONObject()
                    .put("status","ERROR").put("reason",t.toString()).toString()) }
            } finally { stopSelfResult(startId) }
        }
        return START_REDELIVER_INTENT
    }
    private fun publishToGallery(mask: File, job: String, eye: String): android.net.Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${job}_EFFSAM_${eye}_MASK.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/PrecalDNP/DEBUG")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        )) { "EFFSAM_MEDIASTORE_INSERT_FAILED" }
        try {
            contentResolver.openOutputStream(uri)?.use { output ->
                mask.inputStream().use { it.copyTo(output) }
            } ?: error("EFFSAM_MEDIASTORE_OUTPUT_FAILED")
            val publish = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            check(contentResolver.update(uri, publish, null, null) > 0) {
                "EFFSAM_MEDIASTORE_PUBLISH_FAILED"
            }
            Log.i("EFFSAM_BOX3250", "gallery=OK eye=$eye uri=$uri")
            return uri
        } catch(t: Throwable) {
            contentResolver.delete(uri, null, null)
            throw t
        }
    }

    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
}
