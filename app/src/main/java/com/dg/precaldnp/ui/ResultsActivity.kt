package com.dg.precaldnp.ui

import android.app.AlertDialog
import org.json.JSONObject
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.dg.precaldnp.analytics.PrecalAnalytics3250
import com.dg.precaldnp.monetization.PrecalTrialUsage3250
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.dg.precaldnp.R
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.ui.share.DnpOmaExporter3250
import com.dg.precaldnp.ui.share.DnpPdfExporter3250
import java.io.File
import java.io.FileInputStream
import java.util.Locale

@Suppress("DEPRECATION")
class ResultsActivity : ComponentActivity() {

    companion object {
        private const val TAG = "ResultsActivity3250"
        const val KEY_RESULT = "key_measurement_result"
        const val EXTRA_SWEEP_VALUES = "sweep_values_c"
        const val EXTRA_SWEEP_TOKEN = "sweep_token_c"
        private const val STATE_RESULT = "state_result"

        // RAW (still original que querÃ©s conservar)
        const val KEY_IMAGE_URI = "KEY_IMAGE_URI"

        // DEBUG (por si querÃ©s ver dumps)
        const val EXTRA_DEBUG_URI_3250 = "EXTRA_DEBUG_URI_3250"

        const val EXTRA_MANUAL_BOX_SESSION_3250 = "EXTRA_MANUAL_BOX_SESSION_3250"
        private const val STATE_AUTO_BASE_3250 = "STATE_AUTO_BASE_3250"
        private const val STATE_MANUAL_SESSION_3250 = "state_manual_session_3250"

        // âœ… order id (solo para mostrar en texto)
        const val EXTRA_ORDER_ID_3250 = "extra_order_id_3250"
        const val EXTRA_FIL_URI_3250 = "extra_fil_uri_3250"
        const val EXTRA_FLAT_FIL_URI_3250 = "extra_flat_fil_uri_3250"
    }

    private var result: MeasurementResult? = null
    private var shareUri: Uri? = null

    private lateinit var iv: ImageView
    private lateinit var tvMetrics: TextView
    private lateinit var btnShare: Button
    private lateinit var btnNext: Button
    private lateinit var btnAdjust3250: Button
    private lateinit var btnLab3250: Button
    private var manualSessionPath3250: String? = null
    private var automaticBaseResult3250: MeasurementResult? = null
    private var farReference3250: String? = null
    private var comparison3250: String? = null
    private val nearLauncher3250 =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { response ->
            if (response.resultCode != RESULT_OK) return@registerForActivityResult
            val raw = response.data?.getStringExtra(NearPair3250.RESULT) ?: return@registerForActivityResult
            val valid = runCatching {
                val far = JSONObject(requireNotNull(farReference3250))
                val received = JSONObject(raw)
                require(received.getJSONObject("far").getString("shotId") == far.getString("shotId"))
                NearPair3250.compare(far,received.getJSONObject("near")).toString()
            }.getOrNull()
            if (valid != null) {
                comparison3250 = valid
                showNear3250()
            } else Toast.makeText(this,R.string.near_retry,Toast.LENGTH_LONG).show()
        }

