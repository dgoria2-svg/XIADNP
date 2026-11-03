package com.dg.precaldnp.ui

import android.graphics.PointF
import kotlin.math.*

/** One common transform for the observed Precal front, both FILs and bridge.
 * x/y scaling is an image registration parameter, never a change to source mm. */
internal object WorkMaskPrecalGeometry3250 {
    data class Pose3250(val cx:Float,val cy:Float,val tx:Float,val ty:Float,
        val sx:Float,val sy:Float,val degrees:Float,val mirror:Boolean) {
        private val co get()=cos(Math.toRadians(degrees.toDouble())).toFloat()
        private val si get()=sin(Math.toRadians(degrees.toDouble())).toFloat()
        fun map(p:PointF):PointF {
            val x=(p.x-cx)*sx*(if(mirror)-1f else 1f);val y=(p.y-cy)*sy
            return PointF(tx+co*x-si*y,ty+si*x+co*y)
        }
        fun inverse(p:PointF):PointF {
            val x=p.x-tx;val y=p.y-ty
            return PointF(cx+(co*x+si*y)/sx*(if(mirror)-1f else 1f),cy+(-si*x+co*y)/sy)
        }
        fun matrix():List<Float> {
            val a=co*sx*(if(mirror)-1f else 1f);val b=-si*sy
            val c=si*sx*(if(mirror)-1f else 1f);val d=co*sy
            return listOf(a,b,tx-a*cx-b*cy,c,d,ty-c*cx-d*cy)
        }
    }
    data class Sample3250(val p:PointF,val group:Int)
    data class Fit3250(val pose:Pose3250,val coincidenceScore:Float,val coverage:Float,
        val sectors:List<Float>,val supportedSectors:List<Int>,val meanErrorMm:Float,
        val accepted:Boolean,val reason:String,val anisotropic:Boolean,val evaluations:Int,
        val isotropicScore:Float,val anisotropicScore:Float,val matchedCount:Int,
        val sampleCount:Int,val matchRadiusPx:Float,val matchedSamples:BooleanArray,
        val seedPose:Pose3250,val anisotropyProbePose3250:Pose3250?=null)

