package com.dg.precaldnp.facepipeline.seed

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.graphics.createBitmap
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Lector lateral cuya autoridad es el EdgeMap binario.
 *
 * 1. El binario descubre y sigue las paredes laterales INNER.
 * 2. Con las dos paredes observadas construye width(Y).
 * 3. HBOX del FIL sólo elige la Y cuyo ancho observado le coincide.
 * 4. Las polilíneas no participan en ninguna decisión: se vinculan después
 *    para saber y dibujar qué polyIndex/segmentos eligió el binario.
 */
internal object PolylineInnerWalls3250 {

    internal data class Config3250(
        val seedBandHalfMm3250: Float = 0.75f,
        val minDistanceFromSeedMm3250: Float = 0.5f,
        val firstHitWindowMm3250: Float = 1.25f,
        val verticalSupportWindowMm3250: Float = 0.8f,
        val minVerticalSupportMm3250: Float = 0.30f,
        val traceStepMm3250: Float = 0.50f,
        val traceSearchRadiusMm3250: Float = 2.0f,
        val maxStepJumpMm3250: Float = 0.50f,
        val maxConsecutiveMisses3250: Int = 1,
        val minTrackSamples3250: Int = 4,
        val maxHboxResidualMm3250: Float = 0.50f,
        val associationNeighborPx3250: Int = 1
    )

    internal class Input3250(
        val context3250: Context?,
        val eyeLabel3250: String,
        val grayRoiU83250: ByteArray,
        val edgeU83250: ByteArray,
        val dirU83250: ByteArray?,
        val maskU83250: ByteArray?,
        val sourcePolylines3250: List<List<PointF>>,
        val roiW3250: Int,
        val roiH3250: Int,
        val seedX3250: Float,
        val seedY3250: Float,
        val scanTopY3250: Int,
        val scanBottomY3250: Int,
        val pxPerMm3250: Float,
        val hboxMm3250: Float,
        val config3250: Config3250 = Config3250(),
        val debugDump3250: Boolean = false,
        val dumpNamePrefix3250: String = "BINARY_POLYLINE_WALLS"
    )

    internal data class BinaryPoint3250(
        val x3250: Int,
        val y3250: Int
    )

    internal data class PolylineAssociation3250(
        val sourcePolylineIndex3250: Int,
        val sourceSegmentIndices3250: List<Int>,
        val binaryPointCount3250: Int
    )

    internal data class BinaryWallTrack3250(
        val side3250: Int,
        val points3250: List<BinaryPoint3250>,
        val yStart3250: Int,
        val yEnd3250: Int,
        val supportMm3250: Float,
        val totalDriftMm3250: Float,
        val polylineAssociations3250: List<PolylineAssociation3250>
    ) {
        fun xAtY3250(y3250: Int): Int? =
            points3250.firstOrNull { it.y3250 == y3250 }?.x3250
    }

    internal data class WidthAtY3250(
        val y3250: Int,
        val leftX3250: Int,
        val rightX3250: Int,
        val widthPx3250: Int,
        val widthMm3250: Float,
        val hboxResidualMm3250: Float
    )

    internal data class Result3250(
        val seedLeftX3250: Int?,
        val seedRightX3250: Int?,
        val leftWall3250: BinaryWallTrack3250?,
        val rightWall3250: BinaryWallTrack3250?,
        val widthProfile3250: List<WidthAtY3250>,
        val hboxRow3250: WidthAtY3250?,
        val valid3250: Boolean,
        val reason3250: String,
        val dumpUri3250: String?
    )

    private data class PolySegmentRef3250(
        val polyIndex3250: Int,
        val segmentIndex3250: Int
    )

    private data class SideSeed3250(
        val leftX3250: Int,
        val rightX3250: Int
    )

