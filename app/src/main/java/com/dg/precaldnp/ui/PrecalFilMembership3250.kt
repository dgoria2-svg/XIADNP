package com.dg.precaldnp.ui

import com.dg.precaldnp.ui.PrecalPanorama003250.Camera
import com.dg.precaldnp.ui.PrecalPanorama003250.UV
import com.dg.precaldnp.ui.PrecalPanorama003250.XYZ
import com.dg.precaldnp.ui.Video3dEvidenceReconstructor3250.Pose
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** Audit only. All points come from measured tracks, never from FIL vertices.
 * Distinguish order along the FIL from order on a ray starting at the cross.
 * The paper model supplies the sign of Z (negative toward the camera). */
internal object PrecalFilMembership3250 {
    private val keys=listOf("baselineA","holdout","baselineB")
    private val sides=listOf("imageLeft","imageRight")
    private fun median(a:List<Double>):Double {
        val b=a.sorted()
        return (b[(b.size-1)/2]+b[b.size/2])*.5
    }
    private fun UV.distance(q:UV)=hypot(x-q.x,y-q.y)
    private fun JSONObject.pixel()=UV(getDouble("xPx"),getDouble("yPx"))
    private fun JSONObject.number(key:String,n:Double)=put(key,if(n.isFinite())n else JSONObject.NULL)
    private fun numbers(v:List<Double>)=JSONArray().apply{
        v.forEach{put(if(it.isFinite())it else JSONObject.NULL)}
    }
    private fun JSONArray.objects()=(0 until length()).mapNotNull{optJSONObject(it)}

    internal data class Anchor(val arc:Double,val normal:Double,val radial:Double)
    internal class Contour(vertices:List<FloatArray>,val center:UV,val ppm:Double) {
        val p=vertices.map{UV(it[0].toDouble(),it[1].toDouble())}
        private val lengths=DoubleArray(p.size+1)
        init {
            require(p.size>=3 && ppm.isFinite() && ppm>0)
            for(i in p.indices)lengths[i+1]=lengths[i]+p[i].distance(p[(i+1)%p.size])
            require(lengths.last()>0)
        }
        val length get()=lengths.last()/ppm
        fun anchor(q:UV):Anchor? {
            val radius=q.distance(center)
            if(radius<1.0)return null
            val ux=(q.x-center.x)/radius
            val uy=(q.y-center.y)/radius
            var hit=Double.NaN
            var best=Double.POSITIVE_INFINITY
            var arc=0.0
            for(i in p.indices){
                val a=p[i];val b=p[(i+1)%p.size]
                val dx=b.x-a.x;val dy=b.y-a.y
                val l=lengths[i+1]-lengths[i]
                if(l<1e-6)continue
                val f=(((q.x-a.x)*dx+(q.y-a.y)*dy)/(l*l)).coerceIn(0.0,1.0)
                val d=hypot(q.x-a.x-f*dx,q.y-a.y-f*dy)
                if(d<best){best=d;arc=lengths[i]+l*f}
                val det=ux*dy-uy*dx
                if(abs(det)<1e-8)continue
                val x=a.x-center.x;val y=a.y-center.y
                val t=(x*uy-y*ux)/det
                val r=(x*dy-y*dx)/det
                if(t>=0 && t<1 && r>0){
                    if(hit.isFinite() && abs(hit-r)>.01)return null
                    hit=r
                }
            }
            if(!hit.isFinite())return null
            return Anchor(arc/ppm,best*sign(radius-hit)/ppm,(radius-hit)/ppm)
        }
    }

