package com.dg.precaldnp.ui

import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.ui.share.DnpOmaExporter3250
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class RawBridgeShare3250Test {
    private fun result(raw: Double = 16.0) = MeasurementResult("", "", 42.0, 40.0, 58.0,
        55.0, Double.NaN, 32.0, Double.NaN, 20.0, Double.NaN, 16.0 / 1.1,
        puenteOmaMm3250 = 16.0 / 1.1, puenteRawMm3250 = raw,
        puenteNominalMm3250 = 17.0,
        puenteOmaFisicoMm3250 = if (raw.isFinite()) 16.0 else Double.NaN,
        bridgeSource3250 = "XY_MIRROR_ESTIMATE", metricZFactor3250 = 1.05)

    private val fil = "TRCFMT=1;4;U;R;F\nR=1000;1000;1000;1000\n"

    @Test fun omaNameIsExactlyNumericJobAndRawFilMetadataIsPreserved() {
        val file = requireNotNull(DnpOmaExporter3250.create3250(
            RuntimeEnvironment.getApplication(), result(), "5", fil))
        try {
            val lines = file.readLines()
            assertEquals("5.oma", file.name)
            assertFalse(file.name.contains("RAW", ignoreCase = true))
            assertEquals("JOB=\"5\"", lines.single { it.startsWith("JOB=") })
            // DBL remains the source FIL geometry, never a re-scaled picture.
            assertEquals("DBL=16.00", lines.single { it.startsWith("DBL=") })
            assertEquals("IPD=32.00;", lines.single { it.startsWith("IPD=") })
            assertTrue(lines.contains("TRCFMT=1;4;U;R;F"))
            assertTrue(lines.contains("R=1000;1000;1000;1000"))
        } finally { file.delete() }
    }

    @Test fun missingSourceBridgeDoesNotSubstituteZAdjustedValue() {
        // Contract 2026-11: absent verified physical bridge must abort the OMA,
        // never fill DBL from face, Z compensated, mirrored or raw estimates.
        assertNull(DnpOmaExporter3250.create3250(
            RuntimeEnvironment.getApplication(), result(Double.NaN), "105", fil))
    }

    @Test fun preservesLeadingZerosInJobNumber() {
        val file = requireNotNull(DnpOmaExporter3250.create3250(
            RuntimeEnvironment.getApplication(), result(), "0005", fil))
        try {
            assertEquals("0005.oma", file.name)
            assertTrue(file.readLines().contains("JOB=\"0005\""))
        } finally { file.delete() }
    }

    @Test fun rejectsNonNumericJobInsteadOfInventingFileName() {
        assertNull(DnpOmaExporter3250.create3250(
            RuntimeEnvironment.getApplication(), result(), "RAW_5", fil))
        assertNull(DnpOmaExporter3250.create3250(
            RuntimeEnvironment.getApplication(), result(), null, fil))
    }
}
