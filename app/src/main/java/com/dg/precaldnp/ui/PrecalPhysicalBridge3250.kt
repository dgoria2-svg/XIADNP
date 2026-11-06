package com.dg.precaldnp.ui

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Independent physical nasal bridge audit on the ORIGINAL normalized Precal
 * frontal binary. The placed FIL contributes ONLY the two nasal X origins;
 * its Y and curve are never consulted. No RGB, FACE mask, scaling or FIL edit.
 *
 * All returned boundaries are observed white pixels. The minimum physical
 * distance is between observed walls at the SAME Y, never mirrored/fabricated.
 * This audit does NOT authorize replacing the optical FIL bridge.
 */
internal object PrecalPhysicalBridge3250 {
    private const val STEP_MM3250 = .25f
    private const val MIN_WALL_MM3250 = .3f
    private const val MAX_CORRECTION_PER_SIDE_MM3250 = .6f
    // A dark gap inside multiple rim reflections is NOT a new rim.
    private const val REFLECTION_GAP_MM3250 = .85f
    private const val MAX_TRACK_GAP_MM3250 = 4f
    private const val REQUIRED_TRACK_SPAN_MM3250 = 4f
    private const val REQUIRED_TRACK_SAMPLES3250 = 16
    private const val MAX_WALL_WIDTH_MM3250 = 3.2f
    private const val MIN_BILATERAL_ROWS3250 = 10
    private const val MIN_BILATERAL_SPAN_MM3250 = 2.5f

    data class WallRow3250(
        val yPx3250: Int,
        val rowIndex3250: Int,
        val innerXPx3250: Int,
        val outerXPx3250: Int,
        val thicknessMm3250: Float
    )
    data class Wall3250(
        val originXPx3250: Float,
        val thicknessMm3250: Float,
        val correctionMm3250: Float,
        val supportRows3250: Int,
        val examinedRows3250: Int,
        val reason3250: String,
        val observed3250: List<WallRow3250> = emptyList()
    ) {
        val accepted3250: Boolean get() = thicknessMm3250.isFinite()
    }
    data class Result3250(
        val filBridgeMm3250: Float,
        val left3250: Wall3250,
        val right3250: Wall3250,
        // Lens-facing physical wall separation (no FIL Y).
        val minInternalWallsMm3250: Float,
        val minInternalAtYPx3250: Int,
        // Bridge-facing material wall separation, independently audited.
        val minNasalFreeMm3250: Float,
        val minNasalAtYPx3250: Int,
        val filMinusInternalMm3250: Float,
        val proposedCorrectionMm3250: Float,
        val physicalOmaBridgeMm3250: Float,
        val status3250: String
    ) {
        val bilateral3250: Boolean get() =
            left3250.accepted3250 && right3250.accepted3250
    }

    private fun median3250(values3250: List<Float>): Float {
        val s3250=values3250.sorted()
        return if(s3250.size%2==1)s3250[s3250.size/2]
            else (s3250[s3250.size/2-1]+s3250[s3250.size/2])*.5f
    }