    // Read only the already A4-masked gray frames, without allocating full copies.
    internal class Plane(private val image:Mat){
        private val rows=HashMap<Int,ByteArray>()
        private fun row(y:Int)=rows.getOrPut(y){ByteArray(image.cols()).also{image.get(y,0,it)}}
        private fun at(x:Int,y:Int):Double {
            if(x !in 0 until image.cols() || y !in 0 until image.rows())return Double.NaN
            return (row(y)[x].toInt() and 255).toDouble()
        }
        fun sample(x:Double,y:Double):Double{
            val i=floor(x).toInt();val j=floor(y).toInt();val u=x-i;val v=y-j
            return ((1-u)*at(i,j)+u*at(i+1,j))*(1-v)+((1-u)*at(i,j+1)+u*at(i+1,j+1))*v
        }
        fun gap(c:UV,p:UV):Double{
            val r=p.distance(c)
            if(r<12)return Double.NaN
            val angle=atan2(p.y-c.y,p.x-c.x)
            val first=(-2..2).mapNotNull { j->
                val theta=angle+j*2*PI/800
                val u=cos(theta);val v=sin(theta)
                fun gray(k:Int)=sample(c.x+k*u,c.y+k*v)
                // Skip the printed cross. Require a local falling peak in the
                // direction from the visible paper toward the frame.
                var last=Double.NaN;var peak=Double.NaN
                for(k in floor(r*.5).toInt()+1..ceil(r).toInt()+10){
                    val score=gray(k-1)-gray(k+1)
                    if(peak>=24 && peak>last && peak>=score)return@mapNotNull r-(k-1)
                    last=peak;peak=score
                }
                null
            }
            return if(first.size>=3)median(first) else Double.NaN
        }
        // Detect bottom of the physical bar independently of a candidate's Y.
        fun bar(x:Double,guideY:Double,scale:Double):Double {
            val start=(guideY+3.5*scale).roundToInt()
            val ref=(0..4).map{sample(x,(start-it).toDouble())}
            if(ref.any{!it.isFinite()} || ref.maxOrNull()!!-ref.minOrNull()!!>32)return Double.NaN
            val level=median(ref)-32
            for(y in start-5 downTo floor(guideY-10*scale).toInt()){
                val after=sample(x,(y+1).toDouble())
                val g=sample(x,y.toDouble())
                if(after>level && g<=level && sample(x,(y-1).toDouble())<=level)
                    return y+(level-g)/(after-g)
            }
            return Double.NaN
        }
    }

    internal data class Node(val id:String,val side:Int,val xyz:XYZ,val a:Anchor,
        val gap:Double,val error:Double,val uv:UV,val pixels:List<UV>,
        val delta:List<Double>,val contacts:List<Double>,val frontError:Double=Double.NaN,val aliases:MutableList<String> = mutableListOf()){
        var role="UNRESOLVED"
        var chain=-1
    }
    // Bound each axis independently. Similar X permits progression along Y
    // and similar Y permits progression along X.
    private fun xy(a:Node,b:Node)=max(abs(a.xyz.x-b.xyz.x),abs(a.xyz.y-b.xyz.y))
    internal fun arcGap(a:Node,b:Node,length:Double):Double {
        val d=abs(a.a.arc-b.a.arc)
        return min(d,length-d)
    }
    // A large change along Z remains visible for investigation. It cannot
    // establish a hinge or temple by itself and cannot seed the inner contour.
    internal fun assign(nodes:List<Node>,length:Double,gate:Double){
        val inner=nodes.filter{it.role=="UNRESOLVED" && it.gap in -2.0..3.0 &&
            abs(it.a.normal)<=2 && it.xyz.z < -gate}
        for(n in nodes){
            if(n.role!="UNRESOLVED")continue
            val near=inner.filter{it!==n && arcGap(n,it,length)<=5.0 && xy(n,it)<=5.0}
            n.role=when {
                n.xyz.z>=-gate -> "PAPER_AMBIGUOUS"
                n.delta.size==3 && n.delta.all{it.isFinite() && it>3.0} &&
                    near.isNotEmpty() && n.xyz.z<median(near.map{it.xyz.z})-max(2.0,gate) &&
                    n.a.radial>median(near.map{it.a.radial})+.5 -> "DEPTH_BRANCH"
                !n.gap.isFinite() -> "NO_STABLE_RAY"
                n.gap in -2.0..3.0 && abs(n.a.normal)<=2 -> "INNER"
                n.gap>3 && n.a.radial>0 && n.a.normal<=5 -> "OUTER"
                else -> "UNRESOLVED"
            }
        }
        // Extend only away from the surface. A growing disparity to the
        // first edge is allowed on the branch, never on the inner contour.
        var added:Boolean
        do {
            val seeds=nodes.filter{it.role=="DEPTH_BRANCH"}
            added=false
            for(n in nodes){
                if(n.role !in listOf("UNRESOLVED","NO_STABLE_RAY","OUTER") ||
                    n.delta.size!=3 || !n.delta.all{it.isFinite() && it>3.0})continue
                if(seeds.any{t->xy(n,t)<=5 && arcGap(n,t,length)<=5 &&
                        n.a.radial-t.a.radial in 0.0..3.0 && t.xyz.z-n.xyz.z in 0.0..5.0}){
                    n.role="DEPTH_BRANCH"
                    added=true
                }
            }
        }while(added)
        // Connected support in arc order. Cross the circular seam, but never
        // propagate through a gap or merge the two sides of the same wall.
        var chain=0
        for(seed in nodes.sortedBy{it.a.arc}){
            if(seed.chain>=0 || seed.role !in listOf("INNER","OUTER","DEPTH_BRANCH"))continue
            val group=mutableListOf(seed)
            seed.chain=chain
            var i=0
            while(i<group.size){
                val n=group[i++]
                for(t in nodes){
                    if(t.chain>=0 || t.role!=n.role || arcGap(n,t,length)>5.0)continue
                    val d=xy(n,t)
                    if(d>5.0)continue
                    val branch=n.role=="DEPTH_BRANCH"
                    if(abs(n.a.radial-t.a.radial)>(if(branch)3.0 else 1.5))continue
                    if(abs(n.xyz.z-t.xyz.z)>(if(branch)5.0 else .5+.75*d))continue
                    t.chain=chain
                    group.add(t)
                }
            }
            chain++
        }
    }

