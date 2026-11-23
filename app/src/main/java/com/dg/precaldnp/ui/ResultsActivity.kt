package com.dg.precaldnp.ui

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
        private const val STATE_RESULT = "state_result"

        // RAW (still original que querÃ©s conservar)
        const val KEY_IMAGE_URI = "KEY_IMAGE_URI"

        // DEBUG (por si querÃ©s ver dumps)
        const val EXTRA_DEBUG_URI_3250 = "EXTRA_DEBUG_URI_3250"

        const val EXTRA_MANUAL_BOX_SESSION_3250 = "EXTRA_MANUAL_BOX_SESSION_3250"
        const val EXTRA_MATCHNET_BINARIES_PATH_3250 = "EXTRA_MATCHNET_BINARIES_PATH_3250"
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
    private var matchDebugToggle3250: Button? = null
    private var manualSessionPath3250: String? = null
    private var automaticBaseResult3250: MeasurementResult? = null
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
            PrecalAnalytics3250.track3250(this, "dnp_ajuste_aplicado", "dnp", "ok")
            data3250.getStringExtra(ManualBoxActivity3250.EXTRA_FINAL_SESSION_3250)?.let {
                manualSessionPath3250=it
            }
            shareUri = updatedUri3250
            updatedUri3250.path?.let { cleanupOnExit3250.add(it) }
            iv.setImageDrawable(null)
            iv.setImageURI(updatedUri3250)
            matchDebugToggle3250?.visibility = View.GONE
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
        val matchnetPath3250 = intent.getStringExtra(EXTRA_MATCHNET_BINARIES_PATH_3250)
        val btnExportMatchnet3250 = findViewById<Button>(R.id.btnExportFaceBinaryTraining3250)
        btnExportMatchnet3250.isEnabled = !matchnetPath3250.isNullOrBlank()
        btnExportMatchnet3250.setOnClickListener {
            val path3250 = matchnetPath3250 ?: return@setOnClickListener
            try {
                FaceBinaryTrainingExport3250.share3250(this, path3250)
            } catch (t3250: Exception) {
                Log.e(TAG, "MATCHNET_EXPORT_SHARE3250 failed=true", t3250)
                Toast.makeText(this, "No se pudo compartir el ZIP: ${t3250.message}", Toast.LENGTH_LONG).show()
            }
        }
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

        // 2) Imagen oficial y fuente original, sin previews de comparativos.
        val rawExtra = intent.getStringExtra(KEY_IMAGE_URI)
        val dbgExtra = intent.getStringExtra(EXTRA_DEBUG_URI_3250)
        val rawUri = parseUriForView(rawExtra)
        val dbgUri = parseUriForView(dbgExtra)

        // 3) URIs desde MeasurementResult (ANNOTATED/ORIGINAL)
        val annotatedUri = parseUriForView(result?.annotatedPath)
        val originalUri = parseUriForView(result?.originalPath)

        // 4) Experimental live matching is shown FIRST, not hidden in a file.
        // The official annotated result is still kept separately for sharing.
        val liveMatchUri3250 = dbgUri?.takeIf {
            it.path?.endsWith("/matchnet_live/matchnet_y_preview.png") == true
        }
        val imgUriForView: Uri? =
            liveMatchUri3250 ?: annotatedUri ?: rawUri ?: originalUri ?: dbgUri

        // 5) SHARE: conserva el resultado oficial confirmado.
        shareUri = annotatedUri ?: rawUri ?: originalUri ?: dbgUri

        Log.d(
            TAG,
            "RESULTS_INPUT3250 " +
                    "hasResult=${result != null} " +
                    "annotated=${result?.annotatedPath ?: "null"} " +
                    "original=${result?.originalPath ?: "null"} " +
                    "raw=${rawExtra ?: "null"} " +
                    "view=${imgUriForView ?: "null"}"
        )

        // 6) UI
        bindUi(
            imgUri = imgUriForView,
            rawExtra = rawExtra,
            dbgExtra = dbgExtra
        )
        if (liveMatchUri3250 != null) {
            var previewUri3250: Uri = liveMatchUri3250
            val officialUri3250 = annotatedUri ?: rawUri ?: originalUri
            val frame3250 = findViewById<android.widget.FrameLayout>(R.id.framePreviewDnp)
            if (officialUri3250 != null) {
                val toggle3250 = Button(this).apply {
                    text = "Ver foto"
                    textSize = 12f
                    alpha = .90f
                }
                val params3250 = android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                    android.view.Gravity.BOTTOM or android.view.Gravity.END
                )
                frame3250.addView(toggle3250, params3250)
                matchDebugToggle3250 = toggle3250
                toggle3250.setOnClickListener {
                    previewUri3250 = if (previewUri3250 == liveMatchUri3250)
                        officialUri3250 else liveMatchUri3250
                    iv.setImageDrawable(null)
                    iv.setImageURI(previewUri3250)
                    toggle3250.text = if (previewUri3250 == liveMatchUri3250)
                        "Ver foto" else "Ver match"
                }
            }
            iv.contentDescription = "Matching Precal y Face. Tocar para ampliar"
            iv.setOnClickListener {
                val dialog3250 = android.app.Dialog(this)
                val zoom3250 = ImageView(this).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageURI(previewUri3250)
                }
                dialog3250.setContentView(zoom3250)
                dialog3250.show()
                dialog3250.window?.setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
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


