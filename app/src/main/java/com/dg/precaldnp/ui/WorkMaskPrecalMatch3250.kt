package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import android.graphics.Path
import kotlin.math.sqrt

/** Active experimental FACE path. WorkMask -> observed RGB -> common Precal pose
 * -> inverse-coordinate measurements. No radial variants, guessed metric output
 * or ONNX worker are called here. Pupil-span GUESS supplies the initial scale; bridge and anisotropy are diagnostics. */
internal object WorkMaskPrecalMatch3250 {
    private const val TAG="WORKMATCH3250"
    data class Result3250(val metrics3250:DnpMetrics3250,val annotated3250:String,
        val accepted3250:Boolean,val reason3250:String,val manualSnapshot3250:String? = null,
        val vertexCalculatedOdMm3250:Double=Double.NaN,val vertexCalculatedOiMm3250:Double=Double.NaN)
    private data class Template3250(val samples:List<WorkMaskPrecalGeometry3250.Sample3250>,
        val fils:List<List<PointF>>,val centers:List<PointF>,
        val correctionX:Float,val correctionY:Float,val bridgeLeft:PointF,val bridgeRight:PointF)
    private data class IrisCheck3250(val eye:String,val index:Int,val mean:PointF,val central:PointF,
        val deltaPx:Float,val deltaXmm:Float,val deltaYmm:Float,val deltaMm:Float)

    fun run3250(ctx:Context,photo:Bitmap,pm:DnpFacePipeline3250.PupilsMidPack3250,
        iris:DnpFacePipeline3250.IrisPack3250,prior:PrecalFrontalPrior3250,
        fil:FilContourBuilder3250.ContourMm3250,searchRoi3250:PupilSearchRoi3250.Layout3250,
        fullPhoto3250:com.dg.precaldnp.vision.FullPhotoScale3250.Relation3250):Result3250 =
        WorkMaskRoiInput3250.crop3250(photo,Rect(searchRoi3250.left3250,searchRoi3250.top3250,
            searchRoi3250.right3250,searchRoi3250.bottom3250)).use {inputRoi->
            runOnRoi3250(ctx,photo,pm,iris,prior,fil,inputRoi,searchRoi3250,fullPhoto3250)
        }

