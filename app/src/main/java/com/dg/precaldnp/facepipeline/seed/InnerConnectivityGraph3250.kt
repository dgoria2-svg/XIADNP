package com.dg.precaldnp.facepipeline.seed

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class InnerConnectivityNode3250(
    val polyId: Int,
    val pts: List<PointF>,
    val bbox: RectF,
    val center: PointF,
    val tangentMeanDeg: Float,
    val tangentVarDeg: Float,
    val angularCoverageDeg: Float,
    val radialMeanPx: Float,
    val radialStdPx: Float,
    val endpointA: PointF,
    val endpointB: PointF
)

object InnerConnectivityGraph3250 {
    private const val TAG = "InnerConnectivity3250"

    data class Result3250(
        val selectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val fitEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val rejectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val nodeCount3250: Int,
        val edgeCount3250: Int,
        val clusterCount3250: Int,
        val selectedClusterId3250: Int,
        val selectedCoverageDeg3250: Float,
        val selectedContinuityScore3250: Float
    )

    private data class Node3250(
        val id3250: Int,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val public3250: InnerConnectivityNode3250,
        val endpointTangentA3250: Float,
        val endpointTangentB3250: Float,
        val endpointAngleA3250: Float,
        val endpointAngleB3250: Float,
        val arcLen3250: Float
    )

    private data class Edge3250(
        val a3250: Int,
        val b3250: Int,
        val gapPx3250: Float,
        val tangentDiffDeg3250: Float,
        val radialDiffPx3250: Float,
        val angularGapDeg3250: Float,
        val pA3250: PointF,
        val pB3250: PointF,
        val projectedGapPx3250: Float,
        val normalErrorPx3250: Float,
        val reason3250: String,
        val projected3250: Boolean
    )

    private data class EndpointPair3250(
        val pa3250: PointF,
        val pb3250: PointF,
        val ta3250: Float,
        val tb3250: Float,
        val aa3250: Float,
        val ab3250: Float
    )

    private data class Cluster3250(
        val id3250: Int,
        val nodeIds3250: List<Int>,
        val coverageAngularDeg3250: Float,
        val coverageBottomDeg3250: Float,
        val coverageTopDeg3250: Float,
        val coverageNasalDeg3250: Float,
        val coverageTemporalDeg3250: Float,
        val continuityScore3250: Float,
        val arcLenPx3250: Float,
        val radialMeanPx3250: Float,
        val radialDriftScore3250: Float,
        val gapCount3250: Int,
        val score3250: Float
    )

    private data class ClusterFilSupport3250(
        val clusterId3250: Int,
        val nearPts3250: Int,
        val totalPts3250: Int,
        val nearRatio3250: Float,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val xSpanNearPx3250: Float,
        val bottomContact3250: Float,
        val topContact3250: Float,
        val nasalContact3250: Float,
        val temporalContact3250: Float,
        val lateralContact3250: Float,
        val topDominance3250: Float,
        val score3250: Float,
        val signedMeanDeltaPx3250: Float,
        val signedMedianDeltaPx3250: Float,
        val signedP90AbsDeltaPx3250: Float,
        val accepted3250: Boolean,
        val reason3250: String
    )

    private data class ConnectivityWindow3250(
        val gapThreshold3250: Float,
        val tangentThreshold3250: Float,
        val radialThreshold3250: Float,
        val angularThreshold3250: Float,
        val projectedGapThreshold3250: Float,
        val normalErrorThreshold3250: Float,
        val projectedTangentThreshold3250: Float,
        val localRadialThreshold3250: Float,
        val nodeRadialStdWarn3250: Float,
        val nodeTangentVarWarn3250: Float
    )

