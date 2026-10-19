package com.dg.precaldnp.model

import java.io.Serializable

/** Observed INTERNAL-side binary and measured FIL placements; diagnostic prior only. */
data class PrecalFrontalPrior3250(
    val binaryUri3250: String,
    val width3250: Int,
    val height3250: Int,
    val pxPerMm3250: Float,
    val template3250: List<Point3250>,
    val left3250: Fit3250,
    val right3250: Fit3250,
    val filScaleY3250: Float = 1f
) : Serializable {
    data class Point3250(val x3250: Float, val y3250: Float) : Serializable
    data class Fit3250(val center3250: Point3250, val angleRad3250: Float,
        val mirrored3250: Boolean, val support3250: Float) : Serializable
    companion object { const val EXTRA_3250 = "precal_frontal_prior_3250" }
}
