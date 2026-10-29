package com.dg.precaldnp.ui

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** SAM2 evidence experiment: all alternatives survive; no scale/FIL/metric authority. */
object Sam2Evidence3250 {
    private const val TAG = "SAM2_EVIDENCE3250"
    private const val MODEL_SIZE = 1024
    private const val MASK_SIZE = 256
    private const val SQUARE_CONTEXT_SCALE = 1.25f
    private const val REL_PATH = "Pictures/PrecalDNP/DEBUG"

    data class NegativePoint3250(val name: String, val point: PointF, val source: String)
    data class Eye3250(val name: String, val pupil: PointF, val real: Boolean, val roi: Rect,
                       val negativePoints: List<NegativePoint3250> = emptyList())
    data class Summary3250(val status: String, val masks: Int, val elapsedMs: Long, val reason: String?)

    /** Assign by distance to the real pupil, not by left/right naming. */
    fun negativeAnchors3250(pupil: PointF, brows: List<List<PointF>>, cheeks: List<PointF>): List<NegativePoint3250> {
        if (!pupil.x.isFinite() || !pupil.y.isFinite()) return emptyList()
        fun finite(p: PointF) = p.x.isFinite() && p.y.isFinite()
        fun distance(p: PointF): Double {
            val dx = p.x.toDouble()-pupil.x; val dy = p.y.toDouble()-pupil.y
            return dx*dx+dy*dy
        }
        val brow = brows.filter { it.size >= 3 && it.all(::finite) }.map { poly ->
            PointF(poly.map { it.x.toDouble() }.average().toFloat(), poly.map { it.y.toDouble() }.average().toFloat())
        }.minByOrNull(::distance) ?: return emptyList()
        if (cheeks.size != 2 || !cheeks.all(::finite)) return emptyList()
        val cheek = cheeks.withIndex().minByOrNull { distance(it.value) } ?: return emptyList()
        return listOf(
            NegativePoint3250("CEJA", brow, "MEDIAPIPE_BROW_CENTROID"),
            NegativePoint3250("POMULO", PointF(cheek.value.x,cheek.value.y),
                "MEDIAPIPE_LANDMARK_${if (cheek.index == 0) 50 else 280}")
        )
    }

    internal fun negativeSkipReason3250(pupil: PointF, bounds: Rect, points: List<NegativePoint3250>): String? {
        if (points.size != 2 || points.map { it.name } != listOf("CEJA", "POMULO")) return "MISSING_BROW_OR_CHEEK_LANDMARKS"
        if (points.any { !it.point.x.isFinite() || !it.point.y.isFinite() }) return "NONFINITE_NEGATIVE_LANDMARK"
        if (!(points[0].point.y < pupil.y && points[1].point.y > pupil.y)) return "NEGATIVE_LANDMARK_VERTICAL_ORDER"
        val outside = points.firstOrNull { it.point.x < bounds.left || it.point.x >= bounds.right ||
            it.point.y < bounds.top || it.point.y >= bounds.bottom }
        return outside?.let { "NEGATIVE_OUTSIDE_INPUT_${it.name}" }
    }

    private fun negativesJson3250(points: List<NegativePoint3250>): JSONArray = JSONArray().also { arr ->
        points.forEach { p -> arr.put(JSONObject().put("name",p.name).put("label",0).put("source",p.source)
            .put("fullImageXY", if (p.point.x.isFinite() && p.point.y.isFinite())
                JSONArray(listOf(p.point.x,p.point.y)) else JSONObject.NULL).put("skinValidated",false)) }
    }

    /** Same still and prompts, shared context versus independent square contexts. */
    private data class InputCase3250(val name: String, val bounds: Rect, val eyes: List<Eye3250>)

