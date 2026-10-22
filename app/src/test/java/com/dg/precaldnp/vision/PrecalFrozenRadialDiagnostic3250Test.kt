package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import org.junit.Assert.*
import org.junit.Test

class PrecalFrozenRadialDiagnostic3250Test {
    @Test fun diagnosticCannotMutateFrozenFitOrInput() {
        val w=120; val h=100
        val face=ByteArray(w*h)
        val source=List<Point3250?>(800) { i ->
            val a=i*2.0*Math.PI/800.0
            Point3250((60+18*kotlin.math.cos(a)).toFloat(),
                (50+18*kotlin.math.sin(a)).toFloat())
        }
        val profile=PrecalBinaryRadialPose3250.EyeProfile3250(
            0f,0f,0f,0,0,0,Float.NaN,
            FloatArray(800){Float.NaN},FloatArray(800){Float.NaN},BooleanArray(800))
        val probe=PrecalBinaryRadialPose3250.Probe3250(profile,profile,0f)
        val frozen=PrecalBinaryRadialPose3250.Result3250(
            probe,probe,PrecalBinaryRadialPose3250.Pose3250(0f,4f,.75f),
            5,false,false,0,0
        )
        val before=face.clone()
        val poseBefore=frozen.pose3250.copy()
        val diagnosis=PrecalBinaryRadialPose3250.diagnoseFrozen3250(
            face,null,w,h,Point3250(50f,50f),Point3250(70f,50f),
            source,source,4f,frozen)
        assertEquals(3200,diagnosis.rows3250.size)
        assertEquals(3201,diagnosis.csv3250.lineSequence().count { it.isNotEmpty() })
        assertArrayEquals(before,face)
        assertEquals(poseBefore,frozen.pose3250)
        assertSame(probe,frozen.best3250)
        assertEquals(4,diagnosis.rows3250.groupBy { it.eye3250 to it.stage3250 }.size)
        assertTrue(diagnosis.summary3250.contains("BEST_SCORE"))
    }
}
