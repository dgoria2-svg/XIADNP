package com.dg.precaldnp.ui.share

import android.content.Context
import com.dg.precaldnp.model.MeasurementResult
import java.io.File
import java.util.Locale

object DnpOmaExporter3250 {

    fun create3250(
        ctx3250: Context,
        result3250: MeasurementResult,
        orderId3250: String?,
        sourceFilText3250: String
    ): File? {
        val safeOrder3250 =
            orderId3250
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.replace(Regex("[^A-Za-z0-9_-]"), "_")
                ?: "DNP"

        val dir3250 =
            File(ctx3250.cacheDir, "dnp_share_3250").apply {
                mkdirs()
            }

        val file3250 =
            File(
                dir3250,
                "${safeOrder3250}_DNP.oma"
            )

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

        } catch (_: Throwable) {
            runCatching { file3250.delete() }
            null
        }
    }

    private fun buildOma3250(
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

        val dbl3250 =
            prefer3250(
                result3250.puenteOmaMm3250,
                result3250.puenteMm
            )

        val mpd3250 =
            if (
                hbox3250.isFinite() &&
                dbl3250.isFinite()
            ) {
                hbox3250 + dbl3250
            } else {
                Double.NaN
            }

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

            appendMetric3250(
                label3250 = "DBL",
                value3250 = dbl3250
            )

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
            appendLine("FMFR=PRECALDNP")
            appendLine("FRAM=${orderId3250}")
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
