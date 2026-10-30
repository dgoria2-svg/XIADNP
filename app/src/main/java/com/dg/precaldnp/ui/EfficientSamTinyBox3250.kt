package com.dg.precaldnp.ui

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.security.MessageDigest
import java.nio.FloatBuffer
import java.nio.LongBuffer

/** Isolated research-only EfficientSAM-Ti (official split ONNX contract).
 * No FIL, scale, pupil or optical metric mutation. No text prompt or Large weights.
 */
internal object EfficientSamTinyBox3250 {
    private const val TAG = "EFFSAM_BOX3250"
    private const val MAX_DIM = 1024
    data class Result(val elapsedMs: Long, val masks: Map<String, File>)

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                md.update(buffer, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun installAsset(ctx: Context, root: File, name: String, expected: String): File {
        val installed = File(root, name)
        if (installed.isFile && sha256(installed) == expected) return installed
        val temp = File(root, "$name.part")
        temp.delete()
        ctx.assets.open("efficientsam_tiny/$name").use { input ->
            temp.outputStream().buffered().use { out -> input.copyTo(out) }
        }
        check(sha256(temp) == expected) { "EFFSAM_ASSET_SHA_MISMATCH_$name" }
        check(temp.renameTo(installed)) { "EFFSAM_ASSET_INSTALL_FAILED_$name" }
        Log.i(TAG, "installed=$name bytes=${installed.length()} source=BUNDLED_ASSETS")
        return installed
    }

    fun run(ctx: Context, source: Bitmap, roiMap: Map<String, Rect>, folder: File): Result {
        // The models are bundled by Gradle; no phone downloads or manual imports.
        val root = File(ctx.filesDir, "models/efficientsam_tiny").apply {
            check(mkdirs() || isDirectory)
        }
        val encoder = installAsset(ctx, root, "efficientsam_ti_encoder.onnx",
            "84ed466ffcc5c1f8d08409bc34a23bb364ab2c15e402cb12d4335a42be0e0951")
        val decoder = installAsset(ctx, root, "efficientsam_ti_decoder.onnx",
            "a62f8fa5ea080447c0689418d69e58f1e83e0b7adf9c142e2bd9bcc8045c0b11")
        check(roiMap.isNotEmpty()) { "EFFSAM_NO_ROIS" }
        val start = SystemClock.elapsedRealtime()
        val factor = minOf(1f, MAX_DIM.toFloat() / maxOf(source.width, source.height))
        val w = maxOf(1, (source.width * factor).toInt())
        val h = maxOf(1, (source.height * factor).toInt())
        val reduced = Bitmap.createScaledBitmap(source, w, h, true)
        val rgb = FloatArray(3 * w * h)
        val pixels = IntArray(w)
        try {
            for(y in 0 until h) {
                reduced.getPixels(pixels,0,w,0,y,w,1)
                for(x in 0 until w) {
                    val c = pixels[x]; val p=y*w+x
                    rgb[p]=((c ushr 16) and 255)/255f
                    rgb[w*h+p]=((c ushr 8) and 255)/255f
                    rgb[2*w*h+p]=(c and 255)/255f
                }
            }
        } finally { if(reduced!==source) reduced.recycle() }
        val env = OrtEnvironment.getEnvironment()
        val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2);setInterOpNumThreads(1) }
        val embedding: FloatArray
        val embedShape: LongArray
        opts.use { options ->
            env.createSession(encoder.absolutePath,options).use { session ->
                check(session.inputNames.size==1) { "EFFSAM_ENCODER_INPUTS" }
                OnnxTensor.createTensor(env,FloatBuffer.wrap(rgb),longArrayOf(1,3,h.toLong(),w.toLong())).use { input ->
                    session.run(mapOf(session.inputNames.single() to input)).use { out ->
                        val tensor=out[0] as OnnxTensor
                        val fb=checkNotNull(tensor.floatBuffer)
                        embedding=FloatArray(fb.remaining()).also { fb.get(it) }
                        embedShape=tensor.info.shape.clone()
                    }
                }
            }
        }
        Log.i(TAG,"encoder=OK elapsedMs=${SystemClock.elapsedRealtime()-start} embeddingShape=${embedShape.contentToString()}")
        val result=linkedMapOf<String,File>()
        for ((eye, originalRoi) in roiMap) {
            val roi=Rect(originalRoi)
            check(roi.intersect(0,0,source.width,source.height)) { "EFFSAM_INVALID_ROI_$eye" }
            val coords=floatArrayOf(roi.left*factor,roi.top*factor,roi.right*factor,roi.bottom*factor)
            val labels=floatArrayOf(2f,3f) // Official EfficientSAM rectangle endpoint labels.
            OrtSession.SessionOptions().use { options ->
                options.setIntraOpNumThreads(2);options.setInterOpNumThreads(1)
                env.createSession(decoder.absolutePath,options).use { session ->
                    val inputs=linkedMapOf<String,OnnxTensor>()
                    try {
                        inputs["image_embeddings"]=OnnxTensor.createTensor(env,FloatBuffer.wrap(embedding),embedShape)
                        inputs["batched_point_coords"]=OnnxTensor.createTensor(env,FloatBuffer.wrap(coords),longArrayOf(1,1,2,2))
                        inputs["batched_point_labels"]=OnnxTensor.createTensor(env,FloatBuffer.wrap(labels),longArrayOf(1,1,2))
                        inputs["orig_im_size"]=OnnxTensor.createTensor(env,LongBuffer.wrap(longArrayOf(h.toLong(),w.toLong())),longArrayOf(2))
                        check(session.inputNames==inputs.keys) { "EFFSAM_DECODER_SIGNATURE: ${session.inputNames}" }
                        session.run(inputs).use { out ->
                            val masks=out[0] as OnnxTensor
                            val ious=out[1] as OnnxTensor
                            val ms=masks.info.shape
                            val ishp=ious.info.shape
                            check(ms.size==5 && ms[0]==1L && ms[1]==1L && ms[3]==h.toLong() && ms[4]==w.toLong()) {
                                "EFFSAM_MASK_SHAPE: ${ms.contentToString()}"
                            }
                            check(ishp.size==3 && ishp[0]==1L && ishp[1]==1L && ishp[2]==ms[2]) {
                                "EFFSAM_IOU_SHAPE: ${ishp.contentToString()}"
                            }
                            val ib=checkNotNull(ious.floatBuffer)
                            val scores=FloatArray(ib.remaining()).also { ib.get(it) }
                            val best=scores.indices.maxByOrNull { scores[it] } ?: error("EFFSAM_NO_CANDIDATES")
                            val mb=checkNotNull(masks.floatBuffer)
                            val all=FloatArray(mb.remaining()).also { mb.get(it) }
                            val plane=w*h
                            check(all.size>=((best+1)*plane)) { "EFFSAM_MASK_BUFFER" }
                            val mask=Bitmap.createBitmap(w,h,Bitmap.Config.RGB_565)
                            val row=IntArray(w)
                            try {
                                for(y in 0 until h) {
                                    for(x in 0 until w) row[x]=if(all[best*plane+y*w+x]>0f) Color.WHITE else Color.BLACK
                                    mask.setPixels(row,0,w,0,y,w,1)
                                }
                                val file=File(folder,"EFFSAM_${eye}_MASK.png")
                                file.outputStream().use { check(mask.compress(Bitmap.CompressFormat.PNG,100,it)) }
                                result[eye]=file
                                Log.i(TAG,"eye=$eye candidate=$best iou=${scores[best]} mask=${file.absolutePath}")
                            } finally { mask.recycle() }
                        }
                    } finally { inputs.values.forEach { it.close() } }
                }
            }
        }
        return Result(SystemClock.elapsedRealtime()-start,result)
    }
}
