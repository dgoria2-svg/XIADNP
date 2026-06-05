package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import android.util.Log
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal enum class PupilLineXGateMode3250 {
    EXACT_PAIR,
    BRACKETED_PAIR,
    SINGLE_SIDE_PROJECTED,
    NONE
}

internal data class PupilLineXGateResult3250(
    val mode3250: PupilLineXGateMode3250,
    val acceptedForArcSearch3250: Boolean,
    val reason3250: String,

    val pupilX3250: Float,
    val pupilY3250: Float,

    val seedX3250: Float,
    val seedY3250: Float,

    val filNasalX3250: Float?,
    val filTemporalX3250: Float?,
    val filWidthPx3250: Float?,

    val observedNasalX3250: Float?,
    val observedTemporalX3250: Float?,
    val expectedNasalX3250: Float?,
    val expectedTemporalX3250: Float?,

    val observedWidthPx3250: Float?,
    val widthErrPx3250: Float?,

    val searchLeftX3250: Float?,
    val searchRightX3250: Float?
)
internal object PupilLineXGate3250 {

    private const val TAG = "DnpFacePipeline3250"

    fun build3250(
        eyeLabel3250: String,
        edgeU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        expectedFilWidthPx3250: Float,
        pupilLocal3250: PointF,
        midlineXLocal3250: Float,
        anatomyHardU83250: ByteArray?,
        anatomySoftU83250: ByteArray?
    ): PupilLineXGateResult3250 {

        val n3250 = roiW3250 * roiH3250
        val roiCenterX3250 = roiW3250 * 0.5f
        val roiCenterY3250 = roiH3250 * 0.5f

        val seedK3250 = 0.50f

        val seedX3250 =
            roiCenterX3250 + (pupilLocal3250.x - roiCenterX3250) * seedK3250

        val seedY3250 =
            roiCenterY3250 + (pupilLocal3250.y - roiCenterY3250) * seedK3250

        val y3250 = pupilLocal3250.y
            .roundToInt()
            .coerceIn(0, roiH3250 - 1)
        if (
            roiW3250 <= 0 ||
            roiH3250 <= 0 ||
            edgeU83250.size < n3250 ||
            !expectedFilWidthPx3250.isFinite() ||
            expectedFilWidthPx3250 < 20f ||
            !pupilLocal3250.x.isFinite() ||
            !pupilLocal3250.y.isFinite()
        ) {
            return resultNone3250(
                reason3250 = "invalid_input",
                pupilLocal3250 = pupilLocal3250,
                seedX3250 = seedX3250,
                seedY3250 = seedY3250
            )
        }

        fun masked3250(x3250: Int, yLocal3250: Int): Boolean {
            if (x3250 !in 0 until roiW3250 || yLocal3250 !in 0 until roiH3250) return true
            val idx3250 = yLocal3250 * roiW3250 + x3250
            val hard3250 = anatomyHardU83250?.let {
                idx3250 in it.indices && (it[idx3250].toInt() and 0xFF) != 0
            } == true
            val soft3250 = anatomySoftU83250?.let {
                idx3250 in it.indices && (it[idx3250].toInt() and 0xFF) != 0
            } == true
            return hard3250 || soft3250
        }

        fun edge3250(x3250: Int, yLocal3250: Int): Boolean {
            if (x3250 !in 0 until roiW3250 || yLocal3250 !in 0 until roiH3250) return false
            if (masked3250(x3250, yLocal3250)) return false
            val idx3250 = yLocal3250 * roiW3250 + x3250
            return (edgeU83250[idx3250].toInt() and 0xFF) != 0
        }

        val isNasalRight3250 = when (eyeLabel3250.uppercase()) {
            "OD" -> true
            "OI" -> false
            else -> pupilLocal3250.x < midlineXLocal3250
        }

        val filNasalX3250 =
            if (isNasalRight3250) seedX3250 + expectedFilWidthPx3250 * 0.5f
            else seedX3250 - expectedFilWidthPx3250 * 0.5f

        val filTemporalX3250 =
            if (isNasalRight3250) seedX3250 - expectedFilWidthPx3250 * 0.5f
            else seedX3250 + expectedFilWidthPx3250 * 0.5f

        if (!expectedFilWidthPx3250.isFinite() || expectedFilWidthPx3250 < 20f) {
            return resultNone3250(
                reason3250 = "bad_fil_width_at_pupil_y",
                pupilLocal3250 = pupilLocal3250,
                filNasalX3250 = filNasalX3250,
                filTemporalX3250 = filTemporalX3250,
                seedX3250 = seedX3250,
                seedY3250 = seedY3250,
                filWidthPx3250 = expectedFilWidthPx3250
            )
        }

        val bandHalfY3250 = 2
        val xs3250 = mutableListOf<Int>()

        for (yy3250 in (y3250 - bandHalfY3250)..(y3250 + bandHalfY3250)) {
            if (yy3250 !in 0 until roiH3250) continue
            for (x3250 in 0 until roiW3250) {
                if (edge3250(x3250, yy3250)) xs3250 += x3250
            }
        }

        val clusteredXs3250 = clusterXs3250(xs3250)
        if (clusteredXs3250.isEmpty()) {
            return resultNone3250(
                reason3250 = "no_edge_candidates_on_pupil_line",
                pupilLocal3250 = pupilLocal3250,
                filNasalX3250 = filNasalX3250,
                filTemporalX3250 = filTemporalX3250,
                seedX3250 = seedX3250,
                seedY3250 = seedY3250,
                filWidthPx3250 = expectedFilWidthPx3250
            )
        }

        val nasalCandidates3250: List<Float>
        val temporalCandidates3250: List<Float>

        if (isNasalRight3250) {
            nasalCandidates3250 = clusteredXs3250.filter { it > pupilLocal3250.x }
            temporalCandidates3250 = clusteredXs3250.filter { it < pupilLocal3250.x }
        } else {
            nasalCandidates3250 = clusteredXs3250.filter { it < pupilLocal3250.x }
            temporalCandidates3250 = clusteredXs3250.filter { it > pupilLocal3250.x }
        }

        val exact3250 = findExactPair3250(
            eyeLabel3250 = eyeLabel3250,
            nasalCandidates3250 = nasalCandidates3250,
            temporalCandidates3250 = temporalCandidates3250,
            filWidthPx3250 = expectedFilWidthPx3250

        )

        if (exact3250 != null) {
            val obsWidth3250 = abs(exact3250.first - exact3250.second)
            val err3250 = abs(obsWidth3250 - expectedFilWidthPx3250)
            val out3250 = PupilLineXGateResult3250(
                mode3250 = PupilLineXGateMode3250.EXACT_PAIR,
                acceptedForArcSearch3250 = true,
                reason3250 = "exact_width_pair",
                pupilX3250 = pupilLocal3250.x,
                pupilY3250 = pupilLocal3250.y,
                seedX3250 = seedX3250,
                seedY3250 = seedY3250,
                filNasalX3250 = filNasalX3250,
                filTemporalX3250 = filTemporalX3250,
                filWidthPx3250 = expectedFilWidthPx3250,
                observedNasalX3250 = exact3250.first,
                observedTemporalX3250 = exact3250.second,
                expectedNasalX3250 = exact3250.first,
                expectedTemporalX3250 = exact3250.second,
                observedWidthPx3250 = obsWidth3250,
                widthErrPx3250 = err3250,
                searchLeftX3250 = min(exact3250.first, exact3250.second),
                searchRightX3250 = max(exact3250.first, exact3250.second)
            )

            log3250(eyeLabel3250, out3250, nasalCandidates3250, temporalCandidates3250)
            return out3250
        }

        val bracket3250 = findBracketedPair3250(
            isNasalRight3250 = isNasalRight3250,
            nasalCandidates3250 = nasalCandidates3250,
            temporalCandidates3250 = temporalCandidates3250,
            filWidthPx3250 = expectedFilWidthPx3250
        )

        if (bracket3250 != null) {
            val out3250 = PupilLineXGateResult3250(
                mode3250 = PupilLineXGateMode3250.BRACKETED_PAIR,
                acceptedForArcSearch3250 = true,
                reason3250 = "width_bracketed_between_candidates",
                pupilX3250 = pupilLocal3250.x,
                pupilY3250 = pupilLocal3250.y,
                seedX3250 = seedX3250,
                seedY3250 = seedY3250,
                filNasalX3250 = filNasalX3250,
                filTemporalX3250 = filTemporalX3250,
                filWidthPx3250 = expectedFilWidthPx3250,
                observedNasalX3250 = bracket3250.observedNasalX3250,
                observedTemporalX3250 = bracket3250.observedTemporalX3250,
                expectedNasalX3250 = bracket3250.expectedNasalX3250,
                expectedTemporalX3250 = bracket3250.expectedTemporalX3250,
                observedWidthPx3250 = bracket3250.observedWidthPx3250,
                widthErrPx3250 = bracket3250.widthErrPx3250,
                searchLeftX3250 = bracket3250.searchLeftX3250,
                searchRightX3250 = bracket3250.searchRightX3250
            )
            log3250(eyeLabel3250, out3250, nasalCandidates3250, temporalCandidates3250)
            return out3250
        }

        val singleNasal3250 = findSingleNasalProjected3250(
            isNasalRight3250 = isNasalRight3250,
            nasalCandidates3250 = nasalCandidates3250,
            filNasalX3250 = filNasalX3250,
            filWidthPx3250 = expectedFilWidthPx3250
        )
        if (singleNasal3250 != null) {
            val out3250 = PupilLineXGateResult3250(
                mode3250 = PupilLineXGateMode3250.SINGLE_SIDE_PROJECTED,
                acceptedForArcSearch3250 = true,
                reason3250 = "single_nasal_projected_temporal",
                pupilX3250 = pupilLocal3250.x,
                pupilY3250 = pupilLocal3250.y,
                seedX3250 = seedX3250,
                seedY3250 = seedY3250,
                filNasalX3250 = filNasalX3250,
                filTemporalX3250 = filTemporalX3250,
                filWidthPx3250 = expectedFilWidthPx3250,
                observedNasalX3250 = singleNasal3250.observedNasalX3250,
                observedTemporalX3250 = null,
                expectedNasalX3250 = singleNasal3250.expectedNasalX3250,
                expectedTemporalX3250 = singleNasal3250.expectedTemporalX3250,
                observedWidthPx3250 = null,
                widthErrPx3250 = null,
                searchLeftX3250 = singleNasal3250.searchLeftX3250,
                searchRightX3250 = singleNasal3250.searchRightX3250
            )
            log3250(eyeLabel3250, out3250, nasalCandidates3250, temporalCandidates3250)
            return out3250
        }

        val out3250 = resultNone3250(
            reason3250 = "no_exact_or_bracketed_width_pair",
            pupilLocal3250 = pupilLocal3250,
            filNasalX3250 = filNasalX3250,
            filTemporalX3250 = filTemporalX3250,
            seedX3250 = seedX3250,
            seedY3250 = seedY3250,
            filWidthPx3250 = expectedFilWidthPx3250
        )
        log3250(eyeLabel3250, out3250, nasalCandidates3250, temporalCandidates3250)
        return out3250
    }

