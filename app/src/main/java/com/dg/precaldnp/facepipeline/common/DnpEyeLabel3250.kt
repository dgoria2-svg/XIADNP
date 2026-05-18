package com.dg.precaldnp.facepipeline.common

enum class DnpEyeLabel3250(val wireName3250: String) {
    OD("OD"),
    OI("OI");

    companion object {
        fun fromWireName3250(value3250: String): DnpEyeLabel3250 =
            when (value3250.uppercase()) {
                "OD" -> OD
                "OI" -> OI
                else -> error("Unknown eye label 3250: $value3250")
            }
    }
}
