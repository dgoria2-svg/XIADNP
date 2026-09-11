package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

object FilReconstruction3250 {

    private const val EXPECTED_N_3250 = 800
    private const val FIELD_WEIGHT_3250 = 1_000.0

    data class Result3250(
        val ok: Boolean,
        val rawPolarOrigin: PointF,
        val bboxCenterMm: PointF,
        val ptsMm: List<PointF>,
        val hboxFromPts: Double,
        val vboxFromPts: Double,
        val circFromPts: Double,
        val phaseSteps: Int,
        val direction: Int,
        val hboxFilMm: Double?,
        val vboxFilMm: Double?,
        val circFilMm: Double?,
        val hboxRelErr: Double,
        val vboxRelErr: Double,
        val circRelErr: Double,
        val usesExplicitAngles: Boolean,
        val reason: String
    )

    data class OmaTrace3250(
        val radiiHundredths: IntArray,
        val angleHundredths: IntArray,
        val hboxMm: Double,
        val vboxMm: Double,
        val circMm: Double,
        val fedMm: Double
    )

    fun reconstructFromText3250(text: String, expectedN: Int = EXPECTED_N_3250): Result3250 {
        val parsed = FilParser3250.parseFromText(text, expectedN)
        return reconstruct3250(
            radiiMm = parsed.radiiMm,
            angleHundredths = parsed.angleHundredths,
            hboxMm = parsed.hboxMm,
            vboxMm = parsed.vboxMm,
            circMm = parsed.circMm
        )
    }

    fun reconstructHundredths3250(
        radiiHundredths: IntArray,
        hboxMm: Double? = null,
        vboxMm: Double? = null,
        circMm: Double? = null
    ): Result3250 {
        val radiiMm = DoubleArray(radiiHundredths.size) { i ->
            radiiHundredths[i].coerceAtLeast(0).toDouble() / 100.0
        }
        return reconstruct3250(radiiMm, null, hboxMm, vboxMm, circMm)
    }

    fun reconstruct3250(
        radiiMm: DoubleArray,
        angleHundredths: IntArray? = null,
        hboxMm: Double? = null,
        vboxMm: Double? = null,
        circMm: Double? = null
    ): Result3250 {
        if (radiiMm.isEmpty()) return empty3250("empty_radii", hboxMm, vboxMm, circMm)

        val explicitAngles = angleHundredths?.takeIf { it.size >= radiiMm.size }?.copyOf(radiiMm.size)
        if (explicitAngles != null) {
            val pts = buildPolarPtsFromAngles3250(radiiMm, explicitAngles)
            return buildResultFromCandidate3250(
                Candidate3250(0, 1, pts, computeGeo3250(pts), 0.0),
                hboxMm,
                vboxMm,
                circMm,
                explicitAngles = true
            )
        }

        val n = radiiMm.size
        val hasContract = validField3250(hboxMm) || validField3250(vboxMm) || validField3250(circMm)
        val phaseCount = if (hasContract) n else 1
        var best: Candidate3250? = null

        for (direction in intArrayOf(1, -1)) {
            for (phase in 0 until phaseCount) {
                val pts = buildPolarPts3250(radiiMm, phase, direction)
                val geo = computeGeo3250(pts)
                val score =
                    fieldScore3250(geo.hbox, hboxMm) +
                            fieldScore3250(geo.vbox, vboxMm) +
                            fieldScore3250(geo.circ, circMm) +
                            phasePenalty3250(phase, n) +
                            directionPenalty3250(direction)
                if (best == null || score < best.score) {
                    best = Candidate3250(phase, direction, pts, geo, score)
                }
            }
        }

        return buildResultFromCandidate3250(
            best ?: return empty3250("no_candidate", hboxMm, vboxMm, circMm),
            hboxMm,
            vboxMm,
            circMm,
            explicitAngles = false
        )
    }

