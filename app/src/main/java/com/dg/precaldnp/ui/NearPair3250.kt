package com.dg.precaldnp.ui

import android.graphics.PointF
import org.json.JSONObject
import kotlin.math.*

/** Debug only. These are apparent translations in the flat FIL frame, not gaze or optical inset. */
internal object NearPair3250 {
    const val INPUTS = "near.face.inputs"
    const val FAR = "near.far.reference"
    const val RESULT = "near.pair.result"
    const val EDIT = "near.far.edited"
    const val PAIR = "near.pair.id"
    const val EYES = "near.eye.mode"
    const val MAX_NEAR_PITCH = 35f
    const val PITCH_DRIFT = 2.5f

    // Invert the winning FIL placement. Each origin is its own physical BOX center.
    // A change in facial midline, pupil separation or preview scale cannot redefine this origin.
    fun placement(frame: WorkMaskMetricFrame3250, odFil: List<PointF>, oiFil: List<PointF>,
                  od: PointF, oi: PointF, realOd: Boolean, realOi: Boolean): JSONObject {
        fun center(poly: List<PointF>): PointF {
            require(poly.size >= 16)
            val mm = poly.map(frame::toMm3250)
            return PointF((mm.minOf { it.x } + mm.maxOf { it.x }) / 2f,
                (mm.minOf { it.y } + mm.maxOf { it.y }) / 2f)
        }
        val right = center(odFil)
        val left = center(oiFil)
        val span = left.x - right.x
        require(span.isFinite() && span != 0f && (realOd || realOi))
        val box = JSONObject().put("odDirection", sign(span).toInt())
        fun pupil(key: String, point: PointF, origin: PointF, nasal: Float) {
            val p = frame.toMm3250(point)
            box.put(key, JSONObject().put("nasalMm", ((p.x - origin.x) * nasal).toDouble())
                .put("downMm", (p.y - origin.y).toDouble()))
        }
        if (realOd) pupil("OD", od, right, sign(span))
        if (realOi) pupil("OI", oi, left, -sign(span))
        return box
    }

    // MediaPipe forward axis in the upright back-camera frame. Gravity sensor at rest
    // reports an upward unit vector after normalization. Positive angle means head down.
    fun depression(yaw: Double, pitch: Double, up: DoubleArray?): Double? {
        if (up == null || up.size != 3 || !yaw.isFinite() || !pitch.isFinite()) return null
        val norm = sqrt(up.sumOf { it * it })
        if (!norm.isFinite() || norm <= 0) return null
        val a = Math.toRadians(yaw)
        val b = Math.toRadians(pitch)
        val dot = (sin(a)*cos(b)*up[0] - sin(b)*up[1] + cos(a)*cos(b)*up[2]) / norm
        return Math.toDegrees(asin((-dot).coerceIn(-1.0,1.0)))
    }

    fun sample(pair: String, shot: String, box: JSONObject, yaw: Double, pitch: Double,
               roll: Double, up: DoubleArray?): JSONObject {
        val row = JSONObject().put("pairId",pair).put("shotId",shot).put("box",box)
        if (yaw.isFinite() && pitch.isFinite() && roll.isFinite()) {
            row.put("yawCameraDeg",yaw).put("pitchCameraDeg",pitch).put("rollCameraDeg",roll)
            depression(yaw,pitch,up)?.let { row.put("headDownDeg",it) }
        }
        return row
    }

    fun compare(far: JSONObject, near: JSONObject): JSONObject {
        val id = far.getString("pairId")
        require(id.isNotBlank() && id == near.getString("pairId"))
        require(far.getString("shotId") != near.getString("shotId"))
        val a = far.getJSONObject("box")
        val b = near.getJSONObject("box")
        // Ambiguous side reassignment on a second automatic fit is not an eye movement.
        require(a.getInt("odDirection") == b.getInt("odDirection"))
        val data = JSONObject().put("pairId",id).put("far",far).put("near",near)
            .put("metricAuthority",false).put("reference","FLAT_FIL_BOX_CENTER")
            .put("positive","NASAL_DOWN").put("perspectiveCorrected",false)
        for (eye in listOf("OD","OI")) {
            val f = a.optJSONObject(eye)
            val n = b.optJSONObject(eye)
            require((f == null) == (n == null))
            if (f == null || n == null) continue
            val delta = JSONObject()
            for (key in listOf("nasalMm","downMm"))
                delta.put(key,n.getDouble(key) - f.getDouble(key))
            data.put(eye,delta)
        }
        require(data.has("OD") || data.has("OI"))
        if (near.has("headDownDeg") && far.has("headDownDeg"))
            data.put("headDownDeltaDeg",near.getDouble("headDownDeg") - far.getDouble("headDownDeg"))
        return data
    }
}
