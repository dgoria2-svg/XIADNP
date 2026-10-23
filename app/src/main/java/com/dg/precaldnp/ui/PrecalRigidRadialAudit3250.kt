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
 * Comparison mode exports just three independently fitted pictures:
 * GUESS, GUESS*Z, GUESS*Z+FIL_Y. Only GUESS*Z is fed to polylines.
 * No separate scale or independent-eye pose for the official tracing path.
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
        saveDiagnosticImages3250: Boolean = true,
        saveRadialDiagnostics3250: Boolean = false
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
        // Experimental source metric contract only: never alters official pose/mask.
        if ((ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            val bridge3250 = com.dg.precaldnp.vision.PrecalWholeFrameSimilarity3250
                .measureBridge3250(prior.radialLeft3250,prior.radialRight3250,
                    prior.pxPerMm3250)
            val global3250 = com.dg.precaldnp.vision.PrecalWholeFrameSimilarity3250
                .build3250(left3250,right3250,prior.pxPerMm3250,
                    od,oi,roi.left,roi.top,guess,z3250)
            if (bridge3250 != null && global3250 != null) {
                val neutral3250=global3250.projectedBridgeGapPx3250(bridge3250,
                    com.dg.precaldnp.vision.PrecalWholeFrameSimilarity3250.Pose3250())
                Log.i("PRECAL_FRAME_CONTRACT3250",
                    "sourceBoxingGapMm=${fmt3250(bridge3250.boxingGapMm3250)} " +
                    "sourcePxmm=${fmt3250(prior.pxPerMm3250)} " +
                    "faceScalePxmm=${fmt3250(guess*z3250)} " +
                    "neutralGapPx=${fmt3250(neutral3250)} " +
                    "correctionRange=0.98..1.02 " +
                    "crossesAreNotBridge=true " +
                    "FIL_OMA_CORRESPONDENCE=UNVERIFIED " +
                    "officialPoseUnchanged=true")
            } else {
                Log.w("PRECAL_FRAME_CONTRACT3250",
                    "sourceBridgeOrFrameUnavailable=true FIL_OMA_CORRESPONDENCE=UNVERIFIED")
            }
        }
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


        // Passive replay; never changes matched, accepted, tracingAfter or registered frame.
        if (saveRadialDiagnostics3250 && (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            runCatching {
                val pupilOdLocal3250=Point3250(od.x3250-roi.left,od.y3250-roi.top)
                val pupilOiLocal3250=Point3250(oi.x3250-roi.left,oi.y3250-roi.top)
                val diagnostic3250=PrecalBinaryRadialPose3250.diagnoseFrozen3250(
                    binary,poseRadialVeto3250,w,h,pupilOdLocal3250,pupilOiLocal3250,
                    rawOd3250,rawOi3250,projection3250.rimPxPerMm3250,matched3250)
                val stampAudit3250=System.currentTimeMillis()
                saveJson(ctx,"PRECAL_RADIAL_RAYS_${stampAudit3250}.csv",
                    diagnostic3250.csv3250,"text/csv")
                Log.i("PRECAL_RADIAL_DIAG3250",diagnostic3250.summary3250)
                for (eye3250 in listOf("OD","OI")) {
                    val sourceRight3250=eye3250=="OD"
                    val cross3250=if(sourceRight3250)right3250 else left3250
                    val pupil3250=if(sourceRight3250)pupilOdLocal3250 else pupilOiLocal3250
                    val anchor3250=projection3250.map3250(cross3250,sourceRight3250,pose3250)
                    Log.i("PRECAL_RADIAL_DIAG3250",
                        "ANCHOR eye=$eye3250 dx=${anchor3250.x3250-pupil3250.x3250} dy=${anchor3250.y3250-pupil3250.y3250}")
                }
                for (eye3250 in listOf("OD","OI")) {
                    for (stage3250 in listOf("ZERO","BEST")) {
                        val pupil3250=if(eye3250=="OD")pupilOdLocal3250 else pupilOiLocal3250
                        val pixels3250=IntArray(w*h){ if(binary[it].toInt()!=0) Color.WHITE else Color.BLACK }
                        val bmp3250 = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                            setPixels(pixels3250, 0, w, 0, 0, w, h)
                                               }
                        try {
                            val canvas3250=Canvas(bmp3250)
                            val pen3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeWidth=1f}
                            for (r3250 in diagnostic3250.rows3250) {
                                if(r3250.eye3250!=eye3250 || r3250.stage3250!=stage3250 ||
                                    !r3250.expected3250.isFinite()) continue
                                val a3250=(r3250.index3250*2.0*Math.PI/800.0)
                                val co3250=kotlin.math.cos(a3250).toFloat()
                                val si3250=kotlin.math.sin(a3250).toFloat()
                                val ex3250=pupil3250.x3250+r3250.expected3250*co3250
                                val ey3250=pupil3250.y3250+r3250.expected3250*si3250
                                pen3250.color=Color.CYAN
                                canvas3250.drawPoint(ex3250,ey3250,pen3250)
                                if(r3250.nearest3250.isFinite()){
                                    val ox3250=pupil3250.x3250+r3250.nearest3250*co3250
                                    val oy3250=pupil3250.y3250+r3250.nearest3250*si3250
                                    pen3250.color=when {
                                        !r3250.within3250 -> Color.RED
                                        !r3250.continuous3250 -> Color.YELLOW
                                        else -> Color.GREEN
                                    }
                                    canvas3250.drawLine(ex3250,ey3250,ox3250,oy3250,pen3250)
                                }
                            }
                            pen3250.color=Color.MAGENTA;pen3250.strokeWidth=3f
                            canvas3250.drawCircle(pupil3250.x3250,pupil3250.y3250,5f,pen3250)
                            savePng(ctx,bmp3250,"PRECAL_RADIAL_${eye3250}_${stage3250}_${stampAudit3250}.png")
                        } finally {bmp3250.recycle()}
                    }
                }
            }.onFailure { Log.w("PRECAL_RADIAL_DIAG3250","passive_export_failure",it) }
        }

        if (!saveDiagnosticImages3250) return

        // Three INDEPENDENT metric hypotheses, each with its own bilateral
        // Tx/Ty/roll search over the SAME 800 source rays and face white pixels.
        // This comparison never changes the registered Z-only frame already
        // delivered above. No automatic winner, no second tracing pose.
        val stamp3250 = System.currentTimeMillis()
        val filY3250 = prior.filScaleY3250.takeIf {
            it.isFinite() && it in .90f..1.10f
        } ?: 1f
        val hypotheses3250 = listOf(
            Triple("GUESS",1f,1f),
            Triple("GUESS_Z",z3250,1f),
            Triple("GUESS_Z_FIL",z3250,filY3250)
        )
        for ((variant3250, zCandidate3250, filYCandidate3250) in hypotheses3250) {
            runCatching {
                val projected3250 = if (variant3250 == "GUESS_Z")
                    projection3250 else checkNotNull(PrecalZ03Projection3250.build3250(
                        left3250,right3250,prior.pxPerMm3250,
                        od,oi,roi.left,roi.top,guess,zCandidate3250,
                        verticalScale3250=filYCandidate3250
                    ))
                val odRays3250 = if (variant3250 == "GUESS_Z")
                    rawOd3250 else projected3250.projectRays3250(
                        prior.radialRight3250,sourceRight3250=true)
                val oiRays3250 = if (variant3250 == "GUESS_Z")
                    rawOi3250 else projected3250.projectRays3250(
                        prior.radialLeft3250,sourceRight3250=false)
                val fit3250 = if (variant3250 == "GUESS_Z") matched3250
                else PrecalBinaryRadialPose3250.audit3250(
                    observedBinary3250=binary,
                    veto3250=poseRadialVeto3250,
                    w3250=w,h3250=h,
                    pupilOd3250=Point3250(od.x3250-roi.left,od.y3250-roi.top),
                    pupilOi3250=Point3250(oi.x3250-roi.left,oi.y3250-roi.top),
                    sourceOdProjected3250=odRays3250,
                    sourceOiProjected3250=oiRays3250,
                    ppm3250=projected3250.rimPxPerMm3250,
                    matchHalfWidthMm3250=HALF_BAND_MM3250,
                    // Identical real Face radial sampling on every variant.
                    observedScanPpm3250=projection3250.rimPxPerMm3250
                )
                val guide3250 = if (variant3250 == "GUESS_Z")
                    narrowAfter3250 else projected3250.projectSourceMask3250(
                        poseSource3250,source.width,source.height,w,h,fit3250.pose3250)
                val bitmap3250 = renderPose3250(
                    binary,w,h,projected3250,odRays3250,oiRays3250,
                    guide3250,fit3250.pose3250,od,oi,roi
                )
                try {
                    val p3250 = fit3250.pose3250
                    val fitScore3250 = fit3250.best3250
                    val acceptedCandidate3250 = fit3250.accepted3250 &&
                        !fit3250.boundary3250 && guidedPixels3250 >= 8
                    val detail3250 = listOf(
                        "$variant3250 | GUESS=${fmt3250(guess)} Z=${fmt3250(zCandidate3250)} FIL_Y=${fmt3250(filYCandidate3250)}",
                        "X=${fmt3250(projected3250.rimPxPerMm3250)} Y=${fmt3250(projected3250.rimPxPerMmY3250)} px/mm | +/-0.3mm",
                        "BLANCO Face | CELESTE Precal interno 800 | AMARILLO guia | MAGENTA pupilas",
                        "Tx=${fmt3250(p3250.tx3250)} Ty=${fmt3250(p3250.ty3250)} roll=${fmt3250(p3250.rotation3250)} score=${fmt3250(fitScore3250.balancedScore3250)} OD=${fmt3250(fitScore3250.od3250.coverage3250)} OI=${fmt3250(fitScore3250.oi3250.coverage3250)}"
                    )
                    savePanel(ctx,bitmap3250,
                        "PRECAL_COMPARE_${variant3250}_${stamp3250}.png",detail3250)
                    Log.i(TAG, "PRECAL_POSE_COMPARE3250 " +
                        "variant=$variant3250 " +
                        "guess=${fmt3250(guess)} z=${fmt3250(zCandidate3250)} " +
                        "filY=${fmt3250(filYCandidate3250)} " +
                        "ppmX=${fmt3250(projected3250.rimPxPerMm3250)} " +
                        "ppmY=${fmt3250(projected3250.rimPxPerMmY3250)} " +
                        "tx=${fmt3250(p3250.tx3250)} " +
                        "ty=${fmt3250(p3250.ty3250)} " +
                        "roll=${fmt3250(p3250.rotation3250)} " +
                        "score=${fmt3250(fitScore3250.balancedScore3250)} " +
                        "od=${fmt3250(fitScore3250.od3250.coverage3250)} " +
                        "oi=${fmt3250(fitScore3250.oi3250.coverage3250)} " +
                        "odBottom=${fmt3250(fitScore3250.od3250.bottomCoverage3250)} " +
                        "oiBottom=${fmt3250(fitScore3250.oi3250.bottomCoverage3250)} " +
                        "accepted=$acceptedCandidate3250 " +
                        "activeForPolylines=${variant3250 == "GUESS_Z"} " +
                        "filDoubleApplied=false")
                } finally {bitmap3250.recycle()}
            }.onFailure {
                Log.w(TAG,"variantFailed=$variant3250 reason=${it.message} " +
                    "activeFrameUnchanged=true",it)
            }
        }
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

    internal fun saveJson(ctx: Context, name: String, text: String, mime: String = "application/json") {
        if (Build.VERSION.SDK_INT<29) {
            val dir=File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),"medirDNP")
            dir.mkdirs()
            File(dir,name).writeText(text)
            return
        }
        val values=ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,name)
            put(MediaStore.MediaColumns.MIME_TYPE,mime)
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
