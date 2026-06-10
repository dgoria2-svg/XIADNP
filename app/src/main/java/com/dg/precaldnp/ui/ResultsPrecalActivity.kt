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
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.dg.precaldnp.R
import com.dg.precaldnp.io.OutlineToFil
import com.dg.precaldnp.model.PrecalMetrics
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.vision.FilCurveProfile3250
import com.dg.precaldnp.vision.FilMechanicalCompensator3250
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
        private const val ROTATION_SLIDER_HALF_RANGE_DEG = 45

        private const val STATE_LAST_PNG = "state_last_png"
        private const val STATE_LAST_FIL = "state_last_fil"
        private const val STATE_CURVE_PROFILE_3250 = "state_curve_profile_3250"
        private const val TAG = "ResultsPrecalActivity"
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

    // Estado
    private var lastPngUri: Uri? = null
    private var lastFilUri: Uri? = null
    private var shapeTrace: ShapeTraceResult? = null
    private var precalMetrics: PrecalMetrics? = null
    private var selectedCurveProfile3250: FilCurveProfile3250 = FilCurveProfile3250.BASE4_DEFAULT

    // Geometría para preview / FIL
    private var simpleGeo: SimpleGeo? = null

    // Ángulo actual del slider (°). Afecta preview y exportación.
    private var currentRotationDeg: Float = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_results_precal)
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootResultsPrecal))

        ivPhoto      = findViewById(R.id.ivPhoto)
        traceView    = findViewById(R.id.traceView)
        tvStatus     = findViewById(R.id.tvMetrics)
        etOrder      = findViewById(R.id.etOrderNumber)
        btnSave      = findViewById(R.id.btnSaveFil)
        btnShare     = findViewById(R.id.btnShareFil)
        btnBack      = findViewById(R.id.btnMenu)
        compareView  = findViewById(R.id.compareView)
        seekRotate   = findViewById(R.id.seekRotate)
        btnDnp = findViewById(R.id.btnDnp)
        cardCurveNormal3250 = findViewById(R.id.cardCurveNormal3250)
        cardCurveWrap3250 = findViewById(R.id.cardCurveWrap3250)
        tvCurveNormalTitle3250 = findViewById(R.id.tvCurveNormalTitle3250)
        tvCurveNormalSubtitle3250 = findViewById(R.id.tvCurveNormalSubtitle3250)
        tvCurveWrapTitle3250 = findViewById(R.id.tvCurveWrapTitle3250)
        tvCurveWrapSubtitle3250 = findViewById(R.id.tvCurveWrapSubtitle3250)

        if (savedInstanceState != null) {
            lastPngUri = savedInstanceState.getString(STATE_LAST_PNG)?.toUri()
            lastFilUri = savedInstanceState.getString(STATE_LAST_FIL)?.toUri()
            selectedCurveProfile3250 = savedInstanceState.getString(STATE_CURVE_PROFILE_3250)
                ?.let { runCatching { FilCurveProfile3250.valueOf(it) }.getOrNull() }
                ?: FilCurveProfile3250.BASE4_DEFAULT
        }
        updateCurveProfileCards3250()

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

            // 1) Geometría base (si hay métricas, desde R; si no, fallback desde contorno)
            simpleGeo = precalMetrics?.let { metrics ->
                try { buildSimpleGeoFromPrecalMetrics(metrics) } catch (_: Throwable) { computeSimpleGeo(st) }
            } ?: computeSimpleGeo(st)

            // 2) Preview 2D: contorno (izq, rojo) vs FIL (der, azul)
            buildPreviewCompare()

            // 3) Métricas visibles iniciales (derivadas de R)
            updateMetricsUI()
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

            val filUriLocal = lastFilUri
            if (filUriLocal == null) {
                Toast.makeText(
                    this,
                    getString(R.string.results_toast_save_fil_before_dnp),
                    Toast.LENGTH_LONG
                ).show()
                return@setOnClickListener
            }

            val intent = Intent(this, DnpFaceCaptureActivity::class.java).apply {
                putExtra(DnpFaceCaptureActivity.EXTRA_SHAPE_TRACE, stLocal)
                putExtra(DnpFaceCaptureActivity.EXTRA_FIL_URI, filUriLocal)
                putExtra(DnpFaceCaptureActivity.EXTRA_ORDER_ID, orderNum)
                putExtra("EXTRA_FIL_EYESIZE_MM", currentFinalFilTrace3250(currentRotationDeg)?.fedMm?.toFloat() ?: Float.NaN)
                putExtra(DnpFaceCaptureActivity.EXTRA_FIL_CURVE_PROFILE_3250, selectedCurveProfile3250.name)
            }

            android.util.Log.d(
                "ResultsPrecal",
                "Lanzando DnpFaceCapture: filUri=$filUriLocal orderId=$orderNum st.src=${stLocal.srcWidth}x${stLocal.srcHeight}"
            )

            startActivity(intent)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_LAST_PNG, lastPngUri?.toString())
        outState.putString(STATE_LAST_FIL, lastFilUri?.toString())
        outState.putString(STATE_CURVE_PROFILE_3250, selectedCurveProfile3250.name)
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

    private fun selectCurveProfile3250(profile3250: FilCurveProfile3250) {
        if (selectedCurveProfile3250 == profile3250) {
            updateCurveProfileCards3250()
            return
        }
        selectedCurveProfile3250 = profile3250
        lastFilUri = null
        updateCurveProfileCards3250()
        buildPreviewCompare()
        updateMetricsUI()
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
        val st = shapeTrace ?: return
        simpleGeo ?: return

        // IZQUIERDA (rojo): contorno de la foto → mm centrado (y-up)
        val leftMm = outlinePxToMmCentered(st)

        // DERECHA (azul): FIL visual ya compensado mecánicamente.
        // La rotación visual la sigue aplicando CompareLineView con setRotationDegrees().
        val visualFilPtsMm3250 = currentVisualFilPtsMm3250() ?: return

        compareView.setTraces(leftMm, visualFilPtsMm3250)
        compareView.setRightReferenceLineMm(
            FilReconstruction3250.referenceDiameterLineMm3250(visualFilPtsMm3250)
        )
        compareView.setRotationDegrees(currentRotationDeg)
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

    private fun updateMetricsUI() {
        val trace3250 = currentFinalFilTrace3250(currentRotationDeg) ?: return
        tvStatus.text = getString(
            R.string.results_precal_metrics_status_fmt,
            trace3250.hboxMm.toFloat(),
            trace3250.vboxMm.toFloat(),
            trace3250.fedMm.toFloat()
        )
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

    private fun buildFilContent(orderNum: String, st: ShapeTraceResult): String {
        val base = buildBaseFilContent3250(orderNum)

        // Aplicar giro actual a R= y recalcular métricas
        return applyAxisRotationToFilText(base, currentRotationDeg)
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

    /** Parsea R=..., los rota con el ángulo y reescribe R/HBOX/VBOX/FED/CIRC. */
    private fun applyAxisRotationToFilText(base: String, angleDeg: Float): String {
        val lines = base.split("\n")
        val passthrough = ArrayList<String>()

        for (raw in lines) {
            val line = raw.trim()
            if (!line.startsWith("R=") &&
                !line.startsWith("TRCFMT=") &&
                !line.startsWith("A=") &&
                !line.startsWith("HBOX=") &&
                !line.startsWith("VBOX=") &&
                !line.startsWith("FED=")  &&
                !line.startsWith("EYESIZ=") &&
                !line.startsWith("CIRC=") &&
                line.isNotEmpty()) {
                passthrough.add(line)
            }
        }

        val final3250 = buildFinalFilTraceFromText3250(base, angleDeg, selectedCurveProfile3250, logEnabled3250 = true)
            ?: return base
        val trace = final3250.trace3250

        val out = StringBuilder()
        // 1) encabezado y todo lo que no sea R/HBOX/VBOX/FED/CIRC
        for (l in passthrough) out.appendLine(l)
        final3250.marker3250?.let { out.appendLine(it) }
        // 2) R= reescritos
        appendOmaTrace3250(out, trace)
        out.appendLine()
        // 3) métricas recalculadas
        out.appendLine("CIRC=%.2f;?".format(Locale.US, trace.circMm))
        out.appendLine("FED=%.2f;?".format(Locale.US, trace.fedMm))
        out.appendLine("HBOX=%.2f;?".format(Locale.US, trace.hboxMm))
        out.appendLine("VBOX=%.2f;?".format(Locale.US, trace.vboxMm))
        out.appendLine("EYESIZ=%.2f".format(Locale.US, trace.fedMm))
        out.appendLine()
        return out.toString()
    }

    private fun currentFinalFilTrace3250(rotationDeg3250: Float): FilReconstruction3250.OmaTrace3250? {
        val base3250 = buildBaseFilContent3250(orderNum = "PREVIEW")
        return buildFinalFilTraceFromText3250(
            base3250 = base3250,
            rotationDeg3250 = rotationDeg3250,
            profile3250 = selectedCurveProfile3250,
            logEnabled3250 = false
        )?.trace3250
    }
    private fun currentVisualFilPtsMm3250(): List<PointF>? {
        val base3250 = buildBaseFilContent3250(orderNum = "PREVIEW")
        val r3250 = parseRFromFilText3250(base3250)
        if (r3250.isEmpty()) return null

        val recon3250 = FilReconstruction3250.reconstructHundredths3250(r3250)

        val alreadyCompensated3250 =
            FilMechanicalCompensator3250.hasFinalCompMarker3250(base3250)

        return if (alreadyCompensated3250) {
            recon3250.ptsMm
        } else {
            FilMechanicalCompensator3250
                .apply3250(recon3250.ptsMm, selectedCurveProfile3250)
                .ptsMmCompensated3250
        }
    }
    private fun buildFinalFilTraceFromText3250(
        base3250: String,
        rotationDeg3250: Float,
        profile3250: FilCurveProfile3250,
        logEnabled3250: Boolean
    ): FinalFilTraceBuild3250? {
        val r3250 = parseRFromFilText3250(base3250)
        if (r3250.isEmpty()) return null
        val alreadyCompensated3250 = FilMechanicalCompensator3250.hasFinalCompMarker3250(base3250)
        val recon3250 = FilReconstruction3250.reconstructHundredths3250(r3250)
        var marker3250: String? = null
        val ptsMm3250 = if (alreadyCompensated3250) {
            if (logEnabled3250) Log.d(TAG, "FIL_FINAL_COMP3250 guardrail=already_applied_skip")
            recon3250.ptsMm
        } else {
            val comp3250 = FilMechanicalCompensator3250.apply3250(recon3250.ptsMm, profile3250)
            if (logEnabled3250) {
                Log.d(TAG, "FIL_FINAL_COMP3250 enabled=true ${comp3250.audit3250.logFields3250()}")
            }
            marker3250 = comp3250.audit3250.marker3250()
            comp3250.ptsMmCompensated3250
        }
        return FinalFilTraceBuild3250(
            trace3250 = FilReconstruction3250.omaTraceFromPts3250(
                ptsMm = ptsMm3250,
                rotationDeg = rotationDeg3250.toDouble()
            ),
            marker3250 = marker3250,
            alreadyCompensated3250 = alreadyCompensated3250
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

    private fun saveFilToDocuments(orderNum: String, st: ShapeTraceResult): Uri? {
        val text = buildFilContent(orderNum, st)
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
        val text = buildFilContent(orderNum, st)
        // Archivo temporal en cache para compartir
        val cacheDir = File(cacheDir, "share"); if (!cacheDir.exists()) cacheDir.mkdirs()
        val file = File(cacheDir, "$orderNum.FIL")
        try {
            FileOutputStream(file).use { it.write(text.toByteArray(Charsets.UTF_8)) }
        } catch (_: Throwable) {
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
    }
}