    private fun clusterXs3250(xs3250: List<Int>): List<Float> {
        if (xs3250.isEmpty()) return emptyList()

        val sorted3250 = xs3250.sorted()
        val clusters3250 = ArrayList<MutableList<Int>>()
        var current3250 = mutableListOf(sorted3250.first())

        for (i3250 in 1 until sorted3250.size) {
            val x3250 = sorted3250[i3250]
            val prev3250 = sorted3250[i3250 - 1]

            if (x3250 - prev3250 <= 3) {
                current3250 += x3250
            } else {
                clusters3250 += current3250
                current3250 = mutableListOf(x3250)
            }
        }

        clusters3250 += current3250

        return clusters3250
            .filter { it.isNotEmpty() }
            .map { cluster3250 -> cluster3250.average().toFloat() }
    }

    private fun findExactPair3250(
        eyeLabel3250: String,
        nasalCandidates3250: List<Float>,

        temporalCandidates3250: List<Float>,
        filWidthPx3250: Float
    ): Pair<Float, Float>? {


        val tolerance3250 = max(8f, filWidthPx3250 * 0.055f)

        var best3250: Pair<Float, Float>? = null
        var bestErr3250 = Float.POSITIVE_INFINITY
        var tested3250 = 0

        for ((ni3250, n3250) in nasalCandidates3250.withIndex()) {
            for ((ti3250, t3250) in temporalCandidates3250.withIndex()) {
                val w3250 = abs(n3250 - t3250)
                val err3250 = abs(w3250 - filWidthPx3250)
                val ok3250 = err3250 <= tolerance3250
                tested3250++

                Log.d(
                    TAG,
                    "XPAIR_TRY3250[$eyeLabel3250] " +
                            "pair=N${ni3250}-T${ti3250} " +
                            "nX=${f13250(n3250)} tX=${f13250(t3250)} " +
                            "w=${f13250(w3250)} filW=${f13250(filWidthPx3250)} " +
                            "err=${f13250(err3250)} tol=${f13250(tolerance3250)} ok=$ok3250"
                )

                if (ok3250 && err3250 < bestErr3250) {
                    bestErr3250 = err3250
                    best3250 = n3250 to t3250
                }
            }
        }

        Log.d(
            TAG,
            "XPAIR_SELECTED3250[$eyeLabel3250] " +
                    "tested=$tested3250 selected=${best3250 != null} " +
                    "nX=${f13250(best3250?.first)} tX=${f13250(best3250?.second)} " +
                    "w=${f13250(best3250?.let { abs(it.first - it.second) })} " +
                    "filW=${f13250(filWidthPx3250)} err=${f13250(bestErr3250)}"
        )

        return best3250
    }
    private data class Bracket3250(
        val observedNasalX3250: Float?,
        val observedTemporalX3250: Float?,
        val expectedNasalX3250: Float?,
        val expectedTemporalX3250: Float?,
        val observedWidthPx3250: Float?,
        val widthErrPx3250: Float?,
        val searchLeftX3250: Float?,
        val searchRightX3250: Float?
    )

