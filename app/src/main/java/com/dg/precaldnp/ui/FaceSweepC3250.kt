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
