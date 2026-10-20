package com.dg.precaldnp.vision

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.max

/** PDF A4: frame box x=15..195, y=190..270 mm; its stroke is 1 mm wide. */
object PrecalWorkArea3250 {
    data class Bounds3250(val left3250: Int, val top3250: Int,
        val width3250: Int, val height3250: Int) {
        /** T * H, not a change of scale or a new homography fit. */
        fun shiftHomography3250(h3250: DoubleArray): DoubleArray {
            require(h3250.size == 9 && h3250.all { it.isFinite() })
            return h3250.copyOf().also { out3250 ->
                for (j3250 in 0..2) {
                    out3250[j3250] -= left3250 * h3250[6 + j3250]
                    out3250[3 + j3250] -= top3250 * h3250[6 + j3250]
                }
            }
        }
    }

    fun bounds3250(tlX3250: Double, tlY3250: Double, trX3250: Double,
        blY3250: Double, baseWidth3250: Int, baseHeight3250: Int): Bounds3250 {
        require(listOf(tlX3250, tlY3250, trX3250, blY3250).all { it.isFinite() })
        require(baseWidth3250 > 0 && baseHeight3250 > 0)
        val ppmX3250 = (trX3250 - tlX3250) / 150.0
        val ppmY3250 = (blY3250 - tlY3250) / 150.0
        require(ppmX3250 in 1.0..30.0 && ppmY3250 in 1.0..30.0)
        val halo3250 = 3 // Sobel radius 1 plus coherence radius 2.
        // Marker TL is at paper (30,16.805) mm. Include the printed half-stroke.
        val left3250 = min(0, floor(tlX3250 + (14.5 - 30.0) * ppmX3250).toInt() - halo3250)
        val right3250 = max(baseWidth3250, ceil(tlX3250 + (195.5 - 30.0) * ppmX3250).toInt() + halo3250)
        val bottom3250 = max(baseHeight3250, ceil(tlY3250 + (270.5 - 16.805) * ppmY3250).toInt() + halo3250)
        val width3250 = right3250 - left3250
        require(width3250.toLong() * bottom3250 in 1..12_000_000L)
        return Bounds3250(left3250, 0, width3250, bottom3250)
    }
}