    private fun findBracketedPair3250(
        isNasalRight3250: Boolean,
        nasalCandidates3250: List<Float>,
        temporalCandidates3250: List<Float>,
        filWidthPx3250: Float
    ): Bracket3250? {
        if (nasalCandidates3250.isEmpty() || temporalCandidates3250.size < 2) return null

        for (n3250 in nasalCandidates3250) {
            val sortedTemporal3250 = if (isNasalRight3250) {
                temporalCandidates3250.sortedDescending()
            } else {
                temporalCandidates3250.sorted()
            }

            for (i3250 in 0 until sortedTemporal3250.lastIndex) {
                val a3250 = sortedTemporal3250[i3250]
                val b3250 = sortedTemporal3250[i3250 + 1]

                val wa3250 = abs(n3250 - a3250)
                val wb3250 = abs(n3250 - b3250)

                val lo3250 = min(wa3250, wb3250)
                val hi3250 = max(wa3250, wb3250)

                if (filWidthPx3250 in lo3250..hi3250) {
                    val expectedTemporal3250 =
                        if (isNasalRight3250) n3250 - filWidthPx3250 else n3250 + filWidthPx3250

                    return Bracket3250(
                        observedNasalX3250 = n3250,
                        observedTemporalX3250 = null,
                        expectedNasalX3250 = n3250,
                        expectedTemporalX3250 = expectedTemporal3250,
                        observedWidthPx3250 = null,
                        widthErrPx3250 = null,
                        searchLeftX3250 = min(n3250, expectedTemporal3250),
                        searchRightX3250 = max(n3250, expectedTemporal3250)
                    )
                }
            }
        }

        return null
    }

