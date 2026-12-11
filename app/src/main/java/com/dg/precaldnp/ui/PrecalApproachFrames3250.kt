package com.dg.precaldnp.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** Bounded passive pre-shutter buffer. Only Y is copied, no extra capture or inference.
 * Intrinsics are mapped from the sensor into the actual oriented analysis buffer.
 * The production JPEG and its calibration remain independent.
 */
class PrecalApproachFrames3250 {
    data class Frame3250(val timestampNs:Long,val arrivalMs:Long,val width:Int,val height:Int,
        val gray:ByteArray,val k:DoubleArray,val sourceWidth:Int,val sourceHeight:Int,val rotation:Int,
        val guideCircleX:Double,val guideCircleY:Double,val guideCircleR:Double) {
        fun bitmap3250():Bitmap {
            val pixels=IntArray(gray.size){i->val v=gray[i].toInt() and 255
                (0xff shl 24) or (v shl 16) or (v shl 8) or v}
            return Bitmap.createBitmap(pixels,width,height,Bitmap.Config.ARGB_8888)
        }
        fun metadata3250()=JSONObject().put("source","PRE_SHUTTER_ANALYSIS_Y")
            .put("sensor_timestamp_ns",timestampNs).put("arrival_elapsed_ms",arrivalMs)
            .put("buffer_width_px",sourceWidth).put("buffer_height_px",sourceHeight)
            .put("rotation_degrees",rotation).put("decoded_width_px",width).put("decoded_height_px",height)
            .put("camera_matrix_decoded_row_major",JSONArray(k.toList()))
            .put("intrinsics_source","CAMERAX_SENSOR_TO_BUFFER_TRANSFORM")
            .put("guide_circle_oriented_px",JSONArray().put(guideCircleX).put(guideCircleY).put(guideCircleR))
    }
    private val frames=ArrayDeque<Frame3250>()
    private var lastMs=0L
    @Synchronized fun clear3250(){frames.clear();lastMs=0L}
    @Synchronized fun take3250():List<Frame3250>{
        val now=SystemClock.elapsedRealtime()
        val result=frames.filter{now-it.arrivalMs in 0L..8000L}
        clear3250();return result
    }
    @Synchronized fun offer3250(image:ImageProxy,fx:Double,fy:Double,cx:Double,cy:Double,
        circleX:Double,circleY:Double,circleR:Double){
        val now=SystemClock.elapsedRealtime()
        if(now-lastMs<250L)return
        val w=image.width;val h=image.height
        if(minOf(w,h)<720||w.toLong()*h>4_000_000L)return
        val rot=image.imageInfo.rotationDegrees
        if(rot !in listOf(0,90,180,270))return
        // A full buffer, including pixels outside the viewport crop, is used.
        // Its transformation is defined in that same buffer coordinate system.
        val p=floatArrayOf(cx.toFloat(),cy.toFloat(),(cx+fx).toFloat(),cy.toFloat(),cx.toFloat(),(cy+fy).toFloat())
        image.imageInfo.sensorToBufferTransformMatrix.mapPoints(p)
        fun orient(x:Double,y:Double):Pair<Double,Double> = when(rot){
            90 -> (h-1.0-y) to x
            180 -> (w-1.0-x) to (h-1.0-y)
            270 -> y to (w-1.0-x)
            else -> x to y
        }
        val c=orient(p[0].toDouble(),p[1].toDouble())
        val a=orient(p[2].toDouble(),p[3].toDouble())
        val b=orient(p[4].toDouble(),p[5].toDouble())
        val ax=a.first-c.first;val ay=a.second-c.second
        val bx=b.first-c.first;val by=b.second-c.second
        val fX=max(abs(ax),abs(bx));val fY=max(abs(ay),abs(by))
        if(!fX.isFinite()||!fY.isFinite()||fX<=0||fY<=0)return
        // Only axis-aligned rotations/scales are supported, no skew or mirror.
        if(minOf(abs(ax),abs(bx))>0.001*fX||minOf(abs(ay),abs(by))>0.001*fY||
            ax*by-ay*bx<=0)return
        val ow=if(rot==90||rot==270)h else w
        val oh=if(rot==90||rot==270)w else h
        if(c.first !in 0.0..ow.toDouble()||c.second !in 0.0..oh.toDouble())return
        val guide=orient(circleX,circleY)
        if(!circleR.isFinite()||circleR<60||guide.first-circleR<4||guide.second-circleR<4||
            guide.first+circleR>=ow-4||guide.second+circleR>=oh-4)return
        val previous=frames.lastOrNull()
        val diverse=previous==null||hypot(guide.first-previous.guideCircleX,guide.second-previous.guideCircleY)>=8||
            abs(circleR-previous.guideCircleR)>=3
        if(!diverse&&now-lastMs<900L)return
        val plane=image.planes.firstOrNull()?:return
        val buffer=plane.buffer.duplicate();val base=buffer.position()
        val rs=plane.rowStride;val ps=plane.pixelStride
        if(rs<=0||ps<=0||base.toLong()+(h-1L)*rs+(w-1L)*ps>=buffer.limit())return
        val raw=ByteArray(w*h)
        if(ps==1){
            for(y in 0 until h){buffer.position(base+y*rs);buffer.get(raw,y*w,w)}
        }else{
            for(y in 0 until h)for(x in 0 until w)raw[y*w+x]=buffer.get(base+y*rs+x*ps)
        }
        val gray=if(rot==0)raw else ByteArray(raw.size).also{out->
            for(y in 0 until h)for(x in 0 until w){
                val i=when(rot){90->x*ow+(h-1-y);180->(h-1-y)*ow+(w-1-x)
                    else->(w-1-x)*ow+y}
                out[i]=raw[y*w+x]
            }
        }
        val k=doubleArrayOf(fX,0.0,c.first,0.0,fY,c.second,0.0,0.0,1.0)
        frames.addLast(Frame3250(image.imageInfo.timestamp,now,ow,oh,gray,k,w,h,rot,guide.first,guide.second,circleR))
        lastMs=now
        while(frames.isNotEmpty()&&now-frames.first().arrivalMs>8000L)frames.removeFirst()
        // Preserve geometrically distinct views rather than just the most recent.
        // Keep both ends of the trajectory; evict the most redundant interior.
        while(frames.size>12){
            val q=frames.toList()
            fun dist(a:Frame3250,b:Frame3250)=hypot(hypot(a.guideCircleX-b.guideCircleX,
                a.guideCircleY-b.guideCircleY),2*(a.guideCircleR-b.guideCircleR))
            val i=(1 until q.lastIndex).minByOrNull{j->q.indices.filter{it!=j}.minOf{k->dist(q[j],q[k])}}!!
            frames.removeAt(i)
        }
    }
}
