package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Active experimental FACE path. WorkMask -> observed RGB -> common Precal pose
 * -> inverse-coordinate measurements. No radial variants, guessed metric output
 * or ONNX worker are called here. Pupil-span GUESS supplies the initial scale; bridge and anisotropy are diagnostics. */
internal object WorkMaskPrecalMatch3250 {
    private const val TAG="WORKMATCH3250"
    data class Result3250(val metrics3250:DnpMetrics3250,val annotated3250:String,
        val accepted3250:Boolean,val reason3250:String,val manualSnapshot3250:String? = null,
        val vertexCalculatedOdMm3250:Double=Double.NaN,val vertexCalculatedOiMm3250:Double=Double.NaN,
        val trainingExportPath3250:String?=null,
        val matchDebugPath3250:String?=null,
        val nasalDepthOdMm3250:Double=Double.NaN,val nasalDepthOiMm3250:Double=Double.NaN,
        val faceVideoPhotoAnchor3250:FaceVideoPhotoAnchor3250.Reference?=null)
    private data class Template3250(val samples:List<WorkMaskPrecalGeometry3250.Sample3250>,
        val fils:List<List<PointF>>,val centers:List<PointF>,
        val correctionX:Float,val correctionY:Float,val bridgeLeft:PointF,val bridgeRight:PointF)

    fun run3250(ctx:Context,photo:Bitmap,pm:DnpFacePipeline3250.PupilsMidPack3250,
        iris:DnpFacePipeline3250.IrisPack3250,prior:PrecalFrontalPrior3250,
        fil:FilContourBuilder3250.ContourMm3250,
        flatVisibleFil3250:FilContourBuilder3250.ContourMm3250,
        searchRoi3250:PupilSearchRoi3250.Layout3250,
        fullPhoto3250:com.dg.precaldnp.vision.FullPhotoScale3250.Relation3250):Result3250 =
        WorkMaskRoiInput3250.crop3250(photo,Rect(searchRoi3250.left3250,searchRoi3250.top3250,
            searchRoi3250.right3250,searchRoi3250.bottom3250)).use {inputRoi->
            runOnRoi3250(ctx,photo,pm,iris,PrecalFaceReference3250.forMatch(prior),fil,flatVisibleFil3250,
                inputRoi,searchRoi3250,fullPhoto3250)
        }

