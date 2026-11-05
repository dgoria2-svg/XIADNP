package com.dg.precaldnp.ui

import android.graphics.PointF
import android.graphics.Rect
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
class ComposedManualSession3250Test {
    private fun session():ManualBoxSession3250.Session3250 {
        fun eye(side:String,left:Int):ManualBoxSession3250.Eye3250 {
            val points=List(16) { i ->
                val t=(i%4)/4f
                when(i/4) {
                    0->PointF(left+5f+40f*t,10f)
                    1->PointF(left+45f,10f+40f*t)
                    2->PointF(left+45f-40f*t,50f)
                    else->PointF(left+5f,50f-40f*t)
                }
            }
            val composed=ByteArray(50*60).apply { this[20*50+12]=(-1).toByte() }
            return requireNotNull(ManualBoxSession3250.prepareEye3250(side,Rect(left,0,left+50,60),
                ByteArray(50*60),composed,points,PointF(left+25f,30f),5f,100,60))
        }
        return ManualBoxSession3250.Session3250(100,60,8f,PointF(50f,0f),PointF(50f,60f),
            true,true,"fixture",eye("OD",0),eye("OI",50))
    }

    @Test fun storedIndependentRgb11SessionCannotReenterComposedEvidencePath() {
        val file=File(requireNotNull(ManualBoxSession3250.save(RuntimeEnvironment.getApplication(),session())))
        try {
            val legacy=JSONObject(GZIPInputStream(file.inputStream()).bufferedReader().use{it.readText()})
                .put("schema",1).put("evidenceSource3250","RGB11")
            GZIPOutputStream(file.outputStream()).bufferedWriter().use{it.write(legacy.toString())}
            assertNull("An old independent RGB session must be rejected, never substituted",ManualBoxSession3250.load(file.absolutePath))
        } finally {file.delete()}
    }

    @Test fun manualViewAndRoundTripPreserveTheCompositionPixelsAndOrigin() {
        val source=session()
        val file=File(requireNotNull(ManualBoxSession3250.save(RuntimeEnvironment.getApplication(),source)))
        try {
            val restored=requireNotNull(ManualBoxSession3250.load(file.absolutePath))
            // prepareEye3250 deliberately pads/rebases each eye to keep
            // the complete FIL; the persisted origin must preserve that
            // computed crop, not the source ROI's original x=50.
            assertEquals(source.od.ox,restored.od.ox)
            assertEquals(source.oi.ox,restored.oi.ox)
            assertEquals(source.od.oy,restored.od.oy)
            assertEquals(source.oi.oy,restored.oi.oy)
            assertArrayEquals(source.od.composedEdge3250,restored.od.composedEdge3250)
            assertArrayEquals(source.oi.composedEdge3250,restored.oi.composedEdge3250)
            // Original marker is (ROI left 50 + local x12, global y20).
            // Check the SAME GLOBAL pixel after the enlarged eye crop.
            val markerX3250=50+12-restored.oi.ox
            val markerY3250=20-restored.oi.oy
            assertTrue(markerX3250 in 0 until restored.oi.w)
            assertTrue(markerY3250 in 0 until restored.oi.h)
            assertEquals((-1).toByte(),restored.oi.composedEdge3250[
                markerY3250*restored.oi.w+markerX3250])
        } finally {file.delete()}
    }

    @Test fun unverifiedSourceCannotPassOnlyByUsingTheNewSchema() {
        val file=File(requireNotNull(ManualBoxSession3250.save(RuntimeEnvironment.getApplication(),session())))
        try {
            val invalid=JSONObject(GZIPInputStream(file.inputStream()).bufferedReader().use{it.readText()})
                .put("evidenceSource3250","RGB11")
            GZIPOutputStream(file.outputStream()).bufferedWriter().use{it.write(invalid.toString())}
            assertNull(ManualBoxSession3250.load(file.absolutePath))
        } finally {file.delete()}
    }
}