    internal fun run3250(input3250: Input3250): Result3250 {
        val invalid = validateInput3250(input3250)
        if (invalid != null) return emptyResult3250(reason3250 = invalid)

        val pxPerMm = input3250.pxPerMm3250
        val cfg = input3250.config3250
        val seedY = input3250.seedY3250.roundToInt().coerceIn(0, input3250.roiH3250 - 1)
        val scanTop = input3250.scanTopY3250.coerceIn(0, input3250.roiH3250 - 1)
        val scanBottom = input3250.scanBottomY3250.coerceIn(0, input3250.roiH3250 - 1)
        if (scanBottom <= scanTop) return emptyResult3250("invalid_scan_y_range")

        val seedBandHalfPx = max(0, (cfg.seedBandHalfMm3250 * pxPerMm).roundToInt())
        val minDistPx = max(1, (cfg.minDistanceFromSeedMm3250 * pxPerMm).roundToInt())
        val maxDistPx = max(
            input3250.seedX3250,
            (input3250.roiW3250 - 1).toFloat() - input3250.seedX3250
        ).roundToInt().coerceAtLeast(minDistPx)
        val firstHitWindowPx = max(1, (cfg.firstHitWindowMm3250 * pxPerMm).roundToInt())
        val supportHalfPx = max(1, (cfg.verticalSupportWindowMm3250 * pxPerMm * 0.5f).roundToInt())
        val minSupportPx = max(1, ceil(cfg.minVerticalSupportMm3250 * pxPerMm).toInt())
        val traceStepPx = max(1, (cfg.traceStepMm3250 * pxPerMm).roundToInt())
        val traceRadiusPx = max(1, (cfg.traceSearchRadiusMm3250 * pxPerMm).roundToInt())
        val maxStepJumpPx = max(1, (cfg.maxStepJumpMm3250 * pxPerMm).roundToInt())

        val seed = findSideSeed3250(
            input3250 = input3250,
            seedY3250 = seedY,
            bandHalfPx3250 = seedBandHalfPx,
            minDistPx3250 = minDistPx,
            maxDistPx3250 = maxDistPx,
            firstHitWindowPx3250 = firstHitWindowPx,
            supportHalfPx3250 = supportHalfPx,
            minSupportPx3250 = minSupportPx
        ) ?: return finish3250(
            input3250 = input3250,
            result3250 = emptyResult3250("missing_binary_seed_pair")
        )

        val leftRaw = traceWall3250(
            input3250, side3250 = -1, seedX3250 = seed.leftX3250, seedY3250 = seedY,
            scanTopY3250 = scanTop, scanBottomY3250 = scanBottom,
            traceStepPx3250 = traceStepPx, traceRadiusPx3250 = traceRadiusPx,
            maxStepJumpPx3250 = maxStepJumpPx, supportHalfPx3250 = supportHalfPx,
            minSupportPx3250 = minSupportPx
        )
        val rightRaw = traceWall3250(
            input3250, side3250 = +1, seedX3250 = seed.rightX3250, seedY3250 = seedY,
            scanTopY3250 = scanTop, scanBottomY3250 = scanBottom,
            traceStepPx3250 = traceStepPx, traceRadiusPx3250 = traceRadiusPx,
            maxStepJumpPx3250 = maxStepJumpPx, supportHalfPx3250 = supportHalfPx,
            minSupportPx3250 = minSupportPx
        )

        val ownerIndex = buildPolylineOwnerIndex3250(
            polylines3250 = input3250.sourcePolylines3250,
            w3250 = input3250.roiW3250,
            h3250 = input3250.roiH3250
        )
        val left = buildWallTrack3250(
            side3250 = -1, points3250 = leftRaw, pxPerMm3250 = pxPerMm,
            ownerIndex3250 = ownerIndex, w3250 = input3250.roiW3250,
            h3250 = input3250.roiH3250, neighborPx3250 = cfg.associationNeighborPx3250,
            minTrackSamples3250 = cfg.minTrackSamples3250
        )
        val right = buildWallTrack3250(
            side3250 = +1, points3250 = rightRaw, pxPerMm3250 = pxPerMm,
            ownerIndex3250 = ownerIndex, w3250 = input3250.roiW3250,
            h3250 = input3250.roiH3250, neighborPx3250 = cfg.associationNeighborPx3250,
            minTrackSamples3250 = cfg.minTrackSamples3250
        )

        if (left == null || right == null) {
            return finish3250(
                input3250,
                Result3250(
                    seedLeftX3250 = seed.leftX3250,
                    seedRightX3250 = seed.rightX3250,
                    leftWall3250 = left,
                    rightWall3250 = right,
                    widthProfile3250 = emptyList(),
                    hboxRow3250 = null,
                    valid3250 = false,
                    reason3250 = if (left == null) "missing_left_binary_wall" else "missing_right_binary_wall",
                    dumpUri3250 = null
                )
            )
        }

        val profile = buildWidthProfile3250(left, right, input3250.hboxMm3250, pxPerMm)
        val hboxRow = profile.minByOrNull { it.hboxResidualMm3250 }
        val valid = hboxRow != null && hboxRow.hboxResidualMm3250 <= cfg.maxHboxResidualMm3250
        val reason = when {
            hboxRow == null -> "no_common_wall_y"
            !valid -> "hbox_width_not_matched"
            else -> "ok"
        }

        return finish3250(
            input3250,
            Result3250(
                seedLeftX3250 = seed.leftX3250,
                seedRightX3250 = seed.rightX3250,
                leftWall3250 = left,
                rightWall3250 = right,
                widthProfile3250 = profile,
                hboxRow3250 = hboxRow,
                valid3250 = valid,
                reason3250 = reason,
                dumpUri3250 = null
            )
        )
    }

