package com.dg.precaldnp.ui

import com.dg.precaldnp.vision.PrecalDepthReadout3250
import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject

/** Reuse the existing connected XYZ components, never pool different branches.
 * An anchor is an independent FIL contact, not the number of tracked points. */
internal object FaceSweepC3250 {
    private data class Pt(val x:Double,val y:Double,val z:Double)
    private fun JSONObject.n(k:String)=optDouble(k,Double.NaN)
    private fun JSONObject.center()=Pt(n("medianXmm"),n("medianYmm"),n("medianZmm"))
    private fun Pt.valid()=x.isFinite() && y.isFinite() && z.isFinite() && z<0
    private fun median(a:List<Double>)=a.sorted().let{(it[(it.size-1)/2]+it[it.size/2])/2}
    private fun number(x:Double?):Any=x?.takeIf{it.isFinite()} ?: JSONObject.NULL
    private fun angle(b:Pt,t:Pt):Double? {
        val dx=abs(t.x-b.x)
        return if(dx>=15.0 && b.valid() && t.valid())Math.toDegrees(atan2(abs(t.z-b.z),dx)) else null
    }
    private fun points(g:JSONObject,side:Int):List<Pt> {
        val a=g.optJSONArray("points") ?: return emptyList()
        if(a.length()!=g.optInt("count"))return emptyList()
        return List(a.length()){i->
            val p=a.optJSONObject(i) ?: return emptyList()
            if(p.optInt("side",-1)!=side)return emptyList()
            Pt(p.n("xMm"),p.n("yMm"),p.n("zMm")).takeIf{it.valid()} ?: return emptyList()
        }
    }
    private fun connected(ps:List<Pt>):Boolean {
        if(ps.size<3 || ps.map{floor(it.x/2) to floor(it.y/2)}.distinct().size<3)return false
        val seen=mutableSetOf(0)
        val queue=ArrayDeque<Int>()
        queue.addLast(0)
        while(queue.isNotEmpty()){
            val p=ps[queue.removeFirst()]
            for((i,q) in ps.withIndex()){
                if(i in seen)continue
                val d=hypot(p.x-q.x,p.y-q.y)
                if(d<=3.0 && abs(p.z-q.z)<=.75*d+.5){seen.add(i);queue.addLast(i)}
            }
        }
        return seen.size==ps.size
    }
    private fun pick(s:JSONObject,side:Int,b:Pt,minAnchors:Int):JSONObject? {
        val groups=s.optJSONArray("endpointGroupEvidence") ?: return null
        val list=(0 until groups.length()).mapNotNull{groups.optJSONObject(it)}
        // Never displace a stricter selection or break a tie by proximity to a target angle.
        if(s.optString("selectionStatus")=="OBSERVED_FIL_ENDPOINT_SUPPORTED")
            return list.singleOrNull{it.optBoolean("selected") && it.optInt("independentFilAnchors")>=3}
        if(s.optString("selectionStatus")!="INSUFFICIENT_FIL_ENDPOINT_SUPPORT" ||
            s.optInt("qualifiedGroupCount",-1)!=0 || list.any{it.optBoolean("selected")})return null
        for(n in 2 downTo minAnchors){
            val candidates=list.filter{g->
                if(g.optInt("independentFilAnchors")!=n || g.optInt("independentXYCells")<3 ||
                    g.n("madZmm") !in 0.0..1.5)return@filter false
                val ps=points(g,side)
                val m=g.center()
                m.valid() && (m.x-b.x)*(if(side==0)-1 else 1)>=15.0 &&
                    connected(ps) && ps.count{abs(it.y-b.y)<=5.0}>=2 &&
                    abs(median(ps.map{it.x})-m.x)<1e-4 && abs(median(ps.map{it.y})-m.y)<1e-4 &&
                    abs(median(ps.map{it.z})-m.z)<1e-4 && median(ps.map{abs(it.z-m.z)})<=1.5
            }
            if(candidates.isNotEmpty())return candidates.singleOrNull()
        }
        return null
    }

