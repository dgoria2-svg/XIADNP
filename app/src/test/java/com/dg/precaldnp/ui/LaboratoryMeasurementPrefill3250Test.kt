package com.dg.precaldnp.ui

import com.dg.precaldnp.model.MeasurementResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaboratoryMeasurementPrefill3250Test {
    private fun sample3250() = MeasurementResult(
        annotatedPath="",originalPath="",anchoMm=54.0,altoMm=36.0,
        diagMayorMm=56.0,diamUtilOdMm=55.0,diamUtilOiMm=55.0,
        dnpOdMm=31.25,dnpOiMm=31.75,altOdMm=20.35,altOiMm=21.25,
        puenteMm=17.0,metricStatusOd3250="OFFICIAL_VALID",
        metricStatusOi3250="OFFICIAL_VALID",
        metricSourceOd3250="WORKMASK_FINAL_POSE_INVERSE",
        metricSourceOi3250="WORKMASK_FINAL_POSE_INVERSE"
    )

    @Test fun verifiedResultComesAcrossPrecisely3250() {
        val p3250=LaboratoryMeasurementPrefill3250.from3250(sample3250())
        assertEquals(31.25,p3250.od3250.dnpMm3250!!,0.0001)
        assertEquals(31.75,p3250.oi3250.dnpMm3250!!,0.0001)
        assertEquals(20.35,p3250.od3250.heightMm3250!!,0.0001)
        assertEquals(21.25,p3250.oi3250.heightMm3250!!,0.0001)
        assertFalse(p3250.hasProvisional3250)
        assertFalse(p3250.hasMissing3250)
    }

    @Test fun manuallyRecomputedExperimentalResultPrefillsAsProvisional3250() {
        val m3250=sample3250().copy(
            dnpOdMm=30.67,altOdMm=19.85,
            metricStatusOd3250="MANUAL_EXPERIMENTAL_COMMON_POSE")
        val p3250=LaboratoryMeasurementPrefill3250.from3250(m3250)
        assertEquals(30.67,p3250.od3250.dnpMm3250!!,0.0001)
        assertEquals(19.85,p3250.od3250.heightMm3250!!,0.0001)
        assertTrue(p3250.hasProvisional3250)
    }

    @Test fun noNumericCaptureResultIsNotInvented3250() {
        val m3250=sample3250().copy(
            dnpOdMm=Double.NaN,dnpOiMm=Double.NaN,
            altOdMm=Double.NaN,altOiMm=Double.NaN,
            metricStatusOd3250="UNAVAILABLE",
            metricStatusOi3250="UNAVAILABLE")
        val p3250=LaboratoryMeasurementPrefill3250.from3250(m3250)
        assertNull(p3250.od3250.dnpMm3250)
        assertNull(p3250.oi3250.heightMm3250)
        assertFalse(p3250.hasProvisional3250)
        assertTrue(p3250.hasMissing3250)
    }

    @Test fun mirrorCannotPopulateMissingEye3250() {
        val m3250=sample3250().copy(
            metricStatusOi3250="MIRRORED_BRIDGE_ONLY",
            metricSourceOi3250="MIRROR_BRIDGE",
            dnpOiMm=32.0,altOiMm=20.0)
        val p3250=LaboratoryMeasurementPrefill3250.from3250(m3250)
        assertEquals(31.25,p3250.od3250.dnpMm3250!!,0.0001)
        assertNull(p3250.oi3250.dnpMm3250)
        assertNull(p3250.oi3250.heightMm3250)
        assertTrue(p3250.hasMissing3250)
    }

    @Test fun incompleteFinityMayPrefillJustDnpAndRequireReview3250() {
        val m3250=sample3250().copy(
            altOdMm=Double.NaN,
            metricStatusOd3250="MANUAL_EXPERIMENTAL_COMMON_POSE")
        val p3250=LaboratoryMeasurementPrefill3250.from3250(m3250)
        assertEquals(31.25,p3250.od3250.dnpMm3250!!,0.0001)
        assertNull(p3250.od3250.heightMm3250)
        assertTrue(p3250.hasMissing3250)
        assertTrue(p3250.hasProvisional3250)
    }
}
