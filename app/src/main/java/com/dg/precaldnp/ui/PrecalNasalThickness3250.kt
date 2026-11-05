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
 * no fabricated missing edge. An ambiguous side remains UNAVAILABLE; when only one wall is verified,\n * the opposite side may be explicitly estimated under the symmetry hypothesis.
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
        val reason3250: String,
        val pairs3250: List<Pair3250> = emptyList()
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


    // Match TWO CURVED nasal borders, not a tangent or two vertical columns.
    // A plate/bridge connection may create a convincing PAIR at one Y, but
    // not a FIL-following, mutually parallel curve across a useful arc.
    private const val BAND_HALF_MM3250 = 4.0f
    private const val ROW_STEP_MM3250 = .25f
    private const val INNER_ANCHOR_TOL_MM3250 = .55f
    private const val RIDGE_TRACK_TOL_MM3250 = .35f
    data class Pair3250(
        val yPx3250: Float,
        val filXPx3250: Float,
        val innerXPx3250: Float,
        val outerXPx3250: Float,
        val innerMm3250: Float,
        val outerMm3250: Float,
        val widthMm3250: Float,
        val row3250: Int
    )
    data class Track3250(
        val rows3250: List<Pair3250>,
        val widthMm3250: Float,
        val medianInnerMm3250: Float,
        val medianOuterMm3250: Float,
        val maxInnerDriftMm3250: Float,
        val maxOuterDriftMm3250: Float,
        val spanMm3250: Float,
        val maxParallelChangeMm3250: Float
    )
    private fun median3250(v3250: List<Float>): Float {
        val sorted3250=v3250.sorted()
        return if(sorted3250.size%2==1)sorted3250[sorted3250.size/2]
        else (sorted3250[sorted3250.size/2-1]+sorted3250[sorted3250.size/2])*.5f
    }

    // Intersection of the FIL with the SAME horizontal Y used by the scan.
    private fun nasalAtY3250(poly3250:List<Point3250>,y3250:Float,left3250:Boolean):Float? {
        val intersections3250=ArrayList<Float>()
        for(i3250 in poly3250.indices) {
            val a3250=poly3250[i3250]
            val b3250=poly3250[(i3250+1)%poly3250.size]
            if((a3250.y3250<=y3250&&b3250.y3250>y3250)||
               (b3250.y3250<=y3250&&a3250.y3250>y3250)) {
                val f3250=(y3250-a3250.y3250)/(b3250.y3250-a3250.y3250)
                intersections3250.add(a3250.x3250+f3250*(b3250.x3250-a3250.x3250))
            }
        }
        return if(left3250)intersections3250.maxOrNull()else intersections3250.minOrNull()
    }

    private fun measureSide3250(
        raw3250:ByteArray,width3250:Int,height3250:Int,ppm3250:Float,
        poly3250:List<Point3250>,left3250:Boolean,crossX3250:Float?
    ):Side3250 {
        val halfSteps3250=(BAND_HALF_MM3250/ROW_STEP_MM3250).roundToInt()
        val rowsCount3250=halfSteps3250*2+1
        val filHeightMm3250=(poly3250.maxOfOrNull{it.y3250}?.minus(
            poly3250.minOfOrNull{it.y3250}?:0f)?:0f)/ppm3250
        // Useful length grows with lens B, but never claims a 3mm constant.
        // For a 42mm rim this evaluates to about 3.78mm of Y.
        val requiredMm3250=(filHeightMm3250*.09f).coerceIn(2.75f,4.5f)
        val missing3250=Side3250(Float.NaN,Float.NaN,Float.NaN,0,rowsCount3250,
            "NO_CURVED_NASAL_PAIR_WITH_SUFFICIENT_SPAN")
        if(poly3250.size<32 || !poly3250.all{it.x3250.isFinite()&&it.y3250.isFinite()})
            return missing3250.copy(reason3250="INVALID_FIL")
        val tip3250=if(left3250)poly3250.maxBy{it.x3250}else poly3250.minBy{it.x3250}
        val sign3250=if(left3250)1f else -1f
        val allRows3250=ArrayList<List<Pair3250>>(rowsCount3250)
        // Start at the printed cross and move nasally; the entire accepted
        // pair must stay within 3.2 mm beyond the FIL, never a distant bridge.
        for(i3250 in -halfSteps3250..halfSteps3250) {
            val y3250=tip3250.y3250+i3250*ROW_STEP_MM3250*ppm3250
            val filX3250=nasalAtY3250(poly3250,y3250,left3250)
            val row3250=ArrayList<Pair3250>()
            if(filX3250==null || y3250.roundToInt() !in 0 until height3250) {
                allRows3250.add(row3250);continue
            }
            val startX3250=if(crossX3250!=null&&crossX3250.isFinite()&&
                (filX3250-crossX3250)*sign3250>0f)crossX3250
                else filX3250-sign3250*1.0f*ppm3250
            val endX3250=filX3250+sign3250*3.5f*ppm3250
            val edgeHits3250=ArrayList<Float>()
            // Walk horizontally from the lens cross toward the bridge.
            // Collect continuous white-pixel runs, NEVER isolated edge pixels.
            var run3250=ArrayList<Float>()
            var prevPx3250=Int.MIN_VALUE
            fun flush3250() {
                if(run3250.isNotEmpty()) {
                    edgeHits3250.add(median3250(run3250))
                    run3250=ArrayList()
                }
            }
            val widthStep3250=(abs(endX3250-startX3250)*2f).toInt().coerceAtLeast(1)
            for(step3250 in 0..widthStep3250) {
                val x3250=(startX3250+sign3250*step3250*.5f).roundToInt()
                val yy3250=y3250.roundToInt()
                if(x3250 !in 0 until width3250) {flush3250();continue}
                if(x3250==prevPx3250)continue
                prevPx3250=x3250
                if(raw3250[yy3250*width3250+x3250].toInt()!=0)
                    run3250.add(x3250.toFloat())
                else flush3250()
            }
            flush3250()
            val near3250=edgeHits3250.filter {
                abs(it-filX3250)/ppm3250<=INNER_ANCHOR_TOL_MM3250
            }
            for(inner3250 in near3250)for(outer3250 in edgeHits3250) {
                val innerOff3250=sign3250*(inner3250-filX3250)/ppm3250
                val outerOff3250=sign3250*(outer3250-filX3250)/ppm3250
                val widthMm3250=outerOff3250-innerOff3250
                if(outerOff3250>=.3f && widthMm3250 in .3f..3.2f) {
                    row3250.add(Pair3250(y3250,filX3250,inner3250,
                        outer3250,innerOff3250,outerOff3250,widthMm3250,
                        i3250+halfSteps3250))
                }
            }
            allRows3250.add(row3250)
        }
        val seeds3250=allRows3250.flatten()
        if(seeds3250.isEmpty())
            return missing3250.copy(reason3250="NO_TWO_NASAL_EDGES")
        // Seed the two border curves near the FIL. Offsets are measured at
        // each Y from the FIL nasal X(Y), so the tracks may curve freely;
        // they need NOT stay at the same absolute X for successive rows.
        val tracks3250=seeds3250.mapNotNull {seed3250->
            val candidates3250=allRows3250.mapNotNull {row3250->
                row3250.filter{
                    abs(it.innerMm3250-seed3250.innerMm3250)<=RIDGE_TRACK_TOL_MM3250 &&
                    abs(it.outerMm3250-seed3250.outerMm3250)<=RIDGE_TRACK_TOL_MM3250 &&
                    abs(it.widthMm3250-seed3250.widthMm3250)<=RIDGE_TRACK_TOL_MM3250
                }.minByOrNull{
                    abs(it.innerMm3250-seed3250.innerMm3250)+
                    abs(it.outerMm3250-seed3250.outerMm3250)
                }
            }.sortedBy{it.row3250}
            if(candidates3250.isEmpty())return@mapNotNull null
            // One continuous physical arc, allowing at most a missed row.
            val segments3250=ArrayList<List<Pair3250>>()
            var segment3250=ArrayList<Pair3250>()
            for(pair3250 in candidates3250) {
                if(segment3250.isNotEmpty() &&
                    pair3250.row3250-segment3250.last().row3250>2) {
                    segments3250.add(segment3250)
                    segment3250=ArrayList()
                }
                segment3250.add(pair3250)
            }
            if(segment3250.isNotEmpty())segments3250.add(segment3250)
            val rows3250=segments3250.maxWithOrNull(
                compareBy<List<Pair3250>>{it.last().row3250-it.first().row3250}
                    .thenBy{it.size}
            )?:return@mapNotNull null
            val innerMed3250=median3250(rows3250.map{it.innerMm3250})
            val outerMed3250=median3250(rows3250.map{it.outerMm3250})
            var maxParallel3250=0f
            // Compare *changes of shape* over a 1mm baseline, rather than
            // demanding straight X columns or relying on a single tangent.
            for(i3250 in rows3250.indices) {
                val j3250=rows3250.indices.firstOrNull{j3250->
                    rows3250[j3250].row3250>=rows3250[i3250].row3250+4
                }?:continue
                val aa3250=rows3250[i3250]
                val bb3250=rows3250[j3250]
                val parallelDelta3250=abs(
                    (bb3250.outerXPx3250-aa3250.outerXPx3250)-
                    (bb3250.innerXPx3250-aa3250.innerXPx3250)
                )/ppm3250
                val filFollowing3250=abs(
                    (bb3250.innerXPx3250-aa3250.innerXPx3250)-
                    (bb3250.filXPx3250-aa3250.filXPx3250)
                )/ppm3250
                maxParallel3250=max(maxParallel3250,
                    max(parallelDelta3250,filFollowing3250))
            }
            Track3250(rows3250,median3250(rows3250.map{it.widthMm3250}),
                innerMed3250,outerMed3250,
                rows3250.maxOf{abs(it.innerMm3250-innerMed3250)},
                rows3250.maxOf{abs(it.outerMm3250-outerMed3250)},
                (rows3250.last().row3250-rows3250.first().row3250)*
                    ROW_STEP_MM3250,
                maxParallel3250)
        }.sortedWith(
            compareByDescending<Track3250>{it.spanMm3250}
                .thenByDescending{it.rows3250.size}
                .thenBy{abs(it.medianInnerMm3250)}
                .thenBy{it.maxParallelChangeMm3250}
        )
        val best3250=tracks3250.firstOrNull()?:return missing3250
        fun rejected3250(reason3250:String)=missing3250.copy(
            supportRows3250=best3250.rows3250.size,
            testedRows3250=rowsCount3250,
            reason3250=reason3250,
            // Show the exact rejected candidates in the diagnostic. They are
            // never accepted as an actual thickness.
            pairs3250=best3250.rows3250
        )
        val central3250=best3250.rows3250.any {
            abs(it.row3250-halfSteps3250)*ROW_STEP_MM3250<=1f
        }
        val enough3250=best3250.spanMm3250>=requiredMm3250 &&
            best3250.rows3250.size>=
                (requiredMm3250/ROW_STEP_MM3250*.75f).roundToInt()
        if(!central3250||!enough3250)
            return rejected3250("NASAL_PAIR_TOO_SHORT_OR_OFF_FIL_TIP")
        // Confirm both curves remain parallel and the inner curve follows
        // the Precal FIL curvature. A bridge join often changes the outer
        // curve's direction at the nose.
        if(best3250.maxParallelChangeMm3250>.32f ||
            best3250.maxInnerDriftMm3250>.30f ||
            best3250.maxOuterDriftMm3250>.38f)
            return rejected3250("CURVED_NASAL_BORDERS_DIVERGE")
        val rivals3250=tracks3250.filter{
            abs(it.widthMm3250-best3250.widthMm3250)>.50f &&
            it.spanMm3250>=best3250.spanMm3250*.8f
        }
        if(rivals3250.isNotEmpty())
            return rejected3250("AMBIGUOUS_CURVED_NASAL_BORDERS")
        return Side3250(best3250.widthMm3250,best3250.medianInnerMm3250,
            best3250.medianOuterMm3250,best3250.rows3250.size,
            rowsCount3250,"OBSERVED_PARALLEL_NASAL_CURVES",
            best3250.rows3250)
    }

    fun measure3250(
        raw3250: ByteArray,width3250: Int,height3250: Int,ppm3250: Float,
        leftFil3250: List<Point3250>,rightFil3250: List<Point3250>,
        precalBridgeMm3250: Float,
        leftCrossX3250:Float?=null,rightCrossX3250:Float?=null
    ): Estimate3250 {
        require(width3250>0 && height3250>0 && raw3250.size==width3250*height3250)
        require(ppm3250.isFinite() && ppm3250>0f && precalBridgeMm3250.isFinite()
            && precalBridgeMm3250>0f)
        val left3250=measureSide3250(raw3250,width3250,height3250,ppm3250,leftFil3250,true,leftCrossX3250)
        val right3250=measureSide3250(raw3250,width3250,height3250,ppm3250,rightFil3250,false,rightCrossX3250)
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