    internal fun formatDebugLog3250(
        result3250: Result3250,
        eyeLabel3250: String,
        hboxMm3250: Float
    ): String =
        "BINARY_POLY_WALL3250[$eyeLabel3250] valid=${result3250.valid3250} reason=${result3250.reason3250} " +
                "seedL=${result3250.seedLeftX3250} seedR=${result3250.seedRightX3250} hboxMm=$hboxMm3250 " +
                "hboxY=${result3250.hboxRow3250?.y3250} widthPx=${result3250.hboxRow3250?.widthPx3250} " +
                "widthMm=${result3250.hboxRow3250?.widthMm3250} hboxResidualMm=${result3250.hboxRow3250?.hboxResidualMm3250} " +
                "left=${wallDebug3250(result3250.leftWall3250)} right=${wallDebug3250(result3250.rightWall3250)}"

    private fun wallDebug3250(wall3250: BinaryWallTrack3250?): String {
        if (wall3250 == null) return "none"
        val association = wall3250.polylineAssociations3250.joinToString(separator = ",") {
            "poly=${it.sourcePolylineIndex3250}:seg=${it.sourceSegmentIndices3250.firstOrNull()}.." +
                    "${it.sourceSegmentIndices3250.lastOrNull()}:pts=${it.binaryPointCount3250}"
        }
        return "y=${wall3250.yStart3250}..${wall3250.yEnd3250} " +
                "supportMm=${wall3250.supportMm3250} driftMm=${wall3250.totalDriftMm3250} [$association]"
    }

    private fun finish3250(input3250: Input3250, result3250: Result3250): Result3250 {
        if (!input3250.debugDump3250 || input3250.context3250 == null) return result3250
        val uri = dump3250(input3250, result3250)
        return result3250.copy(dumpUri3250 = uri)
    }