    private fun runOnRoi3250(ctx:Context,photo:Bitmap,pm:DnpFacePipeline3250.PupilsMidPack3250,
        iris:DnpFacePipeline3250.IrisPack3250,prior:PrecalFrontalPrior3250,
        fil:FilContourBuilder3250.ContourMm3250,
        flatVisibleFil3250:FilContourBuilder3250.ContourMm3250,
        inputRoi:WorkMaskRoiInput3250,
        searchRoi3250:PupilSearchRoi3250.Layout3250,
        fullPhoto3250:com.dg.precaldnp.vision.FullPhotoScale3250.Relation3250):Result3250 {
        val start=SystemClock.elapsedRealtime();val stamp=System.currentTimeMillis()
        val prefix="WORKMATCH_$stamp"
        require(pm.odOkReal||pm.oiOkReal) { "WORKMATCH_NO_REAL_PUPIL" }
        require(prior.pxPerMm3250.isFinite()&&prior.pxPerMm3250>0&&prior.template3250.size>=32)
        require(prior.bridgeGapMm3250.isFinite()&&prior.bridgeGapMm3250>0) { "WORKMATCH_NO_PRECAL_BRIDGE_REFERENCE" }
        val work=OpenCvWorkMaskAudit3250.buildOnRoi3250(inputRoi,pm.pupilOdForRoi,pm.pupilOiForRoi)
        Log.i(TAG,"phase=WORKMASK elapsedMs=${work.elapsedMs3250} roi=${work.roi3250} " +
            "roiSource=${searchRoi3250.scaleSource3250} croppedBeforeProcessing=true")
        // Keep WorkMask as runtime search evidence. Do not export its intermediary PNG.
        val rgbStart=SystemClock.elapsedRealtime()
        val baseEvidence3250=WorkMaskRgbEvidence3250.build3250(ctx,inputRoi,work,
            iris.eyePolysFineGlobal3250,iris.browPolysFineGlobal3250)
        Log.i(TAG,"phase=RGB elapsedMs=${SystemClock.elapsedRealtime()-rgbStart} edges=${baseEvidence3250.edgeCount3250} " +
            "roiSource=${searchRoi3250.scaleSource3250} p99=${baseEvidence3250.rgbP99Magnitude3250} edgeSeedThreshold=${baseEvidence3250.threshold3250} " +
            "normalizationOnSharedCrop=true imageResized=false")
        // MATCH and METRICS use the UNCOMPENSATED flat optical FIL only.
        val template=template3250(prior,flatVisibleFil3250)
        // Projection changes ONLY the matching template, never the flat metric FIL.
        val panoramaRecord3250=readPanorama3250(ctx,prior.workmatchPanoramaToken3250)
        val panoramaAngle3250=panoramaForMatch3250(panoramaRecord3250,prior.workmatchPanoramaToken3250)
        val matchTemplate3250=projectPanoramaForMatch3250(template,panoramaAngle3250,prior.pxPerMm3250)
        Log.i(TAG,"phase=MATCH_INPUT_AUTHORITY source=FLAT_UNCOMPENSATED " +
            "flatHboxMm=${flatVisibleFil3250.hboxFromPts} flatVboxMm=${flatVisibleFil3250.vboxFromPts} " +
            "compensatedFaceHboxUnusedMm=${fil.hboxFromPts} " +
            "compensatedFaceVboxUnusedMm=${fil.vboxFromPts}")
        // Exactly the same FLAT FIL vertices now feed matching and display.
        // No second 800-vertex-per-eye projection with an independent Y convention.
        val flatVisibleSource3250=template.fils
        val visualPupils=listOf(pm.pupilOdForRoi,pm.pupilOiForRoi).sortedBy {it.x}
        val roll=Math.toDegrees(atan2((visualPupils[1].y-visualPupils[0].y).toDouble(),
            (visualPupils[1].x-visualPupils[0].x).toDouble())).toFloat()
        val r=baseEvidence3250.roi3250
        val sourceBridgeCenter=PointF((template.bridgeLeft.x+template.bridgeRight.x)*.5f,
            (template.bridgeLeft.y+template.bridgeRight.y)*.5f)
        val bridgeRow=pm.bridgeRowYpxGlobalForRoi
        val targetAnchor=PointF(pm.midline3250.xAt(bridgeRow,photo.width)-r.left,bridgeRow-r.top)
        // Prior has already been rectified/normalized; its source px/mm must
        // be composed separately from the raw full-photo ratio, exactly once.
        require(searchRoi3250.scaleSource3250==PupilSearchRoi3250.POLICY3250) {
            "WORKMATCH_REQUIRES_PUPIL_GUESS_ROI"
        }
        val initialScale=searchRoi3250.guess3250/prior.pxPerMm3250
        Log.i(TAG,"phase=SEED anchor=PRECAL_BRIDGE_TO_ROI_MIDLINE " +
            "sourceBridge=(${sourceBridgeCenter.x},${sourceBridgeCenter.y}) " +
            "targetRoi=(${targetAnchor.x},${targetAnchor.y}) " +
            "scaleSource=PUPIL_SPAN_DIV_65_GUESS initialScale=$initialScale " +
            "initialIsotropicScaleFixed=false isotropicScaleOptimizedAgainstSelectedRGB=true " +
            "anisotropyOptimizedPerCapture=true fallback=false maskBoundsUsed=false gatedRgbBoundsUsed=false")
        // FIRST experimental stage: anatomical exclusion and inflation from
        // a 80%-radius provisional galga BEFORE any RGB pose optimization.
        // Face ROI coordinates only; this is NOT the metric/Precal scale.
        val provisionalInflationPose3250=WorkMaskPrecalGeometry3250.Pose3250(
            cx=sourceBridgeCenter.x,cy=sourceBridgeCenter.y,
            tx=targetAnchor.x,ty=targetAnchor.y,
            sx=initialScale,sy=initialScale,degrees=roll,mirror=false
        )
        val inflationAudit3250=runCatching {
            MatchNetInflator3250.inspect3250(
                baseEvidence3250,
                iris.eyePolysFineGlobal3250,iris.browPolysFineGlobal3250,
                matchTemplate3250.fils,matchTemplate3250.centers,provisionalInflationPose3250
            )
        }.onFailure {
            Log.e("MATCHNET_INFLATOR3250","stage=INFLATOR_FAILED noSilentFallback=true " +
                "officialDnpUnaffected=true reason=${it.message}",it)
        }.getOrNull()
        // Only the pose optimizer and its rechecks consume the new hard
        // anatomical exclusion. Keep the existing post-fit RGB band intact.
        val poseEvidence3250=runCatching {
            MatchNetInflator3250.poseEvidence3250(baseEvidence3250,
                iris.eyePolysFineGlobal3250,iris.browPolysFineGlobal3250,inflationAudit3250)
        }.getOrElse {
            Log.e(TAG,"phase=POSE_ANATOMY_UNAVAILABLE commercialOriginalRgb=true reason=${it.message}",it)
            baseEvidence3250
        }
        Log.i(TAG,"phase=POSE_EVIDENCE source="+
            (if(poseEvidence3250===baseEvidence3250)"ORIGINAL_RGB_EXPLICIT_ANATOMY_UNAVAILABLE" else "RGB_STILL_EYE_BROW_EXCLUDED")+
            " activeEdges=${poseEvidence3250.edgeCount3250} rawEdges=${baseEvidence3250.edgeCount3250} "+
            "sameEvidenceForFitAndRecheck=true noScoreBasedFallback=true")
        val matchDebugPath3250=inflationAudit3250?.let { audit ->
            runCatching {
                MatchNetInflatorDebugRenderer3250.save3250(ctx,baseEvidence3250,audit,poseEvidence3250)
            }.onSuccess {
                Log.i("MATCHNET_INFLATOR3250",
                    "stage=GALLERY_SAVED uri=$it panels=RAW,ANATOMY,SEED_80,INFLATED,ACTIVE_POSE_EVIDENCE " +
                    "noSyntheticEdges=true prefit=true geometryValidated=false " +
                    "metricPoseUnchanged=true")
            }.onFailure {
                Log.e("MATCHNET_INFLATOR3250","stage=GALLERY_FAILED reason=${it.message}",it)
            }.getOrNull()
        }
        // Active controlled experiment: filtered RGB distances drive the
        // same optimizer. Never change the original FIL or retry on raw RGB
        // merely because the filtered pose has fewer correspondences.
        val fitStart=SystemClock.elapsedRealtime()
        val rawFit=WorkMaskPrecalGeometry3250.fit3250(poseEvidence3250,matchTemplate3250.samples,prior.pxPerMm3250,roll,
            sourceBridgeCenter,targetAnchor,initialScale,
            fixedScale3250=false,autoChooseAnisotropy3250=false)
        val baseRgbFitElapsedMs3250=SystemClock.elapsedRealtime()-fitStart
        // Previous Y-only and independent-eye-scale diagnostics are suspended:
        // they inherited an unvalidated RGB fit and obscured the first stage.
        // All new diagnostic pixels now come from the 80% inflation path above.
        // rawFit is the free-scale ISOTROPIC optimizer winner.
        // Anisotropy remains a separate RGB-evidence-gated proposal.
        val rawPose=rawFit.pose;val ppm=prior.pxPerMm3250
        val seedFacePpm3250=searchRoi3250.guess3250
        val rgbOptimizedPpmX3250=ppm*rawPose.sx
        val rgbOptimizedPpmY3250=ppm*rawPose.sy
        val observedPupilSpanPx3250=abs(pm.pupilOdForRoi.x-pm.pupilOiForRoi.x)
        val optimizedDnpSpanMm3250=observedPupilSpanPx3250/rgbOptimizedPpmX3250
        Log.i(TAG,"phase=RGB_SCALE_INDEPENDENCE " +
            "pupilSpanPx=$observedPupilSpanPx3250 " +
            "seedBy65Pxmm=$seedFacePpm3250 " +
            "rgbOptimizedPxmmX=$rgbOptimizedPpmX3250 rgbOptimizedPxmmY=$rgbOptimizedPpmY3250 " +
            "observedPupilSpanDivRgbScaleMm=$optimizedDnpSpanMm3250 " +
            "ratioOptimizedTo65Seed=${rgbOptimizedPpmX3250/seedFacePpm3250} " +
            "fitReason=${rawFit.reason} fitAccepted=${rawFit.accepted} " +
            "roiSourceStillPupilDiv65=true metricSourceNo65Lock=true noFallback=true")
        // RGB-optimized anisotropy: source FIL and nasal bridge anchor stay
        // unchanged. The factors are recomputed independently per capture.
        val applyCorrection=false // bridge is not independently calibrated
        val bridgeScale=1f
        val anisoProbe=checkNotNull(rawFit.anisotropyProbePose3250) {
            "WORKMATCH_ANISOTROPY_PROBE_MISSING"
        }
        val baselineRecheck3250=WorkMaskPrecalGeometry3250.recheck3250(
            poseEvidence3250,matchTemplate3250.samples,rawFit,rawPose,ppm)
        // Use ONLY the X/Y scales of the RGB optimizer proposal.
        // Translation and rotation remain those of the common base pose.
        val candidatePose3250=rawPose.copy(sx=anisoProbe.sx,sy=anisoProbe.sy)
        val candidateRecheck3250=WorkMaskPrecalGeometry3250.recheck3250(
            poseEvidence3250,matchTemplate3250.samples,rawFit,candidatePose3250,ppm)
        val improvesSupport3250=
            WorkMaskPrecalGeometry3250.bridgeCorrectionSupported3250(
                baselineRecheck3250,candidateRecheck3250) &&
            candidateRecheck3250.coincidenceScore>baselineRecheck3250.coincidenceScore+1e-5f
        val anisoApplied3250=improvesSupport3250&&
            candidatePose3250.sx.isFinite()&&candidatePose3250.sy.isFinite()&&
            candidatePose3250.sx>0f&&candidatePose3250.sy>0f
        val pose=if(anisoApplied3250)candidatePose3250 else rawPose
        val fit=if(anisoApplied3250)candidateRecheck3250 else baselineRecheck3250
        val poseFactorX3250=pose.sx/rawPose.sx
        val poseFactorY3250=pose.sy/rawPose.sy
        val bridgeDecision=if(anisoApplied3250)"RGB_DYNAMIC_ANISO_ACCEPTED"
            else "RGB_DYNAMIC_ANISO_REJECTED_BASE_POSE"
        Log.i(TAG,"phase=POSE_ANISOTROPY_ACTIVE computedPerCapture=true " +
            "applied=$anisoApplied3250 decision=$bridgeDecision " +
            "candidateX=${anisoProbe.sx/rawPose.sx} candidateY=${anisoProbe.sy/rawPose.sy} " +
            "appliedX=$poseFactorX3250 appliedY=$poseFactorY3250 " +
            "beforeScore=${baselineRecheck3250.coincidenceScore} " +
            "candidateScore=${candidateRecheck3250.coincidenceScore} " +
            "beforeMatches=${baselineRecheck3250.matchedCount} " +
            "candidateMatches=${candidateRecheck3250.matchedCount} " +
            "beforeSectors=${baselineRecheck3250.supportedSectors} " +
            "candidateSectors=${candidateRecheck3250.supportedSectors} " +
            "onePoseForFilDnpHeightBridgeAndManual=true noFixedFactor=true")


        // IMPORTANT: calculate the corrected COMMON pose before constructing
        // any FIL-guided evidence. The original RGB binary is immutable.
        val bandSelection3250=WorkMaskRgbFilBand3250.select3250(
            baseEvidence3250,pose,matchTemplate3250.fils,
            matchTemplate3250.bridgeLeft,matchTemplate3250.bridgeRight,ppm,
            iris.eyePolysFineGlobal3250,iris.browPolysFineGlobal3250
        )
        Log.i(TAG,"phase=FIL_BAND_RGB_WORKMATCH_INPUT source=RGB_BINARY_UNGUIDED " +
            "corridorMm=3.0 corridorPhysical=true sourcePose=FINAL_BILATERAL " +
            "panoramaMatchOnlyDeg=$panoramaAngle3250 " +
            "sourceEdges=${bandSelection3250.sourceEdges3250} " +
            "rgbInsideBand=${bandSelection3250.sourceInsideCorridor3250} " +
            "selected=${bandSelection3250.selected3250} " +
            "removedEye=${bandSelection3250.eyeRejected3250} " +
            "removedBrowSoft=${bandSelection3250.browRejected3250} " +
            "insideWorkMask=${bandSelection3250.insideWorkMask3250} " +
            "outsideWorkMask=${bandSelection3250.outsideWorkMask3250} " +
            "nasalSelected=${bandSelection3250.nasalSelected3250} " +
            "nasalVerticalOnlySelected=${bandSelection3250.nasalVerticalOnlySelected3250} " +
            "nasalPatchHalfHeightMm=10.0 nasalEndMarginMm=2.0 " +
            "eyePolygons=${bandSelection3250.eyesPolys3250} " +
            "browPolygons=${bandSelection3250.browsPolys3250} " +
            "eyeVeto=${if(bandSelection3250.eyesPolys3250>0)"ACTIVE" else "MISSING"} " +
            "browVeto=${if(bandSelection3250.browsPolys3250>0)"SOFT" else "MISSING"} " +
            "maskIsHardGate=false noSyntheticPixels=true noFallback=true")
        require(bandSelection3250.selected3250>=6) {
            "FIL_BAND_RGB_INSUFFICIENT_REAL_EVIDENCE_NO_FALLBACK"
        }
        // The selected RGB band still feeds the manual BOX and the real
        // evidence-count gate. Its second distance transform was used ONLY
        // by the unapplied experimental bridge-scale simulation.
        val evidence=baseEvidence3250.copy(
            edges3250=bandSelection3250.binary3250,
            edgeCount3250=bandSelection3250.selected3250,
            eyeVeto3250=bandSelection3250.eyeMask3250,
            browVeto3250=bandSelection3250.browMask3250
        )
        val finalBridgeX3250=pose.map(sourceBridgeCenter).x
        Log.i(TAG,"phase=RGB_FIL_BAND_BILATERAL selectedTotal=${bandSelection3250.selected3250} "+
            "selectedNasal=${bandSelection3250.nasalSelected3250} "+
            "v8v9v10Executed=false legacyCosExecuted=false")
        // Required metric/FIL mappings retained from the working WorkMatch
        // path. These are NOT part of the deleted V8/V9/V10 shadow audit.
        val sourceFils=template.fils
        fun local(p:PointF)=inputRoi.local3250(p)
        fun global(p:PointF)=inputRoi.global3250(p)
        val sourceLeft=if(template.centers[0].x<template.centers[1].x)0 else 1
        val sourceRight=1-sourceLeft

        // Read only the measurement already computed during Precal capture.
        // FACE must not reread its binary, recalculate nasal wall thickness or
        // let the RGB/work mask modify physical bridge calibration.
        val nasalThickness3250=prior.nasalMeasurement3250
        val measured003250=prior.frame00Bridge3250?.let { PrecalBridgeOutput3250.fromFrame003250(it) }
        if(measured003250==null && nasalThickness3250==null)
            Log.w(TAG,"phase=PRECAL_NASAL_THICKNESS source=PRECAL_PRIOR "+
                "status=MISSING_PRECAL_MEASUREMENT noRemeasureInFace=true "+
                "display=EXPLICIT_UNCORRECTED_PRECAL")
        // Measured only once during Precal. Default INSET (not thickness) is
        // explicit and per side: 0.6 mm where a wall was not measured.
        val correctedBridge3250=nasalThickness3250?.bridgeCorrectedMm3250
            ?.takeIf { it.isFinite() && it>0f }
        val defaultInset3250=PrecalNasalThickness3250.MAX_NASAL_INSERTION_PER_SIDE_MM3250
        val displayBridge3250=if(prior.frame00Bridge3250!=null) {
            // Pose spacing is not a DBL. Preserve the measured/estimated per-side rule.
            measured003250?.dblMm ?: Double.NaN
        } else (correctedBridge3250
            ?: (prior.bridgeGapMm3250 - 2f*defaultInset3250)
                .takeIf { nasalThickness3250==null && it.isFinite() && it>0f }
            ?: error("PRECAL_NASAL_INSERTION_INVALID_BRIDGE")).toDouble()
        val displayBridgeSource3250=when {
            prior.frame00Bridge3250!=null -> "FRAME00_"+(measured003250?.status ?: "UNVERIFIED")
            nasalThickness3250==null -> "PRECAL_NASAL_INSERTION_BOTH_DEFAULT_MISSING_MEASUREMENT"
            nasalThickness3250.status3250=="NASAL_INSERTION_BOTH_DEFAULT_0_6" ->
                "PRECAL_NASAL_INSERTION_BOTH_DEFAULT_0_6"
            nasalThickness3250.status3250.contains("DEFAULT") ->
                "PRECAL_NASAL_INSERTION_ONE_SIDE_DEFAULT_0_6"
            else -> "PRECAL_NASAL_INSERTION_BOTH_MEASURED_CAP_0_6"
        }
        if(measured003250!=null)Log.i(TAG,"phase=PRECAL_NASAL_THICKNESS source=FRAME00 "+
            "poseRadialGapMm=${prior.bridgeGapMm3250} openingMm=${prior.frame00Bridge3250?.openingMm} "+
            "displayMm=$displayBridge3250 sourceStatus=$displayBridgeSource3250")
        else Log.i(TAG,"phase=PRECAL_NASAL_THICKNESS source=ORIGINAL_PRECAL_BINARY "+
            "insertionCapPerSideMm=$defaultInset3250 explicitDefault=true "+
            "precalPxmm=${prior.pxPerMm3250} "+
            "leftMm=${nasalThickness3250?.left3250?.thicknessMm3250} "+
            "rightMm=${nasalThickness3250?.right3250?.thicknessMm3250} "+
            "leftSupport=${nasalThickness3250?.left3250?.supportRows3250}/"+
            "${nasalThickness3250?.left3250?.testedRows3250} "+
            "rightSupport=${nasalThickness3250?.right3250?.supportRows3250}/"+
            "${nasalThickness3250?.right3250?.testedRows3250} "+
            "leftReason=${nasalThickness3250?.left3250?.reason3250} "+
            "rightReason=${nasalThickness3250?.right3250?.reason3250} "+
            "halfWallFactor=${PrecalNasalThickness3250.GROOVE_FRACTION3250} "+
            "offsetSumMm=${nasalThickness3250?.correctionMm3250} "+
            "basePrecalMm=${prior.bridgeGapMm3250} "+
            "correctedMm=$displayBridge3250 accepted=${correctedBridge3250!=null} "+
            "status=${nasalThickness3250?.status3250 ?: "SOURCE_UNAVAILABLE"} "+
            "computedAt=PRECAL_PRIOR reusedInFace=true binReadInFace=false "+
            "filUnchanged=true dnpHeightUnaffected=true omaFilUnchanged=true")
        val leftNasal=template.bridgeLeft;val rightNasal=template.bridgeRight
        // The frozen optical bridge remains from Precal. No RGB bridge
        // scale candidate is fitted, rechecked or applied in this path.
        // Preserve the existing finite-pose acceptance criterion.
        val supportedRaw=rawFit.reason!="NO_FINITE_POSE"&&rawPose.sx.isFinite()&&rawPose.sy.isFinite()&&
            rawPose.sx>0f&&rawPose.sy>0f&&rawFit.matchedCount>0
        val frame=WorkMaskMetricFrame3250.fromPose3250(pose,r.left,r.top,ppm)
        // Distance between the nasal extrema of the TWO placed FILs.
        // Neither RGB nearest-edge search nor the Precal bridge label is
        // substituted into the metric. The source FIL geometry is preserved.
        val leftFilContact3250=sourceFils[sourceLeft].maxByOrNull { it.x }
            ?:error("WORKMATCH_EMPTY_LEFT_FIL")
        val rightFilContact3250=sourceFils[sourceRight].minByOrNull { it.x }
            ?:error("WORKMATCH_EMPTY_RIGHT_FIL")
        val bridgeContacts=listOf(
            pose.map(leftFilContact3250),pose.map(rightFilContact3250)
        ).map(::global)
        val bridgePlacedPx3250=abs(bridgeContacts[1].x-bridgeContacts[0].x)
        val mapped=sourceFils.map {poly->poly.map(pose::map)}
        fun source(p:PointF)=pose.inverse(local(p))
        val bridge=if(bridgeContacts.size==2)
            abs(frame.toMm3250(bridgeContacts[1]).x-frame.toMm3250(bridgeContacts[0]).x)else Float.NaN
        val sourceBridge=abs(sourceFils[sourceRight].minOf {it.x}-sourceFils[sourceLeft].maxOf {it.x})/ppm
        val sourceObservedBridge=abs(rightNasal.x-leftNasal.x)/ppm
        val bridgeDelta=bridge-prior.bridgeGapMm3250
        val accepted=supportedRaw
        val reason="POSE_ANISO_EXPERIMENTAL_${fit.reason}_BRIDGE_$bridgeDecision"
        Log.i(TAG,"phase=BRIDGE_SCALE referenceMm=${prior.bridgeGapMm3250} " +
            "factor=$bridgeScale applied=$applyCorrection candidate=NOT_COMPUTED_DISABLED " +
            "finalPxmmX=${frame.pxPerMmX3250} finalPxmmY=${frame.pxPerMmY3250} " +
            "rgbScaleFreeFit=true independentBridgeValidation=false zApplied=false")
        Log.i(TAG,"phase=PLACED_FIL_BRIDGE source=FIL_NASAL_EXTREMA " +
            "sourceLeft="+leftFilContact3250+" sourceRight="+rightFilContact3250+
            " projectedGlobalLeft="+bridgeContacts[0]+
            " projectedGlobalRight="+bridgeContacts[1]+
            " gapPx="+bridgePlacedPx3250+
            " pxmmX="+frame.pxPerMmX3250+
            " bridgeMm="+bridge+
            " precalReferenceMm="+prior.bridgeGapMm3250+
            " sameInverseUsedForDnpHeight=true independentlyValidated=false")
        val odSourceIndex=if(abs(pose.map(template.centers[0]).x-local(pm.pupilOdForRoi).x)<
            abs(pose.map(template.centers[1]).x-local(pm.pupilOdForRoi).x))0 else 1
        val oiSourceIndex=1-odSourceIndex
        for(index in sourceFils.indices) {
            val side=if(index==odSourceIndex)"OD" else "OI"
            val originalAngle=Math.toDegrees((if(index==0)prior.left3250 else prior.right3250).angleRad3250.toDouble())
            Log.i(TAG,"phase=FIL_POSE side=$side sourceIndex=$index priorAngleDeg=$originalAngle " +
                "source=PRECAL_PLACEMENT transform=COMMON_RGB_POSE perEyeRotation=false")
        }
        // Pupil containment is an actual acceptance gate and stays intact.
        // DNP/height/PN/diameter are computed once by frame.metrics3250 below,
        // not a second time solely for the candidateMetrics JSON audit.
        fun pupilInside3250(pupil:PointF,real:Boolean,index:Int):Boolean {
            if(!real)return true
            val p=source(pupil);val poly=sourceFils[index]
            val ys=WorkMaskPrecalGeometry3250.intersections3250(poly,p.x,true)
            val xs=WorkMaskPrecalGeometry3250.intersections3250(poly,p.y,false)
            return ys.size>=2&&xs.size>=2&&p.y>=ys.first()&&p.y<=ys.last()&&
                p.x>=xs.first()&&p.x<=xs.last()
        }
        val odInside3250=pupilInside3250(pm.pupilOdDet,pm.odOkReal,odSourceIndex)
        val oiInside3250=pupilInside3250(pm.pupilOiDet,pm.oiOkReal,oiSourceIndex)
        val metricAccepted=accepted&&odInside3250&&oiInside3250
        val finalReason=if(accepted&&!metricAccepted)"PUPIL_OUTSIDE_MATCHED_FIL" else reason
        val mode=when {
            pm.odOkReal&&pm.oiOkReal->"BINOC"
            pm.odOkReal->"MONO_OD"
            pm.oiOkReal->"MONO_OI"
            else->"NO_PUPIL"
        }
        // Metric authority is the final RGB pose. Keep both directional scales;
        // actual distances below use its inverse and the final per-eye FIL.
        val anchor=template.centers[0];val imageAnchor=pose.map(anchor)
        val imageUnitX=pose.map(PointF(anchor.x+ppm,anchor.y))
        val imageUnitY=pose.map(PointF(anchor.x,anchor.y+ppm))
        val pxmmX=hypot((imageUnitX.x-imageAnchor.x).toDouble(),(imageUnitX.y-imageAnchor.y).toDouble())
        val pxmmY=hypot((imageUnitY.x-imageAnchor.x).toDouble(),(imageUnitY.y-imageAnchor.y).toDouble())
        val measured=frame.metrics3250(mapped[odSourceIndex].map(::global),mapped[oiSourceIndex].map(::global),
            pm.pupilOdDet,pm.pupilOiDet,pm.odOkReal,pm.oiOkReal,pm.midline3250.a,pm.midline3250.b,
            pm.pupilPick.src,bridgeContacts,
            "EXPERIMENTAL_FREE_RGB_PRECAL_POSE_SCALE",finalReason).copy(
                // Results uses the calibrated Precal gap + measured half-wall
                // hypothesis. Preserve the placed-FIL gap for audits and OMA.
                bridgeMm=displayBridge3250,
                bridgeRawMm3250=bridge.toDouble(),
                bridgeSource3250=displayBridgeSource3250)
        val metrics=if(metricAccepted)measured else measured.copy(
            pxPerMmFaceD=Double.NaN,pxPerMmOd3250=Double.NaN,pxPerMmOi3250=Double.NaN,
            dnpOdMm=Double.NaN,dnpOiMm=Double.NaN,dnpTotalMm=Double.NaN,npdMm=Double.NaN,
            bridgeMm=Double.NaN,bridgeOmaMm=Double.NaN,bridgeRawMm3250=Double.NaN,
            pnOdMm=Double.NaN,pnOiMm=Double.NaN,heightOdMm=Double.NaN,heightOiMm=Double.NaN,
            diamUtilOdMm=Double.NaN,diamUtilOiMm=Double.NaN,
            metricStatusOd3250="UNAVAILABLE",metricStatusOi3250="UNAVAILABLE",bridgeSource3250="UNAVAILABLE")
        Log.i("WORKMATCH_METRICS3250","accepted=$metricAccepted reason=$finalReason mode=$mode " +
            "dnpOdMm=${measured.dnpOdMm} dnpOiMm=${measured.dnpOiMm} " +
            "heightOdMm=${measured.heightOdMm} heightOiMm=${measured.heightOiMm} " +
            "pnOdMm=${measured.pnOdMm} pnOiMm=${measured.pnOiMm} " +
            "pxPerMmX=$pxmmX pxPerMmY=$pxmmY bridgeObservedMm=$bridge " +
            "precalRawMm=${prior.bridgeGapMm3250} resultBridgeMm=$displayBridge3250 " +
            "bridgeSource=$displayBridgeSource3250 " +
            "pupilOdInside=$odInside3250 pupilOiInside=$oiInside3250 " +
            "experimentalMetrics=true rgbFitValidated=${fit.accepted} " +
            "rgbFitReason=${fit.reason} pupil65OnlySeed=true")
        val vertex=WorkMaskVertexEstimate3250.calculate3250(iris.faceDepthAudit3250,photo.width,
            frame.pxPerMmX3250,pm.pupilOdForRoi.x<pm.pupilOiForRoi.x,pm.odOkReal,pm.oiOkReal)
        Log.i(TAG,"phase=VERTEX_CALCULATED odMm=${vertex.odMm3250} oiMm=${vertex.oiMm3250} " +
            "source=${vertex.source3250} physicalVertexMeasured=false")
        // Experimental correction uses same-capture nasal depth relative to the
        // paper contact plane, not a verified lens thickness or corneal vertex.
        // The internal Precal view is anatomically reversed versus Face.
        val nasalDepth3250=nasalDepthForVertex3250(panoramaRecord3250,odSourceIndex,
            oiSourceIndex,pose.mirror,pm.odOkReal,pm.oiOkReal)
        val correctedOd3250=com.dg.precaldnp.vision.PrecalDepthReadout3250
            .correctedNasalProxy3250(vertex.odMm3250,nasalDepth3250.first)
        val correctedOi3250=com.dg.precaldnp.vision.PrecalDepthReadout3250
            .correctedNasalProxy3250(vertex.oiMm3250,nasalDepth3250.second)
        Log.i(TAG,"phase=VERTEX_NASAL_CORRECTION token=${prior.workmatchPanoramaToken3250} " +
            "odSourceIndex=$odSourceIndex oiSourceIndex=$oiSourceIndex mirror=${pose.mirror} " +
            "rawOdMm=${vertex.odMm3250} rawOiMm=${vertex.oiMm3250} " +
            "nasalDepthOdMm=${nasalDepth3250.first} nasalDepthOiMm=${nasalDepth3250.second} " +
            "correctedOdMm=$correctedOd3250 correctedOiMm=$correctedOi3250 " +
            "source=PRECAL_BILATERAL_NASAL_MEDIANS_PAPER_Z_EXPERIMENTAL " +
            "rgbFitValidated=${fit.accepted} anteriorReferenceHypothesis=true " +
            "physicalVertexMeasured=false metricZFactorUnchanged=true fallback=false")
        // No full-resolution projection audit PNGs. The depth/vertex numbers
        // remain computed and logged above; these overlays never changed them.
        // Redundant iris-center vs mean-of-five audit removed: neither value
        // was used to select the pupil, scale, pose, DNP or height.
        Log.i(TAG,"phase=MATCH elapsedMs=$baseRgbFitElapsedMs3250 accepted=$metricAccepted reason=$finalReason " +
            "objective=PRECAL_TO_RGB_PARTIAL_SUPPORT maskContourUsed=false " +
            "support=${fit.coincidenceScore} matches=${fit.matchedCount}/${fit.sampleCount} " +
            "coverage=${fit.coverage} sectors=${fit.supportedSectors} matchedErrorMm=${fit.meanErrorMm} " +
            "sx=${pose.sx} sy=${pose.sy} rot=${pose.degrees} anisotropic=${fit.anisotropic} mirror=${pose.mirror} " +
            "bridgePrecalMm=${prior.bridgeGapMm3250} bridgeRgbAuditSkipped=true bridgeFromFilMm=$bridge deltaMm=$bridgeDelta " +
            "sourceFilBridgeMm=$sourceBridge bridgeUsedForCalibration=$applyCorrection")
        val odGlobal=mapped[odSourceIndex].map(::global);val oiGlobal=mapped[oiSourceIndex].map(::global)
        val flatMapped3250=flatVisibleSource3250.map{poly3250->poly3250.map(pose::map).map(::global)}
        val flatOd3250=flatMapped3250[odSourceIndex]
        val flatOi3250=flatMapped3250[oiSourceIndex]
        Log.i(TAG,"phase=VISIBLE_FIL_AUTHORITY source=PRECAL_FLAT " +
            "coordinateContract=${WorkMaskFilPhotoCoordinates3250.CONTRACT3250} " +
            "metricSource=PRECAL_FLAT_UNCOMPENSATED metricUnchanged=true " +
            "odPoints=${flatOd3250.size} oiPoints=${flatOi3250.size}")
        val finalFit=DnpFacePipeline3250.FitPack3250(pxPerMmFaceD=frame.pxPerMmX3250,
            pxPerMmOd3250=frame.pxPerMmX3250.toFloat(),pxPerMmOi3250=frame.pxPerMmX3250.toFloat(),
            placedOdUsed=odGlobal,placedOiUsed=oiGlobal,
            finalBottomOdYpx3250=frame.bottom3250(odGlobal,pm.pupilOdDet)?.y,
            finalBottomOiYpx3250=frame.bottom3250(oiGlobal,pm.pupilOiDet)?.y,
            fitSourceOd3250=metrics.metricSourceOd3250,fitSourceOi3250=metrics.metricSourceOi3250,
            metricStatusOd3250=metrics.metricStatusOd3250,metricStatusOi3250=metrics.metricStatusOi3250,
            metricReasonOd3250=finalReason,metricReasonOi3250=finalReason,dbgPath3250=null)
        // The frozen WorkMatch pose/metric result is final. No extra Y audit
        // columns, diagnostic bitmaps or drawing work in the active path.
        val boxPlan=if(FacePoseReview3250.enabled(ctx))runCatching {
            val token=prior.workmatchPanoramaToken3250
            val plan=org.json.JSONObject().put("token",token)
            for(i in template.centers.indices){
                val p=if(i==0)prior.left3250 else prior.right3250
                plan.put(if(i==odSourceIndex)"OD" else "OI",BoxCurve3250.eye(template.centers[i],
                    ppm,if(i==sourceLeft)-1 else 1,p.mirrored3250,p.angleRad3250))
            }
            BoxCurve3250.update(plan,readPanorama3250(ctx,token,"precalExperimentalPanorama"),
                readPanorama3250(ctx,token,"boxDome"))
        }.onFailure{Log.w(TAG,"BOX_CURVE_PLAN_UNAVAILABLE",it)}.getOrNull() else null
        val manualSnapshot=if(supportedRaw)runCatching {
            val crop=inputRoi.rgb3250
            run {
                val gray=ByteArray(r.width()*r.height());val pixels=IntArray(gray.size)
                crop.getPixels(pixels,0,r.width(),0,0,r.width(),r.height())
                for(i in pixels.indices)gray[i]=((Color.red(pixels[i])*77+Color.green(pixels[i])*150+Color.blue(pixels[i])*29)/256).toByte()
                fun eye(side:String,poly:List<PointF>,pupil:PointF)=checkNotNull(ManualBoxSession3250.prepareEye3250(
                    side,r,gray,evidence.edges3250,poly,pupil,frame.pxPerMmX3250.toFloat(),photo.width,photo.height))
                val odEye=eye("OD",odGlobal,if(pm.odOkReal)pm.pupilOdDet else pm.pupilOdForRoi)
                    .copy(visibleFlatFilGlobal3250=flatOd3250,
                        visualPhotoDeltaYMm3250=prior.workmatchRawPhotoDeltaYMm3250,
                        visualPxPerMmY3250=frame.pxPerMmY3250.toFloat())
                val oiEye=eye("OI",oiGlobal,if(pm.oiOkReal)pm.pupilOiDet else pm.pupilOiForRoi)
                    .copy(visibleFlatFilGlobal3250=flatOi3250,
                        visualPhotoDeltaYMm3250=prior.workmatchRawPhotoDeltaYMm3250,
                        visualPxPerMmY3250=frame.pxPerMmY3250.toFloat())

                Log.i(TAG,"phase=MANUAL_BOX_VISUAL_GUIDE "+
                    "photoDeltaYMm=${prior.workmatchRawPhotoDeltaYMm3250} "+
                    "visualHeightDeltaPx=${prior.workmatchRawPhotoDeltaYMm3250*frame.pxPerMmY3250} "+
                    "visualBridgeCorrectionApplied=false metricBoxUncompensated=true "+
                    "matchedFilUncompensated=true metricScaleUncompensated=true")
                val photoRect=Rect(min(odEye.ox,oiEye.ox),min(odEye.oy,oiEye.oy),
                    max(odEye.ox+odEye.w,oiEye.ox+oiEye.w),max(odEye.oy+odEye.h,oiEye.oy+oiEye.h))
                val editableCrop=Bitmap.createBitmap(photo,photoRect.left,photoRect.top,photoRect.width(),photoRect.height())
                val jpeg=try {java.io.ByteArrayOutputStream().use {out->
                    check(editableCrop.compress(Bitmap.CompressFormat.JPEG,96,out));out.toByteArray()
                }}finally {if(editableCrop!==photo&&editableCrop!==crop)editableCrop.recycle()}
                ManualBoxSession3250.save(ctx,ManualBoxSession3250.Session3250(photo.width,photo.height,
                    flatVisibleFil3250.hboxFromPts.toFloat(),pm.midline3250.a,pm.midline3250.b,pm.odOkReal,pm.oiOkReal,
                    pm.pupilPick.src,odEye,oiEye,photoRect.left,photoRect.top,jpeg,frame,bridgeContacts,
                    applyCorrection,bridgeScale,
                    boxTrial3250=boxPlan?.toString(),
                    precalBridgeDisplayMm3250=displayBridge3250,
                    precalBridgeSource3250=displayBridgeSource3250,
                    precalR0OdRad3250=if(prior.normalizedFilAxes3250)
                        (if(odSourceIndex==0)prior.left3250 else prior.right3250).angleRad3250
                        else Float.NaN,
                    precalR0OiRad3250=if(prior.normalizedFilAxes3250)
                        (if(oiSourceIndex==0)prior.left3250 else prior.right3250).angleRad3250
                        else Float.NaN))
            }
        }.onFailure {Log.e(TAG,"manualSnapshotFailed",it)}.getOrNull()else null
        val resultCrop=DnpResultsRoiRenderer3250.renderAndSaveFinalRois3250(ctx,photo,pm,finalFit,metrics,
            prefix,metricFrame3250=frame,bridgeContactsGlobal3250=bridgeContacts)
        // Old three RGB diagnostics are retired. Results uses the final
        // measured ROI drawing exclusively, not a debug binary fallback.
        val annotated=checkNotNull(resultCrop) {
            "WORKMATCH_RESULTS_ROI_IMAGE_UNAVAILABLE"
        }
        // Normal execution deliberately writes NO workmatch JSON/CSV/PNG.
        // Keep only the selected final ROI image and manual BOX session.
        Log.i(TAG,"phase=RESULT accepted=$metricAccepted reason=$finalReason elapsedMs=${SystemClock.elapsedRealtime()-start} annotated=$annotated")
        // The video anchor must describe the actual winning still geometry.
        // A flat still match is not a missing anchor; record its geometry
        // explicitly without changing the accepted photographic pose.
        val videoAnchor3250=if(metricAccepted&&fit.accepted&&pm.hadBothReal) runCatching {
            FaceVideoPhotoAnchor3250.build(
                matchTemplate3250.fils.map{poly->poly.map{global(pose.map(it))}},
                pm.pupilOdDet,pm.pupilOiDet,iris.eyePolysFineGlobal3250,
                iris.browPolysFineGlobal3250,prior.workmatchPanoramaToken3250,
                pose.mirror,fit.coverage.toDouble(),fit.supportedSectors,
                panoramaAngle3250.takeIf{it.isFinite()})
        }.onFailure{Log.w(TAG,"FACE_VIDEO_PHOTO_ANCHOR_UNAVAILABLE",it)}.getOrNull() else null
        // Debug only. Read the same token as A, after the active result and video anchor are final.
        val trainingExportPath3250=if(FacePoseReview3250.enabled(ctx))runCatching {
            val token=prior.workmatchPanoramaToken3250
            val panoramic=readPanorama3250(ctx,token,"precalExperimentalPanorama")
            val lens=readPanorama3250(ctx,token,"faceComparisonLens")
            val review=FacePoseComparison3250.compare(token,panoramic,lens,panoramaAngle3250,
                template.fils,matchTemplate3250.fils,template.centers,template.samples,ppm,
                poseEvidence3250,fit,odSourceIndex,metricAccepted,
                vertex.odMm3250,vertex.oiMm3250) { trial ->
                val trialFrame=WorkMaskMetricFrame3250.fromPose3250(trial,r.left,r.top,ppm)
                fun mapFil(i:Int)=sourceFils[i].map{global(trial.map(it))}
                val m=trialFrame.metrics3250(mapFil(odSourceIndex),mapFil(oiSourceIndex),
                    pm.pupilOdDet,pm.pupilOiDet,pm.odOkReal,pm.oiOkReal,pm.midline3250.a,pm.midline3250.b,
                    pm.pupilPick.src,emptyList(),"COMPARISON_ONLY","NOT_FOR_OUTPUT")
                fun number(x:Double):Any=x.takeIf{it.isFinite()} ?: org.json.JSONObject.NULL
                org.json.JSONObject().put("DNPOD",number(m.dnpOdMm)).put("DNPOI",number(m.dnpOiMm))
                    .put("AlturaOD",number(m.heightOdMm)).put("AlturaOI",number(m.heightOiMm))
            }
            review.json.put("faceId",stamp)
            if(boxPlan!=null)runCatching{
                review.json.put("boxProjection",BoxCurve3250.audit(boxPlan,sourceFils,odSourceIndex,
                    ppm,poseEvidence3250,fit))
            }.onFailure{Log.w(TAG,"BOX_CURVE_AUDIT_UNAVAILABLE",it)}
            FacePoseReview3250.save(ctx,review,poseEvidence3250)
        }.onFailure {Log.w(TAG,"FACE_ABCD_UNAVAILABLE activePoseUnchanged=true",it)}.getOrNull() else null
        return Result3250(metrics,annotated,metricAccepted,finalReason,manualSnapshot,
            vertex.odMm3250,vertex.oiMm3250,trainingExportPath3250,matchDebugPath3250,
            nasalDepth3250.first,nasalDepth3250.second,videoAnchor3250)
    }