    /** Already called on the capture worker. Errors are explicit in log, JSON and caller. */
    @Synchronized
    fun capture3250(ctx: Context, photo: Bitmap, eyes: List<Eye3250>): Summary3250 {
        val started = SystemClock.elapsedRealtime()
        val stamp = System.currentTimeMillis().toString()
        val report = JSONObject().put("capture", stamp).put("model", "sam2.1_hiera_tiny")
            .put("photoWidth", photo.width).put("photoHeight", photo.height)
            .put("modelInputShape", JSONArray(listOf(1, 3, MODEL_SIZE, MODEL_SIZE)))
            .put("modelScoreIsOpticalConfidence", false).put("filModified", false)
            .put("scaleChanged", false).put("metricsAuthorized", false)
            .put("rgbEvidenceReplaced", false).put("automaticWinner", JSONObject.NULL)
            .put("postprocessing", "none").put("logitThreshold", 0.0)
            .put("squareContextScale", SQUARE_CONTEXT_SCALE.toDouble())
            .put("squareSource", "ORIGINAL_STILL_RGB")
            .put("preprocessing", "RGB_TORCHVISION_BILINEAR_ANTIALIAS_NORMALIZED")
        val inputAudits = JSONArray()
        report.put("inputs", inputAudits)
        var activeInput: JSONObject? = null
        var emitted = 0
        var skippedPrompts = 0
        return try {
            check(Looper.myLooper() != Looper.getMainLooper()) { "SAM2 requires capture worker" }
            val realEyes = eyes.filter { it.real }
            report.put("eyes", JSONArray().also { arr -> eyes.forEach { eye ->
                arr.put(JSONObject().put("eye", eye.name).put("realPupil", eye.real)
                    .put("status", if (eye.real) "REQUESTED" else "NOT_RUN_NO_REAL_PUPIL"))
            } })
            check(realEyes.isNotEmpty()) { "NO_REAL_PUPILS" }
            val shared = Rect(realEyes.first().roi)
            realEyes.drop(1).forEach { shared.union(it.roi) }
            check(shared.intersect(0, 0, photo.width, photo.height) && shared.width() > 16 && shared.height() > 16) {
                "INVALID_SHARED_ROI"
            }
            // The general FACE crop already applies 0.90; no second width cut.
            report.put("roi", rectJson3250(shared)).put("roiWidthPolicy", "INHERIT_GENERAL_FACE_ROIS")
                .put("roiAdditionalWidthScale", 1.0)
            val cases = mutableListOf(InputCase3250("SHARED", shared, realEyes))
            for (eye in realEyes) {
                val square = Sam2SquareCrop3250.bounds(
                    eye.roi.left, eye.roi.top, eye.roi.right, eye.roi.bottom,
                    photo.width, photo.height, SQUARE_CONTEXT_SCALE
                )
                cases.add(InputCase3250("${eye.name}_SQUARE", Rect(square[0], square[1], square[2], square[3]), listOf(eye)))
            }
            for (inputCase in cases) {
                val bounds = inputCase.bounds
                inputAudits.put(JSONObject().put("input", inputCase.name).put("status", "NOT_RUN")
                    .put("roi", rectJson3250(bounds)).put("width", bounds.width()).put("height", bounds.height())
                    .put("square", bounds.width() == bounds.height())
                    .put("modelToFullImage", JSONArray(listOf(
                        bounds.width().toDouble()/MODEL_SIZE, 0.0, bounds.left.toDouble(),
                        0.0, bounds.height().toDouble()/MODEL_SIZE, bounds.top.toDouble()
                    ))))
            }
            val models = modelFiles3250(ctx)
            report.put("encoderSha256", models.third.getJSONObject("files").getJSONObject("encoder.onnx").getString("sha256"))
            report.put("decoderSha256", models.third.getJSONObject("files").getJSONObject("decoder.onnx").getString("sha256"))
            val modelStarted = SystemClock.elapsedRealtime()
            Engine3250(models.first, models.second).use { engine ->
                report.put("sessionLoadMs", SystemClock.elapsedRealtime() - modelStarted)
                // Sessions are shared; image tensors/features are released before the next input.
                for ((caseIndex, inputCase) in cases.withIndex()) {
                    val inputStarted = SystemClock.elapsedRealtime()
                    val audit = inputAudits.getJSONObject(caseIndex)
                    activeInput = audit
                    audit.put("status", "RUNNING")
                    val bounds = inputCase.bounds
                    inputCase.eyes.forEach { eye ->
                        require(bounds.contains(eye.pupil.x.toInt(), eye.pupil.y.toInt())) { "PUPIL_OUTSIDE_${inputCase.name}_${eye.name}" }
                    }
                    Log.i(TAG, "SAM2_INPUT_ROI3250 input=${inputCase.name} source=ORIGINAL_STILL_RGB " +
                        "inputBounds=$bounds inputWidthPx=${bounds.width()} inputHeightPx=${bounds.height()} " +
                        "modelInput=1024x1024 additionalWidthScale=1.0")
                    val crop = Bitmap.createBitmap(photo, bounds.left, bounds.top, bounds.width(), bounds.height())
                    try {
                        audit.put("sourceRgbUri", saveBitmap3250(ctx, crop, "SAM2_${stamp}_${inputCase.name}_INPUT_RGB.png"))
                        val pixels = IntArray(crop.width * crop.height)
                        crop.getPixels(pixels, 0, crop.width, 0, 0, crop.width, crop.height)
                        val preprocessStarted = SystemClock.elapsedRealtime()
                        val input = Sam2Input3250.toChw(pixels, crop.width, crop.height)
                        audit.put("preprocessMs", SystemClock.elapsedRealtime() - preprocessStarted)
                        // De-normalized display-only view of the actual tensor; never fed back to the encoder.
                        val preview = tensorPreview3250(input)
                        try {
                            audit.put("input1024Uri", saveBitmap3250(ctx, preview, "SAM2_${stamp}_${inputCase.name}_INPUT1024_RGB.png"))
                        } finally { preview.recycle() }
                        val alternatives = JSONArray()
                        audit.put("prompts", alternatives)
                        val encoderStarted = SystemClock.elapsedRealtime()
                        engine.withImage3250(input) { features ->
                            val encoderMs = SystemClock.elapsedRealtime() - encoderStarted
                            audit.put("encoderMs", encoderMs)
                            Log.i(TAG, "SAM2_ENCODER3250 input=${inputCase.name} elapsedMs=$encoderMs")
                            for (eye in inputCase.eyes) {
                                val px = eye.pupil.x - bounds.left
                                val py = eye.pupil.y - bounds.top
                                val er = Rect(eye.roi)
                                check(er.intersect(bounds)) { "EYE_ROI_EMPTY_${inputCase.name}_${eye.name}" }
                                for (kind in listOf("PUPIL", "PUPIL_BOX", "PUPIL_NEG2")) {
                                    val boxed = kind == "PUPIL_BOX"
                                    val negativePoints = if (kind == "PUPIL_NEG2") eye.negativePoints else emptyList()
                                    val promptName = "${inputCase.name}_${eye.name}_$kind"
                                    val item = JSONObject().put("prompt", promptName)
                                        .put("pupilFullImage", JSONArray(listOf(eye.pupil.x, eye.pupil.y)))
                                        .put("negativePrompts", negativesJson3250(negativePoints))
                                    if (kind == "PUPIL_NEG2") {
                                        val skipReason = negativeSkipReason3250(eye.pupil, bounds, negativePoints)
                                        if (skipReason != null) {
                                            skippedPrompts++
                                            item.put("status", "SKIPPED").put("reason",skipReason)
                                            alternatives.put(item)
                                            Log.w(TAG, "SAM2_PROMPT_SKIPPED3250 prompt=$promptName reason=$skipReason pointsClamped=false")
                                            continue
                                        }
                                    }
                                    val coords = ArrayList<Float>()
                                    val labels = ArrayList<Long>()
                                    if (boxed) {
                                        coords.add((er.left - bounds.left).toFloat() / crop.width * MODEL_SIZE)
                                        coords.add((er.top - bounds.top).toFloat() / crop.height * MODEL_SIZE)
                                        coords.add((er.right - bounds.left).toFloat() / crop.width * MODEL_SIZE)
                                        coords.add((er.bottom - bounds.top).toFloat() / crop.height * MODEL_SIZE)
                                        labels.add(2L); labels.add(3L)
                                    }
                                    coords.add(px / crop.width * MODEL_SIZE)
                                    coords.add(py / crop.height * MODEL_SIZE)
                                    labels.add(1L)
                                    for (negative in negativePoints) {
                                        coords.add((negative.point.x-bounds.left)/crop.width*MODEL_SIZE)
                                        coords.add((negative.point.y-bounds.top)/crop.height*MODEL_SIZE)
                                        labels.add(0L)
                                    }
                                    val decoded = engine.decode3250(features, coords.toFloatArray(), labels.toLongArray())
                                    item.put("status", "OK").put("boxFullImage", if (boxed) rectJson3250(er) else JSONObject.NULL)
                                        .put("pointCoordsModel", JSONArray(coords)).put("pointLabels", JSONArray(labels))
                                        .put("decodeMs", decoded.elapsedMs).put("target", "UNKNOWN_REGION_NOT_VALIDATED_INNER")
                                    val candidates = JSONArray()
                                    for (index in 0 until 3) {
                                        val low = decoded.logits.copyOfRange(index * MASK_SIZE * MASK_SIZE, (index + 1) * MASK_SIZE * MASK_SIZE)
                                        val mask = resizeMask3250(low, crop.width, crop.height)
                                        val base = "SAM2_${stamp}_${promptName}_A${index + 1}"
                                        val rawBmp = Bitmap.createBitmap(crop.width, crop.height, Bitmap.Config.ARGB_8888)
                                        val binary = IntArray(mask.size) { if (mask[it]) Color.WHITE else Color.BLACK }
                                        rawBmp.setPixels(binary, 0, crop.width, 0, 0, crop.width, crop.height)
                                        val maskUri = try { saveBitmap3250(ctx, rawBmp, "${base}_MASK.png") } finally { rawBmp.recycle() }
                                        val negativeLocal = negativePoints.map { it.name to PointF(it.point.x-bounds.left,it.point.y-bounds.top) }
                                        val overlay = overlay3250(crop, pixels, mask, px, py, promptName, index, decoded.quality[index], negativeLocal)
                                        val overlayUri = try { saveBitmap3250(ctx, overlay, "${base}_RGB.png") } finally { overlay.recycle() }
                                        candidates.put(JSONObject().put("alternative", index + 1)
                                            .put("predictedQuality", decoded.quality[index].toDouble())
                                            .put("pixels", mask.count { it }).put("validatedInner", false)
                                            .put("maskUri", maskUri).put("overlayUri", overlayUri))
                                        emitted++
                                    }
                                    item.put("alternatives", candidates)
                                    alternatives.put(item)
                                    Log.i(TAG, "prompt=$promptName alternatives=3 quality=${decoded.quality.joinToString()} opticalConfidence=false")
                                }
                            }
                        }
                    } finally { if (crop !== photo) crop.recycle() }
                    audit.put("status", "OK_EVIDENCE_ONLY").put("elapsedMs", SystemClock.elapsedRealtime()-inputStarted)
                    activeInput = null
                }
            }
            report.put("status", "OK_EVIDENCE_ONLY").put("emittedMasks", emitted).put("skippedPrompts",skippedPrompts)
            val elapsed = SystemClock.elapsedRealtime() - started
            report.put("elapsedMs", elapsed)
            saveText3250(ctx, "SAM2_${stamp}_AUDIT.json", report.toString(2))
            Log.i(TAG, "status=OK_EVIDENCE_ONLY inputs=${cases.size} masks=$emitted skippedPrompts=$skippedPrompts elapsedMs=$elapsed automaticWinner=NONE metricsAuthorized=false")
            Summary3250("OK_EVIDENCE_ONLY", emitted, elapsed, null)
        } catch (e: Exception) {
            val elapsed = SystemClock.elapsedRealtime() - started
            activeInput?.put("status", "ERROR")?.put("error", "${e.javaClass.simpleName}: ${e.message}")
            report.put("status", "ERROR").put("error", "${e.javaClass.simpleName}: ${e.message}")
                .put("emittedMasks", emitted).put("elapsedMs", elapsed)
            runCatching { saveText3250(ctx, "SAM2_${stamp}_ERROR.json", report.toString(2)) }
                .onFailure { Log.e(TAG, "auditSaveFailed=true", it) }
            Log.e(TAG, "status=ERROR reason=${e.message} masks=$emitted fallbackMask=false", e)
            Summary3250("ERROR", emitted, elapsed, e.message)
        }
    }

