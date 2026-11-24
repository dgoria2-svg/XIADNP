package com.dg.precaldnp.ui

import android.graphics.PointF
import kotlin.math.abs

/**
 * Post-global, experimental relative-size audit.
 * The single bilateral bridge/midline pose is frozen. Only a tiny local
 * magnification about each observed Precal eye centre is proposed.
 * Never feeds the prescription, metric frame, FIL, BOX, or OMA.
 */
internal object MatchNetEyeScaleAudit3250 {
    data class Eye3250(
        val index3250: Int,
        val factor3250: Float,
        val globalHits3250: Int,
        val localHits3250: Int,
        val globalCoverage3250: Float,
        val localCoverage3250: Float,
        val globalScore3250: Float,
        val localScore3250: Float,
        val globalSectors3250: List<Float>,
        val localSectors3250: List<Float>,
        val improved3250: Boolean,
        val reason3250: String
    )
    data class Result3250(val eyes3250: List<Eye3250>) {
        fun factor3250(index: Int): Float = eyes3250[index].factor3250
    }
    private data class Evaluation3250(
        val hits: Int, val total: Int, val score: Float, val sectors: List<Float>
    ) {
        val coverage: Float get() = if (total > 0) hits.toFloat() / total else 0f
    }

    fun mapLocal3250(
        pose: WorkMaskPrecalGeometry3250.Pose3250,
        eyeCentre: PointF, p: PointF, relativeFactor: Float
    ): PointF {
        val projectedCentre = pose.map(eyeCentre)
        val projected = pose.map(p)
        return PointF(
            projectedCentre.x + (projected.x - projectedCentre.x) * relativeFactor,
            projectedCentre.y + (projected.y - projectedCentre.y) * relativeFactor
        )
    }

    fun examine3250(
        evidence: WorkMaskRgbEvidence3250.Evidence3250,
        samples: List<WorkMaskPrecalGeometry3250.Sample3250>,
        centres: List<PointF>,
        globalFit: WorkMaskPrecalGeometry3250.Fit3250
    ): Result3250 {
        require(centres.size == 2 && samples.isNotEmpty())
        val w = evidence.roi3250.width()
        val h = evidence.roi3250.height()
        val radius = globalFit.matchRadiusPx
        require(radius.isFinite() && radius > 0f)
        require(evidence.distances3250.size == w * h && evidence.mask3250.size == w * h)

        fun evaluate(index: Int, factor: Float): Evaluation3250 {
            var hits = 0
            var total = 0
            val groupScores = FloatArray(8)
            val counts = IntArray(8)
            val sectorHits = IntArray(8)
            for (sample in samples) {
                if (sample.group / 8 != index) continue
                val group = sample.group % 8
                counts[group]++
                total++
                val p = mapLocal3250(globalFit.pose, centres[index], sample.p, factor)
                if (p.x < 0f || p.y < 0f || p.x >= w - 1 || p.y >= h - 1) continue
                val x = p.x.toInt()
                val y = p.y.toInt()
                val dx = p.x - x
                val dy = p.y - y
                val at = y * w + x
                val distances = evidence.distances3250
                val d =
                    distances[at] * (1f - dx) * (1f - dy) +
                    distances[at + 1] * dx * (1f - dy) +
                    distances[at + w] * (1f - dx) * dy +
                    distances[at + w + 1] * dx * dy
                if (!d.isFinite() || d > radius) continue
                hits++
                sectorHits[group]++
                val near = 1f - (d / radius) * (d / radius)
                val prior = if (evidence.mask3250[at].toInt() != 0) 1f else .75f
                groupScores[group] += near * near * prior
            }
            // Normalize by the actual per-eye total, not by image noise density.
            val sectors = counts.indices.map { group ->
                if (counts[group] > 0) sectorHits[group].toFloat() / counts[group] else 0f
            }
            val balancedScore = groupScores.indices.sumOf { group ->
                if (counts[group] > 0)
                    (groupScores[group] / counts[group]).toDouble()
                else 0.0
            }.toFloat() / 8f
            return Evaluation3250(hits, total, balancedScore, sectors)
        }

        val factors = floatArrayOf(.985f, .99f, .995f, 1f, 1.005f, 1.01f, 1.015f)
        val decisions = (0..1).map { eye ->
            val base = evaluate(eye, 1f)
            val candidates = factors.map { factor -> factor to evaluate(eye, factor) }
            val best = candidates.maxWithOrNull(
                compareBy<Pair<Float, Evaluation3250>> { it.second.score }
                    .thenBy { it.second.hits }
            ) ?: (1f to base)
            val candidate = best.second
            val noSectorLoss = candidate.sectors.zip(base.sectors).all {
                (after, before) -> after + .035f >= before
            }
            val improved =
                best.first != 1f &&
                candidate.hits >= base.hits + 5 &&
                candidate.coverage >= base.coverage + .01f &&
                candidate.score > base.score * 1.01f &&
                noSectorLoss &&
                abs(best.first - 1f) < .0149f
            val chosen = if (improved) candidate else base
            Eye3250(
                eye, if (improved) best.first else 1f,
                base.hits, chosen.hits, base.coverage, chosen.coverage,
                base.score, chosen.score, base.sectors, chosen.sectors,
                improved,
                when {
                    improved -> "LOCAL_SCALE_SUPPORTED"
                    abs(best.first - 1f) >= .0149f -> "BEST_AT_SCALE_BOUNDARY"
                    !noSectorLoss -> "SECTOR_LOSS"
                    else -> "NO_CONSISTENT_GAIN"
                }
            )
        }
        return Result3250(decisions)
    }
}
