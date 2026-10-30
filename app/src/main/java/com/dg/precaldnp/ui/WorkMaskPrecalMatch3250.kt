package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/** Active experimental FACE path. WorkMask -> observed RGB -> common Precal pose
 * -> inverse-coordinate measurements. No radial variants, guessed metric output
 * or ONNX worker are called here. The bridge is an observed consistency check. */
internal object WorkMaskPrecalMatch3250 {
    private const val TAG="WORKMATCH3250"
    data class Result3250(val metrics3250:DnpMetrics3250,val annotated3250:String,
        val accepted3250:Boolean,val reason3250:String)
    private data class Template3250(val samples:List<WorkMaskPrecalGeometry3250.Sample3250>,
        val bounds:FloatArray,val fils:List<List<PointF>>,val centers:List<PointF>,
        val correctionX:Float,val correctionY:Float,val bridgeLeft:PointF,val bridgeRight:PointF)

    fun run3250(ctx:Context,photo:Bitmap,pm:DnpFacePipeline3250.PupilsMidPack3250,
        iris:DnpFacePipeline3250.IrisPack3250,prior:PrecalFrontalPrior3250,
        fil:FilContourBuilder3250.ContourMm3250):Result3250 {
        val start=SystemClock.elapsedRealtime();val stamp=System.currentTimeMillis()
        val prefix="WORKMATCH_$stamp"
        require(pm.odOkReal||pm.oiOkReal) { "WORKMATCH_NO_REAL_PUPIL" }
        require(prior.pxPerMm3250.isFinite()&&prior.pxPerMm3250>0&&prior.template3250.size>=32)
        require(prior.bridgeGapMm3250.isFinite()&&prior.bridgeGapMm3250>0) { "WORKMATCH_NO_PRECAL_BRIDGE_REFERENCE" }
        val brow=listOfNotNull(iris.browLeftBottomYpx,iris.browRightBottomYpx).filter {it.isFinite()}.minOrNull()
        val work=OpenCvWorkMaskAudit3250.build3250(photo,pm.pupilOdForRoi,pm.pupilOiForRoi,brow)
        Log.i(TAG,"phase=WORKMASK elapsedMs=${work.elapsedMs3250} roi=${work.roi3250}")
        val rgbStart=SystemClock.elapsedRealtime()
        val evidence=WorkMaskRgbEvidence3250.build3250(ctx,photo,work,
            iris.eyePolysFineGlobal3250,iris.browPolysFineGlobal3250)
        Log.i(TAG,"phase=RGB elapsedMs=${SystemClock.elapsedRealtime()-rgbStart} edges=${evidence.edgeCount3250}")
        val template=template3250(ctx,prior,fil)
        val visualPupils=listOf(pm.pupilOdForRoi,pm.pupilOiForRoi).sortedBy {it.x}
        val roll=Math.toDegrees(atan2((visualPupils[1].y-visualPupils[0].y).toDouble(),
            (visualPupils[1].x-visualPupils[0].x).toDouble())).toFloat()
        val fitStart=SystemClock.elapsedRealtime()
        val fit=WorkMaskPrecalGeometry3250.fit3250(evidence,template.samples,template.bounds,prior.pxPerMm3250,roll)
        val pose=fit.pose;val ppm=prior.pxPerMm3250
        val mapped=template.fils.map {poly->poly.map(pose::map)}
        val r=evidence.roi3250
        fun local(p:PointF)=PointF(p.x-r.left,p.y-r.top)
        fun source(p:PointF)=pose.inverse(local(p))
        fun num(v:Float):Any=if(v.isFinite())v.toDouble() else JSONObject.NULL
        fun num(v:Double):Any=if(v.isFinite())v else JSONObject.NULL
        fun xy(p:PointF?)=if(p==null)JSONObject.NULL else JSONArray(listOf(num(p.x),num(p.y)))
        val sourceLeft=if(template.centers[0].x<template.centers[1].x)0 else 1
        val sourceRight=1-sourceLeft
        // Use the same observed INNER contacts that defined Precal's boxing
        // reference. FIL extrema are a different observation and stay diagnostic.
        val leftNasal=template.bridgeLeft
        val rightNasal=template.bridgeRight
        val radius=max(2f,.8f*ppm*max(pose.sx,pose.sy))
        val observedLeft=WorkMaskPrecalGeometry3250.observed3250(pose.map(leftNasal),evidence,radius)
        val observedRight=WorkMaskPrecalGeometry3250.observed3250(pose.map(rightNasal),evidence,radius)
        val bridge=if(observedLeft!=null&&observedRight!=null)
            abs(pose.inverse(observedRight).x-pose.inverse(observedLeft).x)/ppm else Float.NaN
        val sourceBridge=abs(template.fils[sourceRight].minOf {it.x}-template.fils[sourceLeft].maxOf {it.x})/ppm
        val sourceObservedBridge=abs(rightNasal.x-leftNasal.x)/ppm
        val bridgeDelta=bridge-prior.bridgeGapMm3250
        val bridgeTolerance=max(.5f,prior.bridgeGapMm3250*.05f)
        val bridgeOk=bridge.isFinite()&&abs(bridgeDelta)<=bridgeTolerance
        val accepted=fit.accepted&&bridgeOk
        val reason=when { !fit.accepted->fit.reason;!bridge.isFinite()->"RGB_BRIDGE_CONTACTS_MISSING"
            !bridgeOk->"RGB_BRIDGE_REFERENCE_MISMATCH";else->"MATCHED_EXPERIMENTAL" }
        val odSourceIndex=if(abs(pose.map(template.centers[0]).x-local(pm.pupilOdForRoi).x)<
            abs(pose.map(template.centers[1]).x-local(pm.pupilOdForRoi).x))0 else 1
        val oiSourceIndex=1-odSourceIndex
        data class Eye(val real:Boolean,val inside:Boolean,val dnp:Double,val height:Double,val pn:Double,val diameter:Double)
        val midA=source(pm.midline3250.a);val midB=source(pm.midline3250.b)
        fun eye(pupil:PointF,real:Boolean,index:Int):Eye {
            if(!real)return Eye(false,false,Double.NaN,Double.NaN,Double.NaN,Double.NaN)
            val p=source(pupil);val poly=template.fils[index]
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
        val pxmmX=(ppm*pose.sx).toDouble()
        val metricStatus=if(metricAccepted)"MATCHED_EXPERIMENTAL" else "UNAVAILABLE"
        val metrics=DnpMetrics3250(mode3250=mode,pupilSrc=pm.pupilPick.src,pxPerMmFaceD=Double.NaN,
            pxPerMmOd3250=if(od.real)metric(pxmmX)else Double.NaN,
            pxPerMmOi3250=if(oi.real)metric(pxmmX)else Double.NaN,
            dnpOdMm=metric(od.dnp),dnpOiMm=metric(oi.dnp),
            dnpTotalMm=metric(if(od.real&&oi.real)od.dnp+oi.dnp else Double.NaN),
            npdMm=metric(if(mode=="MONO_OD")od.dnp else if(mode=="MONO_OI")oi.dnp else Double.NaN),
            bridgeMm=metric(bridge.toDouble()),bridgeOmaMm=metric(bridge.toDouble()),
            bridgePupilLineMm=Double.NaN,bridgeDnpMm=Double.NaN,
            pnOdMm=metric(od.pn),pnOiMm=metric(oi.pn),heightOdMm=metric(od.height),heightOiMm=metric(oi.height),
            diamUtilOdMm=metric(od.diameter),diamUtilOiMm=metric(oi.diameter),
            bridgeRawMm3250=metric(bridge.toDouble()),bridgeSource3250="WORKMATCH_RGB_BOXING_CONTACTS",
            metricStatusOd3250=if(od.real)metricStatus else "UNAVAILABLE",
            metricStatusOi3250=if(oi.real)metricStatus else "UNAVAILABLE",
            metricSourceOd3250="WORKMASK_RGB_PRECAL_INVERSE",metricSourceOi3250="WORKMASK_RGB_PRECAL_INVERSE",
            metricReasonOd3250=finalReason,metricReasonOi3250=finalReason)
        Log.i(TAG,"phase=MATCH elapsedMs=${SystemClock.elapsedRealtime()-fitStart} accepted=$metricAccepted reason=$finalReason " +
            "objective=PRECAL_TO_RGB_PARTIAL_SUPPORT maskContourUsed=false " +
            "support=${fit.coincidenceScore} matches=${fit.matchedCount}/${fit.sampleCount} " +
            "coverage=${fit.coverage} sectors=${fit.supportedSectors} matchedErrorMm=${fit.meanErrorMm} " +
            "sx=${pose.sx} sy=${pose.sy} rot=${pose.degrees} anisotropic=${fit.anisotropic} mirror=${pose.mirror} " +
            "bridgePrecalMm=${prior.bridgeGapMm3250} bridgeRgbMm=$bridge deltaMm=$bridgeDelta " +
            "sourceFilBridgeMm=$sourceBridge bridgeUsedForCalibration=false")
        val annotated=draw3250(ctx,photo,evidence,template.samples,pose,mapped,pm,
            observedLeft,observedRight,prefix,metricAccepted,finalReason,fit,bridge,prior.bridgeGapMm3250)
        val audit=JSONObject().put("status",if(metricAccepted)"MATCHED_EXPERIMENTAL"else"REJECTED")
            .put("reason",finalReason).put("source","WORKMASK_RGB_PRECAL")
            .put("roiXYWH",JSONArray(listOf(r.left,r.top,r.width(),r.height())))
            .put("precalSourceUri",prior.fitBinaryUri3250).put("precalPxPerMm",num(ppm))
            .put("sourceToRoiAffine2x3",JSONArray(pose.matrix())).put("inverseUsedForMetrics",true)
            .put("scaleX",num(pose.sx)).put("scaleY",num(pose.sy)).put("rotationDeg",num(pose.degrees))
            .put("anisotropicSelected",fit.anisotropic).put("globalMirror",pose.mirror)
            .put("filCorrectionXAppliedOnce",num(template.correctionX)).put("filCorrectionYAppliedOnce",num(template.correctionY))
            .put("matchObjective","PRECAL_TO_RGB_PARTIAL_SUPPORT").put("workMaskRole","SEARCH_GATE_ONLY")
            .put("maskIoUUsed",false).put("maskContourUsed",false).put("workMaskHeightUsedForScale",false)
            .put("rgbCoincidenceScore",num(fit.coincidenceScore)).put("isotropicCoincidenceScore",num(fit.isotropicScore))
            .put("anisotropicCoincidenceScore",num(fit.anisotropicScore)).put("matchRadiusPx",num(fit.matchRadiusPx))
            .put("matchedPrecalSamples",fit.matchedCount).put("totalPrecalSamples",fit.sampleCount)
            .put("matchedPrecalSampleIndices",JSONArray(fit.matchedSamples.indices.filter {fit.matchedSamples[it]}))
            .put("rgbCoverage",num(fit.coverage)).put("rgbSectorCoverage",JSONArray(fit.sectors))
            .put("supportedSectorsPerEye",JSONArray(fit.supportedSectors)).put("matchedMeanErrorMm",num(fit.meanErrorMm))
            .put("rgbThreshold",num(evidence.threshold3250)).put("rgbEdgePixels",evidence.edgeCount3250)
            .put("bridgeReferenceMm",num(prior.bridgeGapMm3250)).put("bridgeObservedMm",num(bridge))
            .put("bridgeDeltaMm",num(bridgeDelta)).put("bridgeToleranceMm",num(bridgeTolerance))
            .put("bridgeCalibrationUsed",false).put("bridgeDefinition","BOXING_NASAL_EXTREMA_RGB")
            .put("sourceFilBridgeMm",num(sourceBridge)).put("bridgeObservedSourceLeftRoi",xy(observedLeft))
            .put("bridgeObservedSourceRightRoi",xy(observedRight))
            .put("sourceObservedBridgeMm",num(sourceObservedBridge))
            .put("precalObservedBridgeSourceLeft",xy(leftNasal)).put("precalObservedBridgeSourceRight",xy(rightNasal))
            .put("dnpOdMm",num(metrics.dnpOdMm)).put("dnpOiMm",num(metrics.dnpOiMm))
            .put("heightOdMm",num(metrics.heightOdMm)).put("heightOiMm",num(metrics.heightOiMm))
            .put("metricCoordinates","PRECAL_REFERENCE_PLANE_AFTER_INVERSE_IMAGE_AFFINE")
            .put("clinicalValidation",false).put("oldPathsExecuted",false).put("tinyExecuted",false)
            .put("elapsedMs",SystemClock.elapsedRealtime()-start)
        PrecalRigidRadialAudit3250.saveJson(ctx,"${prefix}_AUDIT.json",audit.toString(2))
        Log.i(TAG,"phase=RESULT accepted=$metricAccepted reason=$finalReason elapsedMs=${SystemClock.elapsedRealtime()-start} annotated=$annotated")
        return Result3250(metrics,annotated,metricAccepted,finalReason)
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
        return Template3250(samples,floatArrayOf(minX,minY,maxX,maxY),fils,centers,rx,ry,bridgeLeft,bridgeRight)
    }

    private fun draw3250(ctx:Context,photo:Bitmap,e:WorkMaskRgbEvidence3250.Evidence3250,
        samples:List<WorkMaskPrecalGeometry3250.Sample3250>,pose:WorkMaskPrecalGeometry3250.Pose3250,
        fils:List<List<PointF>>,pm:DnpFacePipeline3250.PupilsMidPack3250,
        bridgeA:PointF?,bridgeB:PointF?,prefix:String,accepted:Boolean,reason:String,
        fit:WorkMaskPrecalGeometry3250.Fit3250,bridge:Float,reference:Float):String {
        val r=e.roi3250;val w=r.width();val h=r.height()
        val input=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);val row=IntArray(w)
        try {
            for(y in 0 until h) {
                photo.getPixels(row,0,w,r.left,r.top+y,w,1)
                for(x in 0 until w)if(e.mask3250[y*w+x].toInt()==0)row[x]=Color.BLACK
                input.setPixels(row,0,w,0,y,w,1)
            }
            saveImage3250(ctx,input,"${prefix}_INPUT_RGB.png")
        } finally { input.recycle() }
        val panel=Bitmap.createBitmap(w,h+64,Bitmap.Config.ARGB_8888)
        try {
            val canvas=Canvas(panel);canvas.drawColor(Color.BLACK)
            val crop=Bitmap.createBitmap(photo,r.left,r.top,w,h)
            try { canvas.drawBitmap(crop,0f,64f,null) } finally { if(crop!==photo)crop.recycle() }
            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {strokeWidth=1.5f;style=Paint.Style.STROKE;color=Color.MAGENTA}
            for((index,s) in samples.withIndex()) {
                paint.color=if(fit.matchedSamples[index])Color.MAGENTA else Color.GRAY
                val p=pose.map(s.p);canvas.drawPoint(p.x,p.y+64,paint)
            }
            paint.color=if(accepted)Color.GREEN else Color.YELLOW;paint.strokeWidth=2f
            for(poly in fils)for(i in poly.indices) {
                val a=poly[i];val b=poly[(i+1)%poly.size]
                canvas.drawLine(a.x,a.y+64,b.x,b.y+64,paint)
            }
            paint.color=Color.CYAN
            for((p,real) in listOf(pm.pupilOdDet to pm.odOkReal,pm.pupilOiDet to pm.oiOkReal))if(real)
                canvas.drawCircle(p.x-r.left,p.y-r.top+64,4f,paint)
            paint.color=Color.rgb(255,150,0)
            for(p in listOfNotNull(bridgeA,bridgeB))canvas.drawCircle(p.x,p.y+64,4f,paint)
            paint.style=Paint.Style.FILL;paint.color=Color.WHITE;paint.textSize=16f
            canvas.drawText("WORKMATCH ${if(accepted)"MATCHED"else"REJECTED"} $reason",8f,19f,paint)
            canvas.drawText("RGB matches=${fit.matchedCount}/${fit.sampleCount} X=${"%.3f".format(pose.sx)} Y=${"%.3f".format(pose.sy)}",8f,38f,paint)
            canvas.drawText("Bridge RGB=${"%.2f".format(bridge)}mm Precal=${"%.2f".format(reference)}mm | EXPERIMENTAL",8f,57f,paint)
            return saveImage3250(ctx,panel,"${prefix}_MATCH.png").toString()
        } finally {panel.recycle()}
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
