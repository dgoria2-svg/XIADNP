package com.dg.precaldnp.ui

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.Rect
import java.io.Closeable

/** One original-resolution RGB crop, created before comparison processing.
 * Its global origin is retained only for coordinate conversion and Results. */
internal class WorkMaskRoiInput3250 private constructor(
    private val bounds3250:Rect,
    val rgb3250:Bitmap,
    private val ownsRgb3250:Boolean
):Closeable {
    val boundsGlobal3250:Rect get()=Rect(bounds3250)
    fun local3250(global:PointF)=PointF(global.x-bounds3250.left,global.y-bounds3250.top)
    fun global3250(local:PointF)=PointF(local.x+bounds3250.left,local.y+bounds3250.top)
    override fun close() {
        if(ownsRgb3250&&!rgb3250.isRecycled)rgb3250.recycle()
    }
    companion object {
        fun crop3250(photo:Bitmap,globalRect:Rect):WorkMaskRoiInput3250 {
            val r=Rect(globalRect)
            require(!photo.isRecycled&&r.left>=0&&r.top>=0&&
                r.right<=photo.width&&r.bottom<=photo.height&&r.width()>8&&r.height()>8) {
                "WORKMATCH_INVALID_BILATERAL_ROI"
            }
            val rgb=Bitmap.createBitmap(photo,r.left,r.top,r.width(),r.height())
            check(rgb.width==r.width()&&rgb.height==r.height()) {"WORKMATCH_ROI_PIXEL_GRID_CHANGED"}
            return WorkMaskRoiInput3250(r,rgb,rgb!==photo)
        }
    }
}
