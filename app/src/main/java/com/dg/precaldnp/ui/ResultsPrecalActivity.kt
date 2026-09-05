package com.dg.precaldnp.ui

import android.content.Intent
import android.graphics.Color
import android.graphics.PointF
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
        const val EXTRA_PHOTO_PROJECTION_GEOMETRY_3250 = "extra_photo_projection_geometry_3250"
        private const val ROTATION_SLIDER_HALF_RANGE_DEG = 45
        private const val STATE_LAST_PNG = "state_last_png"
        private const val STATE_LAST_FIL = "state_last_fil"
        private const val STATE_CURVE_PROFILE_3250 = "state_curve_profile_3250"
        private const val STATE_CAPTURED_LENS_SIDE_3250 = "state_captured_lens_side_3250"
        private const val TAG = "ResultsPrecalActivity"
    }

    private data class CurveCorrection3250(
        val estimatedBase3250: Double,
        val uiBase3250: Int,
        val correctionXMm3250: Double,
        val correctionYMm3250: Double
    )

    private var curveCorrection3250: CurveCorrection3250? = null
    private lateinit var tvEstimatedCurve3250: TextView
    private lateinit var ivPhoto: ImageView
    private lateinit var traceView: PrecalLineView
    private lateinit var tvStatus: TextView
    private lateinit var etOrder: EditText
    private lateinit var btnSave: Button
    private lateinit var btnShare: Button
    private lateinit var btnBack: Button
    private lateinit var btnDnp: Button
    private lateinit var compareView: CompareLineView
    private lateinit var seekRotate: SeekBar
    private lateinit var rgCapturedLensSide3250: RadioGroup
    private lateinit var rbCapturedLensOd3250: RadioButton
    private lateinit var rbCapturedLensOi3250: RadioButton
    private lateinit var cardCurveNormal3250: View
    private lateinit var cardCurveWrap3250: View
    private lateinit var tvCurveNormalTitle3250: TextView
    private lateinit var tvCurveNormalSubtitle3250: TextView
    private lateinit var tvCurveWrapTitle3250: TextView
    private lateinit var tvCurveWrapSubtitle3250: TextView

    private var lastPngUri: Uri? = null
    private var lastFilUri: Uri? = null
    private var shapeTrace: ShapeTraceResult? = null
    private var precalMetrics: PrecalMetrics? = null
    private var capturedLensSide3250 = CapturedLensSide3250.OD
    private var photoProjectionGeometry3250: PhotoProjectionGeometry3250? = null
    private var selectedCurveProfile3250: FilCurveProfile3250 = FilCurveProfile3250.BASE4_DEFAULT
    private var simpleGeo: SimpleGeo? = null
    private var currentRotationDeg: Float = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_results_precal)
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootResultsPrecal))

        ivPhoto = findViewById(R.id.ivPhoto)
        traceView = findViewById(R.id.traceView)
        tvStatus = findViewById(R.id.tvMetrics)
        etOrder = findViewById(R.id.etOrderNumber)
        btnSave = findViewById(R.id.btnSaveFil)
        btnShare = findViewById(R.id.btnShareFil)
        btnBack = findViewById(R.id.btnMenu)
        btnDnp = findViewById(R.id.btnDnp)
        compareView = findViewById(R.id.compareView)
        seekRotate = findViewById(R.id.seekRotate)
        rgCapturedLensSide3250 = findViewById(R.id.rgCapturedLensSide3250)
        rbCapturedLensOd3250 = findViewById(R.id.rbCapturedLensOd3250)
        rbCapturedLensOi3250 = findViewById(R.id.rbCapturedLensOi3250)
        tvEstimatedCurve3250 = findViewById(R.id.tvEstimatedCurve3250)
        cardCurveNormal3250 = findViewById(R.id.cardCurveNormal3250)
        cardCurveWrap3250 = findViewById(R.id.cardCurveWrap3250)
        tvCurveNormalTitle3250 = findViewById(R.id.tvCurveNormalTitle3250)
        tvCurveNormalSubtitle3250 = findViewById(R.id.tvCurveNormalSubtitle3250)
        tvCurveWrapTitle3250 = findViewById(R.id.tvCurveWrapTitle3250)
        tvCurveWrapSubtitle3250 = findViewById(R.id.tvCurveWrapSubtitle3250)

        if (savedInstanceState != null) {
            lastPngUri = savedInstanceState.getString(STATE_LAST_PNG)?.toUri()
            lastFilUri = savedInstanceState.getString(STATE_LAST_FIL)?.toUri()
            capturedLensSide3250 = savedInstanceState.getString(STATE_CAPTURED_LENS_SIDE_3250)
                ?.let { raw3250 -> runCatching { CapturedLensSide3250.valueOf(raw3250) }.getOrNull() }
                ?: CapturedLensSide3250.OD
            selectedCurveProfile3250 = savedInstanceState.getString(STATE_CURVE_PROFILE_3250)
                ?.let { runCatching { FilCurveProfile3250.valueOf(it) }.getOrNull() }
                ?: FilCurveProfile3250.BASE4_DEFAULT
        }
        updateCurveProfileCards3250()

        shapeTrace = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_SHAPE_TRACE, ShapeTraceResult::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_SHAPE_TRACE)
        }
        @Suppress("DEPRECATION")
        precalMetrics = intent.getParcelableExtra(EXTRA_PRECAL_METRICS)
        photoProjectionGeometry3250 = if (Build.VERSION.SDK_INT >= 33) {
            intent.getSerializableExtra(EXTRA_PHOTO_PROJECTION_GEOMETRY_3250, PhotoProjectionGeometry3250::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getSerializableExtra(EXTRA_PHOTO_PROJECTION_GEOMETRY_3250) as? PhotoProjectionGeometry3250
        }

        Log.d(TAG, "PHOTO_PROJECTION_INPUT3250 present=${photoProjectionGeometry3250 != null} valid=${photoProjectionGeometry3250?.valid3250} camera=${photoProjectionGeometry3250?.cameraId3250} sensor=${photoProjectionGeometry3250?.sensorWidthPx3250}x${photoProjectionGeometry3250?.sensorHeightPx3250} decoded=${photoProjectionGeometry3250?.decodedWidthPx3250}x${photoProjectionGeometry3250?.decodedHeightPx3250} rot=${photoProjectionGeometry3250?.captureRotationDeg3250} fx=${photoProjectionGeometry3250?.fxPx3250} fy=${photoProjectionGeometry3250?.fyPx3250}")

        syncCapturedLensSelector3250()
        val st = shapeTrace
        if (st == null) {
            Toast.makeText(this, getString(R.string.results_toast_missing_trace), Toast.LENGTH_LONG).show()
            tvStatus.setText(R.string.results_precal_status_missing)
            disableActions()
        } else {
            bindPreview(st)
            tvStatus.setText(R.string.results_precal_status_ok)
            disableActions()
            btnDnp.isEnabled = true
            simpleGeo = precalMetrics?.let { metrics ->
                try { buildSimpleGeoFromPrecalMetrics(metrics) } catch (_: Throwable) { computeSimpleGeo(st) }
            } ?: computeSimpleGeo(st)
            buildPreviewCompare()
            updateMetricsUI()
            runPhysicalPhotoProjectionAudit3250()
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

        seekRotate.max = ROTATION_SLIDER_HALF_RANGE_DEG * 2
        seekRotate.progress = ROTATION_SLIDER_HALF_RANGE_DEG
        seekRotate.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                currentRotationDeg = (progress - ROTATION_SLIDER_HALF_RANGE_DEG).toFloat()
                if (fromUser) lastFilUri = null
                compareView.setRotationDegrees(currentRotationDeg)
                updateMetricsUI()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        cardCurveNormal3250.setOnClickListener { selectCurveProfile3250(FilCurveProfile3250.BASE4_DEFAULT) }
        cardCurveWrap3250.setOnClickListener { selectCurveProfile3250(FilCurveProfile3250.BASE8_WRAP) }
        rgCapturedLensSide3250.setOnCheckedChangeListener { _, checkedId3250 ->
            capturedLensSide3250 = if (checkedId3250 == R.id.rbCapturedLensOi3250) CapturedLensSide3250.OI else CapturedLensSide3250.OD
            lastFilUri = null
            buildPreviewCompare()
            updateMetricsUI()
        }

        btnSave.setOnClickListener {
            val stLocal = shapeTrace ?: return@setOnClickListener
            val orderNum = etOrder.text.toString().trim()
            if (!orderNum.matches(Regex("^[0-9]+$"))) {
                Toast.makeText(this, getString(R.string.results_toast_invalid_order), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val uri = saveFilToDocuments(orderNum, stLocal)
            if (uri != null) {
                lastFilUri = uri
                Toast.makeText(this, getString(R.string.results_toast_saved_ok), Toast.LENGTH_LONG).show()
            } else {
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
            shareFil(orderNum, stLocal)
        }

        btnBack.setOnClickListener {
            val intent = Intent(this, WelcomeActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(intent)
            finish()
        }

        btnDnp.setOnClickListener {
            val stLocal = shapeTrace
            if (stLocal == null) {
                Toast.makeText(this, getString(R.string.results_toast_missing_trace), Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val orderNum = etOrder.text.toString().trim()
            if (!orderNum.matches(Regex("^[0-9]+$"))) {
                Toast.makeText(this, "Ingresá un número de orden válido antes de medir DNP", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val filUriLocal = lastFilUri
            if (filUriLocal == null) {
                Toast.makeText(this, "Guardá el FIL antes de medir DNP", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val intent = Intent(this, DnpFaceCaptureActivity::class.java).apply {
                putExtra(DnpFaceCaptureActivity.EXTRA_SHAPE_TRACE, stLocal)
                putExtra(DnpFaceCaptureActivity.EXTRA_FIL_URI, filUriLocal)
                putExtra(DnpFaceCaptureActivity.EXTRA_ORDER_ID, orderNum)
            }
            Log.d("ResultsPrecal", "Lanzando DnpFaceCapture: filUri=$filUriLocal orderId=$orderNum st.src=${stLocal.srcWidth}x${stLocal.srcHeight}")
            startActivity(intent)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_LAST_PNG, lastPngUri?.toString())
        outState.putString(STATE_LAST_FIL, lastFilUri?.toString())
        outState.putString(STATE_CURVE_PROFILE_3250, selectedCurveProfile3250.name)
        outState.putString(STATE_CAPTURED_LENS_SIDE_3250, capturedLensSide3250.name)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isChangingConfigurations) return
        lastPngUri?.takeIf { it.scheme == "file" }?.path?.let { rawPath ->
            runCatching {
                val cachedImage = File(rawPath).canonicalFile
                val cacheRoot = cacheDir.canonicalFile
                if (cachedImage.path.startsWith(cacheRoot.path + File.separator)) cachedImage.delete()
            }
        }
    }

    private fun bindPreview(st: ShapeTraceResult) {
        st.imageUri?.let { uri -> ivPhoto.setImageURI(uri); lastPngUri = uri }
        traceView.setBufferSize(st.srcWidth, st.srcHeight)
        traceView.setTracePx(st.outlinePx, true)
    }

    private fun disableActions() {
        btnSave.isEnabled = false
        btnShare.isEnabled = false
        btnDnp.isEnabled = false
    }

    private fun syncCapturedLensSelector3250() {
        rgCapturedLensSide3250.setOnCheckedChangeListener(null)
        rbCapturedLensOd3250.isChecked = capturedLensSide3250 == CapturedLensSide3250.OD
        rbCapturedLensOi3250.isChecked = capturedLensSide3250 == CapturedLensSide3250.OI
        rgCapturedLensSide3250.setOnCheckedChangeListener { _, checkedId3250 ->
            capturedLensSide3250 = if (checkedId3250 == R.id.rbCapturedLensOi3250) CapturedLensSide3250.OI else CapturedLensSide3250.OD
            lastFilUri = null
            buildPreviewCompare()
            updateMetricsUI()
        }
    }

    private fun effectiveCapturedRotationDeg3250(): Float =
        if (capturedLensSide3250 == CapturedLensSide3250.OD) currentRotationDeg else -currentRotationDeg

    private fun selectCurveProfile3250(profile3250: FilCurveProfile3250) {
        if (selectedCurveProfile3250 == profile3250) { updateCurveProfileCards3250(); return }
        selectedCurveProfile3250 = profile3250
        lastFilUri = null
        curveCorrection3250 = null
        updateCurveProfileCards3250()
        runPhysicalPhotoProjectionAudit3250()
        if (curveCorrection3250 == null) updateMetricsUI()
        Log.d(TAG, "FIL_CURVE_PROFILE_UI3250 profile=$selectedCurveProfile3250 role=PHYSICAL_PROJECTION_UI")
    }

    private fun updateCurveProfileCards3250() {
        val normalSelected3250 = selectedCurveProfile3250 == FilCurveProfile3250.BASE4_DEFAULT
        val wrapSelected3250 = selectedCurveProfile3250 == FilCurveProfile3250.BASE8_WRAP
        cardCurveNormal3250.isSelected = normalSelected3250
        cardCurveWrap3250.isSelected = wrapSelected3250
        val active3250 = Color.rgb(25, 118, 210)
        val title3250 = Color.rgb(32, 36, 40)
        val subtitle3250 = Color.rgb(96, 104, 112)
        tvCurveNormalTitle3250.setTextColor(if (normalSelected3250) active3250 else title3250)
        tvCurveNormalSubtitle3250.setTextColor(if (normalSelected3250) active3250 else subtitle3250)
        tvCurveWrapTitle3250.setTextColor(if (wrapSelected3250) active3250 else title3250)
        tvCurveWrapSubtitle3250.setTextColor(if (wrapSelected3250) active3250 else subtitle3250)
    }

    private data class SimpleGeo(
        val radiiHundredths: IntArray,
        val hboxMm: Float,
        val vboxMm: Float,
        val circMm: Float,
        val fedMm: Float
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is SimpleGeo) return false
            return radiiHundredths.contentEquals(other.radiiHundredths) && hboxMm == other.hboxMm && vboxMm == other.vboxMm && circMm == other.circMm && fedMm == other.fedMm
        }
        override fun hashCode(): Int {
            var result = radiiHundredths.contentHashCode(); result = 31 * result + hboxMm.hashCode(); result = 31 * result + vboxMm.hashCode(); result = 31 * result + circMm.hashCode(); result = 31 * result + fedMm.hashCode(); return result
        }
    }

    private data class GeoFromR(val hboxMm: Float, val vboxMm: Float, val fedMm: Float)
    private data class FinalFilTraceBuild3250(val trace3250: FilReconstruction3250.OmaTrace3250)

    private fun computeGeoFromRadiiHundredths(radiiHundredths: IntArray): GeoFromR {
        val n = radiiHundredths.size
        if (n == 0) return GeoFromR(0f, 0f, 0f)
        val dTheta = 2.0 * Math.PI / n
        var minX = 1e9; var maxX = -1e9; var minY = 1e9; var maxY = -1e9; var maxOppositeSum = 0.0
        for (i in 0 until n) {
            val rMm = radiiHundredths[i] / 100.0; val a = dTheta * i; val x = -rMm * cos(a); val y = rMm * sin(a)
            if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        val half = n / 2
        for (i in 0 until half) {
            val sumMm = (radiiHundredths[i] + radiiHundredths[(i + half) % n]) / 100.0
            if (sumMm > maxOppositeSum) maxOppositeSum = sumMm
        }
        return GeoFromR((maxX - minX).toFloat(), (maxY - minY).toFloat(), maxOppositeSum.toFloat())
    }

    private fun buildSimpleGeoFromPrecalMetrics(metrics: PrecalMetrics): SimpleGeo? {
        val rm = metrics.radiiMm
        if (rm.isEmpty()) return null
        val r = IntArray(rm.size) { i -> (rm[i] * 100f).roundToInt() }
        val geo = computeGeoFromRadiiHundredths(r)
        val n = r.size; val dTheta = 2.0 * Math.PI / n; var circ = 0.0
        var prevX = -(r[0] / 100.0); var prevY = 0.0
        for (i in 1..n) {
            val a = dTheta * (i % n); val rMm = r[i % n] / 100.0; val x = -rMm * cos(a); val y = rMm * sin(a)
            circ += hypot(x - prevX, y - prevY); prevX = x; prevY = y
        }
        return SimpleGeo(r, geo.hboxMm, geo.vboxMm, circ.toFloat(), geo.fedMm)
    }

    private fun computeSimpleGeo(st: ShapeTraceResult): SimpleGeo {
        val leftMm = outlinePxToMmCentered(st); val n = 800; val dTh = 2.0 * Math.PI / n; val r = IntArray(n)
        for (i in 0 until n) {
            val a = dTh * i; val dirX = -cos(a); val dirY = sin(a); var rMax = 0.0
            for (p in leftMm) { val rr = p.x * dirX + p.y * dirY; if (rr > rMax) rMax = rr }
            r[i] = (rMax * 100.0).roundToInt()
        }
        val geo = computeGeoFromRadiiHundredths(r); var circ = 0.0
        for (i in leftMm.indices) { val a = leftMm[i]; val b = leftMm[(i + 1) % leftMm.size]; circ += hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()) }
        return SimpleGeo(r, geo.hboxMm, geo.vboxMm, circ.toFloat(), geo.fedMm)
    }

    private fun buildPreviewCompare() {
        val finalTrace3250 = currentFinalFilTrace3250(0f) ?: return
        val capturedPtsMm3250 = FilReconstruction3250.reconstruct3250(
            DoubleArray(finalTrace3250.radiiHundredths.size) { i3250 -> finalTrace3250.radiiHundredths[i3250] / 100.0 },
            finalTrace3250.angleHundredths
        ).ptsMm
        val mirroredPtsMm3250 = capturedPtsMm3250.map { p3250 -> PointF(-p3250.x, p3250.y) }
        compareView.setLensTraces3250(capturedPtsMm3250, mirroredPtsMm3250, capturedLensSide3250)
        compareView.setRightReferenceLineMm(FilReconstruction3250.referenceDiameterLineMm3250(capturedPtsMm3250))
        compareView.setRotationDegrees(currentRotationDeg)
    }

    private fun outlinePxToMmCentered(st: ShapeTraceResult): List<PointF> {
        val ptsPx = st.outlinePx
        if (ptsPx.isEmpty()) return emptyList()
        var sx = 0f; var sy = 0f
        for (p in ptsPx) { sx += p.x; sy += p.y }
        val cx = sx / ptsPx.size; val cy = sy / ptsPx.size; val ppm = st.pxPerMm
        if (ppm <= 0f) return ptsPx
        return ptsPx.map { p -> PointF((p.x - cx) / ppm, -(p.y - cy) / ppm) }
    }

    private fun updateMetricsUI() {
        val trace3250 = currentFinalFilTrace3250(effectiveCapturedRotationDeg3250()) ?: return
        tvStatus.text = getString(R.string.results_precal_metrics_status_fmt, trace3250.hboxMm.toFloat(), trace3250.vboxMm.toFloat(), trace3250.fedMm.toFloat())
    }

    private fun buildFilContent(orderNum: String, st: ShapeTraceResult): String {
        val base3250 = buildBaseFilContent3250(orderNum)
        val final3250 = buildFinalFilTraceFromText3250(base3250, effectiveCapturedRotationDeg3250(), true) ?: return base3250
        val trace3250 = final3250.trace3250
        val ptsExport3250 = FilReconstruction3250.reconstruct3250(
            DoubleArray(trace3250.radiiHundredths.size) { i3250 -> trace3250.radiiHundredths[i3250] / 100.0 },
            trace3250.angleHundredths
        ).ptsMm.let { pts3250 ->
            if (capturedLensSide3250 == CapturedLensSide3250.OD) pts3250 else pts3250.map { p3250 -> PointF(-p3250.x, p3250.y) }
        }
        val exportTrace3250 = FilReconstruction3250.omaTraceFromPts3250(ptsExport3250)
        val out3250 = StringBuilder()
        out3250.appendLine("REQ=FIL"); out3250.appendLine("JOB=\"$orderNum\""); out3250.appendLine("STATUS=0")
        appendOmaTrace3250(out3250, exportTrace3250)
        out3250.appendLine(); out3250.appendLine("CIRC=%.2f;?".format(Locale.US, exportTrace3250.circMm)); out3250.appendLine("FED=%.2f;?".format(Locale.US, exportTrace3250.fedMm)); out3250.appendLine("HBOX=%.2f;?".format(Locale.US, exportTrace3250.hboxMm)); out3250.appendLine("VBOX=%.2f;?".format(Locale.US, exportTrace3250.vboxMm)); out3250.appendLine(); out3250.appendLine("FMFR=PRECAL"); out3250.appendLine("FRAM=$orderNum"); out3250.appendLine("EYESIZ=%.2f".format(Locale.US, exportTrace3250.fedMm)); out3250.appendLine()
        return out3250.toString()
    }

    private fun buildBaseFilContent3250(orderNum: String): String = precalMetrics?.let { m ->
        runCatching { OutlineToFil.buildFilFromPrecal(orderNum, m) }.getOrElse { buildFilFromR(orderNum, simpleGeo?.radiiHundredths ?: IntArray(0)) }
    } ?: buildFilFromR(orderNum, simpleGeo?.radiiHundredths ?: IntArray(0))

    private fun buildFilFromR(orderNum: String, r: IntArray): String {
        val recon = FilReconstruction3250.reconstructHundredths3250(r); val trace = FilReconstruction3250.omaTraceFromPts3250(recon.ptsMm); val sb = StringBuilder()
        sb.appendLine("REQ=FIL"); sb.appendLine("JOB=\"$orderNum\""); sb.appendLine("STATUS=0"); appendOmaTrace3250(sb, trace); sb.appendLine(); sb.appendLine("CIRC=%.2f;?".format(Locale.US, trace.circMm)); sb.appendLine("FED=%.2f;?".format(Locale.US, trace.fedMm)); sb.appendLine("HBOX=%.2f;?".format(Locale.US, trace.hboxMm)); sb.appendLine("VBOX=%.2f;?".format(Locale.US, trace.vboxMm)); sb.appendLine(); sb.appendLine("FMFR=PRECAL"); sb.appendLine("FRAM=$orderNum"); sb.appendLine("EYESIZ=%.2f".format(Locale.US, trace.fedMm)); sb.appendLine(); return sb.toString()
    }

    private fun currentFinalFilTrace3250(rotationDeg3250: Float): FilReconstruction3250.OmaTrace3250? {
        val base3250 = buildBaseFilContent3250("PREVIEW")
        return buildFinalFilTraceFromText3250(base3250, rotationDeg3250, false)?.trace3250
    }

    private fun currentVisualFilPtsMm3250(): List<PointF>? {
        val r3250 = parseRFromFilText3250(buildBaseFilContent3250("PREVIEW"))
        if (r3250.isEmpty()) return null
        return FilReconstruction3250.reconstructHundredths3250(r3250).ptsMm
    }

    private fun runPhysicalPhotoProjectionAudit3250() {
        curveCorrection3250 = null
        val geometry3250 = photoProjectionGeometry3250 ?: return
        if (!geometry3250.valid3250) return
        val filPtsMm3250 = currentVisualFilPtsMm3250() ?: return
        if (filPtsMm3250.size < 16) return
        val r3250 = geometry3250.rotationPaperToCamera3250
        if (r3250.size != 9) return
        val dxMm3250 = geometry3250.filCenterOffsetPaperXMm3250; val dyMm3250 = geometry3250.filCenterOffsetPaperYMm3250
        val txFil3250 = r3250[0] * dxMm3250 + r3250[1] * dyMm3250 + geometry3250.txPaperToCameraMm3250
        val tyFil3250 = r3250[3] * dxMm3250 + r3250[4] * dyMm3250 + geometry3250.tyPaperToCameraMm3250
        val tzFil3250 = r3250[6] * dxMm3250 + r3250[7] * dyMm3250 + geometry3250.tzPaperToCameraMm3250
        val camera3250 = FilPhotoGeometry3250.CameraModel3250(
            geometry3250.fxDecodedPx3250, geometry3250.fyDecodedPx3250, geometry3250.cxDecodedPx3250, geometry3250.cyDecodedPx3250,
            0.0, doubleArrayOf(), geometry3250.decodedWidthPx3250, geometry3250.decodedHeightPx3250
        )
        val poseFil3250 = FilPhotoGeometry3250.Pose3250(r3250.copyOf(), txFil3250, tyFil3250, tzFil3250)
        Log.d(TAG, "FIL_PHOTO_POSE3250 offsetPaperMm=(%.3f,%.3f) tFil=(%.3f,%.3f,%.3f)".format(Locale.US, dxMm3250, dyMm3250, txFil3250, tyFil3250, tzFil3250))
        val base3250 = when (selectedCurveProfile3250) { FilCurveProfile3250.BASE4_DEFAULT -> 4.0; FilCurveProfile3250.BASE8_WRAP -> 8.0 }
        val result3250 = FilPhotoGeometry3250.projectToPhoto3250(filPtsMm3250, base3250, camera3250, poseFil3250)
        val audit3250 = result3250.audit3250
        if (!audit3250.valid3250) { Log.w(TAG, "FIL_PHOTO_RESULT3250 base=%.1f valid=false reason=${audit3250.reason3250}".format(Locale.US, base3250)); return }
        val projectedDecoded3250 = result3250.projectedPtsPx3250
        if (projectedDecoded3250.size < 16) return
        val h3250 = geometry3250.homographyDecodedToRectified3250
        if (h3250.size != 9) return
        val projectedRectified3250 = ArrayList<PointF>(projectedDecoded3250.size)
        for (p3250 in projectedDecoded3250) {
            val x3250 = p3250.x.toDouble(); val y3250 = p3250.y.toDouble(); val w3250 = h3250[6] * x3250 + h3250[7] * y3250 + h3250[8]
            if (!w3250.isFinite() || kotlin.math.abs(w3250) < 1e-12) continue
            val xr3250 = (h3250[0] * x3250 + h3250[1] * y3250 + h3250[2]) / w3250
            val yr3250 = (h3250[3] * x3250 + h3250[4] * y3250 + h3250[5]) / w3250
            if (xr3250.isFinite() && yr3250.isFinite()) projectedRectified3250 += PointF(xr3250.toFloat(), yr3250.toFloat())
        }
        if (projectedRectified3250.size < 16) return
        val flatWidthMm3250 = filPtsMm3250.maxOf { it.x.toDouble() } - filPtsMm3250.minOf { it.x.toDouble() }
        val flatHeightMm3250 = filPtsMm3250.maxOf { it.y.toDouble() } - filPtsMm3250.minOf { it.y.toDouble() }
        val projectedWidthPx3250 = projectedRectified3250.maxOf { it.x.toDouble() } - projectedRectified3250.minOf { it.x.toDouble() }
        val projectedHeightPx3250 = projectedRectified3250.maxOf { it.y.toDouble() } - projectedRectified3250.minOf { it.y.toDouble() }
        if (!geometry3250.pxPerMmRectifiedX3250.isFinite() || !geometry3250.pxPerMmRectifiedY3250.isFinite() || geometry3250.pxPerMmRectifiedX3250 <= 0.0 || geometry3250.pxPerMmRectifiedY3250 <= 0.0) return
        val projectedWidthMm3250 = projectedWidthPx3250 / geometry3250.pxPerMmRectifiedX3250
        val projectedHeightMm3250 = projectedHeightPx3250 / geometry3250.pxPerMmRectifiedY3250
        val deltaX3250 = projectedWidthMm3250 - flatWidthMm3250; val deltaY3250 = projectedHeightMm3250 - flatHeightMm3250
        val ratioX3250 = projectedWidthMm3250 / flatWidthMm3250; val ratioY3250 = projectedHeightMm3250 / flatHeightMm3250
        val correction3250 = buildCurveCorrection3250(base3250, deltaX3250, deltaY3250)
        curveCorrection3250 = correction3250
        applyEstimatedCurveUi3250(base3250)
        Log.d(TAG, "FIL_PHOTO_RESULT3250 base=%.1f flat=%.3fx%.3fmm projected=%.3fx%.3fmm delta=(%.3f,%.3f)mm correction=(%+.3f,%+.3f)mm ratio=(%.5f,%.5f) zMax=%.3fmm depth=%.3f..%.3fmm inside=%d outside=%d".format(Locale.US, base3250, flatWidthMm3250, flatHeightMm3250, projectedWidthMm3250, projectedHeightMm3250, deltaX3250, deltaY3250, correction3250.correctionXMm3250, correction3250.correctionYMm3250, ratioX3250, ratioY3250, audit3250.zMaxMm3250, audit3250.minCameraDepthMm3250, audit3250.maxCameraDepthMm3250, audit3250.projectedInsideImageCount3250, audit3250.projectedOutsideImageCount3250))
        buildPreviewCompare(); updateMetricsUI()
    }

    private fun buildFinalFilTraceFromText3250(base3250: String, rotationDeg3250: Float, logEnabled3250: Boolean): FinalFilTraceBuild3250? {
        val r3250 = parseRFromFilText3250(base3250)
        if (r3250.isEmpty()) return null
        val ptsOriginal3250 = FilReconstruction3250.reconstructHundredths3250(r3250).ptsMm
        val correction3250 = curveCorrection3250
        val ptsCorrected3250 = if (correction3250 != null && ptsOriginal3250.size >= 3) {
            val minX3250 = ptsOriginal3250.minOf { it.x.toDouble() }; val maxX3250 = ptsOriginal3250.maxOf { it.x.toDouble() }; val minY3250 = ptsOriginal3250.minOf { it.y.toDouble() }; val maxY3250 = ptsOriginal3250.maxOf { it.y.toDouble() }
            val widthMm3250 = maxX3250 - minX3250; val heightMm3250 = maxY3250 - minY3250; val centerX3250 = (minX3250 + maxX3250) / 2.0; val centerY3250 = (minY3250 + maxY3250) / 2.0
            val scaleX3250 = if (widthMm3250.isFinite() && widthMm3250 > 1e-9) (widthMm3250 + correction3250.correctionXMm3250) / widthMm3250 else 1.0
            val scaleY3250 = if (heightMm3250.isFinite() && heightMm3250 > 1e-9) (heightMm3250 + correction3250.correctionYMm3250) / heightMm3250 else 1.0
            ptsOriginal3250.map { p3250 -> PointF((centerX3250 + (p3250.x.toDouble() - centerX3250) * scaleX3250).toFloat(), (centerY3250 + (p3250.y.toDouble() - centerY3250) * scaleY3250).toFloat()) }
        } else ptsOriginal3250
        if (logEnabled3250) Log.d(TAG, "FIL_DIRECT_EXPORT3250 pts=${ptsCorrected3250.size} rotationDeg=$rotationDeg3250 curveProfileUi=$selectedCurveProfile3250 curveProfileRole=PHYSICAL_PROJECTION_UI anisotropicCompensation=${correction3250 != null} correctionMm=(%.3f,%.3f)".format(Locale.US, correction3250?.correctionXMm3250 ?: 0.0, correction3250?.correctionYMm3250 ?: 0.0))
        return FinalFilTraceBuild3250(FilReconstruction3250.omaTraceFromPts3250(ptsCorrected3250, rotationDeg3250.toDouble()))
    }

    private fun parseRFromFilText3250(text3250: String): IntArray {
        val out3250 = ArrayList<Int>()
        text3250.lineSequence().forEach { raw3250 ->
            val line3250 = raw3250.trim()
            if (line3250.startsWith("R=")) line3250.substring(2).split(';').forEach { token3250 -> token3250.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()?.let(out3250::add) }
        }
        return out3250.toIntArray()
    }

    private fun appendOmaTrace3250(out: StringBuilder, trace: FilReconstruction3250.OmaTrace3250) {
        out.appendLine("TRCFMT=1;${trace.radiiHundredths.size};U;R;D")
        appendIntChunks3250(out, "R", trace.radiiHundredths)
        appendAngleChunks3250(out, trace.angleHundredths)
    }

    private fun appendIntChunks3250(out: StringBuilder, key: String, values: IntArray) {
        var i = 0
        while (i < values.size) { val end = minOf(i + 8, values.size); out.append(key).append("="); for (k in i until end) { out.append(values[k]); if (k < end - 1) out.append(';') }; out.appendLine(); i = end }
    }

    private fun appendAngleChunks3250(out: StringBuilder, anglesHundredths: IntArray) {
        var i = 0
        while (i < anglesHundredths.size) { val end = minOf(i + 8, anglesHundredths.size); out.append("A="); for (k in i until end) { out.append("%.2f".format(Locale.US, anglesHundredths[k] / 100.0)); if (k < end - 1) out.append(';') }; out.appendLine(); i = end }
    }

    private fun saveFilToDocuments(orderNum: String, st: ShapeTraceResult): Uri? {
        val text = buildFilContent(orderNum, st)
        val dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)?.let { File(it, "Precal") } ?: File(filesDir, "PrecalDocs")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "$orderNum.FIL")
        return try { FileOutputStream(file).use { it.write(text.toByteArray(Charsets.UTF_8)) }; file.toUri() } catch (_: Throwable) { null }
    }

    private fun shareFil(orderNum: String, st: ShapeTraceResult) {
        val text = buildFilContent(orderNum, st); val cacheShare = File(cacheDir, "share"); if (!cacheShare.exists()) cacheShare.mkdirs(); val file = File(cacheShare, "$orderNum.FIL")
        try { FileOutputStream(file).use { it.write(text.toByteArray(Charsets.UTF_8)) } } catch (_: Throwable) { Toast.makeText(this, getString(R.string.results_toast_saved_error), Toast.LENGTH_LONG).show(); return }
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        startActivity(Intent.createChooser(send, getString(R.string.results_trace_share_title)))
    }

    private fun uiBaseFromEstimated3250(estimatedBase3250: Double): Int = if (estimatedBase3250 < 6.0) 4 else 8

    private fun applyEstimatedCurveUi3250(estimatedBase3250: Double) {
        val uiBase3250 = uiBaseFromEstimated3250(estimatedBase3250)
        tvEstimatedCurve3250.text = getString(R.string.results_precal_estimated_curve_fmt, uiBase3250)
        val targetProfile3250 = if (uiBase3250 == 4) FilCurveProfile3250.BASE4_DEFAULT else FilCurveProfile3250.BASE8_WRAP
        if (selectedCurveProfile3250 != targetProfile3250) { selectedCurveProfile3250 = targetProfile3250; lastFilUri = null }
        updateCurveProfileCards3250()
    }

    private fun buildCurveCorrection3250(estimatedBase3250: Double, deltaX3250: Double, deltaY3250: Double): CurveCorrection3250 {
        val correctionY3250 = deltaY3250 - deltaX3250
        val correctionX3250 = 0.0
        return CurveCorrection3250(estimatedBase3250, uiBaseFromEstimated3250(estimatedBase3250), correctionX3250, correctionY3250)
    }
}
