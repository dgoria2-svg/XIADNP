from pathlib import Path
import re

GLOBAL = Path('app/src/main/java/com/dg/precaldnp/facepipeline/seed/GlobalFilRegistration3250.kt')
PIPE = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt')


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f'{label}: expected exactly 1 match, got {count}')
    return text.replace(old, new, 1)


def regex_once(text: str, pattern: str, repl: str, label: str) -> str:
    out, count = re.subn(pattern, repl, text, count=1, flags=re.S)
    if count != 1:
        raise RuntimeError(f'{label}: expected exactly 1 regex match, got {count}')
    return out


g = GLOBAL.read_text(encoding='utf-8')
p = PIPE.read_text(encoding='utf-8')

# ------------------------------------------------------------------
# Contract/data: pupil is the physical observation origin for V10.
# ------------------------------------------------------------------
g = replace_once(
    g,
    '    private const val TRIM_KEEP_FRACTION_3250 = 0.60f\n',
    '''    private const val TRIM_KEEP_FRACTION_3250 = 0.60f\n\n    // Pupil-centered V10 audit. Keep the same 800-ray sampling used by the\n    // radial stage so the global comparison has a stable physical origin.\n    private const val V10_RADIAL_RAY_COUNT_3250 = 800\n    private const val V10_MIN_RADIAL_SUPPORT_3250 = 8\n    private const val V10_RADIAL_HIT_DEDUPE_PX_3250 = 0.35f\n''',
    'radial constants',
)

g = replace_once(
    g,
    '        val finalCenter3250: PointF? = null,\n',
    '        val finalCenter3250: PointF? = null,\n        val pupilLocal3250: PointF? = null,\n',
    'result pupil field',
)

paired_class = '''    private data class PairedColumn3250(\n        val x3250: Float,\n        val observedTopY3250: Float,\n        val observedBottomY3250: Float,\n        val seedFilTopY3250: Float,\n        val seedFilBottomY3250: Float\n    )\n'''
radial_class = paired_class + '''\n    private data class RadialSupport3250(\n        val angleRad3250: Float,\n        val seedRadiusPx3250: Float,\n        val observedRadiusPx3250: Float,\n        val deltaRadiusPx3250: Float,\n        val observedPointPx3250: PointF\n    )\n'''
g = replace_once(g, paired_class, radial_class, 'radial support data class')

g = replace_once(
    g,
    '''        filAxisToHboxDyMm3250: Float,\n        v9Fit3250: RadialHoleV9FilFit3250?,\n        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>\n''',
    '''        filAxisToHboxDyMm3250: Float,\n        v9Fit3250: RadialHoleV9FilFit3250?,\n        pupilLocal3250: PointF,\n        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>\n''',
    'solve signature pupil',
)

g = replace_once(
    g,
    '''        if (!v93250.available3250) {\n            return Result3250(false, eye3250, "global_v9_unavailable")\n        }\n\n        val fil3250 =''',
    '''        if (!v93250.available3250) {\n            return Result3250(false, eye3250, "global_v9_unavailable")\n        }\n        if (!pupilLocal3250.x.isFinite() || !pupilLocal3250.y.isFinite()) {\n            return Result3250(false, eye3250, "global_invalid_pupil_origin")\n        }\n\n        val fil3250 =''',
    'pupil validation',
)

