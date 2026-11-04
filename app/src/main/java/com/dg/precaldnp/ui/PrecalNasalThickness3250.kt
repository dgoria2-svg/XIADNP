package com.dg.precaldnp.ui

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Experimental Precal-only nasal wall measurement.
 *
 * Reads the ORIGINAL normalized Precal binary (not FACE RGB or a resized debug
 * image), with Precal's calibrated pixels/mm and its placed FIL polygons.
 * Searches for TWO independently visible edge ridges along each local outward
 * normal at the nasal FIL extrema. No fixed wall thickness, no metal/zilo guess,
 * no fabricated missing edge. An ambiguous side remains UNAVAILABLE; when only\n * one wall is verified, the opposite side may be explicitly estimated from\n * it under the symmetric-frame hypothesis.
 *
 * The half-wall inset is a user-requested hypothesis for repeated-capture
 * evaluation, NOT a measurement of the hidden bevel groove.
 */
internal object PrecalNasalThickness3250 {
    const val GROOVE_FRACTION3250 = 0.5f

    data class Point3250(val x3250: Float, val y3250: Float)
    data class Side3250(
        val thicknessMm3250: Float,
        val innerOffsetMm3250: Float,
        val outerOffsetMm3250: Float,
        val supportRows3250: Int,
        val testedRows3250: Int,
        val reason3250: String
    ) {
        val accepted3250: Boolean get() = thicknessMm3250.isFinite()
    }
    data class Estimate3250(
        val left3250: Side3250,
        val right3250: Side3250,
        val bridgePrecalMm3250: Float,
        val bridgeCorrectedMm3250: Float,
        val correctionMm3250: Float,
        val status3250: String
    ) {
        val accepted3250: Boolean get() = bridgeCorrectedMm3250.isFinite()
    }

    private data class Ridge3250(val distancePx3250: Float)
    private data class Sample3250(
        val row3250: Int,
        val widthMm3250: Float,
        val innerOffsetMm3250: Float,
        val outerOffsetMm3250: Float
    )
    private fun median3250(v3250: List<Float>): Float {
        val sorted3250=v3250.sorted()
        return if(sorted3250.size%2==1)sorted3250[sorted3250.size/2]
        else (sorted3250[sorted3250.size/2-1]+sorted3250[sorted3250.size/2])*0.5f
    }
    private fun pointAlong3250(poly3250: List<Point3250>, idx3250: Int, travelPx3250: Float): Point3250 {
        var remaining3250=abs(travelPx3250)
        var i3250=idx3250
        val direction3250=if(travelPx3250>=0f)1 else -1
        // Closed FIL: walk true perimeter lengths, not index-dependent strides.
        for (step3250 in 0..poly3250.size) {
            val next3250=(i3250+direction3250+poly3250.size)%poly3250.size
            val p3250=poly3250[i3250]
            val q3250=poly3250[next3250]
            val length3250=hypot(q3250.x3250-p3250.x3250,q3250.y3250-p3250.y3250)
            if(length3250>1e-5f) {
                if(remaining3250<=length3250) {
                    val f3250=remaining3250/length3250
                    return Point3250(p3250.x3250+(q3250.x3250-p3250.x3250)*f3250,
                        p3250.y3250+(q3250.y3250-p3250.y3250)*f3250)
                }
                remaining3250-=length3250
            }
            i3250=next3250
        }
        return poly3250[idx3250]
    }

