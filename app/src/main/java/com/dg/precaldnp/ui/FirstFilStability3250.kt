package com.dg.precaldnp.ui

/** Main-thread gate for the first FIL exposure only. A missed observation
 * clears confirmation, but keeps the countdown until the gap exceeds 500 ms.
 * Time alone never counts as a fresh aligned observation. */
internal class FirstFilStability3250 {
    companion object {
        const val WAIT_MS = 1000L
        const val GAP_MS = 500L
        const val RECHECK_MS = 50L
    }

    enum class Decision { IDLE, WAIT, SHOOT, RESET }

    private var started: Long? = null
    private var lastGood: Long? = null
    private var goodFrames = 0
    val active get() = started != null
    val aligned get() = goodFrames >= 2

    fun reset() {
        started = null
        lastGood = null
        goodFrames = 0
    }

    private fun fresh(now: Long) = lastGood?.let { now - it in 0L..GAP_MS } == true

    // Return true if an old countdown was abandoned. The current frame
    // can still be the first sample of a new alignment.
    fun observe(ok: Boolean, now: Long): Boolean {
        val wasActive = active
        if (!fresh(now) || started?.let { now - it > WAIT_MS + GAP_MS } == true) reset()
        if (ok) {
            lastGood = now
            goodFrames = (goodFrames + 1).coerceAtMost(2)
        } else {
            goodFrames = 0
        }
        return wasActive && !active
    }

    fun arm(now: Long): Boolean {
        if (active || !aligned || !fresh(now)) return false
        started = now
        return true
    }

    fun poll(now: Long): Decision {
        val start = started ?: return Decision.IDLE
        val elapsed = now - start
        val decision = when {
            !fresh(now) || elapsed !in 0L..(WAIT_MS + GAP_MS) -> Decision.RESET
            elapsed < WAIT_MS -> Decision.WAIT
            aligned -> Decision.SHOOT
            elapsed == WAIT_MS + GAP_MS -> Decision.RESET
            else -> Decision.WAIT
        }
        if (decision != Decision.WAIT) reset()
        return decision
    }
}
