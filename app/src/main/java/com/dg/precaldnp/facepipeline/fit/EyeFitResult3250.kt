package com.dg.precaldnp.facepipeline.fit

import android.graphics.PointF
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.facepipeline.common.DnpFitState3250
import com.dg.precaldnp.vision.PolyArcFilFit3250

data class EyeFitResult3250(
    val eyeLabel3250: DnpEyeLabel3250,
    val state3250: DnpFitState3250,
    val result3250: PolyArcFilFit3250.Result3250,
    val finalFit3250: PolyArcFilFit3250.FinalFilFit3250?,
    val drawableLocal3250: List<PointF>,
    val metricGlobal3250: List<PointF>?,
    val metricAllowed3250: Boolean,
    val pxPerMm3250: Float?,
    val source3250: String,
    val reason3250: String
)
