package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250

data class FilSeedValidation3250(
    val eyeLabel3250: DnpEyeLabel3250,
    val validated3250: Boolean,
    val rotatedFilLocal3250: List<PointF>,
    val bestThetaDeg3250: Float,
    val supportRatio3250: Float,
    val source3250: String,
    val reason3250: String
)

object FilSeedValidator3250 {
    fun fromExistingDecision3250(validation3250: FilSeedValidation3250): FilSeedValidation3250 = validation3250
}
