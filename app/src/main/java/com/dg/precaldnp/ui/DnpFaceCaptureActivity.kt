package com.dg.precaldnp.ui

import com.dg.precaldnp.analytics.PrecalAnalytics3250

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.Rational
import android.view.Surface
import android.view.View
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
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.dg.precaldnp.billing.PlayBilling3250
import com.dg.precaldnp.R
import com.dg.precaldnp.model.DnpShotHint3250
import com.dg.precaldnp.model.EyePresence3250
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.model.WorkEye3250
import com.dg.precaldnp.monetization.FirebaseUsage3250
import com.dg.precaldnp.monetization.PrecalTrialUsage3250
import com.dg.precaldnp.overlay.DnpFilOverlayFrame3250
import com.dg.precaldnp.vision.CameraGeometryDistance3250
import com.dg.precaldnp.vision.DnpMeasurementResult3250
import com.dg.precaldnp.vision.DnpDistanceProbeMath3250
import com.dg.precaldnp.vision.DnpDistanceRollingMedian3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import com.dg.precaldnp.vision.FilParser3250
import com.dg.precaldnp.vision.IrisDnpLandmarker3250
import com.dg.precaldnp.vision.PupilFrameEngine3250
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.firebase.auth.FirebaseAuth
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
@Suppress("unused")
class DnpFaceCaptureActivity : ComponentActivity() {

    companion object {
        private const val TAG = "DnpFaceCapture"

        const val EXTRA_FIL_URI = "extra_fil_uri"
        const val EXTRA_FINAL_FIL_URI_3250 = "extra_final_fil_uri_3250"
        const val EXTRA_ORDER_ID = "extra_order_id"
        const val EXTRA_SHAPE_TRACE = "extra_shape_trace"
        const val EXTRA_FIL_CURVE_PROFILE_3250 = "extra_fil_curve_profile_3250"

        // Maximo de exposicion continua del paciente a torch (watchdog REAL).
        private const val DNP_TORCH_FILL_MS_3250 = 1500L
        private const val DNP_TORCH_WARMUP_MS_3250 = 150L

        // Rafaga facial corta: el mejor JPEG se conserva en RAM durante captura.
        // Se apaga torch antes de convertir/guardar el PNG full-res ganador.
        // La duracion cuenta desde el primer pedido de foto, no desde torch ON.
        private const val DNP_BURST_DURATION_MS_3250 = 1100L
        private const val DNP_BURST_MAX_SHOTS_3250 = 3
        private const val DNP_BURST_COMPARE_K_3250 = 5

        // Time in continuous valid framing, not a blind delay.
        private const val DNP_AUTO_STABLE_MS_3250 = 1000L
        private const val DNP_AUTO_MAX_PROBE_GAP_MS_3250 = 1200L
        private const val DNP_AUTO_MAX_YAW_DEG_3250 = 5f
        private const val DNP_AUTO_MAX_PITCH_DEG_3250 = 12f
        private const val DNP_AUTO_MAX_ROLL_DEG_3250 = 5f
        private const val DNP_AUTO_MAX_MIDPOINT_DRIFT_3250 = 0.012f
        private const val DNP_AUTO_MAX_IRIS_SPAN_CHANGE_3250 = 0.08f
        // Autodisparo: margen de encuadre, no calibracion ni autoridad metrica.
        private const val DNP_AUTO_MIN_MM_3250 = 580.0
        private const val DNP_AUTO_MAX_MM_3250 = 620.0
        private const val DNP_AUTO_MIN_SAMPLES_3250 = 3
        private const val DNP_AUTO_GREEN_PREVIEW_MS_3250 = 120L

        const val EXTRA_CLEANUP_ON_EXIT_3250 = "extra_cleanup_on_exit_3250"
    }

    // --- Extras
    private lateinit var filUri3250: Uri
    private lateinit var finalFilUri3250: Uri
    private var frontalPrior3250: com.dg.precaldnp.model.PrecalFrontalPrior3250? = null
    private lateinit var orderId3250: String
    private var officialPrecalA3250=Double.NaN
    private var officialPrecalB3250=Double.NaN
    private var officialPrecalDiag3250=Double.NaN
    private var officialPrecalCirc3250=Double.NaN

