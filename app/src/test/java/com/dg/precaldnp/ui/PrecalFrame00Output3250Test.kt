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

    @Test fun missingOrInconsistentWallCannotCreateDbl(){
        for(m in listOf(observed.copy(leftWallMm=Float.NaN),
            observed.copy(rightWallMm=.2f),observed.copy(freeMm=10f))){
            val v=requireNotNull(PrecalBridgeOutput3250.fromFrame003250(m))
            assertEquals(15,v.bridgeSizeMm)
            assertNull(v.dblMm)
        }
        assertNull(PrecalBridgeOutput3250.fromFrame003250(observed.copy(support=0)))
        assertNull(PrecalBridgeOutput3250.fromFrame003250(observed.copy(openingMm=Float.NaN)))
    }
}