    /**
     * Immediate Logcat-only replica of the frozen Precal / variable Face trial.
     * Precal/FIL geometry never changes. Face's candidate scale is inherited from
     * the RGB isotropic fit; bridge-to-midline fixes X; only vertical position moves.
     * This is a diagnostic audit, not a second pose or metric authority.
     */
    private fun logYOnlyMatchAudit3250(
        evidence: WorkMaskRgbEvidence3250.Evidence3250,
        samples: List<WorkMaskPrecalGeometry3250.Sample3250>,
        scaleFit: WorkMaskPrecalGeometry3250.Fit3250,
        precalPxmm: Float,
        precalBridge: PointF,
        faceMidline: PointF,
        rollDeg: Float
    ): Pair<WorkMaskPrecalGeometry3250.Fit3250, WorkMaskPrecalGeometry3250.Fit3250>? {
        val auditTag = "MATCHNET_LIVE3250"
        val scale = scaleFit.pose.sx
        if (!scale.isFinite() || scale <= 0f) {
            Log.e(auditTag, "stage=ERROR reason=INVALID_FACE_SCALE")
            return null
        }
        val poseBefore = scaleFit.pose.copy(
            cx = precalBridge.x, cy = precalBridge.y,
            tx = faceMidline.x, ty = faceMidline.y,
            sx = scale, sy = scale,
            degrees = rollDeg, mirror = false
        )
        val before = WorkMaskPrecalGeometry3250.recheck3250(
            evidence, samples, scaleFit, poseBefore, precalPxmm
        )
        Log.i(auditTag,
            "stage=ANCHORS precalBridgePx=(${precalBridge.x},${precalBridge.y}) " +
            "faceMidlineRoiPx=(${faceMidline.x},${faceMidline.y}) " +
            "xLocked=true xSource=FACE_MIDLINE scaleFixed=true " +
            "rotationFixed=true noIndependentEyeFit=true noJson=true")
        Log.i(auditTag,
            "stage=BEFORE_Y faceScalePxmm=${precalPxmm*scale} " +
            "faceToPrecalFactor=${1f/scale} rotDeg=${poseBefore.degrees} " +
            "xRoi=${poseBefore.tx} yRoi=${poseBefore.ty} " +
            "score=${before.coincidenceScore} coverage=${before.coverage} " +
            "matches=${before.matchedCount}/${before.sampleCount}")

        val range = min(80f, evidence.roi3250.height() * .22f)
        // Wide sweep, then sub-pixel refinement. Each trial changes ONLY ty.
        var best = before
        val coarseSteps = (range / .5f).toInt()
        for (i in -coarseSteps..coarseSteps) {
            val candidate = WorkMaskPrecalGeometry3250.recheck3250(
                evidence, samples, scaleFit,
                poseBefore.copy(ty = faceMidline.y + i * .5f), precalPxmm
            )
            if (candidate.coincidenceScore.isFinite() &&
                candidate.coincidenceScore > best.coincidenceScore) best = candidate
        }
        val coarseY = best.pose.ty
        for (i in -5..5) {
            val y = coarseY + i * .1f
            if (abs(y-faceMidline.y) > range) continue
            val candidate = WorkMaskPrecalGeometry3250.recheck3250(
                evidence, samples, scaleFit, poseBefore.copy(ty = y), precalPxmm
            )
            if (candidate.coincidenceScore.isFinite() &&
                candidate.coincidenceScore > best.coincidenceScore) best = candidate
        }
        val boundary = abs(best.pose.ty-faceMidline.y) >= range-.5f
        val valid = !boundary && best.accepted && best.coincidenceScore.isFinite()
        Log.i(auditTag,
            "stage=AFTER_Y xRoi=${best.pose.tx} yRoi=${best.pose.ty} " +
            "deltaYFacePx=${best.pose.ty-poseBefore.ty} " +
            "deltaYPrecalPx=${(best.pose.ty-poseBefore.ty)/scale} " +
            "scaleSame=true rotationSame=true score=${best.coincidenceScore} " +
            "coverage=${best.coverage} matches=${best.matchedCount}/${best.sampleCount}")
        Log.i(auditTag,
            "stage=SECTORS before=${before.sectors} after=${best.sectors} " +
            "supportedEyes=${best.supportedSectors} " +
            "radiusFacePx=${best.matchRadiusPx}")
        Log.i(auditTag,
            "stage=Y_ONLY_DECISION accepted=$valid " +
            "reason=${if (boundary) "Y_AT_SEARCH_BOUNDARY" else best.reason} " +
            "independentDnpValidated=false doesNotChangeOfficialPose=true")
        return before to best
    }

