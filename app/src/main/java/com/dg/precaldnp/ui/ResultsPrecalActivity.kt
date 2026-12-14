package com.dg.precaldnp.ui

import android.content.Intent
import android.graphics.PointF
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.dg.precaldnp.analytics.PrecalAnalytics3250
import com.dg.precaldnp.monetization.PrecalTrialUsage3250
import android.os.Environment
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.dg.precaldnp.R
import com.dg.precaldnp.io.OutlineToFil
import com.dg.precaldnp.model.PhotoProjectionGeometry3250
import com.dg.precaldnp.model.PrecalMetrics
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.vision.FilCurveProfile3250
import com.dg.precaldnp.vision.FilPhotoGeometry3250
import com.dg.precaldnp.vision.FilReconstruction3250
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

class ResultsPrecalActivity : ComponentActivity() {

    companion object {
        const val EXTRA_SHAPE_TRACE = "extra_shape_trace"
        const val EXTRA_PRECAL_METRICS = "extra_precal_metrics"
        const val EXTRA_VIDEO3D_PRECAL_RESULT_TOKEN_3250 =
            "extra_video3d_precal_result_token_3250"
        private const val ROTATION_SLIDER_HALF_RANGE_DEG = 45

        private const val STATE_LAST_PNG = "state_last_png"
        private const val STATE_LAST_FIL = "state_last_fil"
        private const val STATE_CURVE_PROFILE_3250 = "state_curve_profile_3250"
        private const val TAG = "ResultsPrecalActivity"
        private const val STATE_CAPTURED_LENS_SIDE_3250 = "state_captured_lens_side_3250"
        const val EXTRA_PHOTO_PROJECTION_GEOMETRY_3250 = "extra_photo_projection_geometry_3250"
    }

    // UI
    private lateinit var ivPhoto: ImageView
    private lateinit var traceView: PrecalLineView
    private lateinit var tvStatus: TextView
    private lateinit var etOrder: EditText
    private lateinit var btnSave: Button
    private lateinit var btnShare: Button
    private lateinit var btnBack: Button
    private lateinit var compareView: CompareLineView
    private lateinit var seekRotate: SeekBar
    private lateinit var btnDnp: Button
    private lateinit var cardCurveNormal3250: View
    private lateinit var cardCurveWrap3250: View
    private lateinit var tvCurveNormalTitle3250: TextView
    private lateinit var tvCurveNormalSubtitle3250: TextView
    private lateinit var tvCurveWrapTitle3250: TextView
    private lateinit var tvCurveWrapSubtitle3250: TextView
    private lateinit var rgCapturedLensSide3250: RadioGroup
    private lateinit var rbCapturedLensOd3250: RadioButton
    private lateinit var rbCapturedLensOi3250: RadioButton
    private lateinit var tvEstimatedCurve3250: TextView
    private lateinit var tvRotateValue: TextView
    private lateinit var tvPrecalPanoramic3250: TextView
    private var precalPanoramicToken3250:String?=null
    private var panoramicPoll3250:Runnable?=null

    // Estado
    private var lastPngUri: Uri? = null
    private var lastFilUri: Uri? = null
    private var shapeTrace: ShapeTraceResult? = null
    private var metricsCountedThisScreen3250 = false
    private var precalMetrics: PrecalMetrics? = null
    private var photoProjectionGeometry3250: PhotoProjectionGeometry3250? = null
    private var frontalPrior3250: com.dg.precaldnp.model.PrecalFrontalPrior3250? = null
    private var selectedCurveProfile3250: FilCurveProfile3250 = FilCurveProfile3250.BASE4_DEFAULT
    private var curveCorrection3250: CurveCorrection3250? = null
    private var capturedLensSide3250 = CapturedLensSide3250.OD
    // Geometría para preview / FIL
    private var simpleGeo: SimpleGeo? = null

    // Ángulo actual del slider (°). Afecta preview y exportación.
    private var currentRotationDeg: Float = 0f


    private data class CurveCorrection3250(
        val estimatedBase3250: Double,
        val uiBase3250: Int,
        val correctionXMm3250: Double,
        val correctionYMm3250: Double
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_results_precal)
        frontalPrior3250 = if (Build.VERSION.SDK_INT >= 33) {
            intent.getSerializableExtra(com.dg.precaldnp.model.PrecalFrontalPrior3250.EXTRA_3250,
                com.dg.precaldnp.model.PrecalFrontalPrior3250::class.java)
        } else {
            @Suppress("DEPRECATION")
            (intent.getSerializableExtra(com.dg.precaldnp.model.PrecalFrontalPrior3250.EXTRA_3250)
                    as? com.dg.precaldnp.model.PrecalFrontalPrior3250)
        }
        UiInsets3250.applySystemBarsPadding3250(
            findViewById(R.id.rootResultsPrecal), applyIme3250 = true
        )

        ivPhoto      = findViewById(R.id.ivPhoto)
        traceView    = findViewById(R.id.traceView)
        tvStatus     = findViewById(R.id.tvMetrics)
        tvPrecalPanoramic3250=findViewById(R.id.tvPrecalPanoramic3250)
        precalPanoramicToken3250=intent.getStringExtra(
            EXTRA_VIDEO3D_PRECAL_RESULT_TOKEN_3250)
        tvPrecalPanoramic3250.visibility=View.VISIBLE
        tvPrecalPanoramic3250.text=if(precalPanoramicToken3250!=null)
            "Áng panorámico Z: calculando…"
        else "Áng panorámico Z: no disponible"
        if(precalPanoramicToken3250==null)
            Log.w(TAG,"VIDEO3D_PRECAL_RESULTS3250 missing_capture_token fallback=false")
        etOrder      = findViewById(R.id.etOrderNumber)
        btnSave      = findViewById(R.id.btnSaveFil)
        btnShare     = findViewById(R.id.btnShareFil)
        btnBack      = findViewById(R.id.btnMenu)
        compareView  = findViewById(R.id.compareView)
        seekRotate   = findViewById(R.id.seekRotate)
        tvRotateValue = findViewById(R.id.tvRotateValue)
        btnDnp = findViewById(R.id.btnDnp)
        if(frontalPrior3250?.fullPhotoGeometry3250?.valid3250!=true) {
            btnDnp.text=getString(R.string.results_precal_face_front_missing)
            Log.w(TAG,"PRECAL_FIL_RESULT3250 filAvailable=true faceAvailable=false " +
                "reason=MISSING_VALID_FRONT_CAPTURE frontFallback=false")
        }
        cardCurveNormal3250 = findViewById(R.id.cardCurveNormal3250)
        cardCurveWrap3250 = findViewById(R.id.cardCurveWrap3250)
        tvCurveNormalTitle3250 = findViewById(R.id.tvCurveNormalTitle3250)
        tvCurveNormalSubtitle3250 = findViewById(R.id.tvCurveNormalSubtitle3250)
        tvCurveWrapTitle3250 = findViewById(R.id.tvCurveWrapTitle3250)
        tvCurveWrapSubtitle3250 = findViewById(R.id.tvCurveWrapSubtitle3250)
        rgCapturedLensSide3250 = findViewById(R.id.rgCapturedLensSide3250)
        rbCapturedLensOd3250 = findViewById(R.id.rbCapturedLensOd3250)
        rbCapturedLensOi3250 = findViewById(R.id.rbCapturedLensOi3250)
        tvEstimatedCurve3250 = findViewById(R.id.tvEstimatedCurve3250)
        if (savedInstanceState != null) {
            lastPngUri = savedInstanceState.getString(STATE_LAST_PNG)?.toUri()
            lastFilUri = savedInstanceState.getString(STATE_LAST_FIL)?.toUri()
            selectedCurveProfile3250 = savedInstanceState.getString(STATE_CURVE_PROFILE_3250)
                ?.let { runCatching { FilCurveProfile3250.valueOf(it) }.getOrNull() }
                ?: FilCurveProfile3250.BASE4_DEFAULT
            capturedLensSide3250 = savedInstanceState
                .getString(STATE_CAPTURED_LENS_SIDE_3250)
                ?.let { raw3250 -> runCatching { CapturedLensSide3250.valueOf(raw3250)
                }.getOrNull()
                }
                ?: CapturedLensSide3250.OD
        }

        updateCurveProfileCards3250()
        syncCapturedLensSelector3250()

