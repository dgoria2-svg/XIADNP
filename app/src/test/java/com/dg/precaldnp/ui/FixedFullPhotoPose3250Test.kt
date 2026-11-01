package com.dg.precaldnp.ui

import android.graphics.PointF
import android.graphics.Rect
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
class FixedFullPhotoPose3250Test {
    @Test fun stretchedEvidenceCannotRescaleTheAutomaticPose() {
        val samples=(0 until 2).flatMap {eye->(0 until 64).map {k->
            val angle=2*PI*k/64
            WorkMaskPrecalGeometry3250.Sample3250(PointF((50+60*eye+25*cos(angle)).toFloat(),
                (60+20*sin(angle)).toFloat()),eye*8+k/8)
        }}
        val target=samples.map {PointF(it.p.x,60+(it.p.y-60)*1.2f)}
        val w=160;val h=120
        val distances=FloatArray(w*h) {i->target.minOf {hypot(it.x-i%w,it.y-i/w)}}
        val evidence=WorkMaskRgbEvidence3250.Evidence3250(Rect(0,0,w,h),ByteArray(w*h){1},
            ByteArray(w*h),distances,FloatArray(w*h),12f,128)
        val fit=WorkMaskPrecalGeometry3250.fit3250(evidence,samples,4f,0f,
            PointF(80f,60f),PointF(80f,60f),1f,fixedScale3250=true)
        assertEquals(1f,fit.pose.sx,0f);assertEquals(1f,fit.pose.sy,0f)
        assertFalse(fit.anisotropic)
        assertTrue(fit.anisotropyProbePose3250!!.sy>1.1f)
        assertTrue(fit.anisotropicScore>fit.isotropicScore)
    }
}
