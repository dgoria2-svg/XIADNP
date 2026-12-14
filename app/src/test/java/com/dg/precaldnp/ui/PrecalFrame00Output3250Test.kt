package com.dg.precaldnp.ui

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Frame00Bridge3250
import org.junit.Assert.*
import org.junit.Test

class PrecalFrame00Output3250Test {
    private val observed=Frame00Bridge3250(14.841864f,12.934737f,.9259311f,.9811956f,19)

    @Test fun nominalAndDblUseTheSameUnroundedObservation(){
        val v=requireNotNull(PrecalBridgeOutput3250.fromFrame003250(observed))
        assertEquals(15,v.bridgeSizeMm)
        assertEquals(13.88830,requireNotNull(v.dblMm),.00001)
    }

    @Test fun nominalRoundsToNearestIntegerOnly(){
        for((width,expected) in listOf(14.49f to 14,14.50f to 15,15.01f to 15)){
            val m=Frame00Bridge3250(width,width-2,1f,1f,10)
            val v=requireNotNull(PrecalBridgeOutput3250.fromFrame003250(m))
            assertEquals(expected,v.bridgeSizeMm)
            assertEquals(width.toDouble()-1,requireNotNull(v.dblMm),.00001)
        }
    }

    @Test fun correctionIsCappedOnEachSideIndependently(){
        val v=requireNotNull(PrecalBridgeOutput3250.fromFrame003250(
            Frame00Bridge3250(16.2f,13.4f,2f,.8f,14)))
        assertEquals(15.2,requireNotNull(v.dblMm),.00001)
    }

    @Test fun unknownWallsUseDefaultInsertionsOnUnrounded00(){
        val m=Frame00Bridge3250(17.803804f,Float.NaN,Float.NaN,Float.NaN,15)
        val v=requireNotNull(PrecalBridgeOutput3250.fromFrame003250(m))
        assertEquals(18,v.bridgeSizeMm)
        assertEquals(16.603804,requireNotNull(v.dblMm),.00001)
        assertEquals("NASAL_INSERTION_BOTH_DEFAULT_0_6",v.status)
        assertEquals(.6,requireNotNull(v.leftCorrectionMm),.000001)
        assertEquals(.6,requireNotNull(v.rightCorrectionMm),.000001)
        assertNull(PrecalBridgeOutput3250.fromFrame003250(m.copy(openingMm=1f))?.dblMm)
    }

    @Test fun eachSideDefaultsIndependentlyWithoutMirroring(){
        val m=Frame00Bridge3250(14.84f,Float.NaN,.8f,Float.NaN,12)
        val a=requireNotNull(PrecalBridgeOutput3250.fromFrame003250(m))
        val b=requireNotNull(PrecalBridgeOutput3250.fromFrame003250(
            m.copy(leftWallMm=Float.NaN,rightWallMm=1f)))
        assertEquals(13.84,requireNotNull(a.dblMm),.00001)
        assertEquals(13.74,requireNotNull(b.dblMm),.00001)
        assertEquals("NASAL_INSERTION_LEFT_MEASURED_RIGHT_DEFAULT_0_6",a.status)
        assertEquals("NASAL_INSERTION_LEFT_DEFAULT_0_6_RIGHT_MEASURED",b.status)
    }

    @Test fun inconsistentMeasurementsCannotCreateDbl(){
        for(m in listOf(observed.copy(rightWallMm=.2f),observed.copy(freeMm=10f))){
            val v=requireNotNull(PrecalBridgeOutput3250.fromFrame003250(m))
            assertEquals(15,v.bridgeSizeMm)
            assertNull(v.dblMm)
        }
        assertNull(PrecalBridgeOutput3250.fromFrame003250(observed.copy(support=0)))
        assertNull(PrecalBridgeOutput3250.fromFrame003250(observed.copy(openingMm=Float.NaN)))
    }
}
