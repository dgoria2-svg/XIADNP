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
 * Scans from the lens cross through the nasal FIL: the complete WHITE wall
 * ends ONLY when followed by uninterrupted BLACK > half of the observed
 * bridge gap. Across Y, the two boundaries must also follow coherent curves.
 * No fixed wall thickness, no metal/zilo guess,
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
    private const val ROW_STEP_MM3250 = .25f
    private const val INNER_ANCHOR_TOL_MM3250 = 1.75f
    private const val RIDGE_TRACK_TOL_MM3250 = .45f
    data class Pair3250(
        val yPx3250: Float,
        val filXPx3250: Float,
        val innerXPx3250: Float,
        val outerXPx3250: Float,
        val innerMm3250: Float,
        val outerMm3250: Float,
        val widthMm3250: Float,
        val row3250: Int,
        val blackAfterMm3250: Float = 0f,
        val blackEnough3250: Boolean = false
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
        poly3250:List<Point3250>,left3250:Boolean,crossX3250:Float?,
        bridgeMm3250:Float
    ):Side3250 {
        // Sweep the entire source crop in Y, not a narrow band around the
        // nasal FIL tip. The FIL only determines whether a given scan row
        // has a physical nasal intersection; it does not limit Y coverage.
        val rowStepPx3250=ROW_STEP_MM3250*ppm3250
        val rowsCount3250=if(rowStepPx3250>0f&&rowStepPx3250.isFinite())
            ((height3250-1)/rowStepPx3250).toInt()+1 else 0
        val filHeightMm3250=(poly3250.maxOfOrNull{it.y3250}?.minus(
            poly3250.minOfOrNull{it.y3250}?:0f)?:0f)/ppm3250
        // Useful length grows with lens B, but never claims a 3mm constant.
        // For a 42mm rim this evaluates to about 3.78mm of Y.
        val requiredMm3250=(filHeightMm3250*.09f).coerceIn(2.75f,4.5f)
        val missing3250=Side3250(Float.NaN,Float.NaN,Float.NaN,0,rowsCount3250,
            "NO_CURVED_NASAL_PAIR_WITH_SUFFICIENT_SPAN")
        if(rowsCount3250<=0)return missing3250.copy(reason3250="INVALID_SCAN_SCALE")
        if(poly3250.size<32 || !poly3250.all{it.x3250.isFinite()&&it.y3250.isFinite()})
            return missing3250.copy(reason3250="INVALID_FIL")
        val sign3250=if(left3250)1f else -1f
        val allRows3250=ArrayList<List<Pair3250>>(rowsCount3250)
        val rejectedRows3250=ArrayList<List<Pair3250>>(rowsCount3250)
        // Dynamic, not a fixed 9 mm: after the LAST white of the rim, the
        // actual black run must exceed HALF of this capture's Precal bridge.
        val blackRequiredMm3250=bridgeMm3250*.5f
        val blackRequiredPx3250=(blackRequiredMm3250*ppm3250).toInt()+1
        if(blackRequiredPx3250<=0)
            return missing3250.copy(reason3250="INVALID_BRIDGE_BLACK_REFERENCE")
        data class WhiteRun3250(
            val firstX3250:Float,val lastX3250:Float,
            val firstStep3250:Int,val lastStep3250:Int
        )
        // Search the physical nasal wall over Y, rather than forcing a
        // single chosen FIL-tip height. The FIL is a spatial bound only.
        for(i3250 in 0 until rowsCount3250) {
            val y3250=i3250*rowStepPx3250
            val filX3250=nasalAtY3250(poly3250,y3250,left3250)
            val row3250=ArrayList<Pair3250>()
            if(filX3250==null || y3250.roundToInt() !in 0 until height3250) {
                allRows3250.add(row3250);continue
            }
            val startX3250=if(crossX3250!=null&&crossX3250.isFinite()&&
                (filX3250-crossX3250)*sign3250>0f)crossX3250
                else filX3250-sign3250*1.0f*ppm3250
            // IMPORTANT: the scan must continue well PAST the near nasal
            // wall, or it cannot observe the long terminal BLACK region.
            // We inspect out to 3.5 mm of possible rim + bridge/2 + margin.
            val endX3250=filX3250+
                sign3250*(3.5f+blackRequiredMm3250+1f)*ppm3250
            val wantedSteps3250=abs(endX3250-startX3250).roundToInt()
            val runs3250=ArrayList<WhiteRun3250>()
            var whiteStartX3250=0f
            var whiteStartStep3250=-1
            var whiteEndX3250=0f
            var whiteEndStep3250=-1
            var lastValidStep3250=-1
            fun finishWhiteRun3250() {
                if(whiteStartStep3250>=0) {
                    runs3250.add(WhiteRun3250(whiteStartX3250,whiteEndX3250,
                        whiteStartStep3250,whiteEndStep3250))
                    whiteStartStep3250=-1
                }
            }
            val yy3250=y3250.roundToInt()
            for(step3250 in 0..wantedSteps3250) {
                val x3250=(startX3250+sign3250*step3250).roundToInt()
                if(x3250 !in 0 until width3250) {
                    finishWhiteRun3250()
                    break // outside the image is NOT valid black evidence
                }
                lastValidStep3250=step3250
                if(raw3250[yy3250*width3250+x3250].toInt()!=0) {
                    if(whiteStartStep3250<0) {
                        whiteStartStep3250=step3250
                        whiteStartX3250=x3250.toFloat()
                    }
                    whiteEndStep3250=step3250
                    whiteEndX3250=x3250.toFloat()
                } else finishWhiteRun3250()
            }
            finishWhiteRun3250()
            // A pair is NOT two bright ridges. It is the COMPLETE material
            // from the first nasal WHITE impact near the FIL to the LAST
            // WHITE impact, followed by more than bridge/2 of uninterrupted
            // actual BLACK pixels. Short dark gaps between reflections are
            // included in the wall instead of truncating it prematurely.
            val failedCandidates3250=ArrayList<Pair3250>()
            // La primera cara nasal observada junto al FIL es la unica
            // candidata a inicio del espesor. Las reflexiones blancas
            // interiores pueden EXTENDER la pared hasta el ultimo blanco,
            // pero no reemplazar su origen para inventar una pared mas fina.
            val firstNasalAnchor3250 = runs3250.indices.firstOrNull { j3250 ->
                val r3250 = runs3250[j3250]
                val off3250 = sign3250*(r3250.firstX3250-filX3250)/ppm3250
                val previous3250 = if(j3250>0) runs3250[j3250-1].lastStep3250 else -1
                abs(off3250)<=INNER_ANCHOR_TOL_MM3250 &&
                    r3250.firstStep3250>=(.4f*ppm3250).roundToInt() &&
                    r3250.firstStep3250-previous3250-1>=(.4f*ppm3250).roundToInt()
            }
            for(j3250 in listOfNotNull(firstNasalAnchor3250)) {
                val innerRun3250=runs3250[j3250]
                val inner3250=innerRun3250.firstX3250
                val innerOff3250=sign3250*(inner3250-filX3250)/ppm3250
                if(abs(innerOff3250)>INNER_ANCHOR_TOL_MM3250)continue
                if(innerRun3250.firstStep3250<(.4f*ppm3250).roundToInt())
                    continue // black on lens side of the inner boundary
                val previousWhiteEnd3250=if(j3250>0)runs3250[j3250-1].lastStep3250 else -1
                if(innerRun3250.firstStep3250-previousWhiteEnd3250-1<
                    (.4f*ppm3250).roundToInt())continue
                for(k3250 in j3250 until runs3250.size) {
                    val outerRun3250=runs3250[k3250]
                    val outer3250=outerRun3250.lastX3250
                    val outerOff3250=sign3250*(outer3250-filX3250)/ppm3250
                    val widthMm3250=outerOff3250-innerOff3250
                    if(widthMm3250 !in .3f..3.2f||outerOff3250<.3f)continue
                    val nextWhiteStep3250=if(k3250+1<runs3250.size)
                        runs3250[k3250+1].firstStep3250 else lastValidStep3250+1
                    val blackCount3250=(nextWhiteStep3250-
                        outerRun3250.lastStep3250-1).coerceAtLeast(0)
                    val blackMm3250=blackCount3250/ppm3250
                    val confirmed3250=blackCount3250>=blackRequiredPx3250
                    val pair3250=Pair3250(y3250,filX3250,inner3250,
                        outer3250,innerOff3250,outerOff3250,widthMm3250,
                        i3250,blackMm3250,confirmed3250)
                    if(confirmed3250) row3250.add(pair3250)
                    else failedCandidates3250.add(pair3250)
                }
            }
            // Retain the strongest rejected candidate for visual auditing.
            // None of these candidates participates in valid curve tracking.
            rejectedRows3250.add(failedCandidates3250.sortedWith(
                compareByDescending<Pair3250>{it.blackAfterMm3250}
                    .thenBy{abs(it.innerMm3250)}
            ).take(1))
            allRows3250.add(row3250)
        }
        val seeds3250=allRows3250.flatten()
        if(seeds3250.isEmpty()) {
            val rejected3250=rejectedRows3250.flatten()
            return missing3250.copy(
                supportRows3250=0,
                reason3250=if(rejected3250.isEmpty())"NO_COMPLETE_NASAL_WHITE_WALL"
                    else "BLACK_AFTER_LAST_WHITE_SHORTER_THAN_HALF_BRIDGE",
                pairs3250=rejected3250
            )
        }
        // Keep following the SAME nasal pair in Y after brief gaps in the
        // observed binary. The horizontal WHITE/BLACK evidence and FIL anchor
        // are unchanged; skipped rows never become synthetic observations.
        // This is a tracking gap, NOT a limit on the Y sweep (already full crop).
        val maxTrackingGapRows3250=(4f/ROW_STEP_MM3250).roundToInt()
        val tracks3250=ArrayList<Track3250>()
        val visited3250=HashSet<String>()
        fun trackFrom3250(seed3250:Pair3250):Track3250 {
            // Grow from the seed in BOTH directions. Starting at an
            // arbitrary scan row and walking only toward increasing Y
            // truncated real curved walls at the seed.
            val picked3250=ArrayList<Pair3250>()
            fun extend3250(direction3250:Int):List<Pair3250> {
                val portion3250=ArrayList<Pair3250>()
                var current3250=seed3250
                while(true) {
                    var next3250:Pair3250?=null
                    // Prefer the nearest observed scan row. If it is missing,
                    // continue searching Y up to 4 mm with no fabricated row.
                    // Preserve a tight WIDTH gate across the gap: a remote
                    // bridge/plate must not be joined as a nasal rim.
                    for(gap3250 in 1..maxTrackingGapRows3250) {
                        val nextRow3250=current3250.row3250+
                            direction3250*gap3250
                        if(nextRow3250 !in allRows3250.indices)break
                        val travelMm3250=gap3250*ROW_STEP_MM3250
                        val movementLimit3250=.45f+1.4f*travelMm3250
                        val widthLimit3250=.55f
                        var bestInRow3250:Pair3250?=null
                        var bestCost3250=Float.POSITIVE_INFINITY
                        for(candidate3250 in allRows3250[nextRow3250]) {
                            val deltaInner3250=abs(candidate3250.innerXPx3250-
                                current3250.innerXPx3250)/ppm3250
                            val deltaOuter3250=abs(candidate3250.outerXPx3250-
                                current3250.outerXPx3250)/ppm3250
                            val deltaWidth3250=abs(candidate3250.widthMm3250-
                                current3250.widthMm3250)
                            if(deltaInner3250>movementLimit3250 ||
                               deltaOuter3250>movementLimit3250 ||
                               deltaWidth3250>widthLimit3250)continue
                            val cost3250=deltaInner3250+deltaOuter3250+
                                1.5f*deltaWidth3250
                            if(cost3250<bestCost3250) {
                                bestCost3250=cost3250
                                bestInRow3250=candidate3250
                            }
                        }
                        if(bestInRow3250!=null) {
                            next3250=bestInRow3250
                            break
                        }
                    }
                    if(next3250==null)break
                    portion3250.add(next3250)
                    current3250=next3250
                }
                return portion3250
            }
            picked3250.addAll(extend3250(-1).reversed())
            picked3250.add(seed3250)
            picked3250.addAll(extend3250(1))
            val medInner3250=median3250(picked3250.map{it.innerMm3250})
            val medOuter3250=median3250(picked3250.map{it.outerMm3250})
            var maxSecondDifference3250=0f
            // Curvature is allowed. Only abrupt changes between adjacent
            // observed steps are penalized; curved walls need not be vertical
            // or maintain a fixed offset from the FIL.
            for(i3250 in 2 until picked3250.size) {
                val aa3250=picked3250[i3250-2]
                val bb3250=picked3250[i3250-1]
                val cc3250=picked3250[i3250]
                val dy13250=(bb3250.row3250-aa3250.row3250).toFloat()
                val dy23250=(cc3250.row3250-bb3250.row3250).toFloat()
                val innerV13250=(bb3250.innerXPx3250-aa3250.innerXPx3250)/
                    (ppm3250*dy13250)
                val innerV23250=(cc3250.innerXPx3250-bb3250.innerXPx3250)/
                    (ppm3250*dy23250)
                val outerV13250=(bb3250.outerXPx3250-aa3250.outerXPx3250)/
                    (ppm3250*dy13250)
                val outerV23250=(cc3250.outerXPx3250-bb3250.outerXPx3250)/
                    (ppm3250*dy23250)
                maxSecondDifference3250=max(maxSecondDifference3250,
                    max(abs(innerV23250-innerV13250),
                        abs(outerV23250-outerV13250)))
            }
            return Track3250(picked3250,
                median3250(picked3250.map{it.widthMm3250}),
                medInner3250,medOuter3250,
                picked3250.maxOf{abs(it.innerMm3250-medInner3250)},
                picked3250.maxOf{abs(it.outerMm3250-medOuter3250)},
                (picked3250.last().row3250-picked3250.first().row3250)*
                    ROW_STEP_MM3250,
                maxSecondDifference3250)
        }
        for(seed3250 in seeds3250) {
            val track3250=trackFrom3250(seed3250)
            val signature3250=track3250.rows3250.joinToString(","){
                "${it.row3250}:${it.innerXPx3250.roundToInt()}:${it.outerXPx3250.roundToInt()}"
            }
            if(visited3250.add(signature3250))tracks3250.add(track3250)
        }
        // A physical pair must span a useful continuous Y arc and have
        // congruent inner/outer contours in IMAGE coordinates. Neither
        // thickness nor contour location is inferred from the FIL offsets.
        val sufficient3250=tracks3250.filter {track3250->
            val lengthOk3250=track3250.spanMm3250>=requiredMm3250 &&
                track3250.rows3250.size>=
                    (requiredMm3250/ROW_STEP_MM3250*.75f).roundToInt()
            lengthOk3250 && track3250.maxParallelChangeMm3250<=1.05f
        }
        // The first observed nasal white impact anchors the INNER face.
        // The candidate curve uses the LAST sufficiently verified white
        // impact as OUTER face, so intermediate reflections cannot invent
        // a second narrower wall. The existing Y-coherence gate stays intact.
        val best3250=sufficient3250.minWithOrNull(
            compareBy<Track3250>{it.widthMm3250}
                .thenByDescending{it.spanMm3250}
                .thenByDescending{it.rows3250.size}
        )
        if(best3250==null) {
            val diagnostic3250=tracks3250.maxWithOrNull(
                compareBy<Track3250>{it.spanMm3250}.thenBy{it.rows3250.size})
            val reason3250=when {
                diagnostic3250==null -> "NO_COMPLETE_NASAL_WHITE_WALL"
                diagnostic3250.spanMm3250<requiredMm3250 ->
                    "NASAL_PAIR_TOO_SHORT"
                else -> "NASAL_CURVES_NOT_CONGRUENT"
            }
            return missing3250.copy(
                supportRows3250=diagnostic3250?.rows3250?.size?:0,
                reason3250=reason3250,
                pairs3250=diagnostic3250?.rows3250?:emptyList()
            )
        }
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
        val left3250=measureSide3250(raw3250,width3250,height3250,ppm3250,
            leftFil3250,true,leftCrossX3250,precalBridgeMm3250)
        val right3250=measureSide3250(raw3250,width3250,height3250,ppm3250,
            rightFil3250,false,rightCrossX3250,precalBridgeMm3250)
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
