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
        bridgeSource3250 = "XY_MIRROR_ESTIMATE", metricZFactor3250 = 1.05)

    @Test fun omaBridgeMatchesTheRawBridgeDisplayedInResults() {
        val fil = "TRCFMT=1;4;U;R;F\nR=1000;1000;1000;1000\n"
        val file = requireNotNull(DnpOmaExporter3250.create3250(RuntimeEnvironment.getApplication(), result(), "fixture", fil))
        try {
            val lines = file.readLines()
            assertEquals("DBL=16.00", lines.single { it.startsWith("DBL=") })
            assertTrue("Qualification must travel with the OMA", file.name.contains("XY_ESTIMATE"))
            assertEquals("IPD=32.00;", lines.single { it.startsWith("IPD=") })
            assertTrue(lines.contains("TRCFMT=1;4;U;R;F"))
            assertTrue(lines.contains("R=1000;1000;1000;1000"))
        } finally { file.delete() }
    }

    @Test fun missingRawBridgeDoesNotExportTheZVariantAsItsReplacement() {
        val file = requireNotNull(DnpOmaExporter3250.create3250(RuntimeEnvironment.getApplication(),
            result(Double.NaN), "missing", "TRCFMT=1;4;U;R;F\nR=1000;1000;1000;1000\n"))
        try {
            assertFalse(file.readLines().any { it.startsWith("DBL=") || it.startsWith("MPD=") })
        } finally { file.delete() }
    }
}
