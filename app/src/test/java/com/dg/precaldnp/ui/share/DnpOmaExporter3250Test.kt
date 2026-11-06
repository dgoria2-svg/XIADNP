package com.dg.precaldnp.ui.share

import com.dg.precaldnp.model.MeasurementResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DnpOmaExporter3250Test {
    private fun result3250(
        nominal3250: Double = 18.0,
        oma3250: Double = 16.844
    ) = MeasurementResult(
        annotatedPath="", originalPath="",
        anchoMm=52.34, altoMm=39.0, diagMayorMm=57.8,
        diamUtilOdMm=58.0, diamUtilOiMm=58.0,
        dnpOdMm=31.5, dnpOiMm=31.5,
        altOdMm=22.0, altOiMm=22.0,
        puenteMm=18.005, // FACE: intentionally different and NOT authoritative.
        puenteRawMm3250=18.005,
        filHboxMm3250=52.34,
        filVboxMm3250=39.0,
        filEyeSizeMm3250=57.8, // FED: definitely NOT EYESIZ.
        filCircMm3250=151.7,
        puenteNominalMm3250=nominal3250,
        puenteOmaFisicoMm3250=oma3250
    )
    private val trace3250="TRCFMT=1;8;E;R;D\nR=2600;2601;2602;2603;2604;2605;2606;2607;\n"

    @Test fun omaLabelsUseNominalAndPhysicalCompensation() {
        val oma3250=DnpOmaExporter3250.buildOma3250(result3250(),"96",trace3250)
        val lines3250=oma3250.lines()
        assertTrue(lines3250.contains("EYESIZ=52"))
        assertTrue(lines3250.contains("BRGSIZ=18"))
        assertTrue(lines3250.contains("DBL=16.8"))
        assertTrue(lines3250.contains("MPD=69.14"))
        assertTrue(lines3250.contains("FED=57.80"))
        assertFalse(lines3250.contains("EYESIZ=58"))
        assertFalse(lines3250.contains("DBL=18.01"))
        assertEquals(1,lines3250.count{it.startsWith("DBL=")})
        assertEquals(1,lines3250.count{it.startsWith("BRGSIZ=")})
        assertEquals(1,lines3250.count{it.startsWith("EYESIZ=")})
    }

    @Test fun aMissingBilateralPhysicalBridgeCannotSilentlyBecomeFaceBridge() {
        var failed3250=false
        try {
            DnpOmaExporter3250.buildOma3250(result3250(oma3250=Double.NaN),"96",trace3250)
        } catch (_3250:IllegalArgumentException) {
            failed3250=true
        }
        assertTrue(failed3250)
    }

    @Test fun machineJobAndRadiusDataStayUnchanged() {
        val oma3250=DnpOmaExporter3250.buildOma3250(result3250(),"96",trace3250)
        assertTrue(oma3250.startsWith("REQ=FIL\nJOB=\"96\"\nSTATUS=0\n"))
        assertTrue(oma3250.contains("TRCFMT=1;8;E;R;D\n"))
        assertTrue(oma3250.contains("R=2600;2601;2602;2603;2604;2605;2606;2607;\n"))
    }
}