    private fun measureSide3250(
        raw3250: ByteArray, width3250: Int, height3250: Int, ppm3250: Float,
        poly3250: List<Point3250>, left3250: Boolean
    ): Side3250 {
        val missing3250=Side3250(Float.NaN,Float.NaN,Float.NaN,0,13,"NO_TWO_CONFIRMED_NASAL_RIDGES")
        if(poly3250.size<32 || !poly3250.all { it.x3250.isFinite() && it.y3250.isFinite() })
            return missing3250.copy(reason3250="INVALID_FIL")
        val tipIndex3250=if(left3250)poly3250.indices.maxByOrNull {poly3250[it].x3250}
            else poly3250.indices.minByOrNull {poly3250[it].x3250}
        val tip3250=tipIndex3250 ?: return missing3250
        val outwardSign3250=if(left3250)1f else -1f
        val samples3250=ArrayList<Sample3250>()
        var eligibleRows3250=0
        for(row3250 in -6..6) {
            val at3250=pointAlong3250(poly3250,tip3250,row3250*.5f*ppm3250)
            val before3250=pointAlong3250(poly3250,tip3250,(row3250*.5f-.4f)*ppm3250)
            val after3250=pointAlong3250(poly3250,tip3250,(row3250*.5f+.4f)*ppm3250)
            val dx3250=after3250.x3250-before3250.x3250
            val dy3250=after3250.y3250-before3250.y3250
            val tangentLength3250=hypot(dx3250,dy3250)
            if(tangentLength3250<1e-4f) continue
            var nx3250=-dy3250/tangentLength3250
            var ny3250=dx3250/tangentLength3250
            if(nx3250*outwardSign3250<0f) { nx3250=-nx3250;ny3250=-ny3250 }
            // At the nasal tip the normal must point mostly toward the bridge.
            if(nx3250*outwardSign3250<.65f) continue
            eligibleRows3250++
            val ridgeOffsets3250=ArrayList<Float>()
            var lastPx3250=Int.MIN_VALUE
            var current3250=ArrayList<Float>()
            fun flush3250() {
                if(current3250.isNotEmpty()) {
                    ridgeOffsets3250.add(median3250(current3250))
                    current3250=ArrayList()
                }
            }
            val steps3250=ceil(4.2f*ppm3250*2f).toInt()
            for(i3250 in 0..steps3250) {
                val distance3250=(-.7f*ppm3250+i3250*.5f)
                if(distance3250>3.5f*ppm3250)break
                val xx3250=(at3250.x3250+nx3250*distance3250).roundToInt()
                val yy3250=(at3250.y3250+ny3250*distance3250).roundToInt()
                if(xx3250 !in 0 until width3250 || yy3250 !in 0 until height3250) {
                    flush3250()
                    lastPx3250=Int.MIN_VALUE
                    continue
                }
                val pixel3250=yy3250*width3250+xx3250
                if(pixel3250==lastPx3250)continue
                lastPx3250=pixel3250
                if(raw3250[pixel3250].toInt()!=0) current3250.add(distance3250)
                else flush3250()
            }
            flush3250()
            // Two different edge runs: a first ridge near the actual FIL,
            // followed by a ridge toward the physical nose/bridge.
            val inner3250=ridgeOffsets3250.filter {abs(it)<=.7f*ppm3250}
                .minByOrNull {abs(it)} ?: continue
            for(outer3250 in ridgeOffsets3250) {
                val widthMm3250=(outer3250-inner3250)/ppm3250
                if(outer3250>=.3f*ppm3250 && widthMm3250 in .3f..3.2f)
                    samples3250.add(Sample3250(row3250+6,widthMm3250,
                        inner3250/ppm3250,outer3250/ppm3250))
            }
        }
        if(samples3250.isEmpty())
            return missing3250.copy(testedRows3250=eligibleRows3250,reason3250="SECOND_EDGE_NOT_OBSERVED")
        // Vote for one wall thickness across independent nearby scan normals.
        // Multiple visible ridges cannot be silently picked by proximity alone.
        val candidates3250=samples3250.map {it.widthMm3250}.distinct()
        val ranked3250=candidates3250.map {center3250 ->
            val inliers3250=samples3250.filter {abs(it.widthMm3250-center3250)<=.22f}
            val rows3250=inliers3250.map {it.row3250}.toSet()
            Triple(center3250,rows3250.size,inliers3250)
        }.sortedWith(compareByDescending<Triple<Float,Int,List<Sample3250>>> {it.second}
            .thenBy {it.third.map {s->abs(s.innerOffsetMm3250)}.average()})
        val best3250=ranked3250.first()
        val minimumRows3250=max(6,ceil(eligibleRows3250*.50f).toInt())
        if(best3250.second<minimumRows3250)
            return missing3250.copy(supportRows3250=best3250.second,
                testedRows3250=eligibleRows3250,reason3250="INSUFFICIENT_PERSISTENT_OUTER_EDGE")
        val rival3250=ranked3250.firstOrNull {
            abs(it.first-best3250.first)>.55f && it.second.toFloat()>=best3250.second*.80f
        }
        if(rival3250!=null)
            return missing3250.copy(supportRows3250=best3250.second,
                testedRows3250=eligibleRows3250,reason3250="AMBIGUOUS_PARALLEL_EDGES")
        // One observation per normal. A line with several candidate peaks must
        // not contribute multiple votes to the same wall-thickness estimate.
        val selected3250=best3250.third.groupBy {it.row3250}.values.map {row->
            row.minBy {abs(it.widthMm3250-best3250.first)}
        }
        val final3250=median3250(selected3250.map {it.widthMm3250})
        val dispersion3250=median3250(selected3250.map {abs(it.widthMm3250-final3250)})
        if(dispersion3250>.28f)
            return missing3250.copy(supportRows3250=selected3250.size,
                testedRows3250=eligibleRows3250,reason3250="INCONSISTENT_NASAL_WIDTH")
        return Side3250(final3250,
            median3250(selected3250.map {it.innerOffsetMm3250}),
            median3250(selected3250.map {it.outerOffsetMm3250}),
            selected3250.size,eligibleRows3250,"OBSERVED_TWO_NASAL_BOUNDARIES")
    }