    private fun findSideSeed3250(
        input3250: Input3250,
        seedY3250: Int,
        bandHalfPx3250: Int,
        minDistPx3250: Int,
        maxDistPx3250: Int,
        firstHitWindowPx3250: Int,
        supportHalfPx3250: Int,
        minSupportPx3250: Int
    ): SideSeed3250? {
        val left = ArrayList<Int>()
        val right = ArrayList<Int>()
        for (dy in -bandHalfPx3250..bandHalfPx3250) {
            val y = (seedY3250 + dy).coerceIn(0, input3250.roiH3250 - 1)
            findFirstVerticalBinaryHit3250(
                input3250 = input3250, side3250 = -1, y3250 = y,
                minDistPx3250 = minDistPx3250, maxDistPx3250 = maxDistPx3250,
                firstHitWindowPx3250 = firstHitWindowPx3250,
                supportHalfPx3250 = supportHalfPx3250, minSupportPx3250 = minSupportPx3250
            )?.let(left::add)
            findFirstVerticalBinaryHit3250(
                input3250 = input3250, side3250 = +1, y3250 = y,
                minDistPx3250 = minDistPx3250, maxDistPx3250 = maxDistPx3250,
                firstHitWindowPx3250 = firstHitWindowPx3250,
                supportHalfPx3250 = supportHalfPx3250, minSupportPx3250 = minSupportPx3250
            )?.let(right::add)
        }
        if (left.isEmpty() || right.isEmpty()) return null
        val l = medianInt3250(left)
        val r = medianInt3250(right)
        return if (l < r) SideSeed3250(l, r) else null
    }

    private fun findFirstVerticalBinaryHit3250(
        input3250: Input3250,
        side3250: Int,
        y3250: Int,
        minDistPx3250: Int,
        maxDistPx3250: Int,
        firstHitWindowPx3250: Int,
        supportHalfPx3250: Int,
        minSupportPx3250: Int
    ): Int? {
        val seedX = input3250.seedX3250.roundToInt().coerceIn(0, input3250.roiW3250 - 1)
        var firstStep: Int? = null
        var bestX: Int? = null
        var bestScore = Int.MIN_VALUE

        for (step in minDistPx3250..maxDistPx3250) {
            val x = seedX + side3250 * step
            if (x !in 0 until input3250.roiW3250) break
            val score = verticalBinaryScore3250(input3250, x, y3250, supportHalfPx3250, minSupportPx3250)
            if (score != null) {
                if (firstStep == null) firstStep = step
                if (score > bestScore) {
                    bestScore = score
                    bestX = x
                }
            }
            if (firstStep != null && step - firstStep >= firstHitWindowPx3250) break
        }
        return bestX
    }

    private fun traceWall3250(
        input3250: Input3250,
        side3250: Int,
        seedX3250: Int,
        seedY3250: Int,
        scanTopY3250: Int,
        scanBottomY3250: Int,
        traceStepPx3250: Int,
        traceRadiusPx3250: Int,
        maxStepJumpPx3250: Int,
        supportHalfPx3250: Int,
        minSupportPx3250: Int
    ): List<BinaryPoint3250> {
        val up = traceHalf3250(
            input3250, side3250, seedX3250, seedY3250 - traceStepPx3250, scanTopY3250,
            -traceStepPx3250, traceRadiusPx3250, maxStepJumpPx3250, supportHalfPx3250, minSupportPx3250
        )
        val down = traceHalf3250(
            input3250, side3250, seedX3250, seedY3250 + traceStepPx3250, scanBottomY3250,
            traceStepPx3250, traceRadiusPx3250, maxStepJumpPx3250, supportHalfPx3250, minSupportPx3250
        )
        return (up.reversed() + down).sortedBy { it.y3250 }
    }

