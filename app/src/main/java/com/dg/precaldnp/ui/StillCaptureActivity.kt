package com.dg.precaldnp.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.ImageFormat
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.util.Size
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import com.dg.precaldnp.R
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.overlay.OverlayGuide75View
import com.dg.precaldnp.vision.LensTracer
import com.dg.precaldnp.vision.RefCalibrator75
import com.dg.precaldnp.vision.TemplateGeometryRectifier3250
import com.dg.precaldnp.vision.TemplateGeometryResult3250
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import org.opencv.core.Size as CvSize


@Suppress("DEPRECATION", "SameParameterValue")
class StillCaptureActivity : ComponentActivity() {

    companion object {
        private const val TAG = "Precal/StillBlend"
        // Zoom inicial moderado
        private const val START_ZOOM_RATIO = 1f
    }

    private lateinit var previewView: PreviewView
    private lateinit var overlay: OverlayGuide75View
    private lateinit var tvHint: TextView
    private lateinit var btnCapturar: ImageButton

    // ====== Overlay de espera (solo “cartelito” mientras procesa) ======
    private lateinit var processingOverlay: FrameLayout
    private lateinit var processingText: TextView

    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var cameraId: String = "back"
    private var zoomRatio: Float = 1f

    private val exec: Executor by lazy { ContextCompat.getMainExecutor(this) }
    private val bgExec = Executors.newSingleThreadExecutor()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera() else {
            Toast.makeText(this, getString(R.string.permissions_camera_required), Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_still_capture)
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.root))

        previewView = findViewById(R.id.previewView)
        overlay = findViewById(R.id.overlayGuide)
        tvHint = findViewById(R.id.tvHint)
        btnCapturar = findViewById(R.id.btnCapturar)

        tvHint.text = getString(R.string.capture_hint)
        btnCapturar.setOnClickListener { takePhoto() }

        // Guía inicial centrada (por si aún no detectamos el aro)
        overlay.post { overlay.setCircleNormalized(0.5f, 0.5f, 0.35f) }
        overlay.bringToFront()

        // ====== crea el “cartelito” de espera por arriba de TODO ======
        setupProcessingOverlay()

        checkPermissionAndStart()
    }

    override fun onDestroy() {
        super.onDestroy()
        bgExec.shutdownNow()
    }

    private fun setupProcessingOverlay() {
        val root = findViewById<ViewGroup>(android.R.id.content)

        processingOverlay = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(0xAA000000.toInt()) // negro semi-transparente
            visibility = View.GONE
            isClickable = true // bloquea taps mientras procesa
            isFocusable = true
        }

        val density = resources.displayMetrics.density
        val pad = (20f * density).toInt()

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            // gris muy oscuro semi opaco
            setBackgroundColor(0xCC111111.toInt())
        }

        val pb = ProgressBar(this).apply {
            isIndeterminate = true
        }

        processingText = TextView(this).apply {
            text = getString(R.string.capture_processing)
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, (10f * density).toInt(), 0, 0)
        }

        card.addView(pb)
        card.addView(processingText)

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER }

        processingOverlay.addView(card, lp)
        root.addView(processingOverlay)
        processingOverlay.bringToFront()
    }

    private fun showProcessing(show: Boolean, message: String = getString(R.string.capture_processing)) {
        runOnUiThread {
            processingText.text = message
            processingOverlay.visibility = if (show) View.VISIBLE else View.GONE
            btnCapturar.isEnabled = !show
        }
    }

    private fun checkPermissionAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val cameraProvider = providerFuture.get()
            cameraProvider.unbindAll()

            // PREVIEW liviana 4:3 para rendimiento (NO afecta captura final)
            val preview = Preview.Builder()
                .setTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
                .setTargetResolution(Size(1280, 960))
                .build()
                .also { it.surfaceProvider = previewView.surfaceProvider }

            // CAPTURA en ALTA calidad (sin fijar resolución para que use la nativa alta)
            imageCapture = ImageCapture.Builder()
                .setTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
                // .setTargetResolution(Size(2048, 1536)) // <- si querés forzar 4:3 alta
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setJpegQuality(100)
                .build()

            // ANALYSIS liviano para overlay del aro 75
            val analysis = ImageAnalysis.Builder()
                .setTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
                .setTargetResolution(Size(640, 480))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .apply { setAnalyzer(bgExec, Guide75Analyzer(overlay)) }

            camera = cameraProvider.bindToLifecycle(
                this,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageCapture,
                analysis
            )

            camera?.let { cam ->
                cameraId = runCatching { Camera2CameraInfo.from(cam.cameraInfo).cameraId }
                    .getOrElse { "back" }

                zoomRatio = cam.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                cam.cameraInfo.zoomState.observe(this, Observer { zs ->
                    zoomRatio = zs?.zoomRatio ?: 1f
                })

                // Zoom inicial moderado
                runCatching { cam.cameraControl.setZoomRatio(START_ZOOM_RATIO) }
                    .onFailure { Log.w(TAG, "Zoom no soportado: ${it.message}") }

                // IMPORTANTE: dejamos AF continuo por defecto (sin forzar LENS_FOCUS_DISTANCE)
                // Evita desenfoque si la hoja no está exactamente a macro fijo.
            }
        }, exec)
    }

    private fun takePhoto() {
        val capture = imageCapture ?: return

        showProcessing(true, getString(R.string.capture_processing))
        PrecalBurst3250.run3250(
            ctx3250 = this,
            imageCapture3250 = capture,
            callbackExecutor3250 = exec,
            bgExecutor3250 = bgExec,
            cfg3250 = PrecalBurst3250.Config3250(maxShots3250 = 3, delayMs3250 = 180L, maxDecodeDim3250 = 2800)
        ) { result3250 ->
            val selected3250 = result3250.selected3250
            if (selected3250 == null) {
                showProcessing(false)
                Toast.makeText(this, getString(R.string.errors_capture), Toast.LENGTH_LONG).show()
                return@run3250
            }
            bgExec.execute {
                processTemplateGeometry(
                    uri = selected3250.uri3250,
                    templateGeometry = selected3250.geometry3250
                )
            }
        }
    }

    // ===== Pipeline: guía 75 → px/mm (RefCalibrator75 o fallback Hough con guardas) → trazo → Results
    private fun processPhoto(uri: Uri) {
        // Como el viejo: mayor tamaño = borde más limpio
        val bmp = decodeBitmap(uri, maxDim = 2800)
            ?: return runOnUi {
                showProcessing(false)
                Toast.makeText(
                    this,
                    getString(R.string.errors_load_photo),
                    Toast.LENGTH_LONG
                ).show()
                finish()
            }

        val templateGeometry = TemplateGeometryRectifier3250.rectify(bmp)
        runCatching { bmp.recycle() }
        processTemplateGeometry(uri, templateGeometry)
    }

    private fun processTemplateGeometry(uri: Uri, templateGeometry: TemplateGeometryResult3250) {
        val rectifiedBmp = templateGeometry.rectifiedBitmap

        if (!templateGeometry.ok || rectifiedBmp == null) {
            Log.w(TAG, "TemplateGeometryRectifier3250 rechazado: ${templateGeometry.reason}")
            return runOnUi {
                showProcessing(false)
                Toast.makeText(this, getString(R.string.capture_no_ref_guide), Toast.LENGTH_LONG)
                    .show()
                finish()
            }
        }

        val pxPerMm = templateGeometry.pxPerMmUsed.toFloat()
        val ref = templateGeometry.toRef75()
        val rectifiedUri = saveRectifiedBitmap(rectifiedBmp)

        Log.d(
            TAG,
            "PAPER_SCALE_SAVE3250 pxPerMm=%.4f pxPerMmX=%.4f pxPerMmY=%.4f " +
                    "templateVersion=%s cameraId=%s zoom=%.3f imageW=%d imageH=%d " +
                    "orientation=rectified confidence=%.4f"
                .format(
                    templateGeometry.pxPerMmUsed,
                    templateGeometry.pxPerMmMarkersX,
                    templateGeometry.pxPerMmMarkersY,
                    templateGeometry.templateVersion,
                    cameraId,
                    zoomRatio,
                    rectifiedBmp.width,
                    rectifiedBmp.height,
                    templateGeometry.confidence
                )
        )

        if (!pxPerMm.isFinite() || pxPerMm <= 0f) {
            return runOnUi {
            showProcessing(false)
            Toast.makeText(this, getString(R.string.capture_no_ref_guide), Toast.LENGTH_LONG)
                .show()
            finish()
            }
        }

        val metrics = LensTracer.trace(
            bitmap = rectifiedBmp,
            pxPerMm = pxPerMm,
            cameraId = cameraId,
            zoom = zoomRatio,
            refCircle = ref

        ) ?: return runOnUi {
            showProcessing(false)
            Toast.makeText(this, getString(R.string.capture_trace_failed), Toast.LENGTH_LONG)
                .show()
            finish()
        }

        val outlinePx = metrics.outlineBuf.map { (x, y) -> android.graphics.PointF(x, y) }

        val shapeTrace = ShapeTraceResult(
            pxPerMm = metrics.pxPerMm,
            srcWidth = metrics.bufW,
            srcHeight = metrics.bufH,
            outlinePx = outlinePx,
            bboxWidthMm = null,
            bboxHeightMm = null,
            sharpness = metrics.sharpness,
            imageUri = rectifiedUri ?: uri
        )

        runOnUi {
            showProcessing(false)
            val intent = Intent(this, ResultsPrecalActivity::class.java)
                .putExtra(ResultsPrecalActivity.EXTRA_SHAPE_TRACE, shapeTrace)
                .putExtra(ResultsPrecalActivity.EXTRA_PRECAL_METRICS, metrics)
            startActivity(intent)
            finish()
        }
    }

    private fun TemplateGeometryResult3250.toRef75(): RefCalibrator75.Ref75 {
        val c = circleCenterRectified ?: android.graphics.PointF(
            rectifiedBitmap?.width?.times(0.5f) ?: 0f,
            rectifiedBitmap?.height?.times(0.5f) ?: 0f
        )
        val r = (circleDiameterPx * 0.5).takeIf { it.isFinite() && it > 0.0 }
            ?: (0.5 * TemplateGeometryRectifier3250.CIRCLE_DIAMETER_MM * pxPerMmUsed)
        val barMid = barEndpointsRectified?.let { (a, b) ->
            android.graphics.PointF((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)
        }
        val barLenMm = if (barLengthPx.isFinite() && pxPerMmUsed > 1e-6) {
            (barLengthPx / pxPerMmUsed).toFloat()
        } else {
            null
        }
        return RefCalibrator75.Ref75(
            pxPerMm = pxPerMmUsed.toFloat(),
            cx = c.x,
            cy = c.y,
            rPx = r.toFloat(),
            thetaPageDeg = 0f,
            barMidX = barMid?.x,
            barMidY = barMid?.y,
            barLenMm = barLenMm,
            coverageCircle = confidence.toFloat(),
            sharpness = 0f,
            confidence = confidence.toFloat(),
            pxPerMmX = pxPerMmMarkersX.toFloat(),
            pxPerMmY = pxPerMmMarkersY.toFloat()
        )
    }

    private fun saveRectifiedBitmap(bmp: Bitmap): Uri? {
        return try {
            val name = "PRECAL_RECTIFIED_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                .format(System.currentTimeMillis()) + ".png"
            val dir = File(cacheDir, "precal_rectified").apply { mkdirs() }
            val file = File(dir, name)
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            Uri.fromFile(file)
        } catch (t: Throwable) {
            Log.w(TAG, "No se pudo guardar rectificada: ${t.message}")
            null
        }
    }

    // ================= Helpers =================
    @SuppressLint("UseKtx")
    private fun decodeBitmap(uri: Uri, maxDim: Int = 2200): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.isMutableRequired = false
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val scale = if (w >= h) maxDim.toFloat() / w else maxDim.toFloat() / h
                if (scale < 1f) decoder.setTargetSize((w * scale).toInt(), (h * scale).toInt())
            }
        } catch (_: Throwable) { null }
    }

    private inline fun runOnUi(crossinline action: () -> Unit) {
        runOnUiThread { action() }
    }
}

