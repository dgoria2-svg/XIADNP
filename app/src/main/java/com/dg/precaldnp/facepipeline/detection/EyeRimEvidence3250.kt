package com.dg.precaldnp.facepipeline.detection

import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250

data class EyeRimEvidence3250(
    val eyeLabel3250: DnpEyeLabel3250,

    val rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,

    /*
     * Contrato físico global del agujero.
     * Estos buckets son la verdad nueva.
     */
    val nasalInnerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val nasalOuterPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),

    val temporalInnerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val temporalOuterPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),

    val topInnerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val topOuterPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),

    val bottomInnerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val bottomOuterPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),

    val unclassifiedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),

    /*
     * Compatibilidad legacy.
     * pose = INNER total
     * support = OUTER total
     * rejected = UNCLASSIFIED
     */
    val posePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> =
        nasalInnerPolys3250 +
                temporalInnerPolys3250 +
                topInnerPolys3250 +
                bottomInnerPolys3250,

    val supportPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> =
        nasalOuterPolys3250 +
                temporalOuterPolys3250 +
                topOuterPolys3250 +
                bottomOuterPolys3250,

    val rejectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> =
        unclassifiedPolys3250,

    val drawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> =
        posePolys3250 + supportPolys3250,

    val innerAuditPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> =
        posePolys3250,

    /*
     * Alias legacy para código que ya esperaba estos nombres.
     */
    val innerNasalPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> =
        nasalInnerPolys3250,

    val innerTemporalPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> =
        temporalInnerPolys3250,

    val poseTopCount3250: Int = topInnerPolys3250.size,
    val poseBottomCount3250: Int = bottomInnerPolys3250.size,
    val poseNasalCount3250: Int = nasalInnerPolys3250.size,
    val poseTemporalCount3250: Int = temporalInnerPolys3250.size,
    val unknownCount3250: Int = unclassifiedPolys3250.size,

    val partial3250: Boolean = false,

    /*
     * Valida clasificación física global del agujero.
     * No valida scanner.
     * No valida Piece.
     * No valida medición final.
     */
    val validHoleClassification3250: Boolean,

    val source3250: String,
    val reason3250: String
) {
    val innerAllPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
        get() =
            nasalInnerPolys3250 +
                    temporalInnerPolys3250 +
                    topInnerPolys3250 +
                    bottomInnerPolys3250

    val outerAllPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
        get() =
            nasalOuterPolys3250 +
                    temporalOuterPolys3250 +
                    topOuterPolys3250 +
                    bottomOuterPolys3250

    val validLateralInnerPair3250: Boolean
        get() =
            nasalInnerPolys3250.isNotEmpty() &&
                    temporalInnerPolys3250.isNotEmpty()

    val validVerticalInner3250: Boolean
        get() =
            topInnerPolys3250.isNotEmpty() ||
                    bottomInnerPolys3250.isNotEmpty()
}