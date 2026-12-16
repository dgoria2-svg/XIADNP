package com.dg.precaldnp.ui

import android.graphics.PointF
import com.dg.precaldnp.vision.NearAnatomy3250
import org.json.JSONObject
import kotlin.math.*

/** Debug only. These are apparent translations in the far head frame, not gaze or optical inset. */
internal object NearPair3250 {
    const val INPUTS = "near.face.inputs"
    const val FAR = "near.far.reference"
    const val RESULT = "near.pair.result"
    const val EDIT = "near.far.edited"
    const val PAIR = "near.pair.id"
    const val EYES = "near.eye.mode"
    const val MAX_NEAR_PITCH = 35f
    const val PITCH_DRIFT = 2.5f

    private fun metricScale(frame: WorkMaskMetricFrame3250) = JSONObject()
        .put("pxPerMmX",frame.pxPerMmX3250).put("pxPerMmY",frame.pxPerMmY3250)

    // DNP and near share the accepted far frame. The stricter RGB sector
    // check controls only the optional BOX discrepancy in the diagnostic ZIP.
    fun captureBox(frame: WorkMaskMetricFrame3250, metricAccepted: Boolean,
                   rgbAccepted: Boolean, rgbReason: String, placement: () -> JSONObject): JSONObject {
        val control = if (metricAccepted && rgbAccepted) runCatching(placement).getOrNull() else null
        val box = control ?: if (metricAccepted) metricScale(frame) else JSONObject()
        return box.put("metricAccepted",metricAccepted).put("rgbAccepted",rgbAccepted)
            .put("rgbReason",rgbReason).put("boxControlAvailable",control != null)
    }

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
        val box = metricScale(frame).put("odDirection", sign(span).toInt())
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
        val row = JSONObject().put("pairId",pair).put("shotId",shot)
        // Keep the original face when the user later edits the BOX.
        val control = JSONObject(box.toString())
        row.put("anatomy",control.remove("anatomy")).put("box",control)
        if (yaw.isFinite() && pitch.isFinite() && roll.isFinite()) {
            row.put("yawCameraDeg",yaw).put("pitchCameraDeg",pitch).put("rollCameraDeg",roll)
            depression(yaw,pitch,up)?.let { row.put("headDownDeg",it) }
        }
        return row
    }

    fun usableFar(far: JSONObject): Boolean {
        val box = far.optJSONObject("box") ?: return false
        return far.has("anatomy") && far.has("yawCameraDeg") && far.has("pitchCameraDeg") &&
            listOf("pxPerMmX","pxPerMmY").all { box.optDouble(it,Double.NaN).let { v -> v.isFinite() && v > 0 } }
    }

    fun compare(far: JSONObject, near: JSONObject): JSONObject {
        val id = far.getString("pairId")
        require(id.isNotBlank() && id == near.getString("pairId"))
        require(far.getString("shotId") != near.getString("shotId"))
        require(usableFar(far)) { "NO_FAR_POSE_OR_SCALE" }
        val data = JSONObject().put("pairId",id).put("far",far).put("near",near)
            .put("metricAuthority",false).put("reference","FAR_NASAL_ORBITAL_SIMILARITY_3D")
            .put("positive","NASAL_DOWN").put("perspectiveCorrected",false)
        NearAnatomy3250.compare(far,near,data)
        // Diagnostic discrepancy only. Perspective, frame motion and fit
        // error can all contribute. Never use this to adjust an eye.
        val control = JSONObject()
        for (eye in listOf("OD","OI")) {
            val f = far.getJSONObject("box").optJSONObject(eye) ?: continue
            val n = near.getJSONObject("box").optJSONObject(eye) ?: continue
            val delta = data.optJSONObject(eye) ?: continue
            val residual = JSONObject()
            for (key in listOf("nasalMm","downMm"))
                residual.put(key, delta.getDouble(key) - (n.getDouble(key)-f.getDouble(key)))
            control.put(eye,residual)
        }
        if (control.length() != 0) data.put("anatomyMinusBoxDelta",control)
        if (near.has("headDownDeg") && far.has("headDownDeg"))
            data.put("headDownDeltaDeg",near.getDouble("headDownDeg") - far.getDouble("headDownDeg"))
        return data
    }
}