    fun measure3250(
        raw3250: ByteArray,width3250: Int,height3250: Int,ppm3250: Float,
        leftFil3250: List<Point3250>,rightFil3250: List<Point3250>,
        precalBridgeMm3250: Float
    ): Estimate3250 {
        require(width3250>0 && height3250>0 && raw3250.size==width3250*height3250)
        require(ppm3250.isFinite() && ppm3250>0f && precalBridgeMm3250.isFinite()
            && precalBridgeMm3250>0f)
        val left3250=measureSide3250(raw3250,width3250,height3250,ppm3250,leftFil3250,true)
        val right3250=measureSide3250(raw3250,width3250,height3250,ppm3250,rightFil3250,false)
        // A symmetric frame permits a one-sided ESTIMATE when the opposite
        // nasal ridge is occluded/ambiguous. This is not a second measurement.
        // Keep both-side disagreement explicit: a 10 px vs 90 px wall is never
        // silently averaged, and an invalid side is never marked "observed".
        val lValid3250=left3250.accepted3250
        val rValid3250=right3250.accepted3250
        val both3250=lValid3250 && rValid3250
        val l3250=left3250.thicknessMm3250
        val r3250=right3250.thicknessMm3250
        val coherent3250=if(both3250) {
            val largest3250=max(l3250,r3250)
            val diff3250=abs(l3250-r3250)
            diff3250<=0.40f && diff3250<=largest3250*0.35f
        } else false
        val correction3250=when {
            both3250 && coherent3250 ->
                (l3250+r3250)*GROOVE_FRACTION3250
            both3250 -> Float.NaN // measured disagreement, never override it
            lValid3250 -> l3250*(2f*GROOVE_FRACTION3250)
            rValid3250 -> r3250*(2f*GROOVE_FRACTION3250)
            else -> Float.NaN
        }
        val corrected3250=(precalBridgeMm3250-correction3250).takeIf {
            it.isFinite() && it>0f
        } ?: Float.NaN
        val status3250=when {
            both3250 && !coherent3250 -> "BILATERAL_THICKNESS_DISAGREEMENT"
            corrected3250.isFinite() && both3250 ->
                "ESTIMATED_HALF_VISIBLE_NASAL_WALL_BILATERAL"
            corrected3250.isFinite() && lValid3250 ->
                "ESTIMATED_SYMMETRIC_FROM_LEFT_ONLY"
            corrected3250.isFinite() && rValid3250 ->
                "ESTIMATED_SYMMETRIC_FROM_RIGHT_ONLY"
            both3250 -> "NON_POSITIVE_CORRECTED_BRIDGE"
            !lValid3250 && !rValid3250 ->
                "NO_VERIFIED_NASAL_THICKNESS_LEFT_"+left3250.reason3250+
                "_RIGHT_"+right3250.reason3250
            else -> "NON_POSITIVE_CORRECTED_BRIDGE"
        }
        return Estimate3250(left3250,right3250,precalBridgeMm3250,
            corrected3250,correction3250,status3250)
    }
}
