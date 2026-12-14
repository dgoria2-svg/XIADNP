package com.dg.precaldnp.vision

import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** Sheet coordinates relative to the centre of the printed 150 mm square.
 * Only the initial search for printed fiducials may look outside the sheet.
 * No paper edge, global histogram, or assumption about the table colour. */
internal object PrecalPaper3250 {
    private val centres = arrayOf(Point(-75.0,-75.0),Point(75.0,-75.0),
        Point(75.0,75.0),Point(-75.0,75.0))

    fun markers(gray:Mat):List<Point> {
        val b=Mat()
        val hierarchy=Mat()
        val contours=ArrayList<MatOfPoint>()
        val short=min(gray.cols(),gray.rows())
        val block=(short/26).coerceAtLeast(15) or 1
        try {
            Imgproc.adaptiveThreshold(gray,b,255.0,Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY_INV,block,8.0)
            Imgproc.findContours(b,contours,hierarchy,Imgproc.RETR_TREE,Imgproc.CHAIN_APPROX_SIMPLE)
            if(contours.isEmpty())return emptyList()
            val links=IntArray(contours.size*4)
            hierarchy.get(0,0,links)
            fun center(c:MatOfPoint):Point? {
                val m=Imgproc.moments(c)
                if(m.m00<=0)return null
                return Point(m.m10/m.m00,m.m01/m.m00)
            }
            val hits=ArrayList<Pair<Point,Double>>()
            for(i in contours.indices){
                val j=links[4*i+2]
                if(j<0)continue
                val c=contours[i]
                val r=Imgproc.boundingRect(c)
                if(min(r.width,r.height)<max(10,short/55) ||
                    max(r.width,r.height)>short*.18 || r.width.toDouble()/r.height !in .75..1.33)continue
                val area=Imgproc.contourArea(c)
                if(area<.55*r.width*r.height ||
                    Imgproc.contourArea(contours[j])/area !in .40.. .96)continue
                val p=center(c)?:continue
                // The black centre may follow tiny noise contours in RETR_TREE.
                // Keep the original area and centroid checks. Require one unique match.
                var k=links[4*j+2]
                var valid=0
                while(k>=0){
                    if(Imgproc.contourArea(contours[k])/area in .01.. .14){
                        val q=center(contours[k])
                        if(q!=null && hypot(p.x-q.x,p.y-q.y)<=.14*sqrt(area))valid++
                    }
                    k=links[4*k]
                }
                if(valid!=1)continue
                val curve=MatOfPoint2f(*c.toArray())
                val poly=MatOfPoint2f()
                try {
                    Imgproc.approxPolyDP(curve,poly,.035*Imgproc.arcLength(curve,true),true)
                    if(poly.rows()!=4)continue
                    val corners=MatOfPoint(*poly.toArray())
                    try { if(!Imgproc.isContourConvex(corners))continue } finally { corners.release() }
                } finally { curve.release();poly.release() }
                hits.add(p to sqrt(area))
            }
            // Require exactly one geometrically consistent group. Reject ambiguity.
            var result:List<Point>?=null
            val sorted=hits.sortedBy{it.first.y}
            for(a in sorted.indices)for(bi in a+1 until sorted.size){
                val top=listOf(sorted[a],sorted[bi]).sortedBy{it.first.x}
                val tl=top[0].first;val tr=top[1].first
                val span=tr.x-tl.x
                if(span<.25*short || abs(tl.y-tr.y)>.28*span ||
                    top.any{it.second/span !in .085.. .18})continue
                val lower=sorted.drop(bi+1).filter{
                    it.second/span in .085.. .18 && (it.first.y-tl.y)/span in .60..1.50
                }
                for(l in lower)for(r in lower){
                    val bl=l.first;val br=r.first
                    if(abs(bl.x-tl.x)>.36*span || abs(br.x-tr.x)>.36*span ||
                        abs(bl.y-br.y)>.28*span)continue
                    val pts=listOf(tl,tr,br,bl)
                    val sides=pts.indices.map{val p=pts[it];val q=pts[(it+1)%4];hypot(p.x-q.x,p.y-q.y)}
                    if(sides.min()<=0 || sides.max()/sides.min()>1.5)continue
                    if(result!=null)return emptyList()
                    result=pts
                }
            }
            return result?:emptyList()
        } finally {
            contours.forEach{it.release()};hierarchy.release();b.release()
        }
    }

    fun transform(marks:List<Point>,paperToImage:Boolean):Mat {
        require(marks.size==4)
        val src=MatOfPoint2f(*centres)
        val dst=MatOfPoint2f(*marks.toTypedArray())
        return try { if(paperToImage)Imgproc.getPerspectiveTransform(src,dst)
            else Imgproc.getPerspectiveTransform(dst,src)
        } finally { src.release();dst.release() }
    }

    // A4 inset by 5 mm. Square-only mode is invariant to the raw sensor rotation.
    fun mask(gray:Mat,marks:List<Point>,squareOnly:Boolean=false):Mat {
        val out=Mat.zeros(gray.size(),CvType.CV_8UC1)
        if(marks.size!=4)return out
        val x=if(squareOnly)86.0 else 100.0
        val top=if(squareOnly)-86.0 else -86.805
        val bottom=if(squareOnly)86.0 else 200.195
        val h=transform(marks,true)
        val box=MatOfPoint2f(Point(-x,top),Point(x,top),Point(x,bottom),Point(-x,bottom))
        val projected=MatOfPoint2f()
        try {
            Core.perspectiveTransform(box,projected,h)
            val poly=MatOfPoint(*projected.toArray().map{Point(round(it.x),round(it.y))}.toTypedArray())
            try { if(Imgproc.isContourConvex(poly))Imgproc.fillConvexPoly(out,poly,Scalar(255.0)) }
            finally {poly.release()}
            return out
        } finally { h.release();box.release();projected.release() }
    }

    /** Exclude the full Sobel footprint at the domain boundary before P99.8. */
    fun interior(domain:Mat):ByteArray {
        val valid=Mat()
        val kernel=Mat.ones(3,3,CvType.CV_8U)
        return try {
            Imgproc.erode(domain,valid,kernel)
            ByteArray(valid.rows()*valid.cols()).also{valid.get(0,0,it)}
        } finally {valid.release();kernel.release()}
    }

    /** Equalize only measured sheet pixels. The exterior is fixed independently of the table. */
    fun guide(gray:Mat):Boolean {
        val pts=markers(gray)
        if(pts.size!=4)return false
        val domain=mask(gray,pts,true)
        val selected=Mat();val values=Mat()
        try {
            // Equalization statistics are confined to the printed square region.
            val px=ByteArray(gray.rows()*gray.cols());gray.get(0,0,px)
            val valid=ByteArray(px.size);domain.get(0,0,valid)
            val n=Core.countNonZero(domain)
            if(n==0)return false
            val data=ByteArray(n)
            var j=0
            for(i in px.indices)if(valid[i].toInt()!=0)data[j++]=px[i]
            selected.create(1,n,CvType.CV_8UC1);selected.put(0,0,data)
            Imgproc.equalizeHist(selected,values);values.get(0,0,data)
            j=0
            for(i in px.indices)px[i]=if(valid[i].toInt()!=0)data[j++] else 250.toByte()
            gray.put(0,0,px)
            return true
        } finally {domain.release();selected.release();values.release()}
    }
}
