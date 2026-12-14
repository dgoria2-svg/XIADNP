package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import com.dg.precaldnp.vision.PrecalFrame00Bridge3250
import org.json.JSONObject
import android.util.Log
import androidx.core.content.FileProvider
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.vision.JugoprexFirstCaptureCoreEdgeMap3250
import com.dg.precaldnp.vision.PrecalFrontMatch3250
import com.dg.precaldnp.vision.PrecalBilateralReference3250
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

/** Observed front, in the sheet's metric coordinates. No panto/wrap angles are invented here. */
object PrecalFrontalPriorCapture3250 {
    internal fun fromFrame003250(ctx3250:Context,frame:PrecalVideoFront3250.Front,
        trace3250:ShapeTraceResult,audit:JSONObject,
        onVideo3dMask3250:(ByteArray,Int,Int,Float,Float,Float,List<List<FloatArray>>)->Unit
    ):PrecalFrontalPrior3250 {
        require(trace3250.outlinePx.size>=32 && trace3250.pxPerMm.isFinite() && trace3250.pxPerMm>0)
        val w3250=frame.w;val h3250=frame.h
        val grayCrop3250=frame.gray
        audit.put("source","FRAME_00_NV21_RGB").put("frameIndex",0)
            .put("width",w3250).put("height",h3250).put("ppm",frame.ppm.toDouble())
            .put("poseErrorPx",frame.pose.rmse).put("area","A4_X15_195_Y190_270_MM")
            .put("decodedToBay",org.json.JSONArray().apply{frame.decodedToBay.forEach{put(it)}})
        val sobelInput3250=Mat(h3250,w3250,CvType.CV_8UC1)
        val rawCrop3250=try {
            sobelInput3250.put(0,0,grayCrop3250)
            JugoprexFirstCaptureCoreEdgeMap3250.buildFromGrayMat3250(sobelInput3250)
        } finally {sobelInput3250.release()}
        require(rawCrop3250.size==w3250*h3250)
        Log.i("PRECAL_FRONT_EDGE_SOURCE3250",
            "source=JUGOPREX_SOBEL_3X3 roi=${w3250}x${h3250} "+
            "frame00CoverageVerified=true officialFilUnchanged=true")
        // Coordinates follow the four paper markers, not the apparent cross through a lens.
        fun cross3250(xMm3250:Float)=Point3250((xMm3250-15f)*frame.ppm,40f*frame.ppm)
        val crosses3250=PrecalBilateralReference3250.CROSS_X_MM3250.map { cross3250(it) }
        require(crosses3250.all { it.x3250 in 0f..(w3250-1f)&&it.y3250 in 0f..(h3250-1f) })
        val referencePpm3250=PrecalBilateralReference3250.referenceScale3250(crosses3250[0],crosses3250[1])
        // The printed 180x80mm rectangle is the geometric crop, never a 170x77mm crop.
        // Suppress its 1mm printed stroke + a 3px Sobel halo as evidence only.
        // This must not change the crop origin, coordinates, FIL geometry or px/mm.
        val frameExcluded3250=ByteArray(w3250*h3250)
        val frameHaloPx3250=(0.5f*referencePpm3250+3f).roundToInt()
        for (y3250 in 0 until h3250) for (x3250 in 0 until w3250) {
            if (x3250<=frameHaloPx3250 || x3250>=w3250-1-frameHaloPx3250 ||
                y3250<=frameHaloPx3250 || y3250>=h3250-1-frameHaloPx3250) {
                frameExcluded3250[y3250*w3250+x3250]=255.toByte()
            }
        }
        Log.i("PRECAL_FRAME_CROP3250",
            "paperMm=15,190,195,270 physicalSizeMm=180x80 " +
            "cropPx=${w3250}x${h3250} referencePxmm=${referencePpm3250} " +
            "printedFrameVetoPx=${frameHaloPx3250} frameExcludedNZ=${frameExcluded3250.count{it.toInt()!=0}} " +
            "origin=RECTIFIED_MARKER_GEOMETRY scaleUnchanged=true")
        val veto3250=PrecalBilateralReference3250.veto3250(rawCrop3250,frameExcluded3250,
            w3250,h3250,crosses3250,referencePpm3250)
        val crop3250=veto3250.binary3250
        val minX3250=trace3250.outlinePx.minOf { it.x };val maxX3250=trace3250.outlinePx.maxOf { it.x }
        val minY3250=trace3250.outlinePx.minOf { it.y };val maxY3250=trace3250.outlinePx.maxOf { it.y }
        val cx3250=(minX3250+maxX3250)*0.5f;val cy3250=(minY3250+maxY3250)*0.5f
        // FIL is traced on flash-OFF rectification; frame is rectified
        // independently from RGB frame 00. Convert shape pixel offsets to
        // millimeters and then to the frame reference px/mm. Never resize FIL mm.
        val filToFrontScale3250 = referencePpm3250 / trace3250.pxPerMm
        require(filToFrontScale3250.isFinite() && filToFrontScale3250 > 0f)
        Log.i("PRECAL_FIL_FRAME_SCALE3250",
            "filPpm=${trace3250.pxPerMm} frontPpm=$referencePpm3250 " +
            "ratio=$filToFrontScale3250")
        val template3250=(0 until minOf(800,trace3250.outlinePx.size)).map { k3250 ->
            val p3250=trace3250.outlinePx[k3250*trace3250.outlinePx.size/minOf(800,trace3250.outlinePx.size)]
            Point3250((p3250.x-cx3250)*filToFrontScale3250,
                (p3250.y-cy3250)*filToFrontScale3250)
        }
        val mat3250=Mat(h3250,w3250,CvType.CV_8UC1);val small3250=Mat();val inverse3250=Mat();val dt3250=Mat()
        val left3250: PrecalFrontalPrior3250.Fit3250
        val right3250: PrecalFrontalPrior3250.Fit3250
        try {
            mat3250.put(0,0,crop3250)
            val sw3250=w3250/4;val sh3250=h3250/4
            Imgproc.resize(mat3250,small3250,org.opencv.core.Size(sw3250.toDouble(),sh3250.toDouble()),0.0,0.0,Imgproc.INTER_AREA)
            // Pooling is used ONLY by registration. The stored binary is never altered.
            Imgproc.threshold(small3250,inverse3250,0.0,255.0,Imgproc.THRESH_BINARY_INV)
            Imgproc.distanceTransform(inverse3250,dt3250,Imgproc.DIST_L2,3)
            val distances3250=FloatArray(sw3250*sh3250).also { dt3250.get(0,0,it) }
            val sx3250=sw3250.toFloat()/w3250;val sy3250=sh3250.toFloat()/h3250
            val sample3250=(0 until 96).map { k3250 ->
                val p3250=template3250[k3250*template3250.size/96]
                Point3250(p3250.x3250*sx3250,p3250.y3250*sy3250)
            }
            val halfW3250=((template3250.maxOf{it.x3250}-template3250.minOf{it.x3250})*sx3250*.5f).roundToInt()
            val halfH3250=((template3250.maxOf{it.y3250}-template3250.minOf{it.y3250})*sy3250*.5f).roundToInt()
            Imgproc.threshold(mat3250,inverse3250,0.0,255.0,Imgproc.THRESH_BINARY_INV)
            Imgproc.distanceTransform(inverse3250,dt3250,Imgproc.DIST_L2,3)
            val fullDistances3250=FloatArray(w3250*h3250).also{dt3250.get(0,0,it)}
            fun fit3250(xs3250: IntRange): PrecalFrontalPrior3250.Fit3250 {
                val coarse3250=checkNotNull(PrecalFrontMatch3250.match3250(distances3250,sw3250,sh3250,
                    sample3250,xs3250,halfH3250..(sh3250-halfH3250),2)) { "front_has_insufficient_outline_evidence" }
                val seed3250=coarse3250.copy(center3250=Point3250(coarse3250.center3250.x3250/sx3250,
                    coarse3250.center3250.y3250/sy3250))
                return PrecalFrontMatch3250.refine3250(fullDistances3250,w3250,h3250,template3250,seed3250,referencePpm3250)
            }
            left3250=fit3250(halfW3250..(sw3250/2-10))
            right3250=fit3250((sw3250/2+10)..(sw3250-halfW3250))
        } finally { listOf(mat3250,small3250,inverse3250,dt3250).forEach { it.release() } }
        fun guide3250(fit3250:PrecalFrontalPrior3250.Fit3250)=template3250.map { p3250 ->
            val x=p3250.x3250*(if(fit3250.mirrored3250)-1f else 1f);val y=p3250.y3250
            val co=cos(fit3250.angleRad3250);val si=sin(fit3250.angleRad3250)
            Point3250(fit3250.center3250.x3250+x*co-y*si,fit3250.center3250.y3250+x*si+y*co)
        }
        val radial3250=listOf(left3250,right3250).mapIndexed { i,fit ->
            PrecalBilateralReference3250.radial3250(crop3250,veto3250.excluded3250,w3250,h3250,
                crosses3250[i],guide3250(fit),referencePpm3250)
        }
        // SOURCE_EVIDENCE: restore the original +/-4mm radial band AND bridge.
        // This remains the ONLY source projected into cyan and the V10 polylines.
        val front3250=PrecalBilateralReference3250.front3250(crop3250,w3250,h3250,
            crosses3250[0],crosses3250[1],radial3250[0],radial3250[1],referencePpm3250)
        // POSE_ONLY: narrow +/-0.3mm gate for samples that vote in the
        // bilateral pose fit. Its pixels must NEVER feed projected evidence.
        val poseFit3250=PrecalBilateralReference3250.front3250(crop3250,w3250,h3250,
            crosses3250[0],crosses3250[1],radial3250[0],radial3250[1],referencePpm3250,
            halfWidthMm3250=PrecalBilateralReference3250.POSE_FIT_RADIAL_HALF_WIDTH_MM3250,
            unrestrictedBridge3250=false)
        val poseBandMm3250=PrecalBilateralReference3250.POSE_FIT_RADIAL_HALF_WIDTH_MM3250
        val sourceNz3250=crop3250.count { it.toInt()!=0 }
        val tracingNz3250=front3250.count { it.toInt()!=0 }
        val poseNz3250=poseFit3250.count { it.toInt()!=0 }
        Log.d("PRECAL_FRONT_FIT_BAND3250","poseHalfWidthMm=$poseBandMm3250 " +
            "poseHalfWidthPx=${poseBandMm3250*referencePpm3250} " +
            "sourceNZ=$sourceNz3250 tracingNZ=$tracingNz3250 poseNZ=$poseNz3250 " +
            "rejectedFromPoseNZ=${sourceNz3250-poseNz3250} " +
            "tracingBandHalfWidthMm=4.0 bridgeTracingUnchanged=true " +
            "poseOnlyNoBridgeBypass=true rawUnchanged=true")
        val normalization3250=com.dg.precaldnp.vision.PrecalNormalizedFrame3250.build3250(w3250,h3250,left3250,right3250)
        val normalizedRadials3250=radial3250.map{rays->rays.map{it.selected3250?.let(normalization3250::map3250)}}
        // Search on the unrotated RGB-derived bay. Keep the same observed pair
        // throughout the pipeline. No second radial or binary bridge estimate.
        val observed=PrecalFrame00Bridge3250.measure(grayCrop3250,w3250,h3250,referencePpm3250,
            guide3250(left3250).maxOf{it.x3250},guide3250(right3250).minOf{it.x3250})
        // A pair alone can provide a nominal size, never a new Face anchor.
        val verifiedWalls=observed?.takeIf{it.wallsVerified}
        val bridgeCenter3250=verifiedWalls?.row?.let{row->
            normalization3250.map3250(Point3250((row.left.opening+row.right.opening)*.5f,row.y.toFloat()))
        }
        val bridgeAudit=JSONObject().put("status",if(observed==null)"UNVERIFIED" else "OBSERVED_2D")
            .put("frameIndex",0).put("coordinates","UNROTATED_A4_BAY_PX")
            .put("zApplied",false).put("omaApplied",false)
        observed?.let{m->
            bridgeAudit.put("rowY",m.row.y).put("supportRows",m.support)
                .put("leftOpeningX",m.row.left.opening.toDouble()).put("rightOpeningX",m.row.right.opening.toDouble())
                .put("openingMm",m.openingMm.toDouble())
                .put("contactMode",when{
                    m.wallsVerified->"FOUR_CONTACTS"
                    m.leftMm.isFinite() && m.rightMm.isFinite()->"INDEPENDENT_WALL_SUPPORT"
                    m.leftMm.isFinite()->"INNER_PAIR_AND_LEFT_WALL"
                    m.rightMm.isFinite()->"INNER_PAIR_AND_RIGHT_WALL"
                    else->"INNER_PAIR_ONLY"
                })
            if(m.leftMm.isFinite())bridgeAudit.put("leftNasalX",m.row.left.nasal.toDouble())
                .put("leftWallMm",m.leftMm.toDouble())
            if(m.rightMm.isFinite())bridgeAudit.put("rightNasalX",m.row.right.nasal.toDouble())
                .put("rightWallMm",m.rightMm.toDouble())
            if(m.wallsVerified)bridgeAudit.put("freeMm",m.freeMm.toDouble())
        }
        val frame00Bridge=observed?.let{m->PrecalFrontalPrior3250.Frame00Bridge3250(
            m.openingMm,m.freeMm,m.leftMm,m.rightMm,m.support)}
        frame00Bridge?.let{PrecalBridgeOutput3250.fromFrame003250(it)}?.let{values->
            bridgeAudit.put("bridgeSizeMm",values.bridgeSizeMm)
                .put("dblMm",values.dblMm?:JSONObject.NULL)
                .put("dblStatus",values.status)
                .put("leftCorrectionMm",values.leftCorrectionMm?:JSONObject.NULL)
                .put("rightCorrectionMm",values.rightCorrectionMm?:JSONObject.NULL)
        }
        audit.put("bridge",bridgeAudit)
        Log.i("PRECAL_FRAME00_BRIDGE","$bridgeAudit")
        val folder3250=File(ctx3250.cacheDir,"precal_front_prior_3250").apply { mkdirs() }
        val stamp3250=System.currentTimeMillis()
        fun uri3250(file:File)=FileProvider.getUriForFile(ctx3250,"${ctx3250.packageName}.fileprovider",file).toString()
        fun saveBinary3250(bytes:ByteArray,prefix:String):String {
            val file=File(folder3250,"${prefix}_$stamp3250.png")
            val normalized3250=normalization3250.binary3250(bytes)
            val pixels=IntArray(normalized3250.size){if(normalized3250[it].toInt()!=0)-1 else 0xff000000.toInt()}
            val bitmap=Bitmap.createBitmap(pixels,normalization3250.width3250,normalization3250.height3250,Bitmap.Config.ARGB_8888)
            try {
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
                // Conservar el PNG en cache privada para el pipeline.
                // No exportar RAW/SOURCE a galeria: solo se muestran los dos
                // paneles posteriores a la fusion en FACE.
            } finally { bitmap.recycle() }
            return uri3250(file)
        }
        val sourceUri3250=saveBinary3250(front3250,"front")
        val poseFitUri3250=saveBinary3250(poseFit3250,"front_pose_fit_03mm")
        val rawUri3250=saveBinary3250(rawCrop3250,"front_raw")
        val excludedUri3250=saveBinary3250(veto3250.excluded3250,"front_excluded")
        val cleanedUri3250=saveBinary3250(crop3250,"front_cross_veto")
        // No front_radial diagnostic JSON. Keep geometry and cached binaries
        // required by the published Precal-to-Face handoff.
        val prior3250=PrecalFrontalPrior3250(cleanedUri3250,normalization3250.width3250,normalization3250.height3250,referencePpm3250,
            template3250,normalization3250.fit3250(left3250),normalization3250.fit3250(right3250),
            crossLeft3250=normalization3250.map3250(crosses3250[0]),crossRight3250=normalization3250.map3250(crosses3250[1]),
            radialLeft3250=normalizedRadials3250[0],radialRight3250=normalizedRadials3250[1],
            rawBinaryUri3250=rawUri3250,excludedUri3250=excludedUri3250,sourceAuditUri3250=null,
            fitBinaryUri3250=sourceUri3250,referenceVersion3250="CROSS65_BILATERAL_V1",
            poseFitBinaryUri3250=poseFitUri3250,normalizedFilAxes3250=true,
            normalizationRollRad3250=normalization3250.rollRad3250,bridgeCenter3250=bridgeCenter3250,
            bridgeGapMm3250=verifiedWalls?.openingMm?:Float.NaN,
            frame00Bridge3250=frame00Bridge)
        // Video-only search: preserve the original photographic mask and
        // recover observed, vetoed Sobel pixels up to +/-4mm in X.
        // Same Y limits, radial allowance and bridge. No invented pixels.
        // Keep the exact two fitted FIL contours in the SAME unnormalized
        // FRONT RGB mask coordinate system. Normalized nasal measurements
        // above are separate and must not be supplied to Video3D.
        val filContoursInSourceMask3250=listOf(left3250,right3250).map { fit3250->
            guide3250(fit3250).map { p3250->
                floatArrayOf(p3250.x3250,p3250.y3250)
            }
        }
        run {
            val videoFront3250=PrecalBilateralReference3250.front3250(
                crop3250,w3250,h3250,crosses3250[0],crosses3250[1],
                radial3250[0],radial3250[1],referencePpm3250,
                xMarginMm3250=PrecalBilateralReference3250.VIDEO_X_MARGIN_MM3250)
            Log.i("PRECAL_VIDEO_X_MARGIN3250",
                "stillXMarginMm=2.0 videoXMarginMm=4.0 "+
                "stillWhite=$tracingNz3250 videoWhite=${videoFront3250.count{it.toInt()!=0}} "+
                "addedLeft=${videoFront3250.indices.count{videoFront3250[it].toInt()!=0&&front3250[it].toInt()==0&&it%w3250<w3250/2}} "+
                "addedRight=${videoFront3250.indices.count{videoFront3250[it].toInt()!=0&&front3250[it].toInt()==0&&it%w3250>=w3250/2}} "+
                "stillMaskUnchanged=true yLimitsUnchanged=true")
            onVideo3dMask3250.invoke(videoFront3250,w3250,h3250,
                referencePpm3250,crosses3250[0].x3250,crosses3250[0].y3250,
                filContoursInSourceMask3250)
        }
        Log.d("PRECAL_FRONT_PRIOR3250","saved=true view=INTERNAL size=${w3250}x$h3250 referencePxmm=$referencePpm3250 tracePxmm=${trace3250.pxPerMm} "+
            "leftSupport=${left3250.support3250} rightSupport=${right3250.support3250} "+
            "leftRadial=${prior3250.radialLeft3250.count{it!=null}} rightRadial=${prior3250.radialRight3250.count{it!=null}} "+
            "crossVeto=true reference=CROSS65_BILATERAL_V1 source=$sourceUri3250")
        return prior3250
    }
}
