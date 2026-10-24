package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Fit3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class PrecalNormalizedFrame3250Test {
    @Test fun normalizationIsReversibleAndRetainsPhysicalBridge() {
        val a = (4.0 * PI / 180).toFloat()
        val frame = PrecalNormalizedFrame3250.build3250(800, 400,
            Fit3250(Point3250(220f, 200f), a, false, 1f),
            Fit3250(Point3250(580f, 200f), a, true, 1f))
        val p = Point3250(315f, 151f)
        val q = frame.inverse3250(frame.map3250(p))
        assertEquals(315f, q.x3250, .001f)
        assertEquals(151f, q.y3250, .001f)
        val nasalA = Point3250(300f, 200f)
        val nasalB = Point3250(300f + 170f*cos(a), 200f + 170f*sin(a))
        val na = frame.map3250(nasalA); val nb = frame.map3250(nasalB)
        assertEquals(170f, nb.x3250-na.x3250, .001f)
        assertEquals(na.y3250, nb.y3250, .001f)
        assertEquals(0f, frame.fit3250(Fit3250(p,a,true,1f)).angleRad3250,.00001f)
    }

    @Test fun normalizationRetainsDifferentAxesWithoutIndependentEyeRotation() {
        val frame = PrecalNormalizedFrame3250.build3250(800,400,
            Fit3250(Point3250(220f,200f),.02f,false,1f),
            Fit3250(Point3250(580f,200f),.06f,true,1f))
        assertEquals(.04f,frame.rollRad3250,.0001f)
        assertEquals(-.02f,frame.fit3250(Fit3250(Point3250(220f,200f),.02f,false,1f)).angleRad3250,.0001f)
    }

    @Test fun bridgeProjectionScalesTheWholeFrontAndReflectsExactlyOnce() {
        val f=checkNotNull(PrecalBridgeProjection3250.build3250(
            Point3250(400f,200f),10f,Point3250(190f,100f),Point3250(515f,100f),
            Point3250(350f,100f),5f,1.02f))
        val right=f.map3250(Point3250(485f,200f))
        val left=f.map3250(Point3250(315f,200f))
        assertEquals(306.65f,right.x3250,.001f)
        assertEquals(393.35f,left.x3250,.001f)
        assertEquals(86.7f,left.x3250-right.x3250,.001f)
        assertEquals(350f,f.map3250(Point3250(400f,200f)).x3250,.001f)
    }

    @Test fun binaryNormalizationDoesNotFillAnUnobservedHole() {
        val frame=PrecalNormalizedFrame3250.build3250(9,7,
            Fit3250(Point3250(2f,3f),0f,false,1f),Fit3250(Point3250(6f,3f),0f,true,1f))
        val binary=ByteArray(63);binary[3*9+2]=(-1).toByte();binary[3*9+6]=(-1).toByte()
        assertArrayEquals(binary,frame.binary3250(binary))
    }
}
