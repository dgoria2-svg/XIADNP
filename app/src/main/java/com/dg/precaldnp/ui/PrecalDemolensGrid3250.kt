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
import org.opencv.core.Mat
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

/** One depth inference, FIL-only relative normalization and free-radius spherical fit.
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

    fun save3250(context: Context, rectified: Bitmap, depth: JSONObject,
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
        // Compress the complete rectified field directly, without an additional crop.
        val side=rectified.width
        val left=0; val top=0
        check(side==rectified.height&&side>=N){"SQUARE_RECTIFIED_FIELD_REQUIRED"}
        check(cx-50*ppm>=0&&cy-50*ppm>=0&&cx+50*ppm<side&&cy+50*ppm<side){"CIRCLE_NOT_OBSERVED"}
        val modelBitmap=Bitmap.createBitmap(N,N,Bitmap.Config.ARGB_8888)
        val src=Mat(); val resized=Mat()
        try{
            Utils.bitmapToMat(rectified,src)
            Imgproc.resize(src,resized,Size(N.toDouble(),N.toDouble()),0.0,0.0,Imgproc.INTER_AREA)
            Utils.matToBitmap(resized,modelBitmap)
        }finally{src.release();resized.release()}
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
        fun mx(x:Double)=(cx+x*ppm-left+0.5)*N/side-0.5
        fun my(y:Double)=(cy+y*ppm-top+0.5)*N/side-0.5
        fun sample(x:Double,y:Double):Double{
            val u=mx(x).coerceIn(0.0,N-1.0);val v=my(y).coerceIn(0.0,N-1.0)
            val i=floor(u).toInt().coerceAtMost(N-2); val j=floor(v).toInt().coerceAtMost(N-2)
            val a=u-i;val b=v-j
            return ((1-b)*((1-a)*raw[j*N+i]+a*raw[j*N+i+1])+b*((1-a)*raw[(j+1)*N+i]+a*raw[(j+1)*N+i+1]))*1000
        }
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
        // Only the FIL supplies the neural zero. Smooth along the closed contour,
        // then use the 95th percentile of distance (low surface height).
        // No paper pixels enter the offset or gain; the known geometric camera
        // distance supplies a heuristic gain, not an independent depth calibration.
        val edgeDepth=DoubleArray(800){sample(xs[it],ys[it])}
        val smooth=DoubleArray(800){i->(-4..4).map{edgeDepth[(i+it+800)%800]}.sorted()[4]}
        val ref=smooth.sorted()[759]
        val gain=c[2]/ref
        check(gain.isFinite()&&gain>0){"INVALID_RELATIVE_DEPTH_GAIN"}
        fun height(x:Double,y:Double)=(ref-sample(x,y))*gain
        val observed=DoubleArray(800){(ref-edgeDepth[it])*gain}
        val xMin=xs.minOrNull()!!;val xMax=xs.maxOrNull()!!
        val yMin=ys.minOrNull()!!;val yMax=ys.maxOrNull()!!
        // The FIL mask is the only domain used for the cusp candidate.
        val maskBitmap=Bitmap.createBitmap(G,G,Bitmap.Config.ARGB_8888)
        Canvas(maskBitmap).drawPath(path,Paint().apply{color=Color.WHITE;isAntiAlias=false})
        val mask=IntArray(G*G)
        maskBitmap.getPixels(mask,0,G,0,0,G,G);maskBitmap.recycle()
        fun median(v:DoubleArray):Double {
            check(v.isNotEmpty())
            val q=v.sortedArray();return (q[(q.size-1)/2]+q[q.size/2])/2
        }
        data class Node(val x:Double,val y:Double,val h:Double)
        val nodes=ArrayList<Node>()
        for(j in 0 until G)for(i in 0 until G){
            if(mask[j*G+i]==0)continue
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
        val ux=DoubleArray(800){(xs[it]-projectedCuspX)/radial[it]}
        val uy=DoubleArray(800){(ys[it]-projectedCuspY)/radial[it]}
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
        data class PairZ(val xa:Double,val ya:Double,val xb:Double,val yb:Double,val dz:Double)
        data class Band(val start:Int,val end:Int,val cap:Cap,val count:Int,val rms:Double,val mad:Double)
        fun band(start:Int,end:Int):Band? {
            val pairs=ArrayList<PairZ>(800)
            for(i in xs.indices){
                if(radial[i]<=end)continue
                val xa=xs[i]-start*ux[i];val ya=ys[i]-start*uy[i]
                val xb=xs[i]-end*ux[i];val yb=ys[i]-end*uy[i]
                if((start>0&&!contains(xa,ya))||!contains(xb,yb))continue
                pairs.add(PairZ(xa,ya,xb,yb,height(xb,yb)-height(xa,ya)))
            }
            if(pairs.size<640)return null
            fun residual(p:Cap):DoubleArray? {
                val e=DoubleArray(pairs.size){i->
                    val q=pairs[i];zAt(q.xb,q.yb,p)-zAt(q.xa,q.ya,p)-q.dz
                }
                return e.takeIf{it.all{v->v.isFinite()}}
            }
            val zero=checkNotNull(cap(0.0))
            if(median(checkNotNull(residual(zero)))>=0)return null
            var lo=0.0;var hi=0.8/radial.maxOrNull()!!
            var upper:Cap?=null
            // Find a geometrically feasible upper bracket. No prior base.
            for(iter in 0 until 20){
                val p=cap(hi)
                if(p!=null&&residual(p)!=null){upper=p;break}
                hi*=0.8
            }
            if(upper==null)return null
            if(median(checkNotNull(residual(upper)))<=0)return null
            for(iter in 0 until 32){
                val k=(lo+hi)/2
                val p=cap(k)?:return null
                val e=residual(p)?:return null
                if(median(e)<0)lo=k else hi=k
            }
            val p=cap((lo+hi)/2)?:return null
            val e=residual(p)?:return null
            return Band(start,end,p,pairs.size,sqrt(e.sumOf{it*it}/e.size),
                median(DoubleArray(e.size){abs(e[it])}))
        }
        // Explicit experiment: this 3–5 mm band was selected after comparing
        // captures 19:20 and 19:51. Audit adjacent bands, never use an
        // alternative band as a silent fallback or claim metric validation.
        val bands=(0..6).map{band(it,it+2)}
        val selected=checkNotNull(bands[3]){"RADIAL_BAND_3_5_UNRESOLVED"}
        val fit=selected.cap
        val curved=fit.k>0.000001
        check(curved){"RADIAL_CURVATURE_UNRESOLVED"}
        val radius=1/fit.k
        val cuspX=fit.x;val cuspY=fit.y;val cuspZ=fit.apex
        fun fittedZ(x:Double,y:Double)=zAt(x,y,fit)
        val edgeResidual=DoubleArray(800){fittedZ(xs[it],ys[it])-observed[it]}
        check(edgeResidual.all{it.isFinite()}){"SPHERICAL_FIL_INTERSECTION_INVALID"}
        val fitOffset=median(edgeResidual)
        val fitRms=sqrt(edgeResidual.sumOf{(it-fitOffset).pow(2)}/800)
        val bandAudit=JSONArray()
        for(i in bands.indices){
            val q=bands[i]
            bandAudit.put(JSONObject().put("inset_start_mm",i).put("inset_end_mm",i+2)
                .put("status",if(q!=null)"ESTIMATED" else "UNRESOLVED")
                .put("pair_count",q?.count?:JSONObject.NULL)
                .put("radius_mm",q?.let{1/it.cap.k}?:JSONObject.NULL)
                .put("base_diopters_index_1_530",q?.let{530*it.cap.k}?:JSONObject.NULL)
                .put("sagitta_d52_mm",q?.let{sag(676.0,it.cap.k).takeIf{v->v.isFinite()}}?:JSONObject.NULL)
                .put("pair_rms_mm",q?.rms?:JSONObject.NULL)
                .put("pair_median_abs_error_mm",q?.mad?:JSONObject.NULL))
        }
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
        fun floats(name:String,values:FloatArray){
            val f=file(name);val b=ByteBuffer.allocate(values.size*4).order(ByteOrder.LITTLE_ENDIAN)
            b.asFloatBuffer().put(values);f.writeBytes(b.array());register(f)
        }
        floats("depth_model_raw_m_518x518.f32",raw)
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
            .put("source","FIL_INTERIOR_TOP10_CUSP_AND_RADIAL_PAIR_DIFFERENCES")
            .put("cusp_method","MEDIAN_XY_TOP_10_PERCENT_INTERIOR")
            .put("cusp_projected_xy_mm",JSONArray().put(projectedCuspX).put(projectedCuspY))
            .put("cusp_top_count",topCount)
            .put("radial_band_method","EXPERIMENTAL_3_5_MM_SELECTED_FROM_TWO_PRIOR_CAPTURES")
            .put("radial_band_pair_count",selected.count)
            .put("radial_band_pair_rms_mm",selected.rms)
            .put("radial_band_pair_median_abs_error_mm",selected.mad)
            .put("radial_band_audit",bandAudit)
            .put("zero_method","FARTHEST_COHERENT_FIL_DEPTH_P95_MEDIAN9")
            .put("neural_zero_depth_mm",ref).put("relative_gain_heuristic",gain)
            .put("gain_method","GEOMETRIC_CAMERA_NORMAL_DISTANCE_DIVIDED_BY_FIL_REFERENCE_NEURAL_DEPTH")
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
            .put("paper_neural_samples_used",0).put("external_reference_used",false)
        val reportFile=file("spherical_fit.json");reportFile.writeText(fitReport.toString(2));register(reportFile)
        val elapsed=SystemClock.elapsedRealtime()-started
        return JSONObject().put("status","SPHERICAL_DEPTH_ESTIMATED_NOT_VALIDATED")
            .put("model",MODEL).put("inference_count",1).put("backend","LiteRT_CPU_4_THREADS")
            .put("load_ms",loadMs).put("inference_ms",inferMs).put("total_ms",elapsed)
            .put("authority",false).put("measured_z_count",0).put("estimated_z_count",lensCount)
            .put("fil_inside_count",lensCount).put("circle_grid_count",circleCount)
            .put("grid_width",G).put("grid_height",G).put("step_mm",STEP)
            .put("grid_origin_mm",JSONArray().put(-50).put(-50))
            .put("grid_order","row_major_X_right_Y_down_Z_toward_camera_relative")
            .put("grid_format","float32_little_endian_NaN_outside_FIL")
            .put("mask_format","uint8_0_outside_1_paper_2_FIL")
            .put("cloud_format","float32_LE_triplets_inside_FIL_row_major_XYZ")
            .put("model_input_rectified_crop",JSONArray().put(left).put(top).put(side).put(side))
            .put("model_input_mode","FULL_RECTIFIED_INTER_AREA").put("model_input_pixels",N)
            .put("heat_min_mm",lo).put("heat_max_mm",hi)
            .put("spherical_fit",fitReport)
            .put("cusp_origin_for_radial",curved)
            .put("xy_ray_correction_available",true)
            .put("pose_reprojection_px",PrecalBurstAudit3250.number3250(pose?.optDouble("reprojection_error_px")))
            .put("sagitta_measured",false).put("curve_base_measured",false)
            .put("limitations","Single RGB; FIL-only relative neural depth; heuristic gain; experimental 3-5 mm radial band selected from two prior captures; spherical assumption; relative support not absolute paper height; 0.5 mm grid sampling not sensor accuracy")
    }
}
