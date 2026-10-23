package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import android.util.Log
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Registro global experimental del FIL.
 *
 * AUDIT ONLY:
 * - V9 entrega escala y pose inicial después de combinar V8 + RADIAL.
 * - V10 NO vuelve a elegir X desde V8 ni vuelve a estimar la escala.
 * - Se refinan globalmente Tx, Ty y rotación alrededor de la pose V9.
 * - El score usa evidencia oficial global cercana al FIL y una pérdida robusta,
 *   de modo que un sector sin borde (por ejemplo nasal) no destruya la pose.
 * - No modifica autoridad ni métricas del pipeline.
 */
object GlobalFilRegistration3250 {
    private const val TAG = "GlobalFilRegistration3250"

    private const val MAX_EVIDENCE_POINTS_3250 = 520
    private const val MAX_FIL_SCORE_POINTS_3250 = 180

    private const val COARSE_ROT_MIN_DEG_3250 = -6.0f
    private const val COARSE_ROT_MAX_DEG_3250 = 6.0f
    private const val COARSE_ROT_STEP_DEG_3250 = 1.0f
    private const val COARSE_TX_RANGE_MM_3250 = 2.0f
    private const val COARSE_TY_RANGE_MM_3250 = 4.0f
    private const val COARSE_TRANS_STEP_MM_3250 = 1.0f

    private const val FINE_ROT_RANGE_DEG_3250 = 1.0f
    private const val FINE_ROT_STEP_DEG_3250 = 0.25f
    private const val FINE_TRANS_RANGE_MM_3250 = 0.75f
    private const val FINE_TRANS_STEP_MM_3250 = 0.25f

    private const val SUPPORT_TOL_MM_3250 = 0.80f
    private const val EVIDENCE_WINDOW_MARGIN_MM_3250 = 5.0f
    private const val TRIM_KEEP_FRACTION_3250 = 0.60f

    // Una espiga corta no puede comprar una pose global apenas sumando
    // uno o pocos puntos de cobertura. Sólo diferencias de cobertura
    // mayores a este deadband vencen antes que el score robusto.
    private const val V10_COVERAGE_DEADBAND_3250 = 0.02f

    // Experimento: TOP sólo aporta 20% al soporte y la cobertura.
    private const val V10_TOP_WEIGHT_3250 = 0.20f
    // TOP no gobierna Y. Las polilíneas inferiores identificadas aportan
    // una referencia independiente al binario local alrededor de V9.
    private const val V10_BOTTOM_ANCHOR_BAND_MM_3250 = 3.0f
    private const val V10_BOTTOM_RANK_TIE_MM_3250 = 0.15f
    private const val V10_BOTTOM_MIN_ANCHORS_3250 = 8

    // Pupil-centered V10 audit. Keep the same 800-ray sampling used by the
    // radial stage so the global comparison has a stable physical origin.
    private const val V10_RADIAL_RAY_COUNT_3250 = 800
    private const val V10_MIN_RADIAL_SUPPORT_3250 = 8
    private const val V10_RADIAL_HIT_DEDUPE_PX_3250 = 0.35f

    // V10 replica el criterio físico de DebugPiece: una X sólo puede votar
    // si tiene TOP + BOTTOM compatibles con el FIL ya escalado/colocado por V9.
    private const val V10_COLUMN_STEP_PX_3250 = 2
    private const val V10_MIN_PAIRED_COLUMNS_3250 = 8
    private const val V10_PAIR_HEIGHT_TOL_MM_3250 = 1.25f
    private const val V10_PAIR_MAX_DY_MM_3250 = 6.0f

    data class Result3250(
        val available3250: Boolean,
        val eye3250: String,
        val reason3250: String,
        val scalePxPerMm3250: Float = Float.NaN,
        val txPx3250: Float = Float.NaN,
        val tyPx3250: Float = Float.NaN,
        val rotationDeg3250: Float = Float.NaN,
        val initialCenter3250: PointF? = null,
        val finalCenter3250: PointF? = null,
        val pupilLocal3250: PointF? = null,
        val v8Left3250: PointF? = null,
        val v8Right3250: PointF? = null,
        val initialFilPtsPx3250: List<PointF> = emptyList(),
        val transformedFilPtsPx3250: List<PointF> = emptyList(),
        val coverage3250: Float = 0f,
        val trimmedMedianPx3250: Float = Float.NaN,
        val p80Px3250: Float = Float.NaN,
        val supportedSectorCount3250: Int = 0,
        val evidencePointCount3250: Int = 0,
        val pairedColumnCount3250: Int = 0,
        val pairedEvidencePtsPx3250: List<PointF> = emptyList(),
        val candidateCount3250: Int = 0
    )

    private data class Candidate3250(
        val center3250: PointF,
        val rotationDeg3250: Float,
        val score3250: Score3250
    )

    private data class Score3250(
        val coverage3250: Float,
        val trimmedMedianPx3250: Float,
        val p80Px3250: Float,
        val supportedSectorCount3250: Int,
        val weightedSectorSupport3250: Float = 0f,
        val bottomResidualPx3250: Float = Float.POSITIVE_INFINITY,
        val bottomAnchorCount3250: Int = 0
    )

