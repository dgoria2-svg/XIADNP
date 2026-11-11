@file:Suppress("UNNECESSARY_NOT_NULL_ASSERTION")

package com.dg.precaldnp.ui

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.ImageFormat
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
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
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import com.dg.precaldnp.R
import com.dg.precaldnp.model.PhotoProjectionGeometry3250
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.overlay.OverlayGuide75View
import com.dg.precaldnp.vision.PrecalDemolensTracer3250
import com.dg.precaldnp.vision.RefCalibrator75
import com.dg.precaldnp.vision.TemplateGeometryRectifier3250
import com.dg.precaldnp.vision.TemplateGeometryResult3250
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.calib3d.Calib3d
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.MatOfPoint2f
import org.opencv.core.MatOfPoint3f
import org.opencv.core.Point
import org.opencv.core.Point3
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.math.hypot
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import org.opencv.core.Size as CvSize

// File-private: both StillCaptureActivity and the separate top-level
// Guide75Analyzer use the same nominal framing distance.
private const val TARGET_CAPTURE_DISTANCE_MM3250 = 250.0

@OptIn(ExperimentalCamera2Interop::class)
@Suppress("DEPRECATION", "SameParameterValue")
class StillCaptureActivity : ComponentActivity() {

    companion object {
        private const val TAG = "Precal/StillBlend"
        private const val START_ZOOM_RATIO = 1f
        private const val USE_PHYSICAL_DERIVED_INTRINSICS_3250 = true
        // Solo gobierna el disparo automático; la guía y su geometría son las existentes.
        // Jugoprex reference: 2 ready / 2 lost frames. Tracking already
        // requires 3 coherent Hough detections before any ready reaches here.
        private const val AUTO_SHOT_DELAY_MS3250 = 1000L
        private const val AUTO_READY_FRAMES3250 = 2
        private const val AUTO_READY_MAX_AGE_MS3250 = 1500L
        private const val AUTO_CONFIRM_RECHECK_MS3250 = 150L
        private const val AUTO_CONFIRM_TIMEOUT_MS3250 = 2500L
        private const val AUTO_LOST_FRAMES3250 = 2
    }

    private lateinit var previewView: PreviewView
    private lateinit var overlay: OverlayGuide75View
    private lateinit var tvHint: TextView
    private lateinit var btnCapturar: ImageButton

    // ====== Overlay de espera (solo “cartelito” mientras procesa) ======
    private lateinit var processingOverlay: FrameLayout
    private lateinit var processingText: TextView
    private lateinit var processingSub3250: TextView
    private var cameraProvider3250: ProcessCameraProvider? = null

    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var captureRotationDegrees3250: Int = 0
    // CameraX libera resolutionInfo al hacer unbindAll() tras la rafaga.
    // Guardar la geometria JPEG real MIENTRAS el ImageCapture aun esta enlazado.
    // Nunca suponer un recorte/rotacion predeterminados.
    private data class CaptureStreamGeometry3250(
        val widthPx3250: Int,
        val heightPx3250: Int,
        val cropRect3250: Rect,
        val rotationDegrees3250: Int
    )
    private var capturedStreamGeometry3250: CaptureStreamGeometry3250? = null
    private var captureReady3250 = false
    @Volatile private var captureBusy3250 = false
    private var autoArmed3250 = true
    private var readyFrames3250 = 0
    private var lostFrames3250 = 0
    private var firstReadyAt3250 = 0L
    private var lastReadyAt3250 = 0L
    private var autoArmedAt3250 = 0L
    private var readyConfirmedAfterArm3250 = false
    private var captureTrigger3250 = "MANUAL_UNGATED_BY_GUIDE"
    // Keep the valid flash-off FIL until a separately aligned flash-on capture succeeds.
    private var pendingFilForFront3250: PrecalBurst3250.Selected3250? = null
    private val autoShotRunnable3250 = object : Runnable {
        override fun run() {
            if (!captureReady3250 || !autoArmed3250 || captureBusy3250 ||
                imageCapture == null || isFinishing || isDestroyed) return
            val now3250 = SystemClock.uptimeMillis()
            val age3250 = now3250 - lastReadyAt3250
            val armedAge3250 = now3250 - autoArmedAt3250
            if (age3250 > AUTO_READY_MAX_AGE_MS3250 ||
                armedAge3250 > AUTO_CONFIRM_TIMEOUT_MS3250) {
                Log.w(TAG, "LIVE_GUIDE_AUTOSHOT3250 rejected=STALE_OR_UNCONFIRMED " +
                    "lastFrameAgeMs=$age3250 armedAgeMs=$armedAge3250")
                handleGuideReady3250(false)
                return
            }
            // Exigir al menos un nuevo fotograma Hough válido DESPUÉS de iniciar
            // la cuenta. Si el análisis es lento, esperar sin usar la pose antigua.
            if (!readyConfirmedAfterArm3250) {
                tvHint.postDelayed(this, AUTO_CONFIRM_RECHECK_MS3250)
                return
            }
            Log.i(TAG, "LIVE_GUIDE_AUTOSHOT3250 accepted=true readyFrames=$readyFrames3250 " +
                "readyMs=${now3250-firstReadyAt3250} freshMs=$age3250 " +
                "confirmedAfterArm=true")
            if (pendingFilForFront3250 != null) captureFrontAfterAlignment3250("AUTO_ALIGNED_A4_FRONT")
            else takePhoto3250("AUTO_ALIGNED_A4")
        }
    }
    private var cameraId: String = "back"
    private var zoomRatio: Float = 1f
    private class CameraGeometryCapture3250(
        val cameraId3250: String,
        val intrinsicsSource3250: String,
        val fxPx3250: Double,
        val fyPx3250: Double,
        val cxPx3250: Double,
        val cyPx3250: Double,
        val skewPx3250: Double,
        val distortionAndroid3250: DoubleArray,
        val preCorrectionActiveArray3250: Rect?,
        val activeArray3250: Rect?,
        val sensorOrientationDeg3250: Int?,
        val focalLengthsMm3250: FloatArray?,
        val sensorPhysicalWidthMm3250: Double?,
        val sensorPhysicalHeightMm3250: Double?,
        val pixelArrayWidthPx3250: Int?,
        val pixelArrayHeightPx3250: Int?,
        val validIntrinsics3250: Boolean
    )

    private class PhotoPose3250(
        val valid3250: Boolean,
        val rvec3250: DoubleArray,
        val rotationMatrixRowMajor3250: DoubleArray,
        val tvec3250: DoubleArray,
        val fxDecodedPx3250: Double,
        val fyDecodedPx3250: Double,
        val cxDecodedPx3250: Double,
        val cyDecodedPx3250: Double,
        val reprojectionErrorPx3250: Double
    )
    @Volatile private var cameraGeometryCapture3250: CameraGeometryCapture3250? = null

    // Project the printed 100 mm circle using real camera intrinsics.
    // Screen fitting is NOT a distance measurement.
    private fun nominalReferenceRadiusBuffer3250(
        bufferW3250: Int,
        bufferH3250: Int
    ): Float? {

        val cam3250 =
            cameraGeometryCapture3250
                ?: return null

        if (!cam3250.validIntrinsics3250) {
            return null
        }

        val sensorW3250 =
            cam3250.activeArray3250?.width()
                ?: cam3250.pixelArrayWidthPx3250
                ?: return null

        val sensorH3250 =
            cam3250.activeArray3250?.height()
                ?: cam3250.pixelArrayHeightPx3250
                ?: return null

        if (
            sensorW3250 <= 0 ||
            sensorH3250 <= 0 ||
            bufferW3250 <= 0 ||
            bufferH3250 <= 0
        ) {
            return null
        }

        val streamScale3250 =
            max(
                bufferW3250.toDouble() / sensorW3250.toDouble(),
                bufferH3250.toDouble() / sensorH3250.toDouble()
            )

        val focalBufPx3250 =
            (
                    cam3250.fxPx3250 +
                            cam3250.fyPx3250
                    ) * 0.5 * streamScale3250

        val targetRadiusPx3250 =
            focalBufPx3250 *
                    50.0 /
                    TARGET_CAPTURE_DISTANCE_MM3250

        if (
            !targetRadiusPx3250.isFinite() ||
            targetRadiusPx3250 <= 0.0
        ) {
            return null
        }

        return targetRadiusPx3250.toFloat()
    }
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

        UiInsets3250.applySystemBarsPadding3250(
            findViewById(R.id.root)
        )

        previewView = findViewById(R.id.previewView)
        overlay = findViewById(R.id.overlayGuide)
        tvHint = findViewById(R.id.tvHint)
        btnCapturar = findViewById(R.id.btnCapturar)

        tvHint.text = getString(R.string.capture_hint)
        Log.i(TAG, "PRECAL_GUIDE_POLICY3250 revision=20261104_PHYSICAL_RADIUS_400MM_FRONT_FLASH_ON_V4 " +
            "nominalMm=$TARGET_CAPTURE_DISTANCE_MM3250 " +
            "roiHough=true autoshot=true manualFilOff=true manualFrontOn=true " +
            "photoGeometryGate=REQUIRED filOffShots=5 frontOnShots=3 flashFront=ON_REQUIRED")

        captureReady3250 = false
        btnCapturar.isEnabled = false