    fun fit3250(e:WorkMaskRgbEvidence3250.Evidence3250,samples:List<Sample3250>,
        sourcePpm:Float,pupilRoll:Float,sourceBridgeCenter:PointF,
        targetMidlineAnchor:PointF,initialScale:Float,fixedScale3250:Boolean=false,
        autoChooseAnisotropy3250:Boolean=true):Fit3250 {
        require(samples.size>=64&&sourcePpm.isFinite()&&sourcePpm>0f)
        require(initialScale.isFinite()&&initialScale>0f&&pupilRoll.isFinite())
        require(listOf(sourceBridgeCenter.x,sourceBridgeCenter.y,
            targetMidlineAnchor.x,targetMidlineAnchor.y).all {it.isFinite()})
        val w=e.roi3250.width();val h=e.roi3250.height()
        // Anchor the observed Precal bridge midpoint to the official ROI
        // midline. Neither mask bounds nor gated RGB bounds seed this pose.
        // The caller supplies only a landmark/source-placement scale guess;
        // RGB correspondence, not that guess, determines the final scale.
        val seed=initialScale
        val ppm=sourcePpm*seed
        val matchRadius=max(1f,.35f*ppm)
        val centerX=sourceBridgeCenter.x;val centerY=sourceBridgeCenter.y
        val targetX=targetMidlineAnchor.x;val targetY=targetMidlineAnchor.y
        val seedPose=Pose3250(centerX,centerY,targetX,targetY,seed,seed,pupilRoll,false)
        val groupCounts=IntArray(16)
        for(s in samples) { require(s.group in 0 until 16);groupCounts[s.group]++ }
        val activeGroups=groupCounts.count {it>0}
        val weights=FloatArray(16) {if(groupCounts[it]>0)1f/(activeGroups*groupCounts[it]) else 0f}
        var evaluations=0
        fun field(p:PointF):Float {
            if(p.x<0f||p.y<0f||p.x>=w-1||p.y>=h-1)return Float.POSITIVE_INFINITY
            val x=p.x.toInt();val y=p.y.toInt();val i=y*w+x
            val fx=p.x-x;val fy=p.y-y
            return (e.distances3250[i]*(1-fx)*(1-fy)+e.distances3250[i+1]*fx*(1-fy)+
                e.distances3250[i+w]*(1-fx)*fy+e.distances3250[i+w+1]*fx*fy)
        }
        fun allowed(p:Pose3250)=p.sx in seed*.60f..seed*1.55f&&p.sy in seed*.60f..seed*1.55f&&
            p.sy/p.sx in .60f..1.55f&&abs(p.degrees-pupilRoll)<=15f&&
            abs(p.tx-targetX)<=w*.22f&&abs(p.ty-targetY)<=h*.22f
        // Mask is a spatial prior, never a hard border. The search may recover
        // actual RGB evidence just outside the WorkMask. Inside gets a modest
        // preference, but a missing RGB edge is never rewarded.
        fun priorWeight(point:PointF):Float {
            val xx=point.x.toInt();val yy=point.y.toInt()
            if(xx !in 0 until w || yy !in 0 until h)return 0.75f
            return if(e.mask3250[yy*w+xx].toInt()!=0) 1f else .75f
        }
        // RGB orientation is the *gradient normal*, FIL derivative is tangent.
        // Absolute dot-product handles the unknown contrast polarity.
        fun orientationWeight(pose:Pose3250,index:Int,point:PointF):Float {
            val xx=point.x.roundToInt();val yy=point.y.roundToInt()
            if(xx !in 1 until w-1||yy !in 1 until h-1)return .5f
            val rgbDeg=e.angles3250[yy*w+xx]
            if(!rgbDeg.isFinite())return .5f
            val previous=samples[(index-1+samples.size)%samples.size]
            val following=samples[(index+1)%samples.size]
            if(previous.group!=samples[index].group||following.group!=samples[index].group)return 1f
            val before=pose.map(previous.p);val after=pose.map(following.p)
            val tx=after.x-before.x;val ty=after.y-before.y
            val norm=hypot(tx.toDouble(),ty.toDouble()).toFloat()
            if(norm<1e-3f)return 1f
            val theta=Math.toRadians(rgbDeg.toDouble())
            val nx=cos(theta).toFloat();val ny=sin(theta).toFloat()
            val normalAgreement=abs((tx*ny-ty*nx)/norm).coerceIn(0f,1f)
            return .5f+.5f*normalAgreement
        }
        fun agreement(p:Pose3250,radius:Float):Float {
            if(!allowed(p))return Float.NEGATIVE_INFINITY
            evaluations++
            var support=0f
            for((index,s) in samples.withIndex()) {
                val mapped=p.map(s.p)
                val d=field(mapped)
                // Compact positive correspondence reward. Missing fragments,
                // occlusions and distant clutter contribute exactly zero;
                // their distance cannot pull the pose. No mask IoU is used.
                if(d<radius) {
                    val u=d/radius;val near=1f-u*u
                    support+=weights[s.group]*near*near*priorWeight(mapped)*orientationWeight(p,index,mapped)
                }
            }
            return support
        }
        fun optimize(initial:Pose3250,anisotropic:Boolean):Pair<Pose3250,Float> {
            var p=initial
            val moves=floatArrayOf(10f,4f,1.5f,.5f)
            val scales=floatArrayOf(.06f,.025f,.01f,.003f)
            val angles=floatArrayOf(2f,.8f,.3f,.1f)
            val radii=floatArrayOf(max(matchRadius,1.5f*ppm),max(matchRadius,.9f*ppm),
                max(matchRadius,.6f*ppm),matchRadius)
            for(level in moves.indices) {
                var support=agreement(p,radii[level])
                for(iteration in 0 until 4) {
                    var changed=false
                    for(axis in 0 until (if(anisotropic)5 else 4))for(sign in listOf(-1f,1f)) {
                        if(fixedScale3250&&!anisotropic&&axis==2)continue
                        val q=when(axis) {
                            0->p.copy(tx=p.tx+sign*moves[level])
                            1->p.copy(ty=p.ty+sign*moves[level])
                            2->if(anisotropic)p.copy(sx=p.sx+sign*seed*scales[level])
                                else p.copy(sx=p.sx+sign*seed*scales[level],sy=p.sy+sign*seed*scales[level])
                            3->p.copy(degrees=p.degrees+sign*angles[level])
                            else->p.copy(sy=p.sy+sign*seed*scales[level])
                        }
                        val next=agreement(q,radii[level])
                        if(next>support+1e-5f) {p=q;support=next;changed=true}
                    }
                    if(!changed)break
                }
            }
            return p to agreement(p,matchRadius)
        }
        var best:Pair<Pose3250,Float>?=null
        for(mirror in listOf(false,true))for(angle in listOf(-5f,0f,5f))
            for(scale in if(fixedScale3250)listOf(1f)else listOf(.70f,.85f,1f,1.20f,1.40f)) {
            val initial=seedPose.copy(sx=seed*scale,sy=seed*scale,degrees=pupilRoll+angle,mirror=mirror)
            val candidate=optimize(initial,false)
            if(best==null||candidate.second>best!!.second)best=candidate
        }
        val isotropic=checkNotNull(best)
        val aniso=optimize(isotropic.first,true)
        // Compare both poses at the same final RGB tolerance, independent
        // of candidate scale. Anisotropy must improve correspondence support.
        val useAniso=autoChooseAnisotropy3250&&!fixedScale3250&&
            aniso.second>isotropic.second*1.03f&&aniso.second-isotropic.second>.01f
        val chosen=if(useAniso)aniso else isotropic
        val pose=chosen.first
        val finalPpm=sourcePpm*sqrt(pose.sx*pose.sy)
        val count=IntArray(16);val hits=IntArray(16)
        val matchedSamples=BooleanArray(samples.size)
        var sum=0f;var totalHits=0
        for((index,s) in samples.withIndex()) {
            val d=field(pose.map(s.p));count[s.group]++
            if(d<=matchRadius) {hits[s.group]++;totalHits++;sum+=d;matchedSamples[index]=true}
        }
        val sectors=(0 until 16).map { if(count[it]>=4)hits[it].toFloat()/count[it] else 0f }
        val supported=listOf((0 until 8).count {sectors[it]>=.40f},(8 until 16).count {sectors[it]>=.40f})
        val coverage=totalHits.toFloat()/samples.size
        // Report residual only for observed correspondences. Coverage and
        // bilateral sector gates separately reject insufficient support.
        val error=if(totalHits>0)sum/totalHits/finalPpm else Float.NaN
        val boundary=pose.sx<=seed*.61f||pose.sy<=seed*.61f||pose.sx>=seed*1.54f||pose.sy>=seed*1.54f||
            pose.sy/pose.sx<=.61f||pose.sy/pose.sx>=1.54f||abs(pose.degrees-pupilRoll)>=14.8f||
            abs(pose.tx-targetX)>=w*.215f||abs(pose.ty-targetY)>=h*.215f
        val reason=when {
            !chosen.second.isFinite()->"NO_FINITE_POSE"
            boundary->"POSE_AT_SEARCH_BOUNDARY"
            supported.any {it<6}->"INSUFFICIENT_RGB_SECTORS"
            coverage<.60f->"INSUFFICIENT_RGB_COVERAGE"
            else->"RGB_MATCH"
        }
        return Fit3250(pose,chosen.second,coverage,sectors,supported,error,reason=="RGB_MATCH",reason,useAniso,evaluations,
            isotropic.second,aniso.second,totalHits,samples.size,matchRadius,matchedSamples,seedPose,aniso.first)
    }