    private fun Node.json()=JSONObject().put("pointId",id).put("sameXYZ",JSONArray(aliases))
        .put("side",sides[side]).put("role",role).put("chain",if(chain<0)JSONObject.NULL else chain)
        .put("xMm",xyz.x).put("yMm",xyz.y).put("zMm",xyz.z)
        .put("x00",uv.x).put("y00",uv.y).put("filArcMm",a.arc)
        .put("signedNormalMm",a.normal).put("signedRadialMm",a.radial)
        .number("radialGapPx",gap).put("rayGapsPx",numbers(delta))
        .number("barError00Px",frontError)
        .put("lowerBarErrorsPx",numbers(contacts)).number("controlErrorPx",error)
        .put("observationsPx",JSONArray().apply{pixels.forEach{put(JSONArray().put(it.x).put(it.y))}})

    fun overlay(gray:Mat,audit:JSONObject,slot:Int):Mat {
        val image=Mat()
        try{
            Imgproc.cvtColor(gray,image,Imgproc.COLOR_GRAY2BGR)
            val colors=linkedMapOf("INNER" to Scalar(90.0,255.0,30.0),
                "OUTER" to Scalar(0.0,165.0,255.0),"DEPTH_BRANCH" to Scalar(255.0,55.0,235.0),
                "BAR_EDGE" to Scalar(255.0,245.0,35.0),"OTHER" to Scalar(165.0,165.0,165.0))
            val black=Scalar.all(0.0)
            val labels=listOf("Interior","Exterior","Rama Z","Puente","Sin asignar")
            for((i,color) in colors.values.withIndex()){
                val pos=Point(14.0,32.0+i*24)
                Imgproc.putText(image,labels[i],pos,Imgproc.FONT_HERSHEY_SIMPLEX,.61,black,4)
                Imgproc.putText(image,labels[i],pos,Imgproc.FONT_HERSHEY_SIMPLEX,.61,color,1)
            }
            for(n in audit.getJSONArray("points").objects().sortedBy{it.getString("role")=="BAR_EDGE"}){
                val p=n.getJSONArray("observationsPx").getJSONArray(slot)
                val point=Point(p.getDouble(0),p.getDouble(1))
                val color=colors[n.getString("role")]?:colors.getValue("OTHER")
                Imgproc.circle(image,point,3,black,-1)
                Imgproc.circle(image,point,2,color,-1)
            }
            return image
        }catch(e:Exception){image.release();throw e}
    }

