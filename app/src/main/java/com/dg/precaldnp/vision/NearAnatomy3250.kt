package com.dg.precaldnp.vision

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/** Debug comparison in the far head frame. MediaPipe Z is relative, in width
 * units. This is a similarity fit under weak perspective, not metric eye depth. */
internal object NearAnatomy3250 {
    private val nose = listOf(168, 6, 197, 193, 417, 122, 351)
    private val left = listOf(33, 133, 130, 243)
    private val right = listOf(263, 362, 359, 463)
    val anchors = nose + left + right
    val sampled = anchors + listOf(468, 473)

    fun observation(points: Map<Int, DoubleArray>, odOnLeft: Boolean,
                    od: Boolean, oi: Boolean): JSONObject {
        require(od || oi)
        fun triple(id: Int): JSONArray {
            val p = points.getValue(id)
            require(p.size == 3 && p.all { it.isFinite() }) { "INVALID_FACE_POINT" }
            return JSONArray(p.toList())
        }
        val xyz = JSONObject()
        for (id in anchors) xyz.put(id.toString(), triple(id))
        val first = points.getValue(468)[0] < points.getValue(473)[0]
        val odIndex = if (first == odOnLeft) 468 else 473
        if (od) xyz.put("OD", triple(odIndex))
        if (oi) xyz.put("OI", triple(if (odIndex == 468) 473 else 468))
        return xyz.put("odOnLeft", odOnLeft).put("odIrisIndex", odIndex)
    }

    private data class V(val x: Double, val y: Double, val z: Double) {
        operator fun plus(b: V) = V(x+b.x, y+b.y, z+b.z)
        operator fun minus(b: V) = V(x-b.x, y-b.y, z-b.z)
        operator fun times(k: Double) = V(x*k, y*k, z*k)
        fun dot(b: V) = x*b.x + y*b.y + z*b.z
        fun cross(b: V) = V(y*b.z-z*b.y, z*b.x-x*b.z, x*b.y-y*b.x)
        fun norm() = sqrt(dot(this))
        fun unit(): V {
            val n = norm()
            require(n.isFinite() && n > 1e-8) { "DEGENERATE_FACE_AXIS" }
            return this * (1/n)
        }
    }

    private fun JSONObject.point(key: String): V {
        val a = getJSONArray(key)
        return V(a.getDouble(0), a.getDouble(1), a.getDouble(2))
    }

    private fun List<V>.mean() = reduce(V::plus) * (1.0/size)

    // Horn's absolute orientation. Jacobi diagonalization picks the largest
    // algebraic eigenvalue even when the landmarks are nearly coplanar.
    private fun rotation(src: List<V>, dst: List<V>): (V) -> V {
        val s = Array(3) { DoubleArray(3) }
        for (i in src.indices) {
            val a = src[i]
            val b = dst[i]
            for ((j, v) in doubleArrayOf(a.x,a.y,a.z).withIndex()) {
                s[j][0] += v*b.x
                s[j][1] += v*b.y
                s[j][2] += v*b.z
            }
        }
        val (xx,xy,xz) = s[0]
        val (yx,yy,yz) = s[1]
        val (zx,zy,zz) = s[2]
        val m = arrayOf(
            doubleArrayOf(xx+yy+zz, yz-zy, zx-xz, xy-yx),
            doubleArrayOf(yz-zy, xx-yy-zz, xy+yx, xz+zx),
            doubleArrayOf(zx-xz, xy+yx, yy-xx-zz, yz+zy),
            doubleArrayOf(xy-yx, xz+zx, yz+zy, zz-xx-yy))
        val q = Array(4) { i -> DoubleArray(4) { if (i == it) 1.0 else 0.0 } }
        repeat(12) {
            for (i in 0..2) for (j in i+1..3) {
                if (abs(m[i][j]) < 1e-10) continue
                val a = 0.5*atan2(2*m[i][j], m[j][j]-m[i][i])
                val c = cos(a)
                val d = sin(a)
                fun turn(v: DoubleArray) {
                    val t = c*v[i] - d*v[j]
                    v[j] = d*v[i] + c*v[j]
                    v[i] = t
                }
                m.forEach(::turn)
                q.forEach(::turn)
                for (k in 0..3) {
                    val t = c*m[i][k] - d*m[j][k]
                    m[j][k] = d*m[i][k] + c*m[j][k]
                    m[i][k] = t
                }
            }
        }
        val k = (0..3).maxBy { m[it][it] }
        val v = V(q[1][k], q[2][k], q[3][k])
        return { x -> x + v.cross(x*q[0][k] + v.cross(x))*2.0 }
    }

