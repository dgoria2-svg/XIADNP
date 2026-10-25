package com.dg.precaldnp.ui

import com.dg.precaldnp.vision.FaceDepthAudit3250
import com.dg.precaldnp.vision.PrecalZResearch3250
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
class ZResearchLogger3250Test {
    private fun capture()=PrecalZResearch3250.capture3250(PrecalZResearch3250.Input3250("roundtrip",
        FaceDepthAudit3250.fromRaw3250(-.03f,-.025f,0f,.0125f,123L),2000,1000,true,58.5,58.5,true,false))
    @Test fun capturedInputsRoundTripWithoutBorrowingMissingValues() {
        val c=capture();val restored=ZResearchLogger3250.decode3250(ZResearchLogger3250.encode3250(c))!!
        assertEquals(c,restored);assertEquals(10.0,restored.od3250.vertexTechnicalMm3250,1e-5)
        assertEquals(15.0,restored.oi3250.vertexTechnicalMm3250,1e-5)
        assertFalse(restored.oi3250.pupilReal3250)
    }
    @Test fun mapperCarriesSameCaptureAndRawComparisonsThroughResults() {
        val c=capture();val nan=Double.NaN
        val raw=DnpMetrics3250("MONO_OD","iris",5.0,5.0,5.0,32.0,nan,nan,32.0,
            16.0,16.0,nan,nan,nan,nan,25.0,nan,55.0,nan,
            bridgeRawMm3250=16.0,bridgeSource3250="OBSERVED")
        val factor=c.commonFactor3250
        val actual=V10DepthPlaneZAudit3250.applyAuthorizedFactors3250(raw,factor)
        val comparison=ZResearchLogger3250.logMetrics3250("AUTO",c,raw,actual,factor,"CURRENT_COMMON_Z_HYPOTHESIS")
        val result=DnpFacePipeline3250.metricsToMeasurementResult3250(actual,"image",metricZFactor3250=factor,
            zResearchCapture3250=ZResearchLogger3250.encode3250(c),zResearchMetrics3250=comparison)
        ShadowLog.clear();ZResearchLogger3250.logResults3250(result)
        val lines=ShadowLog.getLogsForTag("Z_RESEARCH3250").map {it.msg}
        assertTrue(lines.any{it.contains("eye=OD") && it.contains("vertexTechnicalEstimateMm=")})
        assertTrue(lines.any{it.contains("eye=OI") && it.contains("pupilReal=false")})
        assertTrue(lines.any{it.contains("rawOd=32.0") && it.contains("perEyeDnpOi=NaN")})
        assertTrue(lines.any{it.contains("phase=RESULTS capture=roundtrip")})
        assertEquals(32.0,raw.dnpOdMm,0.0);assertTrue(result.dnpOiMm.isNaN())
        assertEquals(33.0,result.dnpOdMm,1e-5);assertTrue(result.vertexDistanceMm3250.isNaN())
    }
    @Test fun abortedCaptureKeepsResearchEvidenceWhileMetricsRemainAbsent() {
        val c=capture();val payload=ZResearchLogger3250.encode3250(c)
        val method=DnpFacePipeline3250::class.java.getDeclaredMethod("recoverableMeasureOut3250",
            android.net.Uri::class.java,String::class.java,String::class.java,String::class.java,
            String::class.java,String::class.java)
        method.isAccessible=true
        val out=method.invoke(DnpFacePipeline3250,android.net.Uri.parse("file:///failed.png"),null,
            "file:///failed.png","ROI edge OD failed: fixture",payload,"roundtrip") as DnpFacePipeline3250.MeasureOut3250
        assertEquals(payload,out.zResearchCapture3250)
        assertTrue(out.zResearchMetrics3250.contains("capture=roundtrip"))
        assertTrue(out.zResearchMetrics3250.contains("metricsAvailable=false"))
        assertTrue(out.metrics.dnpOdMm.isNaN());assertTrue(out.metrics.dnpOiMm.isNaN())
        val result=DnpFacePipeline3250.metricsToMeasurementResult3250(out.metrics,out.originalUriStr,
            zResearchCapture3250=out.zResearchCapture3250,zResearchMetrics3250=out.zResearchMetrics3250)
        ShadowLog.clear();ZResearchLogger3250.logResults3250(result)
        assertTrue(ShadowLog.getLogsForTag("Z_RESEARCH3250").any {
            it.msg.contains("RESULTS_REPLAY") && it.msg.contains("CAPTURE_ABORTED capture=roundtrip")
        })
    }
    @Test fun absentOrMalformedResearchPayloadIsExplicitAndNeverReconstructed() {
        ShadowLog.clear();assertNull(ZResearchLogger3250.decode3250(""))
        assertNull(ZResearchLogger3250.decode3250("{\"schema\":999}"))
        assertTrue(ShadowLog.getLogsForTag("Z_RESEARCH3250").all{it.msg.contains("research_input_unavailable=true") && it.msg.contains("reconstructed=false")})
    }
}
