package com.dg.precaldnp.ui

import android.graphics.PointF
import android.graphics.Rect
import com.dg.precaldnp.ui.WorkMaskPrecalGeometry3250 as Geo
import com.dg.precaldnp.ui.BoxCurve3250.Mode
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[33])
class BoxCurve3250Test {
    private val src=List(800){i->PointF((26*cos(i*PI/400)).toFloat(),(20*sin(i*PI/400)).toFloat())}
    private val dome=JSONObject().put("status",BoxDome3250.READY).put("base",4.0)
        .put("dxMm",1.0).put("dyMm",-2.0).put("apexHeightMm",3.75)
    private val plan=JSONObject().put("angle",5.01).put("dome",dome)
        .put("OD",BoxCurve3250.eye(PointF(0f,0f),1f,1,false,0f))
        .put("OI",BoxCurve3250.eye(PointF(0f,0f),1f,-1,true,0f))
    private fun layer(mode:Mode)=BoxCurve3250.project(src,plan,"OD",mode)
    @Test fun originalIsUntouchedAndBothCurvesKeepNasalX(){
        val copy=src.map{it.x to it.y}
        assertNull(layer(Mode.OFF))
        assertSame(src,layer(Mode.FLAT)!!.mm)
        val c=layer(Mode.CENTER)!!
        val d=layer(Mode.DOME)!!
        assertEquals(-26f,c.mm.minOf{it.x},.00001f)
        assertEquals(-26f,d.mm.minOf{it.x},.00001f)
        assertTrue(c.width<52.0)
        assertTrue(c.mm.indices.any{abs(c.mm[it].x-d.mm[it].x)>.01})
        assertEquals(src.map{it.y},d.mm.map{it.y})
        assertEquals(copy,src.map{it.x to it.y})
    }
    @Test fun centerAgreesWithComparator(){
        val expected=FacePoseComparison3250.project(listOf(src.map{PointF(it.x-70,it.y)},src),
            listOf(PointF(-70f,0f),PointF(0f,0f)),1f,4.0,5.01)[1]
        val c=layer(Mode.CENTER)!!
        for(i in expected.indices)assertEquals(expected[i].x,c.mm[i].x,.0001f)
    }
    @Test fun mirrorAndConstantApex(){
        val original=layer(Mode.DOME)!!
        val reflected=BoxCurve3250.project(src.map{PointF(-it.x,it.y)},plan,"OI",Mode.DOME)!!
        dome.put("apexHeightMm",6.3)
        val shifted=layer(Mode.DOME)!!
        for(i in src.indices){
            assertEquals(original.mm[i].x,-reflected.mm[i].x,.0001f)
            assertEquals(original.mm[i].x,shifted.mm[i].x,.0001f)
        }
    }
    @Test fun insufficientEvidenceNeverSubstitutesTheCenteredSphere(){
        dome.put("status","NEED_TEN_TRACES")
        assertNull(layer(Mode.DOME))
        assertNotNull(layer(Mode.CENTER))
        plan.remove("angle")
        assertNull(layer(Mode.CENTER))
        assertNotNull(layer(Mode.FLAT))
        assertEquals("NEED_TEN_TRACES",BoxDome3250.fit(emptyList()).getString("status"))
    }
    @Test fun stationaryCameraCannotProduceDepth(){
        val v=List(10){i->BoxDome3250.View(i,0.0,0.0,265.0,
            DoubleArray(800){src[it].x.toDouble()},DoubleArray(800){src[it].y.toDouble()})}
        assertFalse(BoxDome3250.fit(v).has("apexHeightMm"))
    }
    @Test fun syntheticTranslatedViewsRecoverTheKnownApex(){
        val v=List(12){i->
            val cx=i*4.0-22
            val x=DoubleArray(800);val y=DoubleArray(800)
            for(k in src.indices){
                val a=src[k].x.toDouble();val b=src[k].y.toDouble()
                val z=4-132.5+sqrt(132.5*132.5-a*a-b*b)
                x[k]=a+(a-cx)*z/(265-z)
                y[k]=b+b*z/(265-z)
            }
            BoxDome3250.View(i,cx,0.0,265.0,x,y)
        }
        val result=BoxDome3250.fit(v)
        assertEquals(BoxDome3250.READY,result.getString("status"))
        assertEquals(4.0,result.getDouble("apexHeightMm"),.1)
        assertFalse(result.getBoolean("baseMeasured"))
    }

    @Test fun fixedImageAuditReportsBothSidesWithoutChangingPixels(){
        val centers=listOf(PointF(40f,35f),PointF(100f,35f))
        val polys=centers.map{c->src.map{PointF(c.x+it.x,c.y+it.y)}}
        plan.put("OD",BoxCurve3250.eye(centers[1],1f,1,false,0f))
        plan.put("OI",BoxCurve3250.eye(centers[0],1f,-1,true,0f))
        val pose=Geo.Pose3250(0f,0f,0f,0f,1f,1f,0f,false)
        val fit=Geo.Fit3250(pose,1f,1f,List(16){1f},listOf(8,8),0f,true,"RGB_MATCH",false,
            1,1f,1f,1600,1600,1f,BooleanArray(1600){true},pose)
        val n=140*70
        val distances=FloatArray(n){if(it%140<70)0f else 5f}
        val copy=distances.clone()
        val e=WorkMaskRgbEvidence3250.Evidence3250(Rect(0,0,140,70),ByteArray(n){1},
            ByteArray(n),distances,FloatArray(n),1f,1)
        val audit=BoxCurve3250.audit(plan,polys,1,1f,e,fit)
        for(m in listOf("FLAT","CENTER","DOME")){
            assertEquals(0,audit.getJSONObject("OD").getJSONObject(m).getInt("hits"))
            assertEquals(800,audit.getJSONObject("OI").getJSONObject(m).getInt("hits"))
        }
        assertArrayEquals(copy,distances,0f)
        assertFalse(audit.getBoolean("metricAuthority"))
    }
}