    private fun traceHalf3250(
        input3250: Input3250,
        side3250: Int,
        startX3250: Int,
        startY3250: Int,
        endY3250: Int,
        stepY3250: Int,
        radiusPx3250: Int,
        maxStepJumpPx3250: Int,
        supportHalfPx3250: Int,
        minSupportPx3250: Int
    ): List<BinaryPoint3250> {
        val out = ArrayList<BinaryPoint3250>()
        val seedX = input3250.seedX3250.roundToInt()
        var previousX = startX3250
        var misses = 0
        var y = startY3250

        while (if (stepY3250 > 0) y <= endY3250 else y >= endY3250) {
            val found = findNearestVerticalBinaryHit3250(
                input3250, side3250, y, previousX, seedX, radiusPx3250,
                supportHalfPx3250, minSupportPx3250
            )
            if (found == null || abs(found - previousX) > maxStepJumpPx3250) {
                misses++
                if (misses > input3250.config3250.maxConsecutiveMisses3250) break
            } else {
                out.add(BinaryPoint3250(found, y))
                previousX = found
                misses = 0
            }
            y += stepY3250
        }
        return out
    }

    private fun findNearestVerticalBinaryHit3250(
        input3250: Input3250,
        side3250: Int,
        y3250: Int,
        previousX3250: Int,
        seedX3250: Int,
        radiusPx3250: Int,
        supportHalfPx3250: Int,
        minSupportPx3250: Int
    ): Int? {
        for (d in 0..radiusPx3250) {
            val candidates = if (d == 0) intArrayOf(previousX3250)
            else if (side3250 < 0) intArrayOf(previousX3250 - d, previousX3250 + d)
            else intArrayOf(previousX3250 + d, previousX3250 - d)

            var bestX: Int? = null
            var bestScore = Int.MIN_VALUE
            for (x in candidates) {
                if (x !in 0 until input3250.roiW3250) continue
                if (side3250 < 0 && x >= seedX3250) continue
                if (side3250 > 0 && x <= seedX3250) continue
                val score = verticalBinaryScore3250(input3250, x, y3250, supportHalfPx3250, minSupportPx3250)
                    ?: continue
                if (score > bestScore) {
                    bestScore = score
                    bestX = x
                }
            }
            if (bestX != null) return bestX
        }
        return null
    }

    private fun verticalBinaryScore3250(
        input3250: Input3250,
        x3250: Int,
        y3250: Int,
        supportHalfPx3250: Int,
        minSupportPx3250: Int
    ): Int? {
        val idx = y3250 * input3250.roiW3250 + x3250
        if (!isUsableEdge3250(input3250, idx)) return null
        if (!isVerticalDirection3250(directionAt3250(input3250.dirU83250, idx))) return null

        var support = 0
        val y0 = max(0, y3250 - supportHalfPx3250)
        val y1 = min(input3250.roiH3250 - 1, y3250 + supportHalfPx3250)
        for (yy in y0..y1) {
            val localIdx = yy * input3250.roiW3250 + x3250
            if (isUsableEdge3250(input3250, localIdx) &&
                isVerticalDirection3250(directionAt3250(input3250.dirU83250, localIdx))
            ) support++
        }
        if (support < minSupportPx3250) return null

        return support
    }

    private fun isUsableEdge3250(input3250: Input3250, idx3250: Int): Boolean =
        idx3250 in input3250.edgeU83250.indices &&
                (input3250.edgeU83250[idx3250].toInt() and 0xFF) != 0 &&
                (input3250.maskU83250 == null ||
                        idx3250 !in input3250.maskU83250.indices ||
                        (input3250.maskU83250[idx3250].toInt() and 0xFF) == 0)

    private fun directionAt3250(dirU83250: ByteArray?, idx3250: Int): Int =
        if (dirU83250 == null || idx3250 !in dirU83250.indices) 255
        else dirU83250[idx3250].toInt() and 0xFF

    private fun isVerticalDirection3250(direction3250: Int): Boolean {
        return when (direction3250 and 0xFF) {
            0, 1, 3 -> true
            else -> false // 2 horizontal; 255 desconocido
        }
    }

