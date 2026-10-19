package com.dg.precaldnp.vision
import org.junit.Assert.*
import org.junit.Test
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
class PrecalFrontMatchTest3250 {
    @Test fun knownTranslatedOutlineIsRecovered3250() {
        val p=listOf(Point3250(-5f,-3f),Point3250(4f,-2f),Point3250(6f,2f),Point3250(-2f,5f))
        val distance=FloatArray(80*60) { i ->
            p.minOf { kotlin.math.hypot((i%80)-35-it.x3250,(i/80)-27-it.y3250) }
        }
        val fit=PrecalFrontMatch3250.match3250(distance,80,60,p,25..45,17..37,1,listOf(0f))!!
        assertEquals(35f,fit.center3250.x3250,0.01f);assertEquals(27f,fit.center3250.y3250,0.01f)
        assertEquals(1f,fit.support3250,0.01f)
    }
    @Test fun absentEvidenceDoesNotBecomeAValidPlacement3250() {
        assertNull(PrecalFrontMatch3250.match3250(FloatArray(40*40){20f},40,40,
            listOf(Point3250(-2f,-2f),Point3250(2f,2f)),10..30,10..30,2,listOf(0f)))
    }
}