    fun omaTraceFromPts3250(ptsMm: List<PointF>, rotationDeg: Double = 0.0): OmaTrace3250 {
        if (ptsMm.isEmpty()) return OmaTrace3250(IntArray(0), IntArray(0), 0.0, 0.0, 0.0, 0.0)

        val rot = Math.toRadians(rotationDeg)
        val cosR = cos(rot)
        val sinR = sin(rot)
        val ordered = ptsMm.map { p ->
            val x = p.x.toDouble()
            val y = p.y.toDouble()
            PointF(
                (x * cosR - y * sinR).toFloat(),
                (x * sinR + y * cosR).toFloat()
            )
        }.sortedBy { angleHundredths3250(it) }

        val geo = computeGeo3250(ordered)
        val radii = IntArray(ordered.size)
        val angles = IntArray(ordered.size)
        var fed = 0.0

        for (i in ordered.indices) {
            val p = ordered[i]
            val rMm = hypot(p.x.toDouble(), p.y.toDouble())
            radii[i] = (rMm * 100.0).roundToInt().coerceAtLeast(0)
            angles[i] = angleHundredths3250(p)
            fed = maxOf(fed, 2.0 * rMm)
        }

        return OmaTrace3250(radii, angles, geo.hbox, geo.vbox, geo.circ, fed)
    }

    fun referenceDiameterLineMm3250(ptsMm: List<PointF>): Pair<PointF, PointF>? {
        if (ptsMm.size < 2) return null
        val trace = omaTraceFromPts3250(ptsMm)
        if (trace.radiiHundredths.isEmpty()) return null
        val i0 = trace.angleHundredths.indices.minByOrNull { angularDistance3250(trace.angleHundredths[it], 0) } ?: return null
        val i180 = trace.angleHundredths.indices.minByOrNull { angularDistance3250(trace.angleHundredths[it], 18_000) } ?: return null
        val a = pointFromPolar3250(trace.radiiHundredths[i0], trace.angleHundredths[i0])
        val b = pointFromPolar3250(trace.radiiHundredths[i180], trace.angleHundredths[i180])
        return a to b
    }

    private fun buildResultFromCandidate3250(
        c: Candidate3250,
        hboxMm: Double?,
        vboxMm: Double?,
        circMm: Double?,
        explicitAngles: Boolean
    ): Result3250 {
        val centeredPts = c.pts.map { p ->
            PointF((p.x - c.geo.centerX).toFloat(), (p.y - c.geo.centerY).toFloat())
        }
        val centeredGeo = computeGeo3250(centeredPts)
        val hErr = relErr3250(centeredGeo.hbox, hboxMm)
        val vErr = relErr3250(centeredGeo.vbox, vboxMm)
        val cErr = relErr3250(centeredGeo.circ, circMm)
        val maxErr = listOf(hErr, vErr, cErr).filter { it.isFinite() }.maxOrNull() ?: 0.0
        val ok = centeredPts.size >= 32 && centeredGeo.hbox > 0.0 && centeredGeo.vbox > 0.0 && maxErr <= 0.03

        return Result3250(
            ok = ok,
            rawPolarOrigin = PointF((-c.geo.centerX).toFloat(), (-c.geo.centerY).toFloat()),
            bboxCenterMm = PointF(0f, 0f),
            ptsMm = centeredPts,
            hboxFromPts = centeredGeo.hbox,
            vboxFromPts = centeredGeo.vbox,
            circFromPts = centeredGeo.circ,
            phaseSteps = c.phaseSteps,
            direction = c.direction,
            hboxFilMm = hboxMm,
            vboxFilMm = vboxMm,
            circFilMm = circMm,
            hboxRelErr = hErr,
            vboxRelErr = vErr,
            circRelErr = cErr,
            usesExplicitAngles = explicitAngles,
            reason = "phase=${c.phaseSteps};direction=${c.direction};" +
                    "angles=${if (explicitAngles) "explicit" else "derived_phase_direction"};" +
                    "hboxFromPts=%.3f;vboxFromPts=%.3f;circFromPts=%.3f;".format(
                        centeredGeo.hbox,
                        centeredGeo.vbox,
                        centeredGeo.circ
                    ) +
                    "rawPolarOriginInGeomCenter=(%.3f,%.3f);".format(-c.geo.centerX, -c.geo.centerY) +
                    "hboxErr=%.5f;vboxErr=%.5f;circErr=%.5f;ok=$ok".format(hErr, vErr, cErr)
        )
    }

    private data class Candidate3250(
        val phaseSteps: Int,
        val direction: Int,
        val pts: List<PointF>,
        val geo: Geo3250,
        val score: Double
    )