    private fun buildWallTrack3250(
        side3250: Int,
        points3250: List<BinaryPoint3250>,
        pxPerMm3250: Float,
        ownerIndex3250: Map<Int, List<PolySegmentRef3250>>,
        w3250: Int,
        h3250: Int,
        neighborPx3250: Int,
        minTrackSamples3250: Int
    ): BinaryWallTrack3250? {
        if (points3250.size < max(2, minTrackSamples3250)) return null
        val driftPx = points3250.zipWithNext { a, b -> abs(b.x3250 - a.x3250) }.sum()
        val byPoly = linkedMapOf<Int, MutableMap<Int, Int>>()

        for (point in points3250) {
            val refs = ownerRefsAtPoint3250(ownerIndex3250, point, w3250, h3250, neighborPx3250)
            for (ref in refs) {
                byPoly.getOrPut(ref.polyIndex3250) { linkedMapOf() }
                    .merge(ref.segmentIndex3250, 1, Int::plus)
            }
        }

        val associations = byPoly.map { (polyIndex, segments) ->
            PolylineAssociation3250(
                sourcePolylineIndex3250 = polyIndex,
                sourceSegmentIndices3250 = segments.keys.sorted(),
                binaryPointCount3250 = segments.values.sum()
            )
        }.sortedByDescending { it.binaryPointCount3250 }

        return BinaryWallTrack3250(
            side3250 = side3250,
            points3250 = points3250,
            yStart3250 = points3250.first().y3250,
            yEnd3250 = points3250.last().y3250,
            supportMm3250 = (points3250.last().y3250 - points3250.first().y3250).toFloat() / pxPerMm3250,
            totalDriftMm3250 = driftPx.toFloat() / pxPerMm3250,
            polylineAssociations3250 = associations
        )
    }

    private fun buildWidthProfile3250(
        left3250: BinaryWallTrack3250,
        right3250: BinaryWallTrack3250,
        hboxMm3250: Float,
        pxPerMm3250: Float
    ): List<WidthAtY3250> {
        val rightByY = right3250.points3250.associateBy { it.y3250 }
        return left3250.points3250.mapNotNull { leftPoint ->
            val rightPoint = rightByY[leftPoint.y3250] ?: return@mapNotNull null
            val widthPx = rightPoint.x3250 - leftPoint.x3250
            if (widthPx <= 0) return@mapNotNull null
            val widthMm = widthPx / pxPerMm3250
            WidthAtY3250(
                y3250 = leftPoint.y3250,
                leftX3250 = leftPoint.x3250,
                rightX3250 = rightPoint.x3250,
                widthPx3250 = widthPx,
                widthMm3250 = widthMm,
                hboxResidualMm3250 = abs(widthMm - hboxMm3250)
            )
        }
    }

    private fun buildPolylineOwnerIndex3250(
        polylines3250: List<List<PointF>>,
        w3250: Int,
        h3250: Int
    ): Map<Int, List<PolySegmentRef3250>> {
        val owners = linkedMapOf<Int, MutableList<PolySegmentRef3250>>()
        for ((polyIndex, poly) in polylines3250.withIndex()) {
            for (segmentIndex in 0 until poly.lastIndex) {
                val a = poly[segmentIndex]
                val b = poly[segmentIndex + 1]
                rasterizeSegment3250(a, b) { x, y ->
                    if (x in 0 until w3250 && y in 0 until h3250) {
                        owners.getOrPut(y * w3250 + x) { ArrayList() }
                            .add(PolySegmentRef3250(polyIndex, segmentIndex))
                    }
                }
            }
        }
        return owners
    }

    private fun rasterizeSegment3250(a3250: PointF, b3250: PointF, emit3250: (Int, Int) -> Unit) {
        val steps = max(abs(b3250.x - a3250.x), abs(b3250.y - a3250.y)).roundToInt().coerceAtLeast(1)
        for (i in 0..steps) {
            val t = i.toFloat() / steps.toFloat()
            emit3250(
                ((1f - t) * a3250.x + t * b3250.x).roundToInt(),
                ((1f - t) * a3250.y + t * b3250.y).roundToInt()
            )
        }
    }