    fun resolve(panorama:JSONObject?,minAnchors:Int=1):JSONObject {
        require(minAnchors in 1..3)
        val out=JSONObject().put("experimental",true).put("minimumAnchors",minAnchors)
            .put("metricAuthority",false)
        fun missing(reason:String)=out.put("status",reason)
        val q=panorama?.optJSONObject("perEyeDepthQualified") ?: return missing("NO_SWEEP")
        if(!q.optBoolean("paperCrossesBothValidated"))return missing("PAPER_CONTROL_FAILED")
        if(!q.optBoolean("bridgeBilateralCompatible"))return missing("BRIDGE_UNAVAILABLE")
        val strict=q.optString("status")=="OBSERVED_BRIDGE_AND_BOTH_TEMPORAL_GROUPS"
        val mean=q.n("meanApparentAngleDeg")
        if(strict && mean.isFinite() && mean>=0 && mean<90)
            out.put("meanDeg",mean).put("status","FIL_ORIGINAL")
        else if(strict || q.optString("status")!="INSUFFICIENT_OR_AMBIGUOUS_FIL_ENDPOINT_GROUP")
            return missing("NO_ENDPOINTS")
        if(!strict && (panorama.optString("source")!="EXPERIMENTAL_BRIDGE_FIL_ENDPOINT_XYZ_CONTINUITY" ||
            q.optJSONObject("temporalContinuity")?.optString("method")!="STRICT_FIL_EXTREME_X_THEN_CONNECTED_XYZ_WITH_INDEPENDENT_FIL_ANCHORS"))
            return missing("NO_XYZ_CONTINUITY")
        val b=q.optJSONObject("bridgeCentral")?.center()
        val selection=q.optJSONObject("temporalFilSelection")
        if(b==null || !b.valid() || selection==null)return if(strict)out else missing("NO_REFERENCE")
        out.put("bridgeHeightMm",-b.z)
        val angles=mutableListOf<Double>()
        val narrow=mutableListOf<Double>()
        val counts=mutableListOf<Int>()
        for((i,key) in listOf("imageLeft","imageRight").withIndex()){
            val s=selection.optJSONObject(key) ?: continue
            val g=pick(s,i,b,minAnchors)
            if(g==null){
                val evidence=s.optJSONArray("endpointGroupEvidence") ?: JSONArray()
                val groups=JSONArray()
                for(j in 0 until evidence.length()){
                    val v=evidence.optJSONObject(j) ?: continue
                    val ps=points(v,i)
                    groups.put(JSONObject().put("anchors",v.optInt("independentFilAnchors"))
                        .put("points",ps.size).put("inY5",ps.count{abs(it.y-b.y)<=5.0})
                        .put("cells",v.optInt("independentXYCells")).put("madMm",number(v.n("madZmm")))
                        .put("connected",connected(ps)))
                }
                out.put(key+"Rejected",groups)
                continue
            }
            val ps=points(g,i)
            val m=g.center()
            val a=angle(b,m) ?: continue
            if(ps.size<3 || (m.x-b.x)*(if(i==0)-1 else 1)<15.0)continue
            val band=ps.filter{abs(it.y-b.y)<=5.0}
            val control=if(band.size>=2)angle(b,Pt(median(band.map{it.x}),median(band.map{it.y}),median(band.map{it.z}))) else null
            if(control!=null)narrow.add(control)
            val anchors=g.optInt("independentFilAnchors")
            counts.add(anchors)
            angles.add(a)
            out.put(key,JSONObject().put("anchors",anchors).put("points",ps.size)
                .put("cells",g.optInt("independentXYCells")).put("madMm",number(g.n("madZmm")))
                .put("heightMm",-m.z).put("deltaHeightMm",b.z-m.z).put("angleDeg",a)
                .put("inY5",band.size).put("angleY5Deg",number(control))
                .put("trackIndices",JSONArray(List(ps.size){g.getJSONArray("points").getJSONObject(it).optInt("sourceTrackIndex",-1)})))
        }
        if(narrow.size==2)out.put("meanY5Deg",narrow.average())
        if(strict)return out
        if(angles.size!=2)return missing("INSUFFICIENT_OR_AMBIGUOUS_SUPPORT")
        return out.put("meanDeg",angles.average()).put("status","FIL_XYZ_"+counts.min())
    }

    /** Both estimates start from the same Face depth. Apply each nasal offset once.
     * Cross alignment only levels XZ. It cannot establish the full paper plane. */
    fun vertex(panorama:JSONObject?,odIndex:Int,mirror:Boolean,rawOd:Double,rawOi:Double):JSONObject {
        val out=JSONObject().put("physicalVertexMeasured",false)
        fun missing(s:String)=out.put("status",s)
        if(!mirror || odIndex!=1)return missing("SIDE_UNVERIFIED")
        val q=panorama?.optJSONObject("perEyeDepthQualified") ?: return missing("NO_SWEEP")
        if(!q.optBoolean("paperCrossesBothValidated") || !q.optBoolean("bridgeBilateralCompatible"))
            return missing("NO_BILATERAL_CONTROL")
        val ref=q.optJSONObject("lateralPaperReferenceAudit")
            ?.takeIf{it.optString("method")=="RIGID_XZ_ROTATION_ABOUT_OBSERVED_CROSS_MIDPOINT"}
        val t=Math.toRadians(ref?.n("crossTiltDeg") ?: Double.NaN)
        val x0=ref?.n("rotationOriginXmm") ?: Double.NaN
        val z0=ref?.n("rotationOriginZmm") ?: Double.NaN
        val groups=listOf("bridgeLeftNasal","bridgeRightNasal").mapIndexed{i,k->
            val g=q.optJSONObject(k) ?: return missing("NO_NASAL_GROUP")
            if(g.optInt("independentXYCells")<3 || points(g,i).size<3 || !g.center().valid())
                return missing("INVALID_NASAL_GROUP")
            g.center()
        }
        fun eye(key:String,p:Pt,raw:Double){
            if(!raw.isFinite() || raw<=0)return
            val h=sin(t)*(p.x-x0)-cos(t)*(p.z-z0)
            fun adjust(z:Double)=number(PrecalDepthReadout3250.correctedNasalProxy3250(raw,z))
            out.put(key,JSONObject().put("rawMm",raw).put("nasalMm",-p.z)
                .put("adjustedMm",adjust(-p.z)).put("leveledNasalMm",number(h))
                .put("leveledAdjustedMm",adjust(h)))
        }
        eye("OD",groups[1],rawOd)
        eye("OI",groups[0],rawOi)
        return out.put("status",if(out.has("OD") || out.has("OI"))"NASAL_PROXY_ONLY" else "NO_FACE_DEPTH")
    }
}
