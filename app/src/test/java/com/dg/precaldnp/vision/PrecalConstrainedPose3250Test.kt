package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class PrecalConstrainedPose3250Test {
    @Test fun solvesVerticalDisplacementWhileXTracksTheTiltedMidline() {
        val w=380;val h=180
        fun circle(cx:Float,cy:Float)=List<Point3250?>(800){i->
            val a=i*2*PI/800
            Point3250(cx+55f*cos(a).toFloat(),cy+55f*sin(a).toFloat())
        }
        val sourceOd=circle(110f,80f);val sourceOi=circle(270f,80f)
        val observed=ByteArray(w*h)
        for(p in circle(112f,90f)+circle(272f,90f)) {
            val q=checkNotNull(p);observed[q.y3250.roundToInt()*w+q.x3250.roundToInt()]=(-1).toByte()
        }
        val result=PrecalBinaryRadialPose3250.audit3250(observed,null,w,h,
            Point3250(110f,80f),Point3250(270f,80f),sourceOd,sourceOi,4f,
            matchHalfWidthMm3250=.3f,txForPose3250={ty,_->.2f*ty})
        assertTrue("pose=${result.pose3250} boundary=${result.boundary3250} "+
            "initial=${result.initial3250.balancedScore3250} best=${result.best3250.balancedScore3250} "+
            "od=${result.best3250.od3250.coverage3250} bottom=${result.best3250.od3250.bottomCoverage3250}",result.accepted3250)
        assertEquals(10f,result.pose3250.ty3250,1.1f)
        assertEquals(.2f*result.pose3250.ty3250,result.pose3250.tx3250,.0001f)
    }
}
