package com.dg.precaldnp.vision

import org.junit.Assert.*
import org.junit.Test

class PrecalFrame00Bridge3250Test {
    private val w=180
    private val h=80
    private fun capture(left:IntRange,right:IntRange,extra:Boolean=false):ByteArray{
        val gray=ByteArray(w*h){180.toByte()}
        for(y in 0 until h) {
            if(y in left)for(x in 64..67)gray[y*w+x]=20
            if(y in right)for(x in 112..117)gray[y*w+x]=20
            if(extra)for(x in 76..80)gray[y*w+x]=20
        }
        return gray
    }

    private fun measure(a:ByteArray)=PrecalFrame00Bridge3250.measure(a,w,h,4f,65f,114f)

    @Test fun openingAndBothWallsComeFromOneObservedRow(){
        val m=requireNotNull(measure(capture(20..40,28..52)))
        assertTrue(m.row.y in 28..40)
        assertEquals(13,m.support)
        assertEquals(13.5f,m.openingMm,.001f)
        assertEquals(11f,m.freeMm,.001f)
        assertEquals(1f,m.leftMm,.001f)
        assertEquals(1.5f,m.rightMm,.001f)
        assertEquals(m.openingMm,m.leftMm+m.freeMm+m.rightMm,.001f)
    }
    @Test fun disjointWallsCannotProduceADiagonalBridge(){
        assertNull(measure(capture(10..30,31..50)))
    }
    @Test fun rejectMonocularBlankAndIsolatedRows(){
        assertNull(measure(capture(0..50,IntRange.EMPTY)))
        assertNull(measure(ByteArray(w*h)))
        assertNull(measure(capture(20..21,20..21)))
    }
    @Test fun secondDarkObjectInTheGapInvalidatesWall(){
        assertNull(measure(capture(10..50,10..50,true)))
    }

    @Test fun shortReflectionCanSupportSizeWithoutInventingThickness(){
        val data=capture(20..40,20..40)
        for(y in 20..40){
            for(x in 69..73)data[y*w+x]=35
            for(x in 106..110)data[y*w+x]=35
        }
        val m=requireNotNull(measure(data))
        assertEquals(13.5f,m.openingMm,.001f)
        assertFalse(m.wallsVerified)
        assertTrue(m.leftMm.isNaN() && m.rightMm.isNaN())
    }

    @Test fun interruptedSupportDoesNotBridgeAcrossAnEmptyRow(){
        val data=capture(20..32,20..32)
        for(y in 20..32)data[y*w+69]=35
        for(x in 0 until w)data[26*w+x]=180.toByte()
        assertNull(measure(data))
    }

    @Test fun oneBrokenWallDoesNotEraseTheOtherOrCreateAFaceAnchor(){
        val data=capture(20..40,20..40)
        for(y in 20..40)for(x in 106..110)data[y*w+x]=35
        val m=requireNotNull(measure(data))
        assertFalse(m.wallsVerified)
        assertEquals(1f,m.leftMm,.001f)
        assertTrue(m.rightMm.isNaN())
        assertTrue(m.freeMm.isNaN())
    }
}
