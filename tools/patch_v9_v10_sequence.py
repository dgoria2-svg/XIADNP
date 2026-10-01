from pathlib import Path
import re

pipeline_path = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt')
pipeline = pipeline_path.read_text(encoding='utf-8')

# 1) Remove the failed tangent-cut experiment. Return the structural filter
# to the raw extracted polylines; no splitting or merging here.
start_marker = '                // Primera poda geometrica del experimento V2:'
noise_marker = '                val noiseFiltered3250 = filterExtractedPolylineNoise3250('
if start_marker in pipeline:
    start = pipeline.index(start_marker)
    end = pipeline.index(noise_marker, start)
    pipeline = pipeline[:start] + pipeline[end:]

pipeline = pipeline.replace(
    '                    input3250 = tangentCutDiscard3250,',
    '                    input3250 = raw3250.polylines,',
)

if 'PolylineTangentCutDiscard3250.cutAndDiscard3250' in pipeline:
    raise SystemExit('tangent-cut call still present after removal')
if 'input3250 = tangentCutDiscard3250' in pipeline:
    raise SystemExit('tangent-cut fragments still feed structural filter')

# 2) V10 must start from the pose already resolved by V9
# (V8 + radial + real evidence), never directly from V8.
def replace_global_call(text: str, eye: str, suffix: str) -> str:
    pattern = re.compile(
        rf'GlobalFilRegistration3250\.solveFromV83250\(\s*'
        rf'eye3250 = "{eye}",\s*'
        rf'filPtsMm3250 = filPrior{suffix}3250\.ptsMm3250,\s*'
        rf'hboxMm3250 = filHboxMm\.toFloat\(\),\s*'
        rf'filAxisToHboxDyMm3250 = filAxisToHboxDy{suffix}Mm3250,\s*'
        rf'v8Pair3250 =\s*radialHoleSelection{suffix}3250\s*'
        rf'\.arcLimitsAudit3250\s*\?\.localV8SelectedPair3250,\s*'
        rf'evidencePolys3250 = officialEdgePolys{suffix}3250\s*\)',
        re.S,
    )
    replacement = f'''GlobalFilRegistration3250.solveFromV93250(
                    eye3250 = "{eye}",
                    filPtsMm3250 = filPrior{suffix}3250.ptsMm3250,
                    hboxMm3250 = filHboxMm.toFloat(),
                    filAxisToHboxDyMm3250 = filAxisToHboxDy{suffix}Mm3250,
                    v9Fit3250 = v9Fit{suffix}3250,
                    evidencePolys3250 = officialEdgePolys{suffix}3250
                )'''
    out, count = pattern.subn(replacement, text, count=1)
    if count != 1:
        raise SystemExit(f'expected one V8->V10 call for {eye}, found {count}')
    return out

pipeline = replace_global_call(pipeline, 'OD', 'Od')
pipeline = replace_global_call(pipeline, 'OI', 'Oi')
pipeline = pipeline.replace(
    '// YELLOW = FIL sembrado desde V8',
    '// YELLOW = FIL ya colocado por V9 (V8 + RADIAL)'
)
pipeline_path.write_text(pipeline, encoding='utf-8')

# 3) Rewrite only the V10 solver entry point. V9 owns scale + initial
# X/Y/rotation. V10 freezes V9 scale and globally refines Tx/Ty/rotation.
global_path = Path('app/src/main/java/com/dg/precaldnp/facepipeline/seed/GlobalFilRegistration3250.kt')
global_src = global_path.read_text(encoding='utf-8')

global_src = global_src.replace(
    ''' * AUDIT ONLY:\n * - V8 fija la escala por HBOX observado.\n * - La escala no se optimiza.\n * - Se resuelven Tx, Ty y rotación.''',
    ''' * AUDIT ONLY:\n * - V9 entrega escala y pose inicial después de combinar V8 + RADIAL.\n * - V10 NO vuelve a elegir X desde V8 ni vuelve a estimar la escala.\n * - Se refinan globalmente Tx, Ty y rotación alrededor de la pose V9.'''
)

