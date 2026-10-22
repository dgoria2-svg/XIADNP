package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.vision.PrecalBinaryRadialPose3250
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import com.dg.precaldnp.vision.PrecalZ03Projection3250
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Active PRECAL pipeline:
 *
 * 1) observed inner rim from the 800 source-cross radials;
 * 2) source-cross -> pupil anchoring at GUESS, scale ONLY each eye's
 *    source-relative radius by Z (effective rim scale GUESS * Z);
 * 3) solve one SE(2) bilateral pose against REAL face radial hits with
 *    a +/-0.3mm metric coincidence guide;
 * 4) freeze pose AND scale, project the complete source tracing mask
 *    with those exact same transforms into the white/cyan evidence;
 * 5) leave V9/V10, FIL/OMA and measurement Z/2Z entirely untouched.
 *
 * Exactly 4 operator images: BEFORE, AFTER, ZOOM_OD, ZOOM_OI.
 * No competing GUESS/Z pose, no separate scale for polyline input.
 */
object PrecalRigidRadialAudit3250 {
    private const val TAG = "PRECAL_Z03_POSE3250"
    private const val HEADER3250 = 142
    private const val HALF_BAND_MM3250 = 0.3f

    private fun fmt3250(v3250: Float): String =
        if (v3250.isFinite()) String.format(Locale.US, "%.3f", v3250) else "NaN"

