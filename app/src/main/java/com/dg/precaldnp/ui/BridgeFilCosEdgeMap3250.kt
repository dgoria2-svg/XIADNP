package com.dg.precaldnp.ui

import android.graphics.PointF
import kotlin.math.*

/**
 * FIL-curvature-guided RGB EdgeMap. The source FIL describes the complete
 * contour of each rim, including smooth arcs and angular vertices. It supplies
 * an expected normal and expected turning angle, not synthetic RGB evidence.
 *
 * Original global Di Zenzo evidence is kept for audit; only tracked RGB evidence
 * is returned for V8. WorkMask is never a gate.
 * The projected pose is a search hypothesis, not a calibrated metric scale.
 */
internal object BridgeFilCosEdgeMap3250 {
    private data class CurveSample3250(val x:Float,val y:Float,val nx:Float,val ny:Float)
    data class Vertex3250(
        val eyeIndex3250: Int,
        val x3250: Float,
        val y3250: Float,
        val turnDeg3250: Float,
        val interiorDeg3250: Float
    )

    data class Result3250(
        val guided3250: ByteArray,
        val combined3250: ByteArray,
        val corridorPixels3250: Int,
        val orientationCompatible3250: Int,
        val nmsCandidates3250: Int,
        val guidedPixels3250: Int,
        val addedPixels3250: Int,
        val outsideWorkMaskAdded3250: Int,
        val radiusPx3250: Int,
        val vertices3250: List<Vertex3250>,
        val candidateSamples3250: Int,
        val observedSamples3250: Int,
        val supportedRuns3250: Int,
        val perEyePixels3250: IntArray
    )

