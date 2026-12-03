package com.dg.precaldnp.model

import android.os.Parcelable
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize

@Parcelize
data class MeasurementResult(
    val annotatedPath: String,
    val originalPath: String,

    // Métricas que muestra ResultsActivity
    val anchoMm: Double,
    val altoMm: Double,
    val diagMayorMm: Double, // en este flujo: DIAG = FED

    // Diámetros útiles por ojo
    val diamUtilOdMm: Double,
    val diamUtilOiMm: Double,

    // DNP por ojo
    val dnpOdMm: Double,
    val dnpOiMm: Double,

    // Alturas pupila→borde inferior
    val altOdMm: Double,
    val altOiMm: Double,

    // Puente
    val puenteMm: Double,
    val puenteOmaMm3250: Double = Double.NaN,
    val puentePupilLineMm3250: Double = Double.NaN,
    val puenteDnpMm3250: Double = Double.NaN,
    val puenteRawMm3250: Double = Double.NaN,
    val bridgeSource3250: String = "UNAVAILABLE",

    // ---------------- 3250 extras ----------------
    // Escala FINAL usada para el render (mm -> px)
    val pxPerMmFace3250: Double = Double.NaN,
    val pxPerMmOd3250: Double = Double.NaN,
    val pxPerMmOi3250: Double = Double.NaN,

    // Métricas del FIL
    val filHboxMm3250: Double = Double.NaN,
    val filVboxMm3250: Double = Double.NaN,
    val filDblMm3250: Double = Double.NaN,


    // LEGACY: este campo hoy transporta FED del FIL
    val filEyeSizeMm3250: Double = Double.NaN,

    val filCircMm3250: Double = Double.NaN,

    // Stats útiles para depurar ARC-FIT
    val arcFitRotDeg3250: Double = Double.NaN,
    val arcFitRmsPx3250: Double = Double.NaN,
    val arcFitUsedSamples3250: Int = 0,

    val metricStatusOd3250: String = "",
    val metricStatusOi3250: String = "",
    val metricSourceOd3250: String = "",
    val metricSourceOi3250: String = "",
    val metricReasonOd3250: String = "",
    val metricReasonOi3250: String = "",

    // Z aprobado de esta captura. Transportado por Parcelable para que
    // el BOX manual pueda recalcular V10 bruto y aplicar la MISMA conversion
    // una sola vez (1.0 = sin profundidad utilizable).
    val metricZFactor3250: Double = 1.0,
    val relativeDepthZ3250: Double = Double.NaN,
    val irisBridgeEstimatedMm3250: Double = Double.NaN,
    // True posterior lens–corneal vertex distance. Never populate from relative MediaPipe Z.
    val vertexDistanceMm3250: Double = Double.NaN,
    // Calculated iris-to-nasal-bridge depth proxy; not measured cornea-to-lens distance.
    val vertexCalculatedOdMm3250: Double = Double.NaN,
    val vertexCalculatedOiMm3250: Double = Double.NaN,
    val vertexCalculationSource3250: String = "UNAVAILABLE",
    val zResearchCapture3250: String = "",
    val zResearchMetrics3250: String = "",
    // Physical Precal bridge display only; independent of the FACE bridge.
    // Keep these last and nullable (NaN) for legacy/manual snapshots.
    val puenteNominalMm3250: Double = Double.NaN,
    val puenteOmaFisicoMm3250: Double = Double.NaN,
    // Optical spacing from the ORIGINAL flat Precal FIL only, for PDF
    // placement. Never substitute Z-compensated FACE metric spacing.
    val puenteFilPlanoMm3250: Double = Double.NaN,
    // Same-capture Precal paper-relative nasal depth; experimental offset, not physical lens thickness.
    val nasalDepthOdMm3250: Double = Double.NaN,
    val nasalDepthOiMm3250: Double = Double.NaN
) : Parcelable {

    // Alias semántico correcto
    @IgnoredOnParcel
    val filFedMm3250: Double
        get() = filEyeSizeMm3250
}


