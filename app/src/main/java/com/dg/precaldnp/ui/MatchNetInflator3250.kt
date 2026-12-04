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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * PRE-MATCH diagnostic: remove observed eye anatomy, place a 80% radial
 * search galga, and inflate outward through REAL RGB edges.
 *
 * The optical FIL, Precal placement and metric pose are never transformed
 * here. A seeded image projection is used ONLY to bound the observed search.
 * No synthetic contours: holes remain null and are not bridged.
 */
internal object MatchNetInflator3250 {
    private const val TAG = "MATCHNET_INFLATOR3250"
    private const val START = .80f
    private const val END = 1.36f
    private const val STEP = .006f
    private const val NEIGHBOR_RATIO = .045f
    private const val MIN_CONTINUOUS_RUN = 6

    data class Eye3250(
        val sourceEyeIndex3250: Int,
        val seedPoints3250: List<PointF>,
        val observedPoints3250: List<PointF?>,
        val radialRatios3250: List<Float>,
        val rawCandidates3250: Int,
        val coherentPoints3250: Int,
        val continuousRuns3250: Int,
        val browAmbiguous3250: Int
    )
    data class Result3250(
        val cleaned3250: WorkMaskRgbEvidence3250.Evidence3250,
        val eyeMask3250: ByteArray,
        val browMask3250: ByteArray,
        val eyes3250: List<Eye3250>,
        val originalEdges3250: Int,
        val removedEyeEdges3250: Int,
        val browsObserved3250: Int,
        val validEyePolygons3250: Int,
        val validBrowPolygons3250: Int
    )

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

