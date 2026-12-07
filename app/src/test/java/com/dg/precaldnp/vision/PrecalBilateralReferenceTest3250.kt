package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class PrecalBilateralReferenceTest3250 {
    @Test fun crossReferenceScalePreserves65mmAtFixedCorrectedGuessWithoutSnappingPupils() {
        val left=Point3250(10f,40f);val right=Point3250(140f,40f)
        val sourceScale=PrecalBilateralReference3250.referenceScale3250(left,right)
        val tr=PrecalFrontProjection3250.build3250(left,right,sourceScale,Point3250(100f,70f),Point3250(425f,70f),4f)!!
        val a=tr.map3250(left);val b=tr.map3250(right)
        assertEquals(260f,hypot(a.x3250-b.x3250,a.y3250-b.y3250),.001f)
        assertEquals(262.5f,(a.x3250+b.x3250)/2,.001f)
        assertEquals(70f,(a.y3250+b.y3250)/2,.001f)
    }
    @Test fun tracingSelectionRetainsInnerAndOuterEdgesAtOriginal4mm() {
        val w=180;val h=100;val raw=ByteArray(w*h)
        val a=Point3250(50f,50f);val b=Point3250(120f,50f)
        fun rays(c:Point3250)=List(800){j->val t=j*2*PI/800
            PrecalBilateralReference3250.Ray3250(j,emptyList(),Point3250((c.x3250+25*cos(t)).toFloat(),(c.y3250+20*sin(t)).toFloat()))}
        raw[50*w+25]=(-1).toByte();raw[50*w+28]=(-1).toByte()
        val front=PrecalBilateralReference3250.front3250(raw,w,h,a,b,rays(a),rays(b),2f)
        assertTrue(front[50*w+25].toInt()!=0)
        assertTrue("Original tracing mask retains both physical walls",front[50*w+28].toInt()!=0)
    }
    @Test fun videoXMarginRecoversOnlyObservedTemporalEvidenceWithoutChangingStillMask() {
        val w=180;val h=100;val ppm=2f
        val raw=ByteArray(w*h)
        val l=Point3250(50f,50f);val r=Point3250(120f,50f)
        fun rays(c:Point3250)=List(800){j->val t=j*2*PI/800
            PrecalBilateralReference3250.Ray3250(j,emptyList(),
                Point3250((c.x3250+25*cos(t)).toFloat(),(c.y3250+20*sin(t)).toFloat()))}
        for(x in listOf(16,17,19,21,25,145,149,151,153,154))
            raw[50*w+x]=(-1).toByte()
        raw[32*w+85]=(-1).toByte()
        raw[75*w+50]=(-1).toByte()
        val before=raw.copyOf()
        val still=PrecalBilateralReference3250.front3250(raw,w,h,l,r,rays(l),rays(r),ppm)
        val video=PrecalBilateralReference3250.front3250(raw,w,h,l,r,rays(l),rays(r),ppm,
            xMarginMm3250=PrecalBilateralReference3250.VIDEO_X_MARGIN_MM3250)
        for(x in listOf(17,19,151,153)){
            assertEquals(0,still[50*w+x].toInt())
            assertEquals(255,video[50*w+x].toInt() and 255)
        }
        for(x in listOf(16,154))assertEquals(0,video[50*w+x].toInt())
        assertEquals(0,video[75*w+50].toInt())
        assertEquals(still[32*w+85],video[32*w+85])
        assertTrue(still.indices.all{still[it].toInt()==0||video[it]==still[it]})
        assertTrue(video.indices.all{video[it].toInt()==0||video[it]==raw[it]})
        assertArrayEquals(before,raw)
    }
    @Test fun tracingSelectionRestoresOriginalBridgeAndBothRims() {
        val w=160;val h=100;val raw=ByteArray(w*h)
        val a=Point3250(45f,50f);val b=Point3250(110f,50f)
        fun rays(c:Point3250)=List(800) { j -> val t=j*2*PI/800
            PrecalBilateralReference3250.Ray3250(j,emptyList(),Point3250((c.x3250+25*cos(t)).toFloat(),(c.y3250+20*sin(t)).toFloat())) }
        raw[50*w+20]=(-1).toByte();raw[50*w+135]=(-1).toByte();raw[32*w+78]=(-1).toByte()
        raw[50*w+45]=(-1).toByte();raw[95*w+5]=(-1).toByte()
        val front=PrecalBilateralReference3250.front3250(raw,w,h,a,b,rays(a),rays(b),2f)
        assertTrue(front[50*w+20].toInt()!=0);assertTrue(front[50*w+135].toInt()!=0)
        assertTrue("Tracing mask preserves the original bridge zone",front[32*w+78].toInt()!=0)
        assertEquals(0,front[50*w+45].toInt());assertEquals(0,front[95*w+5].toInt())
        assertTrue(front.indices.all{front[it].toInt()==0||raw[it].toInt()!=0})
    }
    @Test fun fitBandIsPointThreeMmPerSideInPrecalPixelCoordinates() {
        val w=650;val h=350;val raw=ByteArray(w*h)
        val left=Point3250(210f,175f);val right=Point3250(430f,175f)
        val ppm=10f // 0.3mm = 3px at this source scale
        fun rays(c:Point3250)=List(800) { j ->
            val angle=j*2*PI/800
            PrecalBilateralReference3250.Ray3250(
                j, emptyList(),
                Point3250((c.x3250+70*cos(angle)).toFloat(),
                    (c.y3250+50*sin(angle)).toFloat())
            )
        }
        // Leftmost observed ring edge: x=140; +/-3px must pass, +/-4px must not.
        raw[175*w+140]=(-1).toByte()
        raw[175*w+143]=(-1).toByte()
        raw[175*w+144]=(-1).toByte()
        // Top of both rings retained, even though a single rim is relatively thin.
        raw[125*w+210]=(-1).toByte()
        raw[125*w+430]=(-1).toByte()
        // The old unconditional central bridge zone would admit this unrelated speckle.
        raw[100*w+320]=(-1).toByte()
        val saved=raw.copyOf()
        val front=PrecalBilateralReference3250.front3250(
            raw,w,h,left,right,rays(left),rays(right),ppm,
            halfWidthMm3250=PrecalBilateralReference3250.POSE_FIT_RADIAL_HALF_WIDTH_MM3250,
            unrestrictedBridge3250=false)
        val projected=PrecalBilateralReference3250.front3250(
            raw,w,h,left,right,rays(left),rays(right),ppm)
        assertEquals(0.3f,PrecalBilateralReference3250.POSE_FIT_RADIAL_HALF_WIDTH_MM3250,0f)
        assertEquals(255,front[175*w+140].toInt() and 255)
        assertEquals(255,front[175*w+143].toInt() and 255)
        assertEquals(0,front[175*w+144].toInt() and 255)
        assertEquals(255,front[125*w+210].toInt() and 255)
        assertEquals(255,front[125*w+430].toInt() and 255)
        assertEquals(0,front[100*w+320].toInt() and 255)
        assertEquals(255,projected[175*w+144].toInt() and 255)
        assertEquals(255,projected[100*w+320].toInt() and 255)
        assertTrue("Pose mask cannot add pixels not in tracing source",
            front.indices.all { front[it].toInt()==0 || projected[it].toInt()!=0 })
        assertArrayEquals("Source binary must stay untouched",saved,raw)
    }

    @Test fun knownCrossVetoDoesNotEraseUnrelatedRimOrMutateRawBinary() {
        val w=160;val h=100;val raw=ByteArray(w*h)
        for(x in 13..27)raw[50*w+x]=(-1).toByte()
        for(y in 43..57)raw[y*w+20]=(-1).toByte()
        raw[50*w+60]=(-1).toByte()
        val refs=listOf(Point3250(20f,50f),Point3250(85f,50f))
        val out=PrecalBilateralReference3250.veto3250(raw,ByteArray(w*h),w,h,refs,1f)
        assertEquals(255,raw[50*w+20].toInt() and 255)
        assertEquals(0,out.binary3250[50*w+20].toInt())
        assertTrue(out.excluded3250[50*w+20].toInt()!=0)
        assertEquals(255,out.binary3250[50*w+60].toInt() and 255)
        assertEquals(0,out.excluded3250[50*w+60].toInt())
    }

    @Test fun radialKeepsLaterCandidateAndMissingRaysWithoutInventingPixels() {
        val w=100;val h=100;val raw=ByteArray(w*h)
        val guide=listOf(Point3250(20f,20f),Point3250(80f,20f),Point3250(80f,80f),Point3250(20f,80f))
        for(y in 20..80) {raw[y*w+80]=(-1).toByte();raw[y*w+20]=(-1).toByte()}
        for(x in 20..80) {raw[20*w+x]=(-1).toByte();raw[80*w+x]=(-1).toByte()}
        for(y in 40..60)raw[y*w+65]=(-1).toByte() // inner dirt before the real right wall
        val excluded=ByteArray(w*h)
        for(x in 45..55) {raw[20*w+x]=0;excluded[20*w+x]=(-1).toByte()}
        val rays=PrecalBilateralReference3250.radial3250(raw,excluded,w,h,Point3250(50f,50f),guide,3f)
        assertEquals(800,rays.size)
        assertTrue(rays[0].candidates3250.any { it.x3250==65f })
        assertEquals(80f,rays[0].selected3250!!.x3250,0f)
        assertNull(rays[600].selected3250)
        for(r in rays)r.selected3250?.let {p ->
            assertTrue(raw[p.y3250.toInt()*w+p.x3250.toInt()].toInt()!=0)
            assertEquals(0,excluded[p.y3250.toInt()*w+p.x3250.toInt()].toInt())
        }
    }
}