    /**
     * The optical FLAT FIL is the unique matching and metric source.
     * Bridge and photographic Y compensation are NOT applied here.
     * Optical Y-UP is converted once to Android bitmap Y-DOWN.
     * The Y photographic delta is reserved for manual BOX line display.
     */
    // Same immutable matching geometry used by the commercial still path.
    // Only used by the experimental FACE ZIP; never changes the still pose.
    fun faceVideoTemplate3250(ctx:Context,prior:PrecalFrontalPrior3250,
        flatFil:FilContourBuilder3250.ContourMm3250):FaceVideoRimMatch3250.Template3250? {
        // Video-only experiment uses the new, qualified same-capture
        // panorama, not the legacy record reserved for still matching.
        val record=readPanorama3250(ctx,prior.workmatchPanoramaToken3250,
            "precalExperimentalPanorama")
        val angle=if(record?.optBoolean("angleCalculated",false)==true &&
            record.optString("source")=="EXPERIMENTAL_BRIDGE_Y_WINDOW_TEMPORAL_XYZ_CONTINUITY")
            record.optDouble("meanAngleDeg",Double.NaN) else Double.NaN
        val valid=angle.isFinite()&&angle>=0.0&&angle<90.0
        Log.i(TAG,"phase=FACE_VIDEO_PANORAMA_INPUT token=${prior.workmatchPanoramaToken3250} "+
            "angleDeg=$angle valid=$valid source=PRECAL_XYZ_CONTINUITY stillPoseUnchanged=true fallback=false")
        if(!valid)return null
        val projected=projectPanoramaForMatch3250(template3250(PrecalFaceReference3250.forMatch(prior),flatFil),
            angle,prior.pxPerMm3250)
        return FaceVideoRimMatch3250.template3250(projected.fils,prior.pxPerMm3250,
            angle,prior.workmatchPanoramaToken3250)
    }