    fun build3250(
        ctx3250: Context,
        side3250: String,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        inputPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        center3250: PointF,
        filPlacedLocal3250: List<PointF>? = null,
        debugDumps3250: Boolean = false
    ): Result3250 {
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        if (debugDumps3250) {
            dump3250(ctx3250, "INNER_CONNECTIVITY_RAW_$side3250", grayRoiU83250, roiW3250, roiH3250, inputPolys3250, emptyList(), emptyList(), emptyList())
        }

        val nodes3250 = inputPolys3250.mapIndexedNotNull { idx3250, poly3250 ->
            buildNode3250(idx3250, poly3250, center3250)
        }
        val gapThreshold3250 = max(14f, roiShort3250 * 0.035f)
        val tangentThreshold3250 = 42f
        val radialThreshold3250 = max(16f, roiShort3250 * 0.050f)
        val angularThreshold3250 = 38f
        val window3250 = connectivityWindow3250(
            roiShort3250 = roiShort3250,
            gapThreshold3250 = gapThreshold3250,
            tangentThreshold3250 = tangentThreshold3250,
            radialThreshold3250 = radialThreshold3250,
            angularThreshold3250 = angularThreshold3250
        )
        Log.d(
            TAG,
            "INNER_CONNECTIVITY_WINDOW3250[$side3250] " +
                "gap=${fmt13250(window3250.gapThreshold3250)} tangent=${fmt13250(window3250.tangentThreshold3250)} " +
                "radial=${fmt13250(window3250.radialThreshold3250)} angular=${fmt13250(window3250.angularThreshold3250)} " +
                "projectedGap=${fmt13250(window3250.projectedGapThreshold3250)} normalError=${fmt13250(window3250.normalErrorThreshold3250)} " +
                "projectedTangent=${fmt13250(window3250.projectedTangentThreshold3250)} localRadial=${fmt13250(window3250.localRadialThreshold3250)} " +
                "nodeRadialStdWarn=${fmt13250(window3250.nodeRadialStdWarn3250)} nodeTangentVarWarn=${fmt13250(window3250.nodeTangentVarWarn3250)}"
        )
        val shapeSuspectNodes3250 = nodes3250.filter {
            nodeShapeSuspicionReason3250(
                node3250 = it,
                radialStdWarn3250 = window3250.nodeRadialStdWarn3250,
                tangentVarWarn3250 = window3250.nodeTangentVarWarn3250
            ) != null
        }
        val shapeSuspectNodeIds3250 = shapeSuspectNodes3250.map { it.id3250 }.toSet()
        shapeSuspectNodes3250.forEach { node3250 ->
            val reason3250 = nodeShapeSuspicionReason3250(
                node3250 = node3250,
                radialStdWarn3250 = window3250.nodeRadialStdWarn3250,
                tangentVarWarn3250 = window3250.nodeTangentVarWarn3250
            ) ?: "unknown"
            Log.d(
                TAG,
                "INNER_NODE_SHAPE_WARN3250[$side3250] id=${node3250.id3250} " +
                    "radialStd=${fmt13250(node3250.public3250.radialStdPx)} tangentVar=${fmt13250(node3250.public3250.tangentVarDeg)} " +
                    "radialMean=${fmt13250(node3250.public3250.radialMeanPx)} angularCoverage=${fmt13250(node3250.public3250.angularCoverageDeg)} " +
                    "arcLen=${fmt13250(node3250.arcLen3250)} reason=$reason3250 interpretation=possible_inner_outer_u_or_curved_anatomy"
            )
        }
        val edges3250 = ArrayList<Edge3250>()
        val uf3250 = UnionFind3250(nodes3250.size)

        for (i3250 in nodes3250.indices) {
            for (j3250 in i3250 + 1 until nodes3250.size) {
                val edge3250 = compatibleEdge3250(
                    a3250 = nodes3250[i3250],
                    b3250 = nodes3250[j3250],
                    gapThreshold3250 = gapThreshold3250,
                    tangentThreshold3250 = tangentThreshold3250,
                    radialThreshold3250 = radialThreshold3250,
                    angularThreshold3250 = angularThreshold3250,
                    center3250 = center3250
                ) ?: continue
                edges3250 += edge3250
                uf3250.union3250(i3250, j3250)
                val tag3250 = if (edge3250.projected3250) "INNER_PROJECTED_BRIDGE3250" else "INNER_BRIDGE3250"
                Log.d(
                    TAG,
                    "$tag3250[$side3250] a=${nodes3250[i3250].id3250} b=${nodes3250[j3250].id3250} " +
                        "gapPx=${fmt13250(edge3250.gapPx3250)} tangentDiff=${fmt13250(edge3250.tangentDiffDeg3250)} " +
                        "radialDiff=${fmt13250(edge3250.radialDiffPx3250)} angularGap=${fmt13250(edge3250.angularGapDeg3250)} " +
                        "projectedGap=${fmt13250(edge3250.projectedGapPx3250)} normalError=${fmt13250(edge3250.normalErrorPx3250)} " +
                        "reason=${edge3250.reason3250}"
                )
                logBridgeInterpretationWarn3250(
                    side3250 = side3250,
                    edge3250 = edge3250,
                    window3250 = window3250,
                    aShapeSuspect3250 = nodes3250[i3250].id3250 in shapeSuspectNodeIds3250,
                    bShapeSuspect3250 = nodes3250[j3250].id3250 in shapeSuspectNodeIds3250
                )
            }
        }

        val clusters3250 = nodes3250.indices.groupBy { uf3250.find3250(it) }
            .values
            .mapIndexed { clusterIdx3250, ids3250 ->
                buildCluster3250(clusterIdx3250, ids3250, nodes3250, edges3250, center3250)
            }

        val legacySelected3250 = clusters3250
            .filter { it.coverageAngularDeg3250 >= 28f && it.continuityScore3250 >= 0.45f }
            .maxByOrNull { it.score3250 }

        val filSupportByCluster3250 =
            if (!filPlacedLocal3250.isNullOrEmpty()) {
                clusters3250.associate { cluster3250 ->
                    cluster3250.id3250 to clusterFilSupport3250(
                        cluster3250 = cluster3250,
                        nodes3250 = nodes3250,
                        center3250 = center3250,
                        filPlacedLocal3250 = filPlacedLocal3250,
                        roiShort3250 = roiShort3250
                    )
                }
            } else {
                emptyMap()
            }

        filSupportByCluster3250.values.forEach { support3250 ->
            Log.d(
                TAG,
                "INNER_FIL_SUPPORT3250[$side3250] " +
                        "cluster=${support3250.clusterId3250} accepted=${support3250.accepted3250} reason=${support3250.reason3250} " +
                        "near=${support3250.nearPts3250}/${support3250.totalPts3250} ratio=${fmt33250(support3250.nearRatio3250)} " +
                        "median=${fmt13250(support3250.medianDist3250)} p90=${fmt13250(support3250.p90Dist3250)} " +
                        "xSpan=${fmt13250(support3250.xSpanNearPx3250)} N=${fmt33250(support3250.nasalContact3250)} " +
                        "T=${fmt33250(support3250.temporalContact3250)} B=${fmt33250(support3250.bottomContact3250)} Top=${fmt33250(support3250.topContact3250)} " +
                        "deltaMean=${fmt13250(support3250.signedMeanDeltaPx3250)} " +
                        "deltaMed=${fmt13250(support3250.signedMedianDeltaPx3250)} " +
                        "deltaP90Abs=${fmt13250(support3250.signedP90AbsDeltaPx3250)} " +
                        "topDom=${fmt33250(support3250.topDominance3250)} score=${fmt13250(support3250.score3250)}"
            )
        }

        val filSelected3250 = filSupportByCluster3250.values
            .filter { it.accepted3250 }
            .maxByOrNull { it.score3250 }
            ?.let { support3250 ->
                clusters3250.firstOrNull { it.id3250 == support3250.clusterId3250 }
            }

        val selected3250 = filSelected3250 ?: legacySelected3250

        val selectedSource3250 =
            if (filSelected3250 != null) {
                "fil_corridor_inner_support"
            } else {
                "legacy_radial_connectivity"
            }

        Log.d(
            TAG,
            "INNER_SELECTED_SOURCE3250[$side3250] source=$selectedSource3250 " +
                    "selected=${selected3250?.id3250 ?: -1} legacy=${legacySelected3250?.id3250 ?: -1} " +
                    "fil=${filSelected3250?.id3250 ?: -1}"
        )

        val selectedNodeIds3250 = selected3250?.nodeIds3250?.toSet() ?: emptySet()

        val selectedPolys3250 = nodes3250
            .filterIndexed { idx3250, _ -> idx3250 in selectedNodeIds3250 }
            .map { it.poly3250 }

        val selectedRadialMean3250 = selected3250?.radialMeanPx3250 ?: Float.NaN

        val compatibleFitClusters3250 = clusters3250.filter { cluster3250 ->
            cluster3250.id3250 == selected3250?.id3250 ||
                    isCompatibleFitEvidenceCluster3250(
                        cluster3250 = cluster3250,
                        selectedRadialMean3250 = selectedRadialMean3250,
                        roiShort3250 = roiShort3250
                    )
        }

        val fitEvidenceNodeIds3250 = compatibleFitClusters3250
            .flatMap { it.nodeIds3250 }
            .toSet()

        val fitEvidencePolys3250 = nodes3250
            .filterIndexed { idx3250, _ -> idx3250 in fitEvidenceNodeIds3250 }
            .map { it.poly3250 }

        val rejectedPolys3250 = nodes3250
            .filterIndexed { idx3250, _ -> idx3250 !in fitEvidenceNodeIds3250 }
            .map { it.poly3250 }

        val compatibleSecondaryPolys3250 = compatibleFitClusters3250
            .filter { it.id3250 != selected3250?.id3250 }
            .flatMap { cluster3250 -> cluster3250.nodeIds3250.map { nodes3250[it].poly3250 } }

        val compatibleClusterIds3250 = compatibleFitClusters3250
            .map { it.id3250 }
            .toSet()

        val islandPolys3250 = clusters3250
            .filter {
                it.id3250 != selected3250?.id3250 &&
                        it.id3250 !in compatibleClusterIds3250 &&
                        it.coverageAngularDeg3250 < 18f
            }
            .flatMap { cluster3250 -> cluster3250.nodeIds3250.map { nodes3250[it].poly3250 } }

        Log.d(
            TAG,
            "INNER_CONNECTIVITY_GRAPH3250[$side3250] inputPolys=${inputPolys3250.size} nodes=${nodes3250.size} " +
                    "edges=${edges3250.size} clusters=${clusters3250.size} selected=${selected3250?.id3250 ?: -1} " +
                    "selectedPolys=${selectedPolys3250.size} fitEvidencePolys=${fitEvidencePolys3250.size} rejectedPolys=${rejectedPolys3250.size} " +
                    "gapThreshold=${fmt13250(gapThreshold3250)} tangentThreshold=${fmt13250(tangentThreshold3250)} " +
                    "radialThreshold=${fmt13250(radialThreshold3250)} policy=fil_corridor_when_available_else_legacy_connectivity"
        )

        clusters3250.forEach { cluster3250 ->
            val selectedCluster3250 = cluster3250.id3250 == selected3250?.id3250
            val usedForFit3250 = cluster3250 in compatibleFitClusters3250
            val filSupport3250 = filSupportByCluster3250[cluster3250.id3250]

            val fitDecision3250 = when {
                selectedCluster3250 && filSelected3250 != null -> "PRINCIPAL_FIL_CORRIDOR_INNER"
                selectedCluster3250 -> "PRINCIPAL_LEGACY_VISUAL_CLUSTER"
                usedForFit3250 -> "COMPATIBLE_FIT_EVIDENCE"
                filSupport3250 != null && !filSupport3250.accepted3250 -> "REJECT_FIL_SUPPORT_${filSupport3250.reason3250}"
                cluster3250.coverageAngularDeg3250 < 18f -> "REJECT_LOW_ANGULAR_COVERAGE"
                cluster3250.continuityScore3250 < 0.38f -> "REJECT_LOW_CONTINUITY"
                abs(cluster3250.radialMeanPx3250 - selectedRadialMean3250) > max(34f, roiShort3250 * 0.11f) -> "REJECT_RADIAL_MISMATCH"
                else -> "REJECT_NOT_COMPATIBLE_FIT_EVIDENCE"
            }

            Log.d(
                TAG,
                "INNER_CLUSTER3250[$side3250] id=${cluster3250.id3250} polys=${cluster3250.nodeIds3250.joinToString("|") { nodes3250[it].id3250.toString() }} " +
                        "coverageAngularDeg=${fmt13250(cluster3250.coverageAngularDeg3250)} coverageBottomDeg=${fmt13250(cluster3250.coverageBottomDeg3250)} " +
                        "coverageTopDeg=${fmt13250(cluster3250.coverageTopDeg3250)} coverageNasalDeg=${fmt13250(cluster3250.coverageNasalDeg3250)} " +
                        "coverageTemporalDeg=${fmt13250(cluster3250.coverageTemporalDeg3250)} continuityScore=${fmt33250(cluster3250.continuityScore3250)} " +
                        "arcLen=${fmt13250(cluster3250.arcLenPx3250)} radialMean=${fmt13250(cluster3250.radialMeanPx3250)} " +
                        "radialDriftScore=${fmt13250(cluster3250.radialDriftScore3250)} gapCount=${cluster3250.gapCount3250} " +
                        "score=${fmt13250(cluster3250.score3250)} selected=$selectedCluster3250 usedForFit=$usedForFit3250 decision=$fitDecision3250"
            )

            if (!usedForFit3250) {
                val tag3250 = if (cluster3250.coverageAngularDeg3250 < 28f) "INNER_ISLAND_REJECT3250" else "INNER_CLUSTER_REJECT3250"
                Log.d(
                    TAG,
                    "$tag3250[$side3250] id=${cluster3250.id3250} coverageAngularDeg=${fmt13250(cluster3250.coverageAngularDeg3250)} " +
                            "continuityScore=${fmt33250(cluster3250.continuityScore3250)} radialDriftScore=${fmt13250(cluster3250.radialDriftScore3250)} " +
                            "reason=$fitDecision3250"
                )
            }
        }

        if (selected3250 != null) {
            Log.d(
                TAG,
                "INNER_CLUSTER_SELECTED3250[$side3250] id=${selected3250.id3250} polys=${selected3250.nodeIds3250.joinToString("|") { nodes3250[it].id3250.toString() }} " +
                        "coverageAngularDeg=${fmt13250(selected3250.coverageAngularDeg3250)} continuityScore=${fmt33250(selected3250.continuityScore3250)} " +
                        "radialDriftScore=${fmt13250(selected3250.radialDriftScore3250)} officialPolys=${selectedPolys3250.size} source=$selectedSource3250"
            )
        }

        Log.d(
            TAG,
            "INNER_FIT_EVIDENCE3250[$side3250] principalCluster=${selected3250?.id3250 ?: -1} " +
                    "principalPolys=${selectedPolys3250.size} compatibleClusters=${compatibleFitClusters3250.joinToString("|") { it.id3250.toString() }} " +
                    "fitEvidencePolys=${fitEvidencePolys3250.size} rejectedPolys=${rejectedPolys3250.size} " +
                    "source=$selectedSource3250"
        )

        val selectedBridgeEdges3250 = edges3250.filter { it.a3250 in selectedNodeIds3250 && it.b3250 in selectedNodeIds3250 }
        val fitBridgeEdges3250 = edges3250.filter { it.a3250 in fitEvidenceNodeIds3250 && it.b3250 in fitEvidenceNodeIds3250 }
        if (debugDumps3250) {
            val shapeSuspectPolys3250 = shapeSuspectNodes3250.map { it.poly3250 }
            dump3250(ctx3250, "INNER_CONNECTIVITY_CLUSTERS_$side3250", grayRoiU83250, roiW3250, roiH3250, selectedPolys3250, compatibleSecondaryPolys3250, islandPolys3250, emptyList(), edges3250, window3250, shapeSuspectPolys3250)
            dump3250(ctx3250, "INNER_CONNECTIVITY_SELECTED_$side3250", grayRoiU83250, roiW3250, roiH3250, selectedPolys3250, emptyList(), emptyList(), rejectedPolys3250, selectedBridgeEdges3250, window3250, shapeSuspectPolys3250)
            dump3250(ctx3250, "INNER_CONNECTIVITY_FIT_EVIDENCE_$side3250", grayRoiU83250, roiW3250, roiH3250, selectedPolys3250, compatibleSecondaryPolys3250, emptyList(), rejectedPolys3250, fitBridgeEdges3250, window3250, shapeSuspectPolys3250)
            dump3250(ctx3250, "INNER_CONNECTIVITY_REJECTED_$side3250", grayRoiU83250, roiW3250, roiH3250, emptyList(), compatibleSecondaryPolys3250, islandPolys3250, rejectedPolys3250, emptyList(), window3250, shapeSuspectPolys3250)
        }

        return Result3250(
            selectedPolys3250 = selectedPolys3250,
            fitEvidencePolys3250 = fitEvidencePolys3250,
            rejectedPolys3250 = rejectedPolys3250,
            nodeCount3250 = nodes3250.size,
            edgeCount3250 = edges3250.size,
            clusterCount3250 = clusters3250.size,
            selectedClusterId3250 = selected3250?.id3250 ?: -1,
            selectedCoverageDeg3250 = selected3250?.coverageAngularDeg3250 ?: Float.NaN,
            selectedContinuityScore3250 = selected3250?.continuityScore3250 ?: Float.NaN
        )
    }