    /** 1 means a source RGB edge; clear only actual pixels in eye polygons. */
    private fun filtered3250(
        source: WorkMaskRgbEvidence3250.Evidence3250,
        eyes: List<List<PointF>>,
        brows: List<List<PointF>>
    ): Triple<Result3250,Int,Int> {
        val roi=source.roi3250
        val w=roi.width(); val h=roi.height(); val n=w*h
        require(source.edges3250.size==n && source.distances3250.size==n)
        val (eyeMask,eyeCount)=raster3250(roi,eyes)
        val (browMask,browCount)=raster3250(roi,brows)
        require(eyeCount>0 && eyeMask.any { it.toInt()!=0 }) {
            "MATCHNET_INFLATOR_NO_EYE_ANATOMY_NO_SILENT_FALLBACK"
        }
        if(browCount==0)Log.w(TAG,"stage=BROW_LANDMARKS_MISSING browSoftVetoDisabled=true")
        val edges=source.edges3250.copyOf()
        var removed=0
        var browsObserved=0
        for(i in edges.indices) {
            if(edges[i].toInt()==0)continue
            if(eyeMask[i].toInt()!=0) {
                edges[i]=0
                removed++
            } else if(browMask[i].toInt()!=0) {
                // Brow is SOFT: keep actual RGB, never erase a potentially
                // overlapping top rim before its correspondence is known.
                browsObserved++
            }
        }
        val surviving=edges.count { it.toInt()!=0 }
        require(surviving>=32) { "MATCHNET_INFLATOR_INSUFFICIENT_OBSERVED_RGB" }
        val inverted=ByteArray(n) { if(edges[it].toInt()!=0)0 else 255.toByte() }
        val input=Mat(h,w,CvType.CV_8UC1)
        val output=Mat()
        val distances=FloatArray(n)
        try {
            input.put(0,0,inverted)
            Imgproc.distanceTransform(input,output,Imgproc.DIST_L2,3)
            output.get(0,0,distances)
        } finally {
            input.release()
            output.release()
        }
        val evidence=source.copy(
            edges3250=edges,distances3250=distances,
            eyeVeto3250=eyeMask,browVeto3250=browMask,edgeCount3250=surviving
        )
        return Triple(Result3250(evidence,eyeMask,browMask,emptyList(),
            source.edgeCount3250,removed,browsObserved,eyeCount,browCount),
            w,h)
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
        eyes:List<List<PointF>>,brows:List<List<PointF>>,
        audit:Result3250?
    ):WorkMaskRgbEvidence3250.Evidence3250 {
        val roi=source.roi3250
        val w=roi.width();val h=roi.height();val n=w*h
        val (eyeMask,eyeCount)=if(audit!=null)
            audit.eyeMask3250 to audit.validEyePolygons3250 else raster3250(roi,eyes)
        val (browMask,browCount)=if(audit!=null)
            audit.browMask3250 to audit.validBrowPolygons3250 else raster3250(roi,brows)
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

    private data class Candidate3250(val p:PointF,val ratio:Float,val brow:Boolean)

    private fun inflateEye3250(
        index: Int, sourceFil: List<PointF>, sourceCenter: PointF,
        pose: WorkMaskPrecalGeometry3250.Pose3250,
        filtered: WorkMaskRgbEvidence3250.Evidence3250,
        browMask: ByteArray,w:Int,h:Int
    ): Eye3250 {
        require(sourceFil.size>=32)
        val count=min(200,sourceFil.size)
        // Retain the original cyclic FIL order; no contour interpolation.
        val points=(0 until count).map { sourceFil[it*sourceFil.size/count] }
        val center=pose.map(sourceCenter)
        val proposals=ArrayList<List<Candidate3250>>(count)
        val inner=ArrayList<PointF>(count)
        for(p in points) {
            val full=pose.map(p)
            val dx=full.x-center.x;val dy=full.y-center.y
            inner.add(PointF(center.x+dx*START,center.y+dy*START))
            val choices=ArrayList<Candidate3250>(10)
            var last=Float.NEGATIVE_INFINITY
            var ratio=START
            while(ratio<=END + 1e-5f) {
                val x=(center.x+dx*ratio).roundToInt()
                val y=(center.y+dy*ratio).roundToInt()
                if(x in 1 until w-1 && y in 1 until h-1) {
                    val at=y*w+x
                    // A point must belong to the REAL accepted RGB edge image.
                    if(filtered.edges3250[at].toInt()!=0 && ratio-last>=.014f) {
                        choices.add(Candidate3250(PointF(x.toFloat(),y.toFloat()),
                            ratio,browMask[at].toInt()!=0))
                        last=ratio
                    }
                }
                ratio+=STEP
            }
            proposals.add(choices)
        }
        // A ray's first edge can be a reflection. Prefer a coherent radial
        // band across adjacent rays, never any isolated isolated pixel.
        val first=proposals.map { c -> c.firstOrNull { !it.brow } ?: c.firstOrNull() }
        var selected=first
        repeat(3) {
            val previous=selected
            selected=proposals.indices.map { i ->
                val adjacent=(-3..3).filter { it!=0 }.mapNotNull { off ->
                    previous[(i+off+count)%count]?.ratio
                }.sorted()
                val target=if(adjacent.size>=2) adjacent[adjacent.size/2] else
                    (previous[i]?.ratio ?: 1f)
                proposals[i].minByOrNull { c ->
                    abs(c.ratio-target) + (if(c.brow).10f else 0f) +
                        .004f * abs(c.ratio-1f)
                }
            }
        }
        val near=BooleanArray(count)
        for(i in 0 until count) {
            val c=selected[i] ?:continue
            if(c.brow)continue // Brow evidence remains visible but not authoritative.
            val neighbors=(-3..3).filter { it!=0 }.count { off ->
                val n=selected[(i+off+count)%count]
                n!=null && !n.brow && abs(n.ratio-c.ratio)<=NEIGHBOR_RATIO
            }
            near[i]=neighbors>=2
        }
        // Keep only contiguous runs of minimum support; no closing across gaps.
        val continuous=BooleanArray(count)
        var runs=0
        if(near.all { it }) {
            near.fill(true);continuous.fill(true);runs=1
        } else {
            val breakAt=near.indexOfFirst { !it }
            var cursor=(breakAt+1)%count
            var visited=0
            while(visited<count) {
                if(!near[cursor]) { cursor=(cursor+1)%count;visited++;continue }
                val indices=ArrayList<Int>()
                while(visited<count && near[cursor]) {
                    indices.add(cursor)
                    cursor=(cursor+1)%count
                    visited++
                }
                if(indices.size>=MIN_CONTINUOUS_RUN) {
                    runs++
                    indices.forEach { continuous[it]=true }
                }
            }
        }
        val observed=selected.mapIndexed { i,c -> if(continuous[i])c?.p else null }
        val ratios=selected.mapIndexed { i,c -> if(continuous[i])c?.ratio ?: Float.NaN else Float.NaN }
        return Eye3250(index,inner,observed,ratios,
            proposals.count { it.isNotEmpty() },observed.count { it!=null },runs,
            selected.count { it?.brow==true })
    }

    fun inspect3250(
        evidence: WorkMaskRgbEvidence3250.Evidence3250,
        eyesGlobal: List<List<PointF>>,browsGlobal: List<List<PointF>>,
        sourceFils: List<List<PointF>>,sourceCenters: List<PointF>,
        provisionalPose: WorkMaskPrecalGeometry3250.Pose3250
    ): Result3250 {
        require(sourceFils.size==2 && sourceCenters.size==2)
        val (initial,w,h)=filtered3250(evidence,eyesGlobal,browsGlobal)
        val found=sourceFils.indices.map { i ->
            inflateEye3250(i,sourceFils[i],sourceCenters[i],
                provisionalPose,initial.cleaned3250,initial.browMask3250,w,h)
        }
        val result=initial.copy(eyes3250=found)
        Log.i(TAG,"stage=ANATOMY_APPLIED rawEdges=${result.originalEdges3250} "+
            "filteredEdges=${result.cleaned3250.edgeCount3250} removedEye=${result.removedEyeEdges3250} "+
            "browPixelsPreservedSoft=${result.browsObserved3250} "+
            "eyePolygons=${result.validEyePolygons3250} browPolygons=${result.validBrowPolygons3250} "+
            "filOriginal=true noMetricScale=true")
        for(eye in result.eyes3250) {
            Log.i(TAG,"stage=INFLATED eyeSourceIndex=${eye.sourceEyeIndex3250} "+
                "rays=${eye.seedPoints3250.size} rawCandidateRays=${eye.rawCandidates3250} "+
                "coherentRays=${eye.coherentPoints3250} contiguousRuns=${eye.continuousRuns3250} "+
                "browAmbiguous=${eye.browAmbiguous3250} "+
                "startGalga=0.80 outerSearchMax=1.36 "+
                "validatedGeometry=false dnpUnaffected=true")
        }
        return result
    }
}