    /** Bridge calibration may not override better full-front RGB support. */
    fun bridgeCorrectionSupported3250(base:Fit3250,candidate:Fit3250):Boolean =
        candidate.coincidenceScore.isFinite()&&base.coincidenceScore.isFinite()&&
        candidate.coincidenceScore+1e-6f>=base.coincidenceScore&&
        candidate.matchedCount>=base.matchedCount&&
        candidate.supportedSectors.zip(base.supportedSectors).all {(after,before)->after>=before}

    /** Re-evaluate all poses at the same RGB evidence and pixel tolerance. */
    fun recheck3250(e:WorkMaskRgbEvidence3250.Evidence3250,samples:List<Sample3250>,
        base:Fit3250,pose:Pose3250,sourcePpm:Float):Fit3250 {
        val w=e.roi3250.width();val h=e.roi3250.height();val radius=base.matchRadiusPx
        val count=IntArray(16);val hits=IntArray(16);val matched=BooleanArray(samples.size)
        var sum=0f;var score=0f;var total=0
        for(s in samples)count[s.group]++
        val active=count.count {it>0}
        for((k,s)in samples.withIndex()) {
            val p=pose.map(s.p)
            if(p.x<0f||p.y<0f||p.x>=w-1||p.y>=h-1)continue
            val x=p.x.toInt();val y=p.y.toInt();val i=y*w+x
            val fx=p.x-x;val fy=p.y-y
            val d=e.distances3250[i]*(1-fx)*(1-fy)+e.distances3250[i+1]*fx*(1-fy)+
                e.distances3250[i+w]*(1-fx)*fy+e.distances3250[i+w+1]*fx*fy
            if(d<=radius) {
                matched[k]=true;hits[s.group]++;total++;sum+=d
                val near=1f-(d/radius)*(d/radius)
                val priorWeight=if(e.mask3250[i].toInt()!=0)1f else .75f
                score+=near*near*priorWeight/(active*count[s.group])
            }
        }
        val sectors=(0 until 16).map {if(count[it]>=4)hits[it].toFloat()/count[it]else 0f}
        val supported=listOf((0 until 8).count {sectors[it]>=.4f},(8 until 16).count {sectors[it]>=.4f})
        val coverage=total.toFloat()/samples.size
        val reason=when {
            base.reason=="POSE_AT_SEARCH_BOUNDARY"||base.reason=="NO_FINITE_POSE"->base.reason
            supported.any {it<6}->"INSUFFICIENT_RGB_SECTORS"
            coverage<.60f->"INSUFFICIENT_RGB_COVERAGE"
            else->"RGB_MATCH"
        }
        return base.copy(pose=pose,coincidenceScore=score,coverage=coverage,sectors=sectors,
            supportedSectors=supported,meanErrorMm=if(total>0)sum/total/(sourcePpm*sqrt(pose.sx*pose.sy))else Float.NaN,
            accepted=reason=="RGB_MATCH",reason=reason,matchedCount=total,matchedSamples=matched)
    }

