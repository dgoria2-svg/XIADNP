package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object FilSeedBuilder3250 {
    private const val TAG = "FilSeedBuilder3250"

    fun fromObservedSeed3250(seed3250: EyeSeed3250): EyeSeed3250 = seed3250

    fun buildObservedRimSeed3250(
        eyeLabel3250: DnpEyeLabel3250,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filGeomLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        pxPerMmGuess3250: Float,
        filHboxMm3250: Double,
        filVboxMm3250: Double,
        pupilLocal3250: PointF? = null,
        semanticGuide3250: SemanticSeedGuide3250? = null
    ): EyeSeed3250 {
        val eyeWire3250 = eyeLabel3250.wireName3250
        val fallbackBox3250 = bboxOf3250(filGeomLocal3250)
            ?: RectF(roiW3250 * 0.25f, roiH3250 * 0.25f, roiW3250 * 0.75f, roiH3250 * 0.75f)
        val fallbackCenter3250 = rectCenter3250(fallbackBox3250) ?: PointF(roiW3250 * 0.5f, roiH3250 * 0.5f)
        val hboxMm3250 = filHboxMm3250.toFloat().takeIf { it.isFinite() && it > 1f } ?: 55f
        val vboxMm3250 = filVboxMm3250.toFloat().takeIf { it.isFinite() && it > 1f } ?: 45f
        val pxGuess3250 = pxPerMmGuess3250.takeIf { it.isFinite() && it > 0.1f }
            ?: (fallbackBox3250.width() / hboxMm3250).takeIf { it.isFinite() && it > 0.1f }
            ?: 1f
        val seedCorridorPx3250 = max(18f, min(roiW3250, roiH3250).toFloat() * 0.075f)
        val expectedRatio3250 = (vboxMm3250 / hboxMm3250).takeIf { it.isFinite() && it > 0f } ?: 0.80f
        val semanticClassifications3250 = rawPolys3250.mapIndexed { idx3250, poly3250 ->
            classifySeedPolylineBySemanticEyeglass3250(
                id3250 = idx3250,
                poly3250 = poly3250,
                semanticGuide3250 = semanticGuide3250
            )
        }
        semanticClassifications3250.forEach { classification3250 ->
            Log.d(
                TAG,
                "SEED_SEMANTIC_POLY3250[$eyeWire3250] id=${classification3250.id3250} " +
                    "state=${classification3250.state3250} eyeglassFrac=${fmt33250(classification3250.eyeglassFrac3250)} " +
                    "protectFrac=${fmt33250(classification3250.protectFrac3250)} boundaryFrac=${fmt33250(classification3250.boundaryFrac3250)} " +
                    "bandFrac=${fmt33250(classification3250.bandFrac3250)} interiorFrac=${fmt33250(classification3250.interiorFrac3250)} " +
                    "outsideFrac=${fmt33250(classification3250.outsideFrac3250)} pointCount=${classification3250.pointCount3250} " +
                    "arcLen=${fmt13250(classification3250.arcLen3250)} reason=${classification3250.reason3250}"
            )
        }
        val authorityStates3250 = rawPolys3250.zip(semanticClassifications3250).map { (poly3250, semantic3250) ->
            semanticAuthorityForSeed3250(poly3250, semantic3250, roiW3250, roiH3250)
        }
        val rimStructural3250 = rawPolys3250.zip(authorityStates3250)
            .filter { it.second == InnerSeedAuthorityState3250.INNER_VALIDATED_FOR_SEED }
            .map { it.first }
        val semanticRejectedPolys3250 = rawPolys3250.zip(semanticClassifications3250)
            .filter {
                it.second.state3250 != SeedSemanticState3250.SEMANTIC_ARO_INNER_CONFIRMED &&
                    it.second.state3250 != SeedSemanticState3250.SEMANTIC_ARO_OBSERVED
            }
            .map { it.first }
        val structuralRejectedFarSeed3250 =
            authorityStates3250.count { it == InnerSeedAuthorityState3250.EXTERIOR_REJECTED || it == InnerSeedAuthorityState3250.UNKNOWN_REJECTED }
        val semanticAroPolys3250 = rimStructural3250
        val observedHole3250 = ObservedHoleBuilder3250.build3250(
            eyeLabel3250 = eyeLabel3250,
            semanticAroPolys3250 = semanticAroPolys3250,
            rejectedPolys3250 = semanticRejectedPolys3250.size,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            expectedFilBox3250 = fallbackBox3250
        )
        val observedArcPolys3250 = observedHole3250.observedArcPolys3250
        val strongInnerPolys3250 = observedHole3250.strongInnerPolys3250
        val semanticScalePolys3250 = observedHole3250.scaleAuthorityPolys3250
        val wallAuthority3250 = WallAuthority3250(
            leftWallFound3250 = false,
            rightWallFound3250 = false,
            wallCount3250 = 0,
            innerWidthPx3250 = Float.NaN,
            leftInnerX3250 = Float.NaN,
            rightInnerX3250 = Float.NaN,
            centerX3250 = Float.NaN,
            centerY3250 = Float.NaN,
            yOverlapTop3250 = Float.NaN,
            yOverlapBottom3250 = Float.NaN,
            geometryAuthority3250 = false
        )
        val scanlineAuthority3250 = SeedInnerScanlineAuthority3250.build3250(
            side3250 = eyeWire3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            filPtsLocal3250 = filGeomLocal3250,
            rawPolys3250 = rawPolys3250,
            filHboxInnerMm3250 = hboxMm3250,
            semanticGuide3250 = semanticGuide3250,
            seedCenter3250 = fallbackCenter3250
        )
        val seedOrigin3250 = if (
            scanlineAuthority3250.valid &&
            scanlineAuthority3250.centerX.isFinite() &&
            scanlineAuthority3250.centerY.isFinite()
        ) {
            PointF(scanlineAuthority3250.centerX, scanlineAuthority3250.centerY)
        } else {
            fallbackCenter3250
        }

        val hasArc3250 = scanlineAuthority3250.valid

        val pxmmFromScanline3250 = if (
            scanlineAuthority3250.valid &&
            scanlineAuthority3250.pxPerMmInnerGuess.isFinite() &&
            scanlineAuthority3250.pxPerMmInnerGuess > 0.1f
        ) {
            scanlineAuthority3250.pxPerMmInnerGuess
        } else {
            Float.NaN
        }
        val pxmmFromWalls3250 = Float.NaN
        val seedScaleSource3250 = when {
            scanlineAuthority3250.valid && pxmmFromScanline3250.isFinite() && pxmmFromScanline3250 > 0.1f ->
                "INNER_SCANLINE_WIDTH_SEED"
            else ->
                "NO_SEED"
        }
        val seedPxmmVisual3250 = when (seedScaleSource3250) {
            "INNER_SCANLINE_WIDTH_SEED" -> pxmmFromScanline3250
            else -> Float.NaN
        }
        val pxPerMmSeed3250 = if (seedScaleSource3250 == "INNER_SCANLINE_WIDTH_SEED") {
            seedPxmmVisual3250
        } else {
            Float.NaN
        }
        val scaleFromSeed3250 = when {
            seedPxmmVisual3250.isFinite() && seedPxmmVisual3250 > 0f -> seedPxmmVisual3250 / pxGuess3250
            else -> 1f
        }
        val principalDirectEvidence3250 = rawPolys3250.size == 1 && scanlineAuthority3250.valid
        val observedArcPolysForMatch3250 = if (principalDirectEvidence3250) rawPolys3250 else observedArcPolys3250
        val lateralYAuthority3250 = computeSeedYLateralAuthority3250(
            side3250 = eyeWire3250,
            principalDirect3250 = principalDirectEvidence3250,
            observedPolys3250 = observedArcPolysForMatch3250,
            filGeomLocal3250 = filGeomLocal3250,
            origin3250 = seedOrigin3250,
            scaleFactor3250 = scaleFromSeed3250
        )
        val initialMatch3250 = matchFilToObservedArc3250(
            filGeomLocal3250 = filGeomLocal3250,
            observedArcPolys3250 = observedArcPolysForMatch3250,
            origin3250 = seedOrigin3250,
            semanticGuide3250 = semanticGuide3250,
            scaleFactor3250 = scaleFromSeed3250,
            rotDeg3250 = 0f,
            dx3250 = 0f,
            dy3250 = lateralYAuthority3250.dyApplied3250
        )
        val arcMatch3250 = localInnerStructureMatch3250(
            filGeomLocal3250 = filGeomLocal3250,
            observedArcPolys3250 = observedArcPolysForMatch3250,
            origin3250 = seedOrigin3250,
            semanticGuide3250 = semanticGuide3250,
            baseScaleFactor3250 = scaleFromSeed3250,
            initial3250 = initialMatch3250,
            enabled3250 = scanlineAuthority3250.valid && observedArcPolysForMatch3250.isNotEmpty()
        )
        val seedFilLocal3250 = if (filGeomLocal3250.isEmpty() || !hasArc3250) {
            emptyList()
        } else {
            transformFil3250(
                filGeomLocal3250 = filGeomLocal3250,
                origin3250 = seedOrigin3250,
                scaleFactor3250 = arcMatch3250.scaleFactor3250,
                rotDeg3250 = arcMatch3250.rotDeg3250,
                dx3250 = arcMatch3250.dx3250,
                dy3250 = arcMatch3250.dy3250
            )
        }
        val seedBox3250 = if (scanlineAuthority3250.valid) {
            clampRectF3250(
                bboxOf3250(seedFilLocal3250) ?: RectF(seedOrigin3250.x, seedOrigin3250.y, seedOrigin3250.x, seedOrigin3250.y),
                roiW3250,
                roiH3250
            )
        } else {
            RectF(seedOrigin3250.x, seedOrigin3250.y, seedOrigin3250.x, seedOrigin3250.y)
        }
        val seedCenter3250 = PointF(seedOrigin3250.x + arcMatch3250.dx3250, seedOrigin3250.y + arcMatch3250.dy3250)
        val officialScaleSource3250 = if (seedScaleSource3250 == "INNER_SCANLINE_WIDTH_SEED") {
            "inner_scanline_width_seed"
        } else {
            "NO_SCALE_AUTHORITY"
        }
        val metricOfficial3250 = false
        val scaleSource3250 = seedScaleSource3250
        val scaleReason3250 = when (seedScaleSource3250) {
            "INNER_SCANLINE_WIDTH_SEED" -> "scanline_inner_hits_nasal_temporal_width"
            else -> "no_inner_scanline_authority"
        }
        val marginX3250 = max(8f, seedBox3250.width() * 0.14f)
        val marginY3250 = max(8f, seedBox3250.height() * 0.14f)
        val searchWindow3250 = clampRectF3250(expandRectF3250(seedBox3250, marginX3250, marginY3250), roiW3250, roiH3250)
        val insideWindow3250 = rawPolys3250.count { poly3250 ->
            bboxOf3250(poly3250.pointsLocal)?.let { rectsIntersect3250(it, searchWindow3250) } == true
        }
        val outsideRejected3250 = (rawPolys3250.size - insideWindow3250).coerceAtLeast(0)
        val windowTooLarge3250 = rawPolys3250.size > 20 && insideWindow3250 >= rawPolys3250.size
        val seedValid3250 = scanlineAuthority3250.valid &&
            seedCenter3250.x.isFinite() &&
            seedCenter3250.y.isFinite() &&
            seedCenter3250.x in 0f..roiW3250.toFloat() &&
            seedCenter3250.y in 0f..roiH3250.toFloat() &&
            !windowTooLarge3250 &&
            hasArc3250 &&
            seedFilLocal3250.size >= 8
        val usedInnerSeedScale3250 = false
        val usedScanlineSeedScale3250 = seedScaleSource3250 == "INNER_SCANLINE_WIDTH_SEED"
        val source3250 = if (usedScanlineSeedScale3250) {
            "inner_scanline_width_seed"
        } else {
            "no_seed"
        }
        val rejectReason3250 = when {
            windowTooLarge3250 -> "window_too_large"
            !scanlineAuthority3250.valid -> scanlineAuthority3250.reason
            !hasArc3250 -> "no_inner_scanline_authority"
            !seedValid3250 -> "center_outside_roi"
            !usedScanlineSeedScale3250 -> "NO_SCALE_AUTHORITY"
            else -> "ok"
        }
        val officialEvidenceCandidatePolys3250 = if (principalDirectEvidence3250) {
            rawPolys3250
        } else if (scanlineAuthority3250.valid) {
            scanlineAuthority3250.evidencePolys3250
        } else {
            emptyList()
        }
        if (principalDirectEvidence3250 && scanlineAuthority3250.evidencePolys3250.size > 1) {
            Log.w(
                TAG,
                "SEED_FRAGMENTATION_BUG3250[$eyeWire3250] reason=principal_was_refragmented_after_connectivity " +
                    "inputPrincipal=1 scanlineSegments=${scanlineAuthority3250.evidencePolys3250.size} " +
                    "action=pass_principal_direct_to_arcfit"
            )
        }
        Log.d(
            TAG,
            "PRINCIPAL_INNER_TO_ARCFIT3250[$eyeWire3250] inputPrincipal=${rawPolys3250.size} " +
                "passedDirect=$principalDirectEvidence3250 splitAfterPrincipal=false " +
                "scanlineUsedForScaleOnly=${principalDirectEvidence3250 && scanlineAuthority3250.valid}"
        )
        val artificialEvidenceDetected3250 = !principalDirectEvidence3250 &&
            officialEvidenceCandidatePolys3250.isNotEmpty() &&
            scanlineAuthority3250.segmentRefs3250.none { it.decision3250 == "USE" }
        val officialEvidencePolys3250 = if (artificialEvidenceDetected3250) {
            Log.e(
                TAG,
                "SEED_EVIDENCE_BUG3250[$eyeWire3250] artificial_evidence_detected " +
                    "rawPolys=${rawPolys3250.size} officialEvidencePolys=${officialEvidenceCandidatePolys3250.size} " +
                    "artificialPolylineFromHits=true innerHitsConvertedToPolyline=true action=drop_official_evidence"
            )
            emptyList()
        } else {
            officialEvidenceCandidatePolys3250
        }
        val evidenceSource3250 = when {
            principalDirectEvidence3250 && officialEvidencePolys3250.isNotEmpty() -> "principal_inner_structure_direct"
            officialEvidencePolys3250.isNotEmpty() -> "original_segments_from_inner_hit_polyIds"
            scanlineAuthority3250.valid -> "none_no_safe_segments"
            else -> "none_no_seed_authority"
        }
        val observedDebugBox3250 = observedHole3250.bboxDebugOnly3250
        val observedRawW3250 = observedDebugBox3250?.width() ?: Float.NaN
        val observedRawH3250 = observedDebugBox3250?.height() ?: Float.NaN
        val ratioObserved3250 = if (observedRawW3250.isFinite() && observedRawW3250 > 0f) observedRawH3250 / observedRawW3250 else Float.NaN
        val ratioOk3250 = ratioObserved3250.isFinite() && ratioObserved3250 in (expectedRatio3250 * 0.72f)..(expectedRatio3250 * 1.32f)
        val usedRawTopBottom3250 = false
        val usedInferredHeight3250 = false
        val pxmmCandidate3250 = pxmmFromScanline3250
        Log.d(
            TAG,
            "OBSERVED_RIM_SEED_BOX3250[$eyeWire3250] rawPolys=${rawPolys3250.size} " +
                "rimStructuralPolys=${rimStructural3250.size} left=${fmt13250(seedBox3250.left)} " +
                "right=${fmt13250(seedBox3250.right)} top=${fmt13250(seedBox3250.top)} bottom=${fmt13250(seedBox3250.bottom)} " +
                "observedW=${fmt13250(seedBox3250.width())} observedH=${fmt13250(seedBox3250.height())} " +
                "center=${formatPointF3250(seedCenter3250)} pxPerMmSeed=${fmt33250(seedPxmmVisual3250)} " +
                "seedCorridorPx=${fmt13250(seedCorridorPx3250)} rejectedFarSeed=$structuralRejectedFarSeed3250 source=$source3250"
        )
        Log.d(
            TAG,
            "INNER_SEED_AUTHORITY3250[$eyeWire3250] inputPolys=${rawPolys3250.size} " +
                "innerSeed=${authorityStates3250.count { it == InnerSeedAuthorityState3250.INNER_VALIDATED_FOR_SEED }} " +
                "innerWeakDebug=${authorityStates3250.count { it == InnerSeedAuthorityState3250.INNER_WEAK_DEBUG }} " +
                "outerRejected=${authorityStates3250.count { it == InnerSeedAuthorityState3250.OUTER_REJECTED }} " +
                "interiorRejected=${authorityStates3250.count { it == InnerSeedAuthorityState3250.INTERIOR_REJECTED }} " +
                "exteriorRejected=${authorityStates3250.count { it == InnerSeedAuthorityState3250.EXTERIOR_REJECTED }} " +
                "unknownRejected=${authorityStates3250.count { it == InnerSeedAuthorityState3250.UNKNOWN_REJECTED }} " +
                "pxmmSeed=${fmt33250(seedPxmmVisual3250)} usedForScale=${usedInnerSeedScale3250 || usedScanlineSeedScale3250} usedForRotation=false " +
                "usedOuter=false usedInterior=false usedUnknown=false guideOk=${semanticGuide3250?.ok3250 == true} " +
                "reason=${if (usedScanlineSeedScale3250) "inner_scanline_width_authority" else if (usedInnerSeedScale3250) "semantic_width_authority" else scaleReason3250}"
        )
        Log.d(
            TAG,
            "SEED_SEMANTIC_GUIDE3250[$eyeWire3250] roi=${roiW3250}x${roiH3250} " +
                "eyeglassNZ=${countNz3250(semanticGuide3250?.eyeglassU83250)} " +
                "protectNZ=${countNz3250(semanticGuide3250?.eyeglassProtectU83250)} " +
                "boundaryNZ=${countNz3250(semanticGuide3250?.eyeglassBoundaryU83250)} " +
                "bandNZ=${countNz3250(semanticGuide3250?.eyeglassBandU83250)} " +
                "interiorNZ=${countNz3250(semanticGuide3250?.eyeglassInteriorU83250)} " +
                "polyInput=${rawPolys3250.size} " +
                "confirmedInner=${semanticClassifications3250.count { it.state3250 == SeedSemanticState3250.SEMANTIC_ARO_INNER_CONFIRMED }} " +
                "observedAro=${semanticClassifications3250.count { it.state3250 == SeedSemanticState3250.SEMANTIC_ARO_OBSERVED }} " +
                "rejectedInterior=${semanticClassifications3250.count { it.state3250 == SeedSemanticState3250.INTERIOR_REJECTED }} " +
                "rejectedOutside=${semanticClassifications3250.count { it.state3250 == SeedSemanticState3250.OUTSIDE_REJECTED }} " +
                "unknown=${semanticClassifications3250.count { it.state3250 == SeedSemanticState3250.UNKNOWN_REJECTED }} " +
                "semanticInnerSeedPolys=${strongInnerPolys3250.size} semanticObservedPolys=${observedArcPolys3250.size} semanticRejectedPolys=${semanticRejectedPolys3250.size} " +
                "usedForSeedClassification=true edgeTouched=false usesFil=false usesSeededFil=false usesFinalFit=false skinGate=false " +
                "policy=bisenet_eyeglass_preseed_polyline_authority_no_skin_gate"
        )
        Log.d(
            TAG,
            "SEED_SCALE_AUTHORITY3250[$eyeWire3250] semanticAroPolys=${semanticAroPolys3250.size} " +
                "semanticScalePolys=${semanticScalePolys3250.size} hasHorizontalArc=${observedHole3250.hasHorizontalArc3250} " +
                "hasVerticalArc=${observedHole3250.hasVerticalArc3250} hasWidthAuthority=${observedHole3250.hasWidthAuthority3250} " +
                "hasHeightAuthority=${observedHole3250.hasHeightAuthority3250} pxmmCandidate=${fmt33250(pxmmCandidate3250)} " +
                "pxmmUsed=${fmt33250(seedPxmmVisual3250)} scaleSource=$scaleSource3250 reason=$scaleReason3250 noFallback=true"
        )
        Log.d(
            TAG,
            "OBSERVED_HOLE3250[$eyeWire3250] observedPolys=${observedHole3250.observedArcPolys3250.size} " +
                "connectedArcs=${observedHole3250.connectedArcs3250} continuityGroups=${observedHole3250.continuityGroups3250.size} " +
                "hasWidthAuthority=${observedHole3250.hasWidthAuthority3250} hasHeightAuthority=${observedHole3250.hasHeightAuthority3250} " +
                "bboxDebugOnly=${formatRectF3250(observedHole3250.bboxDebugOnly3250)} source=${observedHole3250.source3250}"
        )
        Log.d(
            TAG,
            "SEED_AUTHORITY3250[$eyeWire3250] scaleSource=$scaleSource3250 " +
                "rotationSource=LOCKED_ZERO pxmmSeed=${fmt33250(seedPxmmVisual3250)} seedRotDeg=0.0 " +
                "officialSeedPolys=${officialEvidencePolys3250.size} strongInnerPolys=${strongInnerPolys3250.size} rejectedSemanticPolys=${semanticRejectedPolys3250.size} " +
                "reason=${if (usedScanlineSeedScale3250) "inner_scanline_width_authority" else if (usedInnerSeedScale3250) "semantic_width_authority" else scaleReason3250}"
        )
        Log.d(
            TAG,
            "OBSERVED_RIM_SEED_BOX_SANITY3250[$eyeWire3250] " +
                "observedW=${fmt13250(observedRawW3250)} observedH=${fmt13250(observedRawH3250)} " +
                "expectedHFromW=${fmt13250(observedRawW3250 * expectedRatio3250)} " +
                "ratioObserved=${fmt33250(ratioObserved3250)} ratioExpected=${fmt33250(expectedRatio3250)} " +
                "ratioOk=$ratioOk3250 usedRawTopBottom=$usedRawTopBottom3250 usedInferredHeight=$usedInferredHeight3250"
        )
        Log.d(
            TAG,
            "SEED_SEARCH_WINDOW3250[$eyeWire3250] roi=(0,0 ${roiW3250}x${roiH3250}) " +
                "observedSeedBox=${formatRectF3250(seedBox3250)} searchWindow=${formatRectF3250(searchWindow3250)} " +
                "rawPolys=${rawPolys3250.size} insideWindow=$insideWindow3250 outsideRejected=$outsideRejected3250"
        )
        Log.d(
            TAG,
            "SEED_ARO_CONTRACT3250[$eyeWire3250] rawPolys=${rawPolys3250.size} " +
                "semanticObservedPolys=${semanticAroPolys3250.size} observedArcPolys=${observedArcPolys3250.size} " +
                "seedFitPolys=${officialEvidencePolys3250.size} " +
                "rejectedInterior=${authorityStates3250.count { it == InnerSeedAuthorityState3250.INTERIOR_REJECTED }} " +
                "rejectedOutside=${authorityStates3250.count { it == InnerSeedAuthorityState3250.EXTERIOR_REJECTED || it == InnerSeedAuthorityState3250.OUTER_REJECTED }} " +
                "legacyDropped=${(rawPolys3250.size - officialEvidencePolys3250.size).coerceAtLeast(0)} officialSource=INNER_SCANLINE_HITS noFallback=true"
        )
        Log.d(
            TAG,
            "SEED_WIDTH_WALLS3250[$eyeWire3250] leftWallFound=${wallAuthority3250.leftWallFound3250} " +
                    "rightWallFound=${wallAuthority3250.rightWallFound3250} wallCount=${wallAuthority3250.wallCount3250} " +
                    "geometryAuthority=${wallAuthority3250.geometryAuthority3250} " +
                    "innerWidthPx=${fmt13250(wallAuthority3250.innerWidthPx3250)} filHboxInnerMm=${fmt13250(hboxMm3250)} " +
                    "pxmmSeed=${fmt33250(seedPxmmVisual3250)} " +
                    "source=LEGACY_WALL_AUDIT_DISABLED_NOT_OFFICIAL"
        )

        Log.d(
            TAG,
            "INNER_WALL_GEOMETRY3250[$eyeWire3250] " +
                    "leftX=${fmt13250(wallAuthority3250.leftInnerX3250)} " +
                    "rightX=${fmt13250(wallAuthority3250.rightInnerX3250)} " +
                    "widthPx=${fmt13250(wallAuthority3250.innerWidthPx3250)} " +
                    "centerX=${fmt13250(wallAuthority3250.centerX3250)} " +
                    "centerY=${fmt13250(wallAuthority3250.centerY3250)} " +
                    "yOverlapTop=${fmt13250(wallAuthority3250.yOverlapTop3250)} " +
                    "yOverlapBottom=${fmt13250(wallAuthority3250.yOverlapBottom3250)} " +
                    "geometryAuthority=${wallAuthority3250.geometryAuthority3250} " +
                    "source=disabled_not_official_no_fallback"
        )

        Log.d(
            TAG,
            "SEED_ARC_GUESS_DISABLED3250[$eyeWire3250] hasArc=$hasArc3250 initialPxmm=${fmt33250(pxGuess3250)} " +
                "testedScales=local_inner_structure bestScaleFactor=${fmt33250(arcMatch3250.scaleFactor3250)} " +
                "testedRotations=local_inner_structure bestRot=${fmt13250(arcMatch3250.rotDeg3250)} " +
                "bestDx=${fmt13250(arcMatch3250.dx3250)} bestDy=${fmt13250(arcMatch3250.dy3250)} " +
                "scoreBefore=${fmt33250(initialMatch3250.score3250)} scoreAfter=${fmt33250(arcMatch3250.score3250)} " +
                "accepted=${arcMatch3250.accepted3250} metricOfficial=false reason=local_inner_structure_match_no_fallback"
        )
        Log.d(
            TAG,
            "SEED_SCALE_SPLIT3250[$eyeWire3250] seedPxmm=${fmt33250(seedPxmmVisual3250)} " +
                "seedScaleSource=$seedScaleSource3250 officialPxmm=NaN officialScaleSource=$officialScaleSource3250 " +
                "metricOfficial=$metricOfficial3250 metricStatus=NO_SCALE_AUTHORITY"
        )
        Log.d(
            TAG,
            "OBSERVED_ARC_FIT_SEED3250[$eyeWire3250] observedPolys=${observedArcPolys3250.size} " +
                "seedPxmm=${fmt33250(seedPxmmVisual3250)} dx=${fmt13250(arcMatch3250.dx3250)} " +
                "dy=${fmt13250(arcMatch3250.dy3250)} rot=${fmt13250(arcMatch3250.rotDeg3250)} " +
                "scaleDelta=${fmt33250((arcMatch3250.scaleFactor3250 / scaleFromSeed3250.coerceAtLeast(0.0001f)) - 1f)} score=${fmt33250(arcMatch3250.score3250)} " +
                "coverage=${fmt33250(arcMatch3250.coverage3250)} medianDist=${fmt13250(arcMatch3250.medianDist3250)} " +
                "p90Dist=${fmt13250(arcMatch3250.p90Dist3250)} accepted=${arcMatch3250.accepted3250} " +
                "fitOnly=true metricOfficial=false"
        )
        val seedOriginSource3250 = if (scanlineAuthority3250.valid) {
            "inner_scanline_width"
        } else {
            "no_official_seed_origin"
        }
        Log.d(
            TAG,
            "SEED_ORIGIN_LOCK3250[$eyeWire3250] originX=${fmt13250(seedOrigin3250.x)} " +
                    "originY=${fmt13250(seedOrigin3250.y)} originSource=$seedOriginSource3250 " +
                    "wallCenterX=${fmt13250(wallAuthority3250.centerX3250)} " +
                    "wallCenterY=${fmt13250(wallAuthority3250.centerY3250)} " +
                    "geometryAuthority=${wallAuthority3250.geometryAuthority3250} " +
                    "reusedBySeed=true reusedByArcFit=true reusedByRender=true " +
                    "targetBoxUsedAsTruth=false bboxUsedAsTruth=false candidateBoxUsedAsTruth=false"
        )
        Log.d(
            TAG,
            "SEED_Y_AUTHORITY_CONTRACT3250[$eyeWire3250] usesBboxY=false usesTargetBoxY=false " +
                "usesFilGeomY=false usesLateralProbeY=${lateralYAuthority3250.valid3250} " +
                "usesBottomY=false reason=${lateralYAuthority3250.reason3250}"
        )
        if (
            lateralYAuthority3250.valid3250 &&
            abs(lateralYAuthority3250.dyApplied3250) > 0.5f &&
            abs(arcMatch3250.dy3250) <= 0.5f
        ) {
            Log.e(
                TAG,
                "SEED_DY_NOT_APPLIED_BUG3250[$eyeWire3250] dySeed=${fmt13250(lateralYAuthority3250.dyApplied3250)} " +
                    "arcFitSeedDy=${fmt13250(arcMatch3250.dy3250)} reason=dy_seed_was_computed_but_not_forwarded"
            )
        }
        Log.d(
            TAG,
            "SEED_TO_ARCFIT_CONTRACT3250[$eyeWire3250] seedSource=$source3250 pxmmSource=$seedScaleSource3250 " +
                "centerSource=$seedOriginSource3250 authority=${if (principalDirectEvidence3250) "principal_inner_structure_direct" else "inner_sector_segments"} evidenceSource=$evidenceSource3250 inputPolysBefore=${rawPolys3250.size} " +
                "inputPolysAfter=${officialEvidencePolys3250.size} innerHitsUsed=${scanlineAuthority3250.innerHits.size} " +
                "rawPolys=${rawPolys3250.size} officialEvidencePolys=${officialEvidencePolys3250.size} " +
                "polyIdsTouched=${scanlineAuthority3250.polyIdsTouched3250.sorted().joinToString("|")} " +
                "artificialPolylineFromHits=false innerHitsConvertedToPolyline=false " +
                "rawPolysAsInner=${principalDirectEvidence3250} fullMixedPolyPassed=false " +
                "outerIgnored=true bboxUsedAsTruth=false candidateBoxUsedAsTruth=false targetBoxUsedAsTruth=false noFallback=true"
        )
        if (windowTooLarge3250) {
            Log.w(
                TAG,
                "SEED_WINDOW_NOT_REDUCING3250[$eyeWire3250] rawPolys=${rawPolys3250.size} " +
                    "insideWindow=$insideWindow3250 outsideRejected=$outsideRejected3250 reason=window_too_large"
            )
        }
        return EyeSeed3250(
            eyeLabel3250 = eyeLabel3250,
            filLocal3250 = seedFilLocal3250,
            center3250 = seedCenter3250,
            seedBox3250 = seedBox3250,
            searchWindow3250 = searchWindow3250,
            pxPerMmSeed3250 = pxPerMmSeed3250,
            evidencePolys3250 = officialEvidencePolys3250,
            rimStructuralPolys3250 = officialEvidencePolys3250.size,
            insideWindow3250 = insideWindow3250,
            outsideRejected3250 = outsideRejected3250,
            seedScaleSource3250 = seedScaleSource3250,
            officialScaleSource3250 = officialScaleSource3250,
            metricOfficial3250 = metricOfficial3250,
            fitDx3250 = arcMatch3250.dx3250,
            fitDy3250 = arcMatch3250.dy3250,
            fitRotDeg3250 = arcMatch3250.rotDeg3250,
            fitScaleDelta3250 = (arcMatch3250.scaleFactor3250 / scaleFromSeed3250.coerceAtLeast(0.0001f)) - 1f,
            fitScore3250 = arcMatch3250.score3250,
            fitCoverage3250 = arcMatch3250.coverage3250,
            fitMedianDist3250 = arcMatch3250.medianDist3250,
            fitP90Dist3250 = arcMatch3250.p90Dist3250,
            valid3250 = seedValid3250,
            source3250 = source3250,
            reason3250 = rejectReason3250
        )
    }

    private enum class InnerSeedAuthorityState3250 {
        INNER_VALIDATED_FOR_SEED,
        INNER_WEAK_DEBUG,
        OUTER_REJECTED,
        INTERIOR_REJECTED,
        EXTERIOR_REJECTED,
        UNKNOWN_REJECTED
    }

    private data class WallAuthority3250(
        val leftWallFound3250: Boolean,
        val rightWallFound3250: Boolean,
        val wallCount3250: Int,
        val innerWidthPx3250: Float,
        val leftInnerX3250: Float,
        val rightInnerX3250: Float,
        val centerX3250: Float,
        val centerY3250: Float,
        val yOverlapTop3250: Float,
        val yOverlapBottom3250: Float,
        val geometryAuthority3250: Boolean
    )

    private data class ArcMatch3250(
        val scaleFactor3250: Float,
        val rotDeg3250: Float,
        val dx3250: Float,
        val dy3250: Float,
        val score3250: Float,
        val coverage3250: Float,
        val medianDist3250: Float,
        val p90Dist3250: Float,
        val accepted3250: Boolean
    )

    private data class SeedYLateralAuthority3250(
        val valid3250: Boolean,
        val probeCount3250: Int,
        val acceptedCount3250: Int,
        val medianGapY3250: Float,
        val madGapY3250: Float,
        val dyApplied3250: Float,
        val reason3250: String
    )

    private fun matchFilToObservedArc3250(
        filGeomLocal3250: List<PointF>,
        observedArcPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        origin3250: PointF,
        semanticGuide3250: SemanticSeedGuide3250?,
        scaleFactor3250: Float,
        rotDeg3250: Float,
        dx3250: Float,
        dy3250: Float
    ): ArcMatch3250 {
        val observedPts3250 = downsamplePoints3250(observedArcPolys3250.flatMap { it.pointsLocal }, 240)
        val fittedFil3250 = transformFil3250(filGeomLocal3250, origin3250, scaleFactor3250, rotDeg3250, dx3250, dy3250)
        val filPts3250 = downsamplePoints3250(fittedFil3250, 220)
        if (observedPts3250.isEmpty() || filPts3250.isEmpty()) {
            return ArcMatch3250(scaleFactor3250, rotDeg3250, dx3250, dy3250, -999f, 0f, 999f, 999f, false)
        }
        val obsDists3250 = observedPts3250.map { nearestDist3250(it, filPts3250) }
        val filDists3250 = filPts3250.map { nearestDist3250(it, observedPts3250) }
        val coverage3250 = obsDists3250.count { it <= 10f }.toFloat() / obsDists3250.size.coerceAtLeast(1).toFloat()
        val median3250 = medianFloat3250(obsDists3250)
        val p903250 = percentileFloat3250(obsDists3250, 0.90f)
        val filMedian3250 = medianFloat3250(filDists3250)
        val protectFrac3250 = protectFraction3250(filPts3250, semanticGuide3250)
        val singleLinePenalty3250 = if (observedArcPolys3250.size < 2) 0.18f else 0f
        val protectPenalty3250 = if (protectFrac3250.isFinite()) (1f - protectFrac3250).coerceIn(0f, 1f) * 0.16f else 0f
        val transformPenalty3250 = abs(scaleFactor3250 - 1f) * 0.80f + abs(rotDeg3250) * 0.025f + hypot(dx3250, dy3250) * 0.010f
        val score3250 = coverage3250 * 1.20f -
            (median3250 / 36f).coerceAtMost(1.4f) * 0.42f -
            (p903250 / 68f).coerceAtMost(1.4f) * 0.22f -
            (filMedian3250 / 44f).coerceAtMost(1.2f) * 0.16f -
            singleLinePenalty3250 -
            protectPenalty3250 -
            transformPenalty3250
        return ArcMatch3250(scaleFactor3250, rotDeg3250, dx3250, dy3250, score3250, coverage3250, median3250, p903250, false)
    }

    private fun localInnerStructureMatch3250(
        filGeomLocal3250: List<PointF>,
        observedArcPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        origin3250: PointF,
        semanticGuide3250: SemanticSeedGuide3250?,
        baseScaleFactor3250: Float,
        initial3250: ArcMatch3250,
        enabled3250: Boolean
    ): ArcMatch3250 {
        if (!enabled3250 || observedArcPolys3250.isEmpty() || filGeomLocal3250.isEmpty()) {
            Log.d(
                TAG,
                "LOCAL_INNER_STRUCTURE_MATCH3250 enabled=$enabled3250 observedPolys=${observedArcPolys3250.size} " +
                    "candidatesTested=0 accepted=false reason=no_observed_inner_structure"
            )
            return initial3250.copy(accepted3250 = enabled3250)
        }
        val scaleDeltas3250 = floatArrayOf(1.0f, 0.985f, 1.015f, 0.970f, 1.030f)
        val rotations3250 = floatArrayOf(0f, -1.5f, 1.5f, -3f, 3f)
        val shifts3250 = floatArrayOf(0f, -4f, 4f, -8f, 8f)
        var best3250 = initial3250
        var tested3250 = 0
        for (s3250 in scaleDeltas3250) {
            val scale3250 = baseScaleFactor3250 * s3250
            for (rot3250 in rotations3250) {
                for (dx3250 in shifts3250) {
                    for (dyShift3250 in shifts3250) {
                        val dy3250 = initial3250.dy3250 + dyShift3250
                        tested3250++
                        val candidate3250 = matchFilToObservedArc3250(
                            filGeomLocal3250 = filGeomLocal3250,
                            observedArcPolys3250 = observedArcPolys3250,
                            origin3250 = origin3250,
                            semanticGuide3250 = semanticGuide3250,
                            scaleFactor3250 = scale3250,
                            rotDeg3250 = rot3250,
                            dx3250 = dx3250,
                            dy3250 = dy3250
                        )
                        if (candidate3250.score3250 > best3250.score3250) {
                            best3250 = candidate3250
                        }
                    }
                }
            }
        }
        val materiallyBetter3250 = best3250.score3250 > initial3250.score3250 + 0.012f ||
            best3250.medianDist3250 < initial3250.medianDist3250 - 1.5f
        val applied3250 = if (materiallyBetter3250) best3250 else initial3250
        Log.d(
            TAG,
            "LOCAL_INNER_STRUCTURE_MATCH3250 observedPolys=${observedArcPolys3250.size} candidatesTested=$tested3250 " +
                "baseScale=${fmt33250(baseScaleFactor3250)} bestScale=${fmt33250(best3250.scaleFactor3250)} " +
                "bestDx=${fmt13250(best3250.dx3250)} bestDy=${fmt13250(best3250.dy3250)} bestRot=${fmt13250(best3250.rotDeg3250)} " +
                "scoreBefore=${fmt33250(initial3250.score3250)} scoreAfter=${fmt33250(best3250.score3250)} " +
                "medianBefore=${fmt13250(initial3250.medianDist3250)} medianAfter=${fmt13250(best3250.medianDist3250)} " +
                "accepted=$materiallyBetter3250 appliedToSeed=true source=principal_inner_structure_local_match"
        )
        return applied3250.copy(accepted3250 = true)
    }

    private fun computeSeedYLateralAuthority3250(
        side3250: String,
        principalDirect3250: Boolean,
        observedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filGeomLocal3250: List<PointF>,
        origin3250: PointF,
        scaleFactor3250: Float
    ): SeedYLateralAuthority3250 {
        if (!principalDirect3250 || observedPolys3250.isEmpty() || filGeomLocal3250.size < 4) {
            Log.d(
                TAG,
                "SEED_Y_LATERAL_AUTHORITY3250[$side3250] probeCount=0 acceptedCount=0 medianGapY=NaN madGapY=NaN " +
                    "centerYOld=${fmt13250(origin3250.y)} centerYNew=${fmt13250(origin3250.y)} dyApplied=0.0 " +
                    "source=LATERAL_X_PROBE bottomUsed=false valid=false reason=no_principal_inner_structure"
            )
            return SeedYLateralAuthority3250(false, 0, 0, Float.NaN, Float.NaN, 0f, "no_principal_inner_structure")
        }
        val baseFil3250 = transformFil3250(
            filGeomLocal3250 = filGeomLocal3250,
            origin3250 = origin3250,
            scaleFactor3250 = scaleFactor3250,
            rotDeg3250 = 0f,
            dx3250 = 0f,
            dy3250 = 0f
        )
        val observedPts3250 = observedPolys3250.flatMap { it.pointsLocal }
        val box3250 = bboxOf3250(observedPts3250)
        if (box3250 == null || observedPts3250.size < 8) {
            Log.d(
                TAG,
                "SEED_Y_LATERAL_AUTHORITY3250[$side3250] probeCount=${observedPts3250.size} acceptedCount=0 medianGapY=NaN madGapY=NaN " +
                    "centerYOld=${fmt13250(origin3250.y)} centerYNew=${fmt13250(origin3250.y)} dyApplied=0.0 " +
                    "source=LATERAL_X_PROBE bottomUsed=false valid=false reason=insufficient_observed_points"
            )
            return SeedYLateralAuthority3250(false, observedPts3250.size, 0, Float.NaN, Float.NaN, 0f, "insufficient_observed_points")
        }
        val yMin3250 = box3250.top + box3250.height() * 0.16f
        val yMax3250 = box3250.bottom - box3250.height() * 0.16f
        val halfWidth3250 = max(1f, box3250.width() * 0.5f)
        val lateralMinDx3250 = max(18f, halfWidth3250 * 0.42f)
        val candidates3250 = observedPts3250
            .filter { it.y in yMin3250..yMax3250 && abs(it.x - origin3250.x) >= lateralMinDx3250 }
            .sortedBy { it.x }
        val step3250 = max(1, candidates3250.size / 48)
        val sampled3250 = candidates3250.filterIndexed { idx3250, _ -> idx3250 % step3250 == 0 }.take(64)
        val acceptedGaps3250 = ArrayList<Float>()
        sampled3250.forEachIndexed { idx3250, p3250 ->
            val intersections3250 = intersectPolylineAtX3250(baseFil3250, p3250.x)
            val yFil3250 = intersections3250.minByOrNull { abs(it - p3250.y) }
            val sector3250 = when {
                p3250.x < origin3250.x -> "left_lateral"
                p3250.x > origin3250.x -> "right_lateral"
                else -> "center"
            }
            val gapY3250 = if (yFil3250 != null) p3250.y - yFil3250 else Float.NaN
            val accepted3250 = yFil3250 != null && gapY3250.isFinite() && abs(gapY3250) <= 32f
            if (accepted3250) acceptedGaps3250 += gapY3250
            Log.d(
                TAG,
                "SEED_Y_LATERAL_PROBE3250[$side3250] side=$side3250 xProbe=${fmt13250(p3250.x)} " +
                    "yDetected=${fmt13250(p3250.y)} yFil=${fmt13250(yFil3250 ?: Float.NaN)} gapY=${fmt13250(gapY3250)} " +
                    "sector=$sector3250 accepted=$accepted3250 rejectReason=${if (accepted3250) "ok" else if (yFil3250 == null) "no_fil_intersection_at_x" else "gap_outlier_pre"} probeIndex=$idx3250"
            )
        }
        val median3250 = medianFloat3250(acceptedGaps3250)
        val mad3250 = medianFloat3250(acceptedGaps3250.map { abs(it - median3250) })
        val robustGaps3250 = acceptedGaps3250.filter {
            val gate3250 = max(4.5f, mad3250 * 2.5f)
            abs(it - median3250) <= gate3250
        }
        val robustMedian3250 = medianFloat3250(robustGaps3250)
        val robustMad3250 = medianFloat3250(robustGaps3250.map { abs(it - robustMedian3250) })
        val valid3250 = sampled3250.size >= 8 &&
            robustGaps3250.size >= 8 &&
            robustMedian3250.isFinite() &&
            robustMad3250.isFinite() &&
            robustMad3250 <= 10.5f &&
            abs(robustMedian3250) <= 25f
        val dy3250 = if (valid3250) robustMedian3250 else 0f
        val reason3250 = when {
            valid3250 -> "ok"
            sampled3250.size < 8 -> "insufficient_lateral_probe_count"
            robustGaps3250.size < 8 -> "insufficient_accepted_lateral_probes"
            robustMad3250.isFinite() && robustMad3250 > 10.5f -> "lateral_gap_mad_too_high"
            robustMedian3250.isFinite() && abs(robustMedian3250) > 25f -> "lateral_dy_out_of_bounds"
            else -> "invalid_lateral_gap"
        }
        Log.d(
            TAG,
            "SEED_Y_LATERAL_AUTHORITY3250[$side3250] side=$side3250 probeCount=${sampled3250.size} " +
                "acceptedCount=${robustGaps3250.size} medianGapY=${fmt13250(robustMedian3250)} madGapY=${fmt13250(robustMad3250)} " +
                "centerYOld=${fmt13250(origin3250.y)} centerYNew=${fmt13250(origin3250.y + dy3250)} dyApplied=${fmt13250(dy3250)} " +
                "source=LATERAL_X_PROBE bottomUsed=false valid=$valid3250 reason=$reason3250"
        )
        if (!valid3250 && robustMedian3250.isFinite() && abs(robustMedian3250) > 25f) {
            Log.w(
                TAG,
                "SEED_Y_BUG3250[$side3250] centerYOld=${fmt13250(origin3250.y)} " +
                    "centerYCandidate=${fmt13250(origin3250.y + robustMedian3250)} dyCandidate=${fmt13250(robustMedian3250)} " +
                    "notAppliedReason=$reason3250"
            )
        }
        return SeedYLateralAuthority3250(valid3250, sampled3250.size, robustGaps3250.size, robustMedian3250, robustMad3250, dy3250, reason3250)
    }

    private fun intersectPolylineAtX3250(points3250: List<PointF>, x3250: Float): List<Float> {
        if (points3250.size < 2 || !x3250.isFinite()) return emptyList()
        val out3250 = ArrayList<Float>()
        for (i3250 in 1 until points3250.size) {
            val a3250 = points3250[i3250 - 1]
            val b3250 = points3250[i3250]
            val minX3250 = min(a3250.x, b3250.x)
            val maxX3250 = max(a3250.x, b3250.x)
            if (x3250 < minX3250 || x3250 > maxX3250) continue
            val dx3250 = b3250.x - a3250.x
            if (abs(dx3250) < 0.001f) continue
            val t3250 = ((x3250 - a3250.x) / dx3250).coerceIn(0f, 1f)
            out3250 += a3250.y + (b3250.y - a3250.y) * t3250
        }
        return out3250
    }

    private fun transformFil3250(
        filGeomLocal3250: List<PointF>,
        origin3250: PointF,
        scaleFactor3250: Float,
        rotDeg3250: Float,
        dx3250: Float,
        dy3250: Float
    ): List<PointF> {
        val th3250 = Math.toRadians(rotDeg3250.toDouble())
        val ct3250 = cos(th3250).toFloat()
        val st3250 = sin(th3250).toFloat()
        return filGeomLocal3250.map { p3250 ->
            val x3250 = (p3250.x - origin3250.x) * scaleFactor3250
            val y3250 = (p3250.y - origin3250.y) * scaleFactor3250
            PointF(
                origin3250.x + (x3250 * ct3250 - y3250 * st3250) + dx3250,
                origin3250.y + (x3250 * st3250 + y3250 * ct3250) + dy3250
            )
        }
    }

    private fun downsamplePoints3250(points3250: List<PointF>, maxCount3250: Int): List<PointF> {
        if (points3250.size <= maxCount3250) return points3250
        val step3250 = max(1, points3250.size / maxCount3250)
        val out3250 = ArrayList<PointF>(maxCount3250)
        var i3250 = 0
        while (i3250 < points3250.size && out3250.size < maxCount3250) {
            out3250 += points3250[i3250]
            i3250 += step3250
        }
        return out3250
    }

    private fun nearestDist3250(p3250: PointF, points3250: List<PointF>): Float {
        var best3250 = Float.POSITIVE_INFINITY
        points3250.forEach { q3250 ->
            val d3250 = hypot(p3250.x - q3250.x, p3250.y - q3250.y)
            if (d3250 < best3250) best3250 = d3250
        }
        return best3250
    }

    private fun percentileFloat3250(values3250: List<Float>, q3250: Float): Float {
        val sorted3250 = values3250.filter { it.isFinite() }.sorted()
        if (sorted3250.isEmpty()) return 999f
        val idx3250 = ((sorted3250.size - 1) * q3250.coerceIn(0f, 1f)).roundToInt().coerceIn(0, sorted3250.lastIndex)
        return sorted3250[idx3250]
    }

    private fun protectFraction3250(points3250: List<PointF>, semanticGuide3250: SemanticSeedGuide3250?): Float {
        if (semanticGuide3250?.ok3250 != true || points3250.isEmpty()) return Float.NaN
        var samples3250 = 0
        var protect3250 = 0
        val step3250 = max(1, points3250.size / 120)
        var i3250 = 0
        while (i3250 < points3250.size) {
            val p3250 = points3250[i3250]
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 in 0 until semanticGuide3250.w3250 && y3250 in 0 until semanticGuide3250.h3250) {
                val idx3250 = y3250 * semanticGuide3250.w3250 + x3250
                if (u8At3250(semanticGuide3250.eyeglassProtectU83250, idx3250) > 0) protect3250++
            }
            samples3250++
            i3250 += step3250
        }
        return protect3250.toFloat() / samples3250.coerceAtLeast(1).toFloat()
    }

    private fun semanticAuthorityForSeed3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        semantic3250: SeedSemanticPolyline3250,
        roiW3250: Int,
        roiH3250: Int
    ): InnerSeedAuthorityState3250 {
        return when (semantic3250.state3250) {
            SeedSemanticState3250.SEMANTIC_ARO_INNER_CONFIRMED -> {
                if (isRimStructuralForSeed3250(poly3250, roiW3250, roiH3250)) {
                    InnerSeedAuthorityState3250.INNER_VALIDATED_FOR_SEED
                } else {
                    InnerSeedAuthorityState3250.UNKNOWN_REJECTED
                }
            }
            SeedSemanticState3250.SEMANTIC_ARO_OBSERVED -> {
                if (isRimStructuralForSeed3250(poly3250, roiW3250, roiH3250)) {
                    InnerSeedAuthorityState3250.INNER_VALIDATED_FOR_SEED
                } else {
                    InnerSeedAuthorityState3250.UNKNOWN_REJECTED
                }
            }
            SeedSemanticState3250.SEMANTIC_ARO_OUTER_CONFIRMED -> InnerSeedAuthorityState3250.OUTER_REJECTED
            SeedSemanticState3250.INTERIOR_REJECTED -> InnerSeedAuthorityState3250.INTERIOR_REJECTED
            SeedSemanticState3250.OUTSIDE_REJECTED -> InnerSeedAuthorityState3250.EXTERIOR_REJECTED
            SeedSemanticState3250.UNKNOWN_REJECTED -> InnerSeedAuthorityState3250.UNKNOWN_REJECTED
        }
    }

    enum class SeedSemanticState3250 {
        SEMANTIC_ARO_INNER_CONFIRMED,
        SEMANTIC_ARO_OUTER_CONFIRMED,
        SEMANTIC_ARO_OBSERVED,
        INTERIOR_REJECTED,
        OUTSIDE_REJECTED,
        UNKNOWN_REJECTED
    }

    data class SeedSemanticPolyline3250(
        val id3250: Int,
        val state3250: SeedSemanticState3250,
        val eyeglassFrac3250: Float,
        val protectFrac3250: Float,
        val boundaryFrac3250: Float,
        val bandFrac3250: Float,
        val interiorFrac3250: Float,
        val outsideFrac3250: Float,
        val pointCount3250: Int,
        val arcLen3250: Float,
        val reason3250: String
    )

    fun classifySeedPolylineBySemanticEyeglass3250(
        id3250: Int,
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        semanticGuide3250: SemanticSeedGuide3250?
    ): SeedSemanticPolyline3250 {
        fun result3250(
            state3250: SeedSemanticState3250,
            eyeglassFrac3250: Float,
            protectFrac3250: Float,
            boundaryFrac3250: Float,
            bandFrac3250: Float,
            interiorFrac3250: Float,
            outsideFrac3250: Float,
            reason3250: String
        ) = SeedSemanticPolyline3250(
            id3250 = id3250,
            state3250 = state3250,
            eyeglassFrac3250 = eyeglassFrac3250,
            protectFrac3250 = protectFrac3250,
            boundaryFrac3250 = boundaryFrac3250,
            bandFrac3250 = bandFrac3250,
            interiorFrac3250 = interiorFrac3250,
            outsideFrac3250 = outsideFrac3250,
            pointCount3250 = poly3250.pointCount,
            arcLen3250 = poly3250.perimeterPx.toFloat(),
            reason3250 = reason3250
        )

        if (semanticGuide3250?.ok3250 != true) {
            return result3250(SeedSemanticState3250.UNKNOWN_REJECTED, 0f, 0f, 0f, 0f, 0f, 1f, "semantic_guide_missing")
        }
        var samples3250 = 0
        var eyeglass3250 = 0
        var protect3250 = 0
        var boundary3250 = 0
        var band3250 = 0
        var interior3250 = 0
        var outside3250 = 0
        val pts3250 = poly3250.pointsLocal
        val step3250 = max(1, pts3250.size / 96)
        var i3250 = 0
        while (i3250 < pts3250.size) {
            val p3250 = pts3250[i3250]
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 !in 0 until semanticGuide3250.w3250 || y3250 !in 0 until semanticGuide3250.h3250) {
                outside3250++
                samples3250++
                i3250 += step3250
                continue
            }
            val idx3250 = y3250 * semanticGuide3250.w3250 + x3250
            val e3250 = u8At3250(semanticGuide3250.eyeglassU83250, idx3250) > 0
            val pProtect3250 = u8At3250(semanticGuide3250.eyeglassProtectU83250, idx3250) > 0
            val bBoundary3250 = u8At3250(semanticGuide3250.eyeglassBoundaryU83250, idx3250) > 0
            val bBand3250 = u8At3250(semanticGuide3250.eyeglassBandU83250, idx3250) > 0
            val iInterior3250 = u8At3250(semanticGuide3250.eyeglassInteriorU83250, idx3250) > 0
            if (e3250) eyeglass3250++
            if (pProtect3250) protect3250++
            if (bBoundary3250) boundary3250++
            if (bBand3250) band3250++
            if (iInterior3250) interior3250++
            if (!pProtect3250 && !bBand3250 && !e3250) {
                outside3250++
            }
            samples3250++
            i3250 += step3250
        }
        if (samples3250 <= 0) {
            return result3250(SeedSemanticState3250.UNKNOWN_REJECTED, 0f, 0f, 0f, 0f, 0f, 1f, "semantic_no_samples")
        }
        val denom3250 = samples3250.toFloat()
        val eyeglassFrac3250 = eyeglass3250 / denom3250
        val protectFrac3250 = protect3250 / denom3250
        val boundaryFrac3250 = boundary3250 / denom3250
        val bandFrac3250 = band3250 / denom3250
        val interiorFrac3250 = interior3250 / denom3250
        val outsideFrac3250 = outside3250 / denom3250
        val state3250: SeedSemanticState3250
        val reason3250: String
        when {
            interiorFrac3250 >= 0.55f && boundaryFrac3250 < 0.08f && bandFrac3250 < 0.12f -> {
                state3250 = SeedSemanticState3250.INTERIOR_REJECTED
                reason3250 = "semantic_lens_interior"
            }
            boundaryFrac3250 >= 0.10f -> {
                state3250 = SeedSemanticState3250.SEMANTIC_ARO_OBSERVED
                reason3250 = "semantic_eyeglass_boundary_observed"
            }
            bandFrac3250 >= 0.16f || (protectFrac3250 >= 0.28f && eyeglassFrac3250 >= 0.10f) -> {
                state3250 = SeedSemanticState3250.SEMANTIC_ARO_OBSERVED
                reason3250 = "semantic_eyeglass_band_observed"
            }
            outsideFrac3250 >= 0.72f || (protectFrac3250 < 0.10f && eyeglassFrac3250 < 0.08f && bandFrac3250 < 0.08f) -> {
                state3250 = SeedSemanticState3250.OUTSIDE_REJECTED
                reason3250 = "semantic_outside_eyeglass"
            }
            else -> {
                state3250 = SeedSemanticState3250.UNKNOWN_REJECTED
                reason3250 = "semantic_unknown"
            }
        }
        return result3250(
            state3250 = state3250,
            eyeglassFrac3250 = eyeglassFrac3250,
            protectFrac3250 = protectFrac3250,
            boundaryFrac3250 = boundaryFrac3250,
            bandFrac3250 = bandFrac3250,
            interiorFrac3250 = interiorFrac3250,
            outsideFrac3250 = outsideFrac3250,
            reason3250 = reason3250
        )
    }

    private fun u8At3250(src3250: ByteArray, idx3250: Int): Int =
        if (idx3250 in src3250.indices) src3250[idx3250].toInt() and 0xFF else 0

    private fun countNz3250(src3250: ByteArray?): Int {
        if (src3250 == null) return 0
        var n3250 = 0
        for (b3250 in src3250) {
            if ((b3250.toInt() and 0xFF) != 0) n3250++
        }
        return n3250
    }

    private fun isRimStructuralForSeed3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        roiW3250: Int,
        roiH3250: Int
    ): Boolean {
        val pts3250 = poly3250.pointsLocal
        if (pts3250.size < 6) return false
        val box3250 = bboxOf3250(pts3250) ?: return false
        val arc3250 = arcLengthPx3250(pts3250)
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val span3250 = max(box3250.width(), box3250.height())
        val tiny3250 = arc3250 < max(12f, roiShort3250 * 0.035f) || span3250 < max(8f, roiShort3250 * 0.025f)
        val wholeRoiTouch3250 = (box3250.left <= 1f || box3250.right >= roiW3250 - 2f) &&
            (box3250.width() > roiW3250 * 0.70f || box3250.height() > roiH3250 * 0.70f)
        return !tiny3250 && !wholeRoiTouch3250
    }

    private fun robustBoxOf3250(points3250: List<PointF>, fallback3250: RectF): RectF {
        if (points3250.size < 6) return fallback3250
        val xs3250 = points3250.map { it.x }.sorted()
        val ys3250 = points3250.map { it.y }.sorted()
        val left3250 = percentileSorted3250(xs3250, 0.10f)
        val right3250 = percentileSorted3250(xs3250, 0.90f)
        val top3250 = percentileSorted3250(ys3250, 0.10f)
        val bottom3250 = percentileSorted3250(ys3250, 0.90f)
        return if (right3250 > left3250 && bottom3250 > top3250) RectF(left3250, top3250, right3250, bottom3250) else fallback3250
    }

    private fun percentileSorted3250(sorted3250: List<Float>, p3250: Float): Float {
        if (sorted3250.isEmpty()) return 0f
        val idx3250 = ((sorted3250.size - 1) * p3250.coerceIn(0f, 1f)).roundToInt().coerceIn(0, sorted3250.size - 1)
        return sorted3250[idx3250]
    }

    private fun bboxOf3250(points3250: List<PointF>): RectF? {
        if (points3250.isEmpty()) return null
        var left3250 = Float.POSITIVE_INFINITY
        var top3250 = Float.POSITIVE_INFINITY
        var right3250 = Float.NEGATIVE_INFINITY
        var bottom3250 = Float.NEGATIVE_INFINITY
        points3250.forEach { p3250 ->
            left3250 = min(left3250, p3250.x)
            top3250 = min(top3250, p3250.y)
            right3250 = max(right3250, p3250.x)
            bottom3250 = max(bottom3250, p3250.y)
        }
        return if (right3250 >= left3250 && bottom3250 >= top3250) RectF(left3250, top3250, right3250, bottom3250) else null
    }

    private fun rectCenter3250(r3250: RectF?): PointF? =
        r3250?.let { PointF(it.centerX(), it.centerY()) }

    private fun clampRectF3250(r3250: RectF, w3250: Int, h3250: Int): RectF =
        RectF(
            r3250.left.coerceIn(0f, w3250.toFloat()),
            r3250.top.coerceIn(0f, h3250.toFloat()),
            r3250.right.coerceIn(0f, w3250.toFloat()),
            r3250.bottom.coerceIn(0f, h3250.toFloat())
        )

    private fun expandRectF3250(r3250: RectF, marginX3250: Float, marginY3250: Float): RectF =
        RectF(r3250.left - marginX3250, r3250.top - marginY3250, r3250.right + marginX3250, r3250.bottom + marginY3250)

    private fun rectsIntersect3250(a3250: RectF, b3250: RectF): Boolean =
        a3250.left <= b3250.right && a3250.right >= b3250.left && a3250.top <= b3250.bottom && a3250.bottom >= b3250.top

    private fun distancesToFil3250(points3250: List<PointF>, filPts3250: List<PointF>): List<Float> {
        if (points3250.isEmpty() || filPts3250.isEmpty()) return emptyList()
        val stepPts3250 = max(1, points3250.size / 80)
        val stepFil3250 = max(1, filPts3250.size / 96)
        val out3250 = ArrayList<Float>()
        var i3250 = 0
        while (i3250 < points3250.size) {
            var best3250 = Float.POSITIVE_INFINITY
            var j3250 = 0
            while (j3250 < filPts3250.size) {
                val dx3250 = points3250[i3250].x - filPts3250[j3250].x
                val dy3250 = points3250[i3250].y - filPts3250[j3250].y
                best3250 = min(best3250, kotlin.math.hypot(dx3250, dy3250))
                j3250 += stepFil3250
            }
            if (best3250.isFinite()) out3250 += best3250
            i3250 += stepPts3250
        }
        return out3250
    }

    private fun medianFloat3250(values3250: List<Float>): Float {
        val sorted3250 = values3250.filter { it.isFinite() }.sorted()
        if (sorted3250.isEmpty()) return 999f
        return sorted3250[sorted3250.size / 2]
    }

    private fun arcLengthPx3250(pts3250: List<PointF>): Float {
        var acc3250 = 0f
        for (i3250 in 1 until pts3250.size) {
            val dx3250 = pts3250[i3250].x - pts3250[i3250 - 1].x
            val dy3250 = pts3250[i3250].y - pts3250[i3250 - 1].y
            acc3250 += kotlin.math.hypot(dx3250, dy3250)
        }
        return acc3250
    }

    private fun formatRectF3250(r3250: RectF?): String =
        if (r3250 == null) "{null}" else "{l=%.1f,t=%.1f,r=%.1f,b=%.1f,w=%.1f,h=%.1f}".format(
            Locale.US,
            r3250.left,
            r3250.top,
            r3250.right,
            r3250.bottom,
            r3250.width(),
            r3250.height()
        )

    private fun formatPointF3250(p3250: PointF?): String =
        p3250?.let { "(%.1f,%.1f)".format(Locale.US, it.x, it.y) } ?: "null"

    private fun fmt13250(v3250: Float): String = String.format(Locale.US, "%.1f", v3250)

    private fun fmt33250(v3250: Float): String = String.format(Locale.US, "%.3f", v3250)
}
