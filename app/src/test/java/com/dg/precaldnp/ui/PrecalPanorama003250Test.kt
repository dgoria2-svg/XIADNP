package com.dg.precaldnp.ui

import com.dg.precaldnp.ui.PrecalPanorama003250.Sample
import com.dg.precaldnp.ui.PrecalPanorama003250.XYZ
import org.junit.Assert.*
import org.junit.Test

class PrecalPanorama003250Test {
    private fun point(x:Double,y:Double,z:Double,row:Int=y.toInt())=
        Sample(XYZ(x,y,z),row,.25,.5)

    @Test fun useAxialSupportEvenWhenRadiusExceedsFive(){
        val g=listOf(point(56.0,130.0,-4.0),point(60.8,134.0,-3.0),point(61.0,138.0,-2.0))
        val p=requireNotNull(PrecalPanorama003250.section(g,135.0))
        assertEquals(-2.75,p.z,1e-6)
        assertEquals(60.85,p.x,1e-6)
    }

    @Test fun missingCoverageIsNotExtrapolated(){
        val g=listOf(point(-58.35,125.35,-2.98),point(-58.71,126.33,-2.75),point(-59.11,127.67,-2.38))
        assertNull(PrecalPanorama003250.section(g,135.35))
        assertNull(PrecalPanorama003250.section(g,127.8))
    }

    @Test fun rejectDisconnectedXAndUnsupportedGap(){
        val a=point(58.0,130.0,-3.1)
        val b=point(59.0,131.0,-3.0)
        assertNull(PrecalPanorama003250.section(listOf(a,b,point(64.0,133.0,-2.8)),132.0))
        assertNull(PrecalPanorama003250.section(listOf(a,b,point(58.0,138.0,-2.9)),134.0))
        assertNull(PrecalPanorama003250.section(listOf(a,b,b),131.0))
    }

    @Test fun independentEyesCanHaveOppositeVerticalSlopes(){
        for(sign in listOf(-1,1)){
            val a=(-3..3).map{point(sign*59.0,130.0+it,-5.0+sign*.25*it)}
            val p=requireNotNull(PrecalPanorama003250.section(a,130.5))
            assertEquals(-5.0+sign*.125,p.z,1e-6)
        }
    }

    @Test fun skipIsolatedDepthOutlierAtTarget(){
        val a=(-3..3).map{point(59.0,130.0+it,if(it==0)-14.0 else -3.0+.2*it)}
        assertEquals(-3.0,requireNotNull(PrecalPanorama003250.section(a,130.0)).z,1e-6)
    }
}
