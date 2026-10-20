package com.dg.precaldnp.ui

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowLog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrecalRigidRadialAuditTest3250 {
    private lateinit var provider: AuditMediaProvider3250

    @Before fun installMediaStore() {
        val context = RuntimeEnvironment.getApplication()
        provider = AuditMediaProvider3250(File(context.cacheDir, "audit-media").apply { mkdirs() })
        provider.attachInfo(context, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
        ShadowLog.clear()
    }

    @Test fun savesBothComparisonPanelsAndNumericAudit() {
        runAudit()
        for (label in listOf("BEFORE", "AFTER")) {
            val comparison = provider.files.entries.single { it.key.startsWith("PRECAL_BILATERAL_${label}_") }
            val bitmap = BitmapFactory.decodeFile(comparison.value.absolutePath)
            assertNotNull(bitmap)
            assertEquals(600, bitmap.width)
            assertEquals(450, bitmap.height)
            bitmap.recycle()
            assertTrue(provider.files.keys.any { it.startsWith("PRECAL_BILATERAL_PROJECTED_${label}_") })
        }
        val json = JSONObject(provider.files.entries.single { it.key.startsWith("PRECAL_BILATERAL_AUDIT_") }.value.readText())
        assertEquals(1, json.getInt("transformCount"))
        assertTrue(json.has("txPx") && json.has("tyPx") && json.has("rotationDeg"))
        assertFalse(json.getBoolean("filScaleYAppliedToObservedBinary"))
    }

    @Test fun retainsNumericAuditWhenPngExportFails() {
        provider.rejectPng = true
        try {
            runAudit()
            fail("PNG export should fail in this fixture")
        } catch (expected: IllegalStateException) {
            assertEquals("fixture_png_export_failure", expected.message)
        }
        assertTrue("The calculation must survive a drawing/export failure",
            provider.files.keys.any { it.startsWith("PRECAL_BILATERAL_AUDIT_") })
        assertTrue(ShadowLog.getLogsForTag("PRECAL_BILATERAL3250").any { it.msg.contains("transformCount=1") })
    }

    private fun runAudit() {
        val context = RuntimeEnvironment.getApplication()
        val source = Bitmap.createBitmap(600, 300, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(source)
            canvas.drawColor(Color.BLACK)
            val paint = Paint().apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2f }
            canvas.drawRect(40f, 50f, 240f, 250f, paint)
            canvas.drawRect(340f, 50f, 540f, 250f, paint)
            val path = File(context.cacheDir, "audit-source.png")
            path.outputStream().use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
            fun contour(cx: Float): List<Point3250?> = List(800) { index ->
                val side = index / 200
                val d = (index % 200).toFloat()
                when (side) {
                    0 -> Point3250(cx - 100 + d, 50f)
                    1 -> Point3250(cx + 100, 50 + d)
                    2 -> Point3250(cx + 100 - d, 250f)
                    else -> Point3250(cx - 100, 250 - d)
                }
            }
            val left = Point3250(140f, 150f)
            val right = Point3250(440f, 150f)
            val uri = Uri.fromFile(path).toString()
            val prior = PrecalFrontalPrior3250(uri, 600, 300, 300f / 65,
                emptyList(), PrecalFrontalPrior3250.Fit3250(left, 0f, false, 1f),
                PrecalFrontalPrior3250.Fit3250(right, 0f, false, 1f),
                crossLeft3250 = left, crossRight3250 = right,
                radialLeft3250 = contour(140f), radialRight3250 = contour(440f),
                fitBinaryUri3250 = uri, referenceVersion3250 = "CROSS65_BILATERAL_V1")
            val pixels = IntArray(600 * 300)
            source.getPixels(pixels, 0, 600, 0, 0, 600, 300)
            // Whole-front reflection about x=290 maps the two rectangles onto themselves.
            val binary = ByteArray(pixels.size) { if ((pixels[it] and 255) > 127) 1 else 0 }
            PrecalRigidRadialAudit3250.save3250(context, binary, 600, 300, source, prior,
                left, right, (300f / 65) * 1.025f, Rect(0, 0, 600, 300))
        } finally { source.recycle() }
    }

    private class AuditMediaProvider3250(private val directory: File) : ContentProvider() {
        val files = linkedMapOf<String, File>()
        private val byUri = linkedMapOf<Uri, File>()
        var rejectPng = false
        override fun onCreate() = true
        override fun insert(uri: Uri, values: ContentValues?): Uri {
            val name = requireNotNull(values?.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
            if (rejectPng && name.endsWith(".png")) error("fixture_png_export_failure")
            val target = Uri.parse("content://media/audit/${byUri.size}")
            val file = File(directory, name)
            files[name] = file
            byUri[target] = file
            return target
        }
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
            ParcelFileDescriptor.open(requireNotNull(byUri[uri]), ParcelFileDescriptor.parseMode(mode))
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 1
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 1
        override fun getType(uri: Uri): String? = null
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor? = null
    }
}