# ------------------------------------------------------------------
# Replace the active V10 evidence authority only. Old column helpers stay
# available as reference but no longer participate in solveFromV93250.
# ------------------------------------------------------------------
new_authority = '''        // -------------------------------------------------------------\n        // V10 EVIDENCE AUTHORITY - PUPIL CENTERED\n        //\n        // V9 already supplies scale + approximate pose. The known pupil is\n        // the observation origin. For each of the 800 pupil rays we compute\n        // where the V9-scaled FIL should lie, inspect ALL observed hits on\n        // that same ray, and keep only the hit nearest to the expected FIL\n        // radius inside the existing 5 mm evidence window.\n        //\n        // First contact has no special authority here: internal and external\n        // loose lines do not participate when they are radially inconsistent\n        // with the already-scaled/placed FIL.\n        // -------------------------------------------------------------\n        val pairedColumns3250 =\n            buildPupilRadialSupportFromV93250(\n                pupilLocal3250 = pupilLocal3250,\n                initialFil3250 = initialFil3250,\n                evidencePolys3250 = evidencePolys3250,\n                scale3250 = scale3250,\n                eye3250 = eye3250\n            )\n\n        val pairedEvidencePts3250 =\n            pairedColumns3250.map { it.observedPointPx3250 }\n\n        val absDeltaMm3250 =\n            pairedColumns3250\n                .map { abs(it.deltaRadiusPx3250) / scale3250 }\n                .sorted()\n\n        val innerCount3250 = pairedColumns3250.count { it.deltaRadiusPx3250 < -0.25f }\n        val outerCount3250 = pairedColumns3250.count { it.deltaRadiusPx3250 > 0.25f }\n        val nearCount3250 = pairedColumns3250.size - innerCount3250 - outerCount3250\n\n        Log.d(\n            TAG,\n            "GLOBAL_FIL_V10_PUPIL_RADIAL3250[$eye3250] " +\n                    "supports=${pairedColumns3250.size}/$V10_RADIAL_RAY_COUNT_3250 " +\n                    "inner=$innerCount3250 outer=$outerCount3250 near=$nearCount3250 " +\n                    "medianAbsDeltaMm=${fmt33250(percentile3250(absDeltaMm3250, 0.50f))} " +\n                    "p80AbsDeltaMm=${fmt33250(percentile3250(absDeltaMm3250, 0.80f))} " +\n                    "windowMm=$EVIDENCE_WINDOW_MARGIN_MM_3250 " +\n                    "policy=PUPIL_RADIAL_NEAREST_TO_V9"\n        )\n\n        if (pairedColumns3250.size < V10_MIN_RADIAL_SUPPORT_3250) {\n            return Result3250(\n                available3250 = false,\n                eye3250 = eye3250,\n                reason3250 = "global_v10_insufficient_pupil_radial_support",\n                scalePxPerMm3250 = scale3250,\n                initialCenter3250 = initialCenter3250,\n                pupilLocal3250 = PointF(pupilLocal3250.x, pupilLocal3250.y),\n                v8Left3250 = PointF(leftV93250.x, leftV93250.y),\n                v8Right3250 = PointF(rightV93250.x, rightV93250.y),\n                initialFilPtsPx3250 = initialFil3250,\n                evidencePointCount3250 = pairedEvidencePts3250.size,\n                pairedColumnCount3250 = pairedColumns3250.size,\n                pairedEvidencePtsPx3250 = pairedEvidencePts3250\n            )\n        }\n\n        val scoringEvidencePts3250 =\n            sampleEvenly3250(pairedEvidencePts3250, MAX_EVIDENCE_POINTS_3250)\n\n        val filScoreBase3250 ='''

g = regex_once(
    g,
    r'        // -------------------------------------------------------------\n        // V10 EVIDENCE AUTHORITY\n.*?        val filScoreBase3250 =',
    new_authority,
    'replace active V10 authority',
)

g = replace_once(
    g,
    '''                scoreCandidateRigidColumns3250(\n                    transformedFil3250 = transformed3250,\n                    pairedColumns3250 = pairedColumns3250,\n                    center3250 = center3250,\n                    supportTolPx3250 = supportTolPx3250\n                )\n''',
    '''                scoreCandidatePupilRadialEvidence3250(\n                    transformedFil3250 = transformed3250,\n                    evidencePts3250 = scoringEvidencePts3250,\n                    pupilLocal3250 = pupilLocal3250,\n                    supportTolPx3250 = supportTolPx3250\n                )\n''',
    'candidate scoring source',
)

# Add pupil to all V10 result snapshots that already expose initialCenter.
g = g.replace(
    '                initialCenter3250 = initialCenter3250,\n',
    '                initialCenter3250 = initialCenter3250,\n                pupilLocal3250 = PointF(pupilLocal3250.x, pupilLocal3250.y),\n'
)
# Avoid duplicate pupil line in the radial-insufficient block inserted above.
g = g.replace(
    '                pupilLocal3250 = PointF(pupilLocal3250.x, pupilLocal3250.y),\n                pupilLocal3250 = PointF(pupilLocal3250.x, pupilLocal3250.y),\n',
    '                pupilLocal3250 = PointF(pupilLocal3250.x, pupilLocal3250.y),\n'
)

