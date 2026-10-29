package com.dg.precaldnp.ui

import android.app.Service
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
                    result.masks.forEach { (eye,file) -> outputs.put(eye,file.absolutePath) }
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
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
}