    private fun ownerRefsAtPoint3250(
        ownerIndex3250: Map<Int, List<PolySegmentRef3250>>,
        point3250: BinaryPoint3250,
        w3250: Int,
        h3250: Int,
        neighborPx3250: Int
    ): Set<PolySegmentRef3250> {
        val out = linkedSetOf<PolySegmentRef3250>()
        for (dy in -neighborPx3250..neighborPx3250) {
            for (dx in -neighborPx3250..neighborPx3250) {
                val x = point3250.x3250 + dx
                val y = point3250.y3250 + dy
                if (x in 0 until w3250 && y in 0 until h3250) {
                    ownerIndex3250[y * w3250 + x]?.let(out::addAll)
                }
            }
        }
        return out
    }

    private fun dump3250(input3250: Input3250, result3250: Result3250): String? {
        val context = input3250.context3250 ?: return null
        val bitmap = createBitmap(input3250.roiW3250, input3250.roiH3250)
        val pixels = IntArray(input3250.roiW3250 * input3250.roiH3250)
        for (i in pixels.indices) {
            val gray = if (i in input3250.grayRoiU83250.indices) input3250.grayRoiU83250[i].toInt() and 0xFF else 0
            pixels[i] = Color.rgb(gray, gray, gray)
        }
        bitmap.setPixels(pixels, 0, input3250.roiW3250, 0, 0, input3250.roiW3250, input3250.roiH3250)
        val canvas = Canvas(bitmap)

        val binaryPaint = paint3250(Color.argb(65, 255, 255, 255), 1f)
        val sourcePaint = paint3250(Color.argb(100, 180, 180, 180), 1.0f)
        val leftPolyPaint = paint3250(Color.rgb(0, 230, 255), 2.3f)
        val rightPolyPaint = paint3250(Color.rgb(255, 215, 0), 2.3f)
        val binaryWallPaint = paint3250(Color.WHITE, 3.8f)
        val hboxPaint = paint3250(Color.MAGENTA, 3.2f)
        val seedPaint = paint3250(Color.rgb(255, 125, 0), 2.0f)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            setShadowLayer(3f, 1f, 1f, Color.BLACK)
        }

        for (idx in input3250.edgeU83250.indices) {
            if ((input3250.edgeU83250[idx].toInt() and 0xFF) != 0) {
                canvas.drawPoint((idx % input3250.roiW3250).toFloat(), (idx / input3250.roiW3250).toFloat(), binaryPaint)
            }
        }
        for (poly in input3250.sourcePolylines3250) drawPolyline3250(canvas, poly, sourcePaint)

        drawAssociatedPolylines3250(canvas, input3250.sourcePolylines3250, result3250.leftWall3250, leftPolyPaint)
        drawAssociatedPolylines3250(canvas, input3250.sourcePolylines3250, result3250.rightWall3250, rightPolyPaint)
        drawBinaryTrack3250(canvas, result3250.leftWall3250, binaryWallPaint)
        drawBinaryTrack3250(canvas, result3250.rightWall3250, binaryWallPaint)

        result3250.hboxRow3250?.let { row ->
            canvas.drawLine(row.leftX3250.toFloat(), row.y3250.toFloat(), row.rightX3250.toFloat(), row.y3250.toFloat(), hboxPaint)
            canvas.drawCircle(row.leftX3250.toFloat(), row.y3250.toFloat(), 5f, binaryWallPaint)
            canvas.drawCircle(row.rightX3250.toFloat(), row.y3250.toFloat(), 5f, binaryWallPaint)
        }
        canvas.drawLine(input3250.seedX3250 - 8f, input3250.seedY3250, input3250.seedX3250 + 8f, input3250.seedY3250, seedPaint)
        canvas.drawLine(input3250.seedX3250, input3250.seedY3250 - 8f, input3250.seedX3250, input3250.seedY3250 + 8f, seedPaint)

