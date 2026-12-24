package com.dg.precaldnp.ui

import com.dg.precaldnp.ui.PrecalPanorama003250.Camera
import com.dg.precaldnp.ui.PrecalPanorama003250.XYZ
import com.dg.precaldnp.ui.Video3dEvidenceReconstructor3250.Pose
import com.dg.precaldnp.ui.Video3dControlledWindow3250.PrecalRgbEvidenceMask3250
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.*
import org.opencv.video.Video
import kotlin.math.*

/** Independent PRECAL diagnostic. FIL indices are immutable; every measured
 * point comes from observed image evidence. Frame 00 defines identity only. */
internal object PrecalFilSweep3d3250 {
    private const val BAND = 1.0
    private data class Seed(val side:Int,val index:Int,val u:Double,val v:Double,
        val pixel:Point,val plane:XYZ,val strength:Double,val sourceId:String?=null)
    private data class Obs(val camera:Camera,val pixel:Point,val atZero:XYZ,val dx:Double,val dy:Double)
    private data class Fit(val seed:Seed,val xyz:XYZ,val obs:List<Obs>,val rms:Double,val sigma:Double)
    private fun xyz(p:XYZ)=JSONObject().put("xMm",p.x).put("yMm",p.y).put("zMm",p.z)
        .put("heightAbovePaperMm",-p.z)
    private fun distance(a:Point,b:Point)=hypot(a.x-b.x,a.y-b.y)
    private fun point(p:PrecalPanorama003250.UV)=Point(p.x,p.y)
    private fun finite(p:Point)=p.x.isFinite()&&p.y.isFinite()
    private fun inImage(p:Point,m:Mat)=finite(p)&&p.x>=3&&p.y>=3&&p.x<m.cols()-3&&p.y<m.rows()-3
    private fun maskAt(mask:PrecalRgbEvidenceMask3250,u:Double,v:Double):Boolean {
        val x=u.roundToInt();val y=v.roundToInt()
        return x in 0 until mask.width3250 && y in 0 until mask.height3250 &&
            mask.pixels3250[y*mask.width3250+x].toInt()!=0
    }
    private fun select(poses:List<Pose>):List<Pose> {
        val valid=poses.filter{it.index>0}.distinctBy{it.index}.sortedBy{it.index}
        if(valid.size<=15)return valid
        return (0 until 15).map{valid[(it*(valid.size-1)/14.0).roundToInt()]}
    }
    private fun grad(plane:PrecalFilMembership3250.Plane,p:Point):Double {
        val dx=plane.sample(p.x+1,p.y)-plane.sample(p.x-1,p.y)
        val dy=plane.sample(p.x,p.y+1)-plane.sample(p.x,p.y-1)
        return hypot(dx,dy)
    }
    private class EdgeRows(val edge:Mat) {
        private val rows=HashMap<Int,ByteArray>()
        fun near(p:Point):Boolean {
            val x=p.x.roundToInt();val y=p.y.roundToInt()
            for(j in y-2..y+2) {
                if(j !in 0 until edge.rows())continue
                val row=rows.getOrPut(j){ByteArray(edge.cols()).also{edge.get(j,0,it)}}
                for(i in x-2..x+2)if(i in row.indices&&row[i].toInt()!=0)return true
            }
            return false
        }
    }
    // Each actual observation defines a ray in the common paper coordinates.
    private fun observe(cam:Camera,p:Point):Obs? {
        val a=cam.ray(p.x,p.y,0.0)?:return null
        val b=cam.ray(p.x,p.y,-1.0)?:return null
        return Obs(cam,p,a,a.x-b.x,a.y-b.y)
    }
    // Least-squares intersection of rays, independent of any imposed shape.
    private fun intersect(observations:List<Obs>):Pair<XYZ,Double>? {
        if(observations.size<2)return null
        val ax=observations.map{it.atZero.x}.average()
        val ay=observations.map{it.atZero.y}.average()
        val dx=observations.map{it.dx}.average()
        val dy=observations.map{it.dy}.average()
        val info=observations.sumOf{(it.dx-dx).pow(2)+(it.dy-dy).pow(2)}
        if(info<1e-8)return null
        val z=-observations.sumOf{(it.atZero.x-ax)*(it.dx-dx)+(it.atZero.y-ay)*(it.dy-dy)}/info
        val p=XYZ(ax+dx*z,ay+dy*z,z)
        if(!z.isFinite()||z !in -30.0..3.0)return null
        val mmPerPx=observations.map{abs(it.camera.pose.center[2])/it.camera.pose.k.fx3250}.average()
        return p to (.4*mmPerPx/sqrt(info))
    }
    private fun error(o:Obs,p:XYZ):Double =
        o.camera.project(p)?.let{distance(point(it),o.pixel)}?:Double.POSITIVE_INFINITY
    private fun baseline(a:Obs,b:Obs)=hypot(a.camera.pose.center[0]-b.camera.pose.center[0],
        a.camera.pose.center[1]-b.camera.pose.center[1])
    private fun fit(seed:Seed,all:List<Obs>,front:Camera,ppm:Double):Fit? {
        if(all.size<3)return null
        // Search pairs with real translation, validate against the other views.
        val candidates=ArrayList<Pair<XYZ,List<Obs>>>()
        for(i in all.indices)for(j in i+1 until all.size) {
            if(baseline(all[i],all[j])<8.0)continue
            val p=intersect(listOf(all[i],all[j]))?.first?:continue
            val q=front.project(p)?:continue
            if(hypot(q.x-seed.u,q.y-seed.v)>1.0*ppm)continue
            val inliers=all.filter{error(it,p)<=2.0}
            if(inliers.size>=3)candidates.add(p to inliers)
        }
        val best=candidates.maxWithOrNull(compareBy<Pair<XYZ,List<Obs>>>{it.second.size}
            .thenBy{-it.second.sumOf{o->error(o,it.first).pow(2)}})?:return null
        val refined=intersect(best.second)?:return null
        val p=refined.first
        val good=all.filter{error(it,p)<=2.0}
        if(good.size<3||good.size*2<all.size)return null
        val final=intersect(good)?:return null
        val q=front.project(final.first)?:return null
        if(hypot(q.x-seed.u,q.y-seed.v)>ppm)return null
        val rms=sqrt(good.map{error(it,final.first).pow(2)}.average())
        val sigma=final.second*max(1.0,rms/.4)
        if(!rms.isFinite()||rms>1.5||sigma>2.0)return null
        if(candidates.any{it.second.size>=good.size-1 &&
                abs(it.first.z-final.first.z)>max(2.0,2*sigma) &&
                it.second.map{o->error(o,it.first).pow(2)}.average()<=rms*rms+.15})return null
        return Fit(seed,final.first,good,rms,sigma)
    }
    private fun Fit.json()=PrecalFilSweep3d3250.xyz(xyz).put("rmsPx",rms).put("sigmaMm",sigma)
        .put("source",seed.sourceId ?: "SWEEP_LK").put("observations",JSONArray(obs.map{JSONObject().put("frame",it.camera.pose.index)
            .put("xPx",it.pixel.x).put("yPx",it.pixel.y)}))
    // Local limit: compare the middle measured Z with the progression
    // on both sides using the propagated ray uncertainty.
    private fun evolution(a:Fit,b:Fit,c:Fit,left:Double,right:Double):Double {
        val w=left/(left+right)
        val expected=a.xyz.z+(c.xyz.z-a.xyz.z)*w
        val uncertainty=sqrt(b.sigma.pow(2)+((1-w)*a.sigma).pow(2)+(w*c.sigma).pow(2))
        return abs(b.xyz.z-expected)/max(1e-9,uncertainty)
    }
    private fun bridgePath(left:Fit,right:Fit,candidates:List<Fit>,ppm:Double):List<Fit> {
        val nodes=listOf(left)+candidates.filter{it.seed.u>left.seed.u&&it.seed.u<right.seed.u}
            .sortedBy{it.seed.u}+listOf(right)
        val n=nodes.size
        if(n<4)return emptyList()
        val cost=Array(n){DoubleArray(n){Double.POSITIVE_INFINITY}}
        val parent=Array(n){IntArray(n){-1}}
        fun step(i:Int,j:Int)=(nodes[j].seed.u-nodes[i].seed.u)/ppm
        fun valid(i:Int,j:Int):Boolean {
            val a=nodes[i];val b=nodes[j]
            return step(i,j) in .35..5.0&&abs(a.xyz.x-b.xyz.x)<=5.0&&abs(a.xyz.y-b.xyz.y)<=5.0
        }
        fun penalty(i:Int,j:Int)=(step(i,j)-1.0).pow(2)+nodes[j].sigma.pow(2)*.1
        for(j in 1 until n-1)if(valid(0,j))cost[0][j]=penalty(0,j)
        for(j in 1 until n-1)for(i in 0 until j) {
            if(!cost[i][j].isFinite())continue
            for(k in j+1 until n) {
                if(!valid(j,k))continue
                val residual=evolution(nodes[i],nodes[j],nodes[k],step(i,j),step(j,k))
                if(residual>2.0)continue
                val score=cost[i][j]+residual.pow(2)+penalty(j,k)
                if(score<cost[j][k]){cost[j][k]=score;parent[j][k]=i}
            }
        }
        var j=n-1
        var i=(1 until j).minByOrNull{cost[it][j]}?:return emptyList()
        if(!cost[i][j].isFinite())return emptyList()
        val result=mutableListOf(nodes[j],nodes[i])
        while(i>0) {
            val k=parent[i][j]
            if(k<0)return emptyList()
            result.add(nodes[k]);j=i;i=k
        }
        return result.asReversed().takeIf{it.count{f->f.seed.side==2}>=2}?:emptyList()
    }
    // The independent original mask and its existing temporal branch guard
    // supply membership. Neither the search band nor a FIL index is evidence.
    fun evaluate(audit:JSONObject?,zero:Pose?,raw:List<Mat>,edges:List<Mat>,
                 poses:List<Pose>,mask:PrecalRgbEvidenceMask3250?,paperOk:Boolean,
                 depthGate:Double,membership:JSONObject?=null):JSONObject {
        val out=JSONObject().put("method","FIL_800_SWEEP_XYZ_CONTINUITY_V2")
            .put("metricAuthority",false).put("changesFaceOrFil",false)
            .put("bandMm",BAND).put("frame00UsedForDepth",false)
            .put("paperControlPassed",paperOk)
        fun stop(s:String)=out.put("status",s)
        if(audit==null||zero==null||mask==null||mask.fittedFilContours3250.size!=2)
            return stop("MISSING_FRONT_GEOMETRY")
        val h=audit.optJSONArray("decodedToBay")?:return stop("MISSING_FRONT_TRANSFORM")
        val ppm=mask.pxPerMm3250.toDouble()
        val front=Camera(zero,DoubleArray(9){h.getDouble(it)})
        val native=Camera(zero)
        val views=select(poses).filter{it.index in raw.indices&&it.index in edges.indices}
        out.put("frames",JSONArray(views.map{it.index}))
            .put("normalToleranceMm",.15)
            .put("sweepPoses",JSONArray(views.map{JSONObject().put("frameIndex",it.index)
                .put("r",JSONArray(it.r.toList())).put("t",JSONArray(it.t.toList()))
                .put("intrinsics",it.k.toJson3250())}))
        if(views.size<3)return stop("INSUFFICIENT_CALIBRATED_VIEWS")
        val guard=PrecalVideo3dRgbEvidenceSeeds3250.temporalRimMaskAudit3250(mask)
        guard.image3250.release()
        out.put("temporalGuard",guard.status3250)
        val safe=guard.mask3250
        val reference=PrecalFilMembership3250.Plane(raw[0])
        val seeds=ArrayList<Seed>()
        val frontEdges=EdgeRows(edges[0])
        val contours=mask.fittedFilContours3250
        val rows=contours.mapIndexed{side,poly->
            val area=poly.indices.sumOf{i->
                val a=poly[i];val b=poly[(i+1)%poly.size]
                a[0].toDouble()*b[1]-a[1].toDouble()*b[0]}
            poly.mapIndexed{index,v->
                val u=v[0].toDouble();val y=v[1].toDouble()
                val row=JSONObject().put("index",index).put("filX00",u).put("filY00",y)
                    .put("status","NO_OBSERVED_FRONT_EDGE")
                front.ray(u,y,0.0)?.let{row.put("referenceXY",xyz(it))}
                val a=poly[(index+poly.size-2)%poly.size];val b=poly[(index+2)%poly.size]
                val tx=(b[0]-a[0]).toDouble();val ty=(b[1]-a[1]).toDouble()
                val len=hypot(tx,ty)
                if(len>1e-6) {
                    val nx=sign(area)*ty/len;val ny=-sign(area)*tx/len
                    var best:Seed?=null
                    for(j in 0..4) {
                        val x=u+nx*ppm*j/4;val yy=y+ny*ppm*j/4
                        if(!maskAt(safe,x,yy))continue
                        val p=front.ray(x,yy,0.0)?:continue
                        val q=native.project(p)?.let(::point)?:continue
                        if(!inImage(q,raw[0]))continue
                        val strength=grad(reference,q)
                        if(frontEdges.near(q)&&strength>=24&&(best==null||strength>best.strength))
                            best=Seed(side,index,x,yy,q,p,strength)
                    }
                    best?.let{seeds.add(it);row.put("status","FRONT_EDGE_OBSERVED")
                        .put("frontXpx",it.pixel.x).put("frontYpx",it.pixel.y)
                        .put("bandOffsetMm",hypot(it.u-u,it.v-y)/ppm)}
                }
                row
            }
        }
        out.put("eyes",JSONArray(rows.mapIndexed{side,r->JSONObject()
            .put("side",if(side==0)"imageLeft" else "imageRight")
            .put("vertexCount",r.size).put("points",JSONArray(r))}))
        // Physical bridge: the first image supplies the opening guide only;
        // sample the actual lower bar boundary independently above that guide.
        val bridge=audit.optJSONObject("bridge")?.takeIf{it.optString("status")=="OBSERVED_2D"}
        val bridgeU=bridge?.let{(it.getDouble("leftOpeningX")+it.getDouble("rightOpeningX"))/2}
        val bridgeV=bridge?.optDouble("rowY",Double.NaN)
        if(bridge!=null&&bridgeU!=null&&bridgeV!=null&&bridgeV.isFinite()) {
            val left=bridge.getDouble("leftOpeningX")
            val right=bridge.getDouble("rightOpeningX")
            val count=ceil((right-left)/ppm).toInt()
            if(count in 1..80)for(j in 0..count) {
                val u=left+(right-left)*j/count
                val guide=front.ray(u,bridgeV,0.0)?:continue
                val guidePx=native.project(guide)?:continue
                val scale=native.project(guide.copy(y=guide.y+1))?:continue
                val pxPerMm=hypot(scale.x-guidePx.x,scale.y-guidePx.y)
                val y=reference.bar(guidePx.x,guidePx.y,pxPerMm)
                if(!y.isFinite())continue
                val q=Point(guidePx.x,y)
                val p=native.ray(q.x,q.y,0.0)?:continue
                val uv=front.project(p)?:continue
                if(inImage(q,raw[0])&&frontEdges.near(q))
                    seeds.add(Seed(2,j,uv.x,uv.y,q,p,grad(reference,q)))
            }
        }
        if(seeds.isEmpty())return stop("NO_FRONT_EVIDENCE")
        val observations=seeds.map{ArrayList<Obs>()}
        // Track in the original oriented gray frames with planar initial flow.
        // Reverse flow and real native edges verify the observed pixels.
        for(pose in views) {
                val camera=Camera(pose)
                val active=seeds.indices.filter{seeds[it].side!=2 && camera.project(seeds[it].plane)?.let{q->
                    inImage(point(q),raw[pose.index])}==true}
                if(active.isEmpty())continue
                val from=MatOfPoint2f(*active.map{seeds[it].pixel}.toTypedArray())
                val to=MatOfPoint2f(*active.map{point(camera.project(seeds[it].plane)!!)}.toTypedArray())
                val back=MatOfPoint2f(*active.map{seeds[it].pixel}.toTypedArray())
                val status=MatOfByte();val reverse=MatOfByte()
                val e=MatOfFloat();val re=MatOfFloat()
                try {
                    val criteria=TermCriteria(TermCriteria.COUNT+TermCriteria.EPS,30,.01)
                    Video.calcOpticalFlowPyrLK(raw[0],raw[pose.index],from,to,status,e,
                        Size(21.0,21.0),3,criteria,Video.OPTFLOW_USE_INITIAL_FLOW)
                    Video.calcOpticalFlowPyrLK(raw[pose.index],raw[0],to,back,reverse,re,
                        Size(21.0,21.0),3,criteria,Video.OPTFLOW_USE_INITIAL_FLOW)
                    val moved=to.toArray();val returned=back.toArray()
                    val f=status.toArray();val r=reverse.toArray()
                    val plane=PrecalFilMembership3250.Plane(raw[pose.index])
                    val edge=EdgeRows(edges[pose.index])
                    for(k in active.indices) {
                        val i=active[k]
                        if(f.getOrNull(k)?.toInt()!=1||r.getOrNull(k)?.toInt()!=1)continue
                        val q=moved[k]
                        if(!inImage(q,raw[pose.index])||distance(returned[k],seeds[i].pixel)>1.5)continue
                        if(!edge.near(q)&&grad(plane,q)<24)continue
                        observe(camera,q)?.let{observations[i].add(it)}
                    }
                }finally{from.release();to.release();back.release();status.release();reverse.release();e.release();re.release()}
        }
        val bridgeFits=ArrayList<Fit>()
        val rim=ArrayList<Fit>()
        val paperGate=if(depthGate.isFinite()&&depthGate>0)depthGate else 0.0
        out.put("paperSeparationGateMm",paperGate)
        for(i in seeds.indices) {
            val seed=seeds[i]
            if(seed.side==2)continue // Bridge Z comes exclusively from the original XYZ grid.
            val f=fit(seed,observations[i],front,ppm)
            val row=rows[seed.side][seed.index]
            row.put("observedFrames",JSONArray(observations[i].map{it.camera.pose.index}))
            if(f==null){row.put("status","NO_CONSISTENT_3D");continue}
            val q=front.project(f.xyz)!!
            val poly=contours[seed.side]
            val v=poly[seed.index]
            val a=poly[(seed.index+poly.size-2)%poly.size]
            val b=poly[(seed.index+2)%poly.size]
            val tx=(b[0]-a[0]).toDouble();val ty=(b[1]-a[1]).toDouble()
            val area=poly.indices.sumOf{j->val aa=poly[j];val bb=poly[(j+1)%poly.size]
                aa[0].toDouble()*bb[1]-aa[1].toDouble()*bb[0]}
            val len=hypot(tx,ty)
            val offset=sign(area)*((q.x-v[0])*ty-(q.y-v[1])*tx)/len/ppm
            row.put("measured",f.json()).put("normalOffsetMm",offset)
            if(offset !in -.15..1.15||!maskAt(safe,q.x,q.y)){
                row.put("status","OUTSIDE_OBSERVED_BAND");continue}
            // Proximity to Z=0 is uncertainty, not a membership veto.
            row.put("nearPaperWithinUncertainty",abs(f.xyz.z)<=2*f.sigma)
            row.put("status","OBSERVED_RIM").put("localContinuity",false)
            rim.add(f)
        }
        // Independently triangulated grid contacts: preserve original XYZ,
        // regardless of the legacy absolute-Z BAR_EDGE classification.
        val grid=membership?.optJSONArray("points")
        val frameIds=membership?.optJSONArray("frames")
        if(bridge!=null&&bridgeU!=null&&bridgeV!=null&&grid!=null&&frameIds!=null) {
            for(i in 0 until grid.length()) {
                val n=grid.optJSONObject(i)?:continue
                val p=XYZ(n.optDouble("xMm"),n.optDouble("yMm"),n.optDouble("zMm"))
                if(!p.x.isFinite()||!p.y.isFinite()||!p.z.isFinite())continue
                val uv=front.project(p)?:continue
                if(uv.x !in bridge.getDouble("leftOpeningX")..bridge.getDouble("rightOpeningX"))continue
                val nativeUv=native.project(p)?:continue
                val q=point(nativeUv)
                if(!inImage(q,raw[0]))continue
                if((uv.y-bridgeV)/ppm !in -10.0..1.5)continue
                val px=n.optJSONArray("observationsPx")?:continue
                if(px.length()!=frameIds.length())continue
                val obs=(0 until px.length()).mapNotNull{k->
                    val pose=poses.firstOrNull{it.index==frameIds.optInt(k)}?:return@mapNotNull null
                    val xy=px.optJSONArray(k)?:return@mapNotNull null
                    val pixel=Point(xy.optDouble(0),xy.optDouble(1))
                    if(!finite(pixel))return@mapNotNull null
                    observe(Camera(pose),pixel)
                }
                if(obs.size<3||obs.size!=frameIds.length())continue
                val rms=sqrt(obs.map{error(it,p).pow(2)}.average())
                val sigma=(intersect(obs)?.second?:continue)*max(1.0,rms/.4)
                if(!rms.isFinite()||rms>1.5||!sigma.isFinite()||sigma>2.0)continue
                val id=n.optString("pointId")
                if(id.isBlank())continue
                val seed=Seed(2,((uv.x-bridge.getDouble("leftOpeningX"))/ppm).roundToInt(),
                    uv.x,uv.y,q,p,grad(reference,q),id)
                bridgeFits.add(Fit(seed,p,obs,rms,sigma))
            }
        }
        out.put("observedRimCount",rim.size)
            .put("paperSeparationUsedForMembership",false)
            .put("bridgeZSource","ORIGINAL_XYZ_GRID_ONLY")
            .put("bridgeCandidates",JSONArray(bridgeFits.map{it.json().put("index",it.seed.index)}))
        val coherent=ArrayList<Fit>()
        for(side in 0..1) {
            val poly=contours[side]
            val arc=DoubleArray(poly.size+1)
            for(i in poly.indices){val a=poly[i];val b=poly[(i+1)%poly.size]
                arc[i+1]=arc[i]+hypot((a[0]-b[0]).toDouble(),(a[1]-b[1]).toDouble())/ppm}
            val length=arc.last()
            if(length<=0)continue
            val local=rim.filter{it.seed.side==side}
            for(f in local) {
                fun delta(g:Fit):Double {
                    val d=arc[g.seed.index]-arc[f.seed.index]
                    return when{d>length/2->d-length;d< -length/2->d+length;else->d}
                }
                val neighbors=local.filter{g->g!==f&&abs(delta(g)) in .5..3.0&&
                    distance(g.seed.pixel,f.seed.pixel)>=1&&
                    abs(g.xyz.x-f.xyz.x)<=5&&abs(g.xyz.y-f.xyz.y)<=5}
                val before=neighbors.filter{delta(it)<0}.maxByOrNull{delta(it)}
                val after=neighbors.filter{delta(it)>0}.minByOrNull{delta(it)}
                if(before==null||after==null)continue
                val residual=evolution(before,f,after,-delta(before),delta(after))
                rows[side][f.seed.index].put("evolutionResidualSigma",residual)
                if(residual<=2.0)coherent.add(f)
            }
        }
        for(f in coherent)rows[f.seed.side][f.seed.index].put("localContinuity",true)
        val low=coherent.maxByOrNull{it.xyz.z}
        val signedMinimum=low?.let{-it.xyz.z}
        val thickness=signedMinimum?.coerceAtLeast(0.0)
        out.put("minimumCoherentHeightMm",thickness?:JSONObject.NULL)
            .put("minimumSignedHeightMm",signedMinimum?:JSONObject.NULL)
            .put("minimumEvidence",low?.let{it.json().put("side",it.seed.side).put("index",it.seed.index)}?:JSONObject.NULL)
            .put("physicalThicknessVerified",false)
            .put("thicknessDefinition","COHERENT_RIM_HEIGHT_LOWER_BOUND_NOT_VERIFIED_THICKNESS")
            .put("coherentRimCount",coherent.size)
        // Preserve curved bridges: a reversal alone is not evidence of an outlier.
        // Work on the observed lower boundary, with contact tolerance derived
        // from each original grid point's reprojection uncertainty.
        val contactAudit=JSONArray()
        val lower=bridgeFits.filter{f->
            val n=(0 until (grid?.length()?:0)).mapNotNull{grid?.optJSONObject(it)}
                .firstOrNull{it.optString("pointId")==f.seed.sourceId}
            val errors=n?.optJSONArray("lowerBarErrorsPx")
            val tolerance=max(1.0,2*f.rms)
            val supported=errors!=null && errors.length()==f.obs.size &&
                (0 until errors.length()).all{errors.optDouble(it,Double.POSITIVE_INFINITY)<=tolerance}
            contactAudit.put(f.json().put("lowerBoundarySupported",supported).put("contactTolerancePx",tolerance))
            supported
        }.sortedBy{it.xyz.x}
        out.put("bridgeContactAudit",contactAudit)
        val path=lower.toMutableList()
        val decisions=JSONArray()
        fun dist(a:Fit,b:Fit)=hypot(b.xyz.x-a.xyz.x,b.xyz.y-a.xyz.y)
        fun slope(a:Fit,b:Fit)=(b.xyz.z-a.xyz.z)/max(1e-6,dist(a,b))
        fun curvature(a:Fit,b:Fit,c:Fit)=2*(slope(b,c)-slope(a,b))/max(1e-6,dist(a,b)+dist(b,c))
        // Independent local quadratic predictions from both flanks.
        // No fixed curvature ceiling; reject only if both predictions agree
        // within propagated depth uncertainty and both contradict the point.
        fun prediction(a:Fit,b:Fit,c:Fit,x:Double):Pair<Double,Double>? {
            val p=listOf(a,b,c)
            val weights=p.indices.map{i->
                var w=1.0
                for(j in p.indices)if(i!=j){
                    val dx=p[i].xyz.x-p[j].xyz.x
                    if(abs(dx)<1e-6)return null
                    w*=(x-p[j].xyz.x)/dx
                }
                w
            }
            return p.indices.sumOf{weights[it]*p[it].xyz.z} to
                sqrt(p.indices.sumOf{(weights[it]*p[it].sigma).pow(2)})
        }
        var ambiguous=false
        while(path.size>=7) {
            var removed=false
            for(i in 3..path.lastIndex-3) {
                val f=path[i]
                val l=prediction(path[i-3],path[i-2],path[i-1],f.xyz.x)?:continue
                val r=prediction(path[i+1],path[i+2],path[i+3],f.xyz.x)?:continue
                val agreement=abs(l.first-r.first)<=2*hypot(l.second,r.second)
                val dl=f.xyz.z-l.first;val dr=f.xyz.z-r.first
                val reject=agreement && dl*dr>0 &&
                    abs(dl)>2*hypot(f.sigma,l.second) && abs(dr)>2*hypot(f.sigma,r.second)
                decisions.put(JSONObject().put("id",f.seed.sourceId)
                    .put("leftPredictionZ",l.first).put("rightPredictionZ",r.first)
                    .put("curvature",curvature(path[i-1],f,path[i+1]))
                    .put("predictionsAgree",agreement).put("rejected",reject))
                if(reject){path.removeAt(i);removed=true;break}
            }
            if(!removed)break
        }
        out.put("bridgeCurvatureAudit",decisions)
            .put("bridgePath",JSONArray(path.map{it.json()}))
            .put("bridgeRejectedCandidates",JSONArray(lower.filter{it !in path}.map{it.json()}))
        val target=bridgeU ?: return stop("BRIDGE_PHYSICAL_CONTINUITY_MISSING")
        val left=path.filter{it.seed.u<=target}.maxByOrNull{it.seed.u}
        val right=path.filter{it.seed.u>=target}.minByOrNull{it.seed.u}
        if(left==null||right==null)return stop("BRIDGE_PHYSICAL_CONTINUITY_MISSING")
        // A central isolated turning point without independent flank support
        // is ambiguous, not rejected. Let qualified C carry the measurement.
        for(i in 1 until path.lastIndex) {
            val f=path[i]
            if(f.seed.u !in min(left.seed.u,right.seed.u)..max(left.seed.u,right.seed.u))continue
            val a=path[i-1];val c=path[i+1]
            if(slope(a,f)*slope(f,c)<0 && evolution(a,f,c,dist(a,f),dist(f,c))>2.0){
                val checked=(0 until decisions.length()).any{j->
                    val d=decisions.getJSONObject(j)
                    d.optString("id")==f.seed.sourceId && d.optBoolean("predictionsAgree")
                }
                if(!checked)ambiguous=true
            }
        }
        if(ambiguous)return stop("BRIDGE_CURVATURE_UNRESOLVED")
        val w=if(right===left)0.0 else (target-left.seed.u)/(right.seed.u-left.seed.u)
        val bp=XYZ(left.xyz.x+w*(right.xyz.x-left.xyz.x),left.xyz.y+w*(right.xyz.y-left.xyz.y),left.xyz.z+w*(right.xyz.z-left.xyz.z))
        out.put("physicalBridge",xyz(bp).put("source","GRID_CURVATURE_CHECKED_INTERPOLATION")
            .put("observed",left===right).put("supportIds",JSONArray(listOf(left.seed.sourceId,right.seed.sourceId)))
            .put("spanMm",dist(left,right)))
        if(thickness==null)return stop("MINIMUM_RIM_EVIDENCE_MISSING")
        val originHeight=-bp.z-thickness
        out.put("bridgeOriginHeightMm",originHeight)
        val sections=JSONArray()
        val angles=ArrayList<Double>()
        for(side in 0..1) {
            val points=coherent.filter{it.seed.side==side&&abs(it.xyz.y-bp.y)<=5}
            val extreme=if(side==0)contours[side].minOf{it[0]} else contours[side].maxOf{it[0]}
            val local=points.filter{abs(it.seed.u-extreme)<=5*ppm}.sortedBy{it.xyz.y}
            val lo=local.filter{it.xyz.y<=bp.y}.maxByOrNull{it.xyz.y}
            val hi=local.filter{it.xyz.y>=bp.y}.minByOrNull{it.xyz.y}
            val section=JSONObject().put("side",side)
            sections.put(section)
            if(lo==null||hi==null||hi.xyz.y-lo.xyz.y>5){section.put("status","NO_LOCAL_Y_BRACKET");continue}
            val w=if(hi===lo||abs(hi.xyz.y-lo.xyz.y)<1e-6)0.0 else (bp.y-lo.xyz.y)/(hi.xyz.y-lo.xyz.y)
            val x=lo.xyz.x+w*(hi.xyz.x-lo.xyz.x)
            val z=lo.xyz.z+w*(hi.xyz.z-lo.xyz.z)
            val span=abs(x-bp.x)
            if(span<15){section.put("status","SHORT_SPAN");continue}
            val angle=Math.toDegrees(atan2((-z-thickness)-originHeight,span))
            section.put("status","COMPARATIVE").put("xyz",xyz(XYZ(x,bp.y,z)))
                .put("spanMm",span).put("deltaZmm",(-z-thickness)-originHeight)
                .put("angleDeg",angle).put("supportIndices",JSONArray(listOf(lo.seed.index,hi.seed.index)))
            angles.add(angle)
        }
        out.put("temporalSections",sections)
        if(angles.size==2)out.put("meanAngleDeg",angles.average())
            .put("summedAngleDeg",angles.sum())
        return stop(if(angles.size==2&&paperOk)"BILATERAL_EXPERIMENTAL"
            else if(!paperOk)"PAPER_CONTROL_UNVERIFIED" else "TEMPORAL_EVIDENCE_INCOMPLETE")
    }
}
