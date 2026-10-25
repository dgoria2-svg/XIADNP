package com.dg.precaldnp.vision

import android.graphics.PointF
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
class PrecalSearchReferences3250Test {
    private val od=PointF(120f,180f);private val oi=PointF(500f,185f)
    private fun refs(a:Boolean,b:Boolean,prior:Boolean=true)=PrecalSearchReferences3250.build3250(
        prior,a,b,od,oi,od,oi,PointF(110f,170f),PointF(510f,170f))
    @Test fun binocularKeepsMeasuredLine(){val r=refs(true,true)!!;assertSame(od,r.od3250);assertSame(oi,r.oi3250);assertEquals("MEASURED_PUPIL_LINE",r.source3250)}
    @Test fun monocularCanSearchWithoutAuthorizingOtherPupil(){val r=refs(true,false)!!;assertTrue(r.odPupilReal3250);assertFalse(r.oiPupilReal3250);assertEquals("MONOCULAR_ROI_SEARCH_PRIOR",r.source3250)}
    @Test fun noPupilsUseSeparateSearchCenters(){val r=refs(false,false)!!;assertEquals(110f,r.od3250.x,0f);assertEquals(510f,r.oi3250.x,0f);assertFalse(r.odPupilReal3250);assertFalse(r.oiPupilReal3250)}
    @Test fun absentPrecalDoesNotInventPrior(){assertNull(refs(true,true,false))}
    @Test fun realProducerWithoutPupilsDoesNotCollapseBothRoiSeeds(){
        val (a,b)=PrecalSearchReferences3250.roiSeeds3250(false,false,od,oi,300f,180f,od,oi)
        assertSame(od,a);assertSame(oi,b);assertNotEquals(a,b)
    }
    @Test fun monocularKeepsExistingMirroredSearchSeed(){
        val(a,b)=PrecalSearchReferences3250.roiSeeds3250(true,false,od,oi,300f,180f,od,oi)
        assertSame(od,a);assertEquals(480f,b.x,0f);assertEquals(180f,b.y,0f)
    }
}
