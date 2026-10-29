package com.dg.precaldnp.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.util.Log

/**
 * Three distinct states for the Precal front: observed material, known FIL
 * holes, and unknown background. The RGB projected version is read-only.
 *
 * NO closed outer contour is fabricated. Existing FIT evidence is the only
 * observed material; close a very small raster gap in its own mask for display.
 * Holes are geometrically filled from the Z-compensated FIL and win over all
 * material. Do not feed these pixels into V9/V10, radial poses or measurements.
 */
object PrecalFrontHoleMaskAudit3250 {
    private const val TAG="PRECAL_FRONT_HOLES3250"
    private const val UNKNOWN=0
    private const val OBSERVED=1
    private const val HOLE=2

    /**
     * Controlled read-only comparison on one RGB evidence field.
     * Model A: scale sweep with fixed pose.
     * Model B: rigid rotation/translation with physical scale fixed.
     * Model C: one shared scale + rigid pose.
     * Model D: diagnostic global perspective (vertical projective term).
     * No per-eye transforms, no change to FIL/OMA/Z or official measurements.
     */
    fun auditFaceScale3250(
        ctx:Context,captureId:String,od:List<PointF>,oi:List<PointF>,
        observedRgb:ByteArray,veto:ByteArray?,w:Int,h:Int,
        pivot:PointF,project:(Float,Float)->PointF,
        referencePxmm:Float,
        photoRgb:Bitmap?=null,
        depth:com.dg.precaldnp.vision.FaceDepthAudit3250?=null
    ) {
        if(w<12||h<12||observedRgb.size!=w*h||
            (veto!=null&&veto.size!=w*h)||od.size<16||oi.size<16)return
        val samples=listOf(od,oi).map { poly ->
            poly.indices.step(8).map { i->project(poly[i].x,poly[i].y) }
        }
        // Fixed evidence and fixed sample set for ALL hypotheses.
        // Compute a truncated chamfer distance field once, not for each candidate.
        val radius=7
        val field=FloatArray(w*h){radius.toFloat()}
        for(y in 0 until h)for(x in 0 until w){
            val i=y*w+x
            if(observedRgb[i].toInt()!=0&&(veto==null||veto[i].toInt()==0))
                field[i]=0f
        }
        for(y in 0 until h)for(x in 0 until w){
            val i=y*w+x;var d=field[i]
            if(x>0)d=kotlin.math.min(d,field[i-1]+1f)
            if(y>0){
                d=kotlin.math.min(d,field[i-w]+1f)
                if(x>0)d=kotlin.math.min(d,field[i-w-1]+1.4142135f)
                if(x<w-1)d=kotlin.math.min(d,field[i-w+1]+1.4142135f)
            }
            field[i]=d
        }
        for(y in h-1 downTo 0)for(x in w-1 downTo 0){
            val i=y*w+x;var d=field[i]
            if(x<w-1)d=kotlin.math.min(d,field[i+1]+1f)
            if(y<h-1){
                d=kotlin.math.min(d,field[i+w]+1f)
                if(x>0)d=kotlin.math.min(d,field[i+w-1]+1.4142135f)
                if(x<w-1)d=kotlin.math.min(d,field[i+w+1]+1.4142135f)
            }
            field[i]=d
        }
        val centersY=samples.map { it.map { p->p.y }.average().toFloat() }
        data class Candidate(val mode:String,val scale:Float,val deg:Float,
            val tx:Float,val ty:Float,val perspective:Float=0f,
            val yawPerspective:Float=0f,
            val rampX:Float=0f)
        data class Score(val c:Candidate,val error:Float,val worst:Float,
            val count:IntArray,val sum:FloatArray,val hits:IntArray) {
            val minimumCoverage:Float get()=(0..3).minOf {
                if(count[it]==0)0f else hits[it].toFloat()/count[it]
            }
        }
        val allPoints=samples.sumOf{it.size}
        val halfHeight3250=(samples.flatten().maxOf{it.y}-samples.flatten().minOf{it.y}).coerceAtLeast(1f)*.5f
        fun evaluate(c:Candidate):Score{
            val sums=FloatArray(4);val hits=IntArray(4);val counts=IntArray(4)
            val a=Math.toRadians(c.deg.toDouble())
            val ca=kotlin.math.cos(a).toFloat();val sa=kotlin.math.sin(a).toFloat()
            for(eye in 0..1)for(p in samples[eye]){
                val dx=p.x-pivot.x;val dy=p.y-pivot.y
                val denom=1f+c.perspective*dy+c.yawPerspective*dx
                if(denom<=0.5f)continue
                val x=pivot.x+c.tx+c.scale*(dx*ca-dy*sa)/denom*
                    (1f+c.rampX*(dy/halfHeight3250).coerceIn(-1f,1f))
                val y=pivot.y+c.ty+c.scale*(dx*sa+dy*ca)/denom
                val idx=eye*2+if(p.y<centersY[eye])0 else 1
                val d=if(x>=0f&&x<w.toFloat()&&y>=0f&&y<h.toFloat())
                    field[y.toInt()*w+x.toInt()] else radius.toFloat()
                counts[idx]++;sums[idx]+=d
                if(d<=2f)hits[idx]++
            }
            val avg=sums.sum()/allPoints.coerceAtLeast(1)
            val worst=(0..3).maxOf { if(counts[it]==0)radius.toFloat() else sums[it]/counts[it] }
            return Score(c,avg,worst,counts,sums,hits)
        }
        fun better(a:Score,b:Score):Boolean{
            if(a.worst+0.03f<b.worst)return true
            if(b.worst+0.03f<a.worst)return false
            return a.error<b.error
        }
        val baseline=evaluate(Candidate("BASE",1f,0f,0f,0f))
        var bestScale=baseline
        for(step in 0..20){
            val c=Candidate("SCALE",0.90f+step*.01f,0f,0f,0f)
            val r=evaluate(c)
            if(better(r,bestScale))bestScale=r
            Log.i("PRECAL_FACE_SCALE_SWEEP3250",
                "capture=$captureId scale=${c.scale} error=${r.error} worst=${r.worst} "+
                "minCoverage=${r.minimumCoverage} applied=false")
        }
        // Coarse-to-fine rigid search: shared transform, no independent eye pose.
        fun search(mode:String,base:Score,allowScale:Boolean,allowPerspective:Boolean):Score{
            var best=base
            val scales=if(allowScale)listOf(.94f,.97f,1f,1.03f,1.06f) else listOf(1f)
            for(scale in scales)for(deg in -6..6 step 2)
                for(tx in -12..12 step 4)for(ty in -12..12 step 4){
                    val r=evaluate(Candidate(mode,scale,deg.toFloat(),tx.toFloat(),ty.toFloat()))
                    if(better(r,best))best=r
                }
            val coarse=best.c
            for(si in -2..2)for(ri in -2..2)for(tx in -2..2)for(ty in -2..2){
                val sc=if(allowScale)(coarse.scale+si*.005f).coerceIn(.9f,1.1f) else 1f
                val r=evaluate(Candidate(mode,sc,coarse.deg+ri*.5f,
                    coarse.tx+tx,coarse.ty+ty))
                if(better(r,best))best=r
            }
            if(allowPerspective){
                val seed=best.c
                // Global perspective, not an independent per-eye shear.
                // k is inverse pixels; only a bounded diagnostic comparison.
                for(k in -4..4) {
                    val r=evaluate(seed.copy(mode=mode,perspective=k*.0001f))
                    if(better(r,best))best=r
                }
            }
            return best
        }
        val rigid=search("RIGID",baseline,false,false)
        val joint=search("SCALE_RIGID",bestScale,true,false)
        val perspective=search("PERSPECTIVE_DIAGNOSTIC",joint,true,true)
        // One projective plane, not two independent eye sizes.
        var bestYaw=joint
        for(k in -8..8){
            val candidate=evaluate(joint.c.copy(
                mode="YAW_GLOBAL_PROJECTIVE",yawPerspective=k*.0001f))
            if(better(candidate,bestYaw))bestYaw=candidate
        }
        // A facial-reference-guided search is a hypothesis, not a calibration.
        // Compare it with the unconstrained global horizontal perspective.
        val faceYawAvailable=depth?.matrixPoseValid3250==true &&
            depth.matrixYawDeg3250.isFinite()
        val faceYawSign=if(faceYawAvailable)
            kotlin.math.sign(depth!!.matrixYawDeg3250) else 0f
        var faceGuided=joint
        if(faceYawAvailable) {
            for(k in 0..8) {
                val candidate=evaluate(joint.c.copy(
                    mode="FACE_YAW_MATRIX_GUIDED",
                    yawPerspective=faceYawSign*k*.0001f))
                if(better(candidate,faceGuided))faceGuided=candidate
            }
        }
        // Matrix-constrained global two-axis perspective: one homography
        // denominator for the complete physical front, including the bridge.
        var faceMatrixPose=joint
        val matrixReady3250=depth?.matrixPoseValid3250==true &&
            depth.matrixYawDeg3250.isFinite() &&
            depth.matrixPitchDeg3250.isFinite()
        if(matrixReady3250) {
            val sx=kotlin.math.sign(depth!!.matrixYawDeg3250)
            val sy=kotlin.math.sign(depth!!.matrixPitchDeg3250)
            for(kx in 0..8)for(ky in 0..4) {
                val r=evaluate(joint.c.copy(mode="FACE_MATRIX_PERSPECTIVE_XY",
                    yawPerspective=sx*kx*.0001f,
                    perspective=sy*ky*.0001f))
                if(better(r,faceMatrixPose))faceMatrixPose=r
            }
        }
        // Experimental single-front ramp in projected X only, common to OD/OI.
        // 5 fixed vertical RGB bands per eye, no individual point corrections.
        // Original FIL remains unchanged; X is modified only in projection.
        val rampCandidates3250=(-12..12).map { k3250 ->
            evaluate(joint.c.copy(mode="BAND_RAMP_X",rampX=k3250*.01f))
        }
        val ramp3250=rampCandidates3250.minWithOrNull(
            compareBy<Score>({it.worst},{it.error})) ?: joint
        // Always draw a NONZERO ramp experiment even if the optimizer prefers zero.
        // This is a projection-only visualization, never a selected measurement pose.
        val rampPreview3250=rampCandidates3250
            .filter { kotlin.math.abs(it.c.rampX)>=0.01f }
            .minWithOrNull(compareBy<Score>({it.worst},{it.error})) ?: ramp3250
        val rampImproves3250=better(ramp3250,joint) &&
            ramp3250.error+0.15f<joint.error &&
            (0..3).all { ramp3250.count[it]>=8 && ramp3250.hits[it]>=3 }
        Log.i("PRECAL_FACE_BAND_RAMP3250",
            "capture=$captureId slopeX=${ramp3250.c.rampX} " +
            "rampErrorPx=${ramp3250.error} rigidErrorPx=${joint.error} " +
            "previewSlopeX=${rampPreview3250.c.rampX} previewErrorPx=${rampPreview3250.error} " +
            "worstSectorPx=${ramp3250.worst} acceptedDiagnostic=$rampImproves3250 " +
            "sameRampBothEyes=true immutableFIL=true applied=false")
        val zDifference=if(depth?.valid3250==true)
            depth.visualRightIrisZ3250-depth.visualLeftIrisZ3250
            else Float.NaN
        Log.i("PRECAL_FACE_3D_EVIDENCE3250",
            "capture=$captureId relativeIrisZVisualRightMinusLeft=$zDifference " +
            "rawZMetric=false yawFromFaceLandmarksAvailable=$faceYawAvailable " +
            "cameraIntrinsicsVerified=false yawProxyDeg=${depth?.yawProxyDeg3250} " +
            "pitchProxyDeg=${depth?.pitchProxyDeg3250} rollDeg=${depth?.rollDeg3250} " +
            "yawGlobalProjectiveK=${bestYaw.c.yawPerspective} " +
            "faceMatrixYawDeg=${depth?.matrixYawDeg3250} " +
            "faceMatrixPitchDeg=${depth?.matrixPitchDeg3250} " +
            "faceMatrixRollDeg=${depth?.matrixRollDeg3250} " +
            "faceMatrixValid=${depth?.matrixPoseValid3250} " +
            "noIndependentEyeScaling=true noVertexMmInference=true")
        fun report(name:String,r:Score){
            Log.i("PRECAL_FACE_MODEL_COMPARE3250",
                "capture=$captureId mode=$name scale=${r.c.scale} "+
                "facePxmm=${referencePxmm*r.c.scale} rotDeg=${r.c.deg} "+
                "tx=${r.c.tx} ty=${r.c.ty} projectiveK=${r.c.perspective} yawProjectiveK=${r.c.yawPerspective} "+
                "meanErrorPx=${r.error} worstSectorErrorPx=${r.worst} "+
                "coverage4=${(0..3).joinToString(","){i->
                    if(r.count[i]==0)"0" else
                        "%.3f".format(java.util.Locale.US,r.hits[i].toFloat()/r.count[i])
                }} bridgeRigid=true applied=false authorized=false")
        }
        report("BASE",baseline);report("SCALE",bestScale)
        report("RIGID",rigid);report("SCALE_RIGID",joint)
        report("PERSPECTIVE_DIAGNOSTIC",perspective)
        report("YAW_GLOBAL_PROJECTIVE",bestYaw)
        if(faceYawAvailable)report("FACE_YAW_MATRIX_GUIDED",faceGuided)
        if(matrixReady3250)report("FACE_MATRIX_PERSPECTIVE_XY",faceMatrixPose)
        report("BAND_RAMP_X",ramp3250)
        // All models in a SINGLE contact sheet over the SAME RGB binary evidence.
        // The outline is the Z-compensated FIL projected from the same source.
        // The multi-panel contact sheet is too small to assess contact on RGB.
        // Keep model scores; retain only the focused two-panel RGB audit.
        if (false) {
        val variants=mutableListOf(
            "INITIAL" to baseline,"SCALE" to bestScale,
            "RIGID" to rigid,"SCALE_RIGID" to joint,
            "PERSPECTIVE_Y" to perspective,
            "PERSPECTIVE_X" to bestYaw)
        if(faceYawAvailable)variants.add("FACE_MATRIX_YAW" to faceGuided)
        if(matrixReady3250)variants.add("FACE_MATRIX_XY" to faceMatrixPose)
        val panelW=420
        val panelH=(h.toFloat()/w*panelW).toInt().coerceIn(230,480)
        val margin=24
        val rows=(variants.size+1)/2
        val output=Bitmap.createBitmap(panelW*2,(panelH+margin)*rows,
            Bitmap.Config.ARGB_8888)
        try {
            val canvas=Canvas(output)
            canvas.drawColor(Color.BLACK)
            val edgePaint=Paint().apply{color=Color.rgb(50,169,191);strokeWidth=1f}
            val rimPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style=Paint.Style.STROKE;strokeWidth=1.5f;color=Color.rgb(123,247,112)
            }
            val labelPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.WHITE;textSize=15f
            }
            variants.forEachIndexed { vi,item ->
                val c=item.second.c
                val ox=(vi%2)*panelW.toFloat()
                val oy=(vi/2)*(panelH+margin).toFloat()+margin
                canvas.save()
                canvas.translate(ox,oy)
                canvas.scale(panelW.toFloat()/w,panelH.toFloat()/h)
                // Sample the fixed evidence once per panel. Not a separate edge detector.
                for(y in 0 until h step 2)for(x in 0 until w step 2){
                    val i=y*w+x
                    if(observedRgb[i].toInt()!=0 &&
                        (veto==null||veto[i].toInt()==0))
                        canvas.drawPoint(x.toFloat(),y.toFloat(),edgePaint)
                }
                val angle=Math.toRadians(c.deg.toDouble())
                val ca=kotlin.math.cos(angle).toFloat()
                val sa=kotlin.math.sin(angle).toFloat()
                for(poly in samples) {
                    val path=Path()
                    poly.forEachIndexed { i,p->
                        val dx=p.x-pivot.x;val dy=p.y-pivot.y
                        val denom=1f+c.perspective*dy+c.yawPerspective*dx
                        if(denom<=.5f)return@forEachIndexed
                        val x=pivot.x+c.tx+c.scale*(dx*ca-dy*sa)/denom
                        val y=pivot.y+c.ty+c.scale*(dx*sa+dy*ca)/denom
                        if(i==0)path.moveTo(x,y) else path.lineTo(x,y)
                    }
                    path.close()
                    canvas.drawPath(path,rimPaint)
                }
                canvas.restore()
                canvas.drawText(item.first+"  E="+
                    "%.2f".format(java.util.Locale.US,item.second.error),
                    ox+8f,oy-6f,labelPaint)
            }
            PrecalRigidRadialAudit3250.savePng(ctx,output,
                "FACE_PRECAL_ALL_MODELS_${System.currentTimeMillis()}.png")
        }finally{output.recycle()}
        }
        // Experimental winner is a model-search result, never the applied pose.
        val eligible3250=mutableListOf(
            "INITIAL" to baseline,"SCALE" to bestScale,
            "RIGID" to rigid,"SCALE_RIGID" to joint,
            "PERSPECTIVE_Y" to perspective,
            "PERSPECTIVE_X" to bestYaw)
        if(faceYawAvailable) eligible3250.add("FACE_MATRIX_YAW" to faceGuided)
        if(matrixReady3250) eligible3250.add("FACE_MATRIX_XY" to faceMatrixPose)
        if(rampImproves3250) eligible3250.add("BAND_RAMP_X" to ramp3250)
        var winning3250=eligible3250.first()
        for(candidate3250 in eligible3250.drop(1)){
            if(better(candidate3250.second,winning3250.second))
                winning3250=candidate3250
        }
        val winnerScore3250=winning3250.second
        val winnerPose3250=winnerScore3250.c
        Log.i("PRECAL_FACE_WINNER3250",
            "capture=$captureId winner=${winning3250.first} " +
            "errorPx=${winnerScore3250.error} worstSectorPx=${winnerScore3250.worst} " +
            "scale=${winnerPose3250.scale} rotDeg=${winnerPose3250.deg} " +
            "tx=${winnerPose3250.tx} ty=${winnerPose3250.ty} " +
            "perspectiveY=${winnerPose3250.perspective} " +
            "perspectiveX=${winnerPose3250.yawPerspective} rampX=${winnerPose3250.rampX} " +
            "selection=EXPERIMENTAL_EDGE_PROXIMITY onlyDiagnostic=true " +
            "appliedToPipeline=false bridgeEvidenceNotValidated=true")
        if(photoRgb!=null && photoRgb.width>=w && photoRgb.height>=h){
            val winnerImage3250=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            try {
                val canvas=Canvas(winnerImage3250)
                canvas.drawBitmap(photoRgb,0f,0f,null)
                val line=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=Color.GREEN;strokeWidth=2.5f;style=Paint.Style.STROKE
                }
                val a=Math.toRadians(winnerPose3250.deg.toDouble())
                val ca=kotlin.math.cos(a).toFloat()
                val sa=kotlin.math.sin(a).toFloat()
                for(poly in samples){
                    val path=Path()
                    var started=false
                    for(p in poly){
                        val dx=p.x-pivot.x
                        val dy=p.y-pivot.y
                        val denom=1f+winnerPose3250.perspective*dy+
                            winnerPose3250.yawPerspective*dx
                        if(denom<=0.5f)continue
                        val x=pivot.x+winnerPose3250.tx+
                            winnerPose3250.scale*(dx*ca-dy*sa)/denom*
                            (1f+winnerPose3250.rampX*(dy/halfHeight3250).coerceIn(-1f,1f))
                        val y=pivot.y+winnerPose3250.ty+
                            winnerPose3250.scale*(dx*sa+dy*ca)/denom
                        if(!started){path.moveTo(x,y);started=true}
                        else path.lineTo(x,y)
                    }
                    if(started){path.close();canvas.drawPath(path,line)}
                }
                val title=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                    color=Color.YELLOW;textSize=22f
                }
                canvas.drawText("EXPERIMENTAL WINNER: ${winning3250.first}",
                    12f,28f,title)
                canvas.drawText("E=${"%.2f".format(java.util.Locale.US,winnerScore3250.error)}px " +
                    "S=${"%.3f".format(java.util.Locale.US,winnerPose3250.scale)} " +
                    "NOT APPLIED",12f,54f,title)
                PrecalRigidRadialAudit3250.savePng(ctx,winnerImage3250,
                    "FACE_PRECAL_WINNER_${System.currentTimeMillis()}.png")
            }finally{winnerImage3250.recycle()}
        }else Log.w("PRECAL_FACE_WINNER3250",
            "capture=$captureId imageSkipped=RGB_UNAVAILABLE")
        // Visual check on the actual RGB crop. No new image registration.
        if(photoRgb!=null && photoRgb.width>=w && photoRgb.height>=h) {
            val compare=Bitmap.createBitmap(w*2,h,Bitmap.Config.ARGB_8888)
            try {
                val canvas=Canvas(compare)
                val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                    style=Paint.Style.STROKE;strokeWidth=2f
                }
                val label=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=Color.YELLOW;textSize=22f
                }
                for((column,sc) in listOf(joint,rampPreview3250).withIndex()){
                    canvas.save()
                    canvas.translate(column*w.toFloat(),0f)
                    canvas.drawBitmap(photoRgb,0f,0f,null)
                    paint.color=if(column==0)Color.GREEN else Color.MAGENTA
                    val c=sc.c
                    val a=Math.toRadians(c.deg.toDouble())
                    val ca=kotlin.math.cos(a).toFloat()
                    val sa=kotlin.math.sin(a).toFloat()
                    for(eye in 0..1){
                        val path=Path()
                        for((index,p) in samples[eye].withIndex()){
                            val dx=p.x-pivot.x;val dy=p.y-pivot.y
                            val divisor=1f+c.perspective*dy+c.yawPerspective*dx
                            if(divisor<=0.5f)continue
                            val x=pivot.x+c.tx+c.scale*(dx*ca-dy*sa)/divisor*
                                (1f+c.rampX*(dy/halfHeight3250).coerceIn(-1f,1f))
                            val y=pivot.y+c.ty+c.scale*(dx*sa+dy*ca)/divisor
                            if(index==0)path.moveTo(x,y) else path.lineTo(x,y)
                        }
                        path.close()
                        canvas.drawPath(path,paint)
                    }
                    canvas.drawText(if(column==0)"SCALE_RIGID" else "RAMP_X PREVIEW (NOT APPLIED)",
                        12f,30f,label)
                    canvas.drawText("rampX="+
                        "%.3f".format(java.util.Locale.US,c.rampX)+
                        " E="+ "%.2f".format(java.util.Locale.US,sc.error)+"px",
                        12f,56f,label)
                    canvas.restore()
                }
                PrecalRigidRadialAudit3250.savePng(ctx,compare,
                    "FACE_PRECAL_TOP2_RGB_${System.currentTimeMillis()}.png")
            }finally{compare.recycle()}
        }else{
            Log.w("PRECAL_FACE_TOP2_3250",
                "capture=$captureId rgbUnavailable=true diagnosticImageSkipped=true")
        }
        for((name,sc) in listOf("SCALE_RIGID" to joint,
            "PERSPECTIVE_Y" to perspective,"BAND_RAMP_X" to ramp3250)){
            val values=(0..3).joinToString(" ") { i ->
                val n=sc.count[i]
                val avg=if(n>0)sc.sum[i]/n else Float.NaN
                val coverage=if(n>0)sc.hits[i].toFloat()/n else Float.NaN
                "${listOf("OD_TOP","OD_BOTTOM","OI_TOP","OI_BOTTOM")[i]}=" +
                    "${"%.2f".format(java.util.Locale.US,avg)}px/" +
                    "${"%.3f".format(java.util.Locale.US,coverage)}"
            }
            Log.i("PRECAL_FACE_TOP2_3250",
                "capture=$captureId model=$name $values " +
                "bridgeEvidence=NOT_SCORED tangents=NOT_SCORED " +
                "rgbEdgeProximityOnly=true authorized=false")
        }
        Log.i("PRECAL_FACE_SCALE_RESULT3250",
            "capture=$captureId bestScale=${bestScale.c.scale} "+
            "jointScale=${joint.c.scale} jointError=${joint.error} "+
            "perspectiveError=${perspective.error} "+
            "source=ONE_Z_COMPENSATED_FIL_TWO_MIRRORED_HOLES "+
            "sameEvidence=true sameSamples=true officialPoseUnchanged=true")
    }

    fun run(ctx:Context,captureId:String,source:Bitmap,observed:IntArray,
        od:List<PointF>,oi:List<PointF>,targetWidth:Int,targetHeight:Int,
        project:(Float,Float)->PointF) {
        if((ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)==0)return
        val sw=source.width;val sh=source.height
        if(observed.size!=sw*sh||od.size<16||oi.size<16||
            targetWidth<1||targetHeight<1) {
            Log.e(TAG,"capture=$captureId status=INVALID_SOURCE")
            return
        }
        val holes=Bitmap.createBitmap(sw,sh,Bitmap.Config.ARGB_8888)
        try {
            val cv=Canvas(holes)
            cv.drawColor(Color.BLACK)
            val p=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.WHITE;style=Paint.Style.FILL
            }
            fun path(points:List<PointF>):Path {
                val shape=Path()
                points.forEachIndexed { i,v ->
                    if(i==0)shape.moveTo(v.x,v.y) else shape.lineTo(v.x,v.y)
                }
                shape.close()
                return shape
            }
            cv.drawPath(path(od),p)
            cv.drawPath(path(oi),p)
            val pixelHoles=IntArray(sw*sh)
            holes.getPixels(pixelHoles,0,sw,0,0,sw,sh)
            val states=ByteArray(sw*sh)
            var nHole=0;var nObserved=0
            for(i in states.indices) {
                val hole=Color.red(pixelHoles[i])>127
                states[i]=when {
                    hole->{nHole++;HOLE.toByte()}
                    (observed[i] and 255)>127->{nObserved++;OBSERVED.toByte()}
                    else->UNKNOWN.toByte()
                }
            }
            fun render(w:Int,h:Int,mapping:(Int,Int)->PointF,
                name:String) {
                val pixels=IntArray(w*h) { Color.BLACK }
                // Raster may have collisions; unknown cannot erase hole/material.
                for(y in 0 until sh)for(x in 0 until sw) {
                    val st=states[y*sw+x].toInt()
                    if(st==UNKNOWN)continue
                    val q=mapping(x,y);val xx=q.x.toInt();val yy=q.y.toInt()
                    if(xx !in 0 until w||yy !in 0 until h)continue
                    val at=yy*w+xx
                    if(st==HOLE) pixels[at]=Color.rgb(12,45,50)
                    else if(pixels[at]!=Color.rgb(12,45,50))
                        pixels[at]=Color.rgb(206,58,153)
                }
                val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                try {
                    out.setPixels(pixels,0,w,0,0,w,h)
                    PrecalRigidRadialAudit3250.savePng(ctx,out,
                        "${name}_${System.currentTimeMillis()}.png")
                }finally{out.recycle()}
            }
            render(sw,sh,{x,y->PointF(x.toFloat(),y.toFloat())},
                "PRECAL_FRONT_HOLES_SOURCE")
            render(targetWidth,targetHeight,{x,y->project(x.toFloat(),y.toFloat())},
                "FACE_PRECAL_FRONT_HOLES_NEUTRAL")
            Log.i(TAG,"capture=$captureId observed=$nObserved hole=$nHole " +
                "unknown=${sw*sh-nObserved-nHole} source=FIT_BINARY+Z_FIL " +
                "bridgeSynthetic=false finalPoseApplied=false appliedToMetrics=false")
        }finally{holes.recycle()}
    }
}