        // ShapeTrace para preview visual
        shapeTrace = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_SHAPE_TRACE, ShapeTraceResult::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_SHAPE_TRACE)
        }

        // PrecalMetrics para cocinar el FIL real (si llegó)
        @Suppress("DEPRECATION")
        precalMetrics = intent.getParcelableExtra(EXTRA_PRECAL_METRICS)
        photoProjectionGeometry3250 =
            if (Build.VERSION.SDK_INT >= 33) {
                intent.getSerializableExtra(
                    EXTRA_PHOTO_PROJECTION_GEOMETRY_3250,
                    PhotoProjectionGeometry3250::class.java
                )
            } else {
                @Suppress("DEPRECATION")
                intent.getSerializableExtra(
                    EXTRA_PHOTO_PROJECTION_GEOMETRY_3250
                ) as? PhotoProjectionGeometry3250
            }
        Log.d(
            TAG,
            "PHOTO_PROJECTION_INPUT3250 " +
                    "present=${photoProjectionGeometry3250 != null} " +
                    "valid=${photoProjectionGeometry3250?.valid3250} " +
                    "camera=${photoProjectionGeometry3250?.cameraId3250} " +
                    "sensor=${photoProjectionGeometry3250?.sensorWidthPx3250}x" +
                    "${photoProjectionGeometry3250?.sensorHeightPx3250} " +
                    "decoded=${photoProjectionGeometry3250?.decodedWidthPx3250}x" +
                    "${photoProjectionGeometry3250?.decodedHeightPx3250} " +
                    "rot=${photoProjectionGeometry3250?.captureRotationDeg3250} " +
                    "fx=${photoProjectionGeometry3250?.fxPx3250} " +
                    "fy=${photoProjectionGeometry3250?.fyPx3250}"
        )
        val st = shapeTrace
        if (st == null) {
            Toast.makeText(this, getString(R.string.results_toast_missing_trace), Toast.LENGTH_LONG).show()
            tvStatus.setText(R.string.results_precal_status_missing)
            disableActions()
        } else {
            // Solo la presentación se pospone un frame para mostrar el panel.
            // Los cálculos y su orden interno permanecen exactamente iguales.
            val thinking3250 = findViewById<View>(R.id.panelThinking)
            MascotWaitingUi3250.chooseForWaiting3250(
                findViewById(R.id.mascotThinking3250)
            )
            thinking3250.visibility = View.VISIBLE
            btnDnp.isEnabled = false
            disableActions()
            thinking3250.postDelayed({
                if (!isFinishing && !isDestroyed) {
                    try {
                        bindPreview(st)
                        tvStatus.setText(R.string.results_precal_status_ok)
                        disableActions()
                        btnDnp.isEnabled = false // Requiere compensacion Z valida.

                        // 1) Geometría base, sin cambiar su autoridad.
                        simpleGeo = precalMetrics?.let { metrics ->
                            try { buildSimpleGeoFromPrecalMetrics(metrics) } catch (_: Throwable) { computeSimpleGeo(st) }
                        } ?: computeSimpleGeo(st)

                        // 2) Preview 2D original, sin alterar datos.
                        buildPreviewCompare()

                        // 3) Métricas visibles derivadas del mismo R.
                        updateMetricsUI()
                        PrecalAnalytics3250.track3250(this, "precal_resultado_visible", "precal", "ok")
                        // 4) Auditoría física original BASE 4 / BASE 8.
                        runPhysicalPhotoProjectionAudit3250()
                    } finally {
                        thinking3250.visibility = View.GONE
                    }
                }
            }, 32L)
        }

        etOrder.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val orderNum = s?.toString()?.trim().orEmpty()
                val ok = orderNum.matches(Regex("^[0-9]+$"))
                btnSave.isEnabled = ok
                btnShare.isEnabled = ok
            }

        })


        // Rotación del FIL en el preview; HBOX/VBOX cambian con el eje; FED/calibre no.
        seekRotate.max = ROTATION_SLIDER_HALF_RANGE_DEG * 2
        seekRotate.progress = ROTATION_SLIDER_HALF_RANGE_DEG
        tvRotateValue.text = String.format(Locale.US, "%+d°", 0)
        seekRotate.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                currentRotationDeg = (progress - ROTATION_SLIDER_HALF_RANGE_DEG).toFloat()
                tvRotateValue.text =
                    String.format(Locale.US, "%+d°", currentRotationDeg.toInt())
                if (fromUser) lastFilUri = null
                compareView.setRotationDegrees(currentRotationDeg)
                updateMetricsUI()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        cardCurveNormal3250.setOnClickListener {
            selectCurveProfile3250(FilCurveProfile3250.BASE4_DEFAULT)
        }
        cardCurveWrap3250.setOnClickListener {
            selectCurveProfile3250(FilCurveProfile3250.BASE8_WRAP)
        }

        btnSave.setOnClickListener {
            val stLocal = shapeTrace ?: return@setOnClickListener
            val orderNum = etOrder.text.toString().trim()
            if (!orderNum.matches(Regex("^[0-9]+$"))) {
                Toast.makeText(this, getString(R.string.results_toast_invalid_order), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            PrecalAnalytics3250.event3250(this, "precal_guardar_intento")
            val uri = saveFilToDocuments(orderNum, stLocal)
            if (uri != null) {
                PrecalAnalytics3250.track3250(this, "precal_fil_guardado", "precal", "ok", "fil")
                lastFilUri = uri
                Toast.makeText(this, getString(R.string.results_toast_saved_ok), Toast.LENGTH_LONG).show()
            } else {
                PrecalAnalytics3250.track3250(this, "precal_fil_guardado", "precal", "fallo", "fil")
                Toast.makeText(this, getString(R.string.results_toast_saved_error), Toast.LENGTH_LONG).show()
            }
        }

        btnShare.setOnClickListener {
            val stLocal = shapeTrace ?: return@setOnClickListener
            val orderNum = etOrder.text.toString().trim()
            if (!orderNum.matches(Regex("^[0-9]+$"))) {
                Toast.makeText(this, getString(R.string.results_toast_invalid_order), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            PrecalAnalytics3250.event3250(this, "precal_compartir_intento")
            shareFil(orderNum, stLocal)
        }

        findViewById<Button>(R.id.btnExportPrecalTraining3250).setOnClickListener {
            val prior3250 = frontalPrior3250
            if (prior3250 == null) {
                Toast.makeText(this, "No hay binarios Precal disponibles. Repetir Precal.", Toast.LENGTH_LONG).show()
            } else {
                try {
                    PrecalTrainingBinaryExport3250.share3250(this, prior3250)
                    Log.i(TAG, "PRECAL_TRAINING_EXPORT3250 chooser_opened=true source=EXISTING_BINARIES autoUpload=false")
                } catch (t3250: Exception) {
                    Log.e(TAG, "PRECAL_TRAINING_EXPORT3250 failed=true", t3250)
                    Toast.makeText(this, "No se pudo preparar el ZIP de binarios: ${t3250.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

        btnBack.setOnClickListener { confirmDiscardAndGoToWelcome3250() }
        onBackPressedDispatcher.addCallback(this) { confirmDiscardAndGoToWelcome3250() }
        btnDnp.setOnClickListener {
            PrecalAnalytics3250.event3250(this, "face_iniciar_intento")
            val stLocal = shapeTrace
            if (stLocal == null) {
                Toast.makeText(
                    this,
                    getString(R.string.results_toast_missing_trace),
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            val orderNum = etOrder.text.toString().trim()
            if (!orderNum.matches(Regex("^[0-9]+$"))) {
                Toast.makeText(
                    this,
                    getString(R.string.results_toast_enter_valid_order_before_dnp),
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            val flatDnpFilUri3250 = saveFlatDnpFilToCache3250(orderNum3250 = orderNum)
            // FACE uses ONLY the FLAT optical FIL. Photographic Y
            // remains an independent display-only guide for manual BOX.
            if (flatDnpFilUri3250 == null) {
                Log.e(TAG, "PRECAL_FACE_FIL3250 valid=false no_compensated_fil fallback=false")
                Toast.makeText(this, getString(R.string.results_precal_face_compensation_missing), Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            // A/B/diagonal displayed by Precal are the authority for Results.
            // They must not be re-derived in Face from a resampled FIL contour.
            val precalFinalTrace3250 = currentFlatFilTrace3250(
                effectiveCapturedRotationDeg3250()
            )
            if(precalFinalTrace3250==null ||
                !precalFinalTrace3250.hboxMm.isFinite() ||
                !precalFinalTrace3250.vboxMm.isFinite() ||
                !precalFinalTrace3250.fedMm.isFinite() ||
                precalFinalTrace3250.hboxMm<=0.0 ||
                precalFinalTrace3250.vboxMm<=0.0 ||
                precalFinalTrace3250.fedMm<=0.0) {
                Log.e(TAG,"PRECAL_RESULTS_DIMENSIONS3250 invalid=true fallback=false")
                Toast.makeText(this,getString(R.string.results_precal_dimensions_missing),Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            // Experimental FACE matching reference, independent from the official
            // rotated FIL that Results and OMA retain unchanged.
            val rawMatchTrace3250 = currentFlatFilTrace3250(0f)
            val rawMatchPhotoDeltaY3250 = curveCorrection3250?.correctionYMm3250?.toFloat()
            if (rawMatchTrace3250 == null ||
                !rawMatchTrace3250.hboxMm.isFinite() ||
                !rawMatchTrace3250.vboxMm.isFinite() ||
                rawMatchTrace3250.hboxMm <= 0.0 ||
                rawMatchTrace3250.vboxMm <= 0.0 ||
                rawMatchPhotoDeltaY3250 == null ||
                !rawMatchPhotoDeltaY3250.isFinite()) {
                Log.e(TAG, "WORKMATCH_RAW_BOX_INPUT3250 valid=false reason=RAW_OR_PHOTO_Y_GUIDE_MISSING fallback=false")
                Toast.makeText(this, getString(R.string.results_precal_face_compensation_missing), Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            Log.i(TAG, "WORKMATCH_RAW_BOX_INPUT3250 rawH=${rawMatchTrace3250.hboxMm} " +
                "rawV=${rawMatchTrace3250.vboxMm} photoDeltaY=$rawMatchPhotoDeltaY3250 " +
                "source=PRECAL_METRICS_RAW matchingUncompensated=true " +
                "photoDeltaYForManualBoxOnly=true bridgeAddedToHbox=false " +
                "officialFilUnchanged=true")
            val intent = Intent(this, DnpFaceCaptureActivity::class.java).apply {
                putExtra("PRECAL_OFFICIAL_A_MM3250",precalFinalTrace3250.hboxMm)
                putExtra("PRECAL_OFFICIAL_B_MM3250",precalFinalTrace3250.vboxMm)
                putExtra("PRECAL_OFFICIAL_DIAG_MM3250",precalFinalTrace3250.fedMm)
                putExtra("PRECAL_OFFICIAL_CIRC_MM3250",precalFinalTrace3250.circMm)
                putExtra(DnpFaceCaptureActivity.EXTRA_SHAPE_TRACE, stLocal)
                val height3250 = currentVisualFilPtsMm3250()?.let { pts3250 ->
                    pts3250.maxOf { p3250 -> p3250.y } - pts3250.minOf { p3250 -> p3250.y }
                }
                val corrY3250 = curveCorrection3250?.correctionYMm3250?.toFloat() ?: 0f
                val filScaleY3250 = if (height3250 != null && height3250 > 0f)
                    (height3250 + corrY3250) / height3250 else 1f
                putExtra(com.dg.precaldnp.model.PrecalFrontalPrior3250.EXTRA_3250,
                    frontalPrior3250?.copy(
                        filScaleY3250 = filScaleY3250,
                        workmatchRawHboxMm3250 = rawMatchTrace3250.hboxMm.toFloat(),
                        workmatchRawVboxMm3250 = rawMatchTrace3250.vboxMm.toFloat(),
                        workmatchRawPhotoDeltaYMm3250 = rawMatchPhotoDeltaY3250,
                        workmatchPanoramaToken3250 = precalPanoramicToken3250
                    ))

                // FIL plano conservado exclusivamente para auditoria y radiales OMA.
                putExtra(
                    DnpFaceCaptureActivity.EXTRA_FIL_URI,
                    flatDnpFilUri3250
                )

                // No compensated FIL enters RGB matching or metrics.
                putExtra(
                    DnpFaceCaptureActivity.EXTRA_FINAL_FIL_URI_3250,
                    flatDnpFilUri3250
                )

                putExtra(DnpFaceCaptureActivity.EXTRA_ORDER_ID, orderNum)
                putExtra("EXTRA_FIL_EYESIZE_MM", precalFinalTrace3250.fedMm.toFloat())
                putExtra(DnpFaceCaptureActivity.EXTRA_FIL_CURVE_PROFILE_3250, selectedCurveProfile3250.name)
            }

            Log.d(
                "ResultsPrecal",
                "Lanzando DnpFaceCapture: source=FLAT_UNCOMPENSATED_FIL orderId=$orderNum st.src=${stLocal.srcWidth}x${stLocal.srcHeight}"
            )

            startActivity(intent)
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
        }
    }

    private fun confirmDiscardAndGoToWelcome3250() {
        AppDialog3250.show3250(
            this,
            title3250 = getString(R.string.results_discard_title),
            message3250 = getString(R.string.results_discard_message),
            positiveText3250 = getString(R.string.results_discard_confirm),
            negativeText3250 = getString(R.string.results_discard_keep),
            destructive3250 = true
        ) {
            goToWelcome3250()
            true
        }
    }

    private fun goToWelcome3250() {
        val intent = Intent(this, WelcomeActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        startActivity(intent)
        finish()
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_LAST_PNG, lastPngUri?.toString())
        outState.putString(STATE_LAST_FIL, lastFilUri?.toString())
        outState.putString(STATE_CURVE_PROFILE_3250, selectedCurveProfile3250.name)
        outState.putString(STATE_CAPTURED_LENS_SIDE_3250, capturedLensSide3250.name
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isChangingConfigurations) return
        lastPngUri?.let { uri ->
            if (uri.scheme == "file" && uri.path?.contains("precal_capture") == true) {
                runCatching { File(uri.path.orEmpty()).delete() }
            }
        }
    }

    private fun bindPreview(st: ShapeTraceResult) {
        st.imageUri?.let { uri ->
            ivPhoto.setImageURI(uri)
            lastPngUri = uri
        }
        traceView.setBufferSize(st.srcWidth, st.srcHeight)
        traceView.setTracePx(st.outlinePx, true)
    }

    private fun disableActions() {
        btnSave.isEnabled = false
        btnShare.isEnabled = false

    }
    private fun syncCapturedLensSelector3250() {

        rgCapturedLensSide3250.setOnCheckedChangeListener(null)

        rbCapturedLensOd3250.isChecked =
            capturedLensSide3250 == CapturedLensSide3250.OD

        rbCapturedLensOi3250.isChecked =
            capturedLensSide3250 == CapturedLensSide3250.OI

        rgCapturedLensSide3250.setOnCheckedChangeListener { _, checkedId3250 ->

            capturedLensSide3250 =
                if (checkedId3250 == R.id.rbCapturedLensOi3250) {
                    CapturedLensSide3250.OI
                } else {
                    CapturedLensSide3250.OD
                }

            lastFilUri = null

            buildPreviewCompare()
            updateMetricsUI()
        }
    }
    private fun effectiveCapturedRotationDeg3250(): Float {
        return if (capturedLensSide3250 == CapturedLensSide3250.OD) {
            currentRotationDeg
        } else {
            -currentRotationDeg
        }
    }

    private fun selectCurveProfile3250(profile3250: FilCurveProfile3250) {
        if (selectedCurveProfile3250 == profile3250) {
            updateCurveProfileCards3250()
            return
        }

        selectedCurveProfile3250 = profile3250
        lastFilUri = null
        curveCorrection3250 = null

        updateCurveProfileCards3250()

        // La corrección física depende de la BASE seleccionada.
        runPhysicalPhotoProjectionAudit3250()

        // Si no hubo geometría física válida, refrescamos sin corrección.
        if (curveCorrection3250 == null) {
            updateMetricsUI()
        }

        Log.d(
            TAG,
            "FIL_CURVE_PROFILE_UI3250 " +
                    "profile=$selectedCurveProfile3250 " +
                    "role=PHYSICAL_PROJECTION_UI"
        )
    }

    private fun updateCurveProfileCards3250() {
        val normalSelected3250 = selectedCurveProfile3250 == FilCurveProfile3250.BASE4_DEFAULT
        val wrapSelected3250 = selectedCurveProfile3250 == FilCurveProfile3250.BASE8_WRAP
        cardCurveNormal3250.isSelected = normalSelected3250
        cardCurveWrap3250.isSelected = wrapSelected3250

        val active3250 = ContextCompat.getColor(this, R.color.md_primary)
        val title3250 = ContextCompat.getColor(this, R.color.md_on_surface)
        val subtitle3250 = ContextCompat.getColor(this, R.color.md_on_surface_muted)
        tvCurveNormalTitle3250.setTextColor(if (normalSelected3250) active3250 else title3250)
        tvCurveNormalSubtitle3250.setTextColor(if (normalSelected3250) active3250 else subtitle3250)
        tvCurveWrapTitle3250.setTextColor(if (wrapSelected3250) active3250 else title3250)
        tvCurveWrapSubtitle3250.setTextColor(if (wrapSelected3250) active3250 else subtitle3250)
    }

    // ============================ Geometría simple / mm ============================

    private data class SimpleGeo(
        val radiiHundredths: IntArray, // R en centésimas de mm (800)
        val hboxMm: Float,
        val vboxMm: Float,
        val circMm: Float, // perímetro
        val fedMm: Float   // Calibre/FED: mayor suma de radios opuestos
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is SimpleGeo) return false
            if (!radiiHundredths.contentEquals(other.radiiHundredths)) return false
            if (hboxMm != other.hboxMm) return false
            if (vboxMm != other.vboxMm) return false
            if (circMm != other.circMm) return false
            if (fedMm != other.fedMm) return false
            return true
        }
        override fun hashCode(): Int {
            var result = radiiHundredths.contentHashCode()
            result = 31 * result + hboxMm.hashCode()
            result = 31 * result + vboxMm.hashCode()
            result = 31 * result + circMm.hashCode()
            result = 31 * result + fedMm.hashCode()
            return result
        }
    }

    private data class GeoFromR(
        val hboxMm: Float,
        val vboxMm: Float,
        val fedMm: Float // Calibre/FED: mayor suma de radios opuestos
    )

    private data class FinalFilTraceBuild3250(
        val trace3250: FilReconstruction3250.OmaTrace3250,
        val marker3250: String?,
        val alreadyCompensated3250: Boolean
    )

    private fun computeGeoFromRadiiHundredths(radiiHundredths: IntArray): GeoFromR {
        val n = radiiHundredths.size
        if (n == 0) return GeoFromR(0f, 0f, 0f)

        val twoPi = 2.0 * Math.PI
        val dTheta = twoPi / n

        var minX = 1e9
        var maxX = -1e9
        var minY = 1e9
        var maxY = -1e9
        var maxOppositeSum = 0.0

        for (i in 0 until n) {
            val rMm = radiiHundredths[i] / 100.0
            val a = dTheta * i
            val x = -rMm * cos(a)
            val y =  rMm * sin(a)
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }

        val half = n / 2
        for (i in 0 until half) {
            val opposite = (i + half) % n
            val sumMm = (radiiHundredths[i] + radiiHundredths[opposite]) / 100.0
            if (sumMm > maxOppositeSum) maxOppositeSum = sumMm
        }

        val hbox = (maxX - minX).toFloat()
        val vbox = (maxY - minY).toFloat()
        val fed  = maxOppositeSum.toFloat()

        return GeoFromR(hbox, vbox, fed)
    }

    /** Desde métricas: usa radiiMm → R centésimas y deriva geometría. */
    private fun buildSimpleGeoFromPrecalMetrics(metrics: PrecalMetrics): SimpleGeo? {
        val rm = metrics.radiiMm
        if (rm.isEmpty()) return null

        val R = IntArray(rm.size) { i -> (rm[i] * 100f).roundToInt() }
        val geo = computeGeoFromRadiiHundredths(R)

        // perímetro aproximado en mm (polígono polar uniforme)
        val n = R.size
        val twoPi = 2.0 * Math.PI
        val dTheta = twoPi / n
        var circ = 0.0
        var prevX = -(R[0] / 100.0) * cos(0.0)
        var prevY =  (R[0] / 100.0) * sin(0.0)
        for (i in 1..n) {
            val a = dTheta * (i % n)
            val rMm = R[i % n] / 100.0
            val x = -rMm * cos(a)
            val y =  rMm * sin(a)
            circ += hypot(x - prevX, y - prevY)
            prevX = x; prevY = y
        }

        return SimpleGeo(
            radiiHundredths = R,
            hboxMm = geo.hboxMm,
            vboxMm = geo.vboxMm,
            circMm = circ.toFloat(),
            fedMm  = geo.fedMm
        )
    }

    /** Fallback simple si no hay métricas: aproxima R desde el contorno (discreto). */
    private fun computeSimpleGeo(st: ShapeTraceResult): SimpleGeo {
        // Tomamos outlinePx y lo convertimos a mm respecto del centroide (y-up)
        val leftMm = outlinePxToMmCentered(st)
        // “R” aproximado: distancia radial sobre N=800 ángulos
        val N = 800
        val dTh = (2.0 * Math.PI) / N
        val R = IntArray(N)
        for (i in 0 until N) {
            val a = dTh * i
            val dirX = -cos(a)
            val dirY =  sin(a)
            // proyección máx en la dirección (dirX,dirY)
            var rMax = 0.0
            for (p in leftMm) {
                val r = p.x * dirX + p.y * dirY
                if (r > rMax) rMax = r
            }
            R[i] = (rMax * 100.0).roundToInt()
        }
        val geo = computeGeoFromRadiiHundredths(R)

        // perímetro aproximado desde la polilínea “mm” original
        var circ = 0.0
        for (i in 0 until leftMm.size) {
            val a = leftMm[i]
            val b = leftMm[(i + 1) % leftMm.size]
            circ += hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble())
        }

        return SimpleGeo(
            radiiHundredths = R,
            hboxMm = geo.hboxMm,
            vboxMm = geo.vboxMm,
            circMm = circ.toFloat(),
            fedMm  = geo.fedMm
        )
    }

    // ============================ Preview rojo vs azul ============================

    private fun buildPreviewCompare() {
        // El trazado VISIBLE siempre es el FIL plano de Precal.
        // La compensación Z no participa del dibujo.
        val finalTrace3250 =
            currentFlatFilTrace3250(
                rotationDeg3250 = 0f
            ) ?: return

        val capturedPtsMm3250 =
            FilReconstruction3250
                .reconstruct3250(
                    radiiMm =
                        DoubleArray(
                            finalTrace3250.radiiHundredths.size
                        ) { i3250 ->
                            finalTrace3250.radiiHundredths[i3250] / 100.0
                        },

                    angleHundredths =
                        finalTrace3250.angleHundredths
                )
                .ptsMm

        /*
         * Lente contralateral:
         * espejo X geométrico del MISMO FIL.
         *
         * x -> -x
         */
        val mirroredPtsMm3250 =
            capturedPtsMm3250.map { p3250 ->
                PointF(
                    -p3250.x,
                    p3250.y
                )
            }

        // Keep the captured lens on its selected side. The internal /
        // exported FIL remains canonical OD (handled by buildFilContent);
        // this selector only assigns the two DISPLAY contours correctly.
        val odPtsMm3250: List<PointF> =
            if (capturedLensSide3250 == CapturedLensSide3250.OD)
                capturedPtsMm3250 else mirroredPtsMm3250

        val oiPtsMm3250: List<PointF> =
            if (capturedLensSide3250 == CapturedLensSide3250.OI)
                capturedPtsMm3250 else mirroredPtsMm3250

        compareView.setLensTraces3250(
            odPtsMm3250 = odPtsMm3250,
            oiPtsMm3250 = oiPtsMm3250,
            capturedSide3250 = capturedLensSide3250
        )

        compareView.setRightReferenceLineMm(
            FilReconstruction3250.referenceDiameterLineMm3250(
                capturedPtsMm3250
            )
        )

        compareView.setRotationDegrees(
            currentRotationDeg
        )
    }
    private fun outlinePxToMmCentered(st: ShapeTraceResult): List<PointF> {
        val ptsPx = st.outlinePx
        if (ptsPx.isEmpty()) return emptyList()
        // Centroide en px
        var sx = 0f; var sy = 0f
        for (p in ptsPx) { sx += p.x; sy += p.y }
        val cx = sx / ptsPx.size
        val cy = sy / ptsPx.size

        val ppm = st.pxPerMm
        if (ppm <= 0f) return ptsPx // fallback: sin escala

        // A mm con origen en el centroide y eje Y hacia arriba
        return ptsPx.map { p ->
            val dx = (p.x - cx) / ppm
            val dy = (p.y - cy) / ppm
            PointF(dx, -dy)
        }
    }

    private fun rToPolylineMm(R: IntArray): List<PointF> {
        val n = R.size
        if (n == 0) return emptyList()
        val dTh = (2.0 * Math.PI) / n
        val out = ArrayList<PointF>(n + 1)
        for (i in 0 until n) {
            val mm = R[i] / 100.0
            val a  = dTh * i
            // convenio consistente con visor/FIL: x=-r cos, y=+r sin
            out.add(PointF((mm * cos(a)).toFloat(), (mm * sin(a)).toFloat()))
        }
        out.add(out.first())
        return out
    }

    // ============================ Métricas UI (derivadas de R) ============================

    /**
     * Video3D works after Results has opened. Poll only the matching capture
     * token, never use the previous burst's angle as a fallback.
     */
    private fun refreshPanoramic3250():Boolean {
        val token3250=precalPanoramicToken3250?:return true
        val raw3250=getSharedPreferences(
            Video3dControlledWindow3250.PRECAL_RESULTS_PREFS3250,MODE_PRIVATE)
            .getString(Video3dControlledWindow3250.PRECAL_RESULTS_KEY_PREFIX3250+
                token3250,null)?:return false
        try {
            val audit3250=org.json.JSONObject(raw3250)
            // The new experiment has its own model, including explicit failure.
            // Never substitute the previous cloud estimate for a missing section.
            if(audit3250.has("panoramaFrame00")){
                tvPrecalPanoramic3250.text=PrecalPanorama003250.describe(
                    audit3250.optJSONObject("panoramaFrame00"))
                return true
            }
            val panorama3250=audit3250.optJSONObject("precalExperimentalPanorama")
                ?:audit3250.optJSONObject("panoramicBridgeApex")
            // Read only the active Video3D result from this capture.
            // The published field is meanAngleDeg, not the nested audit's
            // meanApparentAngleDeg. Never substitute an older angle.
            val angle3250=if(panorama3250?.optBoolean("angleCalculated",false)==true)
                panorama3250.optDouble("meanAngleDeg",Double.NaN)
                else Double.NaN
            val geometry=panorama3250?.optJSONObject("perEyeDepthQualified")
            val lower=geometry?.optJSONObject("lowerRimDepthAudit")
            fun value(v:Double,unit:String=" mm"):String =
                if(v.isFinite())String.format(Locale.US,"%.2f%s",v,unit) else "—"
            fun z(g:org.json.JSONObject?):Double=g?.optDouble("medianZmm",Double.NaN)?:Double.NaN
            fun angle(side:String):Double=geometry?.optDouble(side+"ApparentAngleDeg",Double.NaN)?:Double.NaN
            fun group(name:String)=geometry?.optJSONObject(name)
            val rows=ArrayList<String>()
            val leftAngle=angle("left");val rightAngle=angle("right")
            val candidate=geometry?.optDouble("meanApparentAngleDeg",Double.NaN)?:Double.NaN
            val displayAngle=if(angle3250.isFinite())angle3250 else candidate
            rows.add("Ángulo panorámico Z: "+value(displayAngle,"°"))
            if(displayAngle.isFinite()&&!angle3250.isFinite())rows.add("Experimental · control pendiente")
            else if(displayAngle.isFinite())rows.add("Experimental · controles superados")
            else rows.add("Sin estimación bilateral en esta captura")
            if(leftAngle.isFinite()||rightAngle.isFinite())
                rows.add("Ángulo I / D: "+value(leftAngle,"°")+" / "+value(rightAngle,"°"))
            val lateral=geometry?.optJSONObject("lateralPaperReferenceAudit")
            val tilt=lateral?.optDouble("crossTiltDeg",Double.NaN)?:Double.NaN
            val corrected=lateral?.optDouble("correctedMeanAngleDeg",Double.NaN)?:Double.NaN
            val correctedL=lateral?.optDouble("correctedLeftAngleDeg",Double.NaN)?:Double.NaN
            val correctedR=lateral?.optDouble("correctedRightAngleDeg",Double.NaN)?:Double.NaN
            if(tilt.isFinite()){
                rows.add("Inclinación lateral cruces: "+value(tilt,"°"))
                if(corrected.isFinite())
                    rows.add("Panorámico corregido XZ: "+value(corrected,"°")+" (exp.)")
                if(correctedL.isFinite()||correctedR.isFinite())
                    rows.add("Corregido I / D: "+value(correctedL,"°")+" / "+value(correctedR,"°"))
                rows.add("Corrección lateral solo comparativa")
            }
            val bridge=z(group("bridgeCentral"))
            val nasalL=z(group("bridgeLeftNasal"));val nasalR=z(group("bridgeRightNasal"))
            if(bridge.isFinite())rows.add("Z puente: "+value(bridge))
            if(nasalL.isFinite()||nasalR.isFinite())
                rows.add("Z nasal I / D: "+value(nasalL)+" / "+value(nasalR))
            fun temporal(side:String):String{
                val selected=group(side+"Temporal")
                if(z(selected).isFinite())return value(z(selected))
                val observed=group(side+"TemporalDensestBeforeZGate")
                return if(z(observed).isFinite())value(z(observed))+"*" else "—"
            }
            val tl=temporal("left");val tr=temporal("right")
            if(tl!="—"||tr!="—")rows.add("Z temporal I / D: "+tl+" / "+tr)
            fun inferior(side:String):String{
                val g=lower?.optJSONObject(side)
                val validated=g?.optDouble("minimumCoherentAbsZmm",Double.NaN)?:Double.NaN
                if(validated.isFinite())return value(validated)
                val raw=z(g?.optJSONObject("minimumCoherentGroup"))
                return if(raw.isFinite())value(kotlin.math.abs(raw))+"*" else "—"
            }
            val il=inferior("imageLeft");val ir=inferior("imageRight")
            if(il!="—"||ir!="—")rows.add("|Z| inferior I / D: "+il+" / "+ir)
            if(listOf(tl,tr,il,ir).any{it.endsWith("*")})rows.add("* Observado; control pendiente")
            if(geometry==null)rows.add("Sin evidencia XYZ disponible")
            else if(!angle3250.isFinite()){
                val paper=geometry.optBoolean("paperCrossesBothValidated",false)
                rows.add(if(!paper)"Control del papel pendiente" else "Selección bilateral pendiente")
            }
            rows.add("I / D = lados de imagen · Z respecto del papel")
            tvPrecalPanoramic3250.text=rows.joinToString("\n")
            Log.i(TAG,"VIDEO3D_PRECAL_RESULTS3250 token=$token3250 " +
                "angle=$angle3250 status=${panorama3250?.optString("status") ?: audit3250.optString("status")} fallback=false")
        } catch(t3250:Exception) {
            Log.e(TAG,"VIDEO3D_PRECAL_RESULTS3250 bad_audit",t3250)
            tvPrecalPanoramic3250.text=
                "Áng panorámico Z: no disponible"
        }
        return true
    }

    override fun onStart() {
        super.onStart()
        if(precalPanoramicToken3250==null)return
        val poll3250=object:Runnable {
            override fun run() {
                if(refreshPanoramic3250())return
                tvPrecalPanoramic3250.postDelayed(this,1200L)
            }
        }
        panoramicPoll3250=poll3250
        tvPrecalPanoramic3250.post(poll3250)
    }

    override fun onStop() {
        panoramicPoll3250?.let{tvPrecalPanoramic3250.removeCallbacks(it)}
        panoramicPoll3250=null
        super.onStop()
    }

    private fun updateMetricsUI() {
        val trace3250 =
            currentFlatFilTrace3250(
                effectiveCapturedRotationDeg3250()
            ) ?: return
        val frame00=frontalPrior3250?.frame00Bridge3250
        val measured=frame00?.let{PrecalBridgeOutput3250.fromFrame003250(it)}
        // Use the legacy measurements only on captures without a frame 00 record.
        val legacy=if(frame00==null)PrecalBridgeOutput3250.fromPhysical3250(
            frontalPrior3250?.physicalBridge3250) else null
        val bridgeSize=measured?.bridgeSizeMm?:legacy?.nominalMm3250
        val dbl=measured?.dblMm?:legacy?.omaMm3250
        tvStatus.text = buildString {
            append(getString(
                R.string.results_precal_metrics_status_fmt,
                trace3250.hboxMm.toFloat(),
                trace3250.vboxMm.toFloat(),
                trace3250.fedMm.toFloat()
            ))
            append("\n")
            val missing3250=getString(R.string.results_value_unverified)
            append(getString(R.string.results_line_bridge_nominal_fmt,
                bridgeSize?.toString()?:missing3250))
            append("\n")
            append(getString(R.string.results_line_bridge_oma_fmt,
                dbl?.let {String.format(resources.configuration.locales[0],"%.1f",it)}
                    ?:missing3250))
        }
        // Solamente después de mostrar métricas reales de un FIL válido.
        if (!metricsCountedThisScreen3250) {
            metricsCountedThisScreen3250 = true
            val trial3250 = PrecalTrialUsage3250.registerVisibleResult3250(
                this, PrecalTrialUsage3250.Type3250.PRECAL,
                shapeTrace?.imageUri?.toString()
            )
            if (trial3250.status3250 == PrecalTrialUsage3250.Status3250.COUNTED) {
                PrecalAnalytics3250.event3250(
                    this, "uso_precal_registrado", "restantes", trial3250.remaining3250.toString()
                )
            }
            PrecalAnalytics3250.event3250(this, "precal_resultado_visible")
        }
    }

    private fun rotateR(src: IntArray, angleDeg: Float): IntArray {
        if (src.isEmpty()) return src
        val n = src.size
        val shift = ((angleDeg / 360f) * n).toInt().mod(n)
        if (shift == 0) return src.clone()
        val out = IntArray(n)
        for (i in 0 until n) out[i] = src[(i - shift + n) % n]
        return out
    }

    // ============================ Guardar / Compartir FIL ============================

    private fun buildFilContent(
        orderNum: String,
        st: ShapeTraceResult,
        compensatedForFace3250: Boolean = false
    ): String? {

        val metrics3250 = precalMetrics ?: run {
            Log.e(TAG, "FIL_PATH_AUTHORITY3250 valid=false reason=missing_precal_metrics fallback=false")
            return null
        }
        val base3250 = runCatching {
            OutlineToFil.buildFilFromPrecal(orderNum, metrics3250)
        }.getOrElse { error3250 ->
            Log.e(TAG, "FIL_PATH_AUTHORITY3250 valid=false reason=base_oma_build_failed fallback=false", error3250)
            return null
        }

        // R original para OMA; geometria compensada una sola vez para Face.
        val radii3250 = parseRFromFilText3250(base3250)
        if (radii3250.isEmpty()) return null
        // FLAT: one visible/exportable FIL independent of Z.
        // COMPENSATED: internal FACE calculation input only, never exported.
        val trace3250 = if (compensatedForFace3250) {
            if (curveCorrection3250 == null) {
                Log.e(TAG, "FIL_PATH_AUTHORITY3250 valid=false reason=no_z_compensation fallback=false")
                return null
            }
            buildFinalFilTraceFromText3250(
                base3250 = base3250,
                rotationDeg3250 = effectiveCapturedRotationDeg3250(),
                profile3250 = selectedCurveProfile3250,
                logEnabled3250 = true
            )?.trace3250 ?: return null
        } else {
            FilReconstruction3250.omaTraceFromPts3250(
                ptsMm = FilReconstruction3250.reconstructHundredths3250(radii3250).ptsMm,
                rotationDeg = effectiveCapturedRotationDeg3250().toDouble()
            )
        }
        Log.i(TAG, "FIL_PATH_AUTHORITY3250 source=" +
            (if (compensatedForFace3250) "Z_COMPENSATED_FACE" else "RAW_RADIAL_OMA") +
            " fallback=false")

        /*
         * Contrato de exportación:
         * SIEMPRE guardamos OD.
         *
         * Si la lente capturada era OD:
         *     exportamos tal cual.
         *
         * Si la lente capturada era OI:
         *     espejamos X para convertirla al OD equivalente.
         */
        val ptsExport3250 =
            FilReconstruction3250
                .reconstruct3250(
                    radiiMm =
                        DoubleArray(
                            trace3250.radiiHundredths.size
                        ) { i3250 ->
                            trace3250.radiiHundredths[i3250] / 100.0
                        },

                    angleHundredths =
                        trace3250.angleHundredths
                )
                .ptsMm
                .let { pts3250 ->

                    if (
                        capturedLensSide3250 ==
                        CapturedLensSide3250.OD
                    ) {
                        pts3250
                    } else {
                        pts3250.map { p3250 ->
                            PointF(
                                -p3250.x,
                                p3250.y
                            )
                        }
                    }
                }

        val exportTrace3250 =
            FilReconstruction3250
                .omaTraceFromPts3250(
                    ptsMm = ptsExport3250
                )

        // Matching radii and dimensions in each output. The visible /
        // exported flat FIL must never borrow compensated dimensions.
        val metricTrace3250 = exportTrace3250
        Log.i(TAG, "FIL_EXPORT_METRICS3250 radialSource=" +
            (if (compensatedForFace3250) "COMPENSATED_FACE" else "RAW_OMA") +
            " dimensionSource=${if(compensatedForFace3250)"Z_COMPENSATED_INTERNAL" else "PRECAL_FLAT"} hbox=${metricTrace3250.hboxMm} " +
            "vbox=${metricTrace3250.vboxMm} fallback=false")

        val out3250 =
            StringBuilder()

        out3250.appendLine("REQ=FIL")
        out3250.appendLine("JOB=\"$orderNum\"")
        out3250.appendLine("STATUS=0")

        appendOmaTrace3250(
            out3250,
            exportTrace3250
        )

        out3250.appendLine()

        out3250.appendLine(
            "CIRC=%.2f;?".format(
                Locale.US,
                metricTrace3250.circMm
            )
        )

        out3250.appendLine(
            "FED=%.2f;?".format(
                Locale.US,
                metricTrace3250.fedMm
            )
        )

        out3250.appendLine(
            "HBOX=%.2f;?".format(
                Locale.US,
                metricTrace3250.hboxMm
            )
        )

        out3250.appendLine(
            "VBOX=%.2f;?".format(
                Locale.US,
                metricTrace3250.vboxMm
            )
        )

        out3250.appendLine()

        out3250.appendLine("FMFR=PRECAL")
        out3250.appendLine("FRAM=$orderNum")

        // OMA EYESIZ is the nominal horizontal boxing size (integer),
        // not the frame effective diameter FED.
        out3250.appendLine("EYESIZ=${metricTrace3250.hboxMm.roundToInt()}")

        out3250.appendLine()

        return out3250.toString()
    }
    private fun buildBaseFilContent3250(orderNum: String): String =
        precalMetrics?.let { m ->
            runCatching { OutlineToFil.buildFilFromPrecal(orderNum, m) }.getOrElse {
                buildFilFromR(orderNum, simpleGeo?.radiiHundredths ?: IntArray(0))
            }
        } ?: buildFilFromR(orderNum, simpleGeo?.radiiHundredths ?: IntArray(0))

    private fun buildFilFromR(orderNum: String, R: IntArray): String {
        val recon = FilReconstruction3250.reconstructHundredths3250(R)
        val trace = FilReconstruction3250.omaTraceFromPts3250(recon.ptsMm)
        val sb = StringBuilder()
        sb.appendLine("REQ=FIL")
        sb.appendLine("JOB=\"$orderNum\"")
        sb.appendLine("STATUS=0")
        appendOmaTrace3250(sb, trace)
        sb.appendLine()
        sb.appendLine("CIRC=%.2f;?".format(Locale.US, trace.circMm))
        sb.appendLine("FED=%.2f;?".format(Locale.US, trace.fedMm))
        sb.appendLine("HBOX=%.2f;?".format(Locale.US, trace.hboxMm))
        sb.appendLine("VBOX=%.2f;?".format(Locale.US, trace.vboxMm))
        sb.appendLine()
        sb.appendLine("FMFR=PRECAL")
        sb.appendLine("FRAM=$orderNum")
        sb.appendLine("EYESIZ=%.2f".format(Locale.US, trace.fedMm))
        sb.appendLine()
        return sb.toString()
    }

    private fun geoCircMm(R: IntArray): Double {
        val pts = rToPolylineMm(R)
        var c = 0.0
        for (i in 0 until pts.size - 1) {
            val a = pts[i]; val b = pts[i + 1]
            c += hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble())
        }
        return c
    }

    // Single visible/exported FIL authority: the original 2D radii,
    // with the selected rotation. Never use the Z-projected geometry here.
    private fun currentFlatFilTrace3250(rotationDeg3250: Float):
        FilReconstruction3250.OmaTrace3250? {
        val raw3250=buildBaseFilContent3250(orderNum="PREVIEW")
        val radii3250=parseRFromFilText3250(raw3250)
        if(radii3250.size<16)return null
        return FilReconstruction3250.omaTraceFromPts3250(
            ptsMm=FilReconstruction3250.reconstructHundredths3250(radii3250).ptsMm,
            rotationDeg=rotationDeg3250.toDouble()
        )
    }

    private fun currentVisualFilPtsMm3250(): List<PointF>? {
        val base3250 = buildBaseFilContent3250(orderNum = "PREVIEW")
        val r3250 = parseRFromFilText3250(base3250)

        if (r3250.isEmpty()) return null

        return FilReconstruction3250
            .reconstructHundredths3250(r3250)
            .ptsMm
    }
    private fun runPhysicalPhotoProjectionAudit3250() {

        curveCorrection3250 = null
        btnDnp.isEnabled = false
        Log.i(TAG, "PRECAL_FIL_Z_AUTHORITY3250 pending=true fallback=false")


        val geometry3250 =
            photoProjectionGeometry3250
                ?: return

        if (!geometry3250.valid3250) return

        // Sin fallback a simpleGeo en la autoridad de compensacion Z.
        val metricsForZ3250 = precalMetrics ?: run {
            Log.e(TAG, "PRECAL_FIL_Z_AUTHORITY3250 valid=false reason=missing_precal_metrics fallback=false")
            return
        }
        val baseTextForZ3250 = runCatching {
            OutlineToFil.buildFilFromPrecal("PREVIEW", metricsForZ3250)
        }.getOrElse { error3250 ->
            Log.e(TAG, "PRECAL_FIL_Z_AUTHORITY3250 valid=false reason=oma_source_failed fallback=false", error3250)
            return
        }
        val radiiForZ3250 = parseRFromFilText3250(baseTextForZ3250)
        if (radiiForZ3250.size < 16) {
            Log.e(TAG, "PRECAL_FIL_Z_AUTHORITY3250 valid=false reason=insufficient_radials fallback=false")
            return
        }
        val filPtsMm3250 = FilReconstruction3250
            .reconstructHundredths3250(radiiForZ3250).ptsMm
        if (filPtsMm3250.size < 16) return

        val r3250 =
            geometry3250.rotationPaperToCamera3250

        if (r3250.size != 9) return

        /*
         * Pose FIL -> cámara.
         *
         * solvePnP dio papel -> cámara.
         * El offset transportado indica dónde está
         * el centro del FIL respecto del origen del papel.
         *
         * tFil = R * offsetFil + tPaper
         */

        val dxMm3250 =
            geometry3250.filCenterOffsetPaperXMm3250

        val dyMm3250 =
            geometry3250.filCenterOffsetPaperYMm3250

        val txFil3250 =
            r3250[0] * dxMm3250 +
                    r3250[1] * dyMm3250 +
                    geometry3250.txPaperToCameraMm3250

        val tyFil3250 =
            r3250[3] * dxMm3250 +
                    r3250[4] * dyMm3250 +
                    geometry3250.tyPaperToCameraMm3250

        val tzFil3250 =
            r3250[6] * dxMm3250 +
                    r3250[7] * dyMm3250 +
                    geometry3250.tzPaperToCameraMm3250

        val camera3250 =
            FilPhotoGeometry3250.CameraModel3250(
                fxPx3250 = geometry3250.fxDecodedPx3250,
                fyPx3250 = geometry3250.fyDecodedPx3250,
                cxPx3250 = geometry3250.cxDecodedPx3250,
                cyPx3250 = geometry3250.cyDecodedPx3250,
                skewPx3250 = 0.0,
                distortionAndroid3250 = doubleArrayOf(),
                imageWidthPx3250 = geometry3250.decodedWidthPx3250,
                imageHeightPx3250 = geometry3250.decodedHeightPx3250
            )

        val poseFil3250 =
            FilPhotoGeometry3250.Pose3250(
                rotationMatrixRowMajor3250 = r3250.copyOf(),
                txMm3250 = txFil3250,
                tyMm3250 = tyFil3250,
                tzMm3250 = tzFil3250
            )

        Log.d(
            TAG,
            "FIL_PHOTO_POSE3250 " +
                    "offsetPaperMm=(%.3f,%.3f) ".format(
                        Locale.US,
                        dxMm3250,
                        dyMm3250
                    ) +
                    "tFil=(%.3f,%.3f,%.3f)".format(
                        Locale.US,
                        txFil3250,
                        tyFil3250,
                        tzFil3250
                    )
        )

        val base3250 =
            when (selectedCurveProfile3250) {
                FilCurveProfile3250.BASE4_DEFAULT -> 4.0
                FilCurveProfile3250.BASE8_WRAP -> 8.0
            }

        val result3250 =
            FilPhotoGeometry3250.projectToPhoto3250(
                ptsMm3250 = filPtsMm3250,
                curveBase3250 = base3250,
                camera3250 = camera3250,
                pose3250 = poseFil3250
            )

        val audit3250 =
            result3250.audit3250

        if (!audit3250.valid3250) {
            Log.w(
                TAG,
                "FIL_PHOTO_RESULT3250 " +
                        "base=%.1f ".format(Locale.US, base3250) +
                        "valid=false " +
                        "reason=${audit3250.reason3250}"
            )
            return
        }

        val projectedDecoded3250 =
            result3250.projectedPtsPx3250

        if (projectedDecoded3250.size < 16) return

        val h3250 =
            geometry3250.homographyDecodedToRectified3250

        if (h3250.size != 9) return

        val projectedRectified3250 =
            ArrayList<PointF>(projectedDecoded3250.size)

        for (p3250 in projectedDecoded3250) {

            val x3250 = p3250.x.toDouble()
            val y3250 = p3250.y.toDouble()

            val w3250 =
                h3250[6] * x3250 +
                        h3250[7] * y3250 +
                        h3250[8]

            if (
                !w3250.isFinite() ||
                kotlin.math.abs(w3250) < 1e-12
            ) {
                continue
            }

            val xr3250 =
                (
                        h3250[0] * x3250 +
                                h3250[1] * y3250 +
                                h3250[2]
                        ) / w3250

            val yr3250 =
                (
                        h3250[3] * x3250 +
                                h3250[4] * y3250 +
                                h3250[5]
                        ) / w3250

            if (xr3250.isFinite() && yr3250.isFinite()) {
                projectedRectified3250 +=
                    PointF(
                        xr3250.toFloat(),
                        yr3250.toFloat()
                    )
            }
        }

        if (projectedRectified3250.size < 16) return

        val flatWidthMm3250 =
            filPtsMm3250.maxOf { it.x.toDouble() } -
                    filPtsMm3250.minOf { it.x.toDouble() }

        val flatHeightMm3250 =
            filPtsMm3250.maxOf { it.y.toDouble() } -
                    filPtsMm3250.minOf { it.y.toDouble() }

        val projectedWidthPx3250 =
            projectedRectified3250.maxOf { it.x.toDouble() } -
                    projectedRectified3250.minOf { it.x.toDouble() }

        val projectedHeightPx3250 =
            projectedRectified3250.maxOf { it.y.toDouble() } -
                    projectedRectified3250.minOf { it.y.toDouble() }

        if (
            !geometry3250.pxPerMmRectifiedX3250.isFinite() ||
            !geometry3250.pxPerMmRectifiedY3250.isFinite() ||
            geometry3250.pxPerMmRectifiedX3250 <= 0.0 ||
            geometry3250.pxPerMmRectifiedY3250 <= 0.0
        ) {
            return
        }

        val projectedWidthMm3250 =
            projectedWidthPx3250 /
                    geometry3250.pxPerMmRectifiedX3250

        val projectedHeightMm3250 =
            projectedHeightPx3250 /
                    geometry3250.pxPerMmRectifiedY3250

        val deltaX3250 =
            projectedWidthMm3250 -
                    flatWidthMm3250

        val deltaY3250 =
            projectedHeightMm3250 -
                    flatHeightMm3250

        val ratioX3250 =
            projectedWidthMm3250 /
                    flatWidthMm3250

        val ratioY3250 =
            projectedHeightMm3250 /
                    flatHeightMm3250

        /*
         * Corrección acordada:
         *
         * X compensa el delta completo.
         * Y descuenta esa corrección X y divide por 2.
         */

        val correction3250 =
            buildCurveCorrection3250(
                estimatedBase3250 = base3250,
                deltaX3250 = deltaX3250,
                deltaY3250 = deltaY3250
            )

        if (!correction3250.correctionXMm3250.isFinite() ||
            !correction3250.correctionYMm3250.isFinite() ||
            flatWidthMm3250 + correction3250.correctionXMm3250 <= 0.0 ||
            flatHeightMm3250 + correction3250.correctionYMm3250 <= 0.0) {
            Log.e(TAG, "PRECAL_FIL_Z_AUTHORITY3250 valid=false reason=invalid_compensated_geometry fallback=false")
            return
        }
        curveCorrection3250 = correction3250

        applyEstimatedCurveUi3250(
            estimatedBase3250 =
                base3250
        )
        Log.d(
            TAG,
            "FIL_PHOTO_RESULT3250 " +
                    "base=%.1f ".format(
                        Locale.US,
                        base3250
                    ) +
                    "flat=%.3fx%.3fmm ".format(
                        Locale.US,
                        flatWidthMm3250,
                        flatHeightMm3250
                    ) +
                    "projected=%.3fx%.3fmm ".format(
                        Locale.US,
                        projectedWidthMm3250,
                        projectedHeightMm3250
                    ) +
                    "delta=(%.3f,%.3f)mm ".format(
                        Locale.US,
                        deltaX3250,
                        deltaY3250
                    ) +
                    "correction=(%+.3f,%+.3f)mm ".format(
                        Locale.US,
                        correction3250.correctionXMm3250,
                        correction3250.correctionYMm3250
                    ) +
                    "ratio=(%.5f,%.5f) ".format(
                        Locale.US,
                        ratioX3250,
                        ratioY3250
                    ) +
                    "zMax=%.3fmm ".format(
                        Locale.US,
                        audit3250.zMaxMm3250
                    ) +
                    "depth=%.3f..%.3fmm ".format(
                        Locale.US,
                        audit3250.minCameraDepthMm3250,
                        audit3250.maxCameraDepthMm3250
                    ) +
                    "inside=%d outside=%d".format(
                        Locale.US,
                        audit3250.projectedInsideImageCount3250,
                        audit3250.projectedOutsideImageCount3250
                    )
        )

        // Solo permitir Face luego de obtener la correccion fisica Z.
        btnDnp.isEnabled = curveCorrection3250 != null&&frontalPrior3250?.fullPhotoGeometry3250?.valid3250==true
        Log.i(TAG, "PRECAL_FIL_Z_AUTHORITY3250 valid=${curveCorrection3250 != null} fallback=false")
        // La compensacion se calcula despues del primer preview:
        // rehacer el calce visual con el FIL ya corregido por Z.
        buildPreviewCompare()
        updateMetricsUI()
    }
    private fun buildFinalFilTraceFromText3250(
        base3250: String,
        rotationDeg3250: Float,
        profile3250: FilCurveProfile3250,
        logEnabled3250: Boolean
    ): FinalFilTraceBuild3250? {

        val r3250 =
            parseRFromFilText3250(base3250)

        if (r3250.isEmpty()) return null

        /*
         * Geometría base REAL del FIL.
         *
         * No aplicar compensación mecánica.
         * La única corrección geométrica autorizada acá
         * es la corrección fotográfica.
         */
        val recon3250 =
            FilReconstruction3250
                .reconstructHundredths3250(r3250)

        val ptsMm3250 =
            recon3250.ptsMm

        /*
         * Corrección fotográfica obtenida previamente
         * por runPhysicalPhotoProjectionAudit3250().
         */
        val correction3250 =
            curveCorrection3250

        val ptsPhotoCorrected3250 =
            if (
                correction3250 != null &&
                ptsMm3250.size >= 3
            ) {

                val minX3250 =
                    ptsMm3250.minOf { it.x.toDouble() }

                val maxX3250 =
                    ptsMm3250.maxOf { it.x.toDouble() }

                val minY3250 =
                    ptsMm3250.minOf { it.y.toDouble() }

                val maxY3250 =
                    ptsMm3250.maxOf { it.y.toDouble() }

                val widthMm3250 =
                    maxX3250 - minX3250

                val heightMm3250 =
                    maxY3250 - minY3250

                val centerX3250 =
                    (minX3250 + maxX3250) / 2.0

                val centerY3250 =
                    (minY3250 + maxY3250) / 2.0

                val scaleX3250 =
                    if (
                        widthMm3250.isFinite() &&
                        widthMm3250 > 1e-9
                    ) {
                        (
                                widthMm3250 +
                                        correction3250.correctionXMm3250
                                ) / widthMm3250
                    } else {
                        1.0
                    }

                val scaleY3250 =
                    if (
                        heightMm3250.isFinite() &&
                        heightMm3250 > 1e-9
                    ) {
                        (
                                heightMm3250 +
                                        correction3250.correctionYMm3250
                                ) / heightMm3250
                    } else {
                        1.0
                    }

                if (logEnabled3250) {
                    Log.d(
                        TAG,
                        "FIL_FINAL_PHOTO_COMP3250 " +
                                "enabled=true " +
                                "widthBefore=${"%.3f".format(Locale.US, widthMm3250)} " +
                                "heightBefore=${"%.3f".format(Locale.US, heightMm3250)} " +
                                "corrX=${"%+.3f".format(Locale.US, correction3250.correctionXMm3250)} " +
                                "corrY=${"%+.3f".format(Locale.US, correction3250.correctionYMm3250)} " +
                                "scaleX=${"%.6f".format(Locale.US, scaleX3250)} " +
                                "scaleY=${"%.6f".format(Locale.US, scaleY3250)}"
                    )
                }

                ptsMm3250.map { p3250 ->

                    val dx3250 =
                        p3250.x.toDouble() - centerX3250

                    val dy3250 =
                        p3250.y.toDouble() - centerY3250

                    PointF(
                        (
                                centerX3250 +
                                        dx3250 * scaleX3250
                                ).toFloat(),

                        (
                                centerY3250 +
                                        dy3250 * scaleY3250
                                ).toFloat()
                    )
                }

            } else {

                if (logEnabled3250) {
                    Log.d(
                        TAG,
                        "FIL_FINAL_PHOTO_COMP3250 enabled=false"
                    )
                }

                ptsMm3250
            }

        return FinalFilTraceBuild3250(
            trace3250 =
                FilReconstruction3250.omaTraceFromPts3250(
                    ptsMm = ptsPhotoCorrected3250,
                    rotationDeg = rotationDeg3250.toDouble()
                ),

            /*
             * Ya no existe compensación mecánica
             * en este camino.
             */
            marker3250 = null,
            alreadyCompensated3250 = false
        )
    }

    private fun parseRFromFilText3250(text3250: String): IntArray {
        val out3250 = ArrayList<Int>()
        text3250.lineSequence().forEach { raw3250 ->
            val line3250 = raw3250.trim()
            if (line3250.startsWith("R=")) {
                line3250.substring(2).split(';').forEach { token3250 ->
                    token3250.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()?.let(out3250::add)
                }
            }
        }
        return out3250.toIntArray()
    }

    private fun appendOmaTrace3250(
        out: StringBuilder,
        trace: FilReconstruction3250.OmaTrace3250
    ) {
        out.appendLine("TRCFMT=1;${trace.radiiHundredths.size};U;R;D")
        appendIntChunks3250(out, "R", trace.radiiHundredths)
        appendAngleChunks3250(out, trace.angleHundredths)
    }

    private fun appendIntChunks3250(out: StringBuilder, key: String, values: IntArray) {
        val group = 8
        var i = 0
        while (i < values.size) {
            val end = minOf(i + group, values.size)
            out.append(key).append("=")
            for (k in i until end) {
                out.append(values[k])
                if (k < end - 1) out.append(';')
            }
            out.appendLine()
            i = end
        }
    }

    private fun appendAngleChunks3250(out: StringBuilder, anglesHundredths: IntArray) {
        val group = 8
        var i = 0
        while (i < anglesHundredths.size) {
            val end = minOf(i + group, anglesHundredths.size)
            out.append("A=")
            for (k in i until end) {
                out.append("%.2f".format(Locale.US, anglesHundredths[k] / 100.0))
                if (k < end - 1) out.append(';')
            }
            out.appendLine()
            i = end
        }
    }

    private fun saveCompensatedFaceFilToCache3250(
        orderNum3250: String,
        st3250: ShapeTraceResult
    ): Uri? {
        val text3250 = buildFilContent(
            orderNum = orderNum3250,
            st = st3250,
            compensatedForFace3250 = true
        ) ?: return null
        val dir3250 = File(cacheDir, "dnp_compensated_fil_3250").apply { mkdirs() }
        val file3250 = File(dir3250, "${orderNum3250}_DNP_Z_COMPENSATED.FIL")
        return try {
            FileOutputStream(file3250).use { it.write(text3250.toByteArray(Charsets.UTF_8)) }
            FileProvider.getUriForFile(this, "${packageName}.fileprovider", file3250)
        } catch (error3250: Exception) {
            Log.e(TAG, "PRECAL_FACE_FIL3250 reason=write_failed fallback=false", error3250)
            runCatching { file3250.delete() }
            null
        }
    }

    private fun saveFlatDnpFilToCache3250(
        orderNum3250: String
    ): Uri? {
        // Same exact flat FIL definition as Save/Share from Precal.
        val text3250 = buildFilContent(
            orderNum = orderNum3250,
            st = shapeTrace ?: return null,
            compensatedForFace3250 = false
        ) ?: return null

        val dir3250 =
            File(
                cacheDir,
                "dnp_flat_fil_3250"
            ).apply {
                mkdirs()
            }

        val file3250 =
            File(
                dir3250,
                "${orderNum3250}_DNP_FLAT.FIL"
            )

        return try {
            FileOutputStream(
                file3250
            ).use {
                it.write(
                    text3250.toByteArray(
                        Charsets.UTF_8
                    )
                )
            }

            FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file3250
            )
        } catch (_: Throwable) {
            runCatching {
                file3250.delete()
            }
            null
        }
    }

    private fun saveFilToDocuments(orderNum: String, st: ShapeTraceResult): Uri? {
        val text = buildFilContent(orderNum, st) ?: return null
        // Carpeta app-specific (no requiere permisos ni API 29)
        val dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)?.let { File(it, "Precal") }
            ?: File(filesDir, "PrecalDocs")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "$orderNum.FIL")
        return try {
            FileOutputStream(file).use { it.write(text.toByteArray(Charsets.UTF_8)) }
            file.toUri()
        } catch (_: Throwable) { null }
    }

    private fun shareFil(orderNum: String, st: ShapeTraceResult) {
        val text = buildFilContent(orderNum, st) ?: run {
            PrecalAnalytics3250.track3250(this, "precal_compartir_fallo", "precal", "fallo", "sin_archivo")
            Toast.makeText(this, getString(R.string.results_toast_saved_error), Toast.LENGTH_LONG).show()
            return
        }
        // Archivo temporal en cache para compartir
        val cacheDir = File(cacheDir, "share"); if (!cacheDir.exists()) cacheDir.mkdirs()
        val file = File(cacheDir, "$orderNum.FIL")
        try {
            FileOutputStream(file).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        } catch (_: Throwable) {
            PrecalAnalytics3250.track3250(this, "precal_compartir_fallo", "precal", "fallo", "sin_archivo")
            Toast.makeText(this, getString(R.string.results_toast_saved_error), Toast.LENGTH_LONG).show()
            return
        }
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, getString(R.string.results_trace_share_title)))
        // Apertura del selector, NO prueba de entrega efectiva al destinatario.
        PrecalAnalytics3250.track3250(this, "precal_compartir_selector", "precal", "abierto", "selector")
    }
    private fun uiBaseFromEstimated3250(
        estimatedBase3250: Double
    ): Int =
        if (estimatedBase3250 < 6.0) 4 else 8

    private fun applyEstimatedCurveUi3250(
        estimatedBase3250: Double
    ) {
        val uiBase3250 =
            uiBaseFromEstimated3250(estimatedBase3250)

        tvEstimatedCurve3250.text =
            getString(
                R.string.results_precal_estimated_curve_fmt,
                uiBase3250
            )

        val targetProfile3250 =
            if (uiBase3250 == 4) {
                FilCurveProfile3250.BASE4_DEFAULT
            } else {
                FilCurveProfile3250.BASE8_WRAP
            }

        if (selectedCurveProfile3250 != targetProfile3250) {
            selectedCurveProfile3250 = targetProfile3250
            lastFilUri = null
        }

        updateCurveProfileCards3250()
    }
    private fun buildCurveCorrection3250(
        estimatedBase3250: Double,
        deltaX3250: Double,
        deltaY3250: Double
    ): CurveCorrection3250 {

        val correctionY3250 =
            deltaY3250 - deltaX3250

        val correctionX3250 = 0.0

        return CurveCorrection3250(
            estimatedBase3250 = estimatedBase3250,
            uiBase3250 =
                uiBaseFromEstimated3250(estimatedBase3250),
            correctionXMm3250 = correctionX3250,
            correctionYMm3250 = correctionY3250
        )
    }
}

