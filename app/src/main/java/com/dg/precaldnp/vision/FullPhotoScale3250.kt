package com.dg.precaldnp.vision

import java.io.Serializable
import kotlin.math.*

/** Full-photo geometry only: no pupil-span, ROI, target-distance or fit-scale fallback. */
object FullPhotoScale3250 {
    const val SOURCE3250="FULL_PHOTO_IRIS_11_7_ESTIMATE"
    data class Frame3250(val width3250:Int,val height3250:Int,val fx3250:Double,val fy3250:Double,
        val source3250:String,val timestamp3250:Long):Serializable {
        init {require(width3250>8&&height3250>8&&fx3250.isFinite()&&fy3250.isFinite()&&
            fx3250>0&&fy3250>0&&source3250.isNotBlank()) {"FULL_PHOTO_INVALID_INTRINSICS"}}
    }
    data class Relation3250(val precal3250:Frame3250,val face3250:Frame3250,
        val precalDepthMm3250:Double,val faceDepthMm3250:Double):Serializable {
        val precalPxmmX3250=precal3250.fx3250/precalDepthMm3250
        val precalPxmmY3250=precal3250.fy3250/precalDepthMm3250
        val facePxmmX3250=face3250.fx3250/faceDepthMm3250
        val facePxmmY3250=face3250.fy3250/faceDepthMm3250
        // One isotropic baseline preserves FIL/front proportions. Axis differences stay observable.
        val facePxmm3250=sqrt(facePxmmX3250*facePxmmY3250)
        val rawPhotoRatioX3250=facePxmmX3250/precalPxmmX3250
        val rawPhotoRatioY3250=facePxmmY3250/precalPxmmY3250
        val rawPhotoRatio3250=sqrt(rawPhotoRatioX3250*rawPhotoRatioY3250)
        val faceAxisRatio3250=facePxmmY3250/facePxmmX3250
        val faceWidthMm3250=face3250.width3250/facePxmmX3250
        val faceHeightMm3250=face3250.height3250/facePxmmY3250
        fun priorToFace3250(rectifiedPriorPxmm:Double):Double {
            require(rectifiedPriorPxmm.isFinite()&&rectifiedPriorPxmm>0) {"FULL_PHOTO_INVALID_PRIOR_SCALE"}
            return facePxmm3250/rectifiedPriorPxmm
        }
    }
    fun relate3250(precal:Frame3250,precalDepthMm:Double,face:Frame3250,faceDepthMm:Double):Relation3250 {
        require(listOf(precalDepthMm,faceDepthMm).all {it.isFinite()&&it>0}) {"FULL_PHOTO_INVALID_DEPTH"}
        return Relation3250(precal,face,precalDepthMm,faceDepthMm).also {
            require(listOf(it.facePxmm3250,it.rawPhotoRatio3250,it.faceWidthMm3250,it.faceHeightMm3250)
                .all {v->v.isFinite()&&v>0}) {"FULL_PHOTO_INVALID_SCALE"}
        }
    }
    fun irisDepth3250(frame:Frame3250,horizontalIrisPx:Double):Double {
        require(horizontalIrisPx.isFinite()&&horizontalIrisPx>1) {"FULL_PHOTO_NO_VALID_STILL_IRIS"}
        return frame.fx3250*11.7/horizontalIrisPx
    }
    data class K3250(val fx3250:Double,val fy3250:Double,val cx3250:Double,val cy3250:Double)
    /** Saved CameraX JPEG: centered sensor/stream aspect crop, viewport crop, EXIF rotation, decode resize. */
    fun decoded3250(sensorW:Int,sensorH:Int,fx:Double,fy:Double,cx:Double,cy:Double,
        bufferW:Int,bufferH:Int,left:Int,top:Int,right:Int,bottom:Int,rotation:Int,
        decodedW:Int,decodedH:Int):K3250 {
        require(sensorW>0&&sensorH>0&&bufferW>0&&bufferH>0&&left>=0&&top>=0&&
            right<=bufferW&&bottom<=bufferH&&right>left&&bottom>top&&decodedW>0&&decodedH>0&&
            listOf(fx,fy,cx,cy).all {it.isFinite()}&&fx>0&&fy>0) {"PRECAL_FULL_PHOTO_INVALID_MAPPING"}
        val scale=max(bufferW.toDouble()/sensorW,bufferH.toDouble()/sensorH)
        val x=cx*scale+(bufferW-sensorW*scale)/2-left
        val y=cy*scale+(bufferH-sensorH*scale)/2-top
        val w=right-left;val h=bottom-top;val rot=((rotation%360)+360)%360
        require(rot in listOf(0,90,180,270)) {"PRECAL_FULL_PHOTO_INVALID_ROTATION"}
        val k=when(rot) {
            0->K3250(fx*scale,fy*scale,x,y)
            90->K3250(fy*scale,fx*scale,h-y,x)
            180->K3250(fx*scale,fy*scale,w-x,h-y)
            else->K3250(fy*scale,fx*scale,y,w-x)
        }
        val sx=decodedW.toDouble()/if(rot==90||rot==270)h else w
        val sy=decodedH.toDouble()/if(rot==90||rot==270)w else h
        return K3250(k.fx3250*sx,k.fy3250*sy,k.cx3250*sx,k.cy3250*sy)
    }
    fun fromSensor3250(sensorWidth:Int,sensorHeight:Int,bufferWidth:Int,bufferHeight:Int,rotation:Int,
        fx:Double,fy:Double,sensorToBuffer:FloatArray,source:String,timestamp:Long):Frame3250 {
        require(sensorWidth>0&&sensorHeight>0&&bufferWidth>8&&bufferHeight>8&&
            fx.isFinite()&&fy.isFinite()&&fx>0&&fy>0&&sensorToBuffer.size==9&&
            sensorToBuffer.all {it.isFinite()}) {"FULL_PHOTO_INVALID_CAPTURE_TRANSFORM"}
        val m=sensorToBuffer
        require(abs(m[6])<1e-6&&abs(m[7])<1e-6&&abs(m[8]-1)<1e-6&&
            abs(m[0]*m[4]-m[1]*m[3])>1e-9) {"FULL_PHOTO_NON_AFFINE_CAPTURE_TRANSFORM"}
        val identity=floatArrayOf(1f,0f,0f,0f,1f,0f,0f,0f,1f)
        require(!m.contentEquals(identity)||(bufferWidth==sensorWidth&&bufferHeight==sensorHeight)) {
            "FULL_PHOTO_MISSING_SENSOR_TO_BUFFER_TRANSFORM"
        }
        val rot=((rotation%360)+360)%360
        require(rot in listOf(0,90,180,270)) {"FULL_PHOTO_INVALID_ROTATION"}
        // CameraX matrix carries actual sensor crop/zoom/stream scaling. Never apply zoom twice.
        val bx=hypot(m[0]*fx,m[1]*fy);val by=hypot(m[3]*fx,m[4]*fy)
        val swap=rot==90||rot==270
        return Frame3250(if(swap)bufferHeight else bufferWidth,if(swap)bufferWidth else bufferHeight,
            if(swap)by else bx,if(swap)bx else by,source,timestamp)
    }
}