    private fun findSingleNasalProjected3250(
        isNasalRight3250: Boolean,
        nasalCandidates3250: List<Float>,
        filNasalX3250: Float,
        filWidthPx3250: Float
    ): Bracket3250? {
        if (nasalCandidates3250.isEmpty() || !filNasalX3250.isFinite() || !filWidthPx3250.isFinite()) {
            return null
        }

        val tolerance3250 = max(12f, filWidthPx3250 * 0.16f)
        var bestNasal3250 = Float.NaN
        var bestErr3250 = Float.POSITIVE_INFINITY

        for (n3250 in nasalCandidates3250) {
            val err3250 = abs(n3250 - filNasalX3250)
            if (err3250 < bestErr3250) {
                bestErr3250 = err3250
                bestNasal3250 = n3250
            }
        }

        if (!bestNasal3250.isFinite() || bestErr3250 > tolerance3250) return null

        val expectedTemporal3250 =
            if (isNasalRight3250) bestNasal3250 - filWidthPx3250 else bestNasal3250 + filWidthPx3250

        return Bracket3250(
            observedNasalX3250 = bestNasal3250,
            observedTemporalX3250 = null,
            expectedNasalX3250 = bestNasal3250,
            expectedTemporalX3250 = expectedTemporal3250,
            observedWidthPx3250 = null,
            widthErrPx3250 = null,
            searchLeftX3250 = min(bestNasal3250, expectedTemporal3250),
            searchRightX3250 = max(bestNasal3250, expectedTemporal3250)
        )
    }

