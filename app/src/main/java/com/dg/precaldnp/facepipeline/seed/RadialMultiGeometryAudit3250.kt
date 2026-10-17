package com.dg.precaldnp.facepipeline.seed

import android.util.Log
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Selector MULTIHIT experimental: no tiene autoridad sobre V8, V9, V10 o metricas.
 *
 * No confunde hitRank con validez: THIRD/FOURTH son observaciones sin validar,
 * no puntos aceptados por decreto. Las paredes compiten por Y comun + HBOX.
 * Su consistencia se contrasta despues con el perfil vertical real del FIL
 * y los cortes observados de las polilineas en varias X.
 */
object RadialMultiGeometryAudit3250 {
    private const val TAG = "RadialMultiGeometry3250"
    private const val WALL_BAND_MM_3250 = 0.30f
    private const val COMMON_Y_MM_3250 = 0.30f
    private const val Y_DEDUPE_MM_3250 = 0.30f
    private const val FIL_HEIGHT_TOL_MM_3250 = 1.25f
    private const val OFFSET_BUCKET_MM_3250 = 0.50f
    private const val MIN_COLUMNS_3250 = 8
    private const val MIN_RUN_3250 = 5
    private const val MAX_WALL_HYPOTHESES_3250 = 64

    // Traza exacta de las Y observadas y su comparacion con el FIL (coordenadas ROI).
    data class MatchedColumn3250(
        val xPx3250: Float,
        val topYPx3250: Float,
        val bottomYPx3250: Float,
        val heightErrorPx3250: Float
    )

    data class WallHypothesis3250(
        val leftXPx3250: Float,
        val rightXPx3250: Float,
        val commonYPx3250: Float,
        val widthErrFrac3250: Float
    )

    data class Result3250(
        val eye3250: String,
        val available3250: Boolean,
        val reason3250: String,
        val radialHitCount3250: Int,
        val laterHitCount3250: Int,
        val wallPairCount3250: Int,
        val leftX3250: Float = Float.NaN,
        val rightX3250: Float = Float.NaN,
        val wallYPx3250: Float = Float.NaN,
        val scalePxPerMm3250: Float = Float.NaN,
        val pairedColumns3250: Int = 0,
        val longestRun3250: Int = 0,
        val yOffsetPx3250: Float = Float.NaN,
        val meanHeightErrorMm3250: Float = Float.NaN,
        val selectedLeftHitRank3250: Int = -1,
        val selectedRightHitRank3250: Int = -1,
        val matchedColumns3250: List<MatchedColumn3250> = emptyList(),
        val wallHypotheses3250: List<WallHypothesis3250> = emptyList()
    )

    private data class Band3250(
        val x3250: Float,
        val distinctY3250: List<RadialHoleContactProposal3250>
    )

    private data class WallPair3250(
        val l3250: Band3250,
        val r3250: Band3250,
        val lc3250: RadialHoleContactProposal3250,
        val rc3250: RadialHoleContactProposal3250,
        val widthErr3250: Float,
        val yErr3250: Float
    )

    private data class ColumnPair3250(
        val index3250: Int,
        val offset3250: Float,
        val heightError3250: Float,
        val topYPx3250: Float,
        val bottomYPx3250: Float
    )

    private data class Scored3250(
        val pair3250: WallPair3250,
        val columnCount3250: Int,
        val run3250: Int,
        val offsetPx3250: Float,
        val errorMm3250: Float,
        val anchorErrorMm3250: Float,
        val columns3250: List<ColumnPair3250>
    )

    private fun distinctYs3250(
        sorted3250: List<RadialHoleContactProposal3250>,
        gapPx3250: Float
    ): List<RadialHoleContactProposal3250> {
        val result3250 = ArrayList<RadialHoleContactProposal3250>()
        var firstInGroup3250 = Float.NaN
        for (c3250 in sorted3250.sortedBy { it.y3250 }) {
            if (result3250.isEmpty() || c3250.y3250 - firstInGroup3250 > gapPx3250) {
                result3250.add(c3250)
                firstInGroup3250 = c3250.y3250
            }
        }
        return result3250
    }

