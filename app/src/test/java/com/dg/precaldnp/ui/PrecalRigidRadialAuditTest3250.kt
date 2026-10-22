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
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import com.dg.precaldnp.vision.PrecalGuidedPolyline3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import android.graphics.PointF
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

    @Test fun testMediaStoreProviderReadsFixtureAndWritesGeneratedFile() {
        val context=RuntimeEnvironment.getApplication<android.content.Context>()
        val fixture=File(context.cacheDir,"audit-provider-roundtrip.png")
        fixture.writeBytes(byteArrayOf(1,2,3,4))
        val readUri=provider.exposeFixture(fixture)
        val readBytes=context.contentResolver.openInputStream(readUri)!!.use { it.readBytes() }
        assertArrayEquals(byteArrayOf(1,2,3,4),readBytes)
        val values=ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,"audit-output-test.png")
            put(MediaStore.MediaColumns.MIME_TYPE,"image/png")
        }
        val writeUri=checkNotNull(context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
        context.contentResolver.openOutputStream(writeUri)!!.use { it.write(byteArrayOf(9,8,7)) }
        assertArrayEquals(byteArrayOf(9,8,7),
            provider.files.getValue("audit-output-test.png").readBytes())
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

    @Test fun emptyPoseOnlyMaskFallsBackWithoutClippingProjectedTracingPixels() {
        var frame:PrecalGuidedEvidence3250.Frame3250?=null
        runAudit(emptyPoseMask=true) { frame=it }
        val effective=checkNotNull(frame)
        val tracingPixels=effective.fitMaskU83250.count { it.toInt()!=0 }
        assertTrue("Tracing mask must remain nonempty despite an empty pose mask",
            tracingPixels>300)
        assertTrue("Pose should explicitly fall back to legacy fit",
            ShadowLog.getLogsForTag("PRECAL_BILATERAL3250").any {
                it.msg.contains("sampleMask=LEGACY_4MM_FALLBACK")
            })
    }

    @Test fun retainsNumericAuditWhenPngExportFails() {
        provider.rejectPng = true
        var frame:PrecalGuidedEvidence3250.Frame3250?=null
        try {
            runAudit { frame=it }
            fail("PNG export should fail in this fixture")
        } catch (expected: IllegalStateException) {
            assertEquals("fixture_png_export_failure", expected.message)
        }
        assertTrue("The calculation must survive a drawing/export failure",
            provider.files.keys.any { it.startsWith("PRECAL_BILATERAL_AUDIT_") })
        assertTrue(ShadowLog.getLogsForTag("PRECAL_BILATERAL3250").any { it.msg.contains("transformCount=1") })
        assertNotNull("The active path must receive its fit even if PNG export fails",frame)
    }

    @Test fun projectsOnlyTheFitMaskAndPublishesTheSameRegisteredMaskToTheActivePath() {
        var frame:PrecalGuidedEvidence3250.Frame3250?=null
        runAudit { frame=it }
        assertNotNull(frame)
        val file=provider.files.entries.single { it.key.startsWith("PRECAL_BILATERAL_PROJECTED_AFTER_") }.value
        val bitmap=BitmapFactory.decodeFile(file.absolutePath)
        try {
            assertEquals("Temples outside the fit mask must not appear in the projection",Color.BLACK,bitmap.getPixel(570,15))
            val data=checkNotNull(frame)
            assertEquals(600,data.width3250);assertEquals(300,data.height3250)
            for(y in 0 until 300)for(x in 0 until 600)
                assertEquals((bitmap.getPixel(x,y) and 255)>127,data.fitMaskU83250[y*600+x].toInt()!=0)
        }finally{bitmap.recycle()}
    }

    @Test fun exportsTheGuidedBinaryFinalPolylinePointsAndTheirProvenance() {
        val w=41;val h=31;val direct=ByteArray(w*h);val nms=ByteArray(w*h);val mask=ByteArray(w*h)
        for(x in 4..36){val i=10*w+x;mask[i]=1;nms[i]=45;if(x<=10||x>=30){direct[i]=1;nms[i]=100}}
        val result=PrecalGuidedEvidence3250.prepare3250(w,h,direct,nms,FloatArray(w*h){90f},mask)
        val pose=PrecalGuidedEvidence3250.Pose3250(0f,0f,0f,4.5f)
        val points=(4..36).map{PointF(it.toFloat(),10f)}
        val poly=EdgeMapPolylineDebug3250.Polyline3250(points,points.map{PointF(it.x+100,it.y+200)},0.0,32.0,
            org.opencv.core.Rect(4,10,33,1),33)
        val polys=PrecalGuidedPolyline3250.annotate3250(listOf(poly),result,pose)
        PrecalGuidedEvidenceRenderer3250.save3250(RuntimeEnvironment.getApplication(),
            PrecalGuidedEvidence3250.Frame3250(w,h,100,200,mask,pose,true,false),
            listOf(PrecalGuidedEvidenceRenderer3250.Eye3250("OD",100,200,result,polys)))
        for(prefix in listOf("PRECAL_GUIDED_BINARY_","PRECAL_GUIDED_EVIDENCE_","PRECAL_GUIDED_POLYS_"))
            assertTrue(provider.files.keys.any{it.startsWith(prefix)})
        val binary=BitmapFactory.decodeFile(provider.files.entries.single{it.key.startsWith("PRECAL_GUIDED_BINARY_")}.value.absolutePath)
        try {assertEquals(41,binary.width);assertEquals("Raw evidence PNG must not include a text header",31,binary.height)}
        finally{binary.recycle()}
        val json=JSONObject(provider.files.entries.single{it.key.startsWith("PRECAL_GUIDED_AUDIT_")}.value.readText())
        val eye=json.getJSONArray("eyes").getJSONObject(0)
        val row=eye.getJSONArray("polylines").getJSONObject(0).getJSONArray("points").getJSONObject(16)
        assertEquals("RECOVERED",row.getString("origin"))
        assertEquals(45,row.getInt("imageScore"))
        assertEquals(120.0,row.getDouble("xGlobal"),0.0)
        assertEquals(210.0,row.getDouble("yGlobal"),0.0)
    }

    @Test fun exportsProjectedBandPixelsAsCyanWithExplicitRadialProvenance() {
        val w=41;val h=31;val direct=ByteArray(w*h);val mask=ByteArray(w*h)
        for(x in 4..36)mask[10*w+x]=1
        for(x in 4..10)direct[10*w+x]=1
        val image=PrecalGuidedEvidence3250.prepare3250(w,h,direct,ByteArray(w*h),FloatArray(w*h){90f},mask)
        val pose=PrecalGuidedEvidence3250.Pose3250(0f,0f,0f,4.5f)
        val frame=PrecalGuidedEvidence3250.Frame3250(w,h,100,200,mask,pose,true,false)
        val result=PrecalGuidedEvidence3250.selectionBand3250(frame,
            listOf(PrecalGuidedEvidence3250.PlacedResult3250(100,200,image)))
        val points=(13..36).map{PointF(it.toFloat(),10f)}
        val poly=EdgeMapPolylineDebug3250.Polyline3250(points,points.map{PointF(it.x+100,it.y+200)},0.0,46.0,
            org.opencv.core.Rect(13,10,24,1),24)
        val polys=PrecalGuidedPolyline3250.annotate3250(listOf(poly),result,pose)
        PrecalGuidedEvidenceRenderer3250.save3250(RuntimeEnvironment.getApplication(),frame,
            listOf(PrecalGuidedEvidenceRenderer3250.Eye3250("OD",100,200,result,polys)))
        for(prefix in listOf("PRECAL_GUIDED_EVIDENCE_","PRECAL_GUIDED_POLYS_")) {
            val bitmap=BitmapFactory.decodeFile(provider.files.entries.single{it.key.startsWith(prefix)}.value.absolutePath)
            try{assertEquals("Projected candidates retain their provenance color",Color.CYAN,bitmap.getPixel(20,160))}
            finally{bitmap.recycle()}
        }
        val binary=BitmapFactory.decodeFile(provider.files.entries.single{it.key.startsWith("PRECAL_GUIDED_BINARY_")}.value.absolutePath)
        try{assertEquals(Color.WHITE,binary.getPixel(20,10))}finally{binary.recycle()}
        val json=JSONObject(provider.files.entries.single{it.key.startsWith("PRECAL_GUIDED_AUDIT_")}.value.readText())
        assertTrue(json.getBoolean("estimatedPriorPixelsFeedRadial"))
        val row=json.getJSONArray("eyes").getJSONObject(0).getJSONArray("polylines").getJSONObject(0).getJSONArray("points").getJSONObject(0)
        assertEquals("PROJECTED_PRECAL",row.getString("origin"))
    }

    @Test fun diagnosticJsonFailureDoesNotBlockRegistrationOrImages() {
        provider.rejectAuditJson=true
        var frame:PrecalGuidedEvidence3250.Frame3250?=null
        val failure=runCatching{runAudit{frame=it}}.exceptionOrNull()
        assertNull("Diagnostic storage failure must not block the active registration",failure)
        assertNotNull(frame)
        assertTrue(provider.files.keys.any{it.startsWith("PRECAL_BILATERAL_AFTER_")})
    }

    private fun runAudit(emptyPoseMask:Boolean=false,
                         onRegistered:(PrecalGuidedEvidence3250.Frame3250)->Unit = {}) {
        val context = RuntimeEnvironment.getApplication()
        val source = Bitmap.createBitmap(600, 300, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(source)
            canvas.drawColor(Color.BLACK)
            val paint = Paint().apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2f }
            canvas.drawRect(40f, 50f, 240f, 250f, paint)
            canvas.drawRect(340f, 50f, 540f, 250f, paint)
            val fitPath=File(context.cacheDir,"audit-fit.png")
            fitPath.outputStream().use { source.compress(Bitmap.CompressFormat.PNG,100,it) }
            val posePath=if(emptyPoseMask) {
                val path3250=File(context.cacheDir,"audit-pose-empty.png")
                val empty3250=Bitmap.createBitmap(600,300,Bitmap.Config.ARGB_8888)
                try {
                    Canvas(empty3250).drawColor(Color.BLACK)
                    path3250.outputStream().use {
                        check(empty3250.compress(Bitmap.CompressFormat.PNG,100,it))
                    }
                } finally { empty3250.recycle() }
                path3250
            } else null
            canvas.drawLine(0f,0f,20f,30f,paint)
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
            // Precal references real content:// FileProvider URIs in production.
            // Use our registered content:// test provider, not Windows file://.
            val uri = provider.exposeFixture(path).toString()
            val prior = PrecalFrontalPrior3250(uri, 600, 300, 300f / 65,
                emptyList(), PrecalFrontalPrior3250.Fit3250(left, 0f, false, 1f),
                PrecalFrontalPrior3250.Fit3250(right, 0f, false, 1f),
                crossLeft3250 = left, crossRight3250 = right,
                radialLeft3250 = contour(140f), radialRight3250 = contour(440f),
                fitBinaryUri3250 = provider.exposeFixture(fitPath).toString(),
                referenceVersion3250 = "CROSS65_BILATERAL_V1",
                poseFitBinaryUri3250 = posePath?.let { provider.exposeFixture(it).toString() })
            val pixels = IntArray(600 * 300)
            source.getPixels(pixels, 0, 600, 0, 0, 600, 300)
            // Whole-front reflection about x=290 maps the two rectangles onto themselves.
            val binary = ByteArray(pixels.size) { if ((pixels[it] and 255) > 127) 1 else 0 }
            PrecalRigidRadialAudit3250.save3250(context, binary, 600, 300, source, prior,
                left, right, (300f / 65) * 1.025f, Rect(0, 0, 600, 300),
                onRegistered3250 = onRegistered)
        } finally { source.recycle() }
    }

    private class AuditMediaProvider3250(private val directory: File) : ContentProvider() {
        val files = linkedMapOf<String, File>()
        private val byUri = linkedMapOf<Uri, File>()
        var rejectPng = false
        var rejectAuditJson = false
        fun exposeFixture(file: File): Uri {
            require(file.isFile) { "audit_fixture_not_created: $file" }
            val uri = Uri.parse("content://media/audit/fixture_${byUri.size}")
            byUri[uri] = file
            return uri
        }
        override fun onCreate() = true
        override fun insert(uri: Uri, values: ContentValues?): Uri {
            val name = requireNotNull(values?.getAsString(MediaStore.MediaColumns.DISPLAY_NAME))
            if (rejectPng && name.endsWith(".png")) error("fixture_png_export_failure")
            if (rejectAuditJson && name.startsWith("PRECAL_BILATERAL_AUDIT_")) error("fixture_json_export_failure")
            val target = Uri.parse("content://media/audit/${byUri.size}")
            val file = File(directory, name)
            // Robolectric's file-backed MediaStore double must create its
            // backing file before ContentResolver.openOutputStream() opens it.
            // The real Android MediaStore provider creates this internally.
            check(file.parentFile?.mkdirs() == true || file.parentFile?.isDirectory == true)
            if (!file.exists()) check(file.createNewFile()) {
                "audit_media_backing_file_not_created: $file"
            }
            files[name] = file
            byUri[target] = file
            return target
        }
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val path = requireNotNull(byUri[uri]) {
                "audit_media_unknown_uri: $uri mode=$mode known=${byUri.keys}"
            }
            check(path.exists()) { "audit_media_missing_backing_file: $path" }
            return ParcelFileDescriptor.open(path, ParcelFileDescriptor.parseMode(mode))
        }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 1
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 1
        override fun getType(uri: Uri): String? = null
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor? = null
    }
}