    internal fun evaluate(front:JSONObject?,zero:Pose?,raw:List<Mat>,poses:List<Pose>,
        polys:List<List<FloatArray>>,grid:JSONArray?,recon:JSONObject,tracking:JSONObject?,
        paperOk:Boolean):JSONObject {
        val out=JSONObject().put("method","A4_CROSS_FIL_ARC_Z_V1")
            .put("metricAuthority",false).put("changesFaceOrFil",false)
            .put("paperControlPassed",paperOk).put("physicalPartVerified",false)
        fun stop(s:String)=out.put("status",s)
        if(front==null || zero==null || zero.index!=0 || polys.size!=2 || grid==null)
            return stop("MISSING_GEOMETRY")
        val order=recon.optJSONArray("gridKeyframeIndices")?:return stop("NO_GRID")
        val ids=(0 until order.length()).map{order.getInt(it)}
        if(ids.size!=3 || ids.distinct().size!=3 || ids.any{it !in 1 until raw.size})
            return stop("INVALID_VIEWS")
        val frames=ids.map{idx->poses.firstOrNull{it.index==idx}?:return stop("MISSING_POSE")}
        val crosses=tracking?.optJSONArray("observations")?.objects().orEmpty()
        val centers=sides.map{side->ids.map{i->
            crosses.firstOrNull{it.optInt("frameIndex")==i && it.optString("side")==side}
                ?.optJSONObject("detectedPx")?.pixel()
        }}
        val planes=ids.map{Plane(raw[it])}
        val ppm=front.getDouble("ppm")
        val contours=polys.mapIndexed{i,poly->Contour(poly,UV((57.5+65*i)*ppm,40*ppm),ppm)}
        val h=front.getJSONArray("decodedToBay")
        val cam=Camera(zero,DoubleArray(9){h.getDouble(it)})
        val b=front.optJSONObject("bridge")?.takeIf{it.optString("status")=="OBSERVED_2D"}
        val center=b?.let{UV((it.getDouble("leftOpeningX")+it.getDouble("rightOpeningX"))*.5,it.getDouble("rowY"))}
        val guide=center?.let{cam.ray(it.x,it.y,0.0)}
        val frontImage=Plane(raw.first())
        val native=Camera(zero)
        val guide00=guide?.let{native.project(it)}
        val guides=frames.map{p->guide?.let{Camera(p).project(it)}}
        val gate=recon.optDouble("gridPaperSeparationGateMm",Double.NaN)
        if(!gate.isFinite() || gate<=0)return stop("NO_DEPTH_GATE")
        val same=order.toString()==recon.optJSONArray("keyframeIndices")?.toString()
        val original=if(same)listOf("rimLeft","rimRight").flatMap{
            recon.optJSONObject(it)?.optJSONArray("numberedCorrespondences")?.objects().orEmpty()
        }else emptyList()
        val unique=linkedMapOf<XYZ,Node>()
        val skipped=JSONArray()
        for(pt in grid.objects()+original){
            if(!pt.optBoolean("geometryTriangulated"))continue
            val id=pt.getString("pointId")
            val xyz=pt.getJSONObject("xyzPaperMm")
            val p=XYZ(xyz.getDouble("xMm"),xyz.getDouble("yMm"),xyz.getDouble("zMmSignedFromPaper"))
            val duplicate=unique[p]
            if(duplicate!=null){duplicate.aliases.add(id);continue}
            val side=sides.indexOf(pt.optString("eyeImageSide"))
            val uv=cam.project(p)
            if(side<0 || uv==null || uv.x !in 0.0..180*ppm || uv.y !in 0.0..80*ppm){
                skipped.put(id);continue
            }
            val anchor=contours[side].anchor(uv)
            if(anchor==null){skipped.put(id);continue}
            val image=pt.getJSONObject("observedImageCoordinatesPx")
            val px=keys.map{image.getJSONObject(it).pixel()}
            val deltas=planes.indices.map{j->
                centers[side][j]?.let{planes[j].gap(it,px[j])}?:Double.NaN
            }
            val good=deltas.filter{it.isFinite()}
            val gap=if(good.size==3 && good.maxOrNull()!!-good.minOrNull()!!<=3.0)
                median(good) else Double.NaN
            val nearBar=center!=null && abs(uv.x-center.x)<=min(6.0,b.getDouble("openingMm")*.35)*ppm &&
                (uv.y-center.y)/ppm in -10.0..1.5
            // Keep legacy classification separate from the full physical
            // bridge sector used by the XYZ continuity sweep.
            val inBridgeSector=b!=null && center!=null &&
                uv.x in b.getDouble("leftOpeningX")..b.getDouble("rightOpeningX") &&
                (uv.y-center.y)/ppm in -10.0..1.5
            val contacts=if(!nearBar && !inBridgeSector)emptyList() else planes.indices.map{j->
                val g=guides[j]?:return@map Double.NaN
                val c=centers.map{it[j]}
                val scale=if(c[0]!=null && c[1]!=null)c[0]!!.distance(c[1]!!)/65 else return@map Double.NaN
                abs(planes[j].bar(px[j].x,g.y,scale)-px[j].y)
            }
            val frontPixel=native.project(p)
            val error00=if((nearBar || inBridgeSector) && guide00!=null && frontPixel!=null){
                val axis=native.project(guide.copy(y=guide.y+1.0))
                if(axis==null)Double.NaN else
                    abs(frontImage.bar(frontPixel.x,guide00.y,axis.distance(guide00))-frontPixel.y)
            }else Double.NaN
            val n=Node(id,side,p,anchor,gap,pt.optDouble("holdoutErrorPx",Double.NaN),uv,px,deltas,contacts,error00)
            if(nearBar && p.z < -gate && error00<=1.5 && contacts.all{it<=1.0})n.role="BAR_EDGE"
            else if(nearBar && abs(anchor.normal)>3)n.role="CENTER_UNVERIFIED"
            unique[p]=n
        }
        val all=unique.values.toList()
        val chains=JSONArray()
        for(side in sides.indices){
            val points=all.filter{it.side==side}
            val length=contours[side].length
            assign(points,length,gate)
            for((id,group) in points.filter{it.chain>=0}.groupBy{it.chain}){
                val sorted=group.sortedBy{it.a.arc}
                val cut=sorted.indices.maxByOrNull{j->if(j==0)length+sorted[0].a.arc-sorted.last().a.arc
                    else sorted[j].a.arc-sorted[j-1].a.arc}?:continue
                val path=sorted.drop(cut)+sorted.take(cut)
                chains.put(JSONObject().put("side",sides[side]).put("chain",id)
                    .put("role",path.first().role).put("pointIds",JSONArray(path.map{it.id}))
                    .put("support",path.size).put("orderedBy","FIL_ARC"))
            }
        }
        out.put("frames",order).put("sameViewsForOriginal",same).put("skippedIds",skipped)
            .put("points",JSONArray(all.map{it.json()})).put("chains",chains)
            .put("separationGateMm",gate).put("uniqueCount",all.size)
            .put("innerCount",all.count{it.role=="INNER"}).put("outerCount",all.count{it.role=="OUTER"})
            .put("branchCount",all.count{it.role=="DEPTH_BRANCH"})
        out.put("thresholds",JSONObject().put("maxAxisStepMm",5).put("maxArcStepMm",5)
            .put("firstEdgeGapMinPx",-2).put("firstEdgeGapMaxPx",3).put("maxRaySpreadPx",3)
            .put("maxBarError00Px",1.5).put("maxBarErrorSweepPx",1.0))
        val bar=all.filter{it.role=="BAR_EDGE"}
        out.put("barCount",bar.size).put("barIds",JSONArray(bar.map{it.id}))
        if(center==null)return stop("NO_00_PAIR")
        if(bar.size<3 || bar.none{it.uv.x<center.x} || bar.none{it.uv.x>center.x})
            return stop("INSUFFICIENT_BAR_CONTACTS")
        val z=median(bar.map{it.xyz.z})
        if(bar.any{abs(it.xyz.z-z)>1.5})return stop("BAR_Z_DISAGREEMENT")
        val y=median(bar.map{it.xyz.y})
        out.put("barMedianZmm",z).put("barMedianYmm",y)
        // The nearest measured contact to the 2D guide supplies all three
        // coordinates. Do not put a fictitious sample at the middle of the gap.
        val ref=bar.minByOrNull{abs(it.uv.x-center.x)}!!
        out.put("referenceId",ref.id).put("targetYmm",ref.xyz.y)
        val controls=paperOk && recon.optJSONObject("gridCrossControl")?.optBoolean("bothCrossesValidated")==true
        val sections=JSONArray()
        var accepted=0
        for(side in sides.indices){
            val contour=contours[side]
            val extreme=if(side==0)contour.p.minOf{it.x} else contour.p.maxOf{it.x}
            val local=all.filter{it.side==side && it.role=="INNER" &&
                abs(it.uv.x-extreme)<=5*ppm && abs(it.xyz.y-ref.xyz.y)<=5.0}
            val result=JSONObject().put("side",sides[side]).put("localIds",JSONArray(local.map{it.id}))
            sections.put(result)
            val matches=local.groupBy{it.chain}.mapNotNull{(id,points)->
                val samples=points.sortedBy{it.error}.map{
                    PrecalPanorama003250.Sample(it.xyz,it.uv.y.roundToInt(),it.error,gate/2)
                }
                PrecalPanorama003250.section(samples,ref.xyz.y)?.let{id to it}
            }
            if(matches.size!=1){
                result.put("status",if(matches.isEmpty())"MISSING_BRACKET" else "MULTIPLE_CHAINS")
                continue
            }
            val (chain,onRim)=matches.single()
            val span=if(side==0)ref.xyz.x-onRim.x else onRim.x-ref.xyz.x
            if(span<15){result.put("status","SHORT_SPAN");continue}
            val dz=onRim.z-ref.xyz.z
            result.put("chain",chain).put("xMm",onRim.x).put("zMm",onRim.z)
                .put("deltaZmm",dz).put("status",if(controls)"COMPARATIVE" else "PAPER_UNVERIFIED")
            if(controls)result.put("angleDeg",Math.toDegrees(atan2(abs(dz),span)))
            accepted++
        }
        out.put("temporalSections",sections).put("temporalStatus",when{
            !controls->"PAPER_UNVERIFIED"
            accepted==2->"BILATERAL_COMPARATIVE"
            else->"INCOMPLETE"
        })
        return stop(if(controls)"BAR_CANDIDATE" else "BAR_PAPER_CONTROL_FAILED")
    }
}
