package com.dg.precaldnp.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.Rational
import android.view.Surface
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.dg.precaldnp.R
import com.dg.precaldnp.model.DnpShotHint3250
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.model.WorkEye3250
import com.dg.precaldnp.overlay.DnpFilOverlayFrame3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import com.dg.precaldnp.vision.FilParser3250
import com.dg.precaldnp.vision.IrisDnpLandmarker3250
import com.dg.precaldnp.vision.PupilFrameEngine3250
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@ExperimentalCamera2Interop
@Suppress("unused")
class DnpFaceCaptureActivity : ComponentActivity() {

    companion object {
        private const val TAG = "DnpFaceCapture"

        const val EXTRA_FIL_URI = "extra_fil_uri"
        const val EXTRA_ORDER_ID = "extra_order_id"
        const val EXTRA_SHAPE_TRACE = "extra_shape_trace"
        const val EXTRA_FIL_CURVE_PROFILE_3250 = "extra_fil_curve_profile_3250"

        private const val FIL_INNER_REDUCTION_TOTAL_MM_3250 = 0.6
        private const val FIL_OVER_INNER_MM_PER_SIDE_3250 =
            FIL_INNER_REDUCTION_TOTAL_MM_3250 / 2.0 // = 0.30 mm por lado

        private val DNP_LIGHT_SWEEP_PCTS_3250 = intArrayOf(0, 30, 60, 30, 0)
        private const val DNP_LIGHT_SETTLE_MS_3250 = 180L

        const val EXTRA_CLEANUP_ON_EXIT_3250 = "extra_cleanup_on_exit_3250"
    }

    // --- Extras
    private lateinit var filUri3250: Uri
    private lateinit var orderId3250: String
    private lateinit var shapeTrace3250: ShapeTraceResult
    private var filCurveProfile3250: String = "BASE4_DEFAULT"

    // --- FIL
    private lateinit var filOdMm3250: FilContourBuilder3250.ContourMm3250
    private lateinit var filOiMm3250: FilContourBuilder3250.ContourMm3250

    // --- CameraX
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null

    // --- UI
    private lateinit var previewView: PreviewView
    private lateinit var overlay: DnpFilOverlayFrame3250
    private lateinit var tvInfo: TextView
    private lateinit var btnCapture: ImageButton
    private lateinit var layoutProcessing: View

    // --- Exec
    private lateinit var analysisExecutor: ExecutorService
    private lateinit var measureExecutor: ExecutorService

    // --- Engines
    private lateinit var pupilEngine3250: PupilFrameEngine3250
    private var irisEngine3250: IrisDnpLandmarker3250? = null

    // --- Runtime
    @Volatile
    private var lastShotHint3250: DnpShotHint3250? = null

    @Volatile
    private var busyCapture3250 = false

