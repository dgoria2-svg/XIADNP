package com.dg.precaldnp.facepipeline.detection

import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250

data class EyeRimEvidence3250(
    val eyeLabel3250: DnpEyeLabel3250,
    val rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val posePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val supportPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val rejectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val drawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = posePolys3250,
    val innerAuditPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = posePolys3250,
    val innerNasalPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val innerTemporalPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val poseTopCount3250: Int = 0,
    val poseBottomCount3250: Int = 0,
    val poseNasalCount3250: Int = 0,
    val poseTemporalCount3250: Int = 0,
    val unknownCount3250: Int = 0,
    val partial3250: Boolean = false,
    val validForArcfit3250: Boolean = posePolys3250.isNotEmpty(),
    val source3250: String,
    val reason3250: String
)
