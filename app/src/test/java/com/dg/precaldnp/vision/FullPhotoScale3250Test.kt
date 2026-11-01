package com.dg.precaldnp.vision

import org.junit.Assert.*
import org.junit.Test

class FullPhotoScale3250Test {
    private fun frame(w:Int=2000,h:Int=3000,fx:Double=2400.0,fy:Double=2400.0)=
        FullPhotoScale3250.Frame3250(w,h,fx,fy,"TEST_CAPTURE",1L)

    @Test fun differentResolutionAndDistanceComposeOnce() {
        val r=FullPhotoScale3250.relate3250(frame(),300.0,
            frame(1000,1500,1200.0,1200.0),600.0)
        assertEquals(.25,r.rawPhotoRatio3250,1e-9)
        assertEquals(2.0,r.facePxmm3250,1e-9)
        // Rectified prior has 10 px/mm: a 180px segment is 18mm -> 36px in FACE.
        assertEquals(.2,r.priorToFace3250(10.0),1e-9)
        assertEquals(500.0,r.faceWidthMm3250,1e-9)
    }

    @Test fun anisotropyIsReportedWithoutStretchingTheBaseline() {
        val r=FullPhotoScale3250.relate3250(frame(),300.0,
            frame(fx=1800.0,fy=3200.0),600.0)
        assertEquals(4.0,r.facePxmm3250,1e-9)
        assertEquals(3.0,r.facePxmmX3250,1e-9)
        assertEquals(16.0/9,r.faceAxisRatio3250,1e-9)
    }

    @Test fun capturedTransformAndRotationAreIncludedOnce() {
        val f=FullPhotoScale3250.fromSensor3250(4000,3000,2000,1500,90,
            2400.0,3000.0,floatArrayOf(.5f,0f,0f,0f,.5f,0f,0f,0f,1f),"CALIBRATED",7L)
        assertEquals(1500,f.width3250);assertEquals(2000,f.height3250)
        assertEquals(1500.0,f.fx3250,1e-9);assertEquals(1200.0,f.fy3250,1e-9)
    }

    @Test fun irisDepthUsesTheSelectedFullPhoto() {
        assertEquals(240.0,FullPhotoScale3250.irisDepth3250(frame(),117.0),1e-9)
    }

    @Test fun savedPhotoCropRotationAndDecodeResizeKeepTheCorrectFocal() {
        // 4000x3000 sensor -> 2000x1500 buffer, cropped to 1800x1000,
        // rotated 90 -> 1000x1800 and decoded to 500x900.
        val k=FullPhotoScale3250.decoded3250(4000,3000,2400.0,3000.0,2000.0,1500.0,
            2000,1500,100,250,1900,1250,90,500,900)
        assertEquals(750.0,k.fx3250,1e-9);assertEquals(600.0,k.fy3250,1e-9)
        assertEquals(250.0,k.cx3250,1e-9);assertEquals(450.0,k.cy3250,1e-9)
    }

    @Test fun rejectsMissingScaleAndDefaultUnmappedTransform() {
        assertThrows(IllegalArgumentException::class.java) {
            FullPhotoScale3250.relate3250(frame(),Double.NaN,frame(),600.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FullPhotoScale3250.irisDepth3250(frame(),0.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FullPhotoScale3250.fromSensor3250(4000,3000,2000,1500,0,2400.0,2400.0,
                floatArrayOf(1f,0f,0f,0f,1f,0f,0f,0f,1f),"MISSING_TRANSFORM",7L)
        }
    }
}