        btnCapturar.setOnClickListener {
            // Manual is ALWAYS available in both stages. Guide is advisory.
            // Independent full-resolution geometry + photo pose still decide
            // whether the frontal image can be used; no silent acceptance.
            if (pendingFilForFront3250 != null) {
                Log.i(TAG, "PRECAL_DUAL_BURST3250 manualFrontRequested=true " +
                    "guideReady=$captureReady3250 photoGeometryGate=REQUIRED")
                captureFrontAfterAlignment3250("MANUAL_UNGATED_A4_FRONT")
            } else takePhoto3250("MANUAL_UNGATED_BY_GUIDE")
        }

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }
        overlay.bringToFront()

        setupProcessingOverlay()

        checkPermissionAndStart()
    }
    override fun onPause() {
        cancelAutoShot3250()
        super.onPause()
    }

    override fun onDestroy() {
        cancelAutoShot3250()
        super.onDestroy()
        bgExec.shutdownNow()
    }

    /** Jugoprex: cerrar Preview/Analysis despues de guardar las tomas. */
    private fun stopCamera3250() {
        cancelAutoShot3250()
        camera?.cameraInfo?.zoomState?.removeObservers(this)
        cameraProvider3250?.unbindAll()
        camera = null
    }

    private fun restartCamera3250() {
        if (isFinishing || isDestroyed) return
        captureReady3250 = false
        readyFrames3250 = 0
        lostFrames3250 = 0
        readyConfirmedAfterArm3250 = false
        captureBusy3250 = false
        autoArmed3250 = true
        overlay.setShooting3250(false)
        overlay.clearDetectedCircle3250()
        btnCapturar.isEnabled = pendingFilForFront3250 != null
        startCamera()
    }

    private fun cancelAutoShot3250() {
        tvHint.removeCallbacks(autoShotRunnable3250)
        if (::overlay.isInitialized) overlay.cancelCountdown3250()
    }

    private fun handleGuideReady3250(rawReady3250: Boolean) {
        if (isFinishing || isDestroyed || captureBusy3250) return

        val now3250 = SystemClock.uptimeMillis()
        if (rawReady3250) {
            if (readyFrames3250 == 0) firstReadyAt3250 = now3250
            readyFrames3250++
            lostFrames3250 = 0
            lastReadyAt3250 = now3250
            if (captureReady3250 && now3250 > autoArmedAt3250) {
                readyConfirmedAfterArm3250 = true
            }
        } else {
            lostFrames3250++
            readyFrames3250 = 0
            firstReadyAt3250 = 0L
            lastReadyAt3250 = 0L
            readyConfirmedAfterArm3250 = false
        }

        val stable3250 = when {
            !captureReady3250 && readyFrames3250 >= AUTO_READY_FRAMES3250 -> true
            captureReady3250 && lostFrames3250 >= AUTO_LOST_FRAMES3250 -> false
            else -> captureReady3250
        }

        if (stable3250 != captureReady3250) {
            Log.i(TAG,"LIVE_GUIDE_READINESS3250 from=$captureReady3250 to=$stable3250 " +
                "readyFrames=$readyFrames3250 lostFrames=$lostFrames3250 " +
                "frontStage=${pendingFilForFront3250!=null} " +
                "timeMs=$now3250")
            captureReady3250 = stable3250
            cancelAutoShot3250()
            if (stable3250 && autoArmed3250 && !captureBusy3250) {
                autoArmedAt3250 = now3250
                readyConfirmedAfterArm3250 = false
                tvHint.text = if (pendingFilForFront3250 != null)
                    getString(R.string.capture_precal_front_aligned_auto) else
                    getString(R.string.capture_auto_hint)
                tvHint.postDelayed(autoShotRunnable3250, AUTO_SHOT_DELAY_MS3250)
                overlay.startCountdown3250(AUTO_SHOT_DELAY_MS3250)
            } else if (!stable3250) {
                // Un nuevo autodisparo exige perder y recuperar la alineación.
                autoArmedAt3250 = 0L
                readyConfirmedAfterArm3250 = false
                autoArmed3250 = true
            }
        }

        if (!captureBusy3250 && !(captureReady3250 && autoArmed3250)) {
            tvHint.text = if (captureReady3250) {
                if (pendingFilForFront3250 != null)
                    getString(R.string.capture_precal_circle_ready_manual)
                else getString(R.string.capture_ready_hint)
            } else {
                if (pendingFilForFront3250 != null)
                    getString(R.string.capture_precal_front_align_or_manual)
                else getString(R.string.capture_align_hint)
            }
        }
        btnCapturar.isEnabled = !captureBusy3250 && imageCapture != null &&
            (captureReady3250 || pendingFilForFront3250 != null)
    }

    private fun setupProcessingOverlay() {
        val root = findViewById<ViewGroup>(android.R.id.content)

        processingOverlay = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(ContextCompat.getColor(context, R.color.md_background))
            visibility = View.GONE
            isClickable = true // bloquea taps mientras procesa
            isFocusable = true
        }

        val pad = V6Style3250.dp3250(this, 32f)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, pad, pad, pad)
        }

        content.addView(ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(context, R.color.md_primary)
            )
        }, LinearLayout.LayoutParams(V6Style3250.dp3250(this, 48f), V6Style3250.dp3250(this, 48f)))

        processingText = V6Style3250.title3250(this, getString(R.string.capture_processing)).apply {
            gravity = Gravity.CENTER
        }
        content.addView(processingText, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = V6Style3250.dp3250(this@StillCaptureActivity, 24f) })

        processingSub3250 = V6Style3250.body3250(this, "").apply { gravity = Gravity.CENTER }
        content.addView(processingSub3250, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = V6Style3250.dp3250(this@StillCaptureActivity, 8f) })

        processingOverlay.addView(content, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER })
        root.addView(processingOverlay)
        processingOverlay.bringToFront()
        UiInsets3250.applySystemBarsPadding3250(processingOverlay)
    }

    private fun showProcessing(
        show: Boolean,
        message: String = getString(R.string.capture_processing),
        detail3250: String = ""
    ) {
        runOnUiThread {

            captureBusy3250 = show
            if (!show) overlay.setShooting3250(false)
            processingText.text = message
            processingSub3250.text = detail3250
            processingSub3250.visibility = if (detail3250.isEmpty()) View.GONE else View.VISIBLE

            processingOverlay.visibility =
                if (show) {
                    View.VISIBLE
                } else {
                    View.GONE
                }

            btnCapturar.isEnabled =
                !show && imageCapture != null && (captureReady3250 || pendingFilForFront3250 != null)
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
            cameraProvider3250 = cameraProvider
            cameraProvider.unbindAll()

            // SOLO visualizacion: preview 4:3, vertical en pantalla (no cuadrado).
            // ImageAnalysis, ImageCapture, el FIL y la segunda captura NO cambian.
            val rotation3250 = previewView.display?.rotation ?: Surface.ROTATION_0
            val preview = Preview.Builder()
                .setTargetRotation(rotation3250)
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(
                            AspectRatioStrategy(
                                AspectRatio.RATIO_4_3,
                                AspectRatioStrategy.FALLBACK_RULE_NONE
                            )
                        )
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(1280, 960),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                            )
                        )
                        .build()
                )
                .build()
                .also { it.surfaceProvider = previewView.surfaceProvider }

            imageCapture = ImageCapture.Builder()
                .setTargetRotation(rotation3250)
                .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setJpegQuality(100)
                .build()

            val analysis = ImageAnalysis.Builder()
                .setTargetRotation(rotation3250)
                .setTargetResolution(Size(640, 480))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .apply {
                    setAnalyzer(bgExec, Guide75Analyzer(
                        overlay = overlay,
                        targetRadiusProvider3250 = { w3250, h3250 ->
                            nominalReferenceRadiusBuffer3250(w3250, h3250)
                        },
                        shouldAnalyze3250 = { !captureBusy3250 }
                    ) { ready3250 -> handleGuideReady3250(ready3250) })
                }

            camera = cameraProvider.bindToLifecycle(
                this, CameraSelector.DEFAULT_BACK_CAMERA,
                preview, checkNotNull(imageCapture), analysis
            )
            Log.i(TAG, "PRECAL_JUGOPREX_CAMERA3250 " +
                "preview=${preview.resolutionInfo?.resolution} " +
                "analysis=${analysis.resolutionInfo?.resolution} " +
                "capture=${imageCapture?.resolutionInfo?.resolution} " +
                "viewPort=false guide=JUGOPREX")
            val captureResolutionInfo3250 =
                imageCapture?.resolutionInfo
            capturedStreamGeometry3250 = captureResolutionInfo3250?.let { info3250 ->
                CaptureStreamGeometry3250(
                    widthPx3250 = info3250.resolution.width,
                    heightPx3250 = info3250.resolution.height,
                    cropRect3250 = Rect(info3250.cropRect),
                    rotationDegrees3250 = info3250.rotationDegrees
                )
            }
            captureRotationDegrees3250 =
                captureResolutionInfo3250?.rotationDegrees ?: 0
            Log.i(TAG, "PRECAL_PHOTO_GEOMETRY_SNAPSHOT3250 " +
                "valid=${capturedStreamGeometry3250 != null} " +
                "stream=${capturedStreamGeometry3250?.widthPx3250}x${capturedStreamGeometry3250?.heightPx3250} " +
                "crop=${capturedStreamGeometry3250?.cropRect3250} " +
                "rotation=${capturedStreamGeometry3250?.rotationDegrees3250}")

            Log.d(
                TAG,
                "IMAGE_CAPTURE_GEOMETRY3250 " +
                        "resolution=${captureResolutionInfo3250?.resolution} " +
                        "cropRect=${captureResolutionInfo3250?.cropRect} " +
                        "rotationDegrees=${captureResolutionInfo3250?.rotationDegrees} " +
                        "previewFit=FIT_CENTER guideMode=FULL_A4_NO_DISTANCE_GATE " +
                        "captureCropNotGuaranteedToMatchPreview=true"
            )

            camera?.let { cam ->

                cameraGeometryCapture3250 =
                    readCameraGeometry3250(cam)
                Log.i(TAG,"PRECAL_GUIDE_PHYSICAL_RADIUS3250 nominalMm=$TARGET_CAPTURE_DISTANCE_MM3250 "+
                    "nominalR640x480=${nominalReferenceRadiusBuffer3250(640,480)} "+
                    "source=CAMERA_INTRINSICS_100MM_CIRCLE")
                // Contrato de captura: sólo luz ambiente indirecta.
                runCatching {
                    cam.cameraControl.enableTorch(false)
                }

                cameraId =
                    cameraGeometryCapture3250
                        ?.cameraId3250
                        ?: "back"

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
    private fun takePhoto3250(trigger3250: String) {
        if (captureBusy3250 || isFinishing || isDestroyed) return
        val capture = imageCapture ?: return
        captureBusy3250 = true
        btnCapturar.isEnabled = false
        captureTrigger3250 = trigger3250
        autoArmed3250 = false
        cancelAutoShot3250()
        overlay.setShooting3250(true)
        tvHint.setText(R.string.capture_shooting_hint)

        // Do not chain the flash-on burst to the flash-off burst: the phone may
        // have moved. Each exposure requires a fresh guide-stability decision.
        capture.flashMode = ImageCapture.FLASH_MODE_OFF
        runCaptureGroup3250(capture, "fil_off") { filSelected3250 ->
            if (isDestroyed || isFinishing) return@runCaptureGroup3250
            if (filSelected3250 == null) return@runCaptureGroup3250
            pendingFilForFront3250 = filSelected3250
            armIndependentFrontCapture3250("FIL_OFF_SELECTED")
        }
    }

    private fun armIndependentFrontCapture3250(reason3250: String) {
        // Explicitly clear the previous alignment: no stale ready frames count.
        cancelAutoShot3250()
        captureReady3250 = false
        readyFrames3250 = 0
        lostFrames3250 = 0
        firstReadyAt3250 = 0L
        lastReadyAt3250 = 0L
        autoArmedAt3250 = 0L
        readyConfirmedAfterArm3250 = false
        autoArmed3250 = true
        showProcessing(false)
        tvHint.text = getString(R.string.capture_precal_fil_retained_front)
        // La toma frontal empieza con una nueva camara/guía despues de procesar FIL.
        restartCamera3250()
        Log.i(TAG, "PRECAL_DUAL_BURST3250 transition=WAIT_FRONT_GUIDE reason=$reason3250 " +
            "filRetained=${pendingFilForFront3250 != null} readyReset=true")
    }

    private fun captureFrontAfterAlignment3250(trigger3250: String) {
        val filSelected3250 = pendingFilForFront3250 ?: return
        val capture = imageCapture ?: return
        val manual3250 = trigger3250 == "MANUAL_UNGATED_A4_FRONT"
        if (captureBusy3250 || isFinishing || isDestroyed) return
        if (!manual3250 && !captureReady3250) {
            Log.w(TAG, "PRECAL_DUAL_BURST3250 autoFrontRejected=GUIDE_NOT_READY")
            return
        }
        Log.i(TAG, "PRECAL_DUAL_BURST3250 frontRequested manual=$manual3250 " +
            "guideReady=$captureReady3250 validity=INDEPENDENT_PHOTO_GEOMETRY_REQUIRED")
        captureBusy3250 = true
        btnCapturar.isEnabled = false
        captureTrigger3250 = trigger3250
        autoArmed3250 = false
        cancelAutoShot3250()
        overlay.setShooting3250(true)
        tvHint.setText(R.string.capture_shooting_hint)
        Log.i(TAG, "PRECAL_DUAL_BURST3250 transition=" +
            (if(manual3250) "FRONT_ON_MANUAL" else "FRONT_ON_AFTER_GUIDE") +
            " trigger=$trigger3250 filRetained=true " +
            "guideBypassed=$manual3250 photoGeometryGate=REQUIRED")
        // The flash is REQUIRED in this second exposure for RGB evidence.
        // A failed geometry must be diagnosed explicitly, never "fixed" by
        // silently disabling flash or reusing the first image.
        capture.flashMode = ImageCapture.FLASH_MODE_ON
        runCaptureGroup3250(capture, "front_on") { frontSelected3250 ->
            capture.flashMode = ImageCapture.FLASH_MODE_OFF
            if (isDestroyed || isFinishing) return@runCaptureGroup3250
            if (frontSelected3250 == null) {
                // No silent fallback: retain the FIL and re-arm the same guide.
                armIndependentFrontCapture3250("FRONT_GEOMETRY_REJECTED")
                Toast.makeText(this, getString(R.string.capture_precal_front_geometry_invalid),
                    Toast.LENGTH_LONG).show()
                return@runCaptureGroup3250
            }
            pendingFilForFront3250 = null
            bgExec.execute {
                processTemplateGeometry(
                    uri = filSelected3250.uri3250,
                    templateGeometry = filSelected3250.geometry3250,
                    frontSelected3250 = frontSelected3250
                )
            }
        }
    }

    private fun runCaptureGroup3250(
        capture: ImageCapture,
        group3250: String,
        onSelected3250: (PrecalBurst3250.Selected3250?) -> Unit
    ) {
        val archiveBurst3250 = false
        PrecalBurst3250.run3250(
            ctx3250 = this,
            imageCapture3250 = capture,
            callbackExecutor3250 = exec,
            bgExecutor3250 = bgExec,

            cfg3250 = PrecalBurst3250.Config3250(
                maxShots3250 = if(group3250=="fil_off")5 else 3,
                delayMs3250 = if(group3250=="fil_off")180L else 0L, // FIL: misma rafaga de Jugoprex; frontal independiente
                maxDecodeDim3250 = 2800,
                archiveBurst3250 = archiveBurst3250,
                captureGroup3250 = group3250
            ),

            // Cuando finaliza la rafaga, sustituir la vista activa
            // por la pantalla de espera mientras se rectifica y traza.
            onShotsTaken3250 = {
                runOnUiThread {
                    if (!isDestroyed && !isFinishing) {
                        stopCamera3250()
                        val processingTitle3250 = when (group3250) {
                            "fil_off" -> R.string.capture_processing
                            "front_on" -> R.string.capture_scanning_frame
                            else -> error("PRECAL_UNKNOWN_CAPTURE_GROUP3250:$group3250")
                        }
                        showProcessing(true, getString(processingTitle3250))
                        processingOverlay.bringToFront()
                    }
                }
            },

            poseErrorProvider3250 = { geometry3250 ->
                val auditPose3250 = JSONObject()
                val poseAttempt3250 = runCatching {
                    solvePhotoPose3250(geometry3250, auditPose3250)
                }
                val pose3250 = poseAttempt3250.getOrNull()
                if (pose3250 == null) {
                    Log.w(TAG, "PRECAL_PHOTO_POSE_REJECT3250 " +
                        "group=$group3250 " +
                        "status=${auditPose3250.optString("solver_status", "unknown")} " +
                        "exception=${poseAttempt3250.exceptionOrNull()?.message ?: "none"} " +
                        "streamSnapshot=${capturedStreamGeometry3250 != null} " +
                        "markerCount=${geometry3250.markerCentersOriginal.size}")
                }
                pose3250?.reprojectionErrorPx3250?.takeIf { it.isFinite() }
            },

            poseEvaluationProvider3250 = if (archiveBurst3250) {
                { geometry3250 ->
                    val inputs3250 = JSONObject()
                    val poseResult3250 = runCatching { solvePhotoPose3250(geometry3250, inputs3250) }
                    val pose3250 = poseResult3250.getOrNull()
                    poseResult3250.exceptionOrNull()?.let { error3250 ->
                        inputs3250.put("solver_status", "pose_evaluation_exception")
                            .put("solver_exception", error3250.message ?: error3250.javaClass.simpleName)
                    }
                    val metadata3250 = runCatching {
                        photoPoseAudit3250(pose3250, inputs3250)
                    }.getOrElse { error3250 ->
                        JSONObject().put("valid", pose3250?.valid3250 == true)
                            .put("snapshot_error", error3250.message ?: error3250.javaClass.simpleName)
                    }
                    PrecalBurst3250.PoseEvaluation3250(
                        pose3250?.reprojectionErrorPx3250?.takeIf { it.isFinite() },
                        metadata3250
                    )
                }
            } else null,
            archiveSessionMetadata3250 = if (archiveBurst3250) {
                runCatching { cameraAudit3250().put("target_capture_distance_mm", TARGET_CAPTURE_DISTANCE_MM3250) }.getOrNull()
            } else null

        ) { result3250 ->
            val selected3250 = result3250.selected3250
            Log.i(TAG, "PRECAL_DUAL_BURST3250 group=$group3250 " +
                "captured=${result3250.capturedCount3250} selected=${selected3250?.index3250 ?: -1} " +
                "flashMode=${capture.flashMode}")
            if (selected3250 == null) {
                if(group3250=="front_on") {
                    Log.w(TAG,"PRECAL_FIL_INDEPENDENT3250 frontValid=false filSource=FIL_OFF " +
                        "frontFallback=false action=PROCESS_VALID_FIL_FACE_UNAVAILABLE")
                    onSelected3250(null)
                    return@run3250
                }
                showProcessing(false)
                capture.flashMode = ImageCapture.FLASH_MODE_OFF
                restartCamera3250()
                Toast.makeText(this, getString(R.string.errors_capture), Toast.LENGTH_LONG).show()
                return@run3250
            }
            onSelected3250(selected3250)
        }
    }

    private fun cameraAudit3250(): JSONObject {
        val camera3250 = cameraGeometryCapture3250
        fun rect3250(value3250: Rect?): Any = value3250?.let {
            JSONArray().put(it.left).put(it.top).put(it.right).put(it.bottom)
        } ?: JSONObject.NULL
        return JSONObject()
            .put("manufacturer", Build.MANUFACTURER)
            .put("model", Build.MODEL)
            .put("sdk", Build.VERSION.SDK_INT)
            .put("camera_id", cameraId)
            .put("zoom_ratio", PrecalBurstAudit3250.number3250(zoomRatio.toDouble()))
            .put("capture_trigger", captureTrigger3250)
            .put("flash_mode_requested", "OFF")
            .put("live_circle_guide_role", "ADVISORY")
            .put("capture_rotation_deg", captureRotationDegrees3250)
            .put("source", "camera_characteristics_snapshot_at_burst_start")
            .put("per_capture_sensor_metadata_available", false)
            .put("valid_intrinsics", camera3250?.validIntrinsics3250 == true)
            .put("intrinsics_source", camera3250?.intrinsicsSource3250 ?: "UNAVAILABLE")
            .put("fx_sensor_px", PrecalBurstAudit3250.number3250(camera3250?.fxPx3250))
            .put("fy_sensor_px", PrecalBurstAudit3250.number3250(camera3250?.fyPx3250))
            .put("cx_sensor_px", PrecalBurstAudit3250.number3250(camera3250?.cxPx3250))
            .put("cy_sensor_px", PrecalBurstAudit3250.number3250(camera3250?.cyPx3250))
            .put("skew_sensor_px", PrecalBurstAudit3250.number3250(camera3250?.skewPx3250))
            .put("android_lens_distortion_characteristic", camera3250?.let {
                PrecalBurstAudit3250.array3250(it.distortionAndroid3250)
            } ?: JSONObject.NULL)
            .put("active_array_ltrb", rect3250(camera3250?.activeArray3250))
            .put("pre_correction_active_array_ltrb", rect3250(camera3250?.preCorrectionActiveArray3250))
            .put("sensor_orientation_deg", camera3250?.sensorOrientationDeg3250 ?: JSONObject.NULL)
            .put("pixel_array_width_px", camera3250?.pixelArrayWidthPx3250 ?: JSONObject.NULL)
            .put("pixel_array_height_px", camera3250?.pixelArrayHeightPx3250 ?: JSONObject.NULL)
            .put("sensor_physical_width_mm", PrecalBurstAudit3250.number3250(camera3250?.sensorPhysicalWidthMm3250))
            .put("sensor_physical_height_mm", PrecalBurstAudit3250.number3250(camera3250?.sensorPhysicalHeightMm3250))
            .put("available_focal_lengths_mm", camera3250?.focalLengthsMm3250?.let {
                PrecalBurstAudit3250.array3250(it.map { value3250 -> value3250.toDouble() }.toDoubleArray())
            } ?: JSONObject.NULL)
    }

    private fun photoPoseAudit3250(pose3250: PhotoPose3250?, inputs3250: JSONObject): JSONObject {
        val result3250 = inputs3250
            .put("valid", pose3250?.valid3250 == true)
            .put("reason", inputs3250.optString("solver_status",
                if (pose3250 == null) "pose_not_resolved_by_current_solver" else "current_solver_result"))
            .put("coordinate_transform", "paper_center_mm_to_camera_mm")
            .put("method", "SOLVEPNP_IPPE_SQUARE")
            .put("distortion_coefficients_used_by_current_solver", JSONArray())
        if (pose3250 != null) {
            result3250
                .put("rvec_rad", PrecalBurstAudit3250.array3250(pose3250.rvec3250))
                .put("rotation_row_major", PrecalBurstAudit3250.array3250(pose3250.rotationMatrixRowMajor3250))
                .put("translation_mm", PrecalBurstAudit3250.array3250(pose3250.tvec3250))
                .put("camera_matrix_decoded_row_major", PrecalBurstAudit3250.array3250(doubleArrayOf(
                    pose3250.fxDecodedPx3250, 0.0, pose3250.cxDecodedPx3250,
                    0.0, pose3250.fyDecodedPx3250, pose3250.cyDecodedPx3250,
                    0.0, 0.0, 1.0)))
                .put("reprojection_error_px", PrecalBurstAudit3250.number3250(pose3250.reprojectionErrorPx3250))
        }
        return result3250
    }

    private fun processTemplateGeometry(
        uri: Uri,
        templateGeometry: TemplateGeometryResult3250,
        frontSelected3250: PrecalBurst3250.Selected3250?
    ) {
        val rectifiedBmp = templateGeometry.rectifiedBitmap

        if (!templateGeometry.ok || rectifiedBmp == null) {
            Log.w(TAG, "TemplateGeometryRectifier3250 rechazado: ${templateGeometry.reason}")
            deleteCacheFile3250(uri)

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
            (
                    "PAPER_SCALE_SAVE3250 " +
                            "pxPerMm=%.4f " +
                            "pxPerMmX=%.4f " +
                            "pxPerMmY=%.4f " +
                            "templateVersion=%s " +
                            "cameraId=%s " +
                            "zoom=%.3f " +
                            "imageW=%d " +
                            "imageH=%d " +
                            "orientation=rectified " +
                            "confidence=%.4f"
                    ).format(
                    Locale.US,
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
            deleteCacheFile3250(uri)
            deleteCacheFile3250(rectifiedUri)

            return runOnUi {
                showProcessing(false)

                Toast.makeText(
                    this,
                    getString(R.string.capture_no_ref_guide),
                    Toast.LENGTH_LONG
                ).show()

                finish()
            }
        }

        // Captura Precal: eliminar la etapa full EdgeMap de auditoria y sus
        // radios congruentes como autoridad de entrada al FIL.
        // El trazador usa sus primeros impactos propios sobre la imagen rectificada.
        Log.i(TAG, "PRECAL_CAPTURE_BASELINE3250 flash=OFF decodeMax=2800 " +
            "congruentPrior=false extraFullEdgeMap=false burstArchive=false")

        fun exportFailedRectified3250(reason3250: String) {
            if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0) return
            runCatching {
                PrecalRigidRadialAudit3250.savePng(this, rectifiedBmp,
                    "PRECAL_REJECTED_RECTIFIED_${System.currentTimeMillis()}.png")
            }.onFailure { Log.w(TAG, "PRECAL_FAILED_PHOTO_EXPORT3250 reason=$reason3250",it) }
        }

        val traceStart3250 = android.os.SystemClock.elapsedRealtime()
        val metrics = PrecalDemolensTracer3250.trace(
            bitmap = rectifiedBmp,
            pxPerMm = pxPerMm,
            cameraId = cameraId,
            zoom = zoomRatio,
            refCircle = ref
        ) ?: run {
            exportFailedRectified3250("trace_null")
            return runOnUi {
                deleteCacheFile3250(uri)
                deleteCacheFile3250(rectifiedUri)
                showProcessing(false)
                Toast.makeText(
                    this,
                    getString(R.string.capture_trace_failed),
                    Toast.LENGTH_LONG
                ).show()
                finish()
            }
        }
        Log.i(TAG, "PRECAL_DEMOLENS_BASELINE3250 method=test-jugoprex " +
            "elapsedMs=${android.os.SystemClock.elapsedRealtime() - traceStart3250} " +
            "valid=${metrics.valid} " +
            "points=${metrics.outlineBuf.size}")

// ===== V6: rechazar resultado inválido =====
        if (!metrics.valid) {

            val messageRes3250 =
                if (metrics.reasonIfInvalid == "lighting_error") {
                    R.string.capture_lighting_error_3250
                } else {
                    R.string.capture_trace_failed
                }

            Log.w(
                TAG,
                "SED_TRACE_REJECT reason=${metrics.reasonIfInvalid ?: "unknown"}"
            )
            exportFailedRectified3250(metrics.reasonIfInvalid ?: "invalid_shape")

            deleteCacheFile3250(uri)
            deleteCacheFile3250(rectifiedUri)

            return runOnUi {
                showProcessing(false)

                Toast.makeText(
                    this,
                    getString(messageRes3250),
                    Toast.LENGTH_LONG
                ).show()

                finish()
            }
        }

        val outlinePx =
            metrics.outlineBuf.map { (x, y) ->
                android.graphics.PointF(x, y)
            }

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

        // Frame evidence comes ONLY from flash-on group, never FIL capture.
        val frontalPrior3250 = frontSelected3250?.let { front3250 ->
            val pose3250=solvePhotoPose3250(front3250.geometry3250)
            val geometry3250=buildPhotoProjectionGeometry3250(front3250.geometry3250,pose3250,shapeTrace)
            Log.i(TAG,"PRECAL_FRONT_FULL_PHOTO3250 valid=${geometry3250?.valid3250==true} " +
                "source=SELECTED_FRONT_EXPOSURE uri=${front3250.uri3250} fallback=false")
            PrecalFrontalPriorCapture3250.create3250(this,front3250.uri3250,front3250.geometry3250,shapeTrace)
                ?.copy(fullPhotoGeometry3250=geometry3250)
        }
        Log.i(TAG, "PRECAL_DUAL_BURST3250 frontPriorValid=${frontalPrior3250 != null} " +
            "filFlash=OFF frontFlash=ON")
        deleteCacheFile3250(frontSelected3250?.uri3250)
        if (rectifiedUri != null) {
            deleteCacheFile3250(uri)
        }
        val photoPose3250 =
            solvePhotoPose3250(
                templateGeometry3250 = templateGeometry
            )

        if (photoPose3250 != null) {
            auditPhotoPoseToRectified3250(
                templateGeometry3250 = templateGeometry,
                pose3250 = photoPose3250
            )
        }

        val photoProjectionGeometry3250 =
            buildPhotoProjectionGeometry3250(
                templateGeometry3250 = templateGeometry,
                photoPose3250 = photoPose3250,
                shapeTrace3250 = shapeTrace
            )


        runOnUi {
            showProcessing(false)
            val intent =
                Intent(
                    this,
                    ResultsPrecalActivity::class.java
                )
                    .putExtra(
                        ResultsPrecalActivity.EXTRA_SHAPE_TRACE,
                        shapeTrace
                    )
                    .putExtra(
                        ResultsPrecalActivity.EXTRA_PRECAL_METRICS,
                        metrics
                    )
                    .putExtra(
                        ResultsPrecalActivity.EXTRA_PHOTO_PROJECTION_GEOMETRY_3250,
                        photoProjectionGeometry3250
                    )
            intent.putExtra(com.dg.precaldnp.model.PrecalFrontalPrior3250.EXTRA_3250, frontalPrior3250)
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
            pxPerMmX = pxPerMmUsed.toFloat(),
            pxPerMmY = pxPerMmUsed.toFloat()
        )
    }

    private fun saveRectifiedBitmap(bmp: Bitmap): Uri? {
        return try {
            val name = "PRECAL_RECTIFIED_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                .format(System.currentTimeMillis()) + ".png"
            val dir = File(cacheDir, "precal_rectified").apply { mkdirs() }
            dir.listFiles()?.forEach { staleFile ->
                runCatching { staleFile.delete() }
            }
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

    private fun deleteCacheFile3250(uri: Uri?) {
        val rawPath3250 = uri?.takeIf { it.scheme == "file" }?.path ?: return
        runCatching {
            val cachedFile3250 = File(rawPath3250).canonicalFile
            val cacheRoot3250 = cacheDir.canonicalFile
            if (cachedFile3250.path.startsWith(cacheRoot3250.path + File.separator)) {
                cachedFile3250.delete()
            }
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun readCameraGeometry3250(
        cam3250: Camera
    ): CameraGeometryCapture3250 {

        val info3250 = Camera2CameraInfo.from(cam3250.cameraInfo)

        val id3250 = runCatching {
            info3250.cameraId
        }.getOrElse {
            "back"
        }

        val intrinsics3250 = runCatching {
            info3250.getCameraCharacteristic(
                CameraCharacteristics.LENS_INTRINSIC_CALIBRATION
            )
        }.getOrNull()

        val distortion3250 =
            runCatching {
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.LENS_DISTORTION
                )
            }.getOrNull()

        val preCorrection3250 = runCatching {
            info3250.getCameraCharacteristic(
                CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE
            )
        }.getOrNull()

        val active3250 = runCatching {
            info3250.getCameraCharacteristic(
                CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE
            )
        }.getOrNull()

        val sensorOrientation3250 = runCatching {
            info3250.getCameraCharacteristic(
                CameraCharacteristics.SENSOR_ORIENTATION
            )
        }.getOrNull()

        val focalLengths3250 = runCatching {
            info3250.getCameraCharacteristic(
                CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
            )
        }.getOrNull()

        val sensorPhysicalSize3250 = runCatching {
            info3250.getCameraCharacteristic(
                CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE
            )
        }.getOrNull()

        val pixelArraySize3250 = runCatching {
            info3250.getCameraCharacteristic(
                CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE
            )
        }.getOrNull()

        val manufacturerIntrinsicsValid3250 =
            intrinsics3250 != null &&
                    intrinsics3250.size >= 5 &&
                    intrinsics3250[0].isFinite() &&
                    intrinsics3250[1].isFinite() &&
                    intrinsics3250[2].isFinite() &&
                    intrinsics3250[3].isFinite() &&
                    intrinsics3250[4].isFinite() &&
                    intrinsics3250[0] > 0f &&
                    intrinsics3250[1] > 0f

        val focalMm3250 =
            focalLengths3250
                ?.firstOrNull()
                ?.takeIf {
                    it.isFinite() && it > 0f
                }
                ?.toDouble()

        val sensorWidthMm3250 =
            sensorPhysicalSize3250
                ?.width
                ?.takeIf {
                    it.isFinite() && it > 0f
                }
                ?.toDouble()

        val sensorHeightMm3250 =
            sensorPhysicalSize3250
                ?.height
                ?.takeIf {
                    it.isFinite() && it > 0f
                }
                ?.toDouble()

        val pixelWidth3250 =
            pixelArraySize3250
                ?.width
                ?.takeIf {
                    it > 0
                }

        val pixelHeight3250 =
            pixelArraySize3250
                ?.height
                ?.takeIf {
                    it > 0
                }

        val physicalFallbackValid3250 =
            focalMm3250 != null &&
                    sensorWidthMm3250 != null &&
                    sensorHeightMm3250 != null &&
                    pixelWidth3250 != null &&
                    pixelHeight3250 != null

        val fxDerived3250 =
            if (physicalFallbackValid3250) {
                focalMm3250!! /
                        sensorWidthMm3250!! *
                        pixelWidth3250!!
            } else {
                Double.NaN
            }

        val fyDerived3250 =
            if (physicalFallbackValid3250) {
                focalMm3250!! /
                        sensorHeightMm3250!! *
                        pixelHeight3250!!
            } else {
                Double.NaN
            }

        val cxDerived3250 =
            if (physicalFallbackValid3250) {
                pixelWidth3250!! * 0.5
            } else {
                Double.NaN
            }

        val cyDerived3250 =
            if (physicalFallbackValid3250) {
                pixelHeight3250!! * 0.5
            } else {
                Double.NaN
            }

        val source3250: String

        val fxResolved3250: Double
        val fyResolved3250: Double
        val cxResolved3250: Double
        val cyResolved3250: Double
        val skewResolved3250: Double

        if (
            USE_PHYSICAL_DERIVED_INTRINSICS_3250 &&
            physicalFallbackValid3250
        ) {

            source3250 = "PHYSICAL_SENSOR_DERIVED"

            fxResolved3250 = fxDerived3250
            fyResolved3250 = fyDerived3250
            cxResolved3250 = cxDerived3250
            cyResolved3250 = cyDerived3250
            skewResolved3250 = 0.0

        } else if (manufacturerIntrinsicsValid3250) {

            source3250 = "MANUFACTURER_CALIBRATION"

            fxResolved3250 = intrinsics3250!![0].toDouble()
            fyResolved3250 = intrinsics3250[1].toDouble()
            cxResolved3250 = intrinsics3250[2].toDouble()
            cyResolved3250 = intrinsics3250[3].toDouble()
            skewResolved3250 = intrinsics3250[4].toDouble()

        } else if (physicalFallbackValid3250) {

            source3250 = "PHYSICAL_SENSOR_DERIVED"

            fxResolved3250 = fxDerived3250
            fyResolved3250 = fyDerived3250
            cxResolved3250 = cxDerived3250
            cyResolved3250 = cyDerived3250
            skewResolved3250 = 0.0

        } else {

            source3250 = "UNAVAILABLE"

            fxResolved3250 = Double.NaN
            fyResolved3250 = Double.NaN
            cxResolved3250 = Double.NaN
            cyResolved3250 = Double.NaN
            skewResolved3250 = Double.NaN
        }

        val validResolved3250 =
            fxResolved3250.isFinite() &&
                    fyResolved3250.isFinite() &&
                    cxResolved3250.isFinite() &&
                    cyResolved3250.isFinite() &&
                    skewResolved3250.isFinite() &&
                    fxResolved3250 > 0.0 &&
                    fyResolved3250 > 0.0

        val result3250 =
            CameraGeometryCapture3250(
                cameraId3250 = id3250,
                intrinsicsSource3250 = source3250,

                fxPx3250 = fxResolved3250,
                fyPx3250 = fyResolved3250,
                cxPx3250 = cxResolved3250,
                cyPx3250 = cyResolved3250,
                skewPx3250 = skewResolved3250,

                distortionAndroid3250 =
                    distortion3250
                        ?.map { it.toDouble() }
                        ?.toDoubleArray()
                        ?: doubleArrayOf(),

                preCorrectionActiveArray3250 =
                    preCorrection3250,

                activeArray3250 =
                    active3250,

                sensorOrientationDeg3250 =
                    sensorOrientation3250,

                focalLengthsMm3250 =
                    focalLengths3250,

                sensorPhysicalWidthMm3250 =
                    sensorPhysicalSize3250
                        ?.width
                        ?.toDouble(),

                sensorPhysicalHeightMm3250 =
                    sensorPhysicalSize3250
                        ?.height
                        ?.toDouble(),

                pixelArrayWidthPx3250 =
                    pixelArraySize3250?.width,

                pixelArrayHeightPx3250 =
                    pixelArraySize3250?.height,

                validIntrinsics3250 =
                    validResolved3250
            )

        Log.d(
            TAG,
            "CAMERA_GEOMETRY3250 " +
                    "cameraId=${result3250.cameraId3250} " +
                    "valid=${result3250.validIntrinsics3250} " +
                    "source=$source3250 " +
                    "fx=${result3250.fxPx3250} " +
                    "fy=${result3250.fyPx3250} " +
                    "cx=${result3250.cxPx3250} " +
                    "cy=${result3250.cyPx3250} " +
                    "skew=${result3250.skewPx3250} " +
                    "dist=${result3250.distortionAndroid3250.contentToString()} " +
                    "preCorrection=${result3250.preCorrectionActiveArray3250} " +
                    "active=${result3250.activeArray3250} " +
                    "sensorOrientation=${result3250.sensorOrientationDeg3250} " +
                    "focalMm=${result3250.focalLengthsMm3250?.contentToString()} " +
                    "sensorPhysicalMm=" +
                    "${result3250.sensorPhysicalWidthMm3250}x" +
                    "${result3250.sensorPhysicalHeightMm3250} " +
                    "pixelArray=" +
                    "${result3250.pixelArrayWidthPx3250}x" +
                    "${result3250.pixelArrayHeightPx3250}"
        )

        return result3250
    }
    private fun buildPhotoProjectionGeometry3250(
        templateGeometry3250: TemplateGeometryResult3250,
        photoPose3250: PhotoPose3250?,
        shapeTrace3250: ShapeTraceResult
    ): PhotoProjectionGeometry3250? {

        val cam3250 =
            cameraGeometryCapture3250
                ?: return null

        val pose3250 =
            photoPose3250
                ?: return null

        if (
            !cam3250.validIntrinsics3250 ||
            !pose3250.valid3250
        ) {
            return null
        }

        val h3250 =
            templateGeometry3250.homography
                ?: return null

        if (
            h3250.rows() != 3 ||
            h3250.cols() != 3
        ) {
            return null
        }

        val hValues3250 =
            DoubleArray(9)

        h3250.get(
            0,
            0,
            hValues3250
        )

        val sensorW3250 =
            cam3250.activeArray3250?.width()
                ?: cam3250.pixelArrayWidthPx3250
                ?: return null

        val sensorH3250 =
            cam3250.activeArray3250?.height()
                ?: cam3250.pixelArrayHeightPx3250
                ?: return null

        val decodedW3250 =
            templateGeometry3250.sourceWidthPx3250

        val decodedH3250 =
            templateGeometry3250.sourceHeightPx3250

        if (
            decodedW3250 <= 0 ||
            decodedH3250 <= 0
        ) {
            return null
        }

        val t3250 =
            pose3250.tvec3250

        val r3250 =
            pose3250.rotationMatrixRowMajor3250

        if (
            t3250.size != 3 ||
            r3250.size != 9
        ) {
            return null
        }

        // ------------------------------------------------------------
        // Centro físico del papel en el rectificado
        // ------------------------------------------------------------

        val targetMarkers3250 =
            templateGeometry3250.markerCentersTarget

        if (targetMarkers3250.size != 4) {
            return null
        }

        val paperCenterXPx3250 =
            targetMarkers3250
                .map { it.x.toDouble() }
                .average()

        val paperCenterYPx3250 =
            targetMarkers3250
                .map { it.y.toDouble() }
                .average()

        // ------------------------------------------------------------
        // Centro del aro real medido
        // Mismo criterio que FilPhotoGeometry3250:
        // centro del bounding box
        // ------------------------------------------------------------

        val outline3250 =
            shapeTrace3250.outlinePx

        if (outline3250.isEmpty()) {
            return null
        }

        val filMinXPx3250 =
            outline3250.minOf { it.x.toDouble() }

        val filMaxXPx3250 =
            outline3250.maxOf { it.x.toDouble() }

        val filMinYPx3250 =
            outline3250.minOf { it.y.toDouble() }

        val filMaxYPx3250 =
            outline3250.maxOf { it.y.toDouble() }

        val filCenterXPx3250 =
            (filMinXPx3250 + filMaxXPx3250) * 0.5

        val filCenterYPx3250 =
            (filMinYPx3250 + filMaxYPx3250) * 0.5

        // ------------------------------------------------------------
        // px -> mm en el plano rectificado
        // ------------------------------------------------------------

        val ppmX3250 =
            templateGeometry3250.pxPerMmMarkersX

        val ppmY3250 =
            templateGeometry3250.pxPerMmMarkersY

        if (
            !ppmX3250.isFinite() ||
            !ppmY3250.isFinite() ||
            ppmX3250 <= 0.0 ||
            ppmY3250 <= 0.0
        ) {
            return null
        }

        val filCenterOffsetPaperXMm3250 =
            (filCenterXPx3250 - paperCenterXPx3250) /
                    ppmX3250

        val filCenterOffsetPaperYMm3250 =
            -(filCenterYPx3250 - paperCenterYPx3250) /
                    ppmY3250

        return PhotoProjectionGeometry3250(

            cameraId3250 =
                cam3250.cameraId3250,

            fxPx3250 =
                cam3250.fxPx3250,

            fyPx3250 =
                cam3250.fyPx3250,

            cxPx3250 =
                cam3250.cxPx3250,

            cyPx3250 =
                cam3250.cyPx3250,

            skewPx3250 =
                cam3250.skewPx3250,

            sensorWidthPx3250 =
                sensorW3250,

            sensorHeightPx3250 =
                sensorH3250,

            captureRotationDeg3250 =
                captureRotationDegrees3250,

            decodedWidthPx3250 =
                decodedW3250,

            decodedHeightPx3250 =
                decodedH3250,

            fxDecodedPx3250 =
                pose3250.fxDecodedPx3250,

            fyDecodedPx3250 =
                pose3250.fyDecodedPx3250,

            cxDecodedPx3250 =
                pose3250.cxDecodedPx3250,

            cyDecodedPx3250 =
                pose3250.cyDecodedPx3250,

            homographyDecodedToRectified3250 =
                hValues3250,

            rotationPaperToCamera3250 =
                r3250.copyOf(),

            txPaperToCameraMm3250 =
                t3250[0],

            tyPaperToCameraMm3250 =
                t3250[1],

            tzPaperToCameraMm3250 =
                t3250[2],

            paperOriginRectifiedXPx3250 =
                paperCenterXPx3250,

            paperOriginRectifiedYPx3250 =
                paperCenterYPx3250,

            pxPerMmRectifiedX3250 =
                ppmX3250,

            pxPerMmRectifiedY3250 =
                ppmY3250,

            filCenterOffsetPaperXMm3250 =
                filCenterOffsetPaperXMm3250,

            filCenterOffsetPaperYMm3250 =
                filCenterOffsetPaperYMm3250,

            reprojectionErrorPx3250 =
                pose3250.reprojectionErrorPx3250,

            valid3250 =
                true
        )
    }
    private fun solvePhotoPose3250(
        templateGeometry3250: TemplateGeometryResult3250,
        auditInputs3250: JSONObject? = null
    ): PhotoPose3250? {

        fun recordStatus3250(reason3250: String) {
            runCatching { auditInputs3250?.put("solver_status", reason3250) }
        }
        runCatching { auditInputs3250?.put("solver_invoked", false) }

        val cam3250 =
            cameraGeometryCapture3250
                ?: run { recordStatus3250("camera_geometry_unavailable"); return null }

        if (!cam3250.validIntrinsics3250) {
            recordStatus3250("invalid_camera_intrinsics")
            return null
        }

        val imagePts3250 =
            templateGeometry3250.markerCentersOriginal

        if (imagePts3250.size != 4) {
            recordStatus3250("marker_count_${imagePts3250.size}")
            Log.w(
                TAG,
                "PHOTO_POSE3250 valid=false reason=marker_count_${imagePts3250.size}"
            )
            return null
        }

        val decodedW3250 =
            templateGeometry3250.sourceWidthPx3250

        val decodedH3250 =
            templateGeometry3250.sourceHeightPx3250

        if (
            decodedW3250 <= 0 ||
            decodedH3250 <= 0
        ) {
            recordStatus3250("invalid_decoded_dimensions")
            return null
        }

        val sensorW3250 =
            cam3250.activeArray3250?.width()
                ?: cam3250.pixelArrayWidthPx3250
                ?: run { recordStatus3250("sensor_width_unavailable"); return null }

        val sensorH3250 =
            cam3250.activeArray3250?.height()
                ?: cam3250.pixelArrayHeightPx3250
                ?: run { recordStatus3250("sensor_height_unavailable"); return null }

        val resolution3250=capturedStreamGeometry3250
            ?: run {recordStatus3250("full_photo_resolution_snapshot_missing");return null}
        val active3250=cam3250.activeArray3250
            ?: run {recordStatus3250("full_photo_active_array_missing");return null}
        if(abs(zoomRatio-1f)>1e-4f||abs(cam3250.skewPx3250)>1e-6) {
            recordStatus3250("full_photo_zoom_or_skew_unsupported");return null
        }
        val crop3250=resolution3250.cropRect3250
        val decodedK3250=com.dg.precaldnp.vision.FullPhotoScale3250.decoded3250(
            sensorW3250,sensorH3250,cam3250.fxPx3250,cam3250.fyPx3250,
            cam3250.cxPx3250-active3250.left,cam3250.cyPx3250-active3250.top,
            resolution3250.widthPx3250,resolution3250.heightPx3250,
            crop3250.left,crop3250.top,crop3250.right,crop3250.bottom,
            resolution3250.rotationDegrees3250,decodedW3250,decodedH3250)
        val fxDecoded3250=decodedK3250.fx3250
        val fyDecoded3250=decodedK3250.fy3250
        val cxDecoded3250=decodedK3250.cx3250
        val cyDecoded3250=decodedK3250.cy3250

        val cameraMatrix3250 =
            Mat.eye(
                3,
                3,
                CvType.CV_64F
            )

        cameraMatrix3250.put(
            0,
            0,
            fxDecoded3250
        )

        cameraMatrix3250.put(
            0,
            2,
            cxDecoded3250
        )

        cameraMatrix3250.put(
            1,
            1,
            fyDecoded3250
        )

        cameraMatrix3250.put(
            1,
            2,
            cyDecoded3250
        )

        // Se registra la K realmente construida, incluso si solvePnP rechaza la toma.
        runCatching {
            auditInputs3250?.put("camera_matrix_decoded_row_major",
                PrecalBurstAudit3250.array3250(doubleArrayOf(
                    fxDecoded3250, 0.0, cxDecoded3250,
                    0.0, fyDecoded3250, cyDecoded3250,
                    0.0, 0.0, 1.0)))
        }

        val half3250 =
            TemplateGeometryRectifier3250.MARKER_SPAN_MM * 0.5

        val objectPts3250 =
            MatOfPoint3f(
                Point3(-half3250, +half3250, 0.0),
                Point3(+half3250, +half3250, 0.0),
                Point3(+half3250, -half3250, 0.0),
                Point3(-half3250, -half3250, 0.0)
            )

        val imageMat3250 =
            MatOfPoint2f(
                Point(
                    imagePts3250[0].x.toDouble(),
                    imagePts3250[0].y.toDouble()
                ),
                Point(
                    imagePts3250[1].x.toDouble(),
                    imagePts3250[1].y.toDouble()
                ),
                Point(
                    imagePts3250[2].x.toDouble(),
                    imagePts3250[2].y.toDouble()
                ),
                Point(
                    imagePts3250[3].x.toDouble(),
                    imagePts3250[3].y.toDouble()
                )
            )

        val distCoeffs3250 =
            MatOfDouble()

        val rvec3250 =
            Mat()

        val tvec3250 =
            Mat()

        var poseFailureReason3250 = "solvePnP_returned_false"
        val ok3250 =
            try {
                runCatching { auditInputs3250?.put("solver_invoked", true) }
                Calib3d.solvePnP(
                    objectPts3250,
                    imageMat3250,
                    cameraMatrix3250,
                    distCoeffs3250,
                    rvec3250,
                    tvec3250,
                    false,
                    Calib3d.SOLVEPNP_IPPE_SQUARE
                )
            } catch (t3250: Throwable) {

                poseFailureReason3250 = "solvePnP_exception"
                runCatching { auditInputs3250?.put("solver_exception", t3250.message ?: t3250.javaClass.simpleName) }

                Log.w(
                    TAG,
                    "PHOTO_POSE3250 valid=false " +
                            "reason=solvePnP_exception_${t3250.message}"
                )

                false
            }

        if (!ok3250) {

            recordStatus3250(poseFailureReason3250)

            objectPts3250.release()
            imageMat3250.release()
            cameraMatrix3250.release()
            distCoeffs3250.release()
            rvec3250.release()
            tvec3250.release()

            return null
        }

        recordStatus3250("solvePnP_succeeded")

        val r3250 =
            DoubleArray(3)

        val t3250 =
            DoubleArray(3)

        rvec3250.get(
            0,
            0,
            r3250
        )

        tvec3250.get(
            0,
            0,
            t3250
        )

        val rotationMat3250 =
            Mat()

        Calib3d.Rodrigues(
            rvec3250,
            rotationMat3250
        )

        val rotationRowMajor3250 =
            DoubleArray(9)

        rotationMat3250.get(
            0,
            0,
            rotationRowMajor3250
        )

        val projected3250 =
            MatOfPoint2f()

        Calib3d.projectPoints(
            objectPts3250,
            rvec3250,
            tvec3250,
            cameraMatrix3250,
            distCoeffs3250,
            projected3250
        )

        val projectedArray3250 =
            projected3250.toArray()

        var sumSq3250 = 0.0

        for (i3250 in 0 until 4) {

            val dx3250 =
                projectedArray3250[i3250].x -
                        imagePts3250[i3250].x.toDouble()

            val dy3250 =
                projectedArray3250[i3250].y -
                        imagePts3250[i3250].y.toDouble()

            sumSq3250 +=
                dx3250 * dx3250 +
                        dy3250 * dy3250
        }

        val reprojectionError3250 =
            sqrt(sumSq3250 / 4.0)

        Log.d(
            TAG,
            "PHOTO_POSE3250 " +
                    "valid=true " +
                    "Kdecoded=" +
                    "fx=%.3f fy=%.3f cx=%.3f cy=%.3f ".format(
                        Locale.US,
                        fxDecoded3250,
                        fyDecoded3250,
                        cxDecoded3250,
                        cyDecoded3250
                    ) +
                    "rvec=${r3250.contentToString()} " +
                    "tvec=${t3250.contentToString()} " +
                    "distanceMm=%.2f ".format(
                        Locale.US,
                        sqrt(
                            t3250[0] * t3250[0] +
                                    t3250[1] * t3250[1] +
                                    t3250[2] * t3250[2]
                        )
                    ) +
                    "reprojectionErrorPx=%.4f".format(
                        Locale.US,
                        reprojectionError3250
                    )
        )

        projected3250.release()
        objectPts3250.release()
        imageMat3250.release()
        cameraMatrix3250.release()
        distCoeffs3250.release()
        rvec3250.release()
        tvec3250.release()
        rotationMat3250.release()

        return PhotoPose3250(
            valid3250 = true,

            rvec3250 = r3250,
            rotationMatrixRowMajor3250 =
                rotationRowMajor3250,

            tvec3250 = t3250,

            fxDecodedPx3250 =
                fxDecoded3250,
            fyDecodedPx3250 =
                fyDecoded3250,
            cxDecodedPx3250 =
                cxDecoded3250,
            cyDecodedPx3250 =
                cyDecoded3250,

            reprojectionErrorPx3250 =
                reprojectionError3250
        )
    }
    private fun auditPhotoPoseToRectified3250(
        templateGeometry3250: TemplateGeometryResult3250,
        pose3250: PhotoPose3250
    ) {

        val cam3250 =
            cameraGeometryCapture3250
                ?: return

        val h3250 =
            templateGeometry3250.homography
                ?: return

        val target3250 =
            templateGeometry3250.markerCentersTarget

        if (target3250.size != 4) {
            Log.w(
                TAG,
                "PHOTO_RECTIFIED_AUDIT3250 valid=false reason=target_marker_count_${target3250.size}"
            )
            return
        }

        val sensorW3250 =
            cam3250.activeArray3250?.width()
                ?: cam3250.pixelArrayWidthPx3250
                ?: return

        val sensorH3250 =
            cam3250.activeArray3250?.height()
                ?: cam3250.pixelArrayHeightPx3250
                ?: return

        val decodedW3250 =
            templateGeometry3250.sourceWidthPx3250

        val decodedH3250 =
            templateGeometry3250.sourceHeightPx3250

        if (
            decodedW3250 <= 0 ||
            decodedH3250 <= 0
        ) {
            return
        }

        // ------------------------------------------------------------
        // K sensor -> bitmap orientado + reducido
        // Mismo cálculo usado en solvePhotoPose3250()
        // ------------------------------------------------------------

        val orientedW3250 =
            sensorH3250.toDouble()

        val orientedH3250 =
            sensorW3250.toDouble()

        val scaleX3250 =
            decodedW3250.toDouble() /
                    orientedW3250

        val scaleY3250 =
            decodedH3250.toDouble() /
                    orientedH3250

        val fxDecoded3250 =
            cam3250.fyPx3250 * scaleX3250

        val fyDecoded3250 =
            cam3250.fxPx3250 * scaleY3250

        val cxOriented3250 =
            sensorH3250.toDouble() -
                    cam3250.cyPx3250

        val cyOriented3250 =
            cam3250.cxPx3250

        val cxDecoded3250 =
            cxOriented3250 * scaleX3250

        val cyDecoded3250 =
            cyOriented3250 * scaleY3250

        val cameraMatrix3250 =
            Mat.eye(
                3,
                3,
                CvType.CV_64F
            )

        cameraMatrix3250.put(
            0,
            0,
            fxDecoded3250
        )

        cameraMatrix3250.put(
            0,
            2,
            cxDecoded3250
        )

        cameraMatrix3250.put(
            1,
            1,
            fyDecoded3250
        )

        cameraMatrix3250.put(
            1,
            2,
            cyDecoded3250
        )

        // ------------------------------------------------------------
        // Cuadrado físico 150 x 150 mm
        // mismo orden TL TR BR BL usado en solvePnP
        // ------------------------------------------------------------

        val half3250 =
            TemplateGeometryRectifier3250.MARKER_SPAN_MM * 0.5

        val objectPts3250 =
            MatOfPoint3f(
                Point3(-half3250, +half3250, 0.0),
                Point3(+half3250, +half3250, 0.0),
                Point3(+half3250, -half3250, 0.0),
                Point3(-half3250, -half3250, 0.0)
            )

        val rvec3250 =
            Mat(
                3,
                1,
                CvType.CV_64F
            )

        rvec3250.put(
            0,
            0,
            *pose3250.rvec3250
        )

        val tvec3250 =
            Mat(
                3,
                1,
                CvType.CV_64F
            )

        tvec3250.put(
            0,
            0,
            *pose3250.tvec3250
        )

        val distCoeffs3250 =
            MatOfDouble()

        // ------------------------------------------------------------
        // 1) Modelo 3D -> decoded bitmap
        // ------------------------------------------------------------

        val projectedDecoded3250 =
            MatOfPoint2f()

        Calib3d.projectPoints(
            objectPts3250,
            rvec3250,
            tvec3250,
            cameraMatrix3250,
            distCoeffs3250,
            projectedDecoded3250
        )

        // ------------------------------------------------------------
        // 2) decoded bitmap -> rectificado con H
        // ------------------------------------------------------------

        val projectedRectified3250 =
            MatOfPoint2f()

        Core.perspectiveTransform(
            projectedDecoded3250,
            projectedRectified3250,
            h3250
        )

        val rectPts3250 =
            projectedRectified3250.toArray()

        if (rectPts3250.size != 4) {

            Log.w(
                TAG,
                "PHOTO_RECTIFIED_AUDIT3250 valid=false reason=projected_count_${rectPts3250.size}"
            )

            projectedRectified3250.release()
            projectedDecoded3250.release()
            objectPts3250.release()
            rvec3250.release()
            tvec3250.release()
            cameraMatrix3250.release()
            distCoeffs3250.release()

            return
        }

        var sumSq3250 = 0.0
        var maxErr3250 = 0.0

        val errPerMarker3250 =
            DoubleArray(4)

        for (i3250 in 0 until 4) {

            val dx3250 =
                rectPts3250[i3250].x -
                        target3250[i3250].x.toDouble()

            val dy3250 =
                rectPts3250[i3250].y -
                        target3250[i3250].y.toDouble()

            val err3250 =
                hypot(
                    dx3250,
                    dy3250
                )

            errPerMarker3250[i3250] =
                err3250

            sumSq3250 +=
                err3250 * err3250

            if (err3250 > maxErr3250) {
                maxErr3250 = err3250
            }
        }

        val rms3250 =
            sqrt(
                sumSq3250 / 4.0
            )

        Log.d(
            TAG,
            "PHOTO_RECTIFIED_AUDIT3250 " +
                    "valid=true " +
                    "TL=%.3f ".format(
                        Locale.US,
                        errPerMarker3250[0]
                    ) +
                    "TR=%.3f ".format(
                        Locale.US,
                        errPerMarker3250[1]
                    ) +
                    "BR=%.3f ".format(
                        Locale.US,
                        errPerMarker3250[2]
                    ) +
                    "BL=%.3f ".format(
                        Locale.US,
                        errPerMarker3250[3]
                    ) +
                    "rmsPx=%.3f ".format(
                        Locale.US,
                        rms3250
                    ) +
                    "maxPx=%.3f".format(
                        Locale.US,
                        maxErr3250
                    )
        )

        projectedRectified3250.release()
        projectedDecoded3250.release()
        objectPts3250.release()
        rvec3250.release()
        tvec3250.release()
        cameraMatrix3250.release()
        distCoeffs3250.release()
    }
    private inline fun runOnUi(crossinline action: () -> Unit) {
        runOnUiThread { action() }
    }
}

/**
 * Analyzer en vivo para detectar el aro Ø75 en el papel y mover el overlay.
 */
private class Guide75Analyzer(
    private val overlay: OverlayGuide75View,
    private val targetRadiusProvider3250: (Int, Int) -> Float?,
    private val shouldAnalyze3250: () -> Boolean,
    private val onReady3250: (Boolean) -> Unit
) : ImageAnalysis.Analyzer {
    private var bufW3250 = 0
    private var bufH3250 = 0

    override fun analyze(
        image: ImageProxy
    ) {
        if (!shouldAnalyze3250()) {
            image.close()
            return
        }

        var matGray3250: Mat? = null
        var work3250: Mat? = null
        var highlights3250: Mat? = null
        var circles3250: Mat? = null

        try {

            if (image.format != ImageFormat.YUV_420_888) {
                overlay.post {
                    overlay.clearDetectedCircle3250()
                    onReady3250(false)
                }
                return
            }

            val w3250 = image.width
            val h3250 = image.height

            if (
                bufW3250 != w3250 ||
                bufH3250 != h3250
            ) {
                bufW3250 = w3250
                bufH3250 = h3250

                overlay.post {
                    overlay.setBufferSize(
                        w3250,
                        h3250
                    )
                }
            }

            matGray3250 = image.toGrayMat()

            if (matGray3250.empty()) {
                overlay.post {
                    overlay.clearDetectedCircle3250()
                    onReady3250(false)
                }
                return
            }

            val maxDimTarget3250 = 600.0

            val maxSide3250 =
                max(
                    matGray3250.cols(),
                    matGray3250.rows()
                ).toDouble()

            val scale3250 =
                if (maxSide3250 > maxDimTarget3250) {
                    maxDimTarget3250 / maxSide3250
                } else {
                    1.0
                }

            work3250 = Mat()

            if (scale3250 < 1.0) {
                Imgproc.resize(
                    matGray3250,
                    work3250,
                    CvSize(
                        matGray3250.cols() * scale3250,
                        matGray3250.rows() * scale3250
                    )
                )
            } else {
                matGray3250.copyTo(
                    work3250
                )
            }

            Imgproc.equalizeHist(
                work3250,
                work3250
            )

            Imgproc.GaussianBlur(
                work3250,
                work3250,
                CvSize(
                    7.0,
                    7.0
                ),
                0.0
            )

            highlights3250 = Mat()

            Imgproc.threshold(
                work3250,
                highlights3250,
                245.0,
                255.0,
                Imgproc.THRESH_BINARY
            )

            val kernel3250 =
                Mat.ones(
                    3,
                    3,
                    CvType.CV_8U
                )

            Imgproc.morphologyEx(
                highlights3250,
                highlights3250,
                Imgproc.MORPH_CLOSE,
                kernel3250
            )

            kernel3250.release()

            work3250.setTo(
                Scalar(250.0),
                highlights3250
            )

            val minDim3250 =
                min(
                    work3250.rows(),
                    work3250.cols()
                )

            val minR3250 =
                (0.18 * minDim3250).toInt()

            val maxR3250 =
                (0.48 * minDim3250).toInt()

            circles3250 = Mat()

            Imgproc.HoughCircles(
                work3250,
                circles3250,
                Imgproc.HOUGH_GRADIENT,
                1.2,
                minDim3250 * 0.6,
                160.0,
                32.0,
                minR3250,
                maxR3250
            )

            if (circles3250.empty()) {
                overlay.post {
                    overlay.clearDetectedCircle3250()
                    onReady3250(false)
                }
                return
            }

            val circle3250 =
                circles3250.get(
                    0,
                    0
                )

            if (
                circle3250 == null ||
                circle3250.size < 3
            ) {
                overlay.post {
                    overlay.clearDetectedCircle3250()
                    onReady3250(false)
                }
                return
            }

            val invScale3250 =
                if (scale3250 < 1.0) {
                    (1.0 / scale3250).toFloat()
                } else {
                    1f
                }

            val cxBuf3250 =
                circle3250[0].toFloat() *
                        invScale3250

            val cyBuf3250 =
                circle3250[1].toFloat() *
                        invScale3250

            val rBuf3250 =
                circle3250[2].toFloat() *
                        invScale3250

            Log.d(
                "Precal/StillBlend",
                "LIVE_GUIDE3250 " +
                        "cx=%.2f ".format(
                            Locale.US,
                            cxBuf3250
                        ) +
                        "cy=%.2f ".format(
                            Locale.US,
                            cyBuf3250
                        ) +
                        "r=%.2f".format(
                            Locale.US,
                            rBuf3250
                        )
            )

            overlay.post {

                val targetRBuf3250 =
                    targetRadiusProvider3250(
                        w3250,
                        h3250
                    )

                if (targetRBuf3250 == null) {
                    overlay.clearDetectedCircle3250()
                    onReady3250(false)
                    return@post
                }

                overlay.setTargetCircleFromBuffer3250(
                    cxBuf3250 = w3250 * 0.5f,
                    cyBuf3250 = h3250 * 0.5f,
                    rBuf3250 = targetRBuf3250
                )

                val ready3250 =
                    overlay.setDetectedCircleFromBuffer3250(
                        cxBuf3250,
                        cyBuf3250,
                        rBuf3250
                    )

                onReady3250(
                    ready3250
                )
            }

        } catch (t3250: Throwable) {

            Log.w(
                "Precal/StillBlend",
                "LIVE_GUIDE3250 exception=${t3250.message}"
            )

            overlay.post {
                overlay.clearDetectedCircle3250()
                onReady3250(false)
            }

        } finally {

            circles3250?.release()
            highlights3250?.release()
            work3250?.release()
            matGray3250?.release()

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