    private fun rectJson3250(rect: Rect) = JSONArray(listOf(rect.left, rect.top, rect.right, rect.bottom))

    private fun tensorPreview3250(input: FloatArray): Bitmap {
        val plane = MODEL_SIZE * MODEL_SIZE
        val mean = floatArrayOf(.485f, .456f, .406f)
        val std = floatArrayOf(.229f, .224f, .225f)
        val pixels = IntArray(plane) { i ->
            val r = ((input[i]*std[0]+mean[0])*255f).roundToInt().coerceIn(0,255)
            val g = ((input[plane+i]*std[1]+mean[1])*255f).roundToInt().coerceIn(0,255)
            val b = ((input[2*plane+i]*std[2]+mean[2])*255f).roundToInt().coerceIn(0,255)
            Color.rgb(r,g,b)
        }
        return Bitmap.createBitmap(pixels, MODEL_SIZE, MODEL_SIZE, Bitmap.Config.ARGB_8888)
    }

    private fun modelFiles3250(ctx: Context): Triple<File, File, JSONObject> {
        val manifest = try {
            ctx.assets.open("sam2/manifest.json").bufferedReader().use { JSONObject(it.readText()) }
        } catch (e: Exception) {
            throw IllegalStateException("SAM2: faltan modelos en app/src/main/assets/sam2 (manifest.json)", e)
        }
        require(manifest.getString("format") == "dnpxia-sam2-image-v1") { "SAM2_MANIFEST_FORMAT" }
        require(manifest.getString("dtype") == "float32") { "SAM2_MODEL_DTYPE" }
        val version = listOf("encoder.onnx", "decoder.onnx").joinToString("_") {
            val hash = manifest.getJSONObject("files").getJSONObject(it).getString("sha256")
            require(hash.matches(Regex("[0-9a-f]{64}"))) { "SAM2_MANIFEST_HASH" }
            hash.take(12)
        }
        val root = File(ctx.filesDir, "models/sam2/$version").apply { mkdirs() }
        for (name in listOf("encoder.onnx", "decoder.onnx")) {
            val dest = File(root, name)
            if (!dest.exists()) {
                val temp = File(root, "$name.partial")
                try {
                    ctx.assets.open("sam2/$name").use { source -> temp.outputStream().use { source.copyTo(it) } }
                    check(temp.renameTo(dest)) { "SAM2_MODEL_INSTALL_FAILED_$name" }
                } catch (e: Exception) {
                    temp.delete()
                    throw IllegalStateException("SAM2: faltan modelos en app/src/main/assets/sam2 ($name)", e)
                }
            }
        }
        for (name in listOf("encoder.onnx", "decoder.onnx")) {
            val file = File(root, name)
            val spec = manifest.getJSONObject("files").getJSONObject(name)
            require(file.length() == spec.getLong("bytes")) { "SAM2_MODEL_SIZE_$name" }
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { stream ->
                val block = ByteArray(1024 * 1024)
                while (true) { val n = stream.read(block); if (n < 0) break; md.update(block, 0, n) }
            }
            val hash = md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
            require(hash == spec.getString("sha256")) { "SAM2_MODEL_HASH_$name" }
        }
        return Triple(File(root, "encoder.onnx"), File(root, "decoder.onnx"), manifest)
    }

