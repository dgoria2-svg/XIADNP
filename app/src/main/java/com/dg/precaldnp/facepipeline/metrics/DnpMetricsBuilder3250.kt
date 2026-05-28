package com.dg.precaldnp.facepipeline.metrics

import com.dg.precaldnp.facepipeline.fit.EyeFitResult3250

object DnpMetricsBuilder3250 {
    fun stateFromFit3250(fit3250: EyeFitResult3250): DnpMetricState3250 =
        DnpMetricState3250(
            fitState3250 = fit3250.state3250,
            official3250 = fit3250.metricAllowed3250 &&
                !fit3250.source3250.contains("iris_radial", ignoreCase = true),
            source3250 = fit3250.source3250,
            reason3250 = fit3250.reason3250
        )
}
