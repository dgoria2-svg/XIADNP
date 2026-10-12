package com.dg.precaldnp.facepipeline.seed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.net.Uri
import android.util.Log
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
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
        val supportedSectorCount3250: Int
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
        evidenceBinaryH3250: Int = 0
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

        // CONTRATO V10: el contorno es exactamente el FIL de V9.
        // Se prohíbe reconstruirlo desde FIL corregido en mm porque puede
        // introducir un cambio de tamaño/forma incluso con px/mm fijo.
        val initialFil3250 =
            v93250.transformedFilPtsPx3250
                .takeIf { pts3250 ->
                    pts3250.size >= 16 &&
                        pts3250.all { it.x.isFinite() && it.y.isFinite() }
                }
                ?.map { PointF(it.x, it.y) }
                ?: return Result3250(
                    available3250 = false,
                    eye3250 = eye3250,
                    reason3250 = "global_v9_contour_required_no_rescale"
                )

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

        var best3250: Candidate3250? = null
        var candidateCount3250 = 0

        fun better3250(candidate3250: Candidate3250, current3250: Candidate3250?): Boolean {
            current3250 ?: return true
            val a3250 = candidate3250.score3250
            val b3250 = current3250.score3250

            // 1) Conservar cobertura angular global.
            if (a3250.supportedSectorCount3250 != b3250.supportedSectorCount3250) {
                return a3250.supportedSectorCount3250 > b3250.supportedSectorCount3250
            }

            // 2) La cobertura sólo manda si la mejora es material.
            // Un pico local corto puede agregar unos pocos soportes y antes
            // ganaba automáticamente, aunque empeorara el ajuste del resto.
            val coverageDelta3250 =
                a3250.coverage3250 - b3250.coverage3250

            if (abs(coverageDelta3250) > V10_COVERAGE_DEADBAND_3250) {
                return coverageDelta3250 > 0f
            }

            // 3) Dentro del deadband manda la geometría robusta del conjunto.
            if (
                a3250.trimmedMedianPx3250.isFinite() &&
                b3250.trimmedMedianPx3250.isFinite() &&
                abs(a3250.trimmedMedianPx3250 - b3250.trimmedMedianPx3250) > 1e-5f
            ) {
                return a3250.trimmedMedianPx3250 < b3250.trimmedMedianPx3250
            }

            if (
                a3250.p80Px3250.isFinite() &&
                b3250.p80Px3250.isFinite() &&
                abs(a3250.p80Px3250 - b3250.p80Px3250) > 1e-5f
            ) {
                return a3250.p80Px3250 < b3250.p80Px3250
            }

            // 4) Desempate final: más cobertura.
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
                    "order=SECTORS_THEN_MATERIAL_COVERAGE_THEN_TRIMMED_MEDIAN_THEN_P80 " +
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
     * Combina los dos dumps V10 ya generados para mostrarlos juntos en Results.
     * Sólo cambia la vista en pantalla; no cambia autoridad ni métricas.
     */
    fun combineDumpsForResults3250(
        ctx3250: Context,
        odUriStr3250: String?,
        oiUriStr3250: String?,
        name3250: String = "GLOBALFIL_V10_RESULTS_3250.png"
    ): String? {

        fun decode3250(token3250: String?): Bitmap? {
            val raw3250 =
                token3250
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: return null

            return try {
                val uri3250 =
                    Uri.parse(
                        raw3250
                    )

                ctx3250.contentResolver
                    .openInputStream(
                        uri3250
                    )
                    ?.use {
                        BitmapFactory.decodeStream(
                            it
                        )
                    }
            } catch (t3250: Throwable) {
                Log.w(
                    TAG,
                    "GLOBAL_FIL_RESULTS_COMBINE3250 decode fail uri=$raw3250",
                    t3250
                )
                null
            }
        }

        val odBmp3250 =
            decode3250(
                odUriStr3250
            )

        val oiBmp3250 =
            decode3250(
                oiUriStr3250
            )

        val bmps3250 =
            listOfNotNull(
                odBmp3250,
                oiBmp3250
            )

        if (bmps3250.isEmpty()) {
            return null
        }

        val outW3250 =
            bmps3250.sumOf {
                it.width
            }
                .coerceAtLeast(1)

        val outH3250 =
            bmps3250.maxOf {
                it.height
            }
                .coerceAtLeast(1)

        val out3250 =
            Bitmap.createBitmap(
                outW3250,
                outH3250,
                Bitmap.Config.ARGB_8888
            )

        return try {
            val canvas3250 =
                Canvas(
                    out3250
                )

            canvas3250.drawColor(
                Color.BLACK
            )

            var x3250 = 0f

            bmps3250.forEach {
                canvas3250.drawBitmap(
                    it,
                    x3250,
                    0f,
                    null
                )

                x3250 +=
                    it.width.toFloat()
            }

            EdgeMapPolylineDebugRenderer3250
                .saveBitmapToGallery3250(
                    ctx3250,
                    out3250,
                    name3250
                )
        } finally {
            out3250.recycle()

            odBmp3250?.recycle()

            if (
                oiBmp3250 !==
                odBmp3250
            ) {
                oiBmp3250?.recycle()
            }
        }
    }


    /**
     * Evidencia MIX: cruce bidireccional con distancia EUCLIDEA estricta < 1 mm.
     * Conserva las coordenadas originales de #11 y #13. No hace OR bruto,
     * dilatacion, adelgazamiento ni interpolacion de los mapas.
     * Los puntos sin respaldo cercano quedan fuera del MIX (pero siguen en
     * sus evidencias independientes #11 y #13).
     */
    fun mixEvidence11And13Lt1Mm3250(
        eye3250: String,
        binary113250: ByteArray?,
        binary133250: ByteArray?,
        w3250: Int,
        h3250: Int,
        pxPerMm3250: Float
    ): ByteArray? {
        if (
            binary113250 == null || binary133250 == null ||
            w3250 <= 0 || h3250 <= 0 ||
            binary113250.size != w3250 * h3250 ||
            binary133250.size != w3250 * h3250 ||
            !pxPerMm3250.isFinite() || pxPerMm3250 <= 0f
        ) {
            Log.w(TAG, "GLOBAL_FIL_MIX11_13_3250[" + eye3250 + "] unavailable_invalid_input")
            return null
        }

        val out3250 = ByteArray(w3250 * h3250)
        val radius3250 = ceil(pxPerMm3250.toDouble()).toInt()
        val strictDistanceSq3250 = pxPerMm3250.toDouble() * pxPerMm3250.toDouble()

        fun hasNearby3250(target3250: ByteArray, x3250: Int, y3250: Int): Boolean {
            val minY3250 = max(0, y3250 - radius3250)
            val maxY3250 = min(h3250 - 1, y3250 + radius3250)
            val minX3250 = max(0, x3250 - radius3250)
            val maxX3250 = min(w3250 - 1, x3250 + radius3250)
            for (yy3250 in minY3250..maxY3250) {
                val dy3250 = yy3250 - y3250
                for (xx3250 in minX3250..maxX3250) {
                    val dx3250 = xx3250 - x3250
                    if (
                        (dx3250 * dx3250 + dy3250 * dy3250).toDouble() < strictDistanceSq3250 &&
                        (target3250[yy3250 * w3250 + xx3250].toInt() and 0xff) != 0
                    ) {
                        return true
                    }
                }
            }
            return false
        }

        var input113250 = 0
        var input133250 = 0
        var retained113250 = 0
        var retained133250 = 0
        for (y3250 in 0 until h3250) {
            for (x3250 in 0 until w3250) {
                val idx3250 = y3250 * w3250 + x3250
                val from113250 = (binary113250[idx3250].toInt() and 0xff) != 0
                val from133250 = (binary133250[idx3250].toInt() and 0xff) != 0
                if (from113250) {
                    input113250++
                    if (hasNearby3250(binary133250, x3250, y3250)) {
                        out3250[idx3250] = 0xff.toByte()
                        retained113250++
                    }
                }
                if (from133250) {
                    input133250++
                    if (hasNearby3250(binary113250, x3250, y3250)) {
                        out3250[idx3250] = 0xff.toByte()
                        retained133250++
                    }
                }
            }
        }
        val unique3250 = out3250.count { (it.toInt() and 0xff) != 0 }
        Log.d(
            TAG,
            "GLOBAL_FIL_MIX11_13_3250[" + eye3250 + "] " +
                "strictLtMm=1.0 pxPerMm=" + fmt43250(pxPerMm3250) +
                " input11=" + input113250 + " input13=" + input133250 +
                " retained11=" + retained113250 + " retained13=" + retained133250 +
                " uniqueMix=" + unique3250 + " rule=BIDIRECTIONAL_EUCLIDEAN"
        )
        return out3250
    }

    data class ComparisonEye3250(
        val side3250: String,
        val grayU83250: ByteArray,
        val width3250: Int,
        val height3250: Int,
        // Posición real del ROI en la foto ORIGINAL, no offset visual de mosaico.
        val roiLeftGlobal3250: Int,
        val roiTopGlobal3250: Int,
        val evidenceBinaryU83250: ByteArray?,
        val fit3250: Result3250
    )

    /**
     * SOLO UN PNG POR AUTORIDAD: ambos ojos y sus propios ajustes, métricas
     * de V10 por ojo y mediciones clínicas oficiales claramente separadas.
     * Nunca guarda bitmaps OD/OI individuales en galería.
     */
    fun saveComparisonBothToGallery3250(
        ctx3250: Context,
        authority3250: String,
        od3250: ComparisonEye3250,
        oi3250: ComparisonEye3250,
        officialMetricLines3250: List<String>,
        filename3250: String,
        bridgeAuditLines3250: List<String> = emptyList()
    ): String? {
        val eyes3250 = listOf(od3250, oi3250)
        if (eyes3250.any {
                it.width3250 <= 0 || it.height3250 <= 0 ||
                it.roiLeftGlobal3250 < 0 || it.roiTopGlobal3250 < 0 ||
                it.grayU83250.size < it.width3250 * it.height3250 ||
                (it.evidenceBinaryU83250 != null &&
                    it.evidenceBinaryU83250.size != it.width3250 * it.height3250)
            }
        ) {
            Log.w(TAG, "GLOBAL_FIL_COMPARE3250 invalid_eye_roi " + authority3250)
            return null
        }

        // ---------------------------------------------------------
        // UN SOLO MARCO GLOBAL para ambos ojos, no "dos ROI en mosaico".
        // 1) Convertimos pupilas y esquinas de ROI a pixels de foto global.
        // 2) GIRAMOS TODO el dibujo una sola vez por el eje de las pupilas.
        // 3) Traslación y giro del bitmap, evidencia, FIL y pupilas son idénticos.
        //    No hay reescalado: 1 pixel en la foto = 1 pixel en esta vista.
        // Esto corrige simultáneamente el salto falso en Y y el gap X inventado.
        // ---------------------------------------------------------
        fun globalPupil3250(e3250: ComparisonEye3250): PointF? =
            e3250.fit3250.pupilLocal3250
                ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                ?.let { PointF(it.x + e3250.roiLeftGlobal3250, it.y + e3250.roiTopGlobal3250) }

        val pupilOdGlobal3250 = globalPupil3250(od3250)
        val pupilOiGlobal3250 = globalPupil3250(oi3250)
        val pupilDx3250 = if (pupilOdGlobal3250 != null && pupilOiGlobal3250 != null)
            pupilOiGlobal3250.x - pupilOdGlobal3250.x else Float.NaN
        val pupilDy3250 = if (pupilOdGlobal3250 != null && pupilOiGlobal3250 != null)
            pupilOiGlobal3250.y - pupilOdGlobal3250.y else Float.NaN

        val hasPupilAxis3250 = pupilDx3250.isFinite() && pupilDy3250.isFinite() &&
            kotlin.math.abs(pupilDx3250) > 10f
        val axisDeg3250 = if (hasPupilAxis3250)
            Math.toDegrees(kotlin.math.atan2(pupilDy3250.toDouble(), pupilDx3250.toDouble())).toFloat()
        else 0f
        val rad3250 = Math.toRadians(axisDeg3250.toDouble())
        val cos3250 = kotlin.math.cos(rad3250).toFloat()
        val sin3250 = kotlin.math.sin(rad3250).toFloat()

        // La misma matriz de rotación -axisDeg transforma ambos ROIs.
        fun normalizedXY3250(x3250: Float, y3250: Float): PointF =
            PointF(cos3250 * x3250 + sin3250 * y3250,
                -sin3250 * x3250 + cos3250 * y3250)

        val corners3250 = eyes3250.flatMap { e3250 ->
            val l3250 = e3250.roiLeftGlobal3250.toFloat()
            val t3250 = e3250.roiTopGlobal3250.toFloat()
            val r3250 = l3250 + e3250.width3250
            val b3250 = t3250 + e3250.height3250
            listOf(
                normalizedXY3250(l3250, t3250),
                normalizedXY3250(r3250, t3250),
                normalizedXY3250(l3250, b3250),
                normalizedXY3250(r3250, b3250)
            )
        }
        val minGlobalXNorm3250 = corners3250.minOf { it.x }
        val maxGlobalXNorm3250 = corners3250.maxOf { it.x }
        val minGlobalYNorm3250 = corners3250.minOf { it.y }
        val maxGlobalYNorm3250 = corners3250.maxOf { it.y }
        val pad3250 = 12f
        val headerH3250 = 70
        val imageH3250 = kotlin.math.ceil(
            (maxGlobalYNorm3250 - minGlobalYNorm3250 + pad3250 * 2f).toDouble()
        ).toInt()
        val imageW3250 = kotlin.math.ceil(
            (maxGlobalXNorm3250 - minGlobalXNorm3250 + pad3250 * 2f).toDouble()
        ).toInt()
        val originX3250 = pad3250 - minGlobalXNorm3250
        val originY3250 = headerH3250 + pad3250 - minGlobalYNorm3250
        val metricsStart3250 = headerH3250 + imageH3250 + 24
        val metricRowH3250 = 18
        val globalStart3250 = metricsStart3250 + 7 * metricRowH3250 + 16
        val width3250 = max(imageW3250, od3250.width3250 + oi3250.width3250)
        val officialSectionBottom3250 =
            globalStart3250 + (officialMetricLines3250.size + 1) * metricRowH3250
        val height3250 = officialSectionBottom3250 +
            (if (bridgeAuditLines3250.isEmpty()) 0 else (bridgeAuditLines3250.size + 2) * metricRowH3250) + 20
        val out3250 = Bitmap.createBitmap(width3250, height3250, Bitmap.Config.ARGB_8888)

        return try {
            val canvas3250 = Canvas(out3250)
            canvas3250.drawColor(Color.BLACK)
            val whiteText3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 14f
                style = Paint.Style.FILL
            }
            val mutedText3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.LTGRAY
                textSize = 12f
                style = Paint.Style.FILL
            }
            val yellow3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.YELLOW
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
            val green3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GREEN
                style = Paint.Style.STROKE
                strokeWidth = 2.4f
            }
            val cyan3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.CYAN
                style = Paint.Style.FILL
            }
            val magenta3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.MAGENTA
                style = Paint.Style.FILL
            }

            canvas3250.drawText("GLOBAL FIL V10 - " + authority3250 + " - AUDIT ONLY", 8f, 19f, whiteText3250)
            canvas3250.drawText(
                "WHITE=evidence  CYAN=pupil radial  YELLOW=V9  GREEN=fit " + authority3250,
                8f, 39f, mutedText3250
            )
            canvas3250.drawText("OD / OI: ajustes independientes sobre la MISMA captura", 8f, 57f, mutedText3250)

            fun drawEye3250(eye3250: ComparisonEye3250, textOffset3250: Int) {
                val n3250 = eye3250.width3250 * eye3250.height3250
                val rgbPixels3250 = IntArray(n3250)
                for (idx3250 in 0 until n3250) {
                    val g3250 = eye3250.grayU83250[idx3250].toInt() and 0xff
                    val edge3250 = eye3250.evidenceBinaryU83250
                    rgbPixels3250[idx3250] =
                        if (edge3250 != null && (edge3250[idx3250].toInt() and 0xff) != 0) {
                            Color.WHITE
                        } else {
                            Color.rgb(g3250, g3250, g3250)
                        }
                }
                val img3250 = Bitmap.createBitmap(
                    eye3250.width3250, eye3250.height3250, Bitmap.Config.ARGB_8888
                )
                try {
                    img3250.setPixels(rgbPixels3250, 0, eye3250.width3250, 0, 0,
                        eye3250.width3250, eye3250.height3250)
                    canvas3250.save()
                    canvas3250.translate(originX3250, originY3250)
                    canvas3250.rotate(-axisDeg3250)
                    canvas3250.translate(
                        eye3250.roiLeftGlobal3250.toFloat(),
                        eye3250.roiTopGlobal3250.toFloat()
                    )
                    canvas3250.drawBitmap(img3250, 0f, 0f, null)
                    canvas3250.restore()
                } finally {
                    img3250.recycle()
                }

                canvas3250.save()
                canvas3250.translate(originX3250, originY3250)
                canvas3250.rotate(-axisDeg3250)
                canvas3250.translate(
                    eye3250.roiLeftGlobal3250.toFloat(),
                    eye3250.roiTopGlobal3250.toFloat()
                )
                eye3250.fit3250.pairedEvidencePtsPx3250.forEach {
                    canvas3250.drawCircle(it.x, it.y, 1.9f, cyan3250)
                }
                drawPath3250(canvas3250, eye3250.fit3250.initialFilPtsPx3250, yellow3250, true)
                if (eye3250.fit3250.available3250) {
                    drawPath3250(canvas3250, eye3250.fit3250.transformedFilPtsPx3250, green3250, true)
                }
                eye3250.fit3250.v8Left3250?.let {
                    canvas3250.drawCircle(it.x, it.y, 3.4f, cyan3250)
                }
                eye3250.fit3250.v8Right3250?.let {
                    canvas3250.drawCircle(it.x, it.y, 3.4f, magenta3250)
                }
                canvas3250.restore()

                val r3250 = eye3250.fit3250
                val mm3250 = r3250.scalePxPerMm3250
                val medianMm3250 =
                    if (mm3250.isFinite() && mm3250 > 0f) r3250.trimmedMedianPx3250 / mm3250 else Float.NaN
                val p80Mm3250 =
                    if (mm3250.isFinite() && mm3250 > 0f) r3250.p80Px3250 / mm3250 else Float.NaN
                val rows3250 = listOf(
                    eye3250.side3250 + " source=" + authority3250 + " fit=" + (if (r3250.available3250) "OK" else "UNAVAILABLE"),
                    "scale=" + fmt43250(mm3250) + " px/mm",
                    "tx=" + fmt23250(r3250.txPx3250) + " ty=" + fmt23250(r3250.tyPx3250) + " px",
                    "rot=" + fmt33250(r3250.rotationDeg3250) + " deg",
                    "cov=" + fmt33250(r3250.coverage3250) + " sectors=" + r3250.supportedSectorCount3250 + "/4",
                    "med=" + fmt23250(r3250.trimmedMedianPx3250) + "px/" + fmt23250(medianMm3250) +
                        "mm p80=" + fmt23250(r3250.p80Px3250) + "px/" + fmt23250(p80Mm3250) + "mm",
                    "rays=" + r3250.pairedColumnCount3250 + "/800 evid=" +
                        r3250.evidencePointCount3250 + " candidates=" + r3250.candidateCount3250
                )
                rows3250.forEachIndexed { idx3250, row3250 ->
                    canvas3250.drawText(
                        row3250,
                        textOffset3250.toFloat() + 7f,
                        metricsStart3250.toFloat() + idx3250 * metricRowH3250,
                        if (idx3250 == 0) whiteText3250 else mutedText3250
                    )
                }
            }

            // Dibujo coherente en global. La superposición real de ROI en la
            // foto es válida; no se inventa una separación para juntarlos.
            drawEye3250(od3250, 0)
            drawEye3250(oi3250, width3250 / 2)

            if (pupilOdGlobal3250 != null && pupilOiGlobal3250 != null && hasPupilAxis3250) {
                val axisY3250 = originY3250 +
                    normalizedXY3250(pupilOdGlobal3250.x, pupilOdGlobal3250.y).y
                val pAxis3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.CYAN
                    alpha = 115
                    strokeWidth = 1.3f
                }
                canvas3250.drawLine(0f, axisY3250, width3250.toFloat(), axisY3250, pAxis3250)
            }
            val pupilOdNormalized3250 = pupilOdGlobal3250?.let {
                normalizedXY3250(it.x, it.y)
            }
            val pupilOiNormalized3250 = pupilOiGlobal3250?.let {
                normalizedXY3250(it.x, it.y)
            }
            val normalizedPupilDy3250 =
                if (pupilOdNormalized3250 != null && pupilOiNormalized3250 != null)
                    pupilOiNormalized3250.y - pupilOdNormalized3250.y
                else Float.NaN
            Log.d(
                TAG,
                "GLOBAL_FIL_COMPARE_FRAME3250 authority=" + authority3250 +
                    " scale=1.0000 axisDeg=" + fmt33250(axisDeg3250) +
                    " odRoiGlobal=(" + od3250.roiLeftGlobal3250 + "," + od3250.roiTopGlobal3250 + ")" +
                    " oiRoiGlobal=(" + oi3250.roiLeftGlobal3250 + "," + oi3250.roiTopGlobal3250 + ")" +
                    " rawPupilDyPx=" + fmt33250(pupilDy3250) +
                    " normalizedPupilDyPx=" + fmt33250(normalizedPupilDy3250) +
                    " imageFrame=GLOBAL_PUPIL_AXIS"
            )

            val separator3250 = Paint().apply { color = Color.DKGRAY; strokeWidth = 1f }
            canvas3250.drawLine(0f, globalStart3250.toFloat()-12f,
                width3250.toFloat(), globalStart3250.toFloat()-12f, separator3250)
            canvas3250.drawText(
                "METRICAS OFICIALES (NO RECALCULADAS POR V10)",
                8f, globalStart3250.toFloat(), whiteText3250
            )
            officialMetricLines3250.forEachIndexed { idx3250, line3250 ->
                canvas3250.drawText(
                    line3250, 8f, globalStart3250.toFloat() + (idx3250 + 1) * metricRowH3250,
                    mutedText3250
                )
            }

            if (bridgeAuditLines3250.isNotEmpty()) {
                val bridgeHeaderY3250 = officialSectionBottom3250 + metricRowH3250
                canvas3250.drawText(
                    "AUDITORIA PUENTE V10 (GEOMETRIA INDEPENDIENTE; NO OFICIAL)",
                    8f, bridgeHeaderY3250.toFloat(), whiteText3250
                )
                bridgeAuditLines3250.forEachIndexed { idx3250, line3250 ->
                    canvas3250.drawText(
                        line3250, 8f,
                        bridgeHeaderY3250 + (idx3250 + 1) * metricRowH3250.toFloat(),
                        mutedText3250
                    )
                }
            }

            val uri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
                ctx3250, out3250, filename3250
            )
            Log.d(TAG, "GLOBAL_FIL_COMPARE_SAVED3250 authority=" + authority3250 +
                " odFit=" + od3250.fit3250.available3250 +
                " oiFit=" + oi3250.fit3250.available3250 +
                " filename=" + filename3250 + " uri=" + uri3250)
            uri3250
        } catch (t3250: Throwable) {
            Log.e(TAG, "GLOBAL_FIL_COMPARE3250 failed authority=" + authority3250, t3250)
            null
        } finally {
            out3250.recycle()
        }
    }

    fun dump3250(
        ctx3250: Context,
        side3250: String,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        result3250: Result3250,
        name3250: String,
        evidenceBinaryU83250: ByteArray? = null
    ): String? {
        if (
            roiW3250 <= 0 ||
            roiH3250 <= 0 ||
            grayRoiU83250.size < roiW3250 * roiH3250
        ) {
            Log.w(TAG, "GLOBAL_FIL_DUMP3250 invalid_gray " + side3250)
            return null
        }

        val bmp3250 =
            Bitmap.createBitmap(
                roiW3250,
                roiH3250,
                Bitmap.Config.ARGB_8888
            )

        val pixels3250 = IntArray(roiW3250 * roiH3250)

        val binaryDumpValid3250 =
            evidenceBinaryU83250 != null &&
                    evidenceBinaryU83250.size >= roiW3250 * roiH3250

        for (i3250 in pixels3250.indices) {
            val g3250 = grayRoiU83250[i3250].toInt() and 0xFF
            pixels3250[i3250] =
                if (
                    binaryDumpValid3250 &&
                    ((evidenceBinaryU83250!![i3250].toInt() and 0xFF) != 0)
                ) {
                    Color.WHITE
                } else {
                    Color.rgb(g3250, g3250, g3250)
                }
        }

        bmp3250.setPixels(
            pixels3250,
            0,
            roiW3250,
            0,
            0,
            roiW3250,
            roiH3250
        )

        val canvas3250 = Canvas(bmp3250)

        fun stroke3250(color3250: Int, width3250: Float): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = color3250
                style = Paint.Style.STROKE
                strokeWidth = width3250
            }

        fun fill3250(color3250: Int): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = color3250
                style = Paint.Style.FILL
            }

        val pEvidence3250 = stroke3250(Color.WHITE, 0.8f)
        val pPaired3250 = fill3250(Color.CYAN)
        val pInitial3250 = stroke3250(Color.YELLOW, 2.0f)
        val pFinal3250 = stroke3250(Color.GREEN, 2.4f)
        val pLeft3250 = fill3250(Color.CYAN)
        val pRight3250 = fill3250(Color.MAGENTA)
        val pText3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 14f
                style = Paint.Style.FILL
            }

        if (!binaryDumpValid3250) {
            evidencePolys3250.forEach { poly3250 ->
                drawPath3250(
                    canvas3250,
                    poly3250.pointsLocal,
                    pEvidence3250,
                    false
                )
            }
        }

        result3250.pairedEvidencePtsPx3250.forEach { p3250 ->
            canvas3250.drawCircle(p3250.x, p3250.y, 2.2f, pPaired3250)
        }

        drawPath3250(
            canvas3250,
            result3250.initialFilPtsPx3250,
            pInitial3250,
            true
        )

        drawPath3250(
            canvas3250,
            result3250.transformedFilPtsPx3250,
            pFinal3250,
            true
        )

        result3250.v8Left3250?.let {
            canvas3250.drawCircle(it.x, it.y, 4.0f, pLeft3250)
        }

        result3250.v8Right3250?.let {
            canvas3250.drawCircle(it.x, it.y, 4.0f, pRight3250)
        }

        val lines3250 =
            listOf(
                "GLOBAL FIL " + side3250 + " - AUDIT ONLY",
                "WHITE=all edge  CYAN=pupil radial  YELLOW=V9  GREEN=V10",
                "scale=" + fmt43250(result3250.scalePxPerMm3250) + " px/mm",
                "tx=" + fmt23250(result3250.txPx3250) +
                        " ty=" + fmt23250(result3250.tyPx3250) + " px",
                "rot=" + fmt33250(result3250.rotationDeg3250) + " deg",
                "cov=" + fmt33250(result3250.coverage3250) +
                        " sectors=" + result3250.supportedSectorCount3250 + "/4",
                "med=" + fmt23250(result3250.trimmedMedianPx3250) +
                        " p80=" + fmt23250(result3250.p80Px3250) + " px",
                "rays=" + result3250.pairedColumnCount3250 +
                        " evidence=" + result3250.evidencePointCount3250 +
                        " candidates=" + result3250.candidateCount3250,
                "reason=" + result3250.reason3250
            )

        var y3250 = 18f
        for (line3250 in lines3250) {
            canvas3250.drawText(line3250, 8f, y3250, pText3250)
            y3250 += 16f
        }

        val uri3250 =
            EdgeMapPolylineDebugRenderer3250
                .saveBitmapToGallery3250(
                    ctx3250,
                    bmp3250,
                    name3250
                )

        Log.d(
            TAG,
            "GLOBAL_FIL_DUMP3250[" + side3250 + "] name=" +
                    name3250 + " uri=" + uri3250
        )

        bmp3250.recycle()
        return uri3250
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

    private fun drawPath3250(
        canvas3250: Canvas,
        pts3250: List<PointF>,
        paint3250: Paint,
        close3250: Boolean
    ) {
        if (pts3250.size < 2) return

        for (i3250 in 1 until pts3250.size) {
            canvas3250.drawLine(
                pts3250[i3250 - 1].x,
                pts3250[i3250 - 1].y,
                pts3250[i3250].x,
                pts3250[i3250].y,
                paint3250
            )
        }

        if (close3250 && pts3250.size > 2) {
            canvas3250.drawLine(
                pts3250.last().x,
                pts3250.last().y,
                pts3250.first().x,
                pts3250.first().y,
                paint3250
            )
        }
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
