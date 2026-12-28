package com.dg.precaldnp.ui

import com.dg.precaldnp.vision.PrecalDepthReadout3250
import org.json.JSONObject
import kotlin.math.abs

/** One immutable Precal observation. Consumers never fit a second angle or
 * replace a failed temporal pair with the angle of the other eye. */
internal object FaceSweepC3250 {
    const val KEY = "panoramicBridgeApex"
    const val SOURCE = "EXPERIMENTAL_BRIDGE_FIL_ENDPOINT_XYZ_CONTINUITY"
    const val INTERNAL = "INTERNAL"
    private fun JSONObject.n(k:String)=optDouble(k,Double.NaN)

    private fun qualified(p:JSONObject?):JSONObject? {
        if (p==null || p.optString("source")!=SOURCE || !p.optBoolean("geometryOk"))return null
        val q=p.optJSONObject("perEyeDepthQualified") ?: return null
        if (!q.optBoolean("paperCrossesBothValidated") || !q.optBoolean("bridgeBilateralCompatible"))return null
        return q
    }

    // The angle was computed exactly once, from the two selected FIL contact groups.
    fun resolve(panorama:JSONObject?):JSONObject {
        val out=JSONObject().put("experimental",true).put("metricAuthority",false)
        fun missing(reason:String)=out.put("status",reason)
        val p=panorama ?: return missing("NO_SWEEP")
        val q=qualified(p) ?: return missing("INVALID_SWEEP_REFERENCE")
        if(!p.optBoolean("gridPairQualified") || !p.optBoolean("angleCalculated"))
            return missing(p.optString("status","NO_QUALIFIED_XY_PAIR"))
        val angle=p.n("meanAngleDeg")
        if(!angle.isFinite() || angle<0 || angle>=90)return missing("INVALID_ANGLE")
        val bridge=q.optJSONObject("bridgeCentral") ?: return missing("NO_BRIDGE")
        val z=bridge.n("medianZmm")
        if(!z.isFinite() || z>=0)return missing("NO_BRIDGE")
        out.put("bridgeHeightMm",-z)
        for ((side,key) in listOf("left" to "imageLeft","right" to "imageRight")) {
            val g=q.optJSONObject(side+"Temporal") ?: return missing("NO_TEMPORAL_GROUP")
            val n=g.optInt("count")
            val a=p.n(side+"AngleDeg")
            if(n<FilSweepGeometry3250.MIN_CONTACTS || !a.isFinite() || a<0 || a>=90)
                return missing("INVALID_TEMPORAL_GROUP")
            out.put(key,JSONObject().put("angleDeg",a).put("anchors",n))
        }
        return out.put("meanDeg",angle).put("status","FIL_XYZ_BILATERAL")
    }

