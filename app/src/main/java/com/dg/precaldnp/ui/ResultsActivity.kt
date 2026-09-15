package com.dg.precaldnp.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.dg.precaldnp.R
import com.dg.precaldnp.model.MeasurementResult
import java.io.File
import java.util.Locale

@Suppress("DEPRECATION")
class ResultsActivity : ComponentActivity() {

    companion object {
        const val KEY_RESULT = "key_measurement_result"
        private const val STATE_RESULT = "state_result"

        // RAW (still original que querés conservar)
        const val KEY_IMAGE_URI = "KEY_IMAGE_URI"

        // DEBUG (por si querés ver dumps)
        const val EXTRA_DEBUG_URI_3250 = "EXTRA_DEBUG_URI_3250"

        // ✅ order id (solo para mostrar en texto)
        const val EXTRA_ORDER_ID_3250 = "extra_order_id_3250"
    }

    private var result: MeasurementResult? = null
    private var shareUri: Uri? = null

    private lateinit var iv: ImageView
    private lateinit var tvMetrics: TextView
    private lateinit var btnShare: Button
    private lateinit var btnNext: Button

    private var orderId3250: String? = null
    private var cleanupOnExit3250: List<String> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_results)
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootResults))

        iv = findViewById(R.id.ivResult)
        tvMetrics = findViewById(R.id.tvMetrics)
        btnShare = findViewById(R.id.btnShare)
        btnNext = findViewById(R.id.btnNext)

        // ✅ order id (viene del launcher, NO del pipeline)
        orderId3250 = intent.getStringExtra(EXTRA_ORDER_ID_3250)

        cleanupOnExit3250 =
            intent.getStringArrayListExtra(
                DnpFaceCaptureActivity.EXTRA_CLEANUP_ON_EXIT_3250
            )?.toList().orEmpty()

        // 1) Resultado (puede ser null, NO cerramos la pantalla)
        result = savedInstanceState?.getParcelable(STATE_RESULT) ?: run {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(KEY_RESULT, MeasurementResult::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(KEY_RESULT)
            }
        }

        // 2) Extras de imagen (RAW/DEBUG)
        val rawExtra = intent.getStringExtra(KEY_IMAGE_URI)
        val dbgExtra = intent.getStringExtra(EXTRA_DEBUG_URI_3250)

        val rawUri = parseUriForView(rawExtra)
        val dbgUri = parseUriForView(dbgExtra)

        // 3) URIs desde MeasurementResult (ANNOTATED/ORIGINAL)
        val annotatedUri = parseUriForView(result?.annotatedPath)
        val originalUri = parseUriForView(result?.originalPath)

        // 4) Qué mostramos: ANNOTATED > RAW > ORIGINAL > DEBUG
        val imgUriForView: Uri? = annotatedUri ?: rawUri ?: originalUri ?: dbgUri

        // 5) Qué compartimos: ANNOTATED > RAW > ORIGINAL > DEBUG
        shareUri = annotatedUri ?: rawUri ?: originalUri ?: dbgUri

        // 6) UI
        bindUi(
            imgUri = imgUriForView,
            rawExtra = rawExtra,
            dbgExtra = dbgExtra
        )

        btnShare.setOnClickListener {
            val u = shareUri ?: return@setOnClickListener
            val shareable = toShareableUri(u) ?: return@setOnClickListener

            val text = buildMetricsTextOrDebug(
                r = result,
                rawExtra = rawExtra,
                dbgExtra = dbgExtra,
                viewUri = imgUriForView,
                shareUri = u,
                orderId = orderId3250
            )

            // fallback silencioso
            copyToClipboard(text)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = contentResolver.getType(shareable) ?: "image/*"
                putExtra(Intent.EXTRA_STREAM, shareable)
                putExtra(Intent.EXTRA_TEXT, text)
                putExtra(Intent.EXTRA_SUBJECT, getString(R.string.results_share_annotated_title))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newRawUri(getString(R.string.common_clipdata_measurement_label), shareable)
            }

            startActivity(
                Intent.createChooser(
                    shareIntent,
                    getString(R.string.results_share_annotated_title)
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
            cleanupOnExit3250 = emptyList()
        }

        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        result?.let { outState.putParcelable(STATE_RESULT, it) }
    }

    private fun bindUi(imgUri: Uri?, rawExtra: String?, dbgExtra: String?) {
        iv.contentDescription = getString(R.string.results_image_cd)

        // reset para evitar “cache visual” raro en algunos devices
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

        btnShare.isEnabled = (shareUri != null)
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

    private fun copyToClipboard(text: String) {
        try {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.common_clipboard_results_label), text))
        } catch (_: Throwable) { }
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

            // 2) Puentes desde foto
            appendLine(getString(R.string.results_line_bridge_fmt, f(prefer(r.puenteOmaMm3250, r.puenteMm))))
            appendLine(getString(R.string.results_line_bridge_dnp_fmt, f(r.puenteDnpMm3250)))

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