    private fun bands3250(
        input3250: List<RadialHoleContactProposal3250>,
        scale3250: Float
    ): List<Band3250> {
        val width3250 = WALL_BAND_MM_3250 * scale3250
        // Dos grillas desfasadas: una pared fisica no debe perderse por
        // caer justo en el borde de una celda X.
        val bands3250 = ArrayList<Band3250>()
        for (offset3250 in listOf(0f, 0.5f)) {
            input3250.groupBy { floor(it.x3250 / width3250 + offset3250).toInt() }
                .values.forEach { group3250 ->
                    val minX3250 = group3250.minOf { it.x3250 }
                    val maxX3250 = group3250.maxOf { it.x3250 }
                    if (maxX3250 - minX3250 > width3250 + 1.0e-3f) return@forEach
                    val distinct3250 = distinctYs3250(group3250, Y_DEDUPE_MM_3250 * scale3250)
                    if (distinct3250.size >= 2) {
                        bands3250 += Band3250(
                            (minX3250 + maxX3250) * 0.5f, distinct3250
                        )
                    }
                }
        }
        return bands3250
            .groupBy { (it.x3250 / (WALL_BAND_MM_3250 * scale3250 * 0.5f)).roundToInt() }
            .values.mapNotNull { alternatives3250 ->
                alternatives3250.maxByOrNull { it.distinctY3250.size }
            }.sortedBy { it.x3250 }
    }

    private fun wallPairsWithScale3250(
        bands3250: List<Band3250>,
        pupilX3250: Float,
        hboxPx3250: Float,
        maxWidthErrorFrac3250: Float,
        scale3250: Float
    ): Pair<List<WallPair3250>, Int> {
        val pairs3250 = ArrayList<WallPair3250>()
        val yTol3250 = COMMON_Y_MM_3250 * scale3250
        for (i3250 in bands3250.indices) {
            val l3250 = bands3250[i3250]
            if (l3250.x3250 >= pupilX3250) continue
            for (j3250 in i3250 + 1 until bands3250.size) {
                val r3250 = bands3250[j3250]
                if (r3250.x3250 <= pupilX3250) continue
                val width3250 = r3250.x3250 - l3250.x3250
                val widthErr3250 = abs(width3250 - hboxPx3250) / hboxPx3250
                if (widthErr3250 > maxWidthErrorFrac3250) continue
                var bestL3250: RadialHoleContactProposal3250? = null
                var bestR3250: RadialHoleContactProposal3250? = null
                var bestDy3250 = Float.POSITIVE_INFINITY
                for (lc3250 in l3250.distinctY3250) {
                    for (rc3250 in r3250.distinctY3250) {
                        val dy3250 = abs(lc3250.y3250 - rc3250.y3250)
                        if (dy3250 <= yTol3250 && dy3250 < bestDy3250) {
                            bestL3250 = lc3250
                            bestR3250 = rc3250
                            bestDy3250 = dy3250
                        }
                    }
                }
                if (bestL3250 != null && bestR3250 != null) {
                    pairs3250 += WallPair3250(
                        l3250, r3250, bestL3250, bestR3250, widthErr3250, bestDy3250
                    )
                }
            }
        }
        // El FIL decide despues; ancho exacto no garantiza aro real.
        return pairs3250.sortedWith(
            compareBy<WallPair3250> { it.widthErr3250 }
                .thenBy { it.yErr3250 }
                .thenByDescending { min(it.l3250.distinctY3250.size, it.r3250.distinctY3250.size) }
        ).take(MAX_WALL_HYPOTHESES_3250) to pairs3250.size
    }

    private fun yHitsAtX3250(pts3250: List<android.graphics.PointF>, x3250: Float): List<Float> {
        if (pts3250.size < 2) return emptyList()
        val out3250 = ArrayList<Float>()
        for (i3250 in pts3250.indices) {
            val a3250 = pts3250[i3250]
            val b3250 = pts3250[(i3250 + 1) % pts3250.size]
            val dx3250 = b3250.x - a3250.x
            if (abs(dx3250) < 1.0e-4f) continue
            val t3250 = (x3250 - a3250.x) / dx3250
            if (t3250 >= 0f && t3250 <= 1f) {
                out3250 += a3250.y + (b3250.y - a3250.y) * t3250
            }
        }
        return out3250
    }

