package com.dg.precaldnp.ui

import android.graphics.PointF
import com.dg.precaldnp.facepipeline.seed.GlobalFilRegistration3250
import com.dg.precaldnp.model.MeasurementResult
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.json.JSONObject
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class RawBridgeAuthority3250Test {
    private fun rim(left: Float, right: Float) = List(16) { i ->
        val t = (i % 4) / 4f
        when (i / 4) {
            0 -> PointF(left + (right - left) * t, 60f)
            1 -> PointF(right, 60f + 200f * t)
            2 -> PointF(right - (right - left) * t, 260f)
            else -> PointF(left, 260f - 200f * t)
        }
    }

    private fun pupils(odReal: Boolean, oiReal: Boolean): DnpFacePipeline3250.PupilsMidPack3250 {
        val od = PointF(140f, 160f)
        val oi = PointF(460f, 160f)
        val mid = DnpFacePipeline3250.Midline3250(PointF(300f, 0f), PointF(300f, 319f), "fixture", false)
        return DnpFacePipeline3250.PupilsMidPack3250(od, oi, odReal, oiReal, odReal && oiReal,
            mid, 300f, 160f, od, oi,
            DnpFacePipeline3250.PupilPick(od, oi, odReal, oiReal, "fixture"))
    }

    private fun fit() = DnpFacePipeline3250.FitPack3250(
        pxPerMmFaceD = 5.0, pxPerMmOd3250 = 5f, pxPerMmOi3250 = 5f,
        placedOdUsed = rim(50f, 260f), placedOiUsed = rim(340f, 550f),
        finalBottomOdYpx3250 = 260f, finalBottomOiYpx3250 = 260f,
        metricStatusOd3250 = "OFFICIAL_VALID", metricStatusOi3250 = "OFFICIAL_VALID", dbgPath3250 = null)

    @Test fun rawBridgeUsesIncomingScaleWithoutInsetCompensation() {
        val actual = DnpFaceMetrics3250.computeMetricsFromDimensions3250(
            600, 320, pupils(true, true), fit(), "fixture")
        // Nasal walls are x=260 and x=340: (340-260)/5 = 16 mm.
        assertEquals(16.0, actual.bridgeOmaMm, 1e-6)
        assertEquals(5.0, actual.pxPerMmOd3250, 0.0)
        assertEquals(32.0, actual.dnpOdMm, 1e-6)
    }

    @Test fun observedBridgeDoesNotRequireEitherPupil() {
        val actual = DnpFaceMetrics3250.computeMetricsFromDimensions3250(
            600, 320, pupils(false, false), fit(), "fixture")
        assertEquals("NO_PUPIL", actual.mode3250)
        assertEquals(16.0, actual.bridgeOmaMm, 1e-6)
        assertTrue(actual.dnpOdMm.isNaN())
        assertTrue(actual.dnpOiMm.isNaN())
        assertTrue(actual.heightOdMm.isNaN())
        assertTrue(actual.diamUtilOiMm.isNaN())
    }

    private fun selected(odValid: Boolean, oiValid: Boolean): V10OutputSelection3250.Output3250 {
        fun eye(side: String, valid: Boolean, left: Float, right: Float, pupilX: Float) =
            V10OutputSelection3250.EyeInput3250(
                GlobalFilRegistration3250.Result3250(valid, side, if (valid) "fixture" else "no_evidence",
                    scalePxPerMm3250 = 5f, transformedFilPtsPx3250 = if (valid) rim(left, right) else emptyList()),
                0, 0, PointF(pupilX, 160f))
        return V10OutputSelection3250.select3250(
            eye("OD", odValid, 50f, 260f, 140f), eye("OI", oiValid, 340f, 550f, 460f))
    }

    @Test fun missingEyeDoesNotCreateReflectedFilForMetricsOrDrawing() {
        val output = selected(true, false)
        assertNotNull(output.metricFit3250.placedOdUsed)
        assertNull("Reflected OI is exclusively bridge geometry", output.metricFit3250.placedOiUsed)
        assertTrue(output.metricFit3250.pxPerMmOi3250.isNaN())
        assertNull("No synthetic reflected FIL in drawing either", output.drawableFit3250.placedOiUsed)
        assertNull("No synthetic reflected FIL for bridge", output.bridgeFit3250.placedOiUsed)
    }

    @Test fun failedEyeWithRealPupilStillHasNoOcularMetrics() {
        val actual = DnpFaceMetrics3250.computeMetricsFromDimensions3250(
            600, 320, pupils(true, true), selected(true, false).metricFit3250, "fixture",
            bridgeFit3250 = selected(true, false).bridgeFit3250)
        assertEquals(32.0, actual.dnpOdMm, 1e-6)
        assertTrue(actual.dnpOiMm.isNaN())
        assertTrue(actual.pnOiMm.isNaN())
        assertTrue(actual.heightOiMm.isNaN())
        assertTrue(actual.diamUtilOiMm.isNaN())
        assertTrue(actual.dnpTotalMm.isNaN())
        assertTrue("Single valid FIL cannot establish bilateral bridge", actual.bridgeOmaMm.isNaN())
        assertEquals("UNAVAILABLE", actual.bridgeSource3250)
    }

    @Test fun syntheticStatusCannotBeBypassedWithFiniteDrawingScale() {
        val drawing = fit().copy(metricStatusOi3250 = "MIRRORED_RESCUE",
            fitSourceOi3250 = "V10_RGB11_MIRROR_FROM_OD")
        val actual = DnpFaceMetrics3250.computeMetricsFromDimensions3250(
            600, 320, pupils(true, true), drawing, "fixture")
        assertEquals(32.0, actual.dnpOdMm, 1e-6)
        assertTrue(actual.dnpOiMm.isNaN())
        assertTrue(actual.pnOiMm.isNaN())
        assertTrue(actual.heightOiMm.isNaN())
        assertTrue(actual.diamUtilOiMm.isNaN())
    }

    @Test fun invalidDrawingSeedsDoNotSupplyABridge() {
        val drawing = fit().copy(metricStatusOd3250 = "MANUAL_REQUIRED",
            metricStatusOi3250 = "MANUAL_REQUIRED")
        val actual = DnpFaceMetrics3250.computeMetricsFromDimensions3250(
            600, 320, pupils(false, false), drawing, "fixture")
        assertTrue(actual.bridgeOmaMm.isNaN())
        assertTrue(actual.bridgeMm.isNaN())
    }

    @Test fun monocularPupilMeasuresObservedEyeAndNeverInventsSecondFilBridge() {
        for (odReal in listOf(true, false)) {
            val output = selected(odReal, !odReal)
            val actual = DnpFaceMetrics3250.computeMetricsFromDimensions3250(
                600, 320, pupils(odReal, !odReal), output.metricFit3250, "fixture", output.bridgeFit3250)
            assertEquals(if (odReal) "MONO_OD" else "MONO_OI", actual.mode3250)
            assertEquals(32.0, actual.npdMm, 1e-6)
            assertEquals(32.0, if (odReal) actual.dnpOdMm else actual.dnpOiMm, 1e-6)
            assertTrue((if (odReal) actual.dnpOiMm else actual.dnpOdMm).isNaN())
            assertTrue((if (odReal) actual.heightOiMm else actual.heightOdMm).isNaN())
            assertTrue("No artificial second nasal wall",actual.bridgeRawMm3250.isNaN())
            assertEquals("UNAVAILABLE", actual.bridgeSource3250)
        }
    }

    @Test fun rawBridgeDoesNotClampIncomingScale() {
        val actual = DnpFaceMetrics3250.computeMetricsFromDimensions3250(
            600, 320, pupils(false, false), fit().copy(pxPerMmOd3250 = 25f, pxPerMmOi3250 = 25f), "fixture")
        assertEquals(3.2, actual.bridgeRawMm3250, 1e-6)
    }

    @Test fun zComparisonDoesNotCreateMissingBridgeFromOnlyOneFil() {
        val output = selected(true, false)
        val raw = DnpFaceMetrics3250.computeMetricsFromDimensions3250(
            600, 320, pupils(true, false), output.metricFit3250, "fixture", output.bridgeFit3250)
        val corrected = V10DepthPlaneZAudit3250.applyAuthorizedFactors3250(raw, 1.05)
        assertTrue(corrected.bridgeRawMm3250.isNaN())
        assertTrue(corrected.bridgeOmaMm.isNaN())
        assertEquals("UNAVAILABLE", corrected.bridgeSource3250)
        assertTrue(corrected.dnpOiMm.isNaN())
    }

    @Test fun legacySnapshotInsetDoesNotReturnAfterReload() {
        fun eye(side: String, left: Float, right: Float, px: Float) = requireNotNull(
            ManualBoxSession3250.prepareEye3250(side, android.graphics.Rect(0, 0, 600, 320),
                ByteArray(600 * 320), ByteArray(600 * 320), rim(left, right), PointF(px, 160f), 5f, 600, 320))
        val session = ManualBoxSession3250.Session3250(600, 320, 42f,
            PointF(300f, 0f), PointF(300f, 319f), true, true, "fixture",
            eye("OD", 50f, 260f, 140f), eye("OI", 340f, 550f, 460f))
        val file = File(requireNotNull(ManualBoxSession3250.save(RuntimeEnvironment.getApplication(), session)))
        try {
            val oldJson = JSONObject(GZIPInputStream(file.inputStream()).bufferedReader().use { it.readText() })
                .put("over", 0.5)
            GZIPOutputStream(file.outputStream()).bufferedWriter().use { it.write(oldJson.toString()) }
            val restored = requireNotNull(ManualBoxSession3250.load(file.absolutePath))
            restored.od.adjusted = true
            restored.od.confirmed = ManualBoxSession3250.Fit3250(true, "fixture", restored.od.baseFil, 5f)
            val initial = MeasurementResult("", "", 42.0, 40.0, 58.0,
                55.0, 55.0, 32.0, 32.0, 20.0, 20.0, 16.0,
                pxPerMmFace3250 = 5.0, pxPerMmOd3250 = 5.0, pxPerMmOi3250 = 5.0,
                metricStatusOd3250 = "OFFICIAL_VALID", metricStatusOi3250 = "OFFICIAL_VALID")
            val actual = requireNotNull(ManualBoxSession3250.recompute(restored, initial))
            assertEquals(16.0, actual.puenteRawMm3250, 1e-6)
            assertEquals(16.0, actual.puenteOmaMm3250, 1e-6)
        } finally { file.delete() }
    }

    @Test fun manualAdjustmentDoesNotPromoteReflectedEyeToMeasuredEvidence() {
        fun eye(side: String, left: Float, right: Float, px: Float) =
            ManualBoxSession3250.Eye3250(side, 0, 0, 600, 320, ByteArray(0), ByteArray(0),
                rim(left, right), rim(left, right), PointF(px, 160f), 5f,
                ManualBoxSession3250.Box3250(left, 60f, right, 260f), adjusted = true,
                confirmed = ManualBoxSession3250.Fit3250(true, "fixture", rim(left, right), 5f))
        val session = ManualBoxSession3250.Session3250(600, 320, 42f,
            PointF(300f, 0f), PointF(300f, 319f), true, true, "fixture",
            eye("OD", 50f, 260f, 140f), eye("OI", 340f, 550f, 460f))
        val initial = MeasurementResult("", "", 42.0, 40.0, 58.0,
            55.0, Double.NaN, 32.0, Double.NaN, 20.0, Double.NaN, 16.0,
            pxPerMmFace3250 = 5.0, pxPerMmOd3250 = 5.0, pxPerMmOi3250 = Double.NaN,
            metricStatusOd3250 = "OFFICIAL_VALID", metricStatusOi3250 = "MIRRORED_RESCUE",
            metricSourceOi3250 = "V10_RGB11_MIRROR_FROM_OD")
        val actual = requireNotNull(ManualBoxSession3250.recompute(session, initial))
        assertEquals(32.0, actual.dnpOdMm, 1e-6)
        assertTrue(actual.dnpOiMm.isNaN())
        assertTrue(actual.altOiMm.isNaN())
        assertTrue(actual.diamUtilOiMm.isNaN())
        assertEquals(16.0, actual.puenteOmaMm3250, 1e-6)
    }
}
