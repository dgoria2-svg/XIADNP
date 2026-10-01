from pathlib import Path

p = Path('app/src/main/java/com/dg/precaldnp/facepipeline/seed/GlobalFilRegistration3250.kt')
s = p.read_text(encoding='utf-8')

if 'private data class PairedColumn3250' in s:
    raise SystemExit('paired-column model already present')

s = s.replace(
    'import kotlin.math.abs\nimport kotlin.math.cos\n',
    'import kotlin.math.abs\nimport kotlin.math.ceil\nimport kotlin.math.cos\nimport kotlin.math.floor\n',
    1,
)

s = s.replace(
    '    private const val TRIM_KEEP_FRACTION_3250 = 0.60f\n',
    '''    private const val TRIM_KEEP_FRACTION_3250 = 0.60f

    // V10 replica el criterio físico de DebugPiece: una X sólo puede votar
    // si tiene TOP + BOTTOM compatibles con el FIL ya escalado/colocado por V9.
    private const val V10_COLUMN_STEP_PX_3250 = 2
    private const val V10_MIN_PAIRED_COLUMNS_3250 = 8
    private const val V10_PAIR_HEIGHT_TOL_MM_3250 = 1.25f
    private const val V10_PAIR_MAX_DY_MM_3250 = 6.0f
''',
    1,
)

s = s.replace(
    '        val evidencePointCount3250: Int = 0,\n        val candidateCount3250: Int = 0\n',
    '''        val evidencePointCount3250: Int = 0,
        val pairedColumnCount3250: Int = 0,
        val pairedEvidencePtsPx3250: List<PointF> = emptyList(),
        val candidateCount3250: Int = 0
''',
    1,
)

marker = '''    private data class Score3250(
        val coverage3250: Float,
        val trimmedMedianPx3250: Float,
        val p80Px3250: Float,
        val supportedSectorCount3250: Int
    )
'''
insert = marker + '''
    private data class ObservedSegment3250(
        val a3250: PointF,
        val b3250: PointF
    )

    private data class PairedColumn3250(
        val x3250: Float,
        val observedTopY3250: Float,
        val observedBottomY3250: Float,
        val seedFilTopY3250: Float,
        val seedFilBottomY3250: Float
    )
'''
if marker not in s:
    raise SystemExit('Score marker not found')
s = s.replace(marker, insert, 1)

start = s.index('        val evidenceAll3250 =')
end = s.index('        var best3250: Candidate3250?', start)
new_evidence = '''        // -------------------------------------------------------------
        // V10 EVIDENCE AUTHORITY
        // NO usar toda la nube cercana. Barrer X dentro de las paredes V9 y
        // conservar sólo pares TOP/BOTTOM cuya altura coincide con el FIL V9.
        // -------------------------------------------------------------
        val pairedColumns3250 =
            buildPairedColumnsFromV93250(
                initialFil3250 = initialFil3250,
                evidencePolys3250 = evidencePolys3250,
                xMin3250 = min(leftV93250.x, rightV93250.x),
                xMax3250 = max(leftV93250.x, rightV93250.x),
                pivotY3250 = initialCenter3250.y,
                scale3250 = scale3250
            )

        val pairedEvidencePts3250 =
            pairedColumns3250.flatMap { column3250 ->
                listOf(
                    PointF(column3250.x3250, column3250.observedTopY3250),
                    PointF(column3250.x3250, column3250.observedBottomY3250)
                )
            }

        Log.d(
            TAG,
            "GLOBAL_FIL_V10_COLUMNS3250[$eye3250] " +
                    "pairs=${pairedColumns3250.size} evidence=${pairedEvidencePts3250.size} " +
                    "policy=V9_SCALED_TOP_BOTTOM_SAME_X"
        )

        if (pairedColumns3250.size < V10_MIN_PAIRED_COLUMNS_3250) {
            return Result3250(
                available3250 = false,
                eye3250 = eye3250,
                reason3250 = "global_v10_insufficient_paired_columns",
                scalePxPerMm3250 = scale3250,
                initialCenter3250 = initialCenter3250,
                v8Left3250 = PointF(leftV93250.x, leftV93250.y),
                v8Right3250 = PointF(rightV93250.x, rightV93250.y),
                initialFilPtsPx3250 = initialFil3250,
                evidencePointCount3250 = pairedEvidencePts3250.size,
                pairedColumnCount3250 = pairedColumns3250.size,
                pairedEvidencePtsPx3250 = pairedEvidencePts3250
            )
        }

        val filScoreBase3250 = sampleEvenly3250(fil3250, MAX_FIL_SCORE_POINTS_3250)
        val supportTolPx3250 = SUPPORT_TOL_MM_3250 * scale3250

'''
s = s[:start] + new_evidence + s[end:]