    fun save3250(
        ctx: Context, binary: ByteArray, w: Int, h: Int, source: Bitmap,
        prior: PrecalFrontalPrior3250, od: Point3250, oi: Point3250,
        guess: Float, roi: Rect,
        faceDepth3250: com.dg.precaldnp.vision.FaceDepthAudit3250? = null,
        poseRadialVeto3250: ByteArray? = null,
        onRegistered3250: (PrecalGuidedEvidence3250.Frame3250) -> Unit = {},
        saveDiagnosticImages3250: Boolean = true
    ) {
        require(w > 0 && h > 0 && binary.size == w * h)
        require(prior.referenceVersion3250 == "CROSS65_BILATERAL_V1" &&
                prior.radialLeft3250.size == 800 && prior.radialRight3250.size == 800)
        require(poseRadialVeto3250 == null || poseRadialVeto3250.size == binary.size)
        val left3250 = checkNotNull(prior.crossLeft3250)
        val right3250 = checkNotNull(prior.crossRight3250)

        val meanIrisZ3250 = faceDepth3250?.let {
            (it.visualLeftIrisZ3250 + it.visualRightIrisZ3250) / 2f
        }
        val deltaZ3250 =
            if (faceDepth3250?.valid3250 == true && meanIrisZ3250 != null)
                abs(faceDepth3250.bridgeZ3250 - meanIrisZ3250)
            else Float.NaN
        val validZ3250 =
            deltaZ3250.isFinite() && deltaZ3250 > 0f && deltaZ3250 < .20f
        val z3250 = if (validZ3250) 1f + deltaZ3250 else 1f

        val projection3250 = checkNotNull(PrecalZ03Projection3250.build3250(
            left3250, right3250, prior.pxPerMm3250,
            od, oi, roi.left, roi.top, guess, z3250
        ))
        val rawOd3250 = projection3250.projectRays3250(
            prior.radialRight3250, sourceRight3250 = true
        )
        val rawOi3250 = projection3250.projectRays3250(
            prior.radialLeft3250, sourceRight3250 = false
        )
        // Real face radial vs +/-0.3mm of the observed inner Precal rim.
        // No other pre-polyline registration competes for the active pose.
        val matched3250 = PrecalBinaryRadialPose3250.audit3250(
            observedBinary3250 = binary,
            veto3250 = poseRadialVeto3250,
            w3250 = w, h3250 = h,
            pupilOd3250 = Point3250(od.x3250 - roi.left, od.y3250 - roi.top),
            pupilOi3250 = Point3250(oi.x3250 - roi.left, oi.y3250 - roi.top),
            sourceOdProjected3250 = rawOd3250,
            sourceOiProjected3250 = rawOi3250,
            ppm3250 = projection3250.rimPxPerMm3250,
            matchHalfWidthMm3250 = HALF_BAND_MM3250
        )
        val pose3250 = matched3250.pose3250
        var accepted3250 = validZ3250 && matched3250.accepted3250 &&
            !matched3250.boundary3250

        fun readSourceMask3250(uri3250: String?): IntArray {
            val text3250 = checkNotNull(uri3250) { "precal_fit_mask_missing" }
            val bmp3250 = ctx.contentResolver.openInputStream(
                android.net.Uri.parse(text3250)
            )?.use { BitmapFactory.decodeStream(it) }
                ?: error("precal_fit_mask_decode_missing")
            try {
                check(bmp3250.width == source.width && bmp3250.height == source.height) {
                    "precal_fit_mask_size_mismatch"
                }
                return IntArray(source.width * source.height).also {
                    bmp3250.getPixels(it, 0, source.width,
                        0, 0, source.width, source.height)
                }
            } finally { bmp3250.recycle() }
        }

        // The pose-only band is 0.3mm from Precal's selected source rays.
        // The tracing mask is the COMPLETE original source band/bridge.
        val poseSource3250 = readSourceMask3250(prior.poseFitBinaryUri3250)
        val tracingSource3250 = readSourceMask3250(prior.fitBinaryUri3250)
        val guidedPixels3250 = poseSource3250.count { (it and 255)>127 }
        if (guidedPixels3250 < 8) {
            Log.w(TAG,"poseRejected=true reason=NO_0_3MM_PRECAL_GUIDE")
            accepted3250 = false
        }
        val narrowBefore3250 = projection3250.projectSourceMask3250(
            poseSource3250, source.width, source.height, w, h,
            PrecalBinaryRadialPose3250.Pose3250()
        )
        val narrowAfter3250 = projection3250.projectSourceMask3250(
            poseSource3250, source.width, source.height, w, h, pose3250
        )
        val tracingAfter3250 = projection3250.projectSourceMask3250(
            tracingSource3250, source.width, source.height, w, h, pose3250
        )

        Log.i(TAG, "PRECAL_Z03_POSE3250 " +
            "guess=${fmt3250(guess)} z=${fmt3250(z3250)} " +
            "rimPxmm=${fmt3250(projection3250.rimPxPerMm3250)} " +
            "guideHalfMm=$HALF_BAND_MM3250 " +
            "tx=${fmt3250(pose3250.tx3250)} " +
            "ty=${fmt3250(pose3250.ty3250)} " +
            "roll=${fmt3250(pose3250.rotation3250)} " +
            "scoreBefore=${fmt3250(matched3250.initial3250.balancedScore3250)} " +
            "scoreAfter=${fmt3250(matched3250.best3250.balancedScore3250)} " +
            "od=${fmt3250(matched3250.best3250.od3250.coverage3250)} " +
            "oi=${fmt3250(matched3250.best3250.oi3250.coverage3250)} " +
            "accepted=$accepted3250 " +
            "poseBandNZ=${narrowAfter3250.count { it.toInt()!=0 }} " +
            "traceBandNZ=${tracingAfter3250.count { it.toInt()!=0 }} " +
            "source=INNER_PRECAL_CROSSES_800 output=GUESS_TIMES_Z " +
            "poseAndPolylineScaleIdentical=true")

        // THIS is the only registered Precal frame used for white+cyan
        // completion and extraction of subsequent polylines. Never use the
        // narrow pose mask in its place.
        onRegistered3250(PrecalGuidedEvidence3250.Frame3250(
            w, h, roi.left, roi.top, tracingAfter3250,
            PrecalGuidedEvidence3250.Pose3250(
                pose3250.tx3250, pose3250.ty3250,
                pose3250.rotation3250, projection3250.rimPxPerMm3250
            ), accepted3250, !accepted3250, prior.referenceVersion3250
        ))

        if (!saveDiagnosticImages3250) return

        // 4 useful frames ONLY. Drawing failure must never invalidate the
        // already delivered registered mask used by V9/V10.
        runCatching {
            val before3250 = renderPose3250(binary, w, h, projection3250,
                rawOd3250, rawOi3250,
                narrowBefore3250, PrecalBinaryRadialPose3250.Pose3250(), od, oi, roi)
            val after3250 = renderPose3250(binary, w, h, projection3250,
                rawOd3250, rawOi3250,
                narrowAfter3250, pose3250, od, oi, roi)
            try {
                val stamp3250 = System.currentTimeMillis()
                val head3250 = listOf(
                    "PRECAL INNER | GUESS=${fmt3250(guess)} Z=${fmt3250(z3250)} " +
                        "RIM=${fmt3250(projection3250.rimPxPerMm3250)} px/mm",
                    "FACE blanco | PRECAL interno celeste | BANDA +/-0.3mm amarillo | PUPILAS magenta",
                    "SE2 Tx=${fmt3250(pose3250.tx3250)} " +
                        "Ty=${fmt3250(pose3250.ty3250)} roll=${fmt3250(pose3250.rotation3250)}",
                    "score=${fmt3250(matched3250.best3250.balancedScore3250)} " +
                        "accepted=$accepted3250 | misma escala para polis"
                )
                savePanel(ctx, before3250, "PRECAL_Z03_POSE_BEFORE_$stamp3250.png",
                    head3250.take(2) + listOf("Tx=0 Ty=0 roll=0",
                        "score=${fmt3250(matched3250.initial3250.balancedScore3250)}"))
                savePanel(ctx, after3250, "PRECAL_Z03_POSE_AFTER_$stamp3250.png", head3250)
                saveZoom3250(ctx, after3250, w, h,
                    Point3250(od.x3250 - roi.left, od.y3250 - roi.top),
                    projection3250.rimPxPerMm3250,
                    "OD", stamp3250, head3250)
                saveZoom3250(ctx, after3250, w, h,
                    Point3250(oi.x3250 - roi.left, oi.y3250 - roi.top),
                    projection3250.rimPxPerMm3250,
                    "OI", stamp3250, head3250)
            } finally { before3250.recycle(); after3250.recycle() }
        }.onFailure { Log.w(TAG, "poseImagesFailed=${it.message} activeFrameUnchanged=true", it) }
    }

