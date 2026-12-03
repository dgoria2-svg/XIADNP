package com.dg.precaldnp.ui

import android.graphics.PointF
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** FACE-only offline experiment. Geometry is known; actual image edges are
 * observations. No motion requirement, triangulation, or optical authority. */
internal object FaceVideoRimMatch3250 {
    data class Sample3250(val x:Double,val y:Double,val nx:Double,val ny:Double,
        val sector:Int,val sourceIndex:Int,val vertexIndex:Int)
    data class Template3250(val samples:List<Sample3250>,val angleDeg:Double,
        val precalToken:String?)
    private data class Pose3250(val scale:Double,val x:Double,val y:Double,val score:Double)
    private data class Observed3250(val x:Int,val y:Int,val sample:Sample3250,
        val projectedX:Double,val projectedY:Double,val distance:Double,
        val alignment:Double,val cost:Double)
    fun template3250(fils:List<List<PointF>>,ppm:Float,angle:Double,token:String?):Template3250 {
        require(fils.size==2 && fils.all{it.size>=100} && ppm.isFinite()&&ppm>0f)
        require(fils[0].maxOf{it.x}<fils[1].minOf{it.x}) {"FACE_RIM_SOURCE_ORDER_INVALID"}
        val ox=(fils[0].maxOf{it.x}+fils[1].minOf{it.x})*.5
        val oy=(fils.flatten().minOf{it.y}+fils.flatten().maxOf{it.y})*.5
        val all=ArrayList<Sample3250>()
        for((eye,poly) in fils.withIndex()) {
            // PRECAL is the internal view; reflect exactly once for the external view.
            val pts=poly.map{Point(-(it.x-ox)/ppm,(it.y-oy)/ppm)}
            val cx=(pts.minOf{it.x}+pts.maxOf{it.x})*.5
            val cy=(pts.minOf{it.y}+pts.maxOf{it.y})*.5
            val groups=Array(8){ArrayList<Sample3250>()}
            for(i in pts.indices) {
                val p=pts[i];val before=pts[(i+pts.size-1)%pts.size]
                val after=pts[(i+1)%pts.size]
                val dx=after.x-before.x;val dy=after.y-before.y
                val n=hypot(dx,dy)
                if(n<=1e-6)continue
                val sector=(((atan2(p.y-cy,p.x-cx)+PI)/(2*PI))*8).toInt().coerceIn(0,7)
                groups[sector].add(Sample3250(p.x,p.y,-dy/n,dx/n,eye*8+sector,eye,i))
            }
            for(g in groups) {
                require(g.size>=20) {"FACE_RIM_EMPTY_SECTOR"}
                for(i in 0 until 20) all.add(g[i*(g.size-1)/19])
            }
        }
        return Template3250(all,angle,token)
    }

