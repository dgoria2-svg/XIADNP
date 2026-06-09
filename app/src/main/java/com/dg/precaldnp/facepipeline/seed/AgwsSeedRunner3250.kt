package com.dg.precaldnp.facepipeline.seed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.ui.DnpFacePipeline3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import java.lang.Math.toRadians
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal object AgwsSeedRunner3250 {

    private const val TAG = "DnpFacePipeline3250"
    private const val DEBUG_AGWS_SEED_DUMP_3250 = false

    fun run(
        ctx3250: Context,
        eyeLabel3250: String,
        commonU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        filGuessLocal3250: List<PointF>,
        pupilLocal3250: PointF,
        midlineXLocal3250: Float,
        bridgeYLocal3250: Float,
        anatomyHardU83250: ByteArray?,
        anatomySoftU83250: ByteArray?,
        anatomyPolysLocal3250: List<List<PointF>>,
        name3250: String
    ): AgwsSeedResult3250 {
        val n3250 = roiW3250 * roiH3250
        val filBox3250 = bboxOf3250(filGuessLocal3250)
        if (roiW3250 <= 0 || roiH3250 <= 0 || commonU83250.size < n3250 || filBox3250 == null || filGuessLocal3250.size < 8) {
            val result3250 = AgwsSeedResult3250(
                filPlacedLocal3250 = filGuessLocal3250,
                hits3250 = emptyList(),
                candidateHits3250 = 0,
                acceptedHits3250 = 0,
                nasalHits3250 = 0,
                temporalHits3250 = 0,
                bottomHits3250 = 0,
                topHits3250 = 0,
                insideMaskRejected3250 = 0,
                rejectedDistance3250 = 0,
                rejectedContinuity3250 = 0,
                rejectedTangent3250 = 0,
                medianDist3250 = Float.NaN,
                p90Dist3250 = Float.NaN,
                dx3250 = 0f,
                dy3250 = 0f,
                rotDeg3250 = 0f,
                hasSeedReposition3250 = false,
                seedRepositionReason3250 = "invalid_input_or_fil_guess",
                fitValid3250 = false,
                reason3250 = "invalid_input_or_fil_guess"
            )
            logAgwsSeed3250(eyeLabel3250, countNzU83250(commonU83250), result3250)
            dumpAgwsSeed3250(
                ctx3250 = ctx3250,
                name3250 = name3250,
                commonU83250 = commonU83250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250,
                filGuessLocal3250 = filGuessLocal3250,
                filPlacedLocal3250 = result3250.filPlacedLocal3250,
                pupilLocal3250 = pupilLocal3250,
                midlineXLocal3250 = midlineXLocal3250,
                bridgeYLocal3250 = bridgeYLocal3250,
                anatomyHardU83250 = anatomyHardU83250,
                anatomySoftU83250 = anatomySoftU83250,
                anatomyPolysLocal3250 = anatomyPolysLocal3250,
                windows3250 = emptyList(),
                hits3250 = emptyList(),
                result3250 = result3250
            )
            return result3250
        }

        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val winX3250 = max(18f, roiShort3250 * 0.070f)
        val winY3250 = max(16f, roiShort3250 * 0.060f)
        val topInset3250 = filBox3250.height() * 0.10f
        val bottomInset3250 = filBox3250.height() * 0.10f
        val xInset3250 = filBox3250.width() * 0.08f
        val leftSector3250 = if (eyeLabel3250 == "OD") "TEMPORAL" else "NASAL"
        val rightSector3250 = if (eyeLabel3250 == "OD") "NASAL" else "TEMPORAL"
        val expectedFilWidthPx3250 =
            filGuessLocal3250.maxOf { it.x } - filGuessLocal3250.minOf { it.x }
        val xGate3250 = PupilLineXGate3250.build3250(
            eyeLabel3250 = eyeLabel3250,
            edgeU83250 = commonU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            expectedFilWidthPx3250 = expectedFilWidthPx3250,
            pupilLocal3250 = pupilLocal3250,
            midlineXLocal3250 = midlineXLocal3250,
            anatomyHardU83250 = anatomyHardU83250,
            anatomySoftU83250 = anatomySoftU83250
        )

        val useXGateForWindows3250 =
            xGate3250.acceptedForArcSearch3250 &&
                    xGate3250.searchLeftX3250?.isFinite() == true &&
                    xGate3250.searchRightX3250?.isFinite() == true

        val lateralLeftSearchX3250 =
            if (useXGateForWindows3250) xGate3250.searchLeftX3250 else filBox3250.left

        val lateralRightSearchX3250 =
            if (useXGateForWindows3250) xGate3250.searchRightX3250 else filBox3250.right

        val lateralLeftExpected3250 = filBox3250.left

        val lateralRightExpected3250 = filBox3250.right

        Log.d(
            TAG,
            "AGWS_X_WINDOWS3250[$eyeLabel3250] " +
                    "useXGate=$useXGateForWindows3250 mode=${xGate3250.mode3250} reason=${xGate3250.reason3250} " +
                    "leftSearch=${fmt13250(lateralLeftSearchX3250)} rightSearch=${fmt13250(lateralRightSearchX3250)} " +
                    "leftExpected=${fmt13250(lateralLeftExpected3250)} rightExpected=${fmt13250(lateralRightExpected3250)} " +
                    "filLeft=${fmt13250(filBox3250.left)} filRight=${fmt13250(filBox3250.right)}"
        )

        val windows3250 = listOf(
            AgwsWindow3250(
                sector3250 = leftSector3250,
                rect3250 = clampRectToRoi3250(
                    RectF(
                        lateralLeftSearchX3250 - winX3250,
                        filBox3250.top + topInset3250,
                        lateralLeftSearchX3250 + winX3250,
                        filBox3250.bottom - bottomInset3250
                    ),
                    roiW3250,
                    roiH3250
                ),
                verticalScan3250 = true,
                expectedSide3250 = lateralLeftExpected3250
            ),
            AgwsWindow3250(
                sector3250 = rightSector3250,
                rect3250 = clampRectToRoi3250(
                    RectF(
                        lateralRightSearchX3250 - winX3250,
                        filBox3250.top + topInset3250,
                        lateralRightSearchX3250 + winX3250,
                        filBox3250.bottom - bottomInset3250
                    ),
                    roiW3250,
                    roiH3250
                ),
                verticalScan3250 = true,
                expectedSide3250 = lateralRightExpected3250
            ),
            AgwsWindow3250(
                sector3250 = "TOP",
                rect3250 = clampRectToRoi3250(
                    RectF(
                        filBox3250.left + xInset3250,
                        filBox3250.top - winY3250,
                        filBox3250.right - xInset3250,
                        filBox3250.top + winY3250
                    ),
                    roiW3250,
                    roiH3250
                ),
                verticalScan3250 = false,
                expectedSide3250 = filBox3250.top
            ),
            AgwsWindow3250(
                sector3250 = "BOTTOM",
                rect3250 = clampRectToRoi3250(
                    RectF(
                        filBox3250.left + xInset3250,
                        filBox3250.bottom - winY3250,
                        filBox3250.right - xInset3250,
                        filBox3250.bottom + winY3250
                    ),
                    roiW3250,
                    roiH3250
                ),
                verticalScan3250 = false,
                expectedSide3250 = filBox3250.bottom
            )
        )
        fun onEdge3250(x3250: Int, y3250: Int): Boolean {
            if (x3250 !in 0 until roiW3250 || y3250 !in 0 until roiH3250) return false
            return (commonU83250[y3250 * roiW3250 + x3250].toInt() and 0xFF) != 0
        }

        fun inMask3250(x3250: Int, y3250: Int): Boolean {
            if (x3250 !in 0 until roiW3250 || y3250 !in 0 until roiH3250) return true
            val idx3250 = y3250 * roiW3250 + x3250
            val hard3250 =
                anatomyHardU83250?.let { idx3250 in it.indices && (it[idx3250].toInt() and 0xFF) != 0 } == true
            val soft3250 =
                anatomySoftU83250?.let { idx3250 in it.indices && (it[idx3250].toInt() and 0xFF) != 0 } == true
            return hard3250 || soft3250
        }

        fun localCounts3250(x3250: Int, y3250: Int): Pair<Int, Int> {
            var horizontal3250 = 0
            var vertical3250 = 0
            for (d3250 in -2..2) {
                if (d3250 != 0 && onEdge3250(x3250 + d3250, y3250)) horizontal3250++
                if (d3250 != 0 && onEdge3250(x3250, y3250 + d3250)) vertical3250++
            }
            return horizontal3250 to vertical3250
        }

        fun expectedForScan3250(window3250: AgwsWindow3250, scanValue3250: Float): PointF {
            val tolerance3250 = 7.5f
            val candidates3250 = if (window3250.verticalScan3250) {
                filGuessLocal3250.filter { abs(it.y - scanValue3250) <= tolerance3250 }
            } else {
                filGuessLocal3250.filter { abs(it.x - scanValue3250) <= tolerance3250 }
            }
            val fallback3250 = if (window3250.verticalScan3250) {
                PointF(window3250.expectedSide3250, scanValue3250)
            } else {
                PointF(scanValue3250, window3250.expectedSide3250)
            }
            return candidates3250.minByOrNull { p3250 ->
                if (window3250.verticalScan3250) abs(p3250.x - window3250.expectedSide3250)
                else abs(p3250.y - window3250.expectedSide3250)
            } ?: fallback3250
        }

        fun candidateInLine3250(window3250: AgwsWindow3250, scanValue3250: Int): AgwsHit3250? {
            val r3250 = window3250.rect3250
            var best3250: AgwsHit3250? = null
            var bestAbsDist3250 = Float.POSITIVE_INFINITY
            if (window3250.verticalScan3250) {
                val x03250 = r3250.left.roundToInt().coerceIn(0, roiW3250 - 1)
                val x13250 = r3250.right.roundToInt().coerceIn(0, roiW3250 - 1)
                for (x3250 in x03250..x13250) {
                    if (!onEdge3250(x3250, scanValue3250)) continue
                    val expected3250 = expectedForScan3250(window3250, scanValue3250.toFloat())
                    val p3250 = PointF(x3250.toFloat(), scanValue3250.toFloat())
                    val absDist3250 = abs(p3250.x - expected3250.x)
                    if (absDist3250 < bestAbsDist3250) {
                        bestAbsDist3250 = absDist3250
                        best3250 = classifyAgwsHit3250(
                            sector3250 = window3250.sector3250,
                            p3250 = p3250,
                            expected3250 = expected3250,
                            verticalExpected3250 = true,
                            inMask3250 = inMask3250(x3250, scanValue3250),
                            counts3250 = localCounts3250(x3250, scanValue3250),
                            maxDist3250 = max(16f, roiShort3250 * 0.060f)
                        )
                    }
                }
            } else {
                val y03250 = r3250.top.roundToInt().coerceIn(0, roiH3250 - 1)
                val y13250 = r3250.bottom.roundToInt().coerceIn(0, roiH3250 - 1)
                for (y3250 in y03250..y13250) {
                    if (!onEdge3250(scanValue3250, y3250)) continue
                    val expected3250 = expectedForScan3250(window3250, scanValue3250.toFloat())
                    val p3250 = PointF(scanValue3250.toFloat(), y3250.toFloat())
                    val absDist3250 = abs(p3250.y - expected3250.y)
                    if (absDist3250 < bestAbsDist3250) {
                        bestAbsDist3250 = absDist3250
                        best3250 = classifyAgwsHit3250(
                            sector3250 = window3250.sector3250,
                            p3250 = p3250,
                            expected3250 = expected3250,
                            verticalExpected3250 = false,
                            inMask3250 = inMask3250(scanValue3250, y3250),
                            counts3250 = localCounts3250(scanValue3250, y3250),
                            maxDist3250 = max(16f, roiShort3250 * 0.060f)
                        )
                    }
                }
            }
            return best3250
        }

        val hits3250 = ArrayList<AgwsHit3250>()
        val scanStep3250 = 4
        for (window3250 in windows3250) {
            val r3250 = window3250.rect3250
            if (window3250.verticalScan3250) {
                var y3250 = r3250.top.roundToInt().coerceIn(0, roiH3250 - 1)
                val yEnd3250 = r3250.bottom.roundToInt().coerceIn(0, roiH3250 - 1)
                while (y3250 <= yEnd3250) {
                    candidateInLine3250(window3250, y3250)?.let { hits3250 += it }
                    y3250 += scanStep3250
                }
            } else {
                var x3250 = r3250.left.roundToInt().coerceIn(0, roiW3250 - 1)
                val xEnd3250 = r3250.right.roundToInt().coerceIn(0, roiW3250 - 1)
                while (x3250 <= xEnd3250) {
                    candidateInLine3250(window3250, x3250)?.let { hits3250 += it }
                    x3250 += scanStep3250
                }
            }
        }

        val accepted3250 = hits3250.filter { it.accepted3250 }
        val fit3250 = solveAgwsPose3250(filGuessLocal3250, accepted3250)
        val sectorSet3250 = accepted3250.map { it.sector3250 }.toSet()
        val nasalHits3250 = accepted3250.count { it.sector3250 == "NASAL" }
        val temporalHits3250 = accepted3250.count { it.sector3250 == "TEMPORAL" }
        val bottomHits3250 = accepted3250.count { it.sector3250 == "BOTTOM" }
        val topHits3250 = accepted3250.count { it.sector3250 == "TOP" }
        val hasLateral3250 = nasalHits3250 > 0 || temporalHits3250 > 0
        val hasVerticalSupport3250 = bottomHits3250 > 0 || topHits3250 > 0
        val structuralOk3250 =
            accepted3250.size >= 8 && sectorSet3250.size >= 2 && hasLateral3250 && hasVerticalSupport3250
        val fitValid3250 =
            structuralOk3250 && fit3250.medianDist3250 <= max(14f, roiShort3250 * 0.055f)
        val reason3250 = when {
            accepted3250.isEmpty() -> "no_common_hits_in_fil_windows"
            accepted3250.size < 8 -> "insufficient_accepted_hits"
            sectorSet3250.size < 2 -> "single_sector_support"
            !hasLateral3250 -> "missing_lateral_support"
            !hasVerticalSupport3250 -> "missing_top_bottom_support"
            !fitValid3250 -> "pose_residual_too_high"
            else -> "ok_agws_window_seed"
        }
        val placed3250 = applyPieceInHoleFit3250(
            pts3250 = filGuessLocal3250,
            dx3250 = fit3250.dx3250,
            dy3250 = fit3250.dy3250,
            rotDeg3250 = fit3250.rotDeg3250,
            scale3250 = 1f
        )
        val hasSeedReposition3250 =
            accepted3250.size >= 2 &&
                    hasLateral3250 &&
                    fit3250.dx3250.isFinite() &&
                    fit3250.dy3250.isFinite() &&
                    fit3250.rotDeg3250.isFinite()

        val seedRepositionReason3250 = when {
            accepted3250.isEmpty() -> "no_hits"
            !hasLateral3250 -> "no_lateral_x_support"
            !fit3250.dx3250.isFinite() || !fit3250.dy3250.isFinite() || !fit3250.rotDeg3250.isFinite() -> "invalid_seed_pose"
            else -> "lateral_x_seed_reposition"
        }
        val result3250 = AgwsSeedResult3250(
            filPlacedLocal3250 = placed3250,
            hits3250 = hits3250,
            candidateHits3250 = hits3250.size,
            acceptedHits3250 = accepted3250.size,
            nasalHits3250 = nasalHits3250,
            temporalHits3250 = temporalHits3250,
            bottomHits3250 = bottomHits3250,
            topHits3250 = topHits3250,
            insideMaskRejected3250 = hits3250.count { it.rejectReason3250 == "inside_anatomy_mask" },
            rejectedDistance3250 = hits3250.count { it.rejectReason3250 == "far_from_fil_guess" },
            rejectedContinuity3250 = hits3250.count { it.rejectReason3250 == "no_local_continuity" },
            rejectedTangent3250 = hits3250.count { it.rejectReason3250 == "tangent_mismatch" },
            medianDist3250 = fit3250.medianDist3250,
            p90Dist3250 = fit3250.p90Dist3250,
            dx3250 = fit3250.dx3250,
            dy3250 = fit3250.dy3250,
            rotDeg3250 = fit3250.rotDeg3250,
            hasSeedReposition3250 = hasSeedReposition3250,
            seedRepositionReason3250 = seedRepositionReason3250,
            fitValid3250 = fitValid3250,
            reason3250 = reason3250,
            windows3250 = windows3250
        )
        logAgwsSeed3250(eyeLabel3250, countNzU83250(commonU83250), result3250)
        dumpAgwsSeed3250(
            ctx3250 = ctx3250,
            name3250 = name3250,
            commonU83250 = commonU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            filGuessLocal3250 = filGuessLocal3250,
            filPlacedLocal3250 = placed3250,
            pupilLocal3250 = pupilLocal3250,
            midlineXLocal3250 = midlineXLocal3250,
            bridgeYLocal3250 = bridgeYLocal3250,
            anatomyHardU83250 = anatomyHardU83250,
            anatomySoftU83250 = anatomySoftU83250,
            anatomyPolysLocal3250 = anatomyPolysLocal3250,
            windows3250 = windows3250,
            hits3250 = hits3250,
            result3250 = result3250
        )
        return result3250
    }


    private fun classifyAgwsHit3250(
        sector3250: String,
        p3250: PointF,
        expected3250: PointF,
        verticalExpected3250: Boolean,
        inMask3250: Boolean,
        counts3250: Pair<Int, Int>,
        maxDist3250: Float
    ): AgwsHit3250 {
        val dist3250 = distPoints3250(p3250, expected3250)
        val horizontalCount3250 = counts3250.first
        val verticalCount3250 = counts3250.second
        val continuityOk3250 =
            if (verticalExpected3250) verticalCount3250 >= 1 else horizontalCount3250 >= 1
        val tangentOk3250 =
            if (verticalExpected3250) verticalCount3250 >= horizontalCount3250 else horizontalCount3250 >= verticalCount3250
        val reason3250 = when {
            inMask3250 -> "inside_anatomy_mask"
            dist3250 > maxDist3250 -> "far_from_fil_guess"
            !continuityOk3250 -> "no_local_continuity"
            !tangentOk3250 -> "tangent_mismatch"
            else -> "ok"
        }
        return AgwsHit3250(
            sector3250 = sector3250,
            point3250 = p3250,
            expected3250 = expected3250,
            accepted3250 = reason3250 == "ok",
            rejectReason3250 = reason3250
        )
    }

    private fun solveAgwsPose3250(
        filGuessLocal3250: List<PointF>,
        accepted3250: List<AgwsHit3250>
    ): AgwsPose3250 {
        if (filGuessLocal3250.isEmpty() || accepted3250.isEmpty()) {
            return AgwsPose3250(0f, 0f, 0f, Float.NaN, Float.NaN)
        }
        val box3250 =
            bboxOf3250(filGuessLocal3250) ?: return AgwsPose3250(0f, 0f, 0f, Float.NaN, Float.NaN)
        val center3250 = PointF(box3250.centerX(), box3250.centerY())
        var best3250: AgwsPose3250? = null
        var bestScore3250 = Float.POSITIVE_INFINITY
        var rot3250 = -3.0f
        while (rot3250 <= 3.001f) {
            val rotatedExpected3250 =
                accepted3250.map { rotatePoint3250(it.expected3250, center3250, rot3250) }
            val dx3250 =
                medianFloat3250(accepted3250.indices.map { i3250 -> accepted3250[i3250].point3250.x - rotatedExpected3250[i3250].x })
            val dy3250 =
                medianFloat3250(accepted3250.indices.map { i3250 -> accepted3250[i3250].point3250.y - rotatedExpected3250[i3250].y })
            val dists3250 = accepted3250.indices.map { i3250 ->
                distPoints3250(
                    accepted3250[i3250].point3250,
                    PointF(
                        rotatedExpected3250[i3250].x + dx3250,
                        rotatedExpected3250[i3250].y + dy3250
                    )
                )
            }
            val median3250 = percentileFloat3250(dists3250, 0.50f)
            val p903250 = percentileFloat3250(dists3250, 0.90f)
            val score3250 = median3250 + p903250 * 0.35f + abs(rot3250) * 0.35f
            if (score3250 < bestScore3250) {
                bestScore3250 = score3250
                best3250 = AgwsPose3250(dx3250, dy3250, rot3250, median3250, p903250)
            }
            rot3250 += 0.5f
        }
        return best3250 ?: AgwsPose3250(0f, 0f, 0f, Float.NaN, Float.NaN)
    }

    private fun rotatePoint3250(p3250: PointF, center3250: PointF, rotDeg3250: Float): PointF {
        val th3250 = toRadians(rotDeg3250.toDouble())
        val ct3250 = cos(th3250).toFloat()
        val st3250 = sin(th3250).toFloat()
        val x03250 = p3250.x - center3250.x
        val y03250 = p3250.y - center3250.y
        return PointF(
            center3250.x + x03250 * ct3250 - y03250 * st3250,
            center3250.y + x03250 * st3250 + y03250 * ct3250
        )
    }

    private fun clampRectToRoi3250(r3250: RectF, roiW3250: Int, roiH3250: Int): RectF {
        return RectF(
            r3250.left.coerceIn(0f, (roiW3250 - 1).toFloat()),
            r3250.top.coerceIn(0f, (roiH3250 - 1).toFloat()),
            r3250.right.coerceIn(0f, (roiW3250 - 1).toFloat()),
            r3250.bottom.coerceIn(0f, (roiH3250 - 1).toFloat())
        )
    }

    private fun logAgwsSeed3250(
        eyeLabel3250: String,
        inputNZ3250: Int,
        result3250: AgwsSeedResult3250
    ) {
        Log.d(
            TAG,
            "AGWS_SEED3250[$eyeLabel3250] " +
                    "inputNZ=$inputNZ3250 candidateHits=${result3250.candidateHits3250} acceptedHits=${result3250.acceptedHits3250} " +
                    "nasalHits=${result3250.nasalHits3250} temporalHits=${result3250.temporalHits3250} " +
                    "bottomHits=${result3250.bottomHits3250} topHits=${result3250.topHits3250} " +
                    "insideMaskRejected=${result3250.insideMaskRejected3250} rejectedDistance=${result3250.rejectedDistance3250} " +
                    "rejectedContinuity=${result3250.rejectedContinuity3250} rejectedTangent=${result3250.rejectedTangent3250} " +
                    "medianDist=${fmt13250(result3250.medianDist3250)} p90Dist=${fmt13250(result3250.p90Dist3250)} " +
                    "dx=${fmt13250(result3250.dx3250)} dy=${fmt13250(result3250.dy3250)} rot=${
                        fmt13250(
                            result3250.rotDeg3250
                        )
                    } " +
                    "scale=1.000 reason=${result3250.reason3250}"
        )
    }

    private fun dumpAgwsSeed3250(
        ctx3250: Context,
        name3250: String,
        commonU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        filGuessLocal3250: List<PointF>,
        filPlacedLocal3250: List<PointF>,
        pupilLocal3250: PointF,
        midlineXLocal3250: Float,
        bridgeYLocal3250: Float,
        anatomyHardU83250: ByteArray?,
        anatomySoftU83250: ByteArray?,
        anatomyPolysLocal3250: List<List<PointF>>,
        windows3250: List<AgwsWindow3250>,
        hits3250: List<AgwsHit3250>,
        result3250: AgwsSeedResult3250
    ) {
        if (!DEBUG_AGWS_SEED_DUMP_3250) return
        val bmp3250 = bitmapFromBinaryInput3250(commonU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        val pMask3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 180, 80, 255)
            style = Paint.Style.FILL
        }
        val pMaskLine3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 190, 90, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        drawSparseMask3250(c3250, anatomyHardU83250, roiW3250, roiH3250, pMask3250)
        drawSparseMask3250(c3250, anatomySoftU83250, roiW3250, roiH3250, pMask3250)
        anatomyPolysLocal3250.forEach { drawPolylineLocal3250(c3250, it, pMaskLine3250) }

        val pWindow3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        windows3250.forEach { c3250.drawRect(it.rect3250, pWindow3250) }

        val pGuess3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 140, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pPlaced3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 230, 0)
            style = Paint.Style.STROKE
            strokeWidth = 3.0f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        drawPolylineLocal3250(c3250, filGuessLocal3250, pGuess3250)
        drawPolylineLocal3250(c3250, filPlacedLocal3250, pPlaced3250)

        val pAccepted3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 255, 90)
            style = Paint.Style.FILL
        }
        val pRejected3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 45, 45)
            style = Paint.Style.FILL
        }
        hits3250.forEach { hit3250 ->
            c3250.drawCircle(
                hit3250.point3250.x,
                hit3250.point3250.y,
                if (hit3250.accepted3250) 2.8f else 2.2f,
                if (hit3250.accepted3250) pAccepted3250 else pRejected3250
            )
        }

        val pPupil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.CYAN
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
        c3250.drawCircle(pupilLocal3250.x, pupilLocal3250.y, 5f, pPupil3250)
        val pRef3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
        }
        c3250.drawLine(midlineXLocal3250, 0f, midlineXLocal3250, roiH3250.toFloat(), pRef3250)
        c3250.drawLine(0f, bridgeYLocal3250, roiW3250.toFloat(), bridgeYLocal3250, pRef3250)

        val pTextShadow3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
            textSize = 14f
        }
        val pText3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            textSize = 14f
        }
        val text3250 =
            "AGWS ${name3250.takeLast(2)} acc=${result3250.acceptedHits3250}/${result3250.candidateHits3250} " +
                    "N=${result3250.nasalHits3250} T=${result3250.temporalHits3250} B=${result3250.bottomHits3250} Top=${result3250.topHits3250} " +
                    "dx=${fmt13250(result3250.dx3250)} dy=${fmt13250(result3250.dy3250)} rot=${
                        fmt13250(
                            result3250.rotDeg3250
                        )
                    } " +
                    "valid=${result3250.fitValid3250} ${result3250.reason3250}"
        c3250.drawText(text3250, 7f, 18f, pTextShadow3250)
        c3250.drawText(text3250, 6f, 17f, pText3250)

        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
            context = ctx3250,
            bitmap = bmp3250,
            name = name3250
        )
    }

    private fun drawSparseMask3250(
        canvas3250: Canvas,
        maskU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int,
        paint3250: Paint
    ) {
        val mask3250 = maskU83250 ?: return
        if (mask3250.size < roiW3250 * roiH3250) return
        for (y3250 in 0 until roiH3250 step 2) {
            for (x3250 in 0 until roiW3250 step 2) {
                val idx3250 = y3250 * roiW3250 + x3250
                if ((mask3250[idx3250].toInt() and 0xFF) != 0) {
                    canvas3250.drawPoint(x3250.toFloat(), y3250.toFloat(), paint3250)
                }
            }
        }
    }
    private fun bboxOf3250(pts3250: List<PointF>): RectF? {
        if (pts3250.isEmpty()) return null
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in pts3250) {
            minX = min(minX, p.x); minY = min(minY, p.y)
            maxX = max(maxX, p.x); maxY = max(maxY, p.y)
        }
        return RectF(minX, minY, maxX, maxY)
    }
    private fun countNzU83250(src3250: ByteArray?): Int {
        if (src3250 == null) return 0

        var n3250 = 0

        for (b3250 in src3250) {
            if ((b3250.toInt() and 0xFF) != 0) {
                n3250++
            }
        }

        return n3250
    }
    private fun distPoints3250(a3250: PointF, b3250: PointF): Float {
        val dx3250 = a3250.x - b3250.x
        val dy3250 = a3250.y - b3250.y
        return sqrt(dx3250 * dx3250 + dy3250 * dy3250)
    }
    private fun medianFloat3250(values3250: List<Float>): Float {
        if (values3250.isEmpty()) return 999f
        val sorted3250 = values3250.sorted()
        return sorted3250[sorted3250.size / 2]
    }
    private fun percentileFloat3250(values3250: List<Float>, pct3250: Float): Float {
        if (values3250.isEmpty()) return 999f
        val sorted3250 = values3250.sorted()
        val idx3250 = ((sorted3250.size - 1) * pct3250.coerceIn(0f, 1f)).roundToInt().coerceIn(0, sorted3250.lastIndex)
        return sorted3250[idx3250]
    }
    private fun bitmapFromBinaryInput3250(edgeU83250: ByteArray, roiW3250: Int, roiH3250: Int): Bitmap {
        val bmp3250 = createBitmap(roiW3250, roiH3250)
        val px3250 = IntArray(roiW3250 * roiH3250)
        for (i3250 in px3250.indices) {
            val on3250 = (edgeU83250[i3250].toInt() and 0xFF) != 0
            px3250[i3250] = if (on3250) Color.rgb(58, 58, 58) else Color.BLACK
        }
        bmp3250.setPixels(px3250, 0, roiW3250, 0, 0, roiW3250, roiH3250)
        return bmp3250
    }
    private fun drawPolylineLocal3250(canvas3250: Canvas, pts3250: List<PointF>, p3250: Paint) {
        if (pts3250.size < 2) return
        for (i in 1 until pts3250.size) {
            val a = pts3250[i - 1]
            val b = pts3250[i]
            canvas3250.drawLine(a.x, a.y, b.x, b.y, p3250)
        }
    }
    private fun applyPieceInHoleFit3250(
        pts3250: List<PointF>,
        dx3250: Float,
        dy3250: Float,
        rotDeg3250: Float,
        @Suppress("SameParameterValue") scale3250: Float
    ): List<PointF> {
        if (pts3250.isEmpty()) return emptyList()

        val box3250 = DnpFacePipeline3250.bboxOf3250(pts3250) ?: return pts3250

        val cx3250 = box3250.centerX()
        val cy3250 = box3250.centerY()

        val th3250 = toRadians(rotDeg3250.toDouble())
        val ct3250 = cos(th3250).toFloat()
        val st3250 = sin(th3250).toFloat()

        return pts3250.map { p3250 ->
            val x03250 = (p3250.x - cx3250) * scale3250
            val y03250 = (p3250.y - cy3250) * scale3250

            PointF(
                cx3250 + x03250 * ct3250 - y03250 * st3250 + dx3250,
                cy3250 + x03250 * st3250 + y03250 * ct3250 + dy3250
            )
        }
    }

    private fun fmt13250(v3250: Float): String = String.format(Locale.US, "%.1f", v3250)
}


