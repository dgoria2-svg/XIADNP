package com.dg.precaldnp.ui.share

import android.content.Context
import android.util.Log
import com.dg.precaldnp.model.MeasurementResult
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

object DnpOmaExporter3250 {

    fun create3250(
        ctx3250: Context,
        result3250: MeasurementResult,
        orderId3250: String?,
        sourceFilText3250: String
    ): File? {
        // The working JOB is numeric by contract. Never invent a "DNP" order
        // or silently modify the identifier used by an edging machine.
        val safeOrder3250 = orderId3250?.trim()
            ?.takeIf { it.matches(Regex("^[0-9]+$")) }
            ?: return null

        val dir3250 =
            File(ctx3250.cacheDir, "dnp_share_3250").apply {
                mkdirs()
            }

        // One machine-ready filename, no RAW / DNP / estimation suffixes.
        val file3250 = File(dir3250, "${safeOrder3250}.oma")

        return try {
            val oma3250 =
                buildOma3250(
                    result3250 = result3250,
                    orderId3250 = safeOrder3250,
                    sourceFilText3250 = sourceFilText3250
                )

            file3250.writeText(
                oma3250,
                Charsets.US_ASCII
            )

            file3250

        } catch (t3250: Throwable) {
            // Never hide the reason why the final OMA could not be generated.
            Log.e("DNP_OMA_EXPORT3250", "create_failed order=$safeOrder3250 fallback=false", t3250)
            runCatching { file3250.delete() }
            null
        }
    }

    internal fun buildOma3250(
        result3250: MeasurementResult,
        orderId3250: String,
        sourceFilText3250: String
    ): String {
        val tracingLines3250 =
            sourceFilText3250
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .filter { line3250 ->
                    val label3250 =
                        line3250
                            .substringBefore('=')
                            .trim()
                            .uppercase(Locale.US)

                    label3250 == "TRCFMT" ||
                        label3250 == "R" ||
                        label3250 == "A"
                }
                .toList()

        require(
            tracingLines3250.any {
                it.startsWith(
                    "TRCFMT=",
                    ignoreCase = true
                )
            }
        ) {
            "missing_trcfmt"
        }

        require(
            tracingLines3250.any {
                it.startsWith(
                    "R=",
                    ignoreCase = true
                )
            }
        ) {
            "missing_radius_data"
        }

        val hbox3250 =
            prefer3250(
                result3250.filHboxMm3250,
                result3250.anchoMm
            )

        val vbox3250 =
            prefer3250(
                result3250.filVboxMm3250,
                result3250.altoMm
            )

        val fed3250 =
            prefer3250(
                result3250.filEyeSizeMm3250,
                result3250.diagMayorMm
            )

        val circ3250 =
            result3250.filCircMm3250

        // OMA/VCA record semantics:
        // EYESIZ: nominal frame eye size, integer (HBOX, not FED).
        // BRGSIZ: nominal frame bridge, integer.
        // DBL: numeric spacing requested for the machine, here the
        // validated, NASALLY COMPENSATED physical value.
        // Never silently substitute the FACE raw gap when missing.
        require(hbox3250.isFinite() && hbox3250 > 0.0) {
            "missing_precal_hbox_for_eyesiz"
        }
        val eyeSize3250 = hbox3250.roundToInt()
        require(eyeSize3250 > 0) { "invalid_nominal_eyesiz" }

        val bridgeNominal3250 = result3250.puenteNominalMm3250
        require(bridgeNominal3250.isFinite() &&
            bridgeNominal3250 > 0.0 &&
            bridgeNominal3250 == bridgeNominal3250.roundToInt().toDouble()) {
            "missing_verified_physical_nominal_bridge"
        }
        val bridgeOmaPhysical3250 = result3250.puenteOmaFisicoMm3250
        require(bridgeOmaPhysical3250.isFinite() &&
            bridgeOmaPhysical3250 > 0.0 &&
            bridgeOmaPhysical3250 <= bridgeNominal3250 + 0.5) {
            "missing_verified_physical_oma_bridge"
        }
        // The OMA file must carry the same 1-decimal value as the UI/PDF.
        val dblText3250 = String.format(Locale.US,"%.1f",bridgeOmaPhysical3250)
        val dbl3250 = dblText3250.toDouble()
        val mpd3250 = hbox3250 + dbl3250

        return buildString {
            appendLine("REQ=FIL")
            appendLine("JOB=\"${orderId3250}\"")
            appendLine("STATUS=0")

            tracingLines3250
                .forEach(::appendLine)

            appendMetric3250(
                label3250 = "HBOX",
                value3250 = hbox3250
            )

            appendMetric3250(
                label3250 = "VBOX",
                value3250 = vbox3250
            )

            appendMetric3250(
                label3250 = "FED",
                value3250 = fed3250
            )

            appendMetric3250(
                label3250 = "CIRC",
                value3250 = circ3250
            )

            appendLine("EYESIZ=$eyeSize3250")
            appendLine("BRGSIZ=${bridgeNominal3250.roundToInt()}")
            appendLine("DBL=$dblText3250")

            appendMetric3250(
                label3250 = "MPD",
                value3250 = mpd3250
            )

            appendChiralMetric3250(
                label3250 = "IPD",
                right3250 = result3250.dnpOdMm,
                left3250 = result3250.dnpOiMm
            )

            appendChiralMetric3250(
                label3250 = "OCHT",
                right3250 = result3250.altOdMm,
                left3250 = result3250.altOiMm
            )

            appendLine("FDSRC=1")
        }
    }

    private fun StringBuilder.appendMetric3250(
        label3250: String,
        value3250: Double
    ) {
        if (!value3250.isFinite()) {
            return
        }

        appendLine(
            "${label3250}=" +
                String.format(
                    Locale.US,
                    "%.2f",
                    value3250
                )
        )
    }

    private fun StringBuilder.appendChiralMetric3250(
        label3250: String,
        right3250: Double,
        left3250: Double
    ) {
        when {
            right3250.isFinite() &&
                left3250.isFinite() -> {
                appendLine(
                    "${label3250}=" +
                        String.format(
                            Locale.US,
                            "%.2f;%.2f",
                            right3250,
                            left3250
                        )
                )
            }

            right3250.isFinite() -> {
                appendLine(
                    "${label3250}=" +
                        String.format(
                            Locale.US,
                            "%.2f;",
                            right3250
                        )
                )
            }

            left3250.isFinite() -> {
                appendLine(
                    "${label3250}=;" +
                        String.format(
                            Locale.US,
                            "%.2f",
                            left3250
                        )
                )
            }
        }
    }

    private fun prefer3250(
        primary3250: Double,
        fallback3250: Double
    ): Double =
        if (primary3250.isFinite()) {
            primary3250
        } else {
            fallback3250
        }
}

