package com.dg.precaldnp.ui

import com.dg.precaldnp.vision.FaceDepthAudit3250
import java.util.Locale
import kotlin.math.abs

/**
 * Auditoria fotografica de DOS planos referidos a las escalas V10 (OD/OI).
 *
 * V10 define el plano geometrico del aro. La DNP esta detras del aro,
 * por lo tanto necesita MENOS px/mm (V10 / Z) y arroja MAS milimetros.
 * El puente visible puede estar por delante del plano V10, por lo tanto
 * necesita MAS px/mm (V10 * Z) y arroja MENOS milimetros.
 *
 * Regla autorizada para puente OMA: 2Z significa duplicar solamente el
 * exceso de perspectiva: Z2 = 1 + 2*(Z-1), NO multiplicar Z por dos.
 *
 * Z de FaceLandmarker es RELATIVO, NO milimetros ni distancia fisica
 * medida aro-pupila. Se usa la misma conversion en automatico y BOX manual.
 */
internal object V10DepthPlaneZAudit3250 {
    private fun fmt3250(value3250: Double): String =
        if (value3250.isFinite()) String.format(Locale.US, "%.5f", value3250)
        else "NaN"

    data class Result3250(
        val available3250: Boolean,
        val reason3250: String,
        val factorZ3250: Double = Double.NaN,
        val factorBridge2Z3250: Double = Double.NaN,
        val pxmmV10Od3250: Double = Double.NaN,
        val pxmmV10Oi3250: Double = Double.NaN,
        val pxmmPupilOd3250: Double = Double.NaN,
        val pxmmPupilOi3250: Double = Double.NaN,
        val pxmmBridgeZOd3250: Double = Double.NaN,
        val pxmmBridgeZOi3250: Double = Double.NaN,
        val pxmmBridge2ZOd3250: Double = Double.NaN,
        val pxmmBridge2ZOi3250: Double = Double.NaN,
        val dnpOdV103250: Double = Double.NaN,
        val dnpOiV103250: Double = Double.NaN,
        val dnpOdZ3250: Double = Double.NaN,
        val dnpOiZ3250: Double = Double.NaN,
        val dnpTotalZ3250: Double = Double.NaN,
        val bridgePhotoV103250: Double = Double.NaN,
        val bridgePhotoZ3250: Double = Double.NaN,
        val bridgePhoto2Z3250: Double = Double.NaN,
        val bridgeOmaUnchanged3250: Double = Double.NaN
    ) {
        fun logLine3250(): String =
            "V10_Z_PLANES_AUDIT3250 available=$available3250 reason=$reason3250 " +
                "source=FACE_STILL_RELATIVE_Z refPlane=V10_RIM " +
                "factorZ=${fmt3250(factorZ3250)} factorBridge2Z=${fmt3250(factorBridge2Z3250)} " +
                "pxmmV10OD=${fmt3250(pxmmV10Od3250)} pxmmV10OI=${fmt3250(pxmmV10Oi3250)} " +
                "pxmmPupilOD=${fmt3250(pxmmPupilOd3250)} pxmmPupilOI=${fmt3250(pxmmPupilOi3250)} " +
                "pxmmBridgeZOD=${fmt3250(pxmmBridgeZOd3250)} pxmmBridgeZOI=${fmt3250(pxmmBridgeZOi3250)} " +
                "pxmmBridge2ZOD=${fmt3250(pxmmBridge2ZOd3250)} pxmmBridge2ZOI=${fmt3250(pxmmBridge2ZOi3250)} " +
                "dnpV10OD=${fmt3250(dnpOdV103250)} dnpV10OI=${fmt3250(dnpOiV103250)} " +
                "dnpZOD=${fmt3250(dnpOdZ3250)} dnpZOI=${fmt3250(dnpOiZ3250)} " +
                "dnpZTotal=${fmt3250(dnpTotalZ3250)} " +
                "bridgePhotoV10=${fmt3250(bridgePhotoV103250)} " +
                "bridgePhotoZ=${fmt3250(bridgePhotoZ3250)} " +
                "bridgePhoto2Z=${fmt3250(bridgePhoto2Z3250)} " +
                "bridgeOmaUnchanged=${fmt3250(bridgeOmaUnchanged3250)} " +
                "isDirectDepthMeasurement=false sourceBridge=V10_PUPIL_LINE " +
                "officialUnchanged=true authority=false"
    }


    /**
     * Regla APROBADA de salida, aplicada UNA sola vez sobre V10 bruto:
     *
     * DNP OD/OI (plano pupilar) = DNP_V10 * Z.
     * Puente OMA V10 (paredes nasales del FIL colocado) = OMA_V10 / (2*Z-1).
     *
     * La escala, pose, contorno, HBOX, FIL, altura y mediciones diagnosticas
     * permanecen en el plano original. Si no hay Z valido se usa V10 bruto.
     * El mismo metodo se usa en resultados automaticos y BOX manual.
     */
    fun applyPrimaryZ3250(
        baseline3250: DnpMetrics3250,
        audit3250: Result3250
    ): DnpMetrics3250 =
        applyAuthorizedFactors3250(
            baseline3250,
            if (audit3250.available3250) audit3250.factorZ3250 else 1.0
        )

