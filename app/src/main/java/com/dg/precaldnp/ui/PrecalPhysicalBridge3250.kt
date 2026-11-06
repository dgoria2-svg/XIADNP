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
    private const val MAX_TRACK_GAP_MM3250 = 1.75f
    private const val REQUIRED_TRACK_SPAN_MM3250 = 1.5f
    private const val REQUIRED_TRACK_SAMPLES3250 = 6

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
        val proposedFilBridgeMm3250: Float,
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

        for(rowIndex3250 in 0 until rowCount3250) {
            val y3250=rowIndex3250*stepPx3250
            val candidates3250=ArrayList<WallRow3250>()
            var first3250=-1
            var last3250=-1
            fun finish3250() {
                if(first3250<0)return
                val spanPx3250=abs(last3250-first3250)
                val widthMm3250=spanPx3250/ppm3250
                // Real WHITE evidence from first to last observed impact.
                // The entire measured wall must remain inside half the bridge.
                if(widthMm3250>=MIN_WALL_MM3250 &&
                   spanPx3250<=halfBridgePx3250) {
                    candidates3250.add(WallRow3250(y3250,rowIndex3250,
                        first3250,last3250,widthMm3250))
                }
                first3250=-1
                last3250=-1
            }
            var x3250=start3250
            while((usableEnd3250-x3250)*sign3250>=0) {
                if(bin3250[y3250*w3250+x3250].toInt()!=0) {
                    if(first3250<0) {
                        first3250=x3250
                    } else if(abs(x3250-last3250)-1>whiteGapPx3250) {
                        finish3250()
                        first3250=x3250
                    }
                    last3250=x3250
                }
                x3250+=sign3250
            }
            finish3250()
            // The physical wall is the FIRST qualified material found
            // when scanning from the open lens toward the bridge.
            // Later fragments may be plaquettes or bridge decoration.
            rows3250.add(candidates3250.take(1))
        }

        // Track measured physical edges through Y; a row never acquires an
        // inferred pixel. The FIL X is only the initial horizontal search.
        val tracks3250=ArrayList<MutableList<WallRow3250>>()
        for(candidates3250 in rows3250) {
            val used3250=HashSet<Int>()
            for(c3250 in candidates3250.sortedBy{abs(it.innerXPx3250-originX3250)}) {
                var chosen3250=-1
                var bestCost3250=Float.POSITIVE_INFINITY
                for(i3250 in tracks3250.indices) {
                    if(i3250 in used3250)continue
                    val prev3250=tracks3250[i3250].last()
                    val gap3250=c3250.rowIndex3250-prev3250.rowIndex3250
                    if(gap3250 !in 1..maxTrackGapRows3250)continue
                    val dyMm3250=(c3250.yPx3250-prev3250.yPx3250)/ppm3250
                    val allowed3250=.45f+1.4f*dyMm3250
                    val dxInner3250=abs(c3250.innerXPx3250-prev3250.innerXPx3250)/ppm3250
                    val dxOuter3250=abs(c3250.outerXPx3250-prev3250.outerXPx3250)/ppm3250
                    val dt3250=abs(c3250.thicknessMm3250-prev3250.thicknessMm3250)
                    if(dxInner3250>allowed3250||dxOuter3250>allowed3250||dt3250>.75f)
                        continue
                    val cost3250=dxInner3250+dxOuter3250+dt3250
                    if(cost3250<bestCost3250) {
                        bestCost3250=cost3250
                        chosen3250=i3250
                    }
                }
                if(chosen3250<0) {
                    tracks3250.add(arrayListOf(c3250))
                    used3250.add(tracks3250.lastIndex)
                } else {
                    tracks3250[chosen3250].add(c3250)
                    used3250.add(chosen3250)
                }
            }
        }
        val viable3250=tracks3250.mapNotNull {track3250->
            if(track3250.size<REQUIRED_TRACK_SAMPLES3250)return@mapNotNull null
            val spanMm3250=(track3250.last().yPx3250-
                track3250.first().yPx3250)/ppm3250
            if(spanMm3250<REQUIRED_TRACK_SPAN_MM3250)return@mapNotNull null
            val thickness3250=median3250(track3250.map{it.thicknessMm3250})
            val deviations3250=median3250(track3250.map{
                abs(it.thicknessMm3250-thickness3250)})
            if(deviations3250>.45f)return@mapNotNull null
            thickness3250 to track3250.toList()
        }.sortedWith(compareBy<Pair<Float,List<WallRow3250>>>{it.first}
            .thenByDescending{it.second.size}
            .thenBy{abs(it.second[it.second.size/2].innerXPx3250-originX3250)})
        if(viable3250.isEmpty())return listOf(missing3250.copy(
            supportRows3250=tracks3250.maxOfOrNull{it.size}?:0,
            reason3250=if(tracks3250.isEmpty())
                "NO_WHITE_PAIR_MIN_0_3MM" else "NO_CONTINUOUS_OBSERVED_WALL"))
        return viable3250.map{candidate3250->
            val thick3250=candidate3250.first
            Wall3250(originX3250,thick3250,
                min(thick3250*.5f,MAX_CORRECTION_PER_SIDE_MM3250),
                candidate3250.second.size,rowCount3250,
                "OBSERVED_NASAL_WALL_MIN_CONGRUENT",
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
        val paired3250=ArrayList<PhysicalPair3250>()
        for(l3250 in leftTracks3250) {
            if(!l3250.accepted3250)continue
            for(r3250 in rightTracks3250) {
                if(!r3250.accepted3250)continue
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
                // At least three observed same-Y pairs in a 1.5mm vicinity.
                val stable3250=gaps3250.filter{g3250->
                    gaps3250.count{
                        abs(it.y3250-g3250.y3250)/ppm3250<=1.5f
                    }>=3
                }
                if(stable3250.size<3)continue
                paired3250.add(PhysicalPair3250(l3250,r3250,
                    stable3250.minBy{it.internal3250},
                    stable3250.minBy{it.free3250},
                    stable3250.size))
            }
        }
        // The physical minimum is primary; among equally close physical
        // walls, prefer the thinner congruent rim pair, not the FIL position.
        val best3250=paired3250.minWithOrNull(
            compareBy<PhysicalPair3250>{it.minInternal3250.internal3250}
                .thenBy{it.left3250.thicknessMm3250+
                    it.right3250.thicknessMm3250}
                .thenByDescending{it.support3250}
        )
        val left3250=best3250?.left3250?:leftTracks3250.first()
        val right3250=best3250?.right3250?:rightTracks3250.first()
        val minInternal3250=best3250?.minInternal3250
        val minFree3250=best3250?.minFree3250
        val bilateral3250=left3250.accepted3250&&right3250.accepted3250
        // No correction may be proposed without a real bilateral same-Y gap.
        val correction3250=if(best3250!=null)
            left3250.correctionMm3250+right3250.correctionMm3250
            else Float.NaN
        val status3250=when {
            !bilateral3250 -> "INCOMPLETE_PHYSICAL_WALLS_NO_SYMMETRY"
            minInternal3250==null -> "NO_SAME_Y_BILATERAL_WALL_GAP"
            else -> "OBSERVED_PHYSICAL_BRIDGE_AUDIT_ONLY"
        }
        return Result3250(filBridgeMm3250,left3250,right3250,
            minInternal3250?.internal3250?:Float.NaN,
            minInternal3250?.y3250?:-1,
            minFree3250?.free3250?:Float.NaN,
            minFree3250?.y3250?:-1,
            minInternal3250?.let{filBridgeMm3250-it.internal3250}?:Float.NaN,
            correction3250,
            if(correction3250.isFinite())filBridgeMm3250-correction3250
                else Float.NaN,
            status3250)
    }
}