    private fun isCompatibleFitEvidenceCluster3250(
        cluster3250: Cluster3250,
        selectedRadialMean3250: Float,
        roiShort3250: Float
    ): Boolean {
        if (!selectedRadialMean3250.isFinite()) return false
        val minArcLen3250 = max(18f, roiShort3250 * 0.045f)
        val radialMeanTol3250 = max(34f, roiShort3250 * 0.11f)
        val radialDriftMax3250 = max(24f, roiShort3250 * 0.075f)
        val enoughShape3250 = cluster3250.coverageAngularDeg3250 >= 18f || cluster3250.arcLenPx3250 >= minArcLen3250
        return enoughShape3250 &&
            cluster3250.continuityScore3250 >= 0.38f &&
            cluster3250.arcLenPx3250 >= minArcLen3250 &&
            cluster3250.radialDriftScore3250 <= radialDriftMax3250 &&
            abs(cluster3250.radialMeanPx3250 - selectedRadialMean3250) <= radialMeanTol3250
    }

    private fun connectivityWindow3250(
        roiShort3250: Float,
        gapThreshold3250: Float,
        tangentThreshold3250: Float,
        radialThreshold3250: Float,
        angularThreshold3250: Float
    ): ConnectivityWindow3250 {
        val projectedGapThreshold3250 = max(24f, gapThreshold3250 * 1.8f).coerceAtMost(36f)
        val normalErrorThreshold3250 = max(4.5f, gapThreshold3250 * 0.30f).coerceAtMost(7f)
        val projectedTangentThreshold3250 = min(35f, tangentThreshold3250)
        val localRadialThreshold3250 = min(radialThreshold3250, max(10f, gapThreshold3250 * 0.75f))
        return ConnectivityWindow3250(
            gapThreshold3250 = gapThreshold3250,
            tangentThreshold3250 = tangentThreshold3250,
            radialThreshold3250 = radialThreshold3250,
            angularThreshold3250 = angularThreshold3250,
            projectedGapThreshold3250 = projectedGapThreshold3250,
            normalErrorThreshold3250 = normalErrorThreshold3250,
            projectedTangentThreshold3250 = projectedTangentThreshold3250,
            localRadialThreshold3250 = localRadialThreshold3250,
            nodeRadialStdWarn3250 = max(10f, roiShort3250 * 0.035f),
            nodeTangentVarWarn3250 = 46f
        )
    }