    fun applyAuthorizedFactors3250(
        baseline3250: DnpMetrics3250,
        factorZ3250: Double
    ): DnpMetrics3250 {
        if (!factorZ3250.isFinite() || factorZ3250 <= 1.0 ||
            factorZ3250 > 1.20) return baseline3250
        val bridgeFactor2Z3250 = 1.0 + 2.0 * (factorZ3250 - 1.0)
        fun correctedDnp3250(v3250: Double) =
            if (v3250.isFinite()) v3250 * factorZ3250 else v3250

        val dnpOd3250 = correctedDnp3250(baseline3250.dnpOdMm)
        val dnpOi3250 = correctedDnp3250(baseline3250.dnpOiMm)
        val dnpTotal3250 = if (dnpOd3250.isFinite() && dnpOi3250.isFinite())
            dnpOd3250 + dnpOi3250
        else correctedDnp3250(baseline3250.dnpTotalMm)

        // El puente crudo usa las escalas V8/V9 y la separacion nasal MINIMA de V10.
        // Sin compensacion de penetracion FIL; la hipotesis 2Z se conserva aparte.
        // No corregir el puente pupilar ni el DBL escrito en el FIL.
        val rawOma3250 = baseline3250.bridgeOmaMm
        val correctedOma3250 = if (rawOma3250.isFinite() && rawOma3250 > 0.0)
            rawOma3250 / bridgeFactor2Z3250 else rawOma3250

        return baseline3250.copy(
            dnpOdMm = dnpOd3250,
            dnpOiMm = dnpOi3250,
            dnpTotalMm = dnpTotal3250,
            npdMm = correctedDnp3250(baseline3250.npdMm),
            bridgeOmaMm = correctedOma3250,
            bridgeMm = if (correctedOma3250.isFinite() && correctedOma3250 > 0.0)
                correctedOma3250 else baseline3250.bridgeMm
        )
    }

    fun evaluate3250(
        metrics3250: DnpMetrics3250,
        depth3250: FaceDepthAudit3250?
    ): Result3250 {
        if (depth3250?.valid3250 != true) {
            return Result3250(false, "face_z_not_available")
        }

        // Misma hipotesis Z de la auditoria de proyeccion existente.
        // Solo aplica si el delta de MediaPipe es positivo y < 0.20
        // porque NO existe calibracion metrica de esos valores.
        val eyeMeanZ3250 =
            (depth3250.visualLeftIrisZ3250 + depth3250.visualRightIrisZ3250) / 2.0
        val deltaZ3250 = abs(depth3250.bridgeZ3250.toDouble() - eyeMeanZ3250)
        if (!deltaZ3250.isFinite() || deltaZ3250 <= 0.0 || deltaZ3250 >= 0.20) {
            return Result3250(false, "relative_z_outside_audit_range")
        }
        val factorZ3250 = 1.0 + deltaZ3250
        val factor2Z3250 = 1.0 + 2.0 * deltaZ3250

        val odPxmm3250 = metrics3250.pxPerMmOd3250
        val oiPxmm3250 = metrics3250.pxPerMmOi3250
        if (!odPxmm3250.isFinite() || odPxmm3250 <= 0 ||
            !oiPxmm3250.isFinite() || oiPxmm3250 <= 0) {
            return Result3250(false, "v10_scale_invalid")
        }

        // Esta auditoria usa exactamente las distancias/paredes V10
        // ya extraidas de la foto; cambia SOLAMENTE el denominador.
        val bridgePhoto3250 = metrics3250.bridgePupilLineMm
        val dnpOd3250 = metrics3250.dnpOdMm
        val dnpOi3250 = metrics3250.dnpOiMm
        return Result3250(
            available3250 = true,
            reason3250 = "ok_metrics_authorized",
            factorZ3250 = factorZ3250,
            factorBridge2Z3250 = factor2Z3250,
            pxmmV10Od3250 = odPxmm3250,
            pxmmV10Oi3250 = oiPxmm3250,
            pxmmPupilOd3250 = odPxmm3250 / factorZ3250,
            pxmmPupilOi3250 = oiPxmm3250 / factorZ3250,
            pxmmBridgeZOd3250 = odPxmm3250 * factorZ3250,
            pxmmBridgeZOi3250 = oiPxmm3250 * factorZ3250,
            pxmmBridge2ZOd3250 = odPxmm3250 * factor2Z3250,
            pxmmBridge2ZOi3250 = oiPxmm3250 * factor2Z3250,
            dnpOdV103250 = dnpOd3250,
            dnpOiV103250 = dnpOi3250,
            dnpOdZ3250 = dnpOd3250 * factorZ3250,
            dnpOiZ3250 = dnpOi3250 * factorZ3250,
            dnpTotalZ3250 = (dnpOd3250 + dnpOi3250) * factorZ3250,
            // bridgePupilLine = gapOdPx/pxmmV10OD + gapOiPx/pxmmV10OI.
            // Al MULTIPLICAR ambas escalas de puente por el mismo factor,
            // equivale a bridgePupilLine/factor (manteniendo asimetria).
            bridgePhotoV103250 = bridgePhoto3250,
            bridgePhotoZ3250 = bridgePhoto3250 / factorZ3250,
            bridgePhoto2Z3250 = bridgePhoto3250 / factor2Z3250,
            bridgeOmaUnchanged3250 = metrics3250.bridgeOmaMm
        )
    }
}