    private var captureInitialized3250 = false
    private var activityStarted3250 = false
    private val accountLauncher3250 = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result3250 ->
        if (result3250.resultCode == RESULT_OK) checkMeasurementAccess3250()
        else returnToWelcome3250()
    }
    private val plansLauncher3250 = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result3250 ->
        if (result3250.resultCode == RESULT_OK) initializeCapture3250()
        else returnToWelcome3250()
    }

    // --- FIL
    private lateinit var filOdMm3250: FilContourBuilder3250.ContourMm3250
    private lateinit var filOiMm3250: FilContourBuilder3250.ContourMm3250
    private lateinit var finalFilOdMm3250: FilContourBuilder3250.ContourMm3250


    // --- CameraX
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null

    // --- UI
    private lateinit var previewView: PreviewView
    private lateinit var overlay: DnpFilOverlayFrame3250
    private lateinit var tvInfo: TextView
    private lateinit var layoutProcessing: View

    // --- Exec (separados)
    private lateinit var analysisExecutor: ExecutorService
    private lateinit var measureExecutor: ExecutorService

    // --- Engines
    private lateinit var pupilEngine3250: PupilFrameEngine3250
    private var irisEngine3250: IrisDnpLandmarker3250? = null
    private var irisPreviewEngine3250: IrisDnpLandmarker3250? = null

    // --- Distance probe (preview only, authority=false)
    private var cameraGeometryDistance3250: CameraGeometryDistance3250? = null
    private val distanceRollingMedian3250 =
        DnpDistanceRollingMedian3250(
            maxSamples3250 = 10
        )

    // --- Runtime
    @Volatile
    private var lastShotHint3250: DnpShotHint3250? = null

    // Independiente del ojo de trabajo del overlay.
    @Volatile
    private var eyePresenceMode3250: EyePresence3250 = EyePresence3250.BOTH

    private var frames3250 = 0

    // Independent 1-second Face video window; no change to FIL/DNP decisions.
    private val faceVideo3dWindow3250 = Video3dControlledWindow3250("FACE")
    private val faceVideo3dTorch3250 by lazy(LazyThreadSafetyMode.NONE) {
        Video3dTorchGuard3250("FACE",previewView)
    }
    private var faceVideo3dPending3250 = false
    private var faceVideo3dReadyForStill3250 = false
    private var faceVideo3dEndCallback3250: Runnable? = null
    @Volatile private var faceVideo3dPendingExport3250:Video3dControlledWindow3250.Session3250?=null

    @Volatile
    private var busyCapture3250 = false
    private var torchFillActive3250 = false
    private var torchFillOffRunnable3250: Runnable? = null

    // Control de autodisparo: solo hilo principal.
    private var autoCaptureArmed3250 = true
    private var autoFailedNeedsExit3250 = false
    private var autoStableSince3250 = -1L
    private var autoAlignedCount3250 = 0
    private var autoLastAligned3250 = false
    private var autoAnchor3250: FloatArray? = null
    private var autoLastProbeUiMs3250 = 0L
    private var autoPendingStart3250: Runnable? = null

    private val reqCam = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera() else {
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
        showAccessWaiting3250()
        checkMeasurementAccess3250()
    }

    private fun checkMeasurementAccess3250() {
        if (FirebaseAuth.getInstance().currentUser == null) {
            accountLauncher3250.launch(Intent(this, GoogleAccountSignInActivity3250::class.java))
            return
        }

        FirebaseUsage3250.readCount3250(
            PrecalTrialUsage3250.Type3250.DNP
        ) { usageResult3250 ->
            if (isFinishing || isDestroyed) return@readCount3250
            usageResult3250.onSuccess { count3250 ->
                if (count3250 < PrecalTrialUsage3250.FREE_LIMIT_3250) {
                    initializeCapture3250()
                } else {
                    checkPlayEntitlement3250()
                }
            }.onFailure {
                Toast.makeText(this, R.string.billing_error_generic, Toast.LENGTH_LONG).show()
                returnToWelcome3250()
            }
        }
    }

    private fun returnToWelcome3250() {
        startActivity(Intent(this, WelcomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }

    private fun showAccessWaiting3250() {
        val panel = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(32,32,32,32)
        }
        panel.addView(android.widget.ProgressBar(this))
        panel.addView(android.widget.TextView(this).apply {
            setText(R.string.results_ai_processing_wait)
            gravity = android.view.Gravity.CENTER
        })
        panel.addView(android.widget.Button(this).apply {
            setText(android.R.string.cancel)
            setOnClickListener { returnToWelcome3250() }
        })
        setContentView(panel)
    }

    private fun checkPlayEntitlement3250() {
        PlayBilling3250.checkEntitlement3250(this, PrecalTrialUsage3250.Type3250.DNP) {
            if (isFinishing || isDestroyed) return@checkEntitlement3250
            when (it) {
                true -> initializeCapture3250()
                false, null -> {
                    if (it == null) {
                        Toast.makeText(
                            this, R.string.billing_error_generic, Toast.LENGTH_LONG
                        ).show()
                    }
                    plansLauncher3250.launch(
                        Intent(this, PlansActivity3250::class.java).putExtra(
                            PlansActivity3250.EXTRA_REQUIRED_TYPE_3250,
                            PrecalTrialUsage3250.Type3250.DNP.name
                        )
                    )
                }
            }
        }
    }

    private fun validPrecalBridge3250(prior: com.dg.precaldnp.model.PrecalFrontalPrior3250?): Boolean {
        if (prior?.fullPhotoGeometry3250?.valid3250 != true) return false
        val frame = prior.frame00Bridge3250
        val bridge = if (frame != null) PrecalBridgeOutput3250.fromFrame003250(frame)?.dblMm
            else prior.nasalMeasurement3250?.bridgeCorrectedMm3250?.toDouble()
        return bridge != null && bridge.isFinite() && bridge > 0.0
    }

    private fun initializeCapture3250() {
        if (captureInitialized3250 || isFinishing || isDestroyed) return
        captureInitialized3250 = true
        setContentView(R.layout.activity_dnp_face_capture)
        PrecalAnalytics3250.track3250(this, "dnp_pantalla_captura", "dnp", "abierto")
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootDnp))

        previewView = findViewById(R.id.previewView)
        overlay = findViewById(R.id.overlayFrame)
        tvInfo = findViewById(R.id.tvInfoDnp)
        layoutProcessing = findViewById(R.id.layoutProcessing)

        // Eye mode changes only clinical eye presence, not FIL pose or optical fit.
        // Keep labels short and a localized OD/OI key visible to avoid truncation.
        val bottomBar3250 = findViewById<android.widget.LinearLayout>(R.id.bottomBar)
        val eyeSelectorTitle3250 = TextView(this).apply {
            text = getString(R.string.manual_box_eye_label)
            textSize = 14f
            gravity = android.view.Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
        }
        val presenceRow3250 = android.widget.RadioGroup(this).apply {
            orientation = android.widget.RadioGroup.HORIZONTAL
            val options3250 = listOf(
                Triple(EyePresence3250.BOTH,
                    getString(R.string.capture_eye_presence_both),
                    getString(R.string.capture_eye_presence_both)),
                Triple(EyePresence3250.OD_ONLY,
                    getString(R.string.results_eye_od),
                    getString(R.string.capture_eye_presence_od)),
                Triple(EyePresence3250.OI_ONLY,
                    getString(R.string.results_eye_oi),
                    getString(R.string.capture_eye_presence_oi))
            )
            val ids3250 = mutableMapOf<Int, EyePresence3250>()
            options3250.forEach { (mode3250, label3250, spokenLabel3250) ->
                val rb3250 = android.widget.RadioButton(this@DnpFaceCaptureActivity).apply {
                    id = View.generateViewId()
                    text = label3250
                    contentDescription = spokenLabel3250
                    textSize = 14f
                    isSingleLine = false
                    maxLines = 2
                    minimumHeight = (48f * resources.displayMetrics.density).toInt()
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setTextColor(android.graphics.Color.WHITE)
                    buttonTintList = android.content.res.ColorStateList.valueOf(
                        android.graphics.Color.WHITE
                    )
                }
                ids3250[rb3250.id] = mode3250
                addView(rb3250,
                    android.widget.RadioGroup.LayoutParams(0,
                        android.widget.RadioGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            setOnCheckedChangeListener { _, selectedId3250 ->
                val next3250 = ids3250[selectedId3250] ?: EyePresence3250.BOTH
                if (eyePresenceMode3250 != next3250) {
                    eyePresenceMode3250 = next3250
                    lastShotHint3250 = lastShotHint3250?.copy(
                        eyePresence3250 = next3250,
                        workEye3250 = if (next3250 == EyePresence3250.OI_ONLY)
                            WorkEye3250.LEFT_OI else WorkEye3250.RIGHT_OD
                    )
                    resetAutoCapture3250("eye_presence_changed")
                    Log.d(TAG, "EYE_PRESENCE_MODE3250 selected=$next3250")
                }
            }
            check(getChildAt(0).id)
        }
        val eyeSelectorKey3250 = TextView(this).apply {
            text = getString(R.string.manual_eye_od) + "     " +
                getString(R.string.manual_eye_oi)
            textSize = 12f
            gravity = android.view.Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
            setPadding(0, 0, 0, (6f * resources.displayMetrics.density).toInt())
        }
        bottomBar3250.addView(eyeSelectorTitle3250, 0,
            android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
        bottomBar3250.addView(presenceRow3250, 1,
            android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
        bottomBar3250.addView(eyeSelectorKey3250, 2,
            android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))

        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE

        layoutProcessing.bringToFront()
        showProcessing(false)

        pupilEngine3250 = PupilFrameEngine3250(this)

        analysisExecutor = Executors.newSingleThreadExecutor()
        measureExecutor = Executors.newSingleThreadExecutor()

        // ===== extras
        frontalPrior3250 = if (Build.VERSION.SDK_INT >= 33) {
            intent.getSerializableExtra(com.dg.precaldnp.model.PrecalFrontalPrior3250.EXTRA_3250,
                com.dg.precaldnp.model.PrecalFrontalPrior3250::class.java)
        } else {
            @Suppress("DEPRECATION")
            (intent.getSerializableExtra(com.dg.precaldnp.model.PrecalFrontalPrior3250.EXTRA_3250)
                as? com.dg.precaldnp.model.PrecalFrontalPrior3250)
        }
        val filUri = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_FIL_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_FIL_URI)
        }
        val finalFilUri = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_FINAL_FIL_URI_3250, Uri::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_FINAL_FIL_URI_3250)
        }
        val orderId = intent.getStringExtra(EXTRA_ORDER_ID)
        val shapeTrace = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_SHAPE_TRACE, ShapeTraceResult::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_SHAPE_TRACE)
        }

        if (filUri == null || finalFilUri == null || orderId.isNullOrBlank() ||
            shapeTrace == null || !validPrecalBridge3250(frontalPrior3250)) {
            Toast.makeText(this, getString(R.string.errors_dnp_missing_inputs), Toast.LENGTH_LONG).show()
            finish()
            return
        }

        filUri3250 = filUri
        finalFilUri3250 = finalFilUri
        orderId3250 = orderId
        officialPrecalA3250=intent.getDoubleExtra("PRECAL_OFFICIAL_A_MM3250",Double.NaN)
        officialPrecalB3250=intent.getDoubleExtra("PRECAL_OFFICIAL_B_MM3250",Double.NaN)
        officialPrecalDiag3250=intent.getDoubleExtra("PRECAL_OFFICIAL_DIAG_MM3250",Double.NaN)
        officialPrecalCirc3250=intent.getDoubleExtra("PRECAL_OFFICIAL_CIRC_MM3250",Double.NaN)
        if(!officialPrecalA3250.isFinite()||officialPrecalA3250<=0.0||
            !officialPrecalB3250.isFinite()||officialPrecalB3250<=0.0||
            !officialPrecalDiag3250.isFinite()||officialPrecalDiag3250<=0.0||
            !officialPrecalCirc3250.isFinite()||officialPrecalCirc3250<=0.0) {
            Log.e(TAG,"PRECAL_RESULTS_DIMENSIONS3250 missing_official_from_precal fallback=false")
            Toast.makeText(this,getString(R.string.capture_face_precal_dimensions_missing),
                Toast.LENGTH_LONG).show()
            finish()
            return
        }
        Log.i("PRECAL_RESULTS_DIMENSIONS3250",
            "source=PRECAL_FINAL_FIL A=$officialPrecalA3250 B=$officialPrecalB3250 " +
            "FED=$officialPrecalDiag3250 CIRC=$officialPrecalCirc3250 transformedByFace=false")
        // ===== parse FIL
        val filText = DnpFacePipeline3250.readTextFromUri(this, filUri3250) ?: run {
            Toast.makeText(this, getString(R.string.errors_dnp_cannot_read_fil), Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val parsed = FilParser3250.parseFromText(filText)
        // WorkMatch uses the SAME Precal flat FIL for visible/metric/RGB.
        // Photo Y is used only by the manual BOX display (separate prior).
        val od = FilContourBuilder3250.buildOdFromParsed3250(parsed)
        val oi = FilContourBuilder3250.flipOdToOi3250(od)
        filOdMm3250 = od
        filOiMm3250 = oi

        val finalFilText3250 =
            DnpFacePipeline3250.readTextFromUri(
                this,
                finalFilUri3250
            ) ?: run {
                Toast.makeText(
                    this,
                    getString(R.string.errors_dnp_cannot_read_fil),
                    Toast.LENGTH_LONG
                ).show()
                finish()
                return
            }

        val finalParsed3250 = FilParser3250.parseFromText(finalFilText3250)
        finalFilOdMm3250 = FilContourBuilder3250.buildOdFromParsed3250(finalParsed3250)
        overlay.setFilParsed3250(parsed)
        overlay.setCalculationFilParsed3250(finalParsed3250)
        Log.i(TAG, "FACE_PREVIEW_FIL_AUTHORITY3250 visible=PRECAL_FLAT_FIL " +
            "shotHint=PRECAL_FLAT_UNCOMPENSATED_FIL " +
            "calculation=PRECAL_FLAT_UNCOMPENSATED_FIL " +
            "export=PRECAL_FLAT_FIL fallback=false")

        Log.d(
            TAG,
            "FIL mm: H=${"%.2f".format(filOdMm3250.hboxFromPts)} " +
                    "V=${"%.2f".format(filOdMm3250.vboxFromPts)}"
        )
        irisEngine3250 = try {
            IrisDnpLandmarker3250(this).also {
                Log.i(TAG, "DNP_IRIS_ENGINE_INIT3250 status=OK mode=IMAGE")
            }
        } catch (t3250: Throwable) {
            // Motor principal de medicion, sin fallback silencioso.
            // Antes se ignoraba la excepcion: bajo R8 se perdia el error
            // "Field platform_ ... not found" y la UI quedaba sin medicion.
            Log.e(TAG, "DNP_IRIS_ENGINE_INIT_FAILED3250 fallback=false", t3250)
            Toast.makeText(this, getString(R.string.errors_dnp_measure_failed),
                Toast.LENGTH_LONG).show()
            null
        }

        irisPreviewEngine3250 = try {
            IrisDnpLandmarker3250(
                context = this,
                runningMode3250 = RunningMode.VIDEO
            ).also {
                Log.i(TAG, "DNP_IRIS_ENGINE_INIT3250 status=OK mode=VIDEO")
            }
        } catch (t3250: Throwable) {
            Log.e(TAG, "DISTANCE_PROBE3250 preview_landmarker_init_failed fallback=false", t3250)
            null
        }

        tvInfo.text = getString(R.string.capture_face_order_label, orderId3250)

        // Captura automatica: el paciente no espera una pulsacion.
        overlay.setDistanceProbe3250(null, false, 0, null)
        if (activityStarted3250) startCameraIfReady3250()
    }

    override fun onStart() {
        super.onStart()
        activityStarted3250 = true
        if (captureInitialized3250) startCameraIfReady3250()
    }

    override fun onStop() {
        activityStarted3250 = false
        if (!captureInitialized3250) { super.onStop(); return }
        faceVideo3dTorch3250.cancel3250("activity_stop")
        faceVideo3dEndCallback3250?.let { previewView.removeCallbacks(it) }
        faceVideo3dEndCallback3250=null
        if(faceVideo3dPending3250) {
            val incomplete3250=faceVideo3dWindow3250.finish3250(false)
            Log.w("VIDEO3D_CONTROL3250","stage=FACE_ABORT_ON_STOP frames=${incomplete3250.frames3250.size}")
        }
        faceVideo3dPending3250=false
        faceVideo3dReadyForStill3250=false
        faceVideo3dPendingExport3250?.let { session3250 ->
            faceVideo3dPendingExport3250=null
            Video3dControlledWindow3250.exportAsync3250(this,session3250)
        }
        super.onStop()
        stopTorchFill3250("activity_stop")
        resetAutoCapture3250("activity_stop")
        distanceRollingMedian3250.clear3250()
        imageCapture = null
        camera = null
        cameraGeometryDistance3250 = null
        lastShotHint3250 = null
        cameraProvider?.unbindAll()
    }

    private fun startCameraIfReady3250() {
        if (!hasCameraPermission()) reqCam.launch(Manifest.permission.CAMERA) else startCamera()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!captureInitialized3250) return
        stopTorchFill3250("activity_destroy")
        resetAutoCapture3250("activity_destroy")
        try { analysisExecutor.shutdown() } catch (_: Throwable) {}
        try { measureExecutor.shutdown() } catch (_: Throwable) {}
        try { irisEngine3250?.close() } catch (_: Throwable) {}
        try { irisPreviewEngine3250?.close() } catch (_: Throwable) {}
    }

    // ============================================================
    // CameraX
    // ============================================================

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
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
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

                // throttle UI invalidation (sin runOnUiThread por frame)
                var lastHintUiTs3250 = 0L
                var lastDistanceProbeTs3250 = 0L

                ia.setAnalyzer(analysisExecutor) { imageProxy ->
                    imageProxy.use {
                        // Bounded Y-copy only, before the existing preview analyzer.
                        // Optical intrinsics are read from the *same* camera
                        // that supplied this exact ImageProxy, not a static guess.
                        val cam3d3250=cameraGeometryDistance3250
                        val zoom3d3250=camera?.cameraInfo?.zoomState?.value?.zoomRatio
                        val sensor3d3250=if(cam3d3250?.valid3250==true &&
                            kotlin.math.abs(cam3d3250.skewSensorPx3250)<1e-6 &&
                            zoom3d3250!=null&&kotlin.math.abs(zoom3d3250-1f)<1e-4f)
                            Video3dControlledWindow3250.SensorIntrinsics3250(
                                cam3d3250.fxSensorPx3250,cam3d3250.fySensorPx3250,
                                cam3d3250.cxSensorPx3250,cam3d3250.cySensorPx3250)
                            else null
                        faceVideo3dWindow3250.offer3250(imageProxy,sensor3d3250)
                        val now = SystemClock.uptimeMillis()

                        if (now - lastHintUiTs3250 >= 100L) {
                            lastHintUiTs3250 = now

                            val shotHint3250 = overlay.buildShotHint3250(
                                rotationDeg3250 = imageProxy.imageInfo.rotationDegrees,
                                workEye3250 = WorkEye3250.RIGHT_OD
                            )

                            if (shotHint3250 != null) {
                                // El ojo de trabajo no obliga a que exista OD.
                                // Si el único BOX real es OI, tanto autodisparo
                                // como captura manual deben poder seguir.
                                val useOi3250 =
                                    shotHint3250.leftBoxPreview != null &&
                                    shotHint3250.leftBoxReal3250 &&
                                    (shotHint3250.rightBoxPreview == null ||
                                        !shotHint3250.rightBoxReal3250)
                                val activePresence3250 = eyePresenceMode3250
                                val actualHint3250 = shotHint3250.copy(
                                    eyePresence3250 = activePresence3250,
                                    workEye3250 =
                                        if (activePresence3250 == EyePresence3250.OI_ONLY ||
                                            (activePresence3250 == EyePresence3250.BOTH && useOi3250))
                                            WorkEye3250.LEFT_OI else WorkEye3250.RIGHT_OD
                                )
                                lastShotHint3250 = actualHint3250
                                if (useOi3250) {
                                    Log.d(TAG, "MONO_CAPTURE_WORK_EYE3250 " +
                                        "selected=OI source=ONLY_REAL_BOX")
                                }
                                overlay.postInvalidateOnAnimation()
                            } else {
                                lastShotHint3250 = null
                                Log.w(
                                    TAG,
                                    "SHOT_HINT_CONTRACT_SKIP3250 reason=overlay_buildShotHint_null"
                                )
                            }
                        }

                        // Probe a ~5 Hz: publica distancia y autodisparo
                        // en el hilo principal, sin tocar el motor V10.
                        if (
                            !busyCapture3250 &&
                            now - lastDistanceProbeTs3250 >= 200L
                        ) {
                            lastDistanceProbeTs3250 = now
                            runDistanceProbeOnPreview3250(
                                imageProxy3250 = imageProxy,
                                timestampMs3250 = now
                            )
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
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, group)
                imageCapture = ic

                try {
                    camera?.cameraControl?.setZoomRatio(1.0f)
                } catch (_: Throwable) {
                }

                cameraGeometryDistance3250 =
                    readCameraGeometryDistance3250(
                        camera
                    )

                logCamera2ControlAudit3250(camera)
                // orden de Z por las dudas post-bind
                overlay.bringToFront()
                layoutProcessing.bringToFront()
                showProcessing(false)

            }, ContextCompat.getMainExecutor(this))
        }
    }

    private fun logCamera2ControlAudit3250(camera3250: Camera?) {
        val cam3250 = camera3250 ?: return
        runCatching {
            val info3250 = Camera2CameraInfo.from(cam3250.cameraInfo)
            val cameraId3250 = info3250.cameraId
            val isoRange3250 = info3250.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val exposureRange3250 = info3250.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val apertures3250 = info3250.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
            val focalLengths3250 = info3250.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val minFocus3250 = info3250.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
            val afModes3250 = info3250.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.joinToString(",")
            val aeModes3250 = info3250.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)?.joinToString(",")
            val exposureState3250 = cam3250.cameraInfo.exposureState
            val zoomState3250 = cam3250.cameraInfo.zoomState.value
            Log.d(
                TAG,
                "CAMERA2_CONTROL_AUDIT3250 cameraId=$cameraId3250 isoRange=$isoRange3250 exposureRange=$exposureRange3250 " +
                        "apertures=${apertures3250?.joinToString()} focalLengths=${focalLengths3250?.joinToString()} " +
                        "minFocusDistance=$minFocus3250 afModes=$afModes3250 aeModes=$aeModes3250 " +
                        "exposureCompRange=${exposureState3250.exposureCompensationRange} exposureCompStep=${exposureState3250.exposureCompensationStep} " +
                        "zoomRatio=${zoomState3250?.zoomRatio} minZoom=${zoomState3250?.minZoomRatio} maxZoom=${zoomState3250?.maxZoomRatio} " +
                        "policy=no_af_no_dynamic_zoom_no_manual_override"
            )
        }.onFailure {
            Log.w(TAG, "CAMERA2_CONTROL_AUDIT3250 failed=${it.javaClass.simpleName}:${it.message}")
        }
    }


    private fun readCameraGeometryDistance3250(
        camera3250: Camera?
    ): CameraGeometryDistance3250? {

        val cam3250 =
            camera3250 ?: return null

        return runCatching {

            val info3250 =
                Camera2CameraInfo.from(
                    cam3250.cameraInfo
                )

            val cameraId3250 =
                info3250.cameraId

            val intrinsics3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INTRINSIC_CALIBRATION
                )

            val distortion3250 =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info3250.getCameraCharacteristic(
                        CameraCharacteristics.LENS_DISTORTION
                    )
                } else {
                    null
                }

            val preCorrection3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE
                )

            val active3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE
                )

            val focalLengths3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS
                )

            val sensorPhysicalSize3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE
                )

            val pixelArraySize3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE
                )

            val sensorOrientation3250 =
                info3250.getCameraCharacteristic(
                    CameraCharacteristics.SENSOR_ORIENTATION
                )

            val manufacturerValid3250 =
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
                        it.isFinite() &&
                                it > 0f
                    }
                    ?.toDouble()

            val sensorWidthMm3250 =
                sensorPhysicalSize3250
                    ?.width
                    ?.takeIf {
                        it.isFinite() &&
                                it > 0f
                    }
                    ?.toDouble()

            val sensorHeightMm3250 =
                sensorPhysicalSize3250
                    ?.height
                    ?.takeIf {
                        it.isFinite() &&
                                it > 0f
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

            val source3250: String
            val fx3250: Double
            val fy3250: Double
            val cx3250: Double
            val cy3250: Double
            val skew3250: Double
            val referenceWidth3250: Int
            val referenceHeight3250: Int

            if (manufacturerValid3250) {

                val refWidth3250 =
                    preCorrection3250
                        ?.width()
                        ?.takeIf { it > 0 }
                        ?: pixelWidth3250
                        ?: active3250
                            ?.width()
                            ?.takeIf { it > 0 }

                val refHeight3250 =
                    preCorrection3250
                        ?.height()
                        ?.takeIf { it > 0 }
                        ?: pixelHeight3250
                        ?: active3250
                            ?.height()
                            ?.takeIf { it > 0 }

                if (
                    refWidth3250 == null ||
                    refHeight3250 == null
                ) {
                    throw IllegalStateException(
                        "manufacturer_intrinsics_without_reference_array"
                    )
                }

                source3250 =
                    "MANUFACTURER_CALIBRATION"

                fx3250 =
                    intrinsics3250!![0].toDouble()

                fy3250 =
                    intrinsics3250[1].toDouble()

                cx3250 =
                    intrinsics3250[2].toDouble()

                cy3250 =
                    intrinsics3250[3].toDouble()

                skew3250 =
                    intrinsics3250[4].toDouble()

                referenceWidth3250 =
                    refWidth3250

                referenceHeight3250 =
                    refHeight3250

            } else if (physicalFallbackValid3250) {

                source3250 =
                    "PHYSICAL_SENSOR_DERIVED"

                fx3250 =
                    focalMm3250!! /
                            sensorWidthMm3250!! *
                            pixelWidth3250!!

                fy3250 =
                    focalMm3250 /
                            sensorHeightMm3250!! *
                            pixelHeight3250!!

                cx3250 =
                    pixelWidth3250 * 0.5

                cy3250 =
                    pixelHeight3250 * 0.5

                skew3250 =
                    0.0

                referenceWidth3250 =
                    pixelWidth3250

                referenceHeight3250 =
                    pixelHeight3250

            } else {

                Log.w(
                    TAG,
                    "CAMERA_GEOMETRY_DISTANCE3250 " +
                            "cameraId=$cameraId3250 " +
                            "source=UNAVAILABLE valid=false authority=false"
                )

                return@runCatching null
            }

            val valid3250 =
                fx3250.isFinite() &&
                        fy3250.isFinite() &&
                        cx3250.isFinite() &&
                        cy3250.isFinite() &&
                        skew3250.isFinite() &&
                        fx3250 > 0.0 &&
                        fy3250 > 0.0 &&
                        referenceWidth3250 > 0 &&
                        referenceHeight3250 > 0

            val model3250 =
                CameraGeometryDistance3250(
                    source3250 = source3250,
                    fxSensorPx3250 = fx3250,
                    fySensorPx3250 = fy3250,
                    cxSensorPx3250 = cx3250,
                    cySensorPx3250 = cy3250,
                    skewSensorPx3250 = skew3250,
                    sensorReferenceWidthPx3250 = referenceWidth3250,
                    sensorReferenceHeightPx3250 = referenceHeight3250,
                    valid3250 = valid3250
                )

            Log.d(
                TAG,
                "CAMERA_GEOMETRY_DISTANCE3250 " +
                        "cameraId=$cameraId3250 " +
                        "source=$source3250 " +
                        "valid=$valid3250 " +
                        "fx=$fx3250 fy=$fy3250 " +
                        "cx=$cx3250 cy=$cy3250 skew=$skew3250 " +
                        "referenceArray=${referenceWidth3250}x${referenceHeight3250} " +
                        "intrinsics=${intrinsics3250?.contentToString()} " +
                        "distortion=${distortion3250?.contentToString()} " +
                        "focalMm=${focalLengths3250?.contentToString()} " +
                        "sensorPhysicalMm=" +
                        "${sensorPhysicalSize3250?.width}x${sensorPhysicalSize3250?.height} " +
                        "pixelArray=" +
                        "${pixelArraySize3250?.width}x${pixelArraySize3250?.height} " +
                        "activeArray=$active3250 " +
                        "preCorrection=$preCorrection3250 " +
                        "sensorOrientation=$sensorOrientation3250 " +
                        "authority=false"
            )

            model3250
                .takeIf {
                    it.valid3250
                }

        }.getOrElse { t3250 ->

            Log.w(
                TAG,
                "CAMERA_GEOMETRY_DISTANCE3250 " +
                        "valid=false authority=false " +
                        "reason=${t3250.javaClass.simpleName}:${t3250.message}"
            )

            null
        }
    }

    private fun runDistanceProbeOnPreview3250(
        imageProxy3250: ImageProxy,
        timestampMs3250: Long
    ) {

        val cameraGeometry3250 =
            cameraGeometryDistance3250
                ?: return

        val irisPreview3250 =
            irisPreviewEngine3250
                ?: return

        val zoomRatio3250 =
            camera
                ?.cameraInfo
                ?.zoomState
                ?.value
                ?.zoomRatio
                ?.toDouble()
                ?: 1.0

        val frameIntrinsics3250 =
            DnpDistanceProbeMath3250.frameIntrinsics3250(
                camera3250 = cameraGeometry3250,
                bufferWidthPx3250 = imageProxy3250.width,
                bufferHeightPx3250 = imageProxy3250.height,
                rotationDeg3250 =
                    imageProxy3250
                        .imageInfo
                        .rotationDegrees,
                zoomRatio3250 = zoomRatio3250
            ) ?: return

        var sourceBitmap3250: Bitmap? =
            null

        var uprightBitmap3250: Bitmap? =
            null
        var probePublished3250 = false

        try {

            val sourceNow3250 =
                imageProxy3250.toBitmap()

            sourceBitmap3250 =
                sourceNow3250

            val rotationDeg3250 =
                (
                        (
                                imageProxy3250
                                    .imageInfo
                                    .rotationDegrees % 360
                                ) + 360
                        ) % 360

            val uprightNow3250: Bitmap =
                if (rotationDeg3250 == 0) {

                    sourceNow3250

                } else {

                    val matrix3250 =
                        Matrix().apply {
                            postRotate(
                                rotationDeg3250.toFloat()
                            )
                        }

                    Bitmap.createBitmap(
                        sourceNow3250,
                        0,
                        0,
                        sourceNow3250.width,
                        sourceNow3250.height,
                        matrix3250,
                        true
                    )
                }

            uprightBitmap3250 =
                uprightNow3250

            val landmarkResult3250 =
                irisPreview3250.estimateDnp(
                    bitmap = uprightNow3250,
                    timestampMs = timestampMs3250
                ) ?: return
            // Landmarks are observed only at the normal preview-probe cadence.
            // They are timestamped, RELATIVE depth; never converted to mm here.
            faceVideo3dWindow3250.faceLandmarks3250(
                landmarkResult3250,timestampMs3250,
                imageProxy3250.imageInfo.timestamp,
                frameIntrinsics3250.fxPx3250,frameIntrinsics3250.fyPx3250
            )

            val estimate3250 =
                DnpDistanceProbeMath3250.estimateDistance3250(
                    frameIntrinsics3250 =
                        frameIntrinsics3250,

                    leftIrisDiameterPx3250 =
                        landmarkResult3250
                            .leftIrisDiameterPx3250
                            ?.toDouble(),

                    rightIrisDiameterPx3250 =
                        landmarkResult3250
                            .rightIrisDiameterPx3250
                            ?.toDouble()
                ) ?: return

            val medianDistanceMm3250 =
                distanceRollingMedian3250
                    .add3250(
                        estimate3250.rawDistanceMm3250
                    )
                    ?: estimate3250.rawDistanceMm3250

            val sampleCount3250 =
                distanceRollingMedian3250
                    .count3250()

            val stableEnough3250 =
                sampleCount3250 >= DNP_AUTO_MIN_SAMPLES_3250

            val inTargetBand3250 =
                stableEnough3250 &&
                        medianDistanceMm3250 in
                        DnpDistanceProbeMath3250.TARGET_MIN_MM_3250..
                                DnpDistanceProbeMath3250.TARGET_MAX_MM_3250

            val frameW3250=uprightNow3250.width
            val frameH3250=uprightNow3250.height
            overlay.post {
                consumeDistanceForAutoShot3250(
                    rawMm3250 = estimate3250.rawDistanceMm3250,
                    medianMm3250 = medianDistanceMm3250,
                    sampleCount3250 = sampleCount3250,
                    timestampMs3250 = timestampMs3250,
                    source3250 = cameraGeometry3250.source3250,
                    landmark3250=landmarkResult3250, frameWidth3250=frameW3250,
                    frameHeight3250=frameH3250
                )
            }
            probePublished3250=true

            Log.d(
                TAG,
                "DISTANCE_PROBE3250 " +
                        "authority=false " +
                        "source=${cameraGeometry3250.source3250} " +
                        "buffer=${imageProxy3250.width}x${imageProxy3250.height} " +
                        "rotation=${imageProxy3250.imageInfo.rotationDegrees} " +
                        "zoom=$zoomRatio3250 " +
                        "fxFrame=${frameIntrinsics3250.fxPx3250} " +
                        "fyFrame=${frameIntrinsics3250.fyPx3250} " +
                        "irisLeftPx=${estimate3250.leftIrisDiameterPx3250} " +
                        "irisRightPx=${estimate3250.rightIrisDiameterPx3250} " +
                        "irisUsedPx=${estimate3250.irisDiameterPx3250} " +
                        "rawMm=${estimate3250.rawDistanceMm3250} " +
                        "medianMm=$medianDistanceMm3250 " +
                        "samples=$sampleCount3250 " +
                        "inBand=$inTargetBand3250"
            )

        } catch (t3250: Throwable) {

            Log.w(
                TAG,
                "DISTANCE_PROBE3250 " +
                        "authority=false valid=false " +
                        "reason=${t3250.javaClass.simpleName}:${t3250.message}"
            )

        } finally {
            if(!probePublished3250) overlay.post {
                consumeDistanceForAutoShot3250(Double.NaN,Double.NaN,0,
                    timestampMs3250,cameraGeometry3250.source3250,null,0,0)
            }

            if (
                uprightBitmap3250 != null &&
                uprightBitmap3250 !== sourceBitmap3250
            ) {
                runCatching {
                    uprightBitmap3250.recycle()
                }
            }

            runCatching {
                sourceBitmap3250?.recycle()
            }
        }
    }

    // ============================================================
    // AUTODISPARO - control de captura, sin autoridad de medicion
    // ============================================================

    private fun cancelPendingAutoCapture3250() {
        autoPendingStart3250?.let { overlay.removeCallbacks(it) }
        autoPendingStart3250 = null
    }

    private fun resetAutoCapture3250(reason3250: String) {
        cancelPendingAutoCapture3250()
        autoCaptureArmed3250 = true
        autoFailedNeedsExit3250 = false
        autoStableSince3250 = -1L
        autoAlignedCount3250 = 0
        autoLastAligned3250 = false
        autoAnchor3250 = null
        autoLastProbeUiMs3250 = 0L
        if (::overlay.isInitialized) {
            overlay.setDistanceProbe3250(null, false, 0, null)
        }
        Log.d(TAG, "DNP_AUTO_CAPTURE_RESET3250 reason=$reason3250")
    }

    private fun hasCaptureHintForAuto3250(): Boolean {
        val snap3250 = lastShotHint3250 ?: return false
        return when (snap3250.workEye3250) {
            WorkEye3250.RIGHT_OD ->
                snap3250.rightBoxPreview != null && snap3250.rightBoxReal3250
            WorkEye3250.LEFT_OI ->
                snap3250.leftBoxPreview != null && snap3250.leftBoxReal3250
        }
    }

    // Observed irises, not the static centers in the drawn FIL guide.
    private fun alignedForAuto3250(
        landmark3250:DnpMeasurementResult3250?, fw3250:Int, fh3250:Int
    ):Boolean {
        val snap3250=lastShotHint3250 ?: return false
        val observed3250=landmark3250 ?: return false
        val depth3250=observed3250.faceDepthAudit3250 ?: return false
        if(!depth3250.matrixPoseValid3250 || !depth3250.poseReferencesValid3250 ||
            !depth3250.matrixYawDeg3250.isFinite() ||
            !depth3250.matrixPitchDeg3250.isFinite() ||
            !depth3250.matrixRollDeg3250.isFinite() ||
            kotlin.math.abs(depth3250.matrixYawDeg3250)>DNP_AUTO_MAX_YAW_DEG_3250 ||
            kotlin.math.abs(depth3250.matrixPitchDeg3250)>
                DNP_AUTO_MAX_PITCH_DEG_3250 ||
            kotlin.math.abs(depth3250.matrixRollDeg3250)>DNP_AUTO_MAX_ROLL_DEG_3250 ||
            fw3250<=0 || fh3250<=0 || snap3250.previewWidth<=0 || snap3250.previewHeight<=0)
            return false
        // Back camera, upright full analysis buffer, PreviewView FILL_CENTER.
        val scale3250=maxOf(snap3250.previewWidth.toFloat()/fw3250,
            snap3250.previewHeight.toFloat()/fh3250)
        val dx3250=(snap3250.previewWidth-fw3250*scale3250)*.5f
        val dy3250=(snap3250.previewHeight-fh3250*scale3250)*.5f
        val eyes3250=listOf(observed3250.leftIrisCenterPx,observed3250.rightIrisCenterPx)
            .sortedBy{it.x}
        if(eyes3250.any{!it.x.isFinite()||!it.y.isFinite()} ||
            eyes3250[0].x>=eyes3250[1].x) return false
        fun inside3250(p:android.graphics.PointF,box:android.graphics.RectF?):Boolean =
            box!=null && box.contains(p.x*scale3250+dx3250,p.y*scale3250+dy3250)
        val od3250=snap3250.rightBoxReal3250 &&
            inside3250(eyes3250[0],snap3250.rightBoxPreview)
        val oi3250=snap3250.leftBoxReal3250 &&
            inside3250(eyes3250[1],snap3250.leftBoxPreview)
        return when(eyePresenceMode3250) {
            EyePresence3250.BOTH -> od3250 && oi3250
            EyePresence3250.OD_ONLY -> od3250
            EyePresence3250.OI_ONLY -> oi3250
        }
    }

    private fun autoGateFresh3250():Boolean =
        autoLastAligned3250 && autoAlignedCount3250>=3 && autoStableSince3250>=0L &&
            autoLastProbeUiMs3250-autoStableSince3250>=DNP_AUTO_STABLE_MS_3250 &&
            SystemClock.uptimeMillis()-autoLastProbeUiMs3250 in 0L..DNP_AUTO_MAX_PROBE_GAP_MS_3250 &&
            hasCaptureHintForAuto3250()

    // Solo main. VERDE y disparo requieren distancia, encuadre y pose continuos.
    private fun consumeDistanceForAutoShot3250(
        rawMm3250: Double,
        medianMm3250: Double,
        sampleCount3250: Int,
        timestampMs3250: Long,
        source3250: String,
        landmark3250:DnpMeasurementResult3250?,
        frameWidth3250:Int,
        frameHeight3250:Int
    ) {
        if (busyCapture3250 || isFinishing || isDestroyed ||
            imageCapture == null || !hasWindowFocus()
        ) {
            autoStableSince3250 = -1L
            autoAlignedCount3250 = 0
            autoLastAligned3250=false
            cancelPendingAutoCapture3250()
            if(!busyCapture3250&&!faceVideo3dPending3250&&!autoFailedNeedsExit3250)
                autoCaptureArmed3250=true
            return
        }
        if (timestampMs3250 <= autoLastProbeUiMs3250) return
        val gap3250=timestampMs3250-autoLastProbeUiMs3250
        autoLastProbeUiMs3250 = timestampMs3250

        val minMm3250 = DNP_AUTO_MIN_MM_3250
        val maxMm3250 = DNP_AUTO_MAX_MM_3250
        val inBand3250 =
            sampleCount3250 >= DNP_AUTO_MIN_SAMPLES_3250 &&
                    rawMm3250.isFinite() &&
                    medianMm3250.isFinite() &&
                    // La mediana determina la distancia; el frame instantaneo
                    // tolera ruido leve sin impedir el disparo.
                    rawMm3250 in (minMm3250 - 10.0)..(maxMm3250 + 10.0) &&
                    medianMm3250 in minMm3250..maxMm3250

        val aligned3250=inBand3250 && hasCaptureHintForAuto3250() &&
            alignedForAuto3250(landmark3250,frameWidth3250,frameHeight3250)
        val fresh3250=SystemClock.uptimeMillis()-timestampMs3250 in 0L..DNP_AUTO_MAX_PROBE_GAP_MS_3250
        if(aligned3250 && fresh3250 && landmark3250!=null) {
            val a3250=landmark3250.leftIrisCenterPx
            val b3250=landmark3250.rightIrisCenterPx
            val current3250=floatArrayOf(
                (a3250.x+b3250.x)*.5f/frameWidth3250,
                (a3250.y+b3250.y)*.5f/frameHeight3250,
                kotlin.math.abs(a3250.x-b3250.x)/frameWidth3250)
            val anchor3250=autoAnchor3250
            val drift3250=if(anchor3250==null) Float.POSITIVE_INFINITY else
                maxOf(kotlin.math.abs(current3250[0]-anchor3250[0]),
                    kotlin.math.abs(current3250[1]-anchor3250[1]))
            val scaleChange3250=if(anchor3250==null || anchor3250[2]<=0f)
                Float.POSITIVE_INFINITY else kotlin.math.abs(current3250[2]/anchor3250[2]-1f)
            if(autoStableSince3250<0L || gap3250>DNP_AUTO_MAX_PROBE_GAP_MS_3250 ||
                drift3250>DNP_AUTO_MAX_MIDPOINT_DRIFT_3250 ||
                scaleChange3250>DNP_AUTO_MAX_IRIS_SPAN_CHANGE_3250) {
                if(autoPendingStart3250!=null) {
                    cancelPendingAutoCapture3250()
                    if(!faceVideo3dPending3250) autoCaptureArmed3250=true
                }
                autoStableSince3250=timestampMs3250
                autoAnchor3250=current3250
                autoAlignedCount3250=0
            }
            autoAlignedCount3250=(autoAlignedCount3250+1).coerceAtMost(3)
            autoLastAligned3250=true
            Log.d(TAG,"DNP_AUTO_MOTION3250 midpointDrift=$drift3250 irisSpanChange=$scaleChange3250")
        } else {
            autoStableSince3250 = -1L
            autoAlignedCount3250 = 0
            autoLastAligned3250=false
            autoAnchor3250=null
        }
        if(!autoLastAligned3250 || gap3250>DNP_AUTO_MAX_PROBE_GAP_MS_3250) {
            if(autoPendingStart3250!=null) {
                cancelPendingAutoCapture3250()
                if(!faceVideo3dPending3250) autoCaptureArmed3250=true
                Log.d(TAG,"DNP_AUTO_CAPTURE_CANCEL3250 reason=alignment_or_probe_gap")
            }
        }
        if(!inBand3250 && autoFailedNeedsExit3250) {
            autoFailedNeedsExit3250=false
            autoCaptureArmed3250=true
            Log.d(TAG,"DNP_AUTO_CAPTURE_REARM3250 reason=left_band_after_failure")
        }
        val stableMs3250=if(autoStableSince3250>=0L)
            timestampMs3250-autoStableSince3250 else 0L
        val ready3250=autoGateFresh3250() && !autoFailedNeedsExit3250
        Log.d(TAG,"DNP_AUTO_STABILITY3250 inBand=$inBand3250 aligned=$aligned3250 " +
            "fresh=$fresh3250 stableMs=$stableMs3250 requiredMs=$DNP_AUTO_STABLE_MS_3250 " +
            "yaw=${landmark3250?.faceDepthAudit3250?.matrixYawDeg3250} " +
            "pitch=${landmark3250?.faceDepthAudit3250?.matrixPitchDeg3250} " +
            "roll=${landmark3250?.faceDepthAudit3250?.matrixRollDeg3250} ready=$ready3250")

        overlay.setDistanceProbe3250(
            distanceMm3250 = medianMm3250,
            inTargetBand3250 = ready3250,
            sampleCount3250 = sampleCount3250,
            source3250 = source3250,
            minDistanceMm3250 = minMm3250,
            maxDistanceMm3250 = maxMm3250,
            minSamples3250 = DNP_AUTO_MIN_SAMPLES_3250
        )

        if (!ready3250 || !autoCaptureArmed3250 || faceVideo3dPending3250 ||
            autoPendingStart3250 != null
        ) return

        autoCaptureArmed3250 = false
        Log.d(
            TAG,
            "DNP_AUTO_CAPTURE_READY3250 " +
                    "rawMm=$rawMm3250 medianMm=$medianMm3250 " +
                    "samples=$sampleCount3250 stableMs=$stableMs3250 " +
                    "action=green_then_auto_shot"
        )

        // Tiempo breve para que VERDE sea visible antes del processing.
        val start3250 = Runnable {
            autoPendingStart3250 = null
            if (busyCapture3250 || isFinishing || isDestroyed ||
                imageCapture == null || !hasWindowFocus() || !autoGateFresh3250()
            ) {
                resetAutoCapture3250("lifecycle_camera_or_stability")
                return@Runnable
            }
            Log.d(TAG, "DNP_AUTO_CAPTURE_FIRE3250 mode=stable_aligned")
            startBurstAndMeasure3250()
            if (!busyCapture3250 && !faceVideo3dPending3250) {
                resetAutoCapture3250("start_not_admitted")
            }
        }
        autoPendingStart3250 = start3250
        overlay.postDelayed(start3250, DNP_AUTO_GREEN_PREVIEW_MS_3250)
    }

    // ============================================================
    // Burst + Measure
    // ============================================================
    private fun startBurstAndMeasure3250() {
        if (faceVideo3dPending3250) return
        if (FacePoseReview3250.enabled(this) && !faceVideo3dReadyForStill3250) {
            if (busyCapture3250 || imageCapture==null || !hasCaptureHintForAuto3250()) return
            faceVideo3dPending3250=true
            tvInfo.text="Video 3D Face: encendiendo linterna"
            faceVideo3dTorch3250.start3250(
                cameraInput3250=camera,
                onReady3250={
                    if(!faceVideo3dPending3250||isFinishing||isDestroyed) {
                        faceVideo3dTorch3250.cancel3250("face_not_active")
                    } else {
                        check(faceVideo3dWindow3250.begin3250()) {
                            "VIDEO3D_FACE_WINDOW_ALREADY_RUNNING"
                        }
                        tvInfo.text="Video 3D Face: 1 segundo con linterna encendida"
                        val done3250=Runnable {
                            faceVideo3dEndCallback3250=null
                            if(faceVideo3dPending3250) {
                                val session3250=faceVideo3dWindow3250.finish3250()
                                faceVideo3dPendingExport3250=session3250
                                faceVideo3dTorch3250.finish3250(
                                    onOff3250={
                                        faceVideo3dPending3250=false
                                        if(isFinishing||isDestroyed||imageCapture==null) {
                                            faceVideo3dPendingExport3250?.let {
                                                faceVideo3dPendingExport3250=null
                                                Video3dControlledWindow3250.exportAsync3250(this,it)
                                            }
                                        } else {
                                            faceVideo3dReadyForStill3250=true
                                            if(!autoGateFresh3250()) {
                                                // No second exposure during head drift.
                                                // Keep the light-acquired evidence and
                                                // resume the normal auto-capture gate.
                                                Log.w("VIDEO3D_CONTROL3250",
                                                    "stage=FACE_WAIT_LANDMARK_GUIDE_AFTER_LIT_VIDEO")
                                                resetAutoCapture3250("video3d_guide_lost")
                                            } else {
                                                startBurstAndMeasure3250()
                                            }
                                        }
                                    },
                                    onOffFailed3250={ reason3250 ->
                                        faceVideo3dPending3250=true
                                        Log.e("VIDEO3D_CONTROL3250",
                                            "stage=FACE_BURST_BLOCKED torchOffUnconfirmed=$reason3250")
                                        faceVideo3dPendingExport3250?.let {
                                            faceVideo3dPendingExport3250=null
                                            Video3dControlledWindow3250.exportAsync3250(this,it)
                                        }
                                        tvInfo.text="Error: no se pudo apagar la linterna del video"
                                        // Block until lifecycle cleanup: OFF is unconfirmed.
                                    }
                                )
                            }
                        }
                        faceVideo3dEndCallback3250=done3250
                        previewView.postDelayed(done3250,1000L)
                    }
                },
                onFailure3250={ reason3250 ->
                    if(faceVideo3dPending3250) {
                        faceVideo3dPending3250=false
                        faceVideo3dEndCallback3250?.let { previewView.removeCallbacks(it) }
                        faceVideo3dEndCallback3250=null
                        val failed3250=faceVideo3dWindow3250.finish3250(false)
                        if(failed3250.frames3250.isNotEmpty()) {
                            faceVideo3dPendingExport3250=failed3250
                        }
                        Log.e("VIDEO3D_CONTROL3250",
                            "stage=FACE_LIT_VIDEO_ABORTED reason=$reason3250 frames=${failed3250.frames3250.size}")
                        tvInfo.text="Video 3D sin evidencia: linterna falló ($reason3250)"
                        if(reason3250=="TORCH_HARDWARE_UNAVAILABLE") {
                            faceVideo3dReadyForStill3250=true
                            resetAutoCapture3250("video3d_no_torch_hardware")
                            return@start3250
                        }
                        faceVideo3dPending3250=true
                        faceVideo3dTorch3250.finish3250(
                            onOff3250={
                                faceVideo3dPending3250=false
                                if(!isFinishing && !isDestroyed) {
                                    faceVideo3dReadyForStill3250=true
                                    resetAutoCapture3250("video3d_failed_off_confirmed")
                                }
                            },
                            onOffFailed3250={ offReason3250 ->
                                Log.e("VIDEO3D_CONTROL3250","stage=FACE_BURST_BLOCKED torchOffUnconfirmed=$offReason3250")
                                tvInfo.text="Error: no se pudo confirmar el apagado de la linterna"
                                // Keep capture blocked until lifecycle cleanup.
                            }
                        )
                    }
                }
            )
            return
        }
        faceVideo3dReadyForStill3250=false
        val ic = imageCapture ?: return
        if (busyCapture3250) return

        val snap = lastShotHint3250 ?: run {
            Toast.makeText(this, getString(R.string.errors_dnp_overlay_not_ready), Toast.LENGTH_LONG).show()
            return
        }

        val okWorkBox = when (snap.workEye3250) {
            WorkEye3250.RIGHT_OD -> snap.rightBoxPreview != null && snap.rightBoxReal3250
            WorkEye3250.LEFT_OI -> snap.leftBoxPreview != null && snap.leftBoxReal3250
        }
        if (!okWorkBox) {
            Toast.makeText(this, getString(R.string.errors_dnp_overlay_missing_box), Toast.LENGTH_LONG).show()
            return
        }

        Log.d(
            TAG,
            "FACE_FULL_PHOTO_SCALE_REQUIRED3250 metricSource=FULL_PHOTO_IRIS_11_7_ESTIMATE " +
                    "previewDistanceAuthority=false targetDistanceAuthority=false fallback=false"
        )

        busyCapture3250 = true
        val dnpCaptureStartMs3250 = android.os.SystemClock.elapsedRealtime()
        PrecalAnalytics3250.track3250(this, "dnp_captura_iniciada", "dnp", "iniciado")
        showProcessing(true)

        Toast.makeText(this, getString(R.string.capture_dnp_capturing_best_frames), Toast.LENGTH_SHORT).show()

        val cfg = DnpBurstOrchestrator3250.BurstConfig3250(
            durationMs = DNP_BURST_DURATION_MS_3250,
            maxShots = DNP_BURST_MAX_SHOTS_3250,
            delayMs = 60L,
            topK = DNP_BURST_COMPARE_K_3250,
            perLightPhaseK3250 = 2
        )

        var selectedFullPhoto3250: com.dg.precaldnp.vision.FullPhotoScale3250.Frame3250? = null

        startTorchFillForDnpShot3250 {
            DnpBurstOrchestrator3250.run3250(
                ctx = this,
                imageCapture = ic,
                authority = "${packageName}.fileprovider",
                orderId = orderId3250,
                cfg = cfg,
                bgExecutor = measureExecutor,
                fullPhotoFrameProvider3250 = { image3250 ->
                    runCatching {
                        val calibration3250=requireNotNull(cameraGeometryDistance3250) {"FACE_FULL_PHOTO_CAMERA_MISSING"}
                        require(calibration3250.valid3250&&kotlin.math.abs(calibration3250.skewSensorPx3250)<1e-6) {
                            "FACE_FULL_PHOTO_CAMERA_INVALID_OR_SKEWED"
                        }
                        val zoom3250=requireNotNull(camera?.cameraInfo?.zoomState?.value?.zoomRatio)
                        require(kotlin.math.abs(zoom3250-1f)<1e-4f) {"FACE_FULL_PHOTO_ZOOM_UNSUPPORTED"}
                        val matrix3250=FloatArray(9)
                        image3250.imageInfo.sensorToBufferTransformMatrix.getValues(matrix3250)
                        com.dg.precaldnp.vision.FullPhotoScale3250.fromSensor3250(
                            calibration3250.sensorReferenceWidthPx3250,calibration3250.sensorReferenceHeightPx3250,
                            image3250.width,image3250.height,image3250.imageInfo.rotationDegrees,
                            calibration3250.fxSensorPx3250,calibration3250.fySensorPx3250,
                            matrix3250,calibration3250.source3250+"_CAMERAX_SELECTED_STILL",image3250.imageInfo.timestamp)
                    }.onFailure {Log.e(TAG,"FACE_FULL_PHOTO_GEOMETRY3250 valid=false fallback=false reason=${it.message}",it)}
                        .getOrNull()
                },
                onSelectedFullPhoto3250 = {
                    selectedFullPhoto3250 = it
                },

                measure = { u ->
                    // The burst has selected and saved the still. Only the measurement worker waits.
                    val token = frontalPrior3250?.workmatchPanoramaToken3250
                    if (!token.isNullOrBlank()) {
                        PrecalSweepGate3250.find(token)?.let { job ->
                            check(android.os.Looper.myLooper() != android.os.Looper.getMainLooper())
                            val started = android.os.SystemClock.elapsedRealtime()
                            Log.i(TAG,"FACE_WAIT_PRECAL3250 token=$token")
                            while (!job.await(200L)) {
                                check(!isFinishing && !isDestroyed) { "FACE_CAPTURE_CANCELLED" }
                                check(android.os.SystemClock.elapsedRealtime() - started < 120_000L) {
                                    "PRECAL_SWEEP_TIMEOUT token=$token"
                                }
                            }
                            Log.i(TAG,"FACE_RESUME_PRECAL3250 token=$token waitMs=${android.os.SystemClock.elapsedRealtime()-started}")
                        }
                    }
                    check(!isFinishing && !isDestroyed) { "FACE_CAPTURE_CANCELLED" }
                    DnpFacePipeline3250.measureArcFitOnlyCore3250(
                        ctx = this,
                        savedUri = u,
                        sp = snap,
                        orderId3250 = orderId3250,
                        filOdMm = filOdMm3250,
                        filOiMm = filOiMm3250,
                        // FIL Z-compensado obligatorio desde primer calce hasta resultados.
                        filPhotoCorrectedOdMm3250 = finalFilOdMm3250,
                        precalFrontalPrior3250 = frontalPrior3250,
                        fullPhotoFrame3250 = selectedFullPhoto3250,
                        irisEngine = irisEngine3250,
                        pupilEngine = pupilEngine3250,
                        saveRingRoiDebug = false,
                        stage = DnpFacePipeline3250.StageCb3250 { resId ->
                            runOnUiThread {
                                tvInfo.text = getString(resId)
                            }
                        }
                    )
                },

                score = { _, sharpness -> sharpness },

                lightPhaseProvider3250 = {
                    if (torchFillActive3250) {
                        DnpBurstOrchestrator3250.LightPhase3250.TORCH_ON
                    } else {
                        DnpBurstOrchestrator3250.LightPhase3250.TORCH_OFF
                    }
                },

                onAcquisitionFinished3250 = {
                    stopTorchFill3250("burst_acquisition_done")
                    // Keep this exact video until the selected still has its final RGB pose.
                },

                cleanupTokens = { out ->
                    val toks = ArrayList<String>(4)

                    val dbg3250 = out.dbgPath3250
                    if (!dbg3250.isNullOrBlank()) {
                        toks.add(dbg3250)
                    }

                    val finalAnnotated3250 = out.finalAnnotatedUriStr3250
                    if (!finalAnnotated3250.isNullOrBlank()) {
                        toks.add(finalAnnotated3250)
                    }

                    out.manualBoxSnapshotPath3250?.let { toks.add(it) }

                    toks
                },


            ) { res ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    stopTorchFill3250("burst_done")
                    val out = res.bestOut
                    faceVideo3dPendingExport3250?.let { session3250 ->
                        faceVideo3dPendingExport3250=null
                        if (out != null) {
                            session3250.faceRimTemplate3250=runCatching {
                                frontalPrior3250?.let { prior ->
                                    WorkMaskPrecalMatch3250.faceVideoTemplate3250(
                                        this,prior,filOdMm3250)
                                }
                            }.onFailure {
                                Log.w("VIDEO3D_CONTROL3250",
                                    "stage=FACE_RIM_TEMPLATE_UNAVAILABLE reason=${it.message}",it)
                            }.getOrNull()
                        }
                        session3250.facePhotoAnchor3250=out?.faceVideoPhotoAnchor3250
                        session3250.faceC3250=out?.faceC3250
                        Video3dControlledWindow3250.exportAsync3250(this,session3250)
                    }
                    if (out == null) {
                        busyCapture3250 = false
                        showProcessing(false)
                        PrecalAnalytics3250.track3250(this, "dnp_medicion_fallida", "dnp", "fallo", "sin_resultado",
                            android.os.SystemClock.elapsedRealtime() - dnpCaptureStartMs3250)
                        autoFailedNeedsExit3250 = true
                        autoCaptureArmed3250 = false
                        autoStableSince3250 = -1L
                        autoAlignedCount3250 = 0
                        autoLastAligned3250 = false
                        overlay.setDistanceProbe3250(null, false, 0, null)
                        Log.w(
                            TAG,
                            "DNP_AUTO_CAPTURE_FAILED3250 " +
                                    "captured=${res.capturedCount} " +
                                    "action=leave_and_reenter_target_band"
                        )
                        Toast.makeText(this, getString(R.string.errors_dnp_measure_failed), Toast.LENGTH_LONG).show()
                        return@runOnUiThread
                    }
                    // All three numbers are immutable Precal output. The FIL
                    // placement, WorkMatch scaling and Z compensation never
                    // redefine A/B/FED in Results.
                    val ancho = officialPrecalA3250
                    val alto = officialPrecalB3250
                    val filEyeSizeMm = officialPrecalDiag3250
                    val diag = officialPrecalDiag3250

                    // Use exactly the same 00 bridge labels as Precal. Radials are pose-only.
                    val frame00=frontalPrior3250?.frame00Bridge3250
                    val labels00=frame00?.let { PrecalBridgeOutput3250.fromFrame003250(it) }
                    val physicalBridgeLabels3250=if(frame00==null)PrecalBridgeOutput3250.fromPhysical3250(
                        frontalPrior3250?.physicalBridge3250) else null
                    val result = DnpFacePipeline3250.metricsToMeasurementResult3250(
                        m = out.metrics,
                        originalUriStr = out.originalUriStr,
                        dbgUriStr = out.dbgPath3250,
                        finalAnnotatedUriStr = out.finalAnnotatedUriStr3250,
                        anchoMm = ancho,
                        altoMm = alto,
                        diagMayorMm = diag,
                        filHboxMm = officialPrecalA3250,
                        filVboxMm = officialPrecalB3250,
                        filEyeSizeMm = filEyeSizeMm,
                        filCircMm = officialPrecalCirc3250,
                        metricZFactor3250 = out.metricZFactor3250,
                        depthReadout3250 = out.depthReadout3250,
                        zResearchCapture3250 = out.zResearchCapture3250,
                        zResearchMetrics3250 = out.zResearchMetrics3250
                    ).copy(
                        puenteNominalMm3250=labels00?.bridgeSizeMm?.toDouble()
                            ?: physicalBridgeLabels3250?.nominalMm3250?.toDouble()
                            ?: Double.NaN,
                        puenteOmaFisicoMm3250=labels00?.dblMm ?: physicalBridgeLabels3250?.omaMm3250
                            ?: Double.NaN,
                        // The original activity input predates normalization and can contain NaN.
                        puenteFilPlanoMm3250=out.flatFilGapMm3250.takeIf{it.isFinite()&&it>0.0}
                            ?: Double.NaN
                    )
                    Log.i(TAG,"PRECAL_BRIDGE_METRICS3250 "+
                        "nominalMm=${result.puenteNominalMm3250} source00=${labels00?.status} "+
                        "omaMm=${result.puenteOmaFisicoMm3250} flatFilGapMm=${result.puenteFilPlanoMm3250} "+
                        "physicalMinMm=${physicalBridgeLabels3250?.minInternalMm3250} "+
                        "source=PRECAL_OBSERVED_WALLS notFaceBridge=true")
                    val intent = Intent(this, ResultsActivity::class.java).apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        putExtra(ResultsActivity.KEY_RESULT, result)
                        putExtra(ResultsActivity.EXTRA_SWEEP_TOKEN, frontalPrior3250?.workmatchPanoramaToken3250)
                        putExtra(ResultsActivity.EXTRA_SWEEP_VALUES,out.sweepValues3250)
                        putExtra(ResultsActivity.KEY_IMAGE_URI, out.originalUriStr)
                        putExtra(ResultsActivity.EXTRA_DEBUG_URI_3250, out.dbgPath3250)
                        putExtra(
                            ResultsActivity.EXTRA_MANUAL_BOX_SESSION_3250,
                            out.manualBoxSnapshotPath3250
                        )
                        putExtra(ResultsActivity.EXTRA_ORDER_ID_3250, orderId3250)
                        // Exported radial OMA authority = ORIGINAL Precal FIL.
                        // Z-compensated FIL remains internal to FACE calculations.
                        putExtra(
                            ResultsActivity.EXTRA_FIL_URI_3250,
                            filUri3250.toString()
                        )
                        putExtra(
                            ResultsActivity.EXTRA_FLAT_FIL_URI_3250,
                            filUri3250.toString()
                        )
                        putStringArrayListExtra(
                            EXTRA_CLEANUP_ON_EXIT_3250,
                            ArrayList(res.cleanupOnExit)
                        )
                    }

                    PrecalAnalytics3250.track3250(this, "dnp_medicion_ok", "dnp", "ok", null,
                        android.os.SystemClock.elapsedRealtime() - dnpCaptureStartMs3250)
                    startActivity(intent)
                    finish()
                }
            }
        }
    }

    private fun startTorchFillForDnpShot3250(
        startCapture3250: () -> Unit
    ) {

        val cam3250 =
            camera

        val hasFlash3250 =
            runCatching {
                cam3250
                    ?.cameraInfo
                    ?.hasFlashUnit() ==
                        true
            }
                .getOrDefault(
                    false
                )

        Log.d(
            TAG,
            "DNP_TORCH_FILL3250 requested=true " +
                    "hasFlash=" +
                    hasFlash3250 +
                    " torchBurstMs=" +
                    DNP_TORCH_FILL_MS_3250 +
                    " totalBurstMs=" +
                    DNP_BURST_DURATION_MS_3250 +
                    " warmupMs=" +
                    DNP_TORCH_WARMUP_MS_3250
        )

        if (
            cam3250 == null ||
            !hasFlash3250
        ) {

            Log.d(
                TAG,
                "DNP_TORCH_FILL3250 enabled=false " +
                        "reason=no_flash_or_camera " +
                        "action=capture_without_torch"
            )

            startCapture3250()
            return
        }

        stopTorchFill3250(
            "restart"
        )

        torchFillActive3250 =
            true

        // Corte real independiente de la duracion de CameraX o del guardado.
        // Incluso si takePicture tarda o falla, la linterna NO espera al PNG.
        val torchSafetyOff3250 = Runnable {
            Log.w(
                TAG,
                "DNP_TORCH_SAFETY_TIMEOUT3250 maxOnMs=$DNP_TORCH_FILL_MS_3250"
            )
            stopTorchFill3250("safety_timeout")
        }
        torchFillOffRunnable3250 = torchSafetyOff3250
        previewView.postDelayed(torchSafetyOff3250, DNP_TORCH_FILL_MS_3250)

        runCatching {

            cam3250
                .cameraControl
                .enableTorch(
                    true
                )

        }
            .onSuccess {

                Log.d(
                    TAG,
                    "DNP_TORCH_FILL3250 enabled=true " +
                            "reason=fill_light_before_burst"
                )

            }
            .onFailure {

                torchFillActive3250 =
                    false

                Log.w(
                    TAG,
                    "DNP_TORCH_FILL3250 enabled=false reason=" +
                            it.javaClass.simpleName +
                            ":" +
                            it.message
                )
            }

        /*
         * Timeline:
         *   torch ON + 150 ms para estabilizar AE.
         *   burst hasta 1100 ms / 3 fotos.
         *   torch OFF al terminar adquisicion (antes del PNG).
         *   watchdog de 1500 ms desde ON, independiente de CameraX.
         */
        previewView.postDelayed(
            {

                Log.d(
                    TAG,
                    "DNP_BURST_LIGHT_PHASE3250 " +
                            "phase=TORCH_ON tMs=0"
                )

                startCapture3250()

                Log.d(
                    TAG,
                    "DNP_BURST_LIGHT_PHASE3250 " +
                            "mode=TORCH_FULL_BURST " +
                            "offAuthority=acquisition_done"
                )
            },
            DNP_TORCH_WARMUP_MS_3250
        )
    }

    private fun stopTorchFill3250(reason3250: String) {
        torchFillOffRunnable3250?.let {
            if (::previewView.isInitialized) previewView.removeCallbacks(it)
        }
        torchFillOffRunnable3250 = null
        if (!torchFillActive3250) return
        torchFillActive3250 = false
        runCatching {
            camera?.cameraControl?.enableTorch(false)
        }.onSuccess {
            Log.d(TAG, "DNP_TORCH_FILL3250 enabled=false reason=$reason3250")
        }.onFailure {
            Log.w(TAG, "DNP_TORCH_FILL3250 offFailed reason=$reason3250 error=${it.javaClass.simpleName}:${it.message}")
        }
    }

    private fun showProcessing(show: Boolean) {
        // Presentación solamente. El primer frame de cada espera elige una mascota.
        if (show && layoutProcessing.visibility != View.VISIBLE) {
            MascotWaitingUi3250.chooseForWaiting3250(
                findViewById(R.id.mascotProcessing3250)
            )
        }
        layoutProcessing.visibility = if (show) View.VISIBLE else View.GONE
        if (show) layoutProcessing.bringToFront()
    }
}




