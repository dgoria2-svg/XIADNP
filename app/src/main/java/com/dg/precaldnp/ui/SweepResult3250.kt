package com.dg.precaldnp.ui

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** PRECAL can finish archiving while the operator is already on either Results screen. */
internal class SweepResult3250(context: Context, token: String?, private val update: () -> Unit) {
    private val prefs = context.getSharedPreferences(
        Video3dControlledWindow3250.PRECAL_RESULTS_PREFS3250, Context.MODE_PRIVATE)
    private val key = token?.takeIf { it.isNotBlank() }?.let {
        Video3dControlledWindow3250.PRECAL_RESULTS_KEY_PREFIX3250 + it
    }
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, changed ->
        if (changed == key) update()
    }

    fun read(): JSONObject? = key?.let { name ->
        prefs.getString(name, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
    }

    fun start() {
        if (key != null) prefs.registerOnSharedPreferenceChangeListener(listener)
        update()
    }

    fun stop() = prefs.unregisterOnSharedPreferenceChangeListener(listener)
}