    private fun nodeShapeSuspicionReason3250(
        node3250: Node3250,
        radialStdWarn3250: Float,
        tangentVarWarn3250: Float
    ): String? {
        val radialWarn3250 = node3250.public3250.radialStdPx >= radialStdWarn3250
        val tangentWarn3250 = node3250.public3250.tangentVarDeg >= tangentVarWarn3250
        val strongRadialWarn3250 = node3250.public3250.radialStdPx >= radialStdWarn3250 * 1.45f
        return when {
            radialWarn3250 && tangentWarn3250 -> "radial_sweep_and_tangent_turn"
            strongRadialWarn3250 -> "strong_radial_sweep"
            tangentWarn3250 -> "strong_tangent_turn"
            else -> null
        }
    }

    private fun logBridgeInterpretationWarn3250(
        side3250: String,
        edge3250: Edge3250,
        window3250: ConnectivityWindow3250,
        aShapeSuspect3250: Boolean,
        bShapeSuspect3250: Boolean
    ) {
        val reasons3250 = ArrayList<String>()
        if (edge3250.projected3250) reasons3250 += "projected_continuation"
        if (edge3250.gapPx3250 >= window3250.gapThreshold3250 * 0.82f) reasons3250 += "gap_near_window"
        if (edge3250.tangentDiffDeg3250 >= window3250.tangentThreshold3250 * 0.82f) reasons3250 += "tangent_near_window"
        if (edge3250.radialDiffPx3250 >= window3250.radialThreshold3250 * 0.82f) reasons3250 += "radial_near_window"
        if (edge3250.angularGapDeg3250 >= window3250.angularThreshold3250 * 0.82f) reasons3250 += "angular_near_window"
        if (edge3250.projectedGapPx3250 >= window3250.projectedGapThreshold3250 * 0.82f) reasons3250 += "projected_gap_near_window"
        if (edge3250.normalErrorPx3250 >= window3250.normalErrorThreshold3250 * 0.82f) reasons3250 += "normal_error_near_window"
        if (aShapeSuspect3250 || bShapeSuspect3250) reasons3250 += "shape_suspect_endpoint"
        if (reasons3250.isEmpty()) return
        Log.d(
            TAG,
            "INNER_BRIDGE_INTERPRETATION_WARN3250[$side3250] a=${edge3250.a3250} b=${edge3250.b3250} " +
                "reasons=${reasons3250.joinToString("|")} projected=${edge3250.projected3250} " +
                "gap=${fmt13250(edge3250.gapPx3250)}/${fmt13250(window3250.gapThreshold3250)} " +
                "tangent=${fmt13250(edge3250.tangentDiffDeg3250)}/${fmt13250(window3250.tangentThreshold3250)} " +
                "radial=${fmt13250(edge3250.radialDiffPx3250)}/${fmt13250(window3250.radialThreshold3250)} " +
                "angular=${fmt13250(edge3250.angularGapDeg3250)}/${fmt13250(window3250.angularThreshold3250)} " +
                "projectedGap=${fmt13250(edge3250.projectedGapPx3250)}/${fmt13250(window3250.projectedGapThreshold3250)} " +
                "normalError=${fmt13250(edge3250.normalErrorPx3250)}/${fmt13250(window3250.normalErrorThreshold3250)} " +
                "interpretation=check_if_bridge_can_join_inner_outer_u"
        )
    }

    private fun buildNode3250(
        polyId3250: Int,
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        center3250: PointF
    ): Node3250? {
        val pts3250 = poly3250.pointsLocal
        if (pts3250.size < 4) return null
        val bbox3250 = bbox3250(pts3250) ?: return null
        val arcLen3250 = arcLen3250(pts3250)
        if (arcLen3250 < 10f) return null
        val radial3250 = pts3250.map { hypot(it.x - center3250.x, it.y - center3250.y) }
        val radialMean3250 = radial3250.average().toFloat()
        val radialStd3250 = sqrt(radial3250.map { (it - radialMean3250) * (it - radialMean3250) }.average()).toFloat()
        val tangents3250 = segmentTangents3250(pts3250)
        val tangentMean3250 = circularMean1803250(tangents3250)
        val tangentVar3250 = tangents3250.map { angleDiff1803250(it, tangentMean3250) }.average().toFloat()
        val angles3250 = pts3250.map { positive3603250(Math.toDegrees(atan2((it.y - center3250.y).toDouble(), (it.x - center3250.x).toDouble())).toFloat()) }
        val coverage3250 = angularCoverage3250(angles3250)
        val endpointA3250 = pts3250.first()
        val endpointB3250 = pts3250.last()
        val public3250 = InnerConnectivityNode3250(
            polyId = polyId3250,
            pts = pts3250,
            bbox = bbox3250,
            center = PointF((bbox3250.left + bbox3250.right) * 0.5f, (bbox3250.top + bbox3250.bottom) * 0.5f),
            tangentMeanDeg = tangentMean3250,
            tangentVarDeg = tangentVar3250,
            angularCoverageDeg = coverage3250,
            radialMeanPx = radialMean3250,
            radialStdPx = radialStd3250,
            endpointA = endpointA3250,
            endpointB = endpointB3250
        )
        return Node3250(
            id3250 = polyId3250,
            poly3250 = poly3250,
            public3250 = public3250,
            endpointTangentA3250 = tangentAtStart3250(pts3250),
            endpointTangentB3250 = tangentAtEnd3250(pts3250),
            endpointAngleA3250 = pointAngle3250(endpointA3250, center3250),
            endpointAngleB3250 = pointAngle3250(endpointB3250, center3250),
            arcLen3250 = arcLen3250
        )
    }