    private fun readPanorama3250(ctx:Context,token3250:String?,
        recordKey3250:String="panoramicBridgeApex"):org.json.JSONObject? {
        val raw3250=token3250?.let {
            ctx.getSharedPreferences(Video3dControlledWindow3250.PRECAL_RESULTS_PREFS3250,
                Context.MODE_PRIVATE).getString(
                Video3dControlledWindow3250.PRECAL_RESULTS_KEY_PREFIX3250+it,null)
        }
        return raw3250?.let {
            runCatching { org.json.JSONObject(it).optJSONObject(recordKey3250) }.getOrNull()
        }
    }

    private fun panoramaForMatch3250(panorama3250:org.json.JSONObject?,token3250:String?):Double {
        val angle3250=if(panorama3250?.optBoolean("angleCalculated",false)==true &&
            panorama3250.optString("source")=="EXPERIMENTAL_DENSE_XY_BRIDGE_Y_WINDOW_LOCAL_Z")
            panorama3250.optDouble("meanAngleDeg",Double.NaN) else Double.NaN
        val valid3250=angle3250.isFinite() && angle3250>=0.0 && angle3250<90.0
        Log.i(TAG,"phase=PANORAMA_MATCH_INPUT token=$token3250 "+
            "angleDeg=$angle3250 status="+(if(valid3250)"MEASURED_SAME_CAPTURE" else
                "UNAVAILABLE_BASELINE_FLAT_EXPLICIT")+" metricFilUnchanged=true")
        return if(valid3250)angle3250 else Double.NaN
    }

