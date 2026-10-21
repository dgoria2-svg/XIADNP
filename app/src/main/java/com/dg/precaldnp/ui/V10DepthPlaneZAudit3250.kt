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
 * Experimento independiente: PUENTE 2Z significa duplicar solamente el
 * exceso de perspectiva: Z2 = 1 + 2*(Z-1), NO multiplicar Z por dos.
 *
 * Z de FaceLandmarker es RELATIVO, NO milimetros ni distancia fisica
 * medida aro-pupila. No modificar mediciones oficiales / FIL / OMA / BOX.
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
     * Autoridad EXPERIMENTAL de métricas (no modifica la pose V10).
     * DNP usa escala pupilar V10/Z por ojo y conserva su asimetria.
     * El puente usa las paredes FOTO V10, no la separación heredada OMA,
     * y escala V10*Z. 2Z sigue siendo contrafactual de log hasta
     * comprobar estabilidad de varias capturas.
     *
     * Si el Z de FaceLandmarker no es utilizable, no modificamos
     * absolutamente ninguna metrica; devolvemos V10 original.
     */
    fun applyPrimaryZ3250(
        baseline3250: DnpMetrics3250,
        audit3250: Result3250
    ): DnpMetrics3250 {
        if (!audit3250.available3250) return baseline3250
        val factor3250 = audit3250.factorZ3250
        if (!factor3250.isFinite() || factor3250 <= 1.0 || factor3250 > 1.20) {
            return baseline3250
        }
        fun scaled3250(mm3250: Double): Double =
            if (mm3250.isFinite()) mm3250 * factor3250 else mm3250
        val od3250 = scaled3250(baseline3250.dnpOdMm)
        val oi3250 = scaled3250(baseline3250.dnpOiMm)
        val total3250 = if (od3250.isFinite() && oi3250.isFinite()) {
            od3250 + oi3250
        } else baseline3250.dnpTotalMm
        val photoBridge3250 = audit3250.bridgePhotoZ3250
        val acceptedBridge3250 = photoBridge3250.isFinite() && photoBridge3250 > 0.0
        return baseline3250.copy(
            dnpOdMm = od3250,
            dnpOiMm = oi3250,
            dnpTotalMm = total3250,
            npdMm = scaled3250(baseline3250.npdMm),
            bridgeMm = if (acceptedBridge3250) photoBridge3250 else baseline3250.bridgeMm,
            bridgePupilLineMm = if (acceptedBridge3250) photoBridge3250
                else baseline3250.bridgePupilLineMm
            // bridgeOmaMm, bridgeDnpMm, PN, alturas y escala V10
            // se dejan INTACTOS por ser mediciones con otra semantica.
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
            reason3250 = "ok_audit_only",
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
