package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.vision.EdgeMapBuilder3250
import com.dg.precaldnp.vision.PrecalFrontMatch3250
import com.dg.precaldnp.vision.PrecalBilateralReference3250
import com.dg.precaldnp.vision.TemplateGeometryResult3250
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

/** Observed front, in the sheet's metric coordinates. No panto/wrap angles are invented here. */
object PrecalFrontalPriorCapture3250 {
    fun create3250(ctx3250: Context, sourceUri3250: Uri, geometry3250: TemplateGeometryResult3250,
        trace3250: ShapeTraceResult): PrecalFrontalPrior3250? = runCatching {
        require(trace3250.outlinePx.size>=32 && trace3250.pxPerMm.isFinite() && trace3250.pxPerMm>0)
        val source3250=ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx3250.contentResolver,sourceUri3250)) {
                decoder3250,_,_ ->
            decoder3250.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
            decoder3250.setTargetSize(geometry3250.sourceWidthPx3250,geometry3250.sourceHeightPx3250)
        }
        val work3250=try {
            require(source3250.width==geometry3250.sourceWidthPx3250 && source3250.height==geometry3250.sourceHeightPx3250)
            PrecalBinaryArchive3250.rectify3250(source3250,PrecalBurstAudit3250.geometry3250(geometry3250))
        } finally { source3250.recycle() }
        val fullFrame3250 = work3250.metadata3250.optBoolean("frame_box_fully_observed",false)
        val fraction3250 = work3250.metadata3250.optDouble("observed_fraction",Double.NaN)
        Log.i("PRECAL_FRAME_COVERAGE3250",
            "frameBoxFullyObserved=$fullFrame3250 " +
            "observedFraction=$fraction3250 " +
            "work=${work3250.width3250}x${work3250.height3250} " +
            "paperFrameMm=15,190,195,270 " +
            "auditOnly=true noExtraCaptureGate=true")
        if (!fullFrame3250) {
            Log.w("PRECAL_FRAME_COVERAGE3250",
                "frame_incomplete=true reason=at_least_one_lower_frame_corner_outside_original_photo " +
                "guidance=reframe_entire_A4_inside_preview")
        }
        val binary3250=EdgeMapBuilder3250.buildPrecalBinaryFromGray3250(work3250.gray3250,
            work3250.width3250,work3250.height3250,work3250.invalid3250)
        val origin3250=work3250.metadata3250.getJSONArray("origin_in_measurement_rectified_px")
        val tl3250=geometry3250.markerCentersTarget[0]
        val ppmX3250=geometry3250.pxPerMmMarkersX
        val ppmY3250=geometry3250.pxPerMmMarkersY
        fun x3250(mm3250: Double)=(tl3250.x+(mm3250-30)*ppmX3250-origin3250.getDouble(0)).roundToInt()
            .coerceIn(0,work3250.width3250)
        fun y3250(mm3250: Double)=(tl3250.y+(mm3250-16.805)*ppmY3250-origin3250.getDouble(1)).roundToInt()
            .coerceIn(0,work3250.height3250)
        // Preserve the full 180x80mm printed rectangle; veto its ink below, without changing geometry.
        val l3250=x3250(15.0);val r3250=x3250(195.0);val t3250=y3250(190.0);val b3250=y3250(270.0)
        val w3250=r3250-l3250;val h3250=b3250-t3250
        require(w3250>100 && h3250>100)
        val rawCrop3250=ByteArray(w3250*h3250)
        val invalidCrop3250=ByteArray(w3250*h3250)
        for(y3250 in 0 until h3250) {
            binary3250.copyInto(rawCrop3250,y3250*w3250,
            (t3250+y3250)*work3250.width3250+l3250,(t3250+y3250)*work3250.width3250+r3250)
            work3250.invalid3250.copyInto(invalidCrop3250,y3250*w3250,
                (t3250+y3250)*work3250.width3250+l3250,(t3250+y3250)*work3250.width3250+r3250)
        }
        // Coordinates follow the four paper markers, not the apparent cross through a lens.
        fun cross3250(xMm3250:Float)=Point3250(
            (tl3250.x+(xMm3250-30)*ppmX3250-origin3250.getDouble(0)-l3250).toFloat(),
            (tl3250.y+(230-16.805)*ppmY3250-origin3250.getDouble(1)-t3250).toFloat())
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
        val excludedInput3250=ByteArray(invalidCrop3250.size) { i3250 ->
            if (invalidCrop3250[i3250].toInt()!=0 || frameExcluded3250[i3250].toInt()!=0)
                255.toByte() else 0
        }
        Log.i("PRECAL_FRAME_CROP3250",
            "paperMm=15,190,195,270 physicalSizeMm=180x80 " +
            "cropPx=${w3250}x${h3250} referencePxmm=${referencePpm3250} " +
            "printedFrameVetoPx=${frameHaloPx3250} frameExcludedNZ=${frameExcluded3250.count{it.toInt()!=0}} " +
            "origin=RECTIFIED_MARKER_GEOMETRY scaleUnchanged=true")
        val veto3250=PrecalBilateralReference3250.veto3250(rawCrop3250,excludedInput3250,
            w3250,h3250,crosses3250,referencePpm3250)
        val crop3250=veto3250.binary3250
        val minX3250=trace3250.outlinePx.minOf { it.x };val maxX3250=trace3250.outlinePx.maxOf { it.x }
        val minY3250=trace3250.outlinePx.minOf { it.y };val maxY3250=trace3250.outlinePx.maxOf { it.y }
        val cx3250=(minX3250+maxX3250)*0.5f;val cy3250=(minY3250+maxY3250)*0.5f
        // FIL is traced on flash-OFF rectification; frame is rectified
        // independently on flash-ON capture. Convert shape pixel offsets to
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
        val bridge3250=checkNotNull(com.dg.precaldnp.vision.PrecalWholeFrameSimilarity3250.measureBridge3250(
            normalizedRadials3250[0],normalizedRadials3250[1],referencePpm3250)){"normalized_bridge_not_observed"}
        val bridgeCenter3250=Point3250((bridge3250.leftNasal3250.x3250+bridge3250.rightNasal3250.x3250)/2,
            (bridge3250.leftNasal3250.y3250+bridge3250.rightNasal3250.y3250)/2)
        Log.i("PRECAL_FIL_AXES3250","normalized=true commonRollRad=${normalization3250.rollRad3250} "+
            "leftAxisRad=${left3250.angleRad3250-normalization3250.rollRad3250} "+
            "rightAxisRad=${right3250.angleRad3250-normalization3250.rollRad3250} "+
            "bridgeGapMm=${bridge3250.boxingGapMm3250} transform=RIGID_COMMON scaleUnchanged=true")
        // Metric nasal-wall measurement belongs to PRECAL, not FACE. Reuse
        // the exact binary which will be archived as front_raw (normalization
        // only rotates/crops the original binary; no RGB or work mask here).
        val priorFits3250=listOf(
            normalization3250.fit3250(left3250),
            normalization3250.fit3250(right3250)
        )
        var measuredNasalDebug3250:PrecalNasalThickness3250.Estimate3250?=null
        var physicalNasalDebug3250:PrecalPhysicalBridge3250.Result3250?=null
        var placedFilDebug3250:List<List<PrecalNasalThickness3250.Point3250>>?=null
        var rawForNasalDebug3250:ByteArray?=null
        val nasalMeasurement3250=runCatching {
            val rawNormalized3250=normalization3250.binary3250(rawCrop3250)
            rawForNasalDebug3250=rawNormalized3250
            require(rawNormalized3250.size==
                normalization3250.width3250*normalization3250.height3250)
            val templateCx3250=(template3250.minOf{it.x3250}+
                template3250.maxOf{it.x3250})*.5f
            val templateCy3250=(template3250.minOf{it.y3250}+
                template3250.maxOf{it.y3250})*.5f
            val filContours3250=priorFits3250.map { fit3250 ->
                val co3250=cos(fit3250.angleRad3250)
                val si3250=sin(fit3250.angleRad3250)
                template3250.map { p3250 ->
                    val fx3250=(p3250.x3250-templateCx3250)*
                        (if(fit3250.mirrored3250)-1f else 1f)
                    val fy3250=p3250.y3250-templateCy3250
                    PrecalNasalThickness3250.Point3250(
                        fit3250.center3250.x3250+co3250*fx3250-si3250*fy3250,
                        fit3250.center3250.y3250+si3250*fx3250+co3250*fy3250
                    )
                }
            }
            placedFilDebug3250=filContours3250
            // FIL contributes only projected nasal X, never its Y nor a
            // prescribed rim position. The physical measurement is audit-only.
            physicalNasalDebug3250=runCatching {
                PrecalPhysicalBridge3250.measure3250(
                    rawNormalized3250,normalization3250.width3250,
                    normalization3250.height3250,referencePpm3250,
                    filContours3250[0].maxOf{it.x3250},
                    filContours3250[1].minOf{it.x3250},
                    bridge3250.boxingGapMm3250)
            }.onFailure{t3250->
                Log.e("PRECAL_PHYSICAL_BRIDGE3250",
                    "stage=PRECAL failed=true source=ORIGINAL_NORMALIZED_FRONT_RAW_BINARY",t3250)
            }.getOrNull()
            val measured3250=PrecalNasalThickness3250.measure3250(
                rawNormalized3250,normalization3250.width3250,
                normalization3250.height3250,referencePpm3250,
                filContours3250[0],filContours3250[1],
                bridge3250.boxingGapMm3250,
                normalization3250.map3250(crosses3250[0]).x3250,
                normalization3250.map3250(crosses3250[1]).x3250
            )
            measuredNasalDebug3250=measured3250
            fun snapshotSide3250(side3250:PrecalNasalThickness3250.Side3250)=
                PrecalFrontalPrior3250.NasalSide3250(
                    side3250.thicknessMm3250,side3250.innerOffsetMm3250,
                    side3250.outerOffsetMm3250,side3250.supportRows3250,
                    side3250.testedRows3250,side3250.reason3250)
            PrecalFrontalPrior3250.NasalMeasurement3250(
                snapshotSide3250(measured3250.left3250),
                snapshotSide3250(measured3250.right3250),
                measured3250.bridgePrecalMm3250,
                measured3250.bridgeCorrectedMm3250,
                measured3250.correctionMm3250,
                measured3250.status3250)
        }.onFailure { error3250 ->
            Log.e("PRECAL_NASAL_THICKNESS3250",
                "stage=PRECAL failed=true reason=${error3250.message} "+
                "faceNotAuthorizedToRemeasure=true",error3250)
        }.getOrNull()
        Log.i("PRECAL_NASAL_THICKNESS3250",
            "stage=PRECAL source=FRONT_RAW_ORIGINAL_NORMALIZED_BINARY "+
            "referencePxmm=$referencePpm3250 "+
            "leftMm=${nasalMeasurement3250?.left3250?.thicknessMm3250} "+
            "rightMm=${nasalMeasurement3250?.right3250?.thicknessMm3250} "+
            "leftSupport=${nasalMeasurement3250?.left3250?.supportRows3250}/"+
            "${nasalMeasurement3250?.left3250?.testedRows3250} "+
            "rightSupport=${nasalMeasurement3250?.right3250?.supportRows3250}/"+
            "${nasalMeasurement3250?.right3250?.testedRows3250} "+
            "leftReason=${nasalMeasurement3250?.left3250?.reason3250} "+
            "rightReason=${nasalMeasurement3250?.right3250?.reason3250} "+
            "correctionMm=${nasalMeasurement3250?.correctionMm3250} "+
            "bridgeSourceMm=${bridge3250.boxingGapMm3250} "+
            "requiredBlackMmStrictlyOver=${bridge3250.boxingGapMm3250*.5f} "+
            "leftBlackRunMm=${measuredNasalDebug3250?.left3250?.pairs3250?.map{it.blackAfterMm3250}} "+
            "rightBlackRunMm=${measuredNasalDebug3250?.right3250?.pairs3250?.map{it.blackAfterMm3250}} "+
            "bridgeEstimatedMm=${nasalMeasurement3250?.bridgeCorrectedMm3250} "+
            "status=${nasalMeasurement3250?.status3250 ?: "MEASUREMENT_EXCEPTION"} "+
            "repeatedDuringFace=false filUnchanged=true")

        val physical3250=physicalNasalDebug3250
        fun physicalMm3250(v3250:Float?):String=
            v3250?.takeIf{it.isFinite()}?.toString()?:"UNVERIFIED"
        Log.i("PRECAL_PHYSICAL_BRIDGE3250",
            "stage=PRECAL source=ORIGINAL_NORMALIZED_FRONT_RAW_BINARY "+
            "filOnlyX=true filYUsed=false fullCropY=true "+
            "opticalFilBridgeMm=${bridge3250.boxingGapMm3250} "+
            "minInternalWallsMm=${physicalMm3250(physical3250?.minInternalWallsMm3250)} "+
            "minInternalYpx=${physical3250?.minInternalAtYPx3250} "+
            "minNasalFreeMm=${physicalMm3250(physical3250?.minNasalFreeMm3250)} "+
            "leftWidthMm=${physicalMm3250(physical3250?.left3250?.thicknessMm3250)} "+
            "rightWidthMm=${physicalMm3250(physical3250?.right3250?.thicknessMm3250)} "+
            "leftSupport=${physical3250?.left3250?.supportRows3250} "+
            "rightSupport=${physical3250?.right3250?.supportRows3250} "+
            "leftCorrectionMm=${physicalMm3250(physical3250?.left3250?.correctionMm3250)} "+
            "rightCorrectionMm=${physicalMm3250(physical3250?.right3250?.correctionMm3250)} "+
            "filMinusInternalMm=${physicalMm3250(physical3250?.filMinusInternalMm3250)} "+
            "proposedTotalCorrectionMm=${physicalMm3250(physical3250?.proposedCorrectionMm3250)} "+
            "proposedBridgeMm=${physicalMm3250(physical3250?.proposedFilBridgeMm3250)} "+
            "status=${physical3250?.status3250?:"MEASUREMENT_UNAVAILABLE"} "+
            "applied=false filUnchanged=true faceUnchanged=true")
        val rawDebug3250=rawForNasalDebug3250
        val filDebug3250=placedFilDebug3250
        val measureDebug3250=measuredNasalDebug3250
        if(rawDebug3250!=null&&filDebug3250!=null&&measureDebug3250!=null) {
            runCatching {
                val croppedMask3250=normalization3250.binary3250(crop3250)
                val urls3250=PrecalNasalDiagnostics3250.saveThree3250(
                    ctx3250,rawDebug3250,croppedMask3250,
                    normalization3250.width3250,normalization3250.height3250,
                    referencePpm3250,filDebug3250,measureDebug3250,physical3250)
                Log.i("PRECAL_NASAL_DIAGNOSTICS3250",
                    "stage=PRECAL exported=3 rawFil=${urls3250[0]} " +
                    "maskCrop=${urls3250[1]} pairs=${urls3250[2]} " +
                    "status=${measureDebug3250.status3250} " +
                    "source=ORIGINAL_PRECAL_BINARY noFaceReprocessing=true")
            }.onFailure{error3250->
                Log.e("PRECAL_NASAL_DIAGNOSTICS3250",
                    "stage=PRECAL exportFailed=true reason=${error3250.message}",error3250)
            }
        } else {
            Log.w("PRECAL_NASAL_DIAGNOSTICS3250",
                "stage=PRECAL exported=0 reason=nasal_measurement_unavailable")
        }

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
        val frameExcludedUri3250=saveBinary3250(frameExcluded3250,"front_frame_excluded")
        val excludedUri3250=saveBinary3250(veto3250.excluded3250,"front_excluded")
        val cleanedUri3250=saveBinary3250(crop3250,"front_cross_veto")
        fun point3250(p:Point3250?)=p?.let{JSONArray().put(it.x3250.toDouble()).put(it.y3250.toDouble())}?:JSONObject.NULL
        val middle3250=Point3250((crosses3250[0].x3250+crosses3250[1].x3250)/2,
            (crosses3250[0].y3250+crosses3250[1].y3250)/2)
        val sourceAudit3250=JSONObject().put("version","CROSS65_BILATERAL_V1").put("diagnosticOnly",true)
            .put("coordinateSpace","NORMALIZED_FIL_FRAME_PX")
            .put("normalizationRollRad",normalization3250.rollRad3250.toDouble())
            .put("normalizedWidth",normalization3250.width3250).put("normalizedHeight",normalization3250.height3250)
            .put("bridgeCenter",point3250(bridgeCenter3250)).put("bridgeGapMm",bridge3250.boxingGapMm3250.toDouble())
            .put("normalizedToSourceBasis",JSONArray().also { basis ->
                listOf(Point3250(0f,0f),Point3250(1f,0f),Point3250(0f,1f)).forEach{
                    basis.put(point3250(normalization3250.inverse3250(it)))} })
            .put("referencePxPerMm",referencePpm3250.toDouble()).put("officialTracePxPerMm",trace3250.pxPerMm.toDouble()).put("nominalCrossDistanceMm",65)
            .put("crosses",JSONArray().put(point3250(normalization3250.map3250(crosses3250[0])))
                .put(point3250(normalization3250.map3250(crosses3250[1]))))
            .put("rawUri",rawUri3250).put("excludedUri",excludedUri3250).put("frameExcludedUri",frameExcludedUri3250)
            .put("physicalFrameMm",JSONArray().put(15).put(190).put(195).put(270))
            .put("physicalFrameSizeMm",JSONArray().put(180).put(80))
            .put("frameStrokeVetoPx",frameHaloPx3250)
            .put("crossVetoUri",cleanedUri3250)
            .put("frontUri",sourceUri3250)
            .put("poseFitUri",poseFitUri3250)
            .put("poseFitHalfWidthMm",poseBandMm3250.toDouble())
            .put("poseFitPixels",poseNz3250)
            .put("tracingPixels",tracingNz3250)
            .put("poseFitProjectedToFace",false)
            .put("normalizationOrigin",point3250(bridgeCenter3250))
            .put("selection","FIL-guided closed-chain radial candidates; 1.2mm selection window; missing rays remain null")
        fun tracePairs3250(side3250:PrecalNasalThickness3250.Side3250?):JSONArray =
            JSONArray().also {list3250->
                side3250?.pairs3250?.forEach {p3250->
                    list3250.put(JSONObject()
                        .put("yPx",p3250.yPx3250.toDouble())
                        .put("filX",p3250.filXPx3250.toDouble())
                        .put("innerX",p3250.innerXPx3250.toDouble())
                        .put("outerX",p3250.outerXPx3250.toDouble())
                        .put("widthMm",p3250.widthMm3250.toDouble())
                        .put("blackAfterLastWhiteMm",p3250.blackAfterMm3250.toDouble())
                        .put("blackOverHalfBridge",p3250.blackEnough3250)
                    )
                }
            }
        sourceAudit3250.put("nasalThickness",JSONObject()
            .put("coordinateSpace","NORMALIZED_FIL_FRAME_PX")
            .put("trackingPolicy","COMPLETE_WHITE_WALL_LAST_PIXEL_THEN_BLACK_GREATER_THAN_HALF_BRIDGE_WITH_CURVED_Y_TRACKS")
            .put("minTerminalBlackMmExclusive",bridge3250.boxingGapMm3250*.5f)
            .put("leftActualPairs",tracePairs3250(measuredNasalDebug3250?.left3250))
            .put("rightActualPairs",tracePairs3250(measuredNasalDebug3250?.right3250))
            .put("computedAt","PRECAL_FRONT_PRIOR")
            .put("source","ORIGINAL_NORMALIZED_FRONT_RAW_BINARY")
            .put("leftThicknessMm",nasalMeasurement3250?.left3250?.thicknessMm3250?.takeIf{it.isFinite()}?.toDouble() ?: JSONObject.NULL)
            .put("rightThicknessMm",nasalMeasurement3250?.right3250?.thicknessMm3250?.takeIf{it.isFinite()}?.toDouble() ?: JSONObject.NULL)
            .put("leftSupport",nasalMeasurement3250?.left3250?.supportRows3250 ?: 0)
            .put("rightSupport",nasalMeasurement3250?.right3250?.supportRows3250 ?: 0)
            .put("leftReason",nasalMeasurement3250?.left3250?.reason3250 ?: "NOT_MEASURED")
            .put("rightReason",nasalMeasurement3250?.right3250?.reason3250 ?: "NOT_MEASURED")
            .put("correctionMm",nasalMeasurement3250?.correctionMm3250?.takeIf{it.isFinite()}?.toDouble() ?: JSONObject.NULL)
            .put("correctedBridgeMm",nasalMeasurement3250?.bridgeCorrectedMm3250?.takeIf{it.isFinite()}?.toDouble() ?: JSONObject.NULL)
            .put("status",nasalMeasurement3250?.status3250 ?: "MEASUREMENT_EXCEPTION"))
        // Distinct, nullable physical evidence. Never populate missing sides
        // from symmetry and never apply the proposal to the optical FIL.
        fun jsonMm3250(v3250:Float?):Any=
            v3250?.takeIf{it.isFinite()}?.toDouble()?:JSONObject.NULL
        fun physicalRows3250(rows3250:List<PrecalPhysicalBridge3250.WallRow3250>?)=
            JSONArray().also{array3250->
                rows3250?.forEach{p3250->
                    array3250.put(JSONObject()
                        .put("yPx",p3250.yPx3250)
                        .put("innerX",p3250.innerXPx3250)
                        .put("outerX",p3250.outerXPx3250)
                        .put("thicknessMm",p3250.thicknessMm3250.toDouble()))
                }
            }
        sourceAudit3250.put("physicalNasalBridge",JSONObject()
            .put("authority","OBSERVED_BINARY_FOR_COMPARISON_ONLY")
            .put("source","ORIGINAL_NORMALIZED_FRONT_RAW_BINARY")
            .put("filUsage","NASAL_X_ORIGIN_ONLY")
            .put("filYUsed",false)
            .put("wholeCropY",true)
            .put("opticalFilBridgeMm",bridge3250.boxingGapMm3250.toDouble())
            .put("minInternalWallsMm",jsonMm3250(physical3250?.minInternalWallsMm3250))
            .put("minInternalAtYPx",physical3250?.minInternalAtYPx3250?:-1)
            .put("minNasalFreeMm",jsonMm3250(physical3250?.minNasalFreeMm3250))
            .put("minNasalAtYPx",physical3250?.minNasalAtYPx3250?:-1)
            .put("filMinusInternalMm",jsonMm3250(physical3250?.filMinusInternalMm3250))
            .put("leftWallMm",jsonMm3250(physical3250?.left3250?.thicknessMm3250))
            .put("rightWallMm",jsonMm3250(physical3250?.right3250?.thicknessMm3250))
            .put("leftCorrectionMm",jsonMm3250(physical3250?.left3250?.correctionMm3250))
            .put("rightCorrectionMm",jsonMm3250(physical3250?.right3250?.correctionMm3250))
            .put("correctionCapPerSideMm",0.6)
            .put("proposedTotalCorrectionMm",jsonMm3250(physical3250?.proposedCorrectionMm3250))
            .put("proposedFilBridgeMm",jsonMm3250(physical3250?.proposedFilBridgeMm3250))
            .put("leftSupportRows",physical3250?.left3250?.supportRows3250?:0)
            .put("rightSupportRows",physical3250?.right3250?.supportRows3250?:0)
            .put("leftReason",physical3250?.left3250?.reason3250?:"NOT_MEASURED")
            .put("rightReason",physical3250?.right3250?.reason3250?:"NOT_MEASURED")
            .put("leftObservedWalls",physicalRows3250(physical3250?.left3250?.observed3250))
            .put("rightObservedWalls",physicalRows3250(physical3250?.right3250?.observed3250))
            .put("status",physical3250?.status3250?:"MEASUREMENT_EXCEPTION")
            .put("applied",false))
        sourceAudit3250.put("radial",JSONArray().also { eyes -> radial3250.forEach { rays ->
            eyes.put(JSONArray().also { rows ->rays.forEach { ray ->rows.put(JSONObject().put("ray",ray.ray3250)
                .put("candidates",JSONArray().also{candidates->ray.candidates3250.forEach{
                    candidates.put(point3250(normalization3250.map3250(it)))}})
                .put("selected",point3250(ray.selected3250?.let(normalization3250::map3250)))
                .put("normalizedMm",ray.selected3250?.let {
                    val p3250=normalization3250.map3250(it)
                    point3250(Point3250((p3250.x3250-bridgeCenter3250.x3250)/referencePpm3250,
                        (p3250.y3250-bridgeCenter3250.y3250)/referencePpm3250))}?:JSONObject.NULL)) } })
        } })
        val auditFile3250=File(folder3250,"front_radial_$stamp3250.json").apply{writeText(sourceAudit3250.toString())}
        val prior3250=PrecalFrontalPrior3250(cleanedUri3250,normalization3250.width3250,normalization3250.height3250,referencePpm3250,
            template3250,normalization3250.fit3250(left3250),normalization3250.fit3250(right3250),
            crossLeft3250=normalization3250.map3250(crosses3250[0]),crossRight3250=normalization3250.map3250(crosses3250[1]),
            radialLeft3250=normalizedRadials3250[0],radialRight3250=normalizedRadials3250[1],
            rawBinaryUri3250=rawUri3250,excludedUri3250=excludedUri3250,sourceAuditUri3250=uri3250(auditFile3250),
            fitBinaryUri3250=sourceUri3250,referenceVersion3250="CROSS65_BILATERAL_V1",
            poseFitBinaryUri3250=poseFitUri3250,normalizedFilAxes3250=true,
            normalizationRollRad3250=normalization3250.rollRad3250,bridgeCenter3250=bridgeCenter3250,
            bridgeGapMm3250=bridge3250.boxingGapMm3250,
            nasalMeasurement3250=nasalMeasurement3250,
            physicalBridge3250=physical3250?.let{p3250->
                PrecalFrontalPrior3250.PhysicalBridge3250(
                    p3250.filBridgeMm3250,p3250.minInternalWallsMm3250,
                    p3250.minNasalFreeMm3250,p3250.filMinusInternalMm3250,
                    p3250.left3250.thicknessMm3250,p3250.right3250.thicknessMm3250,
                    p3250.left3250.correctionMm3250,p3250.right3250.correctionMm3250,
                    p3250.proposedCorrectionMm3250,p3250.proposedFilBridgeMm3250,
                    p3250.status3250,applied3250=false)
            })
        Log.d("PRECAL_FRONT_PRIOR3250","saved=true view=INTERNAL size=${w3250}x$h3250 referencePxmm=$referencePpm3250 tracePxmm=${trace3250.pxPerMm} "+
            "leftSupport=${left3250.support3250} rightSupport=${right3250.support3250} "+
            "leftRadial=${prior3250.radialLeft3250.count{it!=null}} rightRadial=${prior3250.radialRight3250.count{it!=null}} "+
            "crossVeto=true reference=CROSS65_BILATERAL_V1 source=$sourceUri3250")
        // PRECAL_FIL_AXES sigue calculado en prior; se omite solo el PNG de galeria.
        prior3250
    }.getOrElse {
        Log.w("PRECAL_FRONT_PRIOR3250","saved=false reason=${it.message}",it)
        null
    }
}