    private data class Decoded3250(val logits: FloatArray, val quality: FloatArray, val elapsedMs: Long)

    private class Engine3250(encoderFile: File, decoderFile: File) : Closeable {
        private val env = OrtEnvironment.getEnvironment()
        private val encoder: OrtSession
        private val decoder: OrtSession
        init {
            val options = OrtSession.SessionOptions()
            try {
                options.setIntraOpNumThreads(2)
                options.setInterOpNumThreads(1)
                options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                encoder = env.createSession(encoderFile.absolutePath, options)
                decoder = try { env.createSession(decoderFile.absolutePath, options) }
                    catch (e: Exception) { encoder.close(); throw e }
            } finally { options.close() }
        }
        fun withImage3250(input: FloatArray, body: (OrtSession.Result) -> Unit) {
            OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, 3, 1024, 1024)).use { tensor ->
                encoder.run(mapOf("image" to tensor)).use { features -> body(features) }
            }
        }
        fun decode3250(features: OrtSession.Result, coords: FloatArray, labels: LongArray): Decoded3250 {
            val started = SystemClock.elapsedRealtime()
            OnnxTensor.createTensor(env, FloatBuffer.wrap(coords), longArrayOf(1, labels.size.toLong(), 2)).use { xy ->
                OnnxTensor.createTensor(env, LongBuffer.wrap(labels), longArrayOf(1, labels.size.toLong())).use { ll ->
                    val inputs = linkedMapOf("point_coords" to xy, "point_labels" to ll)
                    for (name in listOf("image_embed", "high_res_0", "high_res_1")) {
                        inputs[name] = features.get(name).orElseThrow { IllegalStateException("SAM2_MISSING_$name") } as OnnxTensor
                    }
                    decoder.run(inputs).use { result ->
                        fun floats(name: String, count: Int): FloatArray {
                            val tensor = result.get(name).orElseThrow { IllegalStateException("SAM2_MISSING_$name") } as OnnxTensor
                            val buffer = tensor.floatBuffer ?: error("SAM2_OUTPUT_TYPE_$name")
                            require(buffer.remaining() == count) { "SAM2_OUTPUT_SHAPE_$name" }
                            return FloatArray(count).also { buffer.get(it) }
                        }
                        return Decoded3250(floats("low_res_masks", 3*256*256), floats("quality", 3), SystemClock.elapsedRealtime()-started)
                    }
                }
            }
        }
        override fun close() { try { decoder.close() } finally { encoder.close() } }
    }

    private fun resizeMask3250(low: FloatArray, w: Int, h: Int): BooleanArray {
        val out = BooleanArray(w*h)
        for (y in 0 until h) {
            val fy = ((y+.5f)*256/h-.5f).coerceIn(0f,255f)
            val y0 = floor(fy).toInt(); val y1 = min(y0+1,255); val wy = fy-y0
            for (x in 0 until w) {
                val fx = ((x+.5f)*256/w-.5f).coerceIn(0f,255f)
                val x0 = floor(fx).toInt(); val x1 = min(x0+1,255); val wx = fx-x0
                val a = low[y0*256+x0]*(1-wx)+low[y0*256+x1]*wx
                val b = low[y1*256+x0]*(1-wx)+low[y1*256+x1]*wx
                out[y*w+x] = a*(1-wy)+b*wy > 0f
            }
        }
        return out
    }

    private fun overlay3250(crop: Bitmap, pixels: IntArray, mask: BooleanArray, px: Float, py: Float,
                            prompt: String, index: Int, score: Float,
                            negatives: List<Pair<String,PointF>> = emptyList()): Bitmap {
        val w = crop.width; val h = crop.height
        val colored = pixels.copyOf()
        for (i in colored.indices) if (mask[i]) {
            val x = i%w; val y = i/w
            val boundary = x==0 || y==0 || x==w-1 || y==h-1 ||
                !mask[i-1] || !mask[i+1] || !mask[i-w] || !mask[i+w]
            val c = pixels[i]
            colored[i] = if (boundary) Color.rgb(255,100,20) else
                Color.rgb((Color.red(c)*.65f).toInt(),(Color.green(c)*.65f+220*.35f).toInt(),(Color.blue(c)*.65f+255*.35f).toInt())
        }
        val out = Bitmap.createBitmap(w, h+58, Bitmap.Config.ARGB_8888)
        out.setPixels(colored,0,w,0,58,w,h)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.WHITE; textSize=15f }
        canvas.drawText("SAM2 $prompt A${index+1} score=$score",8f,20f,paint)
        canvas.drawText("EVIDENCIA: INNER sin validar / sin escala ni metricas",8f,43f,paint)
        paint.color=Color.GREEN
        canvas.drawCircle(px,py+58,3f,paint)
        paint.color=Color.RED; paint.strokeWidth=2f; paint.textSize=12f
        for ((name,p) in negatives) {
            val y=p.y+58
            canvas.drawLine(p.x-5,y,p.x+5,y,paint)
            canvas.drawLine(p.x,y-5,p.x,y+5,paint)
            canvas.drawText(name,p.x+6,y-6,paint)
        }
        return out
    }

    private fun saveBitmap3250(ctx: Context, bmp: Bitmap, name: String): String {
        return save3250(ctx,name,"image/png") { stream -> check(bmp.compress(Bitmap.CompressFormat.PNG,100,stream)) { "SAM2_PNG_COMPRESS" } }
    }
    private fun saveText3250(ctx: Context, name: String, text: String): String =
        save3250(ctx,name,"application/json") { it.write(text.toByteArray(Charsets.UTF_8)) }

    private fun save3250(ctx: Context, name: String, mime: String, write: (java.io.OutputStream)->Unit): String {
        val resolver=ctx.contentResolver
        val collection=if (mime=="image/png") MediaStore.Images.Media.EXTERNAL_CONTENT_URI else MediaStore.Files.getContentUri("external")
        val values=ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,name); put(MediaStore.MediaColumns.MIME_TYPE,mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH,if (mime=="image/png") REL_PATH else "Documents/PrecalDNP/DEBUG")
            put(MediaStore.MediaColumns.IS_PENDING,1)
        }
        val uri=resolver.insert(collection,values) ?: error("SAM2_MEDIASTORE_INSERT_$name")
        try {
            (resolver.openOutputStream(uri) ?: error("SAM2_MEDIASTORE_STREAM_$name")).use(write)
            resolver.update(uri,ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) },null,null)
            return uri.toString()
        } catch (e: Exception) { resolver.delete(uri,null,null); throw e }
    }
}

