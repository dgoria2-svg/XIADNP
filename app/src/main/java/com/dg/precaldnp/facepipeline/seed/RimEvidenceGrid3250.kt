package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import kotlin.math.floor

data class RimGridProbe3250(
    val inner: Boolean,
    val outer: Boolean,
    val veto: Boolean,
    val edge: Boolean,
    val score: Int
)

class RimEvidenceGrid3250(
    private val w: Int,
    private val h: Int,
    private val cellPx: Int = 4
) {
    private val cols = ((w + cellPx - 1) / cellPx).coerceAtLeast(1)
    private val rows = ((h + cellPx - 1) / cellPx).coerceAtLeast(1)

    private val edge = BooleanArray(cols * rows)
    private val veto = BooleanArray(cols * rows)
    private val inner = IntArray(cols * rows)
    private val outer = IntArray(cols * rows)

    private fun idx(cx: Int, cy: Int): Int? {
        if (cx !in 0 until cols || cy !in 0 until rows) return null
        return cy * cols + cx
    }

    private fun cellX(x: Float) = floor(x / cellPx).toInt()
    private fun cellY(y: Float) = floor(y / cellPx).toInt()

    fun addEdgeU8(edgeU8: ByteArray) {
        val n = (w * h).coerceAtMost(edgeU8.size)
        for (i in 0 until n) {
            if ((edgeU8[i].toInt() and 0xFF) == 0) continue
            val x = i % w
            val y = i / w
            idx(x / cellPx, y / cellPx)?.let { edge[it] = true }
        }
    }

    fun addVetoU8(vetoU8: ByteArray?) {
        if (vetoU8 == null) return
        val n = (w * h).coerceAtMost(vetoU8.size)
        for (i in 0 until n) {
            if ((vetoU8[i].toInt() and 0xFF) == 0) continue
            val x = i % w
            val y = i / w
            idx(x / cellPx, y / cellPx)?.let { veto[it] = true }
        }
    }

    fun addInnerHit(p: PointF, radiusCells: Int = 1) {
        vote(p, radiusCells) { inner[it]++ }
    }

    fun addOuterHit(p: PointF, radiusCells: Int = 1) {
        vote(p, radiusCells) { outer[it]++ }
    }

    private fun vote(p: PointF, r: Int, op: (Int) -> Unit) {
        val cx = cellX(p.x)
        val cy = cellY(p.y)
        for (dy in -r..r) {
            for (dx in -r..r) {
                idx(cx + dx, cy + dy)?.let(op)
            }
        }
    }

    fun probe(x: Float, y: Float): RimGridProbe3250 {
        val id = idx(cellX(x), cellY(y))
            ?: return RimGridProbe3250(false, false, true, false, -100)

        val hasInner = inner[id] > 0
        val hasOuter = outer[id] > 0
        val hasVeto = veto[id]
        val hasEdge = edge[id]

        val score =
            (if (hasInner) 2 else 0) +
                    (if (hasEdge) 1 else 0) -
                    (if (hasOuter) 2 else 0) -
                    (if (hasVeto) 100 else 0)

        return RimGridProbe3250(
            inner = hasInner,
            outer = hasOuter,
            veto = hasVeto,
            edge = hasEdge,
            score = score
        )
    }
}