    private fun renderPose3250(
        binary3250: ByteArray, w3250: Int, h3250: Int,
        projection3250: PrecalZ03Projection3250.Frame3250,
        rawOd3250: List<Point3250?>, rawOi3250: List<Point3250?>,
        band3250: ByteArray, pose3250: PrecalBinaryRadialPose3250.Pose3250,
        od3250: Point3250, oi3250: Point3250, roi3250: Rect
    ): Bitmap {
        val pixels3250 = IntArray(w3250 * h3250) { i3250 ->
            when {
                band3250[i3250].toInt()!=0 &&
                    binary3250[i3250].toInt()!=0 -> Color.rgb(255,204,56)
                band3250[i3250].toInt()!=0 -> Color.rgb(219,170,20)
                binary3250[i3250].toInt()!=0 -> Color.WHITE
                else -> Color.BLACK
            }
        }
        // Bitmap.createBitmap(colors, w, h, config) returns an IMMUTABLE
        // bitmap. Canvas(bitmap) would fail before any Z03 panel is exported.
        // Allocate a mutable bitmap, then copy the observed pixels into it.
        return Bitmap.createBitmap(w3250,h3250,
            Bitmap.Config.ARGB_8888).also { bitmap3250 ->
            bitmap3250.setPixels(pixels3250,0,w3250,0,0,w3250,h3250)
            val canvas3250 = Canvas(bitmap3250)
            val paint3250 = Paint().apply {
                isAntiAlias = false; color = Color.CYAN; strokeWidth = 1.0f
            }
            // Draw original Precal selected radial points, not the theoretical FIL.
            // They are already in GUESS*Z coordinates and receive only frozen SE2.
            for (list3250 in listOf(rawOd3250,rawOi3250)) {
                for (q3250 in list3250) if (q3250 != null) {
                    val p3250 = PrecalBinaryRadialPose3250.projectPoint3250(
                        q3250, pose3250, projection3250.center3250)
                    canvas3250.drawPoint(p3250.x3250,p3250.y3250,paint3250)
                }
            }
            paint3250.color = Color.MAGENTA
            paint3250.style = Paint.Style.STROKE
            for (q3250 in listOf(od3250,oi3250)) {
                val px3250 = q3250.x3250 - roi3250.left
                val py3250 = q3250.y3250 - roi3250.top
                canvas3250.drawCircle(px3250,py3250,4.5f,paint3250)
                canvas3250.drawLine(px3250-7f,py3250,px3250+7f,py3250,paint3250)
                canvas3250.drawLine(px3250,py3250-7f,px3250,py3250+7f,paint3250)
            }
        }
    }