old_score_call = '''            val score3250 =
                scoreCandidate3250(
                    transformedFil3250 = transformed3250,
                    evidence3250 = evidence3250,
                    center3250 = center3250,
                    supportTolPx3250 = supportTolPx3250
                )
'''
new_score_call = '''            val score3250 =
                scoreCandidateRigidColumns3250(
                    transformedFil3250 = transformed3250,
                    pairedColumns3250 = pairedColumns3250,
                    center3250 = center3250,
                    supportTolPx3250 = supportTolPx3250
                )
'''
if old_score_call not in s:
    raise SystemExit('old score call not found')
s = s.replace(old_score_call, new_score_call, 1)

s = s.replace(
    'evidencePointCount3250 = evidence3250.size,',
    'evidencePointCount3250 = pairedEvidencePts3250.size,',
    1,
)

old_result_tail = '''                supportedSectorCount3250 = winner3250.score3250.supportedSectorCount3250,
                evidencePointCount3250 = evidence3250.size,
                candidateCount3250 = candidateCount3250
'''
new_result_tail = '''                supportedSectorCount3250 = winner3250.score3250.supportedSectorCount3250,
                evidencePointCount3250 = pairedEvidencePts3250.size,
                pairedColumnCount3250 = pairedColumns3250.size,
                pairedEvidencePtsPx3250 = pairedEvidencePts3250,
                candidateCount3250 = candidateCount3250
'''
if old_result_tail not in s:
    raise SystemExit('result tail not found')
s = s.replace(old_result_tail, new_result_tail, 1)
s = s.replace(
    'reason3250 = "global_v9_scale_tx_ty_rot_audit",',
    'reason3250 = "global_v9_rigid_columns_tx_ty_rot_audit",',
    1,
)

s = s.replace(
    '        val pEvidence3250 = stroke3250(Color.WHITE, 1.0f)\n        val pInitial3250 = stroke3250(Color.YELLOW, 2.0f)\n',
    '        val pEvidence3250 = stroke3250(Color.WHITE, 0.8f)\n        val pPaired3250 = fill3250(Color.CYAN)\n        val pInitial3250 = stroke3250(Color.YELLOW, 2.0f)\n',
    1,
)

draw_marker = '''        evidencePolys3250.forEach { poly3250 ->
            drawPath3250(
                canvas3250,
                poly3250.pointsLocal,
                pEvidence3250,
                false
            )
        }

'''
draw_insert = draw_marker + '''        result3250.pairedEvidencePtsPx3250.forEach { p3250 ->
            canvas3250.drawCircle(p3250.x, p3250.y, 2.2f, pPaired3250)
        }

'''
if draw_marker not in s:
    raise SystemExit('dump evidence marker not found')
s = s.replace(draw_marker, draw_insert, 1)
s = s.replace(
    '"WHITE=edge  YELLOW=V9 seed  GREEN=global V10",',
    '"WHITE=all edge  CYAN=paired X  YELLOW=V9  GREEN=V10",',
    1,
)
s = s.replace(
    '"evidence=" + result3250.evidencePointCount3250 +\n                        " candidates=" + result3250.candidateCount3250,',
    '"pairs=" + result3250.pairedColumnCount3250 +\n                        " evidence=" + result3250.evidencePointCount3250 +\n                        " candidates=" + result3250.candidateCount3250,',
    1,
)