    private fun runOnRoi3250(ctx:Context,photo:Bitmap,pm:DnpFacePipeline3250.PupilsMidPack3250,
        iris:DnpFacePipeline3250.IrisPack3250,prior:PrecalFrontalPrior3250,
        fil:FilContourBuilder3250.ContourMm3250,inputRoi:WorkMaskRoiInput3250,
        searchRoi3250:PupilSearchRoi3250.Layout3250,
        fullPhoto3250:com.dg.precaldnp.vision.FullPhotoScale3250.Relation3250):Result3250 {
        val start=SystemClock.elapsedRealtime();val stamp=System.currentTimeMillis()
        val prefix="WORKMATCH_$stamp"
        require(pm.odOkReal||pm.oiOkReal) { "WORKMATCH_NO_REAL_PUPIL" }
        require(prior.pxPerMm3250.isFinite()&&prior.pxPerMm3250>0&&prior.template3250.size>=32)
        require(prior.bridgeGapMm3250.isFinite()&&prior.bridgeGapMm3250>0) { "WORKMATCH_NO_PRECAL_BRIDGE_REFERENCE" }
        val roiRgbUri:String?=null // RGB photo not exported in geometry-only workmatch diagnostics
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
        val template=template3250(ctx,prior,fil)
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
            "initialIsotropicScaleFixed=false isotropicScaleOptimizedAgainstOriginalRGB=true " +
            "anisotropyOptimizedPerCapture=true fallback=false maskBoundsUsed=false gatedRgbBoundsUsed=false")
        val fitStart=SystemClock.elapsedRealtime()
        val rawFit=WorkMaskPrecalGeometry3250.fit3250(baseEvidence3250,template.samples,prior.pxPerMm3250,roll,
            sourceBridgeCenter,targetAnchor,initialScale,
            fixedScale3250=false,autoChooseAnisotropy3250=false)
        val baseRgbFitElapsedMs3250=SystemClock.elapsedRealtime()-fitStart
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
            baseEvidence3250,template.samples,rawFit,rawPose,ppm)
        // Use ONLY the X/Y scales of the RGB optimizer proposal.
        // Translation and rotation remain those of the common base pose.
        val candidatePose3250=rawPose.copy(sx=anisoProbe.sx,sy=anisoProbe.sy)
        val candidateRecheck3250=WorkMaskPrecalGeometry3250.recheck3250(
            baseEvidence3250,template.samples,rawFit,candidatePose3250,ppm)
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
            baseEvidence3250,pose,template.fils,
            template.bridgeLeft,template.bridgeRight,ppm,
            iris.eyePolysFineGlobal3250,iris.browPolysFineGlobal3250
        )
        Log.i(TAG,"phase=FIL_BAND_RGB_WORKMATCH_INPUT source=RGB_BINARY_UNGUIDED " +
            "corridorMm=3.0 corridorPhysical=true sourcePose=FINAL_BILATERAL " +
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
        // The FIL-band RGB evidence remains active for WorkMatch measurements
        // and the requested RGB_BINARY / RGB_BINARY_FIL_BAND_3MM outputs.
        // V8/V9/V10 shadows and the COS legacy tracker are not metric inputs.
        val evidence=run {
            val w3250=baseEvidence3250.roi3250.width()
            val h3250=baseEvidence3250.roi3250.height()
            val inverse3250=org.opencv.core.Mat(h3250,w3250,org.opencv.core.CvType.CV_8UC1)
            val dist3250=org.opencv.core.Mat()
            try {
                inverse3250.put(0,0,ByteArray(w3250*h3250) {
                    if(bandSelection3250.binary3250[it].toInt()!=0)0 else 255.toByte()
                })
                org.opencv.imgproc.Imgproc.distanceTransform(
                    inverse3250,dist3250,org.opencv.imgproc.Imgproc.DIST_L2,3)
                val field3250=FloatArray(w3250*h3250)
                dist3250.get(0,0,field3250)
                baseEvidence3250.copy(
                    edges3250=bandSelection3250.binary3250,
                    distances3250=field3250,
                    edgeCount3250=bandSelection3250.selected3250,
                    eyeVeto3250=bandSelection3250.eyeMask3250,
                    browVeto3250=bandSelection3250.browMask3250
                )
            } finally {dist3250.release();inverse3250.release()}
        }
        val finalBridgeX3250=pose.map(sourceBridgeCenter).x
        val selectedLeftHalf3250=bandSelection3250.binary3250.indices.count { i3250 ->
            bandSelection3250.binary3250[i3250].toInt()!=0&&
                i3250%evidence.roi3250.width()<finalBridgeX3250
        }
        val selectedRightHalf3250=bandSelection3250.selected3250-selectedLeftHalf3250
        Log.i(TAG,"phase=RGB_FIL_BAND_BILATERAL selectedLeft=$selectedLeftHalf3250 "+
            "selectedRight=$selectedRightHalf3250 "+
            "selectedNasal=${bandSelection3250.nasalSelected3250} "+
            "source=ORIGINAL_RGB_WITH_BAND_AND_ANATOMY_VETO "+
            "v8v9v10Executed=false legacyCosExecuted=false")

        // Required metric/FIL mappings retained from the working WorkMatch
        // path. These are NOT part of the deleted V8/V9/V10 shadow audit.
        val sourceFils=template.fils
        fun local(p:PointF)=inputRoi.local3250(p)
        fun global(p:PointF)=inputRoi.global3250(p)
        fun num(v:Float):Any=if(v.isFinite())v.toDouble() else JSONObject.NULL
        fun num(v:Double):Any=if(v.isFinite())v else JSONObject.NULL
        fun xy(p:PointF?)=if(p==null)JSONObject.NULL else JSONArray(listOf(num(p.x),num(p.y)))
        val sourceLeft=if(template.centers[0].x<template.centers[1].x)0 else 1
        val sourceRight=1-sourceLeft

        // Re-read the ORIGINAL normalized Precal edge binary. The screenshot
        // and RGB guide are never valid measurements of nasal material thickness.
        val nasalThickness3250=runCatching {
            val rawUri3250=requireNotNull(prior.rawBinaryUri3250) {
                "PRECAL_NASAL_RAW_BINARY_UNAVAILABLE"
            }
            val b3250=ctx.contentResolver.openInputStream(Uri.parse(rawUri3250)).use { stream3250 ->
                requireNotNull(BitmapFactory.decodeStream(requireNotNull(stream3250),null,
                    BitmapFactory.Options().apply {inScaled=false}))
            }
            try {
                require(b3250.width==prior.width3250 && b3250.height==prior.height3250) {
                    "PRECAL_NASAL_BINARY_DIMENSION_MISMATCH"
                }
                val w3250=b3250.width;val h3250=b3250.height
                val pixels3250=IntArray(w3250*h3250)
                b3250.getPixels(pixels3250,0,w3250,0,0,w3250,h3250)
                val raw3250=ByteArray(pixels3250.size) { ix3250 ->
                    if(Color.red(pixels3250[ix3250])>127) 1 else 0
                }
                fun points3250(index3250:Int)=sourceFils[index3250].map {
                    PrecalNasalThickness3250.Point3250(it.x,it.y)
                }
                PrecalNasalThickness3250.measure3250(raw3250,w3250,h3250,prior.pxPerMm3250,
                    points3250(sourceLeft),points3250(sourceRight),prior.bridgeGapMm3250)
            }finally {b3250.recycle()}
        }.onFailure {Log.w(TAG,"phase=PRECAL_NASAL_THICKNESS readError=${it.message} "+
            "correctionApplied=false fallback=EXPLICIT_UNCORRECTED_PRECAL",it)}.getOrNull()
        val correctedBridge3250=nasalThickness3250?.bridgeCorrectedMm3250
            ?.takeIf {it.isFinite() && it>0f}
        val displayBridge3250=correctedBridge3250?.toDouble()?:prior.bridgeGapMm3250.toDouble()
        val displayBridgeSource3250=when {
            correctedBridge3250==null -> "PRECAL_UNCORRECTED_NASAL_WALL_NOT_VERIFIED"
            nasalThickness3250?.status3250?.startsWith("ESTIMATED_SYMMETRIC_")==true ->
                "PRECAL_NASAL_SYMMETRY_ESTIMATE_ONE_SIDE"
            else -> "PRECAL_NASAL_HALF_WALL_ESTIMATE_UNVALIDATED"
        }
        Log.i(TAG,"phase=PRECAL_NASAL_THICKNESS source=ORIGINAL_PRECAL_BINARY "+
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
            "filUnchanged=true dnpHeightUnaffected=true omaFilUnchanged=true")
        val leftNasal=template.bridgeLeft;val rightNasal=template.bridgeRight
        val radius=max(2f,.8f*ppm*max(rawPose.sx,rawPose.sy))
        val observedLeft=WorkMaskPrecalGeometry3250.observed3250(rawPose.map(leftNasal),evidence,radius)
        val observedRight=WorkMaskPrecalGeometry3250.observed3250(rawPose.map(rightNasal),evidence,radius)
        val rawBridge=if(observedLeft!=null&&observedRight!=null)
            abs(rawPose.inverse(observedRight).x-rawPose.inverse(observedLeft).x)/ppm else Float.NaN
        val bridgeTolerance=max(.5f,prior.bridgeGapMm3250*.05f)
        val bridgeOk=rawBridge.isFinite()&&rawBridge>0f&&abs(rawBridge-prior.bridgeGapMm3250)<=bridgeTolerance
        // The experiment exposes a usable geometric candidate even when RGB
        // sector/coverage gates reject it. Keep that rejection in the audit.
        val supportedRaw=rawFit.reason!="NO_FINITE_POSE"&&rawPose.sx.isFinite()&&rawPose.sy.isFinite()&&
            rawPose.sx>0f&&rawPose.sy>0f&&rawFit.matchedCount>0
        val bridgeEligible=bridgeOk&&supportedRaw
        val bridgeCandidateScale=if(bridgeEligible)rawBridge/prior.bridgeGapMm3250 else Float.NaN
        val bridgeCandidateFit=if(bridgeEligible)WorkMaskPrecalGeometry3250.recheck3250(
            evidence,template.samples,rawFit,
            rawPose.copy(sx=rawPose.sx*bridgeCandidateScale,sy=rawPose.sy*bridgeCandidateScale),ppm)else null
        // Two nearby pixels cannot override the full Precal/RGB correspondence.
        val bridgeRgbSupported=bridgeCandidateFit!=null&&
            WorkMaskPrecalGeometry3250.bridgeCorrectionSupported3250(rawFit,bridgeCandidateFit)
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
        Log.i(TAG,"phase=BRIDGE_SCALE rawBridgeMm=$rawBridge referenceMm=${prior.bridgeGapMm3250} " +
            "factor=$bridgeScale applied=$applyCorrection candidateFactor=$bridgeCandidateScale decision=$bridgeDecision " +
            "candidateAvailable=$bridgeEligible candidateRgbCoverage=${bridgeCandidateFit?.coverage} rawPxmmX=${ppm*rawPose.sx} " +
            "finalPxmmX=${frame.pxPerMmX3250} finalPxmmY=${frame.pxPerMmY3250} " +
            "seedPupil65Pxmm=$seedFacePpm3250 rgbScaleFreeFit=true " +
            "rawRgbCoverage=${rawFit.coverage} finalRgbCoverage=${fit.coverage} independentBridgeValidation=false zApplied=false")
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
        val placementAudit=JSONArray()
        for(index in sourceFils.indices) {
            val side=if(index==odSourceIndex)"OD" else "OI"
            val originalAngle=Math.toDegrees((if(index==0)prior.left3250 else prior.right3250).angleRad3250.toDouble())
            Log.i(TAG,"phase=FIL_POSE side=$side sourceIndex=$index priorAngleDeg=$originalAngle " +
                "source=PRECAL_PLACEMENT transform=COMMON_RGB_POSE perEyeRotation=false")
            placementAudit.put(JSONObject().put("eye",side).put("sourceIndex",index)
                .put("priorAngleDeg",originalAngle).put("localRotationApplied",false))
        }
        data class Eye(val real:Boolean,val inside:Boolean,val dnp:Double,val height:Double,val pn:Double,val diameter:Double)
        val midA=source(pm.midline3250.a);val midB=source(pm.midline3250.b)
        fun eye(pupil:PointF,real:Boolean,index:Int):Eye {
            if(!real)return Eye(false,false,Double.NaN,Double.NaN,Double.NaN,Double.NaN)
            val p=source(pupil);val poly=sourceFils[index]
            val ys=WorkMaskPrecalGeometry3250.intersections3250(poly,p.x,true)
            val xs=WorkMaskPrecalGeometry3250.intersections3250(poly,p.y,false)
            val inside=ys.size>=2&&xs.size>=2&&p.y>=ys.first()&&p.y<=ys.last()&&p.x>=xs.first()&&p.x<=xs.last()
            val midX=if(abs(midB.y-midA.y)>1e-4f)midA.x+(p.y-midA.y)*(midB.x-midA.x)/(midB.y-midA.y) else Float.NaN
            val nasal=if(index==sourceLeft)xs.lastOrNull() else xs.firstOrNull()
            val dnp=if(midX.isFinite())(abs(p.x-midX)/ppm).toDouble() else Double.NaN
            val height=ys.lastOrNull()?.let {((it-p.y)/ppm).toDouble()}?:Double.NaN
            val pn=nasal?.let {(abs(it-p.x)/ppm).toDouble()}?:Double.NaN
            val diameter=2.0*poly.maxOf {hypot((it.x-p.x).toDouble(),(it.y-p.y).toDouble())}/ppm+2.0
            return Eye(true,inside,dnp,height,pn,diameter)
        }
        val od=eye(pm.pupilOdDet,pm.odOkReal,odSourceIndex)
        val oi=eye(pm.pupilOiDet,pm.oiOkReal,oiSourceIndex)
        val metricAccepted=accepted&&(!od.real||od.inside)&&(!oi.real||oi.inside)
        val finalReason=if(accepted&&!metricAccepted)"PUPIL_OUTSIDE_MATCHED_FIL" else reason
        fun metric(v:Double)=if(metricAccepted)v else Double.NaN
        val mode=when {od.real&&oi.real->"BINOC";od.real->"MONO_OD";oi.real->"MONO_OI";else->"NO_PUPIL"}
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
        val candidateMetrics=JSONObject().put("accepted",metricAccepted).put("reason",finalReason)
            .put("dnpOdMm",num(od.dnp)).put("dnpOiMm",num(oi.dnp))
            .put("dnpTotalMm",num(if(od.real&&oi.real)od.dnp+oi.dnp else Double.NaN))
            .put("heightOdMm",num(od.height)).put("heightOiMm",num(oi.height))
            .put("pnOdMm",num(od.pn)).put("pnOiMm",num(oi.pn))
            .put("diamUtilOdMm",num(od.diameter)).put("diamUtilOiMm",num(oi.diameter))
            .put("bridgeObservedMm",num(bridge))
            .put("bridgeDisplayedMm",num(displayBridge3250))
            .put("bridgeDisplayedSource",displayBridgeSource3250)
            .put("posePxPerMmX",num(pxmmX)).put("posePxPerMmY",num(pxmmY))
        Log.i("WORKMATCH_METRICS3250","accepted=$metricAccepted reason=$finalReason mode=$mode " +
            "candidateDnpOdMm=${od.dnp} candidateDnpOiMm=${oi.dnp} " +
            "candidateHeightOdMm=${od.height} candidateHeightOiMm=${oi.height} " +
            "candidatePnOdMm=${od.pn} candidatePnOiMm=${oi.pn} " +
            "pxPerMmX=$pxmmX pxPerMmY=$pxmmY bridgeObservedMm=$bridge " +
            "precalRawMm=${prior.bridgeGapMm3250} resultBridgeMm=$displayBridge3250 " +
            "bridgeSource=$displayBridgeSource3250 " +
            "experimentalMetrics=true rgbFitValidated=${fit.accepted} " +
            "rgbFitReason=${fit.reason} pupil65OnlySeed=true")
        val vertex=WorkMaskVertexEstimate3250.calculate3250(iris.faceDepthAudit3250,photo.width,
            frame.pxPerMmX3250,pm.pupilOdForRoi.x<pm.pupilOiForRoi.x,pm.odOkReal,pm.oiOkReal)
        Log.i(TAG,"phase=VERTEX_CALCULATED odMm=${vertex.odMm3250} oiMm=${vertex.oiMm3250} " +
            "source=${vertex.source3250} physicalVertexMeasured=false")
        // No full-resolution projection audit PNGs. The depth/vertex numbers
        // remain computed and logged above; these overlays never changed them.
        val irisChecks=ArrayList<IrisCheck3250>()
        val irisAudit=JSONArray()
        if(iris.irisMean5PointsGlobal3250.size==2&&iris.irisCentralPointsGlobal3250.size==2&&
            iris.irisCentralIndices3250.size==2) {
            val means=iris.irisMean5PointsGlobal3250
            val odIndex=if(hypot(means[0].x-pm.pupilOdForRoi.x,means[0].y-pm.pupilOdForRoi.y)<=
                hypot(means[1].x-pm.pupilOdForRoi.x,means[1].y-pm.pupilOdForRoi.y))0 else 1
            for(i in means.indices) {
                val odEye=i==odIndex
                if(!(if(odEye)pm.odOkReal else pm.oiOkReal))continue
                val mean=means[i];val central=iris.irisCentralPointsGlobal3250[i]
                if(!listOf(mean.x,mean.y,central.x,central.y).all {it.isFinite()})continue
                val a=source(mean);val b=source(central)
                val dx=(b.x-a.x)/ppm;val dy=(b.y-a.y)/ppm
                val check=IrisCheck3250(if(odEye)"OD" else "OI",iris.irisCentralIndices3250[i],mean,central,
                    hypot(central.x-mean.x,central.y-mean.y),dx,dy,hypot(dx,dy))
                irisChecks.add(check)
                Log.i("IRIS_CENTER_AUDIT3250","eye=${check.eye} landmark=${check.index} " +
                    "mean5=${check.mean} central=${check.central} deltaPx=${check.deltaPx} " +
                    "deltaXmm=${check.deltaXmm} deltaYmm=${check.deltaYmm} deltaMm=${check.deltaMm} " +
                    "scaleSource=FINAL_RGB_POSE scaleAccepted=$metricAccepted pupilSrc=${pm.pupilPick.src} authorityChanged=true")
                irisAudit.put(JSONObject().put("eye",check.eye).put("centralIndex",check.index)
                    .put("mean5Global",xy(check.mean)).put("centralGlobal",xy(check.central))
                    .put("deltaPx",num(check.deltaPx)).put("deltaXmm",num(dx)).put("deltaYmm",num(dy))
                    .put("deltaMm",num(check.deltaMm)).put("scaleAccepted",metricAccepted))
            }
        }
        Log.i(TAG,"phase=MATCH elapsedMs=$baseRgbFitElapsedMs3250 accepted=$metricAccepted reason=$finalReason " +
            "objective=PRECAL_TO_RGB_PARTIAL_SUPPORT maskContourUsed=false " +
            "support=${fit.coincidenceScore} matches=${fit.matchedCount}/${fit.sampleCount} " +
            "coverage=${fit.coverage} sectors=${fit.supportedSectors} matchedErrorMm=${fit.meanErrorMm} " +
            "sx=${pose.sx} sy=${pose.sy} rot=${pose.degrees} anisotropic=${fit.anisotropic} mirror=${pose.mirror} " +
            "bridgePrecalMm=${prior.bridgeGapMm3250} bridgeRgbMm=$bridge deltaMm=$bridgeDelta " +
            "sourceFilBridgeMm=$sourceBridge bridgeUsedForCalibration=$applyCorrection")
        val odGlobal=mapped[odSourceIndex].map(::global);val oiGlobal=mapped[oiSourceIndex].map(::global)
        val finalFit=DnpFacePipeline3250.FitPack3250(pxPerMmFaceD=frame.pxPerMmX3250,
            pxPerMmOd3250=frame.pxPerMmX3250.toFloat(),pxPerMmOi3250=frame.pxPerMmX3250.toFloat(),
            placedOdUsed=odGlobal,placedOiUsed=oiGlobal,
            finalBottomOdYpx3250=frame.bottom3250(odGlobal,pm.pupilOdDet)?.y,
            finalBottomOiYpx3250=frame.bottom3250(oiGlobal,pm.pupilOiDet)?.y,
            fitSourceOd3250=metrics.metricSourceOd3250,fitSourceOi3250=metrics.metricSourceOi3250,
            metricStatusOd3250=metrics.metricStatusOd3250,metricStatusOi3250=metrics.metricStatusOi3250,
            metricReasonOd3250=finalReason,metricReasonOi3250=finalReason,dbgPath3250=null)
        val manualSnapshot=if(supportedRaw)runCatching {
            val crop=inputRoi.rgb3250
            run {
                val gray=ByteArray(r.width()*r.height());val pixels=IntArray(gray.size)
                crop.getPixels(pixels,0,r.width(),0,0,r.width(),r.height())
                for(i in pixels.indices)gray[i]=((Color.red(pixels[i])*77+Color.green(pixels[i])*150+Color.blue(pixels[i])*29)/256).toByte()
                fun eye(side:String,poly:List<PointF>,pupil:PointF)=checkNotNull(ManualBoxSession3250.prepareEye3250(
                    side,r,gray,evidence.edges3250,poly,pupil,frame.pxPerMmX3250.toFloat(),photo.width,photo.height))
                val odEye=eye("OD",odGlobal,if(pm.odOkReal)pm.pupilOdDet else pm.pupilOdForRoi)
                val oiEye=eye("OI",oiGlobal,if(pm.oiOkReal)pm.pupilOiDet else pm.pupilOiForRoi)
                val photoRect=Rect(min(odEye.ox,oiEye.ox),min(odEye.oy,oiEye.oy),
                    max(odEye.ox+odEye.w,oiEye.ox+oiEye.w),max(odEye.oy+odEye.h,oiEye.oy+oiEye.h))
                val editableCrop=Bitmap.createBitmap(photo,photoRect.left,photoRect.top,photoRect.width(),photoRect.height())
                val jpeg=try {java.io.ByteArrayOutputStream().use {out->
                    check(editableCrop.compress(Bitmap.CompressFormat.JPEG,96,out));out.toByteArray()
                }}finally {if(editableCrop!==photo&&editableCrop!==crop)editableCrop.recycle()}
                ManualBoxSession3250.save(ctx,ManualBoxSession3250.Session3250(photo.width,photo.height,
                    fil.hboxFromPts.toFloat(),pm.midline3250.a,pm.midline3250.b,pm.odOkReal,pm.oiOkReal,
                    pm.pupilPick.src,odEye,oiEye,photoRect.left,photoRect.top,jpeg,frame,bridgeContacts,
                    applyCorrection,bridgeScale,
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
        val annotated=draw3250(ctx,inputRoi.rgb3250,evidence,template,pose,rawPose,poseFactorX3250,poseFactorY3250,anisoApplied3250,mapped,prior,odSourceIndex,pm,irisChecks,
            observedLeft,observedRight,prefix,metricAccepted,finalReason,fit,bridge,prior.bridgeGapMm3250,
            doubleArrayOf(od.dnp,oi.dnp,od.height,oi.height))
        val audit=JSONObject().put("status",if(metricAccepted)(if(applyCorrection)"BRIDGE_CALIBRATED_EXPERIMENTAL" else "POSE_EXPERIMENTAL") else "REJECTED")
            .put("reason",finalReason).put("source","WORKMASK_RGB_PRECAL")
            .put("roiXYWH",JSONArray(listOf(r.left,r.top,r.width(),r.height())))
            .put("roiSource",searchRoi3250.scaleSource3250).put("croppedBeforeProcessing",true)
            .put("roiNominalWidthMm",180).put("roiNominalHeightMm",80)
            .put("roiAbovePupilFraction",.35).put("roiBelowPupilFraction",.65)
            .put("roiPxPerMm",num(searchRoi3250.guess3250))
            .put("roiScaleSource","PUPIL_SPAN_DIV_65_SEARCH_CROP_ONLY")
            .put("roiScaleEstimated",true).put("roiFilDimensionsUsed",false)
            .put("roiAdditionalWidthScale",1.0).put("roiClippedToImage",searchRoi3250.clipped3250)
            .put("roiRequestedBoundsLTRB",JSONArray(listOf(searchRoi3250.requestedLeft3250,
                searchRoi3250.requestedTop3250,searchRoi3250.requestedRight3250,searchRoi3250.requestedBottom3250)))
            .put("roiPupilSeedsSource",if(pm.hadBothReal)"REAL_PUPILS" else "MONOCULAR_MIRRORED_SEARCH_ONLY")
            .put("sharedRgbCrop",true).put("comparisonCropCount",1).put("workMaskOwnRoiCalculated",false)
            .put("roiPixelScaleX",1.0).put("roiPixelScaleY",1.0).put("imageResized",false)
            .put("rgbP99Magnitude",num(evidence.rgbP99Magnitude3250)).put("rgbStrongThreshold",num(evidence.threshold3250)).put("rgbWeakThreshold",40)
            .put("rgbNormalizationRegion","SHARED_BILATERAL_CROP").put("roiRgbUri",roiRgbUri?:JSONObject.NULL)
            .put("precalSourceUri",prior.fitBinaryUri3250).put("precalPxPerMm",num(ppm))
            .put("sourceToRoiAffine2x3",JSONArray(pose.matrix())).put("inverseUsedForMetrics",true)
            .put("scaleX",num(pose.sx)).put("scaleY",num(pose.sy)).put("rotationDeg",num(pose.degrees))
            .put("anisotropicSelected",anisoApplied3250).put("globalMirror",pose.mirror)
            .put("anisotropyApplied",anisoApplied3250).put("anisotropyDecision",bridgeDecision).put("anisotropyFactorXApplied",num(poseFactorX3250))
            .put("anisotropyFactorYApplied",num(poseFactorY3250))
            .put("anisotropyDiagnosticOnly",false)
            .put("initialPoseScaleFixed",false)
            .put("sourceScaleSeed","PUPIL_SPAN_DIV_65_SEARCH_SEED_ONLY")
            .put("rgbScaleOptimizedFromOriginalEvidence",true)
            .put("metricScaleLockedTo65Mm",false)
            .put("pupilSpanRawPx",num(observedPupilSpanPx3250))
            .put("seedBy65Pxmm",num(seedFacePpm3250))
            .put("rgbOptimizedPxmmX",num(rgbOptimizedPpmX3250))
            .put("rgbOptimizedPxmmY",num(rgbOptimizedPpmY3250))
            .put("pupilSpanDivOptimizedScaleMm",num(optimizedDnpSpanMm3250))
            .put("fallbackUsed",false)
            .put("poseBeforeAnisotropySourceToRoiAffine2x3",JSONArray(rawPose.matrix()))
            .put("baseRgbScoreBefore",num(baselineRecheck3250.coincidenceScore))
            .put("baseRgbScoreAfter",num(fit.coincidenceScore))
            .put("baseRgbCoverageBefore",num(baselineRecheck3250.coverage))
            .put("baseRgbCoverageAfter",num(fit.coverage))
            .put("baseRgbMatchedBefore",baselineRecheck3250.matchedCount)
            .put("baseRgbMatchedAfter",fit.matchedCount)
            .put("anisoSource","RGB_OPTIMIZER_PER_CAPTURE")
            .put("anisotropyProbeFactorX",num(anisoProbe.sx/rawPose.sx))
            .put("anisotropyProbeFactorY",num(anisoProbe.sy/rawPose.sy))
            .put("anisotropyProbeRatioYoverX",num(anisoProbe.sy/anisoProbe.sx))
            .put("anisotropyProbeSourceToRoi2x3",JSONArray(anisoProbe.matrix()))
            .put("fullPhotoPrecalWidth",fullPhoto3250.precal3250.width3250)
            .put("fullPhotoPrecalHeight",fullPhoto3250.precal3250.height3250)
            .put("fullPhotoFaceWidth",fullPhoto3250.face3250.width3250)
            .put("fullPhotoFaceHeight",fullPhoto3250.face3250.height3250)
            .put("fullPhotoPrecalFx",num(fullPhoto3250.precal3250.fx3250))
            .put("fullPhotoPrecalFy",num(fullPhoto3250.precal3250.fy3250))
            .put("fullPhotoFaceFx",num(fullPhoto3250.face3250.fx3250))
            .put("fullPhotoFaceFy",num(fullPhoto3250.face3250.fy3250))
            .put("fullPhotoFaceCameraSource",fullPhoto3250.face3250.source3250)
            .put("fullPhotoFaceTimestamp",fullPhoto3250.face3250.timestamp3250)
            .put("fullPhotoPrecalDepthMm",num(fullPhoto3250.precalDepthMm3250))
            .put("fullPhotoFaceIrisDepthEstimateMm",num(fullPhoto3250.faceDepthMm3250))
            .put("fullPhotoRawRatioX",num(fullPhoto3250.rawPhotoRatioX3250))
            .put("fullPhotoRawRatioY",num(fullPhoto3250.rawPhotoRatioY3250))
            .put("fullPhotoFacePxmmX",num(fullPhoto3250.facePxmmX3250))
            .put("fullPhotoFacePxmmY",num(fullPhoto3250.facePxmmY3250))
            .put("fullPhotoIsotropicBaselinePxmm",num(fullPhoto3250.facePxmm3250))
            .put("fullPhotoFaceFieldWidthMm",num(fullPhoto3250.faceWidthMm3250))
            .put("fullPhotoFaceFieldHeightMm",num(fullPhoto3250.faceHeightMm3250))
            .put("physicalFrameDepthMeasured",false).put("independentCalibration",false)
            .put("precalFilPlacements",placementAudit).put("perEyeFilRotationEnabled",false)
            .put("filPoseSource","PRECAL_PLACEMENTS_COMMON_RGB_TRANSFORM")
            .put("filSourceCenters",JSONArray(template.centers.map {JSONArray(listOf(it.x,it.y))}))
            .put("filSourcePlacementPreserved",true).put("commonScaleBridgeCorrected",applyCorrection).put("bridgeUsesCommonFrontPoseOnly",true)
            .put("metricScaleSource","RGB_FREE_FIT_COMMON_PRECAL_FIL_POSE").put("facePlanePxPerMmX",num(pxmmX))
            .put("facePlanePxPerMmY",num(pxmmY)).put("metricInversePreservesBothAxes",true)
            .put("irisCenterChecks",irisAudit).put("irisCenterAuthorityChanged",true)
            .put("irisCenterMetricSource","NATIVE_CENTRAL_LANDMARK_468_473").put("irisCenterAlternative","MEAN_OF_FIVE_AUDIT_ONLY")
            .put("filCorrectionXAppliedOnce",num(template.correctionX)).put("filCorrectionYAppliedOnce",num(template.correctionY))
            .put("matchObjective","PRECAL_TO_RGB_PARTIAL_SUPPORT").put("workMaskRole","POST_RGB_SEARCH_PRIOR_NOT_HARD_GATE")
            .put("seedAnchorSource","PRECAL_BRIDGE_TO_ROI_MIDLINE")
            .put("seedPrecalBridgeCenter",xy(sourceBridgeCenter)).put("seedTargetRoi",xy(targetAnchor))
            .put("seedScaleSource","PUPIL_SPAN_DIV_65_SEARCH_INITIALIZATION_ONLY")
            .put("seedScale",num(initialScale)).put("seedScaleEstimated",true)
            .put("seedSourceToRoiAffine2x3",JSONArray(fit.seedPose.matrix()))
            .put("workMaskBoundsUsedForSeed",false).put("gatedRgbBoundsUsedForSeed",false)
            .put("maskIoUUsed",false).put("maskContourUsed",false).put("workMaskHeightUsedForScale",false)
            .put("rgbCoincidenceScore",num(fit.coincidenceScore)).put("isotropicCoincidenceScore",num(fit.isotropicScore))
            .put("anisotropicCoincidenceScore",num(fit.anisotropicScore)).put("matchRadiusPx",num(fit.matchRadiusPx))
            .put("matchedPrecalSamples",fit.matchedCount).put("totalPrecalSamples",fit.sampleCount)
            .put("matchedPrecalSampleIndices",JSONArray(fit.matchedSamples.indices.filter {fit.matchedSamples[it]}))
            .put("rgbCoverage",num(fit.coverage)).put("rgbSectorCoverage",JSONArray(fit.sectors))
            .put("supportedSectorsPerEye",JSONArray(fit.supportedSectors)).put("matchedMeanErrorMm",num(fit.meanErrorMm))
            .put("rgbThreshold",num(evidence.threshold3250)).put("rgbEdgePixels",evidence.edgeCount3250)
            .put("rgbBinaryConstruction","ORIGINAL_DI_ZENZO_HYSTERESIS_FIL_BAND_3MM")
            .put("filBandRadiusMm",3.0)
            .put("filBandPoseSource","FINAL_COMMON_RGB_POSE")
            .put("filBandSourceRgbEdgePixels",bandSelection3250.sourceEdges3250)
            .put("filBandSourceWithinCorridors",bandSelection3250.sourceInsideCorridor3250)
            .put("filBandSelectedRealRgbPixels",bandSelection3250.selected3250)
            .put("filBandSelectedLeftHalf",selectedLeftHalf3250)
            .put("filBandSelectedRightHalf",selectedRightHalf3250)
            .put("filBandSelectedNasal",bandSelection3250.nasalSelected3250)
            .put("filBandSelectedNasalVerticalOnly",bandSelection3250.nasalVerticalOnlySelected3250)
            .put("nasalPatchHalfHeightMm",10.0)
            .put("nasalPatchEndMarginMm",2.0)
            .put("nasalSupportMode","NASAL_LINE_3MM_OR_VERTICAL_2D_PATCH")
            .put("filBandEyeVetoRemoved",bandSelection3250.eyeRejected3250)
            .put("filBandBrowSoftRemoved",bandSelection3250.browRejected3250)
            .put("filBandEyePolygons",bandSelection3250.eyesPolys3250)
            .put("filBandBrowPolygons",bandSelection3250.browsPolys3250)
            .put("filBandInsideWorkMask",bandSelection3250.insideWorkMask3250)
            .put("filBandOutsideWorkMask",bandSelection3250.outsideWorkMask3250)
            .put("filBandSyntheticPixels",0)
            .put("filBandMaskUsedAsGate",false)
            .put("filBandBrowNearFilProtectionMm",.75)
            .put("filSource","FRONTAL_PRECAL_CAPTURE")
            .put("faceSource","FACE_RGB_CAPTURE")
            .put("globalRgbBinaryOrMerged",false)
            .put("workMaskUsedAsHardGate",false)
            .put("guidedCurveMetricAuthority",false)
            .put("legacyCosTrackerOnlyForAudit",false)
            .put("legacyCosAuditExecutionCostPresent",false)
            .put("filBandRgbSourceImmutable",true)
            .put("v8V9V10Executed",false)
            .put("v8V9V10MetricAuthority",false)
            .put("guidedEvidenceFromRgbOnly",true)
            .put("bridgeReferenceStillFromPrecal",true)
            .put("bridgeIdentityVerified",false)
            .put("bridgeReferenceMm",num(prior.bridgeGapMm3250))
            .put("bridgeFromPlacedFilMm",num(bridge))
            .put("bridgeFromPlacedFilPx",num(bridgePlacedPx3250))
            .put("bridgeSourceMetric","FIL_NASAL_EXTREMA_POSE_INVERSE")
            .put("bridgeIndependentValidation",false)
            .put("bridgePoseScaleCancelsDuringInverse",true)
            .put("bridgeDeltaMm",num(bridgeDelta)).put("bridgeToleranceMm",num(bridgeTolerance))
            .put("bridgeCalibrationUsed",applyCorrection)
            .put("bridgeBeforeCorrectionMm",num(rawBridge)).put("bridgeScaleFactor",num(bridgeScale))
            .put("bridgeCandidateScaleFactor",num(bridgeCandidateScale)).put("bridgeCorrectionDecision",bridgeDecision)
            .put("bridgeCandidateAvailable",bridgeEligible)
            .put("bridgeCandidateRgbCoverage",num(bridgeCandidateFit?.coverage?:Float.NaN))
            .put("bridgeCandidateRgbScore",num(bridgeCandidateFit?.coincidenceScore?:Float.NaN))
            .put("bridgeCandidateRgbSupported",bridgeRgbSupported)
            .put("independentRgbBridgeContactsVerified",false)
            .put("diagnosticRgbNearestLookupRadiusPx",num(radius))
            .put("bridgeExpectedRawSourceLeftRoi",xy(rawPose.map(leftNasal)))
            .put("bridgeExpectedRawSourceRightRoi",xy(rawPose.map(rightNasal)))
            .put("bridgeExpectedFinalSourceLeftRoi",xy(pose.map(leftNasal)))
            .put("bridgeExpectedFinalSourceRightRoi",xy(pose.map(rightNasal)))
            .put("bridgePlacedFilLeftRoi",xy(pose.map(leftFilContact3250)))
            .put("bridgePlacedFilRightRoi",xy(pose.map(rightFilContact3250)))
            .put("rawSourceToRoiAffine2x3",JSONArray(rawPose.matrix()))
            .put("rawRgbCoverage",num(rawFit.coverage)).put("rawRgbReason",rawFit.reason)
            .put("rawRgbCoincidenceScore",num(rawFit.coincidenceScore)).put("rawRgbSectorCoverage",JSONArray(rawFit.sectors))
            .put("rawSupportedSectorsPerEye",JSONArray(rawFit.supportedSectors))
            .put("rawMatchedCount",rawFit.matchedCount).put("rawMatchedErrorMm",num(rawFit.meanErrorMm))
            .put("rawMatchedSampleIndices",JSONArray(rawFit.matchedSamples.indices.filter {rawFit.matchedSamples[it]}))
            .put("independentBridgeValidation",false).put("globalPhotoToMmAffine2x3",JSONArray(frame.globalToMm3250))
            .put("vertexCalculatedOdMm",num(vertex.odMm3250)).put("vertexCalculatedOiMm",num(vertex.oiMm3250))
            .put("vertexCalculationSource",vertex.source3250).put("physicalVertexMeasured",false)
            .put("manualSnapshotReady",manualSnapshot!=null).put("resultsCropUri",resultCrop?:JSONObject.NULL)
            .put("bridgeSourceDefinition",displayBridgeSource3250)
            .put("bridgeDefinition","PRECAL_OBSERVED_INNER_RIM_GAP_MINUS_HALF_OF_EACH_VISIBLE_NASAL_WALL_WHEN_SUPPORTED")
            .put("bridgeRawFilSourceDefinition","PLACED_FIL_NASAL_EXTREMA_FROM_PRECAL_TEMPLATE")
            .put("bridgeRawFilSameInverseAsDnpHeight",true)
            .put("rgbMatchAccepted",fit.accepted)
            .put("rgbFitValidated",fit.accepted)
            .put("rgbUnvalidatedMetricsAreExperimental",!fit.accepted&&metricAccepted)
            .put("experimentalMetricsAvailable",metricAccepted)
            .put("sourceFilBridgeMm",num(sourceBridge))
            .put("precalBridgeRawMm",num(prior.bridgeGapMm3250))
            .put("precalBridgeCorrectedMm",correctedBridge3250?.let(::num)?:JSONObject.NULL)
            .put("precalBridgeDisplayedMm",num(displayBridge3250))
            .put("precalBridgeCorrectionApplied",correctedBridge3250!=null)
            .put("precalNasalCorrectionStatus",nasalThickness3250?.status3250 ?: "SOURCE_UNAVAILABLE")
            .put("precalNasalSymmetryAssumed",displayBridgeSource3250=="PRECAL_NASAL_SYMMETRY_ESTIMATE_ONE_SIDE")
            .put("precalNasalMeasuredSide",when(nasalThickness3250?.status3250) {
                "ESTIMATED_SYMMETRIC_FROM_LEFT_ONLY" -> "LEFT_ONLY"
                "ESTIMATED_SYMMETRIC_FROM_RIGHT_ONLY" -> "RIGHT_ONLY"
                "ESTIMATED_HALF_VISIBLE_NASAL_WALL_BILATERAL" -> "BOTH"
                else -> "NONE"
            })
            .put("precalNasalLeftThicknessMm",nasalThickness3250?.left3250?.thicknessMm3250?.let(::num)?:JSONObject.NULL)
            .put("precalNasalRightThicknessMm",nasalThickness3250?.right3250?.thicknessMm3250?.let(::num)?:JSONObject.NULL)
            .put("precalNasalLeftSupportRows",nasalThickness3250?.left3250?.supportRows3250 ?: 0)
            .put("precalNasalRightSupportRows",nasalThickness3250?.right3250?.supportRows3250 ?: 0)
            .put("precalNasalLeftTestedRows",nasalThickness3250?.left3250?.testedRows3250 ?: 0)
            .put("precalNasalRightTestedRows",nasalThickness3250?.right3250?.testedRows3250 ?: 0)
            .put("precalNasalLeftInnerOffsetMm",nasalThickness3250?.left3250?.innerOffsetMm3250?.let(::num)?:JSONObject.NULL)
            .put("precalNasalRightInnerOffsetMm",nasalThickness3250?.right3250?.innerOffsetMm3250?.let(::num)?:JSONObject.NULL)
            .put("precalNasalLeftOuterOffsetMm",nasalThickness3250?.left3250?.outerOffsetMm3250?.let(::num)?:JSONObject.NULL)
            .put("precalNasalRightOuterOffsetMm",nasalThickness3250?.right3250?.outerOffsetMm3250?.let(::num)?:JSONObject.NULL)
            .put("precalNasalLeftReason",nasalThickness3250?.left3250?.reason3250 ?: "SOURCE_UNAVAILABLE")
            .put("precalNasalRightReason",nasalThickness3250?.right3250?.reason3250 ?: "SOURCE_UNAVAILABLE")
            .put("precalNasalCorrectionMm",nasalThickness3250?.correctionMm3250?.let(::num)?:JSONObject.NULL)
            .put("precalNasalHalfWallFraction",PrecalNasalThickness3250.GROOVE_FRACTION3250.toDouble())
            .put("bridgeDisplayedSource",displayBridgeSource3250)
            .put("precalNasalHypothesisClinicalValidation",false)
            .put("bridgeObservedSourceLeftRoi",xy(observedLeft))
            .put("bridgeObservedSourceRightRoi",xy(observedRight))
            .put("sourceObservedBridgeMm",num(sourceObservedBridge))
            .put("precalObservedBridgeSourceLeft",xy(leftNasal)).put("precalObservedBridgeSourceRight",xy(rightNasal))
            .put("dnpOdMm",num(metrics.dnpOdMm)).put("dnpOiMm",num(metrics.dnpOiMm))
            .put("heightOdMm",num(metrics.heightOdMm)).put("heightOiMm",num(metrics.heightOiMm))
            .put("candidateMetrics",candidateMetrics)
            .put("metricCoordinates","DNP_HEIGHT_FROM_FINAL_RGB_POSE__BRIDGE_FROM_ORIGINAL_PRECAL_WITH_OPTIONAL_NASAL_WALL_ESTIMATE")
            .put("diagnosticImageLayout","SEPARATE_FILES").put("combinedMatchImageSaved",false)
            .put("diagnosticImageSuffixes",JSONArray(listOf("RGB_BINARY","RGB_BINARY_FIL_BAND_3MM","FIL_RGB_ANISO_DYNAMIC")))
            .put("maskStageImageHeaderPx",0)
            .put("roiImageHeaderPx",64).put("resultAnnotatedSuffix","FIL_RGB_ANISO_DYNAMIC")
            .put("clinicalValidation",false).put("oldPathsExecuted",false).put("tinyExecuted",false)
            .put("elapsedMs",SystemClock.elapsedRealtime()-start)
        PrecalRigidRadialAudit3250.saveJson(ctx,"${prefix}_AUDIT.json",audit.toString(2))
        Log.i(TAG,"phase=RESULT accepted=$metricAccepted reason=$finalReason elapsedMs=${SystemClock.elapsedRealtime()-start} annotated=$annotated")
        return Result3250(metrics,resultCrop?:annotated,metricAccepted,finalReason,manualSnapshot,
            vertex.odMm3250,vertex.oiMm3250)
    }

    private fun template3250(ctx:Context,prior:PrecalFrontalPrior3250,fil:FilContourBuilder3250.ContourMm3250):Template3250 {
        val leftObserved=prior.radialLeft3250.filterNotNull().filter {it.x3250.isFinite()&&it.y3250.isFinite()}
        val rightObserved=prior.radialRight3250.filterNotNull().filter {it.x3250.isFinite()&&it.y3250.isFinite()}
        require(leftObserved.size>=80&&rightObserved.size>=80) { "WORKMATCH_NO_OBSERVED_PRECAL_BRIDGE_CONTACTS" }
        val a=leftObserved.maxByOrNull {it.x3250}!!;val b=rightObserved.minByOrNull {it.x3250}!!
        val bridgeLeft=PointF(a.x3250,a.y3250);val bridgeRight=PointF(b.x3250,b.y3250)
        val observedGap=(bridgeRight.x-bridgeLeft.x)/prior.pxPerMm3250
        require(observedGap>0f&&abs(observedGap-prior.bridgeGapMm3250)<=.05f) { "WORKMATCH_PRECAL_BRIDGE_COORDINATES" }
        val uri=requireNotNull(prior.fitBinaryUri3250) { "WORKMATCH_NO_OBSERVED_PRECAL_MASK" }
        val bitmap=ctx.contentResolver.openInputStream(Uri.parse(uri)).use { input->
            requireNotNull(BitmapFactory.decodeStream(requireNotNull(input))) }
        require(bitmap.width==prior.width3250&&bitmap.height==prior.height3250) { "WORKMATCH_PRECAL_COORDINATES" }
        val tw=prior.template3250.maxOf {it.x3250}-prior.template3250.minOf {it.x3250}
        val th=prior.template3250.maxOf {it.y3250}-prior.template3250.minOf {it.y3250}
        require(tw>0&&th>0)
        val cx=((prior.template3250.maxOf {it.x3250}+prior.template3250.minOf {it.x3250})/2f)
        val cy=((prior.template3250.maxOf {it.y3250}+prior.template3250.minOf {it.y3250})/2f)
        val rx=(fil.hboxFromPts*prior.pxPerMm3250/tw).toFloat()
        val ry=(fil.vboxFromPts*prior.pxPerMm3250/th).toFloat()
        require(rx.isFinite()&&ry.isFinite()&&rx>0&&ry>0)
        val placements=listOf(prior.left3250,prior.right3250)
        val centers=placements.map {PointF(it.center3250.x3250,it.center3250.y3250)}
        val fils=placements.map {fit->
            val co=cos(fit.angleRad3250);val si=sin(fit.angleRad3250)
            prior.template3250.map {p->
                val x=(p.x3250-cx)*rx*(if(fit.mirrored3250)-1f else 1f);val y=(p.y3250-cy)*ry
                PointF(fit.center3250.x3250+co*x-si*y,fit.center3250.y3250+si*x+co*y)
            }
        }
        val nasalLo=bridgeLeft.x;val nasalHi=bridgeRight.x
        val groups=Array(16){ArrayList<PointF>()}
        var minX=Float.POSITIVE_INFINITY;var maxX=Float.NEGATIVE_INFINITY
        var minY=Float.POSITIVE_INFINITY;var maxY=Float.NEGATIVE_INFINITY
        val row=IntArray(bitmap.width)
        try {
            for(y in 0 until bitmap.height) {
                bitmap.getPixels(row,0,row.size,0,y,row.size,1)
                for(x in row.indices)if(Color.red(row[x])>127) {
                    minX=min(minX,x.toFloat());maxX=max(maxX,x.toFloat());minY=min(minY,y.toFloat());maxY=max(maxY,y.toFloat())
                    // Hold bridge-body pixels out of the pose objective. Its known
                    // value is checked against observed nasal contacts after fitting.
                    if(x.toFloat() in nasalLo..nasalHi)continue
                    val index=if(hypot(x-centers[0].x,y-centers[0].y)<hypot(x-centers[1].x,y-centers[1].y))0 else 1
                    val angle=atan2(y-centers[index].y,x-centers[index].x)
                    val sector=(((angle+PI)/(2*PI)*8).toInt()).coerceIn(0,7)
                    groups[index*8+sector].add(PointF(x.toFloat(),y.toFloat()))
                }
            }
        } finally { bitmap.recycle() }
        require(minX.isFinite()&&maxX>minX&&maxY>minY) { "WORKMATCH_EMPTY_PRECAL_MASK" }
        val samples=ArrayList<WorkMaskPrecalGeometry3250.Sample3250>()
        for(g in groups.indices) {
            val points=groups[g];val count=min(64,points.size)
            for(i in 0 until count)samples.add(WorkMaskPrecalGeometry3250.Sample3250(points[i*points.size/count],g))
        }
        return Template3250(samples,fils,centers,rx,ry,bridgeLeft,bridgeRight)
    }

    /** Minimal final diagnostics: exactly the three agreed RGB/FIL captures. */
    private fun draw3250(ctx:Context,rgbRoi:Bitmap,e:WorkMaskRgbEvidence3250.Evidence3250,
        template:Template3250,pose:WorkMaskPrecalGeometry3250.Pose3250,
        rawPose3250:WorkMaskPrecalGeometry3250.Pose3250,
        factorX3250:Float,factorY3250:Float,anisoAppliedForDraw3250:Boolean,
        fils:List<List<PointF>>,
        prior:PrecalFrontalPrior3250,odIndex:Int,pm:DnpFacePipeline3250.PupilsMidPack3250,
        irisChecks:List<IrisCheck3250>,
        bridgeA:PointF?,bridgeB:PointF?,prefix:String,accepted:Boolean,reason:String,
        fit:WorkMaskPrecalGeometry3250.Fit3250,bridge:Float,reference:Float,
        candidateNumbers:DoubleArray):String {
        val w=e.roi3250.width();val h=e.roi3250.height()
        val pixels3250=IntArray(w*h) { if(e.edges3250[it].toInt()!=0)Color.WHITE else Color.BLACK }
        val binary3250=Bitmap.createBitmap(pixels3250,w,h,Bitmap.Config.ARGB_8888)
        try {
            // Deliberately retain both named binary observations for per-capture
            // comparison, even when they coincide pixel for pixel.
            saveImage3250(ctx,binary3250,"${prefix}_RGB_BINARY.png")
            saveImage3250(ctx,binary3250,"${prefix}_RGB_BINARY_FIL_BAND_3MM.png")
            val header3250=64
            val drawn3250=Bitmap.createBitmap(w,h+header3250,Bitmap.Config.ARGB_8888)
            try {
                val c3250=Canvas(drawn3250)
                c3250.drawColor(Color.BLACK)
                c3250.drawBitmap(binary3250,0f,header3250.toFloat(),null)
                val p3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {textSize=16f;color=Color.WHITE}
                c3250.drawText("FIL RGB before/after | DYNAMIC X/Y",8f,18f,p3250)
                c3250.drawText("Orange=original | Yellow=active | White=RGB binary",8f,37f,p3250)
                c3250.drawText("X=${"%.4f".format(java.util.Locale.US,factorX3250)} "+
                    "Y=${"%.4f".format(java.util.Locale.US,factorY3250)} "+
                    "applied=$anisoAppliedForDraw3250",8f,56f,p3250)
                p3250.style=Paint.Style.STROKE
                fun drawFil3250(poly3250:List<PointF>) {
                    if(poly3250.size<3)return
                    val path3250=Path().apply {
                        moveTo(poly3250[0].x,poly3250[0].y+header3250)
                        for(i3250 in 1 until poly3250.size)
                            lineTo(poly3250[i3250].x,poly3250[i3250].y+header3250)
                        close()
                    }
                    c3250.drawPath(path3250,p3250)
                }
                p3250.color=Color.rgb(150,95,10);p3250.strokeWidth=1f
                template.fils.forEach { src3250 -> drawFil3250(src3250.map(rawPose3250::map)) }
                p3250.color=Color.YELLOW;p3250.strokeWidth=2f
                fils.forEach(::drawFil3250)
                p3250.style=Paint.Style.FILL;p3250.color=Color.WHITE
                c3250.drawText("Active px/mm X=${"%.3f".format(java.util.Locale.US,prior.pxPerMm3250*pose.sx)} "+
                    "Y=${"%.3f".format(java.util.Locale.US,prior.pxPerMm3250*pose.sy)}",
                    8f,(header3250+h-16).toFloat(),p3250)
                val uri3250=saveImage3250(ctx,drawn3250,"${prefix}_FIL_RGB_ANISO_DYNAMIC.png")
                Log.i(TAG,"phase=FIL_RGB_ANISO_DYNAMIC_ACTIVE uri=$uri3250 "+
                    "sxBefore=${rawPose3250.sx} syBefore=${rawPose3250.sy} "+
                    "sxActive=${pose.sx} syActive=${pose.sy} "+
                    "sourceAnchorSame=true affectsMetrics=true v8v9v10Executed=false "+
                    "diagnosticImagesOnly=3")
                return uri3250.toString()
            } finally {drawn3250.recycle()}
        } finally {binary3250.recycle()}
    }

    private fun saveImage3250(ctx:Context,bmp:Bitmap,name:String):Uri {
        val resolver=ctx.contentResolver
        val values=ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,name);put(MediaStore.Images.Media.MIME_TYPE,"image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/medirDNP");put(MediaStore.Images.Media.IS_PENDING,1)
        }
        val uri=checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use {check(bmp.compress(Bitmap.CompressFormat.PNG,100,it))}
            resolver.update(uri,ContentValues().apply {put(MediaStore.Images.Media.IS_PENDING,0)},null,null)
            return uri
        } catch(t:Throwable) {resolver.delete(uri,null,null);throw t}
    }
}