    private class Fit(src: List<V>, dst: List<V>) {
        private val start = src.mean()
        private val end = dst.mean()
        private val a = src.map { it-start }
        private val b = dst.map { it-end }
        private val rotate = rotation(a,b)
        val scale = a.indices.sumOf { rotate(a[it]).dot(b[it]) } / a.sumOf { it.dot(it) }
        init { require(scale.isFinite() && scale > 0) { "DEGENERATE_FACE_FIT" } }
        fun map(p: V) = end + rotate(p-start)*scale
    }

    fun compare(far: JSONObject, near: JSONObject, out: JSONObject) {
        val f = far.getJSONObject("anatomy")
        val n = near.getJSONObject("anatomy")
        val odLeft = f.getBoolean("odOnLeft")
        require(odLeft == n.getBoolean("odOnLeft") &&
            f.getInt("odIrisIndex") == n.getInt("odIrisIndex")) { "SIDE_CHANGED" }
        val box = far.getJSONObject("box")
        val ppm = box.getDouble("pxPerMmX")
        val ppmY = box.getDouble("pxPerMmY")
        require(ppm.isFinite() && ppm > 0 && ppmY.isFinite() && ppmY > 0) { "INVALID_FIL_SCALE" }
        val src = anchors.associateWith { n.point(it.toString()) }
        val dst = anchors.associateWith { f.point(it.toString()) }
        val ids = anchors.toMutableList()
        fun solve() = Fit(ids.map(src::getValue), ids.map(dst::getValue))
        var fit = solve()
        fun error(id: Int) = (fit.map(src.getValue(id))-dst.getValue(id)).norm()/ppm
        // Experimental residual bounds. Never trim away a whole side or
        // silently substitute a BOX delta when the face cannot be registered.
        while (ids.size > anchors.size-3) {
            val worst = ids.maxBy(::error)
            if (error(worst) <= 2.0) break
            ids.remove(worst)
            fit = solve()
        }
        val rms = sqrt(ids.map { error(it).pow(2) }.average())
        require(rms <= 1.25 && ids.all { error(it) <= 2.0 }) { "UNSTABLE_FACE_FIT" }
        fun center(group: List<Int>): V {
            val used = group.filter { it in ids }
            require(used.size >= 2) { "INCOMPLETE_FACE_SUPPORT" }
            return used.map(dst::getValue).mean()
        }
        val l = center(left)
        val r = center(right)
        val horizontal = (r-l).unit()
        val lateral = if (horizontal.x > 0) horizontal else horizontal * -1.0
        val mid = center(nose)
        require(mid.x > min(l.x,r.x) && mid.x < max(l.x,r.x) &&
            (mid-l).cross(lateral).norm() > ppm) { "DEGENERATE_FACE_SUPPORT" }
        val yaw = Math.toRadians(far.getDouble("yawCameraDeg"))
        val pitch = Math.toRadians(far.getDouble("pitchCameraDeg"))
        val back = V(-sin(yaw)*cos(pitch), -sin(pitch), cos(yaw)*cos(pitch))
        val down = back.cross(lateral).unit()
        require(down.y > 0) { "INVALID_FACE_ORIENTATION" }
        out.put("registration",JSONObject().put("anchors",JSONArray(ids))
            .put("scaleNearToFar",fit.scale).put("rmsMm",rms)
            .put("residualMm",JSONObject().apply { for (id in anchors) put(id.toString(),error(id)) }))
        for (eye in listOf("OD","OI")) {
            require(f.has(eye) == n.has(eye)) { "EYE_MODE_CHANGED" }
            if (!f.has(eye)) continue
            val displacement = fit.map(n.point(eye)) - f.point(eye)
            val sign = if ((eye == "OD") == odLeft) 1.0 else -1.0
            val nasal = displacement.dot(lateral)*sign/ppm
            val descent = displacement.dot(down)/ppmY
            out.put(eye,JSONObject().put("nasalMm",nasal).put("downMm",descent))
        }
        require(out.has("OD") || out.has("OI")) { "NO_REAL_EYE" }
        if (out.has("OD") && out.has("OI")) {
            val od = out.getJSONObject("OD").getDouble("nasalMm")
            val oi = out.getJSONObject("OI").getDouble("nasalMm")
            out.put("apparentConvergenceMm",od+oi)
                .put("commonImageRightMm",(od-oi)*(if (odLeft) 0.5 else -0.5))
        }
    }
}
