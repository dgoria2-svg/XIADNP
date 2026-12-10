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

/** One metric depth inference, then paper normalization and exact FIL crop.
 * No invented sagitta, no second view, no fit to a predetermined lens shape.
 * Neural estimates are experimental, not metrologically certified. */
object PrecalDemolensGrid3250 {
    private const val MODEL = "Depth-Anything-V2-Metric-Hypersim-Small-fp32.tflite"
    private const val N = 518
    private const val G = 1001
    private const val STEP = 0.1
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
            val x=(500+xs[i]*10).toFloat();val y=(500+ys[i]*10).toFloat()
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
        // Real rectified RGB crop, with 5 mm context around the complete circle.
        val side=ceil(110*ppm).toInt()
        val left=floor(cx-side/2.0).toInt(); val top=floor(cy-side/2.0).toInt()
        check(left>=0&&top>=0&&left+side<=rectified.width&&top+side<=rectified.height){"CIRCLE_CROP_NOT_OBSERVED"}
        val crop=Bitmap.createBitmap(rectified,left,top,side,side)
        val modelBitmap=Bitmap.createBitmap(N,N,Bitmap.Config.ARGB_8888)
        val src=Mat(); val resized=Mat()
        try{
            Utils.bitmapToMat(crop,src)
            Imgproc.resize(src,resized,Size(N.toDouble(),N.toDouble()),0.0,0.0,Imgproc.INTER_CUBIC)
            Utils.matToBitmap(resized,modelBitmap)
        }finally{src.release();resized.release()}
        val colors=IntArray(N*N)
        modelBitmap.getPixels(colors,0,N,0,0,N,N)
        modelBitmap.recycle()
        // Keep the exact input crop in the archive, no artificial black ring.
        png("winner_rgb_circle.png",crop)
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
        // Fit the paper to the neural depth values in a symmetric annulus fully
        // outside the FIL; no lens values participate in this normalization.
        val inner=max(35.0,xs.indices.maxOf{hypot(xs[it],ys[it])}+2.0)
        check(inner<46.0){"INSUFFICIENT_PAPER_ANNULUS"}
        var sum=0.0;var sx=0.0;var sy=0.0;var x2=0.0;var y2=0.0;var count=0
        for(j in -47..47)for(i in -47..47){
            val x=i.toDouble();val y=j.toDouble();val radius=hypot(x,y)
            if(radius<inner||radius>47.0)continue
            val d=sample(x,y);sum+=d;sx+=x*d;sy+=y*d;x2+=x*x;y2+=y*y;count++
        }
        check(count>100&&x2>0&&y2>0){"PAPER_SAMPLE_COUNT"}
        val a=sum/count;val bx=sx/x2;val by=sy/y2
        fun height(x:Double,y:Double)=a+bx*x+by*y-sample(x,y)
        var ss=0.0
        for(j in -47..47)for(i in -47..47){
            val x=i.toDouble();val y=j.toDouble();val radius=hypot(x,y)
            if(radius in inner..47.0){val h=height(x,y);ss+=h*h}
        }
        val paperRms=sqrt(ss/count)
        // Rasterize exact FIL only AFTER dense model inference.
        val maskBitmap=Bitmap.createBitmap(G,G,Bitmap.Config.ARGB_8888)
        Canvas(maskBitmap).drawPath(path,Paint().apply{color=Color.WHITE;isAntiAlias=false})
        val mask=IntArray(G*G)
        maskBitmap.getPixels(mask,0,G,0,0,G,G);maskBitmap.recycle()
        val z=FloatArray(G*G){Float.NaN}
        val classes=ByteArray(G*G) // 0 outside circle, 1 paper, 2 inside FIL
        var lensCount=0;var circleCount=0;var lo=Double.POSITIVE_INFINITY;var hi=Double.NEGATIVE_INFINITY
        var lensLo=Double.POSITIVE_INFINITY;var lensHi=Double.NEGATIVE_INFINITY
        for(j in 0 until G)for(i in 0 until G){
            val x=(i-500)*STEP;val y=(j-500)*STEP;val k=j*G+i
            if((i-500)*(i-500)+(j-500)*(j-500)>250000)continue
            val h=height(x,y);z[k]=h.toFloat();circleCount++
            lo=min(lo,h);hi=max(hi,h)
            if(mask[k]!=0){classes[k]=2;lensCount++;lensLo=min(lensLo,h);lensHi=max(lensHi,h)}
            else classes[k]=1
        }
        check(lensCount>0){"EMPTY_FIL_MASK"}
        // Candidate maximum uses only an interior point with a coherent 1 mm neighbourhood.
        var bestScore=Double.NEGATIVE_INFINITY;var best=-1
        for(j in 10 until G-10 step 5)for(i in 10 until G-10 step 5){
            val k=j*G+i;if(classes[k].toInt()!=2)continue
            var score=0.0;var ok=true
            for(dy in -10..10 step 5)for(dx in -10..10 step 5){
                val q=(j+dy)*G+i+dx
                if(classes[q].toInt()!=2)ok=false else score+=z[q]
            }
            if(ok&&score>bestScore){bestScore=score;best=k}
        }
        check(best>=0){"NO_INTERIOR_CUSP_CANDIDATE"}
        val cuspX=(best%G-500)*STEP;val cuspY=(best/G-500)*STEP;val cuspZ=z[best].toDouble()
        // Numeric grid: row-major, little-endian Float32, NaN outside circle.
        fun floats(name:String,values:FloatArray){
            val f=file(name);val b=ByteBuffer.allocate(values.size*4).order(ByteOrder.LITTLE_ENDIAN)
            b.asFloatBuffer().put(values);f.writeBytes(b.array());register(f)
        }
        floats("depth_model_raw_m_518x518.f32",raw)
        floats("depth_map_z_mm_1001x1001.f32",z)
        val maskFile=file("depth_mask_1001x1001.u8");maskFile.writeBytes(classes);register(maskFile)
        // Heatmap of actual inferred values, same fixed scale for full and cropped maps.
        // No manufactured curve or zeroing of paper residuals.
        val span=max(hi-lo,1e-9)
        val stops=intArrayOf(Color.rgb(25,38,150),Color.CYAN,Color.GREEN,Color.YELLOW,Color.RED)
        val lut=IntArray(256){k->
            val p=k/255.0*4;val i=floor(p).toInt().coerceAtMost(3);val f=p-i
            fun ch(s:Int)=((((stops[i] shr s) and 255)*(1-f)+((stops[i+1] shr s) and 255)*f).roundToInt())
            Color.rgb(ch(16),ch(8),ch(0))
        }
        fun heat(v:Double)=lut[(((v-lo)/span).coerceIn(0.0,1.0)*255).roundToInt()]
        fun map(onlyLens:Boolean):Bitmap{
            val pixels=IntArray(G*G){k->if(classes[k].toInt()==0||(onlyLens&&classes[k].toInt()!=2))Color.BLACK else heat(z[k].toDouble())}
            val b=Bitmap.createBitmap(G,G,Bitmap.Config.ARGB_8888)
            b.setPixels(pixels,0,G,0,0,G,G)
            val canvas=Canvas(b)
            canvas.drawPath(path,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;style=Paint.Style.STROKE;strokeWidth=2f})
            val x=(best%G).toFloat();val y=(best/G).toFloat()
            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;strokeWidth=2f}
            canvas.drawLine(x-8,y,x+8,y,paint);canvas.drawLine(x,y-8,x,y+8,paint)
            val labeled=Bitmap.createBitmap(G,G+65,Bitmap.Config.ARGB_8888)
            val lc=Canvas(labeled);lc.drawColor(Color.BLACK);lc.drawBitmap(b,0f,0f,null);b.recycle()
            for(i in 0 until 256){
                paint.color=lut[i]
                lc.drawRect(25f+i*3.72f,G+5f,25f+(i+1)*3.72f,G+23f,paint)
            }
            paint.color=Color.WHITE;paint.textSize=21f
            lc.drawText(String.format(Locale.US,"%.2f mm",lo),25f,G+49f,paint)
            val maxText=String.format(Locale.US,"%.2f mm",hi)
            lc.drawText(maxText,G-25f-paint.measureText(maxText),G+49f,paint)
            val label="Z ESTIMADO / plano papel = 0"
            lc.drawText(label,(G-paint.measureText(label))/2,G+49f,paint)
            return labeled
        }
        png("depth_map_circle.png",map(false));png("depth_map_demolens.png",map(true))
        // Paper-projected XY retained, Z estimated. Correct XY along the camera ray
        // only when the existing pose is available; keep both sets explicitly.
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
        val apex=xy(cuspX,cuspY,cuspZ)
        val fil=file("FIL800_XYZ_estimated.csv")
        fil.bufferedWriter().use{w->
            w.appendLine("index,r_original_mm,x_paper_mm,y_paper_mm,z_estimated_mm,x_surface_estimated_mm,y_surface_estimated_mm,r_from_cusp_estimated_mm,drop_from_cusp_mm")
            for(i in xs.indices){
                val h=height(xs[i],ys[i]);val p=xy(xs[i],ys[i],h)
                val radial=if(p!=null&&apex!=null)hypot(p.first-apex.first,p.second-apex.second)else null
                fun fmt(v:Double?)=if(v!=null)String.format(Locale.US,"%.6f",v)else ""
                w.appendLine(listOf(i.toString(),fmt(points.getJSONObject(i).getDouble("r_mm")),fmt(xs[i]),fmt(ys[i]),fmt(h),fmt(p?.first),fmt(p?.second),fmt(radial),fmt(cuspZ-h)).joinToString(","))
            }
        };register(fil)
        // Dense crop in binary: one triple per inside-FIL grid node, no text/JSON expansion.
        val cloud=file("demolens_xyz_estimated.f32")
        val xyz=ByteBuffer.allocate(lensCount*12).order(ByteOrder.LITTLE_ENDIAN)
        for(k in classes.indices)if(classes[k].toInt()==2){
            val x=(k%G-500)*STEP;val y=(k/G-500)*STEP;val h=z[k].toDouble();val p=xy(x,y,h)
            xyz.putFloat(p?.first?.toFloat()?:Float.NaN);xyz.putFloat(p?.second?.toFloat()?:Float.NaN);xyz.putFloat(z[k])
        }
        cloud.writeBytes(xyz.array());register(cloud)
        val elapsed=SystemClock.elapsedRealtime()-started
        return JSONObject().put("status","DENSE_DEPTH_ESTIMATED_NOT_VALIDATED")
            .put("model",MODEL).put("inference_count",1).put("backend","LiteRT_CPU_4_THREADS")
            .put("load_ms",loadMs).put("inference_ms",inferMs).put("total_ms",elapsed)
            .put("authority",false).put("measured_z_count",0).put("estimated_z_count",circleCount)
            .put("fil_inside_count",lensCount).put("grid_width",G).put("grid_height",G).put("step_mm",STEP)
            .put("grid_origin_mm",JSONArray().put(-50).put(-50))
            .put("grid_order","row_major_X_right_Y_down_Z_toward_camera_approx")
            .put("grid_format","float32_little_endian_NaN_outside_circle")
            .put("mask_format","uint8_0_outside_1_paper_2_FIL")
            .put("cloud_format","float32_LE_triplets_inside_FIL_row_major_XYZ_NaN_XY_if_pose_unavailable")
            .put("model_input_rectified_crop",JSONArray().put(left).put(top).put(side).put(side))
            .put("model_input_pixels",N).put("paper_plane_model_mm",JSONArray().put(a).put(bx).put(by))
            .put("paper_annulus_inner_mm",inner).put("paper_annulus_outer_mm",47)
            .put("paper_rms_mm",paperRms).put("paper_samples",count)
            .put("heat_min_mm",lo).put("heat_max_mm",hi).put("lens_min_mm",lensLo).put("lens_max_mm",lensHi)
            .put("cusp_candidate_paper_xy_z_mm",JSONArray().put(cuspX).put(cuspY).put(cuspZ))
            .put("cusp_surface_xy_z_mm",apex?.let{JSONArray().put(it.first).put(it.second).put(cuspZ)}?:JSONObject.NULL)
            .put("cusp_origin_for_radial",true)
            .put("xy_ray_correction_available",camera!=null)
            .put("pose_reprojection_px",PrecalBurstAudit3250.number3250(pose?.optDouble("reprojection_error_px")))
            .put("sagitta_measured",false).put("curve_base_measured",false)
            .put("limitations","metric neural depth on rectified RGB; paper residual zero reference; true normal depth and transparent surface not validated; 0.1 mm interpolated sampling not sensor accuracy")
    }
}
