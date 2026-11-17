package com.dg.precaldnp.ui.share

import android.content.Intent
import android.graphics.PointF
import android.net.Uri
import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.model.PrecalMetrics
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.ui.DnpFaceCaptureActivity
import com.dg.precaldnp.ui.ManualBoxActivity3250
import com.dg.precaldnp.ui.ResultsActivity
import com.dg.precaldnp.ui.ResultsPrecalActivity
import com.dg.precaldnp.ui.WorkDataActivity3250
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * IPC contract test: the same Parcelable must survive real Parcel marshalling
 * at every handoff before both PDF and OMA consumers.
 *
 * NOTE: Robolectric tests unminified classes. Physical R8 QA testing is still
 * REQUIRED to detect creator class merging/obfuscation by R8 on Android 13.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ParcelableCircuit3250Test {

    private fun <T : Parcelable> throughIntent3250(key3250: String, value3250: T, type3250: Class<T>): T {
        val outgoing3250 = Intent().putExtra(key3250, value3250)
        val parcel3250 = Parcel.obtain()
        try {
            outgoing3250.writeToParcel(parcel3250, 0)
            parcel3250.setDataPosition(0)
            val incoming3250 = Intent.CREATOR.createFromParcel(parcel3250)
            incoming3250.setExtrasClassLoader(type3250.classLoader)
            return requireNotNull(incoming3250.getParcelableExtra(key3250, type3250)) {
                "missing Parcelable at $key3250"
            }
        } finally {
            parcel3250.recycle()
        }
    }

    private fun measured3250() = MeasurementResult(
        annotatedPath = "/cache/annotated.png",
        originalPath = "/cache/original.jpg",
        anchoMm = 52.34, altoMm = 39.0, diagMayorMm = 57.8,
        diamUtilOdMm = 58.0, diamUtilOiMm = 58.0,
        dnpOdMm = 30.2, dnpOiMm = 30.4,
        altOdMm = 20.2, altOiMm = 20.4,
        puenteMm = 18.005,
        filHboxMm3250 = 52.34,
        filVboxMm3250 = 39.0,
        filEyeSizeMm3250 = 57.8,
        filCircMm3250 = 151.7,
        puenteNominalMm3250 = 18.0,
        puenteOmaFisicoMm3250 = 16.844
    )

    @Test fun allMeasurementParcelableHandoffsUseConfirmedCorrectedResult3250() {
        val automatic3250 = throughIntent3250(
            ResultsActivity.KEY_RESULT, measured3250(), MeasurementResult::class.java
        )
        val editorInput3250 = throughIntent3250(
            ManualBoxActivity3250.EXTRA_ORIGINAL_RESULT_3250,
            automatic3250, MeasurementResult::class.java
        )
        val manual3250 = editorInput3250.copy(
            dnpOdMm = 31.35,
            dnpOiMm = 32.65,
            altOdMm = 21.25,
            altOiMm = 22.75,
            metricStatusOd3250 = "MANUAL_CONFIRMED",
            metricStatusOi3250 = "MANUAL_CONFIRMED"
        )
        val editedReturn3250 = throughIntent3250(
            ManualBoxActivity3250.EXTRA_FINAL_RESULT_3250,
            manual3250, MeasurementResult::class.java
        )
        val laboratoryInput3250 = throughIntent3250(
            WorkDataActivity3250.EXTRA_MEASUREMENT_3250,
            editedReturn3250, MeasurementResult::class.java
        )

        assertEquals(31.35, laboratoryInput3250.dnpOdMm, 0.0001)
        assertEquals(32.65, laboratoryInput3250.dnpOiMm, 0.0001)
        assertEquals(21.25, laboratoryInput3250.altOdMm, 0.0001)
        assertEquals(22.75, laboratoryInput3250.altOiMm, 0.0001)
        assertEquals(16.844, laboratoryInput3250.puenteOmaFisicoMm3250, 0.0001)
        assertEquals("MANUAL_CONFIRMED", laboratoryInput3250.metricStatusOd3250)

        // OMA is generated directly from the current MeasurementResult.
        // PDF receives the SAME object in ResultsActivity/LaboratoryOrderExporter.
        val rawFil3250 = "TRCFMT=1;8;E;R;D\nR=2600;2601;2602;2603;2604;2605;2606;2607;\n"
        val oma3250 = DnpOmaExporter3250.buildOma3250(laboratoryInput3250, "96", rawFil3250)
        assertTrue(oma3250.contains("IPD=31.35;32.65"))
        assertTrue(oma3250.contains("OCHT=21.25;22.75"))
        assertTrue(oma3250.contains("BRGSIZ=18"))
        assertTrue(oma3250.contains("DBL=16.8"))
        assertTrue(oma3250.contains("R=2600;2601;2602;2603;2604;2605;2606;2607;"))
    }

    @Test fun savedResultsStateAndPdfOmaShareUrisPreserveTheirParcelable3250() {
        val saved3250 = Bundle().apply {
            putParcelable("state_result", measured3250())
            putParcelable("state_auto_base_3250", measured3250())
        }
        val stateParcel3250 = Parcel.obtain()
        try {
            stateParcel3250.writeBundle(saved3250)
            stateParcel3250.setDataPosition(0)
            val restored3250 = requireNotNull(
                stateParcel3250.readBundle(MeasurementResult::class.java.classLoader)
            )
            val result3250 = requireNotNull(
                restored3250.getParcelable("state_result", MeasurementResult::class.java)
            )
            assertEquals(30.2, result3250.dnpOdMm, 0.0001)
        } finally {
            stateParcel3250.recycle()
        }

        // PDF and OMA travel as framework Uri Parcelables in ACTION_SEND_MULTIPLE;
        // the files themselves are built before this step, not serialized here.
        val fileUris3250 = arrayListOf(
            Uri.parse("content://com.dg.precaldnp.uitest.fileprovider/pdf/96.pdf"),
            Uri.parse("content://com.dg.precaldnp.uitest.fileprovider/oma/96.oma")
        )
        val outgoing3250 = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, fileUris3250)
        }
        val parcel3250 = Parcel.obtain()
        try {
            outgoing3250.writeToParcel(parcel3250, 0)
            parcel3250.setDataPosition(0)
            val incoming3250 = Intent.CREATOR.createFromParcel(parcel3250)
            val restoredUris3250 = requireNotNull(
                incoming3250.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            )
            assertEquals(fileUris3250, restoredUris3250)
        } finally {
            parcel3250.recycle()
        }
    }

    @Test fun shapeTraceAndPrecalMetricsSurvivePrecalToDnp3250() {
        val shape3250 = ShapeTraceResult(
            pxPerMm = 4.0f, srcWidth = 1000, srcHeight = 900,
            outlinePx = listOf(PointF(100f, 200f), PointF(101f, 201f)),
            bboxWidthMm = 52.34f, bboxHeightMm = 39.0f
        )
        val receivedShape3250 = throughIntent3250(
            DnpFaceCaptureActivity.EXTRA_SHAPE_TRACE,
            shape3250, ShapeTraceResult::class.java
        )
        assertEquals(2, receivedShape3250.outlinePx.size)
        assertEquals(52.34f, receivedShape3250.bboxWidthMm ?: Float.NaN, 0.001f)
        assertEquals(1000, receivedShape3250.srcWidth)

        val metrics3250 = PrecalMetrics(
            radiiPx = floatArrayOf(100f, 110f),
            radiiMm = floatArrayOf(25f, 27.5f),
            cxPx = 500f, cyPx = 450f, bufW = 1000, bufH = 900,
            pxPerMm = 4f, cameraId = "0", zoom = 1f,
            coverage = 0.99f, sharpness = 0.8f,
            confidence = 0.98f, valid = true,
            outlineBuf = listOf(100f to 200f, 110f to 205f)
        )
        val receivedMetrics3250 = throughIntent3250(
            ResultsPrecalActivity.EXTRA_PRECAL_METRICS,
            metrics3250, PrecalMetrics::class.java
        )
        assertTrue(receivedMetrics3250.radiiPx.contentEquals(metrics3250.radiiPx))
        assertTrue(receivedMetrics3250.radiiMm.contentEquals(metrics3250.radiiMm))
        assertEquals(metrics3250.outlineBuf, receivedMetrics3250.outlineBuf)
    }
}