    private fun compatibleEdge3250(
        a3250: Node3250,
        b3250: Node3250,
        gapThreshold3250: Float,
        tangentThreshold3250: Float,
        radialThreshold3250: Float,
        angularThreshold3250: Float,
        center3250: PointF
    ): Edge3250? {
        val pairs3250 = listOf(
            EndpointPair3250(a3250.public3250.endpointA, b3250.public3250.endpointA, a3250.endpointTangentA3250, b3250.endpointTangentA3250, a3250.endpointAngleA3250, b3250.endpointAngleA3250),
            EndpointPair3250(a3250.public3250.endpointA, b3250.public3250.endpointB, a3250.endpointTangentA3250, b3250.endpointTangentB3250, a3250.endpointAngleA3250, b3250.endpointAngleB3250),
            EndpointPair3250(a3250.public3250.endpointB, b3250.public3250.endpointA, a3250.endpointTangentB3250, b3250.endpointTangentA3250, a3250.endpointAngleB3250, b3250.endpointAngleA3250),
            EndpointPair3250(a3250.public3250.endpointB, b3250.public3250.endpointB, a3250.endpointTangentB3250, b3250.endpointTangentB3250, a3250.endpointAngleB3250, b3250.endpointAngleB3250)
        )
        val best3250 = pairs3250.minByOrNull { hypot(it.pa3250.x - it.pb3250.x, it.pa3250.y - it.pb3250.y) } ?: return null
        val gap3250 = hypot(best3250.pa3250.x - best3250.pb3250.x, best3250.pa3250.y - best3250.pb3250.y)
        val tangentDiff3250 = angleDiff1803250(best3250.ta3250, best3250.tb3250)
        val radialDiff3250 = abs(a3250.public3250.radialMeanPx - b3250.public3250.radialMeanPx)
        val angularGap3250 = angleDiff3603250(best3250.aa3250, best3250.ab3250)
        if (
            gap3250 <= gapThreshold3250 &&
            tangentDiff3250 <= tangentThreshold3250 &&
            radialDiff3250 <= radialThreshold3250 &&
            angularGap3250 <= angularThreshold3250
        ) {
            return Edge3250(
                a3250 = a3250.id3250,
                b3250 = b3250.id3250,
                gapPx3250 = gap3250,
                tangentDiffDeg3250 = tangentDiff3250,
                radialDiffPx3250 = radialDiff3250,
                angularGapDeg3250 = angularGap3250,
                pA3250 = best3250.pa3250,
                pB3250 = best3250.pb3250,
                projectedGapPx3250 = gap3250,
                normalErrorPx3250 = 0f,
                reason3250 = "endpoint_continuity",
                projected3250 = false
            )
        }
        return projectedContinuationEdge3250(
            a3250 = a3250,
            b3250 = b3250,
            pairs3250 = pairs3250,
            gapThreshold3250 = gapThreshold3250,
            tangentThreshold3250 = tangentThreshold3250,
            radialThreshold3250 = radialThreshold3250,
            angularThreshold3250 = angularThreshold3250,
            center3250 = center3250
        )
    }

    private fun projectedContinuationEdge3250(
        a3250: Node3250,
        b3250: Node3250,
        pairs3250: List<EndpointPair3250>,
        gapThreshold3250: Float,
        tangentThreshold3250: Float,
        radialThreshold3250: Float,
        angularThreshold3250: Float,
        center3250: PointF
    ): Edge3250? {
        data class ProjectionCandidate3250(
            val pa3250: PointF,
            val pb3250: PointF,
            val tangentDiff3250: Float,
            val localRadialDiff3250: Float,
            val angularGap3250: Float,
            val gap3250: Float,
            val projectedGap3250: Float,
            val normalError3250: Float,
            val score3250: Float
        )
        val projectedGapThreshold3250 = max(24f, gapThreshold3250 * 1.8f).coerceAtMost(36f)
        val normalErrorThreshold3250 = max(4.5f, gapThreshold3250 * 0.30f).coerceAtMost(7f)
        val projectedTangentThreshold3250 = min(35f, tangentThreshold3250)
        val localRadialThreshold3250 = min(radialThreshold3250, max(10f, gapThreshold3250 * 0.75f))

        val candidates3250 = pairs3250.mapNotNull { pair3250 ->
            val tangentDiff3250 = angleDiff1803250(pair3250.ta3250, pair3250.tb3250)
            val localRadialDiff3250 = abs(
                hypot(pair3250.pa3250.x - center3250.x, pair3250.pa3250.y - center3250.y) -
                    hypot(pair3250.pb3250.x - center3250.x, pair3250.pb3250.y - center3250.y)
            )
            val angularGap3250 = angleDiff3603250(pair3250.aa3250, pair3250.ab3250)
            val gap3250 = hypot(pair3250.pa3250.x - pair3250.pb3250.x, pair3250.pa3250.y - pair3250.pb3250.y)
            val tangent3250 = circularMean1803250(listOf(pair3250.ta3250, pair3250.tb3250))
            val rad3250 = Math.toRadians(tangent3250.toDouble())
            val ux3250 = cos(rad3250).toFloat()
            val uy3250 = sin(rad3250).toFloat()
            val dx3250 = pair3250.pb3250.x - pair3250.pa3250.x
            val dy3250 = pair3250.pb3250.y - pair3250.pa3250.y
            val projectedGap3250 = abs(dx3250 * ux3250 + dy3250 * uy3250)
            val normalError3250 = abs(-dx3250 * uy3250 + dy3250 * ux3250)
            val ok3250 =
                gap3250 <= projectedGapThreshold3250 * 1.08f &&
                    projectedGap3250 <= projectedGapThreshold3250 &&
                    projectedGap3250 >= 3f &&
                    normalError3250 <= normalErrorThreshold3250 &&
                    tangentDiff3250 <= projectedTangentThreshold3250 &&
                    localRadialDiff3250 <= localRadialThreshold3250 &&
                    angularGap3250 <= max(angularThreshold3250, 46f)
            if (!ok3250) return@mapNotNull null
            ProjectionCandidate3250(
                pa3250 = pair3250.pa3250,
                pb3250 = pair3250.pb3250,
                tangentDiff3250 = tangentDiff3250,
                localRadialDiff3250 = localRadialDiff3250,
                angularGap3250 = angularGap3250,
                gap3250 = gap3250,
                projectedGap3250 = projectedGap3250,
                normalError3250 = normalError3250,
                score3250 = projectedGap3250 + normalError3250 * 3f + tangentDiff3250 * 0.18f + localRadialDiff3250 * 0.45f
            )
        }
        val best3250 = candidates3250.minByOrNull { it.score3250 } ?: return null
        return Edge3250(
            a3250 = a3250.id3250,
            b3250 = b3250.id3250,
            gapPx3250 = best3250.gap3250,
            tangentDiffDeg3250 = best3250.tangentDiff3250,
            radialDiffPx3250 = best3250.localRadialDiff3250,
            angularGapDeg3250 = best3250.angularGap3250,
            pA3250 = best3250.pa3250,
            pB3250 = best3250.pb3250,
            projectedGapPx3250 = best3250.projectedGap3250,
            normalErrorPx3250 = best3250.normalError3250,
            reason3250 = "projected_endpoint_continuation",
            projected3250 = true
        )
    }

