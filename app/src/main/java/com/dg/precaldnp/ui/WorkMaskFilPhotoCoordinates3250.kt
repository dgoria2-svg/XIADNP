package com.dg.precaldnp.ui

import android.graphics.PointF
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import kotlin.math.cos
import kotlin.math.sin

/**
 * ONE coordinate contract when an optical FIL enters the observed Precal/Face
 * bitmap coordinate system.
 *
 * FIL / OMA vertices are in metric Y-UP; Android and the Precal observed
 * mask / radial placements are bitmap Y-DOWN. Reflect the relative optical
 * Y exactly ONCE, BEFORE rotating in Precal's image-coordinate frame.
 *
 * The caller may subsequently rescale its measured BOX. This projection
 * never changes the original FIL, official Precal trace, OMA or measurements.
 */
internal object WorkMaskFilPhotoCoordinates3250 {
    const val CONTRACT3250 = "FIL_OPTICAL_Y_UP_TO_BITMAP_Y_DOWN_ONCE"

    fun project3250(
        vertex3250: PointF,
        opticalBoxCenterX3250: Float,
        opticalBoxCenterY3250: Float,
        sourcePxPerMm3250: Float,
        placement3250: PrecalFrontalPrior3250.Fit3250
    ): PointF {
        require(sourcePxPerMm3250.isFinite() && sourcePxPerMm3250 > 0f)
        require(vertex3250.x.isFinite() && vertex3250.y.isFinite())
        val x3250 = (vertex3250.x - opticalBoxCenterX3250) * sourcePxPerMm3250 *
            (if (placement3250.mirrored3250) -1f else 1f)
        // Sign reversal belongs at this boundary, NOT in pose/metric/render.
        val y3250 = -(vertex3250.y - opticalBoxCenterY3250) * sourcePxPerMm3250
        val co3250 = cos(placement3250.angleRad3250)
        val si3250 = sin(placement3250.angleRad3250)
        return PointF(
            placement3250.center3250.x3250 + co3250*x3250 - si3250*y3250,
            placement3250.center3250.y3250 + si3250*x3250 + co3250*y3250
        )
    }
}
