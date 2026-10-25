package com.dg.precaldnp.ui

/** A synthetic contour can locate a bridge; it never measures the reconstructed eye. */
internal object DnpMetricAuthority3250 {
    fun mirrored3250(status: String, source: String): Boolean =
        status == "MIRRORED_RESCUE" || status == "MIRRORED_BRIDGE_ONLY" || source.contains("MIRROR")

    fun ocular3250(status: String, source: String): Boolean =
        (status == "OFFICIAL_VALID" || status == "MANUAL_CONFIRMED") && !mirrored3250(status, source)

    fun bridge3250(status: String, source: String): Boolean =
        ocular3250(status, source) || mirrored3250(status, source)
}
