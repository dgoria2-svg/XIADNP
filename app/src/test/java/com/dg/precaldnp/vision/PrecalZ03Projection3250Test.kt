package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lock the separate eye anchors and common GUESS * Z scale. */
class PrecalZ03Projection3250Test {
    private val sourceLeft = Point3250(100f, 100f)
    private val sourceRight = Point3250(750f, 100f)
    private val pupilOi = Point3250(175f, 150f)
    private val pupilOd = Point3250(500f, 150f)
    private fun projection(z:Float) = checkNotNull(PrecalZ03Projection3250.build3250(
        sourceLeft,sourceRight,10f,pupilOd,pupilOi,0,0,5f,z))

    @Test fun projectsObservedInnerRimAtGuessTimesZWithoutRescaling65mmCrosses() {
        val p=projection(1.025f)
        val oi=p.map3250(sourceLeft,false)
        val od=p.map3250(sourceRight,true)
        assertEquals(175f,oi.x3250,1e-3f)
        assertEquals(500f,od.x3250,1e-3f)
        assertEquals(325f,od.x3250-oi.x3250,1e-3f)
        assertEquals(5.125f,p.rimPxPerMm3250,1e-5f)
        val edgeOi=p.map3250(Point3250(200f,100f),false)
        assertEquals(175f+100f*.5f*1.025f,edgeOi.x3250,1e-3f)
        val edgeOd=p.map3250(Point3250(650f,100f),true)
        assertEquals(500f-100f*.5f*1.025f,edgeOd.x3250,1e-3f)
    }

    @Test fun oneRigidPoseMovesBothEyesAndCompleteMaskWithSameTransform() {
        val p=projection(1.03f)
        val pose=PrecalBinaryRadialPose3250.Pose3250(3f,-5f,0f)
        val oi=p.map3250(sourceLeft,false,pose)
        val od=p.map3250(sourceRight,true,pose)
        assertEquals(178f,oi.x3250,1e-3f)
        assertEquals(503f,od.x3250,1e-3f)
        assertEquals(145f,oi.y3250,1e-3f)
        assertEquals(145f,od.y3250,1e-3f)
        val sourceW=800
        val sourceH=240
        val pixels=IntArray(sourceW*sourceH)
        pixels[100*sourceW+200]=-1
        pixels[100*sourceW+650]=-1
        val raster=p.projectSourceMask3250(
            pixels,sourceW,sourceH,700,300,pose)
        val projectedLeft=p.map3250(Point3250(200f,100f),false,pose)
        val projectedRight=p.map3250(Point3250(650f,100f),true,pose)
        fun occupied(q:Point3250):Boolean {
            val x=kotlin.math.round(q.x3250).toInt()
            val y=kotlin.math.round(q.y3250).toInt()
            return raster[y*700+x].toInt()!=0
        }
        assertTrue(occupied(projectedLeft))
        assertTrue(occupied(projectedRight))
        assertEquals(2,raster.count{it.toInt()!=0})
    }

    @Test fun filAnisotropyChangesOnlySourceLocalYBeforeSharedRoll() {
        val isotropic=projection(1.024f)
        val fil=checkNotNull(PrecalZ03Projection3250.build3250(
            sourceLeft,sourceRight,10f,pupilOd,pupilOi,0,0,5f,1.024f,.989023f))
        assertEquals(5f*1.024f,fil.rimPxPerMm3250,1e-5f)
        assertEquals(5f*1.024f*.989023f,fil.rimPxPerMmY3250,1e-5f)
        for ((cross,right) in listOf(sourceLeft to false,sourceRight to true)) {
            val anchor=fil.map3250(cross,right)
            val oldAnchor=isotropic.map3250(cross,right)
            assertEquals(oldAnchor.x3250,anchor.x3250,1e-4f)
            assertEquals(oldAnchor.y3250,anchor.y3250,1e-4f)
            // X extent stays the same: FIL compensation is NOT another Z.
            val xPoint=Point3250(cross.x3250+90f,cross.y3250)
            assertEquals(isotropic.map3250(xPoint,right).x3250,
                fil.map3250(xPoint,right).x3250,1e-4f)
            assertEquals(isotropic.map3250(xPoint,right).y3250,
                fil.map3250(xPoint,right).y3250,1e-4f)
            // Source-local vertical vector shrinks by FIL factor.
            val yPoint=Point3250(cross.x3250,cross.y3250+100f)
            val a=isotropic.map3250(yPoint,right)
            val b=fil.map3250(yPoint,right)
            assertEquals((a.x3250-oldAnchor.x3250)*.989023f,
                b.x3250-anchor.x3250,1e-3f)
            assertEquals((a.y3250-oldAnchor.y3250)*.989023f,
                b.y3250-anchor.y3250,1e-3f)
        }
    }

    @Test fun filAnisotropyCannotApplyInvalidScale() {
        assertTrue(PrecalZ03Projection3250.build3250(sourceLeft,sourceRight,
            10f,pupilOd,pupilOi,0,0,5f,1.024f,.2f)==null)
        assertTrue(PrecalZ03Projection3250.build3250(sourceLeft,sourceRight,
            10f,pupilOd,pupilOi,0,0,5f,1.024f,Float.NaN)==null)
    }

    @Test fun invalidZIsNotSilentlyUsedForProjection() {
        assertTrue(PrecalZ03Projection3250.build3250(sourceLeft,sourceRight,
            10f,pupilOd,pupilOi,0,0,5f,1.21f)==null)
        assertTrue(PrecalZ03Projection3250.build3250(sourceLeft,sourceRight,
            10f,pupilOd,pupilOi,0,0,5f,Float.NaN)==null)
    }
}
