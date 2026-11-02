package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.Rect
import com.dg.precaldnp.vision.DnpRgbHvScoreIdentifier3250
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** Existing Di Zenzo + Lab residual/normal-transition rules, gated by workMask.
 * No projected Precal pixels enter the evidence. RGB gradients precede masking. */
internal object WorkMaskRgbEvidence3250 {
    data class Evidence3250(val roi3250: Rect, val mask3250: ByteArray,
        val edges3250: ByteArray, val distances3250: FloatArray, val angles3250: FloatArray,
        val threshold3250: Float, val edgeCount3250: Int,
        val rgbP99Magnitude3250:Float=Float.NaN,
        val eyeVeto3250:ByteArray=byteArrayOf(), val browVeto3250:ByteArray=byteArrayOf())

    fun build3250(ctx: Context, inputRoi:WorkMaskRoiInput3250, work: OpenCvWorkMaskAudit3250.Work3250,
        eyes: List<List<PointF>>, brows: List<List<PointF>>): Evidence3250 {
        val roi=inputRoi.boundsGlobal3250; val crop=inputRoi.rgb3250
        val w=crop.width;val h=crop.height;val n=w*h
        require(roi==work.roi3250&&roi.width()==w&&roi.height()==h&&
            work.mask3250.size==n&&work.raw3250.size==n) {"WORKMATCH_RGB_MASK_ROI_MISMATCH"}
        val scores=DnpRgbHvScoreIdentifier3250.buildFromCrop3250(ctx,crop,"WORKMASK",includeControl3250=false)
        check(scores.width3250==w&&scores.height3250==h) {"WORKMATCH_RGB_SCORE_GRID_MISMATCH"}
        fun anatomical(polys:List<List<PointF>>):ByteArray {
            val m=Mat.zeros(h,w,org.opencv.core.CvType.CV_8U)
            try {
                for(poly in polys) if(poly.size>=3) {
                    val p=MatOfPoint(*poly.map { Point((it.x-roi.left).toDouble(),(it.y-roi.top).toDouble()) }.toTypedArray())
                    try { Imgproc.fillPoly(m,listOf(p),Scalar(255.0)) } finally { p.release() }
                }
                return ByteArray(n).also { m.get(0,0,it) }
            } finally { m.release() }
        }
        val hard=anatomical(eyes);val brow=anatomical(brows)
        val input=Mat();val rgb=Mat();val lab=Mat();val background=Mat()
        val inverse=Mat();val distance=Mat()
        try {
            Utils.bitmapToMat(crop,input)
            Imgproc.cvtColor(input,rgb,Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgb,lab,Imgproc.COLOR_RGB2Lab)
            val k=((work.pdPx3250*.16f).roundToInt().coerceIn(5,25) or 1)
            Imgproc.medianBlur(lab,background,k)
            val raw=ByteArray(n*3);val bg=ByteArray(n*3)
            lab.get(0,0,raw);background.get(0,0,bg)
            val residual=FloatArray(n);val valid=ArrayList<Float>()
            for(i in 0 until n) {
                val at=i*3
                val dl=(raw[at].toInt() and 255)-(bg[at].toInt() and 255)
                val da=((raw[at+1].toInt() and 255)-(bg[at+1].toInt() and 255))*1.5
                val db=((raw[at+2].toInt() and 255)-(bg[at+2].toInt() and 255))*1.5
                residual[i]=hypot(dl.toDouble(),hypot(da,db)).toFloat()
                if(hard[i].toInt()==0&&brow[i].toInt()==0)valid.add(residual[i])
            }
            require(valid.size>=100) { "WORKMATCH_RGB_TOO_FEW_PIXELS" }
            valid.sort()
            val threshold=max(12f,max(valid[valid.size/2]*2.2f,valid[valid.size*8/10]*1.10f))
            fun delta(a:Int,b:Int):Float {
                val aa=a*3;val bb=b*3
                return hypot(((raw[aa].toInt() and 255)-(raw[bb].toInt() and 255)).toDouble(),
                    hypot(((raw[aa+1].toInt() and 255)-(raw[bb+1].toInt() and 255))*1.5,
                        ((raw[aa+2].toInt() and 255)-(raw[bb+2].toInt() and 255))*1.5)).toFloat()
            }
            val candidate=ByteArray(n)
            for(y in 4 until h-4)for(x in 4 until w-4) {
                val i=y*w+x
                if(hard[i].toInt()!=0)continue
                val theta=Math.toRadians(scores.orientationDeg3250[i].toDouble())
                val nx=cos(theta).toFloat();val ny=sin(theta).toFloat()
                val dir=(abs(ny)*(scores.hScoreU83250[i].toInt() and 255)/255f+
                    abs(nx)*(scores.vScoreU83250[i].toInt() and 255)/255f).coerceIn(0f,1f)
                var sum=0f;var count=0
                for(d in 2..4) {
                    val a=(y+ny*d).roundToInt()*w+(x+nx*d).roundToInt()
                    val b=(y-ny*d).roundToInt()*w+(x-nx*d).roundToInt()
                    if(hard[a].toInt()==0&&hard[b].toInt()==0) { sum+=delta(a,b);count++ }
                }
                if(count==0)continue
                val local=(residual[i]/(threshold*2f)).coerceIn(0f,1f)
                val transition=(sum/count/(threshold*2f)).coerceIn(0f,1f)
                val score=(local*.25f+dir*.35f+transition*.40f)*(if(brow[i].toInt()!=0).5f else 1f)
                if(local>=.35f&&dir>=.12f&&transition>=.12f&&score>=.36f)candidate[i]=1
            }
            // Same 8-neighbour component rule as the RGB material diagnostic.
            val edge=ByteArray(n);val seen=BooleanArray(n);val stack=IntArray(n)
            for(seed in 0 until n)if(candidate[seed].toInt()!=0&&!seen[seed]) {
                var used=1;var cursor=0;stack[0]=seed;seen[seed]=true
                var loX=w;var hiX=0;var loY=h;var hiY=0;var browCount=0
                while(cursor<used) {
                    val at=stack[cursor++];val x=at%w;val y=at/w
                    loX=min(loX,x);hiX=max(hiX,x);loY=min(loY,y);hiY=max(hiY,y)
                    if(brow[at].toInt()!=0)browCount++
                    for(dy in -1..1)for(dx in -1..1) {
                        val xx=x+dx;val yy=y+dy
                        if(xx !in 0 until w||yy !in 0 until h)continue
                        val next=yy*w+xx
                        if(!seen[next]&&candidate[next].toInt()!=0) { seen[next]=true;stack[used++]=next }
                    }
                }
                if(used>=12&&max(hiX-loX+1,hiY-loY+1)>=12&&browCount.toFloat()/used<.65f)
                    for(j in 0 until used)if(brow[stack[j]].toInt()==0)edge[stack[j]]=255.toByte()
            }
            val edgeCount=edge.count { it.toInt()!=0 }
            val outsideCount=edge.indices.count { edge[it].toInt()!=0 && work.mask3250[it].toInt()==0 }
            android.util.Log.i("Precal/WorkMatch", "phase=RGB_SOFT_PRIOR edgePixels=$edgeCount outsideMaskEdges=$outsideCount roiPixels=$n maskIsHardGate=false")
            require(edgeCount>=32) { "WORKMATCH_NO_RGB_EDGES" }
            inverse.create(h,w,org.opencv.core.CvType.CV_8U)
            inverse.put(0,0,ByteArray(n) { if(edge[it].toInt()!=0)0 else 255.toByte() })
            Imgproc.distanceTransform(inverse,distance,Imgproc.DIST_L2,3)
            val field=FloatArray(n);distance.get(0,0,field)
            return Evidence3250(roi,work.mask3250,edge,field,scores.orientationDeg3250,threshold,edgeCount,scores.p99Magnitude3250,hard,brow)
        } finally {
            listOf(distance,inverse,background,lab,rgb,input).forEach { it.release() }
        }
    }
}