    private fun saveZoom3250(
        ctx3250: Context, full3250: Bitmap, w3250: Int, h3250: Int,
        pupil3250: Point3250, scale3250: Float,
        eye3250: String, stamp3250: Long, header3250: List<String>
    ) {
        val radiusX3250 = (34f * scale3250).roundToInt().coerceAtLeast(70)
        val radiusY3250 = (31f * scale3250).roundToInt().coerceAtLeast(65)
        val x03250 = max(0,pupil3250.x3250.roundToInt()-radiusX3250)
        val y03250 = max(0,pupil3250.y3250.roundToInt()-radiusY3250)
        val x13250 = min(w3250,pupil3250.x3250.roundToInt()+radiusX3250)
        val y13250 = min(h3250,pupil3250.y3250.roundToInt()+radiusY3250)
        if (x13250 <= x03250 || y13250 <= y03250) return
        val crop3250 = Bitmap.createBitmap(full3250,x03250,y03250,
            x13250-x03250,y13250-y03250)
        try {
            savePanel(ctx3250,crop3250,"PRECAL_Z03_POSE_ZOOM_${eye3250}_$stamp3250.png",
                listOf("PRECAL Z03 ZOOM $eye3250 | MISMA POSE Y ESCALA",
                    header3250[0],header3250[1],header3250[3]))
        } finally {crop3250.recycle()}
    }

    internal fun savePanel(ctx: Context, body: Bitmap, name: String, lines: List<String>) {
        val output = Bitmap.createBitmap(body.width,body.height+HEADER3250,
            Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(output)
            canvas.drawColor(Color.BLACK)
            canvas.drawBitmap(body,0f,HEADER3250.toFloat(),null)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; textSize = 14f
            }
            lines.forEachIndexed { i,s -> canvas.drawText(s,7f,18f+i*27f,paint) }
            savePng(ctx,output,name)
        } finally {output.recycle()}
    }

    internal fun savePng(ctx: Context, bitmap: Bitmap, name: String) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,name)
            put(MediaStore.Images.Media.MIME_TYPE,"image/png")
            if (Build.VERSION.SDK_INT>=29) {
                put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/medirDNP")
                put(MediaStore.Images.Media.IS_PENDING,1)
            }
        }
        val resolver=ctx.contentResolver
        val uri=checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
            }
            if (Build.VERSION.SDK_INT>=29)resolver.update(uri,
                ContentValues().apply{put(MediaStore.Images.Media.IS_PENDING,0)},null,null)
            Log.d(TAG,"saved=true name=$name")
        } catch (t:Throwable) {resolver.delete(uri,null,null);throw t}
    }

    internal fun saveJson(ctx: Context, name: String, text: String) {
        if (Build.VERSION.SDK_INT<29) {
            val dir=File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),"medirDNP")
            dir.mkdirs()
            File(dir,name).writeText(text)
            return
        }
        val values=ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,name)
            put(MediaStore.MediaColumns.MIME_TYPE,"application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/medirDNP")
            put(MediaStore.MediaColumns.IS_PENDING,1)
        }
        val resolver=ctx.contentResolver
        val uri=checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use {
                it.write(text.toByteArray(Charsets.UTF_8))
            }
            resolver.update(uri,ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING,0)
            },null,null)
        } catch (t:Throwable){resolver.delete(uri,null,null);throw t}
    }
}