    private data class BottomAnchor3250(
        val x3250: Float, val y3250: Float
    )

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

    private data class RadialSupport3250(
        val angleRad3250: Float,
        val seedRadiusPx3250: Float,
        val observedRadiusPx3250: Float,
        val deltaRadiusPx3250: Float,
        val observedPointPx3250: PointF
    )

    fun solveFromV93250(
        eye3250: String,
        filPtsMm3250: List<PointF>,
        hboxMm3250: Float,
        filAxisToHboxDyMm3250: Float,
        v9Fit3250: RadialHoleV9FilFit3250?,
        pupilLocal3250: PointF,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        evidenceBinaryU83250: ByteArray? = null,
        evidenceBinaryW3250: Int = 0,
        evidenceBinaryH3250: Int = 0,
        // SHADOW: reutiliza el MISMO solver pero recupera la semilla X/Y de V8.
        // No modifica la ruta oficial cuando estos campos son nulos.
        v8SeedLeft3250: PointF? = null,
        v8SeedRight3250: PointF? = null,
        v8SeedScale3250: Float? = null
    ): Result3250 {
        val v93250 =
            v9Fit3250
                ?: return Result3250(false, eye3250, "global_no_v9_fit")

        if (!v93250.available3250) {
            return Result3250(false, eye3250, "global_v9_unavailable")
        }
        if (!pupilLocal3250.x.isFinite() || !pupilLocal3250.y.isFinite()) {
            return Result3250(false, eye3250, "global_invalid_pupil_origin")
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

        val useV8Seed3250 = v8SeedLeft3250 != null && v8SeedRight3250 != null &&
            v8SeedScale3250 != null && v8SeedScale3250.isFinite() && v8SeedScale3250 > .1f
        val scale3250 = if (useV8Seed3250) v8SeedScale3250!! else v93250.pxPerMm3250
        if (!scale3250.isFinite() || scale3250 <= 0.1f) {
            return Result3250(false, eye3250, "global_invalid_v9_scale")
        }

        val leftV93250 =
            (if (useV8Seed3250) v8SeedLeft3250 else v93250.leftPoint3250)
                ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                ?: return Result3250(false, eye3250, "global_invalid_v9_left")
        val rightV93250 =
            (if (useV8Seed3250) v8SeedRight3250 else v93250.rightPoint3250)
                ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                ?: return Result3250(false, eye3250, "global_invalid_v9_right")

        val initialRotationDeg3250 = if (useV8Seed3250) 0f else v93250.rotationDeg3250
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

        // CONTRATO V10: el contorno es exactamente el FIL de V9.
        // Se prohíbe reconstruirlo desde FIL corregido en mm porque puede
        // introducir un cambio de tamaño/forma incluso con px/mm fijo.
        val originalFil3250 = v93250.transformedFilPtsPx3250
            .takeIf { pts3250 -> pts3250.size >= 16 &&
                pts3250.all { it.x.isFinite() && it.y.isFinite() } }
            ?: return Result3250(false, eye3250, "global_v9_contour_required_no_rescale")
        // La geometria del FIL se mantiene: se deshace la ROTACION y escala V9
        // y se recoloca desde el par V8. De otro modo heredariamos +7.61deg.
        val initialFil3250 = if (useV8Seed3250) {
            val vl3250 = checkNotNull(v93250.leftPoint3250)
            val vr3250 = checkNotNull(v93250.rightPoint3250)
            val oldScale3250 = v93250.pxPerMm3250
            val oldCenter3250 = PointF((vl3250.x+vr3250.x)*.5f,(vl3250.y+vr3250.y)*.5f)
            val rad3250 = Math.toRadians((-v93250.rotationDeg3250).toDouble())
            val c3250 = cos(rad3250).toFloat()
            val sn3250 = sin(rad3250).toFloat()
            val k3250 = scale3250 / oldScale3250
            originalFil3250.map { q3250 ->
                val dx3250 = q3250.x-oldCenter3250.x
                val dy3250 = q3250.y-oldCenter3250.y
                PointF(initialCenter3250.x + k3250*(c3250*dx3250-sn3250*dy3250),
                    initialCenter3250.y + k3250*(sn3250*dx3250+c3250*dy3250))
            }
        } else originalFil3250.map { PointF(it.x,it.y) }
        if (useV8Seed3250) Log.i(TAG,
            "V10_FROM_V8_SEED3250[$eye3250] v8Scale=$scale3250 " +
            "v9Scale=${v93250.pxPerMm3250} originalV9Rot=${v93250.rotationDeg3250} " +
            "seedRot=0 anchorL=${leftV93250.x} anchorR=${rightV93250.x} " +
            "authority=SHADOW_ONLY")

        // -------------------------------------------------------------
        // V10 EVIDENCE AUTHORITY - PUPIL CENTERED
        //
        // V9 already supplies scale + approximate pose. The known pupil is
        // the observation origin. For each of the 800 pupil rays we compute
        // where the V9-scaled FIL should lie, inspect ALL observed hits on
        // that same ray, and keep only the hit nearest to the expected FIL
        // radius inside the existing 5 mm evidence window.
        //
        // First contact has no special authority here: internal and external
        // loose lines do not participate when they are radially inconsistent
        // with the already-scaled/placed FIL.
        // -------------------------------------------------------------
        val binaryEvidenceValid3250 =
            evidenceBinaryU83250 != null &&
                    evidenceBinaryW3250 > 0 &&
                    evidenceBinaryH3250 > 0 &&
                    evidenceBinaryU83250.size >=
                    evidenceBinaryW3250 * evidenceBinaryH3250

        val evidenceSource3250 =
            if (binaryEvidenceValid3250) {
                "DIRECT_BINARY_EVIDENCE"
            } else {
                "OFFICIAL_EDGE_POLYLINES"
            }

        val pairedColumns3250 =
            if (binaryEvidenceValid3250) {
                buildPupilRadialSupportFromBinaryV93250(
                    pupilLocal3250 = pupilLocal3250,
                    initialFil3250 = initialFil3250,
                    evidenceBinaryU83250 = evidenceBinaryU83250!!,
                    evidenceW3250 = evidenceBinaryW3250,
                    evidenceH3250 = evidenceBinaryH3250,
                    scale3250 = scale3250,
                    eye3250 = eye3250
                )
            } else {
                buildPupilRadialSupportFromV93250(
                    pupilLocal3250 = pupilLocal3250,
                    initialFil3250 = initialFil3250,
                    evidencePolys3250 = evidencePolys3250,
                    scale3250 = scale3250,
                    eye3250 = eye3250
                )
            }

        val pairedEvidencePts3250 =
            pairedColumns3250.map { it.observedPointPx3250 }

        val absDeltaMm3250 =
            pairedColumns3250
                .map { abs(it.deltaRadiusPx3250) / scale3250 }
                .sorted()

        val innerCount3250 = pairedColumns3250.count { it.deltaRadiusPx3250 < -0.25f }
        val outerCount3250 = pairedColumns3250.count { it.deltaRadiusPx3250 > 0.25f }
        val nearCount3250 = pairedColumns3250.size - innerCount3250 - outerCount3250

        Log.d(
            TAG,
            "GLOBAL_FIL_V10_PUPIL_RADIAL3250[$eye3250] " +
                    "supports=${pairedColumns3250.size}/$V10_RADIAL_RAY_COUNT_3250 " +
                    "inner=$innerCount3250 outer=$outerCount3250 near=$nearCount3250 " +
                    "medianAbsDeltaMm=${fmt33250(percentile3250(absDeltaMm3250, 0.50f))} " +
                    "p80AbsDeltaMm=${fmt33250(percentile3250(absDeltaMm3250, 0.80f))} " +
                    "windowMm=$EVIDENCE_WINDOW_MARGIN_MM_3250 " +
                    "policy=PUPIL_RADIAL_NEAREST_TO_V9 source=$evidenceSource3250"
        )

        if (pairedColumns3250.size < V10_MIN_RADIAL_SUPPORT_3250) {
            return Result3250(
                available3250 = false,
                eye3250 = eye3250,
                reason3250 = "global_v10_insufficient_pupil_radial_support",
                scalePxPerMm3250 = scale3250,
                initialCenter3250 = initialCenter3250,
                pupilLocal3250 = PointF(pupilLocal3250.x, pupilLocal3250.y),
                v8Left3250 = PointF(leftV93250.x, leftV93250.y),
                v8Right3250 = PointF(rightV93250.x, rightV93250.y),
                initialFilPtsPx3250 = initialFil3250,
                evidencePointCount3250 = pairedEvidencePts3250.size,
                pairedColumnCount3250 = pairedColumns3250.size,
                pairedEvidencePtsPx3250 = pairedEvidencePts3250
            )
        }

        val scoringEvidencePts3250 =
            sampleEvenly3250(pairedEvidencePts3250, MAX_EVIDENCE_POINTS_3250)

        val filScoreBase3250 = sampleEvenly3250(initialFil3250, MAX_FIL_SCORE_POINTS_3250)
        val supportTolPx3250 = SUPPORT_TOL_MM_3250 * scale3250
        val bottomAnchors3250 = buildIdentifiedBottomAnchors3250(
            evidencePolys3250, initialFil3250, pupilLocal3250, scale3250
        )
        val bottomYAuthority3250 = bottomAnchors3250.size >= V10_BOTTOM_MIN_ANCHORS_3250
        Log.d(TAG, "GLOBAL_V10_BOTTOM_IDENTIFIED3250[$eye3250] " +
            "anchorCount=${bottomAnchors3250.size} active=$bottomYAuthority3250 " +
            "min=$V10_BOTTOM_MIN_ANCHORS_3250 " +
            "source=IDENTIFIED_POLYLINES independentFromBinaryCorridor=true " +
            "topWeight=$V10_TOP_WEIGHT_3250")

        var best3250: Candidate3250? = null
        var candidateCount3250 = 0

        fun better3250(candidate3250: Candidate3250, current3250: Candidate3250?): Boolean {
            current3250 ?: return true
            val a3250 = candidate3250.score3250
            val b3250 = current3250.score3250

            // Y se justifica con el arco inferior de polilíneas identificadas.
            // Sólo domina cuando hay suficiente evidencia distribuida.
            if (bottomYAuthority3250 &&
                a3250.bottomResidualPx3250.isFinite() &&
                b3250.bottomResidualPx3250.isFinite()) {
                val difference3250 = a3250.bottomResidualPx3250 - b3250.bottomResidualPx3250
                if (abs(difference3250) > V10_BOTTOM_RANK_TIE_MM_3250 * scale3250) {
                    return difference3250 < 0f
                }
            }

            // Sectores con peso separado; TOP 0.2, inferiores/laterales 1.0.
            val ds3250 = a3250.weightedSectorSupport3250 - b3250.weightedSectorSupport3250
            if (abs(ds3250) > 0.1f) return ds3250 > 0f

            val coverageDelta3250 = a3250.coverage3250 - b3250.coverage3250
            if (abs(coverageDelta3250) > V10_COVERAGE_DEADBAND_3250) {
                return coverageDelta3250 > 0f
            }

            if (a3250.trimmedMedianPx3250.isFinite() &&
                b3250.trimmedMedianPx3250.isFinite() &&
                abs(a3250.trimmedMedianPx3250 - b3250.trimmedMedianPx3250) > 1e-5f) {
                return a3250.trimmedMedianPx3250 < b3250.trimmedMedianPx3250
            }
            if (a3250.p80Px3250.isFinite() && b3250.p80Px3250.isFinite() &&
                abs(a3250.p80Px3250 - b3250.p80Px3250) > 1e-5f) {
                return a3250.p80Px3250 < b3250.p80Px3250
            }
            return a3250.coverage3250 > b3250.coverage3250
        }

        fun evalCandidate3250(center3250: PointF, rotDeg3250: Float) {
            val transformed3250 =
                transformRigidFilV93250(
                    v9Pts3250 = filScoreBase3250,
                    v9Center3250 = initialCenter3250,
                    targetCenter3250 = center3250,
                    rotationDeltaDeg3250 = rotDeg3250 - initialRotationDeg3250
                )
            val score3250 =
                scoreCandidatePupilRadialEvidence3250(
                    transformedFil3250 = transformed3250,
                    evidencePts3250 = scoringEvidencePts3250,
                    pupilLocal3250 = pupilLocal3250,
                    supportTolPx3250 = supportTolPx3250,
                    bottomAnchors3250 = if (bottomYAuthority3250) bottomAnchors3250 else emptyList()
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
                pupilLocal3250 = PointF(pupilLocal3250.x, pupilLocal3250.y),
                v8Left3250 = PointF(leftV93250.x, leftV93250.y),
                v8Right3250 = PointF(rightV93250.x, rightV93250.y),
                initialFilPtsPx3250 = initialFil3250,
                evidencePointCount3250 = pairedEvidencePts3250.size,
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
            transformRigidFilV93250(
                v9Pts3250 = initialFil3250,
                v9Center3250 = initialCenter3250,
                targetCenter3250 = winner3250.center3250,
                rotationDeltaDeg3250 = winner3250.rotationDeg3250 - initialRotationDeg3250
            )

        // Audita distancias internas consecutivas del contorno original.
        // La diferencia entre segmentos debe ser ~= 0 por rigidez.
        var maxEdgeDeltaPx3250 = 0f
        for (i3250 in initialFil3250.indices) {
            val j3250 = (i3250 + 1) % initialFil3250.size
            val v9a3250 = initialFil3250[i3250]
            val v9b3250 = initialFil3250[j3250]
            val v10a3250 = finalFil3250[i3250]
            val v10b3250 = finalFil3250[j3250]
            val lenV93250 = sqrt(
                (v9a3250.x - v9b3250.x) * (v9a3250.x - v9b3250.x) +
                    (v9a3250.y - v9b3250.y) * (v9a3250.y - v9b3250.y)
            )
            val lenV103250 = sqrt(
                (v10a3250.x - v10b3250.x) * (v10a3250.x - v10b3250.x) +
                    (v10a3250.y - v10b3250.y) * (v10a3250.y - v10b3250.y)
            )
            maxEdgeDeltaPx3250 = max(maxEdgeDeltaPx3250, abs(lenV103250 - lenV93250))
        }
        Log.d(
            TAG,
            "GLOBAL_FIL_V10_RIGID_CONTRACT3250[" + eye3250 + "] " +
                "points=" + initialFil3250.size +
                " source=V9_TRANSFORMED_FIL scaleFactor=1.0000 " +
                "pxPerMm=" + fmt43250(scale3250) +
                " maxEdgeDeltaPx=" + fmt43250(maxEdgeDeltaPx3250) +
                " txPx=" + fmt23250(winner3250.center3250.x - initialCenter3250.x) +
                " tyPx=" + fmt23250(winner3250.center3250.y - initialCenter3250.y) +
                " rotDeltaDeg=" + fmt33250(winner3250.rotationDeg3250 - initialRotationDeg3250)
        )

        val result3250 =
            Result3250(
                available3250 = true,
                eye3250 = eye3250,
                reason3250 = "global_v9_pupil_radial_tx_ty_rot_audit",
                scalePxPerMm3250 = scale3250,
                txPx3250 = winner3250.center3250.x - initialCenter3250.x,
                tyPx3250 = winner3250.center3250.y - initialCenter3250.y,
                rotationDeg3250 = winner3250.rotationDeg3250,
                initialCenter3250 = initialCenter3250,
                pupilLocal3250 = PointF(pupilLocal3250.x, pupilLocal3250.y),
                finalCenter3250 = winner3250.center3250,
                v8Left3250 = PointF(leftV93250.x, leftV93250.y),
                v8Right3250 = PointF(rightV93250.x, rightV93250.y),
                initialFilPtsPx3250 = initialFil3250,
                transformedFilPtsPx3250 = finalFil3250,
                coverage3250 = winner3250.score3250.coverage3250,
                trimmedMedianPx3250 = winner3250.score3250.trimmedMedianPx3250,
                p80Px3250 = winner3250.score3250.p80Px3250,
                supportedSectorCount3250 = winner3250.score3250.supportedSectorCount3250,
                evidencePointCount3250 = pairedEvidencePts3250.size,
                pairedColumnCount3250 = pairedColumns3250.size,
                pairedEvidencePtsPx3250 = pairedEvidencePts3250,
                candidateCount3250 = candidateCount3250
            )

        Log.d(
            TAG,
            "GLOBAL_FIL_V10_SCORE_POLICY3250[$eye3250] " +
                    "order=BOTTOM_POLY_RESIDUAL_THEN_WEIGHTED_SECTORS_THEN_COVERAGE " +
                    "topWeight=$V10_TOP_WEIGHT_3250 bottomAnchors=${bottomAnchors3250.size} " +
                    "bottomYActive=$bottomYAuthority3250 " +
                    "bottomMedianPx=${winner3250.score3250.bottomResidualPx3250} " +
                    "weightedSectorSupport=${winner3250.score3250.weightedSectorSupport3250} " +
                    "coverageDeadband=$V10_COVERAGE_DEADBAND_3250"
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
    }

    /**
     * V10 directo sobre el binario 11.
     *
     * No usa findContours ni reconstruye segmentos. Para cada uno de los
     * 800 rayos centrados en pupila, toma el radio esperado del FIL V9 y
     * busca píxeles activos únicamente dentro de +/-5 mm. Conserva el
     * impacto cuya proyección radial queda más cerca del radio esperado.
     */
    private fun buildPupilRadialSupportFromBinaryV93250(
        pupilLocal3250: PointF,
        initialFil3250: List<PointF>,
        evidenceBinaryU83250: ByteArray,
        evidenceW3250: Int,
        evidenceH3250: Int,
        scale3250: Float,
        eye3250: String
    ): List<RadialSupport3250> {
        if (
            initialFil3250.size < 8 ||
            !pupilLocal3250.x.isFinite() ||
            !pupilLocal3250.y.isFinite() ||
            !scale3250.isFinite() ||
            scale3250 <= 0.1f ||
            evidenceW3250 <= 0 ||
            evidenceH3250 <= 0 ||
            evidenceBinaryU83250.size < evidenceW3250 * evidenceH3250
        ) {
            return emptyList()
        }

        val maxDeltaPx3250 =
            EVIDENCE_WINDOW_MARGIN_MM_3250 * scale3250

        val out3250 =
            ArrayList<RadialSupport3250>(
                V10_RADIAL_RAY_COUNT_3250
            )

        var seedRayCount3250 = 0
        var observedRayCount3250 = 0

        for (ray3250 in 0 until V10_RADIAL_RAY_COUNT_3250) {
            val angle3250 =
                (
                    2.0 * Math.PI * ray3250.toDouble() /
                            V10_RADIAL_RAY_COUNT_3250.toDouble()
                    ).toFloat()

            val ux3250 = cos(angle3250)
            val uy3250 = sin(angle3250)

            val seedRadius3250 =
                rayHitsClosedContour3250(
                    origin3250 = pupilLocal3250,
                    ux3250 = ux3250,
                    uy3250 = uy3250,
                    contour3250 = initialFil3250
                )
                    .minOrNull()
                    ?: continue

            seedRayCount3250++

            val observedRadius3250 =
                nearestBinaryRadiusToSeed3250(
                    origin3250 = pupilLocal3250,
                    ux3250 = ux3250,
                    uy3250 = uy3250,
                    seedRadiusPx3250 = seedRadius3250,
                    maxDeltaPx3250 = maxDeltaPx3250,
                    evidenceBinaryU83250 = evidenceBinaryU83250,
                    evidenceW3250 = evidenceW3250,
                    evidenceH3250 = evidenceH3250
                )
                    ?: continue

            observedRayCount3250++

            val delta3250 =
                observedRadius3250 - seedRadius3250

            out3250 += RadialSupport3250(
                angleRad3250 = angle3250,
                seedRadiusPx3250 = seedRadius3250,
                observedRadiusPx3250 = observedRadius3250,
                deltaRadiusPx3250 = delta3250,
                observedPointPx3250 = PointF(
                    pupilLocal3250.x + ux3250 * observedRadius3250,
                    pupilLocal3250.y + uy3250 * observedRadius3250
                )
            )
        }

        Log.d(
            TAG,
            "GLOBAL_FIL_V10_RADIAL_SCAN3250[$eye3250] " +
                    "seedRays=$seedRayCount3250 observedRays=$observedRayCount3250 " +
                    "kept=${out3250.size} rejectedFar=0 " +
                    "windowMm=$EVIDENCE_WINDOW_MARGIN_MM_3250 usesFirstHit=false " +
                    "source=DIRECT_BINARY_EVIDENCE directBinary=true"
        )

        return out3250
    }

    private fun nearestBinaryRadiusToSeed3250(
        origin3250: PointF,
        ux3250: Float,
        uy3250: Float,
        seedRadiusPx3250: Float,
        maxDeltaPx3250: Float,
        evidenceBinaryU83250: ByteArray,
        evidenceW3250: Int,
        evidenceH3250: Int
    ): Float? {
        if (
            !seedRadiusPx3250.isFinite() ||
            seedRadiusPx3250 <= 0f ||
            !maxDeltaPx3250.isFinite() ||
            maxDeltaPx3250 <= 0f
        ) {
            return null
        }

        val minRadius3250 =
            max(0.5f, seedRadiusPx3250 - maxDeltaPx3250)

        val maxRadius3250 =
            seedRadiusPx3250 + maxDeltaPx3250

        var bestRadius3250 = Float.NaN
        var bestAbsDelta3250 = Float.POSITIVE_INFINITY

        // Medio píxel evita saltarnos crestas NMS de un píxel cuando el rayo
        // cae entre centros de píxel. El vecindario 3x3 sólo da tolerancia
        // lateral; la selección sigue siendo por distancia radial a V9.
        var radiusProbe3250 = minRadius3250
        while (radiusProbe3250 <= maxRadius3250 + 1.0e-4f) {
            val cx3250 =
                (origin3250.x + ux3250 * radiusProbe3250)
                    .roundToInt()

            val cy3250 =
                (origin3250.y + uy3250 * radiusProbe3250)
                    .roundToInt()

            for (yy3250 in cy3250 - 1..cy3250 + 1) {
                if (yy3250 !in 0 until evidenceH3250) continue

                for (xx3250 in cx3250 - 1..cx3250 + 1) {
                    if (xx3250 !in 0 until evidenceW3250) continue

                    val idx3250 =
                        yy3250 * evidenceW3250 + xx3250

                    if (
                        (evidenceBinaryU83250[idx3250].toInt() and 0xFF) == 0
                    ) {
                        continue
                    }

                    val dx3250 =
                        xx3250.toFloat() - origin3250.x

                    val dy3250 =
                        yy3250.toFloat() - origin3250.y

                    val projectedRadius3250 =
                        dx3250 * ux3250 +
                                dy3250 * uy3250

                    if (projectedRadius3250 <= 0f) continue

                    val lateralDistance3250 =
                        abs(
                            dx3250 * uy3250 -
                                    dy3250 * ux3250
                        )

                    if (lateralDistance3250 > 1.25f) continue

                    val absDelta3250 =
                        abs(
                            projectedRadius3250 -
                                    seedRadiusPx3250
                        )

                    if (absDelta3250 > maxDeltaPx3250) continue

                    if (absDelta3250 < bestAbsDelta3250) {
                        bestAbsDelta3250 = absDelta3250
                        bestRadius3250 = projectedRadius3250
                    }
                }
            }

            radiusProbe3250 += 0.5f
        }

        return bestRadius3250
            .takeIf { it.isFinite() }
    }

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

    /**
     * Anclas del arco inferior identificado: se extraen de POLILINEAS,
     * nunca del binario de +/-5mm que se selecciona alrededor del V9.
     * El FIL V9 sólo limita la zona de búsqueda (banda de 3mm); no
     * reemplaza ni crea evidencia de un borde ausente.
     */
    private fun lowerFilYAtX3250(fil3250: List<PointF>, x3250: Float,
                                pupilY3250: Float): Float? {
        if (!x3250.isFinite()) return null
        var found3250 = Float.NEGATIVE_INFINITY
        for (i3250 in fil3250.indices) {
            val a3250 = fil3250[i3250]
            val b3250 = fil3250[(i3250+1) % fil3250.size]
            val dx3250 = b3250.x - a3250.x
            if (abs(dx3250) < 1e-5f) {
                if (abs(x3250-a3250.x) < 0.005f)
                    found3250 = max(found3250, max(a3250.y,b3250.y))
            } else {
                val t3250 = (x3250-a3250.x)/dx3250
                if (t3250 >= 0f && t3250 <= 1f) {
                    val y3250 = a3250.y + t3250*(b3250.y-a3250.y)
                    if (y3250 > pupilY3250+1f) found3250 = max(found3250,y3250)
                }
            }
        }
        return found3250.takeIf{it.isFinite() && it > pupilY3250+1f}
    }

    private fun buildIdentifiedBottomAnchors3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        seedFil3250: List<PointF>, pupil3250: PointF, scale3250: Float
    ): List<BottomAnchor3250> {
        if (polys3250.isEmpty() || seedFil3250.size < 16) return emptyList()
        val left3250 = seedFil3250.minOf{it.x}
        val right3250 = seedFil3250.maxOf{it.x}
        val width3250 = right3250-left3250
        if(width3250 < 40f) return emptyList()
        val xMin3250 = left3250 + width3250*0.16f
        val xMax3250 = right3250 - width3250*0.16f
        val bottomBandStart3250 = seedFil3250.maxOf{it.y} - 7f*scale3250
        val minY3250 = max(pupil3250.y+7f*scale3250,bottomBandStart3250)
        val buckets3250 = HashMap<Int, Pair<BottomAnchor3250,Float>>()
        for(poly3250 in polys3250) {
            if(poly3250.perimeterPx < 22.0) continue
            // Cada polilínea puede contener arcos mixtos: decidir por punto.
            for(p3250 in poly3250.pointsLocal) {
                if(!p3250.x.isFinite() || !p3250.y.isFinite() ||
                    p3250.x !in xMin3250..xMax3250 || p3250.y < minY3250) continue
                val predictedY3250 =
                    lowerFilYAtX3250(seedFil3250,p3250.x,pupil3250.y) ?: continue
                val distance3250 = abs(p3250.y-predictedY3250)
                if(distance3250 > V10_BOTTOM_ANCHOR_BAND_MM_3250*scale3250) continue
                val bucket3250 = (p3250.x/4f).toInt()
                val current3250 = buckets3250[bucket3250]
                if(current3250 == null || distance3250 < current3250.second)
                    buckets3250[bucket3250] =
                        BottomAnchor3250(p3250.x,p3250.y) to distance3250
            }
        }
        val anchors3250 = buckets3250.values.map{it.first}.sortedBy{it.x3250}
        if(anchors3250.size < V10_BOTTOM_MIN_ANCHORS_3250 ||
            anchors3250.last().x3250-anchors3250.first().x3250 < width3250*0.23f)
            return emptyList()
        // Máximo 32 anclas distribuidas horizontalmente: ninguna zona gana
        // por aportar cientos de puntos en un pequeño fragmento.
        return sampleEvenly3250(anchors3250.map{ PointF(it.x3250,it.y3250) },32)
            .map{BottomAnchor3250(it.x,it.y)}
    }

    private fun scoreCandidatePupilRadialEvidence3250(
        transformedFil3250: List<PointF>,
        evidencePts3250: List<PointF>,
        pupilLocal3250: PointF,
        supportTolPx3250: Float,
        bottomAnchors3250: List<BottomAnchor3250>
    ): Score3250 {
        if (transformedFil3250.size < 3 || evidencePts3250.isEmpty()) {
            return Score3250(0f, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, 0)
        }
        val distancesWeighted3250 = ArrayList<Pair<Float,Float>>(evidencePts3250.size)
        val sectorTotal3250 = IntArray(4)
        val sectorSupported3250 = IntArray(4)
        var totalWeight3250 = 0f
        var supportedWeight3250 = 0f

        evidencePts3250.forEach { p3250 ->
            val d3250 = distancePointToClosedPolyline3250(p3250, transformedFil3250)
            val dx3250 = p3250.x - pupilLocal3250.x
            val dy3250 = p3250.y - pupilLocal3250.y
            val sector3250 = if (abs(dx3250) >= abs(dy3250)) {
                if (dx3250 >= 0f) 0 else 2 // right/left
            } else {
                if (dy3250 >= 0f) 1 else 3 // bottom/top
            }
            val weight3250 = if (sector3250 == 3) V10_TOP_WEIGHT_3250 else 1.0f
            if(d3250.isFinite()) distancesWeighted3250 += d3250 to weight3250
            totalWeight3250 += weight3250
            sectorTotal3250[sector3250]++
            if (d3250 <= supportTolPx3250) {
                supportedWeight3250 += weight3250
                sectorSupported3250[sector3250]++
            }
        }

        if(distancesWeighted3250.isEmpty()) {
            return Score3250(0f, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, 0)
        }
        val sorted3250 = distancesWeighted3250.sortedBy{it.first}
        val totalFiniteWeight3250 = sorted3250.sumOf{it.second.toDouble()}.toFloat()
        fun weightedPercentile3250(p3250: Float): Float {
            val target3250 = totalFiniteWeight3250 * p3250
            var acc3250 = 0f
            for (item3250 in sorted3250) {
                acc3250 += item3250.second
                if(acc3250 >= target3250) return item3250.first
            }
            return sorted3250.last().first
        }
        var sectors3250 = 0
        var weightedSectors3250 = 0f
        for (sector3250 in 0..3) {
            val total3250 = sectorTotal3250[sector3250]
            if(total3250 > 0 &&
                sectorSupported3250[sector3250].toFloat()/total3250.toFloat() >= 0.15f) {
                sectors3250++
                weightedSectors3250 += if(sector3250 == 3) V10_TOP_WEIGHT_3250 else 1f
            }
        }

        val bottomErrors3250 = bottomAnchors3250.mapNotNull { p3250 ->
            val predicted3250 =
                lowerFilYAtX3250(transformedFil3250,p3250.x3250,pupilLocal3250.y)
            predicted3250?.let{abs(it-p3250.y3250)}
        }.sorted()
        val bottomResidual3250 =
            if(bottomErrors3250.size >= V10_BOTTOM_MIN_ANCHORS_3250)
                percentile3250(bottomErrors3250,0.50f)
            else Float.POSITIVE_INFINITY
        return Score3250(
            coverage3250 = if(totalWeight3250>0f) supportedWeight3250/totalWeight3250 else 0f,
            trimmedMedianPx3250 = weightedPercentile3250(TRIM_KEEP_FRACTION_3250*0.5f),
            p80Px3250 = weightedPercentile3250(0.80f),
            supportedSectorCount3250 = sectors3250,
            weightedSectorSupport3250 = weightedSectors3250,
            bottomResidualPx3250 = bottomResidual3250,
            bottomAnchorCount3250 = bottomErrors3250.size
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

    private fun buildPairedColumnsFromV93250(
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

    /**
     * Rigid transformation only: V10 puede desplazar y rotar el FIL V9,
     * nunca multiplicar su tamaño ni sustituirlo por otra geometría.
     * Ángulo expresado como delta respecto a la rotación inicial de V9.
     */
    private fun transformRigidFilV93250(
        v9Pts3250: List<PointF>,
        v9Center3250: PointF,
        targetCenter3250: PointF,
        rotationDeltaDeg3250: Float
    ): List<PointF> {
        val rad3250 = Math.toRadians(rotationDeltaDeg3250.toDouble())
        val c3250 = cos(rad3250).toFloat()
        val s3250 = sin(rad3250).toFloat()
        return v9Pts3250.map { p3250 ->
            val dx3250 = p3250.x - v9Center3250.x
            val dy3250 = p3250.y - v9Center3250.y
            PointF(
                targetCenter3250.x + dx3250 * c3250 - dy3250 * s3250,
                targetCenter3250.y + dx3250 * s3250 + dy3250 * c3250
            )
        }
    }

    private fun sampleEvenly3250(
        points3250: List<PointF>,
        maxCount3250: Int
    ): List<PointF> {
        if (points3250.size <= maxCount3250 || maxCount3250 <= 0) {
            return points3250
        }

        val out3250 = ArrayList<PointF>(maxCount3250)

        for (i3250 in 0 until maxCount3250) {
            val index3250 =
                (
                        i3250.toLong() *
                                (points3250.size - 1).toLong() /
                                (maxCount3250 - 1).coerceAtLeast(1).toLong()
                        )
                    .toInt()
                    .coerceIn(0, points3250.lastIndex)

            out3250 += points3250[index3250]
        }

        return out3250
    }

    private fun percentile3250(
        values3250: List<Float>,
        fraction3250: Float
    ): Float {
        val clean3250 =
            values3250.filter { it.isFinite() }.sorted()

        if (clean3250.isEmpty()) {
            return Float.POSITIVE_INFINITY
        }

        val index3250 =
            ((clean3250.size - 1) * fraction3250.coerceIn(0f, 1f))
                .roundToInt()
                .coerceIn(0, clean3250.lastIndex)

        return clean3250[index3250]
    }

    private fun bbox3250(points3250: List<PointF>): FloatArray? {
        if (points3250.isEmpty()) return null

        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        for (p3250 in points3250) {
            if (!p3250.x.isFinite() || !p3250.y.isFinite()) continue

            minX3250 = min(minX3250, p3250.x)
            minY3250 = min(minY3250, p3250.y)
            maxX3250 = max(maxX3250, p3250.x)
            maxY3250 = max(maxY3250, p3250.y)
        }

        if (
            !minX3250.isFinite() ||
            !minY3250.isFinite() ||
            !maxX3250.isFinite() ||
            !maxY3250.isFinite()
        ) {
            return null
        }

        return floatArrayOf(
            minX3250,
            minY3250,
            maxX3250,
            maxY3250
        )
    }

    private fun fmt23250(v3250: Float): String =
        if (v3250.isFinite()) {
            String.format(Locale.US, "%.2f", v3250)
        } else {
            "NaN"
        }

    private fun fmt33250(v3250: Float): String =
        if (v3250.isFinite()) {
            String.format(Locale.US, "%.3f", v3250)
        } else {
            "NaN"
        }

    private fun fmt43250(v3250: Float): String =
        if (v3250.isFinite()) {
            String.format(Locale.US, "%.4f", v3250)
        } else {
            "NaN"
        }
}