    private fun nasalDepthForVertex3250(
        panorama3250:org.json.JSONObject?,odIndex3250:Int,oiIndex3250:Int,
        mirrored3250:Boolean,odReal3250:Boolean,oiReal3250:Boolean
    ):Pair<Double,Double> {
        val unavailable=Double.NaN to Double.NaN
        // Require the same anatomical association as the original internal
        // Precal view. If the free RGB fit reverses that association, do not
        // silently swap an asymmetric correction.
        if(!mirrored3250 || odIndex3250!=1 || oiIndex3250!=0) {
            Log.w(TAG,"phase=VERTEX_NASAL_INPUT status=SIDE_ASSOCIATION_UNVERIFIED fallback=false")
            return unavailable
        }
        if(panorama3250==null ||
            !panorama3250.optBoolean("angleCalculated",false) ||
            panorama3250.optString("source")!="EXPERIMENTAL_DENSE_XY_BRIDGE_Y_WINDOW_LOCAL_Z") {
            Log.w(TAG,"phase=VERTEX_NASAL_INPUT status=NO_VALID_SAME_CAPTURE_PANORAMA fallback=false")
            return unavailable
        }
        val q=panorama3250.optJSONObject("perEyeDepthQualified") ?: return unavailable
        if(q.optString("definition")!="BILATERAL_DENSE_XY_BRIDGE_MIDPOINT_THEN_HORIZONTAL_X_WITH_Y_WINDOW" ||
            !q.optBoolean("bridgeBilateralCompatible",false) ||
            !q.optBoolean("paperCrossesBothValidated",false)) {
            Log.w(TAG,"phase=VERTEX_NASAL_INPUT status=BILATERAL_OR_PAPER_CONTROL_UNAVAILABLE fallback=false")
            return unavailable
        }
        fun depth(name:String,expectedSide:Int):Double {
            val g=q.optJSONObject(name) ?: return Double.NaN
            val z=g.optDouble("medianZmm",Double.NaN)
            val pts=g.optJSONArray("points") ?: return Double.NaN
            if(g.optInt("count")<3 || g.optInt("independentXYCells")<3 ||
                pts.length()!=g.optInt("count") ||
                (0 until pts.length()).any{pts.optJSONObject(it)?.optInt("side",-1)!=expectedSide} ||
                !z.isFinite() || z>=0.0) return Double.NaN
            return -z
        }
        val l=depth("bridgeLeftNasal",0)
        val r=depth("bridgeRightNasal",1)
        if(!l.isFinite()||!r.isFinite()) {
            Log.w(TAG,"phase=VERTEX_NASAL_INPUT status=INVALID_NASAL_GROUPS fallback=false")
            return unavailable
        }
        return (if(odReal3250)r else Double.NaN) to (if(oiReal3250)l else Double.NaN)
    }

