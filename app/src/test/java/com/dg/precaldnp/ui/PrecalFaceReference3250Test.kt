package com.dg.precaldnp.ui

import com.dg.precaldnp.model.PrecalFrontalPrior3250 as Prior
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250 as P
import org.junit.Assert.*
import org.junit.Test

class PrecalFaceReference3250Test {
    private val fit=Prior.Fit3250(P(40f,50f),0f,false,1f)
    private val pair=Prior.Frame00Bridge3250(17.608393f,Float.NaN,Float.NaN,Float.NaN,14)
    private val input=Prior("test",549,244,3.05f,emptyList(),fit,fit,
        radialLeft3250=List(90){P(210f+it%10,50f+it)},
        radialRight3250=List(90){P(274f+it%10,51f+it)},
        normalizedFilAxes3250=true,frame00Bridge3250=pair)

    @Test fun pairWithUnknownWallsStillSupportsFace(){
        assertTrue(input.bridgeGapMm3250.isNaN())
        val pose=PrecalFaceReference3250.forMatch(input)
        assertEquals(55f/3.05f,pose.bridgeGapMm3250,.0001f)
        assertEquals(246.5f,pose.bridgeCenter3250!!.x3250,0f)
        assertSame(input.frame00Bridge3250,pose.frame00Bridge3250)
        val labels=PrecalBridgeOutput3250.fromFrame003250(pose.frame00Bridge3250!!)!!
        assertEquals(18,labels.bridgeSizeMm)
        assertEquals(16.408393,labels.dblMm!!,.00001)
        assertTrue(input.bridgeGapMm3250.isNaN())
    }
    @Test fun measuredWallsDoNotReplaceThePoseAnchor(){
        val walls=pair.copy(leftWallMm=.8f,rightWallMm=1.4f,freeMm=pair.openingMm-2.2f)
        val pose=PrecalFaceReference3250.forMatch(input.copy(frame00Bridge3250=walls,bridgeGapMm3250=walls.openingMm))
        assertEquals(55f/3.05f,pose.bridgeGapMm3250,.0001f)
        assertEquals(16.608393,PrecalBridgeOutput3250.fromFrame003250(walls)!!.dblMm!!,.00001)
    }
    @Test fun noRadialEvidenceNoPose(){
        for(bad in listOf(input.copy(radialLeft3250=input.radialLeft3250.take(79)),
            input.copy(radialRight3250=emptyList()),input.copy(normalizedFilAxes3250=false),
            input.copy(frame00Bridge3250=pair.copy(support=0)))) {
            assertTrue(runCatching{PrecalFaceReference3250.forMatch(bad)}.isFailure)
        }
    }
    @Test fun preserveLegacyInputs(){
        val old=input.copy(frame00Bridge3250=null,bridgeGapMm3250=18f)
        assertSame(old,PrecalFaceReference3250.forMatch(old))
    }
}