        canvas.drawText("BIN POLY ${input3250.eyeLabel3250} valid=${result3250.valid3250} ${result3250.reason3250}", 8f, 20f, textPaint)
        result3250.hboxRow3250?.let { row ->
            canvas.drawText("HBOX ${format23250(input3250.hboxMm3250)}mm  Y=${row.y3250}  W=${format23250(row.widthMm3250)}mm  err=${format23250(row.hboxResidualMm3250)}mm", 8f, 40f, textPaint)
        }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val name = "${input3250.dumpNamePrefix3250}_${input3250.eyeLabel3250}_$stamp.png"
        return try {
            savePng3250(context, bitmap, name)
        } catch (t: Throwable) {
            Log.e("PolylineInnerWalls3250", "BINARY_POLY_WALL_DUMP_FAIL3250", t)
            null
        } finally {
            bitmap.recycle()
        }
    }

    private fun drawAssociatedPolylines3250(
        canvas3250: Canvas,
        source3250: List<List<PointF>>,
        wall3250: BinaryWallTrack3250?,
        paint3250: Paint
    ) {
        val indexes = wall3250?.polylineAssociations3250?.map { it.sourcePolylineIndex3250 }?.toSet() ?: return
        for (index in indexes) source3250.getOrNull(index)?.let { drawPolyline3250(canvas3250, it, paint3250) }
    }

    private fun drawBinaryTrack3250(canvas3250: Canvas, wall3250: BinaryWallTrack3250?, paint3250: Paint) {
        val points = wall3250?.points3250 ?: return
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            canvas3250.drawLine(a.x3250.toFloat(), a.y3250.toFloat(), b.x3250.toFloat(), b.y3250.toFloat(), paint3250)
        }
    }

    private fun drawPolyline3250(canvas3250: Canvas, points3250: List<PointF>, paint3250: Paint) {
        for (i in 1 until points3250.size) {
            val a = points3250[i - 1]
            val b = points3250[i]
            canvas3250.drawLine(a.x, a.y, b.x, b.y, paint3250)
        }
    }

    private fun paint3250(color3250: Int, stroke3250: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = stroke3250
        }

    private fun validateInput3250(input3250: Input3250): String? = when {
        input3250.roiW3250 <= 0 || input3250.roiH3250 <= 0 -> "invalid_roi"
        input3250.edgeU83250.size != input3250.roiW3250 * input3250.roiH3250 -> "invalid_edge_size"
        input3250.pxPerMm3250 <= 0f || !input3250.pxPerMm3250.isFinite() -> "invalid_px_per_mm"
        input3250.hboxMm3250 <= 0f || !input3250.hboxMm3250.isFinite() -> "invalid_hbox"
        else -> null
    }

    private fun emptyResult3250(reason3250: String): Result3250 =
        Result3250(null, null, null, null, emptyList(), null, false, reason3250, null)

    private fun medianInt3250(values3250: List<Int>): Int {
        val sorted = values3250.sorted()
        val m = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[m] else (sorted[m - 1] + sorted[m]) / 2
    }

    private fun format23250(value3250: Float): String = String.format(Locale.US, "%.2f", value3250)

    private fun savePng3250(context3250: Context, bitmap3250: Bitmap, name3250: String): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name3250)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/medirDNP")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context3250.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            try {
                resolver.openOutputStream(uri)?.use {
                    if (!bitmap3250.compress(Bitmap.CompressFormat.PNG, 100, it)) error("png_compress_failed")
                } ?: error("png_stream_null")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                return uri.toString()
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
        }

        @Suppress("DEPRECATION")
        val pictures = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES)
        val folder = File(pictures, "medirDNP")
        if (!folder.exists() && !folder.mkdirs()) return null
        val output = File(folder, name3250)
        FileOutputStream(output).use {
            if (!bitmap3250.compress(Bitmap.CompressFormat.PNG, 100, it)) error("png_compress_failed")
        }
        return output.absolutePath
    }
}