    private val manualEditLauncher3250 =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { response3250 ->
            if (response3250.resultCode != RESULT_OK) return@registerForActivityResult
            val data3250 = response3250.data ?: return@registerForActivityResult
            val corrected3250 =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    data3250.getParcelableExtra(
                        ManualBoxActivity3250.EXTRA_FINAL_RESULT_3250, MeasurementResult::class.java
                    )
                else {
                    @Suppress("DEPRECATION")
                    data3250.getParcelableExtra(
                        ManualBoxActivity3250.EXTRA_FINAL_RESULT_3250
                    )
                }
            val uriText3250 = data3250.getStringExtra(
                ManualBoxActivity3250.EXTRA_FINAL_URI_3250
            )
            if (corrected3250 == null || uriText3250.isNullOrBlank()) {
                Toast.makeText(this, getString(R.string.results_adjust_not_applied), Toast.LENGTH_LONG).show()
                return@registerForActivityResult
            }
            val updatedUri3250 = parseUriForView(uriText3250)
            if (updatedUri3250 == null) return@registerForActivityResult
            result = corrected3250
            if (farReference3250 != null) {
                // A manual BOX edit updates scale and control. Keep the far face landmarks.
                farReference3250 = runCatching {
                    val box = JSONObject(requireNotNull(data3250.getStringExtra(NearPair3250.EDIT)))
                    JSONObject(requireNotNull(farReference3250)).put("box",box)
                        .put("manualBox",true).toString()
                }.getOrNull()
                if (comparison3250 != null)
                    Toast.makeText(this,R.string.near_box_changed,Toast.LENGTH_LONG).show()
                comparison3250 = null
                showNear3250()
            }
            PrecalAnalytics3250.track3250(this, "dnp_ajuste_aplicado", "dnp", "ok")
            data3250.getStringExtra(ManualBoxActivity3250.EXTRA_FINAL_SESSION_3250)?.let {
                manualSessionPath3250=it
            }
            shareUri = updatedUri3250
            updatedUri3250.path?.let { cleanupOnExit3250.add(it) }
            iv.setImageDrawable(null)
            iv.setImageURI(updatedUri3250)
            tvMetrics.text = buildMetricsText(corrected3250, orderId3250)
            bindMetricViews3250(corrected3250, orderId3250)
            btnShare.isEnabled = !sourceFilUri3250.isNullOrBlank()
            btnLab3250.isEnabled = !sourceFilUri3250.isNullOrBlank()
        }