new_solver = r'''    fun solveFromV93250(
        eye3250: String,
        filPtsMm3250: List<PointF>,
        hboxMm3250: Float,
        filAxisToHboxDyMm3250: Float,
        v9Fit3250: RadialHoleV9FilFit3250?,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): Result3250 {
        val v93250 =
            v9Fit3250
                ?: return Result3250(false, eye3250, "global_no_v9_fit")

        if (!v93250.available3250) {
            return Result3250(false, eye3250, "global_v9_unavailable")
        }

        val fil3250 = filPtsMm3250.filter { it.x.isFinite() && it.y.isFinite() }
        if (fil3250.size < 16) {
            return Result3250(false, eye3250, "global_insufficient_fil")
        }
        if (!hboxMm3250.isFinite() || hboxMm3250 <= 1f) {
            return Result3250(false, eye3250, "global_invalid_hbox")
        }
        if (!filAxisToHboxDyMm3250.isFinite()) {
            return Result3250(false, eye3250, "global_invalid_hbox_axis_y")
        }

        val scale3250 = v93250.pxPerMm3250
        if (!scale3250.isFinite() || scale3250 <= 0.1f) {
            return Result3250(false, eye3250, "global_invalid_v9_scale")
        }

        val leftV93250 =
            v93250.leftPoint3250
                ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                ?: return Result3250(false, eye3250, "global_invalid_v9_left")
        val rightV93250 =
            v93250.rightPoint3250
                ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                ?: return Result3250(false, eye3250, "global_invalid_v9_right")

        val initialRotationDeg3250 = v93250.rotationDeg3250
        if (!initialRotationDeg3250.isFinite()) {
            return Result3250(false, eye3250, "global_invalid_v9_rotation")
        }

        // V9 ya resolvió la línea física HBOX: estas X/Y son posteriores a
        // combinar V8 + RADIAL. V10 no vuelve a tomar X explícita de V8.
        val initialCenter3250 =
            PointF(
                (leftV93250.x + rightV93250.x) * 0.5f,
                (leftV93250.y + rightV93250.y) * 0.5f
            )

        val minFilX3250 = fil3250.minOf { it.x }
        val maxFilX3250 = fil3250.maxOf { it.x }
        val filCenterX3250 = (minFilX3250 + maxFilX3250) * 0.5f
        val baseCenterMm3250 = PointF(filCenterX3250, -filAxisToHboxDyMm3250)

        val initialFilRebuilt3250 =
            transformFil3250(
                filMm3250 = fil3250,
                baseCenterMm3250 = baseCenterMm3250,
                targetCenterPx3250 = initialCenter3250,
                scale3250 = scale3250,
                rotationDeg3250 = initialRotationDeg3250
            )

        // Debug amarillo = exactamente el FIL que salió de V9 cuando está disponible.
        val initialFil3250 =
            v93250.transformedFilPtsPx3250
                .takeIf { pts3250 ->
                    pts3250.size >= 16 && pts3250.all { it.x.isFinite() && it.y.isFinite() }
                }
                ?.map { PointF(it.x, it.y) }
                ?: initialFilRebuilt3250

        val evidenceAll3250 =
            evidencePolys3250
                .flatMap { it.pointsLocal }
                .filter { it.x.isFinite() && it.y.isFinite() }

        if (evidenceAll3250.size < 8) {
            return Result3250(
                available3250 = false,
                eye3250 = eye3250,
                reason3250 = "global_insufficient_evidence",
                scalePxPerMm3250 = scale3250,
                initialCenter3250 = initialCenter3250,
                v8Left3250 = PointF(leftV93250.x, leftV93250.y),
                v8Right3250 = PointF(rightV93250.x, rightV93250.y),
                initialFilPtsPx3250 = initialFil3250
            )
        }

        val box3250 = bbox3250(initialFil3250)
            ?: return Result3250(false, eye3250, "global_invalid_initial_fil_box")
        val marginPx3250 = EVIDENCE_WINDOW_MARGIN_MM_3250 * scale3250
        val evidenceWindowed3250 =
            evidenceAll3250.filter { p3250 ->
                p3250.x >= box3250[0] - marginPx3250 &&
                        p3250.x <= box3250[2] + marginPx3250 &&
                        p3250.y >= box3250[1] - marginPx3250 &&
                        p3250.y <= box3250[3] + marginPx3250
            }
        val evidence3250 =
            sampleEvenly3250(
                if (evidenceWindowed3250.isNotEmpty()) evidenceWindowed3250 else evidenceAll3250,
                MAX_EVIDENCE_POINTS_3250
            )
        val filScoreBase3250 = sampleEvenly3250(fil3250, MAX_FIL_SCORE_POINTS_3250)
        val supportTolPx3250 = SUPPORT_TOL_MM_3250 * scale3250

        var best3250: Candidate3250? = null
        var candidateCount3250 = 0

        fun better3250(candidate3250: Candidate3250, current3250: Candidate3250?): Boolean {
            current3250 ?: return true
            val a3250 = candidate3250.score3250
            val b3250 = current3250.score3250
            if (a3250.supportedSectorCount3250 != b3250.supportedSectorCount3250) {
                return a3250.supportedSectorCount3250 > b3250.supportedSectorCount3250
            }
            if (abs(a3250.coverage3250 - b3250.coverage3250) > 1e-5f) {
                return a3250.coverage3250 > b3250.coverage3250
            }
            if (
                a3250.trimmedMedianPx3250.isFinite() &&
                b3250.trimmedMedianPx3250.isFinite() &&
                abs(a3250.trimmedMedianPx3250 - b3250.trimmedMedianPx3250) > 1e-5f
            ) {
                return a3250.trimmedMedianPx3250 < b3250.trimmedMedianPx3250
            }
            return a3250.p80Px3250 < b3250.p80Px3250
        }

        fun evalCandidate3250(center3250: PointF, rotDeg3250: Float) {
            val transformed3250 =
                transformFil3250(
                    filMm3250 = filScoreBase3250,
                    baseCenterMm3250 = baseCenterMm3250,
                    targetCenterPx3250 = center3250,
                    scale3250 = scale3250,
                    rotationDeg3250 = rotDeg3250
                )
            val score3250 =
                scoreCandidate3250(
                    transformedFil3250 = transformed3250,
                    evidence3250 = evidence3250,
                    center3250 = center3250,
                    supportTolPx3250 = supportTolPx3250
                )
            val candidate3250 = Candidate3250(center3250, rotDeg3250, score3250)
            candidateCount3250++
            if (better3250(candidate3250, best3250)) best3250 = candidate3250
        }

        // COARSE rotation is now a delta around V9, not an absolute angle around zero.
        var rotDelta3250 = COARSE_ROT_MIN_DEG_3250
        while (rotDelta3250 <= COARSE_ROT_MAX_DEG_3250 + 1e-4f) {
            var tyMm3250 = -COARSE_TY_RANGE_MM_3250
            while (tyMm3250 <= COARSE_TY_RANGE_MM_3250 + 1e-4f) {
                var txMm3250 = -COARSE_TX_RANGE_MM_3250
                while (txMm3250 <= COARSE_TX_RANGE_MM_3250 + 1e-4f) {
                    evalCandidate3250(
                        center3250 = PointF(
                            initialCenter3250.x + txMm3250 * scale3250,
                            initialCenter3250.y + tyMm3250 * scale3250
                        ),
                        rotDeg3250 = initialRotationDeg3250 + rotDelta3250
                    )
                    txMm3250 += COARSE_TRANS_STEP_MM_3250
                }
                tyMm3250 += COARSE_TRANS_STEP_MM_3250
            }
            rotDelta3250 += COARSE_ROT_STEP_DEG_3250
        }

        val coarseWinner3250 =
            best3250 ?: return Result3250(
                available3250 = false,
                eye3250 = eye3250,
                reason3250 = "global_no_coarse_candidate",
                scalePxPerMm3250 = scale3250,
                initialCenter3250 = initialCenter3250,
                v8Left3250 = PointF(leftV93250.x, leftV93250.y),
                v8Right3250 = PointF(rightV93250.x, rightV93250.y),
                initialFilPtsPx3250 = initialFil3250,
                evidencePointCount3250 = evidence3250.size,
                candidateCount3250 = candidateCount3250
            )

        var fineRotDelta3250 = -FINE_ROT_RANGE_DEG_3250
        while (fineRotDelta3250 <= FINE_ROT_RANGE_DEG_3250 + 1e-4f) {
            var fineTyMm3250 = -FINE_TRANS_RANGE_MM_3250
            while (fineTyMm3250 <= FINE_TRANS_RANGE_MM_3250 + 1e-4f) {
                var fineTxMm3250 = -FINE_TRANS_RANGE_MM_3250
                while (fineTxMm3250 <= FINE_TRANS_RANGE_MM_3250 + 1e-4f) {
                    evalCandidate3250(
                        center3250 = PointF(
                            coarseWinner3250.center3250.x + fineTxMm3250 * scale3250,
                            coarseWinner3250.center3250.y + fineTyMm3250 * scale3250
                        ),
                        rotDeg3250 = coarseWinner3250.rotationDeg3250 + fineRotDelta3250
                    )
                    fineTxMm3250 += FINE_TRANS_STEP_MM_3250
                }
                fineTyMm3250 += FINE_TRANS_STEP_MM_3250
            }
            fineRotDelta3250 += FINE_ROT_STEP_DEG_3250
        }

        val winner3250 = best3250
            ?: return Result3250(false, eye3250, "global_no_fine_candidate")
        val finalFil3250 =
            transformFil3250(
                filMm3250 = fil3250,
                baseCenterMm3250 = baseCenterMm3250,
                targetCenterPx3250 = winner3250.center3250,
                scale3250 = scale3250,
                rotationDeg3250 = winner3250.rotationDeg3250
            )

        val result3250 =
            Result3250(
                available3250 = true,
                eye3250 = eye3250,
                reason3250 = "global_v9_scale_tx_ty_rot_audit",
                scalePxPerMm3250 = scale3250,
                txPx3250 = winner3250.center3250.x - initialCenter3250.x,
                tyPx3250 = winner3250.center3250.y - initialCenter3250.y,
                rotationDeg3250 = winner3250.rotationDeg3250,
                initialCenter3250 = initialCenter3250,
                finalCenter3250 = winner3250.center3250,
                v8Left3250 = PointF(leftV93250.x, leftV93250.y),
                v8Right3250 = PointF(rightV93250.x, rightV93250.y),
                initialFilPtsPx3250 = initialFil3250,
                transformedFilPtsPx3250 = finalFil3250,
                coverage3250 = winner3250.score3250.coverage3250,
                trimmedMedianPx3250 = winner3250.score3250.trimmedMedianPx3250,
                p80Px3250 = winner3250.score3250.p80Px3250,
                supportedSectorCount3250 = winner3250.score3250.supportedSectorCount3250,
                evidencePointCount3250 = evidence3250.size,
                candidateCount3250 = candidateCount3250
            )

        Log.d(
            TAG,
            String.format(
                Locale.US,
                "GLOBAL_FIL_REG_V10_3250[%s] seed=V9 scale=%.4f tx=%.2f ty=%.2f rot=%.3f cov=%.3f medPx=%.2f p80Px=%.2f sectors=%d evidence=%d candidates=%d",
                eye3250,
                result3250.scalePxPerMm3250,
                result3250.txPx3250,
                result3250.tyPx3250,
                result3250.rotationDeg3250,
                result3250.coverage3250,
                result3250.trimmedMedianPx3250,
                result3250.p80Px3250,
                result3250.supportedSectorCount3250,
                result3250.evidencePointCount3250,
                result3250.candidateCount3250
            )
        )
        return result3250
    }'''

pattern = re.compile(r'    fun solveFromV83250\(.*?\n    fun dump3250\(', re.S)
global_src, count = pattern.subn(new_solver + '\n\n    fun dump3250(', global_src, count=1)
if count != 1:
    raise SystemExit(f'expected one GlobalFil V8 solver block, found {count}')

global_src = global_src.replace(
    '"WHITE=edge  YELLOW=V8 seed  GREEN=global",',
    '"WHITE=edge  YELLOW=V9 seed  GREEN=global V10",'
)
global_path.write_text(global_src, encoding='utf-8')

# Failed tangent cutter is intentionally removed from the experiment.
tangent_path = Path('app/src/main/java/com/dg/precaldnp/vision/PolylineTangentCutDiscard3250.kt')
if tangent_path.exists():
    tangent_path.unlink()

print('Patched: tangent cut removed; V10 now consumes V9 pose')
