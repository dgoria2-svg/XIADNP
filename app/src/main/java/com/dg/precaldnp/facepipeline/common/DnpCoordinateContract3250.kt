package com.dg.precaldnp.facepipeline.common

import android.graphics.RectF

data class DnpCoordinateContract3250(
    val space3250: String,
    val roiGlobal3250: RectF? = null,
    val width3250: Int,
    val height3250: Int,
    val source3250: String,
    val reason3250: String = "ok"
) {
    init {
        require(width3250 >= 0) { "width must be non-negative" }
        require(height3250 >= 0) { "height must be non-negative" }
    }
}
