package com.dg.precaldnp.facepipeline.seed

data class SemanticSeedGuide3250(
    val eyeglassU83250: ByteArray,
    val eyeglassProtectU83250: ByteArray,
    val eyeglassBoundaryU83250: ByteArray,
    val eyeglassBandU83250: ByteArray,
    val eyeglassInteriorU83250: ByteArray,
    val w3250: Int,
    val h3250: Int
) {
    val ok3250: Boolean
        get() {
            val n3250 = w3250 * h3250
            return w3250 > 0 &&
                h3250 > 0 &&
                eyeglassU83250.size >= n3250 &&
                eyeglassProtectU83250.size >= n3250 &&
                eyeglassBoundaryU83250.size >= n3250 &&
                eyeglassBandU83250.size >= n3250 &&
                eyeglassInteriorU83250.size >= n3250
        }
}