    fun build3250(
        evidence3250: WorkMaskRgbEvidence3250.Evidence3250,
        sourceFils3250: List<List<PointF>>,
        nasalAnchors3250: List<PointF>,
        pose3250: WorkMaskPrecalGeometry3250.Pose3250,
        nominalPxPerMm3250: Float
    ): Result3250 {
        require(sourceFils3250.size == 2 && nasalAnchors3250.size == 2) {
            "FIL_CURVE_COS_TWO_EYES_REQUIRED"
        }
        val w = evidence3250.roi3250.width()
        val h = evidence3250.roi3250.height()
        val n = w * h
        val scores = evidence3250.preNmsScore3250
        require(scores.size == n && evidence3250.angles3250.size == n &&
            evidence3250.edges3250.size == n && evidence3250.mask3250.size == n) {
            "FIL_CURVE_COS_RGB_GRID_MISMATCH"
        }
        require(nominalPxPerMm3250.isFinite() && nominalPxPerMm3250 > 0f) {
            "FIL_CURVE_COS_INVALID_SEARCH_SCALE"
        }
        // Same corridor as the initial experiment. It defines where to
        // examine original RGB responses; it does not define observed edges.
        val radius = (3f * nominalPxPerMm3250).roundToInt().coerceIn(8, 24)
        val radiusSquared = radius.toFloat() * radius
        val nearestD2 = FloatArray(n) { Float.POSITIVE_INFINITY }
        val normalX = FloatArray(n)
        val normalY = FloatArray(n)
        val vertices = ArrayList<Vertex3250>()
        val trackSamples3250 = Array(2) { ArrayList<CurveSample3250>() }

        for (eye in 0..1) {
            val points = sourceFils3250[eye].map(pose3250::map)
            require(points.size >= 16) { "FIL_CURVE_COS_MISSING_CONTOUR" }
            val count = points.size

            // Estimate turning on an approximately 2mm neighborhood rather
            // than on one pixel-sized segment. A round rim has distributed
            // curvature; a squarer rim has concentrated peaks at its corners.
            var length = 0.0
            for (i in 0 until count) {
                val a = points[i]
                val b = points[(i + 1) % count]
                length += hypot((b.x-a.x).toDouble(), (b.y-a.y).toDouble())
            }
            val meanStep = (length / count).coerceAtLeast(.1)
            val halfSpan = (nominalPxPerMm3250 * 2.0 / meanStep)
                .roundToInt().coerceIn(2, max(2, count / 16))
            val turn = FloatArray(count)
            for (i in 0 until count) {
                val prev = points[(i - halfSpan + count) % count]
                val cur = points[i]
                val next = points[(i + halfSpan) % count]
                val ax = cur.x - prev.x
                val ay = cur.y - prev.y
                val bx = next.x - cur.x
                val by = next.y - cur.y
                val an = hypot(ax.toDouble(), ay.toDouble())
                val bn = hypot(bx.toDouble(), by.toDouble())
                if (an < .01 || bn < .01) continue
                val dot = ((ax * bx + ay * by) / (an * bn)).coerceIn(-1.0, 1.0)
                turn[i] = Math.toDegrees(acos(dot)).toFloat()
            }

            // Log actual FIL vertices, not inferred RGB corner locations.
            // Nonmaximum suppression avoids reporting one corner many times.
            val ranked = turn.indices.sortedByDescending { turn[it] }
            val selected = ArrayList<Int>()
            for (i in ranked) {
                if (turn[i] < 30f) break
                if (selected.any { k ->
                        val cyclicDistance = min(abs(k-i), count-abs(k-i))
                        cyclicDistance <= halfSpan
                    }) continue
                selected.add(i)
                vertices.add(Vertex3250(eye, points[i].x, points[i].y,
                    turn[i], 180f - turn[i]))
                if (selected.size >= 12) break
            }

            // All FIL segments, not just a nasal subset. Corners retain
            // separate normals on either arm; no smoothing across a vertex.
            for (i in 0 until count) {
                val a = points[i]
                val b = points[(i + 1) % count]
                val dx = b.x - a.x
                val dy = b.y - a.y
                val len2 = dx * dx + dy * dy
                if (len2 < .01f) continue
                val invLen = 1f / sqrt(len2)
                val nx = -dy * invLen
                val ny = dx * invLen
                // Arc-length ordered samples: ~1 RGB pixel per step. The FIL
                // predicts where a smooth arc continues or a corner turns.
                val steps3250 = max(1, ceil(sqrt(len2.toDouble())).toInt())
                for(k3250 in 0 until steps3250) {
                    val f3250 = k3250.toFloat()/steps3250
                    trackSamples3250[eye].add(CurveSample3250(
                        a.x+dx*f3250,a.y+dy*f3250,nx,ny))
                }
                val left = floor(min(a.x, b.x) - radius).toInt().coerceAtLeast(1)
                val right = ceil(max(a.x, b.x) + radius).toInt().coerceAtMost(w - 2)
                val top = floor(min(a.y, b.y) - radius).toInt().coerceAtLeast(1)
                val bottom = ceil(max(a.y, b.y) + radius).toInt().coerceAtMost(h - 2)
                if (left > right || top > bottom) continue
                for (y in top..bottom) for (x in left..right) {
                    val vx = x - a.x
                    val vy = y - a.y
                    val u = ((vx * dx + vy * dy) / len2).coerceIn(0f, 1f)
                    val ex = a.x + u * dx
                    val ey = a.y + u * dy
                    val dX = x - ex
                    val dY = y - ey
                    val d2 = dX * dX + dY * dY
                    val at = y * w + x
                    if (d2 <= radiusSquared && d2 < nearestD2[at]) {
                        nearestD2[at] = d2
                        normalX[at] = nx
                        normalY[at] = ny
                    }
                }
            }
        }

        // Di Zenzo orientation is a gradient NORMAL, while the FIL derivative
        // is a TANGENT. Compare the RGB normal with the FIL segment normal.
        val cosMin = .5735764 // original 55-degree compatibility
        val compatible = BooleanArray(n)
        var corridor = 0
        var compatibleCount = 0
        for (i in 0 until n) {
            if (!nearestD2[i].isFinite()) continue
            corridor++
            val a = Math.toRadians(evidence3250.angles3250[i].toDouble())
            if (abs(cos(a) * normalX[i] + sin(a) * normalY[i]) >= cosMin) {
                compatible[i] = true
                compatibleCount++
            }
        }

        // Real RGB responses, NMS along the local FIL normal.
        val guidedNms = FloatArray(n)
        var nmsCount = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (!compatible[i] || scores[i] < 40f) continue
            val stepX = normalX[i].roundToInt()
            val stepY = normalY[i].roundToInt()
            if (stepX == 0 && stepY == 0) continue
            val delta = stepY * w + stepX
            val v = scores[i]
            if (v > 0f && v >= scores[i-delta] && v >= scores[i+delta]) {
                guidedNms[i] = v
                nmsCount++
            }
        }