    private fun buildCluster3250(
        id3250: Int,
        nodeIndices3250: List<Int>,
        nodes3250: List<Node3250>,
        edges3250: List<Edge3250>,
        center3250: PointF
    ): Cluster3250 {
        val pts3250 = nodeIndices3250.flatMap { nodes3250[it].public3250.pts }
        val angles3250 = pts3250.map { pointAngle3250(it, center3250) }
        val coverage3250 = angularCoverage3250(angles3250)
        val radialMeans3250 = nodeIndices3250.map { nodes3250[it].public3250.radialMeanPx }
        val radialMean3250 = radialMeans3250.average().toFloat()
        val radialDrift3250 = sqrt(radialMeans3250.map { (it - radialMean3250) * (it - radialMean3250) }.average()).toFloat() +
            nodeIndices3250.map { nodes3250[it].public3250.radialStdPx }.average().toFloat() * 0.35f
        val clusterNodeIds3250 = nodeIndices3250.map { nodes3250[it].id3250 }.toSet()
        val clusterEdges3250 = edges3250.filter { it.a3250 in clusterNodeIds3250 && it.b3250 in clusterNodeIds3250 }
        val bridgeGapSum3250 = clusterEdges3250.sumOf { it.gapPx3250.toDouble() }.toFloat()
        val arcSum3250 = nodeIndices3250.sumOf { nodes3250[it].arcLen3250.toDouble() }.toFloat()
        val continuity3250 = arcSum3250 / (arcSum3250 + bridgeGapSum3250 + 1f)
        val gapCount3250 = max(0, nodeIndices3250.size - 1 - clusterEdges3250.size)
        val score3250 = coverage3250 * 2.0f + continuity3250 * 120f - radialDrift3250 * 2.5f - gapCount3250 * 18f
        return Cluster3250(
            id3250 = id3250,
            nodeIds3250 = nodeIndices3250,
            coverageAngularDeg3250 = coverage3250,
            coverageBottomDeg3250 = sectorCoverage3250(angles3250, 45f, 135f),
            coverageTopDeg3250 = sectorCoverage3250(angles3250, 225f, 315f),
            coverageNasalDeg3250 = sectorCoverage3250(angles3250, 315f, 45f),
            coverageTemporalDeg3250 = sectorCoverage3250(angles3250, 135f, 225f),
            continuityScore3250 = continuity3250,
            arcLenPx3250 = arcSum3250,
            radialMeanPx3250 = radialMean3250,
            radialDriftScore3250 = radialDrift3250,
            gapCount3250 = gapCount3250,
            score3250 = score3250
        )
    }

    private fun dump3250(
        ctx3250: Context,
        name3250: String,
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        official3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        secondary3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        islands3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        rejected3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        bridges3250: List<Edge3250> = emptyList(),
        window3250: ConnectivityWindow3250? = null,
        shapeSuspect3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList()
    ) {
        if (w3250 <= 0 || h3250 <= 0) return
        val bmp3250 = createBitmap(w3250, h3250)
        val pixels3250 = IntArray(w3250 * h3250)
        for (i3250 in pixels3250.indices) {
            val g3250 = if (i3250 in grayU83250.indices) grayU83250[i3250].toInt() and 0xFF else 0
            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }
        bmp3250.setPixels(pixels3250, 0, w3250, 0, 0, w3250, h3250)
        val c3250 = Canvas(bmp3250)
        val pOfficial3250 = paint3250(Color.rgb(0, 255, 80), 3.0f)
        val pSecondary3250 = paint3250(Color.YELLOW, 2.5f)
        val pIsland3250 = paint3250(Color.rgb(190, 60, 255), 2.5f)
        val pRejected3250 = paint3250(Color.RED, 2.0f)
        val pBridgeDirect3250 = paint3250(Color.CYAN, 2.2f)
        val pBridgeProjected3250 = paint3250(Color.rgb(255, 150, 0), 2.8f)
        val pBridgeNearWindow3250 = paint3250(Color.rgb(255, 0, 220), 3.2f)
        val pShapeHalo3250 = paint3250(Color.BLACK, 5.8f)
        val pShapeWarn3250 = paint3250(Color.WHITE, 3.4f)
        official3250.forEach { draw3250(c3250, it.pointsLocal, pOfficial3250) }
        secondary3250.forEach { draw3250(c3250, it.pointsLocal, pSecondary3250) }
        islands3250.forEach { draw3250(c3250, it.pointsLocal, pIsland3250) }
        rejected3250.forEach { draw3250(c3250, it.pointsLocal, pRejected3250) }
        shapeSuspect3250.forEach { draw3250(c3250, it.pointsLocal, pShapeHalo3250) }
        shapeSuspect3250.forEach { draw3250(c3250, it.pointsLocal, pShapeWarn3250) }
        bridges3250.forEach {
            val bridgePaint3250 = when {
                window3250 != null && bridgeNearWindow3250(it, window3250) -> pBridgeNearWindow3250
                it.projected3250 -> pBridgeProjected3250
                else -> pBridgeDirect3250
            }
            c3250.drawLine(it.pA3250.x, it.pA3250.y, it.pB3250.x, it.pB3250.y, bridgePaint3250)
            c3250.drawCircle(it.pA3250.x, it.pA3250.y, 2.2f, bridgePaint3250)
            c3250.drawCircle(it.pB3250.x, it.pB3250.y, 2.2f, bridgePaint3250)
        }
        val uri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(ctx3250, bmp3250, name3250)
        Log.d(TAG, "$name3250 uri=$uri3250")
    }

    private fun bridgeNearWindow3250(edge3250: Edge3250, window3250: ConnectivityWindow3250): Boolean =
        edge3250.radialDiffPx3250 >= window3250.radialThreshold3250 * 0.82f ||
            edge3250.gapPx3250 >= window3250.gapThreshold3250 * 0.82f ||
            edge3250.tangentDiffDeg3250 >= window3250.tangentThreshold3250 * 0.82f ||
            edge3250.angularGapDeg3250 >= window3250.angularThreshold3250 * 0.82f ||
            edge3250.projectedGapPx3250 >= window3250.projectedGapThreshold3250 * 0.82f ||
            edge3250.normalErrorPx3250 >= window3250.normalErrorThreshold3250 * 0.82f