    private fun resultNone3250(
        reason3250: String,
        pupilLocal3250: PointF,
        seedX3250: Float,
        seedY3250: Float,
        filNasalX3250: Float? = null,
        filTemporalX3250: Float? = null,
        filWidthPx3250: Float? = null
    ): PupilLineXGateResult3250 {
        return PupilLineXGateResult3250(
            mode3250 = PupilLineXGateMode3250.NONE,
            acceptedForArcSearch3250 = false,
            reason3250 = reason3250,
            pupilX3250 = pupilLocal3250.x,
            pupilY3250 = pupilLocal3250.y,
            seedX3250 = seedX3250,
            seedY3250 = seedY3250,
            filNasalX3250 = filNasalX3250,
            filTemporalX3250 = filTemporalX3250,
            filWidthPx3250 = filWidthPx3250,
            observedNasalX3250 = null,
            observedTemporalX3250 = null,
            expectedNasalX3250 = null,
            expectedTemporalX3250 = null,
            observedWidthPx3250 = null,
            widthErrPx3250 = null,
            searchLeftX3250 = null,
            searchRightX3250 = null
        )
    }
    private fun log3250(
        eyeLabel3250: String,
        r3250: PupilLineXGateResult3250,
        nasalCandidates3250: List<Float>,
        temporalCandidates3250: List<Float>
    ) {
        Log.d(
            TAG,
            "PUPIL_LINE_X_GATE3250[$eyeLabel3250] " +
                    "mode=${r3250.mode3250} acceptedForArc=${r3250.acceptedForArcSearch3250} reason=${r3250.reason3250} " +
                    "pupil=(${f13250(r3250.pupilX3250)},${f13250(r3250.pupilY3250)}) " +
                    "seed=(${f13250(r3250.seedX3250)},${f13250(r3250.seedY3250)}) " +
                    "filN=${f13250(r3250.filNasalX3250)} filT=${f13250(r3250.filTemporalX3250)} filW=${f13250(r3250.filWidthPx3250)} " +
                    "obsN=${f13250(r3250.observedNasalX3250)} obsT=${f13250(r3250.observedTemporalX3250)} " +
                    "expN=${f13250(r3250.expectedNasalX3250)} expT=${f13250(r3250.expectedTemporalX3250)} " +
                    "obsW=${f13250(r3250.observedWidthPx3250)} err=${f13250(r3250.widthErrPx3250)} " +
                    "search=[${f13250(r3250.searchLeftX3250)},${f13250(r3250.searchRightX3250)}] " +
                    "nasalCandidates=${nasalCandidates3250.size} temporalCandidates=${temporalCandidates3250.size}"
        )
    }

    private fun f13250(v3250: Float?): String {
        return if (v3250 == null || !v3250.isFinite()) "NaN" else "%.1f".format(java.util.Locale.US, v3250)
    }
}