        // One ordered RGB trajectory per physical Precal FIL.
        // Each state is a signed offset along a FIL normal, or MISSING.
        // A real local maximum, P99-normalized strength >=40 and cosine
        // agreement with the FIL normal are required for every white pixel.
        // Viterbi chooses a sequence; unlike the former union, unrelated
        // eye/eyebrow/glare edges are NOT copied from the global EdgeMap.
        val out = ByteArray(n)
        val offsets3250=2*radius+1
        val missing3250=offsets3250
        val states3250=offsets3250+1
        var candidateSamples3250=0
        var observedSamples3250=0
        var supportedRuns3250=0
        val perEye3250=IntArray(2)
        val runCosToleranceDeg3250=55.0
        for(eye3250 in 0..1) {
            val samples3250=trackSamples3250[eye3250]
            val observedEyePixels3250=LinkedHashSet<Int>()
            val count3250=samples3250.size
            if(count3250==0)continue
            val pixels3250=IntArray(count3250*offsets3250){-1}
            val quality3250=FloatArray(count3250*offsets3250)
            val strong3250=BooleanArray(count3250*offsets3250)
            val angleRads3250=DoubleArray(count3250*offsets3250)
            for(i3250 in samples3250.indices) {
                val s3250=samples3250[i3250]
                for(state3250 in 0 until offsets3250) {
                    val offset3250=state3250-radius
                    val x3250=(s3250.x+s3250.nx*offset3250).roundToInt()
                    val y3250=(s3250.y+s3250.ny*offset3250).roundToInt()
                    if(x3250 !in 1 until w-1||y3250 !in 1 until h-1)continue
                    val p3250=y3250*w+x3250
                    val v3250=guidedNms[p3250]
                    if(v3250<40f)continue
                    val theta3250=Math.toRadians(evidence3250.angles3250[p3250].toDouble())
                    val agreement3250=abs(cos(theta3250)*s3250.nx+
                        sin(theta3250)*s3250.ny)
                    if(agreement3250<cosMin)continue
                    val pos3250=i3250*offsets3250+state3250
                    pixels3250[pos3250]=p3250
                    angleRads3250[pos3250]=theta3250
                    strong3250[pos3250]=v3250>=85f
                    quality3250[pos3250]=
                        (v3250/85f*agreement3250).toFloat() -
                        0.08f*abs(offset3250)/radius
                }
                if((0 until offsets3250).any {
                    pixels3250[i3250*offsets3250+it]>=0
                })candidateSamples3250++
            }
            // Ordered dynamic programming. A real supported edge costs less
            // than a gap, but changing the normal offset and its direction
            // costs support. A corner is allowed to turn according to FIL.
            val previous3250=IntArray(count3250*states3250){missing3250}
            var dp3250=FloatArray(states3250){Float.NEGATIVE_INFINITY}
            dp3250[missing3250]=0f
            for(i3250 in 0 until count3250) {
                val next3250=FloatArray(states3250){Float.NEGATIVE_INFINITY}
                var bestMissing3250=dp3250[missing3250]-.20f
                var bestMissingParent3250=missing3250
                for(old3250 in 0 until offsets3250) {
                    val value3250=dp3250[old3250]-.65f
                    if(value3250>bestMissing3250) {
                        bestMissing3250=value3250
                        bestMissingParent3250=old3250
                    }
                }
                next3250[missing3250]=bestMissing3250
                previous3250[i3250*states3250+missing3250]=bestMissingParent3250
                for(state3250 in 0 until offsets3250) {
                    val index3250=i3250*offsets3250+state3250
                    val pixel3250=pixels3250[index3250]
                    if(pixel3250<0)continue
                    var best3250=dp3250[missing3250]-.65f
                    var parent3250=missing3250
                    if(i3250>0)for(old3250 in max(0,state3250-3)..
                        min(offsets3250-1,state3250+3)) {
                        val oldIndex3250=(i3250-1)*offsets3250+old3250
                        val oldPixel3250=pixels3250[oldIndex3250]
                        if(oldPixel3250<0||!dp3250[old3250].isFinite())continue
                        val xx3250=pixel3250%w-(oldPixel3250%w)
                        val yy3250=pixel3250/w-(oldPixel3250/w)
                        if(xx3250*xx3250+yy3250*yy3250>8)continue
                        val expected3250=abs(
                            samples3250[i3250-1].nx*samples3250[i3250].nx+
                            samples3250[i3250-1].ny*samples3250[i3250].ny
                        ).coerceIn(0f,1f).toDouble()
                        val observed3250=abs(cos(
                            angleRads3250[index3250]-angleRads3250[oldIndex3250]
                        )).coerceIn(0.0,1.0)
                        val turnDifference3250=abs(Math.toDegrees(acos(observed3250))-
                            Math.toDegrees(acos(expected3250)))
                        if(turnDifference3250>runCosToleranceDeg3250)continue
                        val proposed3250=dp3250[old3250] -
                            .45f*abs(state3250-old3250) -
                            (turnDifference3250/55.0*.15).toFloat()
                        if(proposed3250>best3250) {
                            best3250=proposed3250
                            parent3250=old3250
                        }
                    }
                    next3250[state3250]=best3250+quality3250[index3250]
                    previous3250[i3250*states3250+state3250]=parent3250
                }
                dp3250=next3250
            }
            var state3250=dp3250.indices.maxByOrNull {dp3250[it]}?:missing3250
            val path3250=IntArray(count3250){missing3250}
            for(i3250 in count3250-1 downTo 0) {
                path3250[i3250]=state3250
                state3250=previous3250[i3250*states3250+state3250]
            }
            // Original Python's evidence rule retained: >=6 REAL pixels and
            // at least one >=85 strong point per supported run. Gaps of up
            // to two curve samples separate observed fragments; never fill them.
            var i3250=0
            while(i3250<count3250) {
                if(path3250[i3250]==missing3250) {i3250++;continue}
                val observedPixels3250=LinkedHashSet<Int>()
                var strongRun3250=false
                var lastHit3250=i3250
                var cursor3250=i3250
                while(cursor3250<count3250&&cursor3250-lastHit3250<=2) {
                    val selected3250=path3250[cursor3250]
                    if(selected3250!=missing3250) {
                        val at3250=cursor3250*offsets3250+selected3250
                        val observed3250=pixels3250[at3250]
                        if(observed3250>=0) {
                            observedPixels3250.add(observed3250)
                            strongRun3250=strongRun3250||strong3250[at3250]
                            lastHit3250=cursor3250
                        }
                    }
                    cursor3250++
                }
                if(strongRun3250&&observedPixels3250.size>=6) {
                    supportedRuns3250++
                    observedSamples3250+=observedPixels3250.size
                    observedEyePixels3250.addAll(observedPixels3250)
                    for(p3250 in observedPixels3250)out[p3250]=255.toByte()
                }
                i3250=max(cursor3250,lastHit3250+1)
            }
            perEye3250[eye3250]=observedEyePixels3250.size
        }

        // No global binary union and no fallback on missing evidence.
        val combined=out.copyOf() // compatibility output; BOTH refer to tracked RGB only
        var guidedCount=0
        var added=0
        var outside=0
        for(i3250 in out.indices) {
            if(out[i3250].toInt()==0)continue
            guidedCount++
            if(evidence3250.edges3250[i3250].toInt()==0) {
                added++
                if(evidence3250.mask3250[i3250].toInt()==0)outside++
            }
        }
        return Result3250(out,combined,corridor,compatibleCount,nmsCount,
            guidedCount,added,outside,radius,vertices,
            candidateSamples3250,observedSamples3250,supportedRuns3250,
            perEye3250)

    }
}
