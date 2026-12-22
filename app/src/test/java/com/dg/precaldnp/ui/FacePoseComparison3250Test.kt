package com.dg.precaldnp.ui

import android.graphics.PointF
import android.graphics.Rect
import com.dg.precaldnp.ui.FacePoseComparison3250 as Compare
import com.dg.precaldnp.ui.WorkMaskPrecalGeometry3250 as Geo
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
class FacePoseComparison3250Test {
    private val q=JSONObject().put("paperCrossesBothValidated",true)
        .put("bridgeBilateralCompatible",true).put("meanApparentAngleDeg",6.417)
        .put("status","OBSERVED_BRIDGE_AND_BOTH_TEMPORAL_GROUPS")
    private val pano=JSONObject().put("source",FaceSweepC3250.SOURCE).put("geometryOk",true)
        .put("angleCalculated",true).put("gridPairQualified",true)
        .put("meanAngleDeg",6.417).put("leftAngleDeg",6.417).put("rightAngleDeg",6.417)
        .put("perEyeDepthQualified",q.put("bridgeCentral",JSONObject().put("medianZmm",-3.0))
            .put("leftTemporal",JSONObject().put("count",4)).put("rightTemporal",JSONObject().put("count",3)))
    private fun v6():JSONObject {
        fun side(name:String,angle:Double,sign:Int)=JSONObject().put("side",name)
            .put("status","experimental").put("angle",angle).put("signedAngle",angle*sign)
            .put("nasal",44).put("temporal",54).put("bounds",org.json.JSONArray(listOf(angle-1,angle+1)))
        return JSONObject().put("status","BILATERAL_EXPERIMENTAL")
            .put("paperControlPassed",true).put("elevation",3.5)
            .put("heightBounds",org.json.JSONArray(listOf(1.64,4.14)))
            .put("semisuma",5.65).put("sides",org.json.JSONArray()
                .put(side("imageLeft",5.2,1)).put(side("imageRight",6.1,-1)))
    }
    private val centers=listOf(PointF(70f,60f),PointF(200f,60f))
    private val flat=centers.map{ c->List(800){ i->
        val t=i*PI/400
        PointF(c.x+50*cos(t).toFloat(),c.y+36*sin(t).toFloat())
    }}
    @Test fun noSilentSubstitution(){
        fun capture():JSONObject{
            val e=JSONObject().put("reconstruction",JSONObject().put("panoramicBridgeApex",pano))
            val m=JSONObject().put("evidenceReconstruction",e)
            return JSONObject(FacePoseReview3250.precal("same-sweep",m).json)
        }
        assertEquals("same-sweep",capture().getString("token"))
        assertEquals("NO_V6_SWEEP",capture().getString("status"))
        assertTrue(capture().isNull("angleDeg"))
        pano.put("filOptimizerV6",v6())
        assertEquals(5.65,capture().getDouble("angleDeg"),1e-9)
        assertFalse(capture().getBoolean("baseMeasured"))
        val v=pano.getJSONObject("filOptimizerV6")
        v.put("paperControlPassed",false)
        assertEquals(5.65,capture().getDouble("angleDeg"),1e-9)
        assertFalse(capture().getJSONObject("sweepC").getBoolean("paperControlPassed"))
        v.put("status","MONOCULAR_EXPERIMENTAL")
        assertTrue(capture().isNull("angleDeg"))
        assertEquals("V6_BILATERAL_REQUIRED",capture().getString("status"))
    }
    @Test fun onlyCInsideExistingZip(){
        val bytes=java.io.ByteArrayOutputStream()
        val m=JSONObject()
        java.util.zip.ZipOutputStream(bytes).use {zip->
            FacePoseReview3250.append(zip,m,"FACE",FaceCRecord3250("{}",byteArrayOf(7)))
        }
        java.util.zip.ZipInputStream(bytes.toByteArray().inputStream()).use{zip->
            assertEquals("diagnostics/face_c.json",zip.nextEntry.name)
            assertEquals("{}",zip.readBytes().decodeToString())
            assertEquals("diagnostics/face_c.png",zip.nextEntry.name)
            assertArrayEquals(byteArrayOf(7),zip.readBytes())
            assertNull(zip.nextEntry)
        }
        assertEquals("diagnostics/face_c.json",m.getString("modelCPath"))
    }
    @Test fun rotationPreservesNasalGapAndVertexOrder(){
        for(rev in listOf(false,true)){
            val f=if(rev)flat.reversed() else flat
            val c=if(rev)centers.reversed() else centers
            val p=Compare.project(f,c,2f,4.0,6.417)
            for(i in 0..1) {
                val nasal=if(c[i].x<c[1-i].x)0 else 400
                assertEquals(f[i][nasal].x,p[i][nasal].x,.001f)
                assertTrue(abs(p[i][400-nasal].x-f[i][400-nasal].x)>.1f)
                assertEquals(f[i].map{it.y},p[i].map{it.y})
            }
        }
    }
    @Test fun sameAngleDifferentBasesChangeTheLocalContour(){
        val p=Compare.project(flat,centers,2f,4.0,6.417)
        val q=Compare.project(flat,centers,2f,8.0,6.417)
        assertTrue(abs(p[0][200].x-q[0][200].x)>.1f)
        val zero=Compare.project(flat,centers,2f,4.0,0.0)
        for(i in flat.indices)for(j in flat[i].indices)
            assertEquals(flat[i][j].x,zero[i][j].x,.0001f)
    }
    @Test fun commonElevationAndIndependentAngles(){
        pano.put("filOptimizerV6",v6())
        val sweep=FaceSweepC3250.resolveV6(pano)
        assertEquals(5.2,sweep.getJSONObject("imageLeft").getDouble("angleDeg"),0.0)
        assertEquals(6.1,sweep.getJSONObject("imageRight").getDouble("angleDeg"),0.0)
        val vertex=FaceSweepC3250.vertexV6(pano,0,false,14.0,13.0)
        assertEquals(10.5,vertex.getJSONObject("OD").getDouble("adjustedMm"),0.0)
        assertEquals(9.5,vertex.getJSONObject("OI").getDouble("adjustedMm"),0.0)
        assertFalse(vertex.getBoolean("physicalVertexMeasured"))
        val both=Compare.project(flat,centers,2f,4.0,5.2,6.1)
        val reversed=Compare.project(flat.reversed(),centers.reversed(),2f,4.0,5.2,6.1)
        for(i in 0..1)assertEquals(both[i],reversed[1-i])
        pano.getJSONObject("filOptimizerV6").put("elevation",8.0)
        assertFalse(FaceSweepC3250.resolveV6(pano).has("meanDeg"))
        assertFalse(FaceSweepC3250.vertexV6(pano,0,false,14.0,13.0).has("OD"))
    }
    @Test fun samePixelsSharedScaleNoMutation(){
        val samples=flat.flatMapIndexed { i,poly->poly.mapIndexed{j,p->Geo.Sample3250(p,i*8+j/100)} }
        val pose=Geo.Pose3250(135f,60f,135f,60f,1f,1f,0f,false)
        val w=270
        val n=w*120
        val distances=FloatArray(n){ i->
            val x=i%w
            val y=i/w
            val cx=if(x<135)70 else 200
            abs(hypot((x-cx)/50f,(y-60)/36f)-1)*40
        }
        val copy=distances.clone()
        val e=WorkMaskRgbEvidence3250.Evidence3250(Rect(0,0,w,120),ByteArray(n){1},
            ByteArray(n){if(distances[it]<1)1 else 0},distances,FloatArray(n),1f,1)
        val fit=Geo.Fit3250(pose,1f,1f,List(16){1f},listOf(8,8),0f,true,"RGB_MATCH",false,
            1,1f,1f,1600,1600,1f,BooleanArray(1600){true},pose)
        pano.put("filOptimizerV6",v6())
        val report=Compare.evaluateC("test",pano,flat,centers,samples,2f,e,fit,0,true,lens=LensBase3250.resolve("test",null,8)){
            assertEquals(pose.sx,it.sx,0f)
            assertEquals(pose.sy,it.sy,0f)
            assertEquals(pose.mirror,it.mirror)
            JSONObject()
        }
        assertEquals(8.0,report.json.getDouble("base"),0.0)
        assertEquals("USER_SELECTED",report.json.getString("baseSource"))
        assertEquals(2,report.contours.size)
        assertEquals("V6",report.json.getString("model"))
        assertFalse(report.json.has("trials"))
        assertEquals(1600,report.json.getJSONObject("fixed").getInt("samples"))
        assertEquals(1600,report.json.getJSONObject("local").getInt("samples"))
        val missing=Compare.evaluateC("test",null,flat,centers,samples,2f,e,fit,0,true,lens=LensBase3250.resolve("test",null,4)){JSONObject()}
        assertEquals("NO_V6_SWEEP",missing.json.getString("status"))
        assertTrue(missing.contours.isEmpty())
        assertTrue(missing.json.has("activeMetrics"))
        assertArrayEquals(copy,distances,0f)
        assertEquals(120f,flat[0][0].x,0f)
        assertTrue(fit.matchedSamples.all{it})
        assertFalse(report.json.getBoolean("metricAuthority"))
    }
}