    // First isolated test: orthographic yaw, same measured mean for both eyes.
    // Nasal FIL extrema anchor each eye, preserving the original geometric gap.
    // All samples retain their original sector IDs; no synthetic observed RGB.
    private fun projectPanoramaForMatch3250(t:Template3250,angle3250:Double,ppm:Float):Template3250 {
        if(!angle3250.isFinite())return t
        val c3250=kotlin.math.cos(Math.toRadians(angle3250)).toFloat()
        val left3250=if(t.centers[0].x<t.centers[1].x)0 else 1
        val pivots3250=t.fils.mapIndexed { i,poly->
            if(i==left3250)poly.maxOf{it.x} else poly.minOf{it.x}
        }
        fun project3250(p:PointF,i:Int):PointF {
            val x=pivots3250[i]
            return PointF(x+(p.x-x)*c3250,p.y)
        }
        val projected3250=t.fils.mapIndexed {i,poly->poly.map{project3250(it,i)}}
        val samples3250=t.samples.map{s->
            WorkMaskPrecalGeometry3250.Sample3250(project3250(s.p,s.group/8),s.group)
        }
        val gapBefore3250=(t.fils[1-left3250].minOf{it.x}-t.fils[left3250].maxOf{it.x})/ppm
        val gapAfter3250=(projected3250[1-left3250].minOf{it.x}-projected3250[left3250].maxOf{it.x})/ppm
        check(kotlin.math.abs(gapBefore3250-gapAfter3250)<0.01f) {"PANORAMA_MATCH_BRIDGE_CHANGED"}
        for(i in 0..1) {
            val oldW=(t.fils[i].maxOf{it.x}-t.fils[i].minOf{it.x})/ppm
            val newW=(projected3250[i].maxOf{it.x}-projected3250[i].minOf{it.x})/ppm
            Log.i(TAG,"phase=PANORAMA_MATCH_PROJECTION eyeSourceIndex=$i angleDeg=$angle3250 "+
                "cos=$c3250 flatWidthMm=$oldW projectedWidthMm=$newW "+
                "bridgeBeforeMm=$gapBefore3250 bridgeAfterMm=$gapAfter3250 "+
                "yUnchanged=true sectorsUnchanged=true matchOnly=true")
        }
        return t.copy(samples=samples3250,fils=projected3250,
            centers=t.centers.mapIndexed{i,p->project3250(p,i)})
    }

