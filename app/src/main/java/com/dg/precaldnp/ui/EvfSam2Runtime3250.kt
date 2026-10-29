package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import ai.onnxruntime.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.security.MessageDigest

/** Native runtime for fresh FACE RGB pixels, with the complete EVF checkpoint. */
internal object EvfSam2Runtime3250 {
    private val models=listOf("encoder.onnx","image_text_prompt.onnx","decoder.onnx")
    private const val PREPROCESS_SHA="8293648942387e8595abc3b9c958593bc213b286b809680689b83ac4481b2422"
    data class Result(val logits: FloatArray,val scores: FloatArray,val winner: Int)
    private data class Value(val shape: LongArray,val floats: FloatArray?=null,
                             val half: ShortArray?=null,val bytes: ByteArray?=null): java.io.Serializable {
        fun tensor(env: OrtEnvironment): OnnxTensor = when {
            floats!=null -> OnnxTensor.createTensor(env,FloatBuffer.wrap(floats),shape)
            half!=null -> OnnxTensor.createTensor(env,ShortBuffer.wrap(half),shape,OnnxJavaType.FLOAT16)
            else -> OnnxTensor.createTensor(env,ByteBuffer.wrap(checkNotNull(bytes)),shape,OnnxJavaType.UINT8)
        }
        fun description()=JSONObject().put("shape",JSONArray(shape.toList()))
            .put("dtype",if(floats!=null) "float32" else if(half!=null) "float16" else "uint8")
    }
    private fun hash(file:File):String {
        val md=MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream -> val block=ByteArray(1024*1024)
            while(true) { val n=stream.read(block);if(n<0)break;md.update(block,0,n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
    private fun modelDirectory(ctx:Context,audit:JSONObject):File {
        val started=SystemClock.elapsedRealtime()
        val assetMode=ctx.assets.list("evf_sam2")?.contains("manifest.json")==true
        val manifest:JSONObject
        val root:File
        if(assetMode) {
            manifest=ctx.assets.open("evf_sam2/manifest.json").bufferedReader().use { JSONObject(it.readText()) }
            val version=models.joinToString("_") { manifest.getJSONObject("files").getJSONObject(it).getString("sha256").take(12) }
            root=File(ctx.filesDir,"models/evf_sam2/$version")
            check(root.mkdirs() || root.isDirectory)
            for(name in models) if(!File(root,name).exists()) {
                val temporary=File(root,"$name.part")
                ctx.assets.open("evf_sam2/$name").use { source -> temporary.outputStream().use { source.copyTo(it,1024*1024) } }
                check(temporary.renameTo(File(root,name))) { "EVF_ASSET_INSTALL_$name" }
            }
        } else {
            root=File(checkNotNull(ctx.getExternalFilesDir(null)) { "EVF_STORAGE_UNAVAILABLE" },"evf_probe")
            check(File(root,"manifest.json").isFile) {
                "EVF: faltan modelos. Importá las cuatro partes desde EVF-SAM2 prueba y repetí FACE."
            }
            manifest=JSONObject(File(root,"manifest.json").readText())
        }
        check(manifest.getString("format")=="evf-sam2-native-probe-v1") { "EVF_MANIFEST_FORMAT" }
        check(manifest.getString("prompt")=="eyeglass") { "EVF_PROMPT_MISMATCH" }
        val specs=manifest.getJSONObject("files")
        for(name in models) {
            val file=File(root,name);val spec=specs.getJSONObject(name)
            check(file.isFile && file.length()==spec.getLong("bytes")) { "EVF_MODEL_SIZE_$name" }
            check(hash(file)==spec.getString("sha256")) { "EVF_MODEL_HASH_$name" }
        }
        audit.put("modelSource",if(assetMode) "ASSETS_EVF_SAM2" else "IMPORTED_EVF_MODELS")
            .put("modelValidationMs",SystemClock.elapsedRealtime()-started)
            .put("modelFiles",JSONObject().also { obj -> models.forEach { obj.put(it,specs.getJSONObject(it)) } })
        return root
    }
    private fun preprocessor(ctx:Context):File {
        val root=File(ctx.filesDir,"models/evf_preprocess").apply { check(mkdirs() || isDirectory) }
        val file=File(root,"$PREPROCESS_SHA.onnx")
        if(!file.isFile) {
            val temporary=File(root,"$PREPROCESS_SHA.part")
            ctx.assets.open("evf_sam2/preprocess.onnx").use { input -> temporary.outputStream().use { input.copyTo(it) } }
            check(hash(temporary)==PREPROCESS_SHA) { "EVF_PREPROCESS_ASSET_HASH" }
            check(temporary.renameTo(file)) { "EVF_PREPROCESS_INSTALL" }
        }
        check(hash(file)==PREPROCESS_SHA) { "EVF_PREPROCESS_HASH" }
        return file
    }
    /** Input is the already oriented still used by FACE landmarks; no extra mirror/EXIF transform. */
    fun run(ctx:Context,photo:Bitmap,audit:JSONObject,checkpoint:File?=null):Result {
        val root=modelDirectory(ctx,audit)
        val stages=JSONArray();audit.put("stages",stages)
        val raw=ByteArray(Math.multiplyExact(Math.multiplyExact(photo.width,photo.height),3))
        val row=IntArray(photo.width)
        for(y in 0 until photo.height) {
            photo.getPixels(row,0,photo.width,0,y,photo.width,1)
            packRow(row,raw,y*photo.width*3)
        }
        audit.put("inputSource","CURRENT_FACE_STILL_RGB").put("context","FULL_STILL")
            .put("mirrorApplied",false).put("rotationApplied",false)
            .put("preprocessSha256",PREPROCESS_SHA).put("fixedReferenceInputsUsed",false)
        // All stage outputs are durably checkpointed. A restarted worker can skip completed stages.
        val prepared=checkpointStage("preprocess",checkpoint,stages) {
            stage(preprocessor(ctx),mapOf("rgb" to Value(
                longArrayOf(photo.height.toLong(),photo.width.toLong(),3),bytes=raw)),stages)
        }
        val features=checkpointStage("encoder",checkpoint,stages) {
            stage(File(root,"encoder.onnx"),mapOf("image" to prepared.getValue("image")),stages)
        }
        val prompt=checkpointStage("prompt",checkpoint,stages) {
            stage(File(root,"image_text_prompt.onnx"),mapOf("image_224" to prepared.getValue("image_224")),stages)
        }
        val decoded=checkpointStage("decoder",checkpoint,stages) {
            stage(File(root,"decoder.onnx"),features+prompt,stages)
        }
        val masks=checkNotNull(decoded.getValue("low_res_masks").floats)
        val scores=checkNotNull(decoded.getValue("quality").floats)
        check(masks.size==3*256*256 && scores.size==3) { "EVF_OUTPUT_SHAPE" }
        val winner=scores.indices.maxBy { scores[it] }
        return Result(masks,scores,winner)
    }
    private fun checkpointStage(name:String,folder:File?,stages:JSONArray,
                                compute:()->Map<String,Value>):Map<String,Value> {
        val file=folder?.let { File(it,"$"+"{name}.checkpoint") }
        if(file?.isFile==true) {
            try {
                @Suppress("UNCHECKED_CAST")
                val restored=ObjectInputStream(file.inputStream().buffered()).use {
                    it.readObject() as Map<String,Value>
                }
                stages.put(JSONObject().put("model",name).put("status","RESTORED_CHECKPOINT"))
                Log.i("EVF_CAPTURE3250","stage=$"+"name status=RESTORED_CHECKPOINT")
                return restored
            } catch(e:Exception) {
                Log.e("EVF_CAPTURE3250","stage=$"+"name invalid_checkpoint",e)
                file.delete()
            }
        }
        val result=compute()
        if(file!=null) {
            val tmp=File(file.parentFile,file.name+".part")
            ObjectOutputStream(tmp.outputStream().buffered()).use { it.writeObject(result) }
            check(tmp.renameTo(file)) { "EVF_CHECKPOINT_COMMIT_$"+"name" }
            Log.i("EVF_CAPTURE3250","stage=$"+"name checkpointBytes=$"+"{file.length()}")
        }
        return result
    }
    internal fun packRow(argb:IntArray,rgb:ByteArray,offset:Int) {
        for(x in argb.indices) { val c=argb[x];val i=offset+x*3
            rgb[i]=(c shr 16 and 255).toByte();rgb[i+1]=(c shr 8 and 255).toByte();rgb[i+2]=(c and 255).toByte() }
    }
    private fun stage(file:File,inputs:Map<String,Value>,stages:JSONArray):Map<String,Value> {
        val started=SystemClock.elapsedRealtime()
        val record=JSONObject().put("model",file.name).put("status","RUNNING")
            .put("inputs",JSONObject().also { o -> inputs.forEach { (k,v)->o.put(k,v.description()) } })
        stages.put(record)
        Log.i("EVF_CAPTURE3250","stage=${file.name} status=RUNNING")
        val env=OrtEnvironment.getEnvironment();val tensors=linkedMapOf<String,OnnxTensor>()
        try {
            inputs.forEach { (k,v)->tensors[k]=v.tensor(env) }
            OrtSession.SessionOptions().use { options ->
                options.setIntraOpNumThreads(2);options.setInterOpNumThreads(1)
                env.createSession(file.absolutePath,options).use { session ->
                    check(session.inputNames==inputs.keys) { "EVF_INPUT_NAMES_${file.name}" }
                    val loaded=SystemClock.elapsedRealtime()
                    session.run(tensors).use { result ->
                        val outputs=session.outputNames.associateWith { name ->
                            val tensor=result.get(name).get() as OnnxTensor;val info=tensor.info as TensorInfo
                            if(info.type==OnnxJavaType.FLOAT16) {
                                val b=tensor.shortBuffer!!;val a=ShortArray(b.remaining()).also { b.get(it) }
                                check(a.all { (it.toInt() and 0x7c00)!=0x7c00 }) { "EVF_NONFINITE_$name" }
                                Value(info.shape,half=a)
                            } else {
                                check(info.type==OnnxJavaType.FLOAT) { "EVF_OUTPUT_TYPE_$name" }
                                val b=tensor.floatBuffer!!;val a=FloatArray(b.remaining()).also { b.get(it) }
                                check(a.all { it.isFinite() }) { "EVF_NONFINITE_$name" }
                                Value(info.shape,floats=a)
                            }
                        }
                        record.put("status","OK").put("loadMs",loaded-started)
                            .put("runMs",SystemClock.elapsedRealtime()-loaded)
                            .put("sampledNativeHeapBytes",Debug.getNativeHeapAllocatedSize())
                            .put("outputs",JSONObject().also { o->outputs.forEach { (k,v)->o.put(k,v.description()) } })
                        Log.i("EVF_CAPTURE3250","stage=${file.name} status=OK elapsedMs=${SystemClock.elapsedRealtime()-started}")
                        return outputs
                    }
                }
            }
        } catch(e:Exception) {
            record.put("status","ERROR").put("reason","${e.javaClass.simpleName}: ${e.message}");throw e
        } finally { tensors.values.forEach { it.close() } }
    }
}
