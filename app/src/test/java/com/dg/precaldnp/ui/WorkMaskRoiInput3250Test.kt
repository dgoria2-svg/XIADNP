package com.dg.precaldnp.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.graphics.Rect
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],manifest=Config.NONE)
class WorkMaskRoiInput3250Test {
    @Test fun cropPreservesSourcePixelsAndGlobalOrigin() {
        val photo=Bitmap.createBitmap(32,24,Bitmap.Config.ARGB_8888)
        for(y in 0 until 24)for(x in 0 until 32)photo.setPixel(x,y,Color.rgb(x*7,y*9,x+y))
        val bounds=Rect(3,4,29,20)
        WorkMaskRoiInput3250.crop3250(photo,bounds).use {input->
            bounds.offset(1,1)
            check(input.boundsGlobal3250==Rect(3,4,29,20))
            check(input.rgb3250.width==26&&input.rgb3250.height==16)
            for(y in 0 until 16)for(x in 0 until 26)
                check(input.rgb3250.getPixel(x,y)==photo.getPixel(x+3,y+4))
            val local=input.local3250(PointF(8.5f,10.25f))
            check(abs(local.x-5.5f)<.0001&&abs(local.y-6.25f)<.0001)
            val global=input.global3250(local)
            check(global==PointF(8.5f,10.25f))
        }
        check(!photo.isRecycled)
        photo.recycle()
    }
    @Test fun invalidBoundsAreNotSilentlyClamped() {
        val photo=Bitmap.createBitmap(32,24,Bitmap.Config.ARGB_8888)
        check(runCatching {WorkMaskRoiInput3250.crop3250(photo,Rect(-1,0,30,24))}.isFailure)
        check(runCatching {WorkMaskRoiInput3250.crop3250(photo,Rect(0,0,33,24))}.isFailure)
        check(runCatching {WorkMaskRoiInput3250.crop3250(photo,Rect(0,0,4,4))}.isFailure)
        check(!photo.isRecycled)
        photo.recycle()
    }
    @Test fun wholePhotoCropDoesNotRecycleOriginal() {
        val photo=Bitmap.createBitmap(32,24,Bitmap.Config.ARGB_8888)
        WorkMaskRoiInput3250.crop3250(photo,Rect(0,0,32,24)).close()
        check(!photo.isRecycled)
        photo.recycle()
    }
    @Test fun cropOriginPreservesPhysicalMetricsForCommonPose() {
        val photo=Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888)
        WorkMaskRoiInput3250.crop3250(photo,Rect(31,47,301,227)).use {input->
            for(mirror in listOf(false,true))for(roll in listOf(-11f,0f,9f)) {
                val pose=WorkMaskPrecalGeometry3250.Pose3250(7f,13f,130f,80f,.43f,.37f,roll,mirror)
                val frame=WorkMaskMetricFrame3250.fromPose3250(pose,31,47,10f)
                for(source in listOf(PointF(0f,0f),PointF(120f,85f),PointF(-90f,-35f))) {
                    val global=input.global3250(pose.map(source))
                    val mm=frame.toMm3250(global)
                    check(abs(mm.x-source.x/10)<.0001&&abs(mm.y-source.y/10)<.0001)
                    val roundtrip=frame.toGlobal3250(mm)
                    check(abs(roundtrip.x-global.x)<.0001&&abs(roundtrip.y-global.y)<.0001)
                    val back=pose.inverse(input.local3250(global))
                    check(abs(back.x-source.x)<.0001&&abs(back.y-source.y)<.0001)
                }
                check(abs(frame.pxPerMmX3250-4.3)<.0001)
                check(abs(frame.pxPerMmY3250-3.7)<.0001)
            }
        }
        photo.recycle()
    }
}
