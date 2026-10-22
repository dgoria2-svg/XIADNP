package com.dg.precaldnp.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** Regression guard for approved results; no experimental image audits. */
class V10AuthorizedMetrics3250Test {
    private fun raw3250() = DnpMetrics3250(
        mode3250 = "BINOC",
        pupilSrc = "iris",
        pxPerMmFaceD = 4.8,
        pxPerMmOd3250 = 4.7509,
        pxPerMmOi3250 = 4.9990,
        dnpOdMm = 32.84,
        dnpOiMm = 31.95,
        dnpTotalMm = 64.79,
        npdMm = Double.NaN,
        bridgeMm = 18.0987,
        bridgeOmaMm = 18.0987,
        bridgePupilLineMm = 18.57,
        bridgeDnpMm = 18.57,
        pnOdMm = 25.0,
        pnOiMm = 25.0,
        heightOdMm = 24.0,
        heightOiMm = 24.5,
        diamUtilOdMm = 55.0,
        diamUtilOiMm = 55.0
    )

    @Test fun approvedZAppliesToV10DnpAndOmaBridgeOnly() {
        val raw = raw3250()
        val z = 1.023490986
        val actual = V10DepthPlaneZAudit3250.applyAuthorizedFactors3250(raw, z)
        assertEquals(32.84*z, actual.dnpOdMm, 1e-8)
        assertEquals(31.95*z, actual.dnpOiMm, 1e-8)
        assertEquals(64.79*z, actual.dnpTotalMm, 1e-8)
        assertEquals(18.0987/(2*z-1), actual.bridgeOmaMm, 1e-8)
        assertEquals(actual.bridgeOmaMm, actual.bridgeMm, 1e-8)
        // Nothing else is shifted, neither stored photo nor OMA geometry.
        assertEquals(raw.bridgePupilLineMm, actual.bridgePupilLineMm, 0.0)
        assertEquals(raw.bridgeDnpMm, actual.bridgeDnpMm, 0.0)
        assertEquals(raw.pxPerMmOd3250, actual.pxPerMmOd3250, 0.0)
        assertEquals(raw.pxPerMmOi3250, actual.pxPerMmOi3250, 0.0)
        assertEquals(raw.heightOdMm, actual.heightOdMm, 0.0)
        assertEquals(raw.pnOdMm, actual.pnOdMm, 0.0)
        assertEquals(18.0987, raw.bridgeOmaMm, 0.0)
    }

    @Test fun missingZReturnsUnmodifiedV10() {
        val raw = raw3250()
        assertSame(raw, V10DepthPlaneZAudit3250.applyAuthorizedFactors3250(raw,1.0))
        assertSame(raw, V10DepthPlaneZAudit3250.applyAuthorizedFactors3250(raw,Double.NaN))
    }

    @Test fun automaticAndManualUseSameFormulaOnNewRawGeometry() {
        val original=raw3250()
        val factor=1.023490986
        val automatic=V10DepthPlaneZAudit3250.applyPrimaryZ3250(
            original, V10DepthPlaneZAudit3250.Result3250(
                available3250=true, reason3250="ok_metrics_authorized",
                factorZ3250=factor
            )
        )
        val manual=V10DepthPlaneZAudit3250.applyAuthorizedFactors3250(
            original.copy(bridgeOmaMm=17.99,bridgeMm=17.99),factor
        )
        assertEquals(automatic.dnpTotalMm,manual.dnpTotalMm,1e-8)
        assertEquals(17.99/(2*factor-1),manual.bridgeOmaMm,1e-8)
        // A second manual BOX recomputation starts again from raw, not from
        // the already converted 'automatic' value.
        assertEquals(18.0987/(2*factor-1), automatic.bridgeMm,1e-8)
    }
}
