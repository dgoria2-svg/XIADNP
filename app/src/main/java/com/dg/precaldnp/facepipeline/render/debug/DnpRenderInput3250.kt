package com.dg.precaldnp.facepipeline.render.debug

import com.dg.precaldnp.facepipeline.fit.EyeFitResult3250

data class DnpRenderInput3250(
    val odFit3250: EyeFitResult3250,
    val oiFit3250: EyeFitResult3250,
    val source3250: String,
    val reason3250: String
)