/** Separable antialiased bilinear resize matching torchvision's image preprocessing. */
internal object Sam2Input3250 {
    private data class Tap(val first: Int, val weights: FloatArray)
    private fun taps(source: Int): List<Tap> {
        val scale=source/1024.0
        val support=max(1.0,scale)
        return (0 until 1024).map { dest ->
            val center=(dest+.5)*scale-.5
            val first=max(0,ceil(center-support).toInt())
            val last=min(source-1,floor(center+support).toInt())
            val weights=FloatArray(last-first+1) { j -> max(0.0,1-abs(first+j-center)/support).toFloat() }
            val total=weights.sum()
            for (i in weights.indices) weights[i]/=total
            Tap(first,weights)
        }
    }
    fun toChw(pixels: IntArray, width: Int, height: Int): FloatArray {
        require(width>0 && height>0 && pixels.size==width*height)
        val xs=taps(width); val ys=taps(height)
        val horizontal=FloatArray(height*1024*3)
        for (y in 0 until height) for (x in 0 until 1024) {
            val tap=xs[x]; val offset=(y*1024+x)*3
            for (j in tap.weights.indices) {
                val p=pixels[y*width+tap.first+j]; val weight=tap.weights[j]/255f
                horizontal[offset]+=((p ushr 16) and 255)*weight
                horizontal[offset+1]+=((p ushr 8) and 255)*weight
                horizontal[offset+2]+=(p and 255)*weight
            }
        }
        val mean=floatArrayOf(.485f,.456f,.406f); val std=floatArrayOf(.229f,.224f,.225f)
        val out=FloatArray(3*1024*1024)
        for (y in 0 until 1024) for (x in 0 until 1024) for (c in 0..2) {
            val tap=ys[y]; var value=0f
            for (j in tap.weights.indices) value+=horizontal[((tap.first+j)*1024+x)*3+c]*tap.weights[j]
            out[c*1024*1024+y*1024+x]=(value-mean[c])/std[c]
        }
        return out
    }
}