    fun analyze3250(session:Video3dControlledWindow3250.Session3250,gray:List<Mat>,
        edges:List<Mat>,writePng:(String,Mat)->Unit):JSONObject {
        val out=JSONObject().put("method","FACE_STATIC_PROJECTED_FIL_16_SECTOR_OBSERVED_EDGE_GRID")
            .put("metricAuthority",false).put("physicalRimIdentityConfirmed",false)
            .put("movementRequired",false).put("officialMeasurementsChanged",false)
        val t=session.faceRimTemplate3250
            ?:return out.put("status","NO_VALID_SAME_CAPTURE_PRECAL_TEMPLATE")
        if(!session.illuminationCompleted3250)return out.put("status","INCOMPLETE_ILLUMINATION")
        out.put("precalToken",t.precalToken).put("panoramaAngleDeg",t.angleDeg)
            .put("sourceSampleCount",t.samples.size).put("internalViewReflected",true)
            .put("coordinateFrame","ORIENTED_VIDEO_PIXEL_XY")
            .put("sourceGeometry","EXACT_WORKMATCH_FLAT_FIL_PANORAMA_PROJECTION")
            .put("association","CANDIDATE_OBSERVED_EDGE_NEAR_PROJECTED_FIL")
            .put("scaleSeed","IRIS_SPAN_DIV_65_ONLY_NOT_METRIC_AUTHORITY")
            .put("sectorDefinition","8_PER_SOURCE_EYE; SOURCE_0_OI_SOURCE_1_OD")
        val reports=JSONArray()
        for(i in session.frames3250.indices) {
            val f=session.frames3250[i]
            val lm=session.landmarks3250.minByOrNull{abs(it.sensorNs3250-f.sensorNs3250)}?:continue
            val deltaNs=abs(lm.sensorNs3250-f.sensorNs3250)
            // Nearest actual video frame for each timestamped landmark, no copied landmarks.
            val nearest=session.frames3250.indices.minByOrNull{
                abs(session.frames3250[it].sensorNs3250-lm.sensorNs3250)}
            if(deltaNs>45_000_000L || nearest!=i)continue
            val g=gray[i];val e=edges[i]
            val left=Point(lm.irisLeftX3250.toDouble(),lm.irisLeftY3250.toDouble())
            val right=Point(lm.irisRightX3250.toDouble(),lm.irisRightY3250.toDouble())
            val pupils=listOf(left,right).sortedBy{it.x}
            if(pupils.any{!it.x.isFinite()||!it.y.isFinite()||it.x !in 0.0..(g.cols()-1).toDouble()||
                it.y !in 0.0..(g.rows()-1).toDouble()})continue
            val dx=pupils[1].x-pupils[0].x;val dy=pupils[1].y-pupils[0].y
            val span=hypot(dx,dy)
            if(span<20.0)continue
            val midX=(pupils[0].x+pupils[1].x)/2;val midY=(pupils[0].y+pupils[1].y)/2
            val roll=atan2(dy,dx);val co=cos(roll);val si=sin(roll)
            val seed=span/65.0
            val pixelFactor=(span/46.0).coerceIn(0.75,3.0)
            val radius=2.0*pixelFactor
            val cell=max(2,(3.0*pixelFactor).roundToInt())
            val w=e.cols();val h=e.rows()
            val inverted=Mat();val dt=Mat();val equal=Mat();val gx=Mat();val gy=Mat()
            val clahe=Imgproc.createCLAHE(2.0,Size(8.0,8.0))
            try {
                Core.bitwise_not(e,inverted)
                Imgproc.distanceTransform(inverted,dt,Imgproc.DIST_L2,5)
                clahe.apply(g,equal)
                Imgproc.Scharr(equal,gx,CvType.CV_32F,1,0)
                Imgproc.Scharr(equal,gy,CvType.CV_32F,0,1)
                val distances=FloatArray(w*h);dt.get(0,0,distances)
                val edge=ByteArray(w*h);e.get(0,0,edge)
                val gradX=FloatArray(w*h);gx.get(0,0,gradX)
                val gradY=FloatArray(w*h);gy.get(0,0,gradY)
                val rotated=t.samples.map{s->s.copy(x=co*s.x-si*s.y,y=si*s.x+co*s.y,
                    nx=co*s.nx-si*s.ny,ny=si*s.nx+co*s.ny)}
                fun score(scale:Double,x:Double,y:Double):Double {
                    var total=0.0
                    for(s in rotated) {
                        val px=(s.x*scale+x).roundToInt();val py=(s.y*scale+y).roundToInt()
                        if(px !in 0 until w||py !in 0 until h)continue
                        val d=distances[py*w+px]/radius
                        if(d<1.0){val q=1.0-d*d;total+=q*q}
                    }
                    return total/rotated.size
                }
                var best=Pose3250(seed,midX,midY,-1.0)
                fun tryPose(scale:Double,x:Double,y:Double) {
                    val s=score(scale,x,y)
                    if(s>best.score)best=Pose3250(scale,x,y,s)
                }
                for(k in 0..12)for(x in -6..6 step 2)for(y in -3..13 step 2)
                    tryPose(seed*(.85+k*.025),midX+x*pixelFactor,midY+y*pixelFactor)
                val coarse=best
                for(k in -1..1)for(x in -1..1)for(y in -1..1)
                    tryPose(coarse.scale*(1+k*.02),coarse.x+x*pixelFactor,coarse.y+y*pixelFactor)
                val unique=HashMap<Int,Observed3250>()
                val support=IntArray(16)
                val projections=rotated.map{s->Point(s.x*best.scale+best.x,s.y*best.scale+best.y)}
                for(k in rotated.indices) {
                    val s=rotated[k];val p=projections[k];var candidate:Observed3250?=null
                    val reach=ceil(radius).toInt()
                    for(y in max(0,p.y.roundToInt()-reach)..min(h-1,p.y.roundToInt()+reach))
                        for(x in max(0,p.x.roundToInt()-reach)..min(w-1,p.x.roundToInt()+reach)){
                            val idx=y*w+x
                            if(edge[idx].toInt()==0)continue
                            val d=hypot(x-p.x,y-p.y)
                            if(d>radius)continue
                            val mag=hypot(gradX[idx].toDouble(),gradY[idx].toDouble())
                            if(mag<=1e-6)continue
                            val alignment=abs((gradX[idx]*s.nx+gradY[idx]*s.ny)/mag)
                            if(alignment<.65)continue
                            val cost=d+.6*(1-alignment)
                            if(candidate==null||cost<candidate.cost)
                                candidate=Observed3250(x,y,s,p.x,p.y,d,alignment,cost)
                        }
                    candidate?.let{hit->
                        support[s.sector]++
                        val key=hit.y*w+hit.x
                        if(unique[key]?.let{it.cost<=hit.cost}!=true)unique[key]=hit
                    }
                }
                val byCell=HashMap<Triple<Int,Int,Int>,Observed3250>()
                for(hit in unique.values) {
                    val key=Triple(hit.sample.sourceIndex,hit.x/cell,hit.y/cell)
                    if(byCell[key]?.let{it.cost<=hit.cost}!=true)byCell[key]=hit
                }
                val observed=byCell.values.sortedWith(compareBy({it.sample.sector},{it.sample.vertexIndex}))
                val independent=IntArray(16)
                val points=JSONArray()
                for(hit in observed) {
                    val s=hit.sample;independent[s.sector]++
                    points.put(JSONObject().put("sourceEyeIndex",s.sourceIndex)
                        .put("eye",if(s.sourceIndex==1)"OD" else "OI")
                        .put("sector",s.sector%8).put("sourceVertexIndex",s.vertexIndex)
                        .put("observedXpx",hit.x).put("observedYpx",hit.y)
                        .put("projectedXpx",hit.projectedX).put("projectedYpx",hit.projectedY)
                        .put("distancePx",hit.distance).put("gradientNormalAgreement",hit.alignment))
                }
                val path="diagnostics/face_rim_2d_%02d.png".format(java.util.Locale.US,i)
                val l=(projections.minOf{it.x}-14*pixelFactor).toInt().coerceIn(0,w-1)
                val r=(projections.maxOf{it.x}+14*pixelFactor).roundToInt().coerceIn(l+1,w)
                val top=(projections.minOf{it.y}-14*pixelFactor).toInt().coerceIn(0,h-1)
                val bottom=(projections.maxOf{it.y}+14*pixelFactor).roundToInt().coerceIn(top+1,h)
                val crop=Rect(l,top,r-l,bottom-top)
                val panels=ArrayList<Mat>()
                val combined=Mat()
                try {
                    for(src in listOf(g,e)){
                        val roi=src.submat(crop);val enlarged=Mat();val panel=Mat()
                        try {
                            Imgproc.resize(roi,enlarged,Size(crop.width*5.0,crop.height*5.0),0.0,0.0,Imgproc.INTER_NEAREST)
                            Imgproc.cvtColor(enlarged,panel,Imgproc.COLOR_GRAY2BGR)
                            fun drawPt(x:Double,y:Double)=Point((x-l)*5+2,(y-top)*5+2)
                            for(p in projections)Imgproc.circle(panel,drawPt(p.x,p.y),1,Scalar(255.0,255.0,0.0),-1)
                            for(hit in observed)Imgproc.circle(panel,drawPt(hit.x.toDouble(),hit.y.toDouble()),5,Scalar(0.0,255.0,0.0),1)
                            panels.add(panel)
                        } finally {roi.release();enlarged.release();if(panel !in panels)panel.release()}
                    }
                    Core.vconcat(panels,combined);writePng(path,combined)
                } finally {panels.forEach{it.release()};combined.release()}
                reports.put(JSONObject().put("frameIndex",i).put("landmarkDeltaNs",deltaNs)
                    .put("poseScore",best.score).put("scalePxPerMmCandidate",best.scale)
                    .put("rotationDeg",Math.toDegrees(roll))
                    .put("translationPx",JSONArray().put(best.x).put(best.y))
                    .put("searchRadiusPx",radius).put("gridCellPx",cell)
                    .put("independentObservedPoints",observed.size)
                    .put("sectorMatchedSamples",JSONArray().apply{support.forEach{put(it)}})
                    .put("sectorIndependentPoints",JSONArray().apply{independent.forEach{put(it)}})
                    .put("overlayPath",path).put("points",points))
                Log.i("FACE_RIM_2D3250","frame=$i score=${best.score} points=${observed.size} metricAuthority=false")
            } finally {inverted.release();dt.release();equal.release();gx.release();gy.release();clahe.collectGarbage()}
        }
        return out.put("frames",reports).put("framesAnalyzed",reports.length())
            .put("status",if(reports.length()>0)"OBSERVED_2D_RIM_CANDIDATES" else "NO_SYNCHRONIZED_VALID_FRAME")
    }
}