    private fun measureWallTracks3250(
        bin3250:ByteArray,w3250:Int,h3250:Int,ppm3250:Float,
        originX3250:Float,halfBridgePx3250:Int,midlineX3250:Float,
        left3250:Boolean
    ):List<Wall3250> {
        val stepPx3250=max(1,(STEP_MM3250*ppm3250).roundToInt())
        val rowCount3250=(h3250-1)/stepPx3250+1
        val missing3250=Wall3250(originX3250,Float.NaN,Float.NaN,0,
            rowCount3250,"NO_OBSERVED_NASAL_WALL")
        val whiteGapPx3250=max(1,ceil(REFLECTION_GAP_MM3250*ppm3250).toInt())
        val maxTrackGapRows3250=max(1,ceil(MAX_TRACK_GAP_MM3250*ppm3250/stepPx3250).toInt())
        val rows3250=ArrayList<List<WallRow3250>>(rowCount3250)
        val sign3250=if(left3250)1 else -1
        val mid3250=midlineX3250.roundToInt()
        val start3250=(originX3250-sign3250*halfBridgePx3250).roundToInt()
            .coerceIn(0,w3250-1)
        val end3250=if(left3250)
            min(mid3250-1,(originX3250+halfBridgePx3250).roundToInt())
        else max(mid3250+1,(originX3250-halfBridgePx3250).roundToInt())
        val usableEnd3250=end3250.coerceIn(0,w3250-1)
        if((usableEnd3250-start3250)*sign3250<=0)return listOf(missing3250)
        val maxWallPx3250=min(halfBridgePx3250,
            (MAX_WALL_WIDTH_MM3250*ppm3250).roundToInt())

        // Enumerate ALL observed nasal inner/outer white pairs for each Y.
        // Dark gaps INSIDE a reflected rim do not terminate the wall.
        // A dark gap in the bridge is not a stop condition either: it must
        // be traced to the matching wall on the other side at the SAME Y.
        for(rowIndex3250 in 0 until rowCount3250) {
            val y3250=rowIndex3250*stepPx3250
            val runs3250=ArrayList<Pair<Int,Int>>()
            var open3250=-1
            var last3250=-1
            var x3250=start3250
            while((usableEnd3250-x3250)*sign3250>=0) {
                if(bin3250[y3250*w3250+x3250].toInt()!=0) {
                    if(open3250<0)open3250=x3250
                    last3250=x3250
                } else if(open3250>=0) {
                    runs3250.add(open3250 to last3250)
                    open3250=-1
                }
                x3250+=sign3250
            }
            if(open3250>=0)runs3250.add(open3250 to last3250)

            val candidates3250=ArrayList<WallRow3250>()
            for(i3250 in runs3250.indices) {
                // A physical INNER wall starts at the earliest observed
                // white ridge in its local material band. Do not start at
                // the SECOND white ridge of that same wall: doing so
                // changes its thickness and the nominal bridge.
                if(i3250>0 && abs(runs3250[i3250].first-
                        runs3250[i3250-1].first)<=maxWallPx3250)continue
                val first3250=runs3250[i3250].first
                for(j3250 in i3250 until runs3250.size) {
                    val last3250=runs3250[j3250].second
                    val span3250=abs(last3250-first3250)
                    if(span3250>maxWallPx3250)break
                    if(span3250/ppm3250<MIN_WALL_MM3250)continue
                    // Both extreme boundaries are real white evidence.
                    // Subsequent continuous-Y tracking decides whether
                    // they are a true physical wall, not a reflection.
                    candidates3250.add(WallRow3250(y3250,rowIndex3250,
                        first3250,last3250,span3250/ppm3250))
                }
            }
            rows3250.add(candidates3250)
        }

        // Dynamic continuation across Y: retain competing hypotheses
        // rather than consuming the first white candidate. Each node is
        // measured; no missing pixel is invented when bridging a Y gap.
        data class TrackState3250(
            val point3250:WallRow3250,
            val parent3250:TrackState3250?,
            val support3250:Int,
            val initialY3250:Int,
            val movementCost3250:Float
        )
        val statesByRow3250=ArrayList<List<TrackState3250>>(rowCount3250)
        val allStates3250=ArrayList<TrackState3250>()
        val maxRowGap3250=max(1,
            ceil(MAX_TRACK_GAP_MM3250*ppm3250/stepPx3250).toInt())
        for(candidates3250 in rows3250) {
            val current3250=ArrayList<TrackState3250>(candidates3250.size)
            for(point3250 in candidates3250) {
                var prev3250:TrackState3250?=null
                var maxScore3250=Float.NEGATIVE_INFINITY
                val lo3250=max(0,point3250.rowIndex3250-maxRowGap3250)
                for(row3250 in lo3250 until point3250.rowIndex3250) {
                    for(state3250 in statesByRow3250[row3250]) {
                        val dyMm3250=(point3250.yPx3250-
                            state3250.point3250.yPx3250)/ppm3250
                        val dxIn3250=abs(point3250.innerXPx3250-
                            state3250.point3250.innerXPx3250)/ppm3250
                        val dxOut3250=abs(point3250.outerXPx3250-
                            state3250.point3250.outerXPx3250)/ppm3250
                        val dt3250=abs(point3250.thicknessMm3250-
                            state3250.point3250.thicknessMm3250)
                        val allowed3250=.45f+1.4f*dyMm3250
                        if(dxIn3250>allowed3250||dxOut3250>allowed3250||
                            dt3250>.75f)continue
                        val gapRows3250=point3250.rowIndex3250-
                            state3250.point3250.rowIndex3250
                        val score3250=state3250.support3250*8f-
                            state3250.movementCost3250-
                            (dxIn3250+dxOut3250+dt3250)*1.5f-
                            (gapRows3250-1)*.7f
                        if(score3250>maxScore3250) {
                            maxScore3250=score3250
                            prev3250=state3250
                        }
                    }
                }
                val movement3250=if(prev3250==null)0f else {
                    val pp3250=prev3250.point3250
                    prev3250.movementCost3250+
                        (abs(point3250.innerXPx3250-pp3250.innerXPx3250)+
                         abs(point3250.outerXPx3250-pp3250.outerXPx3250))/
                            ppm3250*.5f
                }
                val state3250=TrackState3250(point3250,prev3250,
                    (prev3250?.support3250?:0)+1,
                    prev3250?.initialY3250?:point3250.yPx3250,movement3250)
                current3250.add(state3250)
                allStates3250.add(state3250)
            }
            statesByRow3250.add(current3250)
        }
        val viableStates3250=allStates3250.filter {
            it.support3250>=REQUIRED_TRACK_SAMPLES3250 &&
                (it.point3250.yPx3250-it.initialY3250)/ppm3250>=
                    REQUIRED_TRACK_SPAN_MM3250
        }.sortedWith(compareByDescending<TrackState3250>{it.support3250}
            .thenByDescending{it.point3250.yPx3250-it.initialY3250}
            // Keep the exterior edge of the same coherent physical wall.
            // The earlier support-only tie chose an inner reflection,
            // even when a wider observed outer boundary persisted in Y.
            .thenByDescending{it.point3250.thicknessMm3250}
            .thenBy{it.movementCost3250})

        val viable3250=ArrayList<Pair<Float,List<WallRow3250>>>()
        for(lastState3250 in viableStates3250) {
            val points3250=ArrayList<WallRow3250>()
            var state3250:TrackState3250?=lastState3250
            while(state3250!=null) {
                points3250.add(state3250.point3250)
                state3250=state3250.parent3250
            }
            points3250.reverse()
            val width3250=median3250(points3250.map{it.thicknessMm3250})
            if(median3250(points3250.map{
                abs(it.thicknessMm3250-width3250)})>.45f)continue
            // Avoid storing dozens of nearly identical tail fragments.
            // Preserve different nasal X trajectories and wall widths.
            val center3250=median3250(points3250.map{
                it.innerXPx3250.toFloat()})
            val duplicate3250=viable3250.any{other3250->
                val otherCenter3250=median3250(other3250.second.map{
                    it.innerXPx3250.toFloat()})
                abs(center3250-otherCenter3250)/ppm3250<.35f &&
                    abs(width3250-other3250.first)<.35f &&
                    abs(points3250.last().yPx3250-
                        other3250.second.last().yPx3250)/ppm3250<4f
            }
            if(duplicate3250)continue
            viable3250.add(width3250 to points3250)
            if(viable3250.size>=32)break
        }
        if(viable3250.isEmpty())return listOf(missing3250.copy(
            supportRows3250=allStates3250.maxOfOrNull{it.support3250}?:0,
            reason3250=if(allStates3250.isEmpty())
                "NO_WHITE_PAIRS_MIN_0_3MM" else "NO_CONGRUENT_CURVE_IN_Y"))
        return viable3250.map{candidate3250->
            val width3250=candidate3250.first
            Wall3250(originX3250,width3250,
                min(width3250*.5f,MAX_CORRECTION_PER_SIDE_MM3250),
                candidate3250.second.size,rowCount3250,
                "OBSERVED_CONTINUOUS_INNER_OUTER_WHITE_PAIR",
                candidate3250.second)
        }
    }