    // V6 closure trial: the legacy C observation remains available only for audit.
    // Both eyes must be supported; never substitute the other eye or the legacy angle.
    fun resolveV6(panorama:JSONObject?):JSONObject {
        val out=JSONObject().put("experimental",true).put("metricAuthority",false)
            .put("source","PRECAL_FIL_OPTIMIZER_V6")
        fun missing(reason:String)=out.put("status",reason)
        val v=panorama?.optJSONObject("filOptimizerV6") ?: return missing("NO_V6_SWEEP")
        out.put("optimizerStatus",v.optString("status"))
            .put("paperControlPassed",v.opt("paperControlPassed") ?: JSONObject.NULL)
            .put("legacyCMeanDeg",resolve(panorama).opt("meanDeg") ?: JSONObject.NULL)
        if(v.optString("status")!="BILATERAL_EXPERIMENTAL")return missing("V6_BILATERAL_REQUIRED")
        val h=v.n("elevation")
        val bounds=v.optJSONArray("heightBounds") ?: return missing("V6_HEIGHT_BOUNDS_MISSING")
        val lo=bounds.optDouble(0,Double.NaN)
        val hi=bounds.optDouble(1,Double.NaN)
        if(!h.isFinite() || !lo.isFinite() || !hi.isFinite() || lo<0 || h<lo || h>hi)
            return missing("V6_HEIGHT_INVALID")
        val sides=v.optJSONArray("sides") ?: return missing("V6_SIDES_MISSING")
        if(sides.length()!=2)return missing("V6_SIDES_INVALID")
        val valid=mutableMapOf<String,JSONObject>()
        for(i in 0 until sides.length()){
            val s=sides.optJSONObject(i) ?: return missing("V6_SIDE_INVALID")
            val side=s.optString("side")
            val a=s.n("angle")
            val signed=s.n("signedAngle")
            val b=s.optJSONArray("bounds") ?: return missing("V6_ANGLE_BOUNDS_MISSING")
            val lower=b.optDouble(0,Double.NaN)
            val upper=b.optDouble(1,Double.NaN)
            if(side !in listOf("imageLeft","imageRight") || valid.containsKey(side) ||
                s.optString("status")!="experimental" || !a.isFinite() || a !in 0.0..30.0 ||
                !lower.isFinite() || !upper.isFinite() || a<lower || a>upper ||
                !signed.isFinite() || abs(signed-(if(side=="imageLeft")a else -a))>1e-6 ||
                s.optInt("nasal")<3 || s.optInt("temporal")<3)
                return missing("V6_SIDE_INVALID")
            valid[side]=JSONObject(s.toString()).put("angleDeg",a)
        }
        val left=valid["imageLeft"] ?: return missing("V6_LEFT_MISSING")
        val right=valid["imageRight"] ?: return missing("V6_RIGHT_MISSING")
        val mean=(left.n("angleDeg")+right.n("angleDeg"))/2
        if(!v.n("semisuma").isFinite() || abs(mean-v.n("semisuma"))>1e-6)
            return missing("V6_MEAN_MISMATCH")
        val effectiveMean=v.optJSONObject("finalPaperCompensation")
            ?.takeIf{it.optString("status")=="APPLIED"}
            ?.n("compensatedMeanDeg")?.takeIf{it.isFinite() && it in 0.0..30.0} ?: mean
        // Apply the same final magnitude correction to the operative eye angles.
        // Preserve the raw optimizer output and bilateral mean for audit.
        val delta=mean-effectiveMean
        val effectiveLeft=(left.n("angleDeg")-delta).coerceIn(0.0,2.0*effectiveMean)
        val effectiveRight=2.0*effectiveMean-effectiveLeft
        for ((side,angle) in listOf(left to effectiveLeft,right to effectiveRight)) {
            side.put("rawAngleDeg",side.n("angleDeg"))
                .put("rawSignedAngle",side.n("signedAngle"))
                .put("angleDeg",angle)
                .put("angle",angle)
                .put("signedAngle",if(side.optString("side")=="imageLeft")angle else -angle)
        }
        return out.put("status","V6_BILATERAL_EXPERIMENTAL")
            .put("imageLeft",left).put("imageRight",right)
            .put("rawMeanDeg",mean).put("meanDeg",effectiveMean).put("elevationMm",h).put("bridgeHeightMm",hi)
            .put("reportedMeanDeg",effectiveMean)
            .put("finalPaperCompensation",v.optJSONObject("finalPaperCompensation") ?: JSONObject.NULL)
            .put("heightBounds",bounds).put("heightBoundary",v.opt("heightBoundary") ?: JSONObject.NULL)
    }

    fun resolveForMeasurement(panorama:JSONObject?):JSONObject {
        val v6=resolveV6(panorama)
        val c=resolve(panorama)
        val selected=when {
            v6.n("meanDeg").isFinite()->JSONObject(v6.toString()).put("selectedModel","V6")
            c.n("meanDeg").isFinite()->JSONObject(c.toString()).put("selectedModel","C_FALLBACK")
            else->JSONObject().put("status","PANORAMA_UNAVAILABLE_FLAT_MATCH").put("selectedModel","FLAT_NO_PANORAMA")
        }
        return selected.put("v6Audit",v6).put("cAudit",c)
    }

    fun vertexForMeasurement(panorama:JSONObject?,odIndex:Int,mirror:Boolean,rawOd:Double,rawOi:Double):JSONObject {
        return when(resolveForMeasurement(panorama).optString("selectedModel")){
            "V6"->vertexV6(panorama,odIndex,mirror,rawOd,rawOi)
            "C_FALLBACK"->vertex(panorama,odIndex,mirror,rawOd,rawOi).put("source","C_FALLBACK")
            else->JSONObject().put("status","PANORAMA_UNAVAILABLE").put("physicalVertexMeasured",false)
        }
    }