g = g.replace(
    'reason3250 = "global_v9_rigid_columns_tx_ty_rot_audit"',
    'reason3250 = "global_v9_pupil_radial_tx_ty_rot_audit"'
)

g = g.replace(
    '"WHITE=all edge  CYAN=paired X  YELLOW=V9  GREEN=V10"',
    '"WHITE=all edge  CYAN=pupil radial  YELLOW=V9  GREEN=V10"'
)
g = g.replace(
    '"pairs=" + result3250.pairedColumnCount3250 +',
    '"rays=" + result3250.pairedColumnCount3250 +'
)

# ------------------------------------------------------------------
# New pupil-centered helpers. They deliberately select authority BEFORE
# candidate scoring; the old top/bottom-X helpers remain dead reference code.
# ------------------------------------------------------------------
helpers = r'''
    private fun buildPupilRadialSupportFromV93250(
        pupilLocal3250: PointF,
        initialFil3250: List<PointF>,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        scale3250: Float,
        eye3250: String
    ): List<RadialSupport3250> {
        if (
            initialFil3250.size < 8 ||
            !pupilLocal3250.x.isFinite() || !pupilLocal3250.y.isFinite() ||
            !scale3250.isFinite() || scale3250 <= 0.1f
        ) return emptyList()

        val observedSegments3250 = ArrayList<ObservedSegment3250>()
        evidencePolys3250.forEach { poly3250 ->
            val pts3250 = poly3250.pointsLocal.filter { it.x.isFinite() && it.y.isFinite() }
            for (i3250 in 0 until pts3250.lastIndex) {
                val a3250 = pts3250[i3250]
                val b3250 = pts3250[i3250 + 1]
                if (abs(a3250.x - b3250.x) + abs(a3250.y - b3250.y) > 1.0e-4f) {
                    observedSegments3250 += ObservedSegment3250(a3250, b3250)
                }
            }
        }
        if (observedSegments3250.isEmpty()) return emptyList()

        val maxDeltaPx3250 = EVIDENCE_WINDOW_MARGIN_MM_3250 * scale3250
        val out3250 = ArrayList<RadialSupport3250>(V10_RADIAL_RAY_COUNT_3250)
        var seedRayCount3250 = 0
        var observedRayCount3250 = 0
        var rejectedFar3250 = 0

        for (ray3250 in 0 until V10_RADIAL_RAY_COUNT_3250) {
            val angle3250 =
                (2.0 * Math.PI * ray3250.toDouble() / V10_RADIAL_RAY_COUNT_3250.toDouble()).toFloat()
            val ux3250 = cos(angle3250)
            val uy3250 = sin(angle3250)

            val seedRadius3250 =
                rayHitsClosedContour3250(
                    origin3250 = pupilLocal3250,
                    ux3250 = ux3250,
                    uy3250 = uy3250,
                    contour3250 = initialFil3250
                ).minOrNull()
                    ?: continue
            seedRayCount3250++

            val observedHits3250 =
                rayHitsSegments3250(
                    origin3250 = pupilLocal3250,
                    ux3250 = ux3250,
                    uy3250 = uy3250,
                    segments3250 = observedSegments3250
                )
            if (observedHits3250.isEmpty()) continue
            observedRayCount3250++

            val nearestObservedRadius3250 =
                observedHits3250.minByOrNull { abs(it - seedRadius3250) }
                    ?: continue
            val delta3250 = nearestObservedRadius3250 - seedRadius3250
            if (abs(delta3250) > maxDeltaPx3250) {
                rejectedFar3250++
                continue
            }

            out3250 += RadialSupport3250(
                angleRad3250 = angle3250,
                seedRadiusPx3250 = seedRadius3250,
                observedRadiusPx3250 = nearestObservedRadius3250,
                deltaRadiusPx3250 = delta3250,
                observedPointPx3250 = PointF(
                    pupilLocal3250.x + ux3250 * nearestObservedRadius3250,
                    pupilLocal3250.y + uy3250 * nearestObservedRadius3250
                )
            )
        }

        Log.d(
            TAG,
            "GLOBAL_FIL_V10_RADIAL_SCAN3250[$eye3250] " +
                    "seedRays=$seedRayCount3250 observedRays=$observedRayCount3250 " +
                    "kept=${out3250.size} rejectedFar=$rejectedFar3250 " +
                    "windowMm=$EVIDENCE_WINDOW_MARGIN_MM_3250 usesFirstHit=false"
        )
        return out3250
    }

    private fun rayHitsSegments3250(
        origin3250: PointF,
        ux3250: Float,
        uy3250: Float,
        segments3250: List<ObservedSegment3250>
    ): List<Float> {
        val hits3250 = ArrayList<Float>()
        segments3250.forEach { segment3250 ->
            raySegmentDistance3250(
                origin3250,
                ux3250,
                uy3250,
                segment3250.a3250,
                segment3250.b3250
            )?.let { hits3250 += it }
        }
        return dedupeRadialHits3250(hits3250)
    }

    private fun rayHitsClosedContour3250(
        origin3250: PointF,
        ux3250: Float,
        uy3250: Float,
        contour3250: List<PointF>
    ): List<Float> {
        if (contour3250.size < 3) return emptyList()
        val hits3250 = ArrayList<Float>()
        for (i3250 in contour3250.indices) {
            val a3250 = contour3250[i3250]
            val b3250 = contour3250[(i3250 + 1) % contour3250.size]
            raySegmentDistance3250(origin3250, ux3250, uy3250, a3250, b3250)
                ?.let { hits3250 += it }
        }
        return dedupeRadialHits3250(hits3250)
    }

    private fun raySegmentDistance3250(
        origin3250: PointF,
        ux3250: Float,
        uy3250: Float,
        a3250: PointF,
        b3250: PointF
    ): Float? {
        val vx3250 = b3250.x - a3250.x
        val vy3250 = b3250.y - a3250.y
        val wx3250 = a3250.x - origin3250.x
        val wy3250 = a3250.y - origin3250.y
        val den3250 = ux3250 * vy3250 - uy3250 * vx3250
        if (abs(den3250) < 1.0e-5f) return null

        val t3250 = (wx3250 * vy3250 - wy3250 * vx3250) / den3250
        val s3250 = (wx3250 * uy3250 - wy3250 * ux3250) / den3250
        if (!t3250.isFinite() || !s3250.isFinite()) return null
        if (t3250 <= 0f || s3250 < 0f || s3250 > 1f) return null
        return t3250
    }

    private fun dedupeRadialHits3250(values3250: List<Float>): List<Float> {
        val sorted3250 = values3250.filter { it.isFinite() && it > 0f }.sorted()
        if (sorted3250.isEmpty()) return emptyList()
        val out3250 = ArrayList<Float>(sorted3250.size)
        sorted3250.forEach { value3250 ->
            if (
                out3250.isEmpty() ||
                abs(out3250.last() - value3250) > V10_RADIAL_HIT_DEDUPE_PX_3250
            ) {
                out3250 += value3250
            }
        }
        return out3250
    }

    private fun scoreCandidatePupilRadialEvidence3250(
        transformedFil3250: List<PointF>,
        evidencePts3250: List<PointF>,
        pupilLocal3250: PointF,
        supportTolPx3250: Float
    ): Score3250 {
        if (transformedFil3250.size < 3 || evidencePts3250.isEmpty()) {
            return Score3250(0f, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, 0)
        }

        val distances3250 = ArrayList<Float>(evidencePts3250.size)
        val sectorTotal3250 = IntArray(4)
        val sectorSupported3250 = IntArray(4)
        var supported3250 = 0

        evidencePts3250.forEach { p3250 ->
            val d3250 = distancePointToClosedPolyline3250(p3250, transformedFil3250)
            distances3250 += d3250

            val dx3250 = p3250.x - pupilLocal3250.x
            val dy3250 = p3250.y - pupilLocal3250.y
            val sector3250 =
                if (abs(dx3250) >= abs(dy3250)) {
                    if (dx3250 >= 0f) 0 else 2 // right / left
                } else {
                    if (dy3250 >= 0f) 1 else 3 // bottom / top
                }
            sectorTotal3250[sector3250]++
            if (d3250 <= supportTolPx3250) {
                supported3250++
                sectorSupported3250[sector3250]++
            }
        }

        val finiteSorted3250 = distances3250.filter { it.isFinite() }.sorted()
        if (finiteSorted3250.isEmpty()) {
            return Score3250(0f, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, 0)
        }
        val keepCount3250 =
            max(1, (finiteSorted3250.size * TRIM_KEEP_FRACTION_3250).roundToInt())
        val trimmed3250 = finiteSorted3250.take(keepCount3250)

        var sectorCount3250 = 0
        for (sector3250 in 0..3) {
            val total3250 = sectorTotal3250[sector3250]
            if (
                total3250 > 0 &&
                sectorSupported3250[sector3250].toFloat() / total3250.toFloat() >= 0.15f
            ) {
                sectorCount3250++
            }
        }

        return Score3250(
            coverage3250 = supported3250.toFloat() / evidencePts3250.size.toFloat(),
            trimmedMedianPx3250 = percentile3250(trimmed3250, 0.50f),
            p80Px3250 = percentile3250(finiteSorted3250, 0.80f),
            supportedSectorCount3250 = sectorCount3250
        )
    }

    private fun distancePointToClosedPolyline3250(
        p3250: PointF,
        contour3250: List<PointF>
    ): Float {
        if (contour3250.size < 2) return Float.POSITIVE_INFINITY
        var best3250 = Float.POSITIVE_INFINITY
        for (i3250 in contour3250.indices) {
            val a3250 = contour3250[i3250]
            val b3250 = contour3250[(i3250 + 1) % contour3250.size]
            val d3250 = distancePointToSegment3250(p3250, a3250, b3250)
            if (d3250 < best3250) best3250 = d3250
        }
        return best3250
    }

    private fun distancePointToSegment3250(
        p3250: PointF,
        a3250: PointF,
        b3250: PointF
    ): Float {
        val vx3250 = b3250.x - a3250.x
        val vy3250 = b3250.y - a3250.y
        val len23250 = vx3250 * vx3250 + vy3250 * vy3250
        if (len23250 <= 1.0e-8f) {
            val dx3250 = p3250.x - a3250.x
            val dy3250 = p3250.y - a3250.y
            return sqrt(dx3250 * dx3250 + dy3250 * dy3250)
        }
        val t3250 =
            (((p3250.x - a3250.x) * vx3250 + (p3250.y - a3250.y) * vy3250) / len23250)
                .coerceIn(0f, 1f)
        val qx3250 = a3250.x + t3250 * vx3250
        val qy3250 = a3250.y + t3250 * vy3250
        val dx3250 = p3250.x - qx3250
        val dy3250 = p3250.y - qy3250
        return sqrt(dx3250 * dx3250 + dy3250 * dy3250)
    }

'''

