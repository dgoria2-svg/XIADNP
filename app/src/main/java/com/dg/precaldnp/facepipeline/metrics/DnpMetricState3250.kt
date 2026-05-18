package com.dg.precaldnp.facepipeline.metrics

import com.dg.precaldnp.facepipeline.common.DnpFitState3250

data class DnpMetricState3250(
    val fitState3250: DnpFitState3250,
    val official3250: Boolean,
    val source3250: String,
    val reason3250: String
)