    private fun observedColumns3250(
        input3250: RadialHoleWidthInputProposal3250,
        xMin3250: Float,
        xMax3250: Float,
        step3250: Int,
        dedupePx3250: Float
    ): Map<Int, List<Float>> {
        val xStart3250 = ceil(xMin3250).toInt()
        val xEnd3250 = floor(xMax3250).toInt()
        val raw3250 = HashMap<Int, MutableList<Float>>()
        for (poly3250 in input3250.sourcePolysFull3250) {
            val pts3250 = poly3250.pointsLocal3250
            if (pts3250.size < 2) continue
            // No unir a ciegas el ultimo con el primero: una poly cortada
            // por mascara podria crear un segmento que nunca fue observado.
            for (i3250 in 0 until pts3250.lastIndex) {
                val a3250 = pts3250[i3250]
                val b3250 = pts3250[i3250 + 1]
                val dx3250 = b3250.x - a3250.x
                if (abs(dx3250) < 1.0e-4f) continue
                val lo3250 = max(0, ceil((min(a3250.x, b3250.x) - xStart3250) / step3250).toInt())
                val hi3250 = min((xEnd3250 - xStart3250) / step3250,
                    floor((max(a3250.x, b3250.x) - xStart3250) / step3250).toInt())
                for (ix3250 in lo3250..hi3250) {
                    val x3250 = xStart3250 + ix3250 * step3250
                    val t3250 = (x3250 - a3250.x) / dx3250
                    if (t3250 < 0f || t3250 > 1f) continue
                    val y3250 = a3250.y + (b3250.y - a3250.y) * t3250
                    raw3250.getOrPut(x3250) { ArrayList() }.add(y3250)
                }
            }
        }
        return raw3250.mapValues { (_, ys3250) ->
            val result3250 = ArrayList<Float>()
            for (y3250 in ys3250.sorted()) {
                if (result3250.isEmpty() || y3250 - result3250.last() > dedupePx3250) {
                    result3250 += y3250
                }
            }
            result3250
        }
    }

    private fun scorePair3250(
        pair3250: WallPair3250,
        input3250: RadialHoleWidthInputProposal3250,
        observed3250: Map<Int, List<Float>>,
        columnStepPx3250: Int
    ): Scored3250? {
        val fil3250 = input3250.filPtsMm3250
        if (fil3250.size < 16) return null
        val filMinX3250 = fil3250.minOf { it.x }
        val filMaxX3250 = fil3250.maxOf { it.x }
        val filWidth3250 = filMaxX3250 - filMinX3250
        if (filWidth3250 <= 0f) return null

        val scale3250 = (pair3250.r3250.x3250 - pair3250.l3250.x3250) / filWidth3250
        if (!scale3250.isFinite() || scale3250 <= 0f) return null
        val tolPx3250 = FIL_HEIGHT_TOL_MM_3250 * scale3250
        val bucketPx3250 = OFFSET_BUCKET_MM_3250 * scale3250
        val anchorY3250 = (pair3250.lc3250.y3250 + pair3250.rc3250.y3250) * 0.5f +
            input3250.filAxisToHboxDyMm3250 * scale3250
        val bins3250 = HashMap<Int, MutableMap<Int, ColumnPair3250>>()
        val xLeft3250 = pair3250.l3250.x3250
        val xRight3250 = pair3250.r3250.x3250
        val inset3250 = (xRight3250 - xLeft3250) * 0.12f
        val indices3250 = observed3250.keys.sorted()
        for (i3250 in indices3250.indices) {
            val x3250 = indices3250[i3250].toFloat()
            if (x3250 < xLeft3250 + inset3250 || x3250 > xRight3250 - inset3250) continue
            val ys3250 = observed3250[indices3250[i3250]] ?: continue
            if (ys3250.size < 2) continue
            val filX3250 = filMinX3250 + (x3250 - xLeft3250) / scale3250
            val fy3250 = yHitsAtX3250(fil3250, filX3250)
            if (fy3250.size < 2) continue
            val topExpected3250 = -fy3250.maxOrNull()!! * scale3250
            val bottomExpected3250 = -fy3250.minOrNull()!! * scale3250
            val height3250 = bottomExpected3250 - topExpected3250
            if (height3250 <= 0f) continue
            for (t3250 in 0 until ys3250.lastIndex) {
                val top3250 = ys3250[t3250]
                for (b3250 in t3250 + 1 until ys3250.size) {
                    val bottom3250 = ys3250[b3250]
                    val heightError3250 = abs((bottom3250 - top3250) - height3250)
                    if (heightError3250 > tolPx3250) {
                        if (bottom3250 - top3250 > height3250 + tolPx3250) break
                        continue
                    }
                    val offset3250 = ((top3250 - topExpected3250) +
                        (bottom3250 - bottomExpected3250)) * 0.5f
                    val bin3250 = (offset3250 / bucketPx3250).roundToInt()
                    val evidence3250 = ColumnPair3250(
                        indices3250[i3250], offset3250, heightError3250, top3250, bottom3250
                    )
                    val perColumn3250 = bins3250.getOrPut(bin3250) { HashMap() }
                    val previous3250 = perColumn3250[i3250]
                    if (previous3250 == null || previous3250.heightError3250 > heightError3250) {
                        perColumn3250[i3250] = evidence3250
                    }
                }
            }
        }
        var best3250: Scored3250? = null
        for (items3250 in bins3250.values) {
            if (items3250.size < MIN_COLUMNS_3250) continue
            val ordered3250 = items3250.values.sortedBy { it.index3250 }
            var run3250 = 0
            var longest3250 = 0
            var last3250 = Int.MIN_VALUE
            for (item3250 in ordered3250) {
                // Continuidad fisica: dos muestras separadas por un hueco
                // grande NO son vecinas porque esten juntas en la lista.
                run3250 = if (last3250 != Int.MIN_VALUE &&
                    item3250.index3250 == last3250 + columnStepPx3250
                ) run3250 + 1 else 1
                longest3250 = max(longest3250, run3250)
                last3250 = item3250.index3250
            }
            if (longest3250 < MIN_RUN_3250) continue
            val meanErrMm3250 = ordered3250.map { it.heightError3250 }.average().toFloat() / scale3250
            val meanOffset3250 = ordered3250.map { it.offset3250 }.average().toFloat()
            val current3250 = Scored3250(
                pair3250, ordered3250.size, longest3250, meanOffset3250,
                meanErrMm3250, abs(meanOffset3250 - anchorY3250) / scale3250,
                ordered3250
            )
            if (best3250 == null ||
                current3250.columnCount3250 > best3250.columnCount3250 ||
                (current3250.columnCount3250 == best3250.columnCount3250 &&
                    current3250.run3250 > best3250.run3250) ||
                (current3250.columnCount3250 == best3250.columnCount3250 &&
                    current3250.run3250 == best3250.run3250 &&
                    current3250.anchorErrorMm3250 < best3250.anchorErrorMm3250)) {
                best3250 = current3250
            }
        }
        return best3250
    }

