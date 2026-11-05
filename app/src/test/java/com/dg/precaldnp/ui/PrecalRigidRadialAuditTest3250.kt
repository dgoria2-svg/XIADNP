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
        val context=RuntimeEnvironment.getApplication()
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

    private fun z03TestContext3250(): String {
        val logs3250=ShadowLog.getLogsForTag("PRECAL_Z03_POSE3250")
            .joinToString(" || ") { it.msg }
        return "files=${provider.files.keys}; z03Log=$logs3250"
    }

    @Test fun savesExactlyThreeIndependentlyFittedPrecalPoseComparisons() {
        var authoritative3250:PrecalGuidedEvidence3250.Frame3250?=null
        runAudit(exportComparison3250=true) { authoritative3250=it }
        val names=listOf("PRECAL_COMPARE_GUESS_","PRECAL_COMPARE_GUESS_Z_",
            "PRECAL_COMPARE_GUESS_Z_FIL_")
        for(prefix in names) {
            // Prefixes are nested: GUESS_ also prefixes GUESS_Z_.
            // Match a numeric capture timestamp immediately after each name.
            val filePattern3250=Regex("^" + Regex.escape(prefix) + "[0-9]+\\.png$")
            val matches=provider.files.entries.filter{filePattern3250.matches(it.key)}
            assertEquals("Exactly one picture for $prefix; ${z03TestContext3250()}",
                1,matches.size)
            val bitmap=BitmapFactory.decodeFile(matches.single().value.absolutePath)
            assertNotNull(bitmap)
            assertTrue(bitmap.width>100)
            assertTrue(bitmap.height>142)
            bitmap.recycle()
        }
        assertEquals("Only three candidate PNGs; no previous bulky diagnostics",3,
            provider.files.keys.count{it.endsWith(".png")})
        val compareLogs3250=ShadowLog.getLogsForTag("PRECAL_Z03_POSE3250")
            .map{it.msg}.filter{it.startsWith("PRECAL_POSE_COMPARE3250")}
        assertEquals("Each hypothesis must run its own bilateral fit",3,compareLogs3250.size)
        assertTrue(compareLogs3250.any{
            it.contains("variant=GUESS_Z_FIL") &&
            it.contains("filY=0.989") && it.contains("activeForPolylines=false")
        })
        assertTrue(compareLogs3250.any{
            it.contains("variant=GUESS_Z ") && it.contains("activeForPolylines=true")
        })
        // Running the two extra comparisons must have ZERO influence over
        // the official Z-only mask that feeds white/cyan polylines.
        var withoutComparison3250:PrecalGuidedEvidence3250.Frame3250?=null
        runAudit { withoutComparison3250=it }
        val a3250=checkNotNull(authoritative3250)
        val b3250=checkNotNull(withoutComparison3250)
        assertArrayEquals("Same full tracing mask whether comparisons run or not",
            b3250.fitMaskU83250,a3250.fitMaskU83250)
        assertEquals(b3250.pose3250.lockedPxmm3250,
            a3250.pose3250.lockedPxmm3250,1e-5f)
        assertEquals(b3250.pose3250.txPx3250,a3250.pose3250.txPx3250,1e-5f)
        assertEquals(b3250.pose3250.tyPx3250,a3250.pose3250.tyPx3250,1e-5f)
        assertEquals(b3250.pose3250.rotationDeg3250,a3250.pose3250.rotationDeg3250,1e-5f)
    }

    @Test fun rejectsEmpty03GuideButKeepsFullProjectedTracingMask() {
        var frame:PrecalGuidedEvidence3250.Frame3250?=null
        runAudit(emptyPoseMask=true) { frame=it }
        val result=checkNotNull(frame)
        assertFalse("No tight source guide means pose cannot become official",result.available3250)
        assertTrue("Full tracing mask must remain independent of the tight guide",
            result.fitMaskU83250.count{it.toInt()!=0}>100)
    }

    @Test fun pngExportFailureDoesNotBlockActiveFrame() {
        provider.rejectPng=true
        var frame:PrecalGuidedEvidence3250.Frame3250?=null
        runAudit(exportComparison3250=true) { frame=it }
        assertNotNull("Drawing/export must not be a geometry prerequisite",frame)
    }

    @Test fun deliversCompleteProjectedSourceMaskWithFrozenScale() {
        var frame:PrecalGuidedEvidence3250.Frame3250?=null
        runAudit { frame=it }
        val result=checkNotNull(frame)
        assertEquals(600,result.width3250)
        assertEquals(300,result.height3250)
        assertTrue("Projected complete mask must not be replaced by tight guide",
            result.fitMaskU83250.count{it.toInt()!=0}>100)
        assertEquals("GUESS*Z locked in frame",(300f/65f)*1.04f,
            result.pose3250.lockedPxmm3250,1e-3f)
    }

    @Test fun exportsFinalPolylinePointsAndTheirEvidenceProvenanceWithoutOldBinaryPng() {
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
            listOf(PrecalGuidedEvidenceRenderer3250.Eye3250("OD",100,200,result,polys)),
            odPupilGlobal3250=PointF(120f,210f), oiPupilGlobal3250=PointF(240f,210f),
            odPupilReal3250=true, oiPupilReal3250=false,
            hboxMm3250=9.1f, faceScaleOd3250=4.5f, faceScaleOi3250=4.5f)
        for(prefix in listOf("PRECAL_GUIDED_EVIDENCE_","PRECAL_GUIDED_POLYS_FIL_PUPILS_"))
            assertTrue("Current diagnostic PNG missing: $prefix",
                provider.files.keys.any{it.startsWith(prefix)})
        assertFalse("Removed redundant binary PNG must not be resurrected",
            provider.files.keys.any{it.startsWith("PRECAL_GUIDED_BINARY_")})
        assertEquals("Two current PNG panels only",2,
            provider.files.keys.count{it.endsWith(".png")})
        // The actual frame mask is still available in memory; its data
        // must remain independent of which PNG panels are saved.
        assertEquals(1,mask[10*w+20].toInt())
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
            listOf(PrecalGuidedEvidenceRenderer3250.Eye3250("OD",100,200,result,polys)),
            odPupilGlobal3250=PointF(120f,210f), oiPupilGlobal3250=PointF(240f,210f),
            odPupilReal3250=true, oiPupilReal3250=false,
            hboxMm3250=9.1f, faceScaleOd3250=4.5f, faceScaleOi3250=4.5f)
        // All three pixels come from the same real PROJECTED_PRECAL row.
        // Final POLYS adds magenta on the mask boundary, then YELLOW at
        // the real pupil (20,10). Test each intended layer at an unoccluded
        // location rather than requiring magenta UNDER the yellow pupil.
        data class Pixel3250(val prefix3250:String,val x3250:Int,
            val color3250:Int,val layer3250:String)
        val actual3250=listOf(
            Pixel3250("PRECAL_GUIDED_EVIDENCE_",20,Color.CYAN,"projected band"),
            Pixel3250("PRECAL_GUIDED_POLYS_FIL_PUPILS_",36,Color.MAGENTA,
                "registered mask boundary"),
            Pixel3250("PRECAL_GUIDED_POLYS_FIL_PUPILS_",20,Color.YELLOW,
                "observed pupil")
        )
        for(check3250 in actual3250) {
            val bitmap=BitmapFactory.decodeFile(
                provider.files.entries.single{
                    it.key.startsWith(check3250.prefix3250)
                }.value.absolutePath)
            try {
                val yOnPanel3250=bitmap.height-h+10
                assertEquals("Unexpected ${check3250.layer3250}",
                    check3250.color3250,
                    bitmap.getPixel(check3250.x3250,yOnPanel3250))
            } finally{bitmap.recycle()}
        }
        assertFalse("Redundant binary PNG was retired; provenance lives in JSON",
            provider.files.keys.any{it.startsWith("PRECAL_GUIDED_BINARY_")})
        assertEquals(1,frame.fitMaskU83250[10*w+20].toInt())
        val json=JSONObject(provider.files.entries.single{it.key.startsWith("PRECAL_GUIDED_AUDIT_")}.value.readText())
        assertTrue(json.getBoolean("estimatedPriorPixelsFeedRadial"))
        val row=json.getJSONArray("eyes").getJSONObject(0).getJSONArray("polylines").getJSONObject(0).getJSONArray("points").getJSONObject(0)
        assertEquals("PROJECTED_PRECAL",row.getString("origin"))
    }

    @Test fun noJsonAuditsAreExportedOrRequired() {
        provider.rejectAuditJson=true
        var frame:PrecalGuidedEvidence3250.Frame3250?=null
        runAudit(exportComparison3250=true) { frame=it }
        assertNotNull(frame)
        assertEquals("Exactly three comparison images; ${z03TestContext3250()}",
            3,provider.files.keys.count{it.startsWith("PRECAL_COMPARE_")})
        assertFalse(provider.files.keys.any{it.endsWith(".json")})
    }

    private fun runAudit(emptyPoseMask:Boolean=false,
                         exportComparison3250:Boolean=false,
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
            } else fitPath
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
                filScaleY3250 = .989023f,
                radialLeft3250 = contour(140f), radialRight3250 = contour(440f),
                fitBinaryUri3250 = provider.exposeFixture(fitPath).toString(),
                referenceVersion3250 = "CROSS65_BILATERAL_V1",
                poseFitBinaryUri3250 = provider.exposeFixture(posePath).toString())
            val pixels = IntArray(600 * 300)
            source.getPixels(pixels, 0, 600, 0, 0, 600, 300)
            // Whole-front reflection about x=290 maps the two rectangles onto themselves.
            val binary = ByteArray(pixels.size) { if ((pixels[it] and 255) > 127) 1 else 0 }
            val depth=com.dg.precaldnp.vision.FaceDepthAudit3250.fromRaw3250(
                noseZ3250=0f,bridgeZ3250=.04f,visualLeftIrisZ3250=0f,
                visualRightIrisZ3250=0f,timestampMs3250=0L)
            PrecalRigidRadialAudit3250.save3250(context, binary, 600, 300, source, prior,
                right, left, 300f / 65f, Rect(0, 0, 600, 300),
                faceDepth3250=depth,onRegistered3250=onRegistered,
                saveDiagnosticImages3250=exportComparison3250)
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