    private class UnionFind3250(size3250: Int) {
        private val parent3250 = IntArray(size3250) { it }
        fun find3250(x3250: Int): Int {
            var x = x3250
            while (parent3250[x] != x) {
                parent3250[x] = parent3250[parent3250[x]]
                x = parent3250[x]
            }
            return x
        }
        fun union3250(a3250: Int, b3250: Int) {
            val ra3250 = find3250(a3250)
            val rb3250 = find3250(b3250)
            if (ra3250 != rb3250) parent3250[rb3250] = ra3250
        }
    }

    private fun paint3250(color3250: Int, stroke3250: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = stroke3250
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

    private fun draw3250(c3250: Canvas, pts3250: List<PointF>, p3250: Paint) {
        for (i3250 in 1 until pts3250.size) {
            c3250.drawLine(pts3250[i3250 - 1].x, pts3250[i3250 - 1].y, pts3250[i3250].x, pts3250[i3250].y, p3250)
        }
    }

    private fun bbox3250(pts3250: List<PointF>): RectF? {
        if (pts3250.isEmpty()) return null
        var left3250 = Float.POSITIVE_INFINITY
        var top3250 = Float.POSITIVE_INFINITY
        var right3250 = Float.NEGATIVE_INFINITY
        var bottom3250 = Float.NEGATIVE_INFINITY
        pts3250.forEach {
            left3250 = min(left3250, it.x)
            right3250 = max(right3250, it.x)
            top3250 = min(top3250, it.y)
            bottom3250 = max(bottom3250, it.y)
        }
        return RectF(left3250, top3250, right3250, bottom3250)
    }

    private fun arcLen3250(pts3250: List<PointF>): Float {
        var sum3250 = 0f
        for (i3250 in 1 until pts3250.size) sum3250 += hypot(pts3250[i3250].x - pts3250[i3250 - 1].x, pts3250[i3250].y - pts3250[i3250 - 1].y)
        return sum3250
    }

    private fun segmentTangents3250(pts3250: List<PointF>): List<Float> =
        (1 until pts3250.size).map { tangentDeg3250(pts3250[it - 1], pts3250[it]) }

    private fun tangentAtStart3250(pts3250: List<PointF>): Float = tangentDeg3250(pts3250.first(), pts3250[min(pts3250.lastIndex, 3)])
    private fun tangentAtEnd3250(pts3250: List<PointF>): Float = tangentDeg3250(pts3250[max(0, pts3250.lastIndex - 3)], pts3250.last())
    private fun tangentDeg3250(a3250: PointF, b3250: PointF): Float =
        positive1803250(Math.toDegrees(atan2((b3250.y - a3250.y).toDouble(), (b3250.x - a3250.x).toDouble())).toFloat())

    private fun pointAngle3250(p3250: PointF, center3250: PointF): Float =
        positive3603250(Math.toDegrees(atan2((p3250.y - center3250.y).toDouble(), (p3250.x - center3250.x).toDouble())).toFloat())

    private fun circularMean1803250(angles3250: List<Float>): Float {
        if (angles3250.isEmpty()) return Float.NaN
        var sx3250 = 0.0
        var sy3250 = 0.0
        angles3250.forEach {
            val r3250 = Math.toRadians((it * 2f).toDouble())
            sx3250 += cos(r3250)
            sy3250 += sin(r3250)
        }
        return positive1803250((Math.toDegrees(atan2(sy3250, sx3250)).toFloat() * 0.5f))
    }

    private fun angularCoverage3250(angles3250: List<Float>): Float {
        if (angles3250.size < 2) return 0f
        val sorted3250 = angles3250.map { positive3603250(it) }.sorted()
        var maxGap3250 = 0f
        for (i3250 in 1 until sorted3250.size) maxGap3250 = max(maxGap3250, sorted3250[i3250] - sorted3250[i3250 - 1])
        maxGap3250 = max(maxGap3250, sorted3250.first() + 360f - sorted3250.last())
        return 360f - maxGap3250
    }

    private fun sectorCoverage3250(angles3250: List<Float>, start3250: Float, end3250: Float): Float {
        val inSector3250 = angles3250.filter {
            if (start3250 <= end3250) it in start3250..end3250 else it >= start3250 || it <= end3250
        }
        return angularCoverage3250(inSector3250)
    }

    private fun angleDiff1803250(a3250: Float, b3250: Float): Float {
        var d3250 = abs(positive1803250(a3250) - positive1803250(b3250))
        if (d3250 > 90f) d3250 = 180f - d3250
        return d3250
    }

    private fun angleDiff3603250(a3250: Float, b3250: Float): Float {
        val d3250 = abs(positive3603250(a3250) - positive3603250(b3250))
        return min(d3250, 360f - d3250)
    }

    private fun positive1803250(v3250: Float): Float {
        var out3250 = v3250 % 180f
        if (out3250 < 0f) out3250 += 180f
        return out3250
    }

    private fun positive3603250(v3250: Float): Float {
        var out3250 = v3250 % 360f
        if (out3250 < 0f) out3250 += 360f
        return out3250
    }
    private fun clusterFilSupport3250(
        cluster3250: Cluster3250,
        nodes3250: List<Node3250>,
        center3250: PointF,
        filPlacedLocal3250: List<PointF>,
        roiShort3250: Float
    ): ClusterFilSupport3250 {
        val pts3250 = cluster3250.nodeIds3250.flatMap { nodes3250[it].public3250.pts }

        if (pts3250.isEmpty() || filPlacedLocal3250.size < 8) {
            return ClusterFilSupport3250(
                clusterId3250 = cluster3250.id3250,
                nearPts3250 = 0,
                totalPts3250 = pts3250.size,
                nearRatio3250 = 0f,
                medianDist3250 = Float.NaN,
                p90Dist3250 = Float.NaN,
                xSpanNearPx3250 = Float.NaN,
                bottomContact3250 = 0f,
                topContact3250 = 0f,
                nasalContact3250 = 0f,
                temporalContact3250 = 0f,
                lateralContact3250 = 0f,
                topDominance3250 = 1f,
                signedMeanDeltaPx3250 = Float.NaN,
                signedMedianDeltaPx3250 = Float.NaN,
                signedP90AbsDeltaPx3250 = Float.NaN,
                score3250 = Float.NEGATIVE_INFINITY,
                accepted3250 = false,
                reason3250 = "empty_cluster_or_fil"
            )
        }

        val distGate3250 = max(8f, roiShort3250 * 0.022f)
        val sampledPts3250 = downsamplePoints3250(pts3250, 900)

        val eval3250 = sampledPts3250.map { p3250 ->
            val d3250 = distToPolylineSamples3250(p3250, filPlacedLocal3250)
            p3250 to d3250
        }

        val near3250 = eval3250.filter { it.second <= distGate3250 }
        val nearRatio3250 = near3250.size.toFloat() / sampledPts3250.size.toFloat().coerceAtLeast(1f)

        val dists3250 = eval3250.map { it.second }.sorted()
        val medianDist3250 = percentileSorted3250(dists3250, 0.50f)
        val p90Dist3250 = percentileSorted3250(dists3250, 0.90f)

        val nearPts3250 = near3250.map { it.first }
        val signedDeltas3250 = near3250.mapNotNull { pair3250 ->
            val p3250 = pair3250.first
            val nearest3250 = nearestPointOnPolylineSamples3250(p3250, filPlacedLocal3250) ?: return@mapNotNull null

            val rp3250 = hypot(p3250.x - center3250.x, p3250.y - center3250.y)
            val rf3250 = hypot(nearest3250.x - center3250.x, nearest3250.y - center3250.y)

            rp3250 - rf3250
        }.sorted()

        val signedMeanDeltaPx3250 =
            if (signedDeltas3250.isNotEmpty()) signedDeltas3250.average().toFloat() else Float.NaN

        val signedMedianDeltaPx3250 =
            percentileSorted3250(signedDeltas3250, 0.50f)

        val signedP90AbsDeltaPx3250 =
            percentileSorted3250(signedDeltas3250.map { abs(it) }.sorted(), 0.90f)
        val xSpanNearPx3250 =
            if (nearPts3250.size >= 2) {
                nearPts3250.maxOf { it.x } - nearPts3250.minOf { it.x }
            } else {
                Float.NaN
            }

        val nearAngles3250 = nearPts3250.map { pointAngle3250(it, center3250) }

        val bottomContact3250 = sectorPointRatio3250(nearAngles3250, 45f, 135f)
        val topContact3250 = sectorPointRatio3250(nearAngles3250, 225f, 315f)
        val nasalContact3250 = sectorPointRatio3250(nearAngles3250, 315f, 45f)
        val temporalContact3250 = sectorPointRatio3250(nearAngles3250, 135f, 225f)
        val lateralContact3250 = min(1f, nasalContact3250 + temporalContact3250)

        val topDominance3250 =
            if (nearAngles3250.isNotEmpty()) topContact3250 else 1f

        val enoughNear3250 = near3250.size >= 18 && nearRatio3250 >= 0.22f
        val enoughWall3250 = lateralContact3250 >= 0.18f || bottomContact3250 >= 0.10f
        val notTopOnly3250 = !(topDominance3250 >= 0.58f && lateralContact3250 < 0.22f && bottomContact3250 < 0.12f)
        val spanOk3250 = !xSpanNearPx3250.isFinite() || xSpanNearPx3250 >= roiShort3250 * 0.12f

        val accepted3250 = enoughNear3250 && enoughWall3250 && notTopOnly3250 && spanOk3250

        val reason3250 = when {
            !enoughNear3250 -> "low_fil_corridor_support"
            !enoughWall3250 -> "missing_lateral_or_bottom_support"
            !notTopOnly3250 -> "top_dominant_not_inner"
            !spanOk3250 -> "near_fil_span_too_small"
            else -> "ok_fil_corridor_inner"
        }

        val spanNorm3250 =
            if (xSpanNearPx3250.isFinite()) {
                min(1f, xSpanNearPx3250 / (roiShort3250 * 0.55f))
            } else {
                0f
            }

        val score3250 =
            nearRatio3250 * 220f +
                    lateralContact3250 * 90f +
                    bottomContact3250 * 70f +
                    spanNorm3250 * 45f -
                    topDominance3250 * 75f -
                    medianDist3250.coerceAtMost(60f) * 3.5f -
                    p90Dist3250.coerceAtMost(90f) * 0.8f

        return ClusterFilSupport3250(
            clusterId3250 = cluster3250.id3250,
            nearPts3250 = near3250.size,
            totalPts3250 = sampledPts3250.size,
            nearRatio3250 = nearRatio3250,
            medianDist3250 = medianDist3250,
            p90Dist3250 = p90Dist3250,
            xSpanNearPx3250 = xSpanNearPx3250,
            bottomContact3250 = bottomContact3250,
            topContact3250 = topContact3250,
            nasalContact3250 = nasalContact3250,
            temporalContact3250 = temporalContact3250,
            lateralContact3250 = lateralContact3250,
            topDominance3250 = topDominance3250,
            signedMeanDeltaPx3250 = signedMeanDeltaPx3250,
            signedMedianDeltaPx3250 = signedMedianDeltaPx3250,
            signedP90AbsDeltaPx3250 = signedP90AbsDeltaPx3250,
            score3250 = score3250,
            accepted3250 = accepted3250,
            reason3250 = reason3250
        )
    }

    private fun downsamplePoints3250(
        pts3250: List<PointF>,
        maxPts3250: Int
    ): List<PointF> {
        if (pts3250.size <= maxPts3250) return pts3250

        val step3250 = (pts3250.size.toFloat() / maxPts3250.toFloat()).coerceAtLeast(1f)
        val out3250 = ArrayList<PointF>()
        var i3250 = 0f

        while (i3250 < pts3250.size) {
            out3250 += pts3250[i3250.toInt().coerceIn(0, pts3250.lastIndex)]
            i3250 += step3250
        }

        return out3250
    }

    private fun distToPolylineSamples3250(
        p3250: PointF,
        poly3250: List<PointF>
    ): Float {
        var best3250 = Float.POSITIVE_INFINITY
        val step3250 = if (poly3250.size > 360) 2 else 1
        var i3250 = 0

        while (i3250 < poly3250.size) {
            val q3250 = poly3250[i3250]
            val d3250 = hypot(p3250.x - q3250.x, p3250.y - q3250.y)
            if (d3250 < best3250) best3250 = d3250
            i3250 += step3250
        }

        return best3250
    }

    private fun percentileSorted3250(
        sorted3250: List<Float>,
        p3250: Float
    ): Float {
        if (sorted3250.isEmpty()) return Float.NaN

        val idx3250 = ((sorted3250.size - 1) * p3250)
            .toInt()
            .coerceIn(0, sorted3250.lastIndex)

        return sorted3250[idx3250]
    }

    private fun sectorPointRatio3250(
        angles3250: List<Float>,
        start3250: Float,
        end3250: Float
    ): Float {
        if (angles3250.isEmpty()) return 0f

        val n3250 = angles3250.count {
            if (start3250 <= end3250) {
                it in start3250..end3250
            } else {
                it >= start3250 || it <= end3250
            }
        }

        return n3250.toFloat() / angles3250.size.toFloat()
    }
    private fun nearestPointOnPolylineSamples3250(
        p3250: PointF,
        poly3250: List<PointF>
    ): PointF? {
        if (poly3250.isEmpty()) return null

        var best3250: PointF? = null
        var bestDist3250 = Float.POSITIVE_INFINITY

        val step3250 = if (poly3250.size > 360) 2 else 1
        var i3250 = 0

        while (i3250 < poly3250.size) {
            val q3250 = poly3250[i3250]
            val d3250 = hypot(p3250.x - q3250.x, p3250.y - q3250.y)

            if (d3250 < bestDist3250) {
                bestDist3250 = d3250
                best3250 = q3250
            }

            i3250 += step3250
        }

        return best3250
    }
    private fun fmt13250(v3250: Float?): String = if (v3250 != null && v3250.isFinite()) String.format(Locale.US, "%.1f", v3250) else "NaN"
    private fun fmt33250(v3250: Float?): String = if (v3250 != null && v3250.isFinite()) String.format(Locale.US, "%.3f", v3250) else "NaN"
}
