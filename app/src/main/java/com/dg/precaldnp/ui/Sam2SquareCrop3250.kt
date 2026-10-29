package com.dg.precaldnp.ui

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Source-pixel square around an eye ROI; no artificial pixels or image resize. */
internal object Sam2SquareCrop3250 {
    fun bounds(left: Int, top: Int, right: Int, bottom: Int,
               imageWidth: Int, imageHeight: Int, contextScale: Float): IntArray {
        require(imageWidth > 0 && imageHeight > 0)
        require(left >= 0 && top >= 0 && right <= imageWidth && bottom <= imageHeight && right > left && bottom > top) {
            "SAM2_SQUARE_INVALID_EYE_ROI"
        }
        require(contextScale.isFinite() && contextScale >= 1f) { "SAM2_SQUARE_INVALID_CONTEXT" }
        val side = ceil(max(right-left, bottom-top).toDouble()*contextScale).toInt()
        require(side > 16 && side <= min(imageWidth,imageHeight)) { "SAM2_SQUARE_CONTEXT_OUTSIDE_PHOTO" }
        val x = ((left.toDouble()+right-side)/2).roundToInt().coerceIn(0,imageWidth-side)
        val y = ((top.toDouble()+bottom-side)/2).roundToInt().coerceIn(0,imageHeight-side)
        require(x <= left && y <= top && x+side >= right && y+side >= bottom) { "SAM2_SQUARE_CLIPS_EYE_ROI" }
        return intArrayOf(x,y,x+side,y+side)
    }
}
