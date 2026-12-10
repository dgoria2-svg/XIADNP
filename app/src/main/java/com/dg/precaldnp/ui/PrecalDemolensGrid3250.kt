package com.dg.precaldnp.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/**
 * Diagnostics only: exact FIL winner, calibrated paper grid and single-image
 * XZ projection hypotheses. Nothing here supplies measured depth or changes FIL.
 */
object PrecalDemolensGrid3250 {
    private const val STEP = 0.1
    private const val RADIUS = 50.0
    private const val SCALE = 20f // render 0.1 mm as 2 pixels, not sensor resolution
    private const val SIDE = 2001

    fun save3250(
        rectified: Bitmap, depth: JSONObject, winnerRow: JSONObject,
        binary: File?, directory: File, entries: MutableMap<String, File>
    ): JSONObject {
        val report = JSONObject().put("step_mm", STEP).put("radius_mm", RADIUS)
            .put("authority", false).put("measured_z_count", 0)
            .put("sagitta_mm", JSONObject.NULL).put("thickness_mm", JSONObject.NULL)
            .put("xz_hypothesis_z_min_mm",0.0).put("xz_hypothesis_z_max_mm",15.0)
            .put("xz_hypothesis_only",true)
        check(depth.optInt("point_count")==800) {"FIL_800_REQUIRED"}
        val circle=depth.getJSONArray("circle_center_rectified_px")
        val cx=circle.getDouble(0); val cy=circle.getDouble(1)
        val ppm=depth.getDouble("px_per_mm")
        check(ppm.isFinite() && ppm>0)
        val points=depth.getJSONArray("points")
        val box=depth.getJSONArray("box_center_paper_mm")
        val cutY=box.getDouble(1)
        val prefix="demolens/"
        fun save(name:String, bmp:Bitmap) {
            val f=File(directory,name)
            try {
                f.outputStream().use { check(bmp.compress(Bitmap.CompressFormat.PNG,100,it)) {"PNG_WRITE_FAILED"} }
                entries[prefix+name]=f
            } finally { bmp.recycle() }
        }
        val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        fun mapX(x:Double)=(1000+x*SCALE).toFloat()
        fun mapY(y:Double)=(1000+y*SCALE).toFloat()
        val lensPath=Path()
        for(i in 0 until points.length()){
            val q=points.getJSONObject(i)
            val x=mapX(q.getDouble("paper_x_mm"));val y=mapY(q.getDouble("paper_y_mm"))
            if(i==0)lensPath.moveTo(x,y)else lensPath.lineTo(x,y)
        }
        lensPath.close()
        val circlePath=Path().apply{addCircle(1000f,1000f,1000f,Path.Direction.CW)}
        fun circleImage(src:Bitmap, ox:Double, oy:Double, overlay:Boolean):Bitmap {
            val out=Bitmap.createBitmap(SIDE,SIDE,Bitmap.Config.ARGB_8888)
            val c=Canvas(out)
            c.drawColor(Color.BLACK)
            c.save(); c.clipPath(circlePath)
            val factor=SCALE/ppm
            val left=1000.0-(cx-ox)*factor;val top=1000.0-(cy-oy)*factor
            p.color=Color.WHITE;p.alpha=255
            c.drawBitmap(src,null,RectF(left.toFloat(),top.toFloat(),
                (left+src.width*factor).toFloat(),(top+src.height*factor).toFloat()),p)
            if(overlay){
                // Exact virtual spacing; major lines make the dense grid readable.
                for(i in -500..500){
                    val v=1000f+i*2f
                    p.color=if(i%10==0)Color.argb(100,80,190,255)else Color.argb(28,80,190,255)
                    p.strokeWidth=if(i%10==0)1.2f else 0.6f
                    c.drawLine(v,0f,v,2000f,p);c.drawLine(0f,v,2000f,v,p)
                }
                p.color=Color.CYAN;p.style=Paint.Style.STROKE;p.strokeWidth=3f
                c.drawPath(lensPath,p);p.style=Paint.Style.FILL
                p.color=Color.YELLOW;p.strokeWidth=2f
                c.drawLine(0f,mapY(cutY),2000f,mapY(cutY),p)
                p.color=Color.MAGENTA;c.drawCircle(mapX(box.getDouble(0)),mapY(cutY),6f,p)
                p.color=Color.CYAN
                for(i in 0 until points.length()){
                    val q=points.getJSONObject(i)
                    c.drawCircle(mapX(q.getDouble("paper_x_mm")),mapY(q.getDouble("paper_y_mm")),1.5f,p)
                }
            }
            c.restore()
            p.color=Color.WHITE;p.style=Paint.Style.STROKE;p.strokeWidth=2f
            c.drawCircle(1000f,1000f,998f,p);p.style=Paint.Style.FILL
            return out
        }
        save("winner_rgb_circle.png",circleImage(rectified,0.0,0.0,false))
        save("winner_rgb_fil_grid.png",circleImage(rectified,0.0,0.0,true))
        val work=winnerRow.optJSONObject("work_area")
        if(binary!=null && work!=null){
            val origin=work.getJSONArray("origin_in_measurement_rectified_px")
            val bmp=BitmapFactory.decodeFile(binary.absolutePath)
            if(bmp!=null)try {
                save("winner_binary_circle.png",circleImage(bmp,origin.getDouble(0),origin.getDouble(1),false))
                save("winner_binary_fil_grid.png",circleImage(bmp,origin.getDouble(0),origin.getDouble(1),true))
            }finally{bmp.recycle()}
        }
        // Horizontal cut through BOX Y. Intersect actual production polygon.
        val crossings=ArrayList<Double>()
        for(i in 0 until points.length()){
            val a=points.getJSONObject(i);val b=points.getJSONObject((i+1)%points.length())
            val ay=a.getDouble("paper_y_mm");val by=b.getDouble("paper_y_mm")
            if((ay>cutY)==(by>cutY))continue
            val ax=a.getDouble("paper_x_mm");val bx=b.getDouble("paper_x_mm")
            crossings.add(ax+(cutY-ay)*(bx-ax)/(by-ay))
        }
        crossings.sort()
        fun inside(x:Double)=crossings.count{it<=x}%2==1
        fun rgbAt(x:Double,y:Double):Int? {
            val u=cx+x*ppm;val v=cy+y*ppm
            if(!u.isFinite()||!v.isFinite()||u<0||v<0||u>=rectified.width-1||v>=rectified.height-1)return null
            // Bilinear interpolation: subpixel sampling, not new optical resolution.
            val ix=floor(u).toInt();val iy=floor(v).toInt()
            val a=u-ix;val b=v-iy
            val c00=rectified.getPixel(ix,iy);val c10=rectified.getPixel(ix+1,iy)
            val c01=rectified.getPixel(ix,iy+1);val c11=rectified.getPixel(ix+1,iy+1)
            fun ch(shift:Int):Int {
                fun v(c:Int)=(c shr shift) and 255
                return ((1-a)*(1-b)*v(c00)+a*(1-b)*v(c10)+(1-a)*b*v(c01)+a*b*v(c11)).toInt().coerceIn(0,255)
            }
            return Color.rgb(ch(16),ch(8),ch(0))
        }
        val csv=File(directory,"winner_xz_profile.csv")
        csv.bufferedWriter().use{w->
            w.appendLine("x_paper_projection_mm,y_paper_projection_mm,inside_fil,red,green,blue,z_observed_mm")
            for(i in -500..500){
                val x=i*STEP
                if(x*x+cutY*cutY>RADIUS*RADIUS)continue
                val rgb=rgbAt(x,cutY)?:continue
                w.appendLine(String.format(Locale.US,"%.1f,%.6f,%s,%d,%d,%d,",x,cutY,inside(x),
                    Color.red(rgb),Color.green(rgb),Color.blue(rgb)))
            }
        }
        entries[prefix+csv.name]=csv
        report.put("cut_y_paper_mm",cutY)
            .put("fil_intersections_x_paper_mm",JSONArray().apply{crossings.forEach{put(it)}})
            .put("profile_csv",prefix+csv.name)
        // Project each virtual XZ cell into the *same* rectified photograph.
        // The camera centre from the existing pose is expressed in the circle
        // grid using the known 150-mm marker square. No pose-quality assumption.
        val pose=winnerRow.optJSONObject("pose")
        val geom=winnerRow.optJSONObject("geometry")
        val r=pose?.optJSONArray("rotation_row_major")
        val t=pose?.optJSONArray("translation_mm")
        val targets=geom?.optJSONArray("markers_target_px")
        if(pose?.optBoolean("valid")==true && r?.length()==9 && t?.length()==3 && targets?.length()==4){
            val center=DoubleArray(3){i->-(0..2).sumOf{j->r.getDouble(j*3+i)*t.getDouble(j)}}
            val tl=targets.getJSONArray(0);val tr=targets.getJSONArray(1);val bl=targets.getJSONArray(3)
            val mx=(tl.getDouble(0)+tr.getDouble(0))/2.0
            val my=(tl.getDouble(1)+bl.getDouble(1))/2.0
            val sx=(tr.getDouble(0)-tl.getDouble(0))/150.0
            val sy=(bl.getDouble(1)-tl.getDouble(1))/150.0
            val cameraX=(mx+center[0]*sx-cx)/ppm
            val cameraY=(my-center[1]*sy-cy)/ppm
            val cameraZ=abs(center[2])
            if(cameraX.isFinite()&&cameraY.isFinite()&&cameraZ.isFinite()&&cameraZ>15.0){
                val w=1001;val h=151;val pixels=IntArray(w*h){Color.BLACK}
                for(j in 0 until h){
                    val z=(h-1-j)*STEP;val ratio=cameraZ/(cameraZ-z)
                    for(i in 0 until w){
                        val x=(i-500)*STEP
                        val px=cameraX+(x-cameraX)*ratio
                        val py=cameraY+(cutY-cameraY)*ratio
                        if(px*px+py*py>RADIUS*RADIUS)continue
                        pixels[j*w+i]=rgbAt(px,py)?:Color.BLACK
                    }
                }
                val raw=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888)
                val preview=Bitmap.createBitmap(2080,420,Bitmap.Config.ARGB_8888)
                val cv=Canvas(preview)
                cv.drawColor(Color.rgb(20,24,29))
                p.color=Color.WHITE;p.isFilterBitmap=false
                cv.drawBitmap(raw,null,RectF(40f,34f,2042f,336f),p)
                p.isFilterBitmap=true
                save("winner_xz_projection_samples.png",raw)
                for(i in 0..100){
                    val x=40f+i*20f;p.color=Color.argb(75,120,200,255);p.strokeWidth=1f
                    cv.drawLine(x,34f,x,336f,p)
                }
                for(i in 0..15){
                    val y=336f-i*20f;p.color=Color.argb(90,120,200,255)
                    cv.drawLine(40f,y,2042f,y,p)
                }
                p.color=Color.YELLOW;p.strokeWidth=2f;cv.drawLine(40f,336f,2042f,336f,p)
                p.color=Color.CYAN
                crossings.forEach{x->cv.drawCircle((40+(x+50)*20).toFloat(),336f,5f,p)}
                p.color=Color.WHITE;p.textSize=22f
                cv.drawText("XZ virtual 0.1 mm | RGB proyectado | Z NO MEDIDO",40f,25f,p)
                cv.drawText("Z=0 papel | celeste: cruces FIL proyectados | X -50 a +50 mm",40f,372f,p)
                cv.drawText("Z 0 a 15 mm: hipotesis, no mapa de profundidad",40f,401f,p)
                save("winner_xz_grid.png",preview)
                report.put("xz_status","PROJECTED_SINGLE_IMAGE_HYPOTHESES_ONLY")
                    .put("pose_reprojection_px",pose.optDouble("reprojection_error_px").let{PrecalBurstAudit3250.number3250(it)})
                    .put("camera_center_circle_grid_mm",JSONArray().put(cameraX).put(cameraY).put(cameraZ))
            }else report.put("xz_status","INVALID_CAMERA_CENTER")
        }else report.put("xz_status","WINNER_POSE_UNAVAILABLE")
        return report.put("status","GRID_EXPORTED_Z_NOT_OBSERVED")
            .put("files",JSONArray().apply{entries.keys.filter{it.startsWith(prefix)}.forEach{put(it)}})
    }
}