    private fun template3250(
        prior:PrecalFrontalPrior3250,
        fil:FilContourBuilder3250.ContourMm3250
    ):Template3250 {
        val ppm=prior.pxPerMm3250
        require(ppm.isFinite()&&ppm>0f)
        require(fil.ptsMm.size>=100&&fil.hboxFromPts>0.0&&fil.vboxFromPts>0.0)
        require(fil.ptsMm.all{it.x.isFinite()&&it.y.isFinite()}) {
            "WORKMATCH_FLAT_FIL_INVALID"
        }
        val rawX=prior.workmatchRawHboxMm3250
        val rawY=prior.workmatchRawVboxMm3250
        val photoDeltaY=prior.workmatchRawPhotoDeltaYMm3250
        require(rawX.isFinite()&&rawX>0f&&rawY.isFinite()&&rawY>0f&&photoDeltaY.isFinite()) {
            "WORKMATCH_RAW_REFERENCE_MISSING"
        }
        val leftObserved=prior.radialLeft3250.filterNotNull().filter{
            it.x3250.isFinite()&&it.y3250.isFinite()
        }
        val rightObserved=prior.radialRight3250.filterNotNull().filter{
            it.x3250.isFinite()&&it.y3250.isFinite()
        }
        require(leftObserved.size>=80&&rightObserved.size>=80) {
            "WORKMATCH_NO_OBSERVED_PRECAL_BRIDGE_CONTACTS"
        }
        val a=leftObserved.maxByOrNull{it.x3250}!!
        val b=rightObserved.minByOrNull{it.x3250}!!
        val bridgeLeft=PointF(a.x3250,a.y3250)
        val bridgeRight=PointF(b.x3250,b.y3250)
        val observedGap=(bridgeRight.x-bridgeLeft.x)/ppm
        require(observedGap>0f&&abs(observedGap-prior.bridgeGapMm3250)<=.05f) {
            "WORKMATCH_PRECAL_BRIDGE_COORDINATES"
        }
        val placements=listOf(prior.left3250,prior.right3250)
        val centers=placements.map{
            PointF(it.center3250.x3250,it.center3250.y3250)
        }
        val cx=((fil.minX+fil.maxX)*.5).toFloat()
        val cy=((fil.minY+fil.maxY)*.5).toFloat()
        // No HBOX/VBOX normalization or shape rescaling: exact flat vertices.
        val fils=placements.map{placement->
            fil.ptsMm.map{v->
                WorkMaskFilPhotoCoordinates3250.project3250(v,cx,cy,ppm,placement)
            }
        }
        for((index,points) in fils.withIndex()){
            val width=(points.maxOf{it.x}-points.minOf{it.x})/ppm
            val height=(points.maxOf{it.y}-points.minOf{it.y})/ppm
            require(width.isFinite()&&width>0f&&height.isFinite()&&height>0f) {
                "WORKMATCH_UNCOMPENSATED_SOURCE_BOX_INVALID_$index"
            }
            Log.i(TAG,"phase=RAW_SOURCE_BOX eyeSourceIndex=$index "+
                "projectedXmm=${width} projectedYmm=${height} "+
                "rawReferenceXmm=${rawX} rawReferenceYmm=${rawY} "+
                "precalRotationCanChangeAxialBounds=true "+
                "bridgeExpansion=false photoYExpansion=false")
        }
        val groups=Array(16){ArrayList<PointF>()}
        for(index in fils.indices){
            val center=centers[index]
            for(p in fils[index]){
                val angle=atan2(p.y-center.y,p.x-center.x)
                val sector=(((angle+PI)/(2*PI)*8).toInt()).coerceIn(0,7)
                groups[index*8+sector].add(p)
            }
        }
        val samples=ArrayList<WorkMaskPrecalGeometry3250.Sample3250>()
        for(group in groups.indices){
            val points=groups[group]
            require(points.size>=4) {"WORKMATCH_FLAT_FIL_EMPTY_SECTOR_$group"}
            val count=min(64,points.size)
            for(i in 0 until count)
                samples.add(WorkMaskPrecalGeometry3250.Sample3250(
                    points[i*points.size/count],group))
        }
        Log.i(TAG,"phase=RAW_UNCOMPENSATED_FIL_MATCH "+
            "source=PRECAL_FLAT_VERTICES_800 rawXmm=${rawX} rawYmm=${rawY} "+
            "photoDeltaYVisualBoxOnly=${photoDeltaY} "+
            "bridgePhysicalAuditOnly=${prior.physicalBridge3250?.proposedCorrectionMm3250} "+
            "bridgeAppliedMm=0 scaleXApplied=1 scaleYApplied=1 "+
            "matchSamples=${samples.size} filVerticesPerEye=${fil.ptsMm.size} "+
            "coordinateContract=${WorkMaskFilPhotoCoordinates3250.CONTRACT3250} "+
            "matchingAndMetricsUncompensated=true omaUnchanged=true")
        return Template3250(samples,fils,centers,1f,1f,bridgeLeft,bridgeRight)
    }

}