    private val reqCam = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startCamera()
        } else {
            Toast.makeText(
                this,
                getString(R.string.permissions_dnp_camera_required),
                Toast.LENGTH_LONG
            ).show()
            finish()
        }
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dnp_face_capture)
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootDnp))

        previewView = findViewById(R.id.previewView)
        overlay = findViewById(R.id.overlayFrame)
        tvInfo = findViewById(R.id.tvInfoDnp)
        btnCapture = findViewById(R.id.btnCaptureFace)
        layoutProcessing = findViewById(R.id.layoutProcessing)

        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE

        layoutProcessing.bringToFront()
        showProcessing(false)

        pupilEngine3250 = PupilFrameEngine3250(this)

        analysisExecutor = Executors.newSingleThreadExecutor()
        measureExecutor = Executors.newSingleThreadExecutor()

        val filUri = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_FIL_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_FIL_URI)
        }

        val orderId = intent.getStringExtra(EXTRA_ORDER_ID)

        val shapeTrace = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_SHAPE_TRACE, ShapeTraceResult::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_SHAPE_TRACE)
        }

        if (filUri == null || orderId.isNullOrBlank() || shapeTrace == null) {
            Toast.makeText(
                this,
                getString(R.string.errors_dnp_missing_inputs),
                Toast.LENGTH_LONG
            ).show()
            finish()
            return
        }

        filUri3250 = filUri
        orderId3250 = orderId
        shapeTrace3250 = shapeTrace
        filCurveProfile3250 =
            intent.getStringExtra(EXTRA_FIL_CURVE_PROFILE_3250) ?: "BASE4_DEFAULT"

        Log.d(TAG, "FIL_CURVE_PROFILE3250 profile=$filCurveProfile3250 source=intent")

        val filText = DnpFacePipeline3250.readTextFromUri(this, filUri3250) ?: run {
            Toast.makeText(
                this,
                getString(R.string.errors_dnp_cannot_read_fil),
                Toast.LENGTH_LONG
            ).show()
            finish()
            return
        }

        val parsed = FilParser3250.parseFromText(filText)
        overlay.setFilParsed3250(parsed)

        val od = FilContourBuilder3250.buildOdFromParsed3250(parsed)
        val oi = FilContourBuilder3250.flipOdToOi3250(od)

        filOdMm3250 = od
        filOiMm3250 = oi

        Log.d(
            TAG,
            "FIL mm: H=${"%.2f".format(filOdMm3250.hboxFromPts)} " +
                    "V=${"%.2f".format(filOdMm3250.vboxFromPts)}"
        )

        irisEngine3250 = try {
            IrisDnpLandmarker3250(this)
        } catch (_: Throwable) {
            null
        }

        tvInfo.text = getString(R.string.capture_face_order_label, orderId3250)
        btnCapture.setOnClickListener { startBurstAndMeasure3250() }
    }

    override fun onStart() {
        super.onStart()
        if (!hasCameraPermission()) {
            reqCam.launch(Manifest.permission.CAMERA)
        } else {
            startCamera()
        }
    }

    override fun onStop() {
        super.onStop()
        forceTorchOffAfterLightSweep3250("activity_stop")
        cameraProvider?.unbindAll()
    }

    override fun onDestroy() {
        super.onDestroy()
        forceTorchOffAfterLightSweep3250("activity_destroy")
        try {
            analysisExecutor.shutdown()
        } catch (_: Throwable) {
        }
        try {
            measureExecutor.shutdown()
        } catch (_: Throwable) {
        }
        try {
            irisEngine3250?.close()
        } catch (_: Throwable) {
        }
    }

    // ============================================================
    // CameraX
    // ============================================================

    @ExperimentalCamera2Interop
    private fun startCamera() {
        previewView.post {
            val providerFuture = ProcessCameraProvider.getInstance(this)
            providerFuture.addListener({
                val provider = try {
                    providerFuture.get()
                } catch (t: Throwable) {
                    Log.e(TAG, "CameraProvider get() error", t)
                    Toast.makeText(
                        this,
                        getString(R.string.errors_dnp_camera_start_failed),
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                    return@addListener
                }

                cameraProvider = provider

                val rotation = previewView.display?.rotation ?: Surface.ROTATION_0

                val resolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(
                        AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                    )
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setTargetRotation(rotation)
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val ic = ImageCapture.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setTargetRotation(rotation)
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                    .build()

                val ia = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setTargetRotation(rotation)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                var lastHintUiTs3250 = 0L

                ia.setAnalyzer(analysisExecutor) { imageProxy ->
                    imageProxy.use {
                        val now = SystemClock.uptimeMillis()

                        if (now - lastHintUiTs3250 >= 100L) {
                            lastHintUiTs3250 = now

                            val shotHint3250 = overlay.buildShotHint3250(
                                rotationDeg3250 = imageProxy.imageInfo.rotationDegrees,
                                workEye3250 = WorkEye3250.RIGHT_OD
                            )

                            if (shotHint3250 != null) {
                                lastShotHint3250 = shotHint3250
                                overlay.postInvalidateOnAnimation()
                            } else {
                                Log.w(
                                    TAG,
                                    "SHOT_HINT_CONTRACT_SKIP3250 reason=overlay_buildShotHint_null"
                                )
                            }
                        }
                    }
                }

                val vw = previewView.width
                val vh = previewView.height
                val aspect = if (vw > 0 && vh > 0) Rational(vw, vh) else Rational(4, 3)

                val viewPort = ViewPort.Builder(aspect, rotation)
                    .setScaleType(ViewPort.FIT)
                    .build()

                val group = UseCaseGroup.Builder()
                    .setViewPort(viewPort)
                    .addUseCase(preview)
                    .addUseCase(ic)
                    .addUseCase(ia)
                    .build()

                provider.unbindAll()
                camera = provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    group
                )
                imageCapture = ic

                try {
                    camera?.cameraControl?.setZoomRatio(1.0f)
                } catch (_: Throwable) {
                }

                logCamera2ControlAudit3250(camera)

                overlay.bringToFront()
                layoutProcessing.bringToFront()
                showProcessing(false)
            }, ContextCompat.getMainExecutor(this))
        }
    }

    @ExperimentalCamera2Interop
    private fun logCamera2ControlAudit3250(camera3250: Camera?) {
        val cam3250 = camera3250 ?: return

        runCatching {
            val info3250 = Camera2CameraInfo.from(cam3250.cameraInfo)
            val cameraId3250 = info3250.cameraId

            val isoRange3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE
                )

            val exposureRange3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE
                )

            val apertures3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES
                )

            val focalLengths3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
                )

            val minFocus3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE
                )

            val afModes3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES
                )?.joinToString(",")

            val aeModes3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES
                )?.joinToString(",")

            val exposureState3250 = cam3250.cameraInfo.exposureState
            val zoomState3250 = cam3250.cameraInfo.zoomState.value

            Log.d(
                TAG,
                "CAMERA2_CONTROL_AUDIT3250 cameraId=$cameraId3250 " +
                        "isoRange=$isoRange3250 exposureRange=$exposureRange3250 " +
                        "apertures=${apertures3250?.joinToString()} " +
                        "focalLengths=${focalLengths3250?.joinToString()} " +
                        "minFocusDistance=$minFocus3250 afModes=$afModes3250 aeModes=$aeModes3250 " +
                        "exposureCompRange=${exposureState3250.exposureCompensationRange} " +
                        "exposureCompStep=${exposureState3250.exposureCompensationStep} " +
                        "zoomRatio=${zoomState3250?.zoomRatio} " +
                        "minZoom=${zoomState3250?.minZoomRatio} " +
                        "maxZoom=${zoomState3250?.maxZoomRatio} " +
                        "policy=no_af_no_dynamic_zoom_no_manual_override"
            )
        }.onFailure {
            Log.w(
                TAG,
                "CAMERA2_CONTROL_AUDIT3250 failed=${it.javaClass.simpleName}:${it.message}"
            )
        }
    }

    // ============================================================
    // Burst + Measure
    // ============================================================

    private fun startBurstAndMeasure3250() {
        val ic = imageCapture ?: return
        if (busyCapture3250) return

        val snap = lastShotHint3250 ?: run {
            Toast.makeText(
                this,
                getString(R.string.errors_dnp_overlay_not_ready),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val okWorkBox = when (snap.workEye3250) {
            WorkEye3250.RIGHT_OD -> snap.rightBoxPreview != null && snap.rightBoxReal3250
            WorkEye3250.LEFT_OI -> snap.leftBoxPreview != null && snap.leftBoxReal3250
        }

        if (!okWorkBox) {
            Toast.makeText(
                this,
                getString(R.string.errors_dnp_overlay_missing_box),
                Toast.LENGTH_LONG
            ).show()
            return
        }

        Log.d(
            TAG,
            "DEBUG_FALLBACK_65_NOT_OFFICIAL metricSource=DEBUG_FALLBACK_65_NOT_OFFICIAL " +
                    "official=false reason=opposite_pupil_roi_guidance_only dxMm=65.0"
        )

        busyCapture3250 = true
        btnCapture.isEnabled = false
        showProcessing(true)

        Toast.makeText(
            this,
            getString(R.string.capture_dnp_capturing_best_frames),
            Toast.LENGTH_SHORT
        ).show()

        val cfg = DnpBurstOrchestrator3250.BurstConfig3250(
            durationMs = 0L,
            maxShots = DNP_LIGHT_SWEEP_PCTS_3250.size,
            delayMs = 60L,
            topK = DNP_LIGHT_SWEEP_PCTS_3250.size,
            keepTopKOnFail = true,
            lightSweepPct3250 = DNP_LIGHT_SWEEP_PCTS_3250,
            beforeShotLight3250 = { shotIndex3250, pct3250, continueShot3250 ->
                applyTorchPctForBurstShot3250(
                    shotIndex3250 = shotIndex3250,
                    pct3250 = pct3250,
                    afterSettled3250 = continueShot3250
                )
            },
            afterBurstLight3250 = {
                forceTorchOffAfterLightSweep3250("burst_finalize")
            }
        )

        Log.d(
            TAG,
            "DNP_LIGHT_SWEEP3250 start sweep=${DNP_LIGHT_SWEEP_PCTS_3250.joinToString("/")}"
        )

        forceTorchOffAfterLightSweep3250("before_light_sweep")

        DnpBurstOrchestrator3250.run3250(
            ctx = this,
            imageCapture = ic,
            authority = "${packageName}.fileprovider",
            orderId = orderId3250,
            cfg = cfg,
            bgExecutor = measureExecutor,

            measure = { u ->
                DnpFacePipeline3250.measureArcFitOnlyCore3250(
                    ctx = this,
                    savedUri = u,
                    st = shapeTrace3250,
                    sp = snap,
                    orderId3250 = orderId3250,
                    filOdMm = filOdMm3250,
                    filOiMm = filOiMm3250,
                    irisEngine = irisEngine3250,
                    pupilEngine = pupilEngine3250,
                    filOverInnerMmPerSide = FIL_OVER_INNER_MM_PER_SIDE_3250,
                    saveRingRoiDebug = false,
                    stage = DnpFacePipeline3250.StageCb3250 { resId ->
                        runOnUiThread {
                            tvInfo.text = getString(resId)
                        }
                    }
                )
            },

            score = { _, sharpness -> sharpness },

            cleanupTokens = { out ->
                val toks = ArrayList<String>(2)
                val dbg = out.dbgPath3250
                if (!dbg.isNullOrBlank()) toks.add(dbg)
                toks
            }
        ) { res ->
            runOnUiThread {
                forceTorchOffAfterLightSweep3250("burst_done_ui")

                busyCapture3250 = false
                btnCapture.isEnabled = true
                showProcessing(false)

                val out = res.bestOut
                if (out == null) {
                    Toast.makeText(
                        this,
                        getString(R.string.errors_dnp_measure_failed),
                        Toast.LENGTH_LONG
                    ).show()
                    return@runOnUiThread
                }

                val ancho = (shapeTrace3250.bboxWidthMm ?: Float.NaN).toDouble()
                val alto = (shapeTrace3250.bboxHeightMm ?: Float.NaN).toDouble()
                val filEyeSizeMm =
                    intent.getFloatExtra("EXTRA_FIL_EYESIZE_MM", Float.NaN).toDouble()
                val diag = filEyeSizeMm.takeIf { it.isFinite() } ?: Double.NaN

                val result = DnpFacePipeline3250.metricsToMeasurementResult3250(
                    m = out.metrics,
                    originalUriStr = out.originalUriStr,
                    dbgUriStr = out.dbgPath3250,
                    finalAnnotatedUriStr = out.finalAnnotatedUriStr3250,
                    anchoMm = ancho,
                    altoMm = alto,
                    diagMayorMm = diag,
                    filHboxMm = filOdMm3250.hboxFromPts,
                    filVboxMm = filOdMm3250.vboxFromPts,
                    filEyeSizeMm = filEyeSizeMm
                )

                val intent = Intent(this, ResultsActivity::class.java).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    putExtra(ResultsActivity.KEY_RESULT, result)
                    putExtra(ResultsActivity.KEY_IMAGE_URI, out.originalUriStr)
                    putExtra(ResultsActivity.EXTRA_DEBUG_URI_3250, out.dbgPath3250)
                    putExtra(ResultsActivity.EXTRA_ORDER_ID_3250, orderId3250)
                    putStringArrayListExtra(
                        EXTRA_CLEANUP_ON_EXIT_3250,
                        ArrayList(res.cleanupOnExit)
                    )
                }

                startActivity(intent)
                finish()
            }
        }
    }

    private fun applyTorchPctForBurstShot3250(
        shotIndex3250: Int,
        pct3250: Int,
        afterSettled3250: () -> Unit
    ) {
        val cam3250 = camera
        val hasFlash3250 =
            runCatching { cam3250?.cameraInfo?.hasFlashUnit() == true }
                .getOrDefault(false)

        if (cam3250 == null || !hasFlash3250) {
            Log.d(
                TAG,
                "DNP_LIGHT_SWEEP3250 shot=$shotIndex3250 pct=$pct3250 " +
                        "applied=OFF reason=no_flash_or_camera"
            )
            previewView.postDelayed(afterSettled3250, DNP_LIGHT_SETTLE_MS_3250)
            return
        }

        if (pct3250 <= 0) {
            runCatching {
                cam3250.cameraControl.enableTorch(false)
            }.onSuccess {
                Log.d(
                    TAG,
                    "DNP_LIGHT_SWEEP3250 shot=$shotIndex3250 pct=0 applied=OFF"
                )
            }.onFailure {
                Log.w(
                    TAG,
                    "DNP_LIGHT_SWEEP3250 shot=$shotIndex3250 pct=0 offFailed " +
                            "error=${it.javaClass.simpleName}:${it.message}"
                )
            }

            previewView.postDelayed(afterSettled3250, DNP_LIGHT_SETTLE_MS_3250)
            return
        }

        val maxStrength3250 =
            runCatching { cam3250.cameraInfo.maxTorchStrengthLevel }
                .getOrDefault(1)

        val strengthSupported3250 = maxStrength3250 > 1

        if (strengthSupported3250) {
            val level3250 =
                ((maxStrength3250 * pct3250 + 50) / 100)
                    .coerceIn(1, maxStrength3250)

            runCatching {
                cam3250.cameraControl.enableTorch(true)
                cam3250.cameraControl.setTorchStrengthLevel(level3250)
            }.onSuccess {
                Log.d(
                    TAG,
                    "DNP_LIGHT_SWEEP3250 shot=$shotIndex3250 pct=$pct3250 " +
                            "max=$maxStrength3250 level=$level3250 strengthSupported=true"
                )
            }.onFailure {
                runCatching { cam3250.cameraControl.enableTorch(false) }
                Log.w(
                    TAG,
                    "DNP_LIGHT_SWEEP3250 shot=$shotIndex3250 pct=$pct3250 " +
                            "failed action=force_off error=${it.javaClass.simpleName}:${it.message}"
                )
            }
        } else {
            runCatching {
                cam3250.cameraControl.enableTorch(true)
            }.onSuccess {
                Log.d(
                    TAG,
                    "DNP_LIGHT_SWEEP3250 shot=$shotIndex3250 pct=$pct3250 " +
                            "applied=BINARY_ON strengthSupported=false"
                )
            }.onFailure {
                Log.w(
                    TAG,
                    "DNP_LIGHT_SWEEP3250 shot=$shotIndex3250 pct=$pct3250 " +
                            "binaryOnFailed error=${it.javaClass.simpleName}:${it.message}"
                )
            }
        }

        previewView.postDelayed(afterSettled3250, DNP_LIGHT_SETTLE_MS_3250)
    }

    private fun forceTorchOffAfterLightSweep3250(reason3250: String) {
        runCatching {
            camera?.cameraControl?.enableTorch(false)
        }.onSuccess {
            Log.d(TAG, "DNP_LIGHT_SWEEP3250 torchOff reason=$reason3250")
        }.onFailure {
            Log.w(
                TAG,
                "DNP_LIGHT_SWEEP3250 torchOffFailed reason=$reason3250 " +
                        "error=${it.javaClass.simpleName}:${it.message}"
            )
        }
    }

    private fun showProcessing(show: Boolean) {
        layoutProcessing.visibility = if (show) View.VISIBLE else View.GONE
        if (show) layoutProcessing.bringToFront()
    }
}