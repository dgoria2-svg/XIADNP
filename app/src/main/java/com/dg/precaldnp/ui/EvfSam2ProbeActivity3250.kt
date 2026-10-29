package com.dg.precaldnp.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import android.provider.DocumentsContract
import android.util.Log
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ai.onnxruntime.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.SequenceInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream
import kotlin.math.floor
import kotlin.math.min

/** Isolated offline probe using the supplied photograph and reference tensors.
 * No camera, network, Precal, scale or optical measurements are modified.
 */
class EvfSam2ProbeActivity3250 : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var picture: ImageView
    private val root get() = File(getExternalFilesDir(null), "evf_probe")
    private val names = setOf("manifest.json", "encoder.onnx", "decoder.onnx",
        "image_text_prompt.onnx", "image_1024.f32", "image_224.f16",
        "input_rgb.png", "expected_mask256.u8")
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.setPadding(24,24,24,24)
        status = TextView(this).apply { text = "EVF-SAM2 · prueba local · eyeglass\n" +
            "Usa la foto de referencia del paquete. No mide DNP.\nImportá la carpeta y ejecutá.\n" +
            "Usa el modelo completo. Registra tiempos y memoria." }
        column.addView(status)
        column.addView(Button(this).apply { text = "Importar carpeta EVF"; setOnClickListener {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), 3250)
        } })
        column.addView(Button(this).apply { text = "Ejecutar prueba local"; setOnClickListener { task { runProbe() } } })
        picture = ImageView(this).apply { adjustViewBounds = true }
        column.addView(picture)
        setContentView(ScrollView(this).apply { addView(column) })
    }
    private fun note(message: String) {
        Log.i("EVF_PROBE3250", message)
        runOnUiThread { if (!isDestroyed) status.text = message }
    }
    private fun task(body: () -> Unit) {
        worker.execute {
            try { body() } catch (e: Throwable) {
                Log.e("EVF_PROBE3250", "ERROR_NO_FALLBACK", e)
                note("ERROR · ${e.javaClass.simpleName}: ${e.message}\nNo se sustituyó el modelo.")
            }
        }
    }
    @Deprecated("Android activity result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 3250 || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        task { importFolder(uri) }
    }
    private fun importFolder(uri: Uri) {
        check(root.mkdirs() || root.isDirectory)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri,
            DocumentsContract.getTreeDocumentId(uri))
        val found = mutableSetOf<String>()
        val documents = mutableMapOf<String,Uri>()
        contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(1)
                documents[name] = DocumentsContract.buildDocumentUriUsingTree(uri,cursor.getString(0))
            }
        }
        fun install(name: String, input: InputStream) {
            note("Importando $name…")
            val temporary = File(root, "$name.part")
            temporary.outputStream().use { output -> input.copyTo(output, 1024*1024) }
            check(temporary.renameTo(File(root,name))) { "No se pudo instalar $name" }
            found.add(name)
        }
        val parts=(1..4).map { "EVF_SAM2_ANDROID_20261029.zip.%03d".format(it) }
        if(parts.any { it in documents }) {
            check(parts.all { it in documents }) { "Faltan partes: ${parts.filter { it !in documents }}" }
            val streams=mutableListOf<InputStream>()
            try {
                parts.forEach { streams.add(contentResolver.openInputStream(documents.getValue(it))!! ) }
                ZipInputStream(SequenceInputStream(Collections.enumeration(streams))).use { zip ->
                    while(true) {
                        val entry=zip.nextEntry ?: break
                        val name=entry.name.removePrefix("EVF_SAM2_ANDROID_20261029/")
                        if(!entry.isDirectory && name in names) install(name,zip)
                        zip.closeEntry()
                    }
                }
            } finally { streams.forEach { runCatching { it.close() } } }
        } else {
            for(name in names) documents[name]?.let { source ->
                contentResolver.openInputStream(source)!!.use { input -> install(name,input) }
            }
        }
        check(found == names) { "Faltan archivos: ${names-found}" }
        note("Carpeta importada. Ejecutá la prueba local.")
    }
    private data class Value(val shape: LongArray, val half: ShortArray? = null, val floats: FloatArray? = null) {
        fun tensor(env: OrtEnvironment): OnnxTensor = if (half != null)
            OnnxTensor.createTensor(env, ShortBuffer.wrap(half), shape, OnnxJavaType.FLOAT16)
        else OnnxTensor.createTensor(env, FloatBuffer.wrap(floats!!), shape)
    }
    private fun input(name: String, shape: LongArray, half: Boolean): Value {
        val count = shape.fold(1L) { a,b -> a*b }.toInt()
        val bytes = File(root,name).readBytes()
        check(bytes.size == count * if (half) 2 else 4) { "Tamaño inválido: $name" }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return if (half) Value(shape,half=ShortArray(count).also { buffer.asShortBuffer().get(it) })
        else Value(shape,floats=FloatArray(count).also { buffer.asFloatBuffer().get(it) })
    }
    private fun stage(file: String, inputs: Map<String,Value>, audit: JSONArray): Map<String,Value> {
        note("Ejecutando $file…")
        val env = OrtEnvironment.getEnvironment()
        val tensors = inputs.mapValues { it.value.tensor(env) }
        val started = SystemClock.elapsedRealtime()
        try {
            OrtSession.SessionOptions().use { options ->
                options.setIntraOpNumThreads(2); options.setInterOpNumThreads(1)
                env.createSession(File(root,file).absolutePath,options).use { session ->
                    val loaded = SystemClock.elapsedRealtime()
                    session.run(tensors).use { result ->
                        val values = session.outputNames.associateWith { name ->
                            val tensor = result.get(name).get() as OnnxTensor
                            val info = tensor.info as TensorInfo
                            if (info.type == OnnxJavaType.FLOAT16) {
                                val b = tensor.shortBuffer!!
                                val a=ShortArray(b.remaining()).also { b.get(it) }
                                check(a.all { (it.toInt() and 0x7c00) != 0x7c00 }) {
                                    "Salida no finita: $name" }
                                Value(info.shape,half=a)
                            } else {
                                check(info.type == OnnxJavaType.FLOAT)
                                val b = tensor.floatBuffer!!
                                val a = FloatArray(b.remaining()).also { b.get(it) }
                                check(a.all { it.isFinite() }) { "Salida no finita: $name" }
                                Value(info.shape,floats=a)
                            }
                        }
                        audit.put(JSONObject().put("model",file).put("loadMs",loaded-started)
                            .put("runMs",SystemClock.elapsedRealtime()-loaded)
                            .put("sampledNativeHeapBytes",Debug.getNativeHeapAllocatedSize()))
                        return values
                    }
                }
            }
        } finally { tensors.values.forEach { it.close() } }
    }
    private fun runProbe() {
        val manifest = JSONObject(File(root,"manifest.json").readText())
        check(manifest.getString("format") == "evf-sam2-native-probe-v1")
        check(manifest.getString("prompt") == "eyeglass")
        note("Verificando archivos…")
        val files = manifest.getJSONObject("files")
        for (name in names - "manifest.json") {
            val file = File(root,name); val expected = files.getJSONObject(name)
            check(file.length() == expected.getLong("bytes")) { "Tamaño inválido: $name" }
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { stream -> val block = ByteArray(1024*1024)
                while (true) { val n=stream.read(block); if(n<0) break; md.update(block,0,n) } }
            check(md.digest().joinToString("") { "%02x".format(it) } == expected.getString("sha256")) {
                "Hash inválido: $name" }
        }
        val started = SystemClock.elapsedRealtime(); val steps = JSONArray()
        val features = stage("encoder.onnx", mapOf("image" to
            input("image_1024.f32",longArrayOf(1,3,1024,1024),false)), steps)
        val prompt = stage("image_text_prompt.onnx", mapOf("image_224" to
            input("image_224.f16",longArrayOf(1,3,224,224),true)), steps)
        val decoded = stage("decoder.onnx",features + prompt, steps)
        val quality = decoded.getValue("quality").floats!!
        check(quality.size==3)
        val winner = quality.indices.maxBy { quality[it] }
        val masks = decoded.getValue("low_res_masks").floats!!
        check(masks.size==3*256*256)
        val mask = masks.copyOfRange(winner*65536,(winner+1)*65536)
        val reference = File(root,"expected_mask256.u8").readBytes()
        check(reference.size==65536)
        val agreement = mask.indices.count { (mask[it]>0f)==(reference[it].toInt()!=0) }.toDouble()/65536
        val report = JSONObject().put("steps",steps).put("elapsedMs",SystemClock.elapsedRealtime()-started)
            .put("selectedAlternative",winner+1).put("quality",JSONArray(quality.toList()))
            .put("referenceMaskAgreement",agreement).put("opticalValidated",false)
            .put("reference", "ONNX_CPU_SAME_SUPPLIED_TENSORS")
        File(root,"android_result.json").writeText(report.toString(2))
        val source = BitmapFactory.decodeFile(File(root,"input_rgb.png").absolutePath,
            BitmapFactory.Options().apply { inSampleSize=4 }) ?: error("No se pudo abrir la foto")
        val pixels = IntArray(source.width*source.height)
        source.getPixels(pixels,0,source.width,0,0,source.width,source.height)
        for(y in 0 until source.height) for(x in 0 until source.width) {
            val fx=((x+.5f)*256/source.width-.5f).coerceIn(0f,255f)
            val fy=((y+.5f)*256/source.height-.5f).coerceIn(0f,255f)
            val x0=floor(fx).toInt(); val y0=floor(fy).toInt(); val wx=fx-x0; val wy=fy-y0
            val a=mask[y0*256+x0]*(1-wx)+mask[y0*256+min(x0+1,255)]*wx
            val b=mask[min(y0+1,255)*256+x0]*(1-wx)+mask[min(y0+1,255)*256+min(x0+1,255)]*wx
            if(a*(1-wy)+b*wy>0f) { val i=y*source.width+x; val c=pixels[i]
                pixels[i]=android.graphics.Color.rgb(((c shr 16 and 255)+50)/2,
                    ((c shr 8 and 255)+120)/2,((c and 255)+220)/2) }
        }
        val overlay=Bitmap.createBitmap(pixels,source.width,source.height,Bitmap.Config.ARGB_8888)
        source.recycle()
        File(root,"android_overlay.png").outputStream().use { overlay.compress(Bitmap.CompressFormat.PNG,100,it) }
        runOnUiThread { if(!isDestroyed) picture.setImageBitmap(overlay) else overlay.recycle() }
        note("Prueba terminada · ${report.getLong("elapsedMs")} ms\n"+
            "Coincidencia con referencia: ${"%.3f".format(agreement*100)}%\n"+
            "Es comparación de ejecución, no precisión óptica.\nResultados: ${root.absolutePath}")
    }
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
}
