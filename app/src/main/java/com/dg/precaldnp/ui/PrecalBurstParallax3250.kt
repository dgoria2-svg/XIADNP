package com.dg.precaldnp.ui

import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.calib3d.Calib3d
import org.opencv.core.*
import com.dg.precaldnp.vision.JugoprexFirstCaptureSignedEdgeTracer3250
import com.dg.precaldnp.ui.Video3dEvidenceReconstructor3250.Pose
import org.opencv.imgproc.Imgproc
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.*

/**
 * Loose lens diagnostic on the single guided PRECAL sweep, after FIL_OFF.
 * Uses the same calibrated camera poses as the lower rim. Local paper
 * registration corrects sampling only, never replaces the shared poses.
 * All heights refer to the physical paper; negative candidates are retained.
 */
object PrecalBurstParallax3250 {
    private data class V(val x:Double,val y:Double,val z:Double=0.0) {
        operator fun plus(b:V)=V(x+b.x,y+b.y,z+b.z)
        operator fun minus(b:V)=V(x-b.x,y-b.y,z-b.z)
        operator fun times(s:Double)=V(x*s,y*s,z*s)
        fun dot(b:V)=x*b.x+y*b.y+z*b.z
        fun norm()=sqrt(dot(this))
        fun unit()=this*(1/norm())
        fun cross(b:V)=V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x)
        fun json()=JSONArray().put(x).put(y).put(z)
    }
    private fun med(a:List<Double>):Double {
        if(a.isEmpty())return Double.NaN
        val s=a.sorted();return (s[(s.size-1)/2]+s[s.size/2])/2
    }
    private fun quant(a:List<Double>,p:Double):Double {
        if(a.isEmpty())return Double.NaN
        val s=a.sorted();return s[((s.size-1)*p).roundToInt()]
    }
    private fun finite(x:Double):Any=if(x.isFinite())x else JSONObject.NULL
    private fun arr(j:JSONArray)=DoubleArray(j.length()){j.getDouble(it)}
    private fun mul(a:DoubleArray,b:DoubleArray)=DoubleArray(9){i->
        (0..2).sumOf{k->a[(i/3)*3+k]*b[k*3+i%3]}
    }
    private fun inv(a:DoubleArray):DoubleArray {
        val m=Mat(3,3,CvType.CV_64F);val n=Mat()
        try{m.put(0,0,*a);check(Core.invert(m,n)!=0.0){"SINGULAR_HOMOGRAPHY"}
            return DoubleArray(9).also{n.get(0,0,it)}
        }finally{m.release();n.release()}
    }
    private fun proj(a:DoubleArray,p:V):V{
        val d=a[6]*p.x+a[7]*p.y+a[8]
        check(abs(d)>1e-10){"INVALID_PLANE_PROJECTION"}
        return V((a[0]*p.x+a[1]*p.y+a[2])/d,(a[3]*p.x+a[4]*p.y+a[5])/d)
    }
    private val eye=doubleArrayOf(1.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,1.0)
    private class Gray(val w:Int,val h:Int,val data:ByteArray){
        fun at(x:Double,y:Double):Double{
            if(x<0||y<0||x>=w-1||y>=h-1)return 0.0
            val i=floor(x).toInt();val j=floor(y).toInt()
            val a=x-i;val b=y-j;val k=j*w+i
            fun u(l:Int)=(data[l].toInt() and 255).toDouble()
            return (1-b)*((1-a)*u(k)+a*u(k+1))+b*((1-a)*u(k+w)+a*u(k+w+1))
        }
    }
    private data class Camera(val center:V,val orthogonality:Double,val anisotropy:Double)
    // Metric plane coordinates in mm, X right, Y down, Z toward camera.
    // Derive a camera from the registered plane homography, using the actual K.
    // The sign of the normal is reversed because X right/Y down is left handed
    // when positive height points toward the camera.
    private fun camera(row:JSONObject,registration:DoubleArray,origin:V,ppm:Double):Camera{
        val pose=row.getJSONObject("pose")
        val k=arr(pose.getJSONArray("camera_matrix_decoded_row_major"))
        val w=arr(row.getJSONObject("geometry").getJSONArray("homography_decoded_to_rectified_row_major"))
        check(k.size==9&&w.size==9&&k[0]>0&&k[4]>0){"INVALID_CAMERA_GEOMETRY"}
        val t=doubleArrayOf(ppm,0.0,origin.x,0.0,ppm,origin.y,0.0,0.0,1.0)
        val a=mul(mul(mul(inv(k),inv(w)),registration),t)
        val u=V(a[0],a[3],a[6]);val v=V(a[1],a[4],a[7])
        val scale=(if(a[8]>0)1.0 else -1.0)*2/(u.norm()+v.norm())
        val e=u*scale;val f=v*scale
        val an=abs(e.norm()-f.norm());val ortho=abs(e.unit().dot(f.unit()))
        val s=(e.unit()+f.unit()).unit();val d=(e.unit()-f.unit()).unit()
        val r1=(s+d).unit();val r2=(s-d).unit();val r3=r1.cross(r2).unit()
        val tr=V(a[2],a[5],a[8])*scale
        val c=V(-r1.dot(tr),-r2.dot(tr),r3.dot(tr))
        check(c.z.isFinite()&&c.z>50&&ortho<0.025&&an<0.025){"PLANE_CAMERA_INCONSISTENT"}
        return Camera(c,ortho,an)
    }
    private data class Match(val a:V,val b:V,val score:Double)
    private fun parabola(l:Double,c:Double,r:Double):Double{
        val d=l-2*c+r
        return if(d< -1e-9)(0.5*(l-r)/d).coerceIn(-0.5,0.5)else 0.0
    }
    private data class Registration(val h:DoubleArray,val rms:Double,val holdMedian:Double,
        val holdP75:Double,val train:Int,val inliers:Int,val hold:Int,val matches:Int)
    private fun register(a:Mat,b:Mat,features:Array<Point>,origin:V,ppm:Double):Registration{
        val matches=ArrayList<Match>()
        val response=Mat();val half=16;val search=14
        try{
            for(p in features){
                val x=p.x.roundToInt();val y=p.y.roundToInt()
                val pad=half+search
                if(x-pad<0||y-pad<0||x+pad>=b.cols()||y+pad>=b.rows())continue
                val t=a.submat(Rect(x-half,y-half,2*half+1,2*half+1))
                val u=b.submat(Rect(x-pad,y-pad,2*pad+1,2*pad+1))
                try{
                    Imgproc.matchTemplate(u,t,response,Imgproc.TM_CCOEFF_NORMED)
                    val mm=Core.minMaxLoc(response);val i=mm.maxLoc.x.toInt();val j=mm.maxLoc.y.toInt()
                    if(mm.maxVal<0.85||i<=0||j<=0||i>=2*search||j>=2*search)continue
                    // Printed straight lines have ambiguous tangential matches.
                    // Test uniqueness outside the 9x9 peak neighborhood BEFORE
                    // partitioning train/holdout, independently of the fitted H.
                    val scores=FloatArray(response.rows()*response.cols())
                    response.get(0,0,scores)
                    var second=-1.0
                    for(yy in 0 until response.rows())for(xx in 0 until response.cols()){
                        if(abs(xx-i)<=4&&abs(yy-j)<=4)continue
                        second=max(second,scores[yy*response.cols()+xx].toDouble())
                    }
                    if(mm.maxVal-second<0.03)continue
                    fun get(r:Int,c:Int)=response.get(r,c)[0]
                    val dx=parabola(get(j,i-1),get(j,i),get(j,i+1))
                    val dy=parabola(get(j-1,i),get(j,i),get(j+1,i))
                    matches.add(Match(V(x.toDouble(),y.toDouble()),V(x+i-search+dx,y+j-search+dy),mm.maxVal))
                }finally{t.release();u.release()}
            }
        }finally{response.release()}
        // Hold out every fifth matched paper patch; never fit to these.
        val train=matches.filterIndexed{i,_->i%5!=0};val hold=matches.filterIndexed{i,_->i%5==0}
        check(train.size>=32&&hold.size>=12){"PAPER_MATCH_COUNT_LOW"}
        val src=MatOfPoint2f(*train.map{Point(it.a.x,it.a.y)}.toTypedArray())
        val dst=MatOfPoint2f(*train.map{Point(it.b.x,it.b.y)}.toTypedArray())
        val inliers=Mat();val h=Mat()
        try{
            val fitted=Calib3d.findHomography(src,dst,Calib3d.RANSAC,0.8,inliers)
            try{check(!fitted.empty()){"PAPER_HOMOGRAPHY_FAILED"};fitted.copyTo(h)}finally{fitted.release()}
            val hv=DoubleArray(9).also{h.get(0,0,it)}
            val accepted=train.indices.filter{inliers.get(it,0)[0]>0}.map{train[it]}
            check(accepted.size>=30&&accepted.size>=train.size*0.35){"PAPER_INLIERS_LOW"}
            val quadrants=accepted.map{(if(it.a.x>=origin.x)1 else 0)+(if(it.a.y>=origin.y)2 else 0)}.toSet()
            check(quadrants.size==4){"PAPER_REGISTRATION_SPATIAL_COVERAGE"}
            val e=accepted.map{(proj(hv,it.a)-it.b).norm()}
            val he=hold.map{(proj(hv,it.a)-it.b).norm()}
            return Registration(hv,sqrt(e.sumOf{it*it}/e.size),med(he),quant(he,0.75),
                train.size,accepted.size,hold.size,matches.size)
        }finally{src.release();dst.release();inliers.release();h.release()}
    }
    private data class Profile(val value:DoubleArray,val norm:Double)
    private fun profile(g:Gray,p:V,n:V,t:V):Profile{
        val v=DoubleArray(25){i->
            val q=p+n*((i-12)*0.25)
            (-2..2).sumOf{j->val s=q+t*j.toDouble();g.at(s.x,s.y)}/5
        }
        val mean=v.average()
        for(i in v.indices)v[i]-=mean
        val norm=sqrt(v.sumOf{it*it})
        return Profile(v,norm)
    }
    private data class Shift(val px:Double,val corr:Double)
    private fun shift(ref:Profile,g:Gray,p:V,n:V,t:V):Shift?{
        if(ref.norm<20)return null
        val scores=DoubleArray(33){i->
            val q=profile(g,p+n*((i-16)*0.25),n,t)
            if(q.norm<20)-1.0 else ref.value.indices.sumOf{k->ref.value[k]*q.value[k]}/(ref.norm*q.norm)
        }
        val i=scores.indices.maxByOrNull{scores[it]}?:return null
        if(i==0||i==32||scores[i]<0.80)return null
        // Reject a competing separated peak (not adjacent samples of same peak).
        for(j in 1..31)if(abs(j-i)>=6&&scores[j]>=scores[j-1]&&scores[j]>=scores[j+1]&&scores[j]>scores[i]-0.025)return null
        val d=parabola(scores[i-1],scores[i],scores[i+1])
        return Shift((i-16+d)*0.25,scores[i])
    }
    private data class View(val index:Int,val cam:V,val gray:Gray,val noise:Double)
    private data class Obs(val index:Int,val coefficient:Double,val cz:Double,val shift:Double,val noise:Double,val corr:Double)
    private data class Height(val z:Double,val sigma:Double,val rms:Double,val support:Int,val status:String,val xyz:V?)
    private fun estimate(p:V,cw:V,o:List<Obs>):Height{
        fun none(status:String)=Height(Double.NaN,Double.NaN,Double.NaN,o.size,status,null)
        if(o.size<2)return none("INSUFFICIENT_INDEPENDENT_VIEWS")
        fun pred(s:Obs,z:Double)=s.coefficient*s.cz*z/(s.cz-z)
        fun loss(z:Double)=o.sumOf{val d=(pred(it,z)-it.shift)/it.noise;d*d}
        var z=(-20..60).map{it*0.25}.minByOrNull{loss(it)}!!
        if(z<=-5||z>=15)return none("HEIGHT_SEARCH_BOUNDARY")
        var step=0.125
        repeat(10){
            val a=z-step;val b=z+step
            if(loss(a)<loss(z))z=a else if(loss(b)<loss(z))z=b else step*=0.5
        }
        val info=o.sumOf{val d=it.coefficient*it.cz*it.cz/((it.cz-z)*(it.cz-z))/it.noise;d*d}
        val sigma=1/sqrt(info)
        val rms=sqrt(loss(z)/o.size)
        val point=V(p.x+(cw.x-p.x)*z/cw.z,p.y+(cw.y-p.y)*z/cw.z,z)
        val status=when {
            !sigma.isFinite()||sigma>2.0 -> "LOW_Z_SENSITIVITY"
            rms>2.0 -> "MULTIVIEW_DISAGREEMENT"
            z< -2*sigma -> "BELOW_PAPER_INCONSISTENT"
            else -> "EXPERIMENTAL_Z_CANDIDATE"
        }
        return Height(z,sigma,rms,o.size,status,point)
    }
    private data class Sample(val index:Int,val p:V,val h:Height)
    private data class Sphere(val center:V,val k:Double,val a:Double,val loss:Double)
    private fun sag(r2:Double,k:Double):Double{
        val q=1-k*k*r2
        return if(q<0)Double.NaN else k*r2/(1+sqrt(q))
    }
    private fun sphereFit(samples:List<Sample>,xmin:Double,xmax:Double,ymin:Double,ymax:Double):Sphere?{
        if(samples.size<60)return null
        fun evaluate(x:Double,y:Double,k:Double):Sphere?{
            if(x !in xmin..xmax||y !in ymin..ymax||k<0)return null
            val c=V(x,y)
            val v=samples.map{val p=it.h.xyz!!;p.z+sag((V(p.x,p.y)-c).dot(V(p.x,p.y)-c),k)}
            if(v.any{!it.isFinite()})return null
            val a=med(v)
            val score=v.sumOf{val e=abs(it-a);if(e<1)0.5*e*e else e-0.5}/v.size
            return Sphere(c,k,a,score)
        }
        val x=(xmin+xmax)/2;val y=(ymin+ymax)/2
        val maxK=0.7/hypot(xmax-xmin,ymax-ymin)
        var best=checkNotNull(evaluate(x,y,0.0))
        for(i in 1..32){val v=evaluate(x,y,maxK*i/32);if(v!=null&&v.loss<best.loss)best=v}
        var dx=(xmax-xmin)/8;var dy=(ymax-ymin)/8;var dk=maxK/16
        repeat(70){
            val old=best
            for(axis in 0..2)for(sign in intArrayOf(-1,1)){
                val q=evaluate(old.center.x+(if(axis==0)sign*dx else 0.0),
                    old.center.y+(if(axis==1)sign*dy else 0.0),
                    old.k+(if(axis==2)sign*dk else 0.0))
                if(q!=null&&q.loss<best.loss)best=q
            }
            if(best===old){dx*=0.5;dy*=0.5;dk*=0.5}
        }
        return best
    }
    // Ray/sphere intersection in paper coordinates; positive Z toward camera.
    private fun sphereZ(p:V,cw:V,s:Sphere):Double{
        if(s.k<=0)return s.a
        val u=V((cw.x-p.x)/cw.z,(cw.y-p.y)/cw.z,1.0)
        val dx=p.x-s.center.x;val dy=p.y-s.center.y
        val qa=s.k*u.dot(u)
        val qb=2+2*s.k*(dx*u.x+dy*u.y-s.a)
        val qc=s.k*(dx*dx+dy*dy+s.a*s.a)-2*s.a
        val disc=qb*qb-4*qa*qc
        return if(disc>=0&&qb+sqrt(disc)>0)-2*qc/(qb+sqrt(disc))else Double.NaN
    }
    // A4 marker span and canvas of the FIL_OFF rectifier. Coordinates use
    // the marker-square center, with height positive TOWARDS the camera.
    private const val SIZE=1500
    private const val MID=750.0
    private const val PPM=1500.0/174.0
    private fun center(p:Pose)=V(p.center[0],p.center[1],-p.center[2])

    private fun rectified(p:Pose,gray:Mat):Mat {
        check(gray.cols()==p.width && gray.rows()==p.height && gray.type()==CvType.CV_8UC1)
        val r=p.r;val t=p.t;val k=p.k
        val h=mul(doubleArrayOf(k.fx3250,0.0,k.cx3250,0.0,k.fy3250,k.cy3250,0.0,0.0,1.0),
            doubleArrayOf(r[0],r[1],t[0],r[3],r[4],t[1],r[6],r[7],t[2]))
        val planeToCanvas=doubleArrayOf(PPM,0.0,MID,0.0,PPM,MID,0.0,0.0,1.0)
        val m=Mat(3,3,CvType.CV_64F)
        val out=Mat()
        try {
            m.put(0,0,*mul(planeToCanvas,inv(h)))
            Imgproc.warpPerspective(gray,out,m,Size(SIZE.toDouble(),SIZE.toDouble()),
                Imgproc.INTER_LINEAR,Core.BORDER_CONSTANT,Scalar(255.0))
            return out
        } catch(e:Throwable) { out.release();throw e }
        finally {m.release()}
    }

    // Keep separated positions, not repeated frames from the final pause.
    private fun separated(poses:List<Pose>,anchor:Pose):List<Pose>{
        val chosen=arrayListOf(anchor)
        while(chosen.size<8){
            fun distance(q:Pose)=chosen.minOf{hypot(it.center[0]-q.center[0],it.center[1]-q.center[1])}
            val next=poses.maxByOrNull{distance(it)}?:break
            if(distance(next)<2.0)break
            chosen.add(next)
        }
        return chosen
    }

    // Uses the existing paper-masked frames and shared poses. Never replaces
    // the original registration, even when it reports insufficient views.
    internal fun freeEdge3250(poses:List<Pose>,frames:List<Mat>,outputs:MutableMap<String,ByteArray>):JSONObject {
        val traces=ArrayList<SweepLensFit3250.View>()
        val attempts=JSONArray()
        if(poses.size>=10)for(p in poses.sortedBy{it.index}){
            val row=JSONObject().put("index",p.index)
            attempts.put(row)
            try {
                val m=rectified(p,frames[p.index])
                val t=try{
                    JugoprexFirstCaptureSignedEdgeTracer3250.trace(m,MID,MID,PPM,
                        JugoprexFirstCaptureSignedEdgeTracer3250.Params3250(refineHalfWidthMm3250=0.8))
                }finally{m.release()}
                row.put("reason",t.reason3250).put("size",t.outlinePx3250.size)
                if(!t.ok3250 || t.outlinePx3250.size!=800)continue
                val c=center(p)
                traces.add(SweepLensFit3250.View(p.index,c.x,c.y,c.z,
                    DoubleArray(800){(t.outlinePx3250[it].x3250-MID)/PPM},
                    DoubleArray(800){(t.outlinePx3250[it].y3250-MID)/PPM}))
            }catch(e:Exception){row.put("reason",e.javaClass.simpleName)}
        }
        val edges=JSONArray()
        val result=SweepLensFit3250.fit(traces,edges).put("availablePoses",poses.size).put("attempts",attempts)
        val audit=JSONObject().put("fit",result)
            .put("columns","index,xMm,yMm,zTowardCameraMm,sigmaMm,views,splitAZmm,splitBZmm")
            .put("edges",edges)
        outputs["demolens/free_edge_sphere.json"]=audit.toString().toByteArray(Charsets.UTF_8)
        return result
    }

    internal fun analyzeSweep3250(session:Video3dControlledWindow3250.Session3250,
        grayFrames:List<Mat>,poses:List<Pose>,outputs:MutableMap<String,ByteArray>):JSONObject{
        val started=SystemClock.elapsedRealtime()
        val report=JSONObject().put("authority",false).put("measured_z_count",0)
            .put("method","SHARED_PRECAL_SWEEP_GRAY_NORMAL_PROFILE_PARALLAX")
            .put("photo_used_for_z",false).put("inference_count",0)
            .put("source_still_count",0).put("source_approach_count",0)
            .put("source_sweep_count",session.frames3250.size)
            .put("shared_pose_indices",JSONArray(poses.map{it.index}))
            .put("z_axis","PAPER_ZERO_POSITIVE_TOWARD_CAMERA")
            .put("rim_to_lens_z_sign",-1).put("paper_xy_origin","MARKER_SQUARE_CENTER")
        val audit=JSONArray();report.put("views",audit)
        fun save(name:String,body:String){outputs["demolens/"+name]=body.toByteArray(Charsets.UTF_8)}
        fun finish(status:String)=report.put("status",status)
            .put("total_ms",SystemClock.elapsedRealtime()-started)
        if(session.stage3250!="PRECAL")return finish("PRECAL_REQUIRED")
        val photo=session.precalStaticFil3250 ?: return finish("STATIC_FIL_MISSING")
        report.put("fil_session_id",photo.sessionId)
        val photoDepth=photo.depth;val photoRow=photo.row
        if(photoDepth.optInt("point_count")!=800)return finish("FIL_800_REQUIRED")
        save("static_fil_xy.json",photoDepth.toString())
        val guide=session.precalGuidanceAudit3250
        if(!session.illuminationCompleted3250 || guide==null ||
            !guide.optBoolean("guidanceCompleted") || !guide.optBoolean("minStoredFramesMet"))
            return finish("SHARED_SWEEP_INCOMPLETE")
        if(poses.size<3)return finish("INSUFFICIENT_SHARED_POSES")
        if(poses.any{it.index<=0 || it.index !in grayFrames.indices ||
            it.index !in session.frames3250.indices || center(it).z<=50.0} ||
            poses.map{session.frames3250[it.index].sensorNs3250}.distinct().size!=poses.size)
            return finish("INVALID_SHARED_POSES")
        val span=poses.maxOf{a->poses.maxOf{b->hypot(a.center[0]-b.center[0],a.center[1]-b.center[1])}}
        report.put("max_shared_xy_baseline_mm",span)
        if(span<8.0)return finish("INSUFFICIENT_SEPARATED_VIEWS")
        if(session.freeLensDebug3250){
            report.put("freeEdgeFit",try {
                freeEdge3250(poses,grayFrames,outputs)
            }catch(e:Exception){
                JSONObject().put("status","EDGE_ANALYSIS_FAILED").put("reason",e.javaClass.simpleName)
            })
        }
        val origin=V(MID,MID);val ppm=PPM
        val c=JSONArray().put(MID).put(MID)
        val attempts=JSONArray();report.put("anchor_attempts",attempts)
        // Prefer an endpoint so that the opposite end provides maximal parallax.
        val ranked=poses.sortedByDescending{p->poses.sumOf{q->
            hypot(p.center[0]-q.center[0],p.center[1]-q.center[1])}}
        for(anchor in ranked.take(3)){
            val selected=separated(poses,anchor)
            if(selected.size<3)continue
            val wi=anchor.index
            val a=rectified(anchor,grayFrames[wi])
            val smooth=Mat();val mask=Mat();val corners=MatOfPoint()
            try{
                val trace=JugoprexFirstCaptureSignedEdgeTracer3250.trace(a,MID,MID,ppm,
                    JugoprexFirstCaptureSignedEdgeTracer3250.Params3250(refineHalfWidthMm3250=0.8))
                attempts.put(JSONObject().put("index",wi).put("ok",trace.ok3250)
                    .put("reason",trace.reason3250))
                if(!trace.ok3250 || trace.outlinePx3250.size!=800)continue
                val ps=trace.outlinePx3250.map{V((it.x3250-MID)/ppm,(it.y3250-MID)/ppm)}
                if(ps.any{!it.norm().isFinite()||it.norm()>45.5})continue
                val points=JSONArray()
                for((i,p)in ps.withIndex())points.put(JSONObject().put("index",i)
                    .put("paper_x_mm",p.x).put("paper_y_mm",p.y)
                    .put("rectified_x_px",MID+p.x*ppm).put("rectified_y_px",MID+p.y*ppm))
                save("video_anchor_fil.json",JSONObject().put("winner_index",wi)
                    .put("point_count",800).put("points",points).put("px_per_mm",ppm)
                    .put("marker_center_rectified_px",c).put("source","SHARED_SWEEP_TRACE").toString())
                val cw=center(anchor)
                report.put("winner_sensor_timestamp_ns",session.frames3250[wi].sensorNs3250)
                    .put("selected_frame_indices",JSONArray(selected.map{it.index}))
                    .put("sampling_scale_px_per_mm",ppm).put("sampling_scale_source","A4_MARKERS_150MM")
                val tangents=ps.indices.map{(ps[(it+4)%800]-ps[(it+796)%800]).unit()}
                val normals=tangents.map{V(-it.y,it.x)}
                val maxR=ps.maxOf{it.norm()}
                val w=a.cols();val h=a.rows()
                Imgproc.GaussianBlur(a,smooth,Size(5.0,5.0),1.0)
                mask.create(h,w,CvType.CV_8UC1)
                val maskBytes=ByteArray(w*h)
                val paperExclusion=max(38.0,maxR+3)*ppm
                for(y in 40 until min(h-40,1500))for(x in 40 until w-40)
                    if(hypot(x-origin.x,y-origin.y)>paperExclusion)maskBytes[y*w+x]=255.toByte()
                mask.put(0,0,maskBytes)
                Imgproc.goodFeaturesToTrack(smooth,corners,250,0.01,20.0,mask,7,false,0.04)
                val features=corners.toArray()
                report.put("winner_camera_xyz_mm",cw.json()).put("winner_index",wi).put("paper_feature_count",features.size)
                fun gray(m:Mat)=Gray(m.cols(),m.rows(),ByteArray(m.cols()*m.rows()).also{m.get(0,0,it)})
                val ag=gray(smooth)
                val views=ArrayList<View>()
                for(f in selected.drop(1)){
                    val j=JSONObject().put("index",f.index).put("source","PRECAL_SHARED_SWEEP_Y")
                        .put("sensor_timestamp_ns",session.frames3250[f.index].sensorNs3250)
                    audit.put(j)
                    val b=rectified(f,grayFrames[f.index])
                    val bs=Mat();val registered=Mat();val hm=Mat(3,3,CvType.CV_64F)
                    try{
                        check(!b.empty()){"VIEW_UNAVAILABLE"}
                        Imgproc.GaussianBlur(b,bs,Size(5.0,5.0),1.0)
                        val r=register(smooth,bs,features,origin,ppm)
                        j.put("matches",r.matches).put("train",r.train).put("inliers",r.inliers)
                            .put("train_rms_px",r.rms).put("holdout_count",r.hold)
                            .put("paper_match_min_corr",0.85).put("paper_match_min_peak_gap",0.03)
                            .put("holdout_median_px",r.holdMedian).put("holdout_p75_px",r.holdP75)
                            .put("registration_winner_to_view",JSONArray(r.h.toList()))
                        val cam=center(f);val delta=cam-cw
                        j.put("camera_xyz_mm",cam.json()).put("baseline_xyz_mm",delta.json())
                            .put("baseline_mm",delta.norm()).put("shared_pose_rmse_px",f.rmse)
                        hm.put(0,0,*inv(r.h))
                        Imgproc.warpPerspective(b,registered,hm,Size(w.toDouble(),h.toDouble()),Imgproc.INTER_LINEAR)
                        Imgproc.GaussianBlur(registered,registered,Size(5.0,5.0),1.0)
                        val bg=gray(registered)
                        // Independent check on the printed 100 mm ring, using exactly
                        // the same normal-profile matcher that will measure the lens.
                        val ring=ArrayList<Double>()
                        for(k in 0 until 120){
                            val theta=2*PI*k/120;val n=V(cos(theta),sin(theta));val t=V(-n.y,n.x)
                            val p=origin+n*(50*ppm)
                            shift(profile(ag,p,n,t),bg,p,n,t)?.let{ring.add(it.px)}
                        }
                        val bias=med(ring);val ringRms=sqrt(ring.sumOf{it*it}/max(1,ring.size))
                        val ringP75=quant(ring.map{abs(it)},0.75)
                        // Do not zero a lens by subtracting a scalar paper bias:
                        // a biased control rejects the entire view.
                        // Rectification upsamples video; subpixel sampling does not create native detail.
                        val nativeFloor=max(0.35,0.25*ppm*max(
                            cam.z/min(f.k.fx3250,f.k.fy3250),
                            cw.z/min(anchor.k.fx3250,anchor.k.fy3250)))
                        val noise=max(nativeFloor,max(r.rms,max(r.holdMedian,ringRms)))
                        j.put("native_sampling_noise_floor_px",nativeFloor)
                        j.put("ring_matches",ring.size).put("ring_bias_px",finite(bias))
                            .put("ring_rms_px",finite(ringRms)).put("ring_abs_p75_px",finite(ringP75))
                            .put("normal_noise_px",noise)
                        check(r.holdMedian<=0.9&&r.holdP75<=2.0&&ring.size>=60&&abs(bias)<=0.5&&ringP75<=0.9){"PAPER_CONTROL_REJECTED"}
                        views.add(View(f.index,cam,bg,noise));j.put("status","REGISTERED")
                    }catch(e:Exception){j.put("status","REJECTED").put("reason",e.message?:e.javaClass.simpleName)}
                    finally{b.release();bs.release();registered.release();hm.release()}
                }
                report.put("registered_other_views",views.size).put("neural_inference_used",false)
                    .put("registered_still_views",0).put("registered_approach_views",0)
                    .put("registered_sweep_views",views.size)
                    .put("max_baseline_mm",views.maxOfOrNull{(it.cam-cw).norm()}?:0.0)
                if(views.size<2)return finish("INSUFFICIENT_REGISTERED_SWEEP_VIEWS")
                val samples=ArrayList<Sample>(800)
                val observations=StringBuilder("index,view,coefficient_px_per_mm,shift_px,correlation,noise_px\n")
                val csv=StringBuilder("index,paper_x_mm,paper_y_mm,z_candidate_mm,x_surface_mm,y_surface_mm,sigma_z_mm,normalized_rms,support,status\n")
                fun fmt(v:Double)=if(v.isFinite())String.format(Locale.US,"%.6f",v)else ""
                for(i in ps.indices){
                    val p=ps[i];val n=normals[i];val t=tangents[i];val pix=origin+p*ppm
                    val ref=profile(ag,pix,n,t);val obs=ArrayList<Obs>()
                    for(view in views){
                        val cv=view.cam
                        val coeff=(p-cv+(cw-p)*(cv.z/cw.z)).dot(n)*ppm/cv.z
                        if(abs(coeff)<0.08)continue
                        val q=shift(ref,view.gray,pix,n,t)?:continue
                        obs.add(Obs(view.index,coeff,cv.z,q.px,view.noise,q.corr))
                        observations.appendLine(listOf(i,view.index,fmt(coeff),fmt(q.px),fmt(q.corr),fmt(view.noise)).joinToString(","))
                    }
                    val z=estimate(p,cw,obs);samples.add(Sample(i,p,z))
                    csv.appendLine(listOf(i,fmt(p.x),fmt(p.y),fmt(z.z),fmt(z.xyz?.x?:Double.NaN),
                        fmt(z.xyz?.y?:Double.NaN),fmt(z.sigma),fmt(z.rms),z.support,z.status).joinToString(","))
                }
                save("VIDEO_FIL800_XYZ_parallax.csv",csv.toString());save("VIDEO_FIL800_parallax_observations.csv",observations.toString())
                val candidates=samples.filter{it.h.status=="EXPERIMENTAL_Z_CANDIDATE"}
                val all=samples.filter{it.h.z.isFinite()}
                val statusCounts=JSONObject()
                for((key,value)in samples.groupingBy{it.h.status}.eachCount())statusCounts.put(key,value)
                report.put("candidate_count",candidates.size).put("solved_signed_count",all.size)
                    .put("status_counts",statusCounts).put("median_sigma_z_mm",finite(med(all.map{it.h.sigma})))
                    .put("candidate_z_median_mm",finite(med(candidates.map{it.h.z})))
                    .put("candidate_z_p05_mm",finite(quant(candidates.map{it.h.z},0.05)))
                    .put("candidate_z_p95_mm",finite(quant(candidates.map{it.h.z},0.95)))
                // Paper outside FIL is the known reference plane, not a measured
                // dense cloud. Unknown transparent interior stays NaN unless an
                // accepted spherical model is available.
                fun inside(x:Double,y:Double):Boolean{
                    var inPoly=false;var j=ps.lastIndex
                    for(i in ps.indices){val a0=ps[i];val b0=ps[j]
                        if((a0.y>y)!=(b0.y>y)&&x<(b0.x-a0.x)*(y-a0.y)/(b0.y-a0.y)+a0.x)inPoly=!inPoly
                        j=i
                    };return inPoly
                }
                var sphere:Sphere?=null
                if(session.freeLensDebug3250){
                    val measured=candidates.mapNotNull { sample ->
                        sample.h.xyz?.let { q ->
                            SweepLensFit3250.Edge(sample.index,q.x,q.y,q.z,sample.h.sigma)
                        }
                    }
                    val global=SweepLensFit3250.evaluate(measured,DoubleArray(ps.size){ps[it].x},
                        DoubleArray(ps.size){ps[it].y},registeredProfiles=true)
                    report.put("registeredGlobalFit",global)
                    if(global.optString("status")==SweepLensFit3250.READY){
                        val c=V(global.getDouble("centerPaperXmm"),global.getDouble("centerPaperYmm"))
                        sphere=Sphere(c,1/global.getDouble("radiusMm"),global.getDouble("apexHeightMm"),
                            global.getDouble("rmsMm"))
                    }
                }else if(candidates.size>=400 && candidates.groupBy{it.index/100}.let { bins ->
                        bins.size==8 && bins.values.all{it.size>=20}
                    }){
                    // Existing non-debug reconstruction remains unchanged.
                    val xmin=ps.minOf{it.x};val xmax=ps.maxOf{it.x};val ymin=ps.minOf{it.y};val ymax=ps.maxOf{it.y}
                    // Balance contour sectors and keep a spatially disjoint test subset.
                    val train=candidates.filter{(it.index/50)%2==0}
                    val test=candidates.filter{(it.index/50)%2==1}
                    val s=sphereFit(train,xmin,xmax,ymin,ymax)
                    if(s!=null&&test.size>=120&&s.k>1e-6){
                        val flat=med(train.map{it.h.z})
                        val err=test.map{val p=it.h.xyz!!;p.z-s.a+sag((V(p.x,p.y)-s.center).dot(V(p.x,p.y)-s.center),s.k)}
                        val flatErr=test.map{it.h.z-flat}
                        val rms=sqrt(err.sumOf{it*it}/err.size)
                        val fr=sqrt(flatErr.sumOf{it*it}/flatErr.size)
                        val refit=sphereFit(test,xmin,xmax,ymin,ymax)
                        val agree=refit!=null&&refit.k>0&&abs(refit.k-s.k)/max(refit.k,s.k)<=0.25
                        val sg=sag(676.0,s.k)
                        report.put("sphere_candidate",JSONObject().put("radius_mm",1/s.k)
                            .put("sagitta_d52_mm",finite(sg)).put("center_xy_mm",s.center.json())
                            .put("apex_height_mm",s.a).put("holdout_rms_mm",finite(rms))
                            .put("flat_holdout_rms_mm",fr).put("split_curvature_agrees",agree))
                        if(rms.isFinite()&&rms<=1.0&&rms<0.75*fr&&agree&&inside(s.center.x,s.center.y)&&s.a>0)
                            sphere=sphereFit(candidates,xmin,xmax,ymin,ymax)?.takeIf{it.k>0&&inside(it.center.x,it.center.y)}
                    }
                }
                val g=201;val step=0.5
                val grid=FloatArray(g*g){Float.NaN};val kind=ByteArray(g*g)
                val surface=sphere
                for(y in 0 until g)for(x in 0 until g){
                    val p=V((x-100)*step,(y-100)*step);val k=y*g+x
                    if(p.norm()>50)continue
                    if(!inside(p.x,p.y)){grid[k]=0f;kind[k]=1;continue}
                    kind[k]=2
                    if(surface!=null){
                        val z=sphereZ(p,cw,surface)
                        if(z.isFinite()&&z>=0){grid[k]=z.toFloat();kind[k]=3}
                    }
                }
                val bytes=ByteBuffer.allocate(grid.size*4).order(ByteOrder.LITTLE_ENDIAN)
                bytes.asFloatBuffer().put(grid)
                outputs["demolens/burst_circle_z_mm_201x201.f32"]=bytes.array()
                outputs["demolens/burst_circle_mask_201x201.u8"]=kind
                report.put("grid_size",g).put("grid_step_mm",step).put("grid_origin_xy_mm",JSONArray().put(-50).put(-50))
                    .put("grid_mask","0 outside,1 known paper plane,2 unobserved lens,3 inferred spherical model")
                    .put("grid_inferred_count",kind.count{it.toInt()==3})
                    .put("candidate_thresholds_experimental",JSONObject().put("max_sigma_z_mm",2.0)
                        .put("min_normal_sensitivity_px_per_mm",0.08).put("min_independent_views",2))
                if(surface!=null){
                    report.put("spherical_fit",JSONObject().put("radius_mm",1/surface.k)
                        .put("base_diopters_index_1_530",530*surface.k)
                        .put("sagitta_d52_mm",finite(sag(676.0,surface.k)))
                        .put("cusp_xyz_mm",V(surface.center.x,surface.center.y,surface.a).json()))
                }
                // Transfer only AFTER the video solution. The JPEG never enters
                // registration, height estimation, or the sphere fit. The marker
                // target canvas is shared, so map the physical video points to the
                // photo's paper rays, not to equal array indices.
                run {
                    val transfer=JSONObject()
                    report.put("photo_transfer",transfer)
                    runCatching {
                        check(photoDepth.optInt("point_count")==800){"PHOTO_FIL_REQUIRED"}
                        val pg=photoRow.getJSONObject("geometry")
                        val pm=pg.getJSONArray("markers_target_px")
                        val vm=JSONArray()
                        for((x,y)in listOf(-75 to -75,75 to -75,75 to 75,-75 to 75))
                            vm.put(JSONArray().put(MID+x*ppm).put(MID+y*ppm))
                        check(pm.length()==4&&vm.length()==4){"COMMON_MARKERS_REQUIRED"}
                        val markerDelta=(0 until 4).maxOf{i->
                            val a0=pm.getJSONArray(i);val b0=vm.getJSONArray(i)
                            hypot(a0.getDouble(0)-b0.getDouble(0),a0.getDouble(1)-b0.getDouble(1))
                        }
                        check(markerDelta<=0.1){"COMMON_TARGET_CANVAS_MISMATCH"}
                        val pc=photoDepth.getJSONArray("circle_center_rectified_px")
                        val photoPpm=photoDepth.getDouble("px_per_mm")
                        val centerDelta=hypot(pc.getDouble(0)-c.getDouble(0),pc.getDouble(1)-c.getDouble(1))/ppm
                        val scaleDelta=abs(photoPpm/ppm-1)
                        transfer.put("photo_circle_to_marker_center_mm",centerDelta)
                            .put("paper_scale_relative_difference",scaleDelta)
                            .put("marker_target_delta_px",markerDelta)
                        check(centerDelta<=1.0&&scaleDelta<=0.02){"VIDEO_PHOTO_PAPER_CALIBRATION_MISMATCH"}
                        val photoOrigin=V(c.getDouble(0),c.getDouble(1))
                        val cp=camera(photoRow,eye,photoOrigin,ppm).center
                        transfer.put("photo_camera_in_video_coordinates_mm",cp.json())
                        val pp=photoDepth.getJSONArray("points")
                        val photoPoints=List(800){i->val q=pp.getJSONObject(i)
                            V((q.getDouble("rectified_x_px")-c.getDouble(0))/ppm,
                                (q.getDouble("rectified_y_px")-c.getDouble(1))/ppm)}
                        data class Projected(val sample:Sample,val q:V)
                        val projected=candidates.mapNotNull{sample->
                            val xyz=sample.h.xyz!!
                            if(xyz.z>=cp.z-1)return@mapNotNull null
                            Projected(sample,V((cp.z*xyz.x-cp.x*xyz.z)/(cp.z-xyz.z),
                                (cp.z*xyz.y-cp.y*xyz.z)/(cp.z-xyz.z)))
                        }
                        val matched=photoPoints.map{p->
                            projected.minByOrNull{(it.q-p).norm()}?.takeIf{(it.q-p).norm()<=0.40}
                        }
                        val support=matched.count{it!=null}
                        val distinct=matched.mapNotNull{it?.sample?.index}.toSet().size
                        val sectorCounts=(0 until 8).map{i->matched.subList(i*100,(i+1)*100).count{it!=null}}
                        val sphereTransfer=surface!=null&&support>=400&&distinct>=250&&sectorCounts.all{it>=20}
                        val out=StringBuilder("index,r_original_mm,x_paper_mm,y_paper_mm,z_candidate_mm,video_index,match_mm,sigma_z_mm,z_sphere_mm,x_corrected_mm,y_corrected_mm,status\n")
                        for(i in photoPoints.indices){
                            val q=pp.getJSONObject(i);val p=photoPoints[i];val m=matched[i]
                            val z=m?.sample?.h?.z?:Double.NaN
                            val hz=if(sphereTransfer)sphereZ(p,cp,surface!!)else Double.NaN
                            val validHz=hz.isFinite()&&hz>=0&&hz<cp.z
                            val x=if(validHz)p.x+(cp.x-p.x)*hz/cp.z else Double.NaN
                            val y=if(validHz)p.y+(cp.y-p.y)*hz/cp.z else Double.NaN
                            // Map back into the original photo paper-coordinate units.
                            val xo=(c.getDouble(0)+x*ppm-pc.getDouble(0))/photoPpm
                            val yo=(c.getDouble(1)+y*ppm-pc.getDouble(1))/photoPpm
                            val state=if(validHz)"SPHERE_INFERRED" else if(m!=null)"VIDEO_Z_CANDIDATE" else "UNOBSERVED"
                            out.appendLine(listOf(i,fmt(q.getDouble("r_mm")),fmt(q.getDouble("paper_x_mm")),
                                fmt(q.getDouble("paper_y_mm")),fmt(z),m?.sample?.index?.toString()?:"",
                                fmt(if(m!=null)(m.q-p).norm()else Double.NaN),fmt(m?.sample?.h?.sigma?:Double.NaN),
                                fmt(if(validHz)hz else Double.NaN),fmt(xo),fmt(yo),state).joinToString(","))
                        }
                        save("FIL800_XYZ_video_transfer.csv",out.toString())
                        transfer.put("status",if(sphereTransfer)"SPHERE_TRANSFER_EXPERIMENTAL" else if(support>0)"CANDIDATES_ONLY" else "NO_MATCHED_Z")
                            .put("matched_photo_points",support).put("distinct_video_points",distinct)
                            .put("sector_counts",JSONArray(sectorCounts)).put("sphere_transfer",sphereTransfer)
                            .put("max_match_distance_mm",0.40)
                    }.onFailure{transfer.put("status","TRANSFER_REJECTED").put("reason",it.message?:it.javaClass.simpleName)}
                }
                return finish(if(surface!=null)"SPHERE_EXPERIMENTAL_NOT_VALIDATED" else if(candidates.isEmpty())
                    "Z_UNRESOLVED" else "PERIMETER_CANDIDATES_ONLY")
            }finally{a.release();smooth.release();mask.release();corners.release()}
        }
        return finish(if(attempts.length()==0)"INSUFFICIENT_SEPARATED_VIEWS" else "VIDEO_FIL_UNRESOLVED")
    }
}
