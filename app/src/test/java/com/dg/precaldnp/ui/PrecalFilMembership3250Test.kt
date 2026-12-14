package com.dg.precaldnp.ui

import com.dg.precaldnp.ui.PrecalPanorama003250.UV
import com.dg.precaldnp.ui.PrecalPanorama003250.XYZ
import com.dg.precaldnp.ui.PrecalFilMembership3250.Anchor
import com.dg.precaldnp.ui.PrecalFilMembership3250.Node
import org.junit.Assert.*
import org.junit.Test

class PrecalFilMembership3250Test {
    private fun node(id:String,arc:Double,x:Double,y:Double,z:Double,
        radial:Double=.2,gap:Double=.5,rays:List<Double> = List(3){gap})=
        Node(id,0,XYZ(x,y,z),Anchor(arc,radial,radial),gap,.4,UV(x,y),
            emptyList(),rays,emptyList())

    @Test fun radialOrderComesFromTheCrossNotFromX(){
        val c=PrecalFilMembership3250.Contour(listOf(floatArrayOf(0f,0f),
            floatArrayOf(40f,0f),floatArrayOf(40f,40f),floatArrayOf(0f,40f)),UV(20.0,20.0),2.0)
        assertEquals(80.0,c.length,1e-8)
        assertEquals(-1.0,requireNotNull(c.anchor(UV(2.0,20.0))).radial,1e-8)
        assertEquals(1.0,requireNotNull(c.anchor(UV(-2.0,20.0))).radial,1e-8)
        assertEquals(1.0,requireNotNull(c.anchor(UV(42.0,20.0))).radial,1e-8)
        assertNull(c.anchor(UV(20.0,20.0)))
    }

    @Test fun twoWallsAtOneFILPositionStaySeparateAcrossSeam(){
        val a=node("A",98.0,55.0,130.0,-8.0)
        val b=node("B",1.0,56.0,133.0,-8.3)
        val c=node("C",1.0,58.0,133.0,-8.0,2.0,7.0)
        val d=node("D",7.0,56.0,134.0,-8.1)
        PrecalFilMembership3250.assign(listOf(c,b,d,a),100.0,2.0)
        assertEquals("INNER",a.role)
        assertEquals(a.chain,b.chain)
        assertEquals("OUTER",c.role)
        assertNotEquals(b.chain,c.chain)
        assertNotEquals(b.chain,d.chain)
    }

    @Test fun depthCanProgressWithLittleXYAndChangingParallax(){
        val a=node("I",20.0,55.0,130.0,-8.0)
        val b=node("B",20.5,56.0,130.2,-12.0,2.0,Double.NaN,listOf(7.0,10.0,12.0))
        val c=node("C",21.0,56.5,130.5,-16.0,4.0,Double.NaN,listOf(12.0,15.0,19.0))
        val d=node("D",20.5,56.0,130.2,-12.0,2.0,Double.NaN,listOf(7.0,Double.NaN,12.0))
        PrecalFilMembership3250.assign(listOf(d,c,b,a),120.0,2.0)
        assertEquals("INNER",a.role)
        assertEquals("DEPTH_BRANCH",b.role)
        assertEquals("DEPTH_BRANCH",c.role)
        assertEquals(b.chain,c.chain)
        assertEquals("NO_STABLE_RAY",d.role)
    }

    @Test fun noDepthSupportAndNoPhysicalBarCannotSeedAChain(){
        val p=node("P",20.0,55.0,130.0,-1.5)
        val q=node("Q",22.0,56.0,132.0,-8.0).apply{role="CENTER_UNVERIFIED"}
        PrecalFilMembership3250.assign(listOf(p,q),120.0,2.0)
        assertEquals("PAPER_AMBIGUOUS",p.role)
        assertEquals("CENTER_UNVERIFIED",q.role)
        assertEquals(-1,p.chain)
        assertEquals(-1,q.chain)
    }
}
