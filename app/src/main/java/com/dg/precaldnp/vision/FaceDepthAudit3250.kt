package com.dg.precaldnp.vision

/**
 * Diagnostico de profundidad RELATIVA de MediaPipe.
 * No son milimetros, ni profundidad metrica de pupila o vertices.
 * left/right se refiere al orden VISUAL X de la imagen, no OD/OI anatomico.
 */
data class FaceDepthAudit3250(
    val timestampMs3250: Long,
    val noseZ3250: Float,
    val bridgeZ3250: Float,
    val visualLeftIrisZ3250: Float,
    val visualRightIrisZ3250: Float,
    val deltaNoseVsIrisMeanZ3250: Float,
    val deltaIrisZ3250: Float,
    val valid3250: Boolean,
    val metricAuthority3250: Boolean = false
) {
    fun logLine3250(): String =
        "FACE_Z_AUDIT3250 time=$timestampMs3250 " +
        "nose=$noseZ3250 bridge=$bridgeZ3250 " +
        "visualLeft=$visualLeftIrisZ3250 visualRight=$visualRightIrisZ3250 " +
        "deltaNoseEyes=$deltaNoseVsIrisMeanZ3250 " +
        "deltaEyes=$deltaIrisZ3250 valid=$valid3250 metricAuthority=false"

    companion object {
        fun fromRaw3250(
            noseZ3250: Float,
            bridgeZ3250: Float,
            visualLeftIrisZ3250: Float,
            visualRightIrisZ3250: Float,
            timestampMs3250: Long
        ): FaceDepthAudit3250 {
            val valid3250 = listOf(
                noseZ3250, bridgeZ3250, visualLeftIrisZ3250, visualRightIrisZ3250
            ).all { it.isFinite() }
            return FaceDepthAudit3250(
                timestampMs3250 = timestampMs3250,
                noseZ3250 = noseZ3250,
                bridgeZ3250 = bridgeZ3250,
                visualLeftIrisZ3250 = visualLeftIrisZ3250,
                visualRightIrisZ3250 = visualRightIrisZ3250,
                deltaNoseVsIrisMeanZ3250 = if (valid3250)
                    noseZ3250 - (visualLeftIrisZ3250 + visualRightIrisZ3250) / 2f
                    else Float.NaN,
                deltaIrisZ3250 = if (valid3250)
                    visualRightIrisZ3250 - visualLeftIrisZ3250 else Float.NaN,
                valid3250 = valid3250
            )
        }
    }
}
