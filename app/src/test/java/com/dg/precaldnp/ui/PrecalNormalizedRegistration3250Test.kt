package com.dg.precaldnp.ui

import android.graphics.Bitmap
import android.graphics.Rect
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Fit3250
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PrecalNormalizedRegistration3250Test {
    @Test fun registeredObservedCompositionDoesNotNeedRelativeZAndKeepsBridgeOnMidline() {
        val ctx=RuntimeEnvironment.getApplication()
        val sw=600;val sh=260;val w=720;val h=340
        fun rectangle(l:Float,r:Float):List<Point3250?> = List(800) { k ->
            val t=k/200f
            when(k/200) {
                0->Point3250(l+(r-l)*t,60f)
                1->Point3250(r,60f+140f*(t-1))
                2->Point3250(r-(r-l)*(t-2),200f)
                else->Point3250(l,200f-140f*(t-3))
            }
        }
        val left=rectangle(100f,250f);val right=rectangle(330f,480f)
        val pixels=IntArray(sw*sh){android.graphics.Color.BLACK}
        val face=ByteArray(w*h)
        for(l in listOf(100..250,330..480)) {
            for(x in l)for(y in listOf(60,200))pixels[y*sw+x]=android.graphics.Color.WHITE
            for(y in 60..200)for(x in listOf(l.first,l.last))pixels[y*sw+x]=android.graphics.Color.WHITE
        }
        // Reflection around source bridge x=290 -> facial midline x=345, bridge y=150.
        for(i in pixels.indices)if(pixels[i]==android.graphics.Color.WHITE) {
            val x=345-(i%sw-290);val y=150+(i/sw-130)
            face[y*w+x]=(-1).toByte()
        }
        val bmp=Bitmap.createBitmap(pixels,sw,sh,Bitmap.Config.ARGB_8888)
        val file=File(ctx.cacheDir,"normalized-front.png")
        file.outputStream().use{bmp.compress(Bitmap.CompressFormat.PNG,100,it)}
        // Production uses a ContentResolver URI, not direct java.io.File.
        // Register a REAL file-backed source with Robolectric so this test
        // exercises exactly that production read path on Windows and Linux.
        val fixtureUri3250=android.net.Uri.parse(
            "content://precal-normalized-fixture/front-binary")
        org.robolectric.Shadows.shadowOf(ctx.contentResolver)
            .registerInputStreamSupplier(fixtureUri3250,
                java.util.function.Supplier { file.inputStream() })
        val observedUri3250=fixtureUri3250.toString()
        val prior=PrecalFrontalPrior3250(observedUri3250,sw,sh,5f,emptyList(),
            Fit3250(Point3250(175f,130f),0f,false,1f),Fit3250(Point3250(405f,130f),0f,true,1f),
            // Registration requires both actual observed Precal crosses;
            // they are not inferred from the bridge or mirrored FIL.
            crossLeft3250=Point3250(175f,130f),
            crossRight3250=Point3250(405f,130f),
            radialLeft3250=left,radialRight3250=right,fitBinaryUri3250=observedUri3250,
            referenceVersion3250="CROSS65_BILATERAL_V1",normalizedFilAxes3250=true,
            bridgeCenter3250=Point3250(290f,130f),bridgeGapMm3250=16f)
        try {
            for((odReal,oiReal) in listOf(true to true,true to false,false to true,false to false)) {
            val (seedOd,seedOi)=com.dg.precaldnp.vision.PrecalSearchReferences3250.roiSeeds3250(
                odReal,oiReal,android.graphics.PointF(190f,150f),android.graphics.PointF(515f,150f),
                352.5f,150f,android.graphics.PointF(190f,150f),android.graphics.PointF(515f,150f))
            val result=PrecalNormalizedRegistration3250.register3250(ctx,face,w,h,bmp,prior,
                Point3250(seedOd.x,seedOd.y),Point3250(seedOi.x,seedOi.y),5f,Rect(0,0,w,h),null,null,
                referenceSource=if(odReal && oiReal)"MEASURED_PUPIL_LINE" else "ROI_SEARCH_PRIOR",
                odPupilReal=odReal,oiPupilReal=oiReal,captureId="fixture",midlineXAt={345f})
            assertTrue("Perfect observed match must register without relative Z",result.available3250)
            assertEquals(5f,result.pose3250.lockedPxmm3250,.001f)
            assertEquals(0f,result.pose3250.rotationDeg3250,.001f)
            assertArrayEquals(face,result.fitMaskU83250)
            assertTrue(org.robolectric.shadows.ShadowLog.getLogsForTag("Z_RESEARCH3250").any {
                it.msg.contains("odReal=$odReal oiReal=$oiReal") && it.msg.contains("UNEXPECTED_DEPTH_MISSING")
            })
            }
        }finally{bmp.recycle()}
    }
}