g = replace_once(
    g,
    '    private fun buildPairedColumnsFromV93250(\n',
    helpers + '    private fun buildPairedColumnsFromV93250(\n',
    'insert pupil-radial helpers',
)

# ------------------------------------------------------------------
# Wire the already-known pupil ROI coordinates into V10, once per eye.
# ------------------------------------------------------------------
p = replace_once(
    p,
    '''                    filAxisToHboxDyMm3250 = filAxisToHboxDyOdMm3250,\n                    v9Fit3250 = v9FitOd3250,\n                    evidencePolys3250 = officialEdgePolysOd3250\n''',
    '''                    filAxisToHboxDyMm3250 = filAxisToHboxDyOdMm3250,\n                    v9Fit3250 = v9FitOd3250,\n                    pupilLocal3250 = edgePupilOdLocal3250,\n                    evidencePolys3250 = officialEdgePolysOd3250\n''',
    'OD V10 pupil wiring',
)
p = replace_once(
    p,
    '''                    filAxisToHboxDyMm3250 = filAxisToHboxDyOiMm3250,\n                    v9Fit3250 = v9FitOi3250,\n                    evidencePolys3250 = officialEdgePolysOi3250\n''',
    '''                    filAxisToHboxDyMm3250 = filAxisToHboxDyOiMm3250,\n                    v9Fit3250 = v9FitOi3250,\n                    pupilLocal3250 = edgePupilOiLocal3250,\n                    evidencePolys3250 = officialEdgePolysOi3250\n''',
    'OI V10 pupil wiring',
)

GLOBAL.write_text(g, encoding='utf-8')
PIPE.write_text(p, encoding='utf-8')
print('patched V10 to pupil-centered radial authority')