/**
 * Analyzer en vivo para detectar el aro Ø75 en el papel y mover el overlay.
 */
private class Guide75Analyzer(
    private val overlay: OverlayGuide75View
) : ImageAnalysis.Analyzer {

    private var bufW: Int = 0
    private var bufH: Int = 0

    // Estado para estabilizar la detección
    private var lastCx = 0f
    private var lastCy = 0f
    private var lastR = 0f
    private var hasLast = false
    private var stableCount = 0

    override fun analyze(image: ImageProxy) {
        try {
            if (image.format != ImageFormat.YUV_420_888) {
                image.close(); return
            }

            val w = image.width
            val h = image.height
            if (bufW != w || bufH != h) {
                bufW = w; bufH = h
                overlay.post { overlay.setBufferSize(w, h) }
            }

            val matGray = image.toGrayMat()
            if (matGray.empty()) { image.close(); return }

            // Downscale rápido (~600 px lado mayor)
            val maxDimTarget = 600.0
            val maxSide = max(matGray.cols(), matGray.rows()).toDouble()
            val scale = if (maxSide > maxDimTarget) maxDimTarget / maxSide else 1.0

            val work = Mat()
            if (scale < 1.0) {
                Imgproc.resize(matGray, work, CvSize(matGray.cols() * scale, matGray.rows() * scale))
            } else {
                matGray.copyTo(work)
            }

            Imgproc.equalizeHist(work, work)
            Imgproc.GaussianBlur(work, work, CvSize(7.0, 7.0), 0.0)

            val highlights = Mat()
            Imgproc.threshold(work, highlights, 245.0, 255.0, Imgproc.THRESH_BINARY)
            Imgproc.morphologyEx(highlights, highlights, Imgproc.MORPH_CLOSE, Mat.ones(3, 3, CvType.CV_8U))
            work.setTo(Scalar(250.0), highlights)

            val minDim = min(work.rows(), work.cols())
            val minR = (0.18 * minDim).toInt()
            val maxR = (0.48 * minDim).toInt()

            val circles = Mat()
            Imgproc.HoughCircles(
                work, circles, Imgproc.HOUGH_GRADIENT,
                1.2, /*minDist*/ minDim * 0.6, /*param1*/ 160.0, /*param2*/ 32.0,
                minR, maxR
            )

            if (!circles.empty()) {
                val c = circles.get(0, 0)
                if (c != null) {
                    val xSmall = c[0].toFloat()
                    val ySmall = c[1].toFloat()
                    val rSmall = c[2].toFloat()

                    val invScale = if (scale < 1.0) (1.0 / scale).toFloat() else 1f
                    val cxBuf = xSmall * invScale
                    val cyBuf = ySmall * invScale
                    val rBuf = rSmall * invScale

                    if (hasLast) {
                        val dx = cxBuf - lastCx
                        val dy = cyBuf - lastCy
                        val dr = rBuf - lastR
                        val dist = hypot(dx.toDouble(), dy.toDouble())
                        val relPos = dist / min(bufW, bufH).toDouble()
                        val relR = kotlin.math.abs(dr) / rBuf.toDouble()
                        if (relPos < 0.02 && relR < 0.03) stableCount++ else stableCount = 0
                    } else {
                        stableCount = 0; hasLast = true
                    }

                    lastCx = cxBuf; lastCy = cyBuf; lastR = rBuf

                    if (stableCount >= 3) {
                        overlay.post { overlay.setCircleFromBuffer(cxBuf, cyBuf, rBuf) }
                    }
                }
            }

            work.release(); highlights.release(); circles.release(); matGray.release()
        } catch (_: Throwable) {
            // Frame perdido: ignorar
        } finally {
            image.close()
        }
    }
}

/**
 * Conversión de ImageProxy (YUV_420_888) a Mat en gris respetando rowStride.
 */
private fun ImageProxy.toGrayMat(): Mat {
    if (format != ImageFormat.YUV_420_888) return Mat()

    val yPlane = planes[0]
    val buffer = yPlane.buffer
    val rowStride = yPlane.rowStride
    val w = width
    val h = height

    val data = ByteArray(buffer.remaining())
    buffer.get(data)
    buffer.rewind()

    val mat = Mat(h, w, CvType.CV_8UC1)
    var srcPos = 0
    for (row in 0 until h) {
        mat.put(row, 0, data, srcPos, w)
        srcPos += rowStride
    }
    return mat
}