    private data class Geo3250(
        val hbox: Double,
        val vbox: Double,
        val circ: Double,
        val centerX: Double,
        val centerY: Double
    )

    private fun buildPolarPts3250(radiiMm: DoubleArray, phaseSteps: Int, direction: Int): List<PointF> {
        val n = radiiMm.size
        val dTheta = 2.0 * PI / n.toDouble()
        return List(n) { i ->
            val srcIdx = if (direction >= 0) (i + phaseSteps) % n else (phaseSteps - i).floorMod3250(n)
            val r = radiiMm[srcIdx].takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            val theta = dTheta * i.toDouble()
            PointF((r * cos(theta)).toFloat(), (r * sin(theta)).toFloat())
        }
    }

    private fun buildPolarPtsFromAngles3250(radiiMm: DoubleArray, angleHundredths: IntArray): List<PointF> {
        return List(radiiMm.size) { i ->
            val r = radiiMm[i].takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            val theta = Math.toRadians(angleHundredths[i].toDouble() / 100.0)
            PointF((r * cos(theta)).toFloat(), (r * sin(theta)).toFloat())
        }
    }

    private fun computeGeo3250(pts: List<PointF>): Geo3250 {
        if (pts.isEmpty()) return Geo3250(0.0, 0.0, 0.0, 0.0, 0.0)

        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY
        var circ = 0.0

        for (i in pts.indices) {
            val p = pts[i]
            val x = p.x.toDouble()
            val y = p.y.toDouble()
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
            val q = pts[(i + 1) % pts.size]
            circ += hypot((q.x - p.x).toDouble(), (q.y - p.y).toDouble())
        }

        return Geo3250(maxX - minX, maxY - minY, circ, (minX + maxX) * 0.5, (minY + maxY) * 0.5)
    }

    private fun fieldScore3250(observed: Double, expected: Double?): Double {
        if (!validField3250(expected)) return 0.0
        return relErr3250(observed, expected) * FIELD_WEIGHT_3250
    }

    private fun relErr3250(observed: Double, expected: Double?): Double {
        if (!validField3250(expected) || !observed.isFinite()) return Double.NaN
        return abs(observed - expected!!) / expected.coerceAtLeast(1e-6)
    }

    private fun validField3250(v: Double?): Boolean = v != null && v.isFinite() && v > 0.0

    private fun phasePenalty3250(phaseSteps: Int, n: Int): Double {
        if (n <= 0) return 0.0
        return minOf(phaseSteps, n - phaseSteps).toDouble() * 1e-6
    }

    private fun directionPenalty3250(direction: Int): Double = if (direction >= 0) 0.0 else 1e-7

    private fun angleHundredths3250(p: PointF): Int {
        var deg = Math.toDegrees(atan2(p.y.toDouble(), p.x.toDouble()))
        if (deg < 0.0) deg += 360.0
        val hundredths = (deg * 100.0).roundToInt()
        return if (hundredths >= 36_000) 0 else hundredths.coerceIn(0, 35_999)
    }

    private fun angularDistance3250(a: Int, b: Int): Int {
        val d = abs(a - b)
        return minOf(d, 36_000 - d)
    }

    private fun pointFromPolar3250(radiusHundredths: Int, angleHundredths: Int): PointF {
        val r = radiusHundredths.toDouble() / 100.0
        val theta = Math.toRadians(angleHundredths.toDouble() / 100.0)
        return PointF((r * cos(theta)).toFloat(), (r * sin(theta)).toFloat())
    }

    private fun empty3250(reason: String, hboxMm: Double?, vboxMm: Double?, circMm: Double?): Result3250 =
        Result3250(
            ok = false,
            rawPolarOrigin = PointF(0f, 0f),
            bboxCenterMm = PointF(0f, 0f),
            ptsMm = emptyList(),
            hboxFromPts = 0.0,
            vboxFromPts = 0.0,
            circFromPts = 0.0,
            phaseSteps = 0,
            direction = 1,
            hboxFilMm = hboxMm,
            vboxFilMm = vboxMm,
            circFilMm = circMm,
            hboxRelErr = Double.NaN,
            vboxRelErr = Double.NaN,
            circRelErr = Double.NaN,
            usesExplicitAngles = false,
            reason = reason
        )

    private fun Int.floorMod3250(mod: Int): Int = ((this % mod) + mod) % mod
}
