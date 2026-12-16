package com.dg.precaldnp.ui

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
class FaceSweepC3250Test {
    private fun group(side:Int,n:Int,x:Double,z:Double,y:Double=127.0):JSONObject {
        val points=JSONArray()
        for(i in -1..1)points.put(JSONObject().put("side",side).put("sourceTrackIndex",3*side+i+1)
            .put("xMm",x+i*2).put("yMm",y).put("zMm",z))
        return JSONObject().put("medianXmm",x).put("medianYmm",y).put("medianZmm",z)
            .put("independentXYCells",3).put("independentFilAnchors",n).put("selected",n>=3)
            .put("madZmm",0.0).put("points",points).put("count",3)
    }
    private fun end(g:JSONObject)=JSONObject().put("endpointGroupEvidence",JSONArray().put(g))
        .put("qualifiedGroupCount",if(g.getBoolean("selected"))1 else 0)
        .put("selectionStatus",if(g.getBoolean("selected"))"OBSERVED_FIL_ENDPOINT_SUPPORTED"
            else "INSUFFICIENT_FIL_ENDPOINT_SUPPORT")
    private val right=group(1,1,60.1,-11.0)
    private val side=end(right)
    private val q=JSONObject().put("paperCrossesBothValidated",true).put("bridgeBilateralCompatible",true)
        .put("bridgeCentral",group(0,0,0.0,-5.0))
        .put("bridgeLeftNasal",group(0,0,-7.0,-6.0)).put("bridgeRightNasal",group(1,0,7.0,-4.0))
        .put("status","INSUFFICIENT_OR_AMBIGUOUS_FIL_ENDPOINT_GROUP")
        .put("temporalContinuity",JSONObject().put("method","STRICT_FIL_EXTREME_X_THEN_CONNECTED_XYZ_WITH_INDEPENDENT_FIL_ANCHORS"))
        .put("temporalFilSelection",JSONObject().put("imageLeft",end(group(0,3,-60.1,-11.0))).put("imageRight",side))
    private val pano=JSONObject().put("source","EXPERIMENTAL_BRIDGE_FIL_ENDPOINT_XYZ_CONTINUITY")
        .put("perEyeDepthQualified",q)
    private fun resolve(n:Int=1)=FaceSweepC3250.resolve(pano,n)
    @Test fun singleAnchorOnlyEnablesC(){
        val old=pano.toString()
        val result=resolve()
        assertEquals("FIL_XYZ_1",result.getString("status"))
        assertEquals(Math.toDegrees(kotlin.math.atan2(6.0,60.1)),result.getDouble("meanDeg"),1e-8)
        assertFalse(result.getBoolean("metricAuthority"))
        assertFalse(resolve(2).has("meanDeg"))
        val manifest=JSONObject().put("evidenceReconstruction",JSONObject()
            .put("reconstruction",JSONObject().put("panoramicBridgeApex",pano)))
        val row=JSONObject(FacePoseReview3250.precal("one-anchor",manifest).json)
        assertEquals("FIL_XYZ_1",row.getString("status"))
        assertEquals(result.getDouble("meanDeg"),row.getDouble("angleDeg"),0.0)
        assertEquals(old,pano.toString())
    }
    @Test fun prefersGreaterSupportAndPreservesOriginal(){
        side.getJSONArray("endpointGroupEvidence").put(group(1,2,62.1,-10.0))
        assertEquals("FIL_XYZ_2",resolve().getString("status"))
        assertFalse(resolve(3).has("meanDeg"))
        q.put("status","OBSERVED_BRIDGE_AND_BOTH_TEMPORAL_GROUPS").put("meanApparentAngleDeg",6.42)
        assertEquals(6.42,resolve().getDouble("meanDeg"),0.0)
    }
    @Test fun rejectsCompetingGroupsAndZeroAnchors(){
        right.put("independentFilAnchors",0)
        assertFalse(resolve().has("meanDeg"))
        right.put("independentFilAnchors",1)
        side.getJSONArray("endpointGroupEvidence").put(group(1,1,65.1,-10.0))
        assertFalse(resolve().has("meanDeg"))
    }
    @Test fun rejectsDisconnectedOrIsolatedPoints(){
        val ps=right.getJSONArray("points")
        ps.getJSONObject(0).put("zMm",-19.0)
        assertFalse(resolve().has("meanDeg"))
        right.put("points",JSONArray().put(ps[1])).put("count",1)
        assertFalse(resolve().has("meanDeg"))
    }
    @Test fun needsPaperBridgeAndHeightSupport(){
        q.put("paperCrossesBothValidated",false)
        assertFalse(resolve().has("meanDeg"))
        q.put("paperCrossesBothValidated",true).put("bridgeBilateralCompatible",false)
        assertFalse(resolve().has("meanDeg"))
        q.put("bridgeBilateralCompatible",true)
        side.put("endpointGroupEvidence",JSONArray().put(group(1,1,60.1,-11.0,133.0)))
        assertFalse(resolve().has("meanDeg"))
    }
    @Test fun vertexPerEyeFromOriginalDepthOnly(){
        fun vertex(mirror:Boolean)=FaceSweepC3250.vertex(pano,1,mirror,17.0,15.0)
        assertFalse(vertex(false).has("OD"))
        q.put("lateralPaperReferenceAudit",JSONObject().put("method","RIGID_XZ_ROTATION_ABOUT_OBSERVED_CROSS_MIDPOINT")
            .put("rotationOriginXmm",0.0).put("rotationOriginZmm",-1.0).put("crossTiltDeg",0.0))
        val v=vertex(true)
        assertFalse(v.getBoolean("physicalVertexMeasured"))
        assertEquals(13.0,v.getJSONObject("OD").getDouble("adjustedMm"),1e-6)
        assertEquals(9.0,v.getJSONObject("OI").getDouble("adjustedMm"),1e-6)
        assertEquals(10.0,v.getJSONObject("OI").getDouble("leveledAdjustedMm"),1e-6)
        val partial=FaceSweepC3250.vertex(pano,1,true,Double.NaN,1.0)
        assertFalse(partial.has("OD"))
        assertTrue(partial.getJSONObject("OI").isNull("adjustedMm"))
    }
}
