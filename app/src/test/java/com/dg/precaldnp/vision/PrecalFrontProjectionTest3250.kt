package com.dg.precaldnp.vision

import org.junit.Assert.*
import org.junit.Test
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250

class PrecalFrontProjectionTest3250 {
    @Test fun internalRightMapsToFrontalLeftWithOneMirror3250() {
        val p = PrecalFrontProjection3250.build3250(Point3250(100f,50f), Point3250(300f,50f),
            10f, Point3250(400f,200f), Point3250(500f,200f), 5f)!!
        val left = p.map3250(Point3250(100f,50f))
        val right = p.map3250(Point3250(300f,50f))
        assertEquals(500f,left.x3250,0.001f)
        assertEquals(400f,right.x3250,0.001f)
        assertEquals(200f,right.y3250,0.001f)
    }
    @Test fun guessPreservesPhysicalSpacingInsteadOfStretchingToPupils3250() {
        val p = PrecalFrontProjection3250.build3250(Point3250(0f,0f), Point3250(200f,0f),
            10f, Point3250(100f,100f), Point3250(250f,100f), 5f)!!
        val a=p.map3250(Point3250(0f,0f));val b=p.map3250(Point3250(200f,0f))
        assertEquals(100f,a.x3250-b.x3250,0.001f)
        assertEquals(175f,(a.x3250+b.x3250)/2,0.001f)
    }
    @Test fun verticalDirectionStaysDownAndInverseRoundTrips3250() {
        val p = PrecalFrontProjection3250.build3250(Point3250(20f,30f), Point3250(220f,40f),
            12f, Point3250(300f,200f), Point3250(430f,220f), 6f)!!
        val source=Point3250(67f,92f);val q=p.map3250(source);val r=p.inverse3250(q)
        assertEquals(source.x3250,r.x3250,0.001f);assertEquals(source.y3250,r.y3250,0.001f)
        assertTrue(p.map3250(Point3250(120f,70f)).y3250>p.map3250(Point3250(120f,35f)).y3250)
    }
    @Test fun invalidScaleDoesNotInventAProjection3250() {
        assertNull(PrecalFrontProjection3250.build3250(Point3250(0f,0f),Point3250(10f,0f),
            0f,Point3250(0f,0f),Point3250(10f,0f),5f))
        assertNull(PrecalFrontProjection3250.build3250(Point3250(0f,0f),Point3250(10f,0f),
            10f,Point3250(0f,0f),Point3250(10f,0f),Float.NaN))
    }
}
