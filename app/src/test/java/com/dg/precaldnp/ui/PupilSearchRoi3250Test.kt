package com.dg.precaldnp.ui

import org.junit.Test
import kotlin.math.abs

class PupilSearchRoi3250Test {
    @Test fun nominal180By80Uses35PercentAbovePupils() {
        val r=PupilSearchRoi3250.build3250(2400,1800,837.5f,800f,1162.5f,800f)
        check(r.guess3250==5f)
        check(listOf(r.left3250,r.top3250,r.right3250,r.bottom3250)==listOf(550,660,1450,1060))
        check(r.requestedWidthPx3250==900&&r.requestedHeightPx3250==400)
        check(!r.clipped3250)
    }
    @Test fun guessHasNoLegacyFloorOrCeiling() {
        for((span,expectedW,expectedH) in listOf(130f to (360 to 160), 975f to (2700 to 1200)).map {(p,wh)->Triple(p,wh.first,wh.second)}) {
            val r=PupilSearchRoi3250.build3250(6000,4000,3000-span/2,1800f,3000+span/2,1800f)
            check(r.requestedWidthPx3250==expectedW&&r.requestedHeightPx3250==expectedH)
            check(abs(r.guess3250-span/65)<.0001)
        }
    }
    @Test fun swappingLabelsAndPupilSlopePreservesWindow() {
        val a=PupilSearchRoi3250.build3250(2400,1800,837.5f,780f,1162.5f,820f)
        val b=PupilSearchRoi3250.build3250(2400,1800,1162.5f,820f,837.5f,780f)
        check(a==b)
        check(a.top3250==660&&a.bottom3250==1060)
    }
    @Test fun imageBorderClipsWithoutTranslatingOrEnlargingWindow() {
        val r=PupilSearchRoi3250.build3250(1000,1000,50f,50f,375f,50f)
        check(listOf(r.left3250,r.top3250,r.right3250,r.bottom3250)==listOf(0,0,663,310))
        check(r.requestedWidthPx3250==900&&r.requestedHeightPx3250==400)
        check(r.clipped3250)
        val edge=PupilSearchRoi3250.build3250(1000,1000,625f,950f,950f,950f)
        check(edge.right3250==1000&&edge.bottom3250==1000)
        check(edge.left3250==337&&edge.top3250==810)
    }
    @Test fun invalidSeedsFailInsteadOfGuessingAnotherCrop() {
        fun bad(x:Float,y:Float,xx:Float,yy:Float)=runCatching {
            PupilSearchRoi3250.build3250(1000,1000,x,y,xx,yy)
        }.isFailure
        check(bad(500f,500f,500f,500f))
        check(bad(Float.NaN,500f,700f,500f))
        check(bad(-1f,500f,700f,500f))
        check(bad(300f,500f,1000f,500f))
        check(bad(300f,500f,302f,500f))
    }
}