    /** A bridge endpoint is observed in RGB near a predicted nasal boxing contact.
     * No value of the reference bridge participates in this nearest-edge lookup. */
    fun observed3250(expected:PointF,e:WorkMaskRgbEvidence3250.Evidence3250,radius:Float):PointF? {
        val w=e.roi3250.width();val h=e.roi3250.height()
        var best=Float.POSITIVE_INFINITY;var point:PointF?=null
        val r=ceil(radius.toDouble()).toInt()
        for(y in max(0,expected.y.roundToInt()-r)..min(h-1,expected.y.roundToInt()+r))
            for(x in max(0,expected.x.roundToInt()-r)..min(w-1,expected.x.roundToInt()+r)) {
                if(e.edges3250[y*w+x].toInt()==0)continue
                val dx=x-expected.x;val dy=y-expected.y;val distance=dx*dx+dy*dy
                if(distance<=radius*radius&&distance<best) {best=distance;point=PointF(x.toFloat(),y.toFloat())}
            }
        return point
    }

    fun intersections3250(poly:List<PointF>,value:Float,vertical:Boolean):List<Float> {
        val out=ArrayList<Float>()
        for(i in poly.indices) {
            val a=poly[i];val b=poly[(i+1)%poly.size]
            val av=if(vertical)a.x else a.y;val bv=if(vertical)b.x else b.y
            if(abs(bv-av)<1e-6f||value<min(av,bv)||value>=max(av,bv))continue
            val t=(value-av)/(bv-av)
            out.add(if(vertical)a.y+t*(b.y-a.y) else a.x+t*(b.x-a.x))
        }
        return out.sorted()
    }
}