    fun audit3250(input3250: RadialHoleWidthInputProposal3250): Result3250 {
        val eye3250 = input3250.eye3250
        val contacts3250 = input3250.radialContacts3250.filter {
            it.x3250.isFinite() && it.y3250.isFinite() && it.hitRank3250 > 0
        }.distinctBy {
            listOf(it.rayIndex3250, it.sourcePolyIndex3250, it.sourceSegIndex3250, it.hitRank3250)
        }
        val laterCount3250 = contacts3250.count { it.hitRank3250 > 1 }
        // Si muchos rayos llegan al rango 4, las cuatro capas estan saturadas.
        // Solo registramos el fenomeno; no ampliamos el radial sin evidencia.
        val raysCount3250 = contacts3250.map { it.rayIndex3250 }.distinct().size
        val raysAtFourth3250 = contacts3250.count { it.hitRank3250 == 4 }
        Log.d(TAG, "MULTIHIT_LAYER_CAPACITY3250[" + eye3250 + "] rays=" + raysCount3250 +
            " rank1=" + contacts3250.count { it.hitRank3250 == 1 } +
            " rank2=" + contacts3250.count { it.hitRank3250 == 2 } +
            " rank3=" + contacts3250.count { it.hitRank3250 == 3 } +
            " rank4=" + raysAtFourth3250 + " pendingLater=" + laterCount3250 +
            " radialMaxLayers=4")
        fun empty3250(
            reason3250: String,
            pairs3250: Int = 0,
            hypotheses3250: List<WallHypothesis3250> = emptyList()
        ): Result3250 {
            Log.d(TAG, "MULTIHIT_GEOM3250[" + eye3250 + "] " +
                "available=false reason=" + reason3250 +
                " hits=" + contacts3250.size + " later=" + laterCount3250 + " pairs=" + pairs3250)
            return Result3250(
                eye3250, false, reason3250, contacts3250.size,
                laterCount3250, pairs3250, wallHypotheses3250 = hypotheses3250
            )
        }
        val scale3250 = input3250.pxPerMmGuess3250
        val hbox3250 = input3250.hboxInnerMm3250
        if (!scale3250.isFinite() || scale3250 <= 0f || !hbox3250.isFinite() ||
            hbox3250 <= 0f || !input3250.filAxisToHboxDyMm3250.isFinite()
        ) return empty3250("invalid_geometry")
        if (contacts3250.isEmpty()) return empty3250("no_radial_contacts")
        if (input3250.sourcePolysFull3250.isEmpty()) return empty3250("no_source_polylines")

        val tolerance3250 = input3250.widthSearchTolFrac3250
            .takeIf { it.isFinite() && it > 0f } ?: return empty3250("no_hbox_tolerance")
        val bands3250 = bands3250(contacts3250, scale3250)
        val (pairs3250, pairCount3250) = wallPairsWithScale3250(
            bands3250, input3250.pupilX3250, hbox3250 * scale3250, tolerance3250, scale3250
        )
        if (pairs3250.isEmpty()) return empty3250("no_common_y_hbox_pair")

        val xMin3250 = pairs3250.minOf { it.l3250.x3250 }
        val xMax3250 = pairs3250.maxOf { it.r3250.x3250 }
        val step3250 = max(2, (scale3250 * 0.5f).roundToInt())
        val obs3250 = observedColumns3250(
            input3250, xMin3250, xMax3250, step3250, Y_DEDUPE_MM_3250 * scale3250
        )

        val ranked3250 = pairs3250.mapNotNull { scorePair3250(it, input3250, obs3250, step3250) }
            .sortedWith(
                compareByDescending<Scored3250> { it.columnCount3250 }
                    .thenByDescending { it.run3250 }
                    .thenBy { it.anchorErrorMm3250 }
                    .thenBy { it.errorMm3250 }
                    .thenBy { it.pair3250.widthErr3250 }
            )
        ranked3250.take(3).forEachIndexed { rank3250, c3250 ->
            Log.d(TAG, "MULTIHIT_GEOM_RANK3250[" + eye3250 + "] rank=" + (rank3250 + 1) +
                " L=" + c3250.pair3250.l3250.x3250 +
                " R=" + c3250.pair3250.r3250.x3250 +
                " leftHitRank=" + c3250.pair3250.lc3250.hitRank3250 +
                " rightHitRank=" + c3250.pair3250.rc3250.hitRank3250 +
                " columns=" + c3250.columnCount3250 + " run=" + c3250.run3250 +
                " heightErrMm=" + c3250.errorMm3250 +
                " anchorErrMm=" + c3250.anchorErrorMm3250 +
                " hboxErr=" + c3250.pair3250.widthErr3250)
        }
        val win3250 = ranked3250.firstOrNull() ?: return empty3250(
            "no_fil_height_consensus", pairCount3250,
            pairs3250.take(12).map {
                WallHypothesis3250(
                    leftXPx3250 = it.l3250.x3250,
                    rightXPx3250 = it.r3250.x3250,
                    commonYPx3250 = (it.lc3250.y3250 + it.rc3250.y3250) * 0.5f,
                    widthErrFrac3250 = it.widthErr3250
                )
            }
        )
        val p3250 = win3250.pair3250
        val result3250 = Result3250(
            eye3250 = eye3250, available3250 = true, reason3250 = "geometry_audit_only",
            radialHitCount3250 = contacts3250.size,
            laterHitCount3250 = laterCount3250,
            wallPairCount3250 = pairCount3250,
            leftX3250 = p3250.l3250.x3250, rightX3250 = p3250.r3250.x3250,
            wallYPx3250 = (p3250.lc3250.y3250 + p3250.rc3250.y3250) * 0.5f,
            scalePxPerMm3250 = (p3250.r3250.x3250 - p3250.l3250.x3250) / hbox3250,
            pairedColumns3250 = win3250.columnCount3250,
            longestRun3250 = win3250.run3250,
            yOffsetPx3250 = win3250.offsetPx3250,
            meanHeightErrorMm3250 = win3250.errorMm3250,
            selectedLeftHitRank3250 = p3250.lc3250.hitRank3250,
            selectedRightHitRank3250 = p3250.rc3250.hitRank3250,
            matchedColumns3250 = win3250.columns3250.map {
                MatchedColumn3250(
                    xPx3250 = it.index3250.toFloat(),
                    topYPx3250 = it.topYPx3250,
                    bottomYPx3250 = it.bottomYPx3250,
                    heightErrorPx3250 = it.heightError3250
                )
            },
            wallHypotheses3250 = pairs3250.take(12).map {
                WallHypothesis3250(
                    leftXPx3250 = it.l3250.x3250,
                    rightXPx3250 = it.r3250.x3250,
                    commonYPx3250 = (it.lc3250.y3250 + it.rc3250.y3250) * 0.5f,
                    widthErrFrac3250 = it.widthErr3250
                )
            }
        )
        Log.d(TAG, "MULTIHIT_GEOM3250[" + eye3250 + "] available=true " +
            "hits=" + result3250.radialHitCount3250 +
            " later=" + result3250.laterHitCount3250 +
            " pairs=" + result3250.wallPairCount3250 +
            " left=" + result3250.leftX3250 +
            " right=" + result3250.rightX3250 +
            " pxmm=" + result3250.scalePxPerMm3250 +
            " columns=" + result3250.pairedColumns3250 +
            " run=" + result3250.longestRun3250 +
            " leftRank=" + result3250.selectedLeftHitRank3250 +
            " rightRank=" + result3250.selectedRightHitRank3250 +
            " authority=false")
        return result3250
    }
}
