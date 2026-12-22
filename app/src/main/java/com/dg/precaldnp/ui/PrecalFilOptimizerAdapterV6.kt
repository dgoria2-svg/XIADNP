package com.dg.precaldnp.ui

import org.json.JSONArray
import org.json.JSONObject

/** Diagnostic-only adapter for the original indexed FIL sweep JSON. */
internal object PrecalFilOptimizerAdapterV6 {
    private fun number(o: JSONObject?, key: String): Double? =
        o?.optDouble(key, Double.NaN)?.takeIf { it.isFinite() }

    fun evaluate(d: JSONObject): JSONObject {
        val out = JSONObject().put("metricAuthority", false)
            .put("changesFaceOrFil", false)
            .put("method", "Huber 2 mm; ID FIL fijo; verdes; pendientes pares nasal/temporal P10-P90; prior existente +/-1; altura común; peso igual por ojo")
            .put("paperControlPassed", d.opt("paperControlPassed") ?: JSONObject.NULL)
        fun stop(reason: String) = out.put("status", "INPUT_UNAVAILABLE").put("reason", reason)
        val lo = number(d, "minimumCoherentHeightMm") ?: return stop("MISSING_MINIMUM_HEIGHT")
        val bz = number(d.optJSONObject("physicalBridge"), "zMm") ?: return stop("MISSING_PHYSICAL_BRIDGE")
        if (lo < 0 || lo > -bz) return stop("INVALID_HEIGHT_BOUNDS")
        val eyes = d.optJSONArray("eyes") ?: return stop("MISSING_EYES")
        val sections = d.optJSONArray("temporalSections")
        val inputs = mutableListOf<PrecalFilOptimizerV6.Eye>()
        for ((k, name) in listOf("imageLeft", "imageRight").withIndex()) {
            val eye = (0 until eyes.length()).map { eyes.getJSONObject(it) }
                .singleOrNull { it.optString("side") == name } ?: return stop("MISSING_OR_DUPLICATE_EYE")
            val rows = eye.optJSONArray("points") ?: return stop("MISSING_FIL")
            if (rows.length() == 0) return stop("EMPTY_FIL")
            val ids = mutableSetOf<Int>()
            val points = mutableListOf<PrecalFilOptimizerV6.Point>()
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val id = row.optInt("index", -1)
                if (id < 0 || !ids.add(id)) return stop("INVALID_FIL_INDEX")
                val ref = row.optJSONObject("referenceXY")
                val x = number(ref, "xMm") ?: return stop("MISSING_REFERENCE_X")
                val y = number(ref, "yMm") ?: return stop("MISSING_REFERENCE_Y")
                val m = row.optJSONObject("measured")
                val mx = number(m, "xMm"); val my = number(m, "yMm"); val mz = number(m, "zMm")
                val coherent = row.optBoolean("localContinuity", false)
                if (coherent && (mx == null || my == null || mz == null)) return stop("INVALID_COHERENT_XYZ")
                points.add(PrecalFilOptimizerV6.Point(x,y,mx,my,mz,coherent))
            }
            if (points.maxOf { it.x } <= points.minOf { it.x }) return stop("INVALID_FIL_SPAN")
            val sec = (0 until (sections?.length() ?: 0)).map { sections!!.getJSONObject(it) }
                .firstOrNull { it.optInt("side", -1) == k }
            inputs.add(PrecalFilOptimizerV6.Eye(name, points, number(sec,"angleDeg")))
        }
        val paper = if (d.has("paperControlPassed") && !d.isNull("paperControlPassed"))
            d.getBoolean("paperControlPassed") else null
        val result = PrecalFilOptimizerV6.calculate(PrecalFilOptimizerV6.Input(lo,bz,paper,inputs))
        val sides = JSONArray()
        for (s in result.sides) {
            val j = JSONObject().put("side",s.side).put("status",s.status).put("points",s.points)
            fun add(key:String,value:Any?) { if(value!=null) j.put(key,value) }
            add("nasal",s.nasal); add("temporal",s.temporal); add("initial",s.initial)
            if(s.status=="experimental") j.put("prior",s.prior ?: JSONObject.NULL)
            add(if(s.status=="intervalo angular no admisible") "rawBounds" else "bounds",s.bounds?.let{JSONArray(it)})
            add("angle",s.angle); add("signedAngle",s.signedAngle); add("meanMm",s.meanMm)
            add("loss",s.loss); add("boundary",s.boundary)
            sides.put(j)
        }
        return out.put("status",if(result.semisuma!=null) "BILATERAL_EXPERIMENTAL" else if(result.elevation!=null) "MONOCULAR_EXPERIMENTAL" else "INSUFFICIENT_EVIDENCE")
            .put("heightBounds",JSONArray(result.heightBounds)).put("sides",sides)
            .put("elevation",result.elevation ?: JSONObject.NULL)
            .put("semisuma",result.semisuma ?: JSONObject.NULL)
            .put("heightBoundary",result.heightBoundary ?: JSONObject.NULL)
    }
}
