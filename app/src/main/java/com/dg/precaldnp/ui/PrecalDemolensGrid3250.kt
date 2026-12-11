package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.CvType
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.Locale
import kotlin.math.*

/** One original RGB depth inference, robust pose-plane calibration and experimental spherical fit.
 * No fixed base curve, no second view, no external reference.
 * Neural estimates are experimental, not metrologically certified. */
object PrecalDemolensGrid3250 {
    private const val MODEL = "Depth-Anything-V2-Metric-Hypersim-Small-fp32.tflite"
    private const val N = 518
    private const val G = 201
    private const val CENTER = G / 2
    private const val STEP = 0.5
    private const val RADIUS = 50.0
    private val mean = floatArrayOf(.485f,.456f,.406f)
    private val std = floatArrayOf(.229f,.224f,.225f)

    fun save3250(context: Context, original: Bitmap, depth: JSONObject,
        winnerRow: JSONObject, directory: File, entries: MutableMap<String,File>): JSONObject {
        val started=SystemClock.elapsedRealtime()
        check(depth.optInt("point_count")==800){"FIL_800_REQUIRED"}
        val circle=depth.getJSONArray("circle_center_rectified_px")
        val cx=circle.getDouble(0); val cy=circle.getDouble(1)
        val ppm=depth.getDouble("px_per_mm")
        check(ppm.isFinite()&&ppm>0)
        val points=depth.getJSONArray("points")
        val xs=DoubleArray(800){points.getJSONObject(it).getDouble("paper_x_mm")}
        val ys=DoubleArray(800){points.getJSONObject(it).getDouble("paper_y_mm")}
        val path=Path()
        for(i in xs.indices){
            val x=(CENTER+xs[i]/STEP).toFloat();val y=(CENTER+ys[i]/STEP).toFloat()
            if(i==0)path.moveTo(x,y)else path.lineTo(x,y)
        }
        path.close()
        val prefix="demolens/"
        fun file(name:String)=File(directory,name)
        fun register(f:File){entries[prefix+f.name]=f}
        fun png(name:String,b:Bitmap){
            val f=file(name)
            try{f.outputStream().use{check(b.compress(Bitmap.CompressFormat.PNG,100,it)){"PNG_FAILED"}};register(f)}
            finally{b.recycle()}
        }
        val geo=winnerRow.getJSONObject("geometry")
        val dw=geo.getInt("decoded_width_px");val dh=geo.getInt("decoded_height_px")
        check(original.width==dw&&original.height==dh){"DEPTH_DECODE_GEOMETRY_MISMATCH"}
        // Preserve aspect ratio, perspective, and all original pixels. Only
        // replicated padding is synthetic; no padding participates in calibration.
        val resizeScale=N.toDouble()/max(dw,dh)
        val nw=(dw*resizeScale).roundToInt().coerceIn(1,N)
        val nh=(dh*resizeScale).roundToInt().coerceIn(1,N)
        val padX=(N-nw)/2;val padY=(N-nh)/2
        val scaleX=nw.toDouble()/dw;val scaleY=nh.toDouble()/dh
        val modelBitmap=Bitmap.createBitmap(N,N,Bitmap.Config.ARGB_8888)
        val src=Mat();val resized=Mat();val padded=Mat()
        try{
            Utils.bitmapToMat(original,src)
            Imgproc.resize(src,resized,Size(nw.toDouble(),nh.toDouble()),0.0,0.0,Imgproc.INTER_AREA)
            Core.copyMakeBorder(resized,padded,padY,N-nh-padY,padX,N-nw-padX,Core.BORDER_REPLICATE)
            Utils.matToBitmap(padded,modelBitmap)
        }finally{src.release();resized.release();padded.release()}
        val colors=IntArray(N*N)
        modelBitmap.getPixels(colors,0,N,0,0,N,N)
        // Archive the actual RGB tensor input before normalization.
        png("winner_rgb_model_518.png",modelBitmap)
        val input=ByteBuffer.allocateDirect(3*N*N*4).order(ByteOrder.nativeOrder())
        for(ch in 0..2)for(c in colors){
            val v=(c shr ((2-ch)*8)) and 255
            input.putFloat((v/255f-mean[ch])/std[ch])
        }
        input.rewind()
        val output=ByteBuffer.allocateDirect(N*N*4).order(ByteOrder.nativeOrder())
        val loadStart=SystemClock.elapsedRealtime()
        val mapped=context.assets.openFd(MODEL).use{fd->
            FileInputStream(fd.fileDescriptor).use{stream->
                stream.channel.map(FileChannel.MapMode.READ_ONLY,fd.startOffset,fd.declaredLength)
            }
        }
        var loadMs=0L
        var inferMs=0L
        Interpreter(mapped,Interpreter.Options().setNumThreads(4)).use{interpreter->
            check(interpreter.getInputTensor(0).shape().contentEquals(intArrayOf(1,3,N,N))){"MODEL_INPUT_SHAPE"}
            check(interpreter.getOutputTensor(0).shape().contentEquals(intArrayOf(1,N,N))){"MODEL_OUTPUT_SHAPE"}
            loadMs=SystemClock.elapsedRealtime()-loadStart
            val inferStart=SystemClock.elapsedRealtime()
            interpreter.run(input,output)
            inferMs=SystemClock.elapsedRealtime()-inferStart
        }
        output.rewind()
        val raw=FloatArray(N*N);output.asFloatBuffer().get(raw)
        check(raw.all{it.isFinite()&&it>0f}){"MODEL_INVALID_DEPTH"}
        // H is in the exact EXIF-oriented decoded coordinate system used
        // by the production FIL. Undo it only for depth sampling.
        val hj=geo.getJSONArray("homography_decoded_to_rectified_row_major")
        check(hj.length()==9){"DEPTH_HOMOGRAPHY_REQUIRED"}
        val hm=Mat(3,3,CvType.CV_64F);val inv=Mat()
        val h=DoubleArray(9){hj.getDouble(it)}
        val ih=DoubleArray(9)
        try{hm.put(0,0,*h);check(Core.invert(hm,inv)!=0.0){"DEPTH_HOMOGRAPHY_SINGULAR"};inv.get(0,0,ih)}
        finally{hm.release();inv.release()}
        fun decoded(x:Double,y:Double):Pair<Double,Double>{
            val u=cx+x*ppm;val v=cy+y*ppm
            val den=ih[6]*u+ih[7]*v+ih[8]
            check(abs(den)>1e-12){"DEPTH_HOMOGRAPHY_INVALID"}
            return ((ih[0]*u+ih[1]*v+ih[2])/den) to ((ih[3]*u+ih[4]*v+ih[5])/den)
        }
        fun sampleDecoded(u:Double,v:Double):Double{
            val mx=(u+0.5)*scaleX-0.5+padX
            val my=(v+0.5)*scaleY-0.5+padY
            check(mx>=padX&&mx<=padX+nw-1&&my>=padY&&my<=padY+nh-1){"DEPTH_SAMPLE_OUTSIDE_ORIGINAL"}
            val i=floor(mx).toInt().coerceAtMost(N-2);val j=floor(my).toInt().coerceAtMost(N-2)
            val a=mx-i;val b=my-j
            return ((1-b)*((1-a)*raw[j*N+i]+a*raw[j*N+i+1])+b*((1-a)*raw[(j+1)*N+i]+a*raw[(j+1)*N+i+1]))*1000
        }
        fun sample(x:Double,y:Double):Double{val q=decoded(x,y);return sampleDecoded(q.first,q.second)}
        fun floats(name:String,values:FloatArray){
            val f=file(name);val b=ByteBuffer.allocate(values.size*4).order(ByteOrder.LITTLE_ENDIAN)
            b.asFloatBuffer().put(values);f.writeBytes(b.array());register(f)
        }
        floats("depth_model_raw_m_518x518.f32",raw)
        val pose=winnerRow.optJSONObject("pose")
        val r=pose?.optJSONArray("rotation_row_major");val t=pose?.optJSONArray("translation_mm")
        val targets=winnerRow.optJSONObject("geometry")?.optJSONArray("markers_target_px")
        val camera=if(pose?.optBoolean("valid")==true&&r!=null&&r.length()==9&&t!=null&&t.length()==3&&targets!=null&&targets.length()==4){
            val center=DoubleArray(3){i->-(0..2).sumOf{j->r.getDouble(j*3+i)*t.getDouble(j)}}
            val tl=targets.getJSONArray(0);val tr=targets.getJSONArray(1);val bl=targets.getJSONArray(3)
            val tx=(tl.getDouble(0)+tr.getDouble(0))/2;val ty=(tl.getDouble(1)+bl.getDouble(1))/2
            val xScale=(tr.getDouble(0)-tl.getDouble(0))/150;val yScale=(bl.getDouble(1)-tl.getDouble(1))/150
            doubleArrayOf((tx+center[0]*xScale-cx)/ppm,(ty-center[1]*yScale-cy)/ppm,center[2])
                .takeIf{it.all{v->v.isFinite()}&&it[2]>0}
        }else null
        fun xy(x:Double,y:Double,h:Double):Pair<Double,Double>?{
            val c=camera?:return null
            if(h>=c[2])return null
            return (x+(c[0]-x)*h/c[2]) to (y+(c[1]-y)*h/c[2])
        }
        val c=checkNotNull(camera){"STATIC_POSE_REQUIRED"}
        val pj=checkNotNull(pose);val rr=pj.getJSONArray("rotation_row_major")
        val tt=pj.getJSONArray("translation_mm");val kk=pj.getJSONArray("camera_matrix_decoded_row_major")
        val fx=kk.getDouble(0);val fy=kk.getDouble(4);val kx=kk.getDouble(2);val ky=kk.getDouble(5)
        check(fx>0&&fy>0){"DEPTH_INTRINSICS_INVALID"}
        // Object +Z points toward the camera in this paper pose convention.
        val nx=rr.getDouble(2);val ny=rr.getDouble(5);val nz=rr.getDouble(8)
        val nt=nx*tt.getDouble(0)+ny*tt.getDouble(1)+nz*tt.getDouble(2)
        check(nt<0&&abs(nt+c[2])<0.001){"DEPTH_PAPER_NORMAL_INVALID"}
        data class Evidence(val raw:Double,val paper:Double,val ndot:Double)
        fun evidence(x:Double,y:Double):Evidence{
            val q=decoded(x,y)
            val nd=nx*(q.first-kx)/fx+ny*(q.second-ky)/fy+nz
            check(nd< -1e-6){"DEPTH_RAY_NOT_FACING_PAPER"}
            return Evidence(sampleDecoded(q.first,q.second),nt/nd,nd)
        }
        fun median(v:DoubleArray):Double{
            check(v.isNotEmpty());val q=v.sortedArray();return (q[(q.size-1)/2]+q[q.size/2])/2
        }
        // Equal angular/radial support prevents one shadowed sector from
        // dominating. Use ring medians and cross-validation by angular sector.
        data class CalPoint(val sector:Int,val ring:Int,val raw:Double,val paper:Double)
        data class Affine(val a:Double,val b:Double)
        val inner=max(35.0,xs.indices.maxOf{hypot(xs[it],ys[it])}+3.0)
        check(inner<46.0){"DEPTH_CALIBRATION_ANNULUS_TOO_SMALL"}
        val sectors=12;val outer=47.0;val mid=(inner+outer)/2
        val groups=Array(sectors*2){ArrayList<Evidence>()}
        for(j in -47..47)for(i in -47..47){
            val x=i.toDouble();val y=j.toDouble();val rad=hypot(x,y)
            if(rad<inner||rad>outer)continue
            val sector=floor((atan2(y,x)+PI)/(2*PI)*sectors).toInt().coerceIn(0,sectors-1)
            groups[sector*2+if(rad<mid)0 else 1].add(evidence(x,y))
        }
        val cp=groups.mapIndexedNotNull{i,g->if(g.size<12)null else
            CalPoint(i/2,i%2,median(DoubleArray(g.size){g[it].raw}),median(DoubleArray(g.size){g[it].paper}))}
        fun solve(p:List<CalPoint>):Affine?{
            if(p.size<8)return null
            val slopes=ArrayList<Double>()
            for(i in p.indices)for(j in 0 until i){
                val dx=p[i].raw-p[j].raw;val dy=p[i].paper-p[j].paper
                if(abs(dx)>=1.0&&abs(dy)>=1.0)slopes.add(dy/dx)
            }
            if(slopes.size<10)return null
            val b=median(slopes.toDoubleArray())
            if(!b.isFinite()||b<=0)return null
            val a=median(DoubleArray(p.size){p[it].paper-b*p[it].raw})
            return Affine(a,b)
        }
        val affine=solve(cp)
        val paperSpan=if(cp.isEmpty())0.0 else cp.maxOf{it.paper}-cp.minOf{it.paper}
        val rawSpan=if(cp.isEmpty())0.0 else cp.maxOf{it.raw}-cp.minOf{it.raw}
        val cvGains=ArrayList<Double>();val cvErrors=ArrayList<Double>()
        for(sector in 0 until sectors){
            val held=cp.filter{it.sector==sector};if(held.isEmpty())continue
            val q=solve(cp.filter{it.sector!=sector})?:continue
            cvGains.add(q.b)
            for(p in held)cvErrors.add(q.a+q.b*p.raw-p.paper)
        }
        val cvRms=if(cvErrors.isEmpty())Double.NaN else sqrt(cvErrors.sumOf{it*it}/cvErrors.size)
        val gainSpread=if(cvGains.size<2)Double.NaN else {
            val sorted=cvGains.sorted();(sorted[(sorted.size*3)/4]-sorted[sorted.size/4])/median(sorted.toDoubleArray())
        }
        val paperErrors=if(affine==null)DoubleArray(0)else groups.flatMap{g->g.map{affine.a+affine.b*it.raw-it.paper}}.toDoubleArray()
        val paperRms=if(paperErrors.isEmpty())Double.NaN else sqrt(paperErrors.sumOf{it*it}/paperErrors.size)
        // Experimental gates, not metrological acceptance limits. No fixed
        // division, curve prior, or other fallback is used on rejection.
        val reasons=JSONArray()
        if(cp.size!=sectors*2)reasons.put("PAPER_SECTOR_COVERAGE")
        if(paperSpan<3.0)reasons.put("PAPER_AXIAL_SPAN_LOW")
        if(affine==null)reasons.put("POSITIVE_AFFINE_UNRESOLVED")
        if(cvGains.size!=sectors||!cvRms.isFinite()||cvRms>1.0||cvRms>paperSpan*0.30)reasons.put("SECTOR_CROSS_VALIDATION")
        if(!gainSpread.isFinite()||gainSpread>0.50)reasons.put("GAIN_INSTABILITY")
        if(!paperRms.isFinite()||paperRms>1.5)reasons.put("PAPER_POINT_RESIDUAL")
        fun finite(v:Double)=if(v.isFinite())v else JSONObject.NULL
        val calibration=JSONObject().put("status",if(reasons.length()==0)"AFFINE_CANDIDATE_SUPPORTED" else "Z_SCALE_UNRESOLVED")
            .put("reasons",reasons).put("a_mm",affine?.a?:JSONObject.NULL).put("b",affine?.b?:JSONObject.NULL)
            .put("paper_axial_span_mm",paperSpan).put("neural_sector_span_mm",rawSpan)
            .put("paper_normal_distance_mm",c[2]).put("sector_cv_rms_mm",finite(cvRms))
            .put("paper_point_rms_mm",finite(paperRms)).put("gain_iqr_over_median",finite(gainSpread))
            .put("sector_cv_count",cvGains.size).put("sector_count",cp.size)
            .put("sample_count",groups.sumOf{it.size}).put("annulus_inner_mm",inner).put("annulus_outer_mm",outer)
            .put("input_decoded_size",JSONArray().put(dw).put(dh))
            .put("input_resized_size",JSONArray().put(nw).put(nh))
            .put("input_padding_left_top",JSONArray().put(padX).put(padY))
            .put("input_intrinsics",JSONArray().put(fx*scaleX).put(fy*scaleY)
                .put((kx+0.5)*scaleX-0.5+padX).put((ky+0.5)*scaleY-0.5+padY))
            .put("gates_experimental",JSONObject().put("min_axial_span_mm",3.0)
                .put("max_cv_rms_mm",1.0).put("max_cv_rms_over_span",0.30)
                .put("max_gain_iqr_over_median",0.50).put("max_paper_point_rms_mm",1.5))
        val calibrationFile=file("depth_calibration.json")
        calibrationFile.writeText(calibration.toString(2));register(calibrationFile)
        val csv=file("paper_calibration_sectors.csv")
        csv.bufferedWriter().use{w->
            w.appendLine("sector,ring,neural_depth_mm,paper_axial_mm,affine_depth_mm")
            for(p in cp)w.appendLine("${p.sector},${p.ring},${p.raw},${p.paper},${affine?.let{it.a+it.b*p.raw}?: ""}")
        };register(csv)
        // Archive signed heights for the whole circle, even on rejection.
        // Divide-by-six is a separate diagnostic, never the active calibration.
        val signed=FloatArray(G*G){Float.NaN};val sixth=FloatArray(G*G){Float.NaN}
        val rawGrid=FloatArray(G*G){Float.NaN};val paperGrid=FloatArray(G*G){Float.NaN}
        for(j in 0 until G)for(i in 0 until G){
            val x=(i-CENTER)*STEP;val y=(j-CENTER)*STEP
            if(hypot(x,y)>RADIUS)continue
            val q=evidence(x,y);val k=j*G+i
            rawGrid[k]=q.raw.toFloat();paperGrid[k]=q.paper.toFloat()
            sixth[k]=((q.raw/6-q.paper)*q.ndot).toFloat()
            if(affine!=null)signed[k]=((affine.a+affine.b*q.raw-q.paper)*q.ndot).toFloat()
        }
        floats("depth_raw_circle_mm_201x201.f32",rawGrid)
        floats("depth_paper_axial_mm_201x201.f32",paperGrid)
        floats("depth_div6_signed_mm_201x201.f32",sixth)
        floats("depth_affine_signed_mm_201x201.f32",signed)
        fun diagnosticMap(values:FloatArray,name:String,label:String){
            val valid=values.filter{it.isFinite()};if(valid.isEmpty())return
            val limit=max(0.1f,valid.map{abs(it)}.sorted()[(valid.size*0.98).toInt().coerceAtMost(valid.lastIndex)])
            val pixels=IntArray(values.size){i->
                val v=values[i];if(!v.isFinite())Color.BLACK else{
                    val a=(abs(v)/limit).coerceIn(0f,1f);val neutral=(255*(1-a)).roundToInt()
                    if(v<0)Color.rgb(neutral,neutral,255)else Color.rgb(255,neutral,neutral)
                }
            }
            val b=Bitmap.createBitmap(G,G,Bitmap.Config.ARGB_8888);b.setPixels(pixels,0,G,0,0,G,G)
            val result=Bitmap.createBitmap(800,865,Bitmap.Config.ARGB_8888);val canvas=Canvas(result)
            canvas.drawColor(Color.BLACK);canvas.drawBitmap(b,null,android.graphics.Rect(0,0,800,800),null);b.recycle()
            val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=20f}
            canvas.drawText(String.format(Locale.US,"%s | azul < 0 | rojo > 0 | ±%.2f mm",label,limit),15f,840f,p)
            png(name,result)
        }
        diagnosticMap(sixth,"depth_div6_circle.png","IA / 6")
        diagnosticMap(signed,"depth_affine_circle.png","Afin / plano geometrico")
        val baseReport=JSONObject().put("model",MODEL).put("inference_count",1)
            .put("backend","LiteRT_CPU_4_THREADS").put("load_ms",loadMs).put("inference_ms",inferMs)
            .put("authority",false).put("measured_z_count",0).put("depth_calibration",calibration)
            .put("grid_width",G).put("grid_height",G).put("step_mm",STEP)
            .put("grid_origin_mm",JSONArray().put(-50).put(-50))
            .put("model_input_mode","ORIGINAL_ASPECT_REPLICATE_PAD").put("model_input_pixels",N)
            .put("sagitta_measured",false).put("curve_base_measured",false)
        if(reasons.length()>0||affine==null)return baseReport.put("status","Z_SCALE_UNRESOLVED")
            .put("total_ms",SystemClock.elapsedRealtime()-started)
        val calibrated=checkNotNull(affine)
        fun signedHeight(x:Double,y:Double):Double{
            val q=evidence(x,y);return (calibrated.a+calibrated.b*q.raw-q.paper)*q.ndot
        }
        val edgeDepth=DoubleArray(800){sample(xs[it],ys[it])}
        val edgeSigned=DoubleArray(800){signedHeight(xs[it],ys[it])}
        val smooth=DoubleArray(800){i->median(DoubleArray(9){j->edgeSigned[(i+j-4+800)%800]})}
        val ref=smooth.sorted()[39]
        val gain=calibrated.b
        fun height(x:Double,y:Double)=signedHeight(x,y)-ref
        val observed=DoubleArray(800){edgeSigned[it]-ref}
        val xMin=xs.minOrNull()!!;val xMax=xs.maxOrNull()!!
        val yMin=ys.minOrNull()!!;val yMax=ys.maxOrNull()!!
        // The FIL mask is the only domain used for the cusp candidate.
        val maskBitmap=Bitmap.createBitmap(G,G,Bitmap.Config.ARGB_8888)
        Canvas(maskBitmap).drawPath(path,Paint().apply{color=Color.WHITE;isAntiAlias=false})
        val mask=IntArray(G*G)
        maskBitmap.getPixels(mask,0,G,0,0,G,G);maskBitmap.recycle()
        data class Node(val x:Double,val y:Double,val h:Double)
        val nodes=ArrayList<Node>()
        for(j in 0 until G)for(i in 0 until G){
            if(i<2||i>=G-2||j<2||j>=G-2||mask[j*G+i]==0)continue
            if((-2..2).any{dy->(-2..2).any{dx->dx*dx+dy*dy<=4&&mask[(j+dy)*G+i+dx]==0}})continue
            val x=(i-CENTER)*STEP;val y=(j-CENTER)*STEP
            if(hypot(x,y)>RADIUS)continue
            nodes.add(Node(x,y,height(x,y)))
        }
        check(nodes.size>=100){"INSUFFICIENT_FIL_NODES"}
        val topCount=ceil(nodes.size*0.10).toInt()
        val topNodes=nodes.sortedByDescending{it.h}.take(topCount)
        val projectedCuspX=median(DoubleArray(topNodes.size){topNodes[it].x})
        val projectedCuspY=median(DoubleArray(topNodes.size){topNodes[it].y})
        fun contains(x:Double,y:Double):Boolean {
            var inside=false
            var j=xs.lastIndex
            for(i in xs.indices){
                if((ys[i]>y)!=(ys[j]>y) &&
                    x<(xs[j]-xs[i])*(y-ys[i])/(ys[j]-ys[i])+xs[i])inside=!inside
                j=i
            }
            return inside
        }
        check(contains(projectedCuspX,projectedCuspY)){"CUSP_CANDIDATE_OUTSIDE_FIL"}
        val radial=DoubleArray(800){hypot(xs[it]-projectedCuspX,ys[it]-projectedCuspY)}
        check(radial.all{it>0}){"CUSP_ON_FIL"}
        data class Cap(val x:Double,val y:Double,val k:Double,val apex:Double)
        fun sag(r2:Double,k:Double):Double {
            val d=1-k*k*r2
            return if(d<0)Double.NaN else k*r2/(1+sqrt(d))
        }
        // Solve each original viewing ray against a spherical surface. The
        // front root is evaluated without subtracting two large radius terms.
        // k=1/R. A is the height of the sphere's apex relative to the lowest FIL.
        fun rayZ(x:Double,y:Double,dx:Double,dy:Double,k:Double,A:Double):Double {
            if(k==0.0)return 0.0
            val u=(c[0]-x)/c[2];val v=(c[1]-y)/c[2]
            val qa=k*(1+u*u+v*v)
            val qb=2+2*k*(dx*u+dy*v-A)
            val qc=k*(dx*dx+dy*dy+A*A)-2*A
            val disc=qb*qb-4*qa*qc
            if(disc<0||qb<=0)return Double.NaN
            return -2*qc/(qb+sqrt(disc))
        }
        // Anchor the apex on the ray of the interior candidate and place the
        // farthest contour radius at relative Z=0. Solve the cap geometry
        // without prescribing any base or sagittal height.
        fun cap(k:Double):Cap? {
            var xx=projectedCuspX;var yy=projectedCuspY
            var h=0.0
            for(iter in 0 until 16){
                val r2=xs.indices.maxOf{(xs[it]-xx).pow(2)+(ys[it]-yy).pow(2)}
                h=sag(r2,k)
                if(!h.isFinite()||h>=c[2])return null
                xx=projectedCuspX+(c[0]-projectedCuspX)*h/c[2]
                yy=projectedCuspY+(c[1]-projectedCuspY)*h/c[2]
            }
            val finalA=sag(xs.indices.maxOf{(xs[it]-xx).pow(2)+(ys[it]-yy).pow(2)},k)
            if(!finalA.isFinite()||abs(finalA-h)>0.00001)return null
            return Cap(xx,yy,k,h)
        }
        fun zAt(x:Double,y:Double,p:Cap)=rayZ(x,y,x-p.x,y-p.y,p.k,p.apex)
        // Use radial bins covering the eroded FIL interior, with equal weight
        // per bin. The sphere cannot be made valid merely by choosing a band.
        val radialBins=nodes.groupBy{floor(hypot(it.x-projectedCuspX,it.y-projectedCuspY)/2.0).toInt()}
            .toSortedMap().filterValues{it.size>=20}
        check(radialBins.size>=5){"INSUFFICIENT_RADIAL_BINS"}
        val bins=radialBins.values.map{group->
            val sorted=group.sortedBy{hypot(it.x-projectedCuspX,it.y-projectedCuspY)}
            // 48 deterministic spatially distributed samples per radial bin.
            if(sorted.size<=48)sorted else (0 until 48).map{sorted[(it*(sorted.size-1))/47]}
        }
        data class FitEval(val cap:Cap,val offset:Double,val score:Double,val rms:Double)
        fun evaluate(k:Double):FitEval?{
            val p=cap(k)?:return null
            val res=bins.map{group->
                val values=DoubleArray(group.size){i->val n=group[i];zAt(n.x,n.y,p)-n.h}
                if(values.any{!it.isFinite()})return null
                median(values)
            }.toDoubleArray()
            val off=median(res)
            val centered=res.map{it-off}
            val loss=centered.sumOf{val v=abs(it);if(v<=0.5)0.5*v*v else 0.5*(v-0.25)}/res.size
            return FitEval(p,off,loss,sqrt(centered.sumOf{it*it}/res.size))
        }
        val flat=checkNotNull(evaluate(0.0))
        val kMax=0.6/radial.maxOrNull()!!
        var best=flat
        for(i in 1..48){val q=evaluate(kMax*i/48);if(q!=null&&q.score<best.score)best=q}
        var step=kMax/48
        repeat(28){
            val old=best
            for(sign in intArrayOf(-1,1)){
                val k=old.cap.k+sign*step;if(k<0||k>kMax)continue
                val q=evaluate(k);if(q!=null&&q.score<best.score)best=q
            }
            if(best===old)step*=0.5
        }
        val fit=best.cap
        val curved=fit.k>0.000001&&best.score<flat.score*0.90
        val profile=JSONArray()
        for((bin,group) in radialBins){
            val hz=DoubleArray(group.size){i->val n=group[i];zAt(n.x,n.y,fit)}
            val hs=DoubleArray(group.size){group[it].h}
            profile.put(JSONObject().put("radial_bin_start_mm",bin*2).put("count",group.size)
                .put("median_z_observed_mm",median(hs)).put("median_z_sphere_mm",median(hz)))
        }
        val profileFile=file("radial_profile.json")
        profileFile.writeText(JSONObject().put("bins",profile).put("flat_loss",flat.score)
            .put("candidate_loss",best.score).put("candidate_bin_rms_mm",best.rms)
            .put("candidate_center_projected_xy_mm",JSONArray().put(projectedCuspX).put(projectedCuspY))
            .toString(2));register(profileFile)
        if(!curved)return baseReport.put("status","SPHERICAL_CURVATURE_UNRESOLVED")
            .put("total_ms",SystemClock.elapsedRealtime()-started)
        val radius=1/fit.k
        val cuspX=fit.x;val cuspY=fit.y;val cuspZ=fit.apex
        fun fittedZ(x:Double,y:Double)=zAt(x,y,fit)
        val edgeResidual=DoubleArray(800){fittedZ(xs[it],ys[it])-observed[it]}
        check(edgeResidual.all{it.isFinite()}){"SPHERICAL_FIL_INTERSECTION_INVALID"}
        val fitOffset=median(edgeResidual)
        val fitRms=sqrt(edgeResidual.sumOf{(it-fitOffset).pow(2)}/800)
        val z=FloatArray(G*G){Float.NaN}
        val sphere=FloatArray(G*G){Float.NaN}
        val classes=ByteArray(G*G)
        var lensCount=0;var circleCount=0
        var lo=Double.POSITIVE_INFINITY;var hi=Double.NEGATIVE_INFINITY
        var interiorSS=0.0;var interiorCount=0
        for(j in 0 until G)for(i in 0 until G){
            if((i-CENTER)*(i-CENTER)+(j-CENTER)*(j-CENTER)>CENTER*CENTER)continue
            val k=j*G+i;circleCount++
            if(mask[k]==0){classes[k]=1;continue}
            classes[k]=2;lensCount++
            val x=(i-CENTER)*STEP;val y=(j-CENTER)*STEP
            val h=height(x,y);val hz=fittedZ(x,y)
            check(hz.isFinite()){"SPHERICAL_INTERSECTION_INVALID"}
            z[k]=h.toFloat();sphere[k]=hz.toFloat()
            lo=min(lo,min(h,hz));hi=max(hi,max(h,hz))
            val e=hz-h-fitOffset;interiorSS+=e*e;interiorCount++
        }
        check(lensCount>0){"EMPTY_FIL_MASK"}
        floats("depth_map_z_mm_201x201.f32",z)
        floats("spherical_map_z_mm_201x201.f32",sphere)
        val maskFile=file("depth_mask_201x201.u8");maskFile.writeBytes(classes);register(maskFile)
        // Shared legend: raw relative evidence versus reconstructed sphere.
        val span=max(hi-lo,1e-9)
        val stops=intArrayOf(Color.rgb(25,38,150),Color.CYAN,Color.GREEN,Color.YELLOW,Color.RED)
        val lut=IntArray(256){k->
            val p=k/255.0*4;val i=floor(p).toInt().coerceAtMost(3);val f=p-i
            fun ch(s:Int)=((((stops[i] shr s) and 255)*(1-f)+((stops[i+1] shr s) and 255)*f).roundToInt())
            Color.rgb(ch(16),ch(8),ch(0))
        }
        fun map(values:FloatArray,label:String):Bitmap{
            val pixels=IntArray(G*G){i->if(classes[i].toInt()!=2)Color.BLACK else
                lut[(((values[i]-lo)/span).coerceIn(0.0,1.0)*255).roundToInt()]}
            val bitmap=Bitmap.createBitmap(G,G,Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels,0,G,0,0,G,G)
            val display=800
            val result=Bitmap.createBitmap(display,display+65,Bitmap.Config.ARGB_8888)
            val canvas=Canvas(result);canvas.drawColor(Color.BLACK)
            canvas.drawBitmap(bitmap,null,android.graphics.Rect(0,0,display,display),null);bitmap.recycle()
            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;strokeWidth=2f}
            val px=((CENTER+projectedCuspX/STEP+0.5)*display/G).toFloat()
            val py=((CENTER+projectedCuspY/STEP+0.5)*display/G).toFloat()
            if(curved){canvas.drawLine(px-8,py,px+8,py,paint);canvas.drawLine(px,py-8,px,py+8,paint)}
            val barStep=(display-50f)/256f
            for(i in 0 until 256){paint.color=lut[i];canvas.drawRect(25f+i*barStep,display+5f,25f+(i+1)*barStep,display+23f,paint)}
            paint.color=Color.WHITE;paint.textSize=21f
            canvas.drawText(String.format(Locale.US,"%.2f mm",lo),25f,display+49f,paint)
            val maxText=String.format(Locale.US,"%.2f mm",hi)
            canvas.drawText(maxText,display-25f-paint.measureText(maxText),display+49f,paint)
            canvas.drawText(label,(display-paint.measureText(label))/2,display+49f,paint)
            return result
        }
        png("depth_map_demolens.png",map(z,"Z IA relativo / FIL"))
        png("depth_map_spherical.png",map(sphere,"Z casquete estimado / FIL"))
        val fil=file("FIL800_XYZ_estimated.csv")
        var fitMin=Double.POSITIVE_INFINITY;var fitMax=Double.NEGATIVE_INFINITY
        fil.bufferedWriter().use{w->
            w.appendLine("index,r_original_mm,x_paper_mm,y_paper_mm,z_estimated_mm,x_surface_estimated_mm,y_surface_estimated_mm,r_from_cusp_estimated_mm,drop_from_cusp_mm,z_spherical_mm,x_spherical_mm,y_spherical_mm,r_from_cusp_spherical_mm,drop_from_cusp_spherical_mm,raw_neural_depth_mm")
            for(i in xs.indices){
                val h=observed[i];val p=xy(xs[i],ys[i],h)
                val hz=fittedZ(xs[i],ys[i]);val q=checkNotNull(xy(xs[i],ys[i],hz))
                fitMin=min(fitMin,hz);fitMax=max(fitMax,hz)
                val radial=if(p!=null&&curved)hypot(p.first-cuspX,p.second-cuspY)else null
                val rf=if(curved)hypot(q.first-cuspX,q.second-cuspY)else null
                fun fmt(v:Double?)=if(v!=null&&v.isFinite())String.format(Locale.US,"%.6f",v)else ""
                w.appendLine(listOf(i.toString(),fmt(points.getJSONObject(i).getDouble("r_mm")),
                    fmt(xs[i]),fmt(ys[i]),fmt(h),fmt(p?.first),fmt(p?.second),fmt(radial),
                    fmt(if(curved)cuspZ-h else null),fmt(hz),fmt(q.first),fmt(q.second),fmt(rf),
                    fmt(if(curved)cuspZ-hz else null),fmt(edgeDepth[i])).joinToString(","))
            }
        };register(fil)
        fun cloud(name:String,values:FloatArray){
            val f=file(name);val buf=ByteBuffer.allocate(lensCount*12).order(ByteOrder.LITTLE_ENDIAN)
            for(i in classes.indices)if(classes[i].toInt()==2){
                val x=(i%G-CENTER)*STEP;val y=(i/G-CENTER)*STEP;val h=values[i].toDouble()
                val p=xy(x,y,h)
                buf.putFloat(p?.first?.toFloat()?:Float.NaN);buf.putFloat(p?.second?.toFloat()?:Float.NaN);buf.putFloat(h.toFloat())
            }
            f.writeBytes(buf.array());register(f)
        }
        cloud("demolens_xyz_estimated.f32",z)
        cloud("demolens_xyz_spherical.f32",sphere)
        val fittedXY=xs.indices.map{i->checkNotNull(xy(xs[i],ys[i],fittedZ(xs[i],ys[i])))}
        val diameterX=fittedXY.maxOf{it.first}-fittedXY.minOf{it.first}
        val sag52=if(curved)sag(26.0*26.0,fit.k).takeIf{it.isFinite()}else 0.0
        val sagBox=if(curved)sag(diameterX*diameterX/4,fit.k).takeIf{it.isFinite()}else 0.0
        val fitReport=JSONObject()
            .put("status",if(curved)"SPHERICAL_ESTIMATE_EXPERIMENTAL" else "FLAT_OR_CURVATURE_UNRESOLVED")
            .put("source","POSE_CALIBRATED_FIL_INTERIOR_RADIAL_MEDIAN_FIT")
            .put("cusp_method","MEDIAN_XY_TOP_10_PERCENT_INTERIOR")
            .put("cusp_projected_xy_mm",JSONArray().put(projectedCuspX).put(projectedCuspY))
            .put("cusp_top_count",topCount)
            .put("radial_fit_method","ROBUST_EQUAL_WEIGHT_2MM_RADIAL_BINS_ALL_INTERIOR")
            .put("radial_fit_bin_count",radialBins.size).put("radial_fit_bin_rms_mm",best.rms)
            .put("radial_fit_loss",best.score).put("flat_loss",flat.score)
            .put("zero_method","FIL_SIGNED_HEIGHT_P05_MEDIAN9")
            .put("neural_zero_height_relative_to_paper_mm",ref).put("relative_gain",gain)
            .put("gain_method","ROBUST_AFFINE_AXIAL_PAPER_SECTORS_CROSS_VALIDATED")
            .put("scale_independently_validated",false)
            .put("fit_zero_method","FARTHEST_RADIAL_FIL_POINT_ON_RELATIVE_SURFACE_Z0")
            .put("neural_offset_to_fit_mm",fitOffset)
            .put("radius_mm",radius)
            .put("curvature_inverse_mm",fit.k)
            .put("base_diopters_index_1_530",if(curved)530*fit.k else 0.0)
            .put("sagitta_equivalent_diameter_52_mm",sag52?:JSONObject.NULL)
            .put("sagitta_equivalent_fitted_hbox_mm",sagBox?:JSONObject.NULL)
            .put("fitted_hbox_mm",diameterX)
            .put("cusp_xyz_relative_mm",if(curved)JSONArray().put(cuspX).put(cuspY).put(cuspZ)else JSONObject.NULL)
            .put("sphere_center_xyz_relative_mm",JSONArray().put(cuspX).put(cuspY).put(cuspZ-radius))
            .put("fil_z_min_mm",fitMin).put("fil_z_max_mm",fitMax)
            .put("fil_rms_after_offset_mm",fitRms).put("interior_rms_after_offset_mm",sqrt(interiorSS/interiorCount))
            .put("center_on_search_boundary",min(min(cuspX-xMin,xMax-cuspX),min(cuspY-yMin,yMax-cuspY))<0.1)
            .put("paper_neural_samples_used_for_fit",0).put("paper_neural_samples_used_for_calibration",groups.sumOf{it.size}).put("external_reference_used",false)
        val reportFile=file("spherical_fit.json");reportFile.writeText(fitReport.toString(2));register(reportFile)
        val elapsed=SystemClock.elapsedRealtime()-started
        return baseReport.put("status","SPHERICAL_DEPTH_ESTIMATED_NOT_VALIDATED")
            .put("total_ms",elapsed).put("estimated_z_count",lensCount)
            .put("fil_inside_count",lensCount).put("circle_grid_count",circleCount)
            .put("grid_order","row_major_X_right_Y_down_Z_toward_camera_relative")
            .put("grid_format","float32_little_endian_NaN_outside_FIL")
            .put("mask_format","uint8_0_outside_1_paper_2_FIL")
            .put("cloud_format","float32_LE_triplets_inside_FIL_row_major_XYZ")
            .put("heat_min_mm",lo).put("heat_max_mm",hi).put("spherical_fit",fitReport)
            .put("cusp_origin_for_radial",curved).put("xy_ray_correction_available",true)
            .put("pose_reprojection_px",PrecalBurstAudit3250.number3250(pose?.optDouble("reprojection_error_px")))
            .put("limitations","Single original RGB; affine axial depth hypothesis; calibration gates experimental; transparency not validated; relative support not absolute paper height; spherical assumption; 0.5 mm grid sampling not accuracy")
    }
}
