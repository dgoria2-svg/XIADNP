package com.dg.precaldnp.vision

import android.graphics.PointF
import com.dg.precaldnp.facepipeline.seed.IrisRadialHole3250
import com.dg.precaldnp.facepipeline.seed.RadialHoleEvidenceAdapter3250
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.opencv.core.Rect

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class PrecalGuidedPolylineTest3250 {
    @Test fun selectedWhiteCyanBandReachesRadialWithoutLegacyShapeOrPeriocularRejection() {
        val image=PrecalGuidedEvidence3250.Result3250(7,3,ByteArray(21),ByteArray(21),FloatArray(21),
            ByteArray(21),IntArray(21){-1},ByteArray(21),ByteArray(21))
        image.edgeU83250[8]=1;image.origins3250[8]=1;image.priorOnlyU83250[9]=1;image.priorOnlyU83250[10]=1
        val mask=ByteArray(21);for(i in 8..10)mask[i]=1
        val pose=PrecalGuidedEvidence3250.Pose3250(3f,30f,0f,4.2f)
        val frame=PrecalGuidedEvidence3250.Frame3250(7,3,100,200,mask,pose,true,false)
        val band=PrecalGuidedEvidence3250.selectionBand3250(frame,
            listOf(PrecalGuidedEvidence3250.PlacedResult3250(100,200,image)))
        val points=(1..3).map{PointF(it.toFloat(),1f)}
        val poly=EdgeMapPolylineDebug3250.Polyline3250(points,points.map{PointF(it.x+100,it.y+200)},0.0,4.0,Rect(1,1,3,1),3)
        val raw=EdgeMapPolylineDebug3250.Result3250(listOf(poly),7,3)
        var extractions=0
        val output=PrecalGuidedPolyline3250.extract3250(band,pose){extractions++;raw}
        assertEquals(1,extractions)
        assertEquals(1,output.polylines.size)
        assertEquals(points,output.polylines.single().pointsLocal)
        assertEquals("PROJECTED_PRECAL",output.polylines.single().precalEvidence3250!!.points3250[1].origin3250.name)
    }

    @Test fun missingCompositionMustRejectBeforeAnyExtraction() {
        var extractions=0
        assertThrows(IllegalArgumentException::class.java) {
            PrecalGuidedPolyline3250.extract3250(null,null)
                {extractions++;EdgeMapPolylineDebug3250.Result3250(emptyList(),1,1)}
        }
        assertEquals(0,extractions)
    }

    @Test fun polylinesCarryRealPointProvenanceAndRegistration() {
        val w=41; val h=31; val direct=ByteArray(w*h); val nms=ByteArray(w*h); val mask=ByteArray(w*h)
        for(x in 4..36) { val i=10*w+x; mask[i]=1; nms[i]=45; if(x<=10||x>=30){direct[i]=1;nms[i]=100} }
        val result=PrecalGuidedEvidence3250.prepare3250(w,h,direct,nms,FloatArray(w*h){90f},mask)
        val points=(4..36).map{PointF(it.toFloat(),10f)}
        val poly=EdgeMapPolylineDebug3250.Polyline3250(points,points.map{PointF(it.x+100,it.y+200)},0.0,32.0,Rect(4,10,33,1),33)
        val pose=PrecalGuidedEvidence3250.Pose3250(-9.382f,11.727f,1f,4.691f)
        val annotated=PrecalGuidedPolyline3250.annotate3250(listOf(poly),result,pose).single()
        assertEquals(poly.pointsLocal,annotated.pointsLocal)
        assertEquals(poly.pointsGlobal,annotated.pointsGlobal)
        val evidence=checkNotNull(annotated.precalEvidence3250)
        assertEquals(pose,evidence.pose3250)
        assertEquals(33,evidence.points3250.size)
        assertEquals(PrecalGuidedEvidence3250.Origin3250.DNP,evidence.points3250[0].origin3250)
        assertEquals(PrecalGuidedEvidence3250.Origin3250.RECOVERED,evidence.points3250[16].origin3250)
        assertEquals(45,evidence.points3250[16].imageScore3250)
    }

    @Test fun radialContactsRetainTheSourceSegmentEvidenceWithoutMovingHits() {
        val w=101;val h=101
        val points=mutableListOf<PointF>()
        for(x in 30..69)points+=PointF(x.toFloat(),30f)
        for(y in 30..69)points+=PointF(70f,y.toFloat())
        for(x in 70 downTo 31)points+=PointF(x.toFloat(),70f)
        for(y in 70 downTo 30)points+=PointF(30f,y.toFloat())
        val direct=ByteArray(w*h);val nms=ByteArray(w*h);val mask=ByteArray(w*h);val angles=FloatArray(w*h){90f}
        for(p in points){val i=p.y.toInt()*w+p.x.toInt();mask[i]=1;nms[i]=100;direct[i]=1;if(p.x==30f||p.x==70f)angles[i]=0f}
        for(y in 45..55){val i=y*w+70;direct[i]=0;nms[i]=45}
        val prepared=PrecalGuidedEvidence3250.prepare3250(w,h,direct,nms,angles,mask)
        val poly=EdgeMapPolylineDebug3250.Polyline3250(points,points,1600.0,160.0,Rect(30,30,41,41),points.size)
        val annotated=PrecalGuidedPolyline3250.annotate3250(listOf(poly),prepared,
            PrecalGuidedEvidence3250.Pose3250(0f,0f,0f,4f))
        fun run(polys:List<EdgeMapPolylineDebug3250.Polyline3250>)=IrisRadialHole3250.run3250(IrisRadialHole3250.Input3250(
            ctx3250=null,side3250="OD",roiW3250=w,roiH3250=h,grayRoiU83250=ByteArray(w*h),
            edgeU83250=prepared.edgeU83250,radialSourcePolys3250=polys,pupilLocal3250=PointF(50f,50f),
            pxPerMmSeed3250=4f,hboxMm3250=10f,vboxMm3250=10f,debugDump3250=false,dumpName3250="test.png"))
        val legacy=run(listOf(poly));val guided=run(annotated)
        assertEquals(legacy.rays3250.map{it.allHits3250},guided.rays3250.map{it.allHits3250})
        assertTrue(guided.multiHitContacts3250.isNotEmpty())
        assertTrue(guided.multiHitContacts3250.all{it.precalEvidence3250!=null})
        assertTrue(guided.multiHitContacts3250.any{contact->contact.precalEvidence3250?.let{
            it.a3250.origin3250==PrecalGuidedEvidence3250.Origin3250.RECOVERED ||
                it.b3250.origin3250==PrecalGuidedEvidence3250.Origin3250.RECOVERED}==true})
        assertTrue(guided.firstContacts3250.all{it.precalEvidence3250!=null})
        assertNotNull(guided.sourcePolysFull3250.single().precalEvidence3250)
        val proposals=guided.multiHitContacts3250.map{RadialHoleEvidenceAdapter3250.contact3250(it)}
        proposals.zip(guided.multiHitContacts3250).forEach{(proposal,contact)->
            assertEquals(contact.precalEvidence3250,proposal.precalEvidence3250)
            assertEquals(contact.contactLocal3250.x,proposal.x3250,0f)
            assertEquals(contact.contactLocal3250.y,proposal.y3250,0f)
            assertEquals(contact.hitRank3250,proposal.hitRank3250)
        }
        val source=RadialHoleEvidenceAdapter3250.source3250(0,guided.sourcePolysFull3250.single())
        assertNotNull(source.precalEvidence3250)
        assertEquals(guided.sourcePolysFull3250.single().pointsLocal,source.pointsLocal3250)
    }
}

