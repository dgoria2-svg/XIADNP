package com.dg.precaldnp.ui

import org.junit.Assert.*
import org.junit.Test

class CalibratedPupilRoi3250Test {
    @Test fun physicalCropDoesNotDependOnPupilSeparation() {
        val a=PupilSearchRoi3250.buildCalibrated3250(2000,1500,800f,600f,1200f,600f,5f)
        val b=PupilSearchRoi3250.buildCalibrated3250(2000,1500,850f,600f,1150f,600f,5f)
        assertEquals(a,b)
        assertEquals(550,a.left3250);assertEquals(1450,a.right3250)
        assertEquals(460,a.top3250);assertEquals(860,a.bottom3250)
    }
    @Test fun missingCalibrationCannotBecomeGuess() {
        assertThrows(IllegalArgumentException::class.java) {
            PupilSearchRoi3250.buildCalibrated3250(2000,1500,800f,600f,1200f,600f,Float.NaN)
        }
    }
}