    private var orderId3250: String? = null
    private var sourceFilUri3250: String? = null
    private var flatFilUri3250: String? = null
    private var cleanupOnExit3250: MutableList<String> = mutableListOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_results)
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootResults))

        iv = findViewById(R.id.ivResult)
        tvMetrics = findViewById(R.id.tvMetrics)
        btnShare = findViewById(R.id.btnShare)
        btnNext = findViewById(R.id.btnNext)
        btnAdjust3250 = findViewById(R.id.btnAdjustBox3250)
        btnLab3250 = findViewById(R.id.btnLaboratoryOrder3250)
        manualSessionPath3250 = savedInstanceState?.getString(STATE_MANUAL_SESSION_3250)
            ?:intent.getStringExtra(EXTRA_MANUAL_BOX_SESSION_3250)

        // âœ… order id (viene del launcher, NO del pipeline)
        orderId3250 = intent.getStringExtra(EXTRA_ORDER_ID_3250)
        sourceFilUri3250 = intent.getStringExtra(EXTRA_FIL_URI_3250)
        flatFilUri3250 = intent.getStringExtra(EXTRA_FLAT_FIL_URI_3250)

        cleanupOnExit3250 =
            intent.getStringArrayListExtra(
                DnpFaceCaptureActivity.EXTRA_CLEANUP_ON_EXIT_3250
            )?.toMutableList()
                ?: mutableListOf()

        // 1) Resultado (puede ser null, NO cerramos la pantalla)
        result = savedInstanceState?.getParcelable(STATE_RESULT) ?: run {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(KEY_RESULT, MeasurementResult::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(KEY_RESULT)
            }
        }

        automaticBaseResult3250 =
            savedInstanceState?.getParcelable(STATE_AUTO_BASE_3250) ?: result

        val rawExtra = intent.getStringExtra(KEY_IMAGE_URI)
        val dbgExtra = intent.getStringExtra(EXTRA_DEBUG_URI_3250)
        val rawUri = parseUriForView(rawExtra)
        val annotatedUri = parseUriForView(result?.annotatedPath)
        val originalUri = parseUriForView(result?.originalPath)
        val imgUriForView: Uri? = annotatedUri ?: rawUri ?: originalUri
        shareUri = annotatedUri ?: rawUri ?: originalUri

        Log.d(
            TAG,
            "RESULTS_INPUT3250 " +
                "hasResult=${result != null} " +
                "annotated=${result?.annotatedPath ?: "null"} " +
                "original=${result?.originalPath ?: "null"} " +
                "raw=${rawExtra ?: "null"} " +
                "view=${imgUriForView ?: "null"} " +
                "debugGallery=false"
        )
        bindUi(
            imgUri = imgUriForView,
            rawExtra = rawExtra,
            dbgExtra = dbgExtra
        )

        if (FacePoseReview3250.enabled(this) && result != null) {
            farReference3250 = if (savedInstanceState == null) intent.getStringExtra(NearPair3250.FAR)
                else savedInstanceState.getString(NearPair3250.FAR)
            comparison3250 = savedInstanceState?.getString(NearPair3250.RESULT)
            showNear3250()
        }

        if (result != null) {
            val trial3250 = PrecalTrialUsage3250.registerVisibleResult3250(
                this, PrecalTrialUsage3250.Type3250.DNP,
                intent.getStringExtra(KEY_IMAGE_URI)
            )
            if (trial3250.status3250 == PrecalTrialUsage3250.Status3250.COUNTED) {
                PrecalAnalytics3250.event3250(this, "uso_dnp_registrado", "restantes", trial3250.remaining3250.toString())
            }
            PrecalAnalytics3250.event3250(this, "dnp_resultado_visible")
        }

        btnAdjust3250.isEnabled =
            manualSessionPath3250?.let { File(it).isFile } == true
        findViewById<TextView>(R.id.tvAdjustBoxUnavailable).apply {
            visibility=if(btnAdjust3250.isEnabled)View.GONE else View.VISIBLE
            setText(R.string.results_adjust_unavailable)
            val failure=this@ResultsActivity.result?.zResearchMetrics3250.orEmpty().substringAfter("reason=","")
            if(!btnAdjust3250.isEnabled && FacePoseReview3250.enabled(this@ResultsActivity) && failure.isNotBlank()) {
                val code=Regex("[A-Z][A-Z0-9_]{4,}").find(failure.removePrefix("WORKMATCH: "))?.value
                if(code!=null)append("\n"+code)
            }
        }
        btnAdjust3250.setOnClickListener {
            PrecalAnalytics3250.event3250(this, "box_ajuste_abierto")
            val base3250 = automaticBaseResult3250
            val snapshot3250 = manualSessionPath3250
            if (base3250 == null || snapshot3250.isNullOrBlank() ||
                !File(snapshot3250).isFile
            ) {
                Toast.makeText(this, getString(R.string.results_editable_capture_unavailable), Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            manualEditLauncher3250.launch(
                Intent(this, ManualBoxActivity3250::class.java).apply {
                    putExtra(ManualBoxActivity3250.EXTRA_SESSION_3250, snapshot3250)
                    putExtra(ManualBoxActivity3250.EXTRA_ORIGINAL_RESULT_3250, base3250)
                }
            )
        }

        btnLab3250.setOnClickListener {
            PrecalAnalytics3250.event3250(this, "laboratorio_abierto")
            val measured3250=result ?: return@setOnClickListener
            val order3250=orderId3250?.trim().orEmpty()
            if(!order3250.matches(Regex("^[0-9]+$"))) {
                Toast.makeText(this,R.string.v6_order_first,Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val filText3250=readSourceFilText3250()
            if(filText3250.isNullOrBlank()) {
                Toast.makeText(this,R.string.v6_no_shape,Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            startActivity(Intent(this,WorkDataActivity3250::class.java).apply {
                putExtra(WorkDataActivity3250.EXTRA_ORDER_NUMBER_3250,order3250)
                putExtra(WorkDataActivity3250.EXTRA_SHAPE_FIL_3250,filText3250)
                putExtra(WorkDataActivity3250.EXTRA_FLAT_FIL_3250,
                    readFilText3250(flatFilUri3250))
                putExtra(WorkDataActivity3250.EXTRA_IMAGE_URI_3250,shareUri?.toString())
                putExtra(WorkDataActivity3250.EXTRA_MEASUREMENT_3250,measured3250)
            })
        }

        btnShare.setOnClickListener {
            PrecalAnalytics3250.event3250(this, "dnp_compartir_intento")
            val result3250 =
                result
                    ?: return@setOnClickListener

            val imageUri3250 =
                shareUri
                    ?: return@setOnClickListener

            val filText3250 =
                readSourceFilText3250()
                    ?: run {
                        Toast.makeText(
                            this,
                            getString(R.string.results_share_build_failed),
                            Toast.LENGTH_LONG
                        ).show()
                        return@setOnClickListener
                    }

            val flatFilText3250 =
                readFilText3250(
                    flatFilUri3250
                )

            val pdfFile3250 =
                DnpPdfExporter3250.create3250(
                    ctx3250 = this,
                    result3250 = result3250,
                    orderId3250 = orderId3250,
                    imageUri3250 = imageUri3250,
                    flatFilText3250 = flatFilText3250
                )

            val omaFile3250 =
                DnpOmaExporter3250.create3250(
                    ctx3250 = this,
                    result3250 = result3250,
                    orderId3250 = orderId3250,
                    sourceFilText3250 = filText3250
                )

            if (
                pdfFile3250 == null ||
                omaFile3250 == null
            ) {
                PrecalAnalytics3250.track3250(this, "dnp_paquete_error", "dnp", "fallo", "pdf_oma")
                runCatching { pdfFile3250?.delete() }
                runCatching { omaFile3250?.delete() }

                Toast.makeText(
                    this,
                    getString(R.string.results_share_build_failed),
                    Toast.LENGTH_LONG
                ).show()

                return@setOnClickListener
            }

            PrecalAnalytics3250.track3250(this, "dnp_paquete_creado", "dnp", "ok", "pdf_oma")
            cleanupOnExit3250 +=
                listOf(
                    pdfFile3250.absolutePath,
                    omaFile3250.absolutePath
                )

            val pdfUri3250 =
                FileProvider.getUriForFile(
                    this,
                    "${packageName}.fileprovider",
                    pdfFile3250
                )

            val omaUri3250 =
                FileProvider.getUriForFile(
                    this,
                    "${packageName}.fileprovider",
                    omaFile3250
                )

            val shareUris3250 =
                arrayListOf(
                    pdfUri3250,
                    omaUri3250
                )

            val clip3250 =
                ClipData.newRawUri(
                    getString(
                        R.string.common_clipdata_measurement_label
                    ),
                    pdfUri3250
                ).apply {
                    addItem(
                        ClipData.Item(
                            omaUri3250
                        )
                    )
                }

            val shareIntent3250 =
                Intent(
                    Intent.ACTION_SEND_MULTIPLE
                ).apply {
                    type = "*/*"

                    putParcelableArrayListExtra(
                        Intent.EXTRA_STREAM,
                        shareUris3250
                    )

                    putExtra(
                        Intent.EXTRA_SUBJECT,
                        getString(
                            R.string.results_share_subject_fmt,
                            orderId3250
                                ?.trim()
                                ?.takeIf { it.isNotEmpty() }
                                ?: "-"
                        )
                    )

                    addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )

                    clipData = clip3250
                }

            PrecalAnalytics3250.event3250(this, "compartir_abierto", "tipo", "dnp_pdf_oma")
            PrecalAnalytics3250.track3250(this, "dnp_compartir_selector", "dnp", "abierto", "selector")
            startActivity(
                Intent.createChooser(
                    shareIntent3250,
                    getString(
                        R.string.results_share_subject_fmt,
                        orderId3250
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() }
                            ?: "-"
                    )
                )
            )
        }

        btnNext.setOnClickListener {
            startActivity(Intent(this, DnpFaceCaptureActivity::class.java))
            finish()
        }
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            cleanupOnExit3250.forEach { token3250 ->
                runCatching {
                    when {
                        token3250.startsWith("content:") ->
                            contentResolver.delete(Uri.parse(token3250), null, null)

                        token3250.startsWith("file:") ->
                            Uri.parse(token3250).path?.let { File(it).delete() }

                        else ->
                            File(token3250).delete()
                    }
                }
            }
            cleanupOnExit3250.clear()
        }

        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        result?.let { outState.putParcelable(STATE_RESULT, it) }
        automaticBaseResult3250?.let { outState.putParcelable(STATE_AUTO_BASE_3250, it) }
        outState.putString(STATE_MANUAL_SESSION_3250,manualSessionPath3250)
        outState.putString(NearPair3250.FAR,farReference3250)
        outState.putString(NearPair3250.RESULT,comparison3250)
    }

    private fun bindUi(imgUri: Uri?, rawExtra: String?, dbgExtra: String?) {
        iv.contentDescription = getString(R.string.results_image_cd)

        // reset para evitar â€œcache visualâ€ raro en algunos devices
        iv.setImageDrawable(null)
        if (imgUri != null) iv.setImageURI(imgUri)

        tvMetrics.text = buildMetricsTextOrDebug(
            r = result,
            rawExtra = rawExtra,
            dbgExtra = dbgExtra,
            viewUri = imgUri,
            shareUri = shareUri,
            orderId = orderId3250
        )

        val currentResult3250 = result

        findViewById<View>(R.id.layoutMetricsDnp).visibility =
            if (currentResult3250 != null) View.VISIBLE else View.GONE

        tvMetrics.visibility =
            if (currentResult3250 != null) View.GONE else View.VISIBLE

        currentResult3250?.let { validResult3250 ->
            bindMetricViews3250(validResult3250, orderId3250)
        }

        btnShare.isEnabled =
            (shareUri != null && currentResult3250 != null && !sourceFilUri3250.isNullOrBlank())
        btnLab3250.isEnabled =
            (currentResult3250 != null && !sourceFilUri3250.isNullOrBlank())

        btnNext.isEnabled = true
    }

    /**
     * Convierte file:// (o paths sin scheme) a content:// usando FileProvider.
     * Si ya es content:// lo devuelve tal cual.
     */
    private fun toShareableUri(u: Uri): Uri? {
        return when (u.scheme) {
            "content" -> u
            "file", null -> {
                val path = u.path ?: return null
                val f = File(path)
                if (!f.exists()) return null
                FileProvider.getUriForFile(this, "${packageName}.fileprovider", f)
            }
            else -> u
        }
    }

    private fun readSourceFilText3250(): String? =
        readFilText3250(
            sourceFilUri3250
        )

    private fun readFilText3250(
        uriToken3250: String?
    ): String? {
        val uri3250 =
            parseUriForView(
                uriToken3250
            ) ?: return null

        return try {
            when (uri3250.scheme) {
                "content" ->
                    contentResolver
                        .openInputStream(uri3250)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }

                "file", null ->
                    uri3250.path
                        ?.let(::File)
                        ?.takeIf(File::exists)
                        ?.let { file3250 ->
                            FileInputStream(file3250)
                                .bufferedReader(Charsets.UTF_8)
                                .use { it.readText() }
                        }

                else ->
                    null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseUriForView(s: String?): Uri? {
        val str = s?.trim().orEmpty()
        if (str.isEmpty()) return null

        return when {
            str.startsWith("content://") -> str.toUri()
            str.startsWith("file://") -> str.toUri()
            str.startsWith("/") -> Uri.fromFile(File(str))
            else -> str.toUri()
        }
    }

    private fun buildMetricsTextOrDebug(
        r: MeasurementResult?,
        rawExtra: String?,
        dbgExtra: String?,
        viewUri: Uri?,
        shareUri: Uri?,
        orderId: String?
    ): String {
        if (r != null) return buildMetricsText(r, orderId)

        fun exists(u: Uri?): String {
            if (u == null) return "null"
            return when (u.scheme) {
                "file", null -> {
                    val p = u.path
                    if (p.isNullOrBlank()) getString(R.string.results_debug_file_no_path) else getString(R.string.results_debug_file_exists_fmt, File(p).exists().toString())
                }
                "content" -> getString(R.string.results_debug_content_ok)
                else -> getString(R.string.results_debug_scheme_fmt, u.scheme.orEmpty())
            }
        }

        return buildString {
            appendLine(getString(R.string.results_debug_mode))
            if (!orderId.isNullOrBlank()) appendLine(getString(R.string.results_debug_order_id_fmt, orderId))
            appendLine(getString(R.string.results_debug_raw_extra_fmt, rawExtra ?: "null"))
            appendLine(getString(R.string.results_debug_dbg_extra_fmt, dbgExtra ?: "null"))
            appendLine(getString(R.string.results_debug_view_uri_fmt, viewUri ?: "null", exists(viewUri)))
            appendLine(getString(R.string.results_debug_share_uri_fmt, shareUri ?: "null", exists(shareUri)))
            appendLine()
            appendLine(getString(R.string.results_debug_tip))
        }
    }

    private fun showNear3250() {
        val action = findViewById<Button>(R.id.btnNear3250)
        val panel = findViewById<View>(R.id.nearValues3250)
        val inputs = intent.getBundleExtra(NearPair3250.INPUTS)
        val reference = farReference3250
        panel.visibility = View.GONE
        action.visibility = View.GONE
        if (reference == null || inputs == null) return
        action.visibility = View.VISIBLE
        action.setText(if (comparison3250 == null) R.string.near_start else R.string.near_repeat)
        action.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(R.string.near_title)
                .setMessage(R.string.near_instructions)
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.near_open) { _, _ ->
                    nearLauncher3250.launch(Intent(this,DnpFaceCaptureActivity::class.java)
                        .putExtras(inputs).putExtra(NearPair3250.FAR,reference)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }.show()
        }
        val data = comparison3250?.let { JSONObject(it) } ?: return
        val locale = resources.configuration.locales[0]
        fun fmt(number: Double?): String = if (number != null && number.isFinite())
            String.format(locale,"%+.2f",number) else "—"
        fun row(id: Int, label: Int, key: String) {
            val view = findViewById<View>(id)
            view.findViewById<TextView>(R.id.tvRowLabel).setText(label)
            view.findViewById<TextView>(R.id.tvRowOd).text = fmt(data.optJSONObject("OD")?.optDouble(key))
            view.findViewById<TextView>(R.id.tvRowOi).text = fmt(data.optJSONObject("OI")?.optDouble(key))
        }
        row(R.id.nearDown3250,R.string.near_down,"downMm")
        row(R.id.nearNasal3250,R.string.near_nasal,"nasalMm")
        val tilt = data.optDouble("headDownDeltaDeg",Double.NaN)
        val value = if (tilt.isFinite()) fmt(tilt) + "°" else getString(R.string.results_bridge_unavailable)
        findViewById<TextView>(R.id.nearHead3250).text = getString(R.string.near_head,value)
        panel.visibility = View.VISIBLE
    }

    private val sweep3250 by lazy {
        SweepResult3250(this, intent.getStringExtra(EXTRA_SWEEP_TOKEN)) { showSweep3250() }
    }

    override fun onStart() {
        super.onStart()
        if (FacePoseReview3250.enabled(this)) sweep3250.start()
    }

    override fun onStop() {
        if (FacePoseReview3250.enabled(this)) sweep3250.stop()
        super.onStop()
    }

    private fun showSweep3250() {
        val r = automaticBaseResult3250 ?: return
        // The winning far shot owns this result, including after a near capture.
        // Only a pending Precal writer requires the token-bound listener.
        val snapshot = intent.getStringExtra(EXTRA_SWEEP_VALUES)?.let { JSONObject(it) }
        val panorama = if(snapshot?.has("sweepC")!=true)
            sweep3250.read()?.optJSONObject(FaceSweepC3250.KEY) else null
        val sweep = snapshot?.optJSONObject("sweepC") ?: FaceSweepC3250.resolve(panorama)
        val angle = sweep.optDouble("meanDeg",Double.NaN)
        val vertex = snapshot?.optJSONObject("vertexC") ?: FaceSweepC3250.vertex(panorama,
            snapshot?.optInt("odSourceIndex",-1) ?: -1,snapshot?.optBoolean("mirror") ?: false,
            r.vertexCalculatedOdMm3250,r.vertexCalculatedOiMm3250)
        val unavailable = getString(R.string.results_bridge_unavailable)
        val locale = resources.configuration.locales[0]
        findViewById<TextView>(R.id.tvPanoramaC3250).apply {
            val value = if (angle.isFinite()) String.format(locale, "%.2f°", angle) else unavailable
            text = getString(R.string.angle_panorama_c, value)
            visibility = View.VISIBLE
        }
        val row = findViewById<View>(R.id.rowVertex3250)
        row.findViewById<TextView>(R.id.tvRowLabel).setText(R.string.vertex_estimate_mm_c)
        fun eye(id: Int, side: String) {
            val mm = vertex.optJSONObject(side)?.optDouble("adjustedMm", Double.NaN)
            row.findViewById<TextView>(id).apply {
                val valid = mm != null && mm.isFinite() && mm > 0
                textSize = if (valid) 15f else 11f
                text = if (valid) String.format(locale, "%.2f", mm) else unavailable
            }
        }
        eye(R.id.tvRowOd, "OD")
        eye(R.id.tvRowOi, "OI")
    }

    private fun bindMetricViews3250(r: MeasurementResult, orderId: String?) {
        ZResearchLogger3250.logResults3250(r)
        // Draw the SAME source FIL and metric layout as the exported PDF.
        // The editable WorkMask snapshot is never used as visual FIL authority.
        val flatFilText3250=readFilText3250(flatFilUri3250)
        findViewById<WorkMaskMetricDiagramView3250>(R.id.metricDiagram3250)
            .bindFlatFil3250(flatFilText3250,r)
        fun f(x: Double): String =
            if (x.isFinite()) String.format(Locale.US, "%.2f", x) else "-"

        findViewById<TextView>(R.id.tvBridgeEvaluation3250).visibility=View.GONE

        fun prefer(primary: Double, fallback: Double): Double =
            if (primary.isFinite()) primary else fallback

        val total3250 =
            if (r.dnpOdMm.isFinite() && r.dnpOiMm.isFinite())
                r.dnpOdMm + r.dnpOiMm
            else Double.NaN

        findViewById<TextView>(R.id.tvOrderDnp).apply {
            visibility = if (orderId.isNullOrBlank()) View.GONE else View.VISIBLE
            text = if (orderId.isNullOrBlank()) ""
                   else getString(R.string.results_order_fmt, orderId)
        }

        findViewById<TextView>(R.id.tvDnpTotal).text =
            getString(R.string.results_mm_fmt, f(total3250))

        fun row(id: Int, label: Int, od: Double, oi: Double) {
            val view = findViewById<View>(id)
            view.findViewById<TextView>(R.id.tvRowLabel).setText(label)
            view.findViewById<TextView>(R.id.tvRowOd).text = f(od)
            view.findViewById<TextView>(R.id.tvRowOi).text = f(oi)
        }

        row(R.id.rowDnp, R.string.results_row_dnp, r.dnpOdMm, r.dnpOiMm)
        row(R.id.rowHeight, R.string.results_row_height, r.altOdMm, r.altOiMm)
        row(R.id.rowDiam, R.string.results_row_diam, r.diamUtilOdMm, r.diamUtilOiMm)
        // Valores estimados por ojo: fuente única; sin texto repetido debajo del armazón.
        row(R.id.rowVertex3250, R.string.results_row_vertex_estimated,
            r.vertexCalculatedOdMm3250, r.vertexCalculatedOiMm3250)
        findViewById<View>(R.id.rowVertex3250).apply {
            visibility = View.VISIBLE
            findViewById<TextView>(R.id.tvRowLabel).text = "Z (mm) · " +
                getString(R.string.results_row_vertex_estimated)
        }

        if (FacePoseReview3250.enabled(this)) showSweep3250()
        // Experimental nasal corrections remain in the capture audit.
        findViewById<View>(R.id.rowNasalDepth3250).visibility=View.GONE
        findViewById<View>(R.id.rowVertexCorrected3250).visibility=View.GONE

        fun cell(id: Int, label: Int, value: Double, decimals3250: Int = 2) {
            val view = findViewById<View>(id)
            view.findViewById<TextView>(R.id.tvCellLabel).setText(label)
            view.findViewById<TextView>(R.id.tvCellValue).text =
                if(value.isFinite())String.format(resources.configuration.locales[0],
                    "%.${decimals3250}f",value)
                else getString(R.string.results_value_unverified)
        }

        cell(R.id.cellA, R.string.results_frame_a,
            prefer(r.filHboxMm3250, r.anchoMm))
        cell(R.id.cellB, R.string.results_frame_b,
            prefer(r.filVboxMm3250, r.altoMm))
        cell(R.id.cellDiag, R.string.results_frame_diag,
            prefer(r.filEyeSizeMm3250, r.diagMayorMm))

        // Two independent PHYSICAL Precal bridge labels.
        // No fallback to FACE raw bridge, FIL curve or symmetry.
        cell(R.id.cellBridge, R.string.results_frame_bridge_nominal,
            r.puenteNominalMm3250,0)
        cell(R.id.cellBridgeOma, R.string.results_frame_bridge_oma,
            r.puenteOmaFisicoMm3250,1)

    }
    private fun buildMetricsText(r: MeasurementResult, orderId: String?): String {
        fun f(x: Double) = if (x.isFinite()) String.format(Locale.US, "%.2f", x) else "-"

        fun prefer(primary: Double, fallback: Double): Double {
            return if (primary.isFinite()) primary else fallback
        }

        val hboxMm = prefer(r.filHboxMm3250, r.anchoMm)
        val vboxMm = prefer(r.filVboxMm3250, r.altoMm)
        val eyeSizeMm = prefer(r.filEyeSizeMm3250, r.diagMayorMm)

        val dnpTotalMm =
            if (r.dnpOdMm.isFinite() && r.dnpOiMm.isFinite()) (r.dnpOdMm + r.dnpOiMm) else Double.NaN

        return buildString {
            // 1) A / B / Diag desde FIL
            appendLine(
                getString(
                    R.string.results_line_main_fmt,
                    f(hboxMm),
                    f(vboxMm),
                    f(eyeSizeMm)
                )
            )

            val missingBridge3250=getString(R.string.results_value_unverified)
            appendLine(getString(R.string.results_line_bridge_nominal_fmt,
                if(r.puenteNominalMm3250.isFinite())
                    r.puenteNominalMm3250.toInt().toString()
                else missingBridge3250))
            appendLine(getString(R.string.results_line_bridge_oma_fmt,
                if(r.puenteOmaFisicoMm3250.isFinite())
                    String.format(resources.configuration.locales[0],
                        "%.1f",r.puenteOmaFisicoMm3250)
                else missingBridge3250))

            // 3) DNP total desde foto
            appendLine(getString(R.string.results_line_dnp_total_fmt, f(dnpTotalMm)))

            // 4-5) DNP por ojo desde foto
            appendLine(getString(R.string.results_line_dnp_od_fmt, f(r.dnpOdMm)))
            appendLine(getString(R.string.results_line_dnp_oi_fmt, f(r.dnpOiMm)))

            // 6) Alturas desde foto
            appendLine(getString(R.string.results_line_alt_fmt, f(r.altOdMm), f(r.altOiMm)))

            // 7) Diametros utiles
            appendLine(getString(R.string.results_line_diam_fmt, f(r.diamUtilOdMm), f(r.diamUtilOiMm)))

            // 8) Numero guardado al guardar el FIL
            if (!orderId.isNullOrBlank()) {
                append(getString(R.string.results_line_saved_number_fmt, orderId))
            }
        }
    }
}