score_start = s.index('    private fun scoreCandidate3250(')
score_end = s.index('    private fun transformFil3250(', score_start)
helpers = r'''    private fun buildPairedColumnsFromV93250(
        initialFil3250: List<PointF>,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        xMin3250: Float,
        xMax3250: Float,
        pivotY3250: Float,
        scale3250: Float
    ): List<PairedColumn3250> {
        if (
            initialFil3250.size < 8 ||
            !xMin3250.isFinite() || !xMax3250.isFinite() || xMax3250 <= xMin3250 ||
            !pivotY3250.isFinite() || !scale3250.isFinite() || scale3250 <= 0.1f
        ) return emptyList()

        val segments3250 = ArrayList<ObservedSegment3250>()
        evidencePolys3250.forEach { poly3250 ->
            val pts3250 = poly3250.pointsLocal.filter { it.x.isFinite() && it.y.isFinite() }
            for (i3250 in 0 until pts3250.lastIndex) {
                val a3250 = pts3250[i3250]
                val b3250 = pts3250[i3250 + 1]
                if (abs(b3250.x - a3250.x) >= 1.0e-4f) {
                    segments3250 += ObservedSegment3250(a3250, b3250)
                }
            }
        }
        if (segments3250.isEmpty()) return emptyList()

        val xStart3250 = ceil(xMin3250 + 1f).toInt()
        val xEnd3250 = floor(xMax3250 - 1f).toInt()
        if (xStart3250 > xEnd3250) return emptyList()

        val heightTolPx3250 = V10_PAIR_HEIGHT_TOL_MM_3250 * scale3250
        val maxDyPx3250 = V10_PAIR_MAX_DY_MM_3250 * scale3250
        val out3250 = ArrayList<PairedColumn3250>()

        var xInt3250 = xStart3250
        while (xInt3250 <= xEnd3250) {
            val x3250 = xInt3250.toFloat()
            val filHits3250 = contourVerticalHitsAtX3250(initialFil3250, x3250)
            val filTop3250 = filHits3250.filter { it < pivotY3250 }.maxOrNull()
            val filBottom3250 = filHits3250.filter { it > pivotY3250 }.minOrNull()

            if (filTop3250 != null && filBottom3250 != null) {
                val observedHits3250 = observedVerticalHitsAtX3250(segments3250, x3250)
                val topCandidates3250 = observedHits3250.filter { it < pivotY3250 }
                val bottomCandidates3250 = observedHits3250.filter { it > pivotY3250 }
                var bestTop3250 = Float.NaN
                var bestBottom3250 = Float.NaN
                var bestHeightError3250 = Float.POSITIVE_INFINITY
                var bestRigidDyAbs3250 = Float.POSITIVE_INFINITY

                for (top3250 in topCandidates3250) {
                    for (bottom3250 in bottomCandidates3250) {
                        if (bottom3250 <= top3250) continue
                        val dyTop3250 = top3250 - filTop3250
                        val dyBottom3250 = bottom3250 - filBottom3250
                        if (abs(dyTop3250) > maxDyPx3250 || abs(dyBottom3250) > maxDyPx3250) continue
                        val heightError3250 = abs(dyTop3250 - dyBottom3250)
                        if (heightError3250 > heightTolPx3250) continue
                        val rigidDyAbs3250 = abs((dyTop3250 + dyBottom3250) * 0.5f)
                        if (
                            heightError3250 < bestHeightError3250 ||
                            (abs(heightError3250 - bestHeightError3250) <= 0.25f && rigidDyAbs3250 < bestRigidDyAbs3250)
                        ) {
                            bestTop3250 = top3250
                            bestBottom3250 = bottom3250
                            bestHeightError3250 = heightError3250
                            bestRigidDyAbs3250 = rigidDyAbs3250
                        }
                    }
                }

                if (bestTop3250.isFinite() && bestBottom3250.isFinite()) {
                    out3250 += PairedColumn3250(
                        x3250 = x3250,
                        observedTopY3250 = bestTop3250,
                        observedBottomY3250 = bestBottom3250,
                        seedFilTopY3250 = filTop3250,
                        seedFilBottomY3250 = filBottom3250
                    )
                }
            }
            xInt3250 += V10_COLUMN_STEP_PX_3250
        }
        return out3250
    }

    private fun observedVerticalHitsAtX3250(
        segments3250: List<ObservedSegment3250>,
        x3250: Float
    ): List<Float> {
        val hits3250 = ArrayList<Float>()
        segments3250.forEach { segment3250 ->
            val minX3250 = min(segment3250.a3250.x, segment3250.b3250.x)
            val maxX3250 = max(segment3250.a3250.x, segment3250.b3250.x)
            val dx3250 = segment3250.b3250.x - segment3250.a3250.x
            if (abs(dx3250) < 1.0e-4f || x3250 < minX3250 || x3250 > maxX3250) return@forEach
            val t3250 = (x3250 - segment3250.a3250.x) / dx3250
            if (t3250 < 0f || t3250 > 1f) return@forEach
            val y3250 = segment3250.a3250.y + (segment3250.b3250.y - segment3250.a3250.y) * t3250
            if (y3250.isFinite()) hits3250 += y3250
        }
        return hits3250.sorted().fold(ArrayList<Float>()) { unique3250, y3250 ->
            if (unique3250.isEmpty() || abs(unique3250.last() - y3250) > 0.25f) unique3250 += y3250
            unique3250
        }
    }

    private fun contourVerticalHitsAtX3250(contour3250: List<PointF>, x3250: Float): List<Float> {
        if (contour3250.size < 3) return emptyList()
        val hits3250 = ArrayList<Float>()
        for (i3250 in contour3250.indices) {
            val a3250 = contour3250[i3250]
            val b3250 = contour3250[(i3250 + 1) % contour3250.size]
            val dx3250 = b3250.x - a3250.x
            if (
                !a3250.x.isFinite() || !a3250.y.isFinite() || !b3250.x.isFinite() || !b3250.y.isFinite() ||
                abs(dx3250) < 1.0e-4f || x3250 < min(a3250.x, b3250.x) || x3250 > max(a3250.x, b3250.x)
            ) continue
            val t3250 = (x3250 - a3250.x) / dx3250
            if (t3250 < 0f || t3250 > 1f) continue
            val y3250 = a3250.y + (b3250.y - a3250.y) * t3250
            if (y3250.isFinite()) hits3250 += y3250
        }
        return hits3250.sorted().fold(ArrayList<Float>()) { unique3250, y3250 ->
            if (unique3250.isEmpty() || abs(unique3250.last() - y3250) > 0.25f) unique3250 += y3250
            unique3250
        }
    }

    private fun scoreCandidateRigidColumns3250(
        transformedFil3250: List<PointF>,
        pairedColumns3250: List<PairedColumn3250>,
        center3250: PointF,
        supportTolPx3250: Float
    ): Score3250 {
        if (transformedFil3250.size < 3 || pairedColumns3250.isEmpty()) {
            return Score3250(0f, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, 0)
        }
        val distances3250 = ArrayList<Float>(pairedColumns3250.size * 2)
        var supported3250 = 0
        var topSupported3250 = 0
        var bottomSupported3250 = 0
        var leftSupported3250 = 0
        var rightSupported3250 = 0
        var leftTotal3250 = 0
        var rightTotal3250 = 0
        val missPenalty3250 = supportTolPx3250 * 4f

        pairedColumns3250.forEach { column3250 ->
            val leftSide3250 = column3250.x3250 < center3250.x
            if (leftSide3250) leftTotal3250++ else rightTotal3250++
            val hits3250 = contourVerticalHitsAtX3250(transformedFil3250, column3250.x3250)
            val filTop3250 = hits3250.filter { it < center3250.y }.maxOrNull()
            val filBottom3250 = hits3250.filter { it > center3250.y }.minOrNull()
            if (filTop3250 == null || filBottom3250 == null) {
                distances3250 += missPenalty3250
                distances3250 += missPenalty3250
                return@forEach
            }
            val dTop3250 = abs(column3250.observedTopY3250 - filTop3250)
            val dBottom3250 = abs(column3250.observedBottomY3250 - filBottom3250)
            distances3250 += dTop3250
            distances3250 += dBottom3250
            val topOk3250 = dTop3250 <= supportTolPx3250
            val bottomOk3250 = dBottom3250 <= supportTolPx3250
            if (topOk3250) { supported3250++; topSupported3250++ }
            if (bottomOk3250) { supported3250++; bottomSupported3250++ }
            if (topOk3250 && bottomOk3250) {
                if (leftSide3250) leftSupported3250++ else rightSupported3250++
            }
        }

        val finiteSorted3250 = distances3250.filter { it.isFinite() }.sorted()
        if (finiteSorted3250.isEmpty()) return Score3250(0f, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, 0)
        val keepCount3250 = max(1, (finiteSorted3250.size * TRIM_KEEP_FRACTION_3250).roundToInt().coerceAtMost(finiteSorted3250.size))
        val trimmed3250 = finiteSorted3250.take(keepCount3250)
        val columnCount3250 = pairedColumns3250.size.toFloat().coerceAtLeast(1f)
        var sectorCount3250 = 0
        if (topSupported3250 / columnCount3250 >= 0.15f) sectorCount3250++
        if (bottomSupported3250 / columnCount3250 >= 0.15f) sectorCount3250++
        if (leftTotal3250 > 0 && leftSupported3250.toFloat() / leftTotal3250.toFloat() >= 0.15f) sectorCount3250++
        if (rightTotal3250 > 0 && rightSupported3250.toFloat() / rightTotal3250.toFloat() >= 0.15f) sectorCount3250++
        return Score3250(
            coverage3250 = supported3250.toFloat() / (pairedColumns3250.size * 2).toFloat(),
            trimmedMedianPx3250 = percentile3250(trimmed3250, 0.50f),
            p80Px3250 = percentile3250(finiteSorted3250, 0.80f),
            supportedSectorCount3250 = sectorCount3250
        )
    }

'''
s = s[:score_start] + helpers + s[score_end:]

if 'scoreCandidate3250(' in s:
    raise SystemExit('old nearest-neighbour score still present')
if 'val evidenceAll3250 =' in s:
    raise SystemExit('raw evidence cloud still feeds V10 solve')

p.write_text(s, encoding='utf-8')
