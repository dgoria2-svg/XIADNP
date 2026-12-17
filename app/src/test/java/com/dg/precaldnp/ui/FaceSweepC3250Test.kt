package com.dg.precaldnp.ui

import com.dg.precaldnp.ui.FilSweepGeometry3250.Contact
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
    private fun contour(cx:Double, roll:Double):List<FloatArray> = List(80) { i ->
        val a = i * Math.PI / 40
        val x = cx + 24*kotlin.math.cos(a)
        val y = 17*kotlin.math.sin(a)
        floatArrayOf((280+x*kotlin.math.cos(roll)-y*kotlin.math.sin(roll)).toFloat(),
            (125+x*kotlin.math.sin(roll)+y*kotlin.math.cos(roll)).toFloat())
    }

    @Test fun sameEndpointsStayComparableWhenFrameTurnsOnPaper(){
        for(deg in listOf(-7.2,0.0,3.3,8.0)){
            val phi = Math.toRadians(deg)
            val roll = FilSweepGeometry3250.boxRoll(listOf(contour(-34.0,phi),contour(34.0,phi)))
            assertEquals(phi,roll,1e-6)
            fun observed(x:Double,y:Double) = FilSweepGeometry3250.inFrame(roll,
                x*kotlin.math.cos(phi)-y*kotlin.math.sin(phi),
                x*kotlin.math.sin(phi)+y*kotlin.math.cos(phi),-6.0)
            val pair=FilSweepGeometry3250.PairGeometry(observed(-57.0,-4.0),observed(58.0,-2.0))
            assertTrue(pair.comparable)
            assertEquals(1.0,pair.deltaX,1e-4)
            assertEquals(2.0,pair.deltaY,1e-4)
            assertEquals(Math.toDegrees(kotlin.math.atan2(6.0,57.0)),pair.left.angleDeg,1e-5)
            assertFalse(FilSweepGeometry3250.PairGeometry(pair.left,observed(58.0,0.0)).comparable)
            assertFalse(FilSweepGeometry3250.PairGeometry(pair.left,observed(61.0,-4.0)).comparable)
        }
    }

    @Test fun missingOrReversedFrameIsNotAnAxis(){
        val left=contour(-34.0,0.0)
        val right=contour(34.0,0.0)
        for (bad in listOf(listOf(left),listOf(left,left),listOf(right,left))) {
            val angle=FilSweepGeometry3250.boxRoll(bad)
            assertTrue(angle.isNaN())
            assertTrue(FilSweepGeometry3250.inFrame(angle,57.0,0.0,-5.0).angleDeg.isNaN())
        }
    }

    @Test fun observedDecemberPairPassesInBoxCoordinates(){
        val roll=Math.toRadians(-3.1472)
        val pair=FilSweepGeometry3250.PairGeometry(
            FilSweepGeometry3250.inFrame(roll,-53.86-3.51,126.61-129.44,-9.92+3.91),
            FilSweepGeometry3250.inFrame(roll,61.06-3.51,122.67-129.44,-10.82+3.91))
        assertTrue(pair.comparable)
        assertEquals(2.38,pair.deltaY,0.02)
        assertEquals(6.41,(pair.left.angleDeg+pair.right.angleDeg)/2.0,0.02)
    }

    private fun group(side:Int,x:Double,z:Double):JSONObject {
        val points=JSONArray()
        for(i in -1..1)points.put(JSONObject().put("side",side)
            .put("xMm",x+i*2).put("yMm",127.0).put("zMm",z))
        return JSONObject().put("medianXmm",x).put("medianYmm",127.0).put("medianZmm",z)
            .put("independentXYCells",3).put("points",points).put("count",3)
    }
    private val q=JSONObject().put("paperCrossesBothValidated",true).put("bridgeBilateralCompatible",true)
        .put("bridgeCentral",group(0,0.0,-5.0))
        .put("bridgeLeftNasal",group(0,-7.0,-5.25)).put("bridgeRightNasal",group(1,7.0,-4.0))
        .put("leftTemporal",group(0,-60.0,-10.0)).put("rightTemporal",group(1,60.0,-11.0))
    private val pano=JSONObject().put("source",FaceSweepC3250.SOURCE).put("precalView","INTERNAL")
        .put("perEyeDepthQualified",q).put("geometryOk",true).put("gridPairQualified",true)
        .put("angleCalculated",true).put("meanAngleDeg",5.25).put("leftAngleDeg",5.0).put("rightAngleDeg",5.5)

    @Test fun missingApertureBlocksOnlyTheAngleWhenNasalEvidenceIsValid(){
        pano.put("gridPairQualified",false).put("angleCalculated",false)
            .put("status","TEMPORAL_CAVITY_GEOMETRY_NOT_VERIFIED")
        assertEquals("TEMPORAL_CAVITY_GEOMETRY_NOT_VERIFIED",FaceSweepC3250.resolve(pano).getString("status"))
        fun vertex()=FaceSweepC3250.vertex(pano,0,false,16.0,16.0)
        assertEquals("NASAL_PROXY_ONLY",vertex().getString("status"))
        for(key in listOf("bridgeBilateralCompatible","paperCrossesBothValidated")){
            q.put(key,false)
            assertFalse(vertex().has("OD"))
            q.put(key,true)
        }
        pano.put("geometryOk",false)
        assertFalse(vertex().has("OI"))
    }

    @Test fun readsOnlyPublishedBilateralAngle(){
        q.put("meanApparentAngleDeg",81.0)
        assertEquals(5.25,FaceSweepC3250.resolve(pano).getDouble("meanDeg"),0.0)
        for(k in listOf("gridPairQualified","geometryOk","angleCalculated")){
            pano.put(k,false)
            assertFalse(FaceSweepC3250.resolve(pano).has("meanDeg"))
            pano.put(k,true)
        }
        pano.remove("leftAngleDeg")
        assertFalse(FaceSweepC3250.resolve(pano).has("meanDeg"))
    }

    @Test fun usesTwoRealContactsWithoutJoiningTheThird(){
        val contacts=listOf(
            Contact(2,-61.18,125.45,-8.75,70.85,-.65),
            Contact(8,-62.11,126.64,-8.58,72.16,.13),
            Contact(14,-60.71,121.82,-10.56,67.66,-.13),
            Contact(1,-64.70,132.43,-7.71,77.79,2.57))
        fun ids(c:List<Contact>)=FilSweepGeometry3250.select(c,150.0).winner.map{it.id}
        assertEquals(listOf(2,8),ids(contacts))
        assertEquals(ids(contacts),ids(contacts.reversed()))
        assertEquals(listOf(2,8),ids(contacts.take(2)))
        assertEquals(listOf(2),ids(contacts.take(1)))
        assertEquals(listOf(8),ids(listOf(contacts[1],contacts[3])))
        assertTrue(ids(listOf(contacts[3])).isEmpty())
        assertTrue(ids(listOf(contacts[0],contacts[2])).isEmpty())
    }

    @Test fun preservesExistingSupportAndRejectsAmbiguity(){
        val g=List(3){Contact(it,60.0,125.0+it,-10.0,it.toDouble(),.2)}
        val other=g.map{it.copy(id=it.id+10,z=-19.0)}
        fun select(c:List<Contact>)=FilSweepGeometry3250.select(c,150.0).winner
        assertEquals(g,select(g+other.take(2)))
        assertEquals(g.take(2),select(g.take(2)+other.take(1)))
        for(n in 1..3)assertTrue(select(g.take(n)+other.take(n)).isEmpty())
    }

    @Test fun sameBilateralResultContractForOneOrTwo(){
        for(n in 2 downTo 1){
            val left=q.getJSONObject("leftTemporal")
            val observations=left.getJSONArray("points")
            while(observations.length()>n)observations.remove(observations.length()-1)
            left.put("count",observations.length())
            val result=FaceSweepC3250.resolve(pano)
            assertEquals(5.25,result.getDouble("meanDeg"),0.0)
            assertEquals(n,result.getJSONObject("imageLeft").getInt("anchors"))
        }
        q.getJSONObject("leftTemporal").put("count",0)
        assertFalse(FaceSweepC3250.resolve(pano).has("meanDeg"))
    }

    @Test fun rejectsRepeatedTracksDuplicateArcAndMultipleSurfaces(){
        val g=List(3){Contact(it,60.0,125.0+it,-10.0,it.toDouble(),.2)}
        fun selected(c:List<Contact>)=FilSweepGeometry3250.select(c,150.0).winner
        assertEquals(3,selected(g).size)
        assertTrue(selected(g+g[1]).isEmpty())
        assertEquals(2,selected(g.take(2)+g[2].copy(arc=149.8)).size)
        assertTrue(selected(g+g.map{it.copy(id=it.id+10,z=-19.0)}).isEmpty())
    }

    @Test fun internalPrecalPreservesAnatomyForEitherRgbOrientation(){
        for (mirror in listOf(false,true)){
            val index=if(mirror)1 else 0
            val v=FaceSweepC3250.vertex(pano,index,mirror,17.0,15.0)
            assertFalse(v.getBoolean("physicalVertexMeasured"))
            assertEquals(13.0,v.getJSONObject("OD").getDouble("adjustedMm"),0.0)
            assertEquals(9.75,v.getJSONObject("OI").getDouble("adjustedMm"),0.0)
            assertFalse(FaceSweepC3250.vertex(pano,1-index,mirror,17.0,15.0).has("OD"))
        }
        assertFalse(FaceSweepC3250.vertex(pano.put("precalView","UNKNOWN"),0,false,17.0,15.0).has("OD"))
    }

    @Test fun independentValidityWithNoSubstitution(){
        fun v()=FaceSweepC3250.vertex(pano,0,false,17.0,Double.NaN)
        pano.put("gridPairQualified",false)
        assertTrue(v().has("OD"))
        assertFalse(v().has("OI"))
        assertFalse(FaceSweepC3250.vertex(pano,0,false,3.9,1.0).has("OD"))
        q.put("paperCrossesBothValidated",false)
        assertFalse(v().has("OD"))
        q.put("paperCrossesBothValidated",true).put("bridgeBilateralCompatible",false)
        assertFalse(v().has("OD"))
        q.put("bridgeBilateralCompatible",true)
        q.put("bridgeLeftNasal",group(0,-7.0,-6.0))
        assertFalse(v().has("OD"))
        q.put("bridgeLeftNasal",group(0,-7.0,-5.25))
        q.getJSONObject("bridgeLeftNasal").getJSONArray("points").getJSONObject(0).put("side",1)
        assertFalse(v().has("OD"))
    }
}
