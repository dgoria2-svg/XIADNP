package com.dg.precaldnp.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.util.Log
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

/** V6: same-still anatomy exclusion for pose only; no inflator or sweep. */
internal object FacePoseAnatomy3250 {
    private const val TAG = "FACE_POSE_ANATOMY3250"

    /** Polygons arrive in GLOBAL full-image coordinates; evidence is ROI-local. */
    private fun raster3250(roi: Rect, polys: List<List<PointF>>): Pair<ByteArray, Int> {
        val w=roi.width(); val h=roi.height()
        val image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        var count=0
        try {
            val canvas=Canvas(image)
            canvas.drawColor(Color.BLACK)
            val paint=Paint().apply { color=Color.WHITE; style=Paint.Style.FILL; isAntiAlias=false }
            for(poly in polys) {
                val valid=poly.filter { it.x.isFinite() && it.y.isFinite() }
                if(valid.size<3)continue
                count++
                val path=Path()
                path.moveTo(valid[0].x-roi.left,valid[0].y-roi.top)
                for(i in 1 until valid.size)path.lineTo(valid[i].x-roi.left,valid[i].y-roi.top)
                path.close()
                canvas.drawPath(path,paint)
            }
            val data=IntArray(w*h)
            image.getPixels(data,0,w,0,0,w,h)
            return ByteArray(data.size) { if((data[it] and 255)!=0) 1 else 0 } to count
        } finally { image.recycle() }
    }

    /**
     * Active pose evidence: use the same still landmarks, exclude actual RGB
     * pixels inside eye AND brow polygons, then rebuild the distance field.
     * Keep original evidence untouched for post-fit/manual and diagnostics.
     * No dilation in this first controlled experiment: overlap with rim may
     * remove valid evidence, so audit coverage rather than invent edges.
     */
    fun poseEvidence3250(
        source:WorkMaskRgbEvidence3250.Evidence3250,
        eyes:List<List<PointF>>,brows:List<List<PointF>>
    ):WorkMaskRgbEvidence3250.Evidence3250 {
        val roi=source.roi3250
        val w=roi.width();val h=roi.height();val n=w*h
        val (eyeMask,eyeCount)=raster3250(roi,eyes)
        val (browMask,browCount)=raster3250(roi,brows)
        require(eyeMask.size==n&&browMask.size==n&&source.edges3250.size==n)
        val hasEye=eyeMask.any{it.toInt()!=0}
        val hasBrow=browMask.any{it.toInt()!=0}
        if(!hasEye&&!hasBrow){
            Log.w(TAG,"stage=POSE_ANATOMY_UNAVAILABLE reason=NO_VALID_LANDMARK_MASKS commercialOriginalRgb=true")
            return source
        }
        val edges=source.edges3250.copyOf()
        var removedEye=0;var removedBrow=0
        for(i in edges.indices){
            if(edges[i].toInt()==0)continue
            if(eyeMask[i].toInt()!=0){edges[i]=0;removedEye++}
            else if(browMask[i].toInt()!=0){edges[i]=0;removedBrow++}
        }
        val surviving=source.edgeCount3250-removedEye-removedBrow
        if(surviving<32){
            Log.w(TAG,"stage=POSE_ANATOMY_UNAVAILABLE reason=INSUFFICIENT_FILTERED_RGB "+
                "surviving=$surviving commercialOriginalRgb=true")
            return source
        }
        val input=Mat(h,w,CvType.CV_8UC1);val output=Mat()
        val distances=FloatArray(n)
        try{
            input.put(0,0,ByteArray(n){if(edges[it].toInt()!=0)0 else 255.toByte()})
            Imgproc.distanceTransform(input,output,Imgproc.DIST_L2,3)
            output.get(0,0,distances)
        }finally{input.release();output.release()}
        Log.i(TAG,"stage=POSE_ANATOMY_ACTIVE source=SAME_STILL_LANDMARKS "+
            "eyePolygons=$eyeCount browPolygons=$browCount eyeMaskActive=$hasEye browMaskActive=$hasBrow "+
            "rawEdges=${source.edgeCount3250} removedEye=$removedEye removedBrow=$removedBrow "+
            "surviving=$surviving hardEye=true hardBrow=true dilationPx=0 distanceFieldRebuilt=true "+
            "filUnchanged=true originalEvidencePreserved=true")
        return source.copy(edges3250=edges,distances3250=distances,
            eyeVeto3250=eyeMask,browVeto3250=browMask,edgeCount3250=surviving)
    }

}
