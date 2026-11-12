package com.dg.precaldnp.ui.share

import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.ui.WorkDataDraft3250
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaboratoryOrderExporter3250Test {
    private val fil3250="TRCFMT=1;A;360\nR=22;22\nA=0;180\n"

    private fun measured3250():MeasurementResult=MeasurementResult(
        annotatedPath="",originalPath="",
        anchoMm=53.0,altoMm=36.0,diagMayorMm=54.5,
        diamUtilOdMm=54.0,diamUtilOiMm=54.0,
        dnpOdMm=31.2,dnpOiMm=31.8,
        altOdMm=21.4,altOiMm=21.7,puenteMm=16.5,
        filHboxMm3250=53.0,filVboxMm3250=36.0,
        filEyeSizeMm3250=54.5,
        puenteNominalMm3250=17.0,puenteOmaFisicoMm3250=16.5,
        metricStatusOd3250="MANUAL_CONFIRMED",
        metricStatusOi3250="MANUAL_CONFIRMED"
    )

    @Test fun bothEyesCorrectedAndSingleBridgeRecords3250() {
        val work3250=WorkDataDraft3250(
            laboratoryName3250="Lab piloto",customerCode3250="123",
            bridgeMm3250=17.0,odIpdMm3250=31.3,oiIpdMm3250=31.7,
            odOchtMm3250=20.4,oiOchtMm3250=20.7,
            odSegHeightMm3250=19.5,oiSegHeightMm3250=19.0
        )
        val oma3250=LaboratoryOrderExporter3250.buildOma3250(
            measured3250(),work3250,"1001",fil3250)
        assertTrue(oma3250.contains("BRGSIZ=17\r\n"))
        assertTrue(oma3250.contains("DBL=16.5\r\n"))
        assertTrue(oma3250.contains("IPD=31.30;31.70\r\n"))
        assertTrue(oma3250.contains("OCHT=20.40;20.70\r\n"))
        assertTrue(oma3250.contains("SEGHT=19.50;19.00\r\n"))
        assertTrue(oma3250.contains("ACCN=123\r\n"))
        assertEquals(1,oma3250.lines().count {it.startsWith("BRGSIZ=")})
        assertEquals(1,oma3250.lines().count {it.startsWith("DBL=")})
        assertEquals(1,oma3250.lines().count {it.startsWith("IPD=")})
        assertEquals(1,oma3250.lines().count {it.startsWith("OCHT=")})
    }

    @Test fun onlyOdNeverInventsOtherEye3250() {
        val work3250=WorkDataDraft3250(
            laboratoryName3250="Lab",bridgeMm3250=17.0,
            odIpdMm3250=30.3,odOchtMm3250=23.2
        )
        val oma3250=LaboratoryOrderExporter3250.buildOma3250(
            measured3250(),work3250,"1002",fil3250)
        assertTrue(oma3250.contains("IPD=30.30;\r\n"))
        assertTrue(oma3250.contains("OCHT=23.20;\r\n"))
        assertTrue(oma3250.contains("SEGHT=0.00;0.00\r\n"))
        assertFalse(oma3250.contains("IPD=30.30;0.00"))
    }

    @Test fun onlyOiNeverInventsOtherEye3250() {
        val work3250=WorkDataDraft3250(
            laboratoryName3250="Lab",bridgeMm3250=17.0,
            oiIpdMm3250=31.4,oiOchtMm3250=22.6
        )
        val oma3250=LaboratoryOrderExporter3250.buildOma3250(
            measured3250(),work3250,"1003",fil3250)
        assertTrue(oma3250.contains("IPD=;31.40\r\n"))
        assertTrue(oma3250.contains("OCHT=;22.60\r\n"))
        assertTrue(oma3250.contains("SEGHT=0.00;0.00\r\n"))
    }

    @Test fun cannotSubstituteDeclaredBridgeForPhysicalBridge3250() {
        val work3250=WorkDataDraft3250(
            laboratoryName3250="Lab",bridgeMm3250=17.0
        )
        val notPhysical3250=measured3250().copy(puenteOmaFisicoMm3250=Double.NaN)
        val failed3250=runCatching {
            LaboratoryOrderExporter3250.buildOma3250(notPhysical3250,work3250,"1004",fil3250)
        }.isFailure
        assertTrue(failed3250)
        assertTrue(runCatching {
            LaboratoryOrderExporter3250.buildOma3250(
                measured3250(),work3250.copy(bridgeMm3250=16.5),"1005",fil3250)
        }.isFailure)
    }

    @Test fun noMeasurementNotEncodedAsZero3250() {
        val work3250=WorkDataDraft3250(
            laboratoryName3250="Lab",bridgeMm3250=17.0
        )
        val oma3250=LaboratoryOrderExporter3250.buildOma3250(
            measured3250(),work3250,"1006",fil3250)
        assertFalse(oma3250.lines().any {it.startsWith("IPD=")})
        assertFalse(oma3250.lines().any {it.startsWith("OCHT=")})
        for(key3250 in listOf("SPH","CYL","ADD","PRVM","SEGHT")) {
            assertTrue(oma3250.contains("$"+"{key3250}=0.00;0.00\r\n"))
        }
        assertTrue(oma3250.contains("AX=0;0\r\n"))
        assertTrue(oma3250.contains("PRVA=0;0\r\n"))
    }

    @Test fun userExampleSphereTwoCylinderBlank3250() {
        val work3250=WorkDataDraft3250(
            laboratoryName3250="Test",bridgeMm3250=17.0,
            odSphere3250=2.0,oiSphere3250=2.0,
            odAddDeg3250=3.0,oiAddDeg3250=3.0)
        val oma3250=LaboratoryOrderExporter3250.buildOma3250(
            measured3250(),work3250,"58",fil3250)
        assertTrue(oma3250.contains("SPH=2.00;2.00\r\n"))
        assertTrue(oma3250.contains("CYL=0.00;0.00\r\n"))
        assertTrue(oma3250.contains("AX=0;0\r\n"))
        assertTrue(oma3250.contains("ADD=3.00;3.00\r\n"))
        assertTrue(oma3250.contains("PRVM=0.00;0.00\r\n"))
        assertTrue(oma3250.contains("PRVA=0;0\r\n"))
        assertTrue(oma3250.contains("SEGHT=0.00;0.00\r\n"))
    }

    @Test fun prescriptionForSingleEyeDoesNotInventSecondSide3250() {
        val work3250=WorkDataDraft3250(
            laboratoryName3250="Lab",bridgeMm3250=17.0,
            odSphere3250=-2.25,odCylinder3250=-0.75,odAxis3250=95
        )
        val oma3250=LaboratoryOrderExporter3250.buildOma3250(
            measured3250(),work3250,"1007",fil3250)
        assertTrue(oma3250.contains("SPH=-2.25;0.00\r\n"))
        assertTrue(oma3250.contains("CYL=-0.75;0.00\r\n"))
        assertTrue(oma3250.contains("AX=95;0\r\n"))
        assertTrue(oma3250.contains("ADD=0.00;0.00\r\n"))
        assertTrue(oma3250.contains("PRVM=0.00;0.00\r\n"))
        assertTrue(oma3250.contains("PRVA=0;0\r\n"))
    }
}
