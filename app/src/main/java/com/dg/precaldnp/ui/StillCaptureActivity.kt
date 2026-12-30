@file:Suppress("UNNECESSARY_NOT_NULL_ASSERTION")

package com.dg.precaldnp.ui

import com.dg.precaldnp.analytics.PrecalAnalytics3250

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
import com.dg.precaldnp.billing.PlayBilling3250
import com.dg.precaldnp.R
import com.dg.precaldnp.model.PhotoProjectionGeometry3250
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.monetization.FirebaseUsage3250
import com.dg.precaldnp.monetization.PrecalTrialUsage3250
import com.google.firebase.auth.FirebaseAuth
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
        private const val AUTO_SHOT_DELAY_MS3250 = 450L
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
    private lateinit var processingMascot3250: android.widget.ImageView

    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var captureRotationDegrees3250: Int = 0
    private var captureReady3250 = false
    // Controlled PRECAL video: A4 metric plane remains the reference.
    // No change to the physical FIL, original JPEG, or optical measurement.
    private val precalVideo3dWindow3250=Video3dControlledWindow3250("PRECAL")
    private data class PrecalLightSample3250(val median:Int,val p90:Int,val clipped:Double,val contrast:Double)
    @Volatile private var precalLightSample3250:PrecalLightSample3250?=null
    private var precalLightLastMs3250=0L
    private fun samplePrecalLight3250(image:ImageProxy) {
        val now=SystemClock.uptimeMillis()
        if(now-precalLightLastMs3250<200L)return
        precalLightLastMs3250=now
        val plane=image.planes.firstOrNull()?:return
        val buffer=plane.buffer.duplicate()
        val base=buffer.position()
        val hist=IntArray(256)
        var count=0
        var clipped=0
        var edges=0L
        var pairs=0
        val step=8
        for(y in image.height/4 until image.height*3/4 step step) {
            var previous=-1
            for(x in image.width/4 until image.width*3/4 step step) {
                val index=base+y*plane.rowStride+x*plane.pixelStride
                if(index>=buffer.limit())continue
                val v=buffer.get(index).toInt() and 255
                hist[v]++
                count++
                if(v>=250)clipped++
                if(previous>=0){edges+=kotlin.math.abs(v-previous);pairs++}
                previous=v
            }
        }
        if(count==0)return
        fun percentile(p:Double):Int {
            var sum=0
            for(i in hist.indices){sum+=hist[i];if(sum>=count*p)return i}
            return 255
        }
        val sample=PrecalLightSample3250(percentile(0.5),percentile(0.9),clipped.toDouble()/count,
            edges.toDouble()/pairs.coerceAtLeast(1))
        precalLightSample3250=sample
        Log.i("PRECAL_LIGHT_Q3250","median=${sample.median} p90=${sample.p90} clipped=${sample.clipped} contrast=${sample.contrast}")
    }

    private val precalLateralMotion3250=PrecalLateralMotionGuide3250()
    private val precalVideo3dTorch3250 by lazy(LazyThreadSafetyMode.NONE) {
        Video3dTorchGuard3250("PRECAL",tvHint)
    }
    @Volatile private var precalVideo3dPending3250=false
    @Volatile private var precalVideo3dGuideComplete3250=false
    private val minPrecalVideo3dFrames3250=15
    private var precalVideo3dEndCallback3250:Runnable?=null
    private lateinit var sweepPanel3250:LinearLayout
    private lateinit var sweepStatus3250:TextView
    private lateinit var sweepBar3250:ProgressBar
    private lateinit var sweepDetail3250:TextView
    private var sweepStart3250=0L
    private var sweepLastTrack3250=0L
    private var sweepMotion3250=0f
    private var sweepTrackValid3250=false
    private var sweepReason3250=""
    private var sweepPositionMm3250=0.0
    private var sweepTarget3250=0
    private lateinit var sweepRail3250:View
    private val sweepTick3250=object:Runnable {
        override fun run() {
            if(sweepStart3250==0L||!precalVideo3dPending3250||
                precalVideo3dEndCallback3250==null||isFinishing||isDestroyed)return
            refreshSweep3250()
            tvHint.postDelayed(this,200L)
        }
    }
    private fun setupSweepUi3250(){
        val root=findViewById<androidx.constraintlayout.widget.ConstraintLayout>(R.id.root)
        val density=resources.displayMetrics.density
        fun dp(v:Int)=(v*density).toInt()
        sweepPanel3250=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            gravity=Gravity.CENTER
            visibility=View.GONE
            setPadding(dp(12),dp(8),dp(12),dp(8))
            background=android.graphics.drawable.GradientDrawable().apply{
                setColor(0xED101820.toInt());cornerRadius=dp(12).toFloat()
            }
            elevation=dp(6).toFloat()
            isClickable=false;isFocusable=false
        }
        fun label(sp:Float)=TextView(this).apply{
            textSize=sp;gravity=Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
            maxLines=1
            setAutoSizeTextTypeUniformWithConfiguration(10, sp.toInt(), 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        sweepStatus3250=label(18f).apply{
            typeface=android.graphics.Typeface.DEFAULT_BOLD
        }
        sweepDetail3250=label(14f)
        sweepBar3250=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{
            max=100;isIndeterminate=false
            progressTintList=android.content.res.ColorStateList.valueOf(0xFFFFB547.toInt())
            progressBackgroundTintList=android.content.res.ColorStateList.valueOf(0xFF4B5563.toInt())
            contentDescription=getString(R.string.sweep_progress_cd)
        }
        sweepRail3250=object:View(this){
            private val paint3250=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private val directionLabels3250 = listOf(getString(R.string.sweep_left), getString(R.string.sweep_center), getString(R.string.sweep_right))
            override fun onDraw(canvas:android.graphics.Canvas){
                super.onDraw(canvas)
                val d=resources.displayMetrics.density
                val center=width/2f
                val span=width*.30f
                val y=14f*d
                paint3250.color=0xFF647478.toInt();paint3250.strokeWidth=3f*d
                canvas.drawLine(center-span,y,center+span,y,paint3250)
                for(i in -1..1){
                    val x=center+i*span
                    paint3250.style=android.graphics.Paint.Style.STROKE
                    paint3250.strokeWidth=2f*d
                    paint3250.color=if(i==sweepTarget3250)0xFF5EEAD4.toInt() else 0xFF849398.toInt()
                    canvas.drawCircle(x,y,8f*d,paint3250)
                    paint3250.style=android.graphics.Paint.Style.FILL
                    paint3250.textSize=11f*d;paint3250.textAlign=android.graphics.Paint.Align.CENTER
                    canvas.drawText(directionLabels3250[i+1],x,36f*d,paint3250)
                }
                paint3250.color=if(sweepTrackValid3250)0xFF5EEAD4.toInt() else 0xFF9CA3AF.toInt()
                val fraction=(sweepPositionMm3250/PrecalLateralMotionGuide3250.TARGET_LATERAL_MM3250).coerceIn(-1.0,1.0).toFloat()
                canvas.drawCircle(center+span*fraction,y,5f*d,paint3250)
            }
        }
        sweepPanel3250.addView(sweepStatus3250)
        sweepPanel3250.addView(sweepRail3250,LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(42)))
        sweepPanel3250.addView(sweepBar3250,LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,dp(16)).apply{topMargin=dp(4);bottomMargin=dp(4)})
        sweepPanel3250.addView(sweepDetail3250)
        val lp=androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(0,dp(144)).apply{
            startToStart=0;endToEnd=0;topToTop=0
            marginStart=dp(16);marginEnd=dp(16)
        }
        root.addView(sweepPanel3250,lp)
    }
    // Anchor immediately above the observed rings, or below when space is
    // insufficient. Leave the panel visible at its last position if tracking is lost.
    private fun positionSweep3250(markerY:Float?=null){
        val d=resources.displayMetrics.density
        val panelH=144f*d
        val top=overlay.top.toFloat()
        val maxY=(overlay.bottom-panelH-8f*d).coerceAtLeast(top+8f*d)
        val ringY=markerY?.takeIf{it.isFinite()}?.let{top+it}
        val preferred=if(ringY!=null){
            val above=ringY-28f*d-panelH
            if(above>=top+8f*d)above else ringY+28f*d
        }else top+overlay.height*.20f
        sweepPanel3250.y=preferred.coerceIn(top+8f*d,maxY)
    }
    private fun showSweep3250(){
        sweepStart3250=0L;sweepLastTrack3250=0L;sweepMotion3250=0f;sweepTrackValid3250=false;sweepReason3250=""
        sweepPositionMm3250=0.0;sweepTarget3250=0;sweepRail3250.invalidate()
        btnCapturar.visibility=View.INVISIBLE;sweepPanel3250.visibility=View.VISIBLE
        positionSweep3250()
        sweepPanel3250.bringToFront()
        sweepBar3250.progress=0;sweepStatus3250.text=getString(R.string.sweep_wait)
        sweepStatus3250.setTextColor(0xFFFFB547.toInt())
        sweepBar3250.progressTintList=android.content.res.ColorStateList.valueOf(0xFFFFB547.toInt())
        sweepDetail3250.text=getString(R.string.capture_auto_hold_3250)
    }
    private fun refreshSweep3250(){
        val now=SystemClock.uptimeMillis()
        val frames=precalVideo3dWindow3250.capturedPrecalFrameCount3250()
        val progress=minOf(sweepMotion3250,frames.toFloat()/minPrecalVideo3dFrames3250)
        sweepBar3250.progress=(100*progress).toInt().coerceIn(0,99)
        val remaining=(PrecalLateralMotionGuide3250.MAX_WINDOW_MS3250-(now-sweepStart3250)).coerceAtLeast(0L)
        val fresh=sweepLastTrack3250>0L&&now-sweepLastTrack3250<=1000L
        val valid=fresh&&sweepTrackValid3250
        sweepStatus3250.text=when{
            precalVideo3dGuideComplete3250 -> getString(R.string.sweep_hold)
            sweepLastTrack3250==0L -> getString(R.string.sweep_find_a4)
            valid&&sweepMotion3250>=1f -> getString(R.string.sweep_hold)
            valid -> when(sweepReason3250) {
                "MOVE_LEFT" -> getString(R.string.sweep_move_left)
                "MOVE_RIGHT" -> getString(R.string.sweep_move_right)
                else -> getString(R.string.sweep_hold)
            }
            !fresh -> getString(R.string.sweep_recover_a4)
            sweepReason3250=="BOTH_ZONES_REQUIRED" -> getString(R.string.sweep_both_zones)
            sweepReason3250=="VERTICAL_DRIFT" -> getString(R.string.sweep_vertical)
            sweepReason3250=="DISTANCE_DRIFT" -> getString(R.string.sweep_distance)
            sweepReason3250=="EXCESSIVE_CAMERA_ROTATION" -> getString(R.string.sweep_no_rotate)
            else -> getString(R.string.sweep_recover_a4)
        }
        val color=when{
            precalVideo3dGuideComplete3250||(valid&&sweepMotion3250>=1f)->0xFF39D9A1.toInt()
            valid->0xFF5EEAD4.toInt()
            else->0xFFFF6666.toInt()
        }
        sweepStatus3250.setTextColor(color)
        sweepBar3250.progressTintList=android.content.res.ColorStateList.valueOf(color)
        sweepDetail3250.text=getString(R.string.sweep_progress_fmt, sweepBar3250.progress)
        sweepRail3250.invalidate()
        if(precalVideo3dGuideComplete3250)tvHint.text=getString(R.string.sweep_validated)
        else if(!fresh)tvHint.text=getString(R.string.sweep_markers)
        else if(valid&&sweepMotion3250>=1f)tvHint.text=getString(R.string.sweep_finishing)
    }
    private fun hideSweep3250(){
        tvHint.removeCallbacks(sweepTick3250);sweepStart3250=0L
        sweepPanel3250.visibility=View.GONE;btnCapturar.visibility=View.VISIBLE
    }
    private fun finishSweepUi3250(ok:Boolean,frames:Int){
        tvHint.removeCallbacks(sweepTick3250)
        sweepStatus3250.text=if(ok)getString(R.string.sweep_ready) else getString(R.string.sweep_incomplete)
        sweepStatus3250.setTextColor(android.graphics.Color.parseColor(if(ok)"#39D9A1" else "#FFD166"))
        sweepBar3250.progressTintList=android.content.res.ColorStateList.valueOf(if(ok)0xFF39D9A1.toInt() else 0xFFFF6666.toInt())
        if(ok)sweepBar3250.progress=100
        sweepDetail3250.text=getString(R.string.sweep_views_fmt, frames)
        tvHint.text=if(ok)getString(R.string.sweep_done) else getString(R.string.sweep_failed)
    }
    @Volatile private var precalVideo3dPendingExport3250:Video3dControlledWindow3250.Session3250?=null
    @Volatile private var captureBusy3250 = false
    @Volatile private var retryPending3250 = false
    private var autoArmed3250 = true
    private val firstFilGate3250=FirstFilStability3250()
    private var firstFilTrigger3250="AUTO_JUGOPREX_A4"
    private var readyFrames3250 = 0
    private var lostFrames3250 = 0
    private var firstReadyAt3250 = 0L
    private var lastReadyAt3250 = 0L
    private var autoArmedAt3250 = 0L
    private var readyConfirmedAfterArm3250 = false
    private var captureTrigger3250 = "MANUAL_UNGATED_BY_GUIDE"
    // Retain FIL_OFF across sweep retries, including an unusable RGB frame 00.
    private var pendingFilForFront3250: PrecalBurst3250.Selected3250? = null
    private val autoShotRunnable3250 = object : Runnable {
        override fun run() {
            if (!autoArmed3250 || captureBusy3250 || retryPending3250 ||
                isFinishing || isDestroyed) return
            if(pendingFilForFront3250==null) {
                // Do not abandon a pending timer when the guide is briefly lost.
                if (imageCapture == null) {
                    firstFilGate3250.reset()
                    resetFirstFilWait3250("NO_CAMERA")
                    return
                }
                when(firstFilGate3250.poll(SystemClock.uptimeMillis())) {
                    FirstFilStability3250.Decision.IDLE -> return
                    FirstFilStability3250.Decision.RESET -> resetFirstFilWait3250("STALE_OR_UNSTABLE")
                    FirstFilStability3250.Decision.WAIT -> {
                        tvHint.postDelayed(this,FirstFilStability3250.RECHECK_MS)
                    }
                    FirstFilStability3250.Decision.SHOOT -> {
                        autoArmed3250=false
                        Log.i(TAG,"PRECAL_FIRST_FIL3250 state=STABLE next=FIL_OFF_BURST")
                        takePhoto3250(firstFilTrigger3250)
                    }
                }
                return
            }
            if (!captureReady3250 || imageCapture == null) return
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
            if (pendingFilForFront3250 != null) startSweepAfterAlignment3250("AUTO_ALIGNED_A4_FRONT")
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
    private fun nominalReferenceRadiusBuffer3250(w3250:Int,h3250:Int):Float? {
        val c3250=cameraGeometryCapture3250 ?: return null
        if(!c3250.validIntrinsics3250 || w3250<=0 || h3250<=0)return null
        val sw3250=c3250.activeArray3250?.width()
            ?:c3250.pixelArrayWidthPx3250?:return null
        val sh3250=c3250.activeArray3250?.height()
            ?:c3250.pixelArrayHeightPx3250?:return null
        if(sw3250<=0||sh3250<=0)return null
        val r3250=if(pendingFilForFront3250==null) {
            // Exactly test-jugoprex's reference-circle radius formula.
            val streamScale3250=max(
                w3250.toDouble()/sw3250,h3250.toDouble()/sh3250)
            (c3250.fxPx3250+c3250.fyPx3250)*.5*
                streamScale3250*50.0/TARGET_CAPTURE_DISTANCE_MM3250
        } else {
            val fx3250=c3250.fxPx3250*w3250/sw3250
            val fy3250=c3250.fyPx3250*h3250/sh3250
            (fx3250+fy3250)*.5*50.0/TARGET_CAPTURE_DISTANCE_MM3250
        }
        return r3250.takeIf {it.isFinite()&&it>0.0}?.toFloat()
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

    private var captureInitialized3250 = false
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
            PrecalTrialUsage3250.Type3250.PRECAL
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
        PlayBilling3250.checkEntitlement3250(this, PrecalTrialUsage3250.Type3250.PRECAL) {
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
                            PrecalTrialUsage3250.Type3250.PRECAL.name
                        )
                    )
                }
            }
        }
    }

    private fun initializeCapture3250() {
        if (captureInitialized3250 || isFinishing || isDestroyed) return
        captureInitialized3250 = true
        setContentView(R.layout.activity_still_capture)
        PrecalAnalytics3250.track3250(this, "precal_pantalla_captura", "precal", "abierto")

        UiInsets3250.applySystemBarsPadding3250(
            findViewById(R.id.root)
        )

        previewView = findViewById(R.id.previewView)
        overlay = findViewById(R.id.overlayGuide)
        tvHint = findViewById(R.id.tvHint)
        btnCapturar = findViewById(R.id.btnCapturar)
        setupSweepUi3250()

        tvHint.text = getString(R.string.capture_precal_frame_sheet_free)
        Log.i(TAG, "PRECAL_GUIDE_POLICY3250 revision=FIL_XY_SHARED_SWEEP_BILATERAL_25MM " +
            "nominalMm=$TARGET_CAPTURE_DISTANCE_MM3250 " +
            "roiHough=true autoshot=true manualFilOff=true manualSweep=true " +
            "photoGeometryGate=REQUIRED filOffShots=5 filOffDelayMs=180 "+
            "frontOnShots=0 frontSource=VIDEO_FRAME_00 model=JUGOPREX")

        captureReady3250 = false
        btnCapturar.isEnabled = false

        btnCapturar.setOnClickListener {
            // Jugoprex FIRST stage: the operator can shoot only when the
            // original circle guide is ready. The sweep also requires alignment.
            if(!captureReady3250)return@setOnClickListener
            if (pendingFilForFront3250 != null) {
                Log.i(TAG, "PRECAL_DUAL_BURST3250 manualSweepRequested=true " +
                    "guideReady=$captureReady3250 photoGeometryGate=REQUIRED")
                startSweepAfterAlignment3250("MANUAL_ALIGNED_SWEEP")
            } else if(firstFilGate3250.active) {
                firstFilTrigger3250="MANUAL_JUGOPREX_GUIDE_READY"
            } else armFirstFil3250("MANUAL_JUGOPREX_GUIDE_READY")
        }

        overlay.bringToFront()

        setupProcessingOverlay()

        checkPermissionAndStart()
    }
    override fun onPause() {
        if (!captureInitialized3250) { super.onPause(); return }
        hideSweep3250()
        precalVideo3dTorch3250.cancel3250("activity_pause")
        overlay.clearLateralMotionGuide3250()
        precalVideo3dEndCallback3250?.let { tvHint.removeCallbacks(it) }
        precalVideo3dEndCallback3250=null
        if(precalVideo3dPending3250) {
            val incomplete3250=precalVideo3dWindow3250.finish3250(false)
            incomplete3250.precalGuidanceAudit3250=precalLateralMotion3250.finishAudit3250()
            if(incomplete3250.frames3250.isNotEmpty())
                Video3dControlledWindow3250.exportAsync3250(this,incomplete3250)
            Log.w("VIDEO3D_CONTROL3250",
                "stage=PRECAL_ABORT_ON_PAUSE frames=${incomplete3250.frames3250.size}")
        }
        precalLateralMotion3250.cancel3250()
        precalVideo3dPending3250=false
        // Pending sessions await the OFF callback. A worker owns a consumed session.
        if(captureBusy3250 && !isFinishing && !isDestroyed) {
            if(precalVideo3dPendingExport3250!=null)
                Log.i("VIDEO3D_CONTROL3250",
                    "stage=PRECAL_PAUSE_KEEP_PENDING reason=PROCESSING_ACTIVE")
        } else {
            precalVideo3dPendingExport3250?.let { session3250 ->
                precalVideo3dPendingExport3250=null
                Video3dControlledWindow3250.exportAsync3250(this,session3250)
            }
        }
        cancelAutoShot3250()
        if(pendingFilForFront3250==null&&!captureBusy3250){
            captureReady3250=false;readyFrames3250=0;lostFrames3250=0
            autoArmed3250=true
        }
        super.onPause()
    }

    override fun onDestroy() {
        cancelAutoShot3250()
        pendingFilForFront3250?.let { releaseSelected3250(it, deleteSource3250 = true) }
        pendingFilForFront3250 = null
        super.onDestroy()
        bgExec.shutdownNow()
    }

    private fun cancelAutoShot3250() {
        if (::tvHint.isInitialized) tvHint.removeCallbacks(autoShotRunnable3250)
        firstFilGate3250.reset()
        if(::overlay.isInitialized && pendingFilForFront3250==null)overlay.cancelCountdown3250()
    }

    private fun handleGuideReady3250(rawReady3250: Boolean) {
        // First FIL has its own countdown and recovery window.
        // The front preview is a separate later stage with its existing gate.
        if(pendingFilForFront3250==null) {
            handleJugoprexFirstGuideReady3250(rawReady3250)
            return
        }
        // Preserve the existing A4 reference during the guided sweep, without
        // rearming autoshoot or overwriting the lateral-motion instructions.
        if(precalVideo3dPending3250)return
        if (isFinishing || isDestroyed || captureBusy3250 || retryPending3250) return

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
                    getString(R.string.sweep_aligned) else
                    getString(R.string.capture_precal_alignment_stable_auto)
                tvHint.postDelayed(autoShotRunnable3250, AUTO_SHOT_DELAY_MS3250)
            } else if (!stable3250) {
                // Un nuevo autodisparo exige perder y recuperar la alineación.
                autoArmedAt3250 = 0L
                readyConfirmedAfterArm3250 = false
                autoArmed3250 = true
            }
        }

        if (!captureBusy3250 && !(captureReady3250 && autoArmed3250)) {
            val hint3250 = if (captureReady3250) {
                getString(R.string.capture_precal_circle_ready_manual)
            } else {
                if (pendingFilForFront3250 != null)
                    getString(R.string.sweep_align_frame)
                else getString(R.string.capture_precal_frame_sheet_free)
            }
            if (tvHint.text.toString() != hint3250) tvHint.text = hint3250
        }
        val enabled3250 = captureReady3250 && !captureBusy3250 && !retryPending3250 && imageCapture != null
        if (btnCapturar.isEnabled != enabled3250) btnCapturar.isEnabled = enabled3250
    }

    private fun armFirstFil3250(trigger:String){
        if(!captureReady3250||captureBusy3250||retryPending3250||imageCapture==null)return
        if(!firstFilGate3250.arm(SystemClock.uptimeMillis()))return
        firstFilTrigger3250=trigger
        autoArmed3250=true
        tvHint.setText(R.string.capture_auto_hint)
        tvHint.postDelayed(autoShotRunnable3250,FirstFilStability3250.WAIT_MS)
        overlay.startCountdown3250(FirstFilStability3250.WAIT_MS)
        Log.i(TAG,"PRECAL_FIRST_FIL3250 state=WAIT_STABLE durationMs="+FirstFilStability3250.WAIT_MS)
    }

    private fun resetFirstFilWait3250(reason:String) {
        // The gate has already expired. Preserve any first fresh observation.
        tvHint.removeCallbacks(autoShotRunnable3250)
        overlay.cancelCountdown3250()
        captureReady3250=false
        btnCapturar.isEnabled=false
        tvHint.setText(R.string.capture_align_hint)
        Log.i(TAG,"PRECAL_FIRST_FIL3250 state=RESET reason=$reason")
    }

    private fun handleJugoprexFirstGuideReady3250(rawReady3250:Boolean) {
        if(isFinishing || isDestroyed || captureBusy3250 || retryPending3250)return
        // A preview callback queued before onPause must not re-arm the timer.
        if(!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))return
        if(firstFilGate3250.observe(rawReady3250,SystemClock.uptimeMillis())){
            resetFirstFilWait3250("GUIDE_TIMEOUT")
        }
        val aligned=firstFilGate3250.aligned
        val changed=captureReady3250!=aligned
        captureReady3250=aligned
        btnCapturar.isEnabled=aligned && imageCapture!=null
        if(firstFilGate3250.active){
            if(changed) Log.i(TAG,"PRECAL_FIRST_FIL3250 state="+
                if(aligned)"GUIDE_RECOVERED" else "WAIT_RECOVERY")
            return
        }
        if(aligned && autoArmed3250)armFirstFil3250("AUTO_JUGOPREX_A4")
        else if(changed)tvHint.setText(if(aligned)R.string.capture_ready_hint else R.string.capture_align_hint)
    }

    private fun setupProcessingOverlay() {
        val root = findViewById<ViewGroup>(android.R.id.content)

        processingOverlay = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }
        val waiting3250 = layoutInflater.inflate(R.layout.view_precal_waiting_3250, processingOverlay, false)
        processingText = waiting3250.findViewById(R.id.tvProcessing)
        processingMascot3250 = waiting3250.findViewById(R.id.mascotProcessing3250)
        processingOverlay.addView(waiting3250)
        root.addView(processingOverlay)
        processingOverlay.bringToFront()
    }

    private fun showProcessing(show: Boolean, message: String = getString(R.string.capture_processing)) {
        runOnUiThread {
            captureBusy3250 = show
            processingText.text = message
            if (show && processingOverlay.visibility != View.VISIBLE) {
                MascotWaitingUi3250.chooseForWaiting3250(processingMascot3250)
            }
            processingOverlay.visibility = if (show) View.VISIBLE else View.GONE
            if (show) processingOverlay.bringToFront()
            btnCapturar.isEnabled =
                !show && !retryPending3250 && imageCapture != null &&
                captureReady3250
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

            // El Samsung eligio Preview/Analysis 1088x1088 pese a solicitar
            // Size(1280,960) y Size(640,480), mientras la foto es 4032x3024.
            // Por eso en pantalla solo se veia el circulo DemoLens aunque la
            // fotografia incluia el frontal completo (coverage=1.0).
            //
            // Pedimos 4:3 estrictamente para PREVIEW y ANALYSIS.
            // No cambiamos la configuracion de ImageCapture ni su JPEG original.
            // Si un dispositivo no soporta el conjunto, volvemos al camino viejo.
            val rotation3250 =
                previewView.display?.rotation ?: Surface.ROTATION_0
            val aspect43Strict3250 =
                AspectRatioStrategy(
                    AspectRatio.RATIO_4_3,
                    AspectRatioStrategy.FALLBACK_RULE_NONE
                )
            val previewSelector3250 =
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(aspect43Strict3250)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 960),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()
            val analysisSelector3250 =
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(aspect43Strict3250)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1440, 1080),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

            // Only FIL_OFF uses ImageCapture.
            imageCapture = ImageCapture.Builder()
                .setTargetRotation(rotation3250)
                .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setJpegQuality(100)
                .build()

            // The FIRST FIL stage follows Jugoprex: shutter enabled only
            // after the two successive valid-circle frames.
            btnCapturar.isEnabled = false

            val guideAnalyzer3250 =
                Guide75Analyzer(
                    overlay = overlay,
                    previewView = previewView,
                    referenceRadiusBuffer3250 = {w3250,h3250->
                        nominalReferenceRadiusBuffer3250(w3250,h3250)
                    },
                    shouldAnalyze3250 = { !captureBusy3250 && !retryPending3250 },
                    isJugoprexFirstStage3250 = { pendingFilForFront3250==null },
                    isPrecalSweepActive3250 = { precalVideo3dPending3250 },
                    onVideoFrame3250 = video@{ image3250 ->
                        if(!precalVideo3dPending3250)return@video
                        runCatching { samplePrecalLight3250(image3250) }
                        val sensor3250=cameraGeometryCapture3250?.takeIf {
                            it.validIntrinsics3250 && kotlin.math.abs(it.skewPx3250)<1e-6 &&
                                kotlin.math.abs(zoomRatio-1f)<1e-4f
                        }?.let {
                            Video3dControlledWindow3250.SensorIntrinsics3250(
                                it.fxPx3250,it.fyPx3250,it.cxPx3250,it.cyPx3250)
                        }
                        precalVideo3dWindow3250.offer3250(image3250,sensor3250)
                        if(precalVideo3dPending3250) {
                            if(!precalVideo3dGuideComplete3250) {
                                precalVideo3dWindow3250.latestPrecalFrameForGuide3250()?.let { frame3250 ->
                                    precalLateralMotion3250.observe3250(frame3250)?.let { state3250 ->
                                        state3250.waypoint3250?.let { role ->
                                            precalVideo3dWindow3250.retainWaypoint3250(frame3250.sensorNs3250,role)
                                        }
                                        publishPrecalLateralGuide3250(state3250,image3250,frame3250)
                                    }
                                }
                            }
                            if(precalVideo3dGuideComplete3250 &&
                                precalVideo3dWindow3250.capturedPrecalFrameCount3250()>=
                                    minPrecalVideo3dFrames3250) {
                                tvHint.post {
                                    if(precalVideo3dPending3250 &&
                                        precalVideo3dGuideComplete3250 &&
                                        precalVideo3dWindow3250.capturedPrecalFrameCount3250()>=
                                            minPrecalVideo3dFrames3250) {
                                        precalVideo3dEndCallback3250?.let { end3250->
                                            tvHint.removeCallbacks(end3250)
                                            end3250.run()
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) { ready3250 ->
                    handleGuideReady3250(ready3250)
                }

            fun buildPreview3250(strict433250: Boolean): Preview {
                val builder3250 = Preview.Builder()
                    .setTargetRotation(rotation3250)
                if (strict433250) {
                    builder3250.setResolutionSelector(previewSelector3250)
                } else {
                    builder3250.setTargetResolution(Size(1280, 960))
                }
                return builder3250.build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
            }

            fun buildAnalysis3250(strict433250: Boolean): ImageAnalysis {
                val builder3250 = ImageAnalysis.Builder()
                    .setTargetRotation(rotation3250)
                    .setBackpressureStrategy(
                        ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                    )
                if (strict433250) {
                    builder3250.setResolutionSelector(analysisSelector3250)
                } else {
                    // Experimental PRECAL 3D: full-HD-height 4:3 analysis for
                    // RGB/YUV evidence and marker matching. Actual CameraX
                    // negotiated resolution is logged; still photos unchanged.
                    builder3250.setTargetResolution(Size(1440, 1080))
                }
                return builder3250.build().apply {
                    setAnalyzer(bgExec, guideAnalyzer3250)
                }
            }

            // FIL_OFF: direct CameraX bind copied from Demolens test-jugoprex.
            // No shared ViewPort crop or altered first-photo field-of-view.
            // FRAME_00: separate DNPxIA view/framing for A4 and projection.
            val firstFilPreview3250=pendingFilForFront3250==null
            var preview=buildPreview3250(!firstFilPreview3250)
            var analysis=buildAnalysis3250(!firstFilPreview3250)
            val previewMode3250=if(firstFilPreview3250) {
                camera=cameraProvider.bindToLifecycle(
                    this,CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,checkNotNull(imageCapture),analysis)
                Log.i(TAG,"PRECAL_PREVIEW_MODE3250 stage=FIL_OFF "+
                    "mode=JUGOPREX_DIRECT_BIND")
                "JUGOPREX_DIRECT_4_3"
            } else {
                if(previewView.width<=0||previewView.height<=0) {
                    Log.w(TAG,"PRECAL_FRONT_PREVIEW3250 waitingForLayout=true")
                    previewView.post { startCamera() }
                    return@addListener
                }
                val sharedViewPort3250=checkNotNull(previewView.viewPort) {
                    "PRECAL_FRONT_SHARED_VIEWPORT_MISSING"
                }
                fun bindSharedCamera3250(pv3250:Preview,ana3250:ImageAnalysis):Camera {
                    val group3250=UseCaseGroup.Builder()
                        .setViewPort(sharedViewPort3250)
                        .addUseCase(pv3250)
                        .addUseCase(checkNotNull(imageCapture))
                        .addUseCase(ana3250)
                        .build()
                    return cameraProvider.bindToLifecycle(
                        this,CameraSelector.DEFAULT_BACK_CAMERA,group3250)
                }
                val stageMode3250=try {
                    camera=bindSharedCamera3250(preview,analysis)
                    "FRONT_STRICT_4_3"
                } catch(strictFailure3250:IllegalArgumentException) {
                    Log.w(TAG,"PRECAL_FRONT_PREVIEW3250 strict43=false "+
                        "reason=${strictFailure3250.message} policy=EXPLICIT_LEGACY_FOV")
                    cameraProvider.unbindAll()
                    preview=buildPreview3250(false)
                    analysis=buildAnalysis3250(false)
                    camera=bindSharedCamera3250(preview,analysis)
                    "FRONT_LEGACY_4_3"
                }
                Log.i(TAG,"PRECAL_PREVIEW_MODE3250 stage=FRAME_00 "+
                    "mode=$"+"stageMode3250 source=SHARED_VIEWPORT_4_3")
                stageMode3250
            }

            val previewInfo3250 = preview.resolutionInfo
            val analysisInfo3250 = analysis.resolutionInfo
            val previewSize3250 = previewInfo3250?.resolution
            val analysisSize3250 = analysisInfo3250?.resolution
            val captureSize3250 = imageCapture?.resolutionInfo?.resolution
            fun isFourThree3250(size3250: Size?): Boolean {
                if (size3250 == null) return false
                val longer3250 = max(size3250.width, size3250.height)
                val shorter3250 = min(size3250.width, size3250.height)
                if (shorter3250 <= 0) return false
                return kotlin.math.abs(
                    longer3250.toFloat() / shorter3250.toFloat() - 4f / 3f
                ) < 0.025f
            }
            Log.d(
                TAG,
                "PRECAL_PREVIEW_STREAM_MATCH3250 mode=$previewMode3250 " +
                        "preview=$previewSize3250 preview43=${isFourThree3250(previewSize3250)} " +
                        "analysis=$analysisSize3250 analysis43=${isFourThree3250(analysisSize3250)} " +
                        "capture=$captureSize3250 capture43=${isFourThree3250(captureSize3250)} " +
                        "view=${previewView.width}x${previewView.height} " +
                        "imageCaptureBuilderUnchanged=true"
            )
            Log.d(
                TAG,
                "PRECAL_CAMERA_FIELD3250 " +
                        "previewSize=${previewInfo3250?.resolution} " +
                        "previewCrop=${previewInfo3250?.cropRect} " +
                        "analysisSize=${analysisInfo3250?.resolution} " +
                        "analysisCrop=${analysisInfo3250?.cropRect} " +
                        "viewSize=${previewView.width}x${previewView.height} " +
                        "capturePreviewSharedViewPort=${!firstFilPreview3250} " +
                        "fieldIsSharedAcrossUseCases=${!firstFilPreview3250}"
            )
            val captureResolutionInfo3250 =
                imageCapture?.resolutionInfo
            captureRotationDegrees3250 =
                captureResolutionInfo3250?.rotationDegrees ?: 0

            Log.d(
                TAG,
                "IMAGE_CAPTURE_GEOMETRY3250 " +
                        "resolution=${captureResolutionInfo3250?.resolution} " +
                        "cropRect=${captureResolutionInfo3250?.cropRect} " +
                        "rotationDegrees=${captureResolutionInfo3250?.rotationDegrees} " +
                        "previewFit=FIT_CENTER guideMode=${if(firstFilPreview3250) "JUGOPREX_A4_100MM" else "DNPXIA_FRONT_A4"} " +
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
        if (captureBusy3250 || retryPending3250 || isFinishing || isDestroyed) return
        val capture = imageCapture ?: return
        captureBusy3250 = true
        PrecalAnalytics3250.track3250(this, "precal_captura_iniciada", "precal", "iniciado",
            if (trigger3250.startsWith("MANUAL")) "manual" else "automatico")
        captureTrigger3250 = trigger3250
        autoArmed3250 = false
        cancelAutoShot3250()
        showProcessing(true, getString(R.string.capture_processing))

        // Only the FIL group captures stills.
        capture.flashMode = ImageCapture.FLASH_MODE_OFF
        runCaptureGroup3250(capture, "fil_off") { filSelected3250 ->
            if (isDestroyed || isFinishing) return@runCaptureGroup3250
            if (filSelected3250 == null) return@runCaptureGroup3250
            if(filSelected3250.staticFil3250==null) {
                val message=if(filSelected3250.filMetrics3250?.reasonIfInvalid=="lighting_error")
                    R.string.capture_lighting_error_3250 else R.string.capture_trace_failed
                releaseSelected3250(filSelected3250,deleteSource3250=true)
                showCaptureRetry3250(message,"FIL_800_XY_REQUIRED_BEFORE_SWEEP")
                return@runCaptureGroup3250
            }
            pendingFilForFront3250 = filSelected3250
            armSweep3250("FIL_OFF_SELECTED")
        }
    }

    private fun resetCaptureGuide3250(arm3250: Boolean) {
        // Discard readiness from the previous exposure.
        cancelAutoShot3250()
        captureReady3250 = false
        readyFrames3250 = 0
        lostFrames3250 = 0
        firstReadyAt3250 = 0L
        lastReadyAt3250 = 0L
        autoArmedAt3250 = 0L
        readyConfirmedAfterArm3250 = false
        autoArmed3250 = arm3250
        overlay.clearDetectedCircle3250()
    }

    private fun showCaptureRetry3250(messageRes3250: Int, reason3250: String, detail:String?=null) {
        if (isFinishing || isDestroyed || retryPending3250) return
        // The automatic shutter must not re-arm until the user acknowledges the failure.
        retryPending3250 = true
        resetCaptureGuide3250(false)
        showProcessing(false)
        tvHint.text=detail?:getString(messageRes3250)
        Log.w(TAG, "PRECAL_CAPTURE_RETRY3250 state=WAIT_USER reason=$reason3250 " +
            "filRetained=${pendingFilForFront3250 != null}")
        AppDialog3250.show3250(
            context3250 = this,
            title3250 = getString(R.string.capture_fail_unknown_title),
            message3250 = detail?:getString(messageRes3250),
            positiveText3250 = getString(R.string.capture_fail_retry),
            negativeText3250 = null,
            onDismiss3250 = {
                if (!isFinishing && !isDestroyed) {
                    resetCaptureGuide3250(true)
                    tvHint.text=if(pendingFilForFront3250!=null)getString(R.string.sweep_center_sheet)
                    else getString(R.string.capture_precal_frame_sheet_free)
                    retryPending3250 = false
                    btnCapturar.isEnabled = imageCapture != null &&
                        captureReady3250
                    Log.i(TAG, "PRECAL_CAPTURE_RETRY3250 state=USER_RETRY reason=$reason3250")
                }
            }
        ) { true }.apply {
            setCancelable(false)
            setCanceledOnTouchOutside(false)
        }
    }

    private fun armSweep3250(reason3250: String) {
        // Reconfigure FRONT only after the five Jugoprex exposures have
        // selected the FIL source. The original geometry is already retained.
        val frontParams3250=previewView.layoutParams as androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
        frontParams3250.dimensionRatio="H,210:297"
        previewView.layoutParams=frontParams3250
        resetCaptureGuide3250(true)
        showProcessing(false)
        tvHint.text = getString(R.string.sweep_fil_saved)
        previewView.post {
            if(!isFinishing && !isDestroyed && pendingFilForFront3250!=null)
                startCamera() // rebind FRONT-only preview/FOV/analysis
        }
        Log.i(TAG, "PRECAL_DUAL_BURST3250 transition=WAIT_FRONT_GUIDE reason=$reason3250 " +
            "filRetained=${pendingFilForFront3250 != null} readyReset=true")
    }

    /**
     * PRECAL only: the two Hough ring endpoints anchor the guide in PreviewView.
     * Its cursor represents calibrated A4 camera-centre translation, never
     * raw apparent movement in pixels. Neither FIL nor OMA reads this UI.
     */
    private fun publishPrecalLateralGuide3250(
        update3250:PrecalLateralMotionGuide3250.Update3250,
        image3250:ImageProxy,
        sampledFrame3250:Video3dControlledWindow3250.Frame3250
    ) {
        val left3250=update3250.leftPx3250
        val right3250=update3250.rightPx3250
        val sensorPoints3250=if(left3250!=null || right3250!=null) {
            val rotation3250=((image3250.imageInfo.rotationDegrees%360)+360)%360
            fun raw3250(x3250:Double,y3250:Double):Pair<Float,Float> =
                when(rotation3250) {
                    0 -> x3250.toFloat() to y3250.toFloat()
                    // Circle pixels belong to the DOWNSAMPLED oriented frame.
                    // Undo rotation using its own dimensions, never ImageProxy
                    // dimensions: that mismatch appears as horizontal displacement
                    // on the portrait preview at 90/270 degrees.
                    90 -> y3250.toFloat() to
                        (sampledFrame3250.height3250-x3250).toFloat()
                    180 -> (sampledFrame3250.width3250-x3250).toFloat() to
                        (sampledFrame3250.height3250-y3250).toFloat()
                    270 -> (sampledFrame3250.width3250-y3250).toFloat() to
                        x3250.toFloat()
                    else -> x3250.toFloat() to y3250.toFloat()
                }
            // Map only circles ACTUALLY observed; no NaN or fabricated endpoint.
            val observed3250=listOfNotNull(
                left3250?.let{raw3250(it.x,it.y)},
                right3250?.let{raw3250(it.x,it.y)})
            val points3250=FloatArray(observed3250.size*2) {j3250->
                if(j3250%2==0)observed3250[j3250/2].first
                else observed3250[j3250/2].second
            }
            // Guide coordinates belong to the SAVED (possibly reduced)
            // Video3D frame. CameraX transforms refer to ORIGINAL ImageProxy
            // pixels. Restore original buffer scale BEFORE sensor->view mapping.
            // Rotation above has already returned points to buffer orientation.
            val sx3250=image3250.width.toFloat()/sampledFrame3250.width3250
            val sy3250=image3250.height.toFloat()/sampledFrame3250.height3250
            for(i3250 in points3250.indices step 2) {
                points3250[i3250]*=sx3250
                points3250[i3250+1]*=sy3250
            }
            val inverse3250=Matrix()
            if(image3250.imageInfo.sensorToBufferTransformMatrix.invert(inverse3250)) {
                inverse3250.mapPoints(points3250)
                points3250.takeIf{it.all{v3250->v3250.isFinite()}}
            } else null
        } else null
        tvHint.post {
            // Do not re-display stale guidance after the recorder has stopped,
            // while CameraX is still confirming that torch is OFF.
            if(!precalVideo3dPending3250 || precalVideo3dEndCallback3250==null ||
                isFinishing || isDestroyed)return@post
            sweepLastTrack3250=SystemClock.uptimeMillis()
            sweepMotion3250=update3250.progress3250
            sweepTrackValid3250=update3250.geometricValid3250
            sweepReason3250=update3250.reason3250
            if(update3250.geometricValid3250){
                sweepPositionMm3250=update3250.dxMm3250
                val nextTarget3250=when(update3250.reason3250){"MOVE_LEFT" -> -1; "MOVE_RIGHT" -> 1; else -> sweepTarget3250}
                if((sweepTarget3250==-1 && nextTarget3250==1) || (update3250.completed3250 && !precalVideo3dGuideComplete3250)){
                    sweepRail3250.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                }
                sweepTarget3250=nextTarget3250
            }
            tvHint.text=when(update3250.reason3250){
                "MOVE_LEFT" -> getString(R.string.sweep_hint_left)
                "MOVE_RIGHT" -> getString(R.string.sweep_hint_right)
                else -> getString(update3250.messageRes3250)
            }
            refreshSweep3250()
            val sensorToView3250=previewView.sensorToViewTransform
            if(sensorPoints3250!=null && sensorToView3250!=null) {
                val points3250=sensorPoints3250.copyOf()
                sensorToView3250.mapPoints(points3250)
                // Keep instructions stationary throughout the sweep.
                when(points3250.size) {
                    4 -> overlay.setLateralMotionGuide3250(
                        points3250[0],points3250[1],points3250[2],points3250[3],
                        update3250.progress3250,update3250.geometricValid3250)
                    2 -> overlay.setSingleLateralCircleGuide3250(
                        points3250[0],points3250[1],
                        update3250.progress3250,update3250.geometricValid3250)
                    else -> overlay.clearLateralMotionGuide3250()
                }
            } else overlay.clearLateralMotionGuide3250()
            if(update3250.completed3250) {
                precalVideo3dGuideComplete3250=true
                refreshSweep3250()
                val samples3250=precalVideo3dWindow3250.capturedPrecalFrameCount3250()
                if(samples3250<minPrecalVideo3dFrames3250) {
                    tvHint.text=getString(R.string.sweep_validated_views_fmt, samples3250, minPrecalVideo3dFrames3250)
                } else precalVideo3dEndCallback3250?.let { end3250 ->
                    tvHint.removeCallbacks(end3250)
                    end3250.run()
                }
            }
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun startSweepAfterAlignment3250(trigger3250: String) {
        val filSelected3250 = pendingFilForFront3250 ?: return
        if (captureBusy3250 || retryPending3250 || isFinishing || isDestroyed ||
            imageCapture==null || precalVideo3dPending3250) return
        if(!captureReady3250){
            tvHint.text=getString(R.string.sweep_align)
            return
        }
        Log.i(TAG,"PRECAL_SWEEP_START trigger=$trigger3250 front=FRAME_00")
        cancelAutoShot3250()
        precalVideo3dGuideComplete3250=false
        precalLightSample3250=null
        precalVideo3dPending3250=true
        showSweep3250()
        tvHint.text=getString(R.string.sweep_light)
        precalVideo3dTorch3250.start3250(
            cameraInput3250=camera,
            onReady3250={
                if(!precalVideo3dPending3250||isFinishing||isDestroyed) {
                    precalVideo3dTorch3250.cancel3250("precal_not_active")
                } else {
                    check(precalVideo3dWindow3250.begin3250(this,
                         runCatching {
                             camera?.let { Camera2CameraInfo.from(it.cameraInfo)
                                 .getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE) }
                         }.getOrNull()==CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME)) {
                        "VIDEO3D_PRECAL_WINDOW_ALREADY_RUNNING"
                    }
                    precalLateralMotion3250.begin3250()
                    overlay.clearTargetCircle3250()
                    overlay.clearDetectedCircle3250()
                    sweepStart3250=SystemClock.uptimeMillis()
                    tvHint.text=getString(R.string.sweep_recording)
                    val done3250=Runnable {
                        precalVideo3dEndCallback3250=null
                        if(precalVideo3dPending3250) {
                            val session3250=precalVideo3dWindow3250.finish3250()
                            val lateralAudit3250=precalLateralMotion3250.finishAudit3250()
                            lateralAudit3250.put("minStoredFramesRequired",
                                minPrecalVideo3dFrames3250)
                            lateralAudit3250.put("minStoredFramesMet",
                                session3250.frames3250.size>=minPrecalVideo3dFrames3250)
                            precalLightSample3250?.let { light ->
                                lateralAudit3250.put("photometricLastSample",org.json.JSONObject()
                                    .put("medianY",light.median).put("p90Y",light.p90)
                                    .put("clippedFraction",light.clipped).put("sampledContrast",light.contrast))
                            }
                            session3250.precalGuidanceAudit3250=lateralAudit3250
                            session3250.precalStaticFil3250=filSelected3250.staticFil3250
                            precalVideo3dPendingExport3250=session3250
                            finishSweepUi3250(lateralAudit3250.optBoolean("guidanceCompleted",false)&&
                                lateralAudit3250.optBoolean("minStoredFramesMet",false),session3250.frames3250.size)
                            if (lateralAudit3250.optBoolean("guidanceCompleted",false) &&
                                lateralAudit3250.optBoolean("minStoredFramesMet",false)) {
                                showProcessing(true, getString(R.string.results_ai_processing))
                            }
                            overlay.clearLateralMotionGuide3250()
                            Log.i("VIDEO3D_CONTROL3250","stage=PRECAL_GUIDED_MOTION_DONE "+
                                "success="+lateralAudit3250.optBoolean("guidanceCompleted")+
                                " maxMm="+lateralAudit3250.optDouble("maximumVerifiedLateralTranslationMm"))
                            precalVideo3dTorch3250.finish3250(
                                onOff3250={
                                    hideSweep3250()
                                    precalVideo3dPending3250=false
                                    if(!lateralAudit3250.optBoolean("guidanceCompleted",false) ||
                                        !lateralAudit3250.optBoolean("minStoredFramesMet",false)) {
                                        // Do not silently present a timed-out sweep as successful.
                                        precalVideo3dPendingExport3250?.let {
                                            precalVideo3dPendingExport3250=null
                                            Video3dControlledWindow3250.exportAsync3250(this,it)
                                        }
                                        resetCaptureGuide3250(true)
                                        tvHint.text=if(!lateralAudit3250.optBoolean("guidanceCompleted",false))
                                            getString(R.string.sweep_retry)
                                            else getString(R.string.sweep_few_frames)
                                        Log.w("VIDEO3D_CONTROL3250",
                                            "stage=PRECAL_SWEEP_NOT_ACCEPTED reason="+
                                                lateralAudit3250.optString("lastReason")+
                                                " maxMm="+lateralAudit3250.optDouble("maximumVerifiedLateralTranslationMm"))
                                    } else if(isFinishing||isDestroyed||imageCapture==null) {
                                        precalVideo3dPendingExport3250?.let {
                                            precalVideo3dPendingExport3250=null
                                            Video3dControlledWindow3250.exportAsync3250(this,it)
                                        }
                                    } else {
                                        // The same completed sweep owns the front and both depth paths.
                                        if(precalVideo3dPendingExport3250===session3250 &&
                                            pendingFilForFront3250===filSelected3250) {
                                            precalVideo3dPendingExport3250=null
                                            consumeSweep3250(filSelected3250,session3250)
                                        } else {
                                            showProcessing(false)
                                        }
                                    }
                                },
                                onOffFailed3250={ reason3250 ->
                                    hideSweep3250()
                                    showProcessing(false)
                                    precalVideo3dPending3250=false
                                    Log.e("VIDEO3D_CONTROL3250",
                                        "stage=PRECAL_SWEEP_BLOCKED torchOffUnconfirmed=$reason3250")
                                    precalVideo3dPendingExport3250?.let {
                                        precalVideo3dPendingExport3250=null
                                        Video3dControlledWindow3250.exportAsync3250(this,it)
                                    }
                                    resetCaptureGuide3250(true)
                                    tvHint.text=getString(R.string.sweep_torch_off)
                                }
                            )
                        }
                    }
                    precalVideo3dEndCallback3250=done3250
                    refreshSweep3250()
                    tvHint.postDelayed(sweepTick3250,200L)
                    tvHint.postDelayed(done3250,PrecalLateralMotionGuide3250.MAX_WINDOW_MS3250)
                }
            },
            onFailure3250={ reason3250 ->
                hideSweep3250()
                if(precalVideo3dPending3250) {
                    precalVideo3dPending3250=false
                    precalVideo3dEndCallback3250?.let { tvHint.removeCallbacks(it) }
                    precalVideo3dEndCallback3250=null
                    val failed3250=precalVideo3dWindow3250.finish3250(false)
                    failed3250.precalGuidanceAudit3250=precalLateralMotion3250.finishAudit3250()
                    overlay.clearLateralMotionGuide3250()
                    if(failed3250.frames3250.isNotEmpty()) {
                        Video3dControlledWindow3250.exportAsync3250(this,failed3250)
                    }
                    Log.e("VIDEO3D_CONTROL3250",
                        "stage=PRECAL_LIT_VIDEO_ABORTED reason=$reason3250 frames=${failed3250.frames3250.size}")
                    resetCaptureGuide3250(true)
                    tvHint.text=getString(R.string.video_torch_failed)
                }
            }
        )
    }

    private fun consumeSweep3250(fil:PrecalBurst3250.Selected3250,
        session:Video3dControlledWindow3250.Session3250) {
        pendingFilForFront3250=null
        autoArmed3250=false
        cancelAutoShot3250()
        showProcessing(true,getString(R.string.results_ai_processing))
        val cameraInfo=cameraGeometryCapture3250
        bgExec.execute {
            val audit=JSONObject().put("frameIndex",0).put("postSweepStills",0)
            session.precalFrontAudit3250=audit
            val prior=try {
                val front=PrecalVideoFront3250.extract(session.frames3250.first())
                val p=front.pose
                val k=p.k
                val cam=requireNotNull(cameraInfo?.takeIf{it.validIntrinsics3250}){"FRAME00_CAMERA_MISSING"}
                val box=requireNotNull(fil.staticFil3250).depth.getJSONArray("box_center_paper_mm")
                // Camera pose in Video3D is Y down. The photo model uses Y up,
                // hence the second and third columns change sign together.
                val projection=PhotoProjectionGeometry3250(
                    cameraId3250=cam.cameraId3250,fxPx3250=cam.fxPx3250,fyPx3250=cam.fyPx3250,
                    cxPx3250=cam.cxPx3250,cyPx3250=cam.cyPx3250,skewPx3250=cam.skewPx3250,
                    sensorWidthPx3250=requireNotNull(cam.activeArray3250?.width()?:cam.pixelArrayWidthPx3250),
                    sensorHeightPx3250=requireNotNull(cam.activeArray3250?.height()?:cam.pixelArrayHeightPx3250),
                    captureRotationDeg3250=front.rotation,decodedWidthPx3250=p.width,decodedHeightPx3250=p.height,
                    fxDecodedPx3250=k.fx3250,fyDecodedPx3250=k.fy3250,cxDecodedPx3250=k.cx3250,cyDecodedPx3250=k.cy3250,
                    homographyDecodedToRectified3250=front.decodedToBay,
                    rotationPaperToCamera3250=DoubleArray(9){if(it%3==0)p.r[it] else -p.r[it]},
                    txPaperToCameraMm3250=p.t[0],tyPaperToCameraMm3250=p.t[1],tzPaperToCameraMm3250=p.t[2],
                    paperOriginRectifiedXPx3250=90.0*front.ppm,paperOriginRectifiedYPx3250=-98.195*front.ppm,
                    pxPerMmRectifiedX3250=front.ppm.toDouble(),pxPerMmRectifiedY3250=front.ppm.toDouble(),
                    filCenterOffsetPaperXMm3250=box.getDouble(0),filCenterOffsetPaperYMm3250=-box.getDouble(1),
                    reprojectionErrorPx3250=p.rmse,valid3250=true)
                val metrics=requireNotNull(fil.filMetrics3250)
                val trace=ShapeTraceResult(pxPerMm=metrics.pxPerMm,srcWidth=metrics.bufW,srcHeight=metrics.bufH,
                    outlinePx=metrics.outlineBuf.map{(x,y)->android.graphics.PointF(x,y)},
                    bboxWidthMm=null,bboxHeightMm=null,sharpness=metrics.sharpness,imageUri=fil.uri3250)
                PrecalFrontalPriorCapture3250.fromFrame003250(this,front,trace,audit){mask,w,h,ppm,cx,cy,contours->
                    session.precalRgbEvidenceMask3250=Video3dControlledWindow3250.PrecalRgbEvidenceMask3250(
                        mask,w,h,ppm,cx,cy,contours)
                }.copy(fullPhotoGeometry3250=projection)
            } catch(e:Exception) {
                val reason=e.message?:e.javaClass.simpleName
                audit.put("status","REJECTED").put("reason",reason)
                Log.e(TAG,"PRECAL_FRAME00_REJECTED reason=$reason filRetained=true",e)
                Video3dControlledWindow3250.exportAsync3250(this,session)
                runOnUiThread {
                    if(isFinishing||isDestroyed)releaseSelected3250(fil,true)
                    else {
                        pendingFilForFront3250=fil
                        showCaptureRetry3250(R.string.capture_precal_front_geometry_invalid,
                            "FRAME_00_REJECTED", getString(R.string.sweep_fil_retry))
                    }
                }
                return@execute
            }
            audit.put("status","FRONT_READY")
            try {
                processTemplateGeometry(fil.uri3250,fil.geometry3250,prior,session,
                    fil.filMetrics3250,fil.filTraceElapsedMs3250)
            } finally {releaseSelected3250(fil,false)}
        }
    }

    private fun runCaptureGroup3250(
        capture: ImageCapture,
        group3250: String,
        onSelected3250: (PrecalBurst3250.Selected3250?) -> Unit
    ) {
        // Retain only the chosen XY trace and its calibration for the shared sweep.
        require(group3250=="fil_off")
        val archiveBurst3250 = true
        val filCameraId3250 = cameraId
        val filZoom3250 = zoomRatio
        PrecalAnalytics3250.track3250(this, "precal_grupo_captura", "precal", "iniciado", group3250)
        PrecalBurst3250.run3250(
            ctx3250 = this,
            imageCapture3250 = capture,
            callbackExecutor3250 = exec,
            bgExecutor3250 = bgExec,

            cfg3250 = PrecalBurst3250.Config3250(
                maxShots3250 = 5,
                delayMs3250 = 180L,
                maxDecodeDim3250 = 2800,
                archiveBurst3250 = archiveBurst3250,
                captureGroup3250 = group3250
            ),

            // Cuando finaliza la rafaga, sustituir la vista activa
            // por la pantalla de espera mientras se rectifica y traza.
            onShotsTaken3250 = {
                runOnUiThread {
                    if (!isDestroyed && !isFinishing) {
                        showProcessing(true, getString(R.string.capture_processing))
                        processingOverlay.bringToFront()
                    }
                }
            },

            poseErrorProvider3250 = { geometry3250 ->

                solvePhotoPose3250(
                    templateGeometry3250 = geometry3250
                )
                    ?.reprojectionErrorPx3250
                    ?.takeIf { it.isFinite() }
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
            } else null,
            filTraceProvider3250 = if (group3250 == "fil_off") {
                { geometry3250 ->
                    geometry3250.rectifiedBitmap?.let { bitmap3250 ->
                        com.dg.precaldnp.vision.JugoprexFirstCaptureLensTracer3250.trace(
                            bitmap = bitmap3250,
                            pxPerMm = geometry3250.pxPerMmUsed.toFloat(),
                            cameraId = filCameraId3250,
                            zoom = filZoom3250,
                            refCircle = geometry3250.toRef75(),
                            params = com.dg.precaldnp.vision.JugoprexFirstCaptureLensTracer3250.Params(
                                searchRadiusMm3250 = 45.0,
                                maxBridgeMm3250 = 3.0,
                                refineHalfWidthMm3250 = 0.8
                            )
                        )
                    }
                }
            } else null

        ) { result3250 ->
            val selected3250 = result3250.selected3250
            if (isDestroyed || isFinishing || bgExec.isShutdown) {
                selected3250?.let { releaseSelected3250(it, deleteSource3250 = true) }
                return@run3250
            }
            Log.i(TAG, "PRECAL_DUAL_BURST3250 group=$group3250 " +
                "captured=${result3250.capturedCount3250} selected=${selected3250?.index3250 ?: -1} " +
                "flashMode=${capture.flashMode}")
            if (selected3250 == null) {
                PrecalAnalytics3250.track3250(this, "precal_grupo_fallido", "precal", "fallo", group3250)
                capture.flashMode = ImageCapture.FLASH_MODE_OFF
                val message3250 = if (result3250.capturedCount3250 == 0)
                    R.string.capture_precal_no_photo
                else
                    R.string.capture_precal_photo_invalid
                showCaptureRetry3250(message3250, "FIL_OFF_REJECTED")
                return@run3250
            }
            PrecalAnalytics3250.track3250(this, "precal_grupo_valido", "precal", "ok", group3250)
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
        frontalPrior3250: com.dg.precaldnp.model.PrecalFrontalPrior3250,
        session3250: Video3dControlledWindow3250.Session3250,
        filMetrics3250: com.dg.precaldnp.model.PrecalMetrics?,
        filTraceElapsedMs3250: Long?
    ) {
        val rectifiedBmp = templateGeometry.rectifiedBitmap

        if (!templateGeometry.ok || rectifiedBmp == null) {
            Log.w(TAG, "TemplateGeometryRectifier3250 rechazado: ${templateGeometry.reason}")
            PrecalAnalytics3250.track3250(this, "precal_medicion_fallida", "precal", "fallo", "geometria")
            deleteCacheFile3250(uri)

            return runOnUi {
                showProcessing(false)
                Toast.makeText(this, getString(R.string.capture_no_ref_guide), Toast.LENGTH_LONG)
                    .show()
                finish()
            }
        }

        val pxPerMm = templateGeometry.pxPerMmUsed.toFloat()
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
            PrecalAnalytics3250.track3250(this, "precal_medicion_fallida", "precal", "fallo", "escala")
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
            "congruentPrior=false extraFullEdgeMap=false burstArchive=true reusedWinnerTrace=true")

        // Capture failures no longer write diagnostic images.
        val metrics = filMetrics3250 ?: run {
            PrecalAnalytics3250.track3250(this, "precal_medicion_fallida", "precal", "fallo", "sin_traza")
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
        Log.i(TAG, "PRECAL_DEMOLENS_BASELINE3250 method=JUGOPREX_EXACT_BINARY_FIRST_HIT_SOBEL " +
            "elapsedMs=$filTraceElapsedMs3250 reusedWinnerTrace=true " +
            "valid=${metrics.valid} " +
            "points=${metrics.outlineBuf.size}")

// ===== V6: rechazar resultado inválido =====
        if (!metrics.valid) {
            PrecalAnalytics3250.track3250(this, "precal_medicion_fallida", "precal", "fallo", "traza_invalida")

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

        PrecalAnalytics3250.track3250(
            this, "precal_medicion_ok", "precal", "ok", "fil",
            filTraceElapsedMs3250 ?: 0L
        )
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

        // Export only after mask registration. No additional capture.
        var precalVideo3dResultToken3250:String?=null
        session3250.let { videoSession3250 ->
            precalVideo3dResultToken3250=
                Video3dControlledWindow3250.precalResultsToken3250(videoSession3250)
            val filWidth3250=if(outlinePx.size>=16&&
                metrics.pxPerMm.isFinite()&&metrics.pxPerMm>0f) {
                val bbox3250=outlinePx.maxOf{it.x.toDouble()}-
                    outlinePx.minOf{it.x.toDouble()}
                (bbox3250/metrics.pxPerMm.toDouble())
                    .takeIf{it.isFinite()&&it>0.0}
            } else null
            videoSession3250.precalFilFlatWidthMm3250=filWidth3250
            Log.i("VIDEO3D_CONTROL3250",
                "stage=PRECAL_ABC_FIL_ATTACHED flatFilXmm=${filWidth3250?:"UNAVAILABLE"} "+
                "source=VALID_FIL_OFF_OUTLINE noCompensation=true")
            Video3dControlledWindow3250.exportAsync3250(this,videoSession3250)
        }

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
            precalVideo3dResultToken3250?.let { token3250 ->
                intent.putExtra(
                    ResultsPrecalActivity.EXTRA_VIDEO3D_PRECAL_RESULT_TOKEN_3250,
                    token3250)
            }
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

    private fun releaseSelected3250(selected3250: PrecalBurst3250.Selected3250, deleteSource3250: Boolean) {
        selected3250.geometry3250.rectifiedBitmap?.let { if (!it.isRecycled) it.recycle() }
        selected3250.geometry3250.homography?.release()
        if (deleteSource3250) deleteCacheFile3250(selected3250.uri3250)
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

        val resolution3250=imageCapture?.resolutionInfo
            ?: run {recordStatus3250("full_photo_resolution_missing");return null}
        val active3250=cam3250.activeArray3250
            ?: run {recordStatus3250("full_photo_active_array_missing");return null}
        if(abs(zoomRatio-1f)>1e-4f||abs(cam3250.skewPx3250)>1e-6) {
            recordStatus3250("full_photo_zoom_or_skew_unsupported");return null
        }
        val crop3250=resolution3250.cropRect
        val decodedK3250=com.dg.precaldnp.vision.FullPhotoScale3250.decoded3250(
            sensorW3250,sensorH3250,cam3250.fxPx3250,cam3250.fyPx3250,
            cam3250.cxPx3250-active3250.left,cam3250.cyPx3250-active3250.top,
            resolution3250.resolution.width,resolution3250.resolution.height,
            crop3250.left,crop3250.top,crop3250.right,crop3250.bottom,
            resolution3250.rotationDegrees,decodedW3250,decodedH3250)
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
    private val previewView: PreviewView,
    private val referenceRadiusBuffer3250: (Int,Int)->Float?,
    private val shouldAnalyze3250: () -> Boolean,
    private val isJugoprexFirstStage3250: () -> Boolean,
    private val isPrecalSweepActive3250: () -> Boolean,
    private val onVideoFrame3250: (ImageProxy) -> Unit,
    private val onReady3250: (Boolean) -> Unit
) : ImageAnalysis.Analyzer {

    private var bufW3250 = 0
    private var bufH3250 = 0
    private val tracker3250 = LiveGuideCircleChoice3250.Tracker3250()
    private var rejectionLogCounter3250 = 0
    private data class Search3250(val circle:LiveGuideCircleChoice3250.Circle3250,val w:Int,val h:Int,val at:Long)
    @Volatile private var search3250:Search3250?=null

    private fun mapBufferPointsToPreview3250(
        bufferToSensor3250: Matrix,
        points3250: FloatArray
    ): FloatArray? {
        // Llamar SOLO desde overlay.post (hilo UI).
        val sensorToView3250 = previewView.sensorToViewTransform ?: return null
        val bufferToView3250 = Matrix(bufferToSensor3250)
        bufferToView3250.postConcat(sensorToView3250)
        val out3250 = points3250.copyOf()
        bufferToView3250.mapPoints(out3250)
        return out3250.takeIf { array3250 -> array3250.all { it.isFinite() } }
    }

    override fun analyze(
        image: ImageProxy
    ) {
        if(!shouldAnalyze3250()) {
            tracker3250.reset3250("CAPTURE_BUSY")
            image.close()
            return
        }

        var matGray3250: Mat? = null
        var work3250: Mat? = null
        var highlights3250: Mat? = null
        var circles3250: Mat? = null
        var houghRoi3250: Mat? = null

        try {
            // Video recording is active only AFTER the accepted first FIL.
            onVideoFrame3250(image)
            // During 3D sweep the 100mm central circle is NO LONGER
            // an alignment target. The lateral circles + A4 pose own the
            // guide. Skip redundant central Hough and overlay updates.
            if(isPrecalSweepActive3250())return
            if(isJugoprexFirstStage3250()) {
                // Faithful test-jugoprex Hough pipeline on the same CameraX Y
                // pixels; only the sensor-to-preview mapping is delegated
                // to DNPxIA because its view aspect ratio is different.
                val observed3250=JugoprexFirstCaptureGuide3250.observe3250(image)
                val rawToSensor3250=Matrix()
                val w3250=image.width
                val h3250=image.height
                val validMatrix3250=image.imageInfo.sensorToBufferTransformMatrix
                    .invert(rawToSensor3250)
                overlay.post {
                    if(!isJugoprexFirstStage3250())return@post
                    val radius3250=referenceRadiusBuffer3250(w3250,h3250)
                    val target3250=if(validMatrix3250 && radius3250!=null)
                        mapBufferPointsToPreview3250(rawToSensor3250,
                            floatArrayOf(w3250*.5f,h3250*.5f,
                                w3250*.5f+radius3250,h3250*.5f))
                        else null
                    val circle3250=if(validMatrix3250 && observed3250!=null)
                        mapBufferPointsToPreview3250(rawToSensor3250,
                            floatArrayOf(observed3250.x3250,observed3250.y3250,
                                observed3250.x3250+observed3250.r3250,
                                observed3250.y3250))
                        else null
                    if(target3250==null||circle3250==null) {
                        overlay.clearDetectedCircle3250()
                        onReady3250(false)
                    } else {
                        val targetR3250=hypot(
                            (target3250[2]-target3250[0]).toDouble(),
                            (target3250[3]-target3250[1]).toDouble()).toFloat()
                        val circleR3250=hypot(
                            (circle3250[2]-circle3250[0]).toDouble(),
                            (circle3250[3]-circle3250[1]).toDouble()).toFloat()
                        overlay.setTargetCircleInView3250(
                            target3250[0],target3250[1],targetR3250)
                        val ready3250=overlay.setDetectedCircleInView3250(
                            circle3250[0],circle3250[1],circleR3250)
                        onReady3250(ready3250)
                    }
                }
                return
            }

            if (image.format != ImageFormat.YUV_420_888) {
                tracker3250.reset3250("UNSUPPORTED_FRAME")
                overlay.post {
                    overlay.clearDetectedCircle3250()
                    onReady3250(false)
                }
                return
            }

            val w3250 = image.width
            val h3250 = image.height
            // CameraX entrega frecuentemente YUV en coordenadas del SENSOR.
            // PreviewView rota la imagen; el overlay debe usar la misma orientacion.
            val rotation3250 = ((image.imageInfo.rotationDegrees % 360) + 360) % 360
            val orientedW3250 = if (rotation3250 == 90 || rotation3250 == 270) h3250 else w3250
            val orientedH3250 = if (rotation3250 == 90 || rotation3250 == 270) w3250 else h3250

            if (bufW3250 != orientedW3250 || bufH3250 != orientedH3250) {
                bufW3250 = orientedW3250
                bufH3250 = orientedH3250
                Log.d("Precal/StillBlend", "PRECAL_GUIDE_ORIENTATION3250 " +
                        "raw=${w3250}x${h3250} rotation=$rotation3250 " +
                        "oriented=${orientedW3250}x${orientedH3250}")
            }

            // Transformacion exacta ImageAnalysis(buffer) -> sensor -> PreviewView.
            // No confundir orientacion, recorte ni FIT_CENTER de Preview/Analysis.
            val bufferToSensor3250 = Matrix()
            if (!image.imageInfo.sensorToBufferTransformMatrix.invert(bufferToSensor3250)) {
                tracker3250.reset3250("INVALID_SENSOR_TRANSFORM")
                overlay.post {
                    overlay.clearTargetCircle3250()
                    onReady3250(false)
                }
                return
            }
            overlay.post {
                val mappedCorners3250 = mapBufferPointsToPreview3250(
                    bufferToSensor3250,
                    floatArrayOf(
                        0f, 0f, w3250.toFloat(), 0f,
                        w3250.toFloat(), h3250.toFloat(), 0f, h3250.toFloat()
                    )
                )
                if (mappedCorners3250 == null) {
                    overlay.clearTargetCircle3250()
                    onReady3250(false)
                } else {
                    val left3250 = mappedCorners3250.filterIndexed { i, _ -> i % 2 == 0 }.minOrNull()
                        ?.coerceAtLeast(0f) ?: 0f
                    val right3250 = mappedCorners3250.filterIndexed { i, _ -> i % 2 == 0 }.maxOrNull()
                        ?.coerceAtMost(previewView.width.toFloat()) ?: 0f
                    val top3250 = mappedCorners3250.filterIndexed { i, _ -> i % 2 == 1 }.minOrNull()
                        ?.coerceAtLeast(0f) ?: 0f
                    val bottom3250 = mappedCorners3250.filterIndexed { i, _ -> i % 2 == 1 }.maxOrNull()
                        ?.coerceAtMost(previewView.height.toFloat()) ?: 0f
                    val areaW3250 = right3250 - left3250
                    val areaH3250 = bottom3250 - top3250
                    if (areaW3250 > 10f && areaH3250 > 10f) {
                        // Radius comes from physical intrinsics, not an arbitrary
                        // A4-to-screen fit. The view determines position only.
                        val nominalRBuf3250=referenceRadiusBuffer3250(w3250,h3250)
                        if(nominalRBuf3250==null) {
                            search3250=null
                            overlay.clearTargetCircle3250()
                            onReady3250(false)
                            return@post
                        }
                        val projected3250=mapBufferPointsToPreview3250(bufferToSensor3250,
                            floatArrayOf(
                                w3250*.5f,h3250*.5f,
                                w3250*.5f+nominalRBuf3250,h3250*.5f,
                                w3250*.5f,h3250*.5f+nominalRBuf3250
                            ))
                        if(projected3250==null) {
                            search3250=null
                            overlay.clearTargetCircle3250()
                            onReady3250(false)
                            return@post
                        }
                        val rView3250=(hypot(projected3250[2]-projected3250[0],
                            projected3250[3]-projected3250[1])+
                            hypot(projected3250[4]-projected3250[0],
                            projected3250[5]-projected3250[1]))*.5f
                        val mmToView3250=rView3250/50f
                        val guideX3250 = (left3250 + right3250) * .5f
                        val guideY3250 = (top3250 + bottom3250) * .5f +
                            (TemplateGeometryRectifier3250.CIRCLE_CENTER_Y_MM.toFloat() - 165f) * mmToView3250
                        overlay.setTargetCircleInView3250(
                            guideX3250, guideY3250, 50f * mmToView3250)
                        val sensorToView3250=previewView.sensorToViewTransform
                        val viewToBuffer3250=Matrix()
                        val bufferToView3250=Matrix(bufferToSensor3250)
                        if(sensorToView3250!=null)bufferToView3250.postConcat(sensorToView3250)
                        if(sensorToView3250!=null&&bufferToView3250.invert(viewToBuffer3250)) {
                            val points3250=floatArrayOf(guideX3250,guideY3250,
                                guideX3250+50f*mmToView3250,guideY3250,
                                guideX3250,guideY3250+50f*mmToView3250)
                            viewToBuffer3250.mapPoints(points3250)
                            val radius3250=(hypot(points3250[2]-points3250[0],points3250[3]-points3250[1])+
                                hypot(points3250[4]-points3250[0],points3250[5]-points3250[1]))*.5f
                            search3250=Search3250(LiveGuideCircleChoice3250.Circle3250(points3250[0],points3250[1],radius3250),
                                w3250,h3250,SystemClock.uptimeMillis())
                        }else search3250=null
                    } else {
                        overlay.clearTargetCircle3250()
                        onReady3250(false)
                    }
                }
            }

            val search=search3250?.takeIf {it.w==w3250&&it.h==h3250&&SystemClock.uptimeMillis()-it.at<=1500L}
            if(search==null) {
                tracker3250.reset3250("NO_CURRENT_SEARCH_PRIOR")
                overlay.post {overlay.clearDetectedCircle3250();onReady3250(false)}
                return
            }
            matGray3250 = image.toGrayMat()

            if (matGray3250.empty()) {
                tracker3250.reset3250("EMPTY_GRAY_FRAME")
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
                matGray3250.copyTo(work3250)
            }

            if(!com.dg.precaldnp.vision.PrecalPaper3250.guide(work3250)){
                tracker3250.reset3250("FOUR_SHEET_MARKERS_REQUIRED")
                overlay.post {overlay.clearDetectedCircle3250();onReady3250(false)}
                return
            }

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

            // Search ONLY around the printed 100 mm circle's expected field.
            // Running Hough over the complete A4 + frame/bridge finds unrelated
            // arcs and produces hundreds of rejected candidates (Nov 4 log).
            // The ROI is an acceleration/prior, NEVER a substitute for the
            // high-resolution geometric calibration of the captured JPEG.
            val expectedWorkRadius3250 = search.circle.radius3250 * scale3250
            val minR3250 = max(2,
                (LiveGuideCircleChoice3250.MIN_RADIUS_RATIO3250 * expectedWorkRadius3250).toInt())
            val maxR3250 = max(minR3250 + 1,
                (LiveGuideCircleChoice3250.MAX_RADIUS_RATIO3250 * expectedWorkRadius3250).toInt())
            val roiHalf3250 = max(64, (expectedWorkRadius3250 * 2.5f).toInt())
            val xc3250 = (search.circle.x3250 * scale3250).toInt()
            val yc3250 = (search.circle.y3250 * scale3250).toInt()
            val roiLeft3250 = (xc3250 - roiHalf3250).coerceIn(0, work3250.cols() - 1)
            val roiTop3250 = (yc3250 - roiHalf3250).coerceIn(0, work3250.rows() - 1)
            val roiRight3250 = (xc3250 + roiHalf3250).coerceIn(
                roiLeft3250 + 1, work3250.cols())
            val roiBottom3250 = (yc3250 + roiHalf3250).coerceIn(
                roiTop3250 + 1, work3250.rows())
            houghRoi3250 = work3250.submat(org.opencv.core.Rect(
                roiLeft3250, roiTop3250,
                roiRight3250 - roiLeft3250, roiBottom3250 - roiTop3250
            ))

            circles3250 = Mat()
            Imgproc.HoughCircles(
                houghRoi3250,
                circles3250,
                Imgproc.HOUGH_GRADIENT,
                1.2,
                max(12.0, expectedWorkRadius3250 * .45),
                160.0,
                28.0,
                minR3250,
                maxR3250
            )

            if (circles3250.empty()) {
                tracker3250.reset3250("HOUGH_NO_CIRCLES")
                overlay.post {
                    overlay.clearDetectedCircle3250()
                    onReady3250(false)
                }
                return
            }

            val candidates3250=(0 until circles3250.cols()).mapNotNull { index3250 ->
                circles3250.get(0,index3250)?.takeIf {it.size>=3}?.let {
                    LiveGuideCircleChoice3250.Circle3250(
                        ((it[0] + roiLeft3250) / scale3250).toFloat(),
                        ((it[1] + roiTop3250) / scale3250).toFloat(),
                        (it[2] / scale3250).toFloat()
                    )
                }
            }
            val chosen3250=tracker3250.track3250(
                candidates3250,search.circle,w3250,h3250,SystemClock.uptimeMillis()
            )
            if (chosen3250 == null) {
                rejectionLogCounter3250++
                if (rejectionLogCounter3250 % 15 == 0 ||
                    tracker3250.state3250 == "JUMP_REJECTED_REACQUIRE") {
                    val nearest3250 = candidates3250.minByOrNull { it3250 ->
                        hypot(it3250.x3250 - search.circle.x3250,
                            it3250.y3250 - search.circle.y3250)
                    }
                    val distanceR3250 = nearest3250?.let { it3250 ->
                        hypot(it3250.x3250 - search.circle.x3250,
                            it3250.y3250 - search.circle.y3250) / search.circle.radius3250
                    }
                    val radiusRatio3250 = nearest3250?.radius3250
                        ?.div(search.circle.radius3250)
                    Log.d("Precal/StillBlend", "LIVE_GUIDE_TRACK3250 state=${tracker3250.state3250} " +
                        "consistentFrames=${tracker3250.consistentFrames3250} " +
                        "candidates=${candidates3250.size} accepted=false " +
                        "expectedR=${search.circle.radius3250} " +
                        "nearestCenterR=$distanceR3250 nearestRadiusRatio=$radiusRatio3250 " +
                        "roi=${roiRight3250-roiLeft3250}x${roiBottom3250-roiTop3250}")
                }
            } else {
                rejectionLogCounter3250 = 0
            }
            val circle3250=chosen3250?.let {doubleArrayOf(it.x3250*scale3250,it.y3250*scale3250,it.radius3250*scale3250)}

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

            // Limit the 2 per-frame format-heavy diagnostics from the original
            // path. Readiness transitions and every reacquisition remain logged.
            val sampledGuideLog3250=tracker3250.consistentFrames3250==3 ||
                tracker3250.consistentFrames3250%20==0
            if(sampledGuideLog3250) Log.d(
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
                        ) +
                        " state=${tracker3250.state3250} " +
                        "consistentFrames=${tracker3250.consistentFrames3250} " +
                        "estimatedWorkingDistanceMm=${TARGET_CAPTURE_DISTANCE_MM3250*search.circle.radius3250/rBuf3250} " +
                        "distanceSource=INTRINSICS_AND_HOUGH_APPROX"
            )

            overlay.post {
                val pts3250 = mapBufferPointsToPreview3250(
                    bufferToSensor3250,
                    floatArrayOf(
                        cxBuf3250, cyBuf3250,
                        cxBuf3250 + rBuf3250, cyBuf3250,
                        cxBuf3250, cyBuf3250 + rBuf3250
                    )
                )
                if (pts3250 == null) {
                    overlay.clearDetectedCircle3250()
                    onReady3250(false)
                } else {
                    val mappedCx3250 = pts3250[0]
                    val mappedCy3250 = pts3250[1]
                    val rx3250 = hypot(
                        (pts3250[2] - mappedCx3250).toDouble(),
                        (pts3250[3] - mappedCy3250).toDouble()
                    ).toFloat()
                    val ry3250 = hypot(
                        (pts3250[4] - mappedCx3250).toDouble(),
                        (pts3250[5] - mappedCy3250).toDouble()
                    ).toFloat()
                    val radiusView3250 = (rx3250 + ry3250) * .5f
                    val ready3250 = overlay.setDetectedCircleInView3250(
                        mappedCx3250, mappedCy3250, radiusView3250
                    )
                    if(sampledGuideLog3250) Log.d("Precal/StillBlend", "PRECAL_GUIDE_SENSOR_TO_VIEW3250 " +
                        "analysis=${w3250}x${h3250} rotation=$rotation3250 " +
                        "buffer=(${cxBuf3250},${cyBuf3250}) " +
                        "view=(${mappedCx3250},${mappedCy3250}) " +
                        "radiusView=$radiusView3250 transform=CAMERAX_SENSOR authority=ADVISORY")
                    onReady3250(ready3250)
                }
            }

        } catch (t3250: Throwable) {
            tracker3250.reset3250("ANALYZER_EXCEPTION")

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
            houghRoi3250?.release()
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