    fun measure3250(
        binary3250:ByteArray,width3250:Int,height3250:Int,ppm3250:Float,
        filLeftNasalXPx3250:Float,filRightNasalXPx3250:Float,
        filBridgeMm3250:Float
    ):Result3250 {
        require(width3250>0&&height3250>0 &&
            binary3250.size==width3250*height3250)
        require(ppm3250.isFinite()&&ppm3250>0f)
        require(filBridgeMm3250.isFinite()&&filBridgeMm3250>0f)
        require(filLeftNasalXPx3250.isFinite()&&filRightNasalXPx3250.isFinite() &&
            filLeftNasalXPx3250<filRightNasalXPx3250)
        val halfPx3250=max(1,(filBridgeMm3250*.5f*ppm3250).roundToInt())
        val mid3250=(filLeftNasalXPx3250+filRightNasalXPx3250)*.5f
        val leftTracks3250=measureWallTracks3250(binary3250,width3250,
            height3250,ppm3250,filLeftNasalXPx3250,halfPx3250,mid3250,true)
        val rightTracks3250=measureWallTracks3250(binary3250,width3250,
            height3250,ppm3250,filRightNasalXPx3250,halfPx3250,mid3250,false)

        // Pair physical walls only at the SAME Y. Choosing the thinnest
        // track independently on each side can pair a bridge reflection
        // with the nasal rim and produce a fictitious physical gap.
        data class Gap3250(val y3250:Int,val internal3250:Float,val free3250:Float)
        data class PhysicalPair3250(
            val left3250:Wall3250,val right3250:Wall3250,
            val minInternal3250:Gap3250,val minFree3250:Gap3250,
            val support3250:Int
        )
        // The FIL gives only a projected initial X, not the Y or rim
        // geometry. Among equally continuous trajectories start with
        // the one nearest that X; a distant line inside the bridge is
        // not entitled to replace the real nasal rim merely because
        // it also forms a short white pair.
        fun reliableTracks3250(tracks3250:List<Wall3250>):List<Wall3250> {
            val accepted3250=tracks3250.filter{it.accepted3250}
            if(accepted3250.isEmpty())return tracks3250
            val maxSupport3250=accepted3250.maxOf{it.supportRows3250}
            val supported3250=accepted3250.filter{
                it.supportRows3250>=max(12,(maxSupport3250*.65f).roundToInt())
            }
            fun offset3250(t3250:Wall3250)=median3250(
                t3250.observed3250.map{
                    abs(it.innerXPx3250-t3250.originXPx3250)})
            val minOffset3250=supported3250.minOf{offset3250(it)}
            return supported3250.filter{
                (offset3250(it)-minOffset3250)/ppm3250<=1.25f
            }
        }
        val reliableLeft3250=reliableTracks3250(leftTracks3250)
        val reliableRight3250=reliableTracks3250(rightTracks3250)
        val paired3250=ArrayList<PhysicalPair3250>()
        // The physical frame BRIDGE joins the two rims. Its material is
        // therefore WHITE in the same binary and may cross the space between
        // their observed nasal walls. Rejecting every row containing bridge
        // material erased valid ~18mm measurements in real captures.
        //
        // Geometry must instead come from the TWO independently continuous
        // nasal wall curves, intersected at EXACTLY the same observed Y.
        // No interpolation, no mirrored missing wall, no FIL-derived Y.
        for(l3250 in reliableLeft3250) {
            if(!l3250.accepted3250)continue
            for(r3250 in reliableRight3250) {
                if(!r3250.accepted3250)continue
                // A tiny patch on one rim cannot validate a full opposing
                // nasal curve: require comparable bilateral evidence.
                val minSupport3250=min(l3250.supportRows3250,r3250.supportRows3250)
                val maxSupport3250=max(l3250.supportRows3250,r3250.supportRows3250)
                if(minSupport3250<maxSupport3250*.45f)continue
                val byY3250=r3250.observed3250.associateBy{it.yPx3250}
                val gaps3250=l3250.observed3250.mapNotNull {leftRow3250->
                    val rightRow3250=byY3250[leftRow3250.yPx3250]
                        ?:return@mapNotNull null
                    val inner3250=(rightRow3250.innerXPx3250-
                        leftRow3250.innerXPx3250)/ppm3250
                    val free3250=(rightRow3250.outerXPx3250-
                        leftRow3250.outerXPx3250)/ppm3250
                    if(inner3250<=0f||free3250<=0f||free3250>inner3250)
                        return@mapNotNull null
                    Gap3250(leftRow3250.yPx3250,inner3250,free3250)
                }
                // A physical min needs multiple locally congruent
                // SAME-Y observations, not one isolated row or a
                // falsely required all-black bridge span.
                val stable3250=gaps3250.filter{g3250->
                    gaps3250.count{
                        abs(it.y3250-g3250.y3250)/ppm3250<=1.5f &&
                        abs(it.internal3250-g3250.internal3250)<=.45f
                    }>=3
                }
                if(stable3250.size<MIN_BILATERAL_ROWS3250)continue
                if((stable3250.last().y3250-stable3250.first().y3250)/
                    ppm3250<MIN_BILATERAL_SPAN_MM3250)continue
                paired3250.add(PhysicalPair3250(l3250,r3250,
                    stable3250.minBy{it.internal3250},
                    stable3250.minBy{it.free3250},
                    stable3250.size))
            }
        }
        // First require well-supported, bilateral, black-connected curves.
        // Within comparable strong support, use the physical minimum.
        // This cannot select 10 right rows against 52 left rows.
        val strongest3250=paired3250.maxOfOrNull{it.support3250}?:0
        val best3250=paired3250.filter{
            it.support3250>=max(MIN_BILATERAL_ROWS3250,
                (strongest3250*.65f).roundToInt())
        }.minWithOrNull(compareBy<PhysicalPair3250>{
            it.minInternal3250.internal3250
        }.thenByDescending{it.support3250}
            .thenByDescending{it.left3250.thicknessMm3250+
                it.right3250.thicknessMm3250})
        val left3250=best3250?.left3250?:leftTracks3250.first()
        val right3250=best3250?.right3250?:rightTracks3250.first()
        val minInternal3250=best3250?.minInternal3250
        val minFree3250=best3250?.minFree3250
        val bilateral3250=left3250.accepted3250&&right3250.accepted3250
        val correction3250=if(best3250!=null)
            left3250.correctionMm3250+right3250.correctionMm3250
            else Float.NaN
        val status3250=when {
            !bilateral3250 -> "INCOMPLETE_PHYSICAL_WALLS_NO_SYMMETRY"
            minInternal3250==null -> "NO_SHARED_Y_WITH_CONGRUENT_BILATERAL_CURVES"
            else -> "OBSERVED_PHYSICAL_BRIDGE_AUDIT_ONLY"
        }
        return Result3250(filBridgeMm3250,left3250,right3250,
            minInternal3250?.internal3250?:Float.NaN,
            minInternal3250?.y3250?:-1,
            minFree3250?.free3250?:Float.NaN,
            minFree3250?.y3250?:-1,
            minInternal3250?.let{filBridgeMm3250-it.internal3250}?:Float.NaN,
            correction3250,
            if(correction3250.isFinite()&&minInternal3250!=null)
                minInternal3250.internal3250-correction3250
                else Float.NaN,
            status3250)
    }
}
