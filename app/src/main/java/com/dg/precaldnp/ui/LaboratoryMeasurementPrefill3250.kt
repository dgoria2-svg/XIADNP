package com.dg.precaldnp.ui

import com.dg.precaldnp.model.MeasurementResult

/**
 * Transfer exactly the CURRENT ResultsActivity numbers, without recomputing
 * or silently elevating an experimental value to a verified measurement.
 *
 * Unsupported / mirrored eyes remain empty. A finite exploratory result can
 * be shown for the optician to review but requires explicit confirmation
 * before exporting the laboratory order.
 */
internal object LaboratoryMeasurementPrefill3250 {
    internal data class Eye3250(
        val dnpMm3250: Double?,
        val heightMm3250: Double?,
        val needsConfirmation3250: Boolean
    )

    internal data class Prefill3250(
        val od3250: Eye3250,
        val oi3250: Eye3250
    ) {
        val hasProvisional3250: Boolean
            get() = od3250.needsConfirmation3250 || oi3250.needsConfirmation3250

        val hasMissing3250: Boolean
            get() = listOf(od3250.dnpMm3250,od3250.heightMm3250,
                oi3250.dnpMm3250,oi3250.heightMm3250).any { it==null }
    }

    fun from3250(m3250: MeasurementResult): Prefill3250 {
        fun eye3250(dnp3250: Double,height3250: Double,
                    status3250: String,source3250: String): Eye3250 {
            if(DnpMetricAuthority3250.mirrored3250(status3250,source3250))
                return Eye3250(null,null,false)
            val d3250=dnp3250.takeIf { it.isFinite() && it>0.0 }
            val h3250=height3250.takeIf { it.isFinite() && it>0.0 }
            // Status alone cannot create measurements that the pipeline
            // intentionally withheld (NaN). These remain null.
            val needs3250=(d3250!=null || h3250!=null) &&
                !DnpMetricAuthority3250.ocular3250(status3250,source3250)
            return Eye3250(d3250,h3250,needs3250)
        }
        return Prefill3250(
            eye3250(m3250.dnpOdMm,m3250.altOdMm,
                m3250.metricStatusOd3250,m3250.metricSourceOd3250),
            eye3250(m3250.dnpOiMm,m3250.altOiMm,
                m3250.metricStatusOi3250,m3250.metricSourceOi3250)
        )
    }
}