    // Common V6 nasal-plane elevation is a proxy, not a measured corneal vertex.
    fun vertexV6(panorama:JSONObject?,odIndex:Int,mirror:Boolean,rawOd:Double,rawOi:Double):JSONObject {
        val out=JSONObject().put("physicalVertexMeasured",false)
            .put("source","V6_COMMON_FIL_ELEVATION_PROXY")
        val sweep=resolveV6(panorama)
        val h=sweep.n("elevationMm")
        if(!h.isFinite())return out.put("status",sweep.optString("status"))
        if(odIndex!=(if(mirror)1 else 0))return out.put("status","SIDE_UNVERIFIED")
        fun eye(key:String,raw:Double){
            if(!raw.isFinite() || raw<=0)return
            val mm=PrecalDepthReadout3250.correctedNasalProxy3250(raw,h)
            if(mm.isFinite())out.put(key,JSONObject().put("rawMm",raw).put("nasalMm",h)
                .put("adjustedMm",mm))
        }
        eye("OD",rawOd)
        eye("OI",rawOi)
        return out.put("elevationMm",h).put("status",
            if(out.has("OD") || out.has("OI"))"V6_NASAL_PROXY_ONLY" else "NO_FACE_DEPTH")
    }

    /** The NASAL groups are measured in the internal view of the physical frame.
     * In that view OD is on the right. A reflected RGB template changes which
     * contour fits OD, never which nasal depth belongs to the wearer. */
    fun vertex(panorama:JSONObject?,odIndex:Int,mirror:Boolean,rawOd:Double,rawOi:Double):JSONObject {
        val out=JSONObject().put("physicalVertexMeasured",false)
        fun missing(status:String)=out.put("status",status)
        val q=qualified(panorama) ?: return missing("INVALID_SWEEP_REFERENCE")
        if(panorama?.optString("precalView")!=INTERNAL || odIndex!=(if(mirror)1 else 0))
            return missing("SIDE_UNVERIFIED")
        fun nasal(key:String,side:Int):JSONObject? {
            val g=q.optJSONObject(key) ?: return null
            val pts=g.optJSONArray("points") ?: return null
            val z=g.n("medianZmm")
            if(pts.length()!=g.optInt("count") || pts.length()<3 || g.optInt("independentXYCells")<3 ||
                !z.isFinite() || z>=0 || !g.n("medianXmm").isFinite())return null
            val cells=mutableSetOf<Pair<Double,Double>>()
            val zs=mutableListOf<Double>()
            for(i in 0 until pts.length()){
                val p=pts.optJSONObject(i) ?: return null
                val x=p.n("xMm"); val y=p.n("yMm"); val depth=p.n("zMm")
                if(p.optInt("side",-1)!=side || !x.isFinite() || !y.isFinite() ||
                    !depth.isFinite() || depth>=0)return null
                cells.add(kotlin.math.floor(x/2) to kotlin.math.floor(y/2))
                zs.add(depth)
            }
            zs.sort()
            if(cells.size<3 || abs((zs[(zs.size-1)/2]+zs[zs.size/2])/2-z)>1e-4)return null
            return g
        }
        val left=nasal("bridgeLeftNasal",0) ?: return missing("INVALID_NASAL_GROUP")
        val right=nasal("bridgeRightNasal",1) ?: return missing("INVALID_NASAL_GROUP")
        if(left.n("medianXmm")>=right.n("medianXmm") ||
            abs(left.n("medianZmm")-right.n("medianZmm"))>1.5)return missing("INVALID_NASAL_PAIR")
        fun eye(key:String,g:JSONObject,raw:Double){
            if(!raw.isFinite() || raw<=0)return
            val depth= -g.n("medianZmm")
            val mm=PrecalDepthReadout3250.correctedNasalProxy3250(raw,depth)
            if(!mm.isFinite())return
            out.put(key,JSONObject().put("rawMm",raw).put("nasalMm",depth).put("adjustedMm",mm))
        }
        eye("OD",right,rawOd)
        eye("OI",left,rawOi)
        return out.put("status",if(out.has("OD") || out.has("OI"))"NASAL_PROXY_ONLY" else "NO_FACE_DEPTH")
    }
}